package com.noirm.jutsu;

import com.noirm.clan.Nature;
import com.noirm.player.ShinobiCapability;
import com.noirm.vfx.Vfx;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Modes: states you switch on with a jutsu and keep up with chakra (the Gates, Lightning Armor, the Akimichi pills, the
 * engineered limbs…). Using the jutsu again switches it off. While on: faster movement, sharper perception, faster
 * moves, harder hits, less damage taken, and an aura.
 * <p><b>Stacking</b> (the owner, 2026-12-09: "you should be able to use the gates and sage mode if you've worked for
 * both"): modes from different <b>groups</b> stay on together, up to {@link #MAX_STACK}; a mode from the same group
 * replaces the old one (gate 1 → gate 3, one pill at a time, one limb form at a time). The group is the mode's
 * {@code group}, else {@code gates} for a gate, else the jutsu's folder ({@code raiton}, {@code clan}, {@code engineered}).
 * Their effects multiply, their drains add up, and the gate tier is the highest one open. (Sage Mode itself is its own
 * system, {@code senjutsu.SageMode}, and always stacks with these.)
 */
public final class ModeSystem {
    private static final UUID SPEED_ID = UUID.fromString("5d6e7f80-1a2b-4c3d-8e9f-0a1b2c3d4e6f");

    /** {@code strength}: how far the mode's effects go, 1 at first, +25% per mastery level. */
    private record Active(ResourceLocation id, JutsuDefinition def, JutsuDefinition.Mode mode, long until, float strength) {
        String group() {
            return ModeSystem.group(id, mode);
        }

        float boost(float multiplier) {
            return 1f + (multiplier - 1f) * strength;
        }

        /** Damage taken (below 1): more mastery, less gets through, never below 10%. */
        float guard(float multiplier) {
            return Math.max(0.1f, 1f - (1f - multiplier) * strength);
        }
    }

    /** Each mastery level makes a mode's effects 25% stronger. */
    public static final float MASTERY_STRENGTH = 0.25f;

    /** How many modes can be on at once (from different groups). */
    public static final int MAX_STACK = 3;

    /** Each entity's modes on, oldest first (keyed by group). */
    private static final Map<LivingEntity, LinkedHashMap<String, Active>> ACTIVE = new WeakHashMap<>();

    private ModeSystem() {}

    /** The stacking group of a mode: its own {@code group}, {@code gates} for a gate, else the jutsu's folder. */
    public static String group(ResourceLocation id, JutsuDefinition.Mode mode) {
        if (mode != null && !mode.group().isBlank()) {
            return mode.group();
        }
        if (mode != null && mode.gate() > 0) {
            return "gates";
        }
        String path = id.getPath();
        int slash = path.indexOf('/');
        return slash < 0 ? path : path.substring(0, slash);
    }

    private static List<Active> all(LivingEntity entity) {
        LinkedHashMap<String, Active> map = ACTIVE.get(entity);
        return map == null ? List.of() : List.copyOf(map.values());
    }

    private static Active find(LivingEntity entity, ResourceLocation id) {
        for (Active a : all(entity)) {
            if (a.id().equals(id)) {
                return a;
            }
        }
        return null;
    }

    /** One speed modifier for every mode on (their bonuses add up). */
    private static void applySpeed(LivingEntity entity) {
        AttributeInstance speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        speed.removeModifier(SPEED_ID);
        float total = speedBonus(entity);
        if (total != 0f) {
            speed.addTransientModifier(new AttributeModifier(SPEED_ID, "noirm_mode", Math.max(-0.9, total),
                    AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
    }

    /** The {@code mode} behavior: switch it on, or off if it's already on. */
    static void toggle(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        if (find(caster, ctx.id()) != null) {
            end(caster, ctx.id());
            return;
        }
        JutsuDefinition.Mode mode = ctx.def().mode().orElse(JutsuDefinition.Mode.NONE);
        int duration = ctx.params().duration();
        long until = duration > 0 ? caster.level().getGameTime() + duration : Long.MAX_VALUE;
        if (mode.gate() > 0) {
            // The Gates: a time limit from DUR, WIL, TAI, VIT and Resolve, or none once the body is trained (EightGates).
            long limit = EightGates.limitTicks(caster, mode.gate());
            until = limit == Long.MAX_VALUE ? Long.MAX_VALUE : caster.level().getGameTime() + limit;
            EightGates.announceOpen(caster, mode.gate(), limit);
        }
        int mastery = caster instanceof Player player
                ? ShinobiCapability.get(player).map(d -> d.jutsu().masteryLevel(ctx.id())).orElse(0) : 1;
        Active active = new Active(ctx.id(), ctx.def(), mode, until, 1f + MASTERY_STRENGTH * mastery);
        LinkedHashMap<String, Active> on = ACTIVE.computeIfAbsent(caster, k -> new LinkedHashMap<>());
        Active same = on.get(active.group());
        if (same != null) {
            endOne(caster, same, false); // the same group: the new one replaces it (gate 1 → gate 3)
        }
        while (on.size() >= MAX_STACK) {
            endOne(caster, on.values().iterator().next(), false); // too many: the oldest drops
        }
        on.put(active.group(), active);
        applySpeed(caster);
        Vfx.flash(caster.level(), caster.position().add(0, 1, 0), paletteOf(active), 2.5f);
        if (ctx.def().nature().orElse(null) == Nature.LIGHTNING) {
            // Switching on: a burst of bolts racing out along the ground and a crack of light.
            com.noirm.vfx.LightningVfx.groundForks(caster.level(), caster.position(), 4f, 6);
            com.noirm.vfx.LightningVfx.contact(caster.level(), caster.position().add(0, 1, 0), 1.6f);
        }
        if (mode.gate() > 0) {
            // A gate bursts open: a shockwave and a roar of wind around the body.
            // (No quake any more: the owner asked for no screen shake from the Gates.)
            Vfx.shockwave(caster.level(), caster.position().add(0, 0.1, 0), paletteOf(active), 2.5f + mode.gate());
            caster.level().playSound(null, caster.getX(), caster.getY(), caster.getZ(), com.noirm.sound.NoirmSounds.WIND_GUST.get(), SoundSource.PLAYERS, 1f, 0.77f);
        } else {
            caster.level().playSound(null, caster.getX(), caster.getY(), caster.getZ(), com.noirm.sound.NoirmSounds.LIGHTNING_SNAP.get(), SoundSource.PLAYERS, 0.8f, 1.26f);
        }
        com.noirm.impact.PowerMoments.mode(caster, mode.gate(), mode.moment(), paletteOf(active)); // a gate, Jugo, Kama...
    }

    /** {@code to} takes on {@code from}'s active modes, if any (a shadow clone copies its owner's). */
    public static void copyTo(LivingEntity from, LivingEntity to) {
        LinkedHashMap<String, Active> on = ACTIVE.get(from);
        if (on == null || on.isEmpty()) {
            return;
        }
        ACTIVE.put(to, new LinkedHashMap<>(on));
        applySpeed(to);
    }

    /** Ends every mode {@code entity} has on. */
    public static void end(LivingEntity entity) {
        for (Active a : all(entity)) {
            endOne(entity, a, true);
        }
    }

    /** Ends one mode, if it's on. Returns whether it was. */
    public static boolean end(LivingEntity entity, ResourceLocation id) {
        Active a = find(entity, id);
        if (a == null) {
            return false;
        }
        endOne(entity, a, true);
        return true;
    }

    private static void endOne(LivingEntity entity, Active ended, boolean sound) {
        LinkedHashMap<String, Active> on = ACTIVE.get(entity);
        if (on == null || on.remove(ended.group()) == null) {
            return;
        }
        if (on.isEmpty()) {
            ACTIVE.remove(entity);
        }
        crash(entity, ended.mode());
        applySpeed(entity);
        if (sound) {
            entity.level().playSound(null, entity.getX(), entity.getY(), entity.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.5f, 1.4f);
            com.noirm.impact.PowerMoments.modeEnded(entity, ended.mode().gate(), ended.mode().moment(), paletteOf(ended));
        }
    }

    /** The body's bill when a mode ends (the Akimichi pills): effects for a while and a share of health at once. */
    public static void crash(LivingEntity entity, JutsuDefinition.Mode mode) {
        if (!mode.crash().isBlank() && mode.crashTicks() > 0) {
            JutsuEffects.applyEffects(entity, mode.crash(), mode.crashTicks());
        }
        if (mode.crashHealth() > 0f && entity.isAlive()) {
            entity.setHealth(Math.max(2f, entity.getHealth() - entity.getMaxHealth() * mode.crashHealth()));
        }
    }

    /** The mode {@code entity} switched on last, or null. */
    public static ResourceLocation activeMode(LivingEntity entity) {
        List<Active> on = all(entity);
        return on.isEmpty() ? null : on.get(on.size() - 1).id();
    }

    /** Every mode {@code entity} has on, oldest first. */
    public static List<ResourceLocation> activeModes(LivingEntity entity) {
        List<ResourceLocation> out = new ArrayList<>();
        for (Active a : all(entity)) {
            out.add(a.id());
        }
        return out;
    }

    /** The newest mode on whose jutsu has {@code nature}, or null. */
    public static ResourceLocation modeOfNature(LivingEntity entity, Nature nature) {
        List<Active> on = all(entity);
        for (int i = on.size() - 1; i >= 0; i--) {
            if (on.get(i).def().nature().orElse(null) == nature) {
                return on.get(i).id();
            }
        }
        return null;
    }

    /** The nature of the newest mode on that has one, or null. */
    public static Nature activeNature(LivingEntity entity) {
        List<Active> on = all(entity);
        for (int i = on.size() - 1; i >= 0; i--) {
            Nature n = on.get(i).def().nature().orElse(null);
            if (n != null) {
                return n;
            }
        }
        return null;
    }

    /** Whether a mode from {@code id}'s group is on already (NPCs don't swap one for another mid-fight). */
    public static boolean groupOn(LivingEntity entity, ResourceLocation id, JutsuDefinition def) {
        LinkedHashMap<String, Active> on = ACTIVE.get(entity);
        return on != null && on.containsKey(group(id, def.mode().orElse(JutsuDefinition.Mode.NONE)));
    }

    public static boolean isActive(LivingEntity entity, ResourceLocation id) {
        return find(entity, id) != null;
    }

    /** Every server tick: drain chakra, end when it runs out or time is up, draw the auras. */
    public static void tick(LivingEntity entity) {
        for (Active active : all(entity)) {
            tickOne(entity, active);
        }
    }

    private static void tickOne(LivingEntity entity, Active active) {
        if (!entity.isAlive() || entity.level().getGameTime() > active.until()) {
            endOne(entity, active, true);
            if (entity.isAlive() && active.mode().gate() > 0) {
                EightGates.slamShut(entity, active.mode().gate()); // time's up: worn out for a while, no damage
            }
            return;
        }
        if (active.mode().gate() > 0 && active.until() != Long.MAX_VALUE) {
            EightGates.tickWarning(entity, active.until() - entity.level().getGameTime());
        }
        if (entity instanceof Player player && !player.getAbilities().instabuild) {
            boolean paid = ShinobiCapability.get(player).map(d -> d.tryConsumeChakra(active.mode().drain() / 20f)).orElse(false);
            if (!paid) {
                endOne(entity, active, true);
                player.displayClientMessage(Component.translatable("message.noirm.mode.out_of_chakra"), true);
                return;
            }
        }
        // The Gates used to burn health here (health_drain / end_health); since the clones wave they have a
        // time limit instead (EightGates), so there's no self-damage and no hurt shake.
        JutsuDefinition.Mode mode = active.mode();
        Nature nature = active.def().nature().orElse(null);
        Vfx.Palette palette = paletteOf(active);
        if (entity.tickCount % 2 == 0) {
            if (nature == Nature.YANG) {
                SpiritTechniques.yangModeAura(entity); // Yang: a solid golden body glow
            } else if (nature == Nature.LAVA) {
                com.noirm.vfx.KekkeiVfxA.lavaArmor(entity.level(), entity, entity.tickCount); // magma plates, not a glow
            } else if (nature == Nature.BOIL) {
                com.noirm.vfx.KekkeiVfxA.vents(entity.level(), entity, entity.tickCount); // steam shot out of the back
            } else if (nature == Nature.EARTH) { // the skin itself goes dark and hard, nothing burns round it
                Arts.show(com.noirm.vfx.ink.InkKind.COAT, com.noirm.vfx.ink.InkLook.IRON_SAND, net.minecraft.world.phys.Vec3.ZERO).on(entity).life(6).key(entity, 10).send(entity.level());
            } else if (nature != Nature.LIGHTNING) {
                if (active.id().getPath().endsWith("chili_pill")) { // everything they ever ate, burning on their back
                    com.noirm.vfx.ink.Ink.of(com.noirm.vfx.ink.InkKind.WINGS, com.noirm.vfx.ink.InkLook.CHAKRA).at(net.minecraft.world.phys.Vec3.ZERO).on(entity).size(2.7).life(9).key(entity, 19).send(entity.level());
                }
                Vfx.aura(entity.level(), entity.position(), entity.getBbWidth(), entity.getBbHeight(), palette, 5 + 2 * mode.gate());
            }
            if (mode.gate() >= 2) {
                // The higher gates: the body boils off steam.
                Vfx.burst(entity.level(), Vfx.smoke(palette.mid(), 0.6f, 24), entity.position().add(0, entity.getBbHeight() * 0.6, 0), 2,
                        entity.getBbWidth() * 0.6, 0.03);
            }
            if (nature == Nature.LIGHTNING) {
                // The reference aura: arcs wrapping and climbing the body, a flickering blue-white
                // shell, light pooling underfoot and sparks snapping off the feet.
                com.noirm.vfx.LightningVfx.armor(entity.level(), entity, entity.tickCount, Mastery.level(entity, active.id()) >= Mastery.OWN);
            }
        }
        if (nature == Nature.LIGHTNING && entity.tickCount % 12 == 0) {
            entity.level().playSound(null, entity.getX(), entity.getY(), entity.getZ(), SoundEvents.BEE_LOOP_AGGRESSIVE, SoundSource.PLAYERS, 0.25f, 2f);
        }
    }

    public static float perceptionMultiplier(LivingEntity entity) {
        float m = 1f;
        for (Active a : all(entity)) {
            m *= a.boost(a.mode().perception());
        }
        return m;
    }

    public static float damageMultiplier(LivingEntity entity) {
        float m = 1f;
        for (Active a : all(entity)) {
            m *= a.boost(a.mode().damage());
        }
        return m * GentleGates.damage(entity) * com.noirm.dojutsu.SunsEye.damage(entity);
    }

    /** Multiplies damage taken (stacked guards multiply, never below 10% getting through). */
    public static float defenseMultiplier(LivingEntity entity) {
        float m = 1f;
        for (Active a : all(entity)) {
            float defense = a.mode().defense();
            m *= defense < 1f ? a.guard(defense) : defense;
        }
        return Math.max(0.1f, m);
    }

    /** How fast your own moves play (wind-up and recovery). */
    public static float actionSpeed(LivingEntity entity) {
        float m = 1f;
        for (Active a : all(entity)) {
            m *= a.boost(a.mode().actionSpeed());
        }
        return m * GentleGates.actionSpeed(entity);
    }

    /** The tier of the Eight Gates {@code entity} has open (0 = none). */
    public static int gateTier(LivingEntity entity) {
        int tier = 0;
        for (Active a : all(entity)) {
            tier = Math.max(tier, a.mode().gate());
        }
        return tier;
    }

    /**
     * Whether {@code entity} can't open this mode right now: a gate won't reopen while the body is still worn out
     * from the last one slamming shut ({@link EightGates#wornOut}).
     */
    public static boolean tooHurtFor(LivingEntity entity, JutsuDefinition def) {
        JutsuDefinition.Mode mode = def.mode().orElse(null);
        return mode != null && mode.gate() > 0 && EightGates.wornOut(entity);
    }

    /** How hard a gate is on this body: ×(1 − gate mastery) for the Gates (the Might line), 1 otherwise. */
    public static float gateWear(LivingEntity entity, JutsuDefinition.Mode mode) {
        return gateWear(entity, mode.gate());
    }

    /** {@link #gateWear(LivingEntity, JutsuDefinition.Mode)} for a gate tier. */
    public static float gateWear(LivingEntity entity, int gate) {
        if (gate <= 0) {
            return 1f;
        }
        return Math.max(0.1f, 1f - com.noirm.traits.Perks.get(entity, com.noirm.traits.Perk.GATE_MASTERY));
    }

    private static Vfx.Palette paletteOf(Active active) {
        Vfx.Palette own = active.mode().auraPalette();
        return own != null ? own : Vfx.palette(active.def().nature().orElse(null));
    }

    /** The modes' run-speed bonus, added up (e.g. 1.0 = twice as fast), for jumps and leaps. */
    public static float speedBonus(LivingEntity entity) {
        float total = 0f;
        for (Active a : all(entity)) {
            total += a.mode().speed() * a.strength();
        }
        return total;
    }
}
