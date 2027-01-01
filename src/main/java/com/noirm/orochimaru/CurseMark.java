package com.noirm.orochimaru;

import com.noirm.Noirm;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.JutsuContext;
import com.noirm.master.ApprenticeRecord;
import com.noirm.master.Apprentices;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.Comparator;

/**
 * His Curse Mark (docs/WAVE_OROCHIMARU.md), kept in his apprentice record's flags:
 * {@link #VARIANT} heaven/earth, {@link #LEVEL} 0-2, {@link #HATRED} 0-100, {@link #SEALED_UNTIL} (game time),
 * {@link #POSSESSED} (he lives in it, after a lost mind fight), and the day-long debuffs ({@link #WEAK_UNTIL},
 * {@link #SCAR_UNTIL}) that are put back after death.
 * <ul>
 *   <li>Level 1 ({@code curse/curse_mark}): {@link #L1_SECONDS} s of {@link OrochimaruRegistry#CURSE_MARK_1}; chakra
 *   erodes {@link #L1_DRAIN}/s; recharge {@link #L1_RECHARGE} s.</li>
 *   <li>Level 2 ({@code curse/curse_mark_2}): {@link #L2_SECONDS} s of {@link OrochimaruRegistry#CURSE_MARK_2} (Heaven
 *   hits harder, Earth stands harder), a burst at the start, a second of frenzy, then {@link #EXHAUSTION_SECONDS} s
 *   exhausted.</li>
 *   <li>Takeover: {@link #TAKEOVER_SECONDS} s; a hit that leaves you under {@link #LOW_HEALTH} rolls it, and so does a
 *   kill while hatred is over {@link #HATRED_LINE}. Resolve resists.</li>
 *   <li>Sealing (the Evil Sealing Method): {@link #SEAL_DAYS} days with nothing at all.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class CurseMark {
    public static final String VARIANT = "mark", LEVEL = "mark_level", HATRED = "hatred", SEALED_UNTIL = "sealed_until",
            POSSESSED = "possessed", WEAK_UNTIL = "weak_until", SCAR_UNTIL = "scar_until", LAST_FIGHT = "last_fight";
    public static final ResourceLocation CURSE_MARK = Noirm.id("curse/curse_mark");
    public static final ResourceLocation CURSE_MARK_2 = Noirm.id("curse/curse_mark_2");
    public static final ResourceLocation EVIL_SEALING = Noirm.id("fuinjutsu/evil_sealing_method");
    public static final int L1_SECONDS = 60, L1_RECHARGE = 180, L2_SECONDS = 30, L2_RECHARGE = 300, EXHAUSTION_SECONDS = 20;
    public static final float L1_DRAIN = 2f;
    public static final float HEAVEN_L2_EXTRA = 1.5f / 1.4f;
    public static final int TAKEOVER_SECONDS = 5;
    public static final float LOW_HEALTH = 0.2f, TAKEOVER_CHANCE = 0.25f, TAKEOVER_CHANCE_HEAVEN = 0.35f;
    public static final float HATRED_LINE = 70f, HATRED_KILL_CHANCE = 0.15f;
    public static final float HATRED_PER_KILL = 3f, HATRED_EXECUTE = 10f, HATRED_PER_DAY = 8f, HATRED_MAX = 100f;
    /** Resolve resists a takeover: −1 % chance per 10 mind. */
    public static final float RESIST_PER_MIND = 0.001f;
    public static final int SEAL_DAYS = 7;
    /** He lives in your Mark: a surprise takeover's chance per fight (first hit after a quiet minute), and a whisper's. */
    public static final float SURPRISE_CHANCE = 0.01f, WHISPER_CHANCE = 0.12f;
    public static final long FIGHT_GAP = 1200L;
    public static final int WHISPERS = 8;
    private static final DustParticleOptions INK = new DustParticleOptions(new Vector3f(0.12f, 0.02f, 0.14f), 1.2f);
    /** Tests: a forced takeover roll (−1 = off). */
    public static float forceChance = -1f;

    private CurseMark() {}

    // ================================================================ state

    public static String variant(ApprenticeRecord rec) {
        return rec == null ? "" : rec.flag(VARIANT);
    }

    public static boolean heaven(ApprenticeRecord rec) {
        return "heaven".equals(variant(rec));
    }

    /** The Mark's level (0 = none yet). */
    public static int level(ApprenticeRecord rec) {
        return rec == null || variant(rec).isEmpty() ? 0 : rec.flagInt(LEVEL);
    }

    public static boolean marked(Player player) {
        return level(Orochimaru.recIfAny(player)) > 0;
    }

    public static boolean sealed(Player player, ApprenticeRecord rec) {
        return rec != null && rec.flags.containsKey(SEALED_UNTIL) && Long.parseLong(rec.flag(SEALED_UNTIL)) > player.level().getGameTime();
    }

    public static boolean possessed(ApprenticeRecord rec) {
        return rec != null && "1".equals(rec.flag(POSSESSED));
    }

    public static float hatred(ApprenticeRecord rec) {
        try {
            return rec == null ? 0f : Float.parseFloat(rec.flags.getOrDefault(HATRED, "0"));
        } catch (NumberFormatException e) {
            return 0f;
        }
    }

    public static void addHatred(Player player, float amount) {
        ApprenticeRecord rec = Orochimaru.recIfAny(player);
        if (rec == null || level(rec) == 0) {
            return;
        }
        rec.setFlag(HATRED, Math.max(0f, Math.min(HATRED_MAX, hatred(rec) + amount)));
        Orochimaru.dirty(player);
    }

    /** The Mark was given: the stage 1 jutsu, and an Uzumaki knows how to seal it. */
    static void onMarked(ServerPlayer player, ShinobiData data, ApprenticeRecord rec) {
        if (data.jutsu().learn(CURSE_MARK, false)) {
            player.sendSystemMessage(Component.translatable("message.noirm.orochimaru.mark_given").withStyle(ChatFormatting.DARK_PURPLE));
        }
        if (uzumaki(player) && data.jutsu().learn(EVIL_SEALING, false)) {
            player.sendSystemMessage(Component.translatable("message.noirm.orochimaru.uzumaki_seal").withStyle(ChatFormatting.RED));
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.WITHER_AMBIENT, SoundSource.PLAYERS, 0.5f, 1.6f);
        data.markPowersDirty();
        data.markDirty();
    }

    /** Gives {@code player} the Mark now (commands, tests): variant, level, the jutsu. */
    public static void give(ServerPlayer player, String variant, int level) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return;
        }
        ApprenticeRecord rec = Apprentices.record(data, Orochimaru.ID);
        rec.setFlag(VARIANT, variant);
        rec.setFlag(LEVEL, Math.max(1, Math.min(2, level)));
        onMarked(player, data, rec);
        if (level >= 2) {
            data.jutsu().learn(CURSE_MARK_2, false);
        }
    }

    public static void remove(ServerPlayer player) {
        ApprenticeRecord rec = Orochimaru.recIfAny(player);
        if (rec != null) {
            rec.flags.remove(VARIANT);
            rec.flags.remove(LEVEL);
            rec.flags.remove(HATRED);
            rec.flags.remove(SEALED_UNTIL);
            rec.flags.remove(POSSESSED);
        }
        for (var e : new MobEffect[]{OrochimaruRegistry.CURSE_MARK_1.get(), OrochimaruRegistry.CURSE_MARK_2.get(),
                OrochimaruRegistry.CURSE_TAKEOVER.get(), OrochimaruRegistry.CURSE_EXHAUSTION.get()}) {
            player.removeEffect(e);
        }
        Orochimaru.dirty(player);
    }

    static boolean uzumaki(Player player) {
        return ShinobiCapability.get(player).map(d -> "uzumaki".equals(d.identity().clanId())).orElse(false);
    }

    /** A debuff that lasts days (kept in a flag, put back after death and logging in). */
    static void linger(ServerPlayer player, ApprenticeRecord rec, String flag, long until) {
        rec.setFlag(flag, until);
        reapply(player, rec);
    }

    private static void reapply(ServerPlayer player, ApprenticeRecord rec) {
        long now = player.level().getGameTime();
        reapplyOne(player, rec, WEAK_UNTIL, OrochimaruRegistry.SNAKE_WEAKNESS.get(), now);
        reapplyOne(player, rec, SCAR_UNTIL, OrochimaruRegistry.MIND_SCAR.get(), now);
    }

    private static void reapplyOne(ServerPlayer player, ApprenticeRecord rec, String flag, MobEffect effect, long now) {
        if (!rec.flags.containsKey(flag)) {
            return;
        }
        long until;
        try {
            until = Long.parseLong(rec.flag(flag));
        } catch (NumberFormatException e) {
            rec.flags.remove(flag);
            return;
        }
        if (until <= now) {
            rec.flags.remove(flag);
            return;
        }
        MobEffectInstance have = player.getEffect(effect);
        if (have == null || have.getDuration() < (until - now) - 200) {
            player.addEffect(new MobEffectInstance(effect, (int) Math.min(Integer.MAX_VALUE, until - now), 0, false, true));
        }
    }

    // ================================================================ the jutsu

    /** {@code curse/curse_mark}: level 1 for {@link #L1_SECONDS} s (NPCs too: the Sound Four). */
    public static void castLevel1(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        ApprenticeRecord rec = caster instanceof Player p ? Orochimaru.recIfAny(p) : null;
        if (caster instanceof ServerPlayer player) {
            if (level(rec) < 1) {
                player.displayClientMessage(Component.translatable("message.noirm.orochimaru.no_mark").withStyle(ChatFormatting.GRAY), true);
                return;
            }
            if (sealed(player, rec)) {
                player.displayClientMessage(Component.translatable("message.noirm.orochimaru.mark_sealed").withStyle(ChatFormatting.GRAY), true);
                return;
            }
        }
        activate(caster, 1);
    }

    /** {@code curse/curse_mark_2}: level 2 for {@link #L2_SECONDS} s, a burst, then exhaustion. */
    public static void castLevel2(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        ApprenticeRecord rec = caster instanceof Player p ? Orochimaru.recIfAny(p) : null;
        if (caster instanceof ServerPlayer player) {
            if (level(rec) < 2) {
                player.displayClientMessage(Component.translatable("message.noirm.orochimaru.no_mark2").withStyle(ChatFormatting.GRAY), true);
                return;
            }
            if (sealed(player, rec)) {
                player.displayClientMessage(Component.translatable("message.noirm.orochimaru.mark_sealed").withStyle(ChatFormatting.GRAY), true);
                return;
            }
        }
        activate(caster, 2);
    }

    /** The Mark's colours for its power moment: ink-black flames with a bruised purple edge. */
    public static final com.noirm.vfx.Vfx.Palette MARK_PALETTE = new com.noirm.vfx.Vfx.Palette(0xF0E0FF, 0x5A1A78, 0x0A0010, 0xB060FF);

    /** The Mark flares on {@code entity} (players and NPCs). */
    public static void activate(LivingEntity entity, int level) {
        if (!(entity.level() instanceof ServerLevel server)) {
            return;
        }
        if (level >= 2) {
            entity.removeEffect(OrochimaruRegistry.CURSE_MARK_1.get());
            entity.addEffect(new MobEffectInstance(OrochimaruRegistry.CURSE_MARK_2.get(), L2_SECONDS * 20, 0, false, true));
            // the burst: everything close is thrown back, chakra-free
            for (LivingEntity e : server.getEntitiesOfClass(LivingEntity.class, entity.getBoundingBox().inflate(4),
                    e -> e != entity && e.isAlive() && !com.noirm.jutsu.JutsuEffects.isFriendly(entity, e))) {
                Vec3 push = e.position().subtract(entity.position()).multiply(1, 0, 1).normalize().scale(1.6);
                e.push(push.x, 0.45, push.z);
                e.hurtMarked = true;
                e.hurt(entity.damageSources().indirectMagic(entity, entity), 6f);
            }
            server.sendParticles(ParticleTypes.SQUID_INK, entity.getX(), entity.getY() + 1, entity.getZ(), 60, 1.2, 0.8, 1.2, 0.1);
            server.playSound(null, entity.blockPosition(), SoundEvents.WITHER_SHOOT, SoundSource.PLAYERS, 1f, 0.5f);
            com.noirm.impact.PowerMoments.play(entity, com.noirm.impact.PowerMoments.Form.CURSE_MARK, 2, MARK_PALETTE);
            if (entity instanceof ServerPlayer player) {
                frenzy(player, 20);
            }
        } else {
            entity.addEffect(new MobEffectInstance(OrochimaruRegistry.CURSE_MARK_1.get(), L1_SECONDS * 20, 0, false, true));
            server.sendParticles(INK, entity.getX(), entity.getY() + 1.4, entity.getZ(), 30, 0.3, 0.5, 0.3, 0.02);
            server.playSound(null, entity.blockPosition(), SoundEvents.WITHER_AMBIENT, SoundSource.PLAYERS, 0.6f, 1.8f);
            com.noirm.impact.PowerMoments.play(entity, com.noirm.impact.PowerMoments.Form.CURSE_MARK, 1, MARK_PALETTE);
        }
    }

    // ================================================================ ticking

    /** Every tick: the takeover drags the view and swings; level 2's frenzy second. */
    static void everyTick(ServerPlayer player) {
        MobEffectInstance takeover = player.getEffect(OrochimaruRegistry.CURSE_TAKEOVER.get());
        if (takeover != null) {
            frenzy(player, -1);
        }
    }

    /** Pulls {@code player}'s aim to the nearest living thing (allies too) and strikes it every 10 ticks. */
    static void frenzy(ServerPlayer player, int ticks) {
        LivingEntity target = player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(6),
                        e -> e != player && e.isAlive() && !(e instanceof net.minecraft.world.entity.decoration.ArmorStand))
                .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(player))).orElse(null);
        if (target == null) {
            return;
        }
        Vec3 to = target.getEyePosition().subtract(player.getEyePosition());
        float yaw = (float) (Math.toDegrees(Math.atan2(-to.x, to.z)));
        float pitch = (float) (-Math.toDegrees(Math.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z))));
        player.connection.teleport(0, 0, 0, yaw, pitch,
                java.util.EnumSet.of(net.minecraft.world.entity.RelativeMovement.X, net.minecraft.world.entity.RelativeMovement.Y,
                        net.minecraft.world.entity.RelativeMovement.Z));
        if (player.tickCount % 10 == 0 && player.distanceTo(target) < 3.5) {
            player.attack(target);
            player.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        }
    }

    /** Every second: level 1 erodes chakra, hatred cools, lingering debuffs come back, and the Mark glows at night. */
    public static void tick(ServerPlayer player, ShinobiData data, ApprenticeRecord rec) {
        if (player.tickCount % 100 == 0) {
            reapply(player, rec);
        }
        if (level(rec) == 0) {
            return;
        }
        if (player.hasEffect(OrochimaruRegistry.CURSE_MARK_1.get())) {
            data.setChakra(Math.max(0f, data.getChakra() - L1_DRAIN));
            if (data.getChakra() <= 0f) {
                player.removeEffect(OrochimaruRegistry.CURSE_MARK_1.get()); // nothing left to burn
            }
        }
        MobEffectInstance l2 = player.getEffect(OrochimaruRegistry.CURSE_MARK_2.get());
        if (l2 != null && l2.getDuration() <= 20) {
            player.removeEffect(OrochimaruRegistry.CURSE_MARK_2.get());
            player.addEffect(new MobEffectInstance(OrochimaruRegistry.CURSE_EXHAUSTION.get(), EXHAUSTION_SECONDS * 20, 0, false, true));
            player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_BREATH, SoundSource.PLAYERS, 1f, 0.6f);
        }
        long today = Apprentices.day(player.level());
        if (!rec.flags.containsKey("hatred_day") || rec.flagInt("hatred_day") != today) {
            rec.setFlag("hatred_day", today);
            rec.setFlag(HATRED, Math.max(0f, hatred(rec) - HATRED_PER_DAY));
        }
        if (!player.level().isDay() && player.tickCount % 60 == 0 && !sealed(player, rec)) {
            ((ServerLevel) player.level()).sendParticles(INK, player.getX(), player.getY() + 1.55, player.getZ(), 2, 0.12, 0.05, 0.12, 0);
        }
    }

    // ================================================================ takeovers

    /** Rolls a takeover with {@code base} chance (Resolve resists). Returns whether it happened. */
    public static boolean rollTakeover(ServerPlayer player, ApprenticeRecord rec, float base) {
        if (level(rec) == 0 || sealed(player, rec) || player.hasEffect(OrochimaruRegistry.CURSE_TAKEOVER.get()) || player.isCreative()) {
            return false;
        }
        float mind = ShinobiCapability.get(player).map(ShinobiData::getWillpower).orElse(10f);
        float chance = forceChance >= 0 ? forceChance : Math.max(0f, base - mind * RESIST_PER_MIND);
        if (forceChance < 0 && com.noirm.mind.MindData.flag(player, com.noirm.mind.MindData.CURSE_QUIET)) {
            chance *= com.noirm.mind.MindWays.CURSE_QUIET_FACTOR; // the mark's snakes were beaten inside your mind
        }
        if (player.getRandom().nextFloat() >= chance) {
            return false;
        }
        takeover(player);
        return true;
    }

    /** The Mark seizes {@code player} for {@link #TAKEOVER_SECONDS} s. */
    public static void takeover(ServerPlayer player) {
        player.addEffect(new MobEffectInstance(OrochimaruRegistry.CURSE_TAKEOVER.get(), TAKEOVER_SECONDS * 20, 0, false, true));
        player.sendSystemMessage(Component.translatable("message.noirm.orochimaru.takeover").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
        player.level().playSound(null, player.blockPosition(), SoundEvents.WARDEN_ROAR, SoundSource.PLAYERS, 0.5f, 1.4f);
        ((ServerLevel) player.level()).sendParticles(ParticleTypes.SQUID_INK, player.getX(), player.getY() + 1, player.getZ(), 30, 0.5, 0.8, 0.5, 0.05);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onHurt(LivingHurtEvent event) {
        // Heaven's level 2 hits harder still
        if (event.getSource().getEntity() instanceof ServerPlayer attacker && attacker.hasEffect(OrochimaruRegistry.CURSE_MARK_2.get())
                && heaven(Orochimaru.recIfAny(attacker))) {
            event.setAmount(event.getAmount() * HEAVEN_L2_EXTRA);
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ApprenticeRecord rec = Orochimaru.recIfAny(player);
        if (level(rec) == 0) {
            return;
        }
        if ("earth".equals(variant(rec)) && player.hasEffect(OrochimaruRegistry.CURSE_MARK_2.get())) {
            event.setAmount(event.getAmount() * 0.85f); // Earth stands harder
        }
        long now = player.level().getGameTime();
        // a new fight (first hit after a quiet minute): if he lives in the Mark, he may speak, or take you
        long last = rec.flags.containsKey(LAST_FIGHT) ? Long.parseLong(rec.flag(LAST_FIGHT)) : -FIGHT_GAP;
        rec.setFlag(LAST_FIGHT, now);
        if (possessed(rec) && !sealed(player, rec) && now - last >= FIGHT_GAP) {
            if (player.getRandom().nextFloat() < WHISPER_CHANCE) {
                Orochimaru.say(player, "whisper." + (1 + player.getRandom().nextInt(WHISPERS)));
            }
            if (rollTakeover(player, rec, SURPRISE_CHANCE)) {
                Orochimaru.say(player, "surprise");
                return;
            }
        }
        float after = player.getHealth() - event.getAmount();
        if (after > 0 && after < player.getMaxHealth() * LOW_HEALTH) {
            rollTakeover(player, rec, heaven(rec) ? TAKEOVER_CHANCE_HEAVEN : TAKEOVER_CHANCE);
        }
    }

    /** Kills feed hatred; over the line, a kill can wake the Mark. */
    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || !(event.getEntity() instanceof SparringNinja ninja)) {
            return;
        }
        ApprenticeRecord rec = Orochimaru.recIfAny(player);
        if (level(rec) == 0) {
            return;
        }
        addHatred(player, ninja.isYielded() ? HATRED_EXECUTE : HATRED_PER_KILL);
        if (hatred(rec) > HATRED_LINE) {
            rollTakeover(player, rec, HATRED_KILL_CHANCE);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            ApprenticeRecord rec = Orochimaru.recIfAny(player);
            if (rec != null) {
                reapply(player, rec);
            }
        }
    }

    // ================================================================ sealing

    /** Kakashi or Jiraiya, on a talk, offer to seal your Mark (clickable). */
    static void offerSeal(ServerPlayer player, ResourceLocation master) {
        ApprenticeRecord rec = Orochimaru.recIfAny(player);
        if (level(rec) == 0 || sealed(player, rec)) {
            return;
        }
        Apprentices.say(player, master, Component.translatable("master.noirm." + master.getPath() + ".oro_seal_offer"));
        Orochimaru.offer(player, master, "oro_seal", Component.translatable("apprentice.noirm.oro_seal"));
    }

    /** Sealed by {@code master} (Kakashi or Jiraiya): {@link #SEAL_DAYS} days; if he lived in it, he's shut out for good. */
    static boolean sealBy(ServerPlayer player, ResourceLocation master) {
        ApprenticeRecord rec = Orochimaru.recIfAny(player);
        if (level(rec) == 0 || sealed(player, rec)) {
            return true;
        }
        seal(player, rec);
        Apprentices.say(player, master, Component.translatable("master.noirm." + master.getPath() + ".oro_sealed"));
        if (possessed(rec)) {
            rec.flags.remove(POSSESSED);
            player.sendSystemMessage(Component.translatable("message.noirm.orochimaru.exorcised").withStyle(ChatFormatting.AQUA));
        }
        return true;
    }

    /** {@code fuinjutsu/evil_sealing_method}: an Uzumaki seals their own Mark (or a marked friend's in reach). */
    public static void castSeal(JutsuContext ctx) {
        if (!(ctx.caster() instanceof ServerPlayer caster)) {
            return;
        }
        ServerPlayer target = caster;
        LivingEntity touched = com.noirm.jiraiya.JiraiyaTechniques.touched(caster, 3);
        if (touched instanceof ServerPlayer other && marked(other)) {
            target = other;
        }
        ApprenticeRecord rec = Orochimaru.recIfAny(target);
        if (level(rec) == 0) {
            caster.displayClientMessage(Component.translatable("message.noirm.orochimaru.nothing_to_seal").withStyle(ChatFormatting.GRAY), true);
            return;
        }
        seal(target, rec);
    }

    static void seal(ServerPlayer player, ApprenticeRecord rec) {
        rec.setFlag(SEALED_UNTIL, player.level().getGameTime() + SEAL_DAYS * 24000L);
        for (var e : new MobEffect[]{OrochimaruRegistry.CURSE_MARK_1.get(), OrochimaruRegistry.CURSE_MARK_2.get(),
                OrochimaruRegistry.CURSE_TAKEOVER.get()}) {
            player.removeEffect(e);
        }
        ServerLevel level = player.serverLevel();
        com.noirm.vfx.ink.Ink.of(com.noirm.vfx.ink.InkKind.SCRIPT, com.noirm.vfx.ink.InkLook.WRITING).at(player.position()).along(new net.minecraft.world.phys.Vec3(5, 0, 0)).size(0.36).wide(-1).power(8).life(70).send(level);
        com.noirm.vfx.ink.Ink.of(com.noirm.vfx.ink.InkKind.LINES_IN, com.noirm.vfx.ink.InkLook.WRITING).at(player.position().add(0, 1.4, 0)).size(1.4).life(20).send(level);
        com.noirm.vfx.ink.Ink.of(com.noirm.vfx.ink.InkKind.MARK, com.noirm.vfx.ink.InkLook.VIOLET).at(new net.minecraft.world.phys.Vec3(0, 1.45, 0).subtract(player.getLookAngle().multiply(0.36, 0, 0.36))).along(player.getLookAngle().multiply(-1, 0, -1)).on(player).size(0.34).life(60).send(level);
        level.playSound(null, player.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1f, 1.2f);
        player.sendSystemMessage(Component.translatable("message.noirm.orochimaru.sealed", SEAL_DAYS).withStyle(ChatFormatting.AQUA));
        Orochimaru.dirty(player);
    }
}
