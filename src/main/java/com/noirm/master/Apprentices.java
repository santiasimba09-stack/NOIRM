package com.noirm.master;

import com.noirm.config.NoirmConfig;
import com.noirm.entity.MasterNinja;
import com.noirm.entity.ShadowClone;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.training.CloneTraining;
import com.noirm.training.TrainingSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The apprenticeship with a canon master (wave "masters", part 1; docs/WAVE_MASTERS.md, section A).
 *
 * <p><b>Bond</b> rises through five tiers ({@link #TIERS}): stranger → acquaintance → student → disciple → successor.
 * Talking once a day, gifts (each master has loves, likes and dislikes), lessons, finished arcs, spars, homework and
 * fighting beside them raise it. Before you pass their test it stops just short of "student".
 *
 * <p><b>Arcs</b> ({@link Apprenticeship.Arc}) are chains of typed steps that wait for you: a drill, a field task, a
 * spar, a story beat, an errand, a few days' wait, the bell test. Drill steps go faster with shadow clones training
 * beside you (at a fatigue cost, as in canon). Finishing an arc opens the lessons marked with it.
 *
 * <p><b>The master's eye:</b> after every spar they name a habit they saw and set homework; finish it in
 * {@link #HOMEWORK_DAYS} days for a bonus. <b>Graduation</b> gives a title, their outfit and a final gift.
 *
 * <p>Numbers at the top (docs/TUNING.md); the lesson pace is the config option {@code masters.lessonSpeed}.
 */
public final class Apprentices {
    /** Bond needed for each tier: stranger, acquaintance, student, disciple, successor. */
    public static final float[] TIERS = {0f, 10f, 30f, 70f, 150f};
    public static final int STRANGER = 0, ACQUAINTANCE = 1, STUDENT = 2, DISCIPLE = 3, SUCCESSOR = 4;
    public static final String[] TIER_NAMES = {"stranger", "acquaintance", "student", "disciple", "successor"};
    /** Bond from a loved, liked, plain and disliked gift (one gift a day). */
    public static final float GIFT_LOVED = 8f, GIFT_LIKED = 4f, GIFT_PLAIN = 1f, GIFT_DISLIKED = -3f;
    /** Bond from the first talk of the day, a lesson learned, a spar passed, homework done, a kill beside them. */
    public static final float TALK_BOND = 2f, LESSON_BOND = 5f, SPAR_BOND = 2f, HOMEWORK_BOND = 4f, FIGHT_BOND = 0.5f;
    /** Stat XP homework gives (to the stat the habit was about). */
    public static final float HOMEWORK_XP = 15f;
    /** Days to finish homework. */
    public static final int HOMEWORK_DAYS = 3;
    /** Fatigue per unit of drill progress each helping clone adds. */
    public static final float CLONE_LESSON_FATIGUE = 0.3f;

    /**
     * Where the master's eye gets a player's habits. The pattern memory (combat wave) can plug in here; until then
     * the spar's own counts are read ({@link MasterNinja#sparStats}).
     */
    public static java.util.function.Function<Player, String> habitSource;

    private Apprentices() {}

    // ================================================================ basics

    /** The in-game day (overworld day time / 24000). */
    public static long day(Level level) {
        var server = level.getServer();
        Level overworld = server == null ? level : server.overworld();
        return overworld.getDayTime() / 24000L;
    }

    public static boolean isCanon(MasterDefinition def) {
        return def != null && def.apprentice() != null;
    }

    public static int tier(float bond) {
        int tier = 0;
        for (int i = 0; i < TIERS.length; i++) {
            if (bond >= TIERS[i]) {
                tier = i;
            }
        }
        return tier;
    }

    public static Component tierName(int tier) {
        return Component.translatable("apprentice.noirm.tier." + TIER_NAMES[Math.max(0, Math.min(tier, TIER_NAMES.length - 1))]);
    }

    public static ApprenticeRecord record(ShinobiData data, ResourceLocation master) {
        return data.masters().apprentice(master.toString());
    }

    private static String path(ResourceLocation id) {
        return id.getPath();
    }

    /** "Kakashi: <text>" in chat, in the master's colour. */
    public static void say(Player player, ResourceLocation master, Component text) {
        MasterDefinition def = MasterData.get(master);
        Component name = Component.translatable(def == null ? master.toString() : def.name()).withStyle(ChatFormatting.GOLD);
        player.sendSystemMessage(Component.translatable("apprentice.noirm.says", name, text).withStyle(ChatFormatting.WHITE));
    }

    // ================================================================ bond

    /** Adds bond (negative takes it), capped below "student" until their test is passed. Announces a new tier. */
    public static void addBond(Player player, ShinobiData data, ResourceLocation master, float amount) {
        MasterDefinition def = MasterData.get(master);
        if (!isCanon(def)) {
            return;
        }
        ApprenticeRecord rec = record(data, master);
        int before = tier(rec.bond);
        float cap = data.masters().passed(master.toString()) ? Float.MAX_VALUE : TIERS[STUDENT] - 0.01f;
        rec.bond = Math.max(0f, Math.min(cap, rec.bond + amount * (amount > 0 ? NoirmConfig.f(NoirmConfig.MASTER_BOND_SPEED) : 1f)));
        int after = tier(rec.bond);
        if (after > before) {
            player.sendSystemMessage(Component.translatable("apprentice.noirm.tier_up", Component.translatable(def.name()), tierName(after))
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
            player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6f, 0.9f);
        }
        data.markDirty();
    }

    /** Passing their test makes you a student: the bond jumps to at least that tier. */
    public static void onTestPassed(Player player, ShinobiData data, ResourceLocation master) {
        MasterDefinition def = MasterData.get(master);
        if (!isCanon(def)) {
            return;
        }
        ApprenticeRecord rec = record(data, master);
        if (rec.bond < TIERS[STUDENT]) {
            addBond(player, data, master, TIERS[STUDENT] - rec.bond);
        }
        rec.bellFails = 0;
        ensureArc(player, data, master, def, rec);
    }

    /**
     * A gift (the held stack, one item taken). One gift a day counts. Returns whether it was taken.
     */
    public static boolean gift(Player player, MasterNinja master, ItemStack stack) {
        MasterDefinition def = master.definition();
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        ResourceLocation id = master.masterId();
        if (!isCanon(def) || data == null || id == null || stack.isEmpty()) {
            return false;
        }
        ApprenticeRecord rec = record(data, id);
        long today = day(player.level());
        if (rec.lastGiftDay == today) {
            player.displayClientMessage(Component.translatable("apprentice.noirm.gift.already").withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        Item item = stack.getItem();
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(item);
        int taste = key == null ? 0 : def.apprentice().taste(key);
        for (TasteOverride override : tasteOverrides) {
            Integer t = override.taste(id, stack);
            if (t != null) {
                taste = t;
            }
        }
        rec.lastGiftDay = today;
        stack.shrink(1);
        float bond = switch (taste) {
            case 2 -> GIFT_LOVED;
            case 1 -> GIFT_LIKED;
            case -1 -> GIFT_DISLIKED;
            default -> GIFT_PLAIN;
        };
        String reaction = switch (taste) {
            case 2 -> "loved";
            case 1 -> "liked";
            case -1 -> "disliked";
            default -> "plain";
        };
        say(player, id, Component.translatable("master.noirm." + path(id) + ".gift." + reaction));
        addBond(player, data, id, bond);
        for (GiftListener listener : giftListeners) {
            listener.gifted(player, data, id, rec, taste);
        }
        return true;
    }

    /** Why {@code player} can't take this master's test (or spar) now: a grudge, a rival, too little bond. Null if they can. */
    public static Component testBlocker(Player player, ShinobiData data, ResourceLocation master, MasterDefinition def) {
        if (!isCanon(def)) {
            return null;
        }
        ApprenticeRecord rec = data.masters().apprenticeIfAny(master.toString());
        long today = day(player.level());
        if (rec != null && rec.grudgeUntil > today) {
            return Component.translatable("screen.noirm.master.why.grudge", rec.grudgeUntil - today);
        }
        Component rival = rivalBlocker(data.masters(), master, def.apprentice());
        if (rival != null) {
            return rival;
        }
        if (!data.masters().passed(master.toString()) && (rec == null || rec.bond < TIERS[ACQUAINTANCE])) {
            return Component.translatable("screen.noirm.master.why.bond", tierName(ACQUAINTANCE));
        }
        return null;
    }

    /**
     * Rivalry: a master refuses a pupil (anyone who passed the test) of a rival, either way round (their
     * {@code rivals} list, or the other master's list naming them).
     */
    public static Component rivalBlocker(MasterProgress progress, ResourceLocation master, Apprenticeship app) {
        for (String other : progress.passedTests()) {
            ResourceLocation otherId = ResourceLocation.tryParse(other);
            if (otherId == null || otherId.equals(master)) {
                continue;
            }
            MasterDefinition otherDef = MasterData.get(otherId);
            boolean theyHate = app != null && app.rivals().contains(otherId);
            boolean hatedBy = otherDef != null && otherDef.apprentice() != null && otherDef.apprentice().rivals().contains(master);
            if (theyHate || hatedBy) {
                return Component.translatable("screen.noirm.master.why.rival",
                        Component.translatable(otherDef == null ? other : otherDef.name()));
            }
        }
        return null;
    }

    /** Extra rules for a canon master's lesson: the grudge, rivals and the arc it needs. Null if none apply. */
    public static Component lessonBlocker(ShinobiData data, ResourceLocation master, MasterDefinition def, MasterDefinition.Lesson lesson,
                                          Long today) {
        ApprenticeRecord grudge = data.masters().apprenticeIfAny(master.toString());
        if (today != null && grudge != null && grudge.grudgeUntil > today) {
            return Component.translatable("screen.noirm.master.why.grudge", grudge.grudgeUntil - today);
        }
        if (!lesson.arc().isEmpty()) {
            ApprenticeRecord rec = data.masters().apprenticeIfAny(master.toString());
            if (rec == null || !rec.arcsDone.contains(lesson.arc())) {
                return Component.translatable("screen.noirm.master.why.arc", Component.translatable("arc.noirm." + master.getPath() + "." + lesson.arc()));
            }
        }
        if (!isCanon(def)) {
            return null;
        }
        ApprenticeRecord rec = data.masters().apprenticeIfAny(master.toString());
        if (today != null && rec != null && rec.grudgeUntil > today) {
            return Component.translatable("screen.noirm.master.why.grudge", rec.grudgeUntil - today);
        }
        return rivalBlocker(data.masters(), master, def.apprentice());
    }

    public static void onLessonLearned(Player player, ShinobiData data, ResourceLocation master) {
        addBond(player, data, master, LESSON_BOND);
    }

    // ================================================================ talking

    /**
     * The player talks to them (opens their screen): the first talk of the day raises the bond (with an excuse if
     * they're the kind who turns up late); story, errand and wait steps move on; a new arc starts; graduation.
     */
    public static void talk(ServerPlayer player, MasterNinja master) {
        MasterDefinition def = master.definition();
        ResourceLocation id = master.masterId();
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (!isCanon(def) || data == null || id == null) {
            return;
        }
        Apprenticeship app = def.apprentice();
        ApprenticeRecord rec = record(data, id);
        long today = day(player.level());
        if (rec.lastTalkDay != today) {
            rec.lastTalkDay = today;
            if (app.excuses() > 0 && master.cameLate()) {
                int n = 1 + player.getRandom().nextInt(app.excuses());
                say(player, id, Component.translatable("master.noirm." + path(id) + ".excuse." + n));
            }
            if (rec.grudgeUntil <= today) {
                addBond(player, data, id, TALK_BOND);
            }
        }
        if (rec.grudgeUntil > today) {
            say(player, id, Component.translatable("master.noirm." + path(id) + ".grudge"));
            return;
        }
        checkHomework(player, rec, today);
        for (TalkListener listener : talkListeners) {
            if (listener.talk(player, master, data, rec)) {
                return; // a master's own scene took the talk (Jiraiya's impress test, the late arc...)
            }
        }
        if (!data.masters().passed(id.toString())) {
            return;
        }
        ensureArc(player, data, id, def, rec);
        Apprenticeship.Step step = currentStep(def, rec);
        if (step != null) {
            switch (step.type()) {
                case Apprenticeship.Step.STORY -> {
                    if (!step.text().isEmpty()) {
                        say(player, id, Component.translatable(step.text()));
                    }
                    completeStep(player, data, id, def, rec);
                }
                case Apprenticeship.Step.ERRAND -> {
                    if (takeErrand(player, step)) {
                        completeStep(player, data, id, def, rec);
                    }
                }
                case Apprenticeship.Step.WAIT -> checkWait(player, data, id, def, rec, today);
                case Apprenticeship.Step.CHOICE -> offerChoice(player, id, step);
                default -> { }
            }
        }
        tryGraduate(player, data, id, def, rec);
    }

    /** A choice step: the master says the step's text and lists its answers as clickable lines. */
    public static void offerChoice(Player player, ResourceLocation master, Apprenticeship.Step step) {
        if (!step.text().isEmpty()) {
            say(player, master, Component.translatable(step.text()));
        }
        String base = "master.noirm." + path(master) + ".choice." + step.flag() + ".";
        for (Apprenticeship.Option option : step.options()) {
            String run = "/noirm master choose " + master + " " + option.id();
            player.sendSystemMessage(Component.literal("  \u25b8 ").withStyle(ChatFormatting.GOLD)
                    .append(Component.translatable(base + option.id()).withStyle(s -> s.withColor(ChatFormatting.YELLOW).withUnderlined(true)
                            .withClickEvent(new net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.RUN_COMMAND, run))
                            .withHoverEvent(new net.minecraft.network.chat.HoverEvent(net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT,
                                    Component.translatable("apprentice.noirm.choose_hint"))))));
        }
    }

    /**
     * The player picked {@code optionId} on the current choice step with {@code master} (the clickable chat line). Returns
     * whether it counted. Other systems can listen to choices through {@link #choiceListeners}.
     */
    public static boolean choose(Player player, ResourceLocation master, String optionId) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        MasterDefinition def = MasterData.get(master);
        if (data == null || !isCanon(def)) {
            return false;
        }
        for (ChoiceListener listener : choiceListeners) {
            if (listener.choose(player, data, master, optionId)) {
                return true;
            }
        }
        ApprenticeRecord rec = record(data, master);
        Apprenticeship.Step step = currentStep(def, rec);
        if (step == null || !Apprenticeship.Step.CHOICE.equals(step.type())) {
            return false;
        }
        Apprenticeship.Option option = step.option(optionId).orElse(null);
        if (option == null) {
            return false;
        }
        rec.setFlag(step.flag(), option.id());
        say(player, master, Component.translatable("master.noirm." + path(master) + ".choice." + step.flag() + "." + option.id() + ".reply"));
        if (option.bond() != 0f) {
            addBond(player, data, master, option.bond());
        }
        completeStep(player, data, master, def, rec);
        return true;
    }

    /** Something besides a choice step that answers clickable lines (the impress test, the novel, the late arc). */
    @FunctionalInterface
    public interface ChoiceListener {
        boolean choose(Player player, ShinobiData data, ResourceLocation master, String option);
    }

    public static final List<ChoiceListener> choiceListeners = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** A master's own scenes on a talk (before arcs move on). Return true to take the whole talk. */
    @FunctionalInterface
    public interface TalkListener {
        boolean talk(ServerPlayer player, MasterNinja master, ShinobiData data, ApprenticeRecord rec);
    }

    public static final List<TalkListener> talkListeners = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** A gift's taste for a master decided by the stack itself (a novel with your name in it): -1, 0, 1, 2 or null. */
    @FunctionalInterface
    public interface TasteOverride {
        Integer taste(ResourceLocation master, ItemStack stack);
    }

    /** A gift was given (after the bond): {@code taste} as {@link Apprenticeship#taste}. */
    @FunctionalInterface
    public interface GiftListener {
        void gifted(Player player, ShinobiData data, ResourceLocation master, ApprenticeRecord rec, int taste);
    }

    public static final List<GiftListener> giftListeners = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static final List<TasteOverride> tasteOverrides = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** An arc was finished (after its rewards and graduation). */
    @FunctionalInterface
    public interface ArcListener {
        void finished(Player player, ShinobiData data, ResourceLocation master, ApprenticeRecord rec, String arc);
    }

    public static final List<ArcListener> arcListeners = new java.util.concurrent.CopyOnWriteArrayList<>();

    static boolean takeErrand(Player player, Apprenticeship.Step step) {
        Item item = step.item().map(ForgeRegistries.ITEMS::getValue).orElse(null);
        if (item == null) {
            return true;
        }
        int have = 0;
        for (ItemStack s : player.getInventory().items) {
            if (s.is(item)) {
                have += s.getCount();
            }
        }
        if (have < step.count() && !player.getAbilities().instabuild) {
            return false;
        }
        int left = step.count();
        for (ItemStack s : player.getInventory().items) {
            if (left > 0 && s.is(item)) {
                int take = Math.min(left, s.getCount());
                s.shrink(take);
                left -= take;
            }
        }
        return true;
    }

    // ================================================================ arcs and steps

    public static Apprenticeship.Arc currentArc(MasterDefinition def, ApprenticeRecord rec) {
        if (!isCanon(def) || rec.arc.isEmpty()) {
            return null;
        }
        return def.apprentice().arc(rec.arc).orElse(null);
    }

    public static Apprenticeship.Step currentStep(MasterDefinition def, ApprenticeRecord rec) {
        Apprenticeship.Arc arc = currentArc(def, rec);
        return arc == null || rec.step < 0 || rec.step >= arc.steps().size() ? null : arc.steps().get(rec.step);
    }

    /** Why an arc isn't offered yet (null if it is). */
    public static Component arcBlocker(ShinobiData data, ResourceLocation master, ApprenticeRecord rec, Apprenticeship.Arc arc) {
        if (!data.masters().passed(master.toString())) {
            return Component.translatable("screen.noirm.master.why.test");
        }
        if (tier(rec.bond) < arc.bond()) {
            return Component.translatable("screen.noirm.master.why.bond", tierName(arc.bond()));
        }
        for (String before : arc.after()) {
            if (!rec.arcsDone.contains(before)) {
                return Component.translatable("screen.noirm.master.why.arc", Component.translatable("arc.noirm." + master.getPath() + "." + before));
            }
        }
        if (arc.sharingan() > 0 && data.eyes().sharinganStage() < arc.sharingan()) {
            return Component.translatable("screen.noirm.master.why.sharingan", arc.sharingan());
        }
        if (arc.mangekyo() && !data.eyes().hasMangekyo()) {
            return Component.translatable("screen.noirm.master.why.mangekyo");
        }
        if (arc.borrowedEye() && !data.eyes().isTransplanted()) {
            return Component.translatable("screen.noirm.master.why.borrowed_eye");
        }
        return null;
    }

    /** If no arc is in progress, starts the first one that's offered. Returns whether one is in progress. */
    public static boolean ensureArc(Player player, ShinobiData data, ResourceLocation master, MasterDefinition def, ApprenticeRecord rec) {
        if (currentArc(def, rec) != null && !rec.arcsDone.contains(rec.arc)) {
            return true;
        }
        rec.arc = "";
        for (Apprenticeship.Arc arc : def.apprentice().arcs()) {
            if (!rec.arcsDone.contains(arc.id()) && arcBlocker(data, master, rec, arc) == null) {
                startArc(player, data, master, rec, arc);
                return true;
            }
        }
        return false;
    }

    /** Starts {@code arc} at its first step (also used by the command). */
    public static void startArc(Player player, ShinobiData data, ResourceLocation master, ApprenticeRecord rec, Apprenticeship.Arc arc) {
        rec.arc = arc.id();
        rec.step = 0;
        rec.progress = 0f;
        rec.stepDay = day(player.level());
        rec.cloneRemark = false;
        data.markDirty();
        player.sendSystemMessage(Component.translatable("apprentice.noirm.arc_start", Component.translatable(arc.titleKey(master)))
                .withStyle(ChatFormatting.AQUA));
        announceStep(player, master, MasterData.get(master), rec);
    }

    private static void announceStep(Player player, ResourceLocation master, MasterDefinition def, ApprenticeRecord rec) {
        Apprenticeship.Arc arc = currentArc(def, rec);
        Apprenticeship.Step step = currentStep(def, rec);
        if (arc == null || step == null) {
            return;
        }
        player.sendSystemMessage(Component.translatable("apprentice.noirm.step_now", rec.step + 1, arc.steps().size(), describe(step, rec))
                .withStyle(ChatFormatting.GRAY));
    }

    /** Finishes the current step and moves on (finishing the arc after its last step). */
    public static void completeStep(Player player, ShinobiData data, ResourceLocation master, MasterDefinition def, ApprenticeRecord rec) {
        Apprenticeship.Arc arc = currentArc(def, rec);
        if (arc == null) {
            return;
        }
        rec.step++;
        rec.progress = 0f;
        rec.stepDay = day(player.level());
        rec.cloneRemark = false;
        data.markDirty();
        if (rec.step >= arc.steps().size()) {
            finishArc(player, data, master, def, rec, arc);
        } else {
            player.level().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.6f, 1.2f);
            announceStep(player, master, def, rec);
        }
    }

    private static void finishArc(Player player, ShinobiData data, ResourceLocation master, MasterDefinition def, ApprenticeRecord rec,
                                  Apprenticeship.Arc arc) {
        rec.arcsDone.add(arc.id());
        rec.arc = "";
        rec.step = 0;
        player.sendSystemMessage(Component.translatable("apprentice.noirm.arc_done", Component.translatable(arc.titleKey(master)))
                .withStyle(ChatFormatting.GREEN));
        player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.6f, 1.2f);
        for (Map.Entry<String, Float> xp : arc.xp().entrySet()) {
            try {
                TrainingSystem.grant(player, TrainingSystem.Stat.valueOf(xp.getKey().toUpperCase(Locale.ROOT)), xp.getValue());
            } catch (IllegalArgumentException ignored) {
                // an unknown stat name in the JSON: nothing to give
            }
        }
        addBond(player, data, master, arc.bondReward());
        // The lessons this arc opened: learned at once when nothing else stands in the way.
        for (MasterDefinition.Lesson lesson : def.lessons()) {
            if (arc.id().equals(lesson.arc()) && !data.masters().learned(master.toString(), lesson.id())
                    && MasterSystem.lessonBlocker(player, data, master, def, lesson) == null) {
                MasterSystem.learn(player, master, lesson.id());
            }
        }
        ensureArc(player, data, master, def, rec);
        tryGraduate(player, data, master, def, rec);
        for (ArcListener listener : arcListeners) {
            listener.finished(player, data, master, rec, arc.id());
        }
        data.markDirty();
        data.markPowersDirty();
    }

    private static void checkWait(Player player, ShinobiData data, ResourceLocation master, MasterDefinition def, ApprenticeRecord rec, long today) {
        Apprenticeship.Step step = currentStep(def, rec);
        if (step != null && Apprenticeship.Step.WAIT.equals(step.type()) && today >= rec.stepDay + step.days()) {
            completeStep(player, data, master, def, rec);
        }
    }

    /** Every few seconds from the player tick: wait steps finish on their own once the days have passed. */
    public static void tick(Player player, ShinobiData data) {
        if (data.masters().apprentices().isEmpty()) {
            return;
        }
        long today = day(player.level());
        for (var entry : List.copyOf(data.masters().apprentices().entrySet())) {
            ResourceLocation id = ResourceLocation.tryParse(entry.getKey());
            MasterDefinition def = id == null ? null : MasterData.get(id);
            if (isCanon(def)) {
                checkWait(player, data, id, def, entry.getValue(), today);
                checkHomework(player, entry.getValue(), today);
            }
        }
    }

    // ================================================================ progress from events

    /**
     * Something happened that a drill or field step may be waiting for ({@code event}, e.g. {@code tree_climb},
     * {@code kill_ninja}, {@code jutsu:noirm:raiton/chidori}); {@code amount} is seconds or a count.
     */
    public static void progress(Player player, String event, float amount) {
        LessonTrials.progress(player, event, amount); // the lesson trials listen to the same events (wave "feel")
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null || data.masters().apprentices().isEmpty() || player.level().isClientSide()) {
            return;
        }
        for (var entry : List.copyOf(data.masters().apprentices().entrySet())) {
            ResourceLocation id = ResourceLocation.tryParse(entry.getKey());
            MasterDefinition def = id == null ? null : MasterData.get(id);
            ApprenticeRecord rec = entry.getValue();
            Apprenticeship.Step step = isCanon(def) ? currentStep(def, rec) : null;
            if (step == null || !step.counted() || !event.equals(step.event())) {
                continue;
            }
            float gain = amount * NoirmConfig.f(NoirmConfig.MASTER_LESSON_SPEED);
            if (Apprenticeship.Step.DRILL.equals(step.type())) {
                int clones = helpingClones(player);
                if (clones > 0 && !CloneTraining.tooTiredForClones(player)) {
                    gain *= 1f + clones * CloneTraining.CLONE_TRAIN_SHARE * CloneTraining.memoryFactor(player);
                    CloneTraining.addFatigue(player, amount * clones * CLONE_LESSON_FATIGUE);
                    if (!rec.cloneRemark) {
                        rec.cloneRemark = true;
                        say(player, id, Component.translatable("master.noirm." + id.getPath() + ".clones"));
                    }
                }
            }
            rec.progress += gain;
            data.markDirty();
            if (rec.progress >= step.amount()) {
                completeStep(player, data, id, def, rec);
            }
        }
    }

    /** Your shadow clones near you that aren't fighting: they drill alongside you. */
    public static int helpingClones(Player player) {
        return player.level().getEntitiesOfClass(ShadowClone.class, player.getBoundingBox().inflate(CloneTraining.TRAIN_RANGE),
                c -> c.isOwnedBy(player) && c.isAlive() && c.getTarget() == null).size();
    }

    // ================================================================ spars and the master's eye

    /** After a spar with a canon master: the spar step, the bond, and the master's eye on your habits. */
    public static void onSparEnded(Player player, MasterNinja master, boolean passed, boolean bell) {
        MasterDefinition def = master.definition();
        ResourceLocation id = master.masterId();
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (!isCanon(def) || data == null || id == null || !data.masters().passed(id.toString())) {
            return;
        }
        ApprenticeRecord rec = record(data, id);
        if (passed) {
            addBond(player, data, id, SPAR_BOND);
            Apprenticeship.Step step = currentStep(def, rec);
            String wanted = bell ? Apprenticeship.Step.BELL : Apprenticeship.Step.SPAR;
            if (step != null && wanted.equals(step.type())) {
                completeStep(player, data, id, def, rec);
            }
        }
        if (!bell) {
            masterEye(player, master, rec);
        }
    }

    /**
     * Names the habit the master saw in the spar and sets homework: {@code guards} (you trade blows instead of
     * guarding), {@code hits} (you rarely land clean), {@code jutsu} (you forget your jutsu), {@code dodges} (you only
     * turtle), or {@code predictable} when the pattern memory caught you repeating yourself (homework: clean hits).
     * A custom source can replace both ({@link #habitSource}).
     */
    public static void masterEye(Player player, MasterNinja master, ApprenticeRecord rec) {
        String habit = habitSource == null ? null : habitSource.apply(player);
        String seen = null;
        if (habit == null && com.noirm.combat.PatternMemory.patternsRead(master, player) > 0) {
            seen = "predictable"; // the pattern memory caught a repeated opener, string or jutsu: mix it up
            habit = "hits";
        }
        if (habit == null) {
            habit = habitOf(master.sparStats());
        }
        com.noirm.combat.PatternMemory.forget(master); // a fresh eye for the next spar
        ResourceLocation id = master.masterId();
        if (habit == null || id == null) {
            return;
        }
        int target = switch (habit) {
            case "guards" -> 8;
            case "hits" -> 10;
            case "jutsu" -> 5;
            default -> 6;
        };
        rec.homework = habit;
        rec.homeworkTarget = target;
        rec.homeworkDone = 0;
        rec.homeworkUntil = day(player.level()) + HOMEWORK_DAYS;
        say(player, id, Component.translatable("apprentice.noirm.eye." + (seen != null ? seen : habit)));
        player.sendSystemMessage(Component.translatable("apprentice.noirm.homework", Component.translatable("apprentice.noirm.homework." + habit, target),
                HOMEWORK_DAYS).withStyle(ChatFormatting.YELLOW));
    }

    /** The habit a spar showed: hits taken vs guards, clean hits, jutsu used. */
    public static String habitOf(MasterNinja.SparStats s) {
        if (s.taken() >= 4 && s.guards() < s.taken() / 2) {
            return "guards";
        }
        if (s.guards() >= 6 && s.landed() < 3) {
            return "dodges";
        }
        if (s.jutsu() == 0 && s.landed() >= 3) {
            return "jutsu";
        }
        return "hits";
    }

    /** Homework progress ({@code hits}, {@code guards}, {@code dodges}, {@code jutsu}). */
    public static void homework(Player player, String kind) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null || data.masters().apprentices().isEmpty()) {
            return;
        }
        long today = day(player.level());
        for (var entry : List.copyOf(data.masters().apprentices().entrySet())) {
            ApprenticeRecord rec = entry.getValue();
            if (!kind.equals(rec.homework) || rec.homeworkUntil < today) {
                continue;
            }
            rec.homeworkDone++;
            data.markDirty();
            if (rec.homeworkDone >= rec.homeworkTarget) {
                ResourceLocation id = ResourceLocation.tryParse(entry.getKey());
                if (id == null) {
                    continue;
                }
                rec.clearHomework();
                player.sendSystemMessage(Component.translatable("apprentice.noirm.homework_done").withStyle(ChatFormatting.GREEN));
                addBond(player, data, id, HOMEWORK_BOND);
                TrainingSystem.Stat stat = switch (kind) {
                    case "guards" -> TrainingSystem.Stat.DURABILITY;
                    case "dodges" -> TrainingSystem.Stat.SPEED;
                    case "jutsu" -> TrainingSystem.Stat.RESERVES;
                    default -> TrainingSystem.Stat.TAIJUTSU;
                };
                TrainingSystem.grant(player, stat, HOMEWORK_XP);
            }
        }
    }

    private static void checkHomework(Player player, ApprenticeRecord rec, long today) {
        if (rec.hasHomework() && rec.homeworkUntil < today) {
            rec.clearHomework();
            player.sendSystemMessage(Component.translatable("apprentice.noirm.homework_late").withStyle(ChatFormatting.GRAY));
        }
    }

    // ================================================================ graduation

    /** Whether the graduation's arcs are done and the bond is at least "disciple". */
    public static boolean canGraduate(MasterDefinition def, ApprenticeRecord rec) {
        if (!isCanon(def) || rec.graduated) {
            return false;
        }
        Apprenticeship.Graduation g = def.apprentice().graduation();
        return !g.arcs().isEmpty() && rec.arcsDone.containsAll(g.arcs()) && tier(rec.bond) >= DISCIPLE;
    }

    /** Graduates when ready: the title, the outfit and the final gift, and the bond to "successor". */
    public static boolean tryGraduate(Player player, ShinobiData data, ResourceLocation master, MasterDefinition def, ApprenticeRecord rec) {
        if (!canGraduate(def, rec)) {
            return false;
        }
        Apprenticeship.Graduation g = def.apprentice().graduation();
        rec.graduated = true;
        if (!g.title().isEmpty()) {
            data.masters().addTitle(g.title());
        }
        for (ResourceLocation itemId : g.items()) {
            Item item = ForgeRegistries.ITEMS.getValue(itemId);
            if (item != null && item != net.minecraft.world.item.Items.AIR) {
                ItemStack stack = new ItemStack(item);
                if (!player.getInventory().add(stack)) {
                    player.drop(stack, false);
                }
            }
        }
        if (rec.bond < TIERS[SUCCESSOR]) {
            rec.bond = TIERS[SUCCESSOR];
        }
        say(player, master, Component.translatable("master.noirm." + master.getPath() + ".graduation"));
        MutableComponent title = Component.translatable(g.title().isEmpty() ? def.name() : g.title()).withStyle(ChatFormatting.GOLD);
        player.sendSystemMessage(Component.translatable("apprentice.noirm.graduated", title).withStyle(ChatFormatting.GOLD));
        if (player instanceof ServerPlayer sp) {
            sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(10, 60, 20));
            sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(title));
            sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(Component.translatable("apprentice.noirm.graduated_sub")));
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1f, 0.8f);
        data.markDirty();
        return true;
    }

    // ================================================================ text for the screen and the Handbook

    /** A step in one line: "Drill: climb trees with chakra (12/60 s)". */
    public static Component describe(Apprenticeship.Step step, ApprenticeRecord rec) {
        return describe(step, rec.progress);
    }

    /** As above, with the progress on a counted step given directly (lesson trials keep their own). */
    public static Component describe(Apprenticeship.Step step, float progress) {
        String type = step.type();
        if (step.counted()) {
            Component what = eventName(step.event());
            return Component.translatable("apprentice.noirm.step." + type, what, (int) Math.floor(progress), (int) step.amount());
        }
        if (Apprenticeship.Step.WAIT.equals(type)) {
            return Component.translatable("apprentice.noirm.step.wait", step.days());
        }
        if (Apprenticeship.Step.ERRAND.equals(type)) {
            Item item = step.item().map(ForgeRegistries.ITEMS::getValue).orElse(null);
            return Component.translatable("apprentice.noirm.step.errand", step.count(),
                    item == null ? Component.literal("?") : Component.translatable(item.getDescriptionId()));
        }
        return Component.translatable("apprentice.noirm.step." + type);
    }

    /** An event's name: "jutsu:<id>" → "cast <jutsu name>", else {@code apprentice.noirm.event.<event>}. */
    public static Component eventName(String event) {
        if (event.startsWith("jutsu:")) {
            ResourceLocation jutsu = ResourceLocation.tryParse(event.substring(6));
            return Component.translatable("apprentice.noirm.event.jutsu", jutsu == null ? Component.literal(event)
                    : com.noirm.dojutsu.Sharingan.jutsuName(jutsu));
        }
        return Component.translatable("apprentice.noirm.event." + event);
    }

    /** The lines the master screen shows under the greeting: bond, the arc and step, homework, a grudge. */
    public static List<Component> status(Player player, ShinobiData data, ResourceLocation master, MasterDefinition def) {
        List<Component> lines = new ArrayList<>();
        if (!isCanon(def)) {
            return lines;
        }
        ApprenticeRecord rec = data.masters().apprenticeIfAny(master.toString());
        float bond = rec == null ? 0f : rec.bond;
        int tier = tier(bond);
        lines.add(Component.translatable("apprentice.noirm.bond_line", tierName(tier), (int) bond,
                tier + 1 < TIERS.length ? (int) TIERS[tier + 1] : (int) TIERS[tier]));
        if (rec == null) {
            return lines;
        }
        long today = day(player.level());
        if (rec.grudgeUntil > today) {
            lines.add(Component.translatable("apprentice.noirm.grudge_line", rec.grudgeUntil - today).withStyle(ChatFormatting.RED));
        }
        if (rec.graduated) {
            Apprenticeship.Graduation g = def.apprentice().graduation();
            lines.add(Component.translatable("apprentice.noirm.graduated_line", Component.translatable(g.title())).withStyle(ChatFormatting.GOLD));
        }
        Apprenticeship.Arc arc = currentArc(def, rec);
        Apprenticeship.Step step = currentStep(def, rec);
        if (arc != null && step != null) {
            lines.add(Component.translatable("apprentice.noirm.arc_line", Component.translatable(arc.titleKey(master)), rec.step + 1,
                    arc.steps().size(), describe(step, rec)));
        } else if (data.masters().passed(master.toString())) {
            lines.add(Component.translatable(canGraduate(def, rec) ? "apprentice.noirm.ready_to_graduate" : "apprentice.noirm.no_arc"));
        }
        if (rec.hasHomework()) {
            lines.add(Component.translatable("apprentice.noirm.homework_line", Component.translatable("apprentice.noirm.homework." + rec.homework,
                    rec.homeworkTarget), rec.homeworkDone, rec.homeworkTarget, Math.max(0, rec.homeworkUntil - today)));
        }
        return lines;
    }

    /** The Handbook's "Masters" pages: each canon master you've met (or heard of), with your progress and lore. */
    public static List<Component> journal(Player player) {
        List<Component> lines = new ArrayList<>();
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return lines;
        }
        long today = day(player.level());
        MasterWorld world = player.getServer() == null ? null : MasterWorld.of(player.getServer());
        for (var entry : MasterData.all().entrySet()) {
            MasterDefinition def = entry.getValue();
            if (!isCanon(def)) {
                continue;
            }
            ResourceLocation id = entry.getKey();
            Apprenticeship app = def.apprentice();
            ApprenticeRecord rec = data.masters().apprenticeIfAny(id.toString());
            lines.add(Component.translatable(def.name()).withStyle(ChatFormatting.BOLD));
            if (rec == null) {
                lines.add(Component.translatable("master.noirm." + id.getPath() + ".rumour"));
                lines.add(Component.empty());
                continue;
            }
            lines.addAll(status(player, data, id, def));
            lines.add(Component.translatable(data.masters().passed(id.toString()) ? "apprentice.noirm.test_passed" : "apprentice.noirm.test_not_yet",
                    Component.translatable("master.noirm." + id.getPath() + ".test")));
            int tier = tier(rec.bond);
            if (tier >= ACQUAINTANCE) {
                lines.add(Component.translatable("apprentice.noirm.likes", items(app.likes())));
                lines.add(Component.translatable("apprentice.noirm.dislikes", items(app.dislikes())));
            }
            if (tier >= STUDENT) {
                lines.add(Component.translatable("apprentice.noirm.loves", items(app.loves())));
            }
            if (!rec.arcsDone.isEmpty()) {
                MutableComponent done = Component.empty();
                int n = 0;
                for (String a : rec.arcsDone) {
                    if (n++ > 0) {
                        done.append(", ");
                    }
                    done.append(Component.translatable("arc.noirm." + id.getPath() + "." + a));
                }
                lines.add(Component.translatable("apprentice.noirm.arcs_done", done));
            }
            if (world != null && world.isDead(id, today)) {
                lines.add(Component.translatable("apprentice.noirm.dead_line", world.returnDay(id) - today).withStyle(ChatFormatting.DARK_RED));
            }
            for (int n = 1; n <= Math.min(app.lore(), tier); n++) {
                lines.add(Component.translatable("master.noirm." + id.getPath() + ".lore." + n).withStyle(ChatFormatting.ITALIC));
            }
            lines.add(Component.empty());
        }
        for (String title : data.masters().titles()) {
            lines.add(Component.translatable("apprentice.noirm.title_line", Component.translatable(title)).withStyle(ChatFormatting.GOLD));
        }
        return lines;
    }

    private static Component items(List<ResourceLocation> ids) {
        MutableComponent line = Component.empty();
        int n = 0;
        for (ResourceLocation itemId : ids) {
            Item item = ForgeRegistries.ITEMS.getValue(itemId);
            if (item == null || item == net.minecraft.world.item.Items.AIR) {
                continue;
            }
            if (n++ > 0) {
                line.append(", ");
            }
            line.append(Component.translatable(item.getDescriptionId()));
        }
        return n == 0 ? Component.literal("-") : line;
    }
}
