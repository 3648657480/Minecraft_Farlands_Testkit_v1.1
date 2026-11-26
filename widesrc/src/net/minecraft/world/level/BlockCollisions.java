package net.minecraft.world.level;

import com.google.common.collect.AbstractIterator;
import java.util.function.BiFunction;
import net.minecraft.core.BlockPos.MutableBlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * W2: collision iteration in long block coordinates.
 *
 * <p>The vanilla cursor stores int bounds, so past 2^31 blocks the collision
 * box wraps and no shape is ever returned. This version iterates with long
 * coordinates (chunk lookups still fit int at the current target range) and
 * tests shapes at their real absolute position.</p>
 */
public class BlockCollisions<T> extends AbstractIterator<T> {
   private final AABB box;
   private final CollisionContext context;
   private final MutableBlockPos pos;
   private final VoxelShape entityShape;
   private final CollisionGetter collisionGetter;
   private final boolean onlySuffocatingBlocks;
   private @Nullable BlockGetter cachedBlockGetter;
   private long cachedBlockGetterPos;
   private final BiFunction<MutableBlockPos, VoxelShape, T> resultProvider;

   private final long minX;
   private final long maxX;
   private final long minY;
   private final long maxY;
   private final long minZ;
   private final long maxZ;
   private long curX;
   private long curY;
   private long curZ;

   public BlockCollisions(
      final CollisionGetter collisionGetter,
      final @Nullable Entity source,
      final AABB box,
      final boolean onlySuffocatingBlocks,
      final BiFunction<MutableBlockPos, VoxelShape, T> resultProvider
   ) {
      this(collisionGetter, source == null ? CollisionContext.empty() : CollisionContext.of(source), box, onlySuffocatingBlocks, resultProvider);
   }

   public BlockCollisions(
      final CollisionGetter collisionGetter,
      final CollisionContext context,
      final AABB box,
      final boolean onlySuffocatingBlocks,
      final BiFunction<MutableBlockPos, VoxelShape, T> resultProvider
   ) {
      this.context = context;
      this.pos = new MutableBlockPos();
      this.entityShape = Shapes.create(box);
      this.collisionGetter = collisionGetter;
      this.box = box;
      this.onlySuffocatingBlocks = onlySuffocatingBlocks;
      this.resultProvider = resultProvider;
      this.minX = (long)Math.floor(box.minX - 1.0E-7) - 1L;
      this.maxX = (long)Math.floor(box.maxX + 1.0E-7) + 1L;
      this.minY = (long)Math.floor(box.minY - 1.0E-7) - 1L;
      this.maxY = (long)Math.floor(box.maxY + 1.0E-7) + 1L;
      this.minZ = (long)Math.floor(box.minZ - 1.0E-7) - 1L;
      this.maxZ = (long)Math.floor(box.maxZ + 1.0E-7) + 1L;
      this.curX = this.minX - 1L;
      this.curY = this.minY;
      this.curZ = this.minZ;
   }

   private @Nullable BlockGetter getChunk(final long x, final long z) {
      int chunkX = (int)(x >> 4);
      int chunkZ = (int)(z >> 4);
      long chunkPos = ((long)chunkX & 4294967295L) | (((long)chunkZ & 4294967295L) << 32);
      if (this.cachedBlockGetter != null && this.cachedBlockGetterPos == chunkPos) {
         return this.cachedBlockGetter;
      }

      BlockGetter result = this.collisionGetter.getChunkForCollisions(chunkX, chunkZ);
      this.cachedBlockGetter = result;
      this.cachedBlockGetterPos = chunkPos;
      return result;
   }

   protected T computeNext() {
      while (true) {
         this.curX++;
         if (this.curX > this.maxX) {
            this.curX = this.minX;
            this.curY++;
            if (this.curY > this.maxY) {
               this.curY = this.minY;
               this.curZ++;
               if (this.curZ > this.maxZ) {
                  return (T)this.endOfData();
               }
            }
         }

         long x = this.curX;
         long y = this.curY;
         long z = this.curZ;
         BlockGetter chunk = this.getChunk(x, z);
         if (chunk == null) {
            continue;
         }
         this.pos.setLongX(x).setLongY(y).setLongZ(z);
         BlockState blockState = chunk.getBlockState(this.pos);
         if (this.onlySuffocatingBlocks && !blockState.isSuffocating(chunk, this.pos)) {
            continue;
         }
         VoxelShape blockShape = this.context.getCollisionShape(blockState, this.collisionGetter, this.pos);
         if (blockShape == Shapes.block()) {
            if (this.box.intersects(x, y, z, x + 1.0, y + 1.0, z + 1.0)) {
               return this.resultProvider.apply(this.pos, blockShape.move(x, y, z));
            }
         } else {
            VoxelShape shape = blockShape.move(x, y, z);
            if (!shape.isEmpty() && Shapes.joinIsNotEmpty(shape, this.entityShape, BooleanOp.AND)) {
               return this.resultProvider.apply(this.pos, shape);
            }
         }
      }
   }
}
