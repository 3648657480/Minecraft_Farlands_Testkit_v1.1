package tools.typed;

import love.crysh.mixinta.analysis.PreparedOverwrites;
import love.crysh.mixinta.analysis.TransformationPlan;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Build-time typed migration: runs MixinTA analysis over a jar and writes the
 * rewritten classes back. No runtime agent or Mixin plugin involved.
 *
 * <p>Usage: TypedJarTransform in.jar out.jar</p>
 */
public final class TypedJarTransform {

    private static final String TARGET = "net/minecraft/core/Vec3i";
    private static final String TYPED = "Llove/crysh/mixinta/anno/TypedOverwrite;";
    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";

    public static void main(String[] args) throws Exception {
        Path input = Path.of(args[0]);
        Path output = Path.of(args[1]);
        Map<String, byte[]> entries = readJar(input);
        Map<String, byte[]> classes = new LinkedHashMap<>();
        for (var entry : entries.entrySet()) {
            if (entry.getKey().endsWith(".class")) {
                String name = entry.getKey().substring(0, entry.getKey().length() - 6);
                classes.put(name, rewriteHandles(entry.getValue()));
            }
        }
        RESOURCES = resourcesLoader();
        System.out.println("classes=" + classes.size());

        java.util.Set<String> subclasses = new java.util.HashSet<>();
        subclasses.add(TARGET);
        boolean grew = true;
        while (grew) {
            grew = false;
            for (var entry : classes.entrySet()) {
                if (subclasses.contains(entry.getKey())) {
                    continue;
                }
                org.objectweb.asm.tree.ClassNode node = read(entry.getValue());
                if (node.superName != null && subclasses.contains(node.superName)) {
                    subclasses.add(entry.getKey());
                    grew = true;
                }
            }
        }
        System.out.println("subclasses=" + subclasses);
        for (var entry : classes.entrySet()) {
            byte[] normalized = normalizeOwners(entry.getValue(), subclasses);
            if (normalized != entry.getValue()) {
                classes.put(entry.getKey(), normalized);
            }
        }

        byte[] targetBytes = classes.get(TARGET);
        if (targetBytes == null) {
            throw new IllegalStateException("target class missing: " + TARGET);
        }

        // Synthetic typed mixin: long getX() { return this.getLongX(); }
        ClassNode mixin = new ClassNode();
        mixin.version = Opcodes.V25;
        mixin.access = Opcodes.ACC_PUBLIC;
        mixin.name = "typed/Vec3iGetterMixin";
        mixin.superName = "java/lang/Object";
        AnnotationNode mixinAnnotation = new AnnotationNode(MIXIN);
        mixinAnnotation.values = List.of("value", List.of(org.objectweb.asm.Type.getType("L" + TARGET + ";")));
        mixin.visibleAnnotations = new ArrayList<>(List.of(mixinAnnotation));
        for (String axis : List.of("X", "Y", "Z")) {
            MethodNode getter = new MethodNode(Opcodes.ACC_PUBLIC, "get" + axis, "()J", null, null);
            AnnotationNode typed = new AnnotationNode(TYPED);
            typed.values = List.of("method", "get" + axis + "()I");
            getter.visibleAnnotations = new ArrayList<>(List.of(typed));
            InsnList body = getter.instructions;
            body.add(new VarInsnNode(Opcodes.ALOAD, 0));
            body.add(new org.objectweb.asm.tree.MethodInsnNode(Opcodes.INVOKEVIRTUAL, TARGET,
                    "getLong" + axis, "()J", false));
            body.add(new InsnNode(Opcodes.LRETURN));
            getter.maxStack = 2;
            getter.maxLocals = 1;
            mixin.methods.add(getter);
        }
        byte[] mixinBytes = write(mixin);

        // Scope: classes that reference Vec3i.getX()J? no, ()I call sites.
        Map<String, byte[]> originals = new LinkedHashMap<>();
        for (var entry : classes.entrySet()) {
            originals.put(entry.getKey(), entry.getValue());
        }
        System.out.println("scope=" + originals.size());

        classes.put(TARGET, addBridge(classes.get(TARGET)));

        PreparedOverwrites prepared = new love.crysh.mixinta.analysis.TypedOverwriteAnalyzer(
                resourcesLoader())
                .prepare(originals, Map.of(mixin.name, mixinBytes));

        Map<String, byte[]> merged = new LinkedHashMap<>(originals);
        merged.put(TARGET, merge(classes.get(TARGET), mixinBytes));
        TransformationPlan plan = prepared.analyze(merged);
        System.out.println("callSites=" + plan.callSiteCount());
        Map<String, byte[]> transformed = plan.apply();
        System.out.println("transformed=" + transformed.size());

        Map<String, byte[]> replaced = new LinkedHashMap<>(entries);
        for (var entry : transformed.entrySet()) {
            replaced.put(entry.getKey() + ".class", entry.getValue());
        }
        writeJar(output, replaced);
        System.out.println("written " + output);
    }

