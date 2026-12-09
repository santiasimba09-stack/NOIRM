package com.noirm.client.snake;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.client.model.BakedBbModel;
import com.noirm.client.model.BbModels;
import com.noirm.client.model.CreatureRig;
import com.noirm.orochimaru.Snake;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Orochimaru's snakes (wave "Orochimaru"): one Blockbench model ({@code models/bb/snake.bbmodel}, drawn by
 * {@code tools/beastgen/gen_snake.py}), scaled and tinted per kind. Brought to life in layers each frame: the slither (a
 * travelling wave down the ten chained segments, faster and wider when it moves) → the alert rise (the front third lifts
 * and the head levels out at its target, cobra-like) → the tongue's flicks → actions (the bite: a lunge with the jaw
 * open; the coil: the body curls tight; the tail sweep; the hiss) → a hurt shudder. The server decides kind and action.
 */
public final class SnakeRenderer extends EntityRenderer<Snake> {
    public static final ResourceLocation MODEL = Noirm.id("snake");
    public static final ResourceLocation TEXTURE = Noirm.id("textures/entity/snake/snake.png");
    public static final ResourceLocation GLOW = Noirm.id("textures/entity/snake/snake_glow.png");
    static final float OUTLINE_PX = 0.3f, OUTLINE_PER_DISTANCE = 0.0035f;
    private static final java.util.Set<String> NO_OUTLINE = java.util.Set.of("eye_l", "eye_r", "tongue", "fork_l", "fork_r");
    private static final int SEGMENTS = 10;

    /** Per-snake smoothing (the rise, the wave's speed). */
    private static final class Motion {
        float last = -1, rise, speed, phase, lookYaw;
    }

    private static final Map<Snake, Motion> MOTION = new WeakHashMap<>();

    private BakedBbModel cachedModel;
    private BakedBbModel.Part head, jaw, tongue;
    private final BakedBbModel.Part[] seg = new BakedBbModel.Part[SEGMENTS];

