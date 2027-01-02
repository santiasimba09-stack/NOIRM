package com.noirm.talk;

import com.noirm.combat.CombatPhase;
import com.noirm.combat.CombatState;
import com.noirm.combat.CombatStates;
import com.noirm.entity.TrainingDummy;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

/**
 * What a master sees when they have watched you fight: your last {@link #KEPT} fights, blow by blow, and what is wrong with them. Nothing here is a guess. When someone says
 * "seven of your last twenty wounds came from behind you", it was seven, and it was twenty.
 */
public final class FightEye {
    /** What is counted in a fight. New ones go at the end (they are saved by place). */
    public enum Count {
        TAKEN, LEFT, RIGHT, BACK, BY_FIST, BY_JUTSU, BY_THROWN, SWINGING, CASTING, STILL, ANSWERED, PARRIED, DODGED, LANDED, SWUNG, CAST, BROKEN, BREATHLESS, EMPTY, WON, LOST,
        OPENINGS, SAME_OPENING, COUNTERS, CLOSE_CALL
    }

    private static final Count[] COUNTS = Count.values();
    /** Fights remembered, and how long nothing must happen before one is over (ticks). */
    public static final int KEPT = 6, PEACE = 240;
    /** Less than this many blows both ways isn't a fight worth reading. */
    private static final int WORTH = 6;
    /** A blow struck this soon after an answer is a counter (ticks). */
    private static final int COUNTER_TIME = 30;

    /** One fight: the counts, and who it was against. */
    private static final class Fight {
        final int[] n = new int[COUNTS.length];
        String foe = "";

        void add(Count c, int by) {
            n[c.ordinal()] += by;
        }

        int get(Count c) {
            return n[c.ordinal()];
        }

        boolean worth() {
            return get(Count.TAKEN) + get(Count.LANDED) + get(Count.ANSWERED) + get(Count.CAST) >= WORTH;
        }
    }

    /**
     * Something wrong: how bad (0 to 1), and the numbers to say it with.
     *
     * @param n  so many
     * @param of out of so many
     */
    public record Flaw(String id, float weight, int n, int of) {
        public int percent() {
            return of <= 0 ? 0 : Math.round(100f * n / of);
        }
    }

    /** What to do about a flaw: what is counted, how much of it, how many days there are. */
    public record Cure(String event, int amount, int days) {}

    /** The cures, by flaw. Words: {@code talk.noirm.flaw.cure.<flaw>}. */
    public static final Map<String, Cure> CURES = Map.ofEntries(Map.entry("back", new Cure("answer_behind", 10, 4)), Map.entry("left", new Cure("answer_left", 12, 4)),
            Map.entry("right", new Cure("answer_right", 12, 4)), Map.entry("open", new Cure("answer", 25, 3)), Map.entry("broken", new Cure("evade", 12, 4)),
            Map.entry("greedy", new Cure("counter", 8, 4)), Map.entry("casting", new Cure("clean_cast", 8, 4)), Map.entry("breath", new Cure("run", 1200, 3)),
            Map.entry("empty", new Cure("mind", 180, 3)), Map.entry("same", new Cure("new_opening", 8, 3)), Map.entry("nojutsu", new Cure("cast", 10, 3)),
            Map.entry("onlyjutsu", new Cure("land", 30, 3)), Map.entry("jutsuhits", new Cure("dodge", 12, 4)), Map.entry("thrown", new Cure("dodge", 12, 4)),
            Map.entry("wild", new Cure("string", 8, 4)), Map.entry("still", new Cure("footwork", 400, 3)), Map.entry("legs", new Cure("run", 1500, 3)),
            Map.entry("arms", new Cure("pushup", 90, 3)), Map.entry("heart", new Cure("squat", 90, 3)), Map.entry("control", new Cure("mind", 240, 3)));

    private final Deque<Fight> past = new ArrayDeque<>();
    private Fight now = new Fight();
    private long lastBlow = Long.MIN_VALUE / 2, lastAnswer = Long.MIN_VALUE / 2;
    private ResourceLocation lastOpening;
    private final Deque<ResourceLocation> openings = new ArrayDeque<>();
    private int inARow;
    private boolean breathless, empty, close;
    private Vec3 stood;
    private double walked;

    // ------------------------------------------------------------ what happens to them

