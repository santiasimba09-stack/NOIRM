package com.noirm.workout;

import com.noirm.Noirm;
import com.noirm.combat.CombatData;
import com.noirm.combat.CombatEffects;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.TrainingDummy;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * What a ninja does on a training ground. A day has lessons of {@link #LESSON} ticks, the same for everybody who shares the ground (worked out from the clock and the place, so
 * nobody has to remember anything): the whole class in rows before their leader, push-ups to the beat of a drum or a form together; laps round the field one behind the other; or
 * everybody on their own at the stones and the posts. Busy from dawn to the late morning and before dusk, quiet at noon, empty at night. The crew's ninjas do the same when told
 * to train.
 */
public final class NinjaDrills {
    public static final int LESSON = 900;
    /** Ticks of a lesson to get to one's place, and when it is over. */
    private static final int GATHER = 170, OVER = 840;
    private static final int SEEN_EVERY = 40;
    private static final double GROUND = 26;

    public enum Kind { ROWS, FORM, RUN, APART, NOTHING }

    private static final String[] TOGETHER = {"pushup", "squat", "situp", "jumprope", "burpee", "pushup", "handstand", "plank", "stretch"};
    private static final String[] ALONE = {"pushup_one", "handstand", "situp", "stretch", "squat", "plank", "stance"};
    private static final String[] FORM = {"strong_fist/jab", "strong_fist/straight", "strong_fist/leaf_rising_wind", "crane/snap_kick", "strong_fist/leaf_gale", "strong_fist/back_kick",
            "strong_fist/straight", "strong_fist/leaf_whirlwind"};
    private static final int FORM_BEAT = 24;

    private final SparringNinja ninja;
    private long lesson = Long.MIN_VALUE, shownAt;
    private Kind kind = Kind.NOTHING;
    private Exercise doing;
    private LiftEntity lift;
    private TrainingDummy post;
    private Vec3 place;
    private float facing;
    private int index, lap, reached;

    public NinjaDrills(SparringNinja ninja) {
        this.ninja = ninja;
    }

    /** Is it a time of day for training? */
    public static boolean busy(long dayTime) {
        long t = Math.floorMod(dayTime, 24000L);
        return t >= 23000 || t < 4600 || t >= 9200 && t < 12700;
    }

    /** The lesson of a ground at a time; {@code track}: there is a way round it. */
    public static Kind lesson(BlockPos ground, long number, int ninjas, boolean track) {
        int roll = Math.floorMod(Long.hashCode(ground.asLong() * 31 + number * 7919L) * 0x9E3779B9 >>> 7, 10);
        if (ninjas < 2) {
            return roll < 2 && track ? Kind.RUN : Kind.APART;
        }
        return roll < 3 ? Kind.ROWS : roll < 5 ? Kind.FORM : roll < 6 && track ? Kind.RUN : roll < 7 ? Kind.ROWS : Kind.APART;
    }

    public Kind kind() {
        return kind;
    }

    public Exercise doing() {
        return doing;
    }

    private static ResourceLocation form(int n) {
        return Noirm.id(FORM[Math.floorMod(n, FORM.length)]);
    }

    private net.minecraft.world.entity.player.Player leader() {
        return ninja.leaderId() == null ? null : ninja.level().getPlayerByUUID(ninja.leaderId());
    }

    private BlockPos ground() {
        List<BlockPos> route = ninja.route();
        if (!route.isEmpty()) {
            return route.get(0);
        }
        return leader() != null ? BlockPos.of(leader().getId()) : ninja.getRestrictCenter();
    }

    private Vec3 middle() {
        List<BlockPos> route = ninja.route();
        return leader() != null ? leader().position() : route.isEmpty() ? Vec3.atBottomCenterOf(ninja.getRestrictCenter()) : Vec3.atBottomCenterOf(route.get(0));
    }

    /** Which way the class looks: from the middle of the field to its first corner's side. */
    private float front() {
        List<BlockPos> route = ninja.route();
        if (leader() != null) {
            return leader().getYRot();
        }
        if (route.size() < 3) {
            return 0f;
        }
        BlockPos m = route.get(0), a = route.get(1), b = route.get(2);
        return yaw((a.getX() + b.getX()) / 2.0 - m.getX(), (a.getZ() + b.getZ()) / 2.0 - m.getZ());
    }

