package com.noirm.master;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A canon master's long apprenticeship (wave "masters", docs/WAVE_MASTERS.md, section A): the optional
 * {@code "apprenticeship"} object of a master's JSON. The classic masters (Guy, Rensai, Tsubaki, the Stone Hermit)
 * have none and work as before. The rules live in {@link Apprentices}; the world side (roaming, rumours, boss,
 * help) in {@link MasterWorld}, {@link MasterRoaming}, {@link MasterBoss}.
 *
 * @param loves      gifts they love (bond +{@link Apprentices#GIFT_LOVED})
 * @param likes      gifts they like (+{@link Apprentices#GIFT_LIKED})
 * @param dislikes   gifts they dislike ({@link Apprentices#GIFT_DISLIKED}); anything else is a polite +1
 * @param rivals     masters who won't share a pupil with this one: a pupil (test passed) of a rival is refused
 * @param home       where they're found: {@code "memorial_stone"} (Leaf-style villages), or "" (only by command)
 * @param routine    when they're about (day ticks) and how late they turn up
 * @param excuses    how many excuse lines they have ({@code master.noirm.<id>.excuse.<n>}, n from 1); 0 = always on time
 * @param lore       how many lore notes the Handbook unlocks by bond ({@code master.noirm.<id>.lore.<n>}, tier n)
 * @param arcs       lesson arcs, in the order they're offered
 * @param graduation what finishing the apprenticeship takes and gives
 * @param boss       how they fight for real (legend tier), and how long they stay dead and hold a grudge
 * @param help       chance (at the disciple tier; scaled per tier) they come to their pupil's aid when downed or ambushed
 */
public record Apprenticeship(List<ResourceLocation> loves, List<ResourceLocation> likes, List<ResourceLocation> dislikes,
                             List<ResourceLocation> rivals, String home, Routine routine, int excuses, int lore,
                             List<Arc> arcs, Graduation graduation, Boss boss, float help) {

    public static final Codec<Apprenticeship> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.listOf().optionalFieldOf("loves", List.of()).forGetter(Apprenticeship::loves),
            ResourceLocation.CODEC.listOf().optionalFieldOf("likes", List.of()).forGetter(Apprenticeship::likes),
            ResourceLocation.CODEC.listOf().optionalFieldOf("dislikes", List.of()).forGetter(Apprenticeship::dislikes),
            ResourceLocation.CODEC.listOf().optionalFieldOf("rivals", List.of()).forGetter(Apprenticeship::rivals),
            Codec.STRING.optionalFieldOf("home", "").forGetter(Apprenticeship::home),
            Routine.CODEC.optionalFieldOf("routine", Routine.DEFAULT).forGetter(Apprenticeship::routine),
            Codec.intRange(0, 64).optionalFieldOf("excuses", 0).forGetter(Apprenticeship::excuses),
            Codec.intRange(0, 5).optionalFieldOf("lore", 0).forGetter(Apprenticeship::lore),
            Arc.CODEC.listOf().optionalFieldOf("arcs", List.of()).forGetter(Apprenticeship::arcs),
            Graduation.CODEC.optionalFieldOf("graduation", Graduation.NONE).forGetter(Apprenticeship::graduation),
            Boss.CODEC.optionalFieldOf("boss", Boss.DEFAULT).forGetter(Apprenticeship::boss),
            Codec.floatRange(0, 1).optionalFieldOf("help", 0.25f).forGetter(Apprenticeship::help)
    ).apply(i, Apprenticeship::new));

    public Optional<Arc> arc(String id) {
        return arcs.stream().filter(a -> a.id().equals(id)).findFirst();
    }

    /** -1 for a disliked gift, 2 for a loved one, 1 for a liked one, 0 for anything else. */
    public int taste(ResourceLocation item) {
        return dislikes.contains(item) ? -1 : loves.contains(item) ? 2 : likes.contains(item) ? 1 : 0;
    }

    /**
     * When they're about, in day ticks (0 = sunrise, 6000 = noon, 12000 = sunset): they arrive at {@code arrive}
     * plus a late {@code lateMin..lateMax} ticks, and leave at {@code leave}.
     */
    public record Routine(int arrive, int leave, int lateMin, int lateMax) {
        public static final Routine DEFAULT = new Routine(0, 12000, 0, 0);
        public static final Codec<Routine> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, 23999).optionalFieldOf("arrive", 0).forGetter(Routine::arrive),
                Codec.intRange(0, 23999).optionalFieldOf("leave", 12000).forGetter(Routine::leave),
                Codec.intRange(0, 12000).optionalFieldOf("late_min", 0).forGetter(Routine::lateMin),
                Codec.intRange(0, 12000).optionalFieldOf("late_max", 0).forGetter(Routine::lateMax)
        ).apply(i, Routine::new));

        /** Whether day tick {@code time} (0..23999) is within their hours (late arrival included). */
        public boolean about(long time, int late) {
            long t = Math.floorMod(time, 24000L);
            long from = (arrive + late) % 24000L;
            return from <= leave ? t >= from && t < leave : t >= from || t < leave;
        }
    }

    /**
     * A lesson arc: a chain of steps, offered once the bond (a tier, {@link Apprentices#TIERS}) and the earlier
     * arcs allow, and the eyes if it needs them. Finishing it raises the bond by {@code bondReward}, grants
     * {@code xp} (stat → XP) and opens the master's lessons marked {@code "arc": "<id>"} (learned at once when they can be).
     */
    public record Arc(String id, int bond, List<String> after, int sharingan, boolean mangekyo, boolean borrowedEye, List<Step> steps,
                      float bondReward, Map<String, Float> xp) {
        public static final Codec<Arc> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Arc::id),
                Codec.intRange(0, 4).optionalFieldOf("bond", 2).forGetter(Arc::bond),
                Codec.STRING.listOf().optionalFieldOf("after", List.of()).forGetter(Arc::after),
                Codec.intRange(0, 3).optionalFieldOf("sharingan", 0).forGetter(Arc::sharingan),
                Codec.BOOL.optionalFieldOf("mangekyo", false).forGetter(Arc::mangekyo),
                Codec.BOOL.optionalFieldOf("borrowed_eye", false).forGetter(Arc::borrowedEye),
                Step.CODEC.listOf().fieldOf("steps").forGetter(Arc::steps),
                Codec.floatRange(0, 1000).optionalFieldOf("bond_reward", 8f).forGetter(Arc::bondReward),
                Codec.unboundedMap(Codec.STRING, Codec.floatRange(0, 10000)).optionalFieldOf("xp", Map.of()).forGetter(Arc::xp)
        ).apply(i, Arc::new));

        public String titleKey(ResourceLocation master) {
            return "arc.noirm." + master.getPath() + "." + id;
        }
    }

    /**
     * One step of an arc. Types:
     * <ul>
     *   <li>{@code story}: dialogue ({@code text}); done when you next talk to them;</li>
     *   <li>{@code drill}: a minigame on our existing controls: {@code event} ({@code tree_climb}, {@code water_walk},
     *       {@code sprint}, {@code leaf}: seconds; {@code jutsu:<id>}: casts) × {@code amount}. Shadow clones speed it up;</li>
     *   <li>{@code field}: do something in the world: {@code event} ({@code kill}, {@code kill_ninja}, {@code crew_kill},
     *       {@code copy}, {@code revive}, {@code jutsu_hit:<id>}) × {@code amount};</li>
     *   <li>{@code spar}: pass a spar with them (they fight harder each arc);</li>
     *   <li>{@code errand}: bring {@code count} × {@code item} (taken when you talk to them);</li>
     *   <li>{@code wait}: {@code days} in-game days pass;</li>
     *   <li>{@code bell}: pass the bell test (the test itself, or a harder rerun later);</li>
     *   <li>{@code choice}: they say {@code text} and offer {@code options} (clickable in chat); the answer goes into the
     *       record's {@code flag} and moves the bond (wave "Jiraiya").</li>
     * </ul>
     */
    public record Step(String type, String event, float amount, int days, Optional<ResourceLocation> item, int count, String text,
                       String flag, List<Option> options) {
        public static final Codec<Step> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("type").forGetter(Step::type),
                Codec.STRING.optionalFieldOf("event", "").forGetter(Step::event),
                Codec.floatRange(0, 100000).optionalFieldOf("amount", 1f).forGetter(Step::amount),
                Codec.intRange(0, 365).optionalFieldOf("days", 1).forGetter(Step::days),
                ResourceLocation.CODEC.optionalFieldOf("item").forGetter(Step::item),
                Codec.intRange(1, 64 * 36).optionalFieldOf("count", 1).forGetter(Step::count),
                Codec.STRING.optionalFieldOf("text", "").forGetter(Step::text),
                Codec.STRING.optionalFieldOf("flag", "").forGetter(Step::flag),
                Option.CODEC.listOf().optionalFieldOf("options", List.of()).forGetter(Step::options)
        ).apply(i, Step::new));

        /** Old-style steps (no choice). */
        public Step(String type, String event, float amount, int days, Optional<ResourceLocation> item, int count, String text) {
            this(type, event, amount, days, item, count, text, "", List.of());
        }

        public static final String STORY = "story", DRILL = "drill", FIELD = "field", SPAR = "spar", ERRAND = "errand",
                WAIT = "wait", BELL = "bell", CHOICE = "choice";

        /** Whether progress comes from events (drill and field steps). */
        public boolean counted() {
            return DRILL.equals(type) || FIELD.equals(type);
        }

        public Optional<Option> option(String id) {
            return options.stream().filter(o -> o.id().equals(id)).findFirst();
        }
    }

    /**
     * One answer of a {@code choice} step: shown as a clickable line ({@code master.noirm.<master>.choice.<flag>.<id>}),
     * answered by the master ({@code ...<id>.reply}); choosing it sets the step's {@code flag} to {@code id} and moves
     * the bond by {@code bond}.
     */
    public record Option(String id, float bond) {
        public static final Codec<Option> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Option::id),
                Codec.floatRange(-100, 100).optionalFieldOf("bond", 0f).forGetter(Option::bond)
        ).apply(i, Option::new));
    }

    /** Graduation: finish {@code arcs} (and reach the disciple tier) to earn {@code title} and {@code items}. */
    public record Graduation(List<String> arcs, String title, List<ResourceLocation> items) {
        public static final Graduation NONE = new Graduation(List.of(), "", List.of());
        public static final Codec<Graduation> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.listOf().optionalFieldOf("arcs", List.of()).forGetter(Graduation::arcs),
                Codec.STRING.optionalFieldOf("title", "").forGetter(Graduation::title),
                ResourceLocation.CODEC.listOf().optionalFieldOf("items", List.of()).forGetter(Graduation::items)
        ).apply(i, Graduation::new));
    }

    /**
     * The real fight (legend tier). {@code stats} replace theirs; {@code jutsu} is what they cast; {@code pack} ninken
     * answer at half health; {@code evasion} is the chance a hit meets a substitution log instead. Killed, they're gone
     * {@code returnDays} in-game days; their killer gets no lessons for {@code grudgeDays}.
     */
    public record Boss(MasterDefinition.Stats stats, List<ResourceLocation> jutsu, int pack, float evasion, int returnDays, int grudgeDays) {
        public static final Boss DEFAULT = new Boss(new MasterDefinition.Stats(200, 200, 200), List.of(), 0, 0.2f, 5, 10);
        public static final Codec<Boss> CODEC = RecordCodecBuilder.create(i -> i.group(
                MasterDefinition.Stats.CODEC.optionalFieldOf("stats", DEFAULT.stats).forGetter(Boss::stats),
                ResourceLocation.CODEC.listOf().optionalFieldOf("jutsu", List.of()).forGetter(Boss::jutsu),
                Codec.intRange(0, 8).optionalFieldOf("pack", 0).forGetter(Boss::pack),
                Codec.floatRange(0, 0.9f).optionalFieldOf("evasion", 0.2f).forGetter(Boss::evasion),
                Codec.intRange(0, 365).optionalFieldOf("return_days", 5).forGetter(Boss::returnDays),
                Codec.intRange(0, 365).optionalFieldOf("grudge_days", 10).forGetter(Boss::grudgeDays)
        ).apply(i, Boss::new));
    }
}
