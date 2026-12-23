package com.noirm.clanlife;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

/** The great clans' life over the wire (protocol 71). */
public final class ClanPackets {
    private ClanPackets() {}

    public static int register(SimpleChannel channel, int id) {
        channel.messageBuilder(TabletRead.class, id++, NetworkDirection.PLAY_TO_SERVER).encoder(TabletRead::encode).decoder(TabletRead::decode).consumerMainThread(TabletRead::handle).add();
        channel.messageBuilder(Seal.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(Seal::encode).decoder(Seal::decode).consumerMainThread(Seal::handle).add();
        return id;
    }

    /**
     * The mark on {@code victim}'s forehead: it closes, is given, or comes off. {@code by}: whose hand is on it, or -1. One at
     * least {@link CagedSeal#SCENE} long is a scene for the one it happens to, with {@code words} said in it.
     */
    public record Seal(int victim, int by, CagedSeal.Kind kind, int ticks, List<Component> words) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(victim);
            buf.writeVarInt(by + 1);
            buf.writeEnum(kind);
            buf.writeVarInt(ticks);
            buf.writeCollection(words, FriendlyByteBuf::writeComponent);
        }

        static Seal decode(FriendlyByteBuf buf) {
            return new Seal(buf.readVarInt(), buf.readVarInt() - 1, buf.readEnum(CagedSeal.Kind.class), buf.readVarInt(), buf.readList(FriendlyByteBuf::readComponent));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.clan.CagedBirdView.accept(this));
            context.get().setPacketHandled(true);
        }
    }

    /** "My eyes followed the lines of {@code chapter} to their end." */
    public record TabletRead(BlockPos stone, int chapter) {
        void encode(FriendlyByteBuf buf) {
            buf.writeBlockPos(stone);
            buf.writeByte(chapter);
        }

        static TabletRead decode(FriendlyByteBuf buf) {
            return new TabletRead(buf.readBlockPos(), buf.readByte());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            context.get().setPacketHandled(true);
            if (player != null) {
                NakaLore.read(player, stone, chapter);
            }
        }
    }
}
