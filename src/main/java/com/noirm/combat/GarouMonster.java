package com.noirm.combat;

import com.noirm.Noirm;
import com.noirm.impact.PowerMoments;
import com.noirm.vfx.Vfx;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

import static com.noirm.combat.GarouStyle.*;

/**
 * Garou's Hunger and Monster Mode (docs/COMBAT_DESIGN.md "Garou"): Hunger fills as he trades blows, and at 100 the
 * mode starts; once a fight, badly hurt in it, he Awakens. When it burns out he is exhausted for a moment and his Hunger
 * stays empty for a while. The numbers are {@link GarouStyle}'s; the state is the fight's {@link GarouFight}.
 */
public final class GarouMonster {
    /** Monster Mode's stance is the positions' own {@code mode} stance; the Awakened stage has this one. */
    public static final ResourceLocation AWAKENED_STANCE = Noirm.id("stance_garou_awakened");
    /** Monster Mode's speed modifier: it syncs to every client, which reads the mode's stage from it (MonsterSize). */
    public static final UUID SPEED_ID = UUID.fromString("6b1f3c2e-8a51-4d0e-9a7c-3f2b9e6d4a10");

    private GarouMonster() {}

    // ---------------------------------------------------------------- Hunger

    /**
     * Adds Hunger (none while it's frozen after Monster Mode). In the mode a gain is cut to {@link GarouStyle#MONSTER_FEED}
     * and the mode's feeding stops at {@link GarouStyle#MONSTER_FEED_MAX}: trading blows slows the drain, it can't hold the
     * mode up forever.
     */
    static void addHunger(CombatState state, float amount, long now) {
        GarouFight fight = garou(state);
        if (fight.monsterStage == 0 && now < fight.hungerFrozenUntil) {
            return;
        }
        if (fight.monsterStage > 0) {
            amount = Math.max(0f, Math.min(Math.min(amount, MONSTER_FEED), MONSTER_FEED_MAX - fight.monsterFed));
            fight.monsterFed += amount;
        }
        fight.hunger = Math.min(HUNGER_MAX, fight.hunger + amount);
    }

    /** Feeds Hunger as a hit would, with every rule of {@link #addHunger} (tests, other systems). */
    public static void feed(LivingEntity entity, float amount) {
        addHunger(CombatStates.get(entity), amount, entity.level().getGameTime());
    }

    /** Sets Hunger (commands, tests). */
    public static void setHunger(LivingEntity entity, float value) {
        CombatState state = CombatStates.get(entity);
        GarouFight fight = garou(state);
        fight.hunger = Math.max(0f, Math.min(HUNGER_MAX, value));
        fight.hungerFrozenUntil = 0;
        state.fight().touched = entity.level().getGameTime();
    }

    /** A blow he landed: Hunger (a little in the mode, next to none into a guard). */
    static void onHitLanded(CombatState state, boolean guarded, long now) {
        addHunger(state, guarded ? HUNGER_GUARDED_LANDED : garou(state).monsterStage > 0 ? MONSTER_FEED : HUNGER_HIT_LANDED, now);
    }

    /** A blow he took (not an eaten one, which {@link GarouMimic#ateIt} already fed): Hunger, more if it floored him. */
    static void onHitTaken(CombatState state, CombatMove move, boolean guarded, long now) {
        if (guarded) {
            addHunger(state, HUNGER_GUARDED_TAKEN, now); // blocking isn't trading: it barely feeds
            return;
        }
        boolean floored = move.hit().knockdown() || move.hit().ender() == CombatMove.Hit.Ender.KNOCKDOWN;
        addHunger(state, HUNGER_HIT_TAKEN + (floored ? HUNGER_KNOCKDOWN : 0f), now);
    }

    /** The stance the mode shows: the Awakened one at stage 2, else null (the positions' own mode stance, or no mode). */
    static ResourceLocation stance(CombatState state) {
        return stage(state) >= 2 ? AWAKENED_STANCE : null;
    }

    // ---------------------------------------------------------------- the mode

