package net.minecraft.world.level.levelgen;

import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextMap;
import net.minecraft.util.context.ContextMap.Builder;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.blending.Blender.OutputBuffer;
import net.minecraft.world.level.levelgen.densityfunction.DensityBufferPool;
import net.minecraft.world.level.levelgen.densityfunction.DensitySamplerSet;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import org.jspecify.annotations.Nullable;

public class NoiseChunk implements AutoCloseable {
   private final RandomState randomState;
   private final DensityVolume volume;
   private final long minBlockX;
   private final long minBlockZ;
   private final Aquifer aquifer;
   private final DensityBufferPool bufferPool;
   private final DensitySamplerSet cachingSamplers;

   public NoiseChunk(
      final RandomState randomState,
      final @Nullable Beardifier beardifier,
      final NoiseGeneratorSettings settings,
      final Aquifer.FluidPicker globalFluidPicker,
      final Blender blender,
      final DensityVolume volume
   ) {
      this(randomState, beardifier, settings, globalFluidPicker, blender, volume, volume.minBlockX(), volume.minBlockZ());
   }

   public NoiseChunk(
      final RandomState randomState,
      final @Nullable Beardifier beardifier,
      final NoiseGeneratorSettings settings,
      final Aquifer.FluidPicker globalFluidPicker,
      final Blender blender,
      final DensityVolume volume,
      final long minBlockX,
      final long minBlockZ
   ) {
      this.minBlockX = minBlockX;
      this.minBlockZ = minBlockZ;
      this.randomState = randomState;
      this.volume = volume;
      this.bufferPool = randomState.acquireDensityBufferPool();
      Builder samplerUserFields = ContextMap.builder().set(Beardifier.CONTEXT_KEY, beardifier);
      if (!blender.isEmpty()) {
         OutputBuffer blendBuffer = blender.blendOffsetAndFactor(volume);
         samplerUserFields.set(Blender.CONTEXT_KEY, blender)
            .set(Blender.ALPHA_KEY, blendBuffer.createAlphaSampler())
            .set(Blender.OFFSET_KEY, blendBuffer.createOffsetSampler());
      }

      this.cachingSamplers = randomState.samplersWithContext(
         SamplerContext.builder().setUserFields(samplerUserFields.build()).useBufferArena(this.bufferPool).enableCaches().build()
      );
      if (settings.aquifers().isPresent()) {
         this.aquifer = ((Aquifer.Config)settings.aquifers().get())
            .create(this.cachingSamplers, randomState.getOrCreateRandomFactory(Identifier.withDefaultNamespace("aquifer")), volume, globalFluidPicker);
      } else {
         this.aquifer = Aquifer.createDisabled(globalFluidPicker);
      }
   }

   public long minBlockX() {
      return this.minBlockX;
   }

   public long minBlockZ() {
      return this.minBlockZ;
   }

   public DensityVolume volume() {
      return this.volume;
   }

   public Aquifer aquifer() {
      return this.aquifer;
   }

   public DensitySamplerSet cachingSamplers() {
      return this.cachingSamplers;
   }

   @Override
   public void close() {
      this.randomState.releaseDensityBufferPool(this.bufferPool);
   }
}
