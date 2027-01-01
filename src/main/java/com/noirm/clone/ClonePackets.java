package com.noirm.clone;

import com.noirm.clan.Nature;
import com.noirm.entity.ShadowClone;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.training.CloneTraining;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

/** The page where you tell your clones what to do. */
public final class ClonePackets {
    private ClonePackets() {}

    /** One clone on the page: what it does, how long it has been at it and still can be, what is left of its chakra, and roughly what it has learnt. */
    public record Row(int entity, String order, int seconds, int left, float chakra, float learnt, int away) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(entity);
            buf.writeUtf(order, 128);
            buf.writeVarInt(seconds);
            buf.writeVarInt(left);
            buf.writeFloat(chakra);
            buf.writeFloat(learnt);
            buf.writeVarInt(away);
        }

        static Row decode(FriendlyByteBuf buf) {
            return new Row(buf.readVarInt(), buf.readUtf(128), buf.readVarInt(), buf.readVarInt(), buf.readFloat(), buf.readFloat(), buf.readVarInt());
        }
    }

    /** Server to you: your clones now. {@code open}: show the page; otherwise only refresh it. {@code picked}: the clone you pressed, or -1. */
    public record Page(boolean open, int picked, List<Row> rows, float fatigue, List<String> natures, boolean fusion, List<String> plan,
                       List<String> jutsu) {
        void encode(FriendlyByteBuf buf) {
            buf.writeBoolean(open);
            buf.writeVarInt(picked + 1);
            buf.writeCollection(rows, (b, r) -> r.encode(b));
            buf.writeFloat(fatigue);
            buf.writeCollection(natures, FriendlyByteBuf::writeUtf);
            buf.writeBoolean(fusion);
            buf.writeCollection(plan, FriendlyByteBuf::writeUtf);
            buf.writeCollection(jutsu, FriendlyByteBuf::writeUtf);
        }

        static Page decode(FriendlyByteBuf buf) {
            return new Page(buf.readBoolean(), buf.readVarInt() - 1, buf.readList(Row::decode), buf.readFloat(), buf.readList(FriendlyByteBuf::readUtf), buf.readBoolean(),
                    buf.readList(FriendlyByteBuf::readUtf), buf.readList(FriendlyByteBuf::readUtf));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.clone.CloneScreen.show(this));
            context.get().setPacketHandled(true);
        }
    }

    /** You to the server. ORDER and POP are about {@code clones} (none: all of them); PLAN is for the next ones: as all do now (""), this one job, or nothing ("-"). */
    public record Tell(What what, String order, List<Integer> clones) {
        public enum What { ORDER, POP, PLAN, LOOK }

        void encode(FriendlyByteBuf buf) {
            buf.writeEnum(what);
            buf.writeUtf(order, 128);
            buf.writeCollection(clones, FriendlyByteBuf::writeVarInt);
        }

        static Tell decode(FriendlyByteBuf buf) {
            return new Tell(buf.readEnum(What.class), buf.readUtf(128), buf.readCollection(n -> new ArrayList<>(Math.min(n, 64)), FriendlyByteBuf::readVarInt));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            if (player != null) {
                tell(player, this);
            }
            context.get().setPacketHandled(true);
        }
    }

    public static void tell(ServerPlayer player, Tell tell) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null || !player.isAlive()) {
            return;
        }
        Set<Integer> which = new HashSet<>(tell.clones());
        List<ShadowClone> mine = CloneOrders.of(player).stream().filter(c -> which.isEmpty() || which.contains(c.getId())).toList();
        switch (tell.what()) {
            case ORDER -> CloneOrders.give(player, mine, CloneJob.Order.of(tell.order()));
            case POP -> mine.forEach(ShadowClone::dispel);
            case PLAN -> CloneOrders.setPlan(data, tell.order().equals("-") ? List.of()
                    : tell.order().isEmpty() ? CloneOrders.of(player).stream().map(c -> c.work().order()).toList() : List.of(CloneJob.Order.of(tell.order())));
            case LOOK -> {}
        }
        show(player, tell.what() == Tell.What.LOOK && tell.order().equals("open"));
    }

    public static void show(ServerPlayer player, boolean open) {
        show(player, open, -1);
    }

    public static void show(ServerPlayer player, boolean open, int picked) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null || player.connection == null) {
            return;
        }
        List<Row> rows = CloneOrders.of(player).stream().map(c -> new Row(c.getId(), c.work().order().code(), c.work().seconds(), c.life() / 20,
                c.chakraShare() > 0 ? c.chakra() / c.chakraShare() : 1f, c.memories().total(), (int) c.distanceTo(player))).toList();
        NoirmNetwork.sendToPlayer(player, new Page(open, picked, rows, CloneTraining.fatigue(player),
                CloneOrders.learnable(data).stream().map(Nature::getSerializedName).toList(), data.arts().trialNature() != null,
                CloneOrders.plan(data).stream().map(CloneJob.Order::code).toList(), CloneOrders.practisable(data)));
    }

    public static int register(SimpleChannel channel, int id) {
        channel.messageBuilder(Page.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(Page::encode).decoder(Page::decode).consumerMainThread(Page::handle).add();
        channel.messageBuilder(Tell.class, id++, NetworkDirection.PLAY_TO_SERVER).encoder(Tell::encode).decoder(Tell::decode).consumerMainThread(Tell::handle).add();
        return id;
    }
}
