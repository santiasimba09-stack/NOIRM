package com.noirm.genjutsu;

import com.noirm.client.eyes.ClientGaze;
import com.noirm.client.eyes.DuelScreen;
import com.noirm.client.eyes.FutureSight;
import com.noirm.client.eyes.GazeWheel;
import com.noirm.dojutsu.Sharingan;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** The packets of the gaze: the wheel, held minds, a borrowed body, the duel of eyes, a look ahead (protocol 71). */
public final class GazePackets {
    private GazePackets() {}

    public static int register(SimpleChannel channel, int id) {
        channel.messageBuilder(HeldMind.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(HeldMind::encode).decoder(HeldMind::decode).consumerMainThread(HeldMind::handle).add();
        channel.messageBuilder(Look.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Look::encode).decoder(Look::decode).consumerMainThread(Look::handle).add();
        channel.messageBuilder(Offer.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Offer::encode).decoder(Offer::decode).consumerMainThread(Offer::handle).add();
        channel.messageBuilder(Choose.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Choose::encode).decoder(Choose::decode).consumerMainThread(Choose::handle).add();
        channel.messageBuilder(Body.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Body::encode).decoder(Body::decode).consumerMainThread(Body::handle).add();
        channel.messageBuilder(Drive.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Drive::encode).decoder(Drive::decode).consumerMainThread(Drive::handle).add();
        channel.messageBuilder(Duel.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Duel::encode).decoder(Duel::decode).consumerMainThread(Duel::handle).add();
        channel.messageBuilder(Beat.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Beat::encode).decoder(Beat::decode).consumerMainThread(Beat::handle).add();
        channel.messageBuilder(DuelOver.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(DuelOver::encode).decoder(DuelOver::decode).consumerMainThread(DuelOver::handle).add();
        channel.messageBuilder(Vision.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Vision::encode).decoder(Vision::decode).consumerMainThread(Vision::handle).add();
        channel.messageBuilder(Feather.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Feather::encode).decoder(Feather::decode).consumerMainThread(Feather::handle).add();
        channel.messageBuilder(Thought.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Thought::encode).decoder(Thought::decode).consumerMainThread(Thought::handle).add();
        channel.messageBuilder(Truth.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Truth::encode).decoder(Truth::decode).consumerMainThread(Truth::handle).add();
        channel.messageBuilder(BeastOrder.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(BeastOrder::encode).decoder(BeastOrder::decode).consumerMainThread(BeastOrder::handle).add();
        return id;
    }

    private static void client(Supplier<NetworkEvent.Context> context, Runnable work) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> work::run);
        context.get().setPacketHandled(true);
    }

    private static void server(Supplier<NetworkEvent.Context> context, Consumer<ServerPlayer> work) {
        ServerPlayer player = context.get().getSender();
        if (player != null && player.isAlive()) {
            work.accept(player);
        }
        context.get().setPacketHandled(true);
    }

    /** On the head of a beast you hold: strike ({@link com.noirm.biju.BeastRide#CLAW}) or fire ({@code BALL}). */
    public record BeastOrder(byte what) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeByte(what);
        }

