package com.noirm.entity;

import com.noirm.clan.Nature;
import com.noirm.vfx.Vfx;
import com.noirm.world.Destruction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Giant Shukaku (docs/entities/shukaku.md, "Giant form"): what a 60-block beast does differently from a partner-sized
 * one. No pathfinding (nothing that size fits a path): it walks straight at where it wants to go, turning slowly, its
 * feet following the ground's height map over hills, trampling trees and plants (terrain rules apply, it all grows
 * back). Every footfall shakes the camera; angry, it stomps whatever is under its paws. It fights with a slow,
 * readable claw slam that cracks the ground, and the Drilling Air Bullet as wind balls that fly to where you stood.
 *
 * <p>Positions on the body (paws, claws, mouth) are fractions of {@link TailedBeast#scale()}, measured on
 * shukaku_giant.bbmodel (its length centred over the entity).
 */
public final class BeastGiant {
    /** At or above this {@code creatures.shukakuSize} the One-Tail is a giant. */
    public static final float FROM_SCALE = 6f;
    /** The giant's health is the One-Tail's ×this; it also sees farther and can't be knocked back. */
    public static final float HEALTH = 6f, FOLLOW_RANGE = 96f; // 3,150 health (the cap is raised past vanilla's 1024)
    /** Walking and charging speed, blocks per tick. */
    static final double WALK = 0.22, CHARGE = 0.42;
    /** Claw slam: a long wind-up you can see coming (it rears and raises a paw), then the hit. */
    public static final int SWIPE_WINDUP = 26, SWIPE_TICKS = 44;
    public static final float SWIPE_DAMAGE = 24f, STOMP_DAMAGE = 6f, BULLET_DAMAGE = 16f, BULLET_RADIUS = 5f;
    /** Air Bullet: the drum takes this long (the clip plays at {@link TailedBeast#animSpeed()}), three balls at the end. */
    static final int DRUM_TICKS = 36;
    static final int[] DRUM_SHOTS = {24, 28, 32};
    /** Wind balls fly this many blocks per tick. */
    static final double BULLET_SPEED = 3.0;
    static final Vfx.Palette SAND = new Vfx.Palette(0xF2E2BC, 0xC9A46A, 0x5A4026, 0xFFF0C8);

    private final TailedBeast beast;
    private Vec3 walkTo, faceTo;
    private double speed;
    private int wanderIn = 200, stepIn, step;
    private int swipe = -1, swipeCooldown = 40, drum = -1, drumCooldown = 80;
    private Vec3 swipeAt;
    private final List<Blast> blasts = new ArrayList<>();

    BeastGiant(TailedBeast beast) {
        this.beast = beast;
    }

    private static final class Blast {
        final Vec3 from, to;
        final int total;
        int t;

        Blast(Vec3 from, Vec3 to) {
            this.from = from;
            this.to = to;
            this.total = Math.max(3, (int) Math.ceil(from.distanceTo(to) / BULLET_SPEED));
        }
    }

    // ---------------------------------------------------------------- body geometry (fractions of the scale)

    private Vec3 forward() {
        float yaw = beast.getYRot() * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
    }

    /** A point on the body: {@code fwd} ahead, {@code side} to its right, {@code up} above the feet (× scale). */
    private Vec3 at(double fwd, double side, double up) {
        float s = beast.scale();
        Vec3 f = forward();
        Vec3 right = new Vec3(-f.z, 0, f.x);
        return beast.position().add(f.scale(fwd * s)).add(right.scale(side * s)).add(0, up * s, 0);
    }

    /** The four paws: fore left/right, hind left/right. */
    private Vec3 paw(int i) {
        return switch (i) {
            case 0 -> at(1.67, -1.31, 0);
            case 1 -> at(1.67, 1.31, 0);
            case 2 -> at(-0.26, -1.04, 0);
            default -> at(-0.26, 1.04, 0);
        };
    }

    public Vec3 mouth() {
        return at(1.47, 0, 1.62);
    }

    public Vec3 clawImpact() {
        return at(2.0, 0, 0);
    }

    double reach() {
        return 1.35 * beast.scale();
    }

    // ---------------------------------------------------------------- orders from the AI

    public void walkTo(Vec3 pos, double blocksPerTick) {
        walkTo = pos;
        faceTo = pos;
        speed = blocksPerTick;
    }

    public void stop() {
        walkTo = null;
    }

    void face(Vec3 pos) {
        faceTo = pos;
    }

    boolean busy() {
        return swipe >= 0 || drum >= 0;
    }

    void cancelAttacks() {
        if (swipe >= 0) {
            beast.clearAction(TailedBeast.ACTION_CLAW);
        }
        if (drum >= 0) {
            beast.clearAction(TailedBeast.ACTION_DRUM);
        }
        swipe = drum = -1;
    }

    // ---------------------------------------------------------------- every server tick

    void tick(ServerLevel level) {
        tickBlasts(level);
        if (beast.isNoAi() || beast.isSubdued() || beast.deathTime > 0) {
            return;
        }
        if (com.noirm.biju.BeastRide.rider(beast) != null) {
            ridden(level);
        } else {
            wander();
        }
        turn();
        move(level);
    }

    private void wander() {
        if (beast.getTarget() != null || beast.action() != TailedBeast.ACTION_NONE) {
            return;
        }
        if (walkTo != null && beast.position().distanceTo(walkTo) < 4) {
            stop();
        }
        if (walkTo == null && --wanderIn <= 0) {
            wanderIn = 300 + beast.getRandom().nextInt(300);
            double angle = beast.getRandom().nextDouble() * Math.PI * 2, dist = 25 + beast.getRandom().nextDouble() * 35;
            walkTo(beast.position().add(Math.cos(angle) * dist, 0, Math.sin(angle) * dist), WALK * 0.7);
        }
    }

    /** A giant turns slowly: at most 2.5 degrees a tick. */
    private void turn() {
        if (faceTo == null) {
            return;
        }
        double dx = faceTo.x - beast.getX(), dz = faceTo.z - beast.getZ();
        if (dx * dx + dz * dz < 1) {
            return;
        }
        float want = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f;
        float yaw = Mth.approachDegrees(beast.getYRot(), want, 2.5f);
        beast.setYRot(yaw);
        beast.yBodyRot = yaw;
    }

    /** Straight ahead (slower while it still has to turn), the feet on the ground's height. */
    private void move(ServerLevel level) {
        double v = 0;
        if (walkTo != null) {
            Vec3 to = walkTo.subtract(beast.position());
            double dist = Math.sqrt(to.x * to.x + to.z * to.z);
            if (dist > 2) {
                float want = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f;
                double align = Math.cos(Mth.degreesDifference(beast.getYRot(), want) * Mth.DEG_TO_RAD);
                v = Math.min(speed, dist) * Math.max(0, align) * Math.max(0, align);
            } else {
                stop();
            }
        }
        double ground = 0;
        for (int i = 0; i < 4; i++) {
            Vec3 p = paw(i);
            ground += level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(p.x), Mth.floor(p.z));
        }
        ground /= 4;
        Vec3 f = forward();
        double dy = (ground - beast.getY()) * 0.25;
        beast.setPos(beast.getX() + f.x * v, beast.getY() + dy, beast.getZ() + f.z * v);
        beast.setDeltaMovement(Vec3.ZERO);
        if (v > 0.02) {
            footsteps(level, v);
        }
    }

    /** Each footfall: a quake, a thud, sand, trampled trees; angry, it crushes what's under the paw. */
    private void footsteps(ServerLevel level, double v) {
        if (--stepIn > 0) {
            return;
        }
        stepIn = (int) (14 * Math.sqrt(beast.scale() / 22f) * (WALK / Math.max(0.05, v)));
        stepIn = Mth.clamp(stepIn, 6, 40);
        step = (step + 1) % 4;
        Vec3 p = paw(step == 0 ? 0 : step == 1 ? 3 : step == 2 ? 1 : 2); // a walk: FL, HR, FR, HL
        float s = beast.scale();
        Vfx.quake(level, p, 0.3f, 3 * s);
        level.playSound(null, p.x, p.y, p.z, SoundEvents.RAVAGER_STEP, SoundSource.HOSTILE, 3f, 0.35f);
        Vfx.burst(level, Vfx.smoke(0xD8C090, 0.8f + s * 0.12f, 30), p.add(0, 0.5, 0), 6, s * 0.08, 0.05);
        for (int i = 0; i < 4; i++) {
            Destruction.trample(level, paw(i), 0.14f * s, 0.45f * s);
        }
        TailedBeast.Mood mood = beast.mood();
        if (beast.getTarget() != null || mood == TailedBeast.Mood.ANGRY || mood == TailedBeast.Mood.MANIC) {
            hurtAround(level, p, 0.15 * s, STOMP_DAMAGE, 1.2);
        }
    }

    // ---------------------------------------------------------------- fighting (called by BeastFightGoal)

    /** Nothing raised, nothing gathered. */
    public boolean idle() {
        return !busy();
    }

    public double stride(boolean runs) {
        return runs ? CHARGE : WALK;
    }

    /** Turns slowly toward {@code dir} while it stands. */
    public void lookToward(Vec3 dir) {
        face(beast.position().add(dir.x * 40, 0, dir.z * 40));
    }

    private Vec3 ridersAim;

    /** Its rider orders the paw down on {@code aim}, or three air bullets at it. */
    public void rideStrike(Vec3 aim, boolean bullets) {
        if (busy() || bullets ? drumCooldown > 0 || busy() : swipeCooldown > 0) {
            return;
        }
        ridersAim = aim;
        stop();
        if (bullets) {
            drum = 0;
            beast.setAction(TailedBeast.ACTION_DRUM);
        } else {
            Vec3 to = aim.subtract(beast.position());
            double d = to.horizontalDistance(), reach = reach();
            swipeAt = d < 0.3 * reach || d > 1.4 * reach ? clawImpact() : new Vec3(aim.x, beast.getY(), aim.z);
            swipe = 0;
            beast.setAction(TailedBeast.ACTION_CLAW);
            beast.playSound(SoundEvents.RAVAGER_ROAR, 6f, 0.4f);
        }
    }

    /** Every tick with a rider: finishes what was ordered. */
    void ridden(ServerLevel level) {
        if (swipeCooldown > 0) {
            swipeCooldown--;
        }
        if (drumCooldown > 0) {
            drumCooldown--;
        }
        if (busy() && act(level, ridersAim, 0)) {
            swipeCooldown = Math.min(swipeCooldown, 24);
            drumCooldown = Math.min(drumCooldown, 90);
        }
    }

    void fight(LivingEntity target) {
        double dx = target.getX() - beast.getX(), dz = target.getZ() - beast.getZ();
        double d = Math.sqrt(dx * dx + dz * dz);
        if (swipeCooldown > 0) {
            swipeCooldown--;
        }
        if (drumCooldown > 0) {
            drumCooldown--;
        }
        ServerLevel level = (ServerLevel) beast.level();
        if (busy()) {
            act(level, target.position().add(0, target.getBbHeight() * 0.5, 0), 6);
            return;
        }
        double reach = reach();
        if (d < reach && swipeCooldown <= 0) {
            // the paw comes down where you stood when it raised it: run out from under it during the wind-up
            swipeAt = d > 0.3 * reach ? new Vec3(target.getX(), beast.getY(), target.getZ()) : clawImpact();
            swipe = 0;
            stop();
            beast.setAction(TailedBeast.ACTION_CLAW);
            beast.playSound(SoundEvents.RAVAGER_ROAR, 6f, 0.4f);
            return;
        }
        if (drumCooldown <= 0 && d > reach * 0.9 && d < 140 && beast.hasLineOfSight(target)) {
            drum = 0;
            stop();
            beast.setAction(TailedBeast.ACTION_DRUM);
            return;
        }
        if (d > reach * 0.75) {
            walkTo(target.position(), d > reach * 2.5 ? CHARGE : WALK);
        } else {
            stop();
            face(target.position());
        }
    }

    /** One tick of the raised paw or the drummed belly, at {@code aim} ({@code loose}: how wide the bullets scatter). True when it ends. */
    private boolean act(ServerLevel level, Vec3 aim, double loose) {
        if (swipe >= 0) {
            stop();
            face(aim);
            swipe++;
            if (swipe == SWIPE_WINDUP) {
                level.broadcastEntityEvent(beast, (byte) 4); // the strike frame on the client
                clawSlam(level, swipeAt);
            }
            if (swipe >= SWIPE_TICKS) {
                swipe = -1;
                swipeCooldown = 50 + beast.getRandom().nextInt(50);
                beast.clearAction(TailedBeast.ACTION_CLAW);
            }
            return swipe < 0;
        }
        if (drum >= 0) {
            stop();
            face(aim);
            drum++;
            if (drum == 9 || drum == 17) {
                beast.playSound(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 6f, 0.3f);
                Vfx.quake(level, beast.position(), 0.25f, beast.scale() * 4);
            }
            for (int shot : DRUM_SHOTS) {
                if (drum == shot) {
                    fireAirBullet(mouth(), aim.add((beast.getRandom().nextDouble() - 0.5) * loose, 0, (beast.getRandom().nextDouble() - 0.5) * loose));
                }
            }
            if (drum >= DRUM_TICKS) {
                drum = -1;
                drumCooldown = 140 + beast.getRandom().nextInt(100);
                beast.clearAction(TailedBeast.ACTION_DRUM);
            }
            return drum < 0;
        }
        return false;
    }

    /** The claw comes down: everything near the impact is hit and thrown, the ground cracks, the camera shakes. */
    public void clawSlam(ServerLevel level, Vec3 at) {
        float s = beast.scale();
        double radius = Math.min(8, 0.3 * s);
        hurtAround(level, at, radius, SWIPE_DAMAGE, 3.0);
        Vfx.shockwave(level, at.add(0, 0.2, 0), SAND, (float) radius * 1.5f);
        Vfx.burst(level, Vfx.smoke(0xD8C090, 2f + s * 0.1f, 40), at.add(0, 1, 0), 24, radius * 0.6, 0.12);
        Vfx.quake(level, at, 1.0f, 4 * s);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 5f, 0.5f);
        com.noirm.world.ground.Craters.dig(level, at, 2.5f, 1f, com.noirm.world.ground.Craters.Kind.SLAM);
    }

    /** A ball of compressed wind from its mouth; it flies at {@link #BULLET_SPEED} and bursts where it was aimed. */
    public void fireAirBullet(Vec3 from, Vec3 to) {
        blasts.add(new Blast(from, to));
        beast.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 5f, 0.4f);
    }

    private void tickBlasts(ServerLevel level) {
        Vfx.Palette wind = Vfx.palette(Nature.WIND);
        for (Iterator<Blast> it = blasts.iterator(); it.hasNext(); ) {
            Blast b = it.next();
            b.t++;
            Vec3 pos = b.from.lerp(b.to, Math.min(1.0, b.t / (double) b.total));
            Vec3 motion = b.to.subtract(b.from).normalize().scale(0.3);
            Vfx.orb(level, pos, motion, wind, 2.5f);
            if (b.t >= b.total) {
                it.remove();
                Vfx.explosion(level, b.to, wind, BULLET_RADIUS * 1.2f);
                Vfx.quake(level, b.to, 0.7f, 40);
                level.playSound(null, b.to.x, b.to.y, b.to.z, SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 4f, 0.7f);
                hurtAround(level, b.to, BULLET_RADIUS, BULLET_DAMAGE, 2.5);
                Destruction.crater(level, b.to, 3f, 1.2f);
            }
        }
    }

    /** Whether any air bullet is still flying (for tests). */
    public boolean blastsInFlight() {
        return !blasts.isEmpty();
    }

    private void hurtAround(ServerLevel level, Vec3 at, double radius, float damage, double knock) {
        AABB box = new AABB(at, at).inflate(radius, radius, radius);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, e -> e != beast && e.isAlive())) {
            Vec3 away = e.position().subtract(at);
            double dist = away.length();
            if (dist > radius) {
                continue;
            }
            if (com.noirm.combat.CombatSystem.techniqueHurt(e, beast.damageSources().mobAttack(beast), damage)) {
                Vec3 push = (dist < 0.01 ? forward() : away.scale(1 / dist)).scale(knock);
                e.push(push.x, 0.5 + knock * 0.15, push.z);
                e.hurtMarked = true;
            }
        }
    }
}
