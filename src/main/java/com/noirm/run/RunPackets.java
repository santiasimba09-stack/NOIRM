package com.noirm.run;

import com.noirm.network.NoirmNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/** The run settings and the run card, server → client (docs/WAVE_UNIQUE_RUNS.md; protocol 55). */
public final class RunPackets {
    private RunPackets() {}

    public static int register(SimpleChannel channel, int id) {
        channel.messageBuilder(Sync.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Sync::encode).decoder(Sync::decode).consumerMainThread(Sync::handle).add();
        channel.messageBuilder(Card.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Card::encode).decoder(Card::decode).consumerMainThread(Card::handle).add();
        return id;
    }

    /** The world's settings (the creator's totals, the HUD's rule marks). */
    public record Sync(RunSettings settings) {
        void encode(FriendlyByteBuf buf) {
            settings.write(buf);
        }

        static Sync decode(FriendlyByteBuf buf) {
            return new Sync(RunSettings.read(buf));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.run.ClientRun.sync(settings));
            context.get().setPacketHandled(true);
        }
    }

    /** Opens the run card: the world's settings, this character's card (may be null), the share code and the day. */
    public record Card(RunSettings settings, RunCard card, String code, long day) {
        void encode(FriendlyByteBuf buf) {
            settings.write(buf);
            buf.writeBoolean(card != null);
            if (card != null) {
                card.write(buf);
            }
            buf.writeUtf(code, 4096);
            buf.writeVarLong(day);
        }

        static Card decode(FriendlyByteBuf buf) {
            RunSettings s = RunSettings.read(buf);
            RunCard card = buf.readBoolean() ? RunCard.read(buf) : null;
            return new Card(s, card, buf.readUtf(4096), buf.readVarLong());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.run.ClientRun.card(this));
            context.get().setPacketHandled(true);
        }
    }

    public static void sync(ServerPlayer player) {
        NoirmNetwork.sendToPlayer(player, new Sync(RunSettings.current()));
    }

    /** Sends the run card (the screen opens on the client). */
    public static void openCard(ServerPlayer player) {
        RunSettings s = RunSettings.current();
        RunCard card = RunData.get(player.server).card(player.getUUID());
        String code = s.toCode(String.valueOf(player.server.getWorldData().worldGenOptions().seed()));
        NoirmNetwork.sendToPlayer(player, new Card(s, card, code, player.level().getDayTime() / 24000L));
    }
}
