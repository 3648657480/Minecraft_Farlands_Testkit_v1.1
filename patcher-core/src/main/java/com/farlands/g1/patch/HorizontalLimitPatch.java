package com.farlands.g1.patch;

import java.util.Map;
import java.util.Set;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Widens the remaining hard-coded horizontal limits that still use the vanilla
 * ±30,000,000 block bound in paths that matter beyond 33.55M blocks:
 *
 * <ul>
 *   <li>{@code LevelReader.getMaxLocalRawBrightness} (sky/block light clamp)</li>
 *   <li>{@code Level.getHeight(Heightmap, int, int)} (height queries)</li>
 *   <li>{@code Level.isInWorldBoundsHorizontal} (spawnable/world bounds)</li>
 * </ul>
 *
 * <p>The replacement value is the SectionPos 27-bit block domain limit
 * (±1,073,741,808 blocks). Registered with the wide patch set.</p>
 */
public final class HorizontalLimitPatch implements ClassPatch {

    private static final int LIMIT = 1_073_741_808;

    private static final Map<String, Set<String>> TARGETS = Map.of(
        "net/minecraft/world/level/LevelReader", Set.of(
            "getMaxLocalRawBrightness(Lnet/minecraft/core/BlockPos;I)I"
        ),
        "net/minecraft/world/level/Level", Set.of(
            "getHeight(Lnet/minecraft/world/level/levelgen/Heightmap$Types;II)I",
            "isInWorldBoundsHorizontal(Lnet/minecraft/core/BlockPos;)Z"
        )
    );

    @Override
    public boolean matches(String internalName) {
        return TARGETS.containsKey(internalName);
    }

    @Override
    public byte[] apply(byte[] original) {
        ClassNode node = new ClassNode();
        new ClassReader(original).accept(node, 0);
        Set<String> methods = TARGETS.get(node.name);
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if (!methods.contains(method.name + method.desc)) {
                continue;
            }
            for (AbstractInsnNode insn : method.instructions) {
                Integer value = intConstant(insn);
                if (value == null) {
                    continue;
                }
                if (value == 30_000_000) {
                    replace(insn, LIMIT);
                    changed = true;
                } else if (value == -30_000_000) {
                    replace(insn, -LIMIT);
                    changed = true;
                }
            }
        }
        if (!changed) {
            return original;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static void replace(AbstractInsnNode insn, int value) {
        if (insn instanceof IntInsnNode) {
            ((IntInsnNode) insn).operand = value;
        } else if (insn instanceof LdcInsnNode ldc) {
            ldc.cst = value;
        }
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
        return "HorizontalLimitPatch (widen ±30M light/height/world-bound limits)";
    }
}
