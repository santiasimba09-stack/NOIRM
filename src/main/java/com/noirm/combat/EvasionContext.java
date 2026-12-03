package com.noirm.combat;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * What the server sees when a fighter asks to evade ({@link Evasions#context}); {@link Evasion.When} matches against it.
 *
 * @param direction     {@code forward}, {@code back}, {@code side} or {@code none}
 * @param forward       steering, -1..1 (relative to where the fighter faces)
 * @param strafe        steering, -1..1, positive = left
 * @param backHeld      S held for a moment, not just tapped
 * @param lockTarget    who they're locked on to (NPCs: their target), or null
 * @param airborne      off the ground for a few ticks
 * @param wallNormal    the way out from a wall right where they dodge (or beside them in the air), or null
 * @param incoming      the enemy whose hit is landing right now, or null
 * @param incomingTicks ticks until that hit is over (0 without one)
 * @param crouching     the ninja modifier (sneak held)
 * @param guarding      guard held
 */
public record EvasionContext(String direction, float forward, float strafe, boolean backHeld, LivingEntity lockTarget, boolean airborne,
                             Vec3 wallNormal, LivingEntity incoming, int incomingTicks, boolean crouching, boolean guarding) {

    public EvasionContext withFlags(boolean backHeld, boolean crouching, boolean guarding) {
        return new EvasionContext(direction, forward, strafe, backHeld, lockTarget, airborne, wallNormal, incoming, incomingTicks, crouching, guarding);
    }

    public EvasionContext withIncoming(LivingEntity enemy, int ticks) {
        return new EvasionContext(direction, forward, strafe, backHeld, lockTarget, airborne, wallNormal, enemy, ticks, crouching, guarding);
    }

    /** The steering direction's name. */
    public static String direction(float forward, float strafe) {
        if (Math.abs(forward) < 0.1f && Math.abs(strafe) < 0.1f) {
            return "none";
        }
        if (Math.abs(strafe) > Math.abs(forward)) {
            return "side";
        }
        return forward > 0 ? "forward" : "back";
    }
}
