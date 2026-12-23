package com.noirm.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/** Silent Killing (protocol 68): the Hidden Mist, the ripples of what is heard in it, and a scene's spoken lines. */
public final class MistPackets {
    private MistPackets() {}

    public static int register(SimpleChannel channel, int id) {
        channel.messageBuilder(Mist.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Mist::encode).decoder(Mist::decode).consumerMainThread(Mist::handle).add();
        channel.messageBuilder(Ripple.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Ripple::encode).decoder(Ripple::decode).consumerMainThread(Ripple::handle).add();
        channel.messageBuilder(Line.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Line::encode).decoder(Line::decode).consumerMainThread(Line::handle).add();
        return id;
    }

    private static void write(FriendlyByteBuf buf, Vec3 v) {
        buf.writeDouble(v.x);
        buf.writeDouble(v.y);
        buf.writeDouble(v.z);
    }

    private static Vec3 read(FriendlyByteBuf buf) {
        return new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
    }

    /** What a mist is to you: blind in it, on its caster's side (you know your way in it), or seeing through it (the Byakugan). */
    public enum View { BLIND, SIDE, THROUGH }

    /** One mist, sent again every second: {@code rise} ticks to close in, {@code age} so far, {@code left} to go (0: gone). */
    public record Mist(int id, Vec3 centre, float radius, int rise, int age, int left, View view) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(id);
            write(buf, centre);
            buf.writeFloat(radius);
            buf.writeVarInt(rise);
            buf.writeVarInt(age);
            buf.writeVarInt(left);
            buf.writeEnum(view);
        }

        static Mist decode(FriendlyByteBuf buf) {
            return new Mist(buf.readVarInt(), read(buf), buf.readFloat(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readEnum(View.class));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.flow.MistClient.mist(this));
            context.get().setPacketHandled(true);
        }
    }

    /** Something was heard at {@code at}: {@code loud} 0-1 (already as faint as you hear it), {@code foe}: not one of yours. */
    public record Ripple(Vec3 at, float loud, boolean foe) {
        void encode(FriendlyByteBuf buf) {
            write(buf, at);
            buf.writeFloat(loud);
            buf.writeBoolean(foe);
        }

        static Ripple decode(FriendlyByteBuf buf) {
            return new Ripple(read(buf), buf.readFloat(), buf.readBoolean());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.flow.MistClient.ripple(this));
            context.get().setPacketHandled(true);
        }
    }

    /** A line spoken in the scene you are in (its lang key), shown as a subtitle. */
    public record Line(String key) {
        void encode(FriendlyByteBuf buf) {
            buf.writeUtf(key, 128);
        }

        static Line decode(FriendlyByteBuf buf) {
            return new Line(buf.readUtf(128));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.impact.SceneCamera.line(key));
            context.get().setPacketHandled(true);
        }
    }
}
