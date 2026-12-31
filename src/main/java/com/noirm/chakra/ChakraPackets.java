package com.noirm.chakra;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/** Gathering chakra: the key, and what your own screen shows of it (protocol 81). */
public final class ChakraPackets {
    private ChakraPackets() {}

    public static int register(SimpleChannel channel, int id) {
        channel.messageBuilder(ChargeKey.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ChargeKey::encode).decoder(ChargeKey::decode).consumerMainThread(ChargeKey::handle).add();
        channel.messageBuilder(ChargeState.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ChargeState::encode).decoder(ChargeState::decode).consumerMainThread(ChargeState::handle).add();
        return id;
    }

    public record ChargeKey(boolean down) {
        void encode(FriendlyByteBuf buf) {
            buf.writeBoolean(down);
        }

        static ChargeKey decode(FriendlyByteBuf buf) {
            return new ChargeKey(buf.readBoolean());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            if (player != null && !player.isSpectator()) {
                if (down) {
                    Charging.start(player);
                } else {
                    Charging.letGo(player);
                }
            }
            context.get().setPacketHandled(true);
        }
    }

    /** @param ticks held so far, -1: not any more; @param stronger ticks your jutsu are stronger for, {@code perfect}: let go on the pulse */
    public record ChargeState(int ticks, int stronger, boolean perfect) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(ticks + 1);
            buf.writeVarInt(stronger);
            buf.writeBoolean(perfect);
        }

        static ChargeState decode(FriendlyByteBuf buf) {
            return new ChargeState(buf.readVarInt() - 1, buf.readVarInt(), buf.readBoolean());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.chakra.ChargeClient.state(this));
            context.get().setPacketHandled(true);
        }
    }
}
