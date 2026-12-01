package com.farlands.g1.client;

import com.farlands.g1.window.MovingOrigin.Address;
import java.math.BigInteger;
import net.minecraft.client.multiplayer.ClientChunkCache;

public interface ClientFrameLevel {
    record State(long epoch, Address origin) {
        public static final State INITIAL = new State(0,
                new Address(BigInteger.ZERO, BigInteger.ZERO, BigInteger.ZERO));
    }

    State farlands$frame();
    void farlands$setFrame(State frame);
    void farlands$replaceChunkCache(ClientChunkCache cache);
    void farlands$drainFrameLightUpdates();
}
