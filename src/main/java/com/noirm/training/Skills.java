package com.noirm.training;

import com.noirm.combat.CombatStats;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.JutsuDefinition;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.Locale;

/**
 * The rest of a shinobi (0.65.0). A ninja's record has <b>eight arts</b>: ninjutsu, taijutsu, genjutsu, intelligence,
 * strength, speed, stamina and hand seals. Taijutsu and speed were trained already ({@link TrainingSystem.Stat}); the
 * other six live here, beside three of our own: <b>kenjutsu</b> (anything with an edge or a haft), <b>throwing</b> and
 * <b>perception</b>. The body's own numbers (vitality, durability, reserves, control, willpower) stay where they were.
 *
 * <p>Everything grows by doing it, on the same curve as the core stats, and starts at 10, where it changes nothing.
 * A ninja's skills follow from its stats, a little different for each one ({@link #of}).
 */
public final class Skills {
    public enum Skill {
        NINJUTSU(0xFF6FA8FF), GENJUTSU(0xFFC78BFF), INTELLIGENCE(0xFF8FE0D0), STRENGTH(0xFFE07A4A), STAMINA(0xFF8FD060),
        SEALS(0xFFF0D070), KENJUTSU(0xFFD8DCE4), THROWING(0xFFB8A070), PERCEPTION(0xFFFF9FB8);

        public final int color;

        Skill(int color) {
            this.color = color;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        public Component label() {
            return Component.translatable("skill.noirm." + key());
        }

        public static Skill byKey(String key) {
            for (Skill skill : values()) {
                if (skill.key().equals(key)) {
                    return skill;
                }
            }
            return null;
        }
    }

    // ------------------------------------------------------------ what a point is worth (above 10)
    /** Jutsu (or genjutsu) power: +0.4% a point, at most doubled. */
    public static final float JUTSU_POWER = 0.004f, JUTSU_POWER_MAX = 1f;
    /** Every other stat learns faster: +0.25% a point, at most +30%. */
    public static final float WIT_XP = 0.0025f, WIT_XP_MAX = 0.30f;
    /** A blow of the body or a heavy blade: +0.25% a point, at most +60%. */
    public static final float STRENGTH_BLOW = 0.0025f, STRENGTH_BLOW_MAX = 0.6f;
    /** +1 stamina a point, and its recovery +0.4% (at most +80%). */
    public static final float STAMINA_MAX = 1f, STAMINA_REGEN = 0.004f, STAMINA_REGEN_MAX = 0.8f;
    /** Seals: -0.5% time a point, at most -55%. */
    public static final float SEAL_SPEED = 0.005f, SEAL_SPEED_MAX = 0.55f;
    /** Getting out of a genjutsu's way: -0.3% a point of the target's genjutsu, at most -40%. */
    public static final float GENJUTSU_WARD = 0.003f, GENJUTSU_WARD_MAX = 0.4f;
    /** A thrown weapon: +0.6% a point, at most three times. */
    public static final float THROW_POWER = 0.006f, THROW_POWER_MAX = 2f;
    /** Reading a fight: half a point of perception for each point here. */
    public static final float PERCEPTION_SHARE = 0.5f;
    /** With a weapon in hand, your blows are worth this share of kenjutsu and the rest of taijutsu. */
    public static final float KENJUTSU_SHARE = 0.6f;
    /** A new character (and an old world's) starts with this share of the stat beside the skill. */
    public static final float SEED_SHARE = 0.6f;

    // ------------------------------------------------------------ one-handed seals
    /** Hand seals needed to weave a jutsu of this rank with one hand while the other holds a weapon: E and D, C, B, A, S. */
    public static final int ONE_HAND_D = 10, ONE_HAND_C = 25, ONE_HAND_B = 45, ONE_HAND_A = 75, ONE_HAND_S = 120;
    /** Without it the weapon goes away first: this many ticks before the seals start. */
    public static final int STOW_TICKS = 5;

    private Skills() {}

    // ------------------------------------------------------------ values

