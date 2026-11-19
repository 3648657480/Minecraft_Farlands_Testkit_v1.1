package com.farlands.g1.cli;

import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Audits hard-coded coordinate-bound constants in a Minecraft jar.
 *
 * <p>Usage: {@code java -cp patcher-cli.jar com.farlands.g1.cli.ConstantAudit <jar>}</p>
 *
 * <p>Prints, for every watched constant, the total hit count and the top
 * class#method locations. This drives batch patches of the int/SectionPos
 * domain walls instead of one-at-a-time guessing.</p>
 */
public final class ConstantAudit {

    private static final long[] WATCHED = {
        30_000_000L, -30_000_000L,
        20_000_000L,
        2_097_061L,
        2_097_152L,      // 2^21
        4_194_304L,      // 2^22
        8_388_608L,      // 2^23
        16_777_216L,     // 2^24
        33_554_432L,     // 2^25
        67_108_864L,     // 2^26
        134_217_728L,    // 2^27
        268_435_456L,    // 2^28
        1_073_741_824L,  // 2^30
        18_750_000L,     // 30M / 1.6
        1_875_000L,
    };

    private ConstantAudit() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            System.err.println("usage: ConstantAudit <minecraft.jar>");
            System.exit(2);
        }
        Path jar = Path.of(args[0]).toAbsolutePath();
        Map<Long, Map<String, Integer>> hits = new LinkedHashMap<>();
        for (long value : WATCHED) {
            hits.put(value, new LinkedHashMap<>());
        }

        try (FileSystem fs = FileSystems.newFileSystem(jar)) {
            try (Stream<Path> stream = Files.walk(fs.getPath("/"))) {
                stream.filter(p -> p.toString().endsWith(".class")).forEach(p -> {
                    try {
                        scan(p, hits);
                    } catch (Throwable ignored) {
                        // skip unreadable class
                    }
                });
            }
        }

        for (long value : WATCHED) {
            Map<String, Integer> locations = hits.get(value);
            int total = locations.values().stream().mapToInt(Integer::intValue).sum();
            if (total == 0) {
                continue;
            }
            System.out.println("=== CONST " + value + " hits=" + total + " classes=" + locations.size());
            locations.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(25)
                .forEach(e -> System.out.println("    " + e.getValue() + "x " + e.getKey()));
        }
    }

    private static void scan(Path path, Map<Long, Map<String, Integer>> hits) throws Exception {
        byte[] bytes;
        bytes = Files.readAllBytes(path);
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions) {
                Long value = constantOf(insn);
                if (value == null) {
                    continue;
                }
                Map<String, Integer> locations = hits.get(value);
                if (locations == null) {
                    continue;
                }
                String where = node.name + "#" + method.name + method.desc;
                locations.merge(where, 1, Integer::sum);
            }
        }
    }

    private static Long constantOf(AbstractInsnNode insn) {
        if (insn instanceof LdcInsnNode ldc) {
            if (ldc.cst instanceof Integer i) {
                return i.longValue();
            }
            if (ldc.cst instanceof Long l) {
                return l;
            }
        }
        if (insn instanceof IntInsnNode intInsn) {
            int op = intInsn.getOpcode();
            if (op == Opcodes.BIPUSH || op == Opcodes.SIPUSH) {
                return (long) intInsn.operand;
            }
        }
        return null;
    }

    private static List<Map.Entry<String, Integer>> sorted(Map<String, Integer> map) {
        List<Map.Entry<String, Integer>> list = new ArrayList<>(map.entrySet());
        list.sort(Comparator.<Map.Entry<String, Integer>>comparingInt(Map.Entry::getValue).reversed());
        return list;
    }
}
