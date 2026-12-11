package com.farlands.g1.runtime;

import com.farlands.g1.util.FarProjection;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Spliterator;
import java.util.Spliterators;
import net.minecraft.core.BlockPos;

/** TreeFeature iterates vanilla HashSets, whose ordering depends on the position hash. */
public final class WorldgenTreePositions extends HashSet<BlockPos> {
    private final int originX = FarProjection.samplerIntX(0);
    private final int originZ = FarProjection.samplerIntZ(0);

    private BlockPos absolute(BlockPos pos) {
        return new BlockPos(pos.getX() + originX, pos.getY(), pos.getZ() + originZ);
    }

    private BlockPos local(BlockPos pos) {
        return new BlockPos(pos.getX() - originX, pos.getY(), pos.getZ() - originZ);
    }

    @Override
    public boolean add(BlockPos pos) {
        return super.add(absolute(pos));
    }

    @Override
    public boolean contains(Object pos) {
        return pos instanceof BlockPos block && super.contains(absolute(block));
    }

    @Override
    public boolean remove(Object pos) {
        return pos instanceof BlockPos block && super.remove(absolute(block));
    }

    @Override
    public Iterator<BlockPos> iterator() {
        Iterator<BlockPos> absolutePositions = super.iterator();
        return new Iterator<>() {
            @Override public boolean hasNext() { return absolutePositions.hasNext(); }
            @Override public BlockPos next() { return local(absolutePositions.next()); }
            @Override public void remove() { absolutePositions.remove(); }
        };
    }

    @Override
    public Spliterator<BlockPos> spliterator() {
        return Spliterators.spliterator(this, Spliterator.DISTINCT);
    }

    @Override
    public Object[] toArray() {
        return toArray(new Object[size()]);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T[] toArray(T[] target) {
        int size = size();
        T[] result = target.length < size ? Arrays.copyOf(target, size) : target;
        int index = 0;
        for (BlockPos pos : this) {
            result[index++] = (T) pos;
        }
        if (result.length > index) {
            result[index] = null;
        }
        return result;
    }
}
