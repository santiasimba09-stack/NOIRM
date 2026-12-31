package com.noirm.weapon;

import com.noirm.Noirm;
import com.noirm.ally.Crew;
import com.noirm.clan.Nature;
import com.noirm.combat.CombatSystem;
import com.noirm.data.BodyMaps;
import com.noirm.player.ShinobiCapability;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import com.noirm.vfx.WindEarthVfx;
import com.noirm.world.Destruction;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * The great move of each famous weapon (a tap of the pour key), what the six legends do on a hit, and Samehada, which is alive: it knows whose
 * hand it is in, eats, purrs, bites whoever it doesn't like, and grows into its wielder when they are about to die.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class FamousMoves {
    public static final int RESTS = 240;
    /** Samehada: how far it trusts its hand (0 to 100), below which it bites, and the health share at which it saves its wielder. */
    public static final int BITES = 15, MERGES = 55, MERGED = 400, MERGE_AGAIN = 6000;
    public static final float NEAR_DEATH = 0.25f;
    private static final String TRUST = "NoirmTrust", MERGED_AT = "NoirmMergedAt", READY = "NoirmGreatAt", NATURE = "NoirmFanNature";

    /** Whose word-soul the rope holds (until when), and who is cursed by the seven stars. */
    private static final Map<LivingEntity, Long> DRAWN = BodyMaps.weak(), CURSED = BodyMaps.weak();

    private record Later(ServerLevel level, long at, Runnable act) {}

    private static final List<Later> LATER = new ArrayList<>();

    private FamousMoves() {}

    private static void later(ServerLevel level, int ticks, Runnable act) {
        LATER.add(new Later(level, level.getGameTime() + ticks, act));
    }

    @SubscribeEvent
    public static void run(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || LATER.isEmpty() || !(event.level instanceof ServerLevel level)) {
            return;
        }
        long now = level.getGameTime();
        List<Later> due = LATER.stream().filter(l -> l.level == level && l.at <= now).toList();
        LATER.removeAll(due);
        due.forEach(l -> l.act.run());
    }

    @SubscribeEvent
    public static void forget(net.minecraftforge.event.server.ServerStoppedEvent event) {
        LATER.clear();
    }

    // ------------------------------------------------------------------ the great move

    public static float cost(MistBladeItem.Power power) {
        return switch (power) {
            case NEEDLE, GOLDEN_ROPE, STORE, SPLIT -> 25f;
            case BLOOD_MEND, DEVOUR, BLAST, SEVEN_STAR -> 35f;
            case TWIN_THUNDER, RAIJIN, GOURD -> 45f;
            case TOTSUKA, BANANA_FAN -> 80f;
        };
    }

    public static boolean ready(LivingEntity user, ItemStack stack) {
        return stack.getTag() == null || user.level().getGameTime() >= stack.getTag().getLong(READY);
    }

    /** {@code user} calls on the weapon in their hand. False if it doesn't answer. */
    public static boolean great(LivingEntity user, ItemStack stack) {
        if (!(stack.getItem() instanceof MistBladeItem blade) || !(user.level() instanceof ServerLevel level) || !CombatSystem.canAct(user)) {
            return false;
        }
        MistBladeItem.Power power = blade.power();
        if (user instanceof ServerPlayer player) {
            if (player.isShiftKeyDown() && power == MistBladeItem.Power.BANANA_FAN) {
                Nature n = fanNature(stack);
                Nature next = FIVE[(java.util.Arrays.asList(FIVE).indexOf(n) + 1) % 5];
                stack.getOrCreateTag().putString(NATURE, next.name());
                player.displayClientMessage(Component.translatable("message.noirm.great.nature", Component.translatable("nature.noirm." + next.name().toLowerCase(java.util.Locale.ROOT))).withStyle(ChatFormatting.GOLD), true);
                return false;
            }
            if (!ready(user, stack)) {
                player.displayClientMessage(Component.translatable("message.noirm.great.rests", (stack.getTag().getLong(READY) - level.getGameTime()) / 20 + 1).withStyle(ChatFormatting.GRAY), true);
                return false;
            }
            if (power == MistBladeItem.Power.DEVOUR && trust(stack) < BITES) {
                level.playSound(null, user.blockPosition(), NoirmSounds.WEAPON_SHARK_GROWL.get(), SoundSource.PLAYERS, 1f, 0.8f);
                return false;
            }
            float cost = cost(power);
            if (!player.getAbilities().instabuild && !ShinobiCapability.get(player).map(d -> d.tryConsumeChakra(cost)).orElse(false)) {
                player.displayClientMessage(Component.translatable("message.noirm.bow.chakra").withStyle(ChatFormatting.GRAY), true);
                return false;
            }
        } else if (!ready(user, stack)) {
            return false;
        }
        stack.getOrCreateTag().putLong(READY, level.getGameTime() + (user instanceof Player p && p.getAbilities().instabuild ? 20 : RESTS));
        user.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        switch (power) {
            case BLOOD_MEND -> executioner(level, user, stack);
            case DEVOUR -> frenzy(level, user, stack);
            case TWIN_THUNDER -> thunderGate(level, user);
            case NEEDLE -> stitching(level, user);
            case SPLIT -> splitter(level, user);
            case BLAST -> unrolled(level, user);
            case STORE -> {
                stack.getOrCreateTag().putInt(MistBladeEvents.STORED, Math.max(2, MistBladeEvents.stored(stack)));
                MistBladeEvents.release(user, stack);
                wave(level, user, 9, 2.6, 0x7FD8FF, 8f, 1.2);
            }
            case RAIJIN -> thunderStep(level, user);
            case TOTSUKA -> seal(level, user);
            case SEVEN_STAR -> curse(level, user);
            case BANANA_FAN -> fiveNatures(level, user, fanNature(stack));
            case GOLDEN_ROPE -> rope(level, user);
            case GOURD -> gourd(level, user);
        }
        return true;
    }

    /** Theirs, but for a great move, not a blow. */
    private static DamageSource by(LivingEntity user) {
        // technique: everything that hurts with it goes through CombatSystem.techniqueHurt or asTechnique
        return user instanceof Player p ? user.level().damageSources().playerAttack(p) : user.level().damageSources().mobAttack(user);
    }

    private static List<LivingEntity> foes(LivingEntity user, double reach, double cone) {
        Vec3 eye = user.getEyePosition(), look = user.getLookAngle();
        return user.level().getEntitiesOfClass(LivingEntity.class, user.getBoundingBox().inflate(reach), e -> {
            if (e == user || !e.isAlive() || e.isSpectator() || Crew.sameSide(user, e)) {
                return false;
            }
            Vec3 to = e.position().add(0, e.getBbHeight() * 0.5, 0).subtract(eye);
            return to.length() <= reach + e.getBbWidth() && (cone <= -1 || to.length() < 1.6 || to.normalize().dot(look) >= cone);
        });
    }

    private static void hurt(LivingEntity user, LivingEntity target, float damage) {
        CombatSystem.asTechnique(() -> MistBladeEvents.extraHit(user, target, damage, by(user)));
    }

    private static void shove(LivingEntity target, Vec3 dir, double flat, double up) {
        target.push(dir.x * flat, up, dir.z * flat);
        target.hurtMarked = true;
    }

    private static void sound(ServerLevel level, LivingEntity at, net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at.getX(), at.getY(), at.getZ(), sound, at.getSoundSource(), volume, pitch);
    }

    /** A cut that leaves the blade and goes on for {@code reach} blocks. */
    private static void wave(ServerLevel level, LivingEntity user, double reach, double wide, int colour, float damage, double push) {
        Vec3 look = user.getLookAngle(), from = user.getEyePosition().add(0, -0.4, 0);
        java.util.Set<LivingEntity> done = new java.util.HashSet<>();
        for (int i = 1; i <= reach / 1.5; i++) {
            Vec3 at = from.add(look.scale(i * 1.5));
            later(level, i, () -> {
                WindEarthVfx.crescent(level, at, look, wide, look.scale(0.6));
                Vfx.burst(level, Vfx.glow(colour, colour, 0.35f, 0.05f, 9), at, 6, wide * 0.4, 0.05);
                Destruction.shatterFragile(level, BlockPos.containing(at), 2);
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(at, at).inflate(wide, wide * 0.8, wide), e -> e != user && e.isAlive() && !Crew.sameSide(user, e))) {
                    if (done.add(e)) {
                        hurt(user, e, damage);
                        shove(e, look, push, 0.25);
                    }
                }
            });
        }
    }

    // ------------------------------------------------------------------ the seven of the Mist

    /** Kubikiribōchō: one round cut that takes everybody around you, and drinks. */
    private static void executioner(ServerLevel level, LivingEntity user, ItemStack stack) {
        sound(level, user, NoirmSounds.WEAPON_SWING_BIG.get(), 1.4f, 0.6f);
        List<LivingEntity> hit = foes(user, 5.5, -1);
        for (LivingEntity e : hit) {
            hurt(user, e, e.getHealth() < e.getMaxHealth() * 0.3f ? 26f : 15f);
            shove(e, e.position().subtract(user.position()).multiply(1, 0, 1).normalize(), 1.1, 0.3);
            Vec3 p = e.position().add(0, e.getBbHeight() * 0.6, 0);
            for (int i = 0; i < 6; i++) {
                Vec3 q = p.lerp(user.position().add(0, 1.2, 0), i / 6.0);
                Vfx.one(level, Vfx.glow(0xC02028, 0x500810, 0.22f, 0.04f, 14 + i), q, user.position().add(0, 1.2, 0).subtract(q).scale(0.09));
            }
        }
        user.heal(Math.min(10f, 3f * hit.size()));
        stack.setDamageValue(0);
        for (int i = 0; i < 12; i++) {
            Vec3 d = new Vec3(Math.cos(i * Math.PI / 6), 0, Math.sin(i * Math.PI / 6));
            WindEarthVfx.crescent(level, user.position().add(d.scale(3.4)).add(0, 1.1, 0), d, 1.8, d.scale(0.25));
        }
        Vfx.quake(level, user.position(), 0.7f, 14);
        if (!hit.isEmpty()) {
            sound(level, user, NoirmSounds.WEAPON_CUT_DEEP.get(), 1.3f, 0.7f);
        }
    }

    /** Kiba: both fangs to the sky, and the sky answers, five times. */
    private static void thunderGate(ServerLevel level, LivingEntity user) {
        List<LivingEntity> near = foes(user, 14, 0.1);
        near.sort(Comparator.comparingDouble(e -> e.distanceToSqr(user)));
        Vfx.arcs(level, user, 6, Vfx.LIGHTNING);
        sound(level, user, SoundEvents.TRIDENT_THUNDER, 0.7f, 1.4f);
        int bolts = user.getOffhandItem().is(user.getMainHandItem().getItem()) ? 5 : 2; // one of the two swords calls little
        for (int i = 0; i < bolts; i++) {
            LivingEntity e = near.isEmpty() ? null : near.get(i % near.size());
            Vec3 look = user.getLookAngle().multiply(1, 0, 1).normalize();
            Vec3 empty = user.position().add(look.scale(3 + i * 2.2));
            later(level, 5 + i * 5, () -> {
                Vec3 at = e != null && e.isAlive() ? e.position() : new Vec3(empty.x, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, Mth.floor(empty.x), Mth.floor(empty.z)), empty.z);
                Vfx.bolt(level, at.add(level.random.nextGaussian() * 2, 18, level.random.nextGaussian() * 2), at, 0xCFE8FF, 0.32f, 8, 4);
                Vfx.discharge(level, at.add(0, 0.4, 0), 2.6f, 5, Vfx.LIGHTNING);
                Vfx.flash(level, at.add(0, 1, 0), Vfx.palette(Nature.LIGHTNING), 1.6f);
                Vfx.quake(level, at, 0.35f, 12);
                level.playSound(null, at.x, at.y, at.z, SoundEvents.LIGHTNING_BOLT_IMPACT, user.getSoundSource(), 1.2f, 1.3f);
                for (LivingEntity x : level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(at, at).inflate(2.2, 3, 2.2), x -> x != user && x.isAlive() && !Crew.sameSide(user, x))) {
                    MistBladeEvents.extraHit(user, x, 7f, level.damageSources().lightningBolt());
                    CombatSystem.stun(x, 12);
                }
            });
        }
    }

    /** Nuibari: a thrust that threads everyone in its way on one wire, then pulls it tight. */
    private static void stitching(ServerLevel level, LivingEntity user) {
        Vec3 from = user.getEyePosition().add(0, -0.3, 0), look = user.getLookAngle(), to = from.add(look.scale(16));
        List<LivingEntity> sewn = new ArrayList<>();
        for (LivingEntity e : foes(user, 16, 0.2)) {
            if (e.getBoundingBox().inflate(0.7).clip(from, to).isPresent()) {
                sewn.add(e);
            }
        }
        sound(level, user, NoirmSounds.WEAPON_STAB.get(), 1.2f, 1.4f);
        Vfx.line(level, from, to, Vfx.NEUTRAL, 0.05f);
        for (LivingEntity e : sewn) {
            hurt(user, e, 9f);
            CombatSystem.stun(e, 34);
        }
        later(level, 12, () -> {
            Vec3 knot = user.position().add(look.multiply(1, 0, 1).normalize().scale(2.6));
            for (LivingEntity e : sewn) {
                if (e.isAlive()) {
                    Vec3 in = knot.subtract(e.position());
                    e.setDeltaMovement(in.x * 0.24, 0.28, in.z * 0.24);
                    e.hurtMarked = true;
                    CombatSystem.stun(e, 30);
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 4, false, false), user);
                    Vfx.line(level, user.position().add(0, 1.1, 0), e.position().add(0, e.getBbHeight() * 0.6, 0), Vfx.NEUTRAL, 0.04f);
                    hurt(user, e, 5f);
                }
            }
            sound(level, user, NoirmSounds.WEAPON_SWING_CHAIN.get(), 1f, 1.7f);
        });
    }

    /** Kabutowari: the axe is set, the hammer falls on it. No guard and no helmet hold. */
    private static void splitter(ServerLevel level, LivingEntity user) {
        Vec3 look = user.getLookAngle().multiply(1, 0, 1).normalize(), at = user.position().add(look.scale(2.4));
        sound(level, user, NoirmSounds.WEAPON_SWING_BIG.get(), 1.2f, 0.7f);
        later(level, 6, () -> {
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(at, at).inflate(3, 2.5, 3), e -> e != user && e.isAlive() && !Crew.sameSide(user, e))) {
                CombatSystem.addPostureDamage(e, 90f);
                hurt(user, e, 14f);
                CombatSystem.stun(e, 24);
                for (net.minecraft.world.entity.EquipmentSlot slot : com.noirm.wear.Wearables.ARMOUR) {
                    ItemStack worn = e.getItemBySlot(slot);
                    if (worn.isDamageableItem()) {
                        worn.hurtAndBreak(Math.max(8, worn.getMaxDamage() / 8), e, x -> x.broadcastBreakEvent(slot));
                    }
                }
            }
            Vfx.shockwave(level, at, new Vfx.Palette(0xFFFFFF, 0xE8D8A8, 0x6B5A44, 0xFFFFFF), 4f);
            WindEarthVfx.groundBurst(level, at, 3f);
            Vfx.quake(level, at, 1f, 18);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.ANVIL_LAND, user.getSoundSource(), 1f, 0.55f);
            level.playSound(null, at.x, at.y, at.z, NoirmSounds.WEAPON_HIT_BIG.get(), user.getSoundSource(), 1.4f, 0.8f);
        });
    }

    /** Shibuki: the whole scroll unrolls along the ground and goes off from one end to the other. */
    private static void unrolled(ServerLevel level, LivingEntity user) {
        Vec3 look = user.getLookAngle().multiply(1, 0, 1).normalize();
        for (int i = 0; i < 7; i++) {
            Vec3 at = user.position().add(look.scale(3 + i * 1.8)).add(0, 0.6, 0);
            for (int k = 0; k < 4; k++) {
                Vfx.one(level, Vfx.glow(0xFFF2D0, 0xE05020, 0.3f, 0.1f, 8 + i * 3), at.add(level.random.nextGaussian() * 0.4, -0.4, level.random.nextGaussian() * 0.4), Vec3.ZERO);
            }
            later(level, 8 + i * 3, () -> {
                level.explode(user, level.damageSources().explosion(user, user), null, at.x, at.y, at.z, 2f, false, net.minecraft.world.level.Level.ExplosionInteraction.NONE);
                Vfx.explosion(level, at, Vfx.palette(Nature.FIRE), 2.2f);
            });
        }
        sound(level, user, SoundEvents.TNT_PRIMED, 1f, 1.4f);
    }

    // ------------------------------------------------------------------ Samehada

    public static int trust(ItemStack stack) {
        return stack.getTag() == null || !stack.getTag().contains(TRUST) ? 30 : stack.getTag().getInt(TRUST);
    }

    static void trust(ItemStack stack, int by) {
        stack.getOrCreateTag().putInt(TRUST, Mth.clamp(trust(stack) + by, 0, 100));
    }

    /** It ate: the more it eats in your hand, the more it is yours. */
    static void ate(LivingEntity wielder, ItemStack stack) {
        ServerLevel level = (ServerLevel) wielder.level();
        if (wielder.getRandom().nextInt(4) == 0) {
            trust(stack, 1);
            sound(level, wielder, NoirmSounds.WEAPON_SHARK_EAT.get(), 0.7f, 0.9f + wielder.getRandom().nextFloat() * 0.2f);
        }
    }

    /** All its scales out at once: it shaves everyone around and swallows their chakra. */
    private static void frenzy(ServerLevel level, LivingEntity user, ItemStack stack) {
        sound(level, user, NoirmSounds.WEAPON_SHARK_GROWL.get(), 1.4f, 0.8f);
        for (int turn = 0; turn < 3; turn++) {
            int t = turn;
            later(level, 3 + turn * 6, () -> {
                int fed = 0;
                for (LivingEntity e : foes(user, 5, -1)) {
                    hurt(user, e, 6f);
                    if (e instanceof Player p) {
                        ShinobiCapability.get(p).ifPresent(d -> d.setChakra(Math.max(0, d.getChakra() - 18f)));
                    } else {
                        CombatSystem.addPostureDamage(e, 18f);
                    }
                    Vec3 from = e.position().add(0, 1, 0), to = user.position().add(0, 1.2, 0);
                    for (int i = 0; i < 7; i++) {
                        Vfx.one(level, Vfx.glow(0x8FD0FF, 0x3050D0, 0.3f, 0.05f, 16), from.offsetRandom(level.random, 0.8f), to.subtract(from).scale(0.07));
                    }
                    fed++;
                }
                if (fed > 0) {
                    int n = fed;
                    user.heal(1.5f * n);
                    if (user instanceof Player p) {
                        ShinobiCapability.get(p).ifPresent(d -> d.setChakra(Math.min(d.getMaxChakra(), d.getChakra() + 15f * n)));
                    }
                    ate(user, stack);
                }
                for (int i = 0; i < 10; i++) {
                    double a = i * Math.PI / 5 + t * 0.6;
                    Vec3 d = new Vec3(Math.cos(a), 0.15, Math.sin(a));
                    Vfx.one(level, Vfx.shard(0x54658F, 0.5f, 12), user.position().add(d.scale(1.4)).add(0, 1.1, 0), d.scale(0.4));
                }
                sound(level, user, NoirmSounds.WEAPON_SWING_BIG.get(), 1f, 1f);
            });
        }
    }

    /** It lives in somebody's hand: it purrs for who feeds it and bites who it doesn't want. */
    @SubscribeEvent
    public static void sharkskinLives(LivingEvent.LivingTickEvent event) {
        LivingEntity wielder = event.getEntity();
        if (wielder.tickCount % 20 != 0 || !(wielder.level() instanceof ServerLevel level) || !(wielder.getMainHandItem().getItem() instanceof MistBladeItem blade)
                || blade.power() != MistBladeItem.Power.DEVOUR) {
            return;
        }
        ItemStack stack = wielder.getMainHandItem();
        long now = level.getGameTime();
        if (wielder instanceof Player player && !player.getAbilities().instabuild) {
            String owner = stack.getOrCreateTag().getString("NoirmHand");
            String me = player.getStringUUID();
            if (!owner.equals(me)) { // another hand: it starts over
                stack.getTag().putString("NoirmHand", me);
                stack.getTag().putInt(TRUST, 8);
                player.displayClientMessage(Component.translatable("message.noirm.shark.stranger").withStyle(ChatFormatting.DARK_AQUA), false);
                sound(level, player, NoirmSounds.WEAPON_SHARK_GROWL.get(), 1f, 1f);
            }
            if (player.tickCount % 200 == 0) { // it feeds on you a little; that is how you meet
                float taken = 6f;
                if (ShinobiCapability.get(player).map(d -> d.tryConsumeChakra(taken)).orElse(false)) {
                    trust(stack, 1);
                }
            }
            if (trust(stack) < BITES && player.getRandom().nextInt(14) == 0) {
                player.hurt(level.damageSources().thorns(player), 2f);
                sound(level, player, NoirmSounds.WEAPON_SHARK_GROWL.get(), 0.9f, 1.15f);
                Vec3 out = player.getLookAngle().multiply(1, 0, 1).normalize().scale(0.3);
                net.minecraft.world.entity.item.ItemEntity jumps = new net.minecraft.world.entity.item.ItemEntity(level, player.getX(), player.getY() + 1, player.getZ(), stack.copy(), out.x, 0.25, out.z);
                jumps.setPickUpDelay(30);
                level.addFreshEntity(jumps);
                stack.setCount(0);
                player.displayClientMessage(Component.translatable("message.noirm.shark.bites").withStyle(ChatFormatting.DARK_AQUA), true);
                return;
            }
        }
        if (trust(stack) >= MERGES && wielder.getRandom().nextInt(30) == 0) {
            sound(level, wielder, NoirmSounds.WEAPON_SHARK_PURR.get(), 0.6f, 1f);
        }
        if (wielder.getHealth() < wielder.getMaxHealth() * NEAR_DEATH && wielder.isAlive() && (trust(stack) >= MERGES || !(wielder instanceof Player))
                && (!stack.getOrCreateTag().contains(MERGED_AT) || now - stack.getTag().getLong(MERGED_AT) > MERGE_AGAIN)) {
            merge(level, wielder, stack);
        }
    }

    /** Almost dead: it grows into the arm that fed it. Skin like a shark's, and all it ever ate comes back. */
    static void merge(ServerLevel level, LivingEntity wielder, ItemStack stack) {
        stack.getOrCreateTag().putLong(MERGED_AT, level.getGameTime());
        wielder.heal(wielder.getMaxHealth() * 0.3f);
        wielder.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, MERGED, 1, false, true));
        wielder.addEffect(new MobEffectInstance(MobEffects.REGENERATION, MERGED / 2, 1, false, true));
        wielder.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, MERGED, 1, false, true));
        wielder.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, MERGED, 0, false, true));
        wielder.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, MERGED, 0, false, true));
        if (wielder instanceof Player p) {
            ShinobiCapability.get(p).ifPresent(d -> d.setChakra(Math.min(d.getMaxChakra(), d.getChakra() + d.getMaxChakra() * 0.5f)));
            p.displayClientMessage(Component.translatable("message.noirm.shark.merged").withStyle(ChatFormatting.DARK_AQUA), false);
        }
        for (int i = 0; i < 40; i++) {
            double a = i * 0.7;
            Vec3 at = wielder.position().add(Math.cos(a) * 1.2, i * 0.05, Math.sin(a) * 1.2);
            Vfx.one(level, Vfx.glow(0x6FA8E0, 0x24386C, 0.45f, 0.1f, 18), at, wielder.position().add(0, 1.1, 0).subtract(at).scale(0.09));
        }
        Vfx.shockwave(level, wielder.position(), new Vfx.Palette(0xFFFFFF, 0x7FB4E8, 0x24386C, 0xFFFFFF), 3.5f);
        sound(level, wielder, NoirmSounds.WEAPON_SHARK_GROWL.get(), 1.6f, 0.6f);
    }

    // ------------------------------------------------------------------ the legends

    /** What a legend does on every hit. */
    static void touch(LivingEntity user, LivingEntity target, MistBladeItem.Power power, Vec3 chest) {
        ServerLevel level = (ServerLevel) user.level();
        long now = level.getGameTime();
        switch (power) {
            case RAIJIN -> {
                CombatSystem.stun(target, 6);
                CombatSystem.addPostureDamage(target, 12f);
                Vfx.discharge(level, chest, 0.9f, 3, 0xFFE98A);
            }
            case TOTSUKA -> Vfx.burst(level, Vfx.glow(0xFFB060, 0xE04010, 0.3f, 0.05f, 12), chest, 8, 0.3, 0.05);
            case GOLDEN_ROPE -> draw(level, user, target, 200);
            case SEVEN_STAR -> {
                if (DRAWN.getOrDefault(target, 0L) > now) {
                    CURSED.put(target, now + 300);
                    target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 120, 1, false, false), user);
                    hurt(user, target, 5f);
                    Vfx.burst(level, Vfx.spark(0xB8C8FF, 0.25f, 14), chest, 14, 0.5, 0.15);
                    sound(level, target, SoundEvents.ENCHANTMENT_TABLE_USE, 1f, 0.6f);
                }
            }
            case BANANA_FAN -> shove(target, user.getLookAngle().multiply(1, 0, 1).normalize(), 0.5, 0.1);
            default -> { }
        }
    }

    private static void draw(ServerLevel level, LivingEntity user, LivingEntity target, int ticks) {
        DRAWN.put(target, level.getGameTime() + ticks);
        for (int i = 0; i < 14; i++) {
            double a = i * 0.9;
            Vfx.one(level, Vfx.glow(0xFFE890, 0xC08020, 0.22f, 0.05f, 22), target.position().add(Math.cos(a) * 0.6, 0.6 + i * 0.09, Math.sin(a) * 0.6), new Vec3(0, 0.05, 0));
        }
        if (user instanceof Player p) {
            p.displayClientMessage(Component.translatable("message.noirm.great.drawn", target.getDisplayName()).withStyle(ChatFormatting.GOLD), true);
        }
    }

    /** The Raijin sword: you are at the end of the cut before the thunder is. */
    private static void thunderStep(ServerLevel level, LivingEntity user) {
        Vec3 look = user.getLookAngle().multiply(1, 0, 1).normalize(), from = user.position();
        Vec3 to = from;
        for (double d = 0.5; d <= 11; d += 0.5) {
            Vec3 next = from.add(look.scale(d));
            if (!level.noCollision(user, user.getDimensions(user.getPose()).makeBoundingBox(next))) {
                break;
            }
            to = next;
        }
        Vec3 end = to;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(from, end).inflate(1.8, 2, 1.8), e -> e != user && e.isAlive() && !Crew.sameSide(user, e))) {
            if (e.getBoundingBox().inflate(1.3).clip(from.add(0, 1, 0), end.add(0, 1, 0)).isPresent()) {
                later(level, 4, () -> {
                    MistBladeEvents.extraHit(user, e, 13f, level.damageSources().lightningBolt());
                    CombatSystem.stun(e, 20);
                    Vfx.discharge(level, e.position().add(0, 1, 0), 1.8f, 6, 0xFFE98A);
                });
            }
        }
        user.teleportTo(end.x, end.y, end.z);
        user.fallDistance = 0;
        for (int i = 0; i < 3; i++) {
            Vfx.bolt(level, from.add(0, 0.6 + i * 0.4, 0), end.add(0, 0.6 + i * 0.4, 0), 0xFFE98A, 0.12f, 8, 3);
        }
        Vfx.flash(level, end.add(0, 1, 0), Vfx.palette(Nature.LIGHTNING), 1.5f);
        sound(level, user, SoundEvents.TRIDENT_THUNDER, 0.8f, 1.6f);
    }

    /** Totsuka: a thrust nine blocks long. Whoever it finds half beaten is drawn into the jar for good. */
    private static void seal(ServerLevel level, LivingEntity user) {
        Vec3 from = user.getEyePosition().add(0, -0.3, 0), look = user.getLookAngle(), to = from.add(look.scale(10));
        sound(level, user, NoirmSounds.WEAPON_DRAW_BIG.get(), 1.2f, 0.6f);
        for (int i = 0; i < 26; i++) {
            Vfx.one(level, Vfx.glow(0xFFC878, 0xE04010, 0.5f, 0.12f, 14), from.add(look.scale(i * 0.4)), look.scale(0.05));
        }
        for (LivingEntity e : foes(user, 11, 0.2)) {
            if (e.getBoundingBox().inflate(0.5).clip(from, to).isEmpty()) {
                continue;
            }
            hurt(user, e, 20f);
            boolean taken = e.isAlive() && e.getHealth() <= Math.max(12f, e.getMaxHealth() * 0.3f) && e.getMaxHealth() < 400;
            CombatSystem.stun(e, 40);
            for (int i = 0; i < 30; i++) {
                Vec3 at = e.position().add(0, e.getBbHeight() * level.random.nextDouble(), 0).offsetRandom(level.random, 1.2f);
                Vfx.one(level, Vfx.glow(0xFFD8A0, 0x801808, 0.4f, 0.05f, 22), at, from.subtract(at).scale(0.045));
            }
            if (taken) {
                later(level, 16, () -> {
                    if (e.isAlive()) {
                        CombatSystem.techniqueHurt(e, by(user), Float.MAX_VALUE);
                        sound(level, user, SoundEvents.BOTTLE_FILL_DRAGONBREATH, 1.2f, 0.6f);
                    }
                });
            }
        }
    }

    private static void rope(ServerLevel level, LivingEntity user) {
        sound(level, user, NoirmSounds.WEAPON_SWING_CHAIN.get(), 1.1f, 0.9f);
        for (LivingEntity e : foes(user, 9, 0.6)) {
            Vfx.line(level, user.position().add(0, 1.1, 0), e.position().add(0, e.getBbHeight() * 0.6, 0), new Vfx.Palette(0xFFF6C8, 0xF0C040, 0x805010, 0xFFFFFF), 0.09f);
            draw(level, user, e, 400);
            CombatSystem.stun(e, 40);
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 5, false, false), user);
        }
    }

    private static void curse(ServerLevel level, LivingEntity user) {
        wave(level, user, 10, 1.8, 0xB8C8FF, 9f, 0.6);
        for (LivingEntity e : foes(user, 10, 0.7)) {
            if (DRAWN.getOrDefault(e, 0L) > level.getGameTime()) {
                CURSED.put(e, level.getGameTime() + 400);
                for (int i = 0; i < 7; i++) {
                    double a = i * Math.PI * 2 / 7;
                    Vfx.one(level, Vfx.spark(0xE8EEFF, 0.5f, 26), e.position().add(Math.cos(a) * 1.4, 1.2, Math.sin(a) * 1.4), Vec3.ZERO);
                }
            }
        }
        sound(level, user, NoirmSounds.WEAPON_CUT.get(), 1f, 0.7f);
    }

    /** The gourd opens: whoever is cursed goes in; everybody else feels the pull. */
    private static void gourd(ServerLevel level, LivingEntity user) {
        sound(level, user, SoundEvents.CONDUIT_ACTIVATE, 1f, 0.6f);
        List<LivingEntity> all = foes(user, 12, 0.5);
        for (int t = 0; t < 16; t += 2) {
            later(level, t, () -> {
                Vec3 mouth = user.getEyePosition().add(user.getLookAngle().scale(0.9)).add(0, -0.4, 0);
                for (LivingEntity e : all) {
                    if (e.isAlive()) {
                        Vec3 in = mouth.subtract(e.position().add(0, e.getBbHeight() * 0.5, 0));
                        e.setDeltaMovement(in.normalize().scale(Math.min(0.55, in.length() * 0.12)).add(0, 0.06, 0));
                        e.hurtMarked = true;
                        Vfx.one(level, Vfx.glow(0xFF8070, 0x701010, 0.4f, 0.05f, 12), e.position().add(0, 1, 0).offsetRandom(level.random, 1f), in.scale(0.08));
                    }
                }
            });
        }
        later(level, 17, () -> {
            for (LivingEntity e : all) {
                if (!e.isAlive()) {
                    continue;
                }
                boolean cursed = CURSED.getOrDefault(e, 0L) > level.getGameTime();
                if (cursed && e.getMaxHealth() < 400 && e.getHealth() <= Math.max(20f, e.getMaxHealth() * 0.6f)) {
                    CombatSystem.techniqueHurt(e, by(user), Float.MAX_VALUE);
                    Vfx.gather(level, user.getEyePosition().add(user.getLookAngle()), new Vfx.Palette(0xFFFFFF, 0xFF6050, 0x601010, 0xFFFFFF), 2.5f, 26);
                    sound(level, user, SoundEvents.BOTTLE_FILL_DRAGONBREATH, 1.3f, 0.5f);
                } else {
                    hurt(user, e, cursed ? 18f : 7f);
                    CombatSystem.stun(e, 20);
                }
            }
        });
    }

    private static final Nature[] FIVE = {Nature.FIRE, Nature.WIND, Nature.LIGHTNING, Nature.WATER, Nature.EARTH};

    public static Nature fanNature(ItemStack stack) {
        try {
            return stack.getTag() == null || !stack.getTag().contains(NATURE) ? Nature.FIRE : Nature.valueOf(stack.getTag().getString(NATURE));
        } catch (IllegalArgumentException e) {
            return Nature.FIRE;
        }
    }

    /** The Banana Palm Fan: one sweep of one nature, as big as a jutsu of the old ones. */
    private static void fiveNatures(ServerLevel level, LivingEntity user, Nature nature) {
        Vec3 look = user.getLookAngle(), from = user.getEyePosition().add(0, -0.2, 0);
        Vfx.Palette palette = Vfx.palette(nature);
        sound(level, user, NoirmSounds.WEAPON_FAN_GUST.get(), 1.6f, 0.6f);
        for (int i = 0; i < 6; i++) {
            later(level, i * 2, () -> Vfx.cone(level, from, look, 14, palette, 2.2f));
        }
        for (LivingEntity e : foes(user, 14, 0.55)) {
            later(level, 3 + (int) (e.distanceTo(user) / 2), () -> {
                if (!e.isAlive()) {
                    return;
                }
                hurt(user, e, 18f);
                Vfx.hit(level, e.position().add(0, 1, 0), palette, true);
                switch (nature) {
                    case FIRE -> e.setSecondsOnFire(8);
                    case WIND -> shove(e, look, 2.6, 0.7);
                    case LIGHTNING -> CombatSystem.stun(e, 40);
                    case WATER -> {
                        shove(e, look, 1.4, 0.3);
                        e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 120, 2, false, false), user);
                    }
                    default -> {
                        CombatSystem.addPostureDamage(e, 80f);
                        shove(e, look, 0.4, 0.9);
                    }
                }
            });
        }
        if (nature == Nature.EARTH) {
            for (int i = 1; i < 6; i++) {
                Vec3 at = user.position().add(look.multiply(1, 0, 1).normalize().scale(i * 2.3));
                later(level, i * 2, () -> WindEarthVfx.groundBurst(level, at, 1.8f));
            }
        }
        Vfx.quake(level, user.position(), 0.6f, 20);
    }

    /** Whoever logs in with a cursed body starts clean. */
    @SubscribeEvent
    public static void clean(PlayerEvent.PlayerLoggedInEvent event) {
        DRAWN.remove(event.getEntity());
        CURSED.remove(event.getEntity());
    }
}
