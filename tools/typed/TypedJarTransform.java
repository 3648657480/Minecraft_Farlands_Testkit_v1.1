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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Build-time typed migration over a jar: widens the listed getters to long and
 * rewrites every call site, adding narrowing conversions where the caller still
 * expects an int. No runtime agent or Mixin plugin is involved.
 *
 * <p>Usage: TypedJarTransform in.jar out.jar [reference.jar] or TypedJarTransform --density-only in.jar out.jar</p>
 */
public final class TypedJarTransform {

    /**
     * owner, method, long accessor on the owner, int bridge added for method handles.
     * {@code shift < 0} means "return accessor()" unchanged; otherwise the accessor
     * result is shifted left by {@code shift} and {@code addend} is added.
     */
    private record Spec(String owner, String method, String accessor, String bridge, int shift, long addend) {
        Spec(String owner, String method, String accessor, String bridge) {
            this(owner, method, accessor, bridge, -1, 0L);
        }
    }

    private static final List<Spec> SPECS = List.of(
            new Spec("net/minecraft/core/Vec3i", "getX", "getLongX", "farlands$getXInt"),
            new Spec("net/minecraft/core/Vec3i", "getY", "getLongY", "farlands$getYInt"),
            new Spec("net/minecraft/core/Vec3i", "getZ", "getLongZ", "farlands$getZInt"),
            new Spec("net/minecraft/world/level/ChunkPos", "x", "xLong", "farlands$xInt"),
            new Spec("net/minecraft/world/level/ChunkPos", "z", "zLong", "farlands$zInt"),
            new Spec("net/minecraft/world/level/ChunkPos", "getMinBlockX", "xLong", "farlands$getMinBlockXInt", 4, 0L),
            new Spec("net/minecraft/world/level/ChunkPos", "getMaxBlockX", "xLong", "farlands$getMaxBlockXInt", 4, 15L),
            new Spec("net/minecraft/world/level/ChunkPos", "getMinBlockZ", "zLong", "farlands$getMinBlockZInt", 4, 0L),
            new Spec("net/minecraft/world/level/ChunkPos", "getMaxBlockZ", "zLong", "farlands$getMaxBlockZInt", 4, 15L));

    private static final String TYPED = "Llove/crysh/mixinta/anno/TypedOverwrite;";
    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";

    private static ClassLoader resources;

    public static void main(String[] args) throws Exception {
        if (args[0].equals("--density-only")) {
            Path input = Path.of(args[1]);
            Map<String, byte[]> entries = readJar(input);
            migrateDensity(input, entries, TypedJarTransform.class.getClassLoader());
            writeJar(Path.of(args[2]), entries);
            return;
        }
        Path input = Path.of(args[0]);
        Path output = Path.of(args[1]);
        resources = resourcesLoader();

        Map<String, byte[]> entries = readJar(input);
        Map<String, byte[]> classes = new LinkedHashMap<>();
        for (var entry : entries.entrySet()) {
            if (entry.getKey().endsWith(".class")) {
                String name = entry.getKey().substring(0, entry.getKey().length() - 6);
                classes.put(name, rewriteHandles(entry.getValue()));
            }
        }
        Set<String> writable = new LinkedHashSet<>(classes.keySet());
        if (args.length > 2) {
            Map<String, byte[]> reference = readJar(Path.of(args[2]));
            for (var entry : reference.entrySet()) {
                if (entry.getKey().endsWith(".class")) {
                    String name = entry.getKey().substring(0, entry.getKey().length() - 6);
                    classes.putIfAbsent(name, entry.getValue());
                }
            }
        }
        System.out.println("classes=" + classes.size() + " writable=" + writable.size());

        Map<String, Set<String>> owners = new LinkedHashMap<>();
        for (Spec spec : SPECS) {
            owners.computeIfAbsent(spec.owner(), ignored -> new LinkedHashSet<>()).add(spec.owner());
        }
        Map<String, Set<String>> callOwners = new LinkedHashMap<>();
        for (Spec spec : SPECS) {
            callOwners.put(spec.owner(), subclasses(classes, spec.owner()));
        }
        for (var entry : classes.entrySet()) {
            byte[] normalized = normalizeOwners(entry.getValue(), callOwners);
            if (normalized != entry.getValue()) {
                classes.put(entry.getKey(), normalized);
            }
        }

        Map<String, byte[]> mixins = new LinkedHashMap<>();
        for (String owner : owners.keySet()) {
            byte[] mixin = syntheticMixin(owner);
            mixins.put(mixinName(owner), mixin);
        }
        PreparedOverwrites prepared = new love.crysh.mixinta.analysis.TypedOverwriteAnalyzer(resources)
                .prepare(classes, mixins);

        Map<String, byte[]> merged = new LinkedHashMap<>(classes);
        for (String owner : owners.keySet()) {
            byte[] bytes = merged.get(owner);
            if (bytes == null) {
                throw new IllegalStateException("missing target class: " + owner);
            }
            merged.put(owner, addBridges(merge(bytes, mixins.get(mixinName(owner))), owner));
        }
        TransformationPlan plan = prepared.analyze(merged);
        System.out.println("callSites=" + plan.callSiteCount());
        Map<String, byte[]> transformed = plan.apply();
        System.out.println("transformed=" + transformed.size());

        Map<String, byte[]> replaced = new LinkedHashMap<>(entries);
        for (var entry : transformed.entrySet()) {
            if (writable.contains(entry.getKey())) {
                replaced.put(entry.getKey() + ".class", entry.getValue());
            }
        }
        migrateDensity(input, replaced, resources);
        writeJar(output, replaced);
        System.out.println("written " + output);
    }

