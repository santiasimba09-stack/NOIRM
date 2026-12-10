package com.noirm.impact;

import com.noirm.network.NoirmNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/** Hits that land and power moments, server → client (docs/WAVE_UNIQUE_RUNS.md wave 2; protocol 56). */
public final class ImpactPackets {
    private ImpactPackets() {}

    public static int register(SimpleChannel channel, int id) {
        channel.messageBuilder(Hit.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Hit::encode).decoder(Hit::decode).consumerMainThread(Hit::handle).add();
        channel.messageBuilder(Frame.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Frame::encode).decoder(Frame::decode).consumerMainThread(Frame::handle).add();
        channel.messageBuilder(Moment.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Moment::encode).decoder(Moment::decode).consumerMainThread(Moment::handle).add();
        channel.messageBuilder(Feel.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Feel::encode).decoder(Feel::decode).consumerMainThread(Feel::handle).add();
        return id;
    }

    /**
     * A hit of {@code weight} landed on {@code target} (-1: a clash in the air) at chest {@code x/z}, feet {@code y}:
     * the shake, the echo and the cracks on every client near.
     */
    public record Hit(int target, int attacker, double x, double y, double z, float weight, int colour, int flags) {
        public static final int CHAKRA = 1, GROUNDED = 2, CLASH = 4;

        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(target);
            buf.writeVarInt(attacker);
            buf.writeDouble(x);
            buf.writeDouble(y);
            buf.writeDouble(z);
            buf.writeFloat(weight);
            buf.writeInt(colour);
            buf.writeByte(flags);
        }

        static Hit decode(FriendlyByteBuf buf) {
            return new Hit(buf.readVarInt(), buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(),
                    buf.readInt(), buf.readByte());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.impact.ImpactClient.hit(this));
            context.get().setPacketHandled(true);
        }
    }

    /** A finishing blow: the impact frame, centred on {@code x/y/z}, the target's outline in {@code colour}. */
    public record Frame(int target, int attacker, double x, double y, double z, int colour) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(target);
            buf.writeVarInt(attacker);
            buf.writeDouble(x);
            buf.writeDouble(y);
            buf.writeDouble(z);
            buf.writeInt(colour);
        }

        static Frame decode(FriendlyByteBuf buf) {
            return new Frame(buf.readVarInt(), buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readInt());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.impact.ImpactClient.frame(this));
            context.get().setPacketHandled(true);
        }
    }

    /**
     * A form switched on ({@code exhale} false: the FOV push, the sky tint, the title card the first time) or let go
     * ({@code exhale} true: steam off the body).
     */
    public record Moment(int entity, String form, int stage, int colour, int sky, boolean first, boolean shake, boolean exhale) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(entity);
            buf.writeUtf(form, 64);
            buf.writeVarInt(stage);
            buf.writeInt(colour);
            buf.writeInt(sky);
            buf.writeByte((first ? 1 : 0) | (shake ? 2 : 0) | (exhale ? 4 : 0));
        }

        static Moment decode(FriendlyByteBuf buf) {
            int entity = buf.readVarInt();
            String form = buf.readUtf(64);
            int stage = buf.readVarInt();
            int colour = buf.readInt();
            int sky = buf.readInt();
            int bits = buf.readByte();
            return new Moment(entity, form, stage, colour, sky, (bits & 1) != 0, (bits & 2) != 0, (bits & 4) != 0);
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.impact.PowerMomentClient.moment(this));
            context.get().setPacketHandled(true);
        }
    }

    /**
     * {@code /noirm feel}: the client's own settings live in its config file, so the server asks the client to show
     * ({@code option} "show") or change one, or to play a test effect ("test_frame", "test_shake").
     */
    public record Feel(String option, String value) {
        void encode(FriendlyByteBuf buf) {
            buf.writeUtf(option, 32);
            buf.writeUtf(value, 32);
        }

        static Feel decode(FriendlyByteBuf buf) {
            return new Feel(buf.readUtf(32), buf.readUtf(32));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.impact.ImpactClient.feel(option, value));
            context.get().setPacketHandled(true);
        }
    }

    public static void feel(ServerPlayer player, String option, String value) {
        NoirmNetwork.sendToPlayer(player, new Feel(option, value));
    }
}