    private static FightEye of(Player player) {
        return player.level().isClientSide() ? null : ShinobiCapability.get(player).map(d -> d.talk().fights).orElse(null);
    }

    private static boolean real(Entity foe, Player player) {
        return foe instanceof LivingEntity && foe != player && !(foe instanceof TrainingDummy);
    }

    private void touch(Player player, Entity foe) {
        lastBlow = player.level().getGameTime();
        if (foe instanceof LivingEntity l && !l.getName().getString().isEmpty()) {
            now.foe = l.getName().getString();
        }
    }

    /** Where a blow comes from: {@code front}, {@code left}, {@code right} or {@code behind}. */
    public static String side(LivingEntity who, Entity from) {
        double yaw = Math.toDegrees(Math.atan2(-(from.getX() - who.getX()), from.getZ() - who.getZ()));
        float off = Mth.wrapDegrees((float) yaw - who.getYRot());
        return Math.abs(off) <= 50 ? "front" : Math.abs(off) >= 125 ? "behind" : off > 0 ? "right" : "left";
    }

    /** They were hurt. */
    public static void hurt(Player player, DamageSource source, float amount) {
        FightEye eye = of(player);
        Entity foe = source.getEntity();
        if (eye == null || amount <= 0 || !real(foe, player)) {
            return;
        }
        Fight f = eye.now;
        eye.touch(player, foe);
        f.add(Count.TAKEN, 1);
        Entity from = source.getDirectEntity() == null ? foe : source.getDirectEntity();
        switch (side(player, from)) {
            case "left" -> f.add(Count.LEFT, 1);
            case "right" -> f.add(Count.RIGHT, 1);
            case "behind" -> f.add(Count.BACK, 1);
            default -> {}
        }
        boolean jutsu = source.is(net.minecraft.world.damagesource.DamageTypes.INDIRECT_MAGIC) || source.is(net.minecraft.world.damagesource.DamageTypes.MAGIC);
        f.add(jutsu ? Count.BY_JUTSU : from instanceof Projectile ? Count.BY_THROWN : Count.BY_FIST, 1);
        CombatState state = CombatStates.getIfPresent(player);
        if (JutsuCaster.casting(player) != null) {
            f.add(Count.CASTING, 1);
        } else if (state != null && (state.phase() == CombatPhase.WINDUP || state.phase() == CombatPhase.ACTIVE || state.phase() == CombatPhase.RECOVERY)) {
            f.add(Count.SWINGING, 1);
        } else if (player.getDeltaMovement().horizontalDistanceSqr() < 0.002 && (eye.stood == null || eye.stood.distanceToSqr(player.position()) < 0.3)) {
            f.add(Count.STILL, 1);
        }
        eye.inARow = 0;
        if (player.getHealth() - amount < player.getMaxHealth() * 0.15f && !eye.close) {
            eye.close = true;
            f.add(Count.CLOSE_CALL, 1);
        }
    }

    /** They guarded, parried or dodged a blow: {@code how} is {@code guard}, {@code parry} or {@code dodge}. */
    public static void answered(Player player, Entity foe, String how) {
        FightEye eye = of(player);
        if (eye == null || foe != null && !real(foe, player)) {
            return;
        }
        eye.touch(player, foe);
        eye.lastAnswer = player.level().getGameTime();
        eye.now.add(Count.ANSWERED, 1);
        note(player, "answer", 1);
        if (!how.equals("guard")) {
            eye.now.add(how.equals("parry") ? Count.PARRIED : Count.DODGED, 1);
            note(player, "evade", 1);
            note(player, how, 1);
        }
        if (foe != null) {
            String side = side(player, foe);
            if (!side.equals("front")) {
                note(player, "answer_" + side, 1);
            }
        }
    }

    /** A blow of theirs landed. */
    public static void landed(Player player, LivingEntity on) {
        FightEye eye = of(player);
        if (eye == null || !real(on, player)) {
            return;
        }
        eye.touch(player, on);
        eye.now.add(Count.LANDED, 1);
        note(player, "land", 1);
        if (player.level().getGameTime() - eye.lastAnswer <= COUNTER_TIME) {
            eye.lastAnswer = Long.MIN_VALUE / 2;
            eye.now.add(Count.COUNTERS, 1);
            note(player, "counter", 1);
        }
        if (++eye.inARow % 3 == 0) {
            note(player, "string", 1);
        }
    }

