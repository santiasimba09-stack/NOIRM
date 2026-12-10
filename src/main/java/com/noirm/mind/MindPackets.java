package com.noirm.mind;

import com.noirm.network.NoirmNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/** Mindscape packets (docs/WAVE_SCIENCE.md S2, protocol 54): the HUD's state while you're inside your own mind. */
public final class MindPackets {
    private MindPackets() {}

    /** Registers the packets after the science ones ({@code NoirmNetwork.register}); returns the next free id. */
    public static int register(SimpleChannel channel, int id) {
        channel.messageBuilder(State.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(State::encode).decoder(State::decode).consumerMainThread(State::handle).add();
        return id;
    }

    /**
     * What the HUD shows. {@code trial} is empty in the hall; {@code countdown} is ticks until the trial's figures come;
     * {@code gauge} is a {@link TrialLogic.Gauge} ordinal with {@code meter} 0..100; {@code wake} is the sneak-to-wake
     * progress 0..1.
     */
    public record State(boolean active, String trial, int countdown, int gauge, float meter, int left, int total, boolean over, boolean won,
                        String why, float wake, boolean frozen) {
        public static final State NONE = new State(false, "", 0, 0, 0f, 0, 0, false, false, "", 0f, false);

        public void encode(FriendlyByteBuf buf) {
            buf.writeBoolean(active);
            if (!active) {
                return;
            }
            buf.writeUtf(trial, 24);
            buf.writeVarInt(countdown);
            buf.writeByte(gauge);
            buf.writeFloat(meter);
            buf.writeVarInt(left);
            buf.writeVarInt(total);
            buf.writeBoolean(over);
            buf.writeBoolean(won);
            buf.writeUtf(why, 24);
            buf.writeFloat(wake);
            buf.writeBoolean(frozen);
        }

        public static State decode(FriendlyByteBuf buf) {
            if (!buf.readBoolean()) {
                return NONE;
            }
            return new State(true, buf.readUtf(24), buf.readVarInt(), buf.readByte(), buf.readFloat(), buf.readVarInt(), buf.readVarInt(),
                    buf.readBoolean(), buf.readBoolean(), buf.readUtf(24), buf.readFloat(), buf.readBoolean());
        }

        public void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.mind.ClientMind.state(this));
            context.get().setPacketHandled(true);
        }
    }

    /** The state of {@code s} right now. */
    public static State state(Mindscape.Session s) {
        if (s == null) {
            return State.NONE;
        }
        long now = s.level.getGameTime();
        String trial = s.trial == null ? "" : s.trial.id();
        int countdown = s.trial != null && !s.spawned ? (int) Math.max(0, s.spawnAt - now) : 0;
        int gauge = s.trial == null ? 0 : TrialLogic.gauge(s.trial).ordinal();
        int total = s.trial == null ? 0 : TrialLogic.seconds(s.trial);
        return new State(true, trial, countdown, gauge, s.meter, s.secondsLeft(), total, s.over, s.won, s.why,
                Math.min(1f, s.sneakTicks / (float) Mindscape.WAKE_SNEAK_TICKS), Mindscape.frozen());
    }

    public static void sendState(ServerPlayer player, Mindscape.Session s) {
        if (player.connection != null) {
            NoirmNetwork.sendToPlayer(player, state(s));
        }
    }

    public static void sendClear(ServerPlayer player) {
        if (player.connection != null) {
            NoirmNetwork.sendToPlayer(player, State.NONE);
        }
    }
}
