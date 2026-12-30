package com.senrigan.client.wild;

import com.noirm.client.model.CreatureRig;
import com.noirm.data.BodyMaps;
import com.senrigan.SenriganClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ChickenModel;
import net.minecraft.client.model.HorseModel;
import net.minecraft.client.model.QuadrupedModel;
import net.minecraft.client.model.WolfModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

import java.lang.reflect.Field;
import java.util.Map;

/**
 * Small life for vanilla's animals, on this client only: once one has stood still for a while it grazes, roots, pecks, sniffs,
 * tosses its head, or lies down (and sleeps at night), and gets up the moment it walks. It changes the pose vanilla has just
 * made, never the animal.
 */
public final class FarmLife {
    /** What one animal is doing: how long it has stood, and how far into each pose it is. */
    private static final class Mood {
        float last = -1, stood, lie, feed, other, walk;
        int what;
        long slot = -1;
    }

    private static final Map<LivingEntity, Mood> MOODS = BodyMaps.weak();

    private static final Field HEAD = field(QuadrupedModel.class, "f_103492_"), BODY = field(QuadrupedModel.class, "f_103493_"), RH = field(QuadrupedModel.class, "f_170852_"),
            LH = field(QuadrupedModel.class, "f_170853_"), RF = field(QuadrupedModel.class, "f_170854_"), LF = field(QuadrupedModel.class, "f_170855_");
    private static final Field C_HEAD = field(ChickenModel.class, "f_102381_"), C_BODY = field(ChickenModel.class, "f_102382_"), C_BEAK = field(ChickenModel.class, "f_102387_"),
            C_RED = field(ChickenModel.class, "f_102388_"), C_RW = field(ChickenModel.class, "f_170487_"), C_LW = field(ChickenModel.class, "f_170488_");
    private static final Field W_HEAD = field(WolfModel.class, "f_104107_"), W_BODY = field(WolfModel.class, "f_104109_"), W_TAIL = field(WolfModel.class, "f_104114_"),
            W_MANE = field(WolfModel.class, "f_104116_"), W_RH = field(WolfModel.class, "f_171081_"), W_LH = field(WolfModel.class, "f_171082_"), W_RF = field(WolfModel.class, "f_171083_"),
            W_LF = field(WolfModel.class, "f_171084_");
    private static final Field H_HEAD = field(HorseModel.class, "f_102752_");

    private FarmLife() {}

    private static Field field(Class<?> owner, String name) {
        try {
            return ObfuscationReflectionHelper.findField(owner, name);
        } catch (RuntimeException e) {
            return null; // another mod's model: leave it alone
        }
    }

    private static ModelPart part(Field field, Object model) {
        try {
            return field == null ? null : (ModelPart) field.get(model);
        } catch (IllegalAccessException e) {
            return null;
        }
    }

    /** Moves the animal's mood on; null when this animal should be left as vanilla poses it. */
    private static Mood mood(LivingEntity e, float ticks, float walk, boolean busy) {
        if (!SenriganClientConfig.FARM_LIFE.get() || Minecraft.getInstance().level == null) {
            return null;
        }
        Mood m = MOODS.computeIfAbsent(e, k -> new Mood());
        if (m.last == ticks) {
            return m; // the same frame again: an outline, a coat of wool
        }
        float dt = m.last < 0 ? 0 : Mth.clamp((ticks - m.last) / 20f, 0, .2f);
        m.last = ticks;
        boolean still = walk < .03f && !busy && e.hurtTime == 0 && e.onGround() && !e.isInWater() && e.getPassengers().isEmpty();
        m.stood = still ? m.stood + dt : 0;
        long now = e.level().getGameTime(), every = 260, slot = (now + (e.getId() * 37L & 255)) / every;
        long id = e.getUUID().getLeastSignificantBits();
        if (slot != m.slot) {
            m.slot = slot;
            float roll = CreatureRig.hash(id, (int) slot);
            boolean night = !e.level().isDay();
            // 1 lies down (often for several slots on end), 2 feeds, 3 its own small habit.
            boolean lies = CreatureRig.hash(id, (int) (slot / 4) + 9999) < (night ? .8f : .22f);
            m.what = lies ? 1 : roll < .5f ? 2 : roll < .72f ? 3 : 0;
        }
        float wait = m.what == 1 ? 3 : 1.2f;
        boolean on = m.stood > wait;
        m.lie = CreatureRig.approach(m.lie, on && m.what == 1 ? 1 : 0, dt, still ? .45f : .10f);
        m.feed = CreatureRig.approach(m.feed, on && m.what == 2 ? 1 : 0, dt, still ? .3f : .10f);
        m.other = CreatureRig.approach(m.other, on && m.what == 3 ? 1 : 0, dt, still ? .3f : .10f);
        return m;
    }

