package tools.typed;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.InputStream;
import java.util.Enumeration;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Counts density-stack call sites that carry block coordinates, to size the
 * wide-sampling migration before touching signatures.
 *
 * <p>Usage: CountDensity game.jar</p>
 */
public final class CountDensity {

    private static final Map<String, Integer> COUNTS = new TreeMap<>();

    public static void main(String[] args) throws Exception {
        try (ZipFile zip = new ZipFile(args[0])) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (!entry.getName().endsWith(".class")) {
                    continue;
                }
                try (InputStream in = zip.getInputStream(entry)) {
                    new ClassReader(in).accept(new Visitor(), 0);
                }
            }
        }
        int total = 0;
        for (var e : COUNTS.entrySet()) {
            System.out.printf("%-72s %5d%n", e.getKey(), e.getValue());
            total += e.getValue();
        }
        System.out.println("TOTAL " + total);
    }

    private static void hit(String key) {
        COUNTS.merge(key, 1, Integer::sum);
    }

    private static final class Visitor extends ClassVisitor {
        Visitor() {
            super(Opcodes.ASM9);
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] exceptions) {
            return new MethodVisitor(Opcodes.ASM9) {
                @Override
                public void visitMethodInsn(int op, String o, String n, String d, boolean itf) {
                    if (!o.startsWith("net/minecraft/world/level/levelgen/densityfunction/")
                            && !o.equals("net/minecraft/world/level/levelgen/NoiseChunk")
                            && !o.equals("net/minecraft/world/level/levelgen/Aquifer")) {
                        return;
                    }
                    if (n.equals("sampleValue") || n.equals("sampleVolume") || n.equals("get")
                            || n.equals("indexOfBlock") || n.equals("blockX") || n.equals("blockZ")) {
                        hit(o.substring(o.lastIndexOf('/') + 1) + "." + n + d);
                    }
                }

                @Override
                public void visitTypeInsn(int op, String type) {
                    if (type.equals("net/minecraft/world/level/levelgen/densityfunction/DensityVolume")) {
                        hit("NEW DensityVolume");
                    }
                }
            };
        }
    }
}
