package com.farlands.g1.patch;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * Sends block positions as three ints instead of one packed long.
 *
 * <p>{@code FriendlyByteBuf.writeBlockPos} uses {@code BlockPos.asLong()},
 * whose 27-bit horizontal packing caps block identity at 67,108,863. Beyond it
 * the encoded position wraps, which surfaces as ghost blocks, half-broken
 * doors and mis-targeted interactions. Writing X/Y/Z separately keeps the
 * protocol correct for the whole int block domain.</p>
 *
 * <p>Both peers must run the patched jar; a vanilla peer would decode garbage.</p>
 */
public final class BlockPosCodecPatch implements ClassPatch {

    private static final String TARGET = "net/minecraft/network/FriendlyByteBuf";
    private static final String BP = "net/minecraft/core/BlockPos";

    @Override
    public boolean matches(String internalName) {
        return TARGET.equals(internalName);
    }

    @Override
    public byte[] apply(byte[] original) {
        ClassNode node = new ClassNode();
        new ClassReader(original).accept(node, 0);
        boolean changed = false;
        for (MethodNode m : node.methods) {
            if ("writeBlockPos".equals(m.name) && ("(L" + BP + ";)L" + TARGET + ";").equals(m.desc)) {
                m.instructions = writeInstance();
                changed = true;
            } else if ("readBlockPos".equals(m.name) && ("()L" + BP + ";").equals(m.desc)) {
                m.instructions = readInstance();
                changed = true;
            } else if ("writeBlockPos".equals(m.name)
                && ("(Lio/netty/buffer/ByteBuf;L" + BP + ";)V").equals(m.desc)) {
                m.instructions = writeStatic();
                changed = true;
            } else if ("readBlockPos".equals(m.name)
                && ("(Lio/netty/buffer/ByteBuf;)L" + BP + ";").equals(m.desc)) {
                m.instructions = readStatic();
                changed = true;
            }
        }
        if (!changed) {
            return original;
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** this + writeInt(x) + writeInt(y) + writeInt(z) + return this */
    private static InsnList writeInstance() {
        InsnList list = new InsnList();
        list.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        for (String getter : new String[] {"getX", "getY", "getZ"}) {
            list.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
            list.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 1));
            list.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, BP, getter, "()I", false));
            list.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, TARGET, "writeInt",
                "(I)Lio/netty/buffer/ByteBuf;", false));
            list.add(new InsnNode(Opcodes.POP));
        }
        list.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        list.add(new InsnNode(Opcodes.ARETURN));
        return list;
    }

    /** new BlockPos(readInt(), readInt(), readInt()) */
    private static InsnList readInstance() {
        InsnList list = new InsnList();
        list.add(new TypeInsnNode(Opcodes.NEW, BP));
        list.add(new InsnNode(Opcodes.DUP));
        for (int i = 0; i < 3; i++) {
            list.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
            list.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, TARGET, "readInt",
                "()I", false));
        }
        list.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, BP, "<init>", "(III)V", false));
        list.add(new InsnNode(Opcodes.ARETURN));
        return list;
    }

    /** static: (ByteBuf, BlockPos) -> writeInt x3 */
    private static InsnList writeStatic() {
        InsnList list = new InsnList();
        for (String getter : new String[] {"getX", "getY", "getZ"}) {
            list.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
            list.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 1));
            list.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, BP, getter, "()I", false));
            list.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "io/netty/buffer/ByteBuf", "writeInt",
                "(I)Lio/netty/buffer/ByteBuf;", false));
            list.add(new InsnNode(Opcodes.POP));
        }
        list.add(new InsnNode(Opcodes.RETURN));
        return list;
    }

    /** static: (ByteBuf) -> new BlockPos(readInt x3) */
    private static InsnList readStatic() {
        InsnList list = new InsnList();
        list.add(new TypeInsnNode(Opcodes.NEW, BP));
        list.add(new InsnNode(Opcodes.DUP));
        for (int i = 0; i < 3; i++) {
            list.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
            list.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "io/netty/buffer/ByteBuf", "readInt",
                "()I", false));
        }
        list.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, BP, "<init>", "(III)V", false));
        list.add(new InsnNode(Opcodes.ARETURN));
        return list;
    }
}
