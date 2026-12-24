package com.noirm.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.Noirm;
import com.noirm.client.eyes.EyeMarks;
import com.noirm.creator.PlayerLook;
import com.noirm.entity.NinjaLook;
import com.noirm.entity.SparringNinja;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;

/**
 * Active dōjutsu over the eyes (players and ninjas). Each eye style ({@link PlayerLook} "eyes":
 * round, sharp, wide, narrow, pale) has its own overlay, drawn by {@code tools/skingen/gen_parts.py}
 * to fit that style's lids exactly: the Sharingan is opaque and full-bright (a red iris with black
 * tomoe, the heavy lid still cutting across it), the Byakugan glows additively.
 */
public class SharinganEyesLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    private static final String[] STYLES = {"round", "sharp", "wide", "narrow", "pale"};
    private static final RenderType[] SHARINGAN = new RenderType[STYLES.length];
    private static final RenderType[] BYAKUGAN = new RenderType[STYLES.length];
    /**
     * Where the iris is in each eye style, for the Mangekyō pattern: one eye's centre (model pixels
     * from the middle of the head's front; the other eye is mirrored), its radius, and the band of
     * it you can see between the lids (top, bottom). Printed by {@code gen_parts.py} as "mangekyo fit".
     */
    private static final float[][] IRIS = {
            // x, y, radius, visible top, visible bottom
            {1.625f, -3.5f, 0.5f, -3.75f, -3.0f},      // round
            {1.625f, -3.5f, 0.42f, -3.75f, -3.25f},    // sharp
            {1.625f, -3.5f, 0.4f, -4.0f, -3.0f},       // wide
            {1.625f, -3.375f, 0.5f, -3.75f, -3.25f},   // narrow
            {1.625f, -3.5f, 0.56f, -3.75f, -3.0f},     // pale
    };
    private static final Map<String, Integer> NINJA_STYLES = new HashMap<>();
    private static final int FULL_BRIGHT = 0xF000F0;

    static {
        for (int i = 0; i < STYLES.length; i++) {
            SHARINGAN[i] = RenderType.entityCutoutNoCull(Noirm.id("textures/entity/sharingan_eyes_" + STYLES[i] + ".png"));
            BYAKUGAN[i] = RenderType.eyes(Noirm.id("textures/entity/byakugan_eyes_" + STYLES[i] + ".png"));
        }
    }

    public SharinganEyesLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (entity.isInvisible() || (GoreClient.severed(entity.getId()) & 1) != 0) { // invisible, or the head is gone
            return;
        }
        boolean me = entity == net.minecraft.client.Minecraft.getInstance().player;
        if (me && (com.noirm.client.eyes.AwakeningScene.closeUp() || com.noirm.client.rinnegan.RinneOpening.filming())) {
            poseStack.pushPose();
            getParentModel().head.translateAndRotate(poseStack);
            if (com.noirm.client.rinnegan.RinneOpening.filming()) {
                com.noirm.client.rinnegan.RinneOpening.face(poseStack.last().pose());
            } else {
                com.noirm.client.eyes.AwakeningScene.face(poseStack.last().pose());
            }
            poseStack.popPose();
        }
        if (me && com.noirm.client.eyes.AwakeningScene.eyesShut()) {
            drawLids(poseStack, buffers, light, entity, IRIS[eyeStyle(entity)]);
            return;
        }
        if (me && com.noirm.client.eyes.AwakeningScene.turning()) {
            drawTurning(poseStack, buffers, entity, IRIS[eyeStyle(entity)], light);
            return;
        }
        boolean calm = entity instanceof SparringNinja one && !EyeMarks.awake(one);
        int stage = calm ? 0 : entity instanceof SparringNinja ninja ? ninja.activeSharinganStage() : ClientPowers.eyeStage(entity.getId());
        int held = com.noirm.client.eyes.ClientGaze.heldStage(entity.getId());
        stage = held > 0 ? held : stage; // a held mind shows its holder's eyes
        boolean byakugan = held == 0 && entity instanceof SparringNinja n ? n.byakuganActive() : ClientPowers.byakugan(entity.getId());
        float strain = entity instanceof SparringNinja ninja ? ninja.eyeStrain() : ClientPowers.eyeStrain(entity.getId());
        int look = held > 0 ? 0 : entity instanceof SparringNinja ninja ? ninja.mangekyoLook() : ClientPowers.mangekyoLook(entity.getId());
        boolean eyes = stage > 0 || byakugan || com.noirm.rinnegan.Rinnegan.rings(look) > 0;
        int mangekyo = eyes ? look : 0;
        int rings = me && com.noirm.client.rinnegan.RinneOpening.ringsOnFace() ? 2 : com.noirm.rinnegan.Rinnegan.rings(mangekyo);
        int style = eyeStyle(entity);
        boolean fused = held == 0 && stage > 0 && byakugan; // a child of both clans: white eyes, the tomoe in them
        float opening = EyeMarks.opening(entity, !eyes || calm ? 0 : mangekyo != 0 ? 16 + mangekyo : byakugan ? 8 : stage);
        poseStack.pushPose();
        if (rings == 2) {
            getParentModel().head.translateAndRotate(poseStack); // (EyeDecalLayer draws the rings)
        } else if (eyes && stage > 0 && mangekyo != 0) {
            getParentModel().head.translateAndRotate(poseStack);
            drawMangekyo(poseStack, buffers, com.noirm.dojutsu.Mangekyo.lookPattern(mangekyo), com.noirm.dojutsu.Mangekyo.lookDonor(mangekyo),
                    ageInTicks * 1.5f + EyeMarks.whirl(opening), IRIS[style], rings == 1);
        } else {
            boolean own = stage == 0 || fused; // a white eye: EyeDecalLayer draws it on every face that has its own eyes
            if (eyes && !(own && hasDecals(entity))) {
                RenderType type = own ? BYAKUGAN[style] : SHARINGAN[style];
                getParentModel().head.render(poseStack, buffers.getBuffer(type), FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            }
            getParentModel().head.translateAndRotate(poseStack);
            if (stage > 0 && (opening < 1f || fused)) { // the tomoe whirl as they open, then the eye itself shows again
                VertexConsumer discs = buffers.getBuffer(EyeMarks.TOMOE);
                for (int side = -1; side <= 1; side += 2) {
                    disc(poseStack, discs, side * IRIS[style][0], IRIS[style], -4.03f, Math.min(3, stage) - 1 + (fused ? 3 : 0), EyeMarks.TOMOE_CELLS,
                            -EyeMarks.whirl(opening));
                }
            }
        }
        if (rings > 0) {
            if (!hasDecals(entity)) {
                EyeDecalLayer.rings(poseStack, buffers, rings);
            }
            com.noirm.client.rinnegan.RinneFace.over(poseStack, buffers, entity, mangekyo, rings, IRIS[style], opening, ageInTicks, light);
        }
        if (me && com.noirm.client.rinnegan.RinneOpening.forming() >= 0f) {
            com.noirm.client.rinnegan.RinneFace.forming(poseStack, buffers, IRIS[style], com.noirm.client.rinnegan.RinneOpening.forming());
        }
        EyeMarks.strain(poseStack, buffers, strain, light);
        if (byakugan && !calm) {
            EyeMarks.bulge(poseStack, buffers, opening, ageInTicks, light);
        }
        if (eyes && !calm && rings < 2) {
            EyeMarks.shine(poseStack, buffers, IRIS[style][0], IRIS[style][1], fused ? 0xFFB4C8 : stage > 0 ? 0xFF1A14 : 0xB8C0FF, light, opening, true,
                    mangekyo != 0 ? 0.34f : 0.20f, mangekyo != 0 ? 0.25f : 0f);
        }
        if (!calm && (rings > 0 || eyes && stage > 0)) { // what stays in the air behind them when they are fast
            int trail = rings > 0 ? com.noirm.client.vfx.Chakra.lerp(com.noirm.rinnegan.Rinnegan.ringPath(mangekyo).color(), 0xD8CCFF, 0.3f) : fused ? 0xFFB4C8 : 0xFF2018;
            com.noirm.client.eyes.EyeTrails.mark(entity, poseStack.last().pose(), IRIS[style][0], IRIS[style][1], trail, rings != 1 || stage > 0, partialTick);
        }
        com.noirm.client.clan.CagedBirdView.forehead(poseStack, buffers, entity);
        poseStack.popPose();
    }

    private static boolean hasDecals(LivingEntity entity) {
        return entity instanceof SparringNinja || entity instanceof Player player && PlayerSkins.lookFor(player) != null;
    }

    /** The eye style this entity is drawn with (0 = round, also for account skins). */
    static int eyeStyle(LivingEntity entity) {
        if (entity instanceof SparringNinja ninja) {
            String key = ninja.outfit();
            if (key.isEmpty()) {
                return 0;
            }
            Integer cached = NINJA_STYLES.get(key);
            if (cached != null) {
                return cached;
            }
            int style;
            try {
                style = index(NinjaLook.decode(key).get("eyes"));
            } catch (RuntimeException e) {
                style = 0;
            }
            if (NINJA_STYLES.size() > 512) {
                NINJA_STYLES.clear();
            }
            NINJA_STYLES.put(key, style);
            return style;
        }
        if (entity instanceof Player player) {
            PlayerLook look = PlayerSkins.lookFor(player);
            return look == null ? 0 : index(look.id(PlayerLook.Slot.EYES));
        }
        return 0;
    }

    private static int index(String id) {
        for (int i = 0; i < STYLES.length; i++) {
            if (STYLES[i].equals(id)) {
                return i;
            }
        }
        return 0;
    }

    private static final RenderType PATTERNS = RenderType.entityCutoutNoCull(MangekyoEffects.PATTERNS);
    /** Points around each Mangekyō eye's circle. */
    private static final int SEGMENTS = 20;

    /**
     * The Mangekyō: each eye is a small disc on the front of the head showing the pattern (the
     * Eternal one draws the donor's pattern over it, turned, so the two merge). The disc fills that
     * eye style's iris, cut flat where the lids cross it; the pattern turns slowly inside the cut
     * disc, so the lids stay put.
     */
    private static void drawMangekyo(PoseStack poseStack, MultiBufferSource buffers, int pattern, int donor, float spin, float[] iris, boolean rightOnly) {
        VertexConsumer consumer = buffers.getBuffer(PATTERNS);
        int cells = com.noirm.dojutsu.Mangekyo.PATTERNS;
        for (int side = -1; side <= (rightOnly ? 0 : 1); side += 2) {
            disc(poseStack, consumer, side * iris[0], iris, -4.02f, pattern, cells, spin);
            if (donor >= 0) {
                disc(poseStack, consumer, side * iris[0], iris, -4.03f, donor, cells, 45f - spin);
            }
        }
    }

    /** The close-up of a new tomoe or a new pattern: the tomoe turn, the new one grows; a pattern blooms out of the whirl. */
    private void drawTurning(PoseStack poseStack, MultiBufferSource buffers, T entity, float[] iris, int light) {
        boolean fused = ClientPowers.localFused();
        float forming = com.noirm.client.eyes.AwakeningScene.forming(), turned = com.noirm.client.eyes.AwakeningScene.turned();
        poseStack.pushPose();
        if (!fused || !hasDecals(entity)) {
            getParentModel().head.render(poseStack, buffers.getBuffer((fused ? BYAKUGAN : SHARINGAN)[eyeStyle(entity)]), FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        }
        getParentModel().head.translateAndRotate(poseStack);
        if (fused) {
            EyeMarks.bulge(poseStack, buffers, 1f, entity.tickCount, light);
        }
        int tomoe = Math.max(1, Math.min(3, com.noirm.client.eyes.AwakeningScene.shows()));
        for (int side = -1; side <= 1; side += 2) {
            if (forming > 0.5f) {
                float[] grown = iris.clone();
                grown[2] *= 0.25f + 0.75f * Math.min(1f, (forming - 0.5f) * 2f);
                disc(poseStack, buffers.getBuffer(PATTERNS), side * iris[0], grown, -4.05f, com.noirm.client.eyes.AwakeningScene.formsInto(),
                        com.noirm.dojutsu.Mangekyo.PATTERNS, turned);
            }
            disc(poseStack, buffers.getBuffer(EyeMarks.TOMOE), side * iris[0], iris, -4.03f, tomoe - 1 + (fused ? 3 : 0), EyeMarks.TOMOE_CELLS, -turned);
        }
        EyeMarks.glow(poseStack, buffers, iris[0], iris[1], fused ? 0xFFB4C8 : 0xFF1A14, light, 1f);
        poseStack.popPose();
    }

    /** Eyes held shut (the moment before a Sharingan first opens): lids in the face's own skin, a dark lash line under them. */
    private void drawLids(PoseStack poseStack, MultiBufferSource buffers, int light, T entity, float[] iris) {
        PlayerLook look = entity instanceof Player player ? PlayerSkins.lookFor(player) : null;
        int skin = look == null ? 0xD8A482 : look.color(PlayerLook.Tone.SKIN);
        poseStack.pushPose();
        getParentModel().head.translateAndRotate(poseStack);
        VertexConsumer out = buffers.getBuffer(LIDS);
        for (int side = -1; side <= 1; side += 2) {
            patch(poseStack, out, side * iris[0], -4.25f, -2.75f, 1.15f, -4.04f, skin, 0.92f, light);
            patch(poseStack, out, side * iris[0], -3.12f, -2.84f, 1.05f, -4.05f, skin, 0.18f, light);
        }
        poseStack.popPose();
    }

    private static final RenderType LIDS = RenderType.entityCutoutNoCull(new net.minecraft.resources.ResourceLocation("textures/misc/white.png"));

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

    private static void disc(PoseStack poseStack, VertexConsumer consumer, float x, float[] iris, float z, int pattern, int cells, float degrees) {
        Matrix4f pose = poseStack.last().pose();
        Matrix3f normal = poseStack.last().normal();
        float cy = iris[1];
        float r = iris[2];
        float u0 = Math.floorMod(pattern, cells) / (float) cells;
        float cw = 1f / cells;
        double turn = Math.toRadians(degrees);
        float cos = (float) Math.cos(turn);
        float sin = (float) Math.sin(turn);
        float[] px = new float[SEGMENTS + 1];
        float[] py = new float[SEGMENTS + 1];
        for (int i = 0; i <= SEGMENTS; i++) {
            double t = i * 2 * Math.PI / SEGMENTS;
            px[i] = (float) Math.cos(t) * r;
            // cut flat at the lids: a point above the upper lid (or below the lower) slides onto it
            py[i] = Math.max(iris[3] - cy, Math.min(iris[4] - cy, (float) Math.sin(t) * r));
        }
        for (int i = 0; i < SEGMENTS; i++) {
            // a triangle, sent as a quad with a repeated corner: the centre and two neighbouring points
            vertex(consumer, pose, normal, x, cy, z, 0f, 0f, r, cos, sin, u0, cw);
            vertex(consumer, pose, normal, x, cy, z, px[i], py[i], r, cos, sin, u0, cw);
            vertex(consumer, pose, normal, x, cy, z, px[i + 1], py[i + 1], r, cos, sin, u0, cw);
            vertex(consumer, pose, normal, x, cy, z, px[i + 1], py[i + 1], r, cos, sin, u0, cw);
        }
    }

    /** One corner at (dx, dy) from the eye's centre; the pattern is turned by (cos, sin) in the texture. */
    private static void vertex(VertexConsumer consumer, Matrix4f pose, Matrix3f normal, float cx, float cy, float z,
                               float dx, float dy, float r, float cos, float sin, float u0, float cw) {
        float tx = (dx * cos + dy * sin) / (2 * r);
        float ty = (-dx * sin + dy * cos) / (2 * r);
        consumer.vertex(pose, (cx + dx) / 16f, (cy + dy) / 16f, z / 16f).color(255, 255, 255, 255)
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
