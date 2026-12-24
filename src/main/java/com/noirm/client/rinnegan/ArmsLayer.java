package com.noirm.client.rinnegan;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.client.BendyModel;
import com.noirm.client.PlayerSkins;
import com.noirm.rinnegan.RinneArms;
import com.noirm.rinnegan.RinnePath;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The Warriors' four other arms and two other faces. From outside they are the wearer's own skin (and sleeves); wherever they come apart
 * (a punch that reaches farther than an arm can, the cannon, a face when its owner is nearly beaten) there is metal inside.
 */
public final class ArmsLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    private static final ResourceLocation METAL = new ResourceLocation(Noirm.MOD_ID, "textures/entity/rinne/arm_metal.png");
    /** Length of an upper arm and of a forearm with its hand, in pixels. */
    private static final float UPPER = 8f, FORE = 9f;
    private static final int SKIN = 0, IRON = 1, LIGHT = 2;
    private static final int FULL = 0xF000F0;

    public ArmsLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack stack, MultiBufferSource buffers, int light, T body, float limbSwing, float limbSwingAmount, float partial, float age, float netHeadYaw, float headPitch) {
        ArmsView.View view = ArmsView.of(body.getId());
        if (view == null || body.isInvisible()) {
            return;
        }
        boolean slim = getParentModel() instanceof BendyModel<?> bendy && bendy.slim();
        int overlay = OverlayTexture.pack(0f, body.hurtTime > 0);
        Matrix4f torso = new Matrix4f();
        PoseStack still = new PoseStack();
        getParentModel().body.translateAndRotate(still);
        torso.set(still.last().pose());
        draw(stack, buffers, light, overlay, body, view, partial, getTextureLocation(body), slim, torso, false);
        stack.pushPose();
        getParentModel().head.translateAndRotate(stack);
        faces(stack, buffers, light, overlay, view, partial, getTextureLocation(body));
        stack.popPose();
    }

    // ---------------------------------------------------------------- the arms

    private static final class Pass {
        VertexConsumer out;
        Matrix4f pose;
        Matrix3f normal;
        int light, overlay;
        float shade = 1f;
    }

    static void draw(PoseStack stack, MultiBufferSource buffers, int light, int overlay, LivingEntity body, ArmsView.View view, float partial, ResourceLocation skin, boolean slim,
                     Matrix4f torso, boolean own) {
        float open = Mth.lerp(partial, view.openO, view.open);
        if (open <= 0.001f) {
            return;
        }
        Pass pass = new Pass();
        pass.light = light;
        pass.overlay = overlay;
        stack.pushPose();
        stack.scale(1 / 16f, 1 / 16f, 1 / 16f);
        for (int layer = SKIN; layer <= LIGHT; layer++) {
            pass.out = buffers.getBuffer(layer == SKIN ? RenderType.entityTranslucent(skin) : layer == IRON ? RenderType.entityCutoutNoCull(METAL) : RenderType.lightning());
            if (layer == IRON && !own) { // the plate on the spine they grow from
                stack.pushPose();
                Matrix4f px = new Matrix4f(torso);
                px.m30(torso.m30() * 16f).m31(torso.m31() * 16f).m32(torso.m32() * 16f);
                stack.mulPoseMatrix(px);
                at(pass, stack);
                float g = Math.min(1f, open * 2.5f);
                metal(pass, -1.6f, 0.6f, 1.9f, 1.6f, 0.6f + 9.6f * g, 1.9f + 1.5f * g, 0, 16, 10);
                for (int i = 0; i < 4; i++) {
                    metal(pass, -2.1f, 1.2f + i * 2.3f * g, 2f, 2.1f, 2.4f + i * 2.3f * g, 2f + 2f * g, 0, 32, 16);
                }
                stack.popPose();
            }
            for (int arm = 0; arm < RinneArms.ARMS; arm++) {
                if (own && idle(view, arm)) {
                    continue;
                }
                arm(pass, stack, layer, body, view, arm, partial, open, slim, torso, own);
            }
        }
        for (int arm = 0; arm < RinneArms.ARMS; arm++) {
            if (!view.holds[arm].isEmpty() && view.hands[arm].gone < 0 && !(own && idle(view, arm))) {
                weapon(stack, buffers, light, body, view, arm, partial, open, torso, own);
            }
        }
        stack.popPose();
    }

    /** A hand with nothing to do stays out of its owner's sight. */
    private static boolean idle(ArmsView.View view, int arm) {
        return view.aim <= 0f && view.aimO <= 0f && view.land == 0 && !view.climbing && view.hands[arm].act == null && view.hands[arm].rest > 7;
    }

    /** What {@link #solve} found: the shoulder, the elbow, the wrist's end, how far past an arm's length it reaches, and which way is sideways. */
    private static final class Bones {
        final Vector3f s = new Vector3f(), e = new Vector3f(), h = new Vector3f(), side = new Vector3f();
        float beyond, grown;
    }

    /** The height of the eye in the model, in pixels. */
    private static final float EYE = -3.6f;

    private static float eased(float t) {
        return t * t * (3 - 2 * t);
    }

    private static Bones solve(ArmsView.View view, int arm, float partial, float open, Matrix4f torso, boolean own) {
        Bones b = new Bones();
        float side = arm == RinneArms.EAGER || arm == RinneArms.HEAVY ? -1 : 1;
        b.grown = Mth.clamp(open * 1.7f - 0.17f * (arm == RinneArms.HEAVY ? 3.6f : arm), 0f, 1f);
        b.s.set(side * Mth.lerp(b.grown, 1f, arm < 2 ? 4.4f : 3.8f), arm < 2 ? 2.0f : 7.0f, 3.4f);
        if (own) { // seen from inside: the shoulders are behind the eyes, whatever the back does
            b.s.z = arm < 2 ? 4f : 5f;
        } else {
            Vector3f moved = new Matrix4f(torso).m30(0).m31(0).m32(0).transformPosition(new Vector3f(b.s));
            b.s.set(moved.x + torso.m30() * 16f, moved.y + torso.m31() * 16f, moved.z + torso.m32() * 16f);
        }
        b.h.set(view.hands[arm].now(partial));
        if (own) { // four barrels come in from the corners of the eye, and leave the middle free
            float aim = eased(Mth.lerp(partial, view.aimO, view.aim)), up = arm < 2 ? -1 : 1, shake = 0.3f * Math.min(1f, view.aimed / 60f), t = view.aimed + partial;
            b.s.lerp(new Vector3f(side * 15f, EYE + up * 10f, 5f), aim);
            b.h.lerp(new Vector3f(side * 10.2f + shake * Mth.sin(t * 2.7f + arm), EYE + up * 6.4f + shake * Mth.cos(t * 3.3f + arm * 2), -12.5f + 6f * view.kick), aim);
        }
        float upper = UPPER * b.grown, fore = FORE * b.grown;
        Vector3f way = new Vector3f(b.h).sub(b.s);
        float far = Math.max(0.01f, way.length());
        way.div(far);
        Vector3f pole = new Vector3f(side, arm < 2 ? 0.15f : -0.1f, 0.75f);
        pole.sub(new Vector3f(way).mul(pole.dot(way)));
        if (pole.lengthSquared() < 1e-4f) {
            pole.set(0, 0, 1);
        }
        pole.normalize();
        float reach = upper + fore - 0.05f;
        if (far >= reach) {
            b.beyond = far - reach;
            b.e.set(b.s).add(new Vector3f(way).mul(upper));
        } else {
            float along = (upper * upper - fore * fore + far * far) / (2 * far), out = (float) Math.sqrt(Math.max(0, upper * upper - along * along));
            b.e.set(b.s).add(new Vector3f(way).mul(along)).add(new Vector3f(pole).mul(out));
        }
        b.side.set(way).cross(pole).normalize();
        return b;
    }

    /** The stack stands at {@code a}, its y toward {@code to}. */
    private static float frame(PoseStack stack, Vector3f a, Vector3f to, Vector3f side) {
        Vector3f y = new Vector3f(to).sub(a);
        float long_ = Math.max(0.01f, y.length());
        y.div(long_);
        Vector3f z = new Vector3f(side).sub(new Vector3f(y).mul(side.dot(y))).normalize().cross(y).normalize(), x = new Vector3f(y).cross(z);
        stack.last().pose().mul(new Matrix4f(x.x, x.y, x.z, 0, y.x, y.y, y.z, 0, z.x, z.y, z.z, 0, a.x, a.y, a.z, 1));
        stack.last().normal().mul(new Matrix3f(x.x, x.y, x.z, y.x, y.y, y.z, z.x, z.y, z.z));
        return long_;
    }

    private static void at(Pass pass, PoseStack stack) {
        pass.pose = stack.last().pose();
        pass.normal = stack.last().normal();
    }

    private static void arm(Pass pass, PoseStack stack, int layer, LivingEntity body, ArmsView.View view, int arm, float partial, float open, boolean slim, Matrix4f torso, boolean own) {
        Bones b = solve(view, arm, partial, open, torso, own);
        if (b.grown <= 0.01f) {
            return;
        }
        ArmsView.Hand hand = view.hands[arm];
        boolean right = arm == RinneArms.EAGER || arm == RinneArms.HEAVY, broken = hand.gone >= 0;
        float time = body.tickCount + partial, w = (slim ? 3f : 4f) * 0.94f, h = w / 2, d = 1.88f, k = b.grown;
        int u = right ? 40 : 32, v = right ? 16 : 48, ou = right ? 40 : 48, ov = right ? 32 : 48, uw = slim ? 3 : 4;
        pass.shade = arm == RinneArms.HEAVY ? 0.94f : 1f;
        // the upper arm, between two joints
        stack.pushPose();
        float upper = frame(stack, b.s, b.e, b.side);
        at(pass, stack);
        if (layer == SKIN) {
            limb(pass, u, v, uw, 4.2f, 11.8f, -h, h, 1.4f, Math.max(1.5f, upper - 0.9f), -d, d, 0f);
            limb(pass, ou, ov, uw, 4.2f, 11.8f, -h, h, 1.4f, Math.max(1.5f, upper - 0.9f), -d, d, 0.24f);
        } else if (layer == IRON) {
            metal(pass, -1.55f * k, -1.5f * k, -1.55f * k, 1.55f * k, 1.7f * k, 1.55f * k, 22, 16, 10);
            metal(pass, -1.8f * k, -0.5f * k, -1.8f * k, 1.8f * k, 0.5f * k, 1.8f * k, 0, 32, 16);
            metal(pass, -1.1f, 0.5f, -1.1f, 1.1f, upper, 1.1f, 32, 16, 16);
            float end = Math.max(1.5f, upper - 0.9f);
            metal(pass, -h + 0.06f, 1.42f, -d + 0.06f, h - 0.06f, 1.8f, d - 0.06f, 0, 16, 10); // and a plate across each end of the skin
            metal(pass, -h + 0.06f, end - 0.4f, -d + 0.06f, h - 0.06f, end - 0.02f, d - 0.06f, 0, 16, 10);
        }
        stack.popPose();
        if (broken) { // a stump that spits sparks
            if (layer == LIGHT && Mth.sin(time * 5.1f + arm) > 0.3f) {
                stack.pushPose();
                stack.translate(b.e.x, b.e.y, b.e.z);
                at(pass, stack);
                glow(pass, -0.7f, -0.7f, -0.7f, 0.7f, 0.7f, 0.7f, 0xFFC080, 0.8f);
                stack.popPose();
            }
            return;
        }
        // the forearm: two shells of skin round what is really in there
        float aim = Mth.lerp(partial, view.aimO, view.aim), split = Mth.clamp(Mth.lerp(partial, hand.splitO, hand.split) + Math.min(1f, b.beyond / 6f), 0f, 1f);
        float grip = Mth.lerp(partial, hand.gripO, hand.grip), spin = Mth.lerp(partial, view.spinO, view.spin);
        stack.pushPose();
        float fore = frame(stack, b.e, b.h, b.side), wrist = Math.max(0.5f, fore - 3f * k);
        at(pass, stack);
        float shell = 5.6f * k, swing = split * (0.34f + 0.30f * aim);
        if (layer == IRON) {
            stack.pushPose();
            stack.mulPose(Axis.YP.rotation(aim > 0 ? spin * (right ? 1 : -1) : 0));
            at(pass, stack);
            metal(pass, -1.5f * k, -1.5f * k, -1.5f * k, 1.5f * k, 1.5f * k, 1.5f * k, 48, 0, 16);
            metal(pass, -1.35f, 0.4f, -1.35f, 1.35f, Math.min(wrist, shell + 0.4f), 1.35f, 10, 16, 12); // the thick part, and then rod out of rod
            if (wrist > shell) {
                float third = (wrist - shell) / 3f;
                metal(pass, -1.05f, shell, -1.05f, 1.05f, shell + third, 1.05f, 32, 16, 16);
                metal(pass, -0.8f, shell + third, -0.8f, 0.8f, shell + 2 * third, 0.8f, 32, 16, 16);
                metal(pass, -0.6f, shell + 2 * third, -0.6f, 0.6f, wrist + 0.2f, 0.6f, 32, 16, 16);
                metal(pass, -1.3f, shell + third - 0.4f, -1.3f, 1.3f, shell + third + 0.3f, 1.3f, 0, 32, 16);
                metal(pass, -1.05f, shell + 2 * third - 0.4f, -1.05f, 1.05f, shell + 2 * third + 0.3f, 1.05f, 0, 32, 16);
            }
            if (aim > 0.02f) { // the barrel, and three rings that slide down it faster and faster
                float end = wrist + 4.6f * aim;
                metal(pass, -1.25f, wrist, -1.25f, 1.25f, end, 1.25f, 22, 16, 10);
                face(pass, end + 0.02f, 1.6f, 32, 0);
                for (int i = 0; i < 3; i++) {
                    float t = Mth.frac(spin * 0.35f + i / 3f), y = Mth.lerp(t, 1f, end);
                    metal(pass, -1.85f, y - 0.35f, -1.85f, 1.85f, y + 0.35f, 1.85f, 0, 32, 16);
                }
            }
            stack.popPose();
        }
        at(pass, stack);
        for (int half = -1; half <= 1; half += 2) {
            stack.pushPose();
            stack.translate(half * (h - 0.4f + 0.5f * split), 0, 0);
            stack.mulPose(Axis.ZP.rotation(-half * swing));
            stack.translate(-half * (h - 0.4f), 0, 0);
            at(pass, stack);
            float x0 = half < 0 ? -h : 0.02f, x1 = half < 0 ? -0.02f : h;
            if (layer == SKIN) {
                shell(pass, u, v, uw, 4f, 9.4f, half, h, 0.3f, shell, d, 0f);
                shell(pass, ou, ov, uw, 4f, 9.4f, half, h, 0.3f, shell, d, 0.24f);
            } else if (layer == IRON) { // what the shell looks like from inside
                float in = half * 0.45f;
                quad(pass, in, 0.4f, -d + 0.2f, in, 0.4f, d - 0.2f, in, shell - 0.1f, d - 0.2f, in, shell - 0.1f, -d + 0.2f, 32, 32, 48, 48, -half, 0, 0);
                quad(pass, x0, shell, -d, x1, shell, -d, x1, shell, d, x0, shell, d, 0, 32, 8, 40, 0, 1, 0);
                quad(pass, x0, 0.3f, d, x1, 0.3f, d, x1, 0.3f, -d, x0, 0.3f, -d, 0, 32, 8, 40, 0, -1, 0);
            } else if (split > 0.05f) {
                glow(pass, half * 0.5f - 0.12f, 1f, -0.12f, half * 0.5f + 0.12f, shell - 0.6f, 0.12f, RinnePath.ASURA.color(), 0.85f * split);
            }
            stack.popPose();
        }
        // the hand: a fist of skin that opens into four petals
        for (int cx = -1; cx <= 1; cx += 2) {
            for (int cz = -1; cz <= 1; cz += 2) {
                stack.pushPose();
                stack.translate(cx * h * 0.85f, wrist, cz * d * 0.85f);
                stack.mulPose(new org.joml.Quaternionf().rotationAxis(grip * (0.75f + 1.25f * aim), new Vector3f(cz, 0, -cx).normalize()));
                stack.translate(-cx * h * 0.85f, 0, -cz * d * 0.85f);
                at(pass, stack);
                float x0 = cx < 0 ? -h : 0.01f, x1 = cx < 0 ? -0.01f : h, z0 = cz < 0 ? -d : 0.01f, z1 = cz < 0 ? -0.01f : d;
                if (layer == SKIN) {
                    petal(pass, u, v, uw, x0, x1, z0, z1, 3f * k, cx, cz, h, d);
                } else if (layer == IRON) {
                    float gx = cx * 0.3f, gz = cz * 0.3f;
                    quad(pass, gx, 0.1f, z0, gx, 0.1f, z1, gx, 2.9f * k, z1, gx, 2.9f * k, z0, 0, 0, 8, 12, -cx, 0, 0);
                    quad(pass, x0, 0.1f, gz, x1, 0.1f, gz, x1, 2.9f * k, gz, x0, 2.9f * k, gz, 0, 0, 8, 12, 0, 0, -cz);
                }
                stack.popPose();
            }
        }
        if (layer == LIGHT && aim > 0.02f) { // light in the mouth of the barrel
            at(pass, stack);
            float full = Math.min(1f, view.aimed / (float) RinneArms.FULL), end = wrist + 4.6f * aim, beat = 0.8f + 0.2f * Mth.sin(time * (0.8f + 2f * full) + arm);
            float r = (0.7f + 1.9f * full) * beat;
            glow(pass, -r, end - 0.2f, -r, r, end + 0.5f + r, r, 0xFFD9A0, 0.75f * aim * (0.25f + 0.75f * full));
            glow(pass, -r * 0.5f, end - 0.2f, -r * 0.5f, r * 0.5f, end + 0.6f + r, r * 0.5f, 0xFFFFFF, 0.9f * aim * full);
        }
        stack.popPose();
    }

    private static void weapon(PoseStack stack, MultiBufferSource buffers, int light, LivingEntity body, ArmsView.View view, int arm, float partial, float open, Matrix4f torso, boolean own) {
        Bones b = solve(view, arm, partial, open, torso, own);
        float hidden = Math.max(Mth.lerp(partial, view.aimO, view.aim), 1f - b.grown);
        if (hidden > 0.6f || view.hands[arm].act == RinneArms.Move.CATCH) {
            return;
        }
        boolean left = arm == RinneArms.CAREFUL || arm == RinneArms.CURIOUS;
        ItemStack item = view.holds[arm];
        stack.pushPose();
        float fore = frame(stack, b.e, b.h, b.side);
        stack.translate(0, fore - 1.6f, 0);
        stack.scale(16f, 16f, 16f);
        // the blade stands across the fist: turned so that it leads
        stack.mulPose(Axis.YP.rotationDegrees(left ? 90 : -90));
        stack.mulPose(Axis.XP.rotationDegrees(-90f));
        stack.mulPose(Axis.YP.rotationDegrees(180f));
        stack.translate(0, 0.06, -0.02);
        Minecraft.getInstance().getEntityRenderDispatcher().getItemInHandRenderer().renderItem(body, item,
                left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, left, stack, buffers, light);
        stack.popPose();
    }

    // ---------------------------------------------------------------- the two other faces

    /** One looks to each side. They wear their owner's face; under a third of a life it opens, and what is under it is not calm. */
    private static void faces(PoseStack stack, MultiBufferSource buffers, int light, int overlay, ArmsView.View view, float partial, ResourceLocation skin) {
        float there = Mth.clamp(Mth.lerp(partial, view.openO, view.open) * 2f - 0.9f, 0f, 1f), torn = Mth.lerp(partial, view.faceO, view.face);
        if (there <= 0.01f) {
            return;
        }
        there = there * there * (3 - 2 * there);
        torn = torn * torn * (3 - 2 * torn);
        Pass pass = new Pass();
        pass.light = light;
        pass.overlay = overlay;
        stack.pushPose();
        stack.scale(1 / 16f, 1 / 16f, 1 / 16f);
        for (int layer = SKIN; layer <= LIGHT; layer++) {
            pass.out = buffers.getBuffer(layer == SKIN ? RenderType.entityCutoutNoCull(skin) : layer == IRON ? RenderType.entityCutoutNoCull(METAL) : RenderType.lightning());
            for (int side = -1; side <= 1; side += 2) {
                stack.pushPose();
                stack.translate(side * (3.4f + 2.6f * there), -4f, 0.4f);
                stack.mulPose(Axis.YP.rotationDegrees(side < 0 ? 90 : -90)); // its front (-z) looks to the side
                stack.mulPose(Axis.XP.rotationDegrees(4f));
                float s = 0.92f * there;
                stack.scale(s, s, s);
                at(pass, stack);
                if (layer == IRON) {
                    metal(pass, -3.3f, -3.4f, -0.4f, 3.3f, 3.3f, 2.4f, 16, 0, 16);
                    if (torn > 0.02f) { // sockets, and teeth
                        metal(pass, -2.9f, -1.4f, -0.8f, -0.5f, 0.5f, -0.35f, 0, 16, 10);
                        metal(pass, 0.5f, -1.4f, -0.8f, 2.9f, 0.5f, -0.35f, 0, 16, 10);
                        for (int i = 0; i < 6; i++) {
                            metal(pass, -2.4f + i * 0.82f, 1.5f, -0.85f, -1.75f + i * 0.82f, 2.7f + 0.3f * (i % 2), -0.35f, 32, 16, 6);
                        }
                    }
                } else if (layer == LIGHT) {
                    if (torn > 0.05f) {
                        for (int eye = -1; eye <= 1; eye += 2) {
                            glow(pass, eye * 1.7f - 0.75f, -0.9f, -0.95f, eye * 1.7f + 0.75f, 0.15f, -0.85f, 0xFF3A20, 0.9f * torn);
                            glow(pass, eye * 1.7f - 0.25f, -0.62f, -1.0f, eye * 1.7f + 0.25f, -0.12f, -0.9f, 0xFFFFFF, torn);
                        }
                    }
                } else {
                    for (int half = -1; half <= 1; half += 2) { // two doors of skin, hinged behind
                        stack.pushPose();
                        stack.translate(half * 3.5f, 0, 0.2f);
                        stack.mulPose(Axis.YP.rotation(-half * 1.45f * torn));
                        stack.translate(-half * 3.5f, 0, -0.2f);
                        at(pass, stack);
                        float x0 = half < 0 ? -3.5f : 0f, x1 = half < 0 ? 0f : 3.5f, u0 = half < 0 ? 8.5f : 12f, u1 = half < 0 ? 12f : 15.5f, z = -1.1f;
                        quad(pass, x0, -3.5f, z, x1, -3.5f, z, x1, 3.5f, z, x0, 3.5f, z, u0, 8.5f, u1, 15.5f, 0, 0, -1);
                        quad(pass, x0, -3.5f, 0.6f, x0, -3.5f, z, x0, 3.5f, z, x0, 3.5f, 0.6f, 7f, 8.5f, 8f, 15.5f, -1, 0, 0);
                        quad(pass, x1, -3.5f, z, x1, -3.5f, 0.6f, x1, 3.5f, 0.6f, x1, 3.5f, z, 16f, 8.5f, 17f, 15.5f, 1, 0, 0);
                        quad(pass, x0, -3.5f, 0.6f, x1, -3.5f, 0.6f, x1, -3.5f, z, x0, -3.5f, z, u0, 7f, u1, 8f, 0, -1, 0);
                        quad(pass, x0, 3.5f, z, x1, 3.5f, z, x1, 3.5f, 0.6f, x0, 3.5f, 0.6f, u0, 14.5f, u1, 15.5f, 0, 1, 0);
                        stack.popPose();
                    }
                }
                stack.popPose();
            }
        }
        stack.popPose();
    }

    // ---------------------------------------------------------------- boxes

    /** A whole piece of an arm with the skin's own pixels ({@code v0}-{@code v1}: rows of the arm's 12, counted from its top edge at 4). */
    private static void limb(Pass p, int u, int v, int w, float v0, float v1, float x0, float x1, float y0, float y1, float z0, float z1, float puff) {
        x0 -= puff;
        x1 += puff;
        z0 -= puff;
        z1 += puff;
        quad(p, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1, u, v + v0, u + 4, v + v1, -1, 0, 0);
        quad(p, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, u + 4, v + v0, u + 4 + w, v + v1, 0, 0, -1);
        quad(p, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, u + 4 + w, v + v0, u + 8 + w, v + v1, 1, 0, 0);
        quad(p, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1, u + 8 + w, v + v0, u + 8 + 2 * w, v + v1, 0, 0, 1);
    }

    /** Half of a forearm: its three outer sides. */
    private static void shell(Pass p, int u, int v, int w, float v0, float v1, int half, float h, float y0, float y1, float d, float puff) {
        float x = half * (h + puff), z = d + puff, top = v + 4 + 2.6f + v0 - 4, bottom = v + 4 + 2.6f + v1 - 4, mid = w / 2f;
        if (half < 0) {
            quad(p, x, y0, z, x, y0, -z, x, y1, -z, x, y1, z, u, top, u + 4, bottom, -1, 0, 0);
            quad(p, x, y0, -z, 0, y0, -z, 0, y1, -z, x, y1, -z, u + 4, top, u + 4 + mid, bottom, 0, 0, -1);
            quad(p, 0, y0, z, x, y0, z, x, y1, z, 0, y1, z, u + 8 + w + mid, top, u + 8 + 2 * w, bottom, 0, 0, 1);
        } else {
            quad(p, x, y0, -z, x, y0, z, x, y1, z, x, y1, -z, u + 4 + w, top, u + 8 + w, bottom, 1, 0, 0);
            quad(p, 0, y0, -z, x, y0, -z, x, y1, -z, 0, y1, -z, u + 4 + mid, top, u + 4 + w, bottom, 0, 0, -1);
            quad(p, x, y0, z, 0, y0, z, 0, y1, z, x, y1, z, u + 8 + w, top, u + 8 + w + mid, bottom, 0, 0, 1);
        }
    }

    /** A quarter of the hand. */
    private static void petal(Pass p, int u, int v, int w, float x0, float x1, float z0, float z1, float y, int cx, int cz, float h, float d) {
        float x = cx < 0 ? x0 : x1, z = cz < 0 ? z0 : z1, ux0 = (x0 + h) / (2 * h) * w, ux1 = (x1 + h) / (2 * h) * w, uz0 = (z0 + d) / (2 * d) * 4, uz1 = (z1 + d) / (2 * d) * 4;
        float top = v + 13, bottom = v + 16;
        if (cx < 0) {
            quad(p, x, 0, z1, x, 0, z0, x, y, z0, x, y, z1, u + 4 - uz1, top, u + 4 - uz0, bottom, -1, 0, 0);
        } else {
            quad(p, x, 0, z0, x, 0, z1, x, y, z1, x, y, z0, u + 4 + w + uz0, top, u + 4 + w + uz1, bottom, 1, 0, 0);
        }
        if (cz < 0) {
            quad(p, x0, 0, z, x1, 0, z, x1, y, z, x0, y, z, u + 4 + ux0, top, u + 4 + ux1, bottom, 0, 0, -1);
        } else {
            quad(p, x1, 0, z, x0, 0, z, x0, y, z, x1, y, z, u + 8 + 2 * w - ux1, top, u + 8 + 2 * w - ux0, bottom, 0, 0, 1);
        }
        quad(p, x0, y, z0, x1, y, z0, x1, y, z1, x0, y, z1, u + 4 + w + ux0, v + uz0, u + 4 + w + ux1, v + uz1, 0, 1, 0);
    }

    /** A metal box; every side shows the {@code size} texels square at ({@code u}, {@code v}), two texels to a pixel, cut to fit. */
    private static void metal(Pass p, float x0, float y0, float z0, float x1, float y1, float z1, int u, int v, int size) {
        if (y1 <= y0) {
            return;
        }
        float w = Math.min(size, (x1 - x0) * 3), h = Math.min(size, (y1 - y0) * 3), d = Math.min(size, (z1 - z0) * 3);
        quad(p, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1, u, v, u + d, v + h, -1, 0, 0);
        quad(p, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, u, v, u + w, v + h, 0, 0, -1);
        quad(p, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, u, v, u + d, v + h, 1, 0, 0);
        quad(p, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1, u, v, u + w, v + h, 0, 0, 1);
        quad(p, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, u, v, u + w, v + d, 0, -1, 0);
        quad(p, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, u, v, u + w, v + d, 0, 1, 0);
    }

    /** A square across the end of something, facing along it. */
    private static void face(Pass p, float y, float r, int u, int v) {
        quad(p, -r, y, -r, r, y, -r, r, y, r, -r, y, r, u, v, u + 16, v + 16, 0, 1, 0);
    }

    private static void quad(Pass p, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz,
                             float u0, float v0, float u1, float v1, float nx, float ny, float nz) {
        vertex(p, ax, ay, az, u0, v0, nx, ny, nz);
        vertex(p, bx, by, bz, u1, v0, nx, ny, nz);
        vertex(p, cx, cy, cz, u1, v1, nx, ny, nz);
        vertex(p, dx, dy, dz, u0, v1, nx, ny, nz);
    }

    private static void vertex(Pass p, float x, float y, float z, float u, float v, float nx, float ny, float nz) {
        p.out.vertex(p.pose, x, y, z).color(p.shade, p.shade, p.shade, 1f).uv(u / 64f, v / 64f).overlayCoords(p.overlay).uv2(p.light).normal(p.normal, nx, ny, nz).endVertex();
    }

    /** A box of light. */
    private static void glow(Pass p, float x0, float y0, float z0, float x1, float y1, float z1, int color, float alpha) {
        float[][] c = {{x0, y0, z0}, {x1, y0, z0}, {x1, y1, z0}, {x0, y1, z0}, {x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}};
        int[][] sides = {{0, 1, 2, 3}, {5, 4, 7, 6}, {4, 0, 3, 7}, {1, 5, 6, 2}, {4, 5, 1, 0}, {3, 2, 6, 7}};
        for (int[] side : sides) {
            for (int i : side) {
                p.out.vertex(p.pose, c[i][0], c[i][1], c[i][2]).color(color >> 16 & 255, color >> 8 & 255, color & 255, (int) (255 * Mth.clamp(alpha, 0, 1))).endVertex();
            }
        }
    }

    // ---------------------------------------------------------------- your own, seen by yourself

    /** They reach into view from behind you, whenever they have something to do in front of you. */
    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
    public static final class OwnArms {
        private OwnArms() {}

        @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.HIGH)
        public static void ownArms(RenderHandEvent event) {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer player = mc.player;
            ArmsView.View view = player == null ? null : ArmsView.of(player.getId());
            if (view == null || event.getHand() != InteractionHand.MAIN_HAND || !mc.options.getCameraType().isFirstPerson() || player.isSpectator()) {
                return;
            }
            float partial = event.getPartialTick(), aim = eased(Mth.lerp(partial, view.aimO, view.aim)), pitch = (1 - aim) *  Mth.lerp(partial, player.xRotO, player.getXRot()), height = PlayerSkins.renderHeight(player);
            PoseStack stack = event.getPoseStack();
            stack.pushPose();
            stack.mulPose(Axis.XP.rotationDegrees(pitch));
            stack.translate(0, -player.getEyeHeight(), 0);
            stack.scale(height, height, height);
            stack.mulPose(Axis.YP.rotationDegrees((1 - aim) * Mth.wrapDegrees(Mth.rotLerp(partial, player.yRotO, player.getYRot()) - Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot))));
            stack.scale(-0.9375f, -0.9375f, 0.9375f);
            stack.translate(0, -1.501f, 0);
            draw(stack, event.getMultiBufferSource(), event.getPackedLight(), OverlayTexture.NO_OVERLAY, player, view, partial, ((AbstractClientPlayer) player).getSkinTextureLocation(),
                    "slim".equals(player.getModelName()), new Matrix4f(), true);
            stack.popPose();
        }
    }
}
