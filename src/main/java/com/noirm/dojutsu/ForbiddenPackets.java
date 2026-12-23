package com.noirm.dojutsu;

import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

/** What the two forbidden jutsu show (protocol 71). */
public final class ForbiddenPackets {
    private ForbiddenPackets() {}

    public static int register(SimpleChannel channel, int id) {
        channel.messageBuilder(Dream.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(Dream::encode).decoder(Dream::decode).consumerMainThread(Dream::handle).add();
        channel.messageBuilder(Loop.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(Loop::encode).decoder(Loop::decode).consumerMainThread(Loop::handle).add();
        return id;
    }

    /** Your Izanagi: this many ticks left (0: it is over and the eye closes), which eye pays, and how many deaths it undid; one more than before = run it backwards. */
    public record Dream(int ticks, int side, int deaths) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(ticks);
            buf.writeByte(side);
            buf.writeVarInt(deaths);
        }

        static Dream decode(FriendlyByteBuf buf) {
            return new Dream(buf.readVarInt(), buf.readByte(), buf.readVarInt());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.eyes.DreamView.accept(this));
            context.get().setPacketHandled(true);
        }
    }

    /** Someone walks Izanami's circle: round {@code centre} from the angle {@code from}, {@code lap} ticks a round, for {@code ticks} (0: out of it). */
    public record Loop(int entity, Vec3 centre, float radius, float from, int lap, int ticks) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(entity);
            buf.writeDouble(centre.x);
            buf.writeDouble(centre.y);
            buf.writeDouble(centre.z);
            buf.writeFloat(radius);
            buf.writeFloat(from);
            buf.writeVarInt(lap);
            buf.writeVarInt(ticks);
        }

        static Loop decode(FriendlyByteBuf buf) {
            return new Loop(buf.readVarInt(), new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()), buf.readFloat(), buf.readFloat(), buf.readVarInt(), buf.readVarInt());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.eyes.InkCircle.accept(this));
            context.get().setPacketHandled(true);
        }
    }
}