        static BeastOrder decode(FriendlyByteBuf buf) {
            return new BeastOrder(buf.readByte());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            server(context, player -> com.noirm.biju.BeastRide.order(player, what));
        }
    }

    /** {@code entity}'s mind is held by a Sharingan of {@code stage}: its eyes show it (0: free again). */
    public record HeldMind(int entity, int stage) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(entity);
            buf.writeByte(stage);
        }

        static HeldMind decode(FriendlyByteBuf buf) {
            return new HeldMind(buf.readVarInt(), buf.readByte());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> ClientGaze.held(this));
        }
    }

    /** The wheel opened on {@code entity} (-1: nobody): what can be done? */
    public record Look(int entity) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(entity + 1);
        }

        static Look decode(FriendlyByteBuf buf) {
            return new Look(buf.readVarInt() - 1);
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            server(context, player -> {
                Entity looked = player.level().getEntity(entity);
                Mob mob = looked instanceof Mob m && m.isAlive() && m.distanceTo(player) <= Gaze.reach(player) + m.getBbWidth() + 1 ? m : null;
                com.noirm.network.NoirmNetwork.sendToPlayer(player, new Offer(mob == null ? -1 : mob.getId(), Sharingan.activeStage(player),
                        MindControl.heldBy(player).size(), MindControl.room(player), Gaze.choices(player, mob)));
            });
        }
    }

    /** The answer: every slice of the wheel. */
    public record Offer(int entity, int stage, int held, int room, List<Gaze.Choice> choices) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(entity + 1);
            buf.writeByte(stage);
            buf.writeVarInt(held);
            buf.writeVarInt(room);
            buf.writeCollection(choices, (b, c) -> {
                b.writeUtf(c.key());
                b.writeVarInt(c.chance() + 1);
                b.writeUtf(c.why());
            });
        }

        public static Offer decode(FriendlyByteBuf buf) {
            return new Offer(buf.readVarInt() - 1, buf.readByte(), buf.readVarInt(), buf.readVarInt(),
                    buf.readList(b -> new Gaze.Choice(b.readUtf(), b.readVarInt() - 1, b.readUtf())));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> GazeWheel.receive(this));
        }
    }

    public record Choose(int entity, String key) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(entity + 1);
            buf.writeUtf(key, 32);
        }

        static Choose decode(FriendlyByteBuf buf) {
            return new Choose(buf.readVarInt() - 1, buf.readUtf(32));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            server(context, player -> Gaze.choose(player, player.level().getEntity(entity), key));
        }
    }

    /** You see through {@code entity}'s eyes now (-1: back in your own). */
    public record Body(int entity) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(entity + 1);
        }

        static Body decode(FriendlyByteBuf buf) {
            return new Body(buf.readVarInt() - 1);
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> ClientGaze.body(entity));
        }
    }

    /** What the borrowed body should do this tick: {@code act} 0 nothing, 1 strike, 2 heavy strike, 3 leave it. */
    public record Drive(float forward, float strafe, boolean jump, float yaw, float pitch, byte act) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeFloat(forward);
            buf.writeFloat(strafe);
            buf.writeBoolean(jump);
            buf.writeFloat(yaw);
            buf.writeFloat(pitch);
            buf.writeByte(act);
        }

        static Drive decode(FriendlyByteBuf buf) {
            return new Drive(buf.readFloat(), buf.readFloat(), buf.readBoolean(), buf.readFloat(), buf.readFloat(), buf.readByte());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            server(context, player -> BorrowedBody.drive(player, this));
        }
    }

    /**
     * Eye against eye: the beats to answer, in ticks from now. {@code lies}: bit i set when beat i is a false one (leave it).
     * {@code window}: how far off, in milliseconds, still counts. {@code look}: the foe's eyes (Mangekyō look, or -tomoe).
     */
    public record Duel(int foe, int look, int[] beats, int lies, int window, float edge, boolean again) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(foe);
            buf.writeInt(look);
            buf.writeVarIntArray(beats);
            buf.writeVarInt(lies);
            buf.writeVarInt(window);
            buf.writeFloat(edge);
            buf.writeBoolean(again);
        }

        public static Duel decode(FriendlyByteBuf buf) {
            return new Duel(buf.readVarInt(), buf.readInt(), buf.readVarIntArray(64), buf.readVarInt(), buf.readVarInt(), buf.readFloat(), buf.readBoolean());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> DuelScreen.begin(this));
        }
    }

    /** Beat {@code index}: pressed {@code off} milliseconds away from it, or let pass ({@link #PASSED}). */
    public record Beat(int index, int off) {
        public static final int PASSED = Integer.MAX_VALUE;

        public void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(index);
            buf.writeInt(off);
        }

        static Beat decode(FriendlyByteBuf buf) {
            return new Beat(buf.readVarInt(), buf.readInt());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            server(context, player -> EyeDuel.beat(player, index, off));
        }
    }

    public record DuelOver(boolean won) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeBoolean(won);
        }

        static DuelOver decode(FriendlyByteBuf buf) {
            return new DuelOver(buf.readBoolean());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> DuelScreen.over(won));
        }
    }

    /** A look ahead begins ({@code ticks} long), or ended ({@code ticks} 0): everything is back where it was. */
    public record Vision(int ticks, boolean died) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(ticks);
            buf.writeBoolean(died);
        }

        static Vision decode(FriendlyByteBuf buf) {
            return new Vision(buf.readVarInt(), buf.readBoolean());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> FutureSight.vision(this));
        }
    }

    /** One black feather falls across the screen ({@code late}: ticks until it does). */
    public record Feather(int late) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(late);
        }

        static Feather decode(FriendlyByteBuf buf) {
            return new Feather(buf.readVarInt());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> com.noirm.client.eyes.FeatherView.fall(late));
        }
    }

    /** The thought planted in you, for your own client to act out; {@code rule} -1: none. */
    public record Thought(int rule, java.util.UUID by, net.minecraft.core.BlockPos place, int seed, String friend) {
        public static final Thought NONE = new Thought(-1, new java.util.UUID(0, 0), net.minecraft.core.BlockPos.ZERO, 0, "");

        void encode(FriendlyByteBuf buf) {
            buf.writeByte(rule);
            buf.writeUUID(by);
            buf.writeBlockPos(place);
            buf.writeInt(seed);
            buf.writeUtf(friend);
        }

        static Thought decode(FriendlyByteBuf buf) {
            return new Thought(buf.readByte(), buf.readUUID(), buf.readBlockPos(), buf.readInt(), buf.readUtf());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> com.noirm.client.eyes.StrangeThoughts.accept(this));
        }
    }

    /** The week is over: which thought it was, whose, and how often it moved you (or the jutsu, or the friend's name). */
    public record Truth(int rule, String name, String what) {
        void encode(FriendlyByteBuf buf) {
            buf.writeByte(rule);
            buf.writeUtf(name);
            buf.writeUtf(what);
        }

        static Truth decode(FriendlyByteBuf buf) {
            return new Truth(buf.readByte(), buf.readUtf(), buf.readUtf());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> com.noirm.client.eyes.FeatherView.truth(this));
        }
    }
}