    /** They struck at somebody ({@code opening}: the first blow of a string). */
    public static void swung(Player player, ResourceLocation move, boolean opening) {
        FightEye eye = of(player);
        if (eye == null || player.level().getGameTime() - eye.lastBlow > PEACE) {
            return;
        }
        eye.now.add(Count.SWUNG, 1);
        if (!opening) {
            return;
        }
        eye.now.add(Count.OPENINGS, 1);
        if (move.equals(eye.lastOpening)) {
            eye.now.add(Count.SAME_OPENING, 1);
        }
        eye.lastOpening = move;
        if (!eye.openings.contains(move)) {
            note(player, "new_opening", 1);
        }
        eye.openings.remove(move);
        eye.openings.addLast(move);
        if (eye.openings.size() > 2) {
            eye.openings.removeFirst();
        }
    }

    public static void cast(Player player) {
        FightEye eye = of(player);
        if (eye == null) {
            return;
        }
        long t = player.level().getGameTime();
        if (t - eye.lastBlow <= PEACE) {
            eye.now.add(Count.CAST, 1);
            note(player, "cast", 1);
            if (player.hurtTime == 0) {
                note(player, "clean_cast", 1);
            }
        }
    }

    public static void broken(LivingEntity who) {
        if (who instanceof Player player) {
            FightEye eye = of(player);
            if (eye != null) {
                eye.now.add(Count.BROKEN, 1);
            }
        }
    }

    public static void ended(Player player, boolean won) {
        FightEye eye = of(player);
        if (eye != null && (won || eye.now.worth())) { // (a knocked down player who then dies lost one fight, not two)
            eye.now.add(won ? Count.WON : Count.LOST, 1);
            if (!won) {
                eye.close();
            }
        }
    }

    /** Ten times a second from the player's tick: breath, chakra, feet, and the end of a fight. */
    public static void tick(Player player, ShinobiData data) {
        if (player.tickCount % 10 != 0) {
            return;
        }
        if (player.tickCount % 20 == 0 && quiet(player)) {
            note(player, "mind", 1);
        }
        FightEye eye = data.talk().fights;
        long t = player.level().getGameTime();
        Vec3 at = player.position();
        boolean fighting = t - eye.lastBlow <= PEACE;
        if (fighting) {
            boolean breathless = data.getStamina() < data.getMaxStamina() * 0.06f, empty = data.getUsableChakra() < data.getMaxChakra() * 0.06f;
            if (breathless && !eye.breathless) {
                eye.now.add(Count.BREATHLESS, 1);
            }
            if (empty && !eye.empty) {
                eye.now.add(Count.EMPTY, 1);
            }
            eye.breathless = breathless;
            eye.empty = empty;
            double step = eye.stood == null ? 0 : Math.sqrt(eye.stood.distanceToSqr(at));
            if (step < 8) {
                eye.walked += step;
                if (eye.walked >= 10) {
                    note(player, "footwork", (int) eye.walked);
                    eye.walked = 0;
                }
            }
        } else if (eye.now.worth()) {
            eye.close();
        } else if (eye.lastBlow > 0) {
            eye.now = new Fight();
            eye.close = false;
        }
        eye.stood = at;
    }

    /** Sitting, reading, meditating, or with a leaf on the forehead. */
    private static boolean quiet(Player player) {
        com.noirm.workout.Workouts.Session s = com.noirm.workout.Workouts.of(player);
        return com.noirm.senjutsu.Meditation.isMeditating(player) || com.noirm.training.ChakraDrills.leafStill(player)
                || s != null && List.of("sit", "read", "listen").contains(s.exercise.id())
                || player.isUsingItem() && com.noirm.workout.Books.ITEMS.values().stream().anyMatch(i -> player.getUseItem().is(i.get()));
    }

    private void close() {
        if (now.worth()) {
            past.addLast(now);
            while (past.size() > KEPT) {
                past.removeFirst();
            }
        }
        now = new Fight();
        close = false;
        inARow = 0;
        lastOpening = null;
    }

    // ------------------------------------------------------------ the plan

