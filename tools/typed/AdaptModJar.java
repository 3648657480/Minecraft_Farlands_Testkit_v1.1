package tools.typed;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Adapts a mod jar to the typed game jar: every {@code ()I} getter call on the
 * migrated owners becomes a {@code ()J} call followed by {@code L2I}. Method
 * handles are redirected to the int-returning bridges the typed jar provides.
 *
 * <p>Usage: AdaptModJar mod.jar out.jar</p>
 */
public final class AdaptModJar {

    private static final Set<String> VEC_OWNERS = Set.of(
            "net/minecraft/core/Vec3i",
            "net/minecraft/core/BlockPos",
            "net/minecraft/core/BlockPos$MutableBlockPos");
    private static final Set<String> VEC_GETTERS = Set.of("getX", "getY", "getZ");
    private static final String CHUNK_POS = "net/minecraft/world/level/ChunkPos";
    private static final java.util.Set<String> CHUNK_BLOCK_GETTERS = java.util.Set.of(
            "getMinBlockX", "getMaxBlockX", "getMinBlockZ", "getMaxBlockZ");

    public static void main(String[] args) throws Exception {
        Path input = Path.of(args[0]);
        Path output = Path.of(args[1]);
        Map<String, byte[]> entries = readJar(input);
        int calls = 0;
        int handles = 0;
        for (var entry : entries.entrySet()) {
            if (!entry.getKey().endsWith(".class")) {
                continue;
            }
            byte[] bytes = adapt(entry.getValue());
            if (bytes != entry.getValue()) {
                entries.put(entry.getKey(), bytes);
            }
        }
        writeJar(output, entries);
        System.out.println("adapted " + output);
    }

    private static byte[] adapt(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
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
                } else if (insn instanceof MethodInsnNode call && "()I".equals(call.desc)) {
                    if (VEC_OWNERS.contains(call.owner) && VEC_GETTERS.contains(call.name)) {
                        call.owner = "net/minecraft/core/Vec3i";
                        call.desc = "()J";
                        method.instructions.insert(call, new InsnNode(Opcodes.L2I));
                        changed[0] = true;
                    } else if (CHUNK_POS.equals(call.owner)
                            && (call.name.equals("x") || call.name.equals("z")
                                || CHUNK_BLOCK_GETTERS.contains(call.name))) {
                        call.desc = "()J";
                        method.instructions.insert(call, new InsnNode(Opcodes.L2I));
                        changed[0] = true;
                    }
                }
            }
        }
        if (!changed[0]) {
            return bytes;
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS) {
            @Override
            protected String getCommonSuperClass(String first, String second) {
                return "java/lang/Object";
            }
        };
        node.accept(writer);
        return writer.toByteArray();
    }

    private static org.objectweb.asm.Handle bridgeFor(org.objectweb.asm.Handle handle) {
        if (!"()I".equals(handle.getDesc())) {
            return null;
        }
        if (VEC_OWNERS.contains(handle.getOwner()) && VEC_GETTERS.contains(handle.getName())) {
            return new org.objectweb.asm.Handle(Opcodes.H_INVOKESTATIC, "net/minecraft/core/Vec3i",
                    "farlands$" + handle.getName() + "Int", "(Lnet/minecraft/core/Vec3i;)I", false);
        }
        if (CHUNK_POS.equals(handle.getOwner())
                && (handle.getName().equals("x") || handle.getName().equals("z")
                    || CHUNK_BLOCK_GETTERS.contains(handle.getName()))) {
            return new org.objectweb.asm.Handle(Opcodes.H_INVOKESTATIC, CHUNK_POS,
                    "farlands$" + handle.getName() + "Int", "(L" + CHUNK_POS + ";)I", false);
        }
        return null;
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
