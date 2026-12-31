package com.noirm.client.wear;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** A thread of steel between two points, sagging a little, a pixel wide or less. */
public final class WireLines {
    private static final int PIECES = 14;
    private static final float WIDE = 0.011f;

    private WireLines() {}

    /** Where somebody's throwing hand is, near enough. */
    public static Vec3 hand(LivingEntity one, float partial) {
        float yaw = Mth.lerp(partial, one.yBodyRotO, one.yBodyRot) * Mth.DEG_TO_RAD;
        double side = one.getMainArm() == HumanoidArm.RIGHT ? 0.36 : -0.36;
        Vec3 at = one.getPosition(partial);
        if (one == Minecraft.getInstance().player && Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
            return one.getEyePosition(partial).add(Vec3.directionFromRotation(one.getViewXRot(partial), one.getViewYRot(partial)).scale(0.5)).add(-Mth.cos(yaw) * side, -0.3, -Mth.sin(yaw) * side);
        }
        return at.add(-Mth.cos(yaw) * side - Mth.sin(yaw) * 0.35, one.getBbHeight() * 0.62, -Mth.sin(yaw) * side + Mth.cos(yaw) * 0.35);
    }

    public static void wire(PoseStack pose, MultiBufferSource buffers, Vec3 a, Vec3 b, float sag, int light) {
        VertexConsumer out = buffers.getBuffer(RenderType.leash());
        Matrix4f m = pose.last().pose();
        Vec3 way = b.subtract(a);
        double flat = way.horizontalDistance(), k = flat < 1e-4 ? 0 : WIDE / flat;
        float sx = (float) (-way.z * k), sz = (float) (way.x * k);
        if (flat < 1e-4) {
            sx = WIDE;
        }
        int bright = Math.max(LightTexture.block(light), 4), packed = LightTexture.pack(bright, Math.max(LightTexture.sky(light), 6));
        for (int i = 0; i <= PIECES; i++) {
            float t = i / (float) PIECES, drop = (float) (sag * way.length() * 4 * t * (1 - t) * 0.5);
            float x = (float) (a.x + way.x * t), y = (float) (a.y + way.y * t) - drop, z = (float) (a.z + way.z * t);
            float tone = i % 3 == 0 ? 1f : 0.72f;
            out.vertex(m, x - sx, y + WIDE, z - sz).color(0.80f * tone, 0.83f * tone, 0.88f * tone, 1f).uv2(packed).endVertex();
            out.vertex(m, x + sx, y - WIDE, z + sz).color(0.80f * tone, 0.83f * tone, 0.88f * tone, 1f).uv2(packed).endVertex();
        }
        // a leash is a strip: end it so that the next wire doesn't join this one
        buffers.getBuffer(RenderType.lines());
    }
}
