package com.farlands.g1.worldgen;

import com.farlands.g1.window.FrameCoordinates;
import java.math.BigInteger;
import java.util.Arrays;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;

/** Fills a single terrain-stage chunk from an absolute horizontal address. */
public final class FarTerrainProvider {
    private static final int SIDE = SectionPos.SECTION_SIZE;
    private static final BigInteger DOUBLE_LIMIT_CHUNK =
            BigInteger.ONE.shiftLeft(53 - SectionPos.SECTION_BITS);
    private static final BigInteger MIN_SAFE_CHUNK = DOUBLE_LIMIT_CHUNK.negate();
    private static final int HORIZONTAL_STEP = 4;
    private static final int VERTICAL_STEP = 8;
    private static final int CORNERS = SIDE / HORIZONTAL_STEP + 1;
    private static final int BASE_HEIGHT = 96;
    private static final int LATTICE_AMPLITUDE = 7;
    private static final int RELIEF_AMPLITUDE = 12;
    private static final int MAX_DISPLACEMENT = LATTICE_AMPLITUDE + RELIEF_AMPLITUDE;
    private static final int SEA_LEVEL = 62;

    private FarTerrainProvider() {}

    public static boolean requiresAbsoluteSampling(BigInteger chunkX, BigInteger chunkZ) {
        return outsideDoubleRange(chunkX) || outsideDoubleRange(chunkZ);
    }

    private static boolean outsideDoubleRange(BigInteger chunk) {
        // The chunk starting at +2^53 contains blocks above the limit. The one at -2^53 is inside.
        return chunk.compareTo(MIN_SAFE_CHUNK) < 0 || chunk.compareTo(DOUBLE_LIMIT_CHUNK) >= 0;
    }

