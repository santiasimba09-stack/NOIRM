package com.noirm.client.eyes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.noirm.client.vfx.Chakra;
import com.noirm.dojutsu.HyugaPackets.Kind;
import com.noirm.vfx.fx.Tones;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Vector3f;
import org.joml.Quaternionf;
import org.joml.Matrix4f;

/**
 * What a Hyūga's arts put on the body itself: the two lion heads over the fists, and the Gentle Gates' light along the veins.
 * It also hands the body's chakra lines to an open Byakugan, which draws everyone's again through the walls
 * ({@link ChakraLines}).
 */
public final class HyugaLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    /** A buffer that only wants the chakra lines of whoever is drawn into it. */
    public interface LinesOnly {
        ChakraLines.Look look();
    }

    /** The renderers that have it. */
    private static final java.util.Set<RenderLayerParent<?, ?>> ON = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    public HyugaLayer(RenderLayerParent<T, M> parent) {
        super(parent);
        ON.add(parent);
    }

    static boolean on(RenderLayerParent<?, ?> renderer) {
        return ON.contains(renderer);
    }

    @Override
    public void render(PoseStack stack, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbSwingAmount, float partialTick,
                       float ageInTicks, float netHeadYaw, float headPitch) {
        if (buffers instanceof LinesOnly sight) {
            ChakraLines.draw(getParentModel(), stack, sight.look());
            return;
        }
        if (entity.isInvisible()) {
            return;
        }
        float time = ageInTicks / 20f;
        HyugaView.Shown gates = HyugaView.shown(entity.getId(), Kind.GATES);
        if (gates != null && Chakra.inWorld()) {
            veins(getParentModel(), stack, Chakra.WORLD, gates, time, entity.getId());
        }
        HyugaView.Shown lions = HyugaView.shown(entity.getId(), Kind.LIONS);
        if (lions != null) {
            lion(getParentModel(), HumanoidArm.RIGHT, stack, buffers, entity, lions, time, partialTick, false);
            lion(getParentModel(), HumanoidArm.LEFT, stack, buffers, entity, lions, time, partialTick, false);
        }
    }

    /** Your own fists, as you see them. */
    public static void firstPerson(HumanoidModel<?> model, PoseStack stack, MultiBufferSource buffers, LivingEntity player, float partial) {
        HyugaView.Shown lions = HyugaView.shown(player.getId(), Kind.LIONS);
        if (lions != null) {
            float time = (player.tickCount + partial) / 20f;
            lion(model, HumanoidArm.RIGHT, stack, buffers, player, lions, time, partial, true);
            lion(model, HumanoidArm.LEFT, stack, buffers, player, lions, time, partial, true);
        }
    }

    /** The Gentle Gates: pale light along every line, calmer than fire, brighter with each gate. */
    static void veins(HumanoidModel<?> model, PoseStack stack, MultiBufferSource buffers, HyugaView.Shown gates, float time, int seed) {
        float power = gates.extra / 5f;
        int row = Chakra.row(GATES[Mth.clamp(gates.extra - 1, 0, GATES.length - 1)]);
        ChakraLines.draw(model, stack, new ChakraLines.Look(buffers.getBuffer(Chakra.SHEET), buffers.getBuffer(Chakra.GLOW), row, null,
                0.2f + 0.5f * power, gates.fade() * (0.55f + 0.45f * power), 1, time * (0.6f + 0.5f * power), seed, 0.34f));
    }

    private static final Tones[] GATES = {new Tones(0xF4FBFF, 0x9CCBFF, 0x3A66C0), new Tones(0xFFFFFF, 0xA8D8FF, 0x3F78D8), new Tones(0xFFFFFF, 0xB8E4FF, 0x4C90F0),
            new Tones(0xFFFFFF, 0xCDEEFF, 0x66B0FF), new Tones(0xFFFFFF, 0xEAF8FF, 0x8CCBFF)};

    /** One lion over one fist, three times its size, forming out of it and looking where it strikes. */
    static void lion(HumanoidModel<?> model, HumanoidArm arm, PoseStack stack, MultiBufferSource buffers, LivingEntity entity, HyugaView.Shown lions, float time, float partial, boolean own) {
        int side = arm == HumanoidArm.RIGHT ? 1 : 0;
        float bite = HyugaView.bite(entity.getId(), side, partial);
        float grow = Mth.clamp(lions.age() / 14f, 0f, 1f) * lions.fade();
        if (grow <= 0f) {
            return;
        }
        stack.pushPose();
        Matrix4f body = new Matrix4f(stack.last().pose()).invert();
        stack.pushPose();
        model.translateToHand(arm, stack);
        stack.translate((side == 1 ? -1f : 1f) / 16f, 9f / 16f, 0f);
        stack.mulPose(Axis.XP.rotationDegrees(-90f)); // the lion's nose along the arm, its crown on the back of the hand
        Matrix4f fist = body.mul(stack.last().pose());
        stack.popPose();
        // it sits on the fist, but mostly looks where the body looks: a hanging arm doesn't leave it staring at the ground
        Vector3f at = fist.getTranslation(new Vector3f());
        if (own) { // a guard held at the chin would put them on your nose: further out, lower and smaller, so you see past them
            at.add((side == 1 ? -1f : 1f) * OWN_ASIDE, OWN_DOWN, -OWN_AHEAD);
        }
        stack.translate(at.x, at.y, at.z);
        stack.mulPose(fist.getUnnormalizedRotation(new Quaternionf()).slerp(new Quaternionf().rotationX((float) Math.PI), FACES_FRONT));
        float breath = 1f + 0.025f * (float) Math.sin(time * 3.1f + side * 2f);
        float swell = (0.45f + 0.55f * ease(grow)) * breath * (1f + (bite < 0 ? 0.12f : 0.4f * bite));
        float s = SIZE * swell * (own ? OWN_SIZE : 1f);
        stack.scale(s, s, s);
        stack.translate(0, 0, bite < 0 ? 0.12f : -0.22f + 0.1f * bite); // it throws itself forward to bite
        // the jaws: they breathe, open wide, then close
        float open = 0.42f + 0.12f * (float) Math.sin(time * 2.3f + side) + (bite > 0 ? bite : 0f);
        if (bite < 0) {
            open = 0.02f;
        }
        LionHead.draw(stack, buffers, lions.extra > 0 ? GOLDEN : lions.tones(), time, Mth.clamp(open, 0f, 1f), grow, lions.fade(), entity.getId() * 2 + side);
        stack.popPose();
    }

    /** How much the lions look ahead rather than along the arm. */
    private static final float FACES_FRONT = 0.84f;
    /** Blocks from nape to nose: three fists. */
    static final float SIZE = 0.78f;
    /** Your own, seen by you: how much smaller, and how far from where the fists are (blocks). */
    private static final float OWN_SIZE = 0.5f, OWN_ASIDE = 0.12f, OWN_DOWN = 0.1f, OWN_AHEAD = 0.32f;
    /** With the Sun's Eye open the fire is gold at its heart. */
    private static final Tones GOLDEN = new Tones(0xFFF6D0, 0x8FC4FF, 0x2A4CA8);

    private static float ease(float t) {
        float u = 1 - t;
        return 1 - u * u * u + 0.35f * (float) Math.sin(Math.PI * t) * u;
    }
}
