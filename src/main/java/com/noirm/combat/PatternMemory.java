package com.noirm.combat;

import com.noirm.bounty.Legendary;
import com.noirm.bounty.NinjaClass;
import com.noirm.entity.SparringNinja;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Combo memory (the evasion wave, part 4): ninjas remember what the player they fight keeps doing (the same opener,
 * the same two-move string, the same jutsu) and answer it. Each repeat adds the ninja's {@link #adaptRate} to that
 * pattern's score; scores fade {@link #DECAY_PER_SECOND} a second, so variety resets them. A score at
 * {@link #READ_AT} means the ninja has <b>read</b> it: it reacts to that pattern far more often (guard, parry, slip),
 * dodges that jutsu as it's cast, and says so once. Server side, in memory (forgotten on reload, like threat).
 */
public final class PatternMemory {
    /** Scores keep this share each second. */
    public static final float DECAY_PER_SECOND = 0.92f;
    /** A pattern at this score is read. */
    public static final float READ_AT = 3f;
    /** The read pattern's extra chance to react (below the read score it grows with the square of the score). */
    public static final float READ_REACT_BONUS = 0.6f;
    /** How far ninjas notice a pattern (blocks), if they're fighting the one who made it. */
    public static final double WATCH_RANGE = 24;
    /** Adapt speed by class (D, C, B, A, S); legends adapt like S. */
    public static final float[] ADAPT = {0.4f, 0.7f, 1.0f, 1.3f, 1.6f};

    private static final class Memory {
        final Map<String, Float> scores = new HashMap<>();
        final Set<String> announced = new HashSet<>();
        long lastDecay;
    }

    private static final Map<LivingEntity, Map<LivingEntity, Memory>> MEMORIES = new WeakHashMap<>();

    private PatternMemory() {}

    /** How fast {@code npc} adapts: genin-class ninjas a little, jōnin and Kage fast. */
    public static float adaptRate(LivingEntity npc) {
        if (Legendary.isLegendary(npc)) {
            return ADAPT[ADAPT.length - 1];
        }
        return ADAPT[Math.min(ADAPT.length - 1, NinjaClass.of(npc).ordinal())];
    }

    public static String openerKey(ResourceLocation move) {
        return "opener:" + move;
    }

    public static String stringKey(ResourceLocation from, ResourceLocation move) {
        return "string:" + from + ">" + move;
    }

    public static String jutsuKey(ResourceLocation jutsu) {
        return "jutsu:" + jutsu;
    }

    /** {@code attacker} started {@code move} ({@code from}: the move it followed in a string, null for an opener). */
    public static void onAttack(LivingEntity attacker, ResourceLocation move, ResourceLocation from) {
        if (!(attacker instanceof Player)) {
            return;
        }
        String key = from == null ? openerKey(move) : stringKey(from, move);
        for (Mob npc : watchers(attacker)) {
            note(npc, attacker, key);
        }
    }

    /** {@code caster} cast {@code jutsu}: watchers note it, and one that has read it sidesteps at once. */
    public static void onJutsu(LivingEntity caster, ResourceLocation jutsu) {
        if (!(caster instanceof Player)) {
            return;
        }
        String key = jutsuKey(jutsu);
        for (Mob npc : watchers(caster)) {
            float before = score(npc, caster, key);
            note(npc, caster, key);
            if (npc.getRandom().nextFloat() < bonus(before)) {
                CombatSystem.requestDodge(npc, 0f, npc.getRandom().nextBoolean() ? 1f : -1f);
            }
        }
    }

    /** Ninjas fighting {@code who} within {@link #WATCH_RANGE}. */
    private static Iterable<SparringNinja> watchers(LivingEntity who) {
        return who.level().getEntitiesOfClass(SparringNinja.class, who.getBoundingBox().inflate(WATCH_RANGE),
                n -> n.isAlive() && n.getTarget() == who);
    }

    /** Adds one repeat of {@code key} to what {@code npc} remembers of {@code opponent}. */
    public static void note(LivingEntity npc, LivingEntity opponent, String key) {
        Memory memory = memory(npc, opponent);
        float score = memory.scores.getOrDefault(key, 0f) + adaptRate(npc);
        memory.scores.put(key, score);
        if (score >= READ_AT && memory.announced.add(key)) {
            announce(npc, opponent);
        }
    }

    /** {@code npc}'s score for {@code key} against {@code opponent}, faded to now. */
    public static float score(LivingEntity npc, LivingEntity opponent, String key) {
        Map<LivingEntity, Memory> all = MEMORIES.get(npc);
        Memory memory = all == null ? null : all.get(opponent);
        if (memory == null) {
            return 0f;
        }
        decay(npc, memory);
        return memory.scores.getOrDefault(key, 0f);
    }

    /** Has {@code npc} read {@code key}? */
    public static boolean hasRead(LivingEntity npc, LivingEntity opponent, String key) {
        return score(npc, opponent, key) >= READ_AT;
    }

    /** The extra chance {@code npc} reacts to the attack {@code opponent} is winding up now (0 if it's nothing they've read). */
    public static float readBonus(LivingEntity npc, LivingEntity opponent) {
        CombatState s = CombatStates.getIfPresent(opponent);
        if (s == null || s.moveId == null) {
            return 0f;
        }
        String key = s.patternFrom == null ? openerKey(s.moveId) : stringKey(s.patternFrom, s.moveId);
        return bonus(score(npc, opponent, key));
    }

    private static float bonus(float score) {
        float share = Math.min(1f, score / READ_AT);
        return READ_REACT_BONUS * share * share;
    }

    /** How many of {@code opponent}'s patterns {@code npc} has read in their fights (a master's eye reads this). */
    public static int patternsRead(LivingEntity npc, LivingEntity opponent) {
        Map<LivingEntity, Memory> all = MEMORIES.get(npc);
        Memory memory = all == null ? null : all.get(opponent);
        return memory == null ? 0 : memory.announced.size();
    }

    /** Forgets everything {@code npc} remembers (tests). */
    public static void forget(LivingEntity npc) {
        MEMORIES.remove(npc);
    }

    private static Memory memory(LivingEntity npc, LivingEntity opponent) {
        Memory memory = MEMORIES.computeIfAbsent(npc, n -> new WeakHashMap<>()).computeIfAbsent(opponent, o -> {
            Memory m = new Memory();
            m.lastDecay = npc.level().getGameTime();
            return m;
        });
        decay(npc, memory);
        return memory;
    }

    private static void decay(LivingEntity npc, Memory memory) {
        long now = npc.level().getGameTime();
        long seconds = (now - memory.lastDecay) / 20;
        if (seconds <= 0) {
            return;
        }
        memory.lastDecay += seconds * 20;
        float keep = (float) Math.pow(DECAY_PER_SECOND, seconds);
        memory.scores.replaceAll((k, v) -> v * keep);
        memory.scores.values().removeIf(v -> v < 0.05f);
        // Once a read fades well below the line, it can be announced again later.
        memory.announced.removeIf(k -> memory.scores.getOrDefault(k, 0f) < READ_AT / 2);
    }

    /** The cue: "<name> has read your pattern!" above the hotbar, a glint over the ninja's head. */
    private static void announce(LivingEntity npc, LivingEntity opponent) {
        if (opponent instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.noirm.pattern.read", npc.getDisplayName()), true);
        }
        if (npc.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.ENCHANTED_HIT, npc.getX(), npc.getY() + npc.getBbHeight() + 0.4, npc.getZ(),
                    8, 0.2, 0.1, 0.2, 0.05);
            level.playSound(null, npc.getX(), npc.getY(), npc.getZ(), SoundEvents.NOTE_BLOCK_CHIME.get(), SoundSource.HOSTILE, 0.5f, 1.6f);
        }
    }
}