    private static void sink(ModelPart p, float by) {
        p.y = p.getInitialPose().y + by;
    }

    /** Cows, pigs and sheep (and the wool over them). */
    public static void four(QuadrupedModel<?> model, Object who, float walk, float ticks) {
        if (!(who instanceof Cow || who instanceof Pig || who instanceof Sheep)) {
            return;
        }
        LivingEntity e = (LivingEntity) who;
        Mood m = mood(e, ticks, walk, who instanceof Sheep s && s.getHeadEatPositionScale(1) > 0);
        ModelPart head = part(HEAD, model), body = part(BODY, model), rh = part(RH, model), lh = part(LH, model), rf = part(RF, model), lf = part(LF, model);
        if (m == null || head == null || body == null || rh == null || lh == null || rf == null || lf == null) {
            return;
        }
        float t = ticks / 20f + e.getId() % 17, lie = CreatureRig.smooth(m.lie), feed = CreatureRig.smooth(m.feed), other = CreatureRig.smooth(m.other), up = 1 - lie;
        float leg = 24 - rh.getInitialPose().y, low = leg * .72f * lie;
        boolean sheep = who instanceof Sheep, pig = who instanceof Pig, night = !e.level().isDay();
        sink(body, low);
        // (A sheep's head is put in its place every frame; the others' heads stay where they were left.)
        float headY = sheep ? head.y : head.getInitialPose().y;
        head.y = headY + low + (night ? 3.2f * lie : 0) + (pig ? 2.4f : sheep ? 7.5f : 8.5f) * feed;
        if (!sheep || feed > 0) {
            head.z = head.getInitialPose().z - (pig ? .6f : 0) * feed;
        }
        float chew = Mth.sin(t * 7.5f);
        head.xRot += (pig ? .30f + .14f * Mth.sin(t * 5) : .55f + .06f * chew) * feed + (night ? .45f * lie : .04f * chew * lie);
        head.yRot = head.yRot * (1 - feed * .8f) + (pig ? .35f * Mth.sin(t * 1.9f) : .22f * Mth.sin(t * .8f)) * feed + (night ? .7f * ((e.getId() & 1) * 2 - 1) * lie : 0);
        // Its own habit: a shake of the head against flies; a pig scratches itself on nothing at all.
        head.zRot = Mth.sin(t * 17) * .22f * other * Math.max(0, Mth.sin(t * 1.5f));
        body.zRot = pig ? Mth.sin(t * 11) * .05f * other : 0;
        float breath = 1 + .012f * Mth.sin(t * (lie > .5f ? 1.4f : 2.2f));
        body.xScale = breath;
        for (int i = 0; i < 4; i++) {
            ModelPart l = i == 0 ? rf : i == 1 ? lf : i == 2 ? rh : lh;
            float side = i % 2 == 0 ? -1 : 1;
            sink(l, (leg - 2.1f) * lie);
            l.x = l.getInitialPose().x + side * (i < 2 ? .3f : 1.3f) * lie;
            l.z = l.getInitialPose().z + (i < 2 ? 1.5f : 2.5f) * lie;
            l.xRot = l.xRot * up - 1.5f * lie;
            l.yRot = side * -(i < 2 ? .12f : .25f) * lie;
        }
    }

