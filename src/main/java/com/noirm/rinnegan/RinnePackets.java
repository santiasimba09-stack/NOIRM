package com.noirm.rinnegan;

import com.noirm.client.rinnegan.ClientRinne;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/** Everything the Rinnegan says between server and client (protocol 72). */
public final class RinnePackets {
    private RinnePackets() {}

    public static int register(SimpleChannel channel, int id) {
        channel.messageBuilder(State.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(State::encode).decoder(State::decode).consumerMainThread(State::handle).add();
        channel.messageBuilder(Omen.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Omen::encode).decoder(Omen::decode).consumerMainThread(Omen::handle).add();
        channel.messageBuilder(Ripple.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Ripple::encode).decoder(Ripple::decode).consumerMainThread(Ripple::handle).add();
        channel.messageBuilder(Press.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Press::encode).decoder(Press::decode).consumerMainThread(Press::handle).add();
        channel.messageBuilder(Say.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Say::encode).decoder(Say::decode).consumerMainThread(Say::handle).add();
        channel.messageBuilder(Blocks.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Blocks::encode).decoder(Blocks::decode).consumerMainThread(Blocks::handle).add();
        channel.messageBuilder(Mass.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Mass::encode).decoder(Mass::decode).consumerMainThread(Mass::handle).add();
        channel.messageBuilder(Traded.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Traded::encode).decoder(Traded::decode).consumerMainThread(Traded::handle).add();
        channel.messageBuilder(Swallow.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Swallow::encode).decoder(Swallow::decode).consumerMainThread(Swallow::handle).add();
        channel.messageBuilder(Given.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Given::encode).decoder(Given::decode).consumerMainThread(Given::handle).add();
        channel.messageBuilder(Hoard.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Hoard::encode).decoder(Hoard::decode).consumerMainThread(Hoard::handle).add();
        return id;
    }

    private static void client(Supplier<NetworkEvent.Context> context, Supplier<Runnable> work) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> work.get());
        context.get().setPacketHandled(true);
    }

    private static void server(Supplier<NetworkEvent.Context> context, BiConsumer<ServerPlayer, ShinobiData> work) {
        ServerPlayer player = context.get().getSender();
        if (player != null && player.isAlive()) {
            ShinobiCapability.get(player).ifPresent(data -> work.accept(player, data));
        }
        context.get().setPacketHandled(true);
    }

    static void writeVec(FriendlyByteBuf buf, Vec3 v) {
        buf.writeDouble(v.x);
        buf.writeDouble(v.y);
        buf.writeDouble(v.z);
    }

    static Vec3 readVec(FriendlyByteBuf buf) {
        return new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
    }

    /**
     * Your own rings. {@code eyes}: {@link RinneData.Eyes}; {@code needs}: the three things it takes, as bits; {@code days}: how many
     * mornings are left (-1: nothing stirs); {@code rests}: for each path its two powers, ticks left and the whole rest; {@code own}:
     * the eyes' own power: how far it has grown (0-100), trades left, ticks until they are all back, and the whole of that rest.
     */
    public record State(int eyes, int path, boolean choosing, int needs, int days, float paid, int[] rests, int[] used, int[] own) {
        public static final State NONE = new State(0, 0, false, 0, -1, 0f, new int[RinnePath.values().length * 4], new int[RinnePath.values().length], new int[4]);

        static State of(ServerPlayer player, ShinobiData data) {
            RinneData rinne = data.eyes().rinne();
            RinnePath[] all = RinnePath.values();
            int[] rests = new int[all.length * 4], used = new int[all.length];
            long now = player.level().getGameTime();
            for (RinnePath path : all) {
                for (int which = 0; which < 2; which++) {
                    rests[path.ordinal() * 4 + which * 2] = rinne.rest(path, which, now);
                    rests[path.ordinal() * 4 + which * 2 + 1] = rinne.restFor(path, which);
                }
                used[path.ordinal()] = Math.round(Rinnegan.grown(rinne, path) * 100);
            }
            boolean[] needs = Rinnegan.needs(data);
            int days = rinne.stirred() < 0 || rinne.has() ? -1 : (int) Math.max(0, rinne.stirred() + Rinnegan.DAYS - Rinnegan.day(player.level()));
            return new State(rinne.eyes().ordinal(), rinne.path().ordinal(), rinne.choosing(), (needs[0] ? 1 : 0) | (needs[1] ? 2 : 0) | (needs[2] ? 4 : 0),
                    days, rinne.paid(), rests, used, new int[] {Math.round(Rinnegan.grownOwn(rinne) * 100), rinne.trades(now),
                    rinne.trades(now) == RinneTrade.THREE ? 0 : rinne.tradesBack(now), rinne.tradeFor()});
        }

        public RinneData.Eyes which() {
            return RinneData.Eyes.values()[eyes];
        }

        void encode(FriendlyByteBuf buf) {
            buf.writeByte(eyes);
            buf.writeByte(path);
            buf.writeBoolean(choosing);
            buf.writeByte(needs);
            buf.writeByte(days);
            buf.writeFloat(paid);
            buf.writeVarIntArray(rests);
            buf.writeVarIntArray(used);
            buf.writeVarIntArray(own);
        }

        static State decode(FriendlyByteBuf buf) {
            return new State(buf.readByte(), buf.readByte(), buf.readBoolean(), buf.readByte(), buf.readByte(), buf.readFloat(), buf.readVarIntArray(64), buf.readVarIntArray(16), buf.readVarIntArray(8));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> () -> ClientRinne.accept(this));
        }
    }

    /** A moment of the waking: something stirs, a night's pictures ({@code number}; {@code name}: somebody you know), the dawn. */
    public record Omen(int what, int number, String name) {
        public static final int STIR = 0, DREAM = 1, OPEN = 2;
        /** A power is being held down ({@code number}: path * 2 + key), or let go. */
        public static final int HOLD = 3, LET = 4;

        void encode(FriendlyByteBuf buf) {
            buf.writeByte(what);
            buf.writeByte(number);
            buf.writeUtf(name);
        }

        static Omen decode(FriendlyByteBuf buf) {
            return new Omen(buf.readByte(), buf.readByte(), buf.readUtf());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> () -> ClientRinne.omen(this));
        }
    }

    /** A ring running through the air (see {@link Rinnegan#ripple}). */
    public record Ripple(Vec3 at, float from, float to, int ticks, float strength, float width, int color, int flags) {
        /** The colour is gone from the world outside the ring and comes back as it passes. */
        public static final int COLOUR = 1;
        /** The ring lies on the ground only (no shell in the air). */
        public static final int FLAT = 2;
        /** It drives a wall of dust along the ground. */
        public static final int DUST = 4;

        void encode(FriendlyByteBuf buf) {
            writeVec(buf, at);
            buf.writeFloat(from);
            buf.writeFloat(to);
            buf.writeVarInt(ticks);
            buf.writeFloat(strength);
            buf.writeFloat(width);
            buf.writeInt(color);
            buf.writeByte(flags);
        }

        static Ripple decode(FriendlyByteBuf buf) {
            return new Ripple(readVec(buf), buf.readFloat(), buf.readFloat(), buf.readVarInt(), buf.readFloat(), buf.readFloat(), buf.readInt(), buf.readByte());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> () -> com.noirm.client.rinnegan.RippleView.add(this));
        }
    }

    /**
     * Blocks that have left the ground: thrown away from {@code at} with {@code force}, or (when {@code goes} isn't empty) drawn up to
     * their places in the little moon.
     */
    public record Blocks(Vec3 at, float force, List<BlockPos> from, List<BlockState> what, List<BlockPos> goes) {
        static Blocks away(Vec3 at, float force, List<BlockPos> from, List<BlockState> what) {
            return new Blocks(at, force, from, what, List.of());
        }

        static Blocks to(Vec3 at, List<BlockPos> from, List<BlockState> what, List<BlockPos> goes) {
            return new Blocks(at, 0f, from, what, goes);
        }

        void encode(FriendlyByteBuf buf) {
            writeVec(buf, at);
            buf.writeFloat(force);
            buf.writeCollection(from, FriendlyByteBuf::writeBlockPos);
            buf.writeCollection(what, (b, state) -> b.writeVarInt(Block.getId(state)));
            buf.writeCollection(goes, FriendlyByteBuf::writeBlockPos);
        }

        static Blocks decode(FriendlyByteBuf buf) {
            return new Blocks(readVec(buf), buf.readFloat(), buf.readList(FriendlyByteBuf::readBlockPos), buf.readList(b -> Block.stateById(b.readVarInt())),
                    buf.readList(FriendlyByteBuf::readBlockPos));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> () -> com.noirm.client.rinnegan.BlockFlight.accept(this));
        }
    }

    /** What the little moon {@code entity} is made of, at the moment it begins to fall (places from its middle). */
    public record Mass(int entity, List<BlockPos> where, List<BlockState> what) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(entity);
            buf.writeCollection(where, (b, p) -> {
                b.writeByte(p.getX());
                b.writeByte(p.getY());
                b.writeByte(p.getZ());
            });
            buf.writeCollection(what, (b, state) -> b.writeVarInt(Block.getId(state)));
        }

        static Mass decode(FriendlyByteBuf buf) {
            return new Mass(buf.readVarInt(), buf.readList(b -> new BlockPos(b.readByte(), b.readByte(), b.readByte())), buf.readList(b -> Block.stateById(b.readVarInt())));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> () -> com.noirm.client.rinnegan.LittleMoonRenderer.mass(this));
        }
    }

    /** Two bodies have changed places: everybody sees them there at once, not on their way. */
    public record Traded(int a, Vec3 toA, int b, Vec3 toB) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(a);
            writeVec(buf, toA);
            buf.writeVarInt(b);
            writeVec(buf, toB);
        }

        static Traded decode(FriendlyByteBuf buf) {
            return new Traded(buf.readVarInt(), readVec(buf), buf.readVarInt(), readVec(buf));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> () -> com.noirm.client.rinnegan.TradeView.traded(this));
        }
    }

    /** Something made of chakra comes apart into threads at {@code at} and {@code eater} takes them in ({@code much}: 0-1). */
    public record Swallow(int eater, Vec3 at, int color, float much) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(eater);
            writeVec(buf, at);
            buf.writeInt(color);
            buf.writeFloat(much);
        }

        static Swallow decode(FriendlyByteBuf buf) {
            return new Swallow(buf.readVarInt(), readVec(buf), buf.readInt(), buf.readFloat());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> () -> com.noirm.client.rinnegan.HungerView.swallow(this));
        }
    }

    /** And everything goes out again, in the colours it came in. */
    public record Given(Vec3 at, float reach, int ticks, int[] colors, float much) {
        void encode(FriendlyByteBuf buf) {
            writeVec(buf, at);
            buf.writeFloat(reach);
            buf.writeVarInt(ticks);
            buf.writeVarIntArray(colors);
            buf.writeFloat(much);
        }

        static Given decode(FriendlyByteBuf buf) {
            return new Given(readVec(buf), buf.readFloat(), buf.readVarInt(), buf.readVarIntArray(16), buf.readFloat());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> () -> com.noirm.client.rinnegan.HungerView.given(this));
        }
    }

    /**
     * What is wound round somebody's arms: how full (0-1), the colour of each ring, whether the mouth is open, and the ticks left
     * before it breaks (0: it holds).
     */
    public record Hoard(int eater, boolean open, float full, int[] rings, int breaks) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(eater);
            buf.writeBoolean(open);
            buf.writeFloat(full);
            buf.writeVarIntArray(rings);
            buf.writeVarInt(breaks);
        }

        static Hoard decode(FriendlyByteBuf buf) {
            return new Hoard(buf.readVarInt(), buf.readBoolean(), buf.readFloat(), buf.readVarIntArray(16), buf.readVarInt());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> () -> com.noirm.client.rinnegan.HungerView.hoard(this));
        }
    }

    /** One of the two keys goes down or up (0, 1: the path's two powers; 2, 3: the eyes' own, crouched). */
    public record Press(int which, boolean down) {
        void encode(FriendlyByteBuf buf) {
            buf.writeByte(which);
            buf.writeBoolean(down);
        }

        static Press decode(FriendlyByteBuf buf) {
            return new Press(buf.readByte(), buf.readBoolean());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            server(context, (player, data) -> RinneArts.press(player, data, which & 3, down));
        }
    }

    /** What you decide: another path, or how many eyes. */
    public record Say(int what, int number) {
        public static final int TURN = 0, CHOOSE = 1, ASK = 2;

        void encode(FriendlyByteBuf buf) {
            buf.writeByte(what);
            buf.writeByte(number);
        }

        static Say decode(FriendlyByteBuf buf) {
            return new Say(buf.readByte(), buf.readByte());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            server(context, (player, data) -> {
                switch (what) {
                    case TURN -> Rinnegan.turn(player, data, RinnePath.byId(number));
                    case CHOOSE -> Rinnegan.choose(player, data, number == 1);
                    default -> Rinnegan.send(player);
                }
            });
        }
    }
}
