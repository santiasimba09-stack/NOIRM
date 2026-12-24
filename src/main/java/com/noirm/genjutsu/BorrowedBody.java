package com.noirm.genjutsu;

import com.noirm.Noirm;
import com.noirm.combat.AttackInput;
import com.noirm.combat.CombatSystem;
import com.noirm.data.BodyMaps;
import com.noirm.dojutsu.Sharingan;
import com.noirm.entity.SparringNinja;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.sound.NoirmSounds;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;

/**
 * Stepping into a held mind's body (docs/WAVE_BOTH_EYES.md): you see through its eyes and it walks, leaps and strikes as
 * you would. Your own body stands where you left it, open to anyone who finds it; a blow to it brings you straight back.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class BorrowedBody {
    /** Chakra per second, how far the mind can stray from its own body, and ticks between two strikes. */
    public static final float DRAIN = 1.5f;
    public static final double LEASH = 96;
    static final int STRIKE_REST = 14;
    /** The body dying with you in it. */
    static final float BACKLASH = 0.15f;

    /** A body whose owner may step into it without holding its mind (what the Rinnegan calls: a beast, one of the six). */
    public interface Lent {
        boolean lentTo(ServerPlayer player);

        /** This tick's wishes. True: it has moved itself, in its own way. */
        default boolean drive(GazePackets.Drive input) {
            return false;
        }

        /** True: it strikes in its own way. */
        default boolean strike(boolean heavy) {
            return false;
        }
    }

    private static Lent lent(Mob mob) {
        return mob instanceof Lent own ? own : com.noirm.rinnegan.RinneSix.lent(mob);
    }

    private static final class Borrowed {
        final Mob mob;
        GazePackets.Drive input = new GazePackets.Drive(0, 0, false, 0, 0, (byte) 0);
        long struck;

        Borrowed(Mob mob) {
            this.mob = mob;
        }
    }

    private static final Map<ServerPlayer, Borrowed> INSIDE = BodyMaps.weak();

    private BorrowedBody() {}

    public static boolean isBorrowed(Entity entity) {
        return !INSIDE.isEmpty() && INSIDE.values().stream().anyMatch(b -> b.mob == entity);
    }

    /** The body {@code player} is walking in, or null. */
    public static Mob bodyOf(LivingEntity player) {
        Borrowed borrowed = player instanceof ServerPlayer ? INSIDE.get(player) : null;
        return borrowed == null ? null : borrowed.mob;
    }

    public static void enter(ServerPlayer player, Mob mob) {
        if (INSIDE.containsKey(player) || isBorrowed(mob) || player.isPassenger()) {
            return;
        }
        Borrowed borrowed = new Borrowed(mob);
        borrowed.input = new GazePackets.Drive(0, 0, false, mob.getYRot(), mob.getXRot(), (byte) 0);
        INSIDE.put(player, borrowed);
        mob.setTarget(null);
        mob.getNavigation().stop();
        player.setDeltaMovement(0, Math.min(0, player.getDeltaMovement().y), 0);
        player.serverLevel().playSound(null, mob.getX(), mob.getY(), mob.getZ(), NoirmSounds.EYE_MANGEKYO.get(), SoundSource.PLAYERS, 0.6f, 1.5f);
        NoirmNetwork.sendToPlayer(player, new GazePackets.Body(mob.getId()));
        if (lent(mob) == null) { // (for what the Rinnegan drives the frame says it)
            player.displayClientMessage(Component.translatable("message.noirm.gaze.inside", mob.getDisplayName()), true);
        }
    }

    public static boolean leave(ServerPlayer player, String why) {
        Borrowed borrowed = INSIDE.remove(player);
        if (borrowed == null) {
            return false;
        }
        NoirmNetwork.sendToPlayer(player, new GazePackets.Body(-1));
        player.displayClientMessage(Component.translatable("message.noirm.gaze." + why), true);
        return true;
    }

    /** This tick's input (public for tests). */
    public static void drive(ServerPlayer player, GazePackets.Drive input) {
        Borrowed borrowed = INSIDE.get(player);
        if (borrowed == null) {
            return;
        }
        if (input.act() == 3) {
            leave(player, "back");
            return;
        }
        borrowed.input = new GazePackets.Drive(Mth.clamp(input.forward(), -1, 1), Mth.clamp(input.strafe(), -1, 1), input.jump(),
                Mth.wrapDegrees(input.yaw()), Mth.clamp(input.pitch(), -90, 90), input.act() != 0 ? input.act() : borrowed.input.act());
    }

    // ---------------------------------------------------------------- moving it

    /** Before the body thinks for itself: its own goals are quiet, yours move it. */
    @SubscribeEvent
    public static void bodyTick(LivingEvent.LivingTickEvent event) {
        if (INSIDE.isEmpty() || !(event.getEntity() instanceof Mob mob) || mob.level().isClientSide()) {
            return;
        }
        for (Borrowed borrowed : INSIDE.values()) {
            if (borrowed.mob == mob) {
                for (Goal.Flag flag : EnumSet.allOf(Goal.Flag.class)) {
                    mob.goalSelector.disableControlFlag(flag);
                    mob.targetSelector.disableControlFlag(flag);
                }
                move(mob, borrowed);
                return;
            }
        }
    }

    private static void move(Mob mob, Borrowed borrowed) {
        GazePackets.Drive in = borrowed.input;
        mob.getNavigation().stop();
        Lent lent = lent(mob);
        boolean own = lent != null && lent.drive(in);
        double run = own ? 0 : Math.sqrt(in.forward() * in.forward() + in.strafe() * in.strafe());
        if (run > 0.05) {
            double yaw = Math.toRadians(in.yaw());
            double x = -Math.sin(yaw) * in.forward() + Math.cos(yaw) * in.strafe(), z = Math.cos(yaw) * in.forward() + Math.sin(yaw) * in.strafe();
            mob.getMoveControl().setWantedPosition(mob.getX() + x / run * 3, mob.getY(), mob.getZ() + z / run * 3, 1.25);
        } else if (!own) {
            mob.setYRot(in.yaw());
            mob.setYBodyRot(in.yaw());
        }
        if (!own) {
            mob.setYHeadRot(in.yaw());
            mob.setXRot(in.pitch());
        }
        if (in.jump() && !own) {
            mob.getJumpControl().jump();
        }
        long now = mob.level().getGameTime();
        if (in.act() != 0) {
            borrowed.input = new GazePackets.Drive(in.forward(), in.strafe(), in.jump(), in.yaw(), in.pitch(), (byte) 0);
            if (now >= borrowed.struck + STRIKE_REST || mob instanceof SparringNinja) {
                borrowed.struck = now;
                mob.setYRot(in.yaw());
                mob.setYBodyRot(in.yaw());
                strike(mob, in.act() == 2);
            }
        }
    }

    private static void strike(Mob mob, boolean heavy) {
        Lent lent = lent(mob);
        if (lent != null && lent.strike(heavy)) {
            return;
        }
        if (mob instanceof SparringNinja ninja) {
            CombatSystem.setCombatMode(ninja, true);
            CombatSystem.requestAttack(ninja, heavy ? AttackInput.HEAVY : AttackInput.LIGHT);
            return;
        }
        if (mob instanceof Creeper creeper) {
            creeper.ignite();
            return;
        }
        boolean shoots = mob instanceof RangedAttackMob;
        LivingEntity target = ahead(mob, shoots ? 24 : 2.5 + mob.getBbWidth());
        mob.swing(InteractionHand.MAIN_HAND, true);
        if (target == null) {
            return;
        }
        if (shoots) {
            ((RangedAttackMob) mob).performRangedAttack(target, 1f);
        } else if (mob.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE)) {
            mob.doHurtTarget(target);
        } else { // even a cow can be made to charge
            target.hurt(mob.damageSources().mobAttack(mob), 1f + mob.getBbWidth() * 2f); // blow: the borrowed body bites or kicks
        }
    }

    private static LivingEntity ahead(Mob mob, double reach) {
        Vec3 eye = mob.getEyePosition(), look = mob.getLookAngle();
        return mob.level().getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(reach),
                        e -> e != mob && e.isAlive() && !e.isSpectator() && e.distanceTo(mob) <= reach + e.getBbWidth()
                                && look.dot(e.getBoundingBox().getCenter().subtract(eye).normalize()) > 0.75 && mob.hasLineOfSight(e))
                .stream().max(java.util.Comparator.comparingDouble(e -> look.dot(e.getBoundingBox().getCenter().subtract(eye).normalize()))).orElse(null);
    }

    // ---------------------------------------------------------------- coming back

    @SubscribeEvent
    public static void borrowedTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || INSIDE.isEmpty()) {
            return;
        }
        for (Map.Entry<ServerPlayer, Borrowed> entry : List.copyOf(INSIDE.entrySet())) {
            ServerPlayer player = entry.getKey();
            Mob mob = entry.getValue().mob;
            if (player.isRemoved() || !player.isAlive()) {
                INSIDE.remove(player);
            } else if (!mob.isAlive() || mob.isRemoved()) {
                leave(player, "died_inside");
                ShinobiCapability.get(player).ifPresent(d -> d.tryConsumeChakra(d.getChakra() * BACKLASH));
                CombatSystem.stun(player, 20);
            } else if (!(lent(mob) != null ? lent(mob).lentTo(player) : player.getUUID().equals(MindControl.holder(mob)) && Sharingan.activeStage(player) > 0)
                    || mob.level() != player.level() || mob.distanceTo(player) > LEASH) {
                leave(player, "back");
            } else if (player.tickCount % 20 == 0 && !player.isCreative()
                    && !ShinobiCapability.get(player).map(d -> d.tryConsumeChakra(DRAIN)).orElse(true)) {
                leave(player, "back");
            }
        }
    }

    /** Someone struck the body you left behind. */
    @SubscribeEvent
    public static void ownBodyHurt(LivingHurtEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getAmount() > 0 && INSIDE.containsKey(player)) {
            leave(player, "pulled_back");
        }
    }

    @SubscribeEvent
    public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        INSIDE.remove(event.getEntity());
    }
}
