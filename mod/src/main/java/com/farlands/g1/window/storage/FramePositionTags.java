package com.farlands.g1.window.storage;

import com.farlands.g1.window.FrameCoordinates;
import net.minecraft.nbt.CompoundTag;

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
                    entry.getLong("x").ifPresent(x -> number(entry, "x",
                            save ? frame.blocks().blockXFromLocal(Math.toIntExact(x)) : frame.blocks().localBlockX(x)));
                    entry.getLong("z").ifPresent(z -> number(entry, "z",
                            save ? frame.blocks().blockZFromLocal(Math.toIntExact(z)) : frame.blocks().localBlockZ(z)));
                    if (key.equals("block_entities")) {
                        vector(entry, "exit_portal", frame, save);
                    }
                }
            }
        }
        return tag;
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