    private static void migrateDensity(Path input, Map<String, byte[]> entries, ClassLoader parent)
            throws IOException {
        Map<String, byte[]> densityInput = new LinkedHashMap<>();
        entries.forEach((name, bytes) -> {
            if (name.endsWith(".class")) densityInput.put(name.substring(0, name.length() - 6), bytes);
        });
        try (var loader = new java.net.URLClassLoader(new java.net.URL[]{input.toUri().toURL()}, parent)) {
            DensityParameters.Result density = DensityParameters.transform(densityInput, loader);
            System.out.printf("sampleValue transformed=%d rejected=%d%n", density.succeeded(), density.rejected());
            if (density.failedClasses() != 0) {
                throw new IllegalStateException("density parameter migration rejected classes");
            }
            density.classes().forEach((name, bytes) -> entries.put(name + ".class", bytes));
        }
    }

    private static String simpleName(String owner) {
        return owner.substring(owner.lastIndexOf('/') + 1).replace('$', '_');
    }

    private static String mixinName(String owner) {
        return "typed/" + simpleName(owner) + "GetterMixin";
    }

    private static byte[] syntheticMixin(String owner) {
        ClassNode mixin = new ClassNode();
        mixin.version = Opcodes.V25;
        mixin.access = Opcodes.ACC_PUBLIC;
        mixin.name = mixinName(owner);
        mixin.superName = "java/lang/Object";
        AnnotationNode mixinAnnotation = new AnnotationNode(MIXIN);
        mixinAnnotation.values = List.of("value",
                List.of(org.objectweb.asm.Type.getType("L" + owner + ";")));
        mixin.visibleAnnotations = new ArrayList<>(List.of(mixinAnnotation));
        for (Spec spec : SPECS) {
            if (!spec.owner().equals(owner)) {
                continue;
            }
            MethodNode getter = new MethodNode(Opcodes.ACC_PUBLIC, spec.method(), "()J", null, null);
            AnnotationNode typed = new AnnotationNode(TYPED);
            typed.values = List.of("method", spec.method() + "()I");
            getter.visibleAnnotations = new ArrayList<>(List.of(typed));
            InsnList body = getter.instructions;
            emitLong(body, spec);
            body.add(new InsnNode(Opcodes.LRETURN));
            getter.maxStack = 4;
            getter.maxLocals = 1;
            mixin.methods.add(getter);
        }
        return write(mixin);
    }

    private static Set<String> subclasses(Map<String, byte[]> classes, String root) {
        Set<String> result = new LinkedHashSet<>();
        result.add(root);
        boolean grew = true;
        while (grew) {
            grew = false;
            for (var entry : classes.entrySet()) {
                if (result.contains(entry.getKey())) {
                    continue;
                }
                ClassNode node = read(entry.getValue());
                if (node.superName != null && result.contains(node.superName)) {
                    result.add(entry.getKey());
                    grew = true;
                }
            }
        }
        return result;
    }

