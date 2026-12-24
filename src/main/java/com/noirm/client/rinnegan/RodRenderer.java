package com.noirm.client.rinnegan;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.noirm.rinnegan.RinneRod;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** A black rod: six dull sides, a point at both ends, and one violet line that runs through it ({@link RinneRod}). */
public final class RodRenderer extends EntityRenderer<RinneRod> {
    private static final ResourceLocation WHITE = new ResourceLocation("textures/misc/white.png");
    static final float LONG = 1.5f, WIDE = 0.042f;

    public RodRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(RinneRod rod, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        Vec3 way = rod.getDeltaMovement();
        if (way.lengthSqr() < 1e-9) {
            way = Vec3.directionFromRotation(-rod.getXRot(), -rod.getYRot());
        }
        stack.pushPose();
        point(stack, way);
        rod(stack, buffers, rod.left(partial), rod.tickCount + partial, light, rod.stuck() ? 0.55f : 1f);
        stack.popPose();
        super.render(rod, yaw, partial, stack, buffers, light);
    }

    /** From here on up (y) is along {@code way}. */
    static void point(PoseStack stack, Vec3 way) {
        way = way.normalize();
        stack.mulPose(Axis.YP.rotation((float) Math.atan2(way.x, way.z)));
        stack.mulPose(Axis.XP.rotation((float) Math.acos(Mth.clamp(way.y, -1, 1))));
    }

    /** One rod along y with its middle here. {@code left} 0-1: how much of it there still is. */
    static void rod(PoseStack stack, MultiBufferSource buffers, float left, float time, int light, float glow) {
        if (left <= 0) {
            return;
        }
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(WHITE));
        Matrix4f m = stack.last().pose();
        Matrix3f n = stack.last().normal();
        float half = LONG / 2 * left, r = WIDE;
        float[][] ring = {{-half, 0.1f}, {-half + 0.10f, r * 0.8f / WIDE}, {half - 0.24f, 1f}, {half, 0.06f}};
        for (int k = 0; k < 3; k++) {
            for (int i = 0; i < 6; i++) {
                float a = i * Mth.PI / 3, b = a + Mth.PI / 3, mid = a + Mth.PI / 6;
                int shade = 14 + 10 * (i % 3) + (k == 1 ? 0 : 12);
                for (float[] v : new float[][] {{a, 0}, {b, 0}, {b, 1}, {a, 1}}) {
                    float[] at = ring[k + (int) v[1]];
                    out.vertex(m, Mth.cos(v[0]) * WIDE * at[1], at[0], Mth.sin(v[0]) * WIDE * at[1]).color(shade + 4, shade, shade + 10, 255).uv(0.5f, 0.5f)
                            .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, Mth.cos(mid), 0, Mth.sin(mid)).endVertex();
                }
            }
        }
        VertexConsumer line = buffers.getBuffer(RenderType.lightning());
        for (int i = 0; i < 3; i++) { // it shows through, brighter where the pulse is
            float q = i * Mth.TWO_PI / 3 + 0.5f, x = Mth.cos(q) * r * 1.05f, z = Mth.sin(q) * r * 1.05f, tx = -Mth.sin(q) * 0.011f, tz = Mth.cos(q) * 0.011f;
            for (int k = 0; k < 6; k++) {
                float y0 = Mth.lerp(k / 6f, -half + 0.12f, half - 0.26f), y1 = Mth.lerp((k + 1) / 6f, -half + 0.12f, half - 0.26f);
                float on = glow * (0.45f + 0.55f * Math.max(0, Mth.sin(time * 0.35f - k * 0.9f)));
                for (int side = -1; side <= 1; side += 2) { // both ways round
                    quad(line, m, x - tx * side, y0, z - tz * side, x + tx * side, y0, z + tz * side, x + tx * side, y1, z + tz * side, x - tx * side, y1, z - tz * side, 0xB48CFF, on);
                }
            }
        }
    }

    static void quad(VertexConsumer out, Matrix4f m, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz, int color, float alpha) {
        int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255, a = Mth.clamp((int) (alpha * 255), 0, 255);
        out.vertex(m, ax, ay, az).color(r, g, b, a).endVertex();
        out.vertex(m, bx, by, bz).color(r, g, b, a).endVertex();
        out.vertex(m, cx, cy, cz).color(r, g, b, a).endVertex();
        out.vertex(m, dx, dy, dz).color(r, g, b, a).endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(RinneRod rod) {
        return WHITE;
    }
}
