package com.noirm.workout;

import com.noirm.network.NoirmNetwork;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

/** Training between the player and the server (protocol 80). */
public final class GymPackets {
    private GymPackets() {}

    /** What this computer's player knows of their own body (a copy; plain values, safe on both sides). */
    public static final Body MINE = new Body();

    // ------------------------------------------------------------ to the server

    /** "I take the position": an exercise, with the thing at {@code thing} (an entity's id, or -1). */
    public record Begin(String exercise, int thing) {
        void encode(FriendlyByteBuf buf) {
            buf.writeUtf(exercise, 40);
            buf.writeVarInt(thing + 1);
        }

        static Begin decode(FriendlyByteBuf buf) {
            return new Begin(buf.readUtf(40), buf.readVarInt() - 1);
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            Exercise e = Exercise.get(exercise);
            if (player != null) {
                if (e == null) {
                    Workouts.end(player, false);
                } else {
                    LiftEntity lift = thing >= 0 && player.level().getEntity(thing) instanceof LiftEntity l && l.free(player) && l.distanceToSqr(player) < 36 ? l : null;
                    if (e.group().equals("weight") && lift == null) {
                        return;
                    }
                    Workouts.begin(player, e, lift);
                }
            }
            context.get().setPacketHandled(true);
        }
    }

    /** Going down or coming up, so that everybody sees it move: {@code rate} of a repetition each tick. */
    public record Move(boolean down, float rate) {
        void encode(FriendlyByteBuf buf) {
            buf.writeBoolean(down);
            buf.writeFloat(rate);
        }

        static Move decode(FriendlyByteBuf buf) {
            return new Move(buf.readBoolean(), buf.readFloat());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            if (player != null && Float.isFinite(rate) && Workouts.of(player) != null) {
                NoirmNetwork.sendToTracking(player, new Moving(player.getId(), down, Math.max(0f, Math.min(0.3f, rate))));
            }
            context.get().setPacketHandled(true);
        }
    }

    /** One repetition done, this well. */
    public record Rep(float quality) {
        void encode(FriendlyByteBuf buf) {
            buf.writeFloat(quality);
        }

        static Rep decode(FriendlyByteBuf buf) {
            return new Rep(buf.readFloat());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            if (player != null) {
                Workouts.rep(player, quality);
            }
            context.get().setPacketHandled(true);
        }
    }

    /** Small wishes: {@link GymWish} with a number and a word. */
    public record Wish(GymWish wish, int number, String word) {
        public Wish(GymWish wish) {
            this(wish, 0, "");
        }

        void encode(FriendlyByteBuf buf) {
            buf.writeEnum(wish);
            buf.writeInt(number);
            buf.writeUtf(word, 80);
        }

        static Wish decode(FriendlyByteBuf buf) {
            return new Wish(buf.readEnum(GymWish.class), buf.readInt(), buf.readUtf(80));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            if (player != null && player.isAlive()) {
                wish.grant(player, number, word);
            }
            context.get().setPacketHandled(true);
        }
    }

    // ------------------------------------------------------------ to the players

    /** {@code entity} trains now (an empty exercise: they stopped). {@code rate} above 0: on and on by the world's clock, so a whole class moves as one (told again every two seconds). */
    public record Show(int entity, String exercise, String lift, float kilos, float facing, float rate) {
        public Show(int entity, String exercise, String lift, float kilos, float facing) {
            this(entity, exercise, lift, kilos, facing, 0f);
        }

        public Show(int entity, String exercise, String lift, float kilos) {
            this(entity, exercise, lift, kilos, Float.NaN);
        }

        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(entity);
            buf.writeUtf(exercise);
            buf.writeUtf(lift);
            buf.writeFloat(kilos);
            buf.writeFloat(facing);
            buf.writeFloat(rate);
        }

