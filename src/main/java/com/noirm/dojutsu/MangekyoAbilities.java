package com.noirm.dojutsu;

import com.noirm.Noirm;
import com.noirm.ally.Crew;
import com.noirm.combat.CombatSystem;
import com.noirm.jutsu.JutsuContext;
import com.noirm.jutsu.JutsuDefinition;
import com.noirm.jutsu.JutsuEffects;
import com.noirm.network.MangekyoPackets;
import com.noirm.network.NoirmNetwork;
import com.noirm.vfx.Vfx;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Comparator;
import java.util.Map;

/**
 * What the Mangekyō's eye abilities do (the jutsu behaviors {@code amaterasu}, {@code tsukuyomi},
 * {@code kamui}, {@code kotoamatsukami}, {@code izanagi}; Susanoo is {@link Susanoo}). Every use
 * strains the eyes ({@link Mangekyo#addStrain}) and comes out weaker as the strain grows.
 * Server side; the numbers are in each jutsu's JSON and the constants below.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class MangekyoAbilities {
    /** Tsukuyomi: share of the target's max health taken as mental damage (× power, at most 2×), capped. */
    public static final float TSUKUYOMI_HEALTH_SHARE = 0.25f;
    public static final float TSUKUYOMI_MAX_DAMAGE = 60f;
    /** And this share of the chakra they have left. */
    public static final float TSUKUYOMI_CHAKRA_SHARE = 0.5f;
    /** A player must be looking within this angle of the caster to be caught (eye contact). */
    public static final double EYE_CONTACT_DEGREES = 60;
    /** Kamui's warp sends a target this far away (blocks, random direction). */
    public static final double KAMUI_WARP_MIN = 8;
    public static final double KAMUI_WARP_MAX = 14;
    /**
     * An NPC's Kamui reach, damage and posture: its own, as {@code kamui.json} now holds the players' left eye
     * (charged, 24 blocks), and NPCs keep the old single Kamui.
     */
    public static final double KAMUI_NPC_RANGE = 10;
    public static final float KAMUI_NPC_DAMAGE = 6f;
    public static final float KAMUI_NPC_POSTURE = 30f;
    /** Giving flames a shape wears the eye this much of what lighting them does. */
    public static final float SHAPE_STRAIN = 0.5f;
    /** Izanagi: extra strain when it actually rewrites a death (the eye pays for it). */
    public static final float IZANAGI_TRIGGER_STRAIN = 20f;
    /** Izanagi restores at least this share of max health. */
    public static final float IZANAGI_MIN_HEALTH = 0.3f;

    private static final Vfx.Palette ILLUSION = new Vfx.Palette(0xFFE0E0, 0xD00010, 0x050000, 0x200000);
    private static final Vfx.Palette WARP = new Vfx.Palette(0xF0F0FF, 0x2A2A40, 0x050510, 0x9090C0);

    private record Control(LivingEntity owner, long until) {}

    private record Armed(long until, float health, Vec3 pos) {}

    private static final Map<LivingEntity, Long> PHASED = com.noirm.data.BodyMaps.weak();
    private static final Map<Mob, Control> CONTROLLED = com.noirm.data.BodyMaps.weak();
    private static final Map<LivingEntity, Armed> IZANAGI = com.noirm.data.BodyMaps.weak();

    private MangekyoAbilities() {}

    // ---------------------------------------------------------------- Amaterasu

    /**
     * Black flames where you look: on the creature you're looking at, or on the ground there ({@link BlackFire}). A player's
     * never die by themselves; crouching (or on the wheel's rim) the eye calls all of its own back. The rim also holds the
     * shapes burning has taught them ({@link FlameShape}); a strong ninja picks one by the moment.
     */
    public static void amaterasu(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        JutsuDefinition.Params p = ctx.params();
        String use = EyeWheel.use(caster);
        if (caster instanceof Player && (use.equals("own_flames_out") || use.isEmpty() && EyeWheel.second(caster))) {
            int out = BlackFire.putOutOwn(ctx.level(), caster);
            message(caster, Component.translatable(out > 0 ? "message.noirm.mangekyo.flames_out" : "message.noirm.mangekyo.no_flames"));
            return;
        }
        FlameShape shape = caster instanceof Player ? FlameShape.of(use) : EyeTactics.shape(caster);
        if (shape != null) {
            if (!MangekyoArts.shape(ctx, shape)) {
                message(caster, Component.translatable("message.noirm.mangekyo.no_flames"));
                return;
            }
            Mangekyo.addStrain(caster, MangekyoAbility.AMATERASU.strain() * SHAPE_STRAIN);
        } else {
            burn(ctx, caster, p);
            Mangekyo.addStrain(caster, MangekyoAbility.AMATERASU.strain());
        }
        glint(caster);
        BlackFire.learn(caster, FlameShape.PER_USE);
    }

    private static void burn(JutsuContext ctx, LivingEntity caster, JutsuDefinition.Params p) {
        float dps = p.damage() * ctx.power() * Mangekyo.powerScale(caster);
        LivingEntity target = lookTarget(caster, p.range(), 8);
        Vec3 eye = caster.getEyePosition();
        Vec3 at;
        if (target != null) {
            BlackFire.ignite(target, caster, dps, p.duration());
            at = target.position().add(0, target.getBbHeight() * 0.5, 0);
        } else {
            HitResult hit = ctx.level().clip(new ClipContext(eye, eye.add(ctx.look().scale(p.range())),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
            at = hit.getLocation().subtract(ctx.look().scale(0.2));
            BlackFire.light(ctx.level(), at, p.radius(), caster);
        }
        // A black streak from the eye, then the flames bloom.
        Vfx.line(ctx.level(), eye, at, BlackFire.PALETTE, 0.12f);
        Vfx.burst(ctx.level(), Vfx.smoke(0x050008, 0.9f, 30), at, 16, 0.5, 0.03);
        Vfx.burst(ctx.level(), Vfx.glow(0x5A0A6A, 0x000000, 0.8f, 0.2f, 14), at, 6, 0.4, 0.02);
        sound(caster, com.noirm.sound.NoirmSounds.EYE_BLACK_FIRE.get(), 1.3f, 1f);
    }

    // ---------------------------------------------------------------- Tsukuyomi

    /**
     * Eye contact traps the target in a genjutsu: frozen for {@code stun} ticks, a share of their
     * health torn from the mind, weakened for {@code duration}. A player who looks away isn't
     * caught; another open Mangekyō resists.
     */
    public static void tsukuyomi(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        JutsuDefinition.Params p = ctx.params();
        LivingEntity target = lookTarget(caster, p.range(), 8);
        if (target == null) {
            message(caster, Component.translatable("message.noirm.genjutsu.no_target"));
            return;
        }
        if (com.noirm.gifts.GiftRules.blindTo(target)) { // Blind (wave 3): no eye contact to make
            message(caster, com.noirm.gifts.GiftRules.blindMessage(target));
            return;
        }
        if (target instanceof Player && !facing(target, caster)) {
            message(caster, Component.translatable("message.noirm.mangekyo.tsukuyomi.looked_away", target.getDisplayName()));
            return;
        }
        if (Mangekyo.isActive(target)) {
            Vfx.burst(ctx.level(), Vfx.ring(0xD00010, 1.5f, 10), target.getEyePosition(), 1, 0, 0);
            message(caster, Component.translatable("message.noirm.genjutsu.resisted", target.getDisplayName()));
            Mangekyo.addStrain(caster, MangekyoAbility.TSUKUYOMI.strain() * 0.5f);
            return;
        }
        float power = Mth.clamp(ctx.power() * Mangekyo.powerScale(caster), 0.25f, 2f);
        catchInTsukuyomi(caster, target, p.stun(), p.duration(), power);
        Mangekyo.addStrain(caster, MangekyoAbility.TSUKUYOMI.strain());
    }

    /** The Tsukuyomi's effect on {@code target} (public for tests). Returns the damage dealt. */
    public static float catchInTsukuyomi(LivingEntity caster, LivingEntity target, int stun, int duration, float power) {
        float damage = Math.min(TSUKUYOMI_MAX_DAMAGE, target.getMaxHealth() * TSUKUYOMI_HEALTH_SHARE * power);
        CombatSystem.stun(target, stun);
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, stun, 6, false, false));
        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, duration, 1, false, false));
        if (target instanceof Mob mob) {
            mob.setTarget(null);
            com.noirm.genjutsu.GenjutsuMinds.enter(caster, target, com.noirm.Noirm.id("mangekyo/tsukuyomi"), stun, null); // frozen in terror
        }
        // Kakashi was three days in there and couldn't stand after it (ch. 142): the chakra goes with the will.
        if (target instanceof Player player) {
            com.noirm.player.ShinobiCapability.get(player).ifPresent(d -> d.tryConsumeChakra(d.getChakra() * TSUKUYOMI_CHAKRA_SHARE));
        } else if (target instanceof com.noirm.entity.SparringNinja ninja) {
            ninja.tryUseChakra(ninja.chakra() * TSUKUYOMI_CHAKRA_SHARE);
        }
        target.invulnerableTime = 0;
        Susanoo.through(() -> com.noirm.combat.ChakraReinforcement.hurt(target, caster.damageSources().indirectMagic(caster, caster), damage,
                com.noirm.combat.ChakraReinforcement.Kind.JUTSU)); // by the eyes: no Susanoo stops it
        if (target instanceof ServerPlayer player) {
            // The red-and-black world (data/noirm/genjutsu/tsukuyomi.json); the old red wash if it's missing.
            if (!com.noirm.genjutsu.GenjutsuMinds.enter(caster, target, com.noirm.Noirm.id("mangekyo/tsukuyomi"), stun + 40, null)) {
                NoirmNetwork.sendToPlayer(player, new MangekyoPackets.Tsukuyomi(stun + 40));
            }
            player.displayClientMessage(Component.translatable("message.noirm.mangekyo.tsukuyomi.caught").withStyle(ChatFormatting.DARK_RED), false);
        }
        if (caster.level() instanceof ServerLevel level) {
            Vfx.spiral(level, target.position(), ILLUSION, target.getBbWidth() + 0.6f, target.getBbHeight() + 0.6f, 4f);
            Vfx.burst(level, Vfx.ring(0xD00010, 3f, 20), target.position().add(0, target.getBbHeight() * 0.8, 0), 1, 0, 0);
            Vfx.burst(level, Vfx.ring(0x100000, 4.5f, 26), target.position().add(0, 0.1, 0), 1, 0, 0);
            Vfx.line(level, caster.getEyePosition(), target.getEyePosition(), ILLUSION, 0.06f);
        }
        glint(caster);
        sound(target, com.noirm.sound.NoirmSounds.GENJUTSU.get(), 1f, 0.71f);
        sound(target, SoundEvents.WARDEN_HEARTBEAT, 1.5f, 0.5f);
        message(caster, Component.translatable("message.noirm.genjutsu.caught", target.getDisplayName()));
        return damage;
    }

    // ---------------------------------------------------------------- Kamui

    /**
     * The NPCs' Kamui (players use {@code dojutsu/kamui/Kamui}). Looking at someone: they're warped away (hurt and thrown {@link #KAMUI_WARP_MIN}–
     * {@link #KAMUI_WARP_MAX} blocks). Looking at a projectile coming in: it's swallowed. Neither
     * (or crouching): you turn intangible for {@code duration} ticks; hits and projectiles pass.
     */
    public static void kamui(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        JutsuDefinition.Params p = ctx.params();
        float power = ctx.power() * Mangekyo.powerScale(caster);
        LivingEntity target = caster.isShiftKeyDown() ? null : lookTarget(caster, KAMUI_NPC_RANGE, 8);
        Projectile projectile = caster.isShiftKeyDown() ? null : incomingProjectile(caster, KAMUI_NPC_RANGE);
        if (target != null) {
            Vec3 from = target.position();
            JutsuEffects.hit(caster, target, KAMUI_NPC_DAMAGE * power, 0, KAMUI_NPC_POSTURE * power, 0, Vec3.ZERO);
            warpAway(target);
            Vfx.spiral(ctx.level(), from, WARP, 1.2f, target.getBbHeight() + 0.4f, 3f);
            Vfx.burst(ctx.level(), Vfx.ring(0x2A2A40, 2.2f, 14), from.add(0, 1, 0), 1, 0, 0);
            Mangekyo.addStrain(caster, MangekyoAbility.KAMUI.strain() + 1f);
        } else if (projectile != null) {
            Vfx.spiral(ctx.level(), projectile.position().add(0, -0.5, 0), WARP, 0.6f, 1f, 2f);
            projectile.discard();
            Mangekyo.addStrain(caster, MangekyoAbility.KAMUI.strain() * 0.75f);
        } else {
            phase(caster, p.duration());
            Mangekyo.addStrain(caster, MangekyoAbility.KAMUI.strain());
        }
        sound(caster, SoundEvents.ENDERMAN_TELEPORT, 0.8f, 0.5f);
    }

    /** Intangible for {@code ticks}: hits and projectiles pass through. */
    public static void phase(LivingEntity entity, int ticks) {
        PHASED.put(entity, entity.level().getGameTime() + ticks);
        if (entity.level() instanceof ServerLevel level) {
            Vfx.spiral(level, entity.position(), WARP, entity.getBbWidth() + 0.3f, entity.getBbHeight(), 2f);
        }
    }

    /** Solid again at once (the right eye's Kamui, {@code dojutsu/kamui/Kamui}). */
    public static void unphase(LivingEntity entity) {
        PHASED.remove(entity);
    }

    /** Ticks of intangibility left (0 if solid). */
    public static int phaseLeft(LivingEntity entity) {
        Long until = PHASED.get(entity);
        return until == null ? 0 : (int) Math.max(0, until - entity.level().getGameTime());
    }

    public static boolean isPhased(Entity entity) {
        Long until = entity instanceof LivingEntity living ? PHASED.get(living) : null;
        return until != null && until >= entity.level().getGameTime();
    }

    private static void warpAway(LivingEntity target) {
        var random = target.getRandom();
        for (int attempt = 0; attempt < 8; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double distance = KAMUI_WARP_MIN + random.nextDouble() * (KAMUI_WARP_MAX - KAMUI_WARP_MIN);
            if (target.randomTeleport(target.getX() + Math.cos(angle) * distance, target.getY() + random.nextInt(5) - 2,
                    target.getZ() + Math.sin(angle) * distance, true)) {
                return;
            }
        }
    }

    private static Projectile incomingProjectile(LivingEntity caster, double range) {
        Vec3 eye = caster.getEyePosition();
        Vec3 look = caster.getViewVector(1f);
        return caster.level().getEntitiesOfClass(Projectile.class, caster.getBoundingBox().inflate(range),
                        e -> e.getOwner() != caster && look.dot(e.position().subtract(eye).normalize()) > Math.cos(Math.toRadians(20)))
                .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(caster))).orElse(null);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void attack(LivingAttackEvent event) {
        // /kill, the void and starving still reach you: being intangible isn't being out of the world.
        if (!event.getEntity().level().isClientSide() && isPhased(event.getEntity())
                && !event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)
                && !event.getSource().is(net.minecraft.world.damagesource.DamageTypes.STARVE)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void projectileImpact(ProjectileImpactEvent event) {
        if (event.getRayTraceResult() instanceof EntityHitResult hit && isPhased(hit.getEntity())) {
            event.setImpactResult(ProjectileImpactEvent.ImpactResult.SKIP_ENTITY);
        }
    }

    // ---------------------------------------------------------------- Kotoamatsukami

    /**
     * Rewrites a will, for good: a ninja joins your crew, any other creature is yours. Once a Minecraft year (Shisui's own
     * eye needed ten, ch. 550; config {@code eyes.kotoamatsukamiRestDays}). A player's will stays theirs: for a while their
     * friends look like enemies to them. An NPC's holds for {@code duration} ticks.
     */
    public static void kotoamatsukami(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        LivingEntity target = lookTarget(caster, ctx.params().range(), 8);
        com.noirm.player.ShinobiData data = caster instanceof Player p ? com.noirm.player.ShinobiCapability.get(p).orElse(null) : null;
        long rests = data == null || ((Player) caster).getAbilities().instabuild ? 0 : kotoRest(data.eyes(), caster.level());
        if (rests > 0) {
            message(caster, Component.translatable("message.noirm.mangekyo.koto.rests", rests));
            return;
        }
        if (target instanceof Player player && facing(player, caster) && !Mangekyo.isActive(player)) {
            int ticks = Math.round(ctx.params().duration() * 0.25f * Mth.clamp(Mangekyo.powerScale(caster), 0.5f, 1.5f));
            if (com.noirm.genjutsu.GenjutsuMinds.enter(caster, player, ctx.id(), ticks, null)) {
                spentKoto(caster, data);
                message(caster, Component.translatable("message.noirm.genjutsu.caught", player.getDisplayName()));
                return;
            }
        }
        if (!(target instanceof Mob mob)) {
            message(caster, Component.translatable(target == null ? "message.noirm.genjutsu.no_target" : "message.noirm.mangekyo.koto.not_a_mind"));
            return;
        }
        if (caster instanceof Player player) {
            rewrite(mob, player);
        } else {
            control(mob, caster, Math.round(ctx.params().duration() * Mth.clamp(Mangekyo.powerScale(caster), 0.5f, 1.5f)));
        }
        spentKoto(caster, data);
    }

    private static final String KOTO_TAG = "NoirmKoto";

    /** Days until {@code eyes} can rewrite a will again (0: now). */
    public static long kotoRest(EyeData eyes, net.minecraft.world.level.Level level) {
        long day = eyes.arts().kotoDay();
        return day < 0 ? 0 : Math.max(0, day + com.noirm.config.NoirmConfig.KOTO_REST_DAYS.get() - level.getDayTime() / 24000L);
    }

    private static void spentKoto(LivingEntity caster, com.noirm.player.ShinobiData data) {
        if (data != null) {
            data.eyes().arts().setKotoDay(caster.level().getDayTime() / 24000L);
            data.markPowersDirty();
        }
        Mangekyo.addStrain(caster, MangekyoAbility.KOTOAMATSUKAMI.strain());
    }

    /** {@code mob} is {@code owner}'s from now on: a ninja in the crew, anything else at their side (public for tests). */
    public static void rewrite(Mob mob, Player owner) {
        control(mob, owner, Integer.MAX_VALUE);
        mob.setPersistenceRequired();
        if (mob instanceof com.noirm.entity.SparringNinja ninja && ninja.recruitable() && Crew.recruit(owner, ninja)) {
            CONTROLLED.remove(mob); // the crew's own loyalty does the rest
            return;
        }
        mob.getPersistentData().putUUID(KOTO_TAG, owner.getUUID());
        CONTROLLED.put(mob, new Control(owner, Long.MAX_VALUE));
    }

    /** {@code mob} serves {@code owner} for {@code ticks} (public for tests). */
    public static void control(Mob mob, LivingEntity owner, int ticks) {
        CONTROLLED.put(mob, new Control(owner, mob.level().getGameTime() + ticks));
        mob.setTarget(null);
        if (mob.level() instanceof ServerLevel level) {
            Vfx.burst(level, Vfx.ring(0xFFFFFF, 2f, 16), mob.getEyePosition(), 1, 0, 0);
            Vfx.radial(level, Vfx.smoke(0x101010, 0.4f, 30), mob.getEyePosition(), 14, 0.15); // black feathers
            Vfx.line(level, owner.getEyePosition(), mob.getEyePosition(), ILLUSION, 0.05f);
        }
        sound(mob, com.noirm.sound.NoirmSounds.GENJUTSU.get(), 1f, 0.84f);
        message(owner, Component.translatable("message.noirm.mangekyo.koto.controlled", mob.getDisplayName()));
    }

    /** Who {@code mob} serves right now, or null. */
    public static LivingEntity controller(Mob mob) {
        Control control = CONTROLLED.get(mob);
        return control != null && control.until() >= mob.level().getGameTime() && control.owner().isAlive() ? control.owner() : null;
    }

    private static void tickControl(Mob mob) {
        Control control = CONTROLLED.get(mob);
        if (control == null) {
            return;
        }
        if (controller(mob) == null) {
            CONTROLLED.remove(mob);
            mob.setTarget(null);
            message(control.owner(), Component.translatable("message.noirm.mangekyo.koto.fades", mob.getDisplayName()));
            return;
        }
        if (mob.tickCount % 10 != 0) {
            return;
        }
        LivingEntity owner = control.owner();
        if (control.until() == Long.MAX_VALUE && mob.getTarget() == null && mob.distanceToSqr(owner) > 100) {
            mob.getNavigation().moveTo(owner, 1.1); // at your side for good
        }
        LivingEntity current = mob.getTarget();
        if (current == null || !current.isAlive() || Crew.sameSide(owner, current)) {
            LivingEntity foe = mob.level().getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(16),
                            e -> e != mob && e.isAlive() && !Crew.sameSide(owner, e) && !(e instanceof Mob m && controller(m) == owner)
                                    && (e instanceof Enemy || (e instanceof Mob m2 && m2.getTarget() != null && Crew.sameSide(owner, m2.getTarget()))))
                    .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(mob))).orElse(null);
            mob.setTarget(foe);
        }
        if (mob.level() instanceof ServerLevel level) {
            Vfx.burst(level, Vfx.glow(0xFF2020, 0x400000, 0.25f, 0.05f, 10), mob.getEyePosition(), 1, 0.1, 0);
        }
    }

    @SubscribeEvent
    public static void changeTarget(LivingChangeTargetEvent event) {
        if (event.getEntity() instanceof Mob mob && event.getNewTarget() != null) {
            LivingEntity owner = controller(mob);
            if (owner != null && Crew.sameSide(owner, event.getNewTarget())) {
                event.setCanceled(true);
            }
        }
    }

    // ---------------------------------------------------------------- Izanagi

    /**
     * Rewrites reality for {@code duration} ticks: a death in that window doesn't happen. You're
     * back where you cast it, with the health you had then (at least 30%). The eye pays dearly.
     */
    public static void izanagi(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        arm(caster, ctx.params().duration());
        Mangekyo.addStrain(caster, MangekyoAbility.IZANAGI.strain());
        sound(caster, SoundEvents.BEACON_POWER_SELECT, 1f, 0.5f);
    }

    public static void arm(LivingEntity entity, int ticks) {
        IZANAGI.put(entity, new Armed(entity.level().getGameTime() + ticks, entity.getHealth(), entity.position()));
        if (entity.level() instanceof ServerLevel level) {
            Vfx.burst(level, Vfx.ring(0xFFFFFF, 1.6f, 20), entity.getEyePosition(), 1, 0, 0);
            Vfx.burst(level, Vfx.ring(0xD00010, 2.4f, 24), entity.position().add(0, 0.05, 0), 1, 0, 0);
        }
    }

    public static boolean isArmed(LivingEntity entity) {
        Armed armed = IZANAGI.get(entity);
        return armed != null && armed.until() >= entity.level().getGameTime();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void death(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || !isArmed(entity)) {
            return;
        }
        Armed armed = IZANAGI.remove(entity);
        event.setCanceled(true);
        Vec3 from = entity.position();
        entity.setHealth(Math.max(armed.health(), entity.getMaxHealth() * IZANAGI_MIN_HEALTH));
        entity.clearFire();
        BlackFire.douse(entity);
        entity.teleportTo(armed.pos().x, armed.pos().y, armed.pos().z);
        entity.setDeltaMovement(Vec3.ZERO);
        if (entity.level() instanceof ServerLevel level) {
            Vfx.flash(level, from.add(0, 1, 0), ILLUSION, 1.5f);
            Vfx.burst(level, Vfx.smoke(0xF0F0F0, 0.8f, 24), from.add(0, 1, 0), 12, 0.4, 0.03);
            Vfx.burst(level, Vfx.ring(0xFFFFFF, 3f, 20), armed.pos().add(0, 0.05, 0), 1, 0, 0);
        }
        sound(entity, SoundEvents.TOTEM_USE, 0.8f, 0.5f);
        message(entity, Component.translatable("message.noirm.mangekyo.izanagi.rewritten"));
        Mangekyo.addStrain(entity, IZANAGI_TRIGGER_STRAIN * com.noirm.dna.HashiramaCells.izanagiMultiplier(entity)); // the cells feed the eye
    }

    // ---------------------------------------------------------------- ticking

    @SubscribeEvent
    public static void livingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) {
            return;
        }
        if (entity instanceof Mob mob) {
            if (mob.tickCount % 40 == 7 && !CONTROLLED.containsKey(mob) && mob.getPersistentData().hasUUID(KOTO_TAG)) {
                Player owner = mob.level().getPlayerByUUID(mob.getPersistentData().getUUID(KOTO_TAG));
                if (owner != null) {
                    CONTROLLED.put(mob, new Control(owner, Long.MAX_VALUE)); // it came back into the world still rewritten
                }
            }
            if (!CONTROLLED.isEmpty()) {
                tickControl(mob);
            }
        }
        if (entity.tickCount % 4 == 0 && entity.level() instanceof ServerLevel level) {
            if (isPhased(entity)) {
                Vfx.burst(level, Vfx.glow(0xB0B0E0, 0x202040, 0.3f, 0.05f, 8), entity.position().add(0, entity.getBbHeight() / 2, 0), 3,
                        entity.getBbWidth() * 0.5, 0.01);
            }
            if (isArmed(entity)) {
                Vfx.burst(level, Vfx.glow(0xFFFFFF, 0xD00010, 0.2f, 0.05f, 10), entity.getEyePosition(), 1, 0.2, 0);
            }
        }
    }

    // ---------------------------------------------------------------- helpers

    /**
     * The eye that gives the art catches the light: a small red glint, for everyone but the caster (it would hang in their
     * own view). The price shows on the skin instead: {@code client/eyes/EyeMarks}.
     */
    public static void glint(LivingEntity caster) {
        if (caster.level() instanceof ServerLevel level) {
            Vec3 at = caster.getEyePosition().add(caster.getViewVector(1f).scale(0.32));
            for (net.minecraft.server.level.ServerPlayer seer : level.players()) {
                if (seer != caster && seer.distanceToSqr(at) < 48 * 48) {
                    level.sendParticles(seer, Vfx.glow(0xFFE0E0, 0xE00018, 0.22f, 0.02f, 7), false, at.x, at.y, at.z, 1, 0, 0, 0, 0);
                    level.sendParticles(seer, Vfx.spark(0xFF3040, 0.07f, 7), false, at.x, at.y, at.z, 3, 0.03, 0.02, 0.03, 0.05);
                }
            }
        }
    }

    /** Is {@code who} looking toward {@code at} (eye contact)? */
    static boolean facing(LivingEntity who, LivingEntity at) {
        Vec3 to = at.getEyePosition().subtract(who.getEyePosition()).normalize();
        return who.getViewVector(1f).dot(to) >= Math.cos(Math.toRadians(EYE_CONTACT_DEGREES));
    }

    /** The creature closest to the caster's line of sight, within {@code maxAngle}°. */
    public static LivingEntity lookTarget(LivingEntity caster, double range, double maxAngle) {
        Vec3 eye = caster.getEyePosition();
        Vec3 look = caster.getViewVector(1f);
        if (caster instanceof Mob mob && mob.getTarget() != null && mob.distanceTo(mob.getTarget()) <= range
                && JutsuEffects.isTarget(caster, mob.getTarget()) && mob.hasLineOfSight(mob.getTarget())) {
            return mob.getTarget(); // NPCs: whoever they're fighting
        }
        return caster.level().getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(range),
                        e -> JutsuEffects.isTarget(caster, e) && e.isAlive() && !e.isSpectator() && caster.hasLineOfSight(e)
                                && e.distanceTo(caster) <= range)
                .stream()
                .filter(e -> angle(eye, look, e) <= maxAngle + Math.toDegrees(Math.atan2(e.getBbHeight() * 0.5,
                        Math.max(0.5, eye.distanceTo(e.position().add(0, e.getBbHeight() * 0.5, 0))))))
                .min(Comparator.comparingDouble(e -> angle(eye, look, e)))
                .orElse(null);
    }

    private static double angle(Vec3 eye, Vec3 look, LivingEntity entity) {
        Vec3 to = entity.position().add(0, entity.getBbHeight() * 0.5, 0).subtract(eye).normalize();
        return Math.toDegrees(Math.acos(Mth.clamp(look.dot(to), -1, 1)));
    }

    static void sound(Entity at, SoundEvent sound, float volume, float pitch) {
        at.level().playSound(null, at.getX(), at.getY(), at.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
    }

    static void message(LivingEntity to, Component text) {
        if (to instanceof Player player) {
            player.displayClientMessage(text, true);
        }
    }

    /** Clears every lingering effect (tests). */
    public static void reset(LivingEntity entity) {
        BlackFire.douse(entity);
        MangekyoArts.reset(entity);
        PHASED.remove(entity);
        IZANAGI.remove(entity);
        if (entity instanceof Mob mob) {
            CONTROLLED.remove(mob);
        }
    }
}