    public static float of(LivingEntity entity, Skill skill) {
        if (entity instanceof Player player) {
            if (player.level().isClientSide) {
                return SkillPackets.mine.of(skill); // only drawing asks: which stance two blades take
            }
            return ShinobiCapability.get(player).map(d -> d.skills().get(skill)).orElse(ShinobiData.DEFAULT_STAT);
        }
        if (entity instanceof SparringNinja ninja) {
            float base = switch (skill) {
                case STRENGTH -> (ninja.stat(TrainingSystem.Stat.TAIJUTSU) + ninja.stat(TrainingSystem.Stat.DURABILITY)) / 2f;
                case KENJUTSU -> ninja.stat(TrainingSystem.Stat.TAIJUTSU);
                case THROWING, PERCEPTION -> ninja.stat(TrainingSystem.Stat.SPEED);
                case STAMINA -> ninja.stat(TrainingSystem.Stat.VITALITY);
                default -> ninja.stat(TrainingSystem.Stat.RESERVES);
            };
            if (skill == Skill.KENJUTSU) {
                return base; // a ninja's weapon hits exactly as it did
            }
            int bits = (int) (ninja.getUUID().getLeastSignificantBits() >>> (skill.ordinal() * 5)) & 31;
            return base * (0.8f + 0.4f * bits / 31f); // each one is better at something
        }
        return entity instanceof CombatStats stats ? stats.combatTaijutsu() : ShinobiData.DEFAULT_STAT;
    }

    /** The two old stats the arms use beside the skills. */
    public static float speed(LivingEntity entity) {
        return old(entity, TrainingSystem.Stat.SPEED);
    }

    public static float taijutsu(LivingEntity entity) {
        return old(entity, TrainingSystem.Stat.TAIJUTSU);
    }

    private static float old(LivingEntity entity, TrainingSystem.Stat stat) {
        if (entity instanceof Player player) {
            return ShinobiCapability.get(player).map(d -> stat == TrainingSystem.Stat.SPEED ? d.getSpeed() : d.getTaijutsu()).orElse(ShinobiData.DEFAULT_STAT);
        }
        return entity instanceof SparringNinja ninja ? ninja.stat(stat) : entity instanceof CombatStats stats ? stats.combatTaijutsu() : ShinobiData.DEFAULT_STAT;
    }

    private static float above(float value, float perPoint, float max) {
        return Mth.clamp((value - ShinobiData.DEFAULT_STAT) * perPoint, -0.05f, max);
    }

    /** The eight arts of a ninja's record, in the order the record has them, for {@code data}. */
    public static float[] record(ShinobiData data) {
        SkillData s = data.skills();
        return new float[] {s.get(Skill.NINJUTSU), data.getTaijutsu(), s.get(Skill.GENJUTSU), s.get(Skill.INTELLIGENCE),
                s.get(Skill.STRENGTH), data.getSpeed(), s.get(Skill.STAMINA), s.get(Skill.SEALS)};
    }

    /**
     * A value as the record's stars, 0 to 5 in halves: 10 is one star, 30 two, 60 three, 110 four, 200 five.
     */
    public static float stars(float value) {
        float[] at = {0f, 10f, 30f, 60f, 110f, 200f};
        for (int i = 1; i < at.length; i++) {
            if (value < at[i]) {
                float s = i - 1 + (value - at[i - 1]) / (at[i] - at[i - 1]);
                return (float) Math.floor(s * 2f) / 2f;
            }
        }
        return 5f;
    }

    // ------------------------------------------------------------ effects

    /** What the caster's skill adds to a jutsu (players only: a ninja's jutsu already follow its stats). */
    public static float jutsuPower(LivingEntity caster, boolean genjutsu) {
        return caster instanceof Player ? 1f + above(of(caster, genjutsu ? Skill.GENJUTSU : Skill.NINJUTSU), JUTSU_POWER, JUTSU_POWER_MAX) : 1f;
    }

    public static float genjutsuWard(LivingEntity target) {
        return target instanceof Player ? Math.max(0f, above(of(target, Skill.GENJUTSU), GENJUTSU_WARD, GENJUTSU_WARD_MAX)) : 0f;
    }

    /** The body behind a blow: strength (players only, for the same reason). */
    public static float blow(LivingEntity attacker) {
        return attacker instanceof Player ? 1f + above(of(attacker, Skill.STRENGTH), STRENGTH_BLOW, STRENGTH_BLOW_MAX) : 1f;
    }

    public static float throwPower(LivingEntity thrower) {
        return thrower instanceof Player ? 1f + above(of(thrower, Skill.THROWING), THROW_POWER, THROW_POWER_MAX) : 1f;
    }

    /** What the eye adds to {@code Perception} beyond speed and taijutsu. */
    public static float reading(LivingEntity entity) {
        return entity instanceof Player ? (of(entity, Skill.PERCEPTION) - ShinobiData.DEFAULT_STAT) * PERCEPTION_SHARE : 0f;
    }

    public static float learning(ShinobiData data) {
        return 1f + above(data.skills().get(Skill.INTELLIGENCE), WIT_XP, WIT_XP_MAX);
    }

    public static float staminaRegen(ShinobiData data) {
        return 1f + above(data.skills().get(Skill.STAMINA), STAMINA_REGEN, STAMINA_REGEN_MAX);
    }

