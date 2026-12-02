package com.noirm.client.beast;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.client.model.BakedBbModel;
import com.noirm.client.model.BbModels;
import com.noirm.client.model.CreatureRig;
import com.noirm.entity.TailedBeast;
import com.noirm.entity.TailedBeast.Mood;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Shukaku, the One-Tail (docs/entities/shukaku.md): a hunched beast on all fours, our Blockbench model {@code models/bb/shukaku.bbmodel} (drawn by
 * {@code tools/beastgen/gen_shukaku.py}) brought to life in layers, every frame:
 * mood posture → walk (planted feet, body bob) → breathing, blinks, ear flicks → look → action (Blockbench clips
 * "drum" and "laugh", the rest procedural) → springs on the tail, ears and belly → hurt rock. Then the colour pass
 * and the glowing eyes. The server decides the mood and the action; this only animates them.
 */
public final class ShukakuRenderer extends EntityRenderer<TailedBeast> {
    public static final ResourceLocation MODEL = Noirm.id("shukaku");
    public static final ResourceLocation TEXTURE = Noirm.id("textures/entity/beast/shukaku.png");
    public static final ResourceLocation GLOW = Noirm.id("textures/entity/beast/shukaku_glow.png");
    /** The giant's own, far more detailed model (tools/beastgen/gen_shukaku_giant.py); same bone names. */
    public static final ResourceLocation MODEL_GIANT = Noirm.id("shukaku_giant");
    public static final ResourceLocation TEXTURE_GIANT = Noirm.id("textures/entity/beast/shukaku_giant.png");
    public static final ResourceLocation GLOW_GIANT = Noirm.id("textures/entity/beast/shukaku_giant_glow.png");
    /**
     * The ink outline around the silhouette and overlapping forms (model pixels; 0 = off). Thin on purpose: the owner
     * wants the anime contrast on the forms that matter without the model looking rough.
     */
    static final float OUTLINE_PX = 0.35f;
    /** The outline's thickness on screen: this many blocks per block of distance, so it reads the same near or far. */
    static final float OUTLINE_PER_DISTANCE = 0.0035f;
    /** The model's length is centred over the entity: it is shifted back this many model pixels. */
    static final float CENTRE_PX = 5.75f, CENTRE_PX_GIANT = 6.5f;
    private static final java.util.Set<String> NO_OUTLINE = java.util.Set.of("eye_l", "eye_r", "lid_l", "lid_r", "brow");
    /** Tail springs (docs/TUNING.md): stiffer = snappier tail, more damping = less wobble. */
    static final float TAIL_STIFFNESS = 45f, TAIL_DAMPING = 8f;
    private static final float EYE_H = 3.4f;
    /** Up to this many tail segments (tail1, tail2, ...): 7 on the prototype, 22 on the giant. */
    static final int MAX_TAIL = ShukakuMotion.TAIL;

    private BakedBbModel cachedModel;
    private BakedBbModel.Part body, belly, chest, head, jaw, brow, lidL, lidR, earL, earR, earTipL, earTipR, armL, armR,
            forearmL, forearmR, handL, handR, legL, legR, shinL, shinR, footL, footR;
    private final BakedBbModel.Part[] tail = new BakedBbModel.Part[MAX_TAIL];
    private int tailCount;

