package com.noirm.dojutsu;

import com.noirm.dojutsu.EyeGrowth.Branch;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.List;
import java.util.function.Supplier;

/** The packets of the Sharingan wave (docs/WAVE_SHARINGAN.md, protocol 69): growth, the awakening, what the eyes read. */
public final class EyePackets {
    private EyePackets() {}

    public static int register(SimpleChannel channel, int id) {
        channel.messageBuilder(Growth.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Growth::encode).decoder(Growth::decode).consumerMainThread(Growth::handle).add();
        channel.messageBuilder(Opened.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Opened::encode).decoder(Opened::decode).consumerMainThread(Opened::handle).add();
        channel.messageBuilder(Readings.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Readings::encode).decoder(Readings::decode).consumerMainThread(Readings::handle).add();
        channel.messageBuilder(Words.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Words::encode).decoder(Words::decode).consumerMainThread(Words::handle).add();
        channel.messageBuilder(Ledger.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Ledger::encode).decoder(Ledger::decode).consumerMainThread(Ledger::handle).add();
        channel.messageBuilder(Ask.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Ask::encode).decoder(Ask::decode).consumerMainThread(Ask::handle).add();
        return id;
    }

    private static void client(Supplier<NetworkEvent.Context> context, Runnable work) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> work::run);
        context.get().setPacketHandled(true);
    }

    /** How the eyes have grown: {@code card}: show the key card; {@code pressure}: -1 unless the eyes are still dormant. */
    public record Growth(int stage, int xp, int nextXp, int[] ranks, int free, int ceiling, int moments, boolean waiting, boolean card,
                         int shockSeconds, int pressure, int copies) {
        public static Growth of(ShinobiData data) {
            EyeData eyes = data.eyes();
            EyeGrowth g = eyes.growth();
            int stage = eyes.sharinganStage();
            int[] ranks = new int[Branch.values().length];
            for (Branch b : Branch.values()) {
                ranks[b.ordinal()] = g.rank(b);
            }
            return new Growth(stage, eyes.sharinganXp(), stage > 0 && stage < EyeData.MAX_STAGE ? Sharingan.STAGE_XP[stage + 1] : 0, ranks,
                    TomoeTree.free(eyes), TomoeTree.ceiling(eyes), g.momentBits(), TomoeMoments.waiting(eyes),
                    stage > 0 && !g.knowsKey() && !eyes.isTransplanted(), (g.shockTicks() + 19) / 20,
                    SharinganAwakening.isDormant(data) ? Math.round(eyes.pressure()) : -1, g.copies());
        }

        public void encode(FriendlyByteBuf buf) {
            buf.writeByte(stage);
            buf.writeVarInt(xp);
            buf.writeVarInt(nextXp);
            buf.writeVarIntArray(ranks);
            buf.writeByte(free);
            buf.writeByte(ceiling);
            buf.writeVarInt(moments);
            buf.writeBoolean(waiting);
            buf.writeBoolean(card);
            buf.writeVarInt(shockSeconds);
            buf.writeVarInt(pressure + 1);
            buf.writeVarInt(copies);
        }

        public static Growth decode(FriendlyByteBuf buf) {
            return new Growth(buf.readByte(), buf.readVarInt(), buf.readVarInt(), buf.readVarIntArray(8), buf.readByte(), buf.readByte(),
                    buf.readVarInt(), buf.readBoolean(), buf.readBoolean(), buf.readVarInt(), buf.readVarInt() - 1, buf.readVarInt());
        }

        /** The same as {@code o}? (Records compare arrays by identity.) */
        public boolean same(Growth o) {
            return o != null && java.util.Arrays.equals(ranks, o.ranks) && new Growth(stage, xp, nextXp, null, free, ceiling, moments, waiting,
                    card, shockSeconds, pressure, copies).equals(new Growth(o.stage, o.xp, o.nextXp, null, o.free, o.ceiling, o.moments, o.waiting,
                    o.card, o.shockSeconds, o.pressure, o.copies));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> com.noirm.client.eyes.ClientGrowth.accept(this));
        }
    }

    /** Your Sharingan opened ({@code stage} 1) or gained a tomoe: the scene. {@code why}: the route or the moment (a lang key). */
    public record Opened(int stage, String why) {
        void encode(FriendlyByteBuf buf) {
            buf.writeByte(stage);
            buf.writeUtf(why);
        }

        static Opened decode(FriendlyByteBuf buf) {
            return new Opened(buf.readByte(), buf.readUtf(128));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> com.noirm.client.eyes.AwakeningScene.start(this));
        }
    }

    /** One body as the eyes read it: its chakra's colour, and what is off about it ({@link Insight} flags). */
    public record Reading(int entity, int colour, int flags) {}

    /** Everybody in sight of open eyes, twice a second (an empty list when they close). */
    public record Readings(List<Reading> all) {
        void encode(FriendlyByteBuf buf) {
            buf.writeCollection(all, (b, r) -> {
                b.writeVarInt(r.entity());
                b.writeInt(r.colour());
                b.writeByte(r.flags());
            });
        }

        static Readings decode(FriendlyByteBuf buf) {
            return new Readings(buf.readList(b -> new Reading(b.readVarInt(), b.readInt(), b.readByte())));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> com.noirm.client.eyes.InsightView.readings(this));
        }
    }

    /** Words over a head for {@code ticks}: a jutsu read from its seals ({@code lips} false), or read from the lips. */
    public record Words(int entity, Component text, int colour, int ticks, boolean lips) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(entity);
            buf.writeComponent(text);
            buf.writeInt(colour);
            buf.writeVarInt(ticks);
            buf.writeBoolean(lips);
        }

        static Words decode(FriendlyByteBuf buf) {
            return new Words(buf.readVarInt(), buf.readComponent(), buf.readInt(), buf.readVarInt(), buf.readBoolean());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> com.noirm.client.eyes.InsightView.words(this));
        }
    }

    /** One line of the ledger; {@code needed}: watches it takes, {@code missing}: seen, but the nature is lacking. */
    public record Line(String id, boolean move, String from, long day, int watches, int needed, boolean copied, boolean missing) {}

    /** The whole ledger, for the Eyes screen. */
    public record Ledger(List<Line> lines) {
        void encode(FriendlyByteBuf buf) {
            buf.writeCollection(lines, (b, l) -> {
                b.writeUtf(l.id());
                b.writeBoolean(l.move());
                b.writeUtf(l.from());
                b.writeVarLong(l.day());
                b.writeVarInt(l.watches());
                b.writeVarInt(l.needed());
                b.writeBoolean(l.copied());
                b.writeBoolean(l.missing());
            });
        }

        static Ledger decode(FriendlyByteBuf buf) {
            return new Ledger(buf.readList(b -> new Line(b.readUtf(), b.readBoolean(), b.readUtf(), b.readVarLong(), b.readVarInt(), b.readVarInt(),
                    b.readBoolean(), b.readBoolean())));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> com.noirm.client.eyes.ClientGrowth.ledger(this));
        }
    }

    /** Client → server: take the next rank of a branch (0–2), or send me the ledger (-1). */
    public record Ask(int branch) {
        void encode(FriendlyByteBuf buf) {
            buf.writeByte(branch);
        }

        static Ask decode(FriendlyByteBuf buf) {
            return new Ask(buf.readByte());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            context.get().setPacketHandled(true);
            ShinobiData data = player == null ? null : ShinobiCapability.get(player).orElse(null);
            if (data == null) {
                return;
            }
            if (branch >= 0 && branch < Branch.values().length) {
                TomoeTree.take(data, Branch.values()[branch]);
                Insight.sendGrowth(player, data);
            } else {
                NoirmNetwork.sendToPlayer(player, Insight.ledger(player, data));
            }
        }
    }
}
