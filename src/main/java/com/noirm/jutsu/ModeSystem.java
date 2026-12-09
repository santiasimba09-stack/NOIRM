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

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Modes: states you switch on with a jutsu and keep up with chakra (Lightning Armor now; Sage
 * Mode and the Gates later). Using the jutsu again switches it off. While on: faster movement,
 * sharper perception, faster moves, harder hits, less damage taken, and an aura.
 */
public final class ModeSystem {
    private static final UUID SPEED_ID = UUID.fromString("5d6e7f80-1a2b-4c3d-8e9f-0a1b2c3d4e6f");

    /** {@code strength}: how far the mode's effects go, 1 at first, +25% per mastery level. */
    private record Active(ResourceLocation id, JutsuDefinition def, JutsuDefinition.Mode mode, long until, float strength) {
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

    private static final Map<LivingEntity, Active> ACTIVE = new WeakHashMap<>();

    private ModeSystem() {}

    /** The {@code mode} behavior: switch it on, or off if it's already on. */
    static void toggle(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        Active current = ACTIVE.get(caster);
        if (current != null && current.id().equals(ctx.id())) {
            end(caster);
            return;
        }
        if (current != null) {
            end(caster);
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
        ACTIVE.put(caster, active);
        AttributeInstance speed = caster.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null && mode.speed() != 0) {
            speed.removeModifier(SPEED_ID);
            speed.addTransientModifier(new AttributeModifier(SPEED_ID, "noirm_mode", Math.max(-0.9, mode.speed() * active.strength()),
                    AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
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
    }

    /** {@code to} takes on {@code from}'s active mode, if any (a shadow clone copies its owner's). */
    public static void copyTo(LivingEntity from, LivingEntity to) {
        Active active = ACTIVE.get(from);
        if (active == null) {
            return;
        }
        ACTIVE.put(to, active);
        AttributeInstance speed = to.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null && active.mode().speed() != 0) {
            speed.removeModifier(SPEED_ID);
            speed.addTransientModifier(new AttributeModifier(SPEED_ID, "noirm_mode", Math.max(-0.9, active.mode().speed() * active.strength()),
                    AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
    }

    public static void end(LivingEntity entity) {
        Active ended = ACTIVE.remove(entity);
        if (ended == null) {
            return;
        }
        crash(entity, ended.mode());
        AttributeInstance speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(SPEED_ID);
        }
        entity.level().playSound(null, entity.getX(), entity.getY(), entity.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.5f, 1.4f);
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

    /** The mode {@code entity} has on, or null. */
    public static ResourceLocation activeMode(LivingEntity entity) {
        Active active = ACTIVE.get(entity);
        return active == null ? null : active.id();
    }

    public static boolean isActive(LivingEntity entity, ResourceLocation id) {
        Active active = ACTIVE.get(entity);
        return active != null && active.id().equals(id);
    }

    /** Every server tick: drain chakra, end when it runs out or time is up, draw the aura. */
    public static void tick(LivingEntity entity) {
        Active active = ACTIVE.get(entity);
        if (active == null) {
            return;
        }
        if (!entity.isAlive() || entity.level().getGameTime() > active.until()) {
            end(entity);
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
                end(entity);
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
            } else if (nature != Nature.LIGHTNING) {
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
                com.noirm.vfx.LightningVfx.armor(entity.level(), entity, entity.tickCount);
            }
        }
        if (nature == Nature.LIGHTNING && entity.tickCount % 12 == 0) {
            entity.level().playSound(null, entity.getX(), entity.getY(), entity.getZ(), SoundEvents.BEE_LOOP_AGGRESSIVE, SoundSource.PLAYERS, 0.25f, 2f);
        }
    }

    public static float perceptionMultiplier(LivingEntity entity) {
        Active active = ACTIVE.get(entity);
        return active == null ? 1f : active.boost(active.mode().perception());
    }

    public static float damageMultiplier(LivingEntity entity) {
        Active active = ACTIVE.get(entity);
        return active == null ? 1f : active.boost(active.mode().damage());
    }

    /** Multiplies damage taken. */
    public static float defenseMultiplier(LivingEntity entity) {
        Active active = ACTIVE.get(entity);
        if (active == null) {
            return 1f;
        }
        float defense = active.mode().defense();
        return defense < 1f ? active.guard(defense) : defense;
    }

    /** How fast your own moves play (wind-up and recovery). */
    public static float actionSpeed(LivingEntity entity) {
        Active active = ACTIVE.get(entity);
        return active == null ? 1f : active.boost(active.mode().actionSpeed());
    }

    /** The tier of the Eight Gates {@code entity} has open (0 = none). */
    public static int gateTier(LivingEntity entity) {
        Active active = ACTIVE.get(entity);
        return active == null ? 0 : active.mode().gate();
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

    /** The active mode's run-speed bonus (e.g. 1.0 = twice as fast), for jumps and leaps. */
    public static float speedBonus(LivingEntity entity) {
        Active active = ACTIVE.get(entity);
        return active == null ? 0f : active.mode().speed() * active.strength();
    }
}
