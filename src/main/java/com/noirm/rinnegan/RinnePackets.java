package com.noirm.rinnegan;

import com.noirm.client.rinnegan.ClientRinne;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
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
        channel.messageBuilder(Doors.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Doors::encode).decoder(Doors::decode).consumerMainThread(Doors::handle).add();
        channel.messageBuilder(DoorView.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(DoorView::encode).decoder(DoorView::decode).consumerMainThread(DoorView::handle).add();
        channel.messageBuilder(DoorPass.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(DoorPass::encode).decoder(DoorPass::decode).consumerMainThread(DoorPass::handle).add();
        channel.messageBuilder(Arms.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Arms::encode).decoder(Arms::decode).consumerMainThread(Arms::handle).add();
        channel.messageBuilder(Mind.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Mind::encode).decoder(Mind::decode).consumerMainThread(Mind::handle).add();
        channel.messageBuilder(Soul.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Soul::encode).decoder(Soul::decode).consumerMainThread(Soul::handle).add();
        channel.messageBuilder(ArmMove.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(ArmMove::encode).decoder(ArmMove::decode).consumerMainThread(ArmMove::handle).add();
        channel.messageBuilder(Rods.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Rods::encode).decoder(Rods::decode).consumerMainThread(Rods::handle).add();
        channel.messageBuilder(Bodies.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Bodies::encode).decoder(Bodies::decode).consumerMainThread(Bodies::handle).add();
        channel.messageBuilder(Fallen.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Fallen::encode).decoder(Fallen::decode).consumerMainThread(Fallen::handle).add();
        channel.messageBuilder(StarComes.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(StarComes::encode).decoder(StarComes::decode).consumerMainThread(StarComes::handle).add();
        channel.messageBuilder(Star.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Star::encode).decoder(Star::decode).consumerMainThread(Star::handle).add();
        channel.messageBuilder(Mercy.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Mercy::encode).decoder(Mercy::decode).consumerMainThread(Mercy::handle).add();
        channel.messageBuilder(Hang.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Hang::encode).decoder(Hang::decode).consumerMainThread(Hang::handle).add();
        channel.messageBuilder(Spoken.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Spoken::encode).decoder(Spoken::decode).consumerMainThread(Spoken::handle).add();
        channel.messageBuilder(Lamps.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Lamps::encode).decoder(Lamps::decode).consumerMainThread(Lamps::handle).add();
        channel.messageBuilder(Moons.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Moons::encode).decoder(Moons::decode).consumerMainThread(Moons::handle).add();
        channel.messageBuilder(Verdict.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Verdict::encode).decoder(Verdict::decode).consumerMainThread(Verdict::handle).add();
        return id;
    }

    static void client(Supplier<NetworkEvent.Context> context, Supplier<Runnable> work) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> work.get());
        context.get().setPacketHandled(true);
    }

    static void server(Supplier<NetworkEvent.Context> context, BiConsumer<ServerPlayer, ShinobiData> work) {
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
     * the eyes' own power: how far it has grown (0-100), trades left, ticks until they are all back, the whole of that rest, and how many there are;
     * then what is left of the shadows' rest and the whole of it, the same for the stars, and what is left of the Hollow's rest.
     */
    public record State(int eyes, int path, boolean choosing, int needs, int days, float paid, int[] rests, int[] used, int[] own, Component called) {
        public static final State NONE = new State(0, 0, false, 0, -1, 0f, new int[RinnePath.values().length * 4], new int[RinnePath.values().length * 2], new int[] {0, 3, 0, 1, 3, 0, 1, 0, 1, 0}, Component.empty());

        static State of(ServerPlayer player, ShinobiData data) {
            RinneData rinne = data.eyes().rinne();
            RinnePath[] all = RinnePath.values();
            int[] rests = new int[all.length * 4], used = new int[all.length * 2]; // (in hundredths, then the points themselves)
            long now = player.level().getGameTime();
            for (RinnePath path : all) {
                for (int which = 0; which < 2; which++) {
                    rests[path.ordinal() * 4 + which * 2] = rinne.rest(path, which, now);
                    rests[path.ordinal() * 4 + which * 2 + 1] = rinne.restFor(path, which);
                }
                used[path.ordinal()] = Math.round(Rinnegan.grown(rinne, path) * 100);
                used[all.length + path.ordinal()] = rinne.used(path);
            }
            boolean[] needs = Rinnegan.needs(data);
            int days = rinne.stirred() < 0 || rinne.eyes() == RinneData.Eyes.BOTH ? -1 : (int) Math.max(0, rinne.stirred() + Rinnegan.DAYS - Rinnegan.day(player.level()));
            return new State(rinne.eyes().ordinal(), rinne.path().ordinal(), rinne.choosing(), (needs[0] ? 1 : 0) | (needs[1] ? 2 : 0) | (needs[2] ? 4 : 0),
                    days, rinne.paid(), rests, used, new int[] {Math.round(Rinnegan.grownOwn(rinne) * 100), rinne.trades(now),
                    rinne.trades(now) == rinne.mostTrades() ? 0 : rinne.tradesBack(now), rinne.tradeFor(), rinne.mostTrades(),
                    rinne.ownRest(0, now), rinne.ownFor(0), rinne.ownRest(1, now), rinne.ownFor(1), rinne.huskRest(now)},
                    java.util.Objects.requireNonNullElse(RinneTales.name(player, rinne), Component.empty()));
        }

        public RinneData.Eyes which() {
            return RinneData.Eyes.values()[eyes];
        }

        /** What {@code path} has learnt, in tenths of a point. */
        public int learnt(RinnePath path) {
            return used[RinnePath.values().length + path.ordinal()];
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
            buf.writeComponent(called);
        }

        static State decode(FriendlyByteBuf buf) {
            return new State(buf.readByte(), buf.readByte(), buf.readBoolean(), buf.readByte(), buf.readByte(), buf.readFloat(), buf.readVarIntArray(64), buf.readVarIntArray(16), buf.readVarIntArray(16), buf.readComponent());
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
        /** Not a sound for {@code number} ticks: something nobody sees is about to strike. */
        public static final int SILENCE = 6;
        /** They would have died, and stand in front of the Sage ({@link SageGift}); {@code number} 1: once more, and he only asks. */
        public static final int SAGE = 5;
        /** Every animal near has gone quiet, for {@code number} ticks ({@link RinneSigns}). */
        public static final int HUSH = 7;
        /** Your screen stays empty for {@code number} ticks: something great is happening ({@code QuietScreen}). */
        public static final int QUIET = 8;
        /** They go up to a moon or come down from it, and are there in {@code number} ticks ({@code name}: up, down; {@link KeptMoons}). */
        public static final int VOYAGE = 9;

        /** The sky is as dark as night for {@code number} ticks, at noon (0: it is over). */
        public static final int DARK = 10;
        /** A whole lake turns into an eye for {@code number} ticks ({@code name}: x y z and how wide; {@link RinneSigns#lake}). */
        public static final int LAKE = 11;

        void encode(FriendlyByteBuf buf) {
            buf.writeByte(what);
            buf.writeVarInt(number);
            buf.writeUtf(name);
        }

        static Omen decode(FriendlyByteBuf buf) {
            return new Omen(buf.readByte(), buf.readVarInt(), buf.readUtf());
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

    /** Pieces of the ground thrown about by any blow (world/ground/Craters). */
    public static void throwBlocks(net.minecraft.server.level.ServerLevel level, Vec3 at, float force, List<BlockPos> from, List<BlockState> what) {
        Rinnegan.near(level, at, 72, Blocks.away(at, force, from, what));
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

    /**
     * A piece of the world leaves its place as a whole: a roof, a tree, a lump of rock. {@link #UP}: it goes to {@code to} and hangs round {@code whose}; {@link #OVER}: it is
     * thrown there in {@code ticks}; {@link #ENDS}: whatever hangs round {@code whose} goes, outward with {@code force}, or (0) back down.
     */
    public record Hang(int how, int whose, int number, Vec3 middle, BlockPos pivot, List<BlockPos> where, List<BlockState> what, Vec3 to, float force, int ticks) {
        public static final int UP = 0, OVER = 1, ENDS = 2;

        static Hang up(int whose, int number, Vec3 middle, BlockPos pivot, List<BlockPos> where, List<BlockState> what, Vec3 to) {
            return new Hang(UP, whose, number, middle, pivot, where, what, to, 0f, 0);
        }

        static Hang over(Vec3 middle, BlockPos pivot, List<BlockPos> where, List<BlockState> what, Vec3 to, int ticks) {
            return new Hang(OVER, 0, 0, middle, pivot, where, what, to, 0f, ticks);
        }

        /** Thrown there, and on fire. */
        static Hang burning(Vec3 middle, BlockPos pivot, List<BlockPos> where, List<BlockState> what, Vec3 to, int ticks) {
            return new Hang(OVER, 0, 0, middle, pivot, where, what, to, 1f, ticks);
        }

        static Hang ends(int whose, Vec3 middle, float force) {
            return new Hang(ENDS, whose, 0, middle, BlockPos.ZERO, List.of(), List.of(), middle, force, 0);
        }

        void encode(FriendlyByteBuf buf) {
            buf.writeByte(how);
            buf.writeVarInt(whose);
            buf.writeVarInt(number);
            writeVec(buf, middle);
            buf.writeBlockPos(pivot);
            buf.writeCollection(where, (b, p) -> {
                b.writeByte(p.getX() - pivot.getX());
                b.writeByte(p.getY() - pivot.getY());
                b.writeByte(p.getZ() - pivot.getZ());
            });
            buf.writeCollection(what, (b, state) -> b.writeVarInt(Block.getId(state)));
            writeVec(buf, to);
            buf.writeFloat(force);
            buf.writeVarInt(ticks);
        }

        /** (Places come out as steps from the pivot.) */
        static Hang decode(FriendlyByteBuf buf) {
            return new Hang(buf.readByte(), buf.readVarInt(), buf.readVarInt(), readVec(buf), buf.readBlockPos(), buf.readList(b -> new BlockPos(b.readByte(), b.readByte(), b.readByte())),
                    buf.readList(b -> Block.stateById(b.readVarInt())), readVec(buf), buf.readFloat(), buf.readVarInt());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> () -> com.noirm.client.rinnegan.LiftView.accept(this));
        }
    }

    /** Somebody says something ({@link Voices}). */
    public record Spoken(int who, net.minecraft.network.chat.Component line, int ticks) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(who);
            buf.writeComponent(line);
            buf.writeVarInt(ticks);
        }

        static Spoken decode(FriendlyByteBuf buf) {
            return new Spoken(buf.readVarInt(), buf.readComponent(), buf.readVarInt());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> () -> com.noirm.client.rinnegan.VoicesView.accept(this));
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
    public record Hoard(int eater, boolean open, float full, int[] rings, int breaks, float reach) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(eater);
            buf.writeBoolean(open);
            buf.writeFloat(full);
            buf.writeVarIntArray(rings);
            buf.writeVarInt(breaks);
            buf.writeFloat(reach);
        }

        static Hoard decode(FriendlyByteBuf buf) {
            return new Hoard(buf.readVarInt(), buf.readBoolean(), buf.readFloat(), buf.readVarIntArray(16), buf.readVarInt(), buf.readFloat());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> () -> com.noirm.client.rinnegan.HungerView.hoard(this));
        }
    }

    /** The ring of places a door can lead to, which one the last door led to, and how long the eye rests before the next. */
    public record Doors(List<DoorPlaces.Place> places, int last, int rest, int restFor, int crew, boolean comes) {
        void encode(FriendlyByteBuf buf) {
            buf.writeCollection(places, (b, place) -> {
                b.writeEnum(place.kind());
                b.writeResourceLocation(place.level().location());
                b.writeBoolean(place.known());
                if (place.known()) {
                    b.writeBlockPos(place.at());
                }
                b.writeUtf(place.biome());
            });
            buf.writeVarInt(last);
            buf.writeVarInt(rest);
            buf.writeVarInt(restFor);
            buf.writeVarInt(crew);
            buf.writeBoolean(comes);
        }

        static Doors decode(FriendlyByteBuf buf) {
            return new Doors(buf.readList(b -> new DoorPlaces.Place(b.readEnum(DoorPlaces.Kind.class), ResourceKey.create(Registries.DIMENSION, b.readResourceLocation()),
                    b.readBoolean() ? b.readBlockPos() : null, b.readUtf())), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> () -> com.noirm.client.rinnegan.DoorWheel.accept(this));
        }
    }

    /**
     * What is seen in the water of door {@code entity}: the blocks round the other one ({@link DoorSight}), which stands at {@code at}
     * and looks to {@code there}, while this one looks to {@code here}. {@code where}: places packed from {@code middle}.
     */
    public record DoorView(int entity, String level, String biome, float here, float there, Vec3 at, BlockPos middle, List<BlockState> states, int[] where, int[] what, byte[] light) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(entity);
            buf.writeUtf(level);
            buf.writeUtf(biome);
            buf.writeFloat(here);
            buf.writeFloat(there);
            writeVec(buf, at);
            buf.writeBlockPos(middle);
            buf.writeCollection(states, (b, state) -> b.writeVarInt(Block.getId(state)));
            buf.writeVarIntArray(where);
            buf.writeVarIntArray(what);
            buf.writeByteArray(light);
        }

        static DoorView decode(FriendlyByteBuf buf) {
            return new DoorView(buf.readVarInt(), buf.readUtf(), buf.readUtf(), buf.readFloat(), buf.readFloat(), readVec(buf), buf.readBlockPos(),
                    buf.readList(b -> Block.stateById(b.readVarInt())), buf.readVarIntArray(20000), buf.readVarIntArray(20000), buf.readByteArray(20000));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> () -> com.noirm.client.rinnegan.DoorRenderer.view(this));
        }
    }

    /** You are going through a door now, to {@code level}: the last picture stays until the land there is drawn. */
    public record DoorPass(String level, boolean far) {
        void encode(FriendlyByteBuf buf) {
            buf.writeUtf(level);
            buf.writeBoolean(far);
        }

        static DoorPass decode(FriendlyByteBuf buf) {
            return new DoorPass(buf.readUtf(), buf.readBoolean());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> () -> com.noirm.client.rinnegan.DoorCrossing.start(this));
        }
    }

    /** Somebody's four other arms ({@link RinneArms}): out or folded, the life left in each, and what each holds. */
    public record Arms(int body, boolean out, int[] life, List<net.minecraft.world.item.ItemStack> holds) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(body);
            buf.writeBoolean(out);
            buf.writeVarIntArray(life);
            buf.writeCollection(holds, FriendlyByteBuf::writeItem);
        }

        static Arms decode(FriendlyByteBuf buf) {
            return new Arms(buf.readVarInt(), buf.readBoolean(), buf.readVarIntArray(8), buf.readList(FriendlyByteBuf::readItem));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> () -> com.noirm.client.rinnegan.ArmsView.accept(this));
        }
    }

    /** One of those arms (or all, -1, or a number of its own) does something ({@link RinneArms.Move}). */
    public record ArmMove(int body, int arm, int what, int target, Vec3 at) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(body);
            buf.writeShort(arm);
            buf.writeByte(what);
            buf.writeVarInt(target);
            writeVec(buf, at);
        }

        static ArmMove decode(FriendlyByteBuf buf) {
            return new ArmMove(buf.readVarInt(), buf.readShort(), buf.readByte(), buf.readVarInt(), readVec(buf));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> () -> com.noirm.client.rinnegan.ArmsView.move(this));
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

    /** What you decide: another path, how many eyes, which door is opened (-1: the last one), which kept place is let go. */
    public record Say(int what, int number) {
        public static final int TURN = 0, WOKEN = 1, ASK = 2, DOOR = 3, FORGET = 4, ANSWER = 5, BEAST = 6, SIX = 7;
        /** Into the Centre (1) or out of it (0). */
        public static final int CENTRE = 8;
        /** Everybody who was beaten, please ({@link RinneScreens.Roster}). */
        public static final int ROSTER = 9;
        /** This beast stays with me (or, if it is the one that does, no longer). */
        public static final int STAYS = 10;
        /** The crew comes along through the door (1) or waits before it (0). */
        public static final int CREW = 11;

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
                    case WOKEN -> Rinnegan.woken(player, data);
                    case DOOR -> RinneDoors.ask(player, data, number);
                    case ANSWER -> SageGift.answered(player, data, number);
                    case BEAST -> RinneBeasts.call(player, data, BeastKind.byId(number));
                    case SIX -> RinneSix.ask(player, data, number);
                    case STAYS -> RinneBeasts.stays(player, data, number);
                    case ROSTER -> RinneScreens.ask(player, data);
                    case CREW -> RinneDoors.crew(player, data, number > 0);
                    case CENTRE -> RinneCentre.turn(player, data, number > 0);
                    case FORGET -> RinneDoors.forget(player, data, number);
                    default -> Rinnegan.send(player);
                }
            });
        }
    }

    /** What has been read of {@code body}'s mind so far, for the reader alone; {@code over}: the hand is gone, the page stays a moment. */
    public record Mind(int body, List<net.minecraft.network.chat.Component> lines, int picture, boolean over) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(body);
            buf.writeCollection(lines, FriendlyByteBuf::writeComponent);
            buf.writeByte(picture);
            buf.writeBoolean(over);
        }

        static Mind decode(FriendlyByteBuf buf) {
            return new Mind(buf.readVarInt(), buf.readList(FriendlyByteBuf::readComponent), buf.readByte(), buf.readBoolean());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> () -> com.noirm.client.rinnegan.PeopleView.mind(this));
        }
    }

    /** So many souls burn beside {@code body}. */
    public record Lamps(int body, int count) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(body);
            buf.writeByte(count);
        }

        static Lamps decode(FriendlyByteBuf buf) {
            return new Lamps(buf.readVarInt(), buf.readByte());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> () -> com.noirm.client.rinnegan.LampView.lamps(this));
        }
    }

    /** Every moon that hangs in the sky for good ({@link KeptMoons}). */
    public record Moons(List<KeptMoons.Moon> all) {
        void encode(FriendlyByteBuf buf) {
            buf.writeCollection(all, (b, moon) -> {
                b.writeUUID(moon.owner());
                b.writeUtf(moon.name());
                b.writeVarInt(moon.slot());
                b.writeVarLong(moon.day());
            });
        }

        static Moons decode(FriendlyByteBuf buf) {
            return new Moons(buf.readList(b -> new KeptMoons.Moon(b.readUUID(), b.readUtf(), b.readVarInt(), b.readVarLong(), true)));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> () -> com.noirm.client.rinnegan.MoonSky.moons(this));
        }
    }

    /** {@code body}, who has the rings, lies at your feet: what becomes of their eyes? ({@code path}: what they could teach.) */
    public record Mercy(int body, net.minecraft.network.chat.Component name, int path) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(body);
            buf.writeComponent(name);
            buf.writeByte(path);
        }

        static Mercy decode(FriendlyByteBuf buf) {
            return new Mercy(buf.readVarInt(), buf.readComponent(), buf.readByte());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> () -> com.noirm.client.rinnegan.MercyScreen.open(this));
        }
    }

    /** {@code take}: their eyes are yours, else they keep them and teach you. */
    public record Verdict(int body, boolean take) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(body);
            buf.writeBoolean(take);
        }

        static Verdict decode(FriendlyByteBuf buf) {
            return new Verdict(buf.readVarInt(), buf.readBoolean());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            server(context, (player, data) -> RinneNpcs.mercy(player, body, take));
        }
    }

    /** {@code by} pulls at {@code body}'s soul, lets it go, or has it. */
    public record Soul(int body, int by, int what) {
        public static final int PULLS = 0, BACK = 1, OUT = 2;

        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(body);
            buf.writeVarInt(by);
            buf.writeByte(what);
        }

        static Soul decode(FriendlyByteBuf buf) {
            return new Soul(buf.readVarInt(), buf.readVarInt(), buf.readByte());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> () -> com.noirm.client.rinnegan.PeopleView.soul(this));
        }
    }

    /** So many rods stand in {@code body}, and lead back to {@code by}. */
    public record Rods(int body, int count, int by) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(body);
            buf.writeByte(count);
            buf.writeVarInt(by);
        }

        static Rods decode(FriendlyByteBuf buf) {
            return new Rods(buf.readVarInt(), buf.readByte(), buf.readVarInt());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> () -> com.noirm.client.rinnegan.RodsView.rods(this));
        }
    }

    /** Your six, by path: who stands (0: fallen, -1: there is none), and who they were. */
    public record Bodies(int[] ids, List<net.minecraft.network.chat.Component> names) {
        public static final Bodies NONE = new Bodies(new int[0], List.of());

        void encode(FriendlyByteBuf buf) {
            buf.writeVarIntArray(ids);
            buf.writeCollection(names, FriendlyByteBuf::writeComponent);
        }

        static Bodies decode(FriendlyByteBuf buf) {
            return new Bodies(buf.readVarIntArray(), buf.readList(FriendlyByteBuf::readComponent));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> () -> com.noirm.client.rinnegan.SixWheel.bodies(this));
        }
    }

    /** Where people have fallen round whoever wears the rings on the Outer Path. */
    public record Fallen(List<Vec3> at, List<net.minecraft.network.chat.Component> names) {
        void encode(FriendlyByteBuf buf) {
            buf.writeCollection(at, (b, v) -> {
                b.writeDouble(v.x);
                b.writeDouble(v.y);
                b.writeDouble(v.z);
            });
            buf.writeCollection(names, FriendlyByteBuf::writeComponent);
        }

        static Fallen decode(FriendlyByteBuf buf) {
            return new Fallen(buf.readList(b -> new Vec3(b.readDouble(), b.readDouble(), b.readDouble())), buf.readList(FriendlyByteBuf::readComponent));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> () -> com.noirm.client.rinnegan.RodsView.fallen(this));
        }
    }

    /** A star ({@link RinneStar}) has landed at {@code at}, or was broken there. */
    public record Star(Vec3 at, float radius, int what) {
        /** {@link #MOON}: it was broken on a moon, and the moon with it. */
        public static final int LANDS = 0, BREAKS = 1, MOON = 2;

        void encode(FriendlyByteBuf buf) {
            writeVec(buf, at);
            buf.writeFloat(radius);
            buf.writeByte(what);
        }

        static Star decode(FriendlyByteBuf buf) {
            return new Star(readVec(buf), buf.readFloat(), buf.readByte());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> () -> com.noirm.client.rinnegan.StarView.landed(this));
        }
    }

    /** A star has been called: everybody who can see that piece of sky is told, however far away it comes down. */
    public record StarComes(Vec3 from, Vec3 to, float radius, int lands, int born) {
        void encode(FriendlyByteBuf buf) {
            writeVec(buf, from);
            writeVec(buf, to);
            buf.writeFloat(radius);
            buf.writeVarInt(lands);
            buf.writeInt(born);
        }

        static StarComes decode(FriendlyByteBuf buf) {
            return new StarComes(readVec(buf), readVec(buf), buf.readFloat(), buf.readVarInt(), buf.readInt());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> () -> com.noirm.client.rinnegan.StarView.comes(this));
        }
    }
}
