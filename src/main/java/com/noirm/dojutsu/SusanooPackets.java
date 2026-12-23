package com.noirm.dojutsu;

import com.noirm.client.eyes.ClientSusanoo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/** Server → client: how a Susanoo stands, each blow it throws, and what it lets fly. */
public final class SusanooPackets {
    private SusanooPackets() {}

    public static int register(SimpleChannel channel, int id) {
        channel.messageBuilder(State.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(State::encode).decoder(State::decode).consumerMainThread(State::handle).add();
        channel.messageBuilder(Blow.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Blow::encode).decoder(Blow::decode).consumerMainThread(Blow::handle).add();
        channel.messageBuilder(Shot.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Shot::encode).decoder(Shot::decode).consumerMainThread(Shot::handle).add();
        return id;
    }

    /** {@code stage} 0: gone ({@code health} 0 then means it was broken). {@code health}: 0–100 % of this stage's own. */
    public record State(int entity, int stage, int color, int arms, int health, boolean worn, boolean guard) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(entity);
            buf.writeByte(stage);
            buf.writeInt(color);
            buf.writeByte(arms);
            buf.writeByte(health);
            buf.writeBoolean(worn);
            buf.writeBoolean(guard);
        }

        static State decode(FriendlyByteBuf buf) {
            return new State(buf.readVarInt(), buf.readByte(), buf.readInt(), buf.readByte(), buf.readByte(), buf.readBoolean(), buf.readBoolean());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientSusanoo.state(this));
            context.get().setPacketHandled(true);
        }
    }

    public record Blow(int entity, int move) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(entity);
            buf.writeByte(move);
        }

        static Blow decode(FriendlyByteBuf buf) {
            return new Blow(buf.readVarInt(), buf.readByte());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientSusanoo.blow(this));
            context.get().setPacketHandled(true);
        }
    }

    /** Something flying straight for {@code life} ticks: {@code kind} is a {@link Susanoo.ShotKind}. */
    public record Shot(int kind, int color, Vec3 from, Vec3 step, int life, float size) {
        void encode(FriendlyByteBuf buf) {
            buf.writeByte(kind);
            buf.writeInt(color);
            buf.writeDouble(from.x);
            buf.writeDouble(from.y);
            buf.writeDouble(from.z);
            buf.writeFloat((float) step.x);
            buf.writeFloat((float) step.y);
            buf.writeFloat((float) step.z);
            buf.writeVarInt(life);
            buf.writeFloat(size);
        }

        static Shot decode(FriendlyByteBuf buf) {
            return new Shot(buf.readByte(), buf.readInt(), new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                    new Vec3(buf.readFloat(), buf.readFloat(), buf.readFloat()), buf.readVarInt(), buf.readFloat());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientSusanoo.shot(this));
            context.get().setPacketHandled(true);
        }
    }
}
