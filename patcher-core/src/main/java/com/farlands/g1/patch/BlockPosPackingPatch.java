package com.farlands.g1.patch;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Widens the packed {@code BlockPos} horizontal range from 26 to 27 bits.
 *
 * <p>{@code BlockPos.PACKED_HORIZONTAL_LENGTH} is computed in the static
 * initialiser as {@code 1 + log2(smallestPowerOfTwo(30_000_000))} = 26, so the
 * packed long only covers ±2^25 = ±33,554,431 blocks. Interaction packets use
 * {@code BlockPos.STREAM_CODEC} (packed long), so at 1e8 the client sends
 * clamped coordinates (observed x=33,554,431) and the server targets an
 * unloaded chunk; every break/place/attack is silently ignored.</p>
 *
 * <p>Raising the seed to 2^26 yields 27-bit horizontal fields (range
 * ±67,108,863) and a 10-bit Y field (±512, enough for a 384-block world).
 * Registered with the wide patch set.</p>
 */
public final class BlockPosPackingPatch implements ClassPatch {

    private static final String TARGET = "net/minecraft/core/BlockPos";
    private static final int OLD_SEED = 30_000_000;
    // Just above 2^25: smallestEncompassingPowerOfTwo() is strictly greater,
    // so the seed yields 2^26 exactly -> 27 horizontal bits + 10 Y bits.
    private static final int NEW_SEED = 33_554_433;

    @Override
    public boolean matches(String internalName) {
        return TARGET.equals(internalName);
    }

    @Override
    public byte[] apply(byte[] original) {
        ClassNode node = new ClassNode();
        new ClassReader(original).accept(node, 0);
        MethodNode clinit = null;
        for (MethodNode m : node.methods) {
            if ("<clinit>".equals(m.name)) {
                clinit = m;
                break;
            }
        }
        if (clinit == null) {
            return original;
        }
        boolean changed = false;
        for (AbstractInsnNode insn : clinit.instructions) {
            Integer value = intConstant(insn);
            if (value != null && value == OLD_SEED) {
                if (insn instanceof LdcInsnNode ldc) {
                    ldc.cst = NEW_SEED;
                } else if (insn instanceof IntInsnNode intInsn) {
                    intInsn.operand = NEW_SEED;
                }
                changed = true;
            }
        }
        if (!changed) {
            return original;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static Integer intConstant(AbstractInsnNode insn) {
        if (insn instanceof LdcInsnNode ldc && ldc.cst instanceof Integer value) {
            return value;
        }
        if (insn instanceof IntInsnNode intInsn
            && (intInsn.getOpcode() == Opcodes.BIPUSH || intInsn.getOpcode() == Opcodes.SIPUSH)) {
            return intInsn.operand;
        }
        return null;
    }

    @Override
    public String describe(String internalName) {
        return "BlockPosPackingPatch (26 -> 27 packed horizontal bits)";
    }
}
