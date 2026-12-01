package com.farlands.g1.patch;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.Set;

/** Feeds absolute coordinates into 26.3 point samplers, and retains the optional P2 volume path. */
public final class WideSamplerPatch implements ClassPatch {

    private static final String HELPER = "com/farlands/g1/util/FarProjection";
    private static final String SAMPLER_CONTEXT =
        "net/minecraft/world/level/levelgen/densityfunction/SamplerContext";
    private static final String SAMPLE_VALUE_DESC = "(L" + SAMPLER_CONTEXT + ";III)F";
    private static final String VOLUME =
        "net/minecraft/world/level/levelgen/densityfunction/DensityVolume";

    private static final String BASIC_SAMPLER =
        "net/minecraft/world/level/levelgen/densityfunction/generator/NoiseFunction$Sampler";
    private static final String SHIFT_B =
        "net/minecraft/world/level/levelgen/densityfunction/generator/ShiftNoiseFunction$ShiftB$1";
    private final boolean legacyP2;

    public WideSamplerPatch(boolean legacyP2) {
        this.legacyP2 = legacyP2;
    }

    private static final Set<String> TARGETS = Set.of(
        SHIFT_B,
        BASIC_SAMPLER,
        "net/minecraft/world/level/levelgen/densityfunction/generator/NoiseFunction$ShiftedXzSampler",
        "net/minecraft/world/level/levelgen/densityfunction/generator/NoiseFunction$ShiftedXyzSampler",
        "net/minecraft/world/level/levelgen/synth/PerlinNoise",
        "net/minecraft/world/level/levelgen/synth/SimplexNoise",
        "net/minecraft/world/level/levelgen/synth/NoiseStack",
        "net/minecraft/world/level/levelgen/synth/SmearedPerlinNoise",
        "net/minecraft/world/level/levelgen/synth/BlendedNoise");

    @Override
    public boolean matches(String internalName) {
        return TARGETS.contains(internalName);
    }

    @Override
    public byte[] apply(byte[] original) {
        ClassNode node = new ClassNode();
        new ClassReader(original).accept(node, 0);
        boolean changed = false;
        for (MethodNode m : node.methods) {
            changed |= rewriteSampleValue(m, legacyP2 && !SHIFT_B.equals(node.name));
            if (legacyP2) {
                changed |= rewriteVolumeSites(m);
            }
        }
        if (!changed) {
            return original;
        }
        if (BASIC_SAMPLER.equals(node.name) && node.fields.stream()
                .noneMatch(field -> "farlands$rawSamplerBridge".equals(field.name))) {
            node.fields.add(new FieldNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL
                    | Opcodes.ACC_SYNTHETIC, "farlands$rawSamplerBridge", "Z", null, 1));
        }
        ClassWriter cw = new SafeClassWriter(ClassWriter.COMPUTE_FRAMES);
        node.accept(cw);
        return cw.toByteArray();
    }

    /**
     * {@code sampleValue(SamplerContext;III)F}: the {@code ILOAD x/z; I2D} pairs
     * (slots 2 = x, 4 = z; slot 3 = y is left as-is) become unwrap calls.
     */
    private static boolean rewriteSampleValue(MethodNode m, boolean legacyP2) {
        if (!"sampleValue".equals(m.name) || !SAMPLE_VALUE_DESC.equals(m.desc)) {
            return false;
        }
        boolean changed = false;
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null;) {
            AbstractInsnNode next = insn.getNext();
            if (insn.getOpcode() == Opcodes.I2D && insn.getPrevious() instanceof VarInsnNode load
                    && load.getOpcode() == Opcodes.ILOAD && (load.var == 2 || load.var == 4)) {
                // The previous P2 rewrite stopped after replacing the first I2D.
                // Preserve that behavior outside the raw scope.
                String helper = load.var == 2 ? (legacyP2 ? "samplerX" : "rawSamplerX") : "rawSamplerZ";
                m.instructions.set(insn,
                        new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, helper, "(I)D", false));
                changed = true;
            }
            insn = next;
        }
        return changed;
    }

    /** {@code DensityVolume.blockX/blockZ(I)I} followed by {@code I2D} -> unwrap calls. */
    private static boolean rewriteVolumeSites(MethodNode m) {
        boolean changed = false;
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (!(insn instanceof MethodInsnNode mi) || insn.getOpcode() != Opcodes.INVOKEVIRTUAL
                    || !VOLUME.equals(mi.owner) || !"(I)I".equals(mi.desc)) {
                continue;
            }
            String unwrap = switch (mi.name) {
                case "blockX" -> "samplerX";
                case "blockZ" -> "samplerZ";
                default -> null;
            };
            if (unwrap == null) {
                continue;
            }
            AbstractInsnNode next = insn.getNext();
            while (next != null && next.getOpcode() < 0) {
                next = next.getNext();
            }
            if (next != null && next.getOpcode() == Opcodes.I2D) {
                m.instructions.set(next, new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, unwrap, "(I)D", false));
                changed = true;
            }
        }
        return changed;
    }

    @Override
    public String describe(String internalName) {
        return "WideSamplerPatch (absolute point samplers, optional P2 volumes)";
    }
}
