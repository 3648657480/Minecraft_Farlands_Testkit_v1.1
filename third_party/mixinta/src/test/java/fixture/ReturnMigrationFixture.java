package fixture;

import love.crysh.mixinta.analysis.PreparedOverwrites;
import love.crysh.mixinta.analysis.TransformationPlan;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicVerifier;

import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** Minimal end-to-end fixture for MixinTA return-type migration. */
public final class ReturnMigrationFixture {

    private static final String TARGET = "fixture/Target";
    private static final String CALLER = "fixture/Caller";
    private static final String MIXIN = "fixture/TargetMixin";

    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("mixinta-fixture");
        Map<String, String> sources = new LinkedHashMap<>();
        sources.put("fixture.Target", """
                package fixture;
                public class Target {
                    private final int x;
                    public Target(int x) { this.x = x; }
                    public final int getX() { return x; }
                }
                """);
        sources.put("fixture.Caller", """
                package fixture;
                public class Caller {
                    public static int run(Target t) { int v = t.getX(); return v + 1; }
                    public static long runLong(Target t) { long v = t.getX(); return v + 1L; }
                }
                """);
        sources.put("fixture.TargetMixin", """
                package fixture;
                import love.crysh.mixinta.anno.TypedOverwrite;
                @org.spongepowered.asm.mixin.Mixin(Target.class)
                public class TargetMixin {
                    @TypedOverwrite(method = "getX()I")
                    public long getX() { return 7L; }
                }
                """);
        compile(dir, sources);

        Map<String, byte[]> originals = new LinkedHashMap<>();
        originals.put(TARGET, Files.readAllBytes(dir.resolve("fixture/Target.class")));
        originals.put(CALLER, Files.readAllBytes(dir.resolve("fixture/Caller.class")));
        byte[] mixinBytes = Files.readAllBytes(dir.resolve("fixture/TargetMixin.class"));

        PreparedOverwrites prepared = new love.crysh.mixinta.analysis.TypedOverwriteAnalyzer(
                ReturnMigrationFixture.class.getClassLoader()).prepare(originals, Map.of(MIXIN, mixinBytes));

        Map<String, byte[]> merged = new LinkedHashMap<>(originals);
        merged.put(TARGET, merge(TARGET, originals.get(TARGET), mixinBytes));
        TransformationPlan plan = prepared.analyze(merged);
        Map<String, byte[]> output = plan.apply();

        verify(TARGET, output.get(TARGET));
        verify(CALLER, output.get(CALLER));

        ClassNode targetNode = read(output.get(TARGET));
        boolean hasLongGetter = targetNode.methods.stream()
                .anyMatch(m -> m.name.equals("getX") && m.desc.equals("()J"));
        boolean hasIntGetter = targetNode.methods.stream()
                .anyMatch(m -> m.name.equals("getX") && m.desc.equals("()I"));
        if (!hasLongGetter || hasIntGetter) {
            throw new AssertionError("target descriptor not migrated: long=" + hasLongGetter + " int=" + hasIntGetter);
        }
        ClassNode callerNode = read(output.get(CALLER));
        MethodNode run = callerNode.methods.stream().filter(m -> m.name.equals("run")).findFirst().orElseThrow();
        boolean invokedLong = false;
        int narrows = 0;
        for (AbstractInsnNode insn : run.instructions) {
            if (insn instanceof MethodInsnNode call && call.name.equals("getX")) {
                invokedLong = call.desc.equals("()J");
            }
            if (insn.getOpcode() == Opcodes.L2I) {
                narrows++;
            }
        }
        if (!invokedLong || narrows != 1) {
            throw new AssertionError("call site not adapted: long=" + invokedLong + " l2i=" + narrows);
        }

        MapClassLoader loader = new MapClassLoader(output, ReturnMigrationFixture.class.getClassLoader());
        Class<?> target = loader.loadClass("fixture.Target");
        Class<?> caller = loader.loadClass("fixture.Caller");
        Object instance = target.getConstructor(int.class).newInstance(41);
        Method runMethod = caller.getMethod("run", target);
        Object result = runMethod.invoke(null, instance);
        if (!Integer.valueOf(8).equals(result)) {
            throw new AssertionError("unexpected run result: " + result);
        }
        System.out.println("FIXTURE_OK narrows=" + narrows + " result=" + result);
    }

    private static void compile(Path dir, Map<String, String> sources) throws Exception {
        Path src = dir.resolve("src");
        Files.createDirectories(src);
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        for (var entry : sources.entrySet()) {
            Path file = src.resolve(entry.getKey().replace('.', '/') + ".java");
            Files.createDirectories(file.getParent());
            Files.writeString(file, entry.getValue());
        }
        String classpath = System.getProperty("java.class.path") + java.io.File.pathSeparator + dir;
        for (var entry : sources.entrySet()) {
            Path file = src.resolve(entry.getKey().replace('.', '/') + ".java");
            int code = compiler.run(null, null, null, "-nowarn", "-proc:none",
                    "-cp", classpath, "-d", dir.toString(), file.toString());
            if (code != 0) {
                throw new IllegalStateException("compile failed: " + entry.getKey());
            }
        }
    }

    private static byte[] merge(String targetName, byte[] targetBytes, byte[] mixinBytes) {
        ClassNode target = read(targetBytes);
        ClassNode mixin = read(mixinBytes);
        MethodNode implementation = mixin.methods.stream()
                .filter(m -> hasTypedOverwrite(m))
                .findFirst().orElseThrow();
        MethodNode copy = new MethodNode(Opcodes.ASM9, implementation.access, implementation.name,
                implementation.desc, implementation.signature, implementation.exceptions.toArray(String[]::new));
        implementation.accept(copy);
        copy.access = (copy.access & ~Opcodes.ACC_PRIVATE) | Opcodes.ACC_PUBLIC;
        target.methods.add(copy);
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        target.accept(writer);
        return writer.toByteArray();
    }

    private static boolean hasTypedOverwrite(MethodNode method) {
        if (method.visibleAnnotations == null) {
            return false;
        }
        for (AnnotationNode annotation : method.visibleAnnotations) {
            if (annotation.desc.equals("Llove/crysh/mixinta/anno/TypedOverwrite;")) {
                return true;
            }
        }
        return false;
    }

    private static void verify(String name, byte[] bytes) throws Exception {
        ClassNode node = read(bytes);
        for (MethodNode method : node.methods) {
            if ((method.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) == 0) {
                new Analyzer<>(new BasicVerifier()).analyze(name, method);
            }
        }
    }

    private static ClassNode read(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        return node;
    }

    private static final class MapClassLoader extends ClassLoader {
        private final Map<String, byte[]> classes;

        MapClassLoader(Map<String, byte[]> classes, ClassLoader parent) {
            super(parent);
            this.classes = classes;
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            byte[] bytes = classes.get(name.replace('.', '/'));
            if (bytes == null) {
                throw new ClassNotFoundException(name);
            }
            return defineClass(name, bytes, 0, bytes.length);
        }
    }
}