    /** Class loader over every Gradle-cached jar, for hierarchy queries. */
    private static ClassLoader resourcesLoader() throws Exception {
        java.util.List<java.net.URL> urls = new java.util.ArrayList<>();
        String home = System.getProperty("user.home");
        java.nio.file.Path root = java.nio.file.Path.of(home, ".gradle", "caches", "modules-2", "files-2.1");
        if (java.nio.file.Files.isDirectory(root)) {
            try (var stream = java.nio.file.Files.walk(root)) {
                stream.filter(path -> path.toString().endsWith(".jar"))
                        .forEach(path -> {
                            try {
                                urls.add(path.toUri().toURL());
                            } catch (Exception ignored) {
                            }
                        });
            }
        }
        System.out.println("resourceJars=" + urls.size());
        return new java.net.URLClassLoader(urls.toArray(java.net.URL[]::new),
                ClassLoader.getPlatformClassLoader());
    }

    private static byte[] normalizeOwners(byte[] bytes, java.util.Set<String> subclasses) {
        ClassNode node = read(bytes);
        boolean[] changed = {false};
        for (MethodNode method : node.methods) {
            for (var insn : method.instructions) {
                if (insn instanceof org.objectweb.asm.tree.MethodInsnNode call
                        && isGetter(call.name) && "()I".equals(call.desc)
                        && subclasses.contains(call.owner) && !TARGET.equals(call.owner)) {
                    call.owner = TARGET;
                    changed[0] = true;
                }
            }
        }
        return changed[0] ? write(node) : bytes;
    }

    private static boolean isGetter(String name) {
        return "getX".equals(name) || "getY".equals(name) || "getZ".equals(name);
    }

    private static org.objectweb.asm.Handle bridgeFor(org.objectweb.asm.Handle handle) {
        if (!TARGET.equals(handle.getOwner()) || !isGetter(handle.getName())
                || !"()I".equals(handle.getDesc())) {
            return null;
        }
        String axis = handle.getName().substring(3);
        return new org.objectweb.asm.Handle(Opcodes.H_INVOKESTATIC, TARGET,
                "farlands$get" + axis + "Int", "(L" + TARGET + ";)I", false);
    }

    /** Rewrites Vec3i::getX/getY/getZ method handles to the int-returning bridges. */
    private static byte[] rewriteHandles(byte[] bytes) {
        ClassNode node = read(bytes);
        boolean[] changed = {false};
        for (MethodNode method : node.methods) {
            for (var insn : method.instructions) {
                if (insn instanceof org.objectweb.asm.tree.LdcInsnNode ldc
                        && ldc.cst instanceof org.objectweb.asm.Handle handle) {
                    org.objectweb.asm.Handle replacement = bridgeFor(handle);
                    if (replacement != null) {
                        ldc.cst = replacement;
                        changed[0] = true;
                    }
                } else if (insn instanceof org.objectweb.asm.tree.InvokeDynamicInsnNode indy) {
                    for (int i = 0; i < indy.bsmArgs.length; i++) {
                        if (indy.bsmArgs[i] instanceof org.objectweb.asm.Handle handle) {
                            org.objectweb.asm.Handle replacement = bridgeFor(handle);
                            if (replacement != null) {
                                indy.bsmArgs[i] = replacement;
                                changed[0] = true;
                            }
                        }
                    }
                }
            }
        }
        return changed[0] ? write(node) : bytes;
    }

