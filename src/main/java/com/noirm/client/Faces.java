package com.noirm.client;

import com.noirm.creator.FacePaint.Kind;
import com.noirm.creator.FacePaint.Mood;
import com.noirm.creator.FacePaint.Mouth;
import com.noirm.creator.PlayerLook;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.VillageMerchant;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * What a face does right now: it blinks, its eyes follow whoever looks at it, it grits its teeth in a blow, winces when it is hurt and
 * opens its mouth to call a technique ({@link #say}). Worked out from what the client already knows, so nothing is sent for it.
 */
public final class Faces {
    /** Past this many blocks a face stays still (its eyes still show their power). */
    private static final double NEAR = 20;
    /** How long after a blow somebody still looks like a fighter. */
    private static final int HOT = 70;

    private static final Int2LongOpenHashMap SWUNG = new Int2LongOpenHashMap();
    private static final Int2ObjectOpenHashMap<Saying> SAYING = new Int2ObjectOpenHashMap<>();

    private record Saying(Mouth mouth, long from, long until) {}

    static {
        SWUNG.defaultReturnValue(Long.MIN_VALUE / 2);
    }

    private Faces() {}

    /** Somebody's mouth does this for a while: calls a technique, talks. */
    public static void say(int entityId, Mouth mouth, int ticks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            if (SAYING.size() > 256) {
                SAYING.clear();
            }
            long now = mc.level.getGameTime();
            SAYING.put(entityId, new Saying(mouth, now, now + ticks));
        }
    }

    /** The painted skin somebody is drawn with, or null (an account skin, or still being painted). */
    static LiveSkin of(LivingEntity entity) {
        if (entity instanceof Player player) {
            PlayerLook look = PlayerSkins.lookFor(player);
            return look == null ? null : PlayerSkins.skin(look);
        }
        if (entity instanceof SparringNinja ninja) {
            return NinjaSkins.skin(ninja.outfit());
        }
        return entity instanceof VillageMerchant merchant ? NinjaSkins.skin(VillageMerchantRenderer.lookKey(merchant)) : null;
    }

    static Mood mood(LivingEntity entity, EyesNow eyes, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        boolean sage = ClientSage.sage(entity.getId());
        Kind right = eyes.kind(true, sage);
        Kind left = eyes.kind(false, sage);
        boolean me = entity == mc.player;
        boolean posing = me && mc.screen != null; // on a screen: calm, looking out of it
        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        Vec3 eye = entity.getEyePosition(partialTick);
        double far = posing ? 0 : camera.distanceTo(eye);
        if (entity.isDeadOrDying() || entity.isSleeping() || me && com.noirm.client.eyes.AwakeningScene.eyesShut()) {
            return new Mood(0f, 0, 0, 0f, 0f, Mouth.REST, right, left);
        }
        if (far > NEAR) {
            return new Mood(1f, 0, 0, 0f, 0f, Mouth.REST, right, left);
        }
        long now = entity.level().getGameTime();
        int id = entity.getId();
        if (entity.swinging || entity.getAttackAnim(partialTick) > 0f) {
            if (SWUNG.size() > 512) {
                SWUNG.clear();
            }
            SWUNG.put(id, now);
        }
        long since = now - SWUNG.get(id);
        boolean fighting = since < HOT || entity instanceof Mob mob && mob.isAggressive();

        float lids = blink(id, entity.tickCount + partialTick);
        float brow = fighting ? 0.5f : 0f;
        Mouth mouth = Mouth.REST;
        if (since < 5) {
            mouth = Mouth.GRIT;
            brow = 0.9f;
        }
        Saying saying = SAYING.get(id);
        if (saying != null) {
            if (now >= saying.until) {
                SAYING.remove(id);
            } else if (saying.mouth == Mouth.TALK) {
                mouth = (now - saying.from) / 3 % 2 == 0 ? Mouth.TALK : Mouth.REST;
            } else {
                mouth = saying.mouth;
                brow = 0.7f;
            }
        }
        if (entity.hurtTime > 0) {
            mouth = Mouth.HURT;
            lids = Math.min(lids, 0.5f);
            brow = 0.7f;
        } else if (!fighting && entity.getHealth() < entity.getMaxHealth() * 0.25f) { // worn out
            lids = Math.min(lids, 0.75f);
            brow = -0.6f;
        }
        int lookX = 0;
        int lookY = 0;
        Vec3 to = camera.subtract(eye);
        if (!posing && lids > 0f && to.horizontalDistance() > 0.05) {
            float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f;
            float turn = Mth.wrapDegrees(yaw - Mth.rotLerp(partialTick, entity.yHeadRotO, entity.yHeadRot));
            float tip = (float) -(Mth.atan2(to.y, to.horizontalDistance()) * Mth.RAD_TO_DEG) - Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
            if (Math.abs(turn) < 75f && far < 10) {
                lookX = Math.round(Mth.clamp(-turn / 24f, -2f, 2f));
                lookY = Math.round(Mth.clamp(tip / 32f, -1f, 1f));
            } else {
                int glance = hash(id, (entity.tickCount + id * 31) / 55);
                lookX = (glance & 7) == 0 ? 2 : (glance & 7) == 1 ? -2 : 0;
            }
        }
        return new Mood(lids, lookX, lookY, brow, 0f, mouth, right, left);
    }

    /** How open the eyes are: shut for a moment every few seconds, sometimes twice in a row. */
    private static float blink(int id, float time) {
        float t = time + (id * 37 & 127);
        int slot = (int) (t / 90f);
        int roll = hash(id, slot);
        float in = t - slot * 90f - (roll & 63);
        if (in > 6f && (roll >> 8 & 7) == 0) {
            in -= 6f;
        }
        return in < 0f || in >= 4f ? 1f : in < 1f || in >= 2.8f ? 0.45f : 0f;
    }

    private static int hash(int id, int slot) {
        int h = id * 0x9E3779B1 ^ slot * 0x85EBCA6B;
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        return h ^ h >>> 13;
    }

    /** Where somebody's iris sits, for lights and marks: {x from the middle, y, radius, visible top, visible bottom}, in the head's space. */
    static float[] iris(LivingEntity entity) {
        LiveSkin skin = of(entity);
        if (skin == null) {
            return ACCOUNT;
        }
        return skin.iris();
    }

    /** An account's own skin: where Minecraft's own faces have their eyes. */
    static final float[] ACCOUNT = {1.625f, -3.5f, 0.5f, -3.75f, -3.0f};
}
