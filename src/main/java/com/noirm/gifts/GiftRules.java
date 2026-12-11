package com.noirm.gifts;

import com.noirm.Noirm;
import com.noirm.clan.Nature;
import com.noirm.entity.SparringNinja;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.traits.HitNature;
import com.noirm.traits.Perk;
import com.noirm.traits.Perks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The rule gifts (docs/WAVE_UNIQUE_RUNS.md, wave 3): gifts that change a rule, not a number. The five rods, Beast
 * Tongue, Night-born and Sun-born, Photographic Memory, Blind, and the rule flaws (Afraid of Water, Can't Swim,
 * Hemophobia). Chakra Leak is only numbers (chakra regen and the chakra beacon), so it lives in its JSON.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class GiftRules {
    /** A rod catches a hit of its nature this often and throws it back; the rest lands this much harder. */
    public static final float ROD_CATCH = 0.35f, ROD_TAKEN = 1.3f, ROD_CATCH_MAX = 0.7f;
    /** Night-born by night and Sun-born by day: damage and chakra regen ×{@link #TIME_STRONG}; the other half ×{@link #TIME_WEAK}. */
    public static final float TIME_STRONG = 1.15f, TIME_WEAK = 0.9f;
    /** Photographic Memory learns a jutsu after this many watches (the Sharingan copies at once). */
    public static final int WATCHES_TO_LEARN = 3;
    public static final double WATCH_RANGE = 16;
    /** A cast counts once per watcher per this many ticks (a long cast is one watch). */
    public static final long WATCH_COOLDOWN_TICKS = 60L;
    /** Hemophobia: a physical hit of at least this much may freeze you this often, then not again for a while. */
    public static final float HEMO_MIN_DAMAGE = 3f, HEMO_CHANCE = 0.35f;
    public static final int HEMO_FREEZE_TICKS = 40;
    public static final long HEMO_COOLDOWN_TICKS = 200L;
    /** Beast Tongue: how far an animal notices danger. */
    public static final double BEAST_DANGER_RANGE = 32;

    /** Tests: force the rod and hemophobia rolls (below 0 = roll for real). */
    public static float forceRodRoll = -1f, forceHemoRoll = -1f;

    private static final Map<LivingEntity, Long> LAST_HEMO = new WeakHashMap<>();
    private static final Map<Player, Long> LAST_WATCH = new WeakHashMap<>();
    /** Set while a rod throws a hit back, so two rods never bounce it forever. */
    private static boolean throwing;

    private GiftRules() {}

    // ---------------------------------------------------------------- the rods

    /** The rod perk for a nature, or null (Yin and Yang have none). */
    public static Perk rod(Nature nature) {
        return switch (nature) {
            case FIRE -> Perk.ROD_FIRE;
            case WIND -> Perk.ROD_WIND;
            case LIGHTNING -> Perk.ROD_LIGHTNING;
            case EARTH -> Perk.ROD_EARTH;
            case WATER -> Perk.ROD_WATER;
            default -> null;
        };
    }

    /** The basic nature whose rod {@code victim} carries that answers a hit of {@code hit} (fusions count for each part), or null. */
    public static Nature rodFor(LivingEntity victim, Nature hit) {
        if (hit == null) {
            return null;
        }
        for (Nature base : Nature.BASIC) {
            Perk perk = rod(base);
            if ((hit == base || hit.components().contains(base)) && Perks.has(victim, perk)) {
                return base;
            }
        }
        return null;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void attacked(LivingAttackEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide() || throwing) {
            return;
        }
        Nature base = rodFor(victim, HitNature.of(event.getSource()));
        if (base == null) {
            return;
        }
        float roll = forceRodRoll >= 0f ? forceRodRoll : victim.getRandom().nextFloat();
        if (roll < rodCatch(victim, base)) {
            event.setCanceled(true);
            catchAndThrow(victim, event.getSource(), event.getAmount(), base);
        }
    }

    /** The chance a rod catches a hit: {@link #ROD_CATCH}, more at higher tiers (wave 5), at most {@link #ROD_CATCH_MAX}. */
    public static float rodCatch(LivingEntity victim, Nature base) {
        return Math.min(ROD_CATCH_MAX, ROD_CATCH * Math.max(1f, Perks.get(victim, rod(base))));
    }

    /** Photographic Memory: watches needed, fewer at higher tiers (3; 2 from tier III; 1 at V). */
    public static int watchesToLearn(LivingEntity watcher) {
        float a = Perks.get(watcher, Perk.PHOTOGRAPHIC_MEMORY);
        return a >= com.noirm.gifts.GiftGrowth.scale(5) - 0.001f ? 1 : a >= com.noirm.gifts.GiftGrowth.scale(3) - 0.001f ? 2 : WATCHES_TO_LEARN;
    }

    /** The rod catches the hit and sends it back at whoever made it. Public for tests. */
    public static void catchAndThrow(LivingEntity victim, DamageSource source, float amount, Nature nature) {
        Entity from = source.getEntity();
        Level level = victim.level();
        int color = nature.color();
        Vector3f rgb = new Vector3f((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f);
        if (level instanceof ServerLevel server) {
            Vec3 at = victim.position().add(0, victim.getBbHeight() * 0.6, 0);
            server.sendParticles(new DustParticleOptions(rgb, 1.6f), at.x, at.y, at.z, 24, 0.4, 0.5, 0.4, 0.02);
            if (from instanceof LivingEntity target && target != victim) {
                Vec3 to = target.position().add(0, target.getBbHeight() * 0.6, 0);
                Vec3 step = to.subtract(at);
                int n = (int) Math.min(40, Math.max(6, step.length() * 3));
                for (int i = 0; i <= n; i++) {
                    Vec3 p = at.add(step.scale(i / (double) n));
                    server.sendParticles(new DustParticleOptions(rgb, 1.2f), p.x, p.y, p.z, 1, 0.05, 0.05, 0.05, 0);
                }
            }
        }
        level.playSound(null, victim.getX(), victim.getY(), victim.getZ(), SoundEvents.TRIDENT_RETURN, SoundSource.PLAYERS, 1f, 1.2f);
        if (victim instanceof Player player) {
            player.displayClientMessage(Component.translatable("gift.noirm.rod.caught", Component.translatable(nature.translationKey()))
                    .withStyle(s -> s.withColor(color)), true);
        }
        if (from instanceof LivingEntity target && target != victim && target.isAlive()) {
            throwing = true;
            try {
                target.invulnerableTime = 0;
                target.hurt(victim.damageSources().indirectMagic(victim, victim), amount);
            } finally {
                throwing = false;
            }
        }
    }

    // ---------------------------------------------------------------- damage: rods, night and day

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void hurt(LivingHurtEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) {
            return;
        }
        float amount = event.getAmount();
        if (!throwing && rodFor(victim, HitNature.of(event.getSource())) != null) {
            amount *= ROD_TAKEN; // the rod draws that nature in: what it doesn't catch, lands harder
        }
        if (event.getSource().getEntity() instanceof LivingEntity attacker && attacker != victim) {
            amount *= timeFactor(attacker);
        }
        if (amount != event.getAmount()) {
            event.setAmount(amount);
        }
    }

    /** Night-born and Sun-born: the damage and regen factor for {@code entity} right now (1 for everyone else). */
    public static float timeFactor(LivingEntity entity) {
        Map<Perk, Float> t = Perks.totals(entity);
        boolean night = t.getOrDefault(Perk.NIGHT_BORN, 0f) > 0f, sun = t.getOrDefault(Perk.SUN_BORN, 0f) > 0f;
        if (night == sun || entity.level().dimensionType().hasFixedTime()) {
            return 1f; // neither, both (they cancel out), or a world without days
        }
        boolean isNight = isNight(entity.level());
        return night == isNight ? TIME_STRONG : TIME_WEAK;
    }

    /** The regen factor (players' chakra regen reads it through {@code TalentData.timeFactor}). */
    static float regenFactor(Player player) {
        return timeFactor(player);
    }

    public static boolean isNight(Level level) {
        long time = level.getDayTime() % 24000L;
        return time >= 13000L && time < 23000L;
    }

    // ---------------------------------------------------------------- water and blood

    /** Every second for a player: Afraid of Water and Can't Swim. Public for tests. */
    public static void tick(Player player, ShinobiData data) {
        Map<Perk, Float> t = Perks.totals(data);
        boolean fear = t.getOrDefault(Perk.WATER_FEAR, 0f) > 0f, cantSwim = t.getOrDefault(Perk.CANT_SWIM, 0f) > 0f;
        if (!fear && !cantSwim) {
            return;
        }
        boolean in = inWater(player);
        if (fear && in) {
            player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 0, false, false, true));
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0, false, false, true));
            if (player.tickCount % 200 < 20) {
                player.displayClientMessage(Component.translatable("gift.noirm.water_fear").withStyle(ChatFormatting.DARK_AQUA), true);
            }
        }
        if (cantSwim && underWater(player)) {
            // Twice the air lost (vanilla takes 1 a tick; this adds 20 a second) and you sink.
            player.setAirSupply(Math.max(-19, player.getAirSupply() - 20));
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1, false, false, true));
            Vec3 dm = player.getDeltaMovement();
            if (dm.y > -0.1) {
                player.setDeltaMovement(dm.x * 0.6, -0.15, dm.z * 0.6);
                player.hurtMarked = true;
            }
            if (player.tickCount % 200 < 20) {
                player.displayClientMessage(Component.translatable("gift.noirm.cant_swim").withStyle(ChatFormatting.BLUE), true);
            }
        }
    }

    /** Standing in water (feet or body), read from the blocks so it works for test players too. */
    public static boolean inWater(LivingEntity entity) {
        BlockPos feet = BlockPos.containing(entity.getX(), entity.getY() + 0.1, entity.getZ());
        return entity.level().getFluidState(feet).is(FluidTags.WATER) || entity.isInWater();
    }

    /** Head under water. */
    public static boolean underWater(LivingEntity entity) {
        BlockPos eyes = BlockPos.containing(entity.getX(), entity.getEyeY(), entity.getZ());
        return entity.level().getFluidState(eyes).is(FluidTags.WATER);
    }

    @SubscribeEvent
    public static void damaged(LivingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide() || !Perks.has(victim, Perk.HEMOPHOBIA)) {
            return;
        }
        hemophobia(victim, event.getSource(), event.getAmount());
    }

    /** Hemophobia: a heavy physical hit may freeze you. Returns whether it did. Public for tests. */
    public static boolean hemophobia(LivingEntity victim, DamageSource source, float amount) {
        if (amount < HEMO_MIN_DAMAGE || !physical(source)) {
            return false;
        }
        long now = victim.level().getGameTime();
        Long last = LAST_HEMO.get(victim);
        if (last != null && now - last < HEMO_COOLDOWN_TICKS && now >= last) {
            return false;
        }
        float roll = forceHemoRoll >= 0f ? forceHemoRoll : victim.getRandom().nextFloat();
        if (roll >= HEMO_CHANCE) {
            return false;
        }
        LAST_HEMO.put(victim, now);
        victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, HEMO_FREEZE_TICKS, 3, false, false, true));
        victim.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, HEMO_FREEZE_TICKS, 1, false, false, true));
        com.noirm.combat.CombatSystem.stun(victim, HEMO_FREEZE_TICKS / 2);
        if (victim instanceof Player player) {
            player.displayClientMessage(Component.translatable("gift.noirm.hemophobia").withStyle(ChatFormatting.DARK_RED), true);
        }
        if (victim.level() instanceof ServerLevel server) {
            server.sendParticles(new DustParticleOptions(new Vector3f(0.6f, 0f, 0f), 1f), victim.getX(), victim.getY() + victim.getBbHeight() * 0.7,
                    victim.getZ(), 8, 0.3, 0.3, 0.3, 0);
        }
        return true;
    }

    public static void forgetHemophobia(LivingEntity entity) {
        LAST_HEMO.remove(entity);
    }

    private static boolean physical(DamageSource source) {
        return source.getEntity() != null && !source.is(DamageTypeTags.IS_FIRE) && !source.is(DamageTypeTags.WITCH_RESISTANT_TO)
                && !source.is(DamageTypeTags.IS_FALL) && !source.is(DamageTypeTags.IS_EXPLOSION);
    }

    // ---------------------------------------------------------------- Blind

    /** Blind: eye genjutsu (the Sharingan's genjutsu, Tsukuyomi) can't catch {@code target}. */
    public static boolean blindTo(LivingEntity target) {
        return Perks.has(target, Perk.BLIND);
    }

    /** What the caster reads when their eye genjutsu meets a blind target. */
    public static Component blindMessage(LivingEntity target) {
        return Component.translatable("gift.noirm.blind.immune", target.getDisplayName());
    }

    // ---------------------------------------------------------------- Photographic Memory

    /** JutsuCaster: a jutsu was cast. Anyone with Photographic Memory watching counts it. */
    public static void onJutsuCast(LivingEntity caster, ResourceLocation id) {
        List<Player> watchers = caster.level().getEntitiesOfClass(Player.class, caster.getBoundingBox().inflate(WATCH_RANGE), p -> p != caster);
        for (Player watcher : watchers) {
            watched(watcher, caster, id);
        }
    }

    /** Whether Photographic Memory can learn this jutsu: ordinary ones only (no clan secrets, eye techniques, creations). */
    public static boolean memorable(ResourceLocation id) {
        com.noirm.jutsu.JutsuDefinition def = com.noirm.jutsu.JutsuData.get(id);
        return def != null && def.hiden().isEmpty() && def.requires().isEmpty() && !com.noirm.dojutsu.Mangekyo.isMangekyoJutsu(id)
                && !com.noirm.workshop.JutsuDesign.isCreation(id) && !"mode".equals(def.behavior());
    }

    /**
     * {@code watcher} saw {@code caster} cast {@code id}: with Photographic Memory, one more watch; the third teaches it.
     * Returns the watch count (0 if it didn't count). Public for tests.
     */
    public static int watched(Player watcher, LivingEntity caster, ResourceLocation id) {
        if (!Perks.has(watcher, Perk.PHOTOGRAPHIC_MEMORY) || !memorable(id) || !com.noirm.dojutsu.Sharingan.isWatching(watcher, caster)) {
            return 0;
        }
        ShinobiData data = ShinobiCapability.get(watcher).orElse(null);
        if (data == null || data.jutsu().knows(id)) {
            return 0;
        }
        long now = watcher.level().getGameTime();
        Long last = LAST_WATCH.get(watcher);
        if (last != null && now - last < WATCH_COOLDOWN_TICKS && now >= last) {
            return 0;
        }
        LAST_WATCH.put(watcher, now);
        int count = data.talents().watch(id.toString());
        data.markDirty();
        int needed = watchesToLearn(watcher);
        if (count >= needed && data.jutsu().learn(id, true)) {
            data.talents().forgetWatched(id.toString());
            data.jutsu().equipIfRoom(id);
            data.markPowersDirty();
            watcher.sendSystemMessage(Component.translatable("gift.noirm.memory.learned", com.noirm.dojutsu.Sharingan.jutsuName(id))
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
            watcher.level().playSound(null, watcher.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1f, 0.8f);
        } else {
            watcher.displayClientMessage(Component.translatable("gift.noirm.memory.watched", com.noirm.dojutsu.Sharingan.jutsuName(id),
                    count, needed).withStyle(ChatFormatting.LIGHT_PURPLE), true);
        }
        return count;
    }

    public static void forgetWatchCooldown(Player player) {
        LAST_WATCH.remove(player);
    }

    // ---------------------------------------------------------------- Beast Tongue

    @SubscribeEvent
    public static void interact(PlayerInteractEvent.EntityInteract event) {
        Player player = event.getEntity();
        if (player.level().isClientSide() || event.getHand() != InteractionHand.MAIN_HAND || !player.isShiftKeyDown()
                || !player.getMainHandItem().isEmpty() || !(event.getTarget() instanceof LivingEntity animal)) {
            return;
        }
        Component said = beastTalk(player, animal);
        if (said != null) {
            player.sendSystemMessage(said);
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    /** What an animal tells someone with Beast Tongue (null: not an animal, or no Beast Tongue). Public for tests. */
    public static Component beastTalk(Player player, LivingEntity animal) {
        if (!Perks.has(player, Perk.BEAST_TONGUE) || !(animal instanceof Animal || animal instanceof AbstractHorse)) {
            return null;
        }
        String kind = net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getKey(animal.getType()).getPath();
        String voice = switch (kind) {
            case "cow", "mooshroom", "pig", "sheep", "chicken", "wolf", "cat", "horse", "fox", "rabbit", "goat", "bee" -> kind;
            default -> "other";
        };
        float health = animal.getHealth() / Math.max(1f, animal.getMaxHealth());
        String mood = health < 0.4f ? "hurt" : health < 0.9f ? "sore" : "well";
        MutableComponent line = Component.translatable("gift.noirm.beast.voice." + voice + "." + (player.getRandom().nextInt(3) + 1));
        MutableComponent out = Component.literal("「").append(animal.getDisplayName()).append("」 ").withStyle(ChatFormatting.GREEN)
                .append(line.withStyle(ChatFormatting.WHITE))
                .append(Component.literal(" ")).append(Component.translatable("gift.noirm.beast.mood." + mood).withStyle(ChatFormatting.GRAY));
        LivingEntity danger = nearestDanger(player, animal);
        if (danger != null) {
            out.append(Component.literal(" ")).append(Component.translatable("gift.noirm.beast.danger", danger.getDisplayName(),
                    Component.translatable("gift.noirm.dir." + direction(animal.position(), danger.position())),
                    Math.round(danger.distanceTo(animal))).withStyle(ChatFormatting.RED));
        } else {
            out.append(Component.literal(" ")).append(Component.translatable("gift.noirm.beast.safe").withStyle(ChatFormatting.GRAY));
        }
        return out;
    }

    /** The nearest monster, or a ninja hunting the player, within reach of the animal's senses. */
    static LivingEntity nearestDanger(Player player, LivingEntity animal) {
        return animal.level().getEntitiesOfClass(LivingEntity.class, animal.getBoundingBox().inflate(BEAST_DANGER_RANGE),
                        e -> e.isAlive() && e != player && (e instanceof Enemy || e instanceof SparringNinja n && n.getTarget() == player))
                .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(animal))).orElse(null);
    }

    /** "north", "south_east"…: where {@code to} lies from {@code from}. */
    public static String direction(Vec3 from, Vec3 to) {
        double dx = to.x - from.x, dz = to.z - from.z;
        double angle = Math.toDegrees(Math.atan2(dx, -dz)); // 0 = north (−z), 90 = east
        String[] names = {"north", "north_east", "east", "south_east", "south", "south_west", "west", "north_west"};
        int i = (int) Math.floorMod(Math.round(angle / 45.0), 8);
        return names[i].toLowerCase(Locale.ROOT);
    }
}
