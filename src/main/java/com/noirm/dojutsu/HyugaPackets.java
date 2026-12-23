package com.noirm.dojutsu;

import com.noirm.client.eyes.HyugaView;
import com.noirm.network.NoirmNetwork;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/** What the Hyūga's arts look like, told to everyone near (docs/WAVE_BOTH_EYES.md, protocol 71). */
public final class HyugaPackets {
    private HyugaPackets() {}

    public static int register(SimpleChannel channel, int id) {
        channel.messageBuilder(Palm.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Palm::encode).decoder(Palm::decode).consumerMainThread(Palm::handle).add();
        channel.messageBuilder(Show.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Show::encode).decoder(Show::decode).consumerMainThread(Show::handle).add();
        channel.messageBuilder(Rhythm.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Rhythm::encode).decoder(Rhythm::decode).consumerMainThread(Rhythm::handle).add();
        channel.messageBuilder(FarSight.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(FarSight::encode).decoder(FarSight::decode).consumerMainThread(FarSight::handle).add();
        channel.messageBuilder(SightReport.Seen.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SightReport.Seen::encode).decoder(SightReport.Seen::decode).consumerMainThread(SightReport.Seen::handle).add();
        return id;
    }

    private static void client(Supplier<NetworkEvent.Context> context, Runnable work) {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> work::run);
        context.get().setPacketHandled(true);
    }

    /**
     * A palm lands: a soft flash that goes in through the front of the body and comes out of the back.
     *
     * @param height where on the body, 0 the feet to 1 the crown
     * @param power  0 a needle palm to 1 a finisher
     */
    public record Palm(int attacker, int target, float height, float power, int colour) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(attacker);
            buf.writeVarInt(target);
            buf.writeFloat(height);
            buf.writeFloat(power);
            buf.writeInt(colour);
        }

        static Palm decode(FriendlyByteBuf buf) {
            return new Palm(buf.readVarInt(), buf.readVarInt(), buf.readFloat(), buf.readFloat(), buf.readInt());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> HyugaView.palm(this));
        }
    }

    /** What stands round a body for a while. */
    public enum Kind {
        /** The trigram under the feet; {@code size} is how full it is, 0-1. */
        TRIGRAM,
        /** The Rotation; {@code size} is its radius. */
        DOME,
        /** The Protective Palms' net of blades; {@code size} is its radius. */
        NET,
        /** The Twin Lions on the fists. */
        LIONS,
        /** A lion's jaws close ({@code extra}: 0 the left fist, 1 the right). */
        BITE,
        /** The Gentle Gates; {@code extra} is how many stand open. */
        GATES,
        /** The field of the 64 Palms on the ground; {@code extra} is how many of its rings are lit. */
        FIELD,
        /** An Air Palm crosses {@code size} blocks. */
        AIR,
        /** The Sun's Eye wakes; {@code extra} is its stage. */
        SUN
    }

    /** {@code ticks} 0 takes it away. */
    public record Show(int entity, Kind kind, int ticks, float size, int colour, int extra) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(entity);
            buf.writeEnum(kind);
            buf.writeVarInt(ticks);
            buf.writeFloat(size);
            buf.writeInt(colour);
            buf.writeVarInt(extra);
        }

        static Show decode(FriendlyByteBuf buf) {
            return new Show(buf.readVarInt(), buf.readEnum(Kind.class), buf.readVarInt(), buf.readFloat(), buf.readInt(), buf.readVarInt());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> HyugaView.show(this));
        }
    }

    public static void show(LivingEntity entity, Kind kind, int ticks, float size, int extra) {
        if (!entity.level().isClientSide()) {
            NoirmNetwork.sendToTrackingAndSelf(entity, new Show(entity.getId(), kind, ticks, size, Byakugan.colour(entity), extra));
        }
    }

    /**
     * The rhythm of the 64 Palms, to the one who throws them: the next beat is {@code ticks} away.
     *
     * @param wave   the wave the beat throws (0 the first), or -1: it is over
     * @param how    how the last press went: 0 none yet, 1 good, 2 dead on, 3 missed
     * @param palms  how many palms the beat throws
     */
    public record Rhythm(int wave, int waves, int ticks, int how, int palms) {
        void encode(FriendlyByteBuf buf) {
            buf.writeByte(wave);
            buf.writeByte(waves);
            buf.writeVarInt(ticks);
            buf.writeByte(how);
            buf.writeVarInt(palms);
        }

        static Rhythm decode(FriendlyByteBuf buf) {
            return new Rhythm(buf.readByte(), buf.readByte(), buf.readVarInt(), buf.readByte(), buf.readVarInt());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            client(context, () -> HyugaView.rhythm(this));
        }
    }

    /**
     * How a player looks with the open eye (client to server, once a second while it isn't the resting look):
     * 0 as usual, 1 the dark focused look, 2 the eye has left the body, 3 focused past the free range.
     */
    public record FarSight(int look) {
        void encode(FriendlyByteBuf buf) {
            buf.writeByte(look);
        }

        static FarSight decode(FriendlyByteBuf buf) {
            return new FarSight(buf.readByte());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            if (player != null) {
                ByakuganSight.looking(player, look);
            }
            context.get().setPacketHandled(true);
        }
    }
}
