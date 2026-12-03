package com.noirm.client.toad;

import com.noirm.Noirm;
import com.noirm.client.model.CreatureRig;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/**
 * One toad's animation memory (the model's parts are shared by every toad): blended posture, springs and timers,
 * keyed by entity id and dropped when the toad leaves the client level.
 */
public final class ToadMotion {
    private static final Int2ObjectMap<ToadMotion> STATE = new Int2ObjectOpenHashMap<>();

    final long seed;
    final CreatureRig.Twitch croak, look;
    final CreatureRig.Spring sac = new CreatureRig.Spring(), squash = new CreatureRig.Spring(), rock = new CreatureRig.Spring(),
            cape = new CreatureRig.Spring();
    /** Blended posture: head droop (sulking), body crouch, throat puff. */
    float droop, crouch, puff;
    float lookYaw, lookPitch;
    float lastT = -1f;
    boolean wasAirborne;
    int lastHurt;

    private ToadMotion(UUID uuid) {
        seed = uuid.getLeastSignificantBits() ^ uuid.getMostSignificantBits();
        croak = new CreatureRig.Twitch(seed + 1, 4f, 11f, 0.9f);
        look = new CreatureRig.Twitch(seed + 2, 3f, 7f, 1.2f);
    }

    static ToadMotion of(Entity e) {
        return STATE.computeIfAbsent(e.getId(), id -> new ToadMotion(e.getUUID()));
    }

    float frameDelta(float ticks) {
        float dt = lastT < 0f ? 0f : (ticks - lastT) / 20f;
        lastT = ticks;
        return Math.max(0f, Math.min(0.1f, dt));
    }

    /** Forgets toads that leave the level, so the table can't grow. */
    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
    public static final class ToadMotionCleanup {
        private ToadMotionCleanup() {}

        @SubscribeEvent
        public static void onLeave(EntityLeaveLevelEvent event) {
            if (event.getLevel().isClientSide()) {
                STATE.remove(event.getEntity().getId());
            }
        }
    }
}
