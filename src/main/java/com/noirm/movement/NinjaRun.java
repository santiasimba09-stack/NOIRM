package com.noirm.movement;

import com.noirm.Noirm;
import com.noirm.config.NoirmConfig;
import com.noirm.player.Movement;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;

/**
 * Running like a ninja, for crossing lands (docs/WAVE_SENRIGAN_1.md): keep sprinting for {@link #WIND_UP} ticks outside a fight and
 * the run builds up to {@link #top} blocks a tick. Top speed costs stamina; when that runs low you fall back to a cruise that costs
 * nothing, until you have caught your breath. Any hit, given or taken, ends it. The state is the speed modifier itself, which the
 * game already tells every client, so both sides read {@link #running}.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class NinjaRun {
    /** Two seconds of sprinting. */
    public static final int WIND_UP = 40;
    /** Ticks from the first step of the run to full speed, and how long after a blow you can't run. */
    private static final int BUILD = 50, AFTER_FIGHT = 100;
    /** Blocks a tick: speed stat 10, 50 and 100 (10, 18 and 20 blocks a second; a plain sprint is 5.6). */
    private static final float SLOW = 0.5f, FAST = 0.9f, FASTEST = 1.0f;
    /** The cruise, as a share of top speed; what top speed costs and the cruise gives back (stamina a tick). */
    public static final float CRUISE = 0.82f, COST = 0.09f, BREATH = 0.1f;
    /** Shares of stamina: below the first you cruise, above the second you go full out again. */
    private static final float TIRED = 0.12f, RESTED = 0.6f;
    /** Falls this much higher don't hurt a running ninja. */
    private static final float SOFT = 9f;
    /** What the game makes of a movement speed: blocks a tick on ordinary ground. */
    private static final double GROUND = 2.1585;

    private static final UUID SPEED_ID = UUID.fromString("7f1f0b0c-9e9b-4a27-8b0e-2d6c1f3a5e61");
    private static final UUID STEP_ID = UUID.fromString("0c5b2f86-46a5-4a55-b7a1-6c0fb0f9d3e2");

    private static final class State {
        int sprinting, running, still;
        boolean tired;
        long fought = -AFTER_FIGHT;
        /** Where they last had ground under them: those who follow jump there. */
        Vec3 stood;
    }

    private static final Map<Player, State> STATES = com.noirm.data.BodyMaps.weak();

    private NinjaRun() {}

    /** Is this one running like a ninja (either side)? */
    public static boolean running(LivingEntity who) {
        AttributeInstance speed = who.getAttribute(Attributes.MOVEMENT_SPEED);
        return speed != null && speed.getModifier(SPEED_ID) != null;
    }

    /** How fast this player runs right now on ordinary ground, in blocks a tick. */
    public static double pace(Player player) {
        return player.getAttributeValue(Attributes.MOVEMENT_SPEED) * GROUND;
    }

    /** Top speed in blocks a tick for a speed stat. */
    public static float top(float stat) {
        float speed = stat <= 50 ? Mth.lerp(Mth.clamp((stat - 10) / 40f, -0.2f, 1f), SLOW, FAST) : Mth.lerp(Math.min(1f, (stat - 50) / 50f), FAST, FASTEST);
        return speed * NoirmConfig.f(NoirmConfig.NINJA_RUN_SPEED);
    }

    // ---------------------------------------------------------------- you

    @SubscribeEvent
    public static void runs(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player) {
            tick(player);
        }
    }

    public static void tick(Player player) {
        State state = STATES.computeIfAbsent(player, p -> new State());
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        long now = player.level().getGameTime();
        boolean able = data != null && NoirmConfig.NINJA_RUN.get() && player.isSprinting() && !player.isSwimming() && !player.isPassenger() && !player.isFallFlying()
                && !player.getAbilities().flying && !player.isInLava() && !player.isSpectator() && !player.isUsingItem()
                && player.isAlive() && !data.body().strained(com.noirm.workout.Exercise.Part.LEGS, now) && now - state.fought >= AFTER_FIGHT && (!player.isInWater() || com.noirm.chakra.WaterWalking.isOnSurface(player));
        if (!able) {
            // one tick without sprint (a bump into a leaf, a landing) doesn't break the run
            if (state.running == 0 || ++state.still > 6 || now - state.fought < AFTER_FIGHT) {
                stop(player);
            }
            return;
        }
        state.still = 0;
        if (player.onGround()) {
            state.stood = player.position();
        }
        if (state.running == 0) {
            if (++state.sprinting < WIND_UP || !player.onGround()) {
                return;
            }
        }
        state.running++;
        float share = data.getStamina() / Math.max(1f, data.getMaxStamina());
        state.tired = state.tired ? share < RESTED : share < TIRED;
        boolean free = player.getAbilities().instabuild;
        if (!free) {
            data.breathe(state.tired ? BREATH : -COST);
        }
        if (state.running % 5 == 1) {
            float speed = top(data.getSpeed()) * (state.tired ? CRUISE : 1f) * ahead(player);
            float build = Mth.clamp(state.running / (float) BUILD, 0.1f, 1f);
            pace(player, Mth.lerp(build * (2 - build), 0.3f, speed));
        }
    }

    /** The land ahead isn't there yet? Then a little slower, softly, rather than into nothing. */
    private static float ahead(Player player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return 1f;
        }
        Vec3 way = player.getDeltaMovement().multiply(1, 0, 1);
        way = way.lengthSqr() < 1e-3 ? player.getLookAngle().multiply(1, 0, 1) : way;
        way = way.normalize();
        for (int chunks = 2; chunks <= 4; chunks++) {
            BlockPos there = BlockPos.containing(player.position().add(way.scale(chunks * 16)));
            if (level.getChunkSource().getChunkNow(there.getX() >> 4, there.getZ() >> 4) == null) {
                return chunks == 2 ? 0.5f : chunks == 3 ? 0.7f : 0.85f;
            }
        }
        return 1f;
    }

    /** Sets a body's pace on the ground to {@code blocks} a tick (never slower than it already is). */
    private static void pace(LivingEntity who, float blocks) {
        AttributeInstance speed = who.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        AttributeModifier old = speed.getModifier(SPEED_ID);
        double without = old == null ? speed.getValue() : speed.getValue() / (1 + old.getAmount());
        // a mob's legs push with its speed twice over (Mob.setSpeed), a player's once
        double wanted = who instanceof Mob ? Math.sqrt(blocks / GROUND) : blocks / GROUND;
        double more = Math.max(0.001, wanted / Math.max(0.01, without) - 1);
        if (old != null && Math.abs(old.getAmount() - more) < 0.02) {
            return;
        }
        speed.removeModifier(SPEED_ID);
        speed.addTransientModifier(new AttributeModifier(SPEED_ID, "noirm.ninja_run", more, AttributeModifier.Operation.MULTIPLY_TOTAL));
        AttributeInstance step = who.getAttribute(ForgeMod.STEP_HEIGHT_ADDITION.get());
        if (step != null && step.getModifier(STEP_ID) == null) {
            step.addTransientModifier(new AttributeModifier(STEP_ID, "noirm.ninja_run", 0.6, AttributeModifier.Operation.ADDITION));
        }
    }

    private static void rest(LivingEntity who) {
        AttributeInstance speed = who.getAttribute(Attributes.MOVEMENT_SPEED), step = who.getAttribute(ForgeMod.STEP_HEIGHT_ADDITION.get());
        if (speed != null && speed.getModifier(SPEED_ID) != null) {
            speed.removeModifier(SPEED_ID);
        }
        if (step != null && step.getModifier(STEP_ID) != null) {
            step.removeModifier(STEP_ID);
        }
    }

    public static void stop(Player player) {
        State state = STATES.get(player);
        if (state != null) {
            state.sprinting = state.running = state.still = 0;
        }
        rest(player);
    }

    // ---------------------------------------------------------------- what ends it

    private static void fought(Player player) {
        STATES.computeIfAbsent(player, p -> new State()).fought = player.level().getGameTime();
        stop(player);
    }

    @SubscribeEvent
    public static void runnerHurt(LivingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getAmount() > 0) {
            fought(player);
        }
        if (event.getSource().getEntity() instanceof ServerPlayer player && player != event.getEntity()) {
            fought(player);
        }
    }

    @SubscribeEvent
    public static void runnerStrikes(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            fought(player);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void runnerLands(LivingFallEvent event) {
        if (running(event.getEntity())) {
            event.setDistance(Math.max(0, event.getDistance() - SOFT));
        }
    }

    // ---------------------------------------------------------------- those who run with you

    /**
     * A crew mate or a summon keeps its place behind a running ninja: a wedge, two abreast. Too far behind, or on another level, it
     * leaps there. Returns false if {@code leader} isn't running (or it is hopelessly behind): follow as always.
     */
    public static boolean escort(Mob mob, Player leader, int place) {
        if (!running(leader) || mob.level() != leader.level()) {
            if (running(mob)) {
                rest(mob);
                mob.setSprinting(false);
            }
            return false;
        }
        double distance = mob.distanceTo(leader);
        if (distance > 26) { // (then they flicker to your side)
            return false;
        }
        Vec3 way = leader.getDeltaMovement().multiply(1, 0, 1);
        way = way.lengthSqr() < 0.01 ? Vec3.directionFromRotation(0, leader.getYRot()) : way.normalize();
        int rank = place / 2 + 1, side = place % 2 == 0 ? 1 : -1;
        Vec3 slot = leader.position().subtract(way.scale(1.6 + rank * 1.7)).add(-way.z * side * (1.1 + rank * 1.1), 0, way.x * side * (1.1 + rank * 1.1));
        double behind = Math.hypot(slot.x - mob.getX(), slot.z - mob.getZ());
        float pace = top(leader instanceof ServerPlayer ? Movement.speedOf(leader) : 10) * (behind > 9 ? 1.35f : behind > 3 ? 1.15f : behind > 1.2 ? 1f : 0.85f);
        if (mob.tickCount % 4 == 0) {
            pace(mob, pace);
        }
        mob.setSprinting(true);
        mob.getNavigation().stop();
        Vec3 aim = slot.add(way.scale(3)); // run through the place, not up to it
        mob.getMoveControl().setWantedPosition(aim.x, slot.y, aim.z, 1.0);
        mob.getLookControl().setLookAt(aim.x, mob.getEyeY(), aim.z);
        mob.fallDistance = 0;
        State state = STATES.get(leader);
        Vec3 stood = state == null || state.stood == null ? leader.position() : state.stood;
        if (!mob.onGround() && stood.y - mob.getY() > 6 && mob.getDeltaMovement().y < 0) { // it missed: a flicker, and it is with you again
            mob.teleportTo(stood.x, stood.y, stood.z);
            mob.setDeltaMovement(way.scale(0.4));
            if (mob.level() instanceof ServerLevel level) {
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, stood.x, stood.y + 1, stood.z, 8, 0.3, 0.5, 0.3, 0.02);
            }
            return true;
        }
        if (!mob.onGround() || mob.tickCount % 3 != 0) {
            return true;
        }
        double up = stood.y - mob.getY();
        boolean gap = drops(mob, way);
        if (gap || mob.horizontalCollision || up > 1.6 && behind < 12) {
            // over a gap to where you have ground under you, over an obstacle to their own place
            Vec3 to = gap || up > 1.6 ? stood : slot.add(way.scale(5));
            Leap.Plan plan = Leap.to(mob.position(), to, 0.08, 1.7);
            if (plan != null) {
                double keep = (1 - Math.pow(0.91, plan.ticks())) / (0.09 * plan.ticks()); // sideways speed wears off in the air
                mob.setDeltaMovement(plan.motion().x / keep, plan.motion().y, plan.motion().z / keep);
                mob.hasImpulse = true;
            }
        }
        return true;
    }

    /** Nothing to stand on just ahead? */
    private static boolean drops(Mob mob, Vec3 way) {
        for (double ahead : new double[] {1.2, 2.2}) {
            BlockPos at = BlockPos.containing(mob.position().add(way.scale(ahead)));
            for (int i = 0; i < 5; i++) {
                if (!mob.level().getBlockState(at.below(i)).getCollisionShape(mob.level(), at.below(i)).isEmpty() || !mob.level().getFluidState(at.below(i)).isEmpty()) {
                    return false;
                }
            }
        }
        return true;
    }
}
