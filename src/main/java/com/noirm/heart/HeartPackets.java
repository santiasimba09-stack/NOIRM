package com.noirm.heart;

import com.noirm.player.ShinobiCapability;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

/** Questions and their answers, and the candle that shows a heart (protocol 71). */
public final class HeartPackets {
    private HeartPackets() {}

    public static int register(SimpleChannel channel, int id) {
        channel.messageBuilder(Ask.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(Ask::encode).decoder(Ask::decode).consumerMainThread(Ask::handle).add();
        channel.messageBuilder(Answer.class, id++, NetworkDirection.PLAY_TO_SERVER).encoder(Answer::encode).decoder(Answer::decode).consumerMainThread(Answer::handle).add();
        channel.messageBuilder(Candle.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(Candle::encode).decoder(Candle::decode).consumerMainThread(Candle::handle).add();
        return id;
    }

    static void client(Supplier<NetworkEvent.Context> context, Runnable work) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> work::run);
        context.get().setPacketHandled(true);
    }

    public record Ask(int id, Asks.Mood mood, Component title, List<Component> text, List<Component> options) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(id);
            buf.writeEnum(mood);
            buf.writeComponent(title);
            buf.writeCollection(text, FriendlyByteBuf::writeComponent);
            buf.writeCollection(options, FriendlyByteBuf::writeComponent);
        }

        static Ask decode(FriendlyByteBuf buf) {
            return new Ask(buf.readVarInt(), buf.readEnum(Asks.Mood.class), buf.readComponent(), buf.readList(FriendlyByteBuf::readComponent), buf.readList(FriendlyByteBuf::readComponent));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> com.noirm.client.heart.AskScreen.open(this));
        }
    }

    public record Answer(int id, int index) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(id);
            buf.writeByte(index);
        }

        static Answer decode(FriendlyByteBuf buf) {
            return new Answer(buf.readVarInt(), buf.readByte());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            context.get().setPacketHandled(true);
            if (player != null) {
                Asks.answered(player, id, index);
            }
        }
    }

    /** The candle on the Eyes screen: how dark and how warm its flame is (never as a number), and what moved it lately. */
    public record Candle(int hate, int love, int path, List<HeartData.Deed> deeds, int saved, int spared, boolean blood) {
        public static final Candle UNLIT = new Candle(0, 0, 0, List.of(), 0, 0, false);

        void encode(FriendlyByteBuf buf) {
            buf.writeByte(hate);
            buf.writeByte(love);
            buf.writeByte(path);
            buf.writeCollection(deeds, (b, d) -> {
                b.writeUtf(d.why());
                b.writeBoolean(d.hateful());
                b.writeVarLong(d.day());
            });
            buf.writeVarInt(saved);
            buf.writeVarInt(spared);
            buf.writeBoolean(blood);
        }

        static Candle decode(FriendlyByteBuf buf) {
            return new Candle(buf.readByte(), buf.readByte(), buf.readByte(), buf.readList(b -> new HeartData.Deed(b.readUtf(), b.readBoolean(), b.readVarLong())),
                    buf.readVarInt(), buf.readVarInt(), buf.readBoolean());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> com.noirm.client.heart.HeartCandle.accept(this));
        }
    }

    public static Candle candle(ServerPlayer player) {
        return ShinobiCapability.get(player).map(d -> {
            HeartData h = d.eyes().heart();
            return new Candle(Math.round(h.hate()), Math.round(h.love()), h.path().ordinal(), h.deeds(), h.saved(), h.spared(), Heart.blood(d));
        }).orElse(Candle.UNLIT);
    }
}
