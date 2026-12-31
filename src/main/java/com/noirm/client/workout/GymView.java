package com.noirm.client.workout;

import com.noirm.client.anim.KeyframeAnimation;
import com.noirm.client.anim.NpcAnimations;
import com.noirm.client.anim.SkeletonPose;
import com.noirm.workout.Exercise;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

/**
 * Who is training, as this client sees it: which exercise, how far into the repetition, with what in their hands. The body is drawn from the exercise's own movement at
 * that phase ({@link com.noirm.client.anim.HumanoidAnimator} asks here last), so hands and feet stay exactly where they were put.
 */
public final class GymView {
    /** Ticks to get into the first position and out of the last. */
    static final float FADE = 7f;

    /** Somebody at it. */
    public static final class Shown {
        public Exercise exercise;
        /** What is lifted ("" nothing) and its kilos. */
        public String lift = "";
        public float kilos;
        /** Where in the repetition: 0 and 1 the start, 0.5 the bottom; and how much of it passes in a tick. */
        public float phase, phaseBefore, rate;
        /** A kata: the blows, one after the other, and which one comes now. */
        public net.minecraft.resources.ResourceLocation[] blows;
        public int blow;
        /** Dodging: how many swing (1 one log, 2 five, 3 five and the eyes bound). */
        public int logs = 1;
        /** 0 fresh to 1 the last one that goes: they shake. */
        public float effort;
        /** It goes no further than this (0.5 the bottom, 1 the top) until told, or on and on when below 0. */
        public float stop = -1f;
        /** Where the body faces while they train, or NaN: wherever they look. */
        public float facing = Float.NaN;
        private float turned = Float.NaN;
        private float weight, weightBefore;
        /** The place in the movement somebody else decides (arm wrestling), or NaN. */
        public float to = Float.NaN;
        private boolean leaving;
        /** Goes on by itself until nobody tells us any more: ticks left, or -1. */
        private int told = -1;

        public float phase(float partial) {
            return Mth.lerp(partial, phaseBefore, phase);
        }

        public float weight(float partial) {
            float w = Mth.lerp(partial, weightBefore, weight);
            return w * w * (3f - 2f * w);
        }

        public boolean leaving() {
            return leaving;
        }
    }

    private static final Map<Integer, Shown> SHOWN = new HashMap<>();

    private GymView() {}

    public static Shown of(LivingEntity entity) {
        return SHOWN.isEmpty() ? null : SHOWN.get(entity.getId());
    }

    /** {@code entity} starts (or goes on with) an exercise. */
    public static Shown byId(int entity) {
        return SHOWN.get(entity);
    }

    public static Shown begin(int entity, Exercise exercise, String lift, float kilos) {
        Shown s = SHOWN.get(entity);
        if (s == null) {
            s = new Shown();
            SHOWN.put(entity, s);
        }
        if (s.exercise != exercise) {
            s.phase = s.phaseBefore = 0f;
        }
        s.blows = null;
        if (exercise.id().equals("kata")) {
            s.blows = java.util.Arrays.stream(lift.split(",")).filter(x -> !x.isEmpty()).map(net.minecraft.resources.ResourceLocation::new).toArray(net.minecraft.resources.ResourceLocation[]::new);
            lift = "";
        }
        if (exercise.id().equals("dodge")) {
            s.logs = lift.isEmpty() ? 1 : lift.charAt(0) - '0';
            lift = "";
        }
        s.exercise = exercise;
        s.lift = lift;
        s.kilos = kilos;
        s.leaving = false;
        s.rate = 0f;
        s.effort = 0f;
        s.stop = -1f;
        s.facing = Float.NaN;
        s.told = -1;
        s.to = Float.NaN;
        return s;
    }

    /** On and on by the world's clock at {@code rate} (0: not so): everybody who does the same moves as one. */
    static void loops(Shown s, float rate) {
        if (rate <= 0f || Minecraft.getInstance().level == null) {
            return;
        }
        s.rate = rate;
        s.told = 90;
        float phase = (float) (Minecraft.getInstance().level.getGameTime() * (double) rate % 1.0);
        if (Math.abs(Mth.wrapDegrees((phase - s.phase) * 360f)) > 20f) {
            s.phase = s.phaseBefore = phase;
        }
    }

    public static void end(int entity) {
        Shown s = SHOWN.get(entity);
        if (s != null) {
            s.leaving = true;
        }
    }

    /** Down to the bottom, or up again, at {@code rate} of a repetition each tick. */
    public static void move(int entity, boolean down, float rate) {
        Shown s = SHOWN.get(entity);
        if (s == null) {
            return;
        }
        if (down && s.phase >= 0.999f) {
            s.phase = s.phaseBefore = 0f;
        }
        s.stop = down ? 0.5f : 1f;
        s.rate = rate;
    }

