import java.util.*;
class ResendCheck {
 static final Log LOGGER = new Log();
 static class Log { int info, warn; void info(String s,Object... a){info++;} void warn(String s,Object... a){warn++;} }
 record ChunkPos(int x,int z){ long pack(){return x;} }
 record Sample(Object server,Object dimension,int count){}
 static Sample clientColumns;
 static class ServerLevel { Source source=new Source(); Source getChunkSource(){return source;} Object getServer(){return this;} Object dimension(){return this;} }
 static class Source { ChunkMap chunkMap=new ChunkMap(); Object getLightEngine(){return this;} }
 static class ChunkMap { boolean isChunkTracked(ServerPlayer p,int x,int z){return x!=2;} Object getChunkToSend(long key){return key==3?this:null;} }
 static class ServerPlayer { List<ChunkPos> view=List.of(); List<ChunkPos> getChunkTrackingView(){return view;} Connection connection=new Connection(); }
 static class Connection { int sent; void send(Object p){sent++;} }
 record ClientboundLevelChunkWithLightPacket(Object a,Object b,Object c,Object d){}
 static class FrameCoordinates { record AbsoluteChunk(long x,long z){} static FrameCoordinates of(ServerLevel l){return new FrameCoordinates();} int localChunkX(long x){return Math.toIntExact(x);} int localChunkZ(long z){return Math.toIntExact(z);} }
 public static final class ChunkResends {
        private static final long BUDGET_NS = 2_000_000L;
        private static final int MAX_FAILED_ATTEMPTS = 3;
        private static final long WARN_AFTER_NS = 10_000_000_000L;

        private final ServerPlayer owner;
        private LinkedHashMap<ChunkPos, Integer> pending = new LinkedHashMap<>();
        private long droppedStale;
        private long loggedDroppedStale;
        private long droppedUnsendable;
        private int lastRemaining;
        private long backlogSince;
        private boolean warned;
        private String lastFailure = "none";

        public ChunkResends(ServerPlayer owner) {
            this.owner = owner;
        }

        public boolean isFor(ServerPlayer player) {
            return owner == player;
        }

        public int refresh(ServerLevel level, int dx, int dz) {
            var chunkMap = level.getChunkSource().chunkMap;
            boolean wasEmpty = pending.isEmpty();
            var shifted = new LinkedHashMap<ChunkPos, Integer>();
            // Keep unfinished work and its attempt count ahead of new work.
            for (var entry : pending.entrySet()) {
                ChunkPos pos = entry.getKey();
                var current = new ChunkPos(pos.x() - dx, pos.z() - dz);
                if (chunkMap.isChunkTracked(owner, current.x(), current.z())) {
                    shifted.put(current, entry.getValue());
                } else {
                    dropStale(current);
                }
            }
            owner.getChunkTrackingView().forEach(pos -> {
                if (chunkMap.isChunkTracked(owner, pos.x(), pos.z())) {
                    shifted.putIfAbsent(pos, 0);
                }
            });
            pending = shifted;
            startBacklog(wasEmpty);
            return pending.size();
        }

        public void request(ServerLevel level, List<FrameCoordinates.AbsoluteChunk> columns) {
            boolean wasEmpty = pending.isEmpty();
            var frame = FrameCoordinates.of(level);
            for (var column : columns) {
                ChunkPos position;
                try {
                    position = new ChunkPos(frame.localChunkX(column.x()), frame.localChunkZ(column.z()));
                } catch (ArithmeticException outsideFrame) {
                    continue;
                }
                pending.putIfAbsent(position, 0);
            }
            startBacklog(wasEmpty);
        }

        private void startBacklog(boolean wasEmpty) {
            if (wasEmpty && !pending.isEmpty()) {
                backlogSince = System.nanoTime();
                warned = false;
                lastFailure = "none";
            }
        }

        private void dropStale(ChunkPos pos) {
            droppedStale++;
            lastFailure = "no longer tracked " + pos;
        }

