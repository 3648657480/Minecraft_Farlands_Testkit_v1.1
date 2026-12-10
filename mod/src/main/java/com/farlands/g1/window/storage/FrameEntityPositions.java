package com.farlands.g1.window.storage;

import com.farlands.g1.window.FrameCoordinates;
import com.mojang.logging.LogUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

/** Pos is absolute on disk. Once the level frame exists, decode Pos into local coordinates exactly once. */
public final class FrameEntityPositions {
    private static final Logger LOGGER = LogUtils.getLogger();

    private FrameEntityPositions() {}

    public static Vec3 translate(Vec3 pos, FrameCoordinates frame, boolean save) {
        if (frame.isIdentity()) {
            return pos;
        }
        double dx = frame.blocks().blockXFromLocal(0).doubleValue();
        double dz = frame.blocks().blockZFromLocal(0).doubleValue();
        return new Vec3(save ? pos.x + dx : pos.x - dx, pos.y, save ? pos.z + dz : pos.z - dz);
    }

    public static void position(CompoundTag tag, FrameCoordinates frame, boolean save) {
        if (!frame.isIdentity()) {
            tag.read("Pos", Vec3.CODEC).ifPresent(pos -> tag.store("Pos", Vec3.CODEC, translate(pos, frame, save)));
        }
    }

    public static void entity(CompoundTag tag, FrameCoordinates frame, boolean save) {
        if (!frame.isIdentity()) {
            position(tag, frame, save);
            entities(tag, "Passengers", frame, save);
        }
    }

    public static void entities(CompoundTag tag, String key, FrameCoordinates frame, boolean save) {
        if (!frame.isIdentity()) {
            for (var element : tag.getListOrEmpty(key)) {
                if (element instanceof CompoundTag entry) {
                    entity(entry, frame, save);
                }
            }
        }
    }

    public static void player(CompoundTag tag, ServerLevel level, boolean save) {
        player(tag, level, FrameCoordinates.of(level), save);
    }

    public static void player(CompoundTag tag, ServerLevel level, FrameCoordinates frame, boolean save) {
        if (!frame.isIdentity()) {
            position(tag, frame, save);
            tag.getCompound("RootVehicle").flatMap(vehicle -> vehicle.getCompound("Entity"))
                    .ifPresent(vehicle -> entity(vehicle, frame, save));
        }
        // A pearl may belong to a shifted dimension even when the player's frame is zero.
        for (var element : tag.getListOrEmpty("ender_pearls")) {
            if (element instanceof CompoundTag pearl) {
                pearl.read("ender_pearl_dimension", Level.RESOURCE_KEY_CODEC)
                        .map(level.getServer()::getLevel)
                        .ifPresent(pearlLevel -> entity(pearl, FrameCoordinates.of(pearlLevel), save));
            }
        }
    }

    public static double verify(Entity entity, Vec3 saved, FrameCoordinates frame) {
        Vec3 absolute = translate(entity.position(), frame, true);
        double squared = absolute.distanceToSqr(saved);
        if (!(squared < 1e-12)) {
            throw new IllegalStateException("[Frame] entity-save-v1 position mismatch uuid=" + entity.getUUID()
                    + " saved=" + saved + " loaded=" + absolute + " frame=" + frame.sectionOrigin());
        }
        return Math.sqrt(squared);
    }

    public static void report(Entity entity, double error) {
        LOGGER.info("[Frame] entity-save-v1 position ok type={} uuid={} error={}",
                entity.getType(), entity.getUUID(), error);
    }
}
