package com.farlands.g1.window.storage;

import com.farlands.g1.window.FrameCoordinates;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;

/** Translates serialized block positions before codecs narrow them to int. */
public final class FramePositionTags {
    private FramePositionTags() {}

    public static CompoundTag chunk(CompoundTag source, FrameCoordinates frame, boolean save) {
        if (frame.isIdentity()) {
            return source;
        }
        CompoundTag tag = source.copy();
        tag.getLong("xPos").ifPresent(x -> number(tag, "xPos",
                save ? frame.absoluteChunkX(Math.toIntExact(x)) : frame.localChunkX(x)));
        tag.getLong("zPos").ifPresent(z -> number(tag, "zPos",
                save ? frame.absoluteChunkZ(Math.toIntExact(z)) : frame.localChunkZ(z)));
        for (String key : new String[]{"block_ticks", "fluid_ticks", "block_entities"}) {
            for (var element : tag.getListOrEmpty(key)) {
                if (element instanceof CompoundTag entry) {
                    blockPosition(entry, frame, save);
                    if (key.equals("block_entities")) {
                        blockEntityReferences(entry, frame, save);
                    }
                }
            }
        }
        FrameEntityPositions.entities(tag, "entities", frame, save);
        return tag;
    }

    public static CompoundTag blockEntity(CompoundTag source, FrameCoordinates frame, boolean save) {
        if (frame.isIdentity()) {
            return source;
        }
        CompoundTag tag = source.copy();
        blockPosition(tag, frame, save);
        blockEntityReferences(tag, frame, save);
        return tag;
    }

    private static void blockPosition(CompoundTag entry, FrameCoordinates frame, boolean save) {
        entry.getLong("x").ifPresent(x -> number(entry, "x",
                save ? frame.blocks().blockXFromLocal(Math.toIntExact(x)) : frame.blocks().localBlockX(x)));
        entry.getLong("z").ifPresent(z -> number(entry, "z",
                save ? frame.blocks().blockZFromLocal(Math.toIntExact(z)) : frame.blocks().localBlockZ(z)));
    }

    private static void blockEntityReferences(CompoundTag entry, FrameCoordinates frame, boolean save) {
        vector(entry, "exit_portal", frame, save);
        vector(entry, "flower_pos", frame, save);
        for (var element : entry.getListOrEmpty("bees")) {
            if (element instanceof CompoundTag bee) {
                bee.getCompound("entity_data").ifPresent(data -> hiveOccupant(data, frame, save));
            }
        }
        for (String list : new String[]{"errors", "cursors"}) {
            for (var element : entry.getListOrEmpty(list)) {
                if (element instanceof CompoundTag record) {
                    vector(record, "pos", frame, save);
                }
            }
        }
        entry.getCompound("listener").ifPresent(listener -> {
            listener.getCompound("event").ifPresent(event -> vibrationPosition(event, frame, save));
            listener.getCompound("selector").flatMap(selector -> selector.getCompound("event"))
                    .ifPresent(event -> vibrationPosition(event, frame, save));
        });
    }

    public static void hiveOccupant(CompoundTag entity, FrameCoordinates frame, boolean save) {
        if (frame.isIdentity()) {
            return;
        }
        vector(entity, "flower_pos", frame, save);
        vector(entity, "hive_pos", frame, save);
    }

    private static void vibrationPosition(CompoundTag event, FrameCoordinates frame, boolean save) {
        event.getList("pos").filter(pos -> pos.size() == 3).ifPresent(pos -> {
            double direction = save ? 1 : -1;
            pos.getDouble(0).ifPresent(x -> pos.set(0,
                    DoubleTag.valueOf(x + direction * frame.blocks().blockXFromLocal(0))));
            pos.getDouble(2).ifPresent(z -> pos.set(2,
                    DoubleTag.valueOf(z + direction * frame.blocks().blockZFromLocal(0))));
        });
    }

    public static CompoundTag poi(CompoundTag source, FrameCoordinates frame, boolean save) {
        if (frame.isIdentity()) {
            return source;
        }
        CompoundTag tag = source.copy();
        CompoundTag sections = tag.getCompoundOrEmpty("Sections");
        for (String key : sections.keySet()) {
            for (var element : sections.getCompoundOrEmpty(key).getListOrEmpty("Records")) {
                if (element instanceof CompoundTag entry) {
                    vector(entry, "pos", frame, save);
                }
            }
        }
        return tag;
    }

    private static void vector(CompoundTag tag, String key, FrameCoordinates frame, boolean save) {
        long[] xyz = tag.getLongArray(key).orElse(null);
        if (xyz == null) {
            int[] ints = tag.getIntArray(key).orElse(null);
            if (ints == null || ints.length != 3) {
                return;
            }
            xyz = new long[]{ints[0], ints[1], ints[2]};
        }
        if (xyz.length != 3) {
            return;
        }
        long x = save ? frame.blocks().blockXFromLocal(Math.toIntExact(xyz[0])) : frame.blocks().localBlockX(xyz[0]);
        long z = save ? frame.blocks().blockZFromLocal(Math.toIntExact(xyz[2])) : frame.blocks().localBlockZ(xyz[2]);
        if ((int) x == x && (int) z == z) {
            tag.putIntArray(key, new int[]{(int) x, Math.toIntExact(xyz[1]), (int) z});
        } else {
            tag.putLongArray(key, new long[]{x, xyz[1], z});
        }
    }

    private static void number(CompoundTag tag, String key, long value) {
        if ((int) value == value) {
            tag.putInt(key, (int) value);
        } else {
            tag.putLong(key, value);
        }
    }
}
