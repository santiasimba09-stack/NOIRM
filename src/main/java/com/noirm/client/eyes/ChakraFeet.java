package com.noirm.client.eyes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.chakra.ChakraIdentity;
import com.noirm.client.vfx.Chakra;
import com.noirm.training.ChakraDrills;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Chakra that holds you on water or a wall shows only in the part that holds: a small glow of your colour under the sole, and a soft
 * line behind it, thinner than the eyes' (the owner, chakra wave, question 46). Hands glow too on a wall.
 */
public final class ChakraFeet {
    /** What one has who never got a colour of their own. */
    private static final int PLAIN = 0x58B4FF;
    private static final float WIDE = 0.62f, BRIGHT = 0.75f;
    private static final double SEEN = 40;

    private record Glow(Vec3 at, int color, float bright, float size, boolean wall) {}

    private static final List<Glow> GLOWS = new ArrayList<>();

    private ChakraFeet() {}

    /** Light round an open eye, which shader packs would turn into a white lamp: its middle, its half axes. */
    private record Shine(Vec3 at, Vec3 x, Vec3 y, int color, float bright) {}

    private static final List<Shine> SHINES = new ArrayList<>();

    static boolean any() {
        return !GLOWS.isEmpty() || !SHINES.isEmpty();
    }

    /** An eye's own light, {@code pose} being the head's: drawn over the shader pack's finished picture. */
    static void shine(Matrix4f pose, float x, float y, float z, float wide, float high, int color, float bright) {
        if (SHINES.size() < 120 && !com.noirm.client.speed.Speed.inShadowPass()) {
            Vec3 at = EyeTrails.inWorld(pose, x, y, z);
            SHINES.add(new Shine(at, EyeTrails.inWorld(pose, x + wide, y, z).subtract(at), EyeTrails.inWorld(pose, x, y + high, z).subtract(at), color, bright));
        }
    }

    /** Called while the body is drawn, with the pose the model itself is drawn in. */
    public static void mark(LivingEntity body, HumanoidModel<?> model, PoseStack stack, float partial) {
        boolean wall = body instanceof Player && ChakraDrills.climbing(body) && !body.onGround();
        if (com.noirm.client.speed.Speed.inShadowPass() || !wall && !onWater(body) || !Chakra.inWorld() || body.isInvisible() || GLOWS.size() > 80) {
            return;
        }
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        if (eye.distanceToSqr(body.position()) > SEEN * SEEN) {
            return;
        }
        int own = ChakraIdentity.displayColor(body), color = own == 0 ? PLAIN : own & 0xFFFFFF;
        float time = Minecraft.getInstance().level.getGameTime() % 1_000_000 + partial;
        part(body, model.rightLeg, "shin", stack, 2, color, time, wall);
        part(body, model.leftLeg, "shin", stack, 3, color, time, wall);
        if (wall) {
            part(body, model.rightArm, "forearm", stack, 4, color, time, true);
            part(body, model.leftArm, "forearm", stack, 5, color, time, true);
        }
    }

    private static boolean onWater(LivingEntity body) {
        if (body.isInWater() || body.isPassenger() || !body.onGround()) {
            return false;
        }
        return body.level().getFluidState(BlockPos.containing(body.getX(), body.getY() - 0.2, body.getZ())).is(FluidTags.WATER);
    }

    private static void part(LivingEntity body, ModelPart limb, String lower, PoseStack stack, int n, int color, float time, boolean wall) {
        stack.pushPose();
        limb.translateAndRotate(stack);
        float left = (n == 4 || n == 5 ? 10 : 12) / 16f;
        if (limb.hasChild(lower)) {
            ModelPart joint = limb.getChild(lower);
            left -= joint.y / 16f;
            joint.translateAndRotate(stack);
        }
        Matrix4f pose = stack.last().pose();
        Vec3 at = EyeTrails.inWorld(pose, 0, left, 0);
        stack.popPose();
        float down = wall ? 1 : Mth.clamp(1 - (float) (at.y - body.getY()) / 0.4f, 0.25f, 1); // brightest where it presses
        GLOWS.add(new Glow(at, color, 0.5f * down, 0.13f + 0.09f * down, wall));
        EyeTrails.go((long) body.getId() << 3 | n, at, color, 0.05f, 0.2f, WIDE, BRIGHT, time);
    }

    static void draw(VertexConsumer out, Matrix4f pose, Vec3 eye) {
        for (Glow g : GLOWS) {
            Vec3 at = g.at.subtract(eye), look = at.normalize(), side = look.cross(new Vec3(0, 1, 0)).normalize(), up = side.cross(look);
            disc(out, pose, at.add(look.scale(-0.12)), side, up, g.wall ? g.size * 1.35f : g.size, g.color, g.bright * (g.wall ? 0.8f : 0.55f));
            if (!g.wall) {
                disc(out, pose, at.add(0, 0.03, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1), g.size * 1.9f, g.color, g.bright * 0.6f);
            }
        }
        GLOWS.clear();
        for (Shine s : SHINES) {
            disc(out, pose, s.at.subtract(eye), s.x, s.y, 1, s.color, s.bright);
        }
        SHINES.clear();
    }

    private static void disc(VertexConsumer out, Matrix4f pose, Vec3 at, Vec3 x, Vec3 y, float r, int color, float bright) {
        for (int i = 0; i < 10; i++) {
            double a = i * Math.PI / 5, b = (i + 1) * Math.PI / 5;
            Vec3 u = x.scale(Math.cos(a)).add(y.scale(Math.sin(a))), v = x.scale(Math.cos(b)).add(y.scale(Math.sin(b)));
            EyeTrails.point(out, pose, at, u, 0, color, bright);
            EyeTrails.point(out, pose, at, u, r, color, 0);
            EyeTrails.point(out, pose, at, v, r, color, 0);
            EyeTrails.point(out, pose, at, v, 0, color, bright);
            EyeTrails.point(out, pose, at, v, 0, color, bright);
            EyeTrails.point(out, pose, at, v, r, color, 0);
            EyeTrails.point(out, pose, at, u, r, color, 0);
            EyeTrails.point(out, pose, at, u, 0, color, bright);
        }
    }
}
