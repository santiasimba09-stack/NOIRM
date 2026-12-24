package com.noirm.client.toad;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.client.model.BakedBbModel;
import com.noirm.client.model.BbModels;
import com.noirm.client.model.CreatureRig;
import com.noirm.summon.Toad;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * The toads of Myōboku (docs/entities/toad.md): one Blockbench model ({@code models/bb/toad.bbmodel}, drawn by
 * {@code tools/beastgen/gen_toad.py}) for every kind, scaled per kind ({@link Toad#scale}), brought to life in layers each
 * frame: mood posture (a sulking toad hangs its head, a happy one puffs its throat) → the hop (crouch, launch, tucked legs
 * in the air, squash on landing) → breathing and croaks → look → actions (tongue lash, oil spit, stomp, croak, the
 * summoning poof) → a hurt rock. The vest shows only on the chief and the battle toad, the cape only on the elders.
 * The server decides the kind, mood and action; this only animates them.
 */
public final class ToadRenderer extends EntityRenderer<Toad> {
    public static final ResourceLocation MODEL = Noirm.id("toad");
    public static final ResourceLocation TEXTURE = Noirm.id("textures/entity/toad/toad.png");
    public static final ResourceLocation GLOW = Noirm.id("textures/entity/toad/toad_glow.png");
    static final float OUTLINE_PX = 0.3f, OUTLINE_PER_DISTANCE = 0.0035f;
    private static final java.util.Set<String> NO_OUTLINE = java.util.Set.of("eye_l", "eye_r");
    /** Ticks each action plays for (match the server's wind-ups and a settle). */
    private static final float ACTION_SECONDS = 1.2f;

    private BakedBbModel cachedModel;
    private BakedBbModel.Part body, belly, head, jaw, throat, vest, cape, armL, armR, thighL, thighR, shinL, shinR, footL, footR;

    public ToadRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.5f;
    }

    @Override
    public ResourceLocation getTextureLocation(Toad toad) {
        return TEXTURE;
    }

    private void bind(BakedBbModel model) {
        if (model == cachedModel) {
            return;
        }
        cachedModel = model;
        body = model.part("body");
        belly = model.part("belly");
        head = model.part("head");
        jaw = model.part("jaw");
        throat = model.part("throat");
        vest = model.part("vest");
        cape = model.part("cape");
        armL = model.part("arm_l");
        armR = model.part("arm_r");
        thighL = model.part("thigh_l");
        thighR = model.part("thigh_r");
        shinL = model.part("shin_l");
        shinR = model.part("shin_r");
        footL = model.part("foot_l");
        footR = model.part("foot_r");
    }

    @Override
    public void render(Toad toad, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        BakedBbModel model = BbModels.get(MODEL);
        if (model == null) {
            super.render(toad, yaw, partial, stack, buffers, light);
            return;
        }
        bind(model);
        ToadMotion m = ToadMotion.of(toad);
        float ticks = toad.tickCount + partial;
        float t = ticks / 20f;
        float dt = m.frameDelta(ticks);
        float scale = toad.scale();
        int lod = CreatureRig.lod(toad, scale);
        shadowRadius = 0.5f * scale;

        stack.pushPose();
        float bodyYaw = Mth.rotLerp(partial, toad.yBodyRotO, toad.yBodyRot);
        stack.mulPose(Axis.YP.rotationDegrees(180f - bodyYaw));
        if (toad.deathTime > 0) {
            float d = Math.min(1f, (toad.deathTime + partial - 1f) / 20f * 1.6f);
            stack.mulPose(Axis.ZP.rotationDegrees(160f * Mth.sqrt(d))); // belly up
        }
        float poof = toad.action() == Toad.ACT_SMOKE ? Math.min(1f, (toad.tickCount - toad.actionStart() + partial) / 8f) : 1f;
        float s = scale * (0.55f + 0.45f * CreatureRig.smooth(poof));
        stack.scale(s, s, s);

        model.resetPose();
        Toad.Kind kind = toad.kind();
        if (vest != null) {
            vest.visible = kind == Toad.Kind.CHIEF || kind == Toad.Kind.BATTLE;
        }
        if (cape != null) {
            cape.visible = kind.elder();
        }
        posture(toad, m, dt);
        hop(toad, m, partial, dt);
        idleLife(toad, m, t, dt, lod);
        look(toad, m, partial, dt, bodyYaw);
        action(toad, m, partial);
        reactions(toad, m, dt);

        int overlay = LivingEntityRenderer.getOverlayCoords(toad, 0f);
        model.render(stack, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), light, overlay, 1f, 1f, 1f, 1f);
        if (OUTLINE_PX > 0f && lod < 2) {
            float dist = (float) Math.sqrt(entityRenderDispatcher.distanceToSqr(toad));
            float px = Mth.clamp(OUTLINE_PER_DISTANCE * dist * 16f / scale, 0.12f, OUTLINE_PX * (lod == 0 ? 1f : 1.6f));
            model.renderOutline(stack, buffers.getBuffer(RenderType.entityCutout(TEXTURE)), light, px, 0.08f, 0.06f, 0.04f, NO_OUTLINE);
        }
        model.render(stack, buffers.getBuffer(RenderType.eyes(GLOW)), 0xF000F0, overlay, 0.7f, 0.7f, 0.7f, 1f);
        stack.popPose();
        super.render(toad, yaw, partial, stack, buffers, light); // the name tag (the partner's name, level and mood)
    }

    /** Mood → posture: a sulking toad hangs its head and squats low; a happy one sits up with its throat puffed. */
    private void posture(Toad toad, ToadMotion m, float dt) {
        float droop = 0f, puff = 0.1f, crouch = 0f;
        switch (toad.mood()) {
            case Toad.MOOD_SULKING -> { droop = 0.35f; crouch = 0.4f; puff = 0f; }
            case Toad.MOOD_GRUMPY -> { droop = 0.15f; crouch = 0.2f; }
            case Toad.MOOD_HAPPY -> { droop = -0.12f; puff = 0.35f; }
            default -> { }
        }
        if (toad.kind().elder()) {
            droop += 0.1f; // old, a little stooped
        }
        m.droop = CreatureRig.approach(m.droop, droop, dt, 0.5f);
        m.puff = CreatureRig.approach(m.puff, puff, dt, 0.6f);
        m.crouch = CreatureRig.approach(m.crouch, crouch, dt, 0.5f);
        if (head != null) {
            head.xRot -= m.droop;
        }
        if (body != null) {
            body.y -= m.crouch * 0.8f;
        }
    }

    /** The hop: crouched before a jump, legs flung back in the air, a squash on landing. */
    private void hop(Toad toad, ToadMotion m, float partial, float dt) {
        double vy = toad.getDeltaMovement().y;
        boolean airborne = !toad.onGround();
        if (m.wasAirborne && !airborne) {
            m.squash.kick(-6f);
        }
        m.wasAirborne = airborne;
        m.squash.step(0f, 60f, 9f, dt);
        float speed = Math.min(1f, toad.walkAnimation.speed(partial));
        float air = airborne ? Mth.clamp((float) vy * 3f + 0.5f, 0f, 1f) : 0f;
        float rise = airborne ? 1f : 0f;
        float squat = Mth.clamp(-m.squash.a * 0.08f, 0f, 0.6f) + speed * 0.15f * (1f - rise);
        if (body != null) {
            body.y -= squat * 1.4f;
            body.xRot += airborne ? -0.25f * air : 0f; // nose up on the way up
            body.scaleY *= 1f - Math.max(-0.12f, Math.min(0.15f, m.squash.a * 0.02f));
        }
        float legs = rise * (0.9f + 0.4f * air);
        for (BakedBbModel.Part thigh : new BakedBbModel.Part[] {thighL, thighR}) {
            if (thigh != null) {
                thigh.xRot += legs * 0.9f - squat * 0.3f; // kicked out behind
            }
        }
        for (BakedBbModel.Part shin : new BakedBbModel.Part[] {shinL, shinR}) {
            if (shin != null) {
                shin.xRot += legs * 0.7f;
            }
        }
        for (BakedBbModel.Part arm : new BakedBbModel.Part[] {armL, armR}) {
            if (arm != null) {
                arm.xRot += rise * -0.6f + squat * 0.3f; // reaching forward to land
            }
        }
    }

    /** Breathing (belly and throat on their own rhythm), croaks, a glance round now and then. */
    private void idleLife(Toad toad, ToadMotion m, float t, float dt, int lod) {
        float phase = (m.seed & 255) / 40f;
        float breath = Mth.sin(t * 2.4f + phase) * 0.5f + 0.5f;
        if (belly != null) {
            float b = 1f + 0.035f * breath;
            belly.scaleX *= b;
            belly.scaleY *= b;
        }
        float croak = lod < 2 ? m.croak.value(t) : 0f;
        m.sac.step(m.puff + croak * 1.1f + breath * 0.12f, 40f, 7f, dt);
        if (throat != null) {
            float p = 1f + Math.max(0f, m.sac.a) * 0.6f;
            throat.scaleX *= p;
            throat.scaleY *= p;
            throat.scaleZ *= 1f + Math.max(0f, m.sac.a) * 0.3f;
        }
        if (jaw != null) {
            jaw.xRot += croak * 0.08f;
        }
        if (cape != null && cape.visible) {
            m.cape.step((float) toad.getDeltaMovement().horizontalDistance() * 4f, 25f, 5f, dt);
            cape.xRot -= m.cape.a * 0.5f;
        }
    }

    private void look(Toad toad, ToadMotion m, float partial, float dt, float bodyYaw) {
        float headYaw = Mth.wrapDegrees(Mth.rotLerp(partial, toad.yHeadRotO, toad.yHeadRot) - bodyYaw);
        float pitch = Mth.lerp(partial, toad.xRotO, toad.getXRot());
        m.lookYaw = CreatureRig.approach(m.lookYaw, Mth.clamp(headYaw, -40f, 40f), dt, 0.25f);
        m.lookPitch = CreatureRig.approach(m.lookPitch, Mth.clamp(pitch, -25f, 25f), dt, 0.3f);
        if (head != null) {
            head.yRot -= m.lookYaw * Mth.DEG_TO_RAD; // (a turn to the right is a turn against the clock here)
            head.xRot -= m.lookPitch * Mth.DEG_TO_RAD * 0.6f;
        }
    }

    /** The server's action, in four beats: wind-up, the blow, follow-through, settle. */
    private void action(Toad toad, ToadMotion m, float partial) {
        byte action = toad.action();
        if (action == Toad.ACT_NONE || action == Toad.ACT_SMOKE) {
            return;
        }
        float secs = (toad.tickCount - toad.actionStart() + partial) / 20f;
        float w = CreatureRig.envelope(secs, ACTION_SECONDS);
        if (w <= 0f) {
            return;
        }
        float windup = Mth.clamp(secs / 0.3f, 0f, 1f);
        float strike = secs > 0.3f ? Mth.clamp((secs - 0.3f) / 0.12f, 0f, 1f) : 0f;
        switch (action) {
            case Toad.ACT_TONGUE -> {
                if (head != null) {
                    head.xRot += w * (0.15f * windup - 0.35f * strike);
                    head.z -= w * strike * 1.5f; // the lunge
                }
                if (jaw != null) {
                    jaw.xRot += w * (0.2f * windup + 0.5f * strike);
                }
            }
            case Toad.ACT_SPIT -> {
                if (head != null) {
                    head.xRot += w * (0.35f * windup - 0.5f * strike); // rear back, then thrust
                }
                if (jaw != null) {
                    jaw.xRot += w * 0.45f * strike;
                }
                if (throat != null) {
                    float p = 1f + w * windup * (1f - strike) * 0.8f;
                    throat.scaleX *= p;
                    throat.scaleY *= p;
                }
            }
            case Toad.ACT_STOMP -> {
                if (body != null) {
                    body.y += w * (2.0f * windup - 3.0f * strike);
                    body.xRot += w * (-0.3f * windup + 0.25f * strike);
                }
            }
            case Toad.ACT_CROAK -> {
                if (throat != null) {
                    float p = 1f + w * 0.9f;
                    throat.scaleX *= p;
                    throat.scaleY *= p;
                }
                if (jaw != null) {
                    jaw.xRot += w * 0.12f;
                }
            }
            default -> { }
        }
    }

    /** A hurt rock: the body jolts back and wobbles out. */
    private void reactions(Toad toad, ToadMotion m, float dt) {
        if (toad.hurtTime > 0 && toad.hurtTime != m.lastHurt && toad.hurtTime == toad.hurtDuration) {
            m.rock.kick(5f / Math.max(1f, toad.scale()));
        }
        m.lastHurt = toad.hurtTime;
        m.rock.step(0f, 50f, 8f, Math.max(dt, 0.001f));
        if (body != null) {
            body.xRot += m.rock.a * 0.08f;
        }
    }
}