        static Show decode(FriendlyByteBuf buf) {
            return new Show(buf.readVarInt(), buf.readUtf(), buf.readUtf(), buf.readFloat(), buf.readFloat(), buf.readFloat());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.workout.GymClient.show(this));
            context.get().setPacketHandled(true);
        }
    }

    public record Moving(int entity, boolean down, float rate) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(entity);
            buf.writeBoolean(down);
            buf.writeFloat(rate);
        }

        static Moving decode(FriendlyByteBuf buf) {
            return new Moving(buf.readVarInt(), buf.readBoolean(), buf.readFloat());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.workout.GymClient.moving(this));
            context.get().setPacketHandled(true);
        }
    }

    /** A repetition of theirs counted: the {@code n}th of this set (-1: it failed). */
    public record Done(int entity, int n, float quality, float effort) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(entity);
            buf.writeInt(n);
            buf.writeFloat(quality);
            buf.writeFloat(effort);
        }

        static Done decode(FriendlyByteBuf buf) {
            return new Done(buf.readVarInt(), buf.readInt(), buf.readFloat(), buf.readFloat());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.workout.GymClient.done(this));
            context.get().setPacketHandled(true);
        }
    }

    /** Your own session: how heavy it is for you, how many you have in you, how much is used. */
    public record Mine(String exercise, float kilos, float heavy, int possible, float effort, float[] tired) {
        void encode(FriendlyByteBuf buf) {
            buf.writeUtf(exercise);
            buf.writeFloat(kilos);
            buf.writeFloat(heavy);
            buf.writeVarInt(possible);
            buf.writeFloat(effort);
            for (int i = 0; i < Exercise.Part.values().length; i++) {
                buf.writeFloat(tired[i]);
            }
        }

        static Mine decode(FriendlyByteBuf buf) {
            String e = buf.readUtf();
            float k = buf.readFloat(), h = buf.readFloat();
            int n = buf.readVarInt();
            float f = buf.readFloat();
            float[] t = new float[Exercise.Part.values().length];
            for (int i = 0; i < t.length; i++) {
                t[i] = buf.readFloat();
            }
            return new Mine(e, k, h, n, f, t);
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.workout.GymClient.mine(this));
            context.get().setPacketHandled(true);
        }
    }

    /** Your run, twice a second: pace, heart, how far and long, laps and the next flag (-1: no path). */
    public record RunState(boolean on, int pace, float heart, float metres, int seconds, boolean blown, int laps, int next, boolean hands) {
        void encode(FriendlyByteBuf buf) {
            buf.writeBoolean(on);
            buf.writeByte(pace);
            buf.writeFloat(heart);
            buf.writeFloat(metres);
            buf.writeVarInt(seconds);
            buf.writeBoolean(blown);
            buf.writeVarInt(laps);
            buf.writeInt(next);
            buf.writeBoolean(hands);
        }

        static RunState decode(FriendlyByteBuf buf) {
            return new RunState(buf.readBoolean(), buf.readByte(), buf.readFloat(), buf.readFloat(), buf.readVarInt(), buf.readBoolean(), buf.readVarInt(), buf.readInt(), buf.readBoolean());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.workout.GymClient.run(this));
            context.get().setPacketHandled(true);
        }
    }

    /** Your body. */
    public record BodySync(CompoundTag tag) {
        void encode(FriendlyByteBuf buf) {
            buf.writeNbt(tag);
        }

        static BodySync decode(FriendlyByteBuf buf) {
            return new BodySync(buf.readNbt());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            if (tag != null) {
                MINE.load(tag);
            }
            context.get().setPacketHandled(true);
        }
    }

    /** A moment to remember, on the screen: a record (key, what it was, what it is now) or a morning after a good night. */
    public record Moment(String kind, String title, List<Gains.Grew> lines) {
        void encode(FriendlyByteBuf buf) {
            buf.writeUtf(kind);
            buf.writeUtf(title);
            buf.writeCollection(lines, (b, l) -> {
                b.writeUtf(l.key());
                b.writeFloat(l.before());
                b.writeFloat(l.after());
            });
        }

        static Moment decode(FriendlyByteBuf buf) {
            return new Moment(buf.readUtf(), buf.readUtf(), buf.readCollection(ArrayList::new, b -> new Gains.Grew(b.readUtf(), b.readFloat(), b.readFloat())));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.workout.GymClient.moment(this));
            context.get().setPacketHandled(true);
        }
    }

    /** Arm wrestling: against whom ({@code foe}), how far it leans (1 won), ticks a beat (0: over, or not begun), whether they push with all they have, whose match, and a word. */
    public record Arm(int foe, float tilt, int beat, boolean surge, int who, String word) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(foe);
            buf.writeFloat(tilt);
            buf.writeVarInt(beat);
            buf.writeBoolean(surge);
            buf.writeInt(who);
            buf.writeUtf(word);
        }

        static Arm decode(FriendlyByteBuf buf) {
            return new Arm(buf.readVarInt(), buf.readFloat(), buf.readVarInt(), buf.readBoolean(), buf.readInt(), buf.readUtf());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.workout.ArmScreen.receive(this));
            context.get().setPacketHandled(true);
        }
    }

    /** {@code days} pass in one scene (client/workout/MontageScreen): the days done before, of how many, whose programme, and the movements to show. */
    public record Scene(int days, int from, int of, String master, String shows) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(days);
            buf.writeVarInt(from);
            buf.writeVarInt(of);
            buf.writeUtf(master);
            buf.writeUtf(shows);
        }

        static Scene decode(FriendlyByteBuf buf) {
            return new Scene(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readUtf(), buf.readUtf());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.workout.MontageScreen.open(this));
            context.get().setPacketHandled(true);
        }
    }

    /** What the journal can't know by itself: who holds the land's records, and the crew with what each trains. */
    public record Pages(CompoundTag tag) {
        void encode(FriendlyByteBuf buf) {
            buf.writeNbt(tag);
        }

        static Pages decode(FriendlyByteBuf buf) {
            return new Pages(buf.readNbt());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.workout.JournalScreen.open(tag));
            context.get().setPacketHandled(true);
        }
    }

    /** The same for others who make somebody move. */
    public static void show(LivingEntity who, Show packet) {
        showNear(who, packet);
    }

    /** Somebody doing an exercise, for everyone who sees them (a shadow clone at work). */
    public static void showTo(LivingEntity who, Show show) {
        showNear(who, show);
    }

    static void showNear(LivingEntity who, Object packet) {
        NoirmNetwork.sendToTrackingAndSelf(who, packet);
    }

    public static int register(SimpleChannel channel, int id) {
        channel.messageBuilder(Begin.class, id++, NetworkDirection.PLAY_TO_SERVER).encoder(Begin::encode).decoder(Begin::decode).consumerMainThread(Begin::handle).add();
        channel.messageBuilder(Move.class, id++, NetworkDirection.PLAY_TO_SERVER).encoder(Move::encode).decoder(Move::decode).consumerMainThread(Move::handle).add();
        channel.messageBuilder(Rep.class, id++, NetworkDirection.PLAY_TO_SERVER).encoder(Rep::encode).decoder(Rep::decode).consumerMainThread(Rep::handle).add();
        channel.messageBuilder(Wish.class, id++, NetworkDirection.PLAY_TO_SERVER).encoder(Wish::encode).decoder(Wish::decode).consumerMainThread(Wish::handle).add();
        channel.messageBuilder(Show.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(Show::encode).decoder(Show::decode).consumerMainThread(Show::handle).add();
        channel.messageBuilder(Moving.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(Moving::encode).decoder(Moving::decode).consumerMainThread(Moving::handle).add();
        channel.messageBuilder(Done.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(Done::encode).decoder(Done::decode).consumerMainThread(Done::handle).add();
        channel.messageBuilder(Mine.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(Mine::encode).decoder(Mine::decode).consumerMainThread(Mine::handle).add();
        channel.messageBuilder(BodySync.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(BodySync::encode).decoder(BodySync::decode).consumerMainThread(BodySync::handle).add();
        channel.messageBuilder(Moment.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(Moment::encode).decoder(Moment::decode).consumerMainThread(Moment::handle).add();
        channel.messageBuilder(RunState.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(RunState::encode).decoder(RunState::decode).consumerMainThread(RunState::handle).add();
        channel.messageBuilder(Scene.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(Scene::encode).decoder(Scene::decode).consumerMainThread(Scene::handle).add();
        channel.messageBuilder(Arm.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(Arm::encode).decoder(Arm::decode).consumerMainThread(Arm::handle).add();
        channel.messageBuilder(Pages.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(Pages::encode).decoder(Pages::decode).consumerMainThread(Pages::handle).add();
        return id;
    }
}
