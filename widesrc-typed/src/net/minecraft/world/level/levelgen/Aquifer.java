package net.minecraft.world.level.levelgen;

import com.farlands.g1.runtime.FarAquiferHelper;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.Arrays;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensitySamplerSet;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.ScopedDensityBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler.Bound;
import org.apache.commons.lang3.mutable.MutableDouble;
import org.jspecify.annotations.Nullable;

public interface Aquifer {
   static Aquifer createDisabled(final Aquifer.FluidPicker fluidRule) {
      return new Aquifer() {
         @Override
         public @Nullable BlockState computeSubstance(final int blockX, final int blockY, final int blockZ, final double density) {
            return density > 0.0 ? null : fluidRule.computeFluid(blockX, blockY, blockZ).at(blockY);
         }

         @Override
         public boolean shouldScheduleFluidUpdate() {
            return false;
         }
      };
   }

   @Nullable BlockState computeSubstance(int blockX, int blockY, int blockZ, double density);

   boolean shouldScheduleFluidUpdate();

   record Config(
      DensityFunction barrierNoise,
      DensityFunction fluidLevelFloodednessNoise,
      DensityFunction fluidLevelSpreadNoise,
      DensityFunction lavaNoise,
      DensityFunction exclusion,
      DensityFunction surfaceLevel
   ) {
      public static final Codec<Aquifer.Config> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               DensityFunction.CODEC.fieldOf("barrier").forGetter(Aquifer.Config::barrierNoise),
               DensityFunction.CODEC.fieldOf("fluid_level_floodedness").forGetter(Aquifer.Config::fluidLevelFloodednessNoise),
               DensityFunction.CODEC.fieldOf("fluid_level_spread").forGetter(Aquifer.Config::fluidLevelSpreadNoise),
               DensityFunction.CODEC.fieldOf("lava").forGetter(Aquifer.Config::lavaNoise),
               DensityFunction.CODEC.fieldOf("exclusion").forGetter(Aquifer.Config::exclusion),
               DensityFunction.CODEC.fieldOf("surface_level").forGetter(Aquifer.Config::surfaceLevel)
            )
            .apply(i, Aquifer.Config::new)
      );

      public Aquifer create(
         final DensitySamplerSet cachingSamplers,
         final PositionalRandomFactory positionalRandomFactory,
         final DensityVolume volume,
         final Aquifer.FluidPicker fluidRule
      ) {
         return new Aquifer.NoiseBasedAquifer(cachingSamplers, this, positionalRandomFactory, volume, fluidRule);
      }
   }

   interface FluidPicker {
      Aquifer.FluidStatus computeFluid(final int blockX, final int blockY, final int blockZ);
   }

   record FluidStatus(int fluidLevel, BlockState fluidType) {
      public BlockState at(final int blockY) {
         return blockY < this.fluidLevel ? this.fluidType : Blocks.AIR.defaultBlockState();
      }
   }

   class NoiseBasedAquifer implements Aquifer {
      private static final int X_RANGE = 10;
      private static final int Y_RANGE = 9;
      private static final int Z_RANGE = 10;
      private static final int X_SEPARATION = 6;
      private static final int Y_SEPARATION = 3;
      private static final int Z_SEPARATION = 6;
      private static final int X_SPACING = 16;
      private static final int Y_SPACING = 12;
      private static final int Z_SPACING = 16;
      private static final int X_SPACING_SHIFT = 4;
      private static final int Z_SPACING_SHIFT = 4;
      private static final int MAX_REASONABLE_DISTANCE_TO_AQUIFER_CENTER = 11;
      private static final double FLOWING_UPDATE_SIMULARITY = similarity(Mth.square(10), Mth.square(12));
      private static final int SAMPLE_OFFSET_X = -5;
      private static final int SAMPLE_OFFSET_Y = 1;
      private static final int SAMPLE_OFFSET_Z = -5;
      private static final int MIN_CELL_SAMPLE_X = 0;
      private static final int MIN_CELL_SAMPLE_Y = -1;
      private static final int MIN_CELL_SAMPLE_Z = 0;
      private static final int MAX_CELL_SAMPLE_X = 1;
      private static final int MAX_CELL_SAMPLE_Y = 1;
      private static final int MAX_CELL_SAMPLE_Z = 1;
      private final Bound barrierNoise;
      private final Bound fluidLevelFloodednessNoise;
      private final Bound fluidLevelSpreadNoise;
      private final Bound lavaNoise;
      private final PositionalRandomFactory positionalRandomFactory;
      private final Aquifer.@Nullable FluidStatus[] aquiferCache;
      private final long[] aquiferLocationCache;
      private final Aquifer.FluidPicker globalFluidPicker;
      private final Bound exclusion;
      private boolean shouldScheduleFluidUpdate;
      private final int skipSamplingAboveY;
      private final int minGridX;
      private final int minGridY;
      private final int minGridZ;
      private final int gridSizeX;
      private final int gridSizeY;
      private final int gridSizeZ;
      private final Bound surfaceLevel;
      private final Long2IntMap surfaceLevelCache = new Long2IntOpenHashMap();
      private static final int[][] SURFACE_SAMPLING_OFFSETS_IN_CHUNKS = new int[][]{
         {0, 0}, {-2, -1}, {-1, -1}, {0, -1}, {1, -1}, {-3, 0}, {-2, 0}, {-1, 0}, {1, 0}, {-2, 1}, {-1, 1}, {0, 1}, {1, 1}
      };

      private NoiseBasedAquifer(
         final DensitySamplerSet cachingSamplers,
         final Aquifer.Config config,
         final PositionalRandomFactory positionalRandomFactory,
         final DensityVolume volume,
         final Aquifer.FluidPicker globalFluidPicker
      ) {
         this.barrierNoise = cachingSamplers.get(config.barrierNoise());
         this.fluidLevelFloodednessNoise = cachingSamplers.get(config.fluidLevelFloodednessNoise());
         this.fluidLevelSpreadNoise = cachingSamplers.get(config.fluidLevelSpreadNoise());
         this.lavaNoise = cachingSamplers.get(config.lavaNoise());
         this.exclusion = cachingSamplers.get(config.exclusion());
         this.surfaceLevel = cachingSamplers.get(config.surfaceLevel());
         this.positionalRandomFactory = positionalRandomFactory;
         // W2: compute the grid in long; a wrapped volume origin must not produce a
         // gigantic cache. Sizes stay in the range a 16-block chunk can reach.
         long minGridXl = ((long)volume.minBlockX() - 5L) >> 4;
         long maxGridXl = (((long)volume.maxBlockX() - 5L) >> 4) + 1L;
         long sizeXl = maxGridXl - minGridXl + 1L;
         if (sizeXl <= 0L || sizeXl > 64L) {
            minGridXl = ((long)volume.minBlockX()) >> 4;
            maxGridXl = minGridXl;
            sizeXl = 1L;
         }
         this.minGridX = (int)Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE - 1L, minGridXl));
         this.globalFluidPicker = globalFluidPicker;
         this.gridSizeX = (int)sizeXl;
         long minGridYl = (((long)volume.minBlockY() + 1L) >> 3) - 1L;
         long maxGridYl = ((((long)volume.maxBlockY() + 1L) >> 3) + 1L);
         long sizeYl = maxGridYl - minGridYl + 1L;
         if (sizeYl <= 0L || sizeYl > 64L) {
            minGridYl = ((long)volume.minBlockY()) >> 3;
            sizeYl = 1L;
         }
         this.minGridY = (int)Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE - 1L, minGridYl));
         this.gridSizeY = (int)sizeYl;
         long minGridZl = ((long)volume.minBlockZ() - 5L) >> 4;
         long maxGridZl = (((long)volume.maxBlockZ() - 5L) >> 4) + 1L;
         long sizeZl = maxGridZl - minGridZl + 1L;
         if (sizeZl <= 0L || sizeZl > 64L) {
            minGridZl = ((long)volume.minBlockZ()) >> 4;
            sizeZl = 1L;
         }
         this.minGridZ = (int)Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE - 1L, minGridZl));
         this.gridSizeZ = (int)sizeZl;
         int totalGridSize = this.gridSizeX * this.gridSizeY * this.gridSizeZ;
         this.aquiferCache = new Aquifer.FluidStatus[totalGridSize];
         this.aquiferLocationCache = new long[totalGridSize];
         Arrays.fill(this.aquiferLocationCache, Long.MAX_VALUE);
         int maxAdjustedSurfaceLevel = this.adjustSurfaceLevel(
            this.maxSurfaceLevel((long)this.minGridX << 4, (long)this.minGridZ << 4, ((long)(this.minGridX + this.gridSizeX - 1) << 4) + 9L, ((long)(this.minGridZ + this.gridSizeZ - 1) << 4) + 9L)
         );
         int skipSamplingAboveGridY = gridY(maxAdjustedSurfaceLevel + 12) - -1;
         this.skipSamplingAboveY = fromGridY(skipSamplingAboveGridY, 11) - 1;
      }

      private int surfaceLevel(final int blockX, final int blockZ) {
         int quantizedX = QuartPos.toBlock(QuartPos.fromBlock(blockX));
         int quantizedZ = QuartPos.toBlock(QuartPos.fromBlock(blockZ));
         return this.surfaceLevelCache
            .computeIfAbsent(ChunkPos.pack(quantizedX, quantizedZ), k -> Mth.floor(this.surfaceLevel.sampleValue(quantizedX, 0, quantizedZ)));
      }

      private int maxSurfaceLevel(final long minBlockX, final long minBlockZ, final long maxBlockX, final long maxBlockZ) {
         long minQuartX = Math.floorDiv(minBlockX, 4L);
         long maxQuartX = Math.floorDiv(maxBlockX, 4L);
         long minQuartZ = Math.floorDiv(minBlockZ, 4L);
         long maxQuartZ = Math.floorDiv(maxBlockZ, 4L);
         // W2: grid math stays in long so the window stays ordered across 2^31.
         // DensityVolume still takes an int origin, so the origin is clamped into
         // the representable range; crossing the boundary is not yet correct.
         long quartSizeX = maxQuartX - minQuartX + 1L;
         long quartSizeZ = maxQuartZ - minQuartZ + 1L;
         if (quartSizeX <= 0L || quartSizeX > 1024L) {
            quartSizeX = 1L;
         }
         if (quartSizeZ <= 0L || quartSizeZ > 1024L) {
            quartSizeZ = 1L;
         }
         long originX = minQuartX * 4L;
         long originZ = minQuartZ * 4L;
         long maxOriginX = (long)Integer.MAX_VALUE - 4L * (quartSizeX - 1L);
         long maxOriginZ = (long)Integer.MAX_VALUE - 4L * (quartSizeZ - 1L);
         int quartOriginX = (int)Math.max((long)Integer.MIN_VALUE, Math.min(maxOriginX, originX));
         int quartOriginZ = (int)Math.max((long)Integer.MIN_VALUE, Math.min(maxOriginZ, originZ));
         DensityVolume volume = new DensityVolume(
            (int)quartSizeX, 1, (int)quartSizeZ, quartOriginX, 0, quartOriginZ, 4, 1, 4
         );
         ScopedDensityBuffer buffer = this.surfaceLevel.sampleVolume(volume);

         int var17;
         try {
            int maxY = Integer.MIN_VALUE;

            for (int z = 0; z < volume.sizeZ(); z++) {
               for (int x = 0; x < volume.sizeX(); x++) {
                  int surfaceLevel = Mth.floor(buffer.get(volume.indexUnchecked(x, 0, z)));
                  this.surfaceLevelCache.put(ChunkPos.pack(volume.blockX(x), volume.blockZ(z)), surfaceLevel);
                  if (surfaceLevel > maxY) {
                     maxY = surfaceLevel;
                  }
               }
            }

            var17 = maxY;
         } catch (Throwable var16) {
            if (buffer != null) {
               try {
                  buffer.close();
               } catch (Throwable var15) {
                  var16.addSuppressed(var15);
               }
            }

            throw var16;
         }

         if (buffer != null) {
            buffer.close();
         }

         return var17;
      }

      private int getIndex(final int gridX, final int gridY, final int gridZ) {
         long x = (long)gridX - this.minGridX;
         long y = (long)gridY - this.minGridY;
         long z = (long)gridZ - this.minGridZ;
         if (x < 0L || x >= this.gridSizeX || y < 0L || y >= this.gridSizeY || z < 0L || z >= this.gridSizeZ) {
            return -1;
         }
         return (int)((y * this.gridSizeZ + z) * this.gridSizeX + x);
      }

      @Override
      public @Nullable BlockState computeSubstance(final int blockX, final int blockY, final int blockZ, final double density) {
         if (density > 0.0) {
            this.shouldScheduleFluidUpdate = false;
            return null;
         }

         Aquifer.FluidStatus globalFluid = this.globalFluidPicker.computeFluid(blockX, blockY, blockZ);
         if (blockY > this.skipSamplingAboveY) {
            this.shouldScheduleFluidUpdate = false;
            return globalFluid.at(blockY);
         }

         if (globalFluid.at(blockY).is(Blocks.LAVA)) {
            this.shouldScheduleFluidUpdate = false;
            return SharedConstants.DEBUG_DISABLE_FLUID_GENERATION ? Blocks.AIR.defaultBlockState() : Blocks.LAVA.defaultBlockState();
         }

         int xAnchor = gridX((long)blockX - 5L);
         int yAnchor = gridY(blockY + 1);
         int zAnchor = gridZ((long)blockZ - 5L);
         int distanceSqr1 = Integer.MAX_VALUE;
         int distanceSqr2 = Integer.MAX_VALUE;
         int distanceSqr3 = Integer.MAX_VALUE;
         int distanceSqr4 = Integer.MAX_VALUE;
         int closestIndex1 = 0;
         int closestIndex2 = 0;
         int closestIndex3 = 0;
         int closestIndex4 = 0;

         for (int x1 = 0; x1 <= 1; x1++) {
            for (int y1 = -1; y1 <= 1; y1++) {
               for (int z1 = 0; z1 <= 1; z1++) {
                  int spacedGridX = xAnchor + x1;
                  int spacedGridY = yAnchor + y1;
                  int spacedGridZ = zAnchor + z1;
                  int index = this.getIndex(spacedGridX, spacedGridY, spacedGridZ);
                  if (index < 0) {
                     this.shouldScheduleFluidUpdate = false;
                     return globalFluid.at(blockY);
                  }
                  long existingLocation = this.aquiferLocationCache[index];
                  long location;
                  if (existingLocation != Long.MAX_VALUE) {
                     location = existingLocation;
                  } else {
                     RandomSource random = FarAquiferHelper.at(this.positionalRandomFactory, spacedGridX, spacedGridY, spacedGridZ);
                     location = BlockPos.asLong(
                        fromGridX(spacedGridX, random.nextInt(10)), fromGridY(spacedGridY, random.nextInt(9)), fromGridZ(spacedGridZ, random.nextInt(10))
                     );
                     this.aquiferLocationCache[index] = location;
                  }

                  int dx = BlockPos.getX(location) - blockX;
                  int dy = BlockPos.getY(location) - blockY;
                  int dz = BlockPos.getZ(location) - blockZ;
                  int newDistance = dx * dx + dy * dy + dz * dz;
                  if (distanceSqr1 >= newDistance) {
                     closestIndex4 = closestIndex3;
                     closestIndex3 = closestIndex2;
                     closestIndex2 = closestIndex1;
                     closestIndex1 = index;
                     distanceSqr4 = distanceSqr3;
                     distanceSqr3 = distanceSqr2;
                     distanceSqr2 = distanceSqr1;
                     distanceSqr1 = newDistance;
                  } else if (distanceSqr2 >= newDistance) {
                     closestIndex4 = closestIndex3;
                     closestIndex3 = closestIndex2;
                     closestIndex2 = index;
                     distanceSqr4 = distanceSqr3;
                     distanceSqr3 = distanceSqr2;
                     distanceSqr2 = newDistance;
                  } else if (distanceSqr3 >= newDistance) {
                     closestIndex4 = closestIndex3;
                     closestIndex3 = index;
                     distanceSqr4 = distanceSqr3;
                     distanceSqr3 = newDistance;
                  } else if (distanceSqr4 >= newDistance) {
                     closestIndex4 = index;
                     distanceSqr4 = newDistance;
                  }
               }
            }
         }

         Aquifer.FluidStatus closestStatus1 = this.getAquiferStatus(closestIndex1);
         double similarity12 = similarity(distanceSqr1, distanceSqr2);
         BlockState fluidState = closestStatus1.at(blockY);
         BlockState actualFluidState = SharedConstants.DEBUG_DISABLE_FLUID_GENERATION ? Blocks.AIR.defaultBlockState() : fluidState;
         if (similarity12 <= 0.0) {
            if (similarity12 >= FLOWING_UPDATE_SIMULARITY) {
               Aquifer.FluidStatus closestStatus2 = this.getAquiferStatus(closestIndex2);
               this.shouldScheduleFluidUpdate = !closestStatus1.equals(closestStatus2);
            } else {
               this.shouldScheduleFluidUpdate = false;
            }

            return actualFluidState;
         } else {
            if (fluidState.is(Blocks.WATER) && this.globalFluidPicker.computeFluid(blockX, blockY - 1, blockZ).at(blockY - 1).is(Blocks.LAVA)) {
               this.shouldScheduleFluidUpdate = true;
               return actualFluidState;
            }

            MutableDouble barrierNoiseValue = new MutableDouble(Double.NaN);
            Aquifer.FluidStatus closestStatus2 = this.getAquiferStatus(closestIndex2);
            double barrier12 = similarity12 * this.calculatePressure(blockX, blockY, blockZ, barrierNoiseValue, closestStatus1, closestStatus2);
            if (density + barrier12 > 0.0) {
               this.shouldScheduleFluidUpdate = false;
               return null;
            }

            Aquifer.FluidStatus closestStatus3 = this.getAquiferStatus(closestIndex3);
            double similarity13 = similarity(distanceSqr1, distanceSqr3);
            if (similarity13 > 0.0) {
               double barrier13 = similarity12
                  * similarity13
                  * this.calculatePressure(blockX, blockY, blockZ, barrierNoiseValue, closestStatus1, closestStatus3);
               if (density + barrier13 > 0.0) {
                  this.shouldScheduleFluidUpdate = false;
                  return null;
               }
            }

            double similarity23 = similarity(distanceSqr2, distanceSqr3);
            if (similarity23 > 0.0) {
               double barrier23 = similarity12
                  * similarity23
                  * this.calculatePressure(blockX, blockY, blockZ, barrierNoiseValue, closestStatus2, closestStatus3);
               if (density + barrier23 > 0.0) {
                  this.shouldScheduleFluidUpdate = false;
                  return null;
               }
            }

            boolean mayFlow12 = !closestStatus1.equals(closestStatus2);
            boolean mayFlow23 = similarity23 >= FLOWING_UPDATE_SIMULARITY && !closestStatus2.equals(closestStatus3);
            boolean mayFlow13 = similarity13 >= FLOWING_UPDATE_SIMULARITY && !closestStatus1.equals(closestStatus3);
            if (!mayFlow12 && !mayFlow23 && !mayFlow13) {
               this.shouldScheduleFluidUpdate = similarity13 >= FLOWING_UPDATE_SIMULARITY
                  && similarity(distanceSqr1, distanceSqr4) >= FLOWING_UPDATE_SIMULARITY
                  && !closestStatus1.equals(this.getAquiferStatus(closestIndex4));
            } else {
               this.shouldScheduleFluidUpdate = true;
            }

            return actualFluidState;
         }
      }

      @Override
      public boolean shouldScheduleFluidUpdate() {
         return this.shouldScheduleFluidUpdate;
      }

      private static double similarity(final int distanceSqr1, final int distanceSqr2) {
         double threshold = 25.0;
         return 1.0 - (distanceSqr2 - distanceSqr1) / 25.0;
      }

      private double calculatePressure(
         final int blockX,
         final int blockY,
         final int blockZ,
         final MutableDouble barrierNoiseValue,
         final Aquifer.FluidStatus statusClosest1,
         final Aquifer.FluidStatus statusClosest2
      ) {
         BlockState type1 = statusClosest1.at(blockY);
         BlockState type2 = statusClosest2.at(blockY);
         if ((!type1.is(Blocks.LAVA) || !type2.is(Blocks.WATER)) && (!type1.is(Blocks.WATER) || !type2.is(Blocks.LAVA))) {
            int fluidYDiff = Math.abs(statusClosest1.fluidLevel - statusClosest2.fluidLevel);
            if (fluidYDiff == 0) {
               return 0.0;
            }

            double averageFluidY = 0.5 * (statusClosest1.fluidLevel + statusClosest2.fluidLevel);
            double howFarAboveAverageFluidPoint = blockY + 0.5 - averageFluidY;
            double baseValue = fluidYDiff / 2.0;
            double topBias = 0.0;
            double furthestRocksFromTopBias = 2.5;
            double furthestHolesFromTopBias = 1.5;
            double bottomBias = 3.0;
            double furthestRocksFromBottomBias = 10.0;
            double furthestHolesFromBottomBias = 3.0;
            double distanceFromBarrierEdgeTowardsMiddle = baseValue - Math.abs(howFarAboveAverageFluidPoint);
            double gradient;
            if (howFarAboveAverageFluidPoint > 0.0) {
               double centerPoint = 0.0 + distanceFromBarrierEdgeTowardsMiddle;
               if (centerPoint > 0.0) {
                  gradient = centerPoint / 1.5;
               } else {
                  gradient = centerPoint / 2.5;
               }
            } else {
               double centerPoint = 3.0 + distanceFromBarrierEdgeTowardsMiddle;
               if (centerPoint > 0.0) {
                  gradient = centerPoint / 3.0;
               } else {
                  gradient = centerPoint / 10.0;
               }
            }

            double amplitude = 2.0;
            double noiseValue;
            if (!(gradient < -2.0) && !(gradient > 2.0)) {
               double currentNoiseValue = barrierNoiseValue.doubleValue();
               if (Double.isNaN(currentNoiseValue)) {
                  double barrierNoise = this.barrierNoise.sampleValue(blockX, blockY, blockZ);
                  barrierNoiseValue.setValue(barrierNoise);
                  noiseValue = barrierNoise;
               } else {
                  noiseValue = currentNoiseValue;
               }
            } else {
               noiseValue = 0.0;
            }

            return 2.0 * (noiseValue + gradient);
         } else {
            return 2.0;
         }
      }

      private static int gridX(final long blockCoord) {
         return (int)(blockCoord >> 4);
      }

      private static int fromGridX(final int gridCoord, final int blockOffset) {
         return (gridCoord << 4) + blockOffset;
      }

      private static int gridY(final int blockCoord) {
         return Math.floorDiv(blockCoord, 12);
      }

      private static int fromGridY(final int gridCoord, final int blockOffset) {
         return gridCoord * 12 + blockOffset;
      }

      private static int gridZ(final long blockCoord) {
         return (int)(blockCoord >> 4);
      }

      private static int fromGridZ(final int gridCoord, final int blockOffset) {
         return (gridCoord << 4) + blockOffset;
      }

      private Aquifer.FluidStatus getAquiferStatus(final int index) {
         Aquifer.FluidStatus oldStatus = this.aquiferCache[index];
         if (oldStatus != null) {
            return oldStatus;
         }

         long location = this.aquiferLocationCache[index];
         Aquifer.FluidStatus status = this.computeFluid(BlockPos.getX(location), BlockPos.getY(location), BlockPos.getZ(location));
         this.aquiferCache[index] = status;
         return status;
      }

      private Aquifer.FluidStatus computeFluid(final int x, final int y, final int z) {
         Aquifer.FluidStatus globalFluid = this.globalFluidPicker.computeFluid(x, y, z);
         int lowestPreliminarySurface = Integer.MAX_VALUE;
         int topOfAquiferCell = y + 12;
         int bottomOfAquiferCell = y - 12;
         boolean surfaceAtCenterIsUnderGlobalFluidLevel = false;

         for (int[] offset : SURFACE_SAMPLING_OFFSETS_IN_CHUNKS) {
            int sampleX = x + SectionPos.sectionToBlockCoord(offset[0]);
            int sampleZ = z + SectionPos.sectionToBlockCoord(offset[1]);
            int surfaceLevel = this.surfaceLevel(sampleX, sampleZ);
            int adjustedSurfaceLevel = this.adjustSurfaceLevel(surfaceLevel);
            boolean start = offset[0] == 0 && offset[1] == 0;
            if (start && bottomOfAquiferCell > adjustedSurfaceLevel) {
               return globalFluid;
            }

            boolean topOfAquiferCellPokesAboveSurface = topOfAquiferCell > adjustedSurfaceLevel;
            if (topOfAquiferCellPokesAboveSurface || start) {
               Aquifer.FluidStatus globalFluidAtSurface = this.globalFluidPicker.computeFluid(sampleX, adjustedSurfaceLevel, sampleZ);
               if (!globalFluidAtSurface.at(adjustedSurfaceLevel).isAir()) {
                  if (start) {
                     surfaceAtCenterIsUnderGlobalFluidLevel = true;
                  }

                  if (topOfAquiferCellPokesAboveSurface) {
                     return globalFluidAtSurface;
                  }
               }
            }

            lowestPreliminarySurface = Math.min(lowestPreliminarySurface, surfaceLevel);
         }

         int fluidSurfaceLevel = this.computeSurfaceLevel(x, y, z, globalFluid, lowestPreliminarySurface, surfaceAtCenterIsUnderGlobalFluidLevel);
         return new Aquifer.FluidStatus(fluidSurfaceLevel, this.computeFluidType(x, y, z, globalFluid, fluidSurfaceLevel));
      }

      private int adjustSurfaceLevel(final int preliminarySurfaceLevel) {
         return preliminarySurfaceLevel + 8;
      }

      private int computeSurfaceLevel(
         final int x,
         final int y,
         final int z,
         final Aquifer.FluidStatus globalFluid,
         final int lowestSurfaceLevel,
         final boolean surfaceAtCenterIsUnderGlobalFluidLevel
      ) {
         double partiallyFloodedness;
         double fullyFloodidness;
         if (this.exclusion.sampleValue(x, y, z) > 0.0) {
            partiallyFloodedness = -1.0;
            fullyFloodidness = -1.0;
         } else {
            int distanceBelowSurface = this.adjustSurfaceLevel(lowestSurfaceLevel) - y;
            int floodednessMaxDepth = 64;
            double floodednessFactor = surfaceAtCenterIsUnderGlobalFluidLevel ? Mth.clampedMap(distanceBelowSurface, 0.0, 64.0, 1.0, 0.0) : 0.0;
            double floodednessNoiseValue = Mth.clamp(this.fluidLevelFloodednessNoise.sampleValue(x, y, z), -1.0, 1.0);
            double fullyFloodedThreshold = Mth.map(floodednessFactor, 1.0, 0.0, -0.3, 0.8);
            double partiallyFloodedThreshold = Mth.map(floodednessFactor, 1.0, 0.0, -0.8, 0.4);
            partiallyFloodedness = floodednessNoiseValue - partiallyFloodedThreshold;
            fullyFloodidness = floodednessNoiseValue - fullyFloodedThreshold;
         }

         int fluidSurfaceLevel;
         if (fullyFloodidness > 0.0) {
            fluidSurfaceLevel = globalFluid.fluidLevel;
         } else if (partiallyFloodedness > 0.0) {
            fluidSurfaceLevel = this.computeRandomizedFluidSurfaceLevel(x, y, z, lowestSurfaceLevel);
         } else {
            fluidSurfaceLevel = DimensionType.WAY_BELOW_MIN_Y;
         }

         return fluidSurfaceLevel;
      }

      private int computeRandomizedFluidSurfaceLevel(final int x, final int y, final int z, final int lowestSurfaceLevel) {
         int fluidCellWidth = 16;
         int fluidCellHeight = 40;
         int fluidLevelCellX = Math.floorDiv(x, 16);
         int fluidLevelCellY = Math.floorDiv(y, 40);
         int fluidLevelCellZ = Math.floorDiv(z, 16);
         int fluidCellMiddleY = fluidLevelCellY * 40 + 20;
         int maxSpread = 10;
         double fluidLevelSpread = this.fluidLevelSpreadNoise.sampleValue(fluidLevelCellX, fluidLevelCellY, fluidLevelCellZ) * 10.0F;
         int fluidLevelSpreadQuantized = Mth.quantize(fluidLevelSpread, 3);
         int targetFluidSurfaceLevel = fluidCellMiddleY + fluidLevelSpreadQuantized;
         return Math.min(lowestSurfaceLevel, targetFluidSurfaceLevel);
      }

      private BlockState computeFluidType(final int x, final int y, final int z, final Aquifer.FluidStatus globalFluid, final int fluidSurfaceLevel) {
         BlockState fluidType = globalFluid.fluidType;
         if (fluidSurfaceLevel <= -10 && fluidSurfaceLevel != DimensionType.WAY_BELOW_MIN_Y && globalFluid.fluidType != Blocks.LAVA.defaultBlockState()) {
            int fluidTypeCellWidth = 64;
            int fluidTypeCellHeight = 40;
            int fluidTypeCellX = Math.floorDiv(x, 64);
            int fluidTypeCellY = Math.floorDiv(y, 40);
            int fluidTypeCellZ = Math.floorDiv(z, 64);
            double lavaNoiseValue = this.lavaNoise.sampleValue(fluidTypeCellX, fluidTypeCellY, fluidTypeCellZ);
            if (Math.abs(lavaNoiseValue) > 0.3) {
               fluidType = Blocks.LAVA.defaultBlockState();
            }
         }

         return fluidType;
      }
   }
}