    private static byte[] addBridge(byte[] targetBytes) {
        ClassNode node = read(targetBytes);
        for (String axis : List.of("X", "Y", "Z")) {
            String name = "farlands$get" + axis + "Int";
            if (node.methods.stream().anyMatch(m -> name.equals(m.name))) {
                continue;
            }
            MethodNode bridge = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                    name, "(L" + TARGET + ";)I", null, null);
            bridge.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            bridge.instructions.add(new org.objectweb.asm.tree.MethodInsnNode(Opcodes.INVOKEVIRTUAL,
                    TARGET, "getLong" + axis, "()J", false));
            bridge.instructions.add(new InsnNode(Opcodes.L2I));
            bridge.instructions.add(new InsnNode(Opcodes.IRETURN));
            bridge.maxStack = 2;
            bridge.maxLocals = 1;
            node.methods.add(bridge);
        }
        return write(node);
    }

    private static boolean referencesGetX(byte[] bytes) {
        try {
            ClassReader reader = new ClassReader(bytes);
            boolean[] found = {false};
            reader.accept(new org.objectweb.asm.ClassVisitor(Opcodes.ASM9) {
                @Override
                public org.objectweb.asm.MethodVisitor visitMethod(int access, String name, String descriptor,
                        String signature, String[] exceptions) {
                    return new org.objectweb.asm.MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String name, String descriptor,
                                boolean isInterface) {
                            if (TARGET.equals(owner) && name.equals("getX") && descriptor.equals("()I")) {
                                found[0] = true;
                            }
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            return found[0];
        } catch (RuntimeException failure) {
            return false;
        }
    }

    private static byte[] merge(byte[] targetBytes, byte[] mixinBytes) {
        ClassNode target = read(targetBytes);
        ClassNode mixin = read(mixinBytes);
        for (MethodNode implementation : mixin.methods.stream()
                .filter(TypedJarTransform::hasTyped).toList()) {
            MethodNode copy = new MethodNode(Opcodes.ACC_PUBLIC, implementation.name,
                    implementation.desc, null, null);
            implementation.accept(copy);
            copy.access = Opcodes.ACC_PUBLIC;
            target.methods.add(copy);
        }
        ClassWriter writer = new SafeWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        target.accept(writer);
        return writer.toByteArray();
    }

    private static boolean hasTyped(MethodNode method) {
        if (method.visibleAnnotations == null) {
            return false;
        }
        for (AnnotationNode annotation : method.visibleAnnotations) {
            if (TYPED.equals(annotation.desc)) {
                return true;
            }
        }
        return false;
    }

    private static ClassNode read(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        return node;
    }

    private static ClassLoader RESOURCES;

    private static final class SafeWriter extends ClassWriter {
        SafeWriter(int flags) {
            super(flags);
        }

        @Override
        protected String getCommonSuperClass(String first, String second) {
            try {
                Class<?> a = Class.forName(first.replace('/', '.'), false, RESOURCES);
                Class<?> b = Class.forName(second.replace('/', '.'), false, RESOURCES);
                if (a.isAssignableFrom(b)) {
                    return first;
                }
                if (b.isAssignableFrom(a)) {
                    return second;
                }
                if (a.isInterface() || b.isInterface()) {
                    return "java/lang/Object";
                }
                do {
                    a = a.getSuperclass();
                } while (!a.isAssignableFrom(b));
                return a.getName().replace('.', '/');
            } catch (Throwable failure) {
                return "java/lang/Object";
            }
        }
    }

    private static byte[] write(ClassNode node) {
        ClassWriter writer = new SafeWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static Map<String, byte[]> readJar(Path jar) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(Files.newInputStream(jar))) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                if (entry.isDirectory()) {
                    continue;
                }
                entries.put(entry.getName(), readAll(in));
            }
        }
        return entries;
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) >= 0) {
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    private static void writeJar(Path jar, Map<String, byte[]> entries) throws IOException {
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
            for (var entry : entries.entrySet()) {
                out.putNextEntry(new ZipEntry(entry.getKey()));
                out.write(entry.getValue());
                out.closeEntry();
            }
        }
    }
}