    public static void chicken(ChickenModel<?> model, Object who, float walk, float ticks) {
        if (!(who instanceof Chicken e)) {
            return;
        }
        Mood m = mood(e, ticks, walk, false);
        ModelPart head = part(C_HEAD, model), body = part(C_BODY, model), beak = part(C_BEAK, model), red = part(C_RED, model), rw = part(C_RW, model), lw = part(C_LW, model);
        if (m == null || head == null || body == null || beak == null || red == null || rw == null || lw == null) {
            return;
        }
        float t = ticks / 20f + e.getId() % 13, lie = CreatureRig.smooth(m.lie), feed = CreatureRig.smooth(m.feed), other = CreatureRig.smooth(m.other), low = 3.8f * lie;
        boolean night = !e.level().isDay();
        // Three quick pecks, a look round, again.
        float beat = Mth.frac(t * .42f), peck = beat < .55f ? Math.max(0, Mth.sin(beat / .55f * Mth.PI * 6 - Mth.HALF_PI) * .5f + .5f) : 0, down = feed * (.35f * (beat < .6f ? 1 : 0) + .65f * peck);
        for (ModelPart p : new ModelPart[] {head, beak, red}) {
            p.y = p.getInitialPose().y + low + 5.5f * down + (night ? 2.2f * lie : 0);
            p.z = p.getInitialPose().z - 1.6f * down + (night ? 1.2f * lie : 0);
            p.xRot += 1.05f * down + (night ? .5f * lie : 0);
            p.yRot += (beat > .62f ? .7f * feed * Mth.sin(beat * 23) : 0) + (night ? .9f * lie : 0);
        }
        sink(body, low);
        sink(rw, low);
        sink(lw, low);
        float flap = other * Math.max(0, Mth.sin(t * 1.3f)) * (.5f + .5f * Mth.sin(t * 24));
        rw.zRot += flap;
        lw.zRot -= flap;
    }

    public static void wolf(WolfModel<?> model, Wolf e, float walk, float ticks) {
        Mood m = mood(e, ticks, walk, e.isInSittingPose() || e.isAngry() || e.isInterested());
        ModelPart head = part(W_HEAD, model), body = part(W_BODY, model), tail = part(W_TAIL, model), mane = part(W_MANE, model), rh = part(W_RH, model), lh = part(W_LH, model),
                rf = part(W_RF, model), lf = part(W_LF, model);
        if (m == null || head == null || body == null || tail == null || mane == null || rh == null || lh == null || rf == null || lf == null) {
            return;
        }
        if (e.isInSittingPose()) {
            return;
        }
        float t = ticks / 20f + e.getId() % 11, lie = CreatureRig.smooth(m.lie), feed = CreatureRig.smooth(m.feed), other = CreatureRig.smooth(m.other);
        if (lie + feed + other < .002f) {
            rf.yRot = lf.yRot = rh.yRot = lh.yRot = 0;
            return;
        }
        boolean night = !e.level().isDay();
        // (Vanilla has just put every part in its place, so these are added.) Stretching: front down, tail end up.
        float bow = other * CreatureRig.smooth(1.4f * Mth.sin(t * .7f)), low = 6.0f * lie;
        body.y += low + 1.2f * bow;
        body.xRot += .22f * bow;
        mane.y += low + 3.4f * bow;
        mane.xRot += .22f * bow;
        tail.y += low * .9f - .4f * bow;
        head.y += low + (night ? 2.4f * lie : 0) + 4.6f * bow + 5.2f * feed;
        head.xRot += .35f * feed + .10f * Mth.sin(t * 9) * feed - .35f * bow + (night ? .25f * lie : 0);
        head.yRot += .35f * Mth.sin(t * 1.3f) * feed + (night ? .8f * lie : 0);
        for (int i = 0; i < 4; i++) {
            ModelPart l = i == 0 ? rf : i == 1 ? lf : i == 2 ? rh : lh;
            float side = i % 2 == 0 ? -1 : 1, front = i < 2 ? 1 : 0;
            l.y += 6.6f * lie + 3.6f * bow * front;
            l.z += (front > 0 ? -.5f : 1.5f) * lie;
            l.xRot = l.xRot * (1 - lie) - 1.5f * lie - 1.15f * bow * front;
            l.yRot = side * -.18f * lie;
        }
    }

    public static void horse(HorseModel<?> model, Object who, float walk, float ticks) {
        if (!(who instanceof AbstractHorse e)) {
            return;
        }
        Mood m = mood(e, ticks, walk, e.isEating() || e.isStanding());
        ModelPart head = part(H_HEAD, model);
        if (m == null || head == null) {
            return;
        }
        // It tosses its head, and by night it hangs low.
        float t = ticks / 20f + e.getId() % 19, toss = CreatureRig.smooth(m.other) * Math.max(0, Mth.sin(t * 1.2f));
        head.xRot += -.28f * toss * Mth.sin(t * 8) + .22f * CreatureRig.smooth(m.lie) + .03f * Mth.sin(t * 1.1f);
        head.zRot = .14f * toss * Mth.sin(t * 6.3f);
    }
}
