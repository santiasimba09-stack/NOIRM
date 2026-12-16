package com.noirm.master;

import com.noirm.config.NoirmConfig;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lesson trials (owner, wave "feel", docs/WAVE_FEEL.md): masters don't ask for a rank, a stat or a mastery level. Each
 * lesson has a <b>trial</b> ({@code "trial"} in the lesson's JSON): a short chain of steps of the same kinds as the
 * apprenticeship arcs ({@link Apprenticeship.Step}): a {@code story} (talk to them), a {@code drill} or {@code field}
 * task (counted from the same events as the arcs), a {@code spar} (pass their test again), an {@code errand} (bring
 * items) or a {@code wait} (days). Asking for the lesson starts it; when the last step is done, the lesson is taught
 * (if nothing else stands in the way: earlier lessons, the price; otherwise as soon as you ask again).
 *
 * <p>Several trials can run at once (one per lesson); each keeps its own step and progress ({@link State}, saved in
 * {@link MasterProgress}).
 */
public final class LessonTrials {
    private LessonTrials() {}

    /** Where a player stands in one lesson's trial. */
    public static final class State {
        public int step;
        public float progress;
        public long stepDay;
        public boolean passed;

        public CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putInt("Step", step);
            tag.putFloat("Progress", progress);
            tag.putLong("StepDay", stepDay);
            tag.putBoolean("Passed", passed);
            return tag;
        }

        public static State load(CompoundTag tag) {
            State s = new State();
            s.step = tag.getInt("Step");
            s.progress = tag.getFloat("Progress");
            s.stepDay = tag.getLong("StepDay");
            s.passed = tag.getBoolean("Passed");
            return s;
        }
    }

    /** Whether the lesson's trial is behind the player (or it has none). */
    public static boolean passed(ShinobiData data, ResourceLocation master, MasterDefinition.Lesson lesson) {
        if (!lesson.hasTrial()) {
            return true;
        }
        State s = data.masters().trial(master.toString(), lesson.id());
        return s != null && s.passed;
    }

    /** Marks every lesson trial of a master as passed (commands and tests). */
    public static void passAll(Player player, ResourceLocation master) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        MasterDefinition def = MasterData.get(master);
        if (data != null && def != null) {
            def.lessons().stream().filter(MasterDefinition.Lesson::hasTrial).forEach(l -> forcePass(data, master, l.id()));
        }
    }

    /** Marks a lesson's trial as passed without playing it (commands and tests). */
    public static void forcePass(ShinobiData data, ResourceLocation master, String lesson) {
        data.masters().startTrial(master.toString(), lesson).passed = true;
        data.markDirty();
    }

    /** "Trial 2/3: Field: defeat enemies (2/5)" while a trial runs; null if there's none, it's passed or not started. */
    public static Component blocker(ShinobiData data, ResourceLocation master, MasterDefinition.Lesson lesson) {
        if (!lesson.hasTrial()) {
            return null;
        }
        State s = data.masters().trial(master.toString(), lesson.id());
        if (s == null || s.passed) {
            return null;
        }
        Apprenticeship.Step step = current(lesson, s);
        return step == null ? null : Component.translatable("screen.noirm.master.why.trial", s.step + 1, lesson.trial().size(),
                Apprentices.describe(step, s.progress));
    }

    /** Starts (or reminds the player of) a lesson's trial. */
    public static void start(Player player, ShinobiData data, ResourceLocation master, MasterDefinition def, MasterDefinition.Lesson lesson) {
        boolean fresh = data.masters().trial(master.toString(), lesson.id()) == null;
        State s = data.masters().startTrial(master.toString(), lesson.id());
        if (fresh) {
            s.stepDay = Apprentices.day(player.level());
            player.sendSystemMessage(Component.translatable("message.noirm.master.trial_start", Component.translatable(def.name()),
                    Component.translatable(lesson.titleKey())).withStyle(ChatFormatting.AQUA));
        }
        data.markDirty();
        announce(player, lesson, s);
        // A first story step is told right away (you're talking to them now).
        talked(player, data, master, def, lesson, s);
    }

    /** Starts a field step's event for the player, when the master can send them into it (Garou's Hero Hunt). */
    @FunctionalInterface
    public interface FieldStarter {
        void start(ServerPlayer player, ResourceLocation master);
    }

    /**
     * Field steps a master starts himself when you talk to him, by the step's event: Garou sends the Hero Hunt. Other
     * field steps (a hunt mission, a village event) are found in the world and need nothing here.
     */
    public static final Map<String, FieldStarter> FIELD_STARTERS = new ConcurrentHashMap<>();

    private static Apprenticeship.Step current(MasterDefinition.Lesson lesson, State s) {
        return s.step >= 0 && s.step < lesson.trial().size() ? lesson.trial().get(s.step) : null;
    }

    private static void announce(Player player, MasterDefinition.Lesson lesson, State s) {
        Apprenticeship.Step step = current(lesson, s);
        if (step != null) {
            player.sendSystemMessage(Component.translatable("apprentice.noirm.step_now", s.step + 1, lesson.trial().size(),
                    Apprentices.describe(step, s.progress)).withStyle(ChatFormatting.GRAY));
        }
    }

    /** Finishes the current step; after the last one the trial is passed and the lesson taught if it can be. */
    public static void completeStep(Player player, ShinobiData data, ResourceLocation master, MasterDefinition def,
                                    MasterDefinition.Lesson lesson, State s) {
        s.step++;
        s.progress = 0f;
        s.stepDay = Apprentices.day(player.level());
        data.markDirty();
        if (s.step < lesson.trial().size()) {
            player.level().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.6f, 1.2f);
            announce(player, lesson, s);
            return;
        }
        s.passed = true;
        player.sendSystemMessage(Component.translatable("message.noirm.master.trial_passed", Component.translatable(lesson.titleKey()))
                .withStyle(ChatFormatting.GREEN));
        player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.6f, 1.2f);
        if (!data.masters().learned(master.toString(), lesson.id()) && MasterSystem.lessonBlocker(player, data, master, def, lesson) == null) {
            MasterSystem.learn(player, master, lesson.id());
        }
    }

    /** The running trials of one master: (lesson, state) for each started, unpassed one. */
    private static void forRunning(ShinobiData data, ResourceLocation master, MasterDefinition def,
                                   java.util.function.BiConsumer<MasterDefinition.Lesson, State> action) {
        for (MasterDefinition.Lesson lesson : def.lessons()) {
            State s = lesson.hasTrial() ? data.masters().trial(master.toString(), lesson.id()) : null;
            if (s != null && !s.passed && !data.masters().learned(master.toString(), lesson.id())) {
                action.accept(lesson, s);
            }
        }
    }

    /** The player talks to {@code master}: story steps are told, errands handed over, waits checked. */
    public static void talk(Player player, ResourceLocation master, MasterDefinition def) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null || def == null) {
            return;
        }
        forRunning(data, master, def, (lesson, s) -> talked(player, data, master, def, lesson, s));
    }

    private static void talked(Player player, ShinobiData data, ResourceLocation master, MasterDefinition def,
                               MasterDefinition.Lesson lesson, State s) {
        Apprenticeship.Step step = current(lesson, s);
        if (step == null || s.passed) {
            return;
        }
        switch (step.type()) {
            case Apprenticeship.Step.STORY -> {
                if (!step.text().isEmpty()) {
                    Apprentices.say(player, master, Component.translatable(step.text()));
                }
                completeStep(player, data, master, def, lesson, s);
            }
            case Apprenticeship.Step.ERRAND -> {
                if (Apprentices.takeErrand(player, step)) {
                    completeStep(player, data, master, def, lesson, s);
                }
            }
            case Apprenticeship.Step.WAIT -> checkWait(player, data, master, def, lesson, s);
            case Apprenticeship.Step.FIELD -> {
                FieldStarter starter = FIELD_STARTERS.get(step.event());
                if (starter != null && player instanceof ServerPlayer server) {
                    starter.start(server, master);
                }
            }
            default -> { }
        }
    }

    private static void checkWait(Player player, ShinobiData data, ResourceLocation master, MasterDefinition def,
                                  MasterDefinition.Lesson lesson, State s) {
        Apprenticeship.Step step = current(lesson, s);
        if (step != null && Apprenticeship.Step.WAIT.equals(step.type()) && Apprentices.day(player.level()) >= s.stepDay + step.days()) {
            completeStep(player, data, master, def, lesson, s);
        }
    }

    /** A spar (or the master's own kind of test) ended: a passed one completes any spar step with them. */
    public static void onSparEnded(Player player, ResourceLocation master, boolean passed) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        MasterDefinition def = master == null ? null : MasterData.get(master);
        if (!passed || data == null || def == null) {
            return;
        }
        forRunning(data, master, def, (lesson, s) -> {
            Apprenticeship.Step step = current(lesson, s);
            if (step != null && (Apprenticeship.Step.SPAR.equals(step.type()) || Apprenticeship.Step.BELL.equals(step.type()))) {
                completeStep(player, data, master, def, lesson, s);
            }
        });
    }

    /** A drill or field event (the same ones the arcs count, see {@link Apprentices#progress}). */
    public static void progress(Player player, String event, float amount) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null || player.level().isClientSide() || data.masters().trials().isEmpty()) {
            return;
        }
        for (Map.Entry<String, State> entry : List.copyOf(data.masters().trials().entrySet())) {
            State s = entry.getValue();
            if (s.passed) {
                continue;
            }
            int slash = entry.getKey().lastIndexOf('/');
            ResourceLocation master = slash < 0 ? null : ResourceLocation.tryParse(entry.getKey().substring(0, slash));
            MasterDefinition def = master == null ? null : MasterData.get(master);
            MasterDefinition.Lesson lesson = def == null ? null : def.lesson(entry.getKey().substring(slash + 1)).orElse(null);
            Apprenticeship.Step step = lesson == null ? null : current(lesson, s);
            if (step == null || !step.counted() || !event.equals(step.event())) {
                continue;
            }
            s.progress += amount * NoirmConfig.f(NoirmConfig.MASTER_LESSON_SPEED);
            data.markDirty();
            if (s.progress >= step.amount()) {
                completeStep(player, data, master, def, lesson, s);
            }
        }
    }

    /** Every few seconds: wait steps finish on their own. */
    public static void tick(Player player, ShinobiData data) {
        if (data.masters().trials().isEmpty()) {
            return;
        }
        for (Map.Entry<String, State> entry : List.copyOf(data.masters().trials().entrySet())) {
            if (entry.getValue().passed) {
                continue;
            }
            int slash = entry.getKey().lastIndexOf('/');
            ResourceLocation master = slash < 0 ? null : ResourceLocation.tryParse(entry.getKey().substring(0, slash));
            MasterDefinition def = master == null ? null : MasterData.get(master);
            MasterDefinition.Lesson lesson = def == null ? null : def.lesson(entry.getKey().substring(slash + 1)).orElse(null);
            if (lesson != null) {
                checkWait(player, data, master, def, lesson, entry.getValue());
            }
        }
    }
}
