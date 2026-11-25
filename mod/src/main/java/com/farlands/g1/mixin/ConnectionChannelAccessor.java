package com.farlands.g1.mixin;

import io.netty.channel.Channel;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Reads the netty channel so stats count only the client connection. */
@Mixin(Connection.class)
public interface ConnectionChannelAccessor {

    @Accessor("channel")
    Channel farlands$channel();
}
