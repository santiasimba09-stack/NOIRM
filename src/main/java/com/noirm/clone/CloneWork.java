package com.noirm.clone;

import com.noirm.Noirm;
import com.noirm.clan.Nature;
import com.noirm.combat.CombatData;
import com.noirm.combat.CombatEffects;
import com.noirm.entity.ShadowClone;
import com.noirm.entity.TrainingDummy;
import com.noirm.jutsu.JutsuData;
import com.noirm.jutsu.JutsuDefinition;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.senjutsu.Meditation;
import com.noirm.senjutsu.Sage;
import com.noirm.vfx.ink.Ink;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import com.noirm.workout.Exercise;
import com.noirm.workout.GymPackets;
import com.noirm.workout.Posts;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * One clone at its job ({@link CloneJob}): it walks to its place in the group, does the thing for everybody to see, and keeps what it
 * learns until it pops ({@code training.CloneTraining.Memories}). Every second of it costs a little of the chakra it was made of.
 */
public final class CloneWork {
    /** How long a clone with work of its own holds together: ten minutes. */
    public static final int LIFE = 12000;
    /** The share of its chakra a clone uses up in a minute of work. */
    public static final float UPKEEP = 0.07f;
    /** Two at it together learn a quarter more. */
    public static final float SPARRING = 1.25f;
    /** Practice of a jutsu in a minute, as casts of it, by rank (E and D, C, B, A, S). */
    public static final float[] CASTS = {3f, 2.4f, 1.8f, 1.2f, 0.7f};
    /** Seconds of a nature's drill in a minute, and points toward two natures becoming one. */
    public static final float NATURE_SECONDS = 50f, FUSION_POINTS = 5f;
    /** Nature energy: as you gather it yourself, times this. */
    public static final float SENJUTSU = 1f;
    private static final double GUARDS = 14, LAP = 9, SCOUTS = 72;

    private static final String[] BODY = {"pushup", "squat", "situp", "handstand", "burpee", "plank"};
    private static final String[] FORM = {"strong_fist/jab", "strong_fist/straight", "strong_fist/leaf_rising_wind", "crane/snap_kick", "strong_fist/leaf_gale", "strong_fist/back_kick"};
    private static final int BEAT = 26, TURN = 600;

    private final ShadowClone clone;
    private CloneJob.Order order = CloneJob.Order.NONE;
    /** Where they were told to, and this one's own spot there. */
    private Vec3 middle = Vec3.ZERO, spot = Vec3.ZERO;
    private float facing;
    private int index, seconds, step;
    private ShadowClone mate;
    private TrainingDummy dummy;
    private String shown = "";
    private long shownAt;
    private float natureFactor = 1f;
    private boolean there;

    public CloneWork(ShadowClone clone) {
        this.clone = clone;
    }

    public CloneJob.Order order() {
        return order;
    }

    public CloneJob job() {
        return order.job();
    }

    /** Seconds it has been at it. */
    public int seconds() {
        return seconds;
    }

    /** Told what to do, as number {@code index} of {@code count}, all of them around {@code middle} and looking as {@code yaw}. */
    public void begin(CloneJob.Order order, Vec3 middle, float yaw, int index, int count) {
        rest();
        this.order = order;
        this.middle = middle;
        this.index = index;
        seconds = step = 0;
        there = false;
        mate = null;
        dummy = null;
        facing = yaw;
        Vec3 ahead = Vec3.directionFromRotation(0, yaw), side = Vec3.directionFromRotation(0, yaw + 90);
        int wide = Math.max(1, Math.min(6, (int) Math.ceil(Math.sqrt(count * 1.6))));
        double gap = job() == CloneJob.TAIJUTSU ? 2.6 : 2.2;
        int row = index / wide, in = index % wide, here = Math.min(wide, count - row * wide);
        spot = middle.add(ahead.scale(3 + row * gap)).add(side.scale((in - (here - 1) / 2.0) * gap));
        if (job() == CloneJob.GUARD) { // all round the place, looking out
            float a = yaw + index * 360f / Math.max(1, count);
            spot = count == 1 ? clone.position() : middle.add(Vec3.directionFromRotation(0, a).scale(2.5 + count * 0.15));
            facing = a;
        }
        spot = stand(spot);
        clone.getNavigation().stop();
        clone.setTarget(null);
    }