    static void tick(LivingEntity entity, CombatState state, GarouFight fight, long now) {
        tearClothes(entity, fight);
        if (fight.monsterStage == 0) {
            if (fight.hunger >= HUNGER_MAX) {
                enterMonster(entity, fight);
            }
            return;
        }
        fight.monsterTicks++;
        fight.hunger = Math.max(0f, fight.hunger - HUNGER_MAX / MONSTER_TICKS);
        if (!fight.awakenedUsed && entity.getHealth() < entity.getMaxHealth() * AWAKENED_HEALTH) {
            awaken(entity, fight);
        }
        if (fight.monsterStage >= 2 && fight.monsterTicks % 40 == 0) {
            entity.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 45, 0, false, false, true));
        }
        if (entity.level() instanceof ServerLevel level) {
            Vec3 c = entity.position().add(0, entity.getBbHeight() * 0.55, 0);
            if (fight.monsterStage >= 2) {
                // Awakened: a heavy black-violet haze that clings to him, and specks of light like far stars (GA17)
                if (fight.monsterTicks % 2 == 0) {
                    Vfx.burst(level, Vfx.smoke(AWAKENED_SMOKE, 0.9f, 20), c, 3, 0.45, 0.005);
                }
                if (fight.monsterTicks % 10 == 0) {
                    Vfx.burst(level, Vfx.spark(AWAKENED_STAR, 0.08f, 14), c.add(0, 0.4, 0), 3, 0.6, 0.01);
                }
            } else if (fight.monsterTicks % 4 == 0) {
                Vfx.burst(level, Vfx.smoke(PALETTE.edge(), 0.6f, 16), c, 2, 0.35, 0.01);
            }
        }
        if (fight.hunger <= 0f) {
            endMonster(entity, state, fight, now, true);
        }
    }

    /** Hunger hit 100: Monster Mode. */
    public static void enterMonster(LivingEntity entity, GarouFight fight) {
        fight.monsterStage = 1;
        fight.monsterTicks = 0;
        fight.monsterFed = 0f;
        fight.hunger = HUNGER_MAX;
        speed(entity, MONSTER_SPEED);
        PowerMoments.play(entity, PowerMoments.Form.MONSTER, 1, PALETTE);
        if (entity instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.noirm.garou.monster").withStyle(ChatFormatting.DARK_RED,
                    ChatFormatting.BOLD), true);
        }
    }

    /**
     * The Awakening: once per fight. A heal, the sky darkens, the clothes shred, his stance changes (head low, one open
     * hand forward) and a haze with specks of starlight clings to him: a hint of something far bigger.
     */
    public static void awaken(LivingEntity entity, GarouFight fight) {
        fight.monsterStage = 2;
        fight.awakenedUsed = true;
        fight.monsterFed = 0f; // a second wind: a fresh bar and a fresh feeding budget
        fight.hunger = HUNGER_MAX;
        entity.heal(entity.getMaxHealth() * AWAKENED_HEAL);
        speed(entity, AWAKENED_SPEED);
        PowerMoments.play(entity, PowerMoments.Form.MONSTER, 2, PALETTE);
        shred(entity, 40);
        if (entity.level() instanceof ServerLevel level) {
            Vec3 c = entity.position().add(0, entity.getBbHeight() * 0.55, 0);
            Vfx.burst(level, Vfx.spark(AWAKENED_STAR, 0.14f, 24), c, 24, 0.9, 0.08);
        }
        if (entity instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.noirm.garou.awakened").withStyle(ChatFormatting.DARK_RED,
                    ChatFormatting.BOLD), true);
            player.sendSystemMessage(Component.translatable("message.noirm.garou.cosmic").withStyle(ChatFormatting.DARK_PURPLE,
                    ChatFormatting.ITALIC));
        }
    }

    /** The mode burns out: exhausted for a moment (slower, softer blows), Hunger empty and frozen for a while. */
    static void endMonster(LivingEntity entity, CombatState state, GarouFight fight, long now, boolean exhausted) {
        fight.monsterStage = 0;
        fight.monsterTicks = 0;
        fight.hunger = 0f;
        fight.hungerFrozenUntil = now + HUNGER_FROZEN_TICKS;
        fight.tearShown = 0;
        speed(entity, 0f);
        if (exhausted && entity.isAlive()) {
            fight.exhaustedUntil = now + EXHAUST_TICKS;
            // kept on the fight itself, not Garou's hooks: a sword drawn to end the mode still swings tired
            state.fight().spend(fight.exhaustedUntil, EXHAUSTED_DAMAGE);
            entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, EXHAUST_TICKS, 1, false, true, true));
            PowerMoments.exhausted(entity, PowerMoments.Form.MONSTER, PALETTE);
        }
        state.markDirty();
    }

    /** Ends Monster Mode at once with no exhaustion (the flow commands and game tests). */
    public static void calm(LivingEntity entity) {
        CombatState state = CombatStates.getIfPresent(entity);
        GarouFight g = garouIfPresent(state);
        if (g != null && g.monsterStage > 0) {
            endMonster(entity, state, g, entity.level().getGameTime(), false);
            g.hungerFrozenUntil = 0;
        }
    }

    private static void speed(LivingEntity entity, float amount) {
        AttributeInstance attr = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attr == null) {
            return;
        }
        attr.removeModifier(SPEED_ID);
        if (amount > 0f) {
            attr.addTransientModifier(new AttributeModifier(SPEED_ID, "noirm garou monster", amount, AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
    }

    /** GA19: the clothes tear as Hunger rises (at 50, 75 and 100), until there's art: shreds of cloth fly off. */
    private static void tearClothes(LivingEntity entity, GarouFight fight) {
        int step = fight.hunger >= 100f ? 3 : fight.hunger >= 75f ? 2 : fight.hunger >= 50f ? 1 : 0;
        if (step > fight.tearShown) {
            fight.tearShown = step;
            shred(entity, 8 + 6 * step);
        } else if (step < fight.tearShown && fight.monsterStage == 0) {
            fight.tearShown = step;
        }
    }

    private static void shred(LivingEntity entity, int count) {
        if (entity.level() instanceof ServerLevel level) {
            Vec3 c = entity.position().add(0, entity.getBbHeight() * 0.6, 0);
            level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.BLACK_WOOL)), c.x, c.y, c.z, count,
                    0.3, 0.4, 0.3, 0.12);
            level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.RED_WOOL)), c.x, c.y, c.z, count / 2,
                    0.3, 0.4, 0.3, 0.1);
            level.playSound(null, c.x, c.y, c.z, SoundEvents.WOOL_BREAK, SoundSource.PLAYERS, 0.8f, 0.7f);
        }
    }
}
