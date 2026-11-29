package tools.typed;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Counts call sites that depend on the packed long identity of SectionPos and
 * ChunkPos, so a key-widening migration can be scoped before touching code.
 *
 * <p>Usage: CountRefs game.jar</p>
 */
public final class CountRefs {

    private static final Map<String, Integer> COUNTS = new TreeMap<>();
    private static final Map<String, Integer> CLASSES = new TreeMap<>();

    public static void main(String[] args) throws Exception {
        try (ZipFile zip = new ZipFile(args[0])) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (!entry.getName().endsWith(".class")) {
                    continue;
                }
                try (InputStream in = zip.getInputStream(entry)) {
                    new ClassReader(in).accept(new Visitor(entry.getName()), 0);
                }
            }
        }
        COUNTS.forEach((key, count) -> System.out.printf("%-48s %5d  classes=%d%n", key, count, CLASSES.getOrDefault(key, 0)));
    }

    private static void hit(String key, String owner) {
        COUNTS.merge(key, 1, Integer::sum);
        CLASSES.merge(key + "|" + owner, 1, Integer::sum);
    }

    private static final class Visitor extends ClassVisitor {
        private String owner;

        Visitor(String name) {
            super(Opcodes.ASM9);
            this.owner = name.substring(0, name.length() - 6);
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] exceptions) {
            return new MethodVisitor(Opcodes.ASM9) {
                @Override
                public void visitMethodInsn(int op, String o, String n, String d, boolean itf) {
                    if (o.equals("net/minecraft/core/SectionPos")) {
                        hit("SectionPos." + n + d, owner);
                    } else if (o.equals("net/minecraft/world/level/ChunkPos")) {
                        hit("ChunkPos." + n + d, owner);
                    }
                }

                @Override
                public void visitFieldInsn(int op, String o, String n, String d) {
                    if (o.equals("net/minecraft/core/SectionPos")) {
                        hit("FIELD SectionPos." + n, owner);
                    } else if (o.equals("net/minecraft/world/level/ChunkPos")) {
                        hit("FIELD ChunkPos." + n, owner);
                    }
                }
            };
        }
    }
}