    /** Two who spar face each other, an arm's length apart. */
    void pair(ShadowClone other, boolean first) {
        mate = other;
        Vec3 side = Vec3.directionFromRotation(0, facing + 90);
        Vec3 between = spot.add(other.work().spot).scale(0.5);
        spot = stand(between.add(side.scale(first ? -0.75 : 0.75)));
        facing = first ? facing + 90 : facing - 90;
    }

    private Vec3 stand(Vec3 at) {
        BlockPos p = BlockPos.containing(at.x, at.y + 0.2, at.z);
        for (int dy : new int[] {0, 1, -1, 2, -2, 3, -3, 4, -4}) {
            BlockPos q = p.above(dy);
            var level = clone.level();
            if (level.getBlockState(q.below()).isFaceSturdy(level, q.below(), Direction.UP) && level.getBlockState(q).getCollisionShape(level, q).isEmpty()
                    && level.getFluidState(q).isEmpty()) {
                return new Vec3(at.x, q.getY(), at.z);
            }
        }
        return clone.position();
    }

    /** One tick of it, when nobody has to be fought. */
    public void tick(Player owner) {
        if (!(clone.level() instanceof ServerLevel level) || !job().works()) {
            return;
        }
        switch (job()) {
            case GUARD -> {
                go(1.1);
                if (there) {
                    look(facing + 35f * Mth.sin(clone.tickCount * 0.02f + index));
                }
            }
            case SCOUT -> wander(SCOUTS, 1.35);
            case RUN -> wander(LAP, 1.25);
            default -> {
                go(1.15);
                if (there) {
                    at(level, owner);
                }
            }
        }
        if (clone.tickCount % 20 == 0 && (there || !job().stays())) {
            seconds++;
            learn(owner);
            if (!clone.spend(UPKEEP / 60f)) {
                clone.dispel(); // nothing left to hold it together
            }
        }
    }

    /** To its place; {@link #there} once it is. */
    private void go(double speed) {
        double off = clone.position().subtract(spot).horizontalDistanceSqr();
        if (there ? off < 2.25 : off < 0.35 || off < 4 && clone.tickCount - asked > 120) {
            if (!there) {
                there = true;
                clone.getNavigation().stop();
            }
            return;
        }
        if (there) {
            there = false;
            rest();
        }
        if (clone.getNavigation().isDone() || clone.tickCount % 40 == 0) {
            if (clone.getNavigation().isDone()) {
                asked = asked == 0 ? clone.tickCount : asked;
            }
            clone.getNavigation().moveTo(spot.x, spot.y, spot.z, speed);
        }
    }

    private int asked;

    private void look(float yaw) {
        clone.setYRot(Mth.rotLerp(0.3f, clone.getYRot(), yaw));
        clone.yBodyRot = clone.yHeadRot = clone.getYRot();
    }

    /** Round and round {@code wide} blocks from the middle; a scout's rounds grow. */
    private void wander(double wide, double speed) {
        clone.setSprinting(true);
        if (clone.getNavigation().isDone() || clone.tickCount - asked > 160) {
            asked = clone.tickCount;
            step++;
            boolean scout = job() == CloneJob.SCOUT;
            double far = scout ? Math.min(wide, 24 + step * 6) : wide + index % 3 * 1.8;
            double angle = Math.toRadians(index * (scout ? 137.5 : 25) + step * (scout ? 50 : 40));
            int x = Mth.floor(middle.x + Math.cos(angle) * far), z = Mth.floor(middle.z + Math.sin(angle) * far);
            if (clone.level().hasChunkAt(new BlockPos(x, 0, z))) {
                int y = clone.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                Vec3 to = scout || Math.abs(y - middle.y) < 8 ? new Vec3(x + 0.5, y, z + 0.5) : stand(new Vec3(x + 0.5, middle.y, z + 0.5));
                clone.getNavigation().moveTo(to.x, to.y, to.z, speed);
            }
        }
        if (job() == CloneJob.SCOUT && clone.tickCount % 20 == 0) {
            for (Mob mob : clone.level().getEntitiesOfClass(Mob.class, clone.getBoundingBox().inflate(20, 12, 20), this::worthTelling)) {
                clone.memories().saw(mob.getDisplayName(), mob.blockPosition());
            }
        }
    }

    private boolean worthTelling(Mob mob) {
        return mob.isAlive() && !(mob instanceof ShadowClone) && !com.noirm.ally.Crew.sameSide(clone, mob)
                && (mob instanceof Enemy && mob.getMaxHealth() >= 40 || mob instanceof com.noirm.entity.SparringNinja || mob instanceof com.noirm.entity.TailedBeast);
    }

