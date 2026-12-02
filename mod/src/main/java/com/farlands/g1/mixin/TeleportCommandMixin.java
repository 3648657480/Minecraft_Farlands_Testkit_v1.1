package com.farlands.g1.mixin;

import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.window.LocalGenerationBounds;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.logging.LogUtils;
import java.util.Collection;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.coordinates.Coordinates;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.commands.LookAt;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import net.minecraft.server.commands.TeleportCommand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(TeleportCommand.class)
public class TeleportCommandMixin {
    @Unique private static final Logger FARLANDS_TELEPORT_LOGGER = LogUtils.getLogger();
    @Unique private static final boolean FARLANDS_CHECK_TELEPORT =
            Boolean.parseBoolean(System.getProperty("farlands.frame.teleport.check", "true"));
    @Unique private static final double FARLANDS_TELEPORT_EPSILON = 1e-6;
    @Unique private static final DynamicCommandExceptionType FARLANDS_OUTSIDE_FRAME =
            new DynamicCommandExceptionType(detail -> Component.literal(
                    "Teleport target is outside the current frame's local generation bounds: " + detail));

    @Shadow
    private static void performTeleport(CommandSourceStack source, Entity entity, ServerLevel level,
            double x, double y, double z, Set<Relative> relatives, float yaw, float pitch, LookAt lookAt)
            throws CommandSyntaxException {
        throw new AssertionError();
    }

    @Redirect(method = "teleportToPos", require = 2, allow = 2, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/commands/TeleportCommand;performTeleport("
                    + "Lnet/minecraft/commands/CommandSourceStack;Lnet/minecraft/world/entity/Entity;"
                    + "Lnet/minecraft/server/level/ServerLevel;DDDLjava/util/Set;FF"
                    + "Lnet/minecraft/server/commands/LookAt;)V"))
    private static void farlands$teleportToPosition(CommandSourceStack source, Entity entity, ServerLevel level,
            double x, double y, double z, Set<Relative> relatives, float yaw, float pitch, LookAt lookAt,
            CommandSourceStack commandSource, Collection<? extends Entity> targets, ServerLevel destination,
            Coordinates position, Coordinates rotation, LookAt facing) throws CommandSyntaxException {
        Vec3 target = farlands$absoluteTarget(position, new Vec3(x, y, z), source.getLevel());
        FrameCoordinates frame = FrameCoordinates.of(level);
        Vec3 local = target.subtract(farlands$blockOffset(frame));
        farlands$teleport(source, entity, level, target, local, frame, relatives, yaw, pitch, lookAt);
    }

    @Redirect(method = "teleportToEntity", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/commands/TeleportCommand;performTeleport("
                    + "Lnet/minecraft/commands/CommandSourceStack;Lnet/minecraft/world/entity/Entity;"
                    + "Lnet/minecraft/server/level/ServerLevel;DDDLjava/util/Set;FF"
                    + "Lnet/minecraft/server/commands/LookAt;)V"))
    private static void farlands$teleportToEntity(CommandSourceStack source, Entity entity, ServerLevel level,
            double x, double y, double z, Set<Relative> relatives, float yaw, float pitch, LookAt lookAt)
            throws CommandSyntaxException {
        FrameCoordinates frame = FrameCoordinates.of(level);
        Vec3 local = new Vec3(x, y, z);
        farlands$teleport(source, entity, level, local.add(farlands$blockOffset(frame)), local, frame,
                relatives, yaw, pitch, lookAt);
    }

    @Unique
    private static void farlands$teleport(CommandSourceStack source, Entity entity, ServerLevel level,
            Vec3 target, Vec3 local, FrameCoordinates frame, Set<Relative> relatives,
            float yaw, float pitch, LookAt lookAt) throws CommandSyntaxException {
        // Teleport can enqueue destination chunks before a tick can publish a new frame.
        if (!LocalGenerationBounds.contains(local.x, local.z)) {
            throw FARLANDS_OUTSIDE_FRAME.create("local=" + local + ", origin=" + frame.sectionOrigin());
        }
        performTeleport(source, entity, level, local.x, local.y, local.z, relatives, yaw, pitch, lookAt);
        if (!(entity instanceof ServerPlayer player) || player.isRemoved()) {
            return;
        }
        var origin = frame.absoluteChunk(0, 0);
        FARLANDS_TELEPORT_LOGGER.info("[Frame] teleport target=({},{},{}) local=({},{},{}) origin=({},{},{})",
                target.x, target.y, target.z, local.x, local.y, local.z, origin.x(), 0, origin.z());
        if (FARLANDS_CHECK_TELEPORT) {
            Vec3 actualLocal = new Vec3(player.getX(), player.getY(), player.getZ());
            Vec3 actual = actualLocal.add(farlands$blockOffset(frame));
            if (!(Math.abs(actual.x - target.x) < FARLANDS_TELEPORT_EPSILON
                    && Math.abs(actual.y - target.y) < FARLANDS_TELEPORT_EPSILON
                    && Math.abs(actual.z - target.z) < FARLANDS_TELEPORT_EPSILON)) {
                throw new IllegalStateException("[Frame] teleport mismatch actual=" + actual
                        + " target=" + target + " actualLocal=" + actualLocal + " origin=(" + origin.x() + ",0," + origin.z() + ")");
            }
        }
    }

    @Redirect(method = "lambda$register$6", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/commands/arguments/coordinates/Vec3Argument;getVec3("
                    + "Lcom/mojang/brigadier/context/CommandContext;Ljava/lang/String;)"
                    + "Lnet/minecraft/world/phys/Vec3;"))
    private static Vec3 farlands$facingPosition(CommandContext<CommandSourceStack> context, String argument) {
        CommandSourceStack source = context.getSource();
        Coordinates position = Vec3Argument.getCoordinates(context, argument);
        Vec3 target = farlands$absoluteTarget(position, position.getPosition(source), source.getLevel());
        return target.subtract(farlands$blockOffset(FrameCoordinates.of(source.getLevel())));
    }

    @Unique
    private static Vec3 farlands$absoluteTarget(Coordinates position, Vec3 resolved, ServerLevel sourceLevel) {
        Vec3 origin = farlands$blockOffset(FrameCoordinates.of(sourceLevel));
        return resolved.add(position.isXRelative() ? origin.x : 0, 0, position.isZRelative() ? origin.z : 0);
    }

    @Unique
    private static Vec3 farlands$blockOffset(FrameCoordinates frame) {
        return new Vec3(frame.blocks().blockXFromLocal(0), 0, frame.blocks().blockZFromLocal(0));
    }

    /** Horizontal bounds are checked after projecting the target into the destination frame. */
    @Redirect(
        method = "performTeleport",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;isInSpawnableBounds(Lnet/minecraft/core/BlockPos;)Z")
    )
    private static boolean farlands$spawnableBounds(BlockPos pos) {
        return true;
    }
}
