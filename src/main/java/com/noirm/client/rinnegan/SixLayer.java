package com.noirm.client.rinnegan;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.Noirm;
import com.noirm.client.BendyModel;
import com.noirm.entity.SparringNinja;
import com.noirm.rinnegan.RinnePath;
import com.noirm.rinnegan.RinneSix;
import com.noirm.rinnegan.Rinnegan;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The six as they are held up (docs/WAVE_RINNEGAN_2.md, answer 53): skin the grey of ash with dark veins in it, and big black rods through the
 * face, the shoulders, the arms and down the spine; no two paths wear the ones in their faces alike. Whoever has rings of their own and is not
 * a village's ninja wears a few of them too. First of two layers: the skin goes under the clothes, the rods over them.
 */
public final class SixLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    private static final ResourceLocation WHITE = Noirm.id("textures/misc/spacetime_white.png");
    private static final ResourceLocation[] SKINS = new ResourceLocation[RinneSix.COUNT];

    static {
        for (int i = 0; i < SKINS.length; i++) {
            SKINS[i] = Noirm.id("textures/entity/rinne/six_" + RinnePath.byId(i).key() + ".png");
        }
    }

    /** From where to where (pixels of the head: x to their left, y down from the crown at -8, z forward is less), and how thick. */
    private static final float[][] EVERYBODY = {{-1.5f, -3.0f, -4.35f, 1.5f, -3.0f, -4.35f, 0.34f}, {-6.2f, -3.4f, 0.2f, -3.6f, -3.8f, 0.2f, 0.42f}, {6.2f, -3.4f, 0.2f, 3.6f, -3.8f, 0.2f, 0.42f}};
    private static final float[][][] FACE = new float[RinneSix.COUNT][][];

    static {
        FACE[RinnePath.DEVA.ordinal()] = new float[][] {{-3.0f, -2.8f, -5.5f, -3.0f, -2.8f, -3.6f, 0.36f}, {-3.0f, -1.8f, -5.5f, -3.0f, -1.8f, -3.6f, 0.36f}, {3.0f, -2.8f, -5.5f, 3.0f, -2.8f, -3.6f, 0.36f},
                {3.0f, -1.8f, -5.5f, 3.0f, -1.8f, -3.6f, 0.36f}, {0, 0.9f, -5.2f, 0, -0.7f, -3.8f, 0.38f}, {0, -8.2f, -5.8f, 0, -6.6f, -3.7f, 0.44f}};
        FACE[RinnePath.ASURA.ordinal()] = new float[][] {{-4.6f, -7.1f, -4.6f, 4.6f, -5.7f, -4.6f, 0.46f}, {-6.6f, 0.4f, -4.4f, -3.2f, -1.7f, -2.4f, 0.62f}, {6.6f, 0.4f, -4.4f, 3.2f, -1.7f, -2.4f, 0.62f},
                {0, 0.9f, -5.4f, 0, -0.9f, -3.8f, 0.5f}};
        FACE[RinnePath.ANIMAL.ordinal()] = new float[][] {{-6.4f, -3.9f, -4.9f, -2.6f, -2.9f, -4.0f, 0.3f}, {-6.6f, -1.7f, -4.9f, -3.0f, -2.2f, -4.0f, 0.3f}, {6.4f, -3.9f, -4.9f, 2.6f, -2.9f, -4.0f, 0.3f},
                {6.6f, -1.7f, -4.9f, 3.0f, -2.2f, -4.0f, 0.3f}, {-2.2f, -8.4f, -5.8f, -0.9f, -5.7f, -3.8f, 0.42f}, {2.2f, -8.4f, -5.8f, 0.9f, -5.7f, -3.8f, 0.42f}};
        FACE[RinnePath.PRETA.ordinal()] = new float[][] {{-1.5f, -0.6f, -4.45f, -1.3f, -2.7f, -4.45f, 0.28f}, {-0.75f, -0.5f, -4.45f, -0.65f, -2.8f, -4.45f, 0.28f}, {0, -0.45f, -4.45f, 0, -2.85f, -4.45f, 0.28f},
                {0.75f, -0.5f, -4.45f, 0.65f, -2.8f, -4.45f, 0.28f}, {1.5f, -0.6f, -4.45f, 1.3f, -2.7f, -4.45f, 0.28f}};
        FACE[RinnePath.HUMAN.ordinal()] = new float[][] {{-7.4f, -5.6f, -2.8f, 7.4f, -5.0f, -2.8f, 0.46f}, {0, -7.8f, -4.5f, 0, -5.8f, -4.5f, 0.4f}, {-1.6f, 0.2f, -5.2f, -1.6f, -1.3f, -3.8f, 0.34f}, {1.6f, 0.2f, -5.2f, 1.6f, -1.3f, -3.8f, 0.34f}};
        FACE[RinnePath.NARAKA.ordinal()] = new float[][] {{-2.4f, -8.0f, -4.55f, 1.4f, -5.2f, -4.55f, 0.4f}, {2.4f, -8.0f, -4.6f, -1.4f, -5.2f, -4.6f, 0.4f}, {-1.8f, 1.4f, -5.0f, -1.8f, -1.2f, -3.8f, 0.38f}, {1.8f, 1.4f, -5.0f, 1.8f, -1.2f, -3.8f, 0.38f},
                {0, 2.6f, -5.0f, 0, -0.8f, -3.8f, 0.5f}};
    }

    /** Down the spine and out of the shoulders (pixels of the chest, y from the neck), the same for all six. */
    private static final float[][] BACK = {{0, 0.6f, 7.8f, 0, 1.8f, 1.8f, 0.55f}, {0, 3.6f, 8.6f, 0, 4.4f, 1.8f, 0.6f}, {0, 6.8f, 7.6f, 0, 7.0f, 1.8f, 0.55f}, {0, 9.8f, 6.4f, 0, 9.4f, 1.8f, 0.5f},
            {-7.0f, -4.6f, 3.6f, -2.8f, 1.6f, 0.4f, 0.62f}, {7.0f, -4.6f, 3.6f, 2.8f, 1.6f, 0.4f, 0.62f}};
    /** Through the arms: above the elbow (pixels of the arm), and below it (of the forearm). */
    private static final float[][] ARM = {{-4.4f, 0.6f, 1.6f, 4.2f, 2.6f, -0.8f, 0.5f}}, FOREARM = {{-1.0f, 1.0f, 5.0f, 0.8f, 1.8f, -5.0f, 0.5f}, {-4.6f, 4.6f, -1.0f, 4.4f, 3.6f, 1.2f, 0.46f}};

    private final boolean under;

    public SixLayer(RenderLayerParent<T, M> parent, boolean under) {
        super(parent);
        this.under = under;
    }

    /** One of the six, or somebody who walks alone with rings of their own. */
    private static boolean driven(LivingEntity body) {
        return body instanceof SparringNinja ninja && (ninja.mangekyoLook() & RinneSix.DRIVEN) != 0;
    }

    /** A wheel coat on somebody whose eyes these are. */
    private static boolean wild(LivingEntity body) {
        return body instanceof SparringNinja ninja && Rinnegan.rings(ninja.mangekyoLook()) > 0 && ninja.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).getItem() instanceof com.noirm.gear.WheelCoatItem;
    }

    @Override
    public void render(PoseStack stack, MultiBufferSource buffers, int light, T body, float limbSwing, float limbSwingAmount, float partial, float age, float netHeadYaw, float headPitch) {
        boolean driven = driven(body);
        if (body.isInvisible() || PaleBody.drawing() || !driven && (under || !wild(body)) || !(getParentModel() instanceof BendyModel<?> model)) {
            return;
        }
        int path = Rinnegan.ringPath(((SparringNinja) body).mangekyoLook()).ordinal() % RinneSix.COUNT;
        if (under) {
            getParentModel().renderToBuffer(stack, buffers.getBuffer(RenderType.entityTranslucent(SKINS[path])), light, LivingEntityRenderer.getOverlayCoords(body, 0f), 1f, 1f, 1f, 1f);
            return;
        }
        float grow = driven ? Mth.clamp((body.tickCount + partial - RinneSix.RISES * 0.6f) / 14f, 0, 1) : 1f;
        if (grow <= 0f) {
            return;
        }
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(WHITE));
        in(stack, model.head, null, () -> {
            all(out, stack, light, FACE[path], grow * 1.3f, 1f);
            if (driven) {
                all(out, stack, light, EVERYBODY, grow, 1f);
            }
        });
        in(stack, model.body, model.upperTorso, () -> {
            stack.translate(0, -6, 0); // (it bends at the waist)
            all(out, stack, light, BACK, grow, 1f);
        });
        if (driven) {
            in(stack, model.rightArm, null, () -> all(out, stack, light, ARM, grow, 1f));
            in(stack, model.leftArm, null, () -> all(out, stack, light, ARM, grow, -1f));
            in(stack, model.rightArm, model.rightForearm, () -> all(out, stack, light, FOREARM, grow, 1f));
            in(stack, model.leftArm, model.leftForearm, () -> all(out, stack, light, FOREARM, grow, -1f));
        }
    }

    private static void in(PoseStack stack, ModelPart part, ModelPart then, Runnable draws) {
        stack.pushPose();
        part.translateAndRotate(stack);
        if (then != null) {
            then.translateAndRotate(stack);
        }
        stack.scale(1 / 16f, 1 / 16f, 1 / 16f);
        draws.run();
        stack.popPose();
    }

    private static void all(VertexConsumer out, PoseStack stack, int light, float[][] rods, float grow, float mirror) {
        for (float[] r : rods) {
            float thick = Math.max(1f, grow); // (more than whole: thicker, no longer)
            float grown = Math.min(1f, grow); // they come in from outside
            rod(out, stack, light, r[0] * mirror, r[1], r[2], Mth.lerp(grown, r[0], r[3]) * mirror, Mth.lerp(grown, r[1], r[4]), Mth.lerp(grown, r[2], r[5]), r[6] * (0.4f + 0.6f * grown) * thick);
        }
    }

    /** A six-sided rod with a blunt, slightly thicker end where it stands out. */
    static void rod(VertexConsumer out, PoseStack stack, int light, float ax, float ay, float az, float bx, float by, float bz, float r) {
        Vector3f way = new Vector3f(bx - ax, by - ay, bz - az);
        float length = way.length();
        if (length < 0.05f) {
            return;
        }
        way.div(length);
        Vector3f side = Math.abs(way.y) > 0.9f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
        side.cross(way).normalize();
        Vector3f up = new Vector3f(way).cross(side);
        Matrix4f pose = stack.last().pose();
        Matrix3f normal = stack.last().normal();
        float knob = Math.min(length * 0.3f, r * 1.6f);
        float[][] steps = {{0, 0.72f}, {knob * 0.25f, 1.25f}, {knob, 1.25f}, {knob * 1.1f, 1f}, {length, 1f}};
        for (int k = 0; k < steps.length; k++) {
            for (int i = 0; i < 6; i++) {
                float a = i * Mth.PI / 3, b = a + Mth.PI / 3, mid = a + Mth.PI / 6;
                float nx = side.x * Mth.cos(mid) + up.x * Mth.sin(mid), ny = side.y * Mth.cos(mid) + up.y * Mth.sin(mid), nz = side.z * Mth.cos(mid) + up.z * Mth.sin(mid);
                float shine = i == 4 ? 2.6f : i == 5 ? 1.7f : 1f, dark = (k == 1 || k == 0 ? 0.155f : 0.085f) * shine;
                float[] from = steps[Math.max(0, k - 1)], to = steps[k];
                for (int v = 0; v < 4; v++) {
                    float[] at = v < 2 ? from : to;
                    float ang = v == 0 || v == 3 ? a : b, rad = k == 0 && v < 2 ? 0f : r * at[1];
                    float x = ax + way.x * at[0] + (side.x * Mth.cos(ang) + up.x * Mth.sin(ang)) * rad;
                    float y = ay + way.y * at[0] + (side.y * Mth.cos(ang) + up.y * Mth.sin(ang)) * rad;
                    float z = az + way.z * at[0] + (side.z * Mth.cos(ang) + up.z * Mth.sin(ang)) * rad;
                    out.vertex(pose, x, y, z).color(dark, dark * 0.92f, dark * 1.22f, 1f).uv(0.5f, 0.5f).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                            .normal(normal, k == 0 ? -way.x : nx, k == 0 ? -way.y : ny, k == 0 ? -way.z : nz).endVertex();
                }
            }
        }
    }
}