    public static void clear() {
        SHOWN.clear();
    }

    static void tick() {
        if (SHOWN.isEmpty()) {
            return;
        }
        SHOWN.entrySet().removeIf(e -> {
            Shown s = e.getValue();
            s.weightBefore = s.weight;
            if (s.told > 0 && --s.told == 0) {
                s.leaving = true;
            }
            if (!s.leaving && Minecraft.getInstance().level != null && Minecraft.getInstance().level.getEntity(e.getKey()) instanceof LivingEntity body) {
                if (!s.exercise.group().equals("carry")) {
                    // the whole body faces where they train, whatever the eyes look at
                    float to = Float.isNaN(s.facing) ? body.getYRot() : s.facing;
                    s.turned = Float.isNaN(s.turned) ? body.yBodyRot : s.turned;
                    body.yBodyRotO = s.turned;
                    body.yBodyRot = s.turned = s.turned + Mth.wrapDegrees(to - s.turned) * 0.35f;
                    if (!Float.isNaN(s.facing)) {
                        body.yHeadRotO = body.yBodyRotO;
                        body.yHeadRot = body.yBodyRot;
                    }
                }
            }
            s.weight = Mth.clamp(s.weight + (s.leaving ? -1f : 1f) / FADE, 0f, 1f);
            s.phaseBefore = s.phase;
            s.phase += Float.isNaN(s.to) ? s.rate : (s.to - s.phase) * 0.3f;
            if (s.stop >= 0f && s.phaseBefore <= s.stop && s.phase > s.stop) {
                s.phase = s.stop;
            }
            if (s.stop < 0f && s.phase >= 1f && s.phaseBefore >= 1f) { // round again
                s.phase -= 1f;
                s.phaseBefore -= 1f;
                s.blow++;
            }
            return s.leaving && s.weight <= 0f && s.weightBefore <= 0f;
        });
    }

    /** The whole pose of {@code entity} into {@code out}; returns how much of it counts (0: they aren't training). */
    public static float sample(LivingEntity entity, SkeletonPose out) {
        Shown s = of(entity);
        if (s == null) {
            return 0f;
        }
        if (s.blows != null && s.blows.length > 0) { // the fist arrives when the ring closes
            float t = s.phase(Minecraft.getInstance().getFrameTime()) + 0.55f;
            int which = s.blow + (t >= 1f ? 1 : 0);
            KeyframeAnimation blow = NpcAnimations.get(s.blows[which % s.blows.length]);
            if (blow != null) {
                out.clear();
                blow.sample(t % 1f * blow.lengthTicks, out);
                return s.weight(Minecraft.getInstance().getFrameTime());
            }
        }
        KeyframeAnimation movement = NpcAnimations.get(s.exercise.animation());
        if (movement == null) {
            return 0f;
        }
        float partial = Minecraft.getInstance().getFrameTime(), phase = s.phase(partial);
        out.clear();
        movement.sample(phase * movement.lengthTicks, out);
        if (s.effort > 0.35f) { // the last ones shake
            float t = entity.tickCount + partial, k = (s.effort - 0.35f) / 0.65f;
            float shake = (Mth.sin(t * 2.9f) * 0.6f + Mth.sin(t * 4.7f + 1f) * 0.4f) * 0.035f * k * k;
            for (SkeletonPose.Bone bone : new SkeletonPose.Bone[] {SkeletonPose.Bone.RIGHT_ARM, SkeletonPose.Bone.LEFT_ARM}) {
                out.set(bone, SkeletonPose.RZ, out.get(bone, SkeletonPose.RZ) + shake * (bone == SkeletonPose.Bone.LEFT_ARM ? -1f : 1f));
                out.set(bone, SkeletonPose.BEND, Math.max(0f, out.get(bone, SkeletonPose.BEND) + Math.abs(shake) * 1.5f));
            }
            out.set(SkeletonPose.Bone.HEAD, SkeletonPose.RX, out.get(SkeletonPose.Bone.HEAD, SkeletonPose.RX) + shake * 0.8f);
        }
        return s.weight(partial);
    }

    /** Lying in the water by their own movement: the game's swimming tilt stays out of it. */
    /** Their hands are at work: whatever they held is away for now. */
    public static boolean handsBusy(LivingEntity entity) {
        Shown s = SHOWN.get(entity.getId());
        return s != null && !s.exercise.group().equals("run") && !s.leaving();
    }

    public static boolean swims(LivingEntity entity) {
        Shown s = of(entity);
        return s != null && s.exercise.inWater();
    }

    /** How much of an exercise {@code entity} is in, for whoever draws them. */
    public static float weight(LivingEntity entity, float partial) {
        Shown s = of(entity);
        return s == null ? 0f : s.weight(partial);
    }
}
