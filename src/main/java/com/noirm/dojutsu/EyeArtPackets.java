package com.noirm.dojutsu;

import com.noirm.client.eyes.ClientEyeArts;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/** Server → client: what the Mangekyō's arts look like (drawn by {@code client/eyes/EyeArtsRenderer}). */
public final class EyeArtPackets {
    private EyeArtPackets() {}

    public static int register(SimpleChannel channel, int id) {
        channel.messageBuilder(Flames.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Flames::encode).decoder(Flames::decode).consumerMainThread(Flames::handle).add();
        channel.messageBuilder(Body.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Body::encode).decoder(Body::decode).consumerMainThread(Body::handle).add();
        channel.messageBuilder(Orb.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Orb::encode).decoder(Orb::decode).consumerMainThread(Orb::handle).add();
        channel.messageBuilder(Crows.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Crows::encode).decoder(Crows::decode).consumerMainThread(Crows::handle).add();
        channel.messageBuilder(Hearing.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Hearing::encode).decoder(Hearing::decode).consumerMainThread(Hearing::handle).add();
        return id;
    }

    /** You are without sight; how well you hear ({@link BlindFight}), and whether it is your eyes that are gone. Sent every second of it. */
    public record Hearing(int level, boolean eyesGone) {
        void encode(FriendlyByteBuf buf) {
            buf.writeByte(level);
            buf.writeBoolean(eyesGone);
        }

        static Hearing decode(FriendlyByteBuf buf) {
            return new Hearing(buf.readByte(), buf.readBoolean());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientEyeArts.hearing(this));
            context.get().setPacketHandled(true);
        }
    }

    /** Black flames cling to {@code entity} for {@code ticks} more (0: they are out). */
    public record Flames(int entity, int ticks) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(entity);
            buf.writeVarInt(ticks);
        }

        static Flames decode(FriendlyByteBuf buf) {
            return new Flames(buf.readVarInt(), buf.readVarInt());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientEyeArts.flames(entity, ticks));
            context.get().setPacketHandled(true);
        }
    }

    /** What else can hold a body: thorns of black flame round it, time standing still, a cord to {@code other}, an eye's grip, crows circling it. */
    public enum Hold { THORNS, STILL, CORD, MARK, CROWS }

    public record Body(Hold hold, int entity, int other, int ticks) {
        void encode(FriendlyByteBuf buf) {
            buf.writeEnum(hold);
            buf.writeVarInt(entity);
            buf.writeVarInt(other);
            buf.writeVarInt(ticks);
        }

        static Body decode(FriendlyByteBuf buf) {
            return new Body(buf.readEnum(Hold.class), buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientEyeArts.hold(this));
            context.get().setPacketHandled(true);
        }
    }

    /** Ōhirume's sphere {@code id}: where it is now, how big, and how long it lasts (0: it is gone). */
    public record Orb(int id, Vec3 at, float radius, int ticks) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(id);
            buf.writeDouble(at.x);
            buf.writeDouble(at.y);
            buf.writeDouble(at.z);
            buf.writeFloat(radius);
            buf.writeVarInt(ticks);
        }

        static Orb decode(FriendlyByteBuf buf) {
            return new Orb(buf.readVarInt(), new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()), buf.readFloat(), buf.readVarInt());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientEyeArts.orb(this));
            context.get().setPacketHandled(true);
        }
    }

    /** {@code count} crows burst out of {@code from}; most scatter, some come together again at {@code to}. */
    public record Crows(Vec3 from, Vec3 to, int count) {
        void encode(FriendlyByteBuf buf) {
            for (Vec3 at : new Vec3[] {from, to}) {
                buf.writeDouble(at.x);
                buf.writeDouble(at.y);
                buf.writeDouble(at.z);
            }
            buf.writeVarInt(count);
        }

        static Crows decode(FriendlyByteBuf buf) {
            return new Crows(new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                    new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()), buf.readVarInt());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientEyeArts.crows(this));
            context.get().setPacketHandled(true);
        }
    }
}