    private static float yaw(double dx, double dz) {
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    /** One tick of it. */
    public void tick() {
        if (!(ninja.level() instanceof ServerLevel level)) {
            return;
        }
        long now = level.getGameTime(), number = Math.floorDiv(now, LESSON);
        int at = (int) Math.floorMod(now, (long) LESSON);
        if (number != lesson) {
            stop();
            lesson = number;
            plan(level, number);
        }
        if (kind == Kind.NOTHING || at > OVER) {
            if (doing != null) {
                rest();
            }
            return;
        }
        if (kind == Kind.RUN) {
            run();
            return;
        }
        if (reached == 0) {
            boolean there = place == null || ninja.position().subtract(place).horizontalDistanceSqr() < 0.5;
            if (there || at > GATHER && ninja.position().subtract(place).horizontalDistanceSqr() < 9 || at > GATHER + 200) {
                reached = 1;
                ninja.getNavigation().stop();
                begin(now);
            } else if (ninja.getNavigation().isDone()) {
                ninja.getNavigation().moveTo(place.x, place.y, place.z, 1.0);
            }
            return;
        }
        if (kind == Kind.ROWS && at < GATHER) {
            turn();
            return; // the others are still coming
        }
        practise(level, now, number);
    }

    private void turn() {
        ninja.setYRot(Mth.rotLerp(0.3f, ninja.getYRot(), facing));
        ninja.yBodyRot = ninja.yHeadRot = ninja.getYRot();
    }

    private void plan(ServerLevel level, long number) {
        kind = Kind.NOTHING;
        place = null;
        lift = null;
        post = null;
        reached = 0;
        lap = 0;
        boolean crew = leader() != null;
        if (!crew && !busy(level.getDayTime())) {
            return;
        }
        BlockPos ground = ground();
        Vec3 middle = middle();
        List<SparringNinja> all = level.getEntitiesOfClass(SparringNinja.class, ninja.getBoundingBox().inflate(GROUND * 2, 12, GROUND * 2),
                n -> n.isAlive() && n.getTarget() == null && (crew ? n.leaderId() != null && n.leaderId().equals(ninja.leaderId()) && n.order() == ninja.order() : "TRAINEE".equals(n.villageRole()) && ground.equals(n.drills().ground())));
        all.sort(Comparator.comparingInt(Entity::getId));
        index = Math.max(0, all.indexOf(ninja));
        kind = lesson(ground, number, all.size(), ninja.route().size() >= 4 && !crew);
        float front = front();
        facing = front;
        Vec3 ahead = Vec3.directionFromRotation(0, front), side = Vec3.directionFromRotation(0, front + 90);
        switch (kind) {
            case ROWS, FORM -> {
                doing = kind == Kind.ROWS ? Exercise.get(TOGETHER[Math.floorMod(ground.hashCode() + (int) number * 5, TOGETHER.length)]) : null;
                if (index == 0 && all.size() > 2) { // the leader, before them, looking at them
                    place = middle.add(ahead.scale(3.2));
                    facing = front + 180;
                } else {
                    int i = index - (all.size() > 2 ? 1 : 0), wide = Math.min(3, all.size() - (all.size() > 2 ? 1 : 0));
                    place = middle.add(side.scale((i % 3 - (wide - 1) / 2.0) * 2.6)).add(ahead.scale(-2.6 * (i / 3)));
                }
            }
            case APART -> apart(level, middle, number);
            default -> {}
        }
        if (place != null) {
            place = stand(level, place);
        }
    }

    /** Everyone for themselves: a stone they can lift, a post nobody stands at, or the floor. */
    private void apart(ServerLevel level, Vec3 middle, long number) {
        int start = Math.floorMod(index * 3 + (int) number, 7);
        var box = new net.minecraft.world.phys.AABB(middle, middle).inflate(GROUND, 6, GROUND);
        if (start % 7 < 3) {
            List<LiftEntity> things = level.getEntitiesOfClass(LiftEntity.class, box, l -> l.holder() < 0 && !l.rough() && reps(best(l), l.kilos()) >= 2);
            things.sort(Comparator.comparingDouble(l -> -l.kilos()));
            if (index < things.size()) {
                lift = things.get(index);
                doing = best(lift);
                Vec3 to = lift.position();
                Vec3 from = to.add(Vec3.directionFromRotation(0, facing).scale(-1.1));
                place = from;
                return;
            }
        }
        if (start % 7 < 6) {
            List<TrainingDummy> posts = level.getEntitiesOfClass(TrainingDummy.class, box, d -> !d.stuff().exercise.isEmpty() && d.stuff() != TrainingDummy.Stuff.LOG && d.stuff() != TrainingDummy.Stuff.TARGET);
            posts.sort(Comparator.comparingInt(Entity::getId));
            if (index < posts.size()) {
                post = posts.get((index + (int) Math.floorMod(number, posts.size())) % posts.size());
                doing = Exercise.get(post.stuff().exercise);
                Vec3 ahead = Vec3.directionFromRotation(0, post.getYRot());
                place = post.position().add(ahead.scale(1.15));
                facing = post.getYRot() + 180;
                return;
            }
        }
        doing = Exercise.get(ALONE[Math.floorMod(index * 3 + (int) number, ALONE.length)]);
        Vec3 way = Vec3.directionFromRotation(0, index * 72f + number * 40f);
        place = middle.add(way.scale(4 + index % 2 * 2));
        facing = index * 72f;
    }

    private static Exercise best(LiftEntity thing) {
        String[] some = thing.lift().id().equals("hammer") ? new String[] {"hammer"} : thing.lift().id().equals("bar") ? new String[] {"back_squat", "press", "deadlift", "row"}
                : thing.lift().id().equals("lock") ? new String[] {"press_one", "curl", "row"} : new String[] {"press", "deadlift", "front_squat"};
        return Exercise.get(some[Math.floorMod(thing.getId(), some.length)]);
    }

    /** Repetitions this ninja has in them. */
    private int reps(Exercise e, float kilos) {
        float strength = 14f + (ninja.combatTaijutsu() + ninja.combatSpeed()) * 0.5f;
        return Load.reps(Load.press(strength) * e.mult(), Load.total(e, kilos, 0f));
    }

    /** The ground near {@code at} they can stand on. */
    private static Vec3 stand(ServerLevel level, Vec3 at) {
        BlockPos p = BlockPos.containing(at.x, at.y + 0.2, at.z);
        for (int dy : new int[] {0, 1, -1, 2, -2, 3, -3}) {
            BlockPos q = p.above(dy);
            if (level.getBlockState(q.below()).isFaceSturdy(level, q.below(), net.minecraft.core.Direction.UP) && level.getBlockState(q).getCollisionShape(level, q).isEmpty() && level.getFluidState(q).isEmpty()) {
                return new Vec3(at.x, q.getY(), at.z);
            }
        }
        return at;
    }

    private void begin(long now) {
        if (lift != null) {
            if (lift.isRemoved() || lift.holder() >= 0) {
                lift = null;
                doing = Exercise.get("pushup");
            } else {
                lift.takenBy(ninja);
            }
        }
        shownAt = 0;
    }

    /** A turn round the field. */
    private void run() {
        List<BlockPos> route = ninja.route();
        BlockPos next = route.get(1 + lap % (route.size() - 1));
        if (ninja.position().subtract(Vec3.atBottomCenterOf(next)).horizontalDistanceSqr() < 3.5 || ++reached > 220) {
            lap++;
            reached = 0;
            ninja.getNavigation().stop();
        } else if (ninja.getNavigation().isDone()) {
            ninja.getNavigation().moveTo(next.getX() + 0.5, next.getY(), next.getZ() + 0.5, 1.15 + 0.03 * (index % 4));
        }
    }

    private void practise(ServerLevel level, long now, long number) {
        turn();
        if (kind == Kind.FORM) {
            if (now % FORM_BEAT == 0) {
                var move = CombatData.move(form((int) (now / FORM_BEAT)));
                if (move != null) {
                    move.animation().ifPresent(a -> CombatEffects.play(ninja, a, FORM_BEAT));
                }
                beat(level, now / FORM_BEAT % 4 == 0 ? 0.8f : 1.1f);
            }
            return;
        }
        if (doing == null) {
            return;
        }
        float rate = 0.8f / doing.pace();
        if (now - shownAt >= SEEN_EVERY) {
            shownAt = now;
            ninja.setDrill(doing.id());
            GymPackets.showNear(ninja, new GymPackets.Show(ninja.getId(), doing.id(), lift == null ? "" : lift.lift().id(), lift == null ? 0f : lift.kilos(), facing, rate));
        }
        if (doing.kind() != Exercise.Kind.HOLD && (int) (now * (double) rate) != (int) ((now - 1) * (double) rate)) {
            if (post != null) {
                Posts.struckBy(post, ninja);
            } else {
                beat(level, 0.85f);
            }
        }
    }

    /** The drum the class moves to. */
    private void beat(ServerLevel level, float pitch) {
        if (leader() != null && level.getRandom().nextInt(3) == 0) { // the crew grows by it
            com.noirm.ally.AllyTraining.onDrill(ninja);
        }
        if (index == 0 && (kind == Kind.ROWS || kind == Kind.FORM)) {
            level.playSound(null, ninja.blockPosition(), SoundEvents.NOTE_BLOCK_BASEDRUM.value(), SoundSource.NEUTRAL, 0.55f, pitch);
        }
    }

    private void rest() {
        if (doing != null || lift != null) {
            GymPackets.showNear(ninja, new GymPackets.Show(ninja.getId(), "", "", 0f));
        }
        if (lift != null && lift.holder() == ninja.getId()) {
            lift.letGo(ninja, false);
        }
        ninja.setDrill("");
        doing = null;
        lift = null;
        post = null;
    }

    /** They stop: a fight, the night, another order. */
    public void stop() {
        rest();
        kind = Kind.NOTHING;
        lesson = Long.MIN_VALUE;
    }
}
