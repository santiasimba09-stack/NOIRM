package com.noirm.workshop;

import com.noirm.arts.ArtsData;
import com.noirm.arts.ChakraShape;
import com.noirm.arts.FusionTrial;
import com.noirm.clan.Nature;
import com.noirm.player.ShinobiCapability;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/** The training screens talking to the server (and the server opening them, for commands). */
public final class WorkshopPackets {
    private WorkshopPackets() {}

    public static int register(SimpleChannel channel, int id) {
        channel.messageBuilder(Act.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Act::encode).decoder(Act::decode).consumerMainThread(Act::handle).add();
        channel.messageBuilder(Open.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Open::encode).decoder(Open::decode).consumerMainThread(Open::handle).add();
        return id;
    }

    public enum Action { PICK_SHAPE, PICK_PAIR, START_FUSION, ABANDON_FUSION, START_DRILL, PLAY_FUSION, SCORE_FUSION }

    /** Something done from a screen: on a shape (by key), a pair or a nature (by ordinal). */
    public record Act(Action action, String target, int value) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeEnum(action);
            buf.writeUtf(target, 128);
            buf.writeVarInt(value + 1);
        }

        public static Act decode(FriendlyByteBuf buf) {
            return new Act(buf.readEnum(Action.class), buf.readUtf(128), buf.readVarInt() - 1);
        }

        public void handle(Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            if (player != null) {
                ShinobiCapability.get(player).ifPresent(data -> {
                    switch (action) {
                        case PICK_SHAPE -> data.arts().setActiveShape(ChakraShape.byKey(target));
                        case PICK_PAIR -> {
                            if (value < 0 || (ArtsData.pairShape(value) != null && ArtsData.pairNature(value) != null)) {
                                data.arts().setActivePair(value);
                            }
                        }
                        case START_FUSION -> {
                            if (value >= 0 && value < Nature.values().length) {
                                FusionTrial.start(player, data, Nature.values()[value]);
                            }
                        }
                        case PLAY_FUSION -> FusionTrial.play(player, data);
                        case SCORE_FUSION -> FusionTrial.score(player, data, value / 100f);
                        case ABANDON_FUSION -> FusionTrial.abandon(player, data);
                        case START_DRILL -> {
                            if (value >= 0 && value < Nature.values().length) {
                                com.noirm.nature.NatureDrills.choose(player, data, Nature.values()[value]);
                            }
                        }
                    }
                    data.markPowersDirty();
                });
            }
            context.get().setPacketHandled(true);
        }
    }

    /** Server → client: open the training page. */
    public record Open() {
        public void encode(FriendlyByteBuf buf) {}

        public static Open decode(FriendlyByteBuf buf) {
            return new Open();
        }

        public void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> com.noirm.client.ArtsScreens::open);
            context.get().setPacketHandled(true);
        }
    }
}
