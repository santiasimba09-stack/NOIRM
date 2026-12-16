package com.noirm.network;

import com.noirm.client.ClientCombat;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * Server → client combat messages. Handlers go through {@link DistExecutor} so a dedicated server
 * never loads client-only classes.
 */
public final class CombatClientPackets {
    private CombatClientPackets() {}

    /** Not an animation: tells clients to freeze the entity's animation for {@code durationTicks} (hit-stop). */
    public static final ResourceLocation HITSTOP = com.noirm.Noirm.id("hitstop");

    /**
     * Play a player animation on {@code entityId}, stretched to last {@code durationTicks}. {@code blendTicks} is how
     * many ticks the move fades in over (0 = the animation's own), for a move thrown from a stance it wasn't made for
     * (Garou's copied moves).
     */
    public record PlayAnimation(int entityId, ResourceLocation animation, int durationTicks, int blendTicks) {
        public PlayAnimation(int entityId, ResourceLocation animation, int durationTicks) {
            this(entityId, animation, durationTicks, 0);
        }

        public void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(entityId);
            buf.writeResourceLocation(animation);
            buf.writeVarInt(durationTicks);
            buf.writeVarInt(blendTicks);
        }

        public static PlayAnimation decode(FriendlyByteBuf buf) {
            return new PlayAnimation(buf.readVarInt(), buf.readResourceLocation(), buf.readVarInt(), buf.readVarInt());
        }

        public void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientCombat.playAnimation(this));
            context.get().setPacketHandled(true);
        }
    }

    /**
     * The local player's own combat state, for the HUD and their stance: the sub-stance (its
     * ordinal), the stance animation it shows ({@code ""} = the client picks the style's own) and
     * how many ticks the switch into it snaps over.
     */
    public record SyncState(boolean combatMode, boolean guarding, float posture, float maxPosture,
                            int subStance, String stance, int stanceSwitch) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeBoolean(combatMode);
            buf.writeBoolean(guarding);
            buf.writeFloat(posture);
            buf.writeFloat(maxPosture);
            buf.writeByte(subStance);
            buf.writeUtf(stance, 128);
            buf.writeByte(stanceSwitch);
        }

        public static SyncState decode(FriendlyByteBuf buf) {
            return new SyncState(buf.readBoolean(), buf.readBoolean(), buf.readFloat(), buf.readFloat(),
                    buf.readByte(), buf.readUtf(128), buf.readByte());
        }

        public void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientCombat.syncState(this));
            context.get().setPacketHandled(true);
        }
    }

    /** Something happened to the local player that the screen should feel: shake, flash, etc. */
    public record Feedback(Kind kind, float strength, int targetId, float targetPosture, float targetMaxPosture) {
        public enum Kind { HIT_DEALT, HIT_TAKEN, GUARD, PARRY, POSTURE_BREAK, PERFECT_DODGE, FOCUS, NO_STAMINA, SHAKE,
            PERCEPTION_FOCUS, JUST_FRAME }

        public static Feedback simple(Kind kind, float strength) {
            return new Feedback(kind, strength, -1, 0, 0);
        }

        /**
         * Perception focus: your perception slows {@code attackerId}'s incoming attack by {@code slowdown}
         * (0.2 = 20% slower) for about {@code ticks}. Reuses the fields: targetPosture carries the ticks.
         */
        public static Feedback perceptionFocus(int attackerId, int ticks, float slowdown) {
            return new Feedback(Kind.PERCEPTION_FOCUS, slowdown, attackerId, ticks, 0);
        }

        public void encode(FriendlyByteBuf buf) {
            buf.writeEnum(kind);
            buf.writeFloat(strength);
            buf.writeVarInt(targetId);
            buf.writeFloat(targetPosture);
            buf.writeFloat(targetMaxPosture);
        }

        public static Feedback decode(FriendlyByteBuf buf) {
            return new Feedback(buf.readEnum(Kind.class), buf.readFloat(), buf.readVarInt(), buf.readFloat(), buf.readFloat());
        }

        public void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientCombat.feedback(this));
            context.get().setPacketHandled(true);
        }
    }

    /**
     * A struggle's bar ({@code combat.Struggle}) for a player locked in one: fighters {@code a} and {@code b}, the meter
     * (-1 = A loses, +1 = A wins), ticks left of {@code total}, whether it's still on, and its kind (strike, weapon, jutsu).
     */
    public record StruggleSync(int a, int b, float meter, int left, int total, boolean active, int kind) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeVarInt(a);
            buf.writeVarInt(b);
            buf.writeFloat(meter);
            buf.writeVarInt(left);
            buf.writeVarInt(total);
            buf.writeBoolean(active);
            buf.writeVarInt(kind);
        }

        public static StruggleSync decode(FriendlyByteBuf buf) {
            return new StruggleSync(buf.readVarInt(), buf.readVarInt(), buf.readFloat(), buf.readVarInt(), buf.readVarInt(),
                    buf.readBoolean(), buf.readVarInt());
        }

        public void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.noirm.client.StruggleHud.sync(this));
            context.get().setPacketHandled(true);
        }
    }
}
