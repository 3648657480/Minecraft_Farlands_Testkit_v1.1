package net.minecraft.core;

import com.google.common.base.MoreObjects;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import io.netty.buffer.ByteBuf;
import java.util.stream.IntStream;
import javax.annotation.concurrent.Immutable;
import net.minecraft.core.Direction.Axis;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import org.joml.Vector3i;

/**
 * W2: coordinates are stored as long. The original int accessors remain for
 * legacy callers (they truncate exactly like before); long-aware code uses
 * {@link #getLongX()} and friends.
 */
@Immutable
public class Vec3i implements Comparable<Vec3i> {
   public static final Codec<Vec3i> CODEC = Codec.INT_STREAM
      .comapFlatMap(
         input -> Util.fixedSize(input, 3).map(ints -> new Vec3i(ints[0], ints[1], ints[2])), pos -> IntStream.of(pos.getX(), pos.getY(), pos.getZ())
      );
   public static final StreamCodec<ByteBuf, Vec3i> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT, Vec3i::getX, ByteBufCodecs.VAR_INT, Vec3i::getY, ByteBufCodecs.VAR_INT, Vec3i::getZ, Vec3i::new
   );
   public static final Vec3i ZERO = new Vec3i(0, 0, 0);
   private long x;
   private long y;
   private long z;

   public static Codec<Vec3i> offsetCodec(final int maxOffsetPerAxis) {
      return CODEC.validate(
         value -> Math.abs(value.getX()) <= maxOffsetPerAxis && Math.abs(value.getY()) <= maxOffsetPerAxis && Math.abs(value.getZ()) <= maxOffsetPerAxis
            ? DataResult.success(value)
            : DataResult.error(() -> "Position out of range, expected at most " + maxOffsetPerAxis + ": " + value)
      );
   }

   public Vec3i(final int x, final int y, final int z) {
      this.x = x;
      this.y = y;
      this.z = z;
   }

   public Vec3i(final long x, final long y, final long z) {
      this.x = x;
      this.y = y;
      this.z = z;
   }

   @Override
   public boolean equals(final Object o) {
      if (this == o) {
         return true;
      } else {
         return !(o instanceof Vec3i vec3i) ? false : this.x == vec3i.x && this.y == vec3i.y && this.z == vec3i.z;
      }
   }

   @Override
   public int hashCode() {
      return (int)((this.y + this.z * 31L) * 31L + this.x);
   }

   public int compareTo(final Vec3i pos) {
      if (this.y == pos.y) {
         return this.z == pos.z ? Long.compare(this.x, pos.x) : Long.compare(this.z, pos.z);
      } else {
         return Long.compare(this.y, pos.y);
      }
   }

   public final int getX() {
      return (int)this.x;
   }

   public final int getY() {
      return (int)this.y;
   }

   public final int getZ() {
      return (int)this.z;
   }

   public double getRealX() {
      return (double)this.x;
   }

   public double getRealY() {
      return (double)this.y;
   }

   public double getRealZ() {
      return (double)this.z;
   }

   public long getLongX() {
      return this.x;
   }

   public long getLongY() {
      return this.y;
   }

   public long getLongZ() {
      return this.z;
   }

   protected Vec3i setX(final int x) {
      this.x = x;
      return this;
   }

   protected Vec3i setY(final int y) {
      this.y = y;
      return this;
   }

   protected Vec3i setZ(final int z) {
      this.z = z;
      return this;
   }

   public Vec3i setLongX(final long x) {
      this.x = x;
      return this;
   }

   public Vec3i setLongY(final long y) {
      this.y = y;
      return this;
   }

   public Vec3i setLongZ(final long z) {
      this.z = z;
      return this;
   }

   public Vec3i offset(final int x, final int y, final int z) {
      return x == 0 && y == 0 && z == 0 ? this : new Vec3i(this.x + x, this.y + y, this.z + z);
   }

   public Vec3i offset(final long x, final long y, final long z) {
      return x == 0L && y == 0L && z == 0L ? this : new Vec3i(this.x + x, this.y + y, this.z + z);
   }

   public Vec3i offset(final Vec3i vec) {
      return this.offset(vec.x, vec.y, vec.z);
   }

   public Vec3i subtract(final Vec3i vec) {
      return new Vec3i(this.x - vec.x, this.y - vec.y, this.z - vec.z);
   }

   public Vec3i multiply(final int scale) {
      if (scale == 1) {
         return this;
      } else {
         return scale == 0 ? ZERO : new Vec3i(this.x * scale, this.y * scale, this.z * scale);
      }
   }

   public Vec3i multiply(final int xScale, final int yScale, final int zScale) {
      return new Vec3i(this.x * xScale, this.y * yScale, this.z * zScale);
   }

   public Vec3i above() {
      return this.above(1);
   }

   public Vec3i above(final int steps) {
      return this.relative(Direction.UP, steps);
   }

   public Vec3i below() {
      return this.below(1);
   }

   public Vec3i below(final int steps) {
      return this.relative(Direction.DOWN, steps);
   }

   public Vec3i north() {
      return this.north(1);
   }

   public Vec3i north(final int steps) {
      return this.relative(Direction.NORTH, steps);
   }

   public Vec3i south() {
      return this.south(1);
   }

   public Vec3i south(final int steps) {
      return this.relative(Direction.SOUTH, steps);
   }

   public Vec3i west() {
      return this.west(1);
   }

   public Vec3i west(final int steps) {
      return this.relative(Direction.WEST, steps);
   }

   public Vec3i east() {
      return this.east(1);
   }

   public Vec3i east(final int steps) {
      return this.relative(Direction.EAST, steps);
   }

   public Vec3i relative(final Direction direction) {
      return this.relative(direction, 1);
   }

   public Vec3i relative(final Direction direction, final int steps) {
      return steps == 0
         ? this
         : new Vec3i(this.x + direction.getStepX() * (long)steps, this.y + direction.getStepY() * (long)steps, this.z + direction.getStepZ() * (long)steps);
   }

   public Vec3i relative(final Axis axis, final int steps) {
      if (steps == 0) {
         return this;
      }

      long xStep = axis == Axis.X ? steps : 0L;
      long yStep = axis == Axis.Y ? steps : 0L;
      long zStep = axis == Axis.Z ? steps : 0L;
      return new Vec3i(this.x + xStep, this.y + yStep, this.z + zStep);
   }

   public Vec3i cross(final Vec3i upVector) {
      return new Vec3i(
         this.y * upVector.z - this.z * upVector.y,
         this.z * upVector.x - this.x * upVector.z,
         this.x * upVector.y - this.y * upVector.x
      );
   }

   public boolean closerThan(final Vec3i pos, final double distance) {
      return this.distSqr(pos) < Mth.square(distance);
   }

   public boolean closerToCenterThan(final Position pos, final double distance) {
      return this.distToCenterSqr(pos) < Mth.square(distance);
   }

   public double distSqr(final Vec3i pos) {
      return this.distToLowCornerSqr(pos.getLongX(), pos.getLongY(), pos.getLongZ());
   }

   public double distToCenterSqr(final Position pos) {
      return this.distToCenterSqr(pos.x(), pos.y(), pos.z());
   }

   public double distToCenterSqr(final double x, final double y, final double z) {
      double dx = this.x + 0.5 - x;
      double dy = this.y + 0.5 - y;
      double dz = this.z + 0.5 - z;
      return dx * dx + dy * dy + dz * dz;
   }

   public double distToLowCornerSqr(final double x, final double y, final double z) {
      double dx = this.x - x;
      double dy = this.y - y;
      double dz = this.z - z;
      return dx * dx + dy * dy + dz * dz;
   }

   public int distManhattan(final Vec3i pos) {
      float xd = Math.abs(pos.x - this.x);
      float yd = Math.abs(pos.y - this.y);
      float zd = Math.abs(pos.z - this.z);
      return (int)(xd + yd + zd);
   }

   public int distChessboard(final Vec3i pos) {
      long xd = Math.abs(this.x - pos.x);
      long yd = Math.abs(this.y - pos.y);
      long zd = Math.abs(this.z - pos.z);
      return (int)Math.max(Math.max(xd, yd), zd);
   }

   public boolean differsHorizontally(final Vec3i pos) {
      return this.x != pos.x || this.z != pos.z;
   }

   public int get(final Axis axis) {
      return axis.choose(this.getX(), this.getY(), this.getZ());
   }

   public Vector3i toMutable() {
      return new Vector3i(this.getX(), this.getY(), this.getZ());
   }

   @Override
   public String toString() {
      return MoreObjects.toStringHelper(this).add("x", this.x).add("y", this.y).add("z", this.z).toString();
   }

   public String toShortString() {
      return this.x + ", " + this.y + ", " + this.z;
   }
}
