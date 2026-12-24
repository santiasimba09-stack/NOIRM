package com.noirm.client;

import com.noirm.data.BodyMaps;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

/**
 * How someone's hair moves: a weight on a spring, behind the head. Running makes it stream back, a jump lifts it, landing and stopping throw
 * it forward, a hit makes it whip. The tips follow a second, slower spring, so a long lock bends instead of turning like a stick.
 *
 * <p>Only a look on this screen: one small set of numbers per person drawn close by, forgotten with them.
 */
final class HairMotion {
    private static final Map<LivingEntity, HairMotion> ALL = BodyMaps.weak();

    /** Back and to the side, in radians for a lock that moves freely: at the root's end of the lock, and at its tip. */
    float back;
    float side;
    float tipBack;
    float tipSide;
    private float backSpeed;
    private float sideSpeed;
    private float tipBackSpeed;
    private float tipSideSpeed;
    private Vec3 lastVelocity = Vec3.ZERO;
    private int lastTick = -1;
    private int lastHurt;
    private double lastTime = -1;

    static HairMotion of(LivingEntity entity) {
        return ALL.computeIfAbsent(entity, e -> new HairMotion());
    }

    /** Moves on to this frame. */
    void update(LivingEntity entity, float partialTick, float headPitch, float headTurn) {
        double now = entity.tickCount + partialTick;
        float dt = lastTime < 0 ? 1f : (float) Mth.clamp(now - lastTime, 0, 4);
        lastTime = now;
        // speed as it is seen (position to position: a remote player's own velocity isn't sent)
        Vec3 v = new Vec3(entity.getX() - entity.xOld, entity.getY() - entity.yOld, entity.getZ() - entity.zOld);
        float yaw = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot) * Mth.DEG_TO_RAD + headTurn;
        float sin = Mth.sin(yaw);
        float cos = Mth.cos(yaw);
        float forward = (float) (-v.x * sin + v.z * cos);
        float left = (float) (v.x * cos + v.z * sin);
        if (entity.tickCount != lastTick) {
            lastTick = entity.tickCount;
            Vec3 jolt = v.subtract(lastVelocity);
            lastVelocity = v;
            // a sudden change of speed: the hair keeps going where it was going
            backSpeed += (float) Mth.clamp((-jolt.x * sin + jolt.z * cos) * 0.9 - jolt.y * 0.7, -0.5, 0.5);
            sideSpeed += (float) Mth.clamp((jolt.x * cos + jolt.z * sin) * 0.9, -0.5, 0.5);
            if (entity.hurtTime > lastHurt) {
                backSpeed += 0.30f;
                sideSpeed += entity.getRandom().nextBoolean() ? 0.28f : -0.28f;
            }
            lastHurt = entity.hurtTime;
        }
        float run = Mth.clamp(forward * 3.2f, -0.25f, 1.05f);
        float fall = (float) Mth.clamp(-v.y * 1.1, -0.15, 1.1);
        float breath = Mth.sin((float) now * 0.06f) * 0.03f;
        float gust = Mth.clamp((float) v.horizontalDistance() * 4f, 0f, 1f) * Mth.sin((float) now * 0.9f) * 0.05f;
        // hair hangs straight down whatever way the head looks
        float toBack = run + fall + breath + gust - headPitch * 0.9f;
        float toSide = Mth.clamp(-left * 3.0f, -0.8f, 0.8f) + Mth.sin((float) now * 0.043f) * 0.02f;
        for (float left0 = dt; left0 > 0f; left0 -= 0.25f) {
            float h = Math.min(0.25f, left0);
            backSpeed += ((toBack - back) * 0.16f - backSpeed * 0.24f) * h;
            sideSpeed += ((toSide - side) * 0.16f - sideSpeed * 0.24f) * h;
            back += backSpeed * h;
            side += sideSpeed * h;
            tipBackSpeed += ((back - tipBack) * 0.13f - tipBackSpeed * 0.20f) * h;
            tipSideSpeed += ((side - tipSide) * 0.13f - tipSideSpeed * 0.20f) * h;
            tipBack += tipBackSpeed * h;
            tipSide += tipSideSpeed * h;
        }
        back = Mth.clamp(back, -1.0f, 1.7f);
        tipBack = Mth.clamp(tipBack, -1.1f, 2.0f);
        side = Mth.clamp(side, -1.1f, 1.1f);
        tipSide = Mth.clamp(tipSide, -1.2f, 1.2f);
    }
}