    /** Somebody a guard has to stop. */
    public LivingEntity intruder(LivingEntity owner) {
        return clone.level().getEntitiesOfClass(Mob.class, new net.minecraft.world.phys.AABB(middle, middle).inflate(GUARDS, 8, GUARDS),
                        m -> m.isAlive() && !com.noirm.ally.Crew.sameSide(clone, m) && (m instanceof Enemy && !(m instanceof net.minecraft.world.entity.NeutralMob n && !n.isAngry())
                                || m.getTarget() == owner || m.getTarget() instanceof ShadowClone c && c.isOwnedBy(owner)))
                .stream().min(Comparator.comparingDouble(clone::distanceToSqr)).orElse(null);
    }

    // ------------------------------------------------------------------ at it

    private void at(ServerLevel level, Player owner) {
        long now = level.getGameTime();
        look(facing);
        switch (job()) {
            case STRENGTH -> {
                show(BODY[Math.floorMod(index + seconds / (TURN / 20), BODY.length)], 0.8f);
            }
            case TAIJUTSU -> taijutsu(level, now);
            case CONTROL -> {
                show(seconds / 30 % 2 == 0 ? "leaves" : "seals", 0.02f);
                if (now % 30 == index * 7 % 30) {
                    Ink.of(InkKind.RINGS, InkLook.CHAKRA).at(clone.position().add(0, 0.05, 0)).size(0.7).life(16).send(level);
                }
            }
            case JUTSU -> jutsu(level, now);
            case NATURE -> {
                show("leaves", 0.02f);
                if (now % 40 == index * 7 % 40) {
                    Ink.of(InkKind.GATHER, InkLook.of(CloneOrders.nature(order))).at(clone.position().add(0, 1.15, 0).add(Vec3.directionFromRotation(0, clone.getYRot()).scale(0.4))).size(0.35).life(22).send(level);
                }
            }
            case SENJUTSU -> {
                if (now - shownAt >= Meditation.ANIMATION_RESEND || shown.isEmpty()) {
                    shownAt = now;
                    shown = "meditate";
                    CombatEffects.play(clone, Meditation.ANIMATION, Meditation.ANIMATION_TICKS);
                }
                if (now % 50 == index * 7 % 50) {
                    Ink.of(InkKind.LINES_UP, InkLook.COLOR).edge(0xE8A050).at(clone.position().add(0, 0.05, 0)).size(0.7).life(24).send(level);
                }
            }
            default -> {}
        }
    }

    private void show(String exercise, float often) {
        Exercise e = Exercise.get(exercise);
        long now = clone.level().getGameTime();
        if (e == null || exercise.equals(shown) && now - shownAt < 40) {
            return;
        }
        shownAt = now;
        shown = exercise;
        clone.setDrill(exercise);
        GymPackets.showTo(clone, new GymPackets.Show(clone.getId(), exercise, "", 0f, facing, often >= 0.5f ? often / e.pace() : 1f / e.pace()));
    }

    private void taijutsu(ServerLevel level, long now) {
        boolean two = mate != null && mate.isAlive() && mate.work().mate == clone && mate.work().there && mate.work().job() == CloneJob.TAIJUTSU;
        if (mate == null && dummy == null && seconds % 10 == 0) { // a post nobody stands at
            List<TrainingDummy> posts = level.getEntitiesOfClass(TrainingDummy.class, clone.getBoundingBox().inflate(10), TrainingDummy::isAlive);
            posts.sort(Comparator.comparingInt(net.minecraft.world.entity.Entity::getId));
            if (index < posts.size()) {
                dummy = posts.get(index);
                Vec3 off = clone.position().subtract(dummy.position()).multiply(1, 0, 1);
                off = off.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : off.normalize();
                spot = stand(dummy.position().add(off.scale(1.25)));
                facing = (float) Math.toDegrees(Math.atan2(off.x, -off.z));
                there = false;
                return;
            }
        }
        if (now % BEAT != 0) {
            return;
        }
        long beat = now / BEAT;
        boolean mine = !two || (beat + (clone.getId() < mate.getId() ? 0 : 1)) % 2 == 0;
        if (!mine) { // turned aside
            CombatEffects.play(clone, Noirm.id(beat % 3 == 0 ? "dodge_step_back" : beat % 3 == 1 ? "dodge_sway_back" : "dodge_sway_left"), BEAT - 6);
            return;
        }
        var move = CombatData.move(Noirm.id(FORM[(int) Math.floorMod(beat + index, (long) FORM.length)]));
        if (move != null) {
            move.animation().ifPresent(a -> CombatEffects.play(clone, a, BEAT - 4));
        }
        if (two) {
            level.playSound(null, clone.blockPosition(), SoundEvents.PLAYER_ATTACK_WEAK, SoundSource.PLAYERS, 0.45f, 0.9f + level.random.nextFloat() * 0.3f);
        } else if (dummy != null && dummy.isAlive()) {
            Posts.struckBy(dummy, clone);
        } else {
            level.playSound(null, clone.blockPosition(), SoundEvents.PLAYER_ATTACK_NODAMAGE, SoundSource.PLAYERS, 0.3f, 1.1f);
        }
    }

