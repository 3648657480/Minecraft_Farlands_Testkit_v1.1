package tools.typed;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Counts remaining getX()I / getX()J invocations and getX method declarations. */
public final class ScanRefs {
    public static void main(String[] args) throws Exception {
        int oldCalls = 0;
        int newCalls = 0;
        int declInt = 0;
        int declLong = 0;
        int bridge = 0;
        try (ZipInputStream in = new ZipInputStream(Files.newInputStream(Path.of(args[0])))) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                if (!entry.getName().endsWith(".class")) {
                    continue;
                }
                byte[] bytes = in.readAllBytes();
                ClassReader reader = new ClassReader(bytes);
                String[] name = {entry.getName()};
                int[] counts = new int[4];
                reader.accept(new ClassVisitor(Opcodes.ASM9) {
                    @Override
                    public MethodVisitor visitMethod(int access, String methodName, String descriptor,
                            String signature, String[] exceptions) {
                        if (methodName.startsWith("get") && descriptor.equals("()I") && name[0].contains("core")) {
                            counts[2]++;
                        }
                        if (methodName.startsWith("get") && descriptor.equals("()J") && name[0].contains("core")) {
                            counts[3]++;
                        }
                        if (methodName.equals("farlands$getXInt")) {
                            counts[3] += 0;
                        }
                        return new MethodVisitor(Opcodes.ASM9) {
                            @Override
                            public void visitMethodInsn(int opcode, String owner, String n, String d,
                                    boolean isInterface) {
                                boolean vec = owner.equals("net/minecraft/core/Vec3i") || owner.equals("net/minecraft/core/BlockPos") || owner.equals("net/minecraft/core/BlockPos$MutableBlockPos") || owner.equals("net/minecraft/core/SectionPos");
                                boolean chunk = owner.equals("net/minecraft/world/level/ChunkPos") && (n.equals("x") || n.equals("z"));
                                if ((vec && (n.equals("getX") || n.equals("getY") || n.equals("getZ")) || chunk) && d.equals("()I")) {
                                    counts[0]++;
                                } else if ((vec && (n.equals("getX") || n.equals("getY") || n.equals("getZ")) || chunk) && d.equals("()J")) {
                                    counts[1]++;
                                }
                            }
                        };
                    }
                }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                if (counts[0] > 0 || counts[2] > 0) {
                    System.out.println(entry.getName() + " oldCalls=" + counts[0] + " intDecl=" + counts[2]);
                }
                oldCalls += counts[0];
                newCalls += counts[1];
                declInt += counts[2];
                declLong += counts[3];
            }
        }
        System.out.println("TOTAL oldCalls=" + oldCalls + " newCalls=" + newCalls
                + " intDecl=" + declInt + " longDecl=" + declLong);
    }
}
