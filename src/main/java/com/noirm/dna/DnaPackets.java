package com.noirm.dna;

import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/**
 * What everyone who sees a player draws from their DNA: how far Hashirama cells have taken over (the wood grain on the
 * skin, protocol 46) and their arms (lost arms and prosthetics, protocol 52: {@link com.noirm.prosthetic.Prosthetics#packArms}).
 */
public final class DnaPackets {
    private DnaPackets() {}

    /** Registers the DNA packets on {@code channel} from {@code id}; returns the next free id. */
    public static int register(SimpleChannel channel, int id) {
        channel.messageBuilder(Visuals.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Visuals::encode).decoder(Visuals::decode).consumerMainThread(Visuals::handle).add();
        return id;
    }

    public static Visuals of(Player player, ShinobiData data) {
        return new Visuals(player.getId(), data.dna().hasCells() ? data.dna().takeover() : 0f,
                com.noirm.prosthetic.Prosthetics.packArms(data.dna().prosthetics()));
    }

    public static void broadcast(ServerPlayer player, ShinobiData data) {
        NoirmNetwork.sendToTrackingAndSelf(player, of(player, data));
    }

    /** When {@code viewer} starts seeing {@code player}. */
    public static void sendTo(ServerPlayer viewer, Player player) {
        ShinobiCapability.get(player).ifPresent(data -> NoirmNetwork.sendToPlayer(viewer, of(player, data)));
    }

    /**
     * @param takeover 0–100 (0: no cells or no grain)
     * @param arms     the arms, packed by {@link com.noirm.prosthetic.Prosthetics#packArms} (0: both arms their own)
     */
    public record Visuals(int entityId, float takeover, int arms) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(entityId);
            buf.writeFloat(takeover);
            buf.writeVarInt(arms);
        }

        public static Visuals decode(FriendlyByteBuf buf) {
            return new Visuals(buf.readVarInt(), buf.readFloat(), buf.readVarInt());
        }

        public void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.ClientCells.receive(this));
            context.get().setPacketHandled(true);
        }
    }
}
