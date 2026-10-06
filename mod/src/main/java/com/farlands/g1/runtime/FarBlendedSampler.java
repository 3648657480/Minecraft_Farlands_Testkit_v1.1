package com.farlands.g1.runtime;

import com.farlands.g1.util.FarConfig;
import com.farlands.g1.util.FarProjection;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.densityfunction.DensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.synth.BlendedNoise;
import net.minecraft.world.level.levelgen.synth.Noise;
import net.minecraft.world.level.levelgen.synth.NoiseStack;

/**
 * 26.2-arithmetic blended-noise sampler (epoch path only).
 *
 * <p>The 26.3 rewrite pre-divides the main noise scale
 * ({@code blockX * (684.412/xzFactor)}) while 26.2 multiplied first and divided
 * after ({@code (blockX*684.412)/xzFactor}). One rounding difference is enough
 * to flip the fold phase at far coordinates (parity of q), which changes every
 * density value - the observed 2^53/k0 divergence. This delegating sampler
 * reproduces 26.2's per-cell arithmetic with the 26.3 noise instances (layers),
 * letting each layer fold internally (our GradientNoise fold now matches 26.2).</p>
 *
 * <p>Normal worlds (dormant epoch / vanilla mode / native mode) delegate to the
 * original 26.3 sampler - bit-identical fast path. Only {@code aligned} far
 * domains pay for the emulation.</p>
 */
public final class FarBlendedSampler implements DensitySampler {

    private static final double BASE_SCALE = 684.412;

    private final DensitySampler delegate;
    private final NoiseStack minStack;
    private final NoiseStack maxStack;
    private final NoiseStack mainStack;
    private final double xzMultiplier;
    private final double yMultiplier;
    private final double xzFactor;
    private final double yFactor;
    private final double smearScaleMultiplier;

    public FarBlendedSampler(DensitySampler delegate, BlendedNoise.FbmSet set, BlendedNoise self) {
        this.delegate = delegate;
        this.minStack = set.minLimitNoise();
        this.maxStack = set.maxLimitNoise();
        this.mainStack = set.mainNoise();
        this.xzMultiplier = BASE_SCALE * self.xzScale();
        this.yMultiplier = BASE_SCALE * self.yScale();
        this.xzFactor = self.xzFactor();
        this.yFactor = self.yFactor();
        this.smearScaleMultiplier = self.smearScaleMultiplier();
    }

    private static boolean epochPath() {
        return FarProjection.isEpochActive()
            && !FarConfig.vanillaMode()
            && !FarConfig.nativeMode()
            && !Boolean.getBoolean("farlands.diag.no262")
            && !(FarProjection.epochBlockX() == 0.0 && FarProjection.epochBlockZ() == 0.0);
    }

    @Override
    public void sampleVolume(SamplerContext context, DensityBuffer outputBuffer, DensityVolume volume) {
        if (!epochPath()) {
            this.delegate.sampleVolume(context, outputBuffer, volume);
            return;
        }
        for (int z = 0; z < volume.sizeZ(); z++) {
            int blockZ = volume.blockZ(z);
            double realZ = FarProjection.unwrapZ(blockZ);
            for (int x = 0; x < volume.sizeX(); x++) {
                int blockX = volume.blockX(x);
                double realX = FarProjection.unwrapX(blockX);
                for (int y = 0; y < volume.sizeY(); y++) {
                    outputBuffer.set(volume.indexUnchecked(x, y, z),
                        (float) compute262(realX, volume.blockY(y), realZ));
                }
            }
        }
    }

    @Override
    public float sampleValue(SamplerContext context, int blockX, int blockY, int blockZ) {
        if (!epochPath()) {
            return this.delegate.sampleValue(context, blockX, blockY, blockZ);
        }
        return (float) compute262(FarProjection.unwrapX(blockX), blockY, FarProjection.unwrapZ(blockZ));
    }

    /** Exact 26.2 BlendedNoise.compute arithmetic (wrap folded inside the layers). */
    private double compute262(double blockX, double blockY, double blockZ) {
        double limitX = blockX * this.xzMultiplier;
        double limitY = blockY * this.yMultiplier;
        double limitZ = blockZ * this.xzMultiplier;
        double mainX = limitX / this.xzFactor;
        double mainY = limitY / this.yFactor;
        double mainZ = limitZ / this.xzFactor;
        double limitSmear = this.yMultiplier * this.smearScaleMultiplier;
        double mainSmear = limitSmear / this.yFactor;
        double blendMin = 0.0;
        double blendMax = 0.0;
        double mainNoiseValue = 0.0;
        double pow = 1.0;

        for (int i = 0; i < 8; i++) {
            Noise noise = this.mainStack.getLayer(i);
            if (noise != null) {
                mainNoiseValue += noise.get(mainX * pow, mainY * pow, mainZ * pow) / pow;
            }
            pow /= 2.0;
        }

        double factor = (mainNoiseValue / 10.0 + 1.0) / 2.0;
        boolean isMax = factor >= 1.0;
        boolean isMin = factor <= 0.0;
        pow = 1.0;

        for (int i = 0; i < 16; i++) {
            if (!isMax) {
                Noise noise = this.minStack.getLayer(i);
                if (noise != null) {
                    blendMin += noise.get(limitX * pow, limitY * pow, limitZ * pow) / pow;
                }
            }
            if (!isMin) {
                Noise noise = this.maxStack.getLayer(i);
                if (noise != null) {
                    blendMax += noise.get(limitX * pow, limitY * pow, limitZ * pow) / pow;
                }
            }
            pow /= 2.0;
        }

        double result = Mth.clampedLerp(factor, blendMin / 512.0, blendMax / 512.0) / 128.0;
        if (Boolean.getBoolean("farlands.diag.blend") && Math.abs(blockX - 100000.0) <= 16.0
            && blockY == 64.0 && Math.abs(blockZ) <= 16.0 && farlands$blendLogs.incrementAndGet() <= 300) {
            System.out.println("[OurBlend] " + blockX + "," + blockY + "," + blockZ + " -> " + result);
            System.out.flush();
        }
        return result;
    }

    private static final java.util.concurrent.atomic.AtomicInteger farlands$blendLogs =
        new java.util.concurrent.atomic.AtomicInteger();
}
