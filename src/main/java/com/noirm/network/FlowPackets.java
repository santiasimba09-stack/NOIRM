package com.noirm.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/** The combat redesign, server → client (combat.FlowSystem; protocol 66): the flow HUD and the style trails. */
public final class FlowPackets {
    private FlowPackets() {}

    public static int register(SimpleChannel channel, int id) {
        channel.messageBuilder(Sync.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Sync::encode).decoder(Sync::decode).consumerMainThread(Sync::handle).add();
        channel.messageBuilder(StrikeFx.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(StrikeFx::encode).decoder(StrikeFx::decode).consumerMainThread(StrikeFx::handle).add();
        return id;
    }

    /**
     * The player's flow HUD: their flow style ("" = an old style, no HUD), the position they stand in, the hits thrown in
     * the live string ({@code hits} of {@code length}: the {@code length}th press is the finisher), the style's resource (0-100, named {@code resourceName}, drawn in {@code colour}) and the mode
     * stage (Garou's Monster Mode: 1, Awakened: 2).
     */
    public record Sync(String style, String position, int hits, int length, float resource, int stage, int colour, String resourceName) {
        void encode(FriendlyByteBuf buf) {
            buf.writeUtf(style);
            buf.writeUtf(position);
            buf.writeVarInt(hits);
            buf.writeVarInt(length);
            buf.writeFloat(resource);
            buf.writeVarInt(stage);
            buf.writeInt(colour);
            buf.writeUtf(resourceName);
        }

        static Sync decode(FriendlyByteBuf buf) {
            return new Sync(buf.readUtf(), buf.readUtf(), buf.readVarInt(), buf.readVarInt(), buf.readFloat(), buf.readVarInt(),
                    buf.readInt(), buf.readUtf());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.flow.FlowHud.sync(this));
            context.get().setPacketHandled(true);
        }
    }

    /**
     * {@code entity} throws a flow strike: its limbs leave a {@code kind} trail (palm, claw, fist) in {@code colour}
     * for {@code ticks}, at {@code intensity} 0-1 (move mastery brightens it).
     */
    public record StrikeFx(int entity, int colour, String kind, float intensity, int ticks) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(entity);
            buf.writeInt(colour);
            buf.writeUtf(kind);
            buf.writeFloat(intensity);
            buf.writeVarInt(ticks);
        }

        static StrikeFx decode(FriendlyByteBuf buf) {
            return new StrikeFx(buf.readVarInt(), buf.readInt(), buf.readUtf(), buf.readFloat(), buf.readVarInt());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.flow.StyleTrails.strike(this));
            context.get().setPacketHandled(true);
        }
    }
}