    /** Seals, the shape of it in both hands, and let go again before it is anything. */
    private void jutsu(ServerLevel level, long now) {
        ResourceLocation id = ResourceLocation.tryParse(order.about());
        JutsuDefinition def = id == null ? null : JutsuData.get(id);
        if (def == null) {
            return;
        }
        int at = (int) Math.floorMod(now + index * 9L, 90L);
        if (at == 0) {
            CombatEffects.play(clone, new ResourceLocation(id.getNamespace(), "seals_" + id.getPath().replace('/', '_')), 40);
        } else if (at == 44) {
            boolean ball = def.behavior().contains("rasen");
            CombatEffects.play(clone, Noirm.id("cast_release"), 34);
            InkLook look = InkLook.of(def.nature().orElse(null));
            Vec3 hands = clone.position().add(0, 1.15, 0).add(Vec3.directionFromRotation(0, clone.getYRot()).scale(0.55));
            Ink.of(ball ? InkKind.BALL : InkKind.GATHER, look).at(hands).size(ball ? 0.28 : 0.4).life(30).send(level);
        } else if (at == 76) {
            Ink.of(InkKind.PUFF, InkLook.STEAM).at(clone.position().add(0, 1.15, 0).add(Vec3.directionFromRotation(0, clone.getYRot()).scale(0.55))).size(0.35).life(14).send(level);
        }
    }

    /** A second of work, written into what it will remember. */
    private void learn(Player owner) {
        ShinobiData data = ShinobiCapability.get(owner).orElse(null);
        if (data == null) {
            return;
        }
        var memories = clone.memories();
        float more = job() == CloneJob.TAIJUTSU && (mate != null && mate.isAlive() || dummy != null) ? SPARRING : 1f;
        for (Map.Entry<String, Float> e : job().minute.entrySet()) {
            memories.add(e.getKey(), e.getValue() * more / 60f);
        }
        switch (job()) {
            case JUTSU -> {
                ResourceLocation id = ResourceLocation.tryParse(order.about());
                JutsuDefinition def = id == null ? null : JutsuData.get(id);
                if (def != null) {
                    memories.practised(id, CASTS[switch (def.rank()) {
                        case "S" -> 4;
                        case "A" -> 3;
                        case "B" -> 2;
                        case "C" -> 1;
                        default -> 0;
                    }] / 60f);
                }
            }
            case NATURE -> {
                Nature nature = CloneOrders.nature(order);
                if (nature != null) {
                    memories.drilled(nature, NATURE_SECONDS / 60f * (data.natureTraining().isHidden(nature) ? com.noirm.nature.NatureDrills.HIDDEN_PACE : 1f));
                } else if (data.arts().trialNature() != null) {
                    memories.fused(FUSION_POINTS / 60f);
                }
            }
            case SENJUTSU -> {
                if (seconds % 5 == 1) {
                    natureFactor = Meditation.natureFactor(clone.level(), clone.blockPosition());
                }
                memories.gathered(Meditation.gainPerTick(clone.level(), natureFactor) * 20f * Sage.gainMultiplier(data) * SENJUTSU, Meditation.NATURE_MAX);
            }
            default -> {}
        }
    }

    /** It stops: a fight, another order. */
    public void rest() {
        if (!shown.isEmpty()) {
            if (shown.equals("meditate")) {
                CombatEffects.play(clone, Meditation.RISE_ANIMATION, Meditation.RISE_TICKS);
            } else {
                GymPackets.showTo(clone, new GymPackets.Show(clone.getId(), "", "", 0f));
                clone.setDrill("");
            }
            shown = "";
        }
        asked = 0;
        clone.setSprinting(false);
    }

    /** Called away to a fight: back to its place afterwards. */
    public void away() {
        rest();
        there = false;
    }
}
