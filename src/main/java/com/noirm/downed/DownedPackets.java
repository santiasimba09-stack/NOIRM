package com.noirm.downed;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Server → client: a player is down (lies prone) or back up. The client sets the same forced pose. */
public final class DownedPackets {
    private DownedPackets() {}

    public record Sync(int entityId, boolean downed) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(entityId);
            buf.writeBoolean(downed);
        }

        public static Sync decode(FriendlyByteBuf buf) {
            return new Sync(buf.readVarInt(), buf.readBoolean());
        }

        public void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.DownedClient.sync(this));
            context.get().setPacketHandled(true);
        }
    }
}