    private static byte[] normalizeOwners(byte[] bytes, Map<String, Set<String>> callOwners) {
        ClassNode node = read(bytes);
        boolean[] changed = {false};
        for (MethodNode method : node.methods) {
            for (var insn : method.instructions) {
                if (!(insn instanceof org.objectweb.asm.tree.MethodInsnNode call)
                        || !"()I".equals(call.desc)) {
                    continue;
                }
                for (var entry : callOwners.entrySet()) {
                    if (!entry.getValue().contains(call.owner)) {
                        continue;
                    }
                    for (Spec spec : SPECS) {
                        if (spec.owner().equals(entry.getKey()) && spec.method().equals(call.name)
                                && !spec.owner().equals(call.owner)) {
                            call.owner = spec.owner();
                            changed[0] = true;
                        }
                    }
                }
            }
        }
        return changed[0] ? write(node) : bytes;
    }

    private static org.objectweb.asm.Handle bridgeFor(org.objectweb.asm.Handle handle) {
        if (!"()I".equals(handle.getDesc())) {
            return null;
        }
        for (Spec spec : SPECS) {
            if (spec.owner().equals(handle.getOwner()) && spec.method().equals(handle.getName())) {
                return new org.objectweb.asm.Handle(Opcodes.H_INVOKESTATIC, spec.owner(), spec.bridge(),
                        "(L" + spec.owner() + ";)I", false);
            }
        }
        return null;
    }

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
        return write(target);
    }

    private static byte[] addBridges(byte[] targetBytes, String owner) {
        ClassNode node = read(targetBytes);
        for (Spec spec : SPECS) {
            if (!spec.owner().equals(owner)) {
                continue;
            }
            if (node.methods.stream().anyMatch(m -> spec.bridge().equals(m.name))) {
                continue;
            }
            MethodNode bridge = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
                    spec.bridge(), "(L" + owner + ";)I", null, null);
            emitLong(bridge.instructions, spec);
            bridge.instructions.add(new InsnNode(Opcodes.L2I));
            bridge.instructions.add(new InsnNode(Opcodes.IRETURN));
            bridge.maxStack = 4;
            bridge.maxLocals = 1;
            node.methods.add(bridge);
        }
        return write(node);
    }

    /** Emits "this.accessor()", optionally shifted left and offset by a constant. */
    private static void emitLong(InsnList body, Spec spec) {
        body.add(new VarInsnNode(Opcodes.ALOAD, 0));
        body.add(new org.objectweb.asm.tree.MethodInsnNode(Opcodes.INVOKEVIRTUAL, spec.owner(),
                spec.accessor(), "()J", false));
        if (spec.shift() >= 0) {
            body.add(new org.objectweb.asm.tree.LdcInsnNode(spec.shift()));
            body.add(new InsnNode(Opcodes.LSHL));
            if (spec.addend() != 0L) {
                body.add(new org.objectweb.asm.tree.LdcInsnNode(spec.addend()));
                body.add(new InsnNode(Opcodes.LADD));
            }
        }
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

    private static final class SafeWriter extends ClassWriter {
        SafeWriter(int flags) {
            super(flags);
        }

        @Override
        protected String getCommonSuperClass(String first, String second) {
            try {
                Class<?> a = Class.forName(first.replace('/', '.'), false, resources);
                Class<?> b = Class.forName(second.replace('/', '.'), false, resources);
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

    private static ClassLoader resourcesLoader() throws Exception {
        List<java.net.URL> urls = new ArrayList<>();
        String home = System.getProperty("user.home");
        Path root = Path.of(home, ".gradle", "caches", "modules-2", "files-2.1");
        if (Files.isDirectory(root)) {
            try (var stream = Files.walk(root)) {
                stream.filter(path -> path.toString().endsWith(".jar")).forEach(path -> {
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

    private static Map<String, byte[]> readJar(Path jar) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(Files.newInputStream(jar))) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                if (!entry.isDirectory()) {
                    entries.put(entry.getName(), readAll(in));
                }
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