    public static ChunkAccess fill(BigInteger chunkX, BigInteger chunkZ, FrameCoordinates frame,
            ChunkAccess chunk, long seed) {
        if (frame.localChunkX(chunkX) != chunk.getPos().x()
                || frame.localChunkZ(chunkZ) != chunk.getPos().z()) {
            throw new IllegalArgumentException("Far terrain address does not match local chunk " + chunk.getPos());
        }

        int[] surfaces = sampleSurfaces(chunkX, chunkZ, seed);
        BlockState bedrock = Blocks.BEDROCK.defaultBlockState();
        BlockState stone = Blocks.STONE.defaultBlockState();
        BlockState dirt = Blocks.DIRT.defaultBlockState();
        BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
        BlockState water = Blocks.WATER.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();
        int minY = chunk.getMinY();
        int maxY = chunk.getMaxY();
        for (int index = 0; index < chunk.getSectionsCount(); index++) {
            int baseY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(index));
            int startY = Math.max(baseY, minY);
            int endY = Math.min(baseY + SIDE - 1, maxY);
            var section = chunk.getSection(index);
            if (startY > BASE_HEIGHT + MAX_DISPLACEMENT && startY >= minY + 2
                    && section.hasOnlyAir()) {
                continue;
            }
            section.acquire();
            try {
                for (int x = 0; x < SIDE; x++) {
                    for (int z = 0; z < SIDE; z++) {
                        int surface = surfaces[x * SIDE + z];
                        for (int y = startY; y <= endY; y++) {
                            BlockState state;
                            if (y < minY + 2) {
                                state = bedrock;
                            } else if (y < surface - 4) {
                                state = stone;
                            } else if (y < surface) {
                                state = dirt;
                            } else if (y == surface) {
                                state = grass;
                            } else {
                                state = y <= SEA_LEVEL ? water : air;
                            }
                            section.setBlockState(x, y - baseY, z, state, false);
                        }
                    }
                }
            } finally {
                section.release();
            }
        }
        Heightmap.primeHeightmaps(chunk, ChunkStatus.TERRAIN.heightmapsAfter());
        return chunk;
    }

    /**
     * The density is 96 - y plus the interpolated lattice noise and horizontal relief.
     * Only the cells containing the possible zero crossing can affect the surface.
     */
    private static int[] sampleSurfaces(BigInteger chunkX, BigInteger chunkZ, long seed) {
        int firstSurface = BASE_HEIGHT - MAX_DISPLACEMENT;
        int lastSurface = BASE_HEIGHT + MAX_DISPLACEMENT;
        int firstPlaneY = Math.floorDiv(firstSurface, VERTICAL_STEP) * VERTICAL_STEP;
        BigInteger blockX = chunkX.shiftLeft(SectionPos.SECTION_BITS);
        BigInteger blockZ = chunkZ.shiftLeft(SectionPos.SECTION_BITS);
        double[] relief = sampleRelief(chunkX, chunkZ, seed);
        LatticeNoise noise = new LatticeNoise(seed);
        LatticeNoise.ColumnSampler[][] samplers = new LatticeNoise.ColumnSampler[CORNERS][CORNERS];
        for (int x = 0; x < CORNERS; x++) {
            BigInteger cornerX = blockX.add(BigInteger.valueOf(x * HORIZONTAL_STEP));
            for (int z = 0; z < CORNERS; z++) {
                BigInteger cornerZ = blockZ.add(BigInteger.valueOf(z * HORIZONTAL_STEP));
                samplers[x][z] = noise.column(cornerX, firstPlaneY, cornerZ);
            }
        }

        int[] surfaces = new int[SIDE * SIDE];
        Arrays.fill(surfaces, firstSurface);
        double[][] lower = new double[CORNERS][CORNERS];
        double[][] upper = new double[CORNERS][CORNERS];
        samplePlane(samplers, lower);
        for (int baseY = firstPlaneY; baseY <= lastSurface; baseY += VERTICAL_STEP) {
            samplePlane(samplers, upper);
            int lastY = Math.min(baseY + VERTICAL_STEP - 1, lastSurface);
            for (int x = 0; x < SIDE; x++) {
                int cellX = x / HORIZONTAL_STEP;
                double fx = (x % HORIZONTAL_STEP) / (double) HORIZONTAL_STEP;
                for (int z = 0; z < SIDE; z++) {
                    int cellZ = z / HORIZONTAL_STEP;
                    double fz = (z % HORIZONTAL_STEP) / (double) HORIZONTAL_STEP;
                    double low = interpolatePlane(lower, cellX, cellZ, fx, fz);
                    double high = interpolatePlane(upper, cellX, cellZ, fx, fz);
                    int index = x * SIDE + z;
                    double columnBase = BASE_HEIGHT + relief[index];
                    for (int y = Math.max(baseY, firstSurface + 1); y <= lastY; y++) {
                        double fy = (y - baseY) / (double) VERTICAL_STEP;
                        double density = columnBase - y + LatticeNoise.lerp(low, high, fy);
                        if (density >= 0.0) {
                            surfaces[index] = y;
                        }
                    }
                }
            }
            double[][] previous = lower;
            lower = upper;
            upper = previous;
        }
        return surfaces;
    }

    private static double[] sampleRelief(BigInteger chunkX, BigInteger chunkZ, long seed) {
        BigInteger east = chunkX.add(BigInteger.ONE);
        BigInteger south = chunkZ.add(BigInteger.ONE);
        long reliefSeed = seed ^ 0xD1B54A32D192ED03L;
        int nw = LatticeNoise.hash(chunkX, BigInteger.ZERO, chunkZ, reliefSeed).intValue();
        int ne = LatticeNoise.hash(east, BigInteger.ZERO, chunkZ, reliefSeed).intValue();
        int sw = LatticeNoise.hash(chunkX, BigInteger.ZERO, south, reliefSeed).intValue();
        int se = LatticeNoise.hash(east, BigInteger.ZERO, south, reliefSeed).intValue();
        double[] relief = new double[SIDE * SIDE];
        // Adjacent chunks share gradients at their common edge. Only local fractions use doubles.
        for (int x = 0; x < SIDE; x++) {
            double fx = (double) x / SIDE;
            double wx = LatticeNoise.smooth(fx);
            for (int z = 0; z < SIDE; z++) {
                double fz = (double) z / SIDE;
                double north = LatticeNoise.lerp(gradient(nw, fx, fz), gradient(ne, fx - 1, fz), wx);
                double southValue = LatticeNoise.lerp(gradient(sw, fx, fz - 1), gradient(se, fx - 1, fz - 1), wx);
                relief[x * SIDE + z] = RELIEF_AMPLITUDE
                        * LatticeNoise.lerp(north, southValue, LatticeNoise.smooth(fz));
            }
        }
        return relief;
    }

    private static double gradient(int hash, double x, double z) {
        return ((hash & 1) == 0 ? x : -x) + ((hash & 2) == 0 ? z : -z);
    }

    private static void samplePlane(LatticeNoise.ColumnSampler[][] samplers, double[][] plane) {
        for (int x = 0; x < CORNERS; x++) {
            for (int z = 0; z < CORNERS; z++) {
                var sampler = samplers[x][z];
                plane[x][z] = sampler.sample();
                sampler.advance(VERTICAL_STEP);
            }
        }
    }

    private static double interpolatePlane(double[][] plane, int x, int z, double fx, double fz) {
        double near = LatticeNoise.lerp(plane[x][z], plane[x + 1][z], fx);
        double far = LatticeNoise.lerp(plane[x][z + 1], plane[x + 1][z + 1], fx);
        return LatticeNoise.lerp(near, far, fz);
    }
}
