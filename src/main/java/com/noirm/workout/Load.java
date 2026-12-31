package com.noirm.workout;

import com.noirm.training.Skills;
import com.noirm.workout.Exercise.Part;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

/** What a body can move: kilos, and how many times. No upper limit anywhere. */
public final class Load {
    private Load() {}

    /** The most somebody of strength {@code s} presses over their head once: 40 kg at 10, 360 at 30, 4 tonnes at 100, 16 at 200. */
    public static float press(float s) {
        return 40f * (s / 10f) * (s / 10f);
    }

    /** Strength as the arms and legs together have it, for what isn't one exercise (worn weights). */
    public static float whole(Player player) {
        Body b = Body.of(player);
        float s = Skills.of(player, Skills.Skill.STRENGTH);
        return b == null ? s : s * 0.5f + (b.level(Part.ARMS) + b.level(Part.LEGS)) * 0.25f;
    }

    /** The strength an exercise finds in this body: half the whole, half its own parts, less by how tired and strained they are. */
    public static float strength(Player player, Exercise exercise) {
        Body b = Body.of(player);
        if (b == null) {
            return 10f;
        }
        float parts = 0f, tired = 0f, sum = 0f;
        long now = player.level().getGameTime();
        boolean strained = false;
        for (var e : exercise.parts().entrySet()) {
            parts += b.level(e.getKey()) * e.getValue();
            tired += (Math.min(1f, b.tired(e.getKey())) * 0.35f + b.sore(e.getKey()) * 0.08f) * e.getValue();
            strained |= b.strained(e.getKey(), now) && e.getValue() > 0.2f;
            sum += e.getValue();
        }
        float s = Skills.of(player, Skills.Skill.STRENGTH) * 0.5f + parts / Math.max(0.01f, sum) * 0.5f;
        // tall and heavy lifts a little more, small and light a little less
        float build = 1f + (com.noirm.creator.CharacterCreator.height(player) - 1f) * 0.25f;
        return s * (1f - 0.5f * tired) * (strained ? 0.8f : 1f) * build * (b.soaked(now) ? 1.03f : 1f);
    }

    /** The most kilos once, everything counted (the body's own share too). */
    public static float most(Player player, Exercise exercise) {
        return press(strength(player, exercise)) * exercise.mult();
    }

    /** All the kilos an exercise moves: the body's share, what is lifted, and the weights they wear. */
    public static float total(Exercise exercise, float kilos, float worn) {
        return exercise.body() * (Body.WEIGHT + worn) + kilos;
    }

    /** The same for {@code player} with the weights they wear. */
    public static int reps(Player player, Exercise exercise, float kilos) {
        return reps(most(player, exercise), total(exercise, kilos, Weights.worn(player)));
    }

    /** Repetitions this body has in it with this much, 0 when it doesn't move at all. */
    public static int reps(float most, float total) {
        if (total <= 0f) {
            return 999;
        }
        return total > most ? 0 : Mth.clamp(1 + (int) (30f * (most / total - 1f)), 1, 500);
    }
}
