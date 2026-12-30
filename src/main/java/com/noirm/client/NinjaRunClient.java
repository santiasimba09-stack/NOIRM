package com.noirm.client;

import com.noirm.Noirm;
import com.noirm.movement.Leap;
import com.noirm.movement.MovementFeel;
import com.noirm.movement.NinjaRun;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ComputeFovModifierEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Your side of the ninja run (movement/NinjaRun): in the air you keep your speed, a jump is helped onto the branch, roof or ledge
 * you look at (movement/Leap), the view widens only a little, and whoever runs near you throws up dust, leaves or spray.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class NinjaRunClient {
    /** Speed kept each tick in the air while running (the game itself keeps 0.91). */
    private static final double AIR_KEEP = 0.985, GAME_KEEP = 0.91;
    /** A plain running jump is this much faster than the run. */
    private static final double LONG = 1.12;
    /** The view may widen this much at full speed. */
    private static final float WIDE = 1.16f;
    private static final int SEEN = 48;

    private static Leap.Plan plan;
    private static int left;
    private static boolean jumped;

    private NinjaRunClient() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void runnerJumps(LivingEvent.LivingJumpEvent event) {
        jumped |= event.getEntity() == Minecraft.getInstance().player && NinjaRun.running(event.getEntity());
    }

    @SubscribeEvent
    public static void runnerMoves(TickEvent.PlayerTickEvent event) {
        if (!(event.player instanceof LocalPlayer me) || me != Minecraft.getInstance().player) {
            return;
        }
        if (event.phase == TickEvent.Phase.START) {
            return;
        }
        if (!NinjaRun.running(me)) {
            plan = null;
            jumped = false;
            return;
        }
        Vec3 motion = me.getDeltaMovement();
        double pace = NinjaRun.pace(me);
        if (jumped) {
            jumped = false;
            double gravity = MovementFeel.wantsHeavyGravity(me) ? 0.08 * MovementFeel.GRAVITY_MULTIPLIER : 0.08;
            plan = me.input.forwardImpulse > 0 ? Leap.find(me.level(), me, me.getLookAngle(), pace, gravity) : null;
            if (plan != null) {
                left = plan.ticks();
                me.setDeltaMovement(plan.motion());
                return;
            }
            double fast = motion.horizontalDistance(), most = pace * LONG; // an ordinary jump only goes a little further than the run
            if (fast > most) {
                motion = new Vec3(motion.x * most / fast, motion.y, motion.z * most / fast);
                me.setDeltaMovement(motion);
            }
        }
        if (me.onGround() || me.isInWater() || me.onClimbable()) {
            plan = null;
            return;
        }
        if (plan != null && (left-- <= 0 || me.horizontalCollision || me.input.forwardImpulse <= 0)) {
            plan = null;
        }
        if (plan != null) { // on its way: straight there
            me.setDeltaMovement(plan.motion().x, motion.y, plan.motion().z);
        } else if (me.input.forwardImpulse > 0 && motion.horizontalDistance() / GAME_KEEP * AIR_KEEP <= pace * LONG) {
            me.setDeltaMovement(motion.x / GAME_KEEP * AIR_KEEP, motion.y, motion.z / GAME_KEEP * AIR_KEEP);
        }
    }

    /** The game widens the view with your speed; at a ninja's speed that would be a fisheye. */
    @SubscribeEvent
    public static void runnerView(ComputeFovModifierEvent event) {
        if (NinjaRun.running(event.getPlayer())) {
            event.setNewFovModifier(Math.min(event.getNewFovModifier(), WIDE));
        }
    }

    @SubscribeEvent
    public static void runnersDust(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.level == null || mc.player == null || mc.isPaused()) {
            return;
        }
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity instanceof LivingEntity who && who.isSprinting() && who.distanceToSqr(mc.player) < SEEN * SEEN && NinjaRun.running(who)) {
                double speed = Math.hypot(who.getX() - who.xo, who.getZ() - who.zo);
                if (speed > 0.38) {
                    dust(mc, who, speed);
                }
            }
        }
    }

    private static void dust(Minecraft mc, LivingEntity who, double speed) {
        RandomSource random = who.getRandom();
        BlockPos under = BlockPos.containing(who.getX(), who.getY() - 0.2, who.getZ());
        BlockState ground = mc.level.getBlockState(under);
        Vec3 back = new Vec3(who.xo - who.getX(), 0, who.zo - who.getZ()).normalize();
        double x = who.getX() + back.x * 0.4, z = who.getZ() + back.z * 0.4;
        if (!ground.getFluidState().isEmpty()) {
            for (int i = 0; i < 4; i++) {
                mc.level.addParticle(ParticleTypes.SPLASH, x + (random.nextDouble() - 0.5) * 0.7, who.getY() + 0.1, z + (random.nextDouble() - 0.5) * 0.7,
                        back.x * 0.3, 0.35 + speed * 0.3, back.z * 0.3);
            }
        } else if (!ground.isAir() && who.onGround()) {
            for (int i = 0; i < 2; i++) {
                mc.level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), x + (random.nextDouble() - 0.5) * 0.5, who.getY() + 0.1,
                        z + (random.nextDouble() - 0.5) * 0.5, back.x * speed * 3, 1.2 + random.nextDouble(), back.z * speed * 3);
            }
            if (who.tickCount % 3 == 0) {
                mc.level.addParticle(ParticleTypes.POOF, x, who.getY() + 0.1, z, back.x * 0.05, 0.02, back.z * 0.05);
            }
        }
        if (who == mc.player && who.tickCount % 22 == 0) { // wind in the ears
            mc.level.playLocalSound(who.getX(), who.getY() + 1.5, who.getZ(), SoundEvents.PLAYER_ATTACK_WEAK, SoundSource.PLAYERS, 0.12f,
                    0.45f + random.nextFloat() * 0.15f, false);
        }
    }
}
