package com.noirm.network;

import com.noirm.combat.CombatStates;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/** The shared fight core (combat.FightCore; protocol 67): your pips, heat and beat; the director's effects; paired scenes; the ultimate key. */
public final class DuelPackets {
    private DuelPackets() {}

    public static int register(SimpleChannel channel, int id) {
        channel.messageBuilder(Sync.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Sync::encode).decoder(Sync::decode).consumerMainThread(Sync::handle).add();
        channel.messageBuilder(Fx.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Fx::encode).decoder(Fx::decode).consumerMainThread(Fx::handle).add();
        channel.messageBuilder(Scene.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Scene::encode).decoder(Scene::decode).consumerMainThread(Scene::handle).add();
        channel.messageBuilder(Ultimate.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Ultimate::encode).decoder(Ultimate::decode).consumerMainThread(Ultimate::handle).add();
        return id;
    }

    /**
     * Your own duel: vanish pips, heat 0-5 ({@code ultimate}: the style's ultimate is ready), the initiative, the
     * finisher prompt (ticks left, 0 = none), and the beat ({@code beat} ticks apart from game time {@code beatFrom};
     * 0 = no exchange open).
     */
    public record Sync(int pips, float heat, boolean ultimate, boolean initiative, int finisher, float beat, double beatFrom) {
        void encode(FriendlyByteBuf buf) {
            buf.writeByte(pips);
            buf.writeFloat(heat);
            buf.writeByte((ultimate ? 1 : 0) | (initiative ? 2 : 0));
            buf.writeByte(finisher);
            buf.writeFloat(beat);
            buf.writeDouble(beatFrom);
        }

        static Sync decode(FriendlyByteBuf buf) {
            int pips = buf.readByte();
            float heat = buf.readFloat();
            int bits = buf.readByte();
            return new Sync(pips, heat, (bits & 1) != 0, (bits & 2) != 0, buf.readByte(), buf.readFloat(), buf.readDouble());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.flow.DuelHud.sync(this));
            context.get().setPacketHandled(true);
        }
    }

    /** One of the director's effects ({@link com.noirm.combat.Director}); each client's director setting decides what shows. */
    public record Fx(Kind kind, int entity, Vec3 from, Vec3 to, int colour, String object) {
        public enum Kind { GLINT, AFTERIMAGES, SLIDE, VANISH, CHASE, EXTENSION, CLASH, DECOY }

        void encode(FriendlyByteBuf buf) {
            buf.writeEnum(kind);
            buf.writeVarInt(entity);
            for (Vec3 v : new Vec3[]{from, to}) {
                buf.writeDouble(v.x);
                buf.writeDouble(v.y);
                buf.writeDouble(v.z);
            }
            buf.writeInt(colour);
            buf.writeUtf(object, 32);
        }

        static Fx decode(FriendlyByteBuf buf) {
            return new Fx(buf.readEnum(Kind.class), buf.readVarInt(), new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                    new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()), buf.readInt(), buf.readUtf(32));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.impact.DirectorFx.play(this));
            context.get().setPacketHandled(true);
        }
    }

    /** A paired scene (a finisher, an ultimate) begins between two fighters, or ends early ({@code ticks} 0). {@code title}: its name's lang key the first time you throw it, else "". */
    public record Scene(int attacker, int victim, int ticks, float side, float distance, float height, float orbit, String title) {
        void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(attacker);
            buf.writeVarInt(victim);
            buf.writeVarInt(ticks);
            buf.writeFloat(side);
            buf.writeFloat(distance);
            buf.writeFloat(height);
            buf.writeFloat(orbit);
            buf.writeUtf(title, 128);
        }

        static Scene decode(FriendlyByteBuf buf) {
            return new Scene(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                    buf.readUtf(128));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.impact.SceneCamera.scene(this));
            context.get().setPacketHandled(true);
        }
    }

    /** Client → server: the ultimate key was held (the server checks the heat and the reach). */
    public record Ultimate() {
        void encode(FriendlyByteBuf buf) {}

        static Ultimate decode(FriendlyByteBuf buf) {
            return new Ultimate();
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            if (player != null && player.isAlive() && !player.isSpectator() && CombatStates.get(player).isCombatMode()) {
                com.noirm.combat.Scenes.ultimate(player);
            }
            context.get().setPacketHandled(true);
        }
    }
}
