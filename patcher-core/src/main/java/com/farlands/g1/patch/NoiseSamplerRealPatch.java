package com.farlands.g1.patch;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.Set;

/**
 * 26.3 B-line: re-attach the real (epoch) coordinate into the rewritten noise
 * samplers.
 *
 * <p>26.3 computes sample coordinates as {@code int block coord -> i2d -> *scale}
 * ({@code NoiseFunction$Sampler.sampleValue}) and iterates
 * {@code DensityVolume.blockX/blockZ(int)} inside {@code PerlinNoise.addToVolume}
 * (the bulk chunk-fill path) — with <b>no real-coordinate injection point</b>.
 * The noise therefore never sees the epoch and the far-coordinate phenomena
 * disappear. This patch replaces those int-to-double conversions with
 * {@code FarProjection.unwrapX/unwrapZ(int):double} — the same helper the
 * 26.2-era {@link FunctionContextRealPatch} used — which is the identity at the
 * origin ({@code epoch == 0 -> (double) v}), so normal coordinates stay
 * bit-identical.</p>
 *
 * <p>Fault tolerance: targets without matching sites are left untouched, so the
 * candidate set can cover the whole synth family safely.</p>
 */
public final class NoiseSamplerRealPatch implements ClassPatch {

    private static final String HELPER = "com/farlands/g1/util/FarProjection";
    private static final String SAMPLER_CONTEXT =
        "net/minecraft/world/level/levelgen/densityfunction/SamplerContext";
    private static final String SAMPLE_VALUE_DESC = "(L" + SAMPLER_CONTEXT + ";III)F";
    private static final String VOLUME =
        "net/minecraft/world/level/levelgen/densityfunction/DensityVolume";

    private static final Set<String> TARGETS = Set.of(
        "net/minecraft/world/level/levelgen/densityfunction/generator/NoiseFunction$Sampler",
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
            changed |= rewriteSampleValue(m);
            changed |= rewriteVolumeSites(m);
        }
        if (!changed) {
            return original;
        }
        ClassWriter cw = new SafeClassWriter(ClassWriter.COMPUTE_FRAMES);
        node.accept(cw);
        return cw.toByteArray();
    }

    /**
     * {@code sampleValue(SamplerContext;III)F}: the {@code ILOAD x/z; I2D} pairs
     * (slots 2 = x, 4 = z; slot 3 = y is left as-is) become unwrap calls.
     */
    private static boolean rewriteSampleValue(MethodNode m) {
        if (!"sampleValue".equals(m.name) || !SAMPLE_VALUE_DESC.equals(m.desc)) {
            return false;
        }
        boolean changed = false;
        int lastLoad = -1;
        for (AbstractInsnNode insn = m.instructions.getFirst(); insn != null; insn = insn.getNext()) {
            if (insn.getOpcode() == Opcodes.ILOAD) {
                lastLoad = ((VarInsnNode) insn).var;
                continue;
            }
            if (insn.getOpcode() == Opcodes.I2D && (lastLoad == 2 || lastLoad == 4)) {
                m.instructions.set(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER,
                    lastLoad == 2 ? "samplerX" : "samplerZ", "(I)D", false));
                changed = true;
            }
            lastLoad = -1;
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
        return "NoiseSamplerRealPatch (26.3 B-line real-coordinate samplers)";
    }
}
