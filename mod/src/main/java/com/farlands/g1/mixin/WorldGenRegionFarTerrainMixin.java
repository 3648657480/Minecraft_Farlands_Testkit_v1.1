package com.farlands.g1.mixin;

import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.worldgen.FarTerrainProvider;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keeps the absolute Overworld terrain's sky clear during feature placement. */
@Mixin(WorldGenRegion.class)
abstract class WorldGenRegionFarTerrainMixin {
    @Shadow @Final private ChunkStep generatingStep;
    @Shadow @Final private ServerLevel level;

    @Inject(method = "setBlock", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/ChunkAccess;"
            + "setBlockState(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)"
            + "Lnet/minecraft/world/level/block/state/BlockState;"), cancellable = true)
    private void farlands$keepSkyClear(BlockPos pos, BlockState state, int flags, int recursion,
            CallbackInfoReturnable<Boolean> cir, @Local ChunkAccess chunk) {
        if (generatingStep.targetStatus() != ChunkStatus.FEATURES || state.isAir()
                || level.dimension() != Level.OVERWORLD) {
            return;
        }
        var frame = FrameCoordinates.of(level);
        if (frame.isIdentity() || !(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator)) {
            return;
        }
        var local = chunk.getPos();
        if (!FarTerrainProvider.requiresAbsoluteSampling(frame.absoluteChunkX(local.x()), frame.absoluteChunkZ(local.z()))) {
            return;
        }

        // Use the generation heightmap for proto chunks and the persisted heightmap for loaded neighbors.
        var floor = chunk.hasPrimedHeightmap(Heightmap.Types.OCEAN_FLOOR_WG)
                ? Heightmap.Types.OCEAN_FLOOR_WG : Heightmap.Types.OCEAN_FLOOR;
        int ground = chunk.getHeight(floor, SectionPos.sectionRelative(pos.getX()), SectionPos.sectionRelative(pos.getZ()));
        if (pos.getY() > ground) {
            cir.setReturnValue(false);
        }
    }
}
