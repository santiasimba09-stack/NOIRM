package com.noirm.client.workout;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.workout.Sapling;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** Leaping hemp at the height it has today: a stalk of crossed leaves that sways more the higher it is ({@code tools/uigen/gen_gym_icons.py} paints it). */
public final class SaplingRenderer implements BlockEntityRenderer<Sapling.Plant> {
    private static final ResourceLocation TEXTURE = Noirm.id("textures/block/leaping_hemp.png");

    public SaplingRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public boolean shouldRenderOffScreen(Sapling.Plant plant) {
        return true;
    }

    @Override
    public void render(Sapling.Plant plant, float partial, PoseStack stack, MultiBufferSource buffers, int light, int overlay) {
        float tall = plant.tall(), time = (plant.getLevel() == null ? 0 : plant.getLevel().getGameTime() % 24000) + partial;
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        int parts = Math.max(1, Mth.ceil(tall));
        int turned = Mth.murmurHash3Mixer(plant.getBlockPos().hashCode()) & 63;
        for (int side = 0; side < 3; side++) {
            stack.pushPose();
            stack.translate(0.5, 0, 0.5);
            stack.mulPose(Axis.YP.rotationDegrees(side * 60f + turned));
            Matrix4f m = stack.last().pose();
            Matrix3f n = stack.last().normal();
            for (int i = 0; i < parts; i++) {
                float a = i, b = Math.min(tall, i + 1f), wide = 0.46f * (0.75f + 0.25f * Math.min(1f, tall / 3f));
                boolean top = i == parts - 1;
                // the top of the picture is the tip; below it the stalk repeats
                float v0 = top ? 0.5f * (b - a) : 1f, v1 = top ? 0f : 0.5f;
                float sa = sway(a, time), sb = sway(b, time);
                int la = plant.getLevel() == null ? light : LevelRenderer.getLightColor(plant.getLevel(), plant.getBlockPos().above(i));
                la = la == 0 ? LightTexture.FULL_BLOCK : la;
                put(out, m, n, sa - wide, a, 0, v0, la);
                put(out, m, n, sa + wide, a, 1, v0, la);
                put(out, m, n, sb + wide, b, 1, v1, la);
                put(out, m, n, sb - wide, b, 0, v1, la);
            }
            stack.popPose();
        }
    }

    private static float sway(float y, float time) {
        return Mth.sin(time * 0.045f + y * 0.35f) * 0.012f * y * Math.min(y, 5f);
    }

    private static void put(VertexConsumer out, Matrix4f m, Matrix3f n, float x, float y, float u, float v, int light) {
        out.vertex(m, x, y, 0).color(255, 255, 255, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0, 1, 0).endVertex();
    }
}
