package com.noirm.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.Noirm;
import com.noirm.client.eyes.AwakeningScene;
import com.noirm.client.eyes.EyeMarks;
import com.noirm.client.rinnegan.RinneFace;
import com.noirm.client.rinnegan.RinneOpening;
import com.noirm.creator.FacePaint;
import com.noirm.creator.SkinPaint;
import com.noirm.dojutsu.Mangekyo;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * The living face and the eyes in it (players, ninja, villagers): gives a painted face its mood ({@link Faces}, {@link LiveSkin}) and,
 * when a dōjutsu is awake, lights the eyes: what the skin shows between the lids is drawn again full-bright a hair in front of it,
 * with the fine pattern (tomoe, a Mangekyō, the Rinnegan's rings) cut by the same lids ({@link EyeHole}), then the glow around it.
 *
 * <p>An account's own skin has no face of ours: it gets the old drawn overlays over whatever its eyes are.
 */
public class SharinganEyesLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    private static final RenderType SHARINGAN = RenderType.entityCutoutNoCull(Noirm.id("textures/entity/sharingan_eyes_round.png"));
    private static final RenderType BYAKUGAN = RenderType.eyes(Noirm.id("textures/entity/byakugan_eyes_round.png"));
    private static final RenderType PATTERNS = RenderType.entityCutoutNoCull(MangekyoEffects.PATTERNS);
    private static final RenderType LIDS = RenderType.entityCutoutNoCull(new net.minecraft.resources.ResourceLocation("textures/misc/white.png"));
    private static final int FULL_BRIGHT = 0xF000F0;
    /** Points around each pattern's circle. */
    private static final int SEGMENTS = 20;
    /** Past this many blocks the pattern painted in the skin is enough. */
    private static final double FINE = 24;
    /** In front of the face, in model pixels: the lit eye, the pattern on it, a second one over that. */
    private static final float Z_EYE = -4.012f;
    private static final float Z_DISC = -4.02f;
    private static final float Z_OVER = -4.03f;

    public SharinganEyesLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (entity.isInvisible() || (GoreClient.severed(entity.getId()) & 1) != 0) { // invisible, or the head is gone
            return;
        }
        com.noirm.client.eyes.ChakraFeet.mark(entity, getParentModel(), poseStack, partialTick);
        if (com.noirm.client.speed.Drawing.simple() && !EyesNow.of(entity).any()) {
            return; // too far for a face to move: the painted one does (open eyes still shine)
        }
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        boolean me = entity == mc.player;
        LiveSkin skin = Faces.of(entity);
        EyesNow eyes = EyesNow.of(entity);
        double far = me && mc.screen != null ? 0 : mc.gameRenderer.getMainCamera().getPosition().distanceTo(entity.getEyePosition(partialTick));
        if (skin != null && skin.leads(entity.getId(), far)) {
            skin.show(Faces.mood(entity, eyes, partialTick));
        }
        poseStack.pushPose();
        HairLayer.toHead(poseStack, getParentModel());
        if (me && RinneOpening.filming()) {
            RinneOpening.face(poseStack.last().pose());
        } else if (me && AwakeningScene.closeUp()) {
            AwakeningScene.face(poseStack.last().pose());
        }
        if (me && AwakeningScene.eyesShut()) {
            if (skin == null) {
                lids(poseStack, buffers, light);
            }
        } else {
            eyes(poseStack, buffers, light, entity, skin, eyes, me, far, ageInTicks, partialTick);
        }
        poseStack.popPose();
    }

    private void eyes(PoseStack poseStack, MultiBufferSource buffers, int light, T entity, LiveSkin skin, EyesNow eyes, boolean me, double far,
                      float ageInTicks, float partialTick) {
        boolean turning = me && AwakeningScene.turning();
        int look = eyes.mangekyo();
        int rings = eyes.rings();
        boolean fused = eyes.fused();
        float opening = turning ? 1f : EyeMarks.opening(entity, !eyes.any() || eyes.calm() ? 0 : look != 0 ? 16 + look : eyes.byakugan() ? 8 : eyes.stage());
        if (skin == null && eyes.any() && rings < 2 && (look == 0 || eyes.stage() == 0)) {
            headOverlay(poseStack, buffers, eyes.byakugan() ? BYAKUGAN : SHARINGAN);
        }
        for (int side = -1; side <= 1; side += 2) {
            FacePaint.Opening open = skin == null ? null : skin.eye(side);
            EyeHole hole = skin == null ? EyeHole.account(side) : EyeHole.of(open);
            FacePaint.Kind kind = eyes.kind(side < 0, false);
            if (skin != null && open != null && kind == FacePaint.Kind.OWN) {
                kind = FacePaint.kind(skin.face(), FacePaint.Mood.CALM, side);
            }
            if (hole == null || kind == FacePaint.Kind.OWN || kind == FacePaint.Kind.SAGE) {
                continue;
            }
            if (skin != null) {
                lit(poseStack, buffers.getBuffer(RenderType.entityCutoutNoCull(skin.texture)), EyeHole.whole(open));
            }
            if (far > FINE) {
                continue;
            }
            switch (kind) {
                case RINGS, RINGS_TOMOE -> RinneFace.rings(poseStack, buffers, hole, kind == FacePaint.Kind.RINGS_TOMOE);
                case MANGEKYO -> {
                    float spin = ageInTicks * 1.5f + EyeMarks.whirl(opening);
                    int donor = Mangekyo.lookDonor(look);
                    disc(poseStack, buffers.getBuffer(PATTERNS), hole, Z_DISC, hole.r(), Mangekyo.lookPattern(look), Mangekyo.PATTERNS, spin);
                    if (donor >= 0) {
                        disc(poseStack, buffers.getBuffer(PATTERNS), hole, Z_OVER, hole.r(), donor, Mangekyo.PATTERNS, 45f - spin);
                    }
                }
                case TOMOE_1, TOMOE_2, TOMOE_3, WHITE_EYE -> {
                    int tomoe = kind == FacePaint.Kind.WHITE_EYE ? fused ? Math.min(3, eyes.stage()) : 0 : kind.ordinal() - FacePaint.Kind.TOMOE_1.ordinal() + 1;
                    if (tomoe > 0) {
                        disc(poseStack, buffers.getBuffer(EyeMarks.TOMOE), hole, Z_DISC, hole.r(), tomoe - 1 + (fused ? 3 : 0), EyeMarks.TOMOE_CELLS,
                                turning ? -AwakeningScene.turned() : -EyeMarks.whirl(opening));
                    }
                }
                default -> { }
            }
            if (turning && AwakeningScene.forming() > 0.5f) { // the new pattern grows out of the turning tomoe
                float grown = 0.25f + 0.75f * Math.min(1f, (AwakeningScene.forming() - 0.5f) * 2f);
                disc(poseStack, buffers.getBuffer(PATTERNS), hole, -4.05f, hole.r() * grown, AwakeningScene.formsInto(), Mangekyo.PATTERNS, AwakeningScene.turned());
            }
            if (me && RinneOpening.forming() >= 0f) {
                RinneFace.forming(poseStack, buffers, hole, RinneOpening.forming());
            }
        }
        float[] iris = skin == null ? Faces.ACCOUNT : skin.iris();
        if (turning) {
            if (fused) {
                EyeMarks.bulge(poseStack, buffers, 1f, entity.tickCount, light);
            }
            EyeMarks.glow(poseStack, buffers, iris[0], iris[1], fused ? 0xFFB4C8 : 0xFF1A14, light, 1f);
            return;
        }
        if (rings > 0) {
            RinneFace.over(poseStack, buffers, entity, look, rings, skin == null ? EyeHole.account(-1) : EyeHole.of(skin.eye(-1)),
                    skin == null ? EyeHole.account(1) : EyeHole.of(skin.eye(1)), iris, opening, ageInTicks, light);
        }
        EyeMarks.strain(poseStack, buffers, entity instanceof com.noirm.entity.SparringNinja ninja ? ninja.eyeStrain() : ClientPowers.eyeStrain(entity.getId()), light);
        if (!eyes.calm()) {
            if (eyes.byakugan()) {
                EyeMarks.bulge(poseStack, buffers, opening, ageInTicks, light);
            }
            boolean sharingan = eyes.stage() > 0;
            if (eyes.any() && rings < 2) {
                EyeMarks.shine(poseStack, buffers, iris[0], iris[1], fused ? 0xFFB4C8 : sharingan ? 0xFF1A14 : 0xB8C0FF, light, opening, true,
                        look != 0 ? 0.34f : 0.20f, look != 0 ? 0.25f : 0f);
            }
            if (rings > 0 || sharingan) { // what stays in the air behind them when they are fast
                int trail = rings > 0 ? com.noirm.client.vfx.Chakra.lerp(com.noirm.rinnegan.Rinnegan.ringPath(look).color(), 0xD8CCFF, 0.3f) : fused ? 0xFFB4C8 : 0xFF2018;
                com.noirm.client.eyes.EyeTrails.mark(entity, poseStack.last().pose(), iris[0], iris[1], trail, rings != 1 || sharingan, partialTick);
            }
        }
        com.noirm.client.clan.CagedBirdView.forehead(poseStack, buffers, entity);
    }

    /** An overlay as big as the whole head, for account skins. */
    private void headOverlay(PoseStack poseStack, MultiBufferSource buffers, RenderType type) {
        net.minecraft.client.model.geom.ModelPart head = getParentModel().head;
        net.minecraft.client.model.geom.PartPose pose = head.storePose();
        head.loadPose(net.minecraft.client.model.geom.PartPose.ZERO); // (the pose stack stands on the head already)
        head.render(poseStack, buffers.getBuffer(type), FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        head.loadPose(pose);
    }

    /** What the skin shows between the lids, once more without any shade. */
    private static void lit(PoseStack poseStack, VertexConsumer out, EyeHole hole) {
        Matrix4f pose = poseStack.last().pose();
        Matrix3f normal = poseStack.last().normal();
        float left = hole.left();
        float w = hole.right() - left;
        int n = 6;
        for (int i = 0; i < n; i++) {
            float a = left + w * i / n;
            float b = left + w * (i + 1) / n;
            skinPoint(out, pose, normal, a, hole.inY(a, -99f));
            skinPoint(out, pose, normal, a, hole.inY(a, 99f));
            skinPoint(out, pose, normal, b, hole.inY(b, 99f));
            skinPoint(out, pose, normal, b, hole.inY(b, -99f));
        }
    }

    private static void skinPoint(VertexConsumer out, Matrix4f pose, Matrix3f normal, float x, float y) {
        float u = (SkinPaint.FACE_AT + (x + 4f) * FacePaint.P) / SkinPaint.SIZE;
        float v = (SkinPaint.FACE_AT + (y + 8f) * FacePaint.P) / SkinPaint.SIZE;
        out.vertex(pose, x / 16f, y / 16f, Z_EYE / 16f).color(255, 255, 255, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(FULL_BRIGHT).normal(normal, 0f, 0f, -1f).endVertex();
    }

    /** Eyes held shut on an account's own skin (the moment before a Sharingan first opens). */
    private static void lids(PoseStack poseStack, MultiBufferSource buffers, int light) {
        VertexConsumer out = buffers.getBuffer(LIDS);
        for (int side = -1; side <= 1; side += 2) {
            patch(poseStack, out, side * Faces.ACCOUNT[0], -4.25f, -2.75f, 1.15f, -4.04f, 0xD8A482, 0.92f, light);
            patch(poseStack, out, side * Faces.ACCOUNT[0], -3.12f, -2.84f, 1.05f, -4.05f, 0xD8A482, 0.18f, light);
        }
    }

    private static void patch(PoseStack poseStack, VertexConsumer out, float x, float top, float bottom, float half, float z, int color, float shade, int light) {
        Matrix4f pose = poseStack.last().pose();
        Matrix3f normal = poseStack.last().normal();
        int r = (int) ((color >> 16 & 0xFF) * shade), g = (int) ((color >> 8 & 0xFF) * shade), b = (int) ((color & 0xFF) * shade);
        float[][] at = {{x - half, top}, {x - half, bottom}, {x + half, bottom}, {x + half, top}};
        for (float[] p : at) {
            out.vertex(pose, p[0] / 16f, p[1] / 16f, z / 16f).color(r, g, b, 255).uv(0.5f, 0.5f).overlayCoords(OverlayTexture.NO_OVERLAY)
                    .uv2(light).normal(normal, 0, 0, -1).endVertex();
        }
    }

    /** A round pattern in the iris, turned by {@code degrees}; the lids stay put and cut it. */
    private static void disc(PoseStack poseStack, VertexConsumer consumer, EyeHole hole, float z, float r, int pattern, int cells, float degrees) {
        Matrix4f pose = poseStack.last().pose();
        Matrix3f normal = poseStack.last().normal();
        float cx = hole.inX(hole.x());
        float cy = hole.inY(cx, hole.y());
        float u0 = Math.floorMod(pattern, cells) / (float) cells;
        float cw = 1f / cells;
        double turn = Math.toRadians(degrees);
        float cos = (float) Math.cos(turn);
        float sin = (float) Math.sin(turn);
        float px = 0f;
        float py = 0f;
        for (int i = 0; i <= SEGMENTS; i++) {
            double t = i * 2 * Math.PI / SEGMENTS;
            float x = hole.inX(hole.x() + (float) Math.cos(t) * r);
            float y = hole.inY(x, hole.y() + (float) Math.sin(t) * r);
            if (i > 0) { // a triangle, sent as a quad with a repeated corner: the centre and two neighbouring points
                vertex(consumer, pose, normal, hole, cx, cy, z, r, cos, sin, u0, cw);
                vertex(consumer, pose, normal, hole, px, py, z, r, cos, sin, u0, cw);
                vertex(consumer, pose, normal, hole, x, y, z, r, cos, sin, u0, cw);
                vertex(consumer, pose, normal, hole, x, y, z, r, cos, sin, u0, cw);
            }
            px = x;
            py = y;
        }
    }

    /** One corner; the pattern is turned by (cos, sin) in the texture. */
    private static void vertex(VertexConsumer consumer, Matrix4f pose, Matrix3f normal, EyeHole hole, float x, float y, float z, float r,
                               float cos, float sin, float u0, float cw) {
        float dx = x - hole.x();
        float dy = y - hole.y();
        float tx = (dx * cos + dy * sin) / (2 * r);
        float ty = (-dx * sin + dy * cos) / (2 * r);
        consumer.vertex(pose, x / 16f, y / 16f, z / 16f).color(255, 255, 255, 255)
                .uv(u0 + (0.5f + tx) * cw, 0.5f + ty).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(FULL_BRIGHT).normal(normal, 0f, 0f, -1f).endVertex();
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Registration {
        private Registration() {}

        @SubscribeEvent
        public static void addLayers(EntityRenderersEvent.AddLayers event) {
            for (String skin : event.getSkins()) {
                LivingEntityRenderer<?, ?> renderer = event.getSkin(skin);
                if (renderer instanceof PlayerRenderer playerRenderer) {
                    playerRenderer.addLayer(new SharinganEyesLayer<>(playerRenderer));
                }
            }
        }
    }
}
