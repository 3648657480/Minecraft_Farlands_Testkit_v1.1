package com.farlands.g1.window;

import com.farlands.g1.window.MovingOrigin.Address;
import com.mojang.logging.LogUtils;
import java.math.BigInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;

/** Reads local X/Z through the current absolute Level backing store. Y is unchanged. */
public final class LocalBlockLookup {
    public static final boolean PROBE = Boolean.getBoolean("farlands.rebase.probe");
    private static final Logger LOGGER = LogUtils.getLogger();

    private LocalBlockLookup() {}

    public static BlockState getBlockState(Level level, Address origin, int x, int y, int z) {
        long absoluteX = origin.x().shiftLeft(4).add(BigInteger.valueOf(x)).longValueExact();
        long absoluteZ = origin.z().shiftLeft(4).add(BigInteger.valueOf(z)).longValueExact();
        BlockState state = level.getBlockState(absolutePosition(absoluteX, y, absoluteZ));
        if (PROBE) {
            LOGGER.info("[RebaseProbe v1] level={} originSectionXZ=({},{}) local=({},{},{}) absolute=({},{},{}) state={}",
                    level.dimension().identifier(), origin.x(), origin.z(), x, y, z,
                    absoluteX, y, absoluteZ, state);
        }
        return state;
    }

    private static BlockPos absolutePosition(long x, int y, long z) {
        if (x >= Integer.MIN_VALUE && x <= Integer.MAX_VALUE
                && z >= Integer.MIN_VALUE && z <= Integer.MAX_VALUE) {
            return new BlockPos(Math.toIntExact(x), y, Math.toIntExact(z));
        }
        try {
            return BlockPos.class.getConstructor(long.class, long.class, long.class)
                    .newInstance(x, (long) y, z);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Wide BlockPos constructor required for rebase lookup", e);
        }
    }
}