    public SnakeRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.4f;
    }

    @Override
    public ResourceLocation getTextureLocation(Snake snake) {
        return TEXTURE;
    }

    private void bind(BakedBbModel model) {
        if (model == cachedModel) {
            return;
        }
        cachedModel = model;
        head = model.part("head");
        jaw = model.part("jaw");
        tongue = model.part("tongue");
        for (int i = 0; i < SEGMENTS; i++) {
            seg[i] = model.part("seg" + i);
        }
    }

    @Override
    public void render(Snake snake, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        BakedBbModel model = BbModels.get(MODEL);
        if (model == null) {
            super.render(snake, yaw, partial, stack, buffers, light);
            return;
        }
        bind(model);
        Motion m = MOTION.computeIfAbsent(snake, s -> new Motion());
        float ticks = snake.tickCount + partial;
        float dt = m.last < 0 ? 0f : Math.max(0f, Math.min(0.25f, (ticks - m.last) / 20f));
        m.last = ticks;
        float scale = snake.scale();
        int lod = CreatureRig.lod(snake, scale);
        shadowRadius = 0.35f * scale;

        stack.pushPose();
        float bodyYaw = Mth.rotLerp(partial, snake.yBodyRotO, snake.yBodyRot);
        stack.mulPose(Axis.YP.rotationDegrees(180f - bodyYaw));
        if (snake.deathTime > 0) {
            float d = Math.min(1f, (snake.deathTime + partial - 1f) / 20f * 1.6f);
            stack.mulPose(Axis.ZP.rotationDegrees(150f * Mth.sqrt(d)));
        }
        byte action = snake.action();
        float actionSecs = (snake.tickCount - snake.actionStart() + partial) / 20f;
        float poof = action == Snake.ACT_SMOKE ? Math.min(1f, actionSecs * 2.5f) : 1f;
        float s = scale * (0.55f + 0.45f * CreatureRig.smooth(poof));
        stack.scale(s, s, s);
        // the model's body runs from its head at -z to its tail at +z: centre it on the hitbox
        stack.translate(0, 0, -2f / 16f);

        model.resetPose();
        // ---- the slither
        float moving = (float) Math.min(1.0, snake.getDeltaMovement().horizontalDistance() * 12.0);
        m.speed = CreatureRig.approach(m.speed, moving, dt, 0.25f);
        m.phase += dt * (1.2f + 6.5f * m.speed);
        float amp = 0.10f + 0.22f * m.speed;
        for (int i = 1; i < SEGMENTS; i++) {
            if (seg[i] != null) {
                seg[i].yRot += Mth.sin(m.phase - i * 0.75f) * amp * (0.7f + i * 0.06f);
            }
        }
        // ---- the rise: alert snakes lift their front and hold the head level
        boolean alert = snake.getTarget() != null || action == Snake.ACT_HISS || action == Snake.ACT_BITE;
        m.rise = CreatureRig.approach(m.rise, alert ? 1f : 0f, dt, 0.35f);
        if (seg[0] != null) {
            seg[0].xRot -= 0.55f * m.rise;
            seg[0].yRot += Mth.sin(m.phase * 0.5f) * 0.08f * (1 - m.speed);
        }
        if (seg[1] != null) {
            seg[1].xRot += 0.25f * m.rise;
        }
        if (head != null) {
            head.xRot += 0.45f * m.rise;
            float headYaw = Mth.wrapDegrees(Mth.rotLerp(partial, snake.yHeadRotO, snake.yHeadRot) - bodyYaw);
            m.lookYaw = CreatureRig.approach(m.lookYaw, Mth.clamp(headYaw, -50f, 50f), dt, 0.2f);
            head.yRot -= m.lookYaw * Mth.DEG_TO_RAD * 0.6f;
            if (seg[0] != null) {
                seg[0].yRot -= m.lookYaw * Mth.DEG_TO_RAD * 0.4f;
            }
        }
        // ---- the tongue: quick double flicks now and then
        if (tongue != null) {
            float cycle = (ticks + snake.getId() * 13) % 50f;
            float flick = cycle < 8 ? Mth.sin(cycle / 8f * Mth.PI * 2f) : 0f;
            tongue.visible = lod < 2 && Math.abs(flick) > 0.05f;
            tongue.scaleZ = 0.4f + 0.6f * Math.abs(flick);
        }
        // ---- actions
        float w = CreatureRig.envelope(actionSecs, 0.9f);
        switch (action) {
            case Snake.ACT_BITE -> {
                if (seg[0] != null) {
                    seg[0].z -= 3f * w;
                }
                if (jaw != null) {
                    jaw.xRot += 0.9f * w;
                }
            }
            case Snake.ACT_HISS -> {
                if (jaw != null) {
                    jaw.xRot += 0.5f * w;
                }
                if (head != null) {
                    head.xRot -= 0.15f * w;
                }
            }
            case Snake.ACT_COIL -> {
                float c = CreatureRig.envelope(actionSecs, 1.6f);
                for (int i = 1; i < SEGMENTS; i++) {
                    if (seg[i] != null) {
                        seg[i].yRot += 0.55f * c;
                    }
                }
            }
            case Snake.ACT_SWEEP -> {
                for (int i = 4; i < SEGMENTS; i++) {
                    if (seg[i] != null) {
                        seg[i].yRot += Mth.sin(actionSecs * 9f) * 0.5f * w;
                    }
                }
            }
            default -> { }
        }
        if (snake.hurtTime > 0 && seg[0] != null) {
            seg[0].yRot += Mth.sin(snake.hurtTime * 2.4f) * 0.12f;
        }

        int tint = snake.kind().tint;
        float r = ((tint >> 16) & 0xFF) / 255f, g = ((tint >> 8) & 0xFF) / 255f, b = (tint & 0xFF) / 255f;
        int overlay = LivingEntityRenderer.getOverlayCoords(snake, 0f);
        model.render(stack, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), light, overlay, r, g, b, 1f);
        if (OUTLINE_PX > 0f && lod < 2) {
            float dist = (float) Math.sqrt(entityRenderDispatcher.distanceToSqr(snake));
            float px = Mth.clamp(OUTLINE_PER_DISTANCE * dist * 16f / scale, 0.12f, OUTLINE_PX * (lod == 0 ? 1f : 1.6f));
            model.renderOutline(stack, buffers.getBuffer(RenderType.entityCutout(TEXTURE)), light, px, 0.05f, 0.04f, 0.05f, NO_OUTLINE);
        }
        model.render(stack, buffers.getBuffer(RenderType.eyes(GLOW)), 0xF000F0, overlay, 0.8f, 0.8f, 0.8f, 1f);
        stack.popPose();
        super.render(snake, yaw, partial, stack, buffers, light);
    }
}
