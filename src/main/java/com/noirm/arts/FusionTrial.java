package com.noirm.arts;

import com.noirm.clan.Clan;
import com.noirm.clan.Nature;
import com.noirm.clan.NatureSystem;
import com.noirm.nature.NatureDrills;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * <b>Fusing natures alone</b>: the road to a combined nature (Wood, Ice, Lava…) for someone not born to it. Clans that carry one
 * still get it for free.
 *
 * <p>It asks for time and for skill, not for a number: own every part with a jutsu of it at ★{@link #PART_MASTERY}, then play
 * <b>sessions</b> (the fusion screen, {@code client.arts.FusionScreen}), one kind for each stage:
 * <ol>
 *   <li><b>Attune</b> to each part in turn: feel its rhythm.</li>
 *   <li><b>Blend</b>: keep the parts in balance while they pull at you.</li>
 *   <li><b>Proof</b>: press the new chakra into a ball, let go at the right moment.</li>
 * </ol>
 * A session scores 0..1 and moves the stage by {@link #GAIN_MIN} to {@link #GAIN_MAX} points (a great one after a great one gives
 * {@link #GAIN_STREAK} more), then the chakra has to settle for {@link #REST_TICKS}; meditating (N) makes that quicker, in a setting of
 * one of the parts quicker still. A very bad blend breaks: it costs points, health and chakra. Whoever was good all the way
 * ({@link #FLAWLESS} on average) gets the nature as if born with it, and its first jutsu further on.
 */
public final class FusionTrial {
    // ---------------------------------------------------------------- tuning
    /** Each part must be known a little: a jutsu of it at this many ★. */
    public static final int PART_MASTERY = 2;
    /** Points each stage needs. */
    public static final float ATTUNE_POINTS = 80f;
    public static final float BLEND_POINTS = 150f;
    public static final float PROOF_POINTS = 120f;
    /** A three-part nature blends this much longer. */
    public static final float TRIPLE_FACTOR = 1.5f;
    /** Points for the worst and the best session, and on top of it for a great one right after a great one. */
    public static final float GAIN_MIN = 14f;
    public static final float GAIN_MAX = 60f;
    public static final float GAIN_STREAK = 10f;
    public static final float GREAT = 0.88f;
    /** An average this good and the nature is born strong. */
    public static final float FLAWLESS = 0.85f;
    /** The rest after a session, and how much faster it passes while you meditate, and in a part's setting. */
    public static final int REST_TICKS = 3600;
    public static final int REST_MEDITATING = 3;
    public static final int REST_IN_SETTING = 6;
    /** A session can't end sooner than this. */
    public static final int SESSION_MIN_TICKS = 100;
    /** What a session costs, as a share of your chakra. */
    public static final float SESSION_CHAKRA = 0.15f;
    /** Below this score a blend or a proof breaks: points, health (never the last point) and chakra it takes. */
    public static final float BREAKS_BELOW = 0.25f;
    public static final float FAIL_POINTS = 20f;
    public static final float FAIL_HEALTH = 0.15f;
    public static final float FAIL_CHAKRA = 0.3f;
    /** CTL makes the sessions kinder: up to this much wider windows, all of it at this CTL. */
    public static final float EASE_MAX = 0.35f;
    public static final float EASE_FULL_AT = 80f;

    public enum Step { ATTUNE, BLEND, PROOF }

    /** One stage of a trial: attune to {@code part}, blend, or prove. */
    public record Stage(Step step, Nature part, float needed) {}

    private FusionTrial() {}

    /** The natures you can fuse alone: the elemental combined ones. */
    public static boolean fusable(Nature nature) {
        return nature != null && !nature.isBasic() && nature.isElemental();
    }

    /** The parts in a fixed order (fire, water, wind, earth, lightning). */
    public static List<Nature> parts(Nature nature) {
        List<Nature> parts = new ArrayList<>(nature.components());
        parts.sort(Comparator.comparingInt(Enum::ordinal));
        return parts;
    }

    /** Every stage of this nature's trial, in order. */
    public static List<Stage> stages(Nature nature) {
        List<Stage> stages = new ArrayList<>();
        for (Nature part : parts(nature)) {
            stages.add(new Stage(Step.ATTUNE, part, ATTUNE_POINTS));
        }
        stages.add(new Stage(Step.BLEND, null, BLEND_POINTS * (nature.tier() >= 3 ? TRIPLE_FACTOR : 1f)));
        stages.add(new Stage(Step.PROOF, null, PROOF_POINTS));
        return stages;
    }

    /** The stage the player's trial is on, or null. */
    public static Stage current(ArtsData arts) {
        if (arts.trialNature() == null) {
            return null;
        }
        List<Stage> stages = stages(arts.trialNature());
        return stages.get(Math.min(stages.size() - 1, arts.trialStage()));
    }

    /** Progress of the current stage, 0..1. */
    public static float share(ArtsData arts) {
        Stage stage = current(arts);
        return stage == null ? 0f : Math.min(1f, arts.trialProgress() / stage.needed());
    }

    /** Points a session of this score gives (0..1). */
    public static float gain(float score, boolean streak) {
        return GAIN_MIN + (GAIN_MAX - GAIN_MIN) * score * score + (streak && score >= GREAT ? GAIN_STREAK : 0);
    }

    /** How much wider the windows are at this CTL. */
    public static float ease(float control) {
        return EASE_MAX * Math.max(0f, Math.min(1f, control / EASE_FULL_AT));
    }

    /** Why the player can't begin fusing {@code nature} (a message), or null if they can. */
    public static Component blocker(ShinobiData data, Nature nature) {
        if (!fusable(nature)) {
            return Component.translatable("message.noirm.fusion.why.not_fusable", natureName(nature));
        }
        if (data.identity().affinity(nature) > 0f) {
            return Component.translatable("message.noirm.fusion.why.owned", natureName(nature));
        }
        if (data.arts().trialNature() != null) {
            return Component.translatable("message.noirm.fusion.why.busy", natureName(data.arts().trialNature()));
        }
        Map<Nature, Integer> best = NatureSystem.bestMastery(data);
        for (Nature part : parts(nature)) {
            if (data.identity().affinity(part) <= 0f) {
                return Component.translatable("message.noirm.fusion.why.part", natureName(part));
            }
            if (best.getOrDefault(part, 0) < PART_MASTERY) {
                return Component.translatable("message.noirm.fusion.why.mastery", natureName(part), PART_MASTERY, best.getOrDefault(part, 0));
            }
        }
        return null;
    }

    /** Begins the trial. Returns false (and tells the player why) if a rule blocks it. */
    public static boolean start(Player player, ShinobiData data, Nature nature) {
        Component why = blocker(data, nature);
        if (why != null) {
            player.displayClientMessage(why.copy().withStyle(ChatFormatting.GRAY), false);
            return false;
        }
        begin(player, data, nature);
        return true;
    }

    /** Begins the trial without checking the rules (commands, tests). */
    public static void begin(Player player, ShinobiData data, Nature nature) {
        data.arts().startTrial(nature);
        player.sendSystemMessage(Component.translatable("message.noirm.fusion.started", natureName(nature)).withStyle(ChatFormatting.GOLD));
        player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.6f, 1.2f);
        data.markPowersDirty();
    }

    /** Gives the trial up: its progress is lost. */
    public static boolean abandon(Player player, ShinobiData data) {
        Nature nature = data.arts().trialNature();
        if (nature == null) {
            return false;
        }
        data.arts().clearTrial();
        player.displayClientMessage(Component.translatable("message.noirm.fusion.abandoned", natureName(nature)).withStyle(ChatFormatting.GRAY), false);
        data.markPowersDirty();
        return true;
    }

    // ---------------------------------------------------------------- sessions

    /** Whether you stand in the setting of one of the parts. */
    public static boolean inSetting(Player player, ArtsData arts) {
        for (Nature part : arts.trialNature() == null ? List.<Nature>of() : parts(arts.trialNature())) {
            if (NatureDrills.inSetting(player, part)) {
                return true;
            }
        }
        return false;
    }

    /** {@code ticks} of meditation: the rest passes quicker. Returns whether there was a rest to shorten. */
    public static boolean rest(Player player, ShinobiData data, int ticks) {
        ArtsData arts = data.arts();
        long now = player.level().getGameTime();
        if (arts.trialNature() == null || arts.trialRest() <= now) {
            return false;
        }
        arts.setTrialRest(arts.trialRest() - (long) ticks * ((inSetting(player, arts) ? REST_IN_SETTING : REST_MEDITATING) - 1));
        if (arts.trialRest() <= now) {
            player.displayClientMessage(Component.translatable("message.noirm.fusion.rested", natureName(arts.trialNature())).withStyle(ChatFormatting.AQUA), true);
        }
        return true;
    }

    /** A session begins: it takes chakra, and the rest counts from now (leaving in the middle gains nothing). */
    public static boolean play(Player player, ShinobiData data) {
        ArtsData arts = data.arts();
        long now = player.level().getGameTime();
        if (arts.trialNature() == null || arts.trialRest() > now) {
            return false;
        }
        arts.setTrialPlaying(now);
        arts.setTrialRest(now + REST_TICKS);
        data.setChakra(data.getChakra() * (1f - SESSION_CHAKRA));
        return true;
    }

    /** The session is over with this score (0..1). Returns the points it gave (negative when it broke). */
    public static float score(Player player, ShinobiData data, float score) {
        ArtsData arts = data.arts();
        Stage stage = current(arts);
        long now = player.level().getGameTime();
        if (stage == null || arts.trialPlaying() < 0 || now - arts.trialPlaying() < SESSION_MIN_TICKS) {
            return 0f;
        }
        score = Math.max(0f, Math.min(1f, score));
        boolean streak = arts.trialLast() >= GREAT;
        arts.noteTrialScore(score);
        arts.setTrialPlaying(-1);
        if (score < BREAKS_BELOW && stage.step() != Step.ATTUNE) {
            fail(player, data);
            return -FAIL_POINTS;
        }
        float gain = gain(score, streak);
        add(player, data, gain);
        return gain;
    }

    /**
     * What your shadow clones found out about bringing the two together ({@code clone.CloneWork}): points for the stages of listening and
     * blending. The proof is yours alone, and has to be made by hand.
     */
    public static float helped(Player player, ShinobiData data, float points) {
        ArtsData arts = data.arts();
        float used = 0f;
        while (points > 0f && arts.trialNature() != null && current(arts).step() != Step.PROOF) {
            float now = Math.min(points, current(arts).needed() - arts.trialProgress());
            add(player, data, now);
            points -= now;
            used += now;
            if (now <= 0f) {
                break;
            }
        }
        return used;
    }

    /** Adds points; what a stage doesn't need goes on to the next. */
    static void add(Player player, ShinobiData data, float points) {
        ArtsData arts = data.arts();
        while (arts.trialNature() != null) {
            float after = arts.trialProgress() + points, needed = current(arts).needed();
            if (after < needed) {
                arts.setTrialProgress(after);
                effect(player, arts.trialNature(), false);
                return;
            }
            points = after - needed;
            nextStage(player, data);
        }
    }

    /** The blend broke: points lost, a burn of health and chakra. */
    public static void fail(Player player, ShinobiData data) {
        ArtsData arts = data.arts();
        arts.setTrialProgress(Math.max(0f, arts.trialProgress() - FAIL_POINTS));
        arts.addTrialFail();
        float hurt = Math.min(player.getMaxHealth() * FAIL_HEALTH, player.getHealth() - 1f);
        if (hurt > 0f) {
            player.setHealth(player.getHealth() - hurt);
        }
        data.setChakra(data.getChakra() * (1f - FAIL_CHAKRA));
        player.sendSystemMessage(Component.translatable("message.noirm.fusion.failed", natureName(arts.trialNature())).withStyle(ChatFormatting.RED));
        player.level().playSound(null, player.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.5f, 1.6f);
        effect(player, arts.trialNature(), true);
        data.markPowersDirty();
    }

    /** The stage is done: the next one, or the nature. */
    static void nextStage(Player player, ShinobiData data) {
        ArtsData arts = data.arts();
        Nature nature = arts.trialNature();
        List<Stage> stages = stages(nature);
        int next = arts.trialStage() + 1;
        if (next >= stages.size()) {
            complete(player, data);
            return;
        }
        Stage done = stages.get(arts.trialStage());
        arts.setTrialStage(next);
        player.sendSystemMessage(Component.translatable("message.noirm.fusion.stage_done", natureName(nature),
                Component.translatable(stepKey(done)), next, stages.size()).withStyle(ChatFormatting.GOLD));
        player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6f, 1.2f);
        effect(player, nature, true);
        data.markPowersDirty();
    }

    /** The trial is done: the nature is yours. */
    public static void complete(Player player, ShinobiData data) {
        Nature nature = data.arts().trialNature();
        if (nature == null) {
            return;
        }
        com.noirm.progress.FuseNaturesTrigger.fire(player, nature.name().toLowerCase(java.util.Locale.ROOT)); // "Born of Nothing"
        boolean flawless = data.arts().trialQuality() >= FLAWLESS;
        data.arts().clearTrial();
        float affinity = Clan.SECONDARY_AFFINITY;
        for (Nature part : nature.components()) {
            affinity = Math.min(affinity, data.identity().affinity(part));
        }
        NatureSystem.grant(data, nature, flawless ? Clan.SECONDARY_AFFINITY : Math.max(Clan.TRAINED_AFFINITY, affinity));
        if (flawless) {
            for (net.minecraft.resources.ResourceLocation id : com.noirm.jutsu.JutsuData.startersFor(nature)) {
                data.jutsu().raiseMastery(id, 2);
            }
        }
        player.sendSystemMessage(Component.translatable(flawless ? "message.noirm.fusion.done_flawless" : "message.noirm.fusion.done", natureName(nature)).withStyle(ChatFormatting.GOLD));
        player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.9f, 1f);
        effect(player, nature, true);
        data.markPowersDirty();
    }

    /** Commands: the current stage's progress as a share; 1 or more finishes the stage. */
    public static void setShare(Player player, ShinobiData data, float share) {
        Stage stage = current(data.arts());
        if (stage == null) {
            return;
        }
        if (share >= 1f) {
            nextStage(player, data);
        } else {
            data.arts().setTrialProgress(Math.max(0f, share) * stage.needed());
        }
    }

    // ---------------------------------------------------------------- helpers

    /** The translation key of a stage's name. */
    public static String stepKey(Stage stage) {
        return "training.noirm.fusion.step." + stage.step().name().toLowerCase(java.util.Locale.ROOT);
    }

    static Component natureName(Nature nature) {
        return Component.translatable(nature.translationKey()).withStyle(s -> s.withColor(nature.color()));
    }

    private static void effect(Player player, Nature nature, boolean big) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 hands = player.position().add(0, 0.9, 0);
        for (Nature part : parts(nature)) {
            com.noirm.vfx.ink.Ink.of(com.noirm.vfx.ink.InkKind.FLASH, com.noirm.vfx.ink.InkLook.of(part)).at(hands).size(big ? 1.6 : 0.6).life(big ? 14 : 9).seed(part.ordinal()).send(level);
        }
    }
}
