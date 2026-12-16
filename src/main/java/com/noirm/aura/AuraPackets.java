package com.noirm.aura;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/** Auras, server → client (docs/WAVE_UNIQUE_RUNS.md wave 6; protocol 59): how one character's aura looks now. */
public final class AuraPackets {
    private AuraPackets() {}

    public static int register(SimpleChannel channel, int id) {
        channel.messageBuilder(Look.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Look::encode).decoder(Look::decode).consumerMainThread(Look::handle).add();
        return id;
    }

    public record Look(int entity, AuraLook look) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(entity);
            look.encode(buf);
        }

        static Look decode(FriendlyByteBuf buf) {
            return new Look(buf.readVarInt(), AuraLook.decode(buf));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.aura.ClientAuras.receive(entity, look));
            context.get().setPacketHandled(true);
        }
    }
}