    /** Something a plan may be counting was done. */
    public static void note(Player player, String event, int amount) {
        ShinobiData data = player.level().isClientSide() ? null : ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return;
        }
        TalkData.Plan plan = data.talk().plan;
        if (!plan.on() || plan.ready || !plan.event.equals(event)) {
            return;
        }
        int before = plan.done;
        plan.done = Math.min(plan.target, plan.done + amount);
        if (plan.done >= plan.target) {
            plan.ready = true;
            Plans.planDone(player, data);
        } else if (plan.done * 4 / plan.target != before * 4 / plan.target) {
            Plans.planGoes(player, plan);
        }
    }

    /** Forgets the fights, so that the next reading is about the ones that come. */
    public void fresh() {
        past.clear();
        now = new Fight();
    }

    // ------------------------------------------------------------ reading them

    private List<Fight> all() {
        List<Fight> out = new ArrayList<>(past);
        if (now.worth()) {
            out.add(now);
        }
        return out;
    }

    public int fights() {
        return all().size();
    }

    /** Who the last fight was against ("" when there was none). */
    public String lastFoe() {
        List<Fight> f = all();
        return f.isEmpty() ? "" : f.get(f.size() - 1).foe;
    }

    /** All the fights together. */
    public int sum(Count c) {
        return all().stream().mapToInt(f -> f.get(c)).sum();
    }

    /** Did they win the last one (1), lose it (-1), or neither? */
    public int last() {
        List<Fight> f = all();
        if (f.isEmpty()) {
            return 0;
        }
        Fight l = f.get(f.size() - 1);
        return l.get(Count.LOST) > 0 ? -1 : l.get(Count.WON) > 0 ? 1 : 0;
    }

    private static void weigh(List<Flaw> out, String id, int n, int of, float from, float times, int least) {
        if (of >= least && n > 0 && (float) n / of >= from) {
            out.add(new Flaw(id, Math.min(1f, n * times / of), n, of));
        }
    }

    /** What is wrong, the worst first. */
    public List<Flaw> flaws(ShinobiData data) {
        List<Flaw> out = new ArrayList<>();
        int fights = fights(), taken = sum(Count.TAKEN), answered = sum(Count.ANSWERED), swung = sum(Count.SWUNG), landed = sum(Count.LANDED), cast = sum(Count.CAST);
        weigh(out, "back", sum(Count.BACK), taken, 0.28f, 1.7f, 6);
        weigh(out, "left", sum(Count.LEFT), taken, 0.4f, 1.25f, 6);
        weigh(out, "right", sum(Count.RIGHT), taken, 0.4f, 1.25f, 6);
        weigh(out, "open", taken, taken + answered, 0.7f, 0.85f, 10);
        weigh(out, "greedy", sum(Count.SWINGING), taken, 0.35f, 1.3f, 6);
        weigh(out, "casting", sum(Count.CASTING), taken, 0.2f, 2.2f, 6);
        weigh(out, "jutsuhits", sum(Count.BY_JUTSU), taken, 0.5f, 1f, 6);
        weigh(out, "thrown", sum(Count.BY_THROWN), taken, 0.35f, 1.4f, 6);
        weigh(out, "still", sum(Count.STILL), taken, 0.4f, 1.2f, 6);
        weigh(out, "broken", sum(Count.BROKEN), fights, 0.6f, 0.7f, 2);
        weigh(out, "breath", sum(Count.BREATHLESS), fights, 0.5f, 0.75f, 2);
        weigh(out, "empty", sum(Count.EMPTY), fights, 0.5f, 0.7f, 2);
        weigh(out, "same", sum(Count.SAME_OPENING), sum(Count.OPENINGS), 0.6f, 0.9f, 6);
        weigh(out, "wild", swung - Math.min(swung, landed), swung, 0.6f, 0.8f, 14);
        if (fights >= 2 && cast == 0 && landed >= 10 && !data.jutsu().known().isEmpty()) {
            out.add(new Flaw("nojutsu", 0.5f, landed, fights));
        }
        if (fights >= 2 && cast >= 8 && landed * 2 < cast) {
            out.add(new Flaw("onlyjutsu", 0.5f, cast, landed));
        }
        out.sort(Comparator.comparingDouble(f -> -f.weight()));
        return out;
    }

    /** How one flaw stands now, by its id ({@code n = 0} when it is gone). */
    public Flaw flaw(ShinobiData data, String id) {
        int taken = Math.max(1, sum(Count.TAKEN)), fights = Math.max(1, fights());
        return switch (id) {
            case "back" -> new Flaw(id, 0, sum(Count.BACK), taken);
            case "left" -> new Flaw(id, 0, sum(Count.LEFT), taken);
            case "right" -> new Flaw(id, 0, sum(Count.RIGHT), taken);
            case "open" -> new Flaw(id, 0, sum(Count.TAKEN), taken + sum(Count.ANSWERED));
            case "greedy" -> new Flaw(id, 0, sum(Count.SWINGING), taken);
            case "casting" -> new Flaw(id, 0, sum(Count.CASTING), taken);
            case "jutsuhits" -> new Flaw(id, 0, sum(Count.BY_JUTSU), taken);
            case "thrown" -> new Flaw(id, 0, sum(Count.BY_THROWN), taken);
            case "still" -> new Flaw(id, 0, sum(Count.STILL), taken);
            case "broken" -> new Flaw(id, 0, sum(Count.BROKEN), fights);
            case "breath" -> new Flaw(id, 0, sum(Count.BREATHLESS), fights);
            case "empty" -> new Flaw(id, 0, sum(Count.EMPTY), fights);
            case "same" -> new Flaw(id, 0, sum(Count.SAME_OPENING), Math.max(1, sum(Count.OPENINGS)));
            case "wild" -> new Flaw(id, 0, Math.max(0, sum(Count.SWUNG) - sum(Count.LANDED)), Math.max(1, sum(Count.SWUNG)));
            default -> new Flaw(id, 0, 0, 1);
        };
    }

    /** What the body lacks most, when there are no fights to read: {@code legs}, {@code arms}, {@code heart} or {@code control}. */
    public static String body(ShinobiData data) {
        return Map.of("legs", data.getSpeed(), "arms", data.getTaijutsu(), "heart", data.getVitality(), "control", data.getControl()).entrySet().stream()
                .min(Map.Entry.<String, Float>comparingByValue().thenComparing(Map.Entry.comparingByKey())).map(Map.Entry::getKey).orElse("legs");
    }

    /** What is good: {@code parry}, {@code dodge}, {@code guard}, {@code sharp}, {@code counter}, {@code calm}, {@code stands} or {@code heart} (always something). */
    public Flaw good() {
        List<Flaw> out = new ArrayList<>();
        int taken = sum(Count.TAKEN), answered = sum(Count.ANSWERED), all = taken + answered, swung = sum(Count.SWUNG), landed = sum(Count.LANDED);
        weigh(out, "parry", sum(Count.PARRIED), all, 0.15f, 3f, 6);
        weigh(out, "dodge", sum(Count.DODGED), all, 0.25f, 2f, 6);
        weigh(out, "guard", answered, all, 0.5f, 0.9f, 8);
        weigh(out, "sharp", Math.min(landed, swung), swung, 0.6f, 0.9f, 10);
        weigh(out, "counter", sum(Count.COUNTERS), landed, 0.2f, 2f, 8);
        if (sum(Count.CLOSE_CALL) > 0 && sum(Count.WON) > 0) {
            out.add(new Flaw("stands", 0.7f, sum(Count.CLOSE_CALL), 1));
        }
        if (fights() >= 2 && sum(Count.BREATHLESS) == 0) {
            out.add(new Flaw("calm", 0.3f, fights(), fights()));
        }
        out.sort(Comparator.comparingDouble(f -> -f.weight()));
        return out.isEmpty() ? new Flaw("heart", 0f, 0, 1) : out.get(0);
    }

    // ------------------------------------------------------------ saving

    CompoundTag save() {
        CompoundTag t = new CompoundTag();
        ListTag list = new ListTag();
        for (Fight f : all()) {
            CompoundTag one = new CompoundTag();
            one.putIntArray("n", f.n);
            one.putString("foe", f.foe);
            list.add(one);
        }
        t.put("fights", list);
        return t;
    }

    void load(CompoundTag t) {
        past.clear();
        now = new Fight();
        for (Tag each : t.getList("fights", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) each;
            Fight f = new Fight();
            int[] n = one.getIntArray("n");
            System.arraycopy(n, 0, f.n, 0, Math.min(n.length, f.n.length));
            f.foe = one.getString("foe");
            past.addLast(f);
        }
        while (past.size() > KEPT) {
            past.removeFirst();
        }
    }
}
