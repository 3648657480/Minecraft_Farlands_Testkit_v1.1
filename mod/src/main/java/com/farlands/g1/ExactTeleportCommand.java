package com.farlands.g1;

import com.farlands.g1.mixin.TeleportCommandInvoker;
import com.farlands.g1.window.ExactPosition;
import com.farlands.g1.window.FarTeleport;
import com.farlands.g1.window.FrameCoordinates;
import com.farlands.g1.window.LocalGenerationBounds;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.logging.LogUtils;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Relative;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class ExactTeleportCommand {
    private static final SimpleCommandExceptionType INVALID_POSITION =
            new SimpleCommandExceptionType(Component.translatable("commands.teleport.invalidPosition"));

    private ExactTeleportCommand() {}

    public static int teleport(CommandSourceStack source, Entity entity, ExactPosition target, String raw)
            throws CommandSyntaxException {
        long start = System.nanoTime();
        FarTeleport.requireActive(entity);
        // Preserve the existing finite target gate and the runtime frame's zero Y origin.
        double y = target.y().doubleValue();
        if (!Double.isFinite(target.x().doubleValue()) || !Double.isFinite(target.z().doubleValue())
                || !Double.isFinite(y) || Math.abs(y) > Integer.MAX_VALUE
                || !Level.isInSpawnableBounds(BlockPos.containing(0, y, 0))) {
            throw INVALID_POSITION.create();
        }

        var level = source.getLevel();
        var current = FrameCoordinates.of(level);
        var currentLocal = target.local(current);
        boolean needsFrame = !LocalGenerationBounds.contains(currentLocal.x, currentLocal.z);
        var destination = needsFrame ? target.destinationFrame() : current;
        var local = needsFrame ? target.local(destination) : currentLocal;
        if (!LocalGenerationBounds.contains(local.x, local.z)) throw INVALID_POSITION.create();

        FarTeleport.Completion complete = () -> {
            TeleportCommandInvoker.farlands$performTeleport(source, entity, level, local.x, local.y, local.z,
                    Set.of(Relative.Y_ROT, Relative.X_ROT), entity.getYRot(), entity.getXRot(), null);
            Entity actual = entity.isRemoved() ? level.getEntityInAnyDimension(entity.getUUID()) : entity;
            var origin = FrameCoordinates.of(level).sectionOrigin();
            if (actual == null || actual.level() != level || !origin.equals(destination.sectionOrigin())
                    || !samePosition(actual.position(), local)) {
                throw new IllegalStateException("[Frame] exact teleport mismatch target=" + target
                        + " local=" + local + " origin=" + origin);
            }
            source.sendSuccess(() -> Component.literal("Teleported " + actual.getName().getString()
                    + " to absolute " + target), true);
            LogUtils.getLogger().info("[Frame] tp-exact raw={} absolute={} origin=({},{},{}) local=({},{},{}) ms={}",
                    raw, target, origin.x(), origin.y(), origin.z(), actual.getX(), actual.getY(), actual.getZ(),
                    (System.nanoTime() - start) / 1_000_000.0);
        };
        if (needsFrame) {
            ((FarTeleport.Access) level).farlands$requestTeleport(
                    new FarTeleport(source, entity, level, destination, local, start, complete));
            source.sendSuccess(() -> Component.literal("Teleport queued; waiting for destination frame"), false);
        } else {
            complete.run();
        }
        return 1;
    }

    private static boolean samePosition(Vec3 actual, Vec3 expected) {
        return actual.x == expected.x && actual.y == expected.y && actual.z == expected.z;
    }
}
