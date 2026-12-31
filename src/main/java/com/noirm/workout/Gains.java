package com.noirm.workout;

import com.noirm.config.NoirmConfig;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.training.Skills;
import com.noirm.training.Supplementary;
import com.noirm.training.TrainingSystem;
import com.noirm.workout.Exercise.Part;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

/**
 * Where work becomes strength: a third at once, a third with the next good meals, a third overnight. Keys are the parts (arms, legs, core, lungs), the skills
 * (strength, stamina...) and the old stats (speed, taijutsu...).
 */
public final class Gains {
    public static final float NOW = 1f / 3f, FOOD = 1f / 3f, SLEEP = 1f / 3f;
    /** A full meal, in hunger points: it brings in everything that waits for food. */
    public static final float MEAL = 14f;
    /** Nights without sleep: what waits for sleep fades by this much a day from the second on. */
    public static final float SLEEPLESS = 0.25f;

    private Gains() {}

    /** Work done: {@code amount} of experience toward {@code key}, a third of it now. */
    public static void work(Player player, String key, float amount) {
        Body body = Body.of(player);
        if (body == null || !(amount > 0f) || !Float.isFinite(amount)) {
            return;
        }
        give(player, key, amount * NOW);
        body.workToday += amount;
        body.food.merge(key, amount * FOOD, Float::sum);
        body.sleep.merge(key, amount * SLEEP, Float::sum);
        body.touch();
    }

    /** Experience right now. */
    public static void give(Player player, String key, float amount) {
        if (!(amount > 0f)) {
            return;
        }
        for (Part part : Part.values()) {
            if (part.key().equals(key)) {
                Body body = Body.of(player);
                if (body != null) {
                    body.addPart(part, amount * NoirmConfig.f(NoirmConfig.TRAINING_SPEED));
                }
                return;
            }
        }
        Skills.Skill skill = Skills.Skill.byKey(key);
        if (skill != null) {
            Skills.grant(player, skill, amount);
            return;
        }
        for (TrainingSystem.Stat stat : TrainingSystem.Stat.values()) {
            if (stat.key().equalsIgnoreCase(key)) {
                TrainingSystem.grant(player, stat, amount);
                return;
            }
        }
        Supplementary.Stat more = Supplementary.byName(key);
        if (more != null) {
            ShinobiCapability.get(player).ifPresent(d -> Supplementary.grant(player, d, more, amount));
        }
    }

    /** They ate {@code points} of hunger's worth; meat, fish, eggs and beans build more. */
    public static void eat(Player player, float points, boolean builds) {
        Body body = Body.of(player);
        if (body == null || body.food.isEmpty() || points <= 0f) {
            return;
        }
        float share = Mth.clamp(points / MEAL, 0f, 1f);
        Map<String, Float> now = new LinkedHashMap<>(body.food);
        now.forEach((key, much) -> {
            give(player, key, much * share * (builds ? 1.25f : 1f));
            float left = much * (1f - share);
            if (left < 0.5f) {
                body.food.remove(key);
            } else {
                body.food.put(key, left);
            }
        });
        body.touch();
    }

    /** What a night brought: the lines of the morning card (key, before, after). */
    public record Grew(String key, float before, float after) {}

    /** They slept: everything that waited lands. */
    public static List<Grew> sleep(Player player, float quality) {
        Body body = Body.of(player);
        List<Grew> out = new ArrayList<>();
        if (body == null) {
            return out;
        }
        Map<String, Float> now = new LinkedHashMap<>(body.sleep);
        body.sleep.clear();
        float good = quality * (Books.read(body, "sleep") ? 1.1f : 1f);
        now.forEach((key, much) -> {
            float before = exact(player, key);
            give(player, key, much * good);
            float after = exact(player, key);
            if (after - before >= 0.05f) {
                out.add(new Grew(key, before, after));
            }
        });
        out.sort((a, b) -> Float.compare(b.after - b.before, a.after - a.before));
        body.touch();
        return out;
    }

    /** A value with the way to its next point. */
    public static float exact(Player player, String key) {
        return ShinobiCapability.get(player).map(d -> {
            for (Part part : Part.values()) {
                if (part.key().equals(key)) {
                    return d.body().exact(part);
                }
            }
            Skills.Skill skill = Skills.Skill.byKey(key);
            if (skill != null) {
                return d.skills().get(skill) + Math.min(0.999f, d.skills().progress(skill));
            }
            for (TrainingSystem.Stat stat : TrainingSystem.Stat.values()) {
                if (stat.key().equalsIgnoreCase(key)) {
                    return TrainingSystem.stat(d, stat) + Math.min(0.999f, TrainingSystem.progress(d, stat));
                }
            }
            Supplementary.Stat more = Supplementary.byName(key);
            return more == null ? 0f : Supplementary.stat(d, more) + Math.min(0.999f, Supplementary.progress(d, more));
        }).orElse(0f);
    }

    /** How gifted a body is for this, 1 in the middle (clan and talents). */
    public static float talent(ShinobiData d) {
        return Mth.clamp((com.noirm.traits.Perks.statXpMultiplier(d, TrainingSystem.Stat.TAIJUTSU) + com.noirm.traits.Perks.statXpMultiplier(d, "strength", d.skills().get(Skills.Skill.STRENGTH))) / 2f, 0.5f, 2f);
    }
}
