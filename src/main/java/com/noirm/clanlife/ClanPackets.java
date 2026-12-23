package com.noirm.clanlife;

import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

/** The great clans' life over the wire (protocol 71). */
public final class ClanPackets {
    private ClanPackets() {}

    public static int register(SimpleChannel channel, int id) {
        channel.messageBuilder(TabletRead.class, id++, NetworkDirection.PLAY_TO_SERVER).encoder(TabletRead::encode).decoder(TabletRead::decode).consumerMainThread(TabletRead::handle).add();
        return id;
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
