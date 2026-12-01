package com.farlands.g1.runtime;

import com.farlands.g1.util.FarProjection;
import com.farlands.g1.util.FarProjection.RawOrigin;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensitySamplerSet;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;

/** Adapts the vanilla aquifer lattice to a small, aligned coordinate range. */
public final class FarAquiferHelper {

    private FarAquiferHelper() {
    }

    public static Aquifer create(Aquifer.Config config, DensitySamplerSet samplers,
            PositionalRandomFactory random, DensityVolume volume, Aquifer.FluidPicker picker, RawOrigin origin) {
        // Align to 64 blocks so the 4-, 16- and 64-block grids keep their absolute phase.
        int shiftX = (int) (origin.blockX() & 63L);
        int shiftZ = (int) (origin.blockZ() & 63L);
        int localAnchorX = origin.localBlockX() - shiftX;
        int localAnchorZ = origin.localBlockZ() - shiftZ;
        var latticeOrigin = new RawOrigin(0, 0, origin.blockX() - shiftX, origin.blockZ() - shiftZ);
        var latticeVolume = new DensityVolume(volume.sizeX(), volume.sizeY(), volume.sizeZ(),
                volume.minBlockX() - localAnchorX, volume.minBlockY(), volume.minBlockZ() - localAnchorZ,
                volume.stepBlockX(), volume.stepBlockY(), volume.stepBlockZ());
        var latticeRandom = new LatticeRandom(random, latticeOrigin);
        Aquifer delegate = FarProjection.withRawOrigin(latticeOrigin,
                () -> config.create(samplers, latticeRandom, latticeVolume,
                        (x, y, z) -> picker.computeFluid(localAnchorX + x, y, localAnchorZ + z)));
        return new RelativeAquifer(delegate, latticeOrigin, localAnchorX, localAnchorZ);
    }

    /** The spread and lava samplers consume grid coordinates, not block coordinates. */
    public static float sampleGrid(DensitySampler.Bound sampler, int x, int y, int z, int shift) {
        var origin = FarProjection.rawOrigin();
        if (origin == null) {
            return sampler.sampleValue(x, y, z);
        }
        var gridOrigin = new RawOrigin(0, 0, origin.blockX() >> shift, origin.blockZ() >> shift);
        return FarProjection.withRawOrigin(gridOrigin, () -> sampler.sampleValue(x, y, z));
    }

    private record RelativeAquifer(Aquifer delegate, RawOrigin origin, int localAnchorX, int localAnchorZ)
            implements Aquifer {
        @Override
        public BlockState computeSubstance(int x, int y, int z, double density) {
            return FarProjection.withRawOrigin(origin,
                    () -> delegate.computeSubstance(x - localAnchorX, y, z - localAnchorZ, density));
        }

        @Override
        public boolean shouldScheduleFluidUpdate() {
            return delegate.shouldScheduleFluidUpdate();
        }
    }

    private record LatticeRandom(PositionalRandomFactory delegate, RawOrigin origin)
            implements PositionalRandomFactory {
        @Override
        public RandomSource at(int x, int y, int z) {
            long absoluteX = (origin.blockX() >> 4) + x;
            long absoluteZ = (origin.blockZ() >> 4) + z;
            if ((int) absoluteX == absoluteX && (int) absoluteZ == absoluteZ) {
                return delegate.at((int) absoluteX, y, (int) absoluteZ);
            }
            return delegate.fromHashOf("farlands:aquifer/" + absoluteX + "/" + y + "/" + absoluteZ);
        }

        @Override
        public RandomSource fromHashOf(String name) {
            return delegate.fromHashOf(name);
        }

        @Override
        public RandomSource fromSeed(long seed) {
            return delegate.fromSeed(seed);
        }

        @Override
        public void parityConfigString(StringBuilder output) {
            delegate.parityConfigString(output);
        }
    }

    /** Link target for the existing continuity patch. */
    public static RandomSource at(PositionalRandomFactory factory, int x, int y, int z) {
        if (x < -100_000_000) {
            x = (int) ((long) x + 4294967296L);
        }
        if (z < -100_000_000) {
            z = (int) ((long) z + 4294967296L);
        }
        return factory.at(x, y, z);
    }
}
