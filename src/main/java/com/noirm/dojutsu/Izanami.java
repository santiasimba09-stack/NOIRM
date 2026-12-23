package com.noirm.dojutsu;

import com.noirm.Noirm;
import com.noirm.ally.Crew;
import com.noirm.combat.CombatSystem;
import com.noirm.data.BodyMaps;
import com.noirm.entity.MasterNinja;
import com.noirm.entity.SparringNinja;
import com.noirm.heart.Asks;
import com.noirm.jutsu.JutsuContext;
import com.noirm.jutsu.JutsuEffects;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.vfx.Vfx;
import com.noirm.world.wild.WildNinjas;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Izanami (ch. 586-587): two moments that are the same are sewn together, and the one caught walks from the one to the other
 * for ever, until they accept what they are. It needs no meeting of eyes. A ninja goes round and round the same few steps and
 * the same blow; when they come out they are done fighting you: most leave you alone for good, some want to come with you, a
 * wanted one gives themselves up. A player lives the last three seconds again and again until they stop and bow their head.
 * It costs the eye that casts it, for good.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Izanami {
    public static final ResourceLocation JUTSU = Noirm.id("sharingan/izanami");
    public static final double REACH = 14;
    /** One time round, how many times, and how long they stand there afterwards. */
    public static final int LAP = 50, LAPS = 4, ACCEPTS = 45;
    public static final float RADIUS = 1.5f;
    /** Of those who come out, this many offer to join (a wanted one more often). */
    public static final float JOINS = 0.35f, WANTED_JOINS = 0.5f;
    /** A player's loop: how long it is, how often it can come round, and how long to bow the head. */
    public static final int PLAYER_LAP = 60, PLAYER_LAPS = 8, BOW = 30;
    static final String PEACE = "NoirmIzanamiPeace";

    private static final class Loop {
        LivingEntity caster;
        Vec3 centre;
        long since;
        float from;
        int bowed;
        Vec3 start;
        float yaw, pitch;
    }

    private static final Map<LivingEntity, Loop> LOOPS = BodyMaps.weak();

    private Izanami() {}

    public static void cast(JutsuContext ctx) {
        LivingEntity caster = ctx.caster(), target = MangekyoAbilities.lookTarget(caster, REACH, 9);
        Component no = target == null ? Component.translatable("message.noirm.genjutsu.no_target")
                : !canCatch(target) ? Component.translatable("izanami.noirm.no_will", target.getDisplayName()) : null;
        EyeSide eye = caster instanceof Player player ? ShinobiCapability.get(player).map(d -> Izanagi.pays(d.eyes())).orElse(null) : null;
        if (no != null || caster instanceof Player && eye == null) {
            if (caster instanceof Player player) {
                player.displayClientMessage(no != null ? no.copy().withStyle(ChatFormatting.GRAY) : Component.translatable("izanami.noirm.no_eye"), true);
                ShinobiCapability.get(player).ifPresent(d -> d.jutsu().setCooldown(ctx.id(), 20)); // nothing was spent
            }
            return;
        }
        begin(caster, target);
        Izanagi.close(caster, eye);
    }

    /** It works on someone who can choose: a ninja or a player, not a beast, a clone or a teacher. */
    public static boolean canCatch(LivingEntity target) {
        return target instanceof Player || target instanceof SparringNinja ninja && !ninja.isSimCopy() && !(ninja instanceof MasterNinja)
                && !(ninja instanceof com.noirm.entity.ShadowClone);
    }

    public static void begin(LivingEntity caster, LivingEntity target) {
        Loop loop = new Loop();
        loop.caster = caster;
        loop.since = target.level().getGameTime();
        loop.start = target.position();
        loop.yaw = target.getYRot();
        loop.pitch = target.getXRot();
        // the circle starts under their feet
        float back = (target.getYRot() + 90) * Mth.DEG_TO_RAD;
        loop.from = back + Mth.PI;
        loop.centre = target instanceof Player ? target.position() : target.position().add(Math.cos(back) * RADIUS, 0, Math.sin(back) * RADIUS);
        LOOPS.put(target, loop);
        if (target instanceof SparringNinja ninja) {
            ninja.stopFighting();
            ninja.getNavigation().stop();
        }
        if (target.level() instanceof ServerLevel level) {
            int ticks = target instanceof Player ? PLAYER_LAP * PLAYER_LAPS : LAP * LAPS;
            NoirmNetwork.sendNear(level, loop.centre, 64, new ForbiddenPackets.Loop(target.getId(), loop.centre, RADIUS, loop.from, target instanceof Player ? PLAYER_LAP : LAP, ticks));
            level.playSound(null, target.blockPosition(), SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 1.2f, 0.6f);
            Vfx.burst(level, Vfx.ring(0x200008, 2.2f, 26), loop.centre.add(0, 0.06, 0), 1, 0, 0);
        }
        if (caster instanceof Player player) {
            player.displayClientMessage(Component.translatable("izanami.noirm.caught", target.getDisplayName()).withStyle(ChatFormatting.RED), true);
        }
    }

    public static boolean isCaught(LivingEntity entity) {
        return LOOPS.containsKey(entity);
    }

    @SubscribeEvent
    public static void loopTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || LOOPS.isEmpty()) {
            return;
        }
        Loop loop = LOOPS.get(entity);
        if (loop == null) {
            return;
        }
        int t = (int) (entity.level().getGameTime() - loop.since);
        if (entity instanceof SparringNinja ninja) {
            ninja(ninja, loop, t);
        } else if (entity instanceof ServerPlayer player) {
            player(player, loop, t);
        } else {
            LOOPS.remove(entity);
        }
    }

    // ---------------------------------------------------------------- a ninja walks the circle

    private static void ninja(SparringNinja ninja, Loop loop, int t) {
        CombatSystem.stun(ninja, 3);
        ninja.setTarget(null);
        if (t < LAP * LAPS) {
            float a = loop.from + Mth.TWO_PI * (t + 1) / LAP;
            Vec3 to = loop.centre.add(Mth.cos(a) * RADIUS, 0, Mth.sin(a) * RADIUS), step = to.subtract(ninja.position());
            step = new Vec3(step.x, 0, step.z);
            if (step.length() > 0.5) {
                step = step.normalize().scale(0.5);
            }
            ninja.move(MoverType.SELF, step.add(0, -0.08, 0));
            float yaw = (float) Math.toDegrees(Math.atan2(step.z, step.x)) - 90f;
            ninja.setYRot(yaw);
            ninja.yBodyRot = yaw;
            ninja.setYHeadRot(yaw);
            if (t % LAP == LAP / 2) { // the same blow, at the same place, every time
                ninja.swing(InteractionHand.MAIN_HAND, true);
                ninja.level().playSound(null, ninja.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 0.7f, 0.8f - 0.1f * (t / LAP));
            }
            if (t % LAP == 0 && t > 0) {
                ninja.level().playSound(null, ninja.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.HOSTILE, 0.8f, 0.5f + 0.06f * (t / LAP));
            }
            return;
        }
        if (t == LAP * LAPS) {
            ninja.setPose(Pose.CROUCHING); // on one knee
            ninja.setXRot(50);
        }
        if (t >= LAP * LAPS + ACCEPTS) {
            LOOPS.remove(ninja);
            ninja.setPose(Pose.STANDING);
            accepts(ninja, loop.caster, ninja.getRandom().nextFloat());
        }
    }

    /** They come out of it changed. {@code roll}: how the dice fell (tests pass their own). */
    public static void accepts(SparringNinja ninja, LivingEntity caster, float roll) {
        if (!(caster instanceof Player player)) {
            CombatSystem.clearStun(ninja);
            return;
        }
        if (com.noirm.regent.Regent.isHe(ninja)) { // he gives up the fight, and may come with whoever showed him
            com.noirm.regent.Regent.yields(player instanceof ServerPlayer p ? p : null, true);
            return;
        }
        ninja.getPersistentData().putUUID(PEACE, player.getUUID());
        com.noirm.heart.Heart.spared(player);
        boolean wanted = com.noirm.bounty.BingoEvents.onYield(ninja, player); // a wanted one gives themselves up: counts as captured
        if (roll < (wanted ? WANTED_JOINS : JOINS) && ninja.recruitable() && !ninja.isResident() && player instanceof ServerPlayer p) {
            ninja.setYielded(player.getUUID(), ninja.level().getGameTime() + Crew.YIELD_TICKS);
            ninja.setPose(Pose.CROUCHING);
            Asks.ask(p, Asks.Mood.UCHIHA, ninja.getDisplayName(), List.of(Component.translatable("izanami.noirm.join.1"), Component.translatable("izanami.noirm.join.2")),
                    List.of(Component.translatable("izanami.noirm.join.yes"), Component.translatable("izanami.noirm.join.no")), answer -> {
                        if (answer != 0 || !Crew.recruit(p, ninja)) {
                            goes(ninja, p);
                        }
                    });
            return;
        }
        goes(ninja, player);
    }

    private static void goes(SparringNinja ninja, Player player) {
        ninja.setYielded(null, 0);
        ninja.setPose(Pose.STANDING);
        player.sendSystemMessage(Component.translatable("izanami.noirm.leaves", ninja.getDisplayName()).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        if (!ninja.isResident() && ninja.level() instanceof ServerLevel level) {
            Vfx.burst(level, Vfx.smoke(0xE8E8E8, 0.9f, 22), ninja.position().add(0, 1, 0), 10, 0.4, 0.03);
            WildNinjas.forget(ninja);
            ninja.discard();
        }
    }

    /** Whoever came out of it never raises a hand against the one who showed them again. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void atPeace(LivingChangeTargetEvent event) {
        if (event.getNewTarget() instanceof Player player && event.getEntity().getPersistentData().hasUUID(PEACE)
                && event.getEntity().getPersistentData().getUUID(PEACE).equals(player.getUUID())) {
            event.setCanceled(true);
        }
    }

    /** They aren't here: no blow finds them, nor do theirs find anyone. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void loopAttack(LivingAttackEvent event) {
        if (!LOOPS.isEmpty() && !event.getEntity().level().isClientSide() && event.getEntity() instanceof SparringNinja && LOOPS.containsKey(event.getEntity())
                && event.getSource().getEntity() != null) {
            event.setCanceled(true);
        }
    }

    // ---------------------------------------------------------------- a player lives it again

    private static void player(ServerPlayer player, Loop loop, int t) {
        int lap = t / PLAYER_LAP;
        loop.bowed = player.isShiftKeyDown() && player.getDeltaMovement().horizontalDistanceSqr() < 0.002 && player.getXRot() > 30 ? loop.bowed + 1 : 0;
        if (lap >= PLAYER_LAPS || loop.bowed >= BOW || !player.isAlive()) {
            LOOPS.remove(player);
            NoirmNetwork.sendNear(player.serverLevel(), loop.centre, 64, new ForbiddenPackets.Loop(player.getId(), loop.centre, RADIUS, loop.from, PLAYER_LAP, 0));
            player.displayClientMessage(Component.translatable("izanami.noirm.out").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
            return;
        }
        if (t > 0 && t % PLAYER_LAP == 0) {
            player.teleportTo(player.serverLevel(), loop.start.x, loop.start.y, loop.start.z, loop.yaw, loop.pitch);
            player.setDeltaMovement(Vec3.ZERO);
            player.playNotifySound(SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 1f, 0.5f + 0.04f * lap);
            if (lap == 2 || lap == 4) {
                player.displayClientMessage(Component.translatable("izanami.noirm.hint").withStyle(ChatFormatting.DARK_RED, ChatFormatting.ITALIC), true);
            }
        }
        if (t % 5 == 0 && loop.caster != null && JutsuEffects.isFriendly(loop.caster, player)) {
            LOOPS.remove(player);
        }
    }

    public static void forget(LivingEntity entity) {
        LOOPS.remove(entity);
    }

    /** Is {@code id} at peace with {@code mob}? (tests) */
    public static boolean peace(LivingEntity mob, UUID id) {
        return mob.getPersistentData().hasUUID(PEACE) && mob.getPersistentData().getUUID(PEACE).equals(id);
    }
}