    /** {@code ticks} of seals with these hands. */
    public static int sealTicks(LivingEntity caster, int ticks) {
        com.noirm.workout.Body body = caster instanceof net.minecraft.world.entity.player.Player p ? com.noirm.workout.Body.of(p) : null;
        float read = body != null && com.noirm.workout.Books.read(body, "seals") ? 0.92f : 1f;
        return ticks <= 0 ? ticks : Math.max(1, Math.round(ticks * read * (1f - above(of(caster, Skill.SEALS), SEAL_SPEED, SEAL_SPEED_MAX))));
    }

    /** The hand seals {@code def}'s rank asks for before one hand is enough. */
    public static int oneHandNeed(JutsuDefinition def) {
        return switch (def.rank()) {
            case "S" -> ONE_HAND_S;
            case "A" -> ONE_HAND_A;
            case "B" -> ONE_HAND_B;
            case "C" -> ONE_HAND_C;
            default -> ONE_HAND_D;
        };
    }

    /** Can they keep the weapon out and weave {@code def} with the other hand? Small blades never get in the way. */
    public static boolean oneHanded(LivingEntity caster, JutsuDefinition def) {
        return of(caster, Skill.SEALS) >= oneHandNeed(def);
    }

    // ------------------------------------------------------------ growth

    /** Adds experience (config, foods, a clan's blood and a sharp mind count, as for the other stats). */
    public static void grant(Player player, Skill skill, float base) {
        float xp = base * com.noirm.config.NoirmConfig.f(com.noirm.config.NoirmConfig.TRAINING_SPEED)
                * com.noirm.pills.PillEffects.trainingXpMultiplier(player) * com.noirm.living.history.LastOfClan.xpMultiplier(player);
        if (!(xp > 0f) || !Float.isFinite(xp) || player.level().isClientSide()) {
            return;
        }
        ShinobiCapability.get(player).ifPresent(data -> {
            SkillData skills = data.skills();
            float value = skills.get(skill);
            float total = skills.xp(skill) + xp * (skill == Skill.INTELLIGENCE ? 1f : learning(data))
                    * com.noirm.traits.Perks.statXpMultiplier(data, skill.key(), value);
            boolean up = false;
            com.noirm.workout.Walls.Of wall = skill == Skill.STRENGTH ? com.noirm.workout.Walls.Of.STRENGTH : skill == Skill.STAMINA ? com.noirm.workout.Walls.Of.STAMINA : null;
            while (total >= TrainingSystem.xpToNext(value) && value < ShinobiData.MAX_STAT) {
                if (wall != null && com.noirm.workout.Walls.stops(player, wall, value + 1f)) {
                    total = Math.min(total, TrainingSystem.xpToNext(value)); // before the wall
                    break;
                }
                total -= TrainingSystem.xpToNext(value);
                value = Math.min(ShinobiData.MAX_STAT, (float) Math.floor(value) + 1f);
                up = true;
            }
            skills.setXp(skill, total);
            if (up) {
                skills.set(skill, value);
                player.displayClientMessage(Component.translatable("message.noirm.skill_up", skill.label(), Math.round(value))
                        .withStyle(ChatFormatting.GOLD), false);
                player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.5f, 1.45f);
            }
            data.markDirty();
        });
    }

    /** A drill: teaches all it can below {@link TrainingSystem#DRILL_CAP}, less and less above. */
    public static void drill(Player player, Skill skill, float base) {
        grant(player, skill, base * TrainingSystem.alone(of(player, skill)));
    }

    /** In a fight as much as the foe teaches, alone a drill. */
    public static void practise(Player player, Skill skill, float base) {
        LivingEntity foe = KillXp.currentFoe(player);
        if (foe != null) {
            grant(player, skill, base * TrainingSystem.opponentFactor(player, foe, TrainingSystem.Stat.TAIJUTSU));
        } else {
            drill(player, skill, base);
        }
    }

    /** Every server tick: spent stamina teaches, the max follows, and the owner's screen hears about it. */
    static void tick(Player player, ShinobiData data) {
        SkillData skills = data.skills();
        float spent = skills.takeStaminaSpent();
        if (spent > 0f && !player.getAbilities().instabuild) {
            practise(player, Skill.STAMINA, spent * 0.08f);
        }
        float bonus = (skills.get(Skill.STAMINA) - ShinobiData.DEFAULT_STAT) * STAMINA_MAX;
        if (Math.abs(bonus - skills.appliedStamina()) > 1e-4f) {
            data.setMaxStamina(data.getMaxStamina() - skills.appliedStamina() + bonus);
            skills.setAppliedStamina(bonus);
        }
        if (player instanceof ServerPlayer server && server.connection != null && skills.takeDirty()) {
            NoirmNetwork.sendToPlayer(server, SkillPackets.Sync.of(skills));
        }
    }
}