        public void drain(ServerLevel level, long epoch) {
            if (pending.isEmpty() && lastRemaining == 0 && droppedStale == loggedDroppedStale) {
                return;
            }
            long start = System.nanoTime();
            var source = level.getChunkSource();
            int sent = 0;
            long previousDrops = droppedUnsendable;
            int initialSize = pending.size();
            for (int attempt = 0; attempt < initialSize; attempt++) {
                if (attempt > 0 && System.nanoTime() - start >= BUDGET_NS) {
                    break;
                }
                var columns = pending.entrySet().iterator();
                var entry = columns.next();
                ChunkPos pos = entry.getKey();
                int previousFailures = entry.getValue();
                columns.remove();
                if (!source.chunkMap.isChunkTracked(owner, pos.x(), pos.z())) {
                    dropStale(pos);
                    continue;
                }
                var chunk = source.chunkMap.getChunkToSend(pos.pack());
                if (chunk == null) {
                    int failures = previousFailures + 1;
                    lastFailure = "getChunkToSend returned null for " + pos + " (attempt " + failures + ")";
                    if (failures < MAX_FAILED_ATTEMPTS) {
                        pending.put(pos, failures);
                    } else {
                        droppedUnsendable++;
                    }
                    continue;
                }
                owner.connection.send(new ClientboundLevelChunkWithLightPacket(
                        chunk, source.getLightEngine(), null, null));
                sent++;
            }
            int remaining = pending.size();
            if (sent != 0 || remaining != lastRemaining || droppedStale != loggedDroppedStale
                    || droppedUnsendable != previousDrops) {
                var sample = clientColumns;
                int count = sample != null && sample.server() == level.getServer()
                        && sample.dimension().equals(level.dimension()) ? sample.count() : -1;
                LOGGER.info("[Frame] resend epoch={} sent={} remaining={} droppedStale={} droppedUnsendable={} clientChunks={}",
                        epoch, sent, remaining, droppedStale, droppedUnsendable, count);
                lastRemaining = remaining;
                loggedDroppedStale = droppedStale;
            }
            if (remaining != 0 && !warned && System.nanoTime() - backlogSince >= WARN_AFTER_NS) {
                warned = true;
                LOGGER.warn("[Frame] resend overdue epoch={} remaining={} next={} lastFailure={}",
                        epoch, remaining, pending.keySet().iterator().next(), lastFailure);
            }
        }
    }

 static void check(boolean ok){ if(!ok)throw new AssertionError(); }
 public static void main(String[] args){
   var player=new ServerPlayer(); var level=new ServerLevel(); var resend=new ChunkResends(player);
   var one=new FrameCoordinates.AbsoluteChunk(1,0);
   resend.request(level,List.of(one,new FrameCoordinates.AbsoluteChunk(2,0),new FrameCoordinates.AbsoluteChunk(3,0)));
   for(int i=0;i<8;i++)resend.drain(level,1);
   check(resend.pending.isEmpty() && resend.droppedStale==1 && resend.droppedUnsendable==1 && player.connection.sent==1);
   int logged=LOGGER.info;
   resend.request(level,List.of(one));
   resend.backlogSince=System.nanoTime()-11_000_000_000L;
   resend.drain(level,2);
   check(LOGGER.warn==1 && resend.pending.get(new ChunkPos(1,0))==1);
   resend.request(level,List.of(one));
   boolean wasEmpty=false;
   player.view=List.of(new ChunkPos(4,0));
   resend.refresh(level,-3,0);
   check(resend.pending.get(new ChunkPos(4,0))==1);
   resend.drain(level,3);
   check(LOGGER.warn==1);
   resend.drain(level,3);
   check(resend.pending.isEmpty() && resend.droppedUnsendable==2);
   resend.drain(level,3);
   check(LOGGER.info==logged+2);
   System.out.println("resend check passed");
 }
}