    public ShukakuRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 1.0f;
    }

    @Override
    public ResourceLocation getTextureLocation(TailedBeast beast) {
        return TEXTURE;
    }

    /** The shadow size for the current beast (the dispatching renderer copies it). */
    public float shadowRadius() {
        return shadowRadius;
    }

    /** Draws Shukaku; false if its model isn't loaded (the caller falls back to the placeholder). */
    public boolean renderBeast(TailedBeast beast, float entityYaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        boolean giantForm = beast.isGiant();
        BakedBbModel model = giantForm ? BbModels.get(MODEL_GIANT) : null;
        if (model == null) {
            giantForm = false; // no giant model loaded: the prototype, scaled up
            model = BbModels.get(MODEL);
        }
        if (model == null) {
            return false;
        }
        ResourceLocation texture = giantForm ? TEXTURE_GIANT : TEXTURE;
        ResourceLocation glowTexture = giantForm ? GLOW_GIANT : GLOW;
        bind(model);
        ShukakuMotion m = ShukakuMotion.of(beast);
        float ticks = beast.tickCount + partial;
        float t = ticks / 20f;
        float dt = m.frameDelta(ticks);
        float scale = giantForm ? beast.renderScale() : beast.scale();
        int lod = CreatureRig.lod(beast, scale);
        shadowRadius = 0.9f * beast.scale();

        stack.pushPose();
        float bodyYaw = Mth.rotLerp(partial, beast.yBodyRotO, beast.yBodyRot);
        stack.mulPose(Axis.YP.rotationDegrees(180f - bodyYaw));
        if (beast.deathTime > 0) {
            float d = Math.min(1f, (beast.deathTime + partial - 1f) / 20f * 1.6f);
            stack.mulPose(Axis.XP.rotationDegrees(-80f * Mth.sqrt(d))); // topples backwards
        } else if (beast.mood() == Mood.SUBDUED) {
            stack.translate(0.6 * scale, 0.25 * scale, 0);
            stack.mulPose(Axis.ZP.rotationDegrees(80f)); // on its side
        }
        float scaleIn = beast.tickCount < 8 ? scaleIn((beast.tickCount + partial) / 8f) : 1f; // the summoning poof
        stack.scale(scale * scaleIn, scale * scaleIn, scale * scaleIn);
        stack.translate(0, 0, (giantForm ? CENTRE_PX_GIANT : CENTRE_PX) / 16f); // the body's middle over the entity (the head reaches far forward)

        model.resetPose();
        posture(beast, m, dt);
        walk(beast, m, partial, scale);
        idleLife(beast, m, t, lod);
        look(beast, m, partial, dt, bodyYaw);
        action(model, beast, m, partial, t, dt);
        secondary(beast, m, t, dt, bodyYaw, partial, lod);
        reactions(beast, m, dt);

        int overlay = LivingEntityRenderer.getOverlayCoords(beast, 0f);
        model.render(stack, buffers.getBuffer(RenderType.entityCutoutNoCull(texture)), light, overlay, 1f, 1f, 1f, 1f);
        if (OUTLINE_PX > 0f && lod < 2) {
            // culling on (entityCutout), so the reversed shell only shows past the edges of the forms
            float dist = (float) Math.sqrt(entityRenderDispatcher.distanceToSqr(beast));
            // model pixels: a steady screen width, but never thicker than OUTLINE_PX on a partner-sized one up close
            float px = Mth.clamp(OUTLINE_PER_DISTANCE * dist * 16f / scale, 0.12f, OUTLINE_PX * (lod == 0 ? 1f : 1.6f));
            model.renderOutline(stack, buffers.getBuffer(RenderType.entityCutout(texture)), light, px,
                    0.07f, 0.06f, 0.09f, NO_OUTLINE);
        }
        float glow = m.glow * (lod < 2 ? 0.85f + 0.15f * Mth.sin(t * (beast.mood() == Mood.ANGRY || beast.mood() == Mood.MANIC ? 9f : 2.5f)) : 1f);
        if (glow > 0.02f) {
            model.render(stack, buffers.getBuffer(RenderType.eyes(glowTexture)), 0xF000F0, overlay, glow, glow, glow, 1f);
        }
        stack.popPose();
        super.render(beast, entityYaw, partial, stack, buffers, light); // the name tag
        return true;
    }

    private static float scaleIn(float x) {
        return x < 0.7f ? 0.6f + 0.45f * CreatureRig.smooth(x / 0.7f) : 1.05f - 0.05f * CreatureRig.smooth((x - 0.7f) / 0.3f);
    }

    private void bind(BakedBbModel model) {
        if (model == cachedModel) {
            return;
        }
        cachedModel = model;
        body = model.part("body"); belly = model.part("belly"); chest = model.part("chest"); head = model.part("head");
        jaw = model.part("jaw"); brow = model.part("brow"); lidL = model.part("lid_l"); lidR = model.part("lid_r");
        earL = model.part("ear_l"); earR = model.part("ear_r"); earTipL = model.part("ear_l_tip"); earTipR = model.part("ear_r_tip");
        armL = model.part("arm_l"); armR = model.part("arm_r"); forearmL = model.part("forearm_l"); forearmR = model.part("forearm_r");
        handL = model.part("hand_l"); handR = model.part("hand_r"); legL = model.part("leg_l"); legR = model.part("leg_r");
        shinL = model.part("shin_l"); shinR = model.part("shin_r"); footL = model.part("foot_l"); footR = model.part("foot_r");
        tailCount = 0;
        while (tailCount < MAX_TAIL && model.part("tail" + (tailCount + 1)) != null) {
            tail[tailCount] = model.part("tail" + (tailCount + 1));
            tailCount++;
        }
    }

    // ---------------------------------------------------------------- 1. mood posture (blended, never snapped)

    /** lean +forward, headDown +down, tailLift +up, earBack +back, spread +arms out, eyes 0..1, brow +down, grin jaw. */
    private record Posture(float lean, float headDown, float tailLift, float earBack, float spread, float eyeOpen, float brow,
                           float grin, float breathRate, float breathAmp, float glow) {}

    private static final Posture CALM = new Posture(0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0.25f, 1f, 0.7f);
    private static final Posture ALERT = new Posture(-0.04f, -0.12f, 0.12f, -0.15f, 0.04f, 1f, 0f, 0f, 0.35f, 1f, 0.85f);
    private static final Posture ANGRY = new Posture(0.1f, 0.15f, 0.2f, 0.6f, 0.15f, 0.7f, 1f, 0.12f, 0.6f, 1.2f, 1f);
    private static final Posture MANIC = new Posture(-0.06f, -0.12f, 0.3f, -0.1f, 0.12f, 1f, 0.3f, 0.35f, 0.55f, 1.2f, 1f);
    private static final Posture TIRED = new Posture(0.08f, 0.35f, -0.25f, 0.5f, 0f, 0.45f, 0f, 0.05f, 0.18f, 1.7f, 0.4f);
    private static final Posture SUBDUED = new Posture(0.05f, 0.2f, -0.35f, 0.6f, 0f, 0f, 0f, 0.1f, 0.12f, 1.5f, 0f);

    private static Posture postureFor(Mood mood) {
        return switch (mood) {
            case ALERT -> ALERT;
            case ANGRY -> ANGRY;
            case MANIC -> MANIC;
            case TIRED -> TIRED;
            case SUBDUED -> SUBDUED;
            default -> CALM;
        };
    }

    private void posture(TailedBeast beast, ShukakuMotion m, float dt) {
        Posture p = postureFor(beast.mood());
        float tau = 0.35f;
        m.lean = CreatureRig.approach(m.lean, p.lean, dt, tau);
        m.headDown = CreatureRig.approach(m.headDown, p.headDown, dt, tau);
        m.tailLift = CreatureRig.approach(m.tailLift, p.tailLift, dt, 0.5f);
        m.earBack = CreatureRig.approach(m.earBack, p.earBack, dt, 0.25f);
        m.spread = CreatureRig.approach(m.spread, p.spread, dt, tau);
        m.eyeOpen = CreatureRig.approach(m.eyeOpen, p.eyeOpen, dt, 0.3f);
        m.brow = CreatureRig.approach(m.brow, p.brow, dt, 0.25f);
        m.grin = CreatureRig.approach(m.grin, p.grin, dt, 0.3f);
        m.breathRate = CreatureRig.approach(m.breathRate, p.breathRate, dt, 1f);
        m.breathAmp = CreatureRig.approach(m.breathAmp, p.breathAmp, dt, 1f);
        m.glow = CreatureRig.approach(m.glow, p.glow, dt, 0.4f);

        // Part rotations: +x tips a part's top backwards, swings a hanging limb forward, lowers a backward chain (the
        // tail) and raises a forward one (head, jaw): so "lean forward" is -body.xRot, "head down" -head.xRot and
        // "jaw open" -jaw.xRot.
        body.xRot -= m.lean;
        armL.xRot += m.lean; // fore paws stay under the shoulders (and on the ground) when the front dips
        armR.xRot += m.lean;
        head.xRot -= m.headDown - m.lean * 0.6f; // the head stays level-ish while the body leans
        brow.y -= m.brow * 0.6f;
        brow.xRot -= m.brow * 0.25f;
        jaw.xRot -= m.grin;
        armR.zRot += m.spread;
        armL.zRot -= m.spread;
        earL.xRot += m.earBack;
        earR.xRot += m.earBack;
    }

    // ---------------------------------------------------------------- 2. walk on all fours: planted paws, body bob

    /**
     * A beast's gait: the long arms are front legs. Walking moves diagonal pairs together (left hind with right fore);
     * fast (a charge) it gallops: both fore paws, then both hind paws, the body rocking. Swinging limbs fold to lift the
     * paw; planted ones stay straight; paws stay level.
     */
    private void walk(TailedBeast beast, ShukakuMotion m, float partial, float scale) {
        float speed = Math.min(1f, beast.walkAnimation.speed(partial));
        m.lastBob = 0f;
        if (speed < 0.01f) {
            return;
        }
        // driven by the distance walked, not by time, so the paws keep in step with the ground; big = slower stride
        float phase = beast.walkAnimation.position(partial) * 0.5f / Mth.sqrt(Math.max(0.5f, scale));
        float gallop = Mth.clamp((speed - 0.7f) / 0.25f, 0f, 1f);
        float stride = 0.5f * speed;
        // walk: LH with RF, RH with LF; gallop: fore pair together, hind pair half a cycle later
        float lh = phase, rh = phase + Mth.PI * (1f - gallop);
        float lf = phase + Mth.PI * (1f - gallop) + Mth.PI * gallop * 0.5f, rf = phase + Mth.PI * gallop * 0.5f;
        limb(legL, shinL, footL, lh, stride, speed, 1f);
        limb(legR, shinR, footR, rh, stride, speed, 1f);
        limb(armL, forearmL, handL, lf, stride * 0.9f, speed, 1f);
        limb(armR, forearmR, handR, rf, stride * 0.9f, speed, 1f);
        // weight: the body dips on each footfall and rolls toward the planted side; a gallop rocks it front to back
        float bob = Math.abs(Mth.cos(phase));
        body.y -= bob * 1.0f * speed;
        body.zRot += Mth.sin(phase) * 0.05f * speed * (1f - gallop);
        float rockAngle = Mth.sin(phase + 0.6f) * 0.12f * gallop;
        body.xRot += rockAngle;
        armL.xRot -= rockAngle; // the fore paws stay under the shoulders while the body rocks
        armR.xRot -= rockAngle;
        head.y += bob * 0.4f * speed;  // the head stays steady, the eyes on the prey
        head.xRot -= rockAngle * 0.7f;
        m.lastBob = bob * speed;
    }

    /** One leg: the upper bone swings, the lower bone folds back while it swings forward, the paw stays level. */
    private static void limb(BakedBbModel.Part upper, BakedBbModel.Part lower, BakedBbModel.Part paw, float phase, float stride, float speed, float fold) {
        float sw = Mth.sin(phase);
        upper.xRot += sw * stride;
        lower.xRot -= Math.max(0f, Mth.cos(phase)) * 0.7f * speed * fold;
        paw.xRot -= sw * stride - Math.max(0f, Mth.cos(phase)) * 0.7f * speed * fold;
    }

    // ---------------------------------------------------------------- 3. idle life: breathing, blinks, ear flicks

    private void idleLife(TailedBeast beast, ShukakuMotion m, float t, int lod) {
        float w = m.breathRate * Mth.TWO_PI;
        float breath = Mth.sin(t * w) + 0.5f * Mth.sin(t * w * 0.37f + 1.3f);
        float b = breath * 0.022f * m.breathAmp;
        belly.scaleX *= 1f + b;
        belly.scaleZ *= 1f + b * 1.3f;
        belly.scaleY *= 1f - b * 0.3f;
        chest.y += breath * 0.25f * m.breathAmp;
        // blinks (every other one at mid distance), on top of the mood's lid height
        float blink = lod == 2 ? 0f : m.blink.closed(t);
        if (lod == 1 && (int) (t / 4f) % 2 == 0) {
            blink = 0f;
        }
        float closed = Math.max(1f - m.eyeOpen, blink);
        closed = Math.max(closed, m.hurtFlash);
        lidL.y -= closed * EYE_H;
        lidR.y -= closed * EYE_H;
        // ear flicks, one ear at a time
        float fl = m.earL.value(t), fr = m.earR.value(t);
        earL.zRot -= fl * 0.45f;
        earTipL.zRot -= fl * 0.35f;
        earR.zRot += fr * 0.45f;
        earTipR.zRot += fr * 0.35f;
    }

    // ---------------------------------------------------------------- 4. look: chest 25 %, head 75 %, eased

    private void look(TailedBeast beast, ShukakuMotion m, float partial, float dt, float bodyYaw) {
        if (beast.mood() == Mood.SUBDUED || beast.deathTime > 0) {
            m.lookYaw = CreatureRig.approach(m.lookYaw, 0f, dt, 0.5f);
            m.lookPitch = CreatureRig.approach(m.lookPitch, 0f, dt, 0.5f);
        } else {
            float yaw = Mth.clamp(Mth.wrapDegrees(Mth.rotLerp(partial, beast.yHeadRotO, beast.yHeadRot) - bodyYaw), -70f, 70f);
            float pitch = Mth.clamp(beast.getViewXRot(partial), -35f, 35f);
            m.lookYaw = CreatureRig.approach(m.lookYaw, yaw * Mth.DEG_TO_RAD, dt, 0.3f);
            m.lookPitch = CreatureRig.approach(m.lookPitch, pitch * Mth.DEG_TO_RAD, dt, 0.3f);
        }
        // the model faces -z and is turned by 180 - yaw, so a look to the entity's left is a negative part yaw
        chest.yRot -= m.lookYaw * 0.25f;
        head.yRot -= m.lookYaw * 0.75f;
        head.xRot -= m.lookPitch * 0.8f;
    }

    // ---------------------------------------------------------------- 5. actions (blend in 0.15 s, out 0.25 s)

    private void action(BakedBbModel model, TailedBeast beast, ShukakuMotion m, float partial, float t, float dt) {
        byte now = beast.action();
        if (now != m.action || now != TailedBeast.ACTION_NONE && beast.actionStart() != m.actionStart) {
            m.prevAction = m.action;
            m.prevStart = m.actionStart;
            m.prevWeight = m.actionWeight;
            m.action = now;
            m.actionStart = beast.actionStart();
            m.actionWeight = 0f;
        }
        m.actionWeight = now == TailedBeast.ACTION_NONE ? 0f : Math.min(1f, m.actionWeight + dt / 0.15f);
        m.prevWeight = Math.max(0f, m.prevWeight - dt / 0.25f);
        long time = beast.level().getGameTime();
        if (m.prevWeight > 0f && m.prevAction != TailedBeast.ACTION_NONE) {
            play(model, beast, m, m.prevAction, (time - m.prevStart + partial) / 20f * beast.animSpeed(), m.prevWeight, t);
        }
        if (m.actionWeight > 0f) {
            play(model, beast, m, m.action, (time - m.actionStart + partial) / 20f * beast.animSpeed(), m.actionWeight, t);
        }
    }

    private void play(BakedBbModel model, TailedBeast beast, ShukakuMotion m, byte action, float s, float w, float t) {
        switch (action) {
            case TailedBeast.ACTION_DRUM -> model.animate("drum", s, w); // rears up, pounds the belly, the mouth gapes
            case TailedBeast.ACTION_LAUGH -> {
                model.animate("laugh", s % 1.8f, w); // the manic cackle
                m.hurtFlash = Math.max(m.hurtFlash, 0.5f * w);
            }
            case TailedBeast.ACTION_CLAW -> {
                // wind-up: rears up off the fore paws, one claw raised high; strike: it rakes down as the body drops
                float strike = beast.getAttackAnimationRemainingTicks() / 10f;
                float rear = strike > 0f ? 0.45f * strike : 0.45f * CreatureRig.smooth(s / 0.3f);
                body.xRot += rear * w;
                armL.xRot -= rear * w * 0.8f; // the other paw reaches down for the ground
                float raise = strike > 0f ? 0.2f + 2.2f * strike : 2.4f * CreatureRig.smooth(s / 0.3f);
                armR.xRot += raise * w;
                armR.zRot += 0.25f * w;
                forearmR.xRot += 0.4f * w;
                head.xRot -= rear * 0.6f * w;
                jaw.xRot -= 0.45f * w;
            }
            case TailedBeast.ACTION_SNIFF -> {
                // nose to the ground, short quick sniffs, the head sweeping slowly side to side, ears forward
                float down = CreatureRig.envelope(s, 3f);
                head.xRot -= 0.55f * down * w;
                chest.xRot -= 0.12f * down * w;
                head.yRot += 0.3f * Mth.sin(s * 1.6f) * down * w;
                head.y += 0.35f * Mth.sin(s * 30f) * down * w;
                earL.xRot -= 0.3f * down * w;
                earR.xRot -= 0.3f * down * w;
            }
            case TailedBeast.ACTION_SHAKE -> {
                // shakes the sand off like a wet dog: the body twists fast, the head the other way, ears flapping
                float shake = CreatureRig.envelope(s, 1.5f) * Mth.sin(s * 38f);
                body.zRot += 0.22f * shake * w;
                head.zRot -= 0.3f * shake * w;
                chest.yRot += 0.12f * shake * w;
                earL.zRot -= 0.5f * shake * w;
                earR.zRot -= 0.5f * shake * w;
                m.hurtFlash = Math.max(m.hurtFlash, CreatureRig.envelope(s, 1.5f) * w);
            }
            case TailedBeast.ACTION_YAWN -> {
                // a slow yawn, eyes shut... then it shakes it off (Shukaku hates sleep)
                float open = CreatureRig.envelope(s, 1.3f);
                jaw.xRot -= 0.8f * open * w;
                head.xRot += 0.3f * open * w;
                m.hurtFlash = Math.max(m.hurtFlash, open * w);
                if (s > 1.3f) {
                    float shake = Math.max(0f, 1f - (s - 1.3f) / 0.6f);
                    head.yRot += 0.35f * Mth.sin((s - 1.3f) * 28f) * shake * w;
                }
            }
            case TailedBeast.ACTION_ROAR -> {
                // anticipation (a crouch), then it rears onto its hind legs, arms wide, the mouth gaping; then drops
                float crouch = CreatureRig.envelope(s, 0.3f), roar = CreatureRig.envelope(s - 0.25f, 1.25f);
                body.xRot += (-0.1f * crouch + 0.75f * roar) * w;
                head.xRot -= 0.45f * roar * w; // keeps the gaping mouth on the prey
                jaw.xRot -= 0.95f * roar * w;
                armR.zRot += 0.8f * roar * w;
                armL.zRot -= 0.8f * roar * w;
                armR.xRot += 0.6f * roar * w;
                armL.xRot += 0.6f * roar * w;
                m.earBack = Math.max(m.earBack, 0.8f * roar);
            }
            default -> { }
        }
    }

    // ---------------------------------------------------------------- 6. secondary motion: springs on tail, ears, belly

    private void secondary(TailedBeast beast, ShukakuMotion m, float t, float dt, float bodyYaw, float partial, int lod) {
        float yawVel = 0f;
        if (!Float.isNaN(m.lastBodyYaw) && dt > 0f) {
            yawVel = Mth.wrapDegrees(bodyYaw - m.lastBodyYaw) * Mth.DEG_TO_RAD / dt;
        }
        m.lastBodyYaw = bodyYaw;
        bodyVelocity(beast, m, dt, bodyYaw, partial);
        tail(beast, m, t, dt, yawVel, lod);
        // ears swing against head turns; the belly jiggles on footfalls
        m.earSwing.step(Mth.clamp(yawVel * 0.05f, -0.4f, 0.4f), 90f, 9f, dt);
        earL.zRot += m.earSwing.a;
        earR.zRot += m.earSwing.a;
        m.bellyJiggle.step(-m.lastBob * 0.06f, 70f, 5f, dt);
        belly.scaleY *= 1f + m.bellyJiggle.a;
        belly.scaleX *= 1f - m.bellyJiggle.a * 0.5f;
    }

    /** The body's speed in its own frame (forward, to its right, up), from where it is drawn frame to frame, smoothed. */
    private static void bodyVelocity(TailedBeast beast, ShukakuMotion m, float dt, float bodyYaw, float partial) {
        double x = Mth.lerp(partial, beast.xo, beast.getX()), y = Mth.lerp(partial, beast.yo, beast.getY()),
                z = Mth.lerp(partial, beast.zo, beast.getZ());
        if (!Double.isNaN(m.lastX) && dt > 1e-4f) {
            double vx = (x - m.lastX) / dt, vy = (y - m.lastY) / dt, vz = (z - m.lastZ) / dt;
            if (vx * vx + vy * vy + vz * vz < 400) {   // a teleport is not a lunge
                float yaw = bodyYaw * Mth.DEG_TO_RAD;
                float fwd = (float) (-Mth.sin(yaw) * vx + Mth.cos(yaw) * vz);
                float side = (float) (-Mth.cos(yaw) * vx - Mth.sin(yaw) * vz);
                float k = Math.min(1f, dt * 8f);
                m.velFwd += (fwd - m.velFwd) * k;
                m.velSide += (side - m.velSide) * k;
                m.velUp += ((float) vy - m.velUp) * k;
            }
        }
        m.lastX = x;
        m.lastY = y;
        m.lastZ = z;
    }

    /**
     * The tail lives on its own, in every direction (owner: "like a real tail"): the root wanders on two seeded random
     * paths (side to side and up and down) at a pace set by the mood; waves travel down it so it bends in S-curves;
     * each segment chases the one before through a spring, so motion flows to the tip; it twists a little; the tip
     * flicks now and then; it lags behind body turns. It carries the body's momentum (owner: "if he goes forward, it should lean back a
     * bit"): the root leans against the body's own speed (back when it goes forward, to the other side when it steps
     * sideways, up when it drops, down when it jumps), and because each segment is a spring the lean flows down the tail
     * a moment later and swings past rest when the body stops. Speeds count in body sizes, so the 60-block giant leans
     * on a slow walk the way the small one does on a trot. The giant's moves slower and heavier.
     */
    private void tail(TailedBeast beast, ShukakuMotion m, float t, float dt, float yawVel, int lod) {
        float energy = switch (beast.mood()) {
            case CALM -> 0.35f;
            case ALERT -> 0.6f;
            case ANGRY -> 1.0f;
            case MANIC -> 1.3f;
            case TIRED -> 0.2f;
            case SUBDUED -> 0.05f;
        };
        m.tailEnergy = CreatureRig.approach(m.tailEnergy, energy, dt, 0.8f);
        float e = m.tailEnergy;
        float pace = beast.animSpeed();
        float w = (0.35f + 1.4f * e) * pace;                        // radians of phase per second
        long seed = m.seed;
        float p1 = CreatureRig.hash(seed, 11) * Mth.TWO_PI, p2 = CreatureRig.hash(seed, 12) * Mth.TWO_PI,
                p3 = CreatureRig.hash(seed, 13) * Mth.TWO_PI, p4 = CreatureRig.hash(seed, 14) * Mth.TWO_PI,
                p5 = CreatureRig.hash(seed, 15) * Mth.TWO_PI, p6 = CreatureRig.hash(seed, 16) * Mth.TWO_PI,
                p7 = CreatureRig.hash(seed, 17) * Mth.TWO_PI, p8 = CreatureRig.hash(seed, 18) * Mth.TWO_PI;
        // the root's wandering: layered waves at unrelated speeds never repeat the same way
        float ampYaw = 0.16f + 0.22f * e, ampPitch = 0.08f + 0.12f * e;
        float wanderYaw = ampYaw * (0.6f * Mth.sin(t * w + p1) + 0.3f * Mth.sin(t * w * 1.73f + p2) + 0.15f * Mth.sin(t * w * 2.9f + p3));
        float wanderPitch = ampPitch * (0.6f * Mth.sin(t * w * 0.81f + p4) + 0.35f * Mth.sin(t * w * 1.37f + p5));
        // momentum: speeds in body sizes per second (a body is about 2.8 blocks × the render scale tall)
        float size = 0.9f + 0.35f * beast.renderScale();
        float leanBack = Mth.clamp(m.velFwd / size, -1f, 1.2f) * 0.45f;
        float leanSide = Mth.clamp(m.velSide / size, -1.5f, 1.5f) * 0.4f;
        float leanUp = Mth.clamp(m.velUp / size, -1.5f, 1.5f) * 0.3f;
        float inertiaPitch = leanBack + leanUp;   // +x on a backward chain lowers it: leans it back, away from the motion
        float inertiaYaw = leanSide;              // + swings it to the creature's left, away from a step to its right
        float n = Math.min(1f, 10f / Math.max(1, tailCount));   // a long tail spreads the same bend over more joints
        float tip = m.tailTip.value(t * pace);
        float flickSide = CreatureRig.hash(seed, (int) (t * pace / 4f)) < 0.5f ? -1f : 1f;
        if (lod > 0) {
            // far: the same waves without springs
            for (int i = 0; i < tailCount; i++) {
                float lag = i * 0.55f * n;
                tail[i].yRot += (i == 0 ? wanderYaw + inertiaYaw : 0f) + n * (0.03f + 0.012f * i * n) * (0.5f + e) * Mth.sin(t * w * 1.6f - lag + p6);
                tail[i].xRot += (i == 0 ? -m.tailLift + wanderPitch + inertiaPitch : 0f) + n * 0.025f * (0.5f + e) * Mth.sin(t * w * 1.3f - lag + p7);
            }
            return;
        }
        float stiff = TAIL_STIFFNESS * (pace < 1f ? 0.45f : 1f), damp = TAIL_DAMPING * (pace < 1f ? 0.75f : 1f);
        for (int i = 0; i < tailCount; i++) {
            float wave = n * (0.03f + 0.012f * i * n) * (0.5f + e);   // grows toward the tip
            float lag = i * 0.55f * n;
            float yawWave = wave * Mth.sin(t * w * 1.6f - lag + p6);
            float pitchWave = wave * 0.8f * Mth.sin(t * w * 1.3f - lag + p7);
            float flick = i >= tailCount - 4 ? 0.35f * n * tip * flickSide : 0f;
            float yawTarget = (i == 0 ? Mth.clamp(-yawVel * 0.12f, -0.6f, 0.6f) + wanderYaw + inertiaYaw : m.tailYaw[i - 1].a * (1f - 0.15f * n))
                    + yawWave + flick;
            float pitchTarget = (i == 0 ? -m.tailLift + wanderPitch + m.lastBob * 0.1f + inertiaPitch : m.tailPitch[i - 1].a * 0.45f * n)
                    + pitchWave + (i >= tailCount - 3 ? -0.2f * n * tip : 0f);
            m.tailYaw[i].step(yawTarget, Math.max(4f, stiff - i * 1.5f * n), damp, dt);
            m.tailPitch[i].step(pitchTarget, stiff + 10f, damp, dt);
            tail[i].yRot += m.tailYaw[i].a;
            tail[i].xRot += m.tailPitch[i].a;
            tail[i].zRot += 0.035f * n * i / Math.max(1, tailCount) * 6f * (0.4f + e) * Mth.sin(t * w * 0.7f + p8); // a slow twist
        }
    }

    // ---------------------------------------------------------------- 7. reactions: the hurt rock

    private void reactions(TailedBeast beast, ShukakuMotion m, float dt) {
        if (beast.hurtTime > m.lastHurt) {
            m.rock.kick(3.5f); // a big body: a slow rock back and a head jerk, eyes shut a moment
            m.hurtFlash = 1f;
        }
        m.lastHurt = beast.hurtTime;
        m.rock.step(0f, 40f, 7f, dt);
        body.xRot += m.rock.a * 0.5f;
        head.xRot += m.rock.a * 0.4f;
        m.hurtFlash = Math.max(0f, m.hurtFlash - dt / 0.25f);
    }
}
