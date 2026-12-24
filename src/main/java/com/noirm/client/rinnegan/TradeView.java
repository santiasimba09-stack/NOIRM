package com.noirm.client.rinnegan;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.noirm.Noirm;
import com.noirm.rinnegan.RinneData;
import com.noirm.rinnegan.RinnePackets;
import com.noirm.rinnegan.RinneTrade;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * Trading places as it is seen. Whoever is traded keeps the last picture they had, and it opens like an iris on the new one: the
 * one they looked at stays in the middle, and the world round them is another. Before it: a thin ring round whatever the eye
 * would take, with a pip for each trade that is left.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class TradeView {
    /** How long the old picture takes to open (ms). */
    private static final long OPENS = 380;
    private static final int SEGMENTS = 96;
    /** How far outside the iris the old picture is twisted, ring by ring (halves of the screen's height). */
    private static final float[] OUT = {0f, 0.025f, 0.06f, 0.11f, 0.18f, 0.28f, 0.42f, 0.62f, 3f};
    private static final int VIOLET = 0xCDBEFF;

    private static TextureTarget old;
    private static long since = -OPENS * 2, taken;
    /** What the eye would trade with now, and what it holds while it looks for the other one (entity ids, -1 none). */
    private static int marked = -1, kept = -1;
    private static float shown, shownBefore;
    /** With nobody in sight: the piece of the world it would take. */
    private static java.util.List<net.minecraft.core.BlockPos> stone = java.util.List.of();
    private static float stoneShown, stoneBefore;

    private TradeView() {}

    // ---------------------------------------------------------------- the trade

    public static void traded(RinnePackets.Traded trade) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        Entity a = mc.level.getEntity(trade.a()), b = mc.level.getEntity(trade.b()), me = mc.getCameraEntity();
        if (me != null && (a == me || b == me)) {
            if (System.currentTimeMillis() - taken > 400) { // nobody saw it coming: the picture as it is, HUD and all
                keep(mc);
            }
            since = System.currentTimeMillis();
        }
        there(mc, a, trade.toA());
        there(mc, b, trade.toB());
    }

    /** At once: nobody is seen on the way. */
    private static void there(Minecraft mc, Entity body, Vec3 at) {
        if (body == null || body == mc.player) { // the player's own place comes with the game's own packet, right after this one
            return;
        }
        body.lerpTo(at.x, at.y, at.z, body.getYRot(), body.getXRot(), 1, true);
        body.setPos(at.x, at.y, at.z);
        body.xo = body.xOld = at.x;
        body.yo = body.yOld = at.y;
        body.zo = body.zOld = at.z;
    }

    /** The picture on the screen, kept. */
    private static void keep(Minecraft mc) {
        RenderTarget main = mc.getMainRenderTarget();
        if (old == null || old.width != main.width || old.height != main.height) {
            if (old != null) {
                old.destroyBuffers();
            }
            old = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
            old.setFilterMode(GL11.GL_LINEAR);
        }
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, old.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        main.bindWrite(true);
    }

    /** Under the HUD, which is the same in both pictures; without a HUD, right after the world. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void overWorld(RenderGuiEvent.Pre event) {
        iris();
        ready();
    }

    /** While the eye rests on somebody, every picture may be the last one from here: it is kept without the HUD. */
    private static void ready() {
        if ((marked >= 0 || kept >= 0 || stoneShown > 0f) && System.currentTimeMillis() - since > OPENS) {
            keep(Minecraft.getInstance());
            taken = System.currentTimeMillis();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void afterWorld(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL && Minecraft.getInstance().options.hideGui) {
            iris();
            ready();
        }
    }

    private static void iris() {
        float t = (System.currentTimeMillis() - since) / (float) OPENS;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        if (t < 0f || t >= 1f || old == null || old.width != main.width || old.height != main.height) {
            return;
        }
        float wide = main.width / (float) main.height, r = 0.02f + 2.3f * (float) Math.pow(t, 1.45), twist = 1.5f * (1f - 0.6f * t);
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f(), VertexSorting.ORTHOGRAPHIC_Z);
        PoseStack stack = RenderSystem.getModelViewStack();
        stack.pushPose();
        stack.setIdentity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.disableBlend();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, old.getColorTextureId());
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int k = 0; k + 1 < OUT.length; k++) {
            for (int i = 0; i < SEGMENTS; i++) {
                float a0 = i * Mth.TWO_PI / SEGMENTS, a1 = (i + 1) * Mth.TWO_PI / SEGMENTS;
                before(b, a0, OUT[k], r, twist, wide);
                before(b, a1, OUT[k], r, twist, wide);
                before(b, a1, OUT[k + 1], r, twist, wide);
                before(b, a0, OUT[k + 1], r, twist, wide);
            }
        }
        BufferUploader.drawWithShader(b.end());
        // the edge: a dark breath on both sides, and rings of light that run after one another
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        edge(b, r - 0.16f, r, 0x0A0614, 0f, 0.75f, wide);
        edge(b, r, r + 0.10f, 0x0A0614, 0.75f, 0f, wide);
        BufferUploader.drawWithShader(b.end());
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float left = 1f - t * t;
        for (int k = 0; k < 4; k++) {
            float at = r * (1f - 0.15f * k), thin = 0.011f - 0.002f * k, light = left * (1f - 0.24f * k);
            edge(b, at - thin, at, k == 0 ? 0xFFFFFF : VIOLET, 0f, light, wide);
            edge(b, at, at + thin * 1.4f, k == 0 ? 0xFFFFFF : VIOLET, light, 0f, wide);
        }
        edge(b, r, r + 0.13f, VIOLET, 0.5f * left, 0f, wide);
        BufferUploader.drawWithShader(b.end());
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        stack.popPose();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.restoreProjectionMatrix();
    }

    /** Flat on the screen, whatever is drawn there: from -1 to 1 both ways. */
    private static void flat(Runnable draws) {
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f(), VertexSorting.ORTHOGRAPHIC_Z);
        PoseStack stack = RenderSystem.getModelViewStack();
        stack.pushPose();
        stack.setIdentity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        draws.run();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        stack.popPose();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.restoreProjectionMatrix();
    }

    /** Three rings of light round the middle of the screen, {@code r} half screens out. */
    static void rings(float r, float light) {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        float wide = main.width / (float) main.height;
        flat(() -> {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            BufferBuilder b = Tesselator.getInstance().getBuilder();
            b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            for (int k = 0; k < 3; k++) {
                float at = r * (1f - 0.2f * k), thin = 0.03f - 0.007f * k, much = light * (1f - 0.28f * k);
                edge(b, at - thin * 3, at, VIOLET, 0f, much, wide);
                edge(b, at, at + thin, k == 0 ? 0xFFFFFF : VIOLET, much, 0f, wide);
            }
            BufferUploader.drawWithShader(b.end());
        });
    }

    /** {@code picture} over what is there, and {@code gone} of it is gone (0-1), from the middle outwards and softly. */
    static void through(RenderTarget picture, float gone) {
        float wide = picture.width / (float) picture.height, soft = 0.9f, r = gone * (Mth.sqrt(1 + wide * wide) + soft) - soft;
        flat(() -> {
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, picture.getColorTextureId());
            BufferBuilder b = Tesselator.getInstance().getBuilder();
            b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (int k = 0; k <= 8; k++) {
                float in = Math.max(0f, r + soft * k / 8f), out = k == 8 ? 4f : Math.max(0f, r + soft * (k + 1) / 8f), a0 = fades(k / 8f), a1 = k == 8 ? 1f : fades((k + 1) / 8f);
                if (out <= 0f) {
                    continue;
                }
                for (int i = 0; i < SEGMENTS; i++) {
                    float from = i * Mth.TWO_PI / SEGMENTS, to = (i + 1) * Mth.TWO_PI / SEGMENTS;
                    kept(b, from, in, a0, wide);
                    kept(b, to, in, a0, wide);
                    kept(b, to, out, a1, wide);
                    kept(b, from, out, a1, wide);
                }
            }
            BufferUploader.drawWithShader(b.end());
        });
    }

    private static float fades(float t) {
        return t * t * (3 - 2 * t);
    }

    private static void kept(BufferBuilder b, float a, float d, float alpha, float wide) {
        float x = d * Mth.cos(a) / wide, y = d * Mth.sin(a);
        b.vertex(x, y, 0).uv(0.5f + 0.5f * x, 0.5f + 0.5f * y).color(1f, 1f, 1f, alpha).endVertex();
    }

    /** A point of the old picture, {@code out} from the iris' edge: near it, it is turned like a wheel and pushed aside. */
    private static void before(BufferBuilder b, float a, float out, float r, float twist, float wide) {
        float d = r + out, near = (float) Math.exp(-out / 0.16f), from = Math.max(0f, d - 0.13f * near), at = a + twist * near;
        float u = Mth.clamp(0.5f + 0.5f * from * Mth.cos(at) / wide, 0.001f, 0.999f), v = Mth.clamp(0.5f + 0.5f * from * Mth.sin(at), 0.001f, 0.999f);
        b.vertex(d * Mth.cos(a) / wide, d * Mth.sin(a), 0).uv(u, v).color(255, 255, 255, 255).endVertex();
    }

    private static void edge(BufferBuilder b, float r0, float r1, int color, float in, float out, float wide) {
        if (r1 <= 0f) {
            return;
        }
        r0 = Math.max(0f, r0);
        for (int i = 0; i < SEGMENTS; i++) {
            float a0 = i * Mth.TWO_PI / SEGMENTS, a1 = (i + 1) * Mth.TWO_PI / SEGMENTS;
            lit(b, a0, r0, color, in, wide);
            lit(b, a1, r0, color, in, wide);
            lit(b, a1, r1, color, out, wide);
            lit(b, a0, r1, color, out, wide);
        }
    }

    private static void lit(BufferBuilder b, float a, float d, int color, float alpha, float wide) {
        b.vertex(d * Mth.cos(a) / wide, d * Mth.sin(a), 0).color(color >> 16 & 255, color >> 8 & 255, color & 255, (int) (255 * Mth.clamp(alpha, 0f, 1f))).endVertex();
    }

    // ---------------------------------------------------------------- the mark

    /** The key went down with the eye on {@code marked}: it is kept until the key comes up. */
    static void hold(boolean down) {
        kept = down && ClientRinne.state().own()[0] >= RinneTrade.MASTERED * 100 ? marked : -1;
    }

    @SubscribeEvent
    public static void look(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) {
            return;
        }
        shownBefore = shown;
        boolean looks = mc.level != null && mc.player != null && mc.screen == null && (mc.player.isShiftKeyDown() || kept >= 0)
                && ClientRinne.open() && ClientRinne.state().which() == RinneData.Eyes.ONE && ClientRinne.trades() > 0;
        Entity seen = looks ? RinneTrade.seen(mc.player, RinneTrade.RANGE) : null;
        if (seen != null && !RinneTrade.tooBig(seen)) {
            if (seen.getId() != marked) {
                shown = shownBefore = 0f;
            }
            marked = seen.getId();
            shown = Math.min(1f, shown + 0.34f);
        } else {
            shown = Math.max(0f, shown - 0.34f);
            if (shown <= 0f) {
                marked = -1;
            }
        }
        if (!looks) {
            kept = -1;
        }
        stoneBefore = stoneShown;
        net.minecraft.core.BlockPos block = looks && seen == null ? RinneTrade.block(mc.player, RinneTrade.RANGE) : null;
        Entity goes = kept >= 0 ? mc.level.getEntity(kept) : mc.player;
        java.util.List<net.minecraft.core.BlockPos> piece = block == null || goes == null ? java.util.List.of() : RinneTrade.piece(mc.level, block, goes);
        if (piece.isEmpty()) {
            stoneShown = Math.max(0f, stoneShown - 0.34f);
        } else {
            if (!piece.equals(stone)) {
                stoneShown = stoneBefore = Math.min(stoneShown, 0.35f);
            }
            stone = piece;
            stoneShown = Math.min(1f, stoneShown + 0.34f);
        }
    }

    @SubscribeEvent
    public static void marks(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || mc.level == null || marked < 0 && kept < 0 && stoneShown <= 0f && stoneBefore <= 0f) {
            return;
        }
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        VertexConsumer out = buffers.getBuffer(RenderType.lightning());
        float partial = event.getPartialTick(), time = mc.level.getGameTime() % 100000 + partial;
        mark(event, out, mc.level.getEntity(kept), 1f, time, true);
        if (marked != kept) {
            mark(event, out, mc.level.getEntity(marked), Mth.lerp(partial, shownBefore, shown), time, false);
        }
        if (!stone.isEmpty() && Math.max(stoneShown, stoneBefore) > 0f) {
            net.minecraft.core.BlockPos low = stone.get(0);
            float tall = stone.get(stone.size() - 1).getY() - low.getY() + 1;
            mark(event, out, Vec3.atBottomCenterOf(low), 1f, tall, Mth.lerp(partial, stoneBefore, stoneShown), time, false);
        }
        buffers.endBatch(RenderType.lightning());
    }

    private static void mark(RenderLevelStageEvent event, VertexConsumer out, Entity body, float much, float time, boolean held) {
        if (body != null) {
            mark(event, out, body.getPosition(event.getPartialTick()), body.getBbWidth(), body.getBbHeight(), much, time, held);
        }
    }

    private static void mark(RenderLevelStageEvent event, VertexConsumer out, Vec3 foot, float width, float tall, float much, float time, boolean held) {
        if (much <= 0f) {
            return;
        }
        Vec3 eye = event.getCamera().getPosition(), mid = foot.add(0, tall * 0.5, 0).subtract(eye);
        float far = (float) mid.length(), size = Math.max(0.42f * Mth.sqrt(width * width + tall * tall) + 0.12f, far * 0.028f);
        Vec3 at = mid.scale(Math.max(0.3, 1 - (width * 0.5 + 0.1) / Math.max(0.6f, far))); // in front of the body, not through it
        size *= (1f + 0.7f * (1 - much) * (1 - much)) * (float) (at.length() / Math.max(0.6f, far));
        float thin = Math.max(0.012f, (float) at.length() * 0.0032f);
        PoseStack stack = event.getPoseStack();
        stack.pushPose();
        stack.translate(at.x, at.y, at.z);
        stack.mulPose(event.getCamera().rotation());
        Matrix4f m = stack.last().pose();
        LittleMoonRenderer.ring(out, m, size, size + thin, 0xFFFFFF, 0.9f * much, VIOLET, 0.75f * much);
        LittleMoonRenderer.ring(out, m, size + thin, size + thin * 5f, VIOLET, 0.30f * much, VIOLET, 0f);
        if (held) {
            LittleMoonRenderer.ring(out, m, size * 0.82f, size * 0.82f + thin, VIOLET, 0.8f, VIOLET, 0.6f);
        }
        int left = ClientRinne.trades();
        for (int i = 0; i < ClientRinne.mostTrades(); i++) { // the trades that are left ride on the ring
            float a = Mth.HALF_PI + (i - (ClientRinne.mostTrades() - 1) / 2f) * 0.42f + (held ? time * 0.05f : 0f);
            stack.pushPose();
            stack.translate(Mth.cos(a) * (size + thin * 0.5f), Mth.sin(a) * (size + thin * 0.5f), -0.002f);
            LittleMoonRenderer.ring(out, stack.last().pose(), i < left ? 0f : thin * 1.6f, thin * 2.6f, 0xFFFFFF, i < left ? much : 0.4f * much, VIOLET, i < left ? 0.9f * much : 0.3f * much);
            stack.popPose();
        }
        stack.popPose();
    }
}
