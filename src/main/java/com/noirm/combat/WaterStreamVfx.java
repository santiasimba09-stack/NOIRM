package com.noirm.combat;

import com.noirm.vfx.Vfx;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * What Water Stream looks like from outside, apart from the poses: the ghost hands of a flood, the water a turned
 * blow throws off, and the ripple at his feet while the Stone is laid. Server side, all particles; the rules live in
 * {@link WaterStreamStyle}.
 */
final class WaterStreamVfx {
    private WaterStreamVfx() {
    }

    private static final Vfx.Palette PALETTE = WaterStreamStyle.PALETTE;

    /** While the Stone is laid, a faint ripple at his feet this often (ticks), this wide (blocks): the tell. */
    static final int STONE_RIPPLE_TICKS = 5;
    static final float STONE_RIPPLE_RADIUS = 0.9f;

    /**
     * The tell of the tap lock: a blow inside the window met a guard fluttered up and down, so it only guards. A dull
     * knock and a puff of grey spray off the hands instead of the Redirect's silver, so the player sees why.
     */
    static void lockedGuard(LivingEntity defender, Entity attacker) {
        if (!(defender.level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 at = defender.position().add(0, defender.getBbHeight() * 0.62, 0)
                .add(Vec3.directionFromRotation(0, defender.getYHeadRot()).scale(0.45));
        level.sendParticles(ParticleTypes.SMOKE, at.x, at.y, at.z, 6, 0.12, 0.1, 0.12, 0.01);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.6f, 0.55f);
    }

    /** The tell while the Stone is laid ({@code left} ticks to go): a faint ripple parting round his feet. */
    static void stoneRipple(LivingEntity entity, long left) {
        if (left % STONE_RIPPLE_TICKS == 0 && entity.level() instanceof ServerLevel level) {
            Vfx.burst(level, Vfx.ring(PALETTE.edge(), STONE_RIPPLE_RADIUS, STONE_RIPPLE_TICKS + 2),
                    entity.position().add(0, 0.05, 0), 1, 0, 0);
        }
    }

    /**
     * The many hands of a flood: every palm leaves a fading ghost of the forearm where it struck, beside the real one
     * (left and right in turn, high and low round the line), so a flood reads as a wall of open hands rather than one
     * arm pumping. Rock Smash and the Rock Smashing Fist throw a wider, denser ring (3 and 4 ghosts, {@value
     * #GHOST_RING_WIDE} blocks out) on every palm, so the barrage reads as many hands at once from every angle.
     */
    static void palmGhosts(LivingEntity attacker, ResourceLocation moveId, int beat) {
        if (!(attacker.level() instanceof ServerLevel level) || !WaterStreamStyle.isWaterStream(attacker)) {
            return;
        }
        boolean ultimate = WaterStreamStyle.ULTIMATE.equals(moveId);
        Vec3 facing = Vec3.directionFromRotation(0, attacker.getYHeadRot());
        Vec3 side = new Vec3(-facing.z, 0, facing.x);
        double hand = (beat % 2 == 0 ? 1 : -1) * 0.22; // right, then left
        Vec3 chest = attacker.position().add(0, attacker.getBbHeight() * 0.72, 0);
        boolean barrage = ultimate || WaterStreamStyle.ROCK_SMASH.equals(moveId);
        int ghosts = ultimate ? 4 : barrage ? 3 : 2;
        double ring = barrage ? GHOST_RING_WIDE : GHOST_RING;
        for (int g = 0; g <= ghosts; g++) {
            // the real palm's line first, then the ghosts fanned evenly round it (a ring of open hands, turned a little
            // further each beat so the flood's palms never stack in one place)
            double angle = Math.toRadians(360.0 * (g - 1) / ghosts + 37.0 * beat);
            double lift = g == 0 ? 0 : Math.sin(angle) * ring;
            double spread = g == 0 ? 0 : Math.cos(angle) * ring;
            Vec3 palm = chest.add(facing.scale(1.05 - 0.08 * g)).add(side.scale(hand + spread)).add(0, lift, 0);
            Vec3 elbow = palm.subtract(facing.scale(0.5)).add(side.scale(hand * 0.4)).add(0, -0.08, 0);
            ghostHand(level, elbow, palm, side, g, g == 0 ? PALETTE.core() : PALETTE.mid());
        }
    }

    /** Particles in one ghost hand: {@value #GHOST_ARM} along the forearm, a palm, {@value #GHOST_FINGERS} fingers. */
    static final int GHOST_ARM = 3;
    /** How far (blocks) the ghost hands sit round the real palm. */
    static final double GHOST_RING = 0.48;
    /** …and round a barrage's palms (Rock Smash, the Rock Smashing Fist). */
    static final double GHOST_RING_WIDE = 0.66;
    static final int GHOST_FINGERS = 4;
    /**
     * Blocks between the ghost fingers, and each finger's glow size. A glow's size is its half width, so a finger is
     * 0.12 across: the gap leaves a dark line between two fingers and four read as a hand, not a bar.
     */
    static final double GHOST_FINGER_GAP = 0.13;
    static final float GHOST_FINGER_SIZE = 0.06f;

    /**
     * One ghost hand, drawn so it reads as an arm and an open palm rather than a dot: a streak of glows from the
     * elbow to the wrist that thickens toward the hand, a flat palm, and four fingers fanned upward (a palm strike
     * is thrown fingers up). Ghosts after the first ({@code g} &gt; 0) are smaller and fade sooner.
     */
    static void ghostHand(ServerLevel level, Vec3 elbow, Vec3 palm, Vec3 side, int g, int core) {
        float fade = g == 0 ? 1f : 0.75f;
        int life = 4 + g;
        Vec3 wrist = elbow.add(palm.subtract(elbow).scale(0.85));
        for (int i = 0; i < GHOST_ARM; i++) {
            double t = i / (double) (GHOST_ARM - 1);
            float size = (0.09f + 0.07f * (float) t) * fade;
            Vfx.burst(level, Vfx.glow(PALETTE.mid(), PALETTE.edge(), size, 0.02f, life - 1), elbow.add(wrist.subtract(elbow).scale(t)), 1, 0, 0);
        }
        Vfx.burst(level, Vfx.glow(core, PALETTE.edge(), 0.15f * fade, 0.05f, life), palm, 1, 0, 0);
        for (int f = 0; f < GHOST_FINGERS; f++) {
            double across = (f - (GHOST_FINGERS - 1) / 2.0) * GHOST_FINGER_GAP; // spread wider than a glow, so they read
            double up = 0.28 - Math.abs(across) * 0.4; // 0.28 for the middle fingers, about 0.2 for the outer two
            Vec3 tip = palm.add(side.scale(across)).add(0, up, 0);
            Vfx.burst(level, Vfx.glow(core, PALETTE.edge(), GHOST_FINGER_SIZE * fade, 0.02f, life), tip, 1, 0, 0);
        }
    }

    /** Water thrown off a palm along {@code dir}: a fan of splash droplets and a faint silver cone. */
    static void spray(ServerLevel level, Vec3 at, Vec3 dir, int count) {
        Vec3 d = dir.normalize();
        for (int i = 0; i < count; i++) {
            double t = 0.15 + 0.12 * i;
            Vec3 p = at.add(d.scale(t));
            level.sendParticles(ParticleTypes.SPLASH, p.x, p.y, p.z, 2, 0.08, 0.08, 0.08, 0.05);
        }
        Vfx.cone(level, at, d, 1.2, PALETTE, 0.5f);
    }
}
