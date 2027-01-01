package com.noirm.client.wear;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.client.BendyModel;
import com.noirm.client.wear.GarmentMesh.Bone;
import com.noirm.client.wear.GarmentMesh.Piece;
import com.noirm.wear.Worn;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** Draws what stands off the body of somebody's clothes ({@link GarmentMesh}). Cloth curves around the elbows, knees and waist like the skin under it. */
public class WearLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    /** How much of a joint's bend a height takes, from the top of a 12-pixel box: the skin's own curve ({@code BendBox}). */
    /** Where the picture of the garment being drawn is. */
    private com.noirm.client.speed.Sheet.Spot on;

    private static final float[] ROWS = {4f, 5f, 6f, 7f, 8f};
    private static final float[] FOLLOWS = {0f, 0.156f, 0.5f, 0.844f, 1f};

    public WearLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack stack, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbSwingAmount, float partialTick, float age,
                       float yaw, float pitch) {
        if (entity.isInvisible()) {
            return;
        }
        int overlay = LivingEntityRenderer.getOverlayCoords(entity, 0f);
        int cut = getParentModel() instanceof BendyModel<?> bendy ? bendy.severedMask : 0;
        for (Worn worn : WornBy.of(entity)) {
            if (worn.garment().mesh().isEmpty()) {
                continue;
            }
            VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull((on = WearTextures.of(worn)).texture));
            float sleeve = squash(worn, worn.garment().sleeve());
            float leg = squash(worn, worn.garment().leg());
            for (Piece piece : GarmentMesh.of(worn.garment().id()).pieces) {
                draw(piece, stack, out, light, overlay, cut, sleeve, leg);
            }
            if (worn.garment().glows()) {
                VertexConsumer lit = buffers.getBuffer(RenderType.eyes((on = WearTextures.glow(worn)).texture));
                for (Piece piece : GarmentMesh.of(worn.garment().id()).pieces) {
                    draw(piece, stack, lit, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT, overlay, cut, sleeve, leg);
                }
            }
        }
    }

    /** The sleeves and gloves alone, over arms that are drawn by themselves (first person). {@code which}: 1 the right, 2 the left, 3 both. */
    public void sleeves(PoseStack stack, MultiBufferSource buffers, int light, T entity, int which) {
        int cut = 1 | 8 | 16 | ((which & 1) == 0 ? 2 : 0) | ((which & 2) == 0 ? 4 : 0) | (getParentModel() instanceof BendyModel<?> bendy ? bendy.severedMask : 0);
        for (Worn worn : WornBy.of(entity)) {
            if (worn.garment().mesh().isEmpty()) {
                continue;
            }
            float sleeve = squash(worn, worn.garment().sleeve());
            for (Piece piece : GarmentMesh.of(worn.garment().id()).pieces) {
                if (piece.bone() == Bone.ARMS || piece.bone() == Bone.RARM || piece.bone() == Bone.LARM) {
                    draw(piece, stack, buffers.getBuffer(RenderType.entityCutoutNoCull((on = WearTextures.of(worn)).texture)), light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, cut, sleeve, 1f);
                    if (worn.garment().glows()) {
                        draw(piece, stack, buffers.getBuffer(RenderType.eyes((on = WearTextures.glow(worn)).texture)), net.minecraft.client.renderer.LightTexture.FULL_BRIGHT,
                                net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, cut, sleeve, 1f);
                    }
                }
            }
        }
    }

    private static float squash(Worn worn, float made) {
        return made <= 0f ? 1f : Math.min(1f, worn.limb(made) / made);
    }

    private void draw(Piece piece, PoseStack stack, VertexConsumer out, int light, int overlay, int cut, float sleeve, float leg) {
        M m = getParentModel();
        BendyModel<?> b = m instanceof BendyModel<?> bendy ? bendy : null;
        switch (piece.bone()) {
            case BODY -> part(piece, m.body, b == null ? null : b.upperTorso, 0, 1f, stack, out, light, overlay);
            case HEAD -> {
                if ((cut & 1) == 0) {
                    part(piece, m.head, null, 0, 1f, stack, out, light, overlay);
                }
            }
            case ARMS, RARM, LARM -> {
                if (piece.bone() != Bone.LARM && (cut & 2) == 0) {
                    part(piece, m.rightArm, b == null ? null : b.rightForearm, -1, sleeve, stack, out, light, overlay);
                }
                if (piece.bone() != Bone.RARM && (cut & 4) == 0) {
                    part(piece, m.leftArm, b == null ? null : b.leftForearm, 1, sleeve, stack, out, light, overlay);
                }
            }
            case LEGS, RLEG, LLEG -> {
                if (piece.bone() != Bone.LLEG && (cut & 8) == 0) {
                    part(piece, m.rightLeg, b == null ? null : b.rightShin, -2, leg, stack, out, light, overlay);
                }
                if (piece.bone() != Bone.RLEG && (cut & 16) == 0) {
                    part(piece, m.leftLeg, b == null ? null : b.leftShin, 2, leg, stack, out, light, overlay);
                }
            }
        }
    }

    /** @param side 0: the body or head; 1 and -1: the left and right arm; 2 and -2: the legs */
    private void part(Piece piece, ModelPart bone, ModelPart joint, int side, float tall, PoseStack stack, VertexConsumer out, int light, int overlay) {
        stack.pushPose();
        if (getParentModel().young) {
            BendyModel.childBody(stack);
            if (piece.bone() == Bone.HEAD) {
                BendyModel.childHead(stack, bone);
            }
        }
        bone.translateAndRotate(stack);
        Matrix4f pose = stack.last().pose();
        Matrix3f normal = stack.last().normal();
        float flip = side < 0 ? -1f : 1f;
        float x0 = side == 0 ? 0f : Math.abs(side) == 1 ? -1f : -2f; // where a limb's inner side is, from its pivot
        float y0 = Math.abs(side) == 1 ? -2f : 0f;
        float bend = joint == null ? 0f : joint.xRot;
        float midSin = Mth.sin(bend / 2f), midCos = Mth.cos(bend / 2f);
        boolean torso = side == 0;
        boolean stiff = !Float.isNaN(piece.rigid());
        float k0 = stiff ? follow(piece.rigid(), torso) : 0f;
        float[] p = piece.points(), n = piece.normals(), t = piece.uv();
        int count = p.length / 3;
        // written out by hand: asking a matrix once for each corner was a third of what a dressed ninja costs to draw
        float m00 = pose.m00() / 16f, m01 = pose.m01() / 16f, m02 = pose.m02() / 16f, m10 = pose.m10() / 16f, m11 = pose.m11() / 16f, m12 = pose.m12() / 16f;
        float m20 = pose.m20() / 16f, m21 = pose.m21() / 16f, m22 = pose.m22() / 16f, m30 = pose.m30(), m31 = pose.m31(), m32 = pose.m32();
        float n00 = normal.m00(), n01 = normal.m01(), n02 = normal.m02(), n10 = normal.m10(), n11 = normal.m11(), n12 = normal.m12();
        float n20 = normal.m20(), n21 = normal.m21(), n22 = normal.m22();
        float turn = torso && piece.bone() == Bone.BODY ? getParentModel().head.yRot : 0f;
        com.noirm.client.speed.Corners.open(out, 1f, 1f, 1f, 1f, overlay, light);
        com.noirm.client.speed.Corners.on(on);
        for (int i = 0; i < count; i++) {
            int a = i * 3;
            float x = (p[a] + x0) * flip;
            float py = p[a + 1] * tall;
            float z = p[a + 2];
            float y = py;
            float nx = n[a] * flip, ny = n[a + 1], nz = n[a + 2];
            if (turn != 0f && py < -0.1f) { // a collar turns with the head in it, or the jaw would come through
                float k = turn * Math.min(1f, (-0.1f - py) * 2f);
                float s = Mth.sin(k), c = Mth.cos(k), xx = x * c + z * s, nn = nx * c + nz * s;
                z = z * c - x * s;
                nz = nz * c - nx * s;
                x = xx;
                nx = nn;
            }
            if (bend != 0f) {
                float k = (stiff ? k0 : follow(py, torso)) * bend;
                float s = Mth.sin(k), c = Mth.cos(k);
                float dy = py - 6f;
                y = dy * c - z * s;
                float zz = dy * s + z * c;
                if (!stiff) {
                    float past = y * midCos + zz * midSin; // in the crook neither half goes past the line between them
                    if (py < 6f ? past > 0f : past < 0f) {
                        y -= past * midCos;
                        zz -= past * midSin;
                    }
                }
                y += 6f;
                z = zz;
                float ty = ny * c - nz * s;
                nz = ny * s + nz * c;
                ny = ty;
            }
            y += y0;
            com.noirm.client.speed.Corners.put(m00 * x + m10 * y + m20 * z + m30, m01 * x + m11 * y + m21 * z + m31, m02 * x + m12 * y + m22 * z + m32,
                    t[i * 2], t[i * 2 + 1], com.noirm.client.speed.Corners.way(n00 * nx + n10 * ny + n20 * nz, n01 * nx + n11 * ny + n21 * nz,
                            n02 * nx + n12 * ny + n22 * nz));
        }
        com.noirm.client.speed.Corners.close();
        stack.popPose();
    }

    private static float follow(float y, boolean torso) {
        float k;
        if (y <= ROWS[0]) {
            k = 0f;
        } else if (y >= ROWS[4]) {
            k = 1f;
        } else {
            int i = (int) (y - ROWS[0]);
            k = Mth.lerp(y - ROWS[i], FOLLOWS[i], FOLLOWS[i + 1]);
        }
        return torso ? 1f - k : k;
    }

    /** Reads everything again (resource reload). */
    public static void clear() {
        GarmentMesh.clear();
        WearTextures.clear();
    }
}
