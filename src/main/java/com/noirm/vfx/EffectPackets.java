package com.noirm.vfx;

import com.noirm.biju.CloakLooks;
import com.noirm.network.NoirmNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/**
 * The VFX base and the beast cloak, server → client (docs/WAVE_UNIQUE_RUNS.md wave 4; protocol 58): how a cloak looks
 * on an entity, a tail lashing out, an effect file played on an entity, and the client's own effect settings.
 */
public final class EffectPackets {
    private EffectPackets() {}

    public static int register(SimpleChannel channel, int id) {
        channel.messageBuilder(Cloak.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Cloak::encode).decoder(Cloak::decode).consumerMainThread(Cloak::handle).add();
        channel.messageBuilder(Lash.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Lash::encode).decoder(Lash::decode).consumerMainThread(Lash::handle).add();
        channel.messageBuilder(Play.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Play::encode).decoder(Play::decode).consumerMainThread(Play::handle).add();
        channel.messageBuilder(Option.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Option::encode).decoder(Option::decode).consumerMainThread(Option::handle).add();
        return id;
    }

    /**
     * How {@code entity}'s chakra cloak looks now ({@link CloakLooks.Look#NONE}: no cloak, no seal glow, no scars);
     * {@code burst}: it just changed stage (the shell pops, a ring and sparks fly).
     */
    public record Cloak(int entity, CloakLooks.Look look, boolean burst) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(entity);
            look.encode(buf);
            buf.writeBoolean(burst);
        }

        static Cloak decode(FriendlyByteBuf buf) {
            return new Cloak(buf.readVarInt(), CloakLooks.Look.decode(buf), buf.readBoolean());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.vfx.ClientCloaks.look(entity, look, burst));
            context.get().setPacketHandled(true);
        }
    }

    /**
     * One of {@code entity}'s tails moves toward {@code x/y/z}: {@code kind} is a {@link com.noirm.biju.TailLash.Kind}
     * (jab, stab, sweep, grab, slam, guard) and {@code windup} the ticks it coils back before it strikes (0: at once).
     */
    public record Lash(int entity, int tail, double x, double y, double z, int kind, int windup) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(entity);
            buf.writeVarInt(tail);
            buf.writeDouble(x);
            buf.writeDouble(y);
            buf.writeDouble(z);
            buf.writeByte(kind);
            buf.writeVarInt(windup);
        }

        static Lash decode(FriendlyByteBuf buf) {
            return new Lash(buf.readVarInt(), buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readByte(), buf.readVarInt());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.vfx.ClientCloaks.lash(this));
            context.get().setPacketHandled(true);
        }
    }

    /**
     * The effect file {@code assets/noirm/vfx/effects/<effect>.json} played on {@code entity} (-1: at {@code x/y/z}),
     * tinted {@code tint} (-1: the file's own colours).
     */
    public record Play(int entity, String effect, double x, double y, double z, int tint) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(entity);
            buf.writeUtf(effect, 96);
            buf.writeDouble(x);
            buf.writeDouble(y);
            buf.writeDouble(z);
            buf.writeInt(tint);
        }

        static Play decode(FriendlyByteBuf buf) {
            return new Play(buf.readVarInt(), buf.readUtf(96), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readInt());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.vfx.VfxClient.play(this));
            context.get().setPacketHandled(true);
        }
    }

    /** {@code /noirm vfx}: the effect settings live in the client's config, so the server asks it to show or change one. */
    public record Option(String option, String value) {
        void encode(FriendlyByteBuf buf) {
            buf.writeUtf(option, 32);
            buf.writeUtf(value, 96);
        }

        static Option decode(FriendlyByteBuf buf) {
            return new Option(buf.readUtf(32), buf.readUtf(96));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.vfx.VfxClient.option(option, value));
            context.get().setPacketHandled(true);
        }
    }

    /** Plays {@code effect} on {@code entity} for everyone who can see it. */
    public static void play(Entity entity, String effect, int tint) {
        NoirmNetwork.sendToTrackingAndSelf(entity, new Play(entity.getId(), effect, entity.getX(), entity.getY(), entity.getZ(), tint));
    }

    public static void option(ServerPlayer player, String option, String value) {
        NoirmNetwork.sendToPlayer(player, new Option(option, value));
    }
}
