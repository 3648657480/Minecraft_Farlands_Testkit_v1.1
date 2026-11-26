package com.farlands.g1.patch;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;

/**
 * Moves block→section conversion to the long domain.
 *
 * <p>Level and SectionPos convert block positions with
 * {@code BlockPos.getX()} (int) + {@code SectionPos.blockToSectionCoord(int)}.
 * Past 2^31 blocks the int value is already wrong. This patch pairs the long
 * accessor with a long converter and rewrites those call sites; the resulting
 * section coordinate still fits an int at the current target range.</p>
 *
 * <p>{@code ChunkPos.isValid} is widened to a long bound so chunk coordinates
 * past the old 134M limit stay valid.</p>
 */
public final class LongCoordLookupPatch implements ClassPatch {

    private static final String BP = "net/minecraft/core/BlockPos";
    private static final String SP = "net/minecraft/core/SectionPos";
    private static final String CP = "net/minecraft/world/level/ChunkPos";
    private static final long CHUNK_LIMIT = 1L << 52;

    @Override
    public boolean matches(String internalName) {
        return "net/minecraft/world/level/Level".equals(internalName)
            || SP.equals(internalName)
            || CP.equals(internalName);
    }

    @Override
    public byte[] apply(byte[] original) {
        ClassNode node = new ClassNode();
        new ClassReader(original).accept(node, 0);
        boolean changed = false;

        if ("net/minecraft/world/level/Level".equals(node.name) || SP.equals(node.name)
            || CP.equals(node.name) || "net/minecraft/server/level/WorldGenRegion".equals(node.name)) {
            for (MethodNode m : node.methods) {
                changed |= rewritePairs(m);
            }
        }
        if (SP.equals(node.name)) {
            addLongConverter(node);
        }
        if (CP.equals(node.name)) {
            changed |= rewriteIsValid(node);
        }
        if (!changed) {
            return original;
        }
        ClassWriter cw = new SafeClassWriter(ClassWriter.COMPUTE_MAXS | ClassWriter.COMPUTE_FRAMES);
        node.accept(cw);
        return cw.toByteArray();
    }

    /** getX()I immediately followed by blockToSectionCoord(I)I */
    private static boolean rewritePairs(MethodNode m) {
        boolean changed = false;
        AbstractInsnNode insn = m.instructions.getFirst();
        while (insn != null) {
            if (insn instanceof MethodInsnNode get && get.getOpcode() == Opcodes.INVOKEVIRTUAL
                && BP.equals(get.owner) && "()I".equals(get.desc)
                && (get.name.equals("getX") || get.name.equals("getY") || get.name.equals("getZ"))) {
                AbstractInsnNode next = insn.getNext();
                if (next instanceof MethodInsnNode conv && conv.getOpcode() == Opcodes.INVOKESTATIC
                    && SP.equals(conv.owner) && "blockToSectionCoord".equals(conv.name)
                    && "(I)I".equals(conv.desc)) {
                    get.name = "getLong" + get.name.substring(3);
                    get.desc = "()J";
                    conv.name = "blockToSectionCoordLong";
                    conv.desc = "(J)I";
                    changed = true;
                }
            }
            insn = insn.getNext();
        }
        return changed;
    }

    private static void addLongConverter(ClassNode node) {
        if (node.methods.stream().anyMatch(m -> "blockToSectionCoordLong".equals(m.name))) {
            return;
        }
        MethodNode mn = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC,
            "blockToSectionCoordLong", "(J)I", null, null);
        mn.instructions.add(new VarInsnNode(Opcodes.LLOAD, 0));
        mn.instructions.add(new org.objectweb.asm.tree.InsnNode(Opcodes.ICONST_4));
        mn.instructions.add(new InsnNode(Opcodes.LSHR));
        mn.instructions.add(new InsnNode(Opcodes.L2I));
        mn.instructions.add(new InsnNode(Opcodes.IRETURN));
        node.methods.add(mn);
    }

    private static boolean rewriteIsValid(ClassNode node) {
        MethodNode m = null;
        for (MethodNode candidate : node.methods) {
            if ("isValid".equals(candidate.name) && "()Z".equals(candidate.desc)) {
                m = candidate;
                break;
            }
        }
        if (m == null) {
            return false;
        }
        LabelNode fail = new LabelNode();
        InsnList il = new InsnList();
        for (String field : new String[] {"x", "z"}) {
            il.add(new VarInsnNode(Opcodes.ALOAD, 0));
            il.add(new org.objectweb.asm.tree.FieldInsnNode(Opcodes.GETFIELD, CP, field, "J"));
            il.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "java/lang/Math", "abs", "(J)J", false));
            il.add(new LdcInsnNode(CHUNK_LIMIT));
            il.add(new InsnNode(Opcodes.LCMP));
            il.add(new JumpInsnNode(Opcodes.IFGT, fail));
        }
        il.add(new InsnNode(Opcodes.ICONST_1));
        il.add(new InsnNode(Opcodes.IRETURN));
        il.add(fail);
        il.add(new InsnNode(Opcodes.ICONST_0));
        il.add(new InsnNode(Opcodes.IRETURN));
        m.instructions.clear();
        m.localVariables = null;
        m.tryCatchBlocks.clear();
        m.instructions.add(il);
        return true;
    }
}
