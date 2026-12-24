package com.noirm.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Armor (and NOIRM gear) shaped like {@link BendyModel}: the sleeves and leggings are cut at the
 * elbow and knee and the chest at the waist, so clothes bend with the body instead of sticking
 * out straight. It reads the standard 64×32 armor texture layout (left limbs mirror the right ones),
 * so every vanilla armor and every NOIRM gear texture fits unchanged. UVs are normalised, so a
 * texture at any multiple of 64×32 works: NOIRM's gear is HD at 4× (256×128, tools/gear/hd.py).
 * {@link BendyModel#copyPropertiesTo} hands it the joint angles along with the part poses.
 */
public class BendyArmorModel<T extends LivingEntity> extends HumanoidModel<T> {
    private static final Set<Direction> ALL = EnumSet.allOf(Direction.class);
    private static final float JOINT = 6f;

    public final ModelPart rightForearm;
    public final ModelPart leftForearm;
    public final ModelPart rightShin;
    public final ModelPart leftShin;
    public final ModelPart upperTorso;

    /** {@code grow}: 1.0 for helmets, chestplates and boots, 0.5 for leggings (vanilla's sizes). */
    public BendyArmorModel(float grow) {
        this(createRoot(grow));
    }

    private BendyArmorModel(ModelPart root) {
        super(root);
        rightForearm = rightArm.getChild("forearm");
        leftForearm = leftArm.getChild("forearm");
        rightShin = rightLeg.getChild("shin");
        leftShin = leftLeg.getChild("shin");
        upperTorso = body.getChild("upper");
    }

    /** Parts the body under it has lost (gore; set by {@link BendyModel#copyPropertiesTo}): not drawn. */
    public int severedMask;

    /** Like vanilla, but leaves out the pieces over a severed part (bits: head, right/left arm, right/left leg). */
    @Override
    public void renderToBuffer(com.mojang.blaze3d.vertex.PoseStack poseStack, com.mojang.blaze3d.vertex.VertexConsumer buffer, int light,
                               int overlay, float red, float green, float blue, float alpha) {
        int cut = severedMask;
        poseStack.pushPose();
        if (young) {
            BendyModel.childBody(poseStack);
        }
        body.render(poseStack, buffer, light, overlay, red, green, blue, alpha);
        if ((cut & 2) == 0) {
            rightArm.render(poseStack, buffer, light, overlay, red, green, blue, alpha);
        }
        if ((cut & 4) == 0) {
            leftArm.render(poseStack, buffer, light, overlay, red, green, blue, alpha);
        }
        if ((cut & 8) == 0) {
            rightLeg.render(poseStack, buffer, light, overlay, red, green, blue, alpha);
        }
        if ((cut & 16) == 0) {
            leftLeg.render(poseStack, buffer, light, overlay, red, green, blue, alpha);
        }
        if ((cut & 1) == 0) {
            if (young) {
                BendyModel.childHead(poseStack, head);
            }
            head.render(poseStack, buffer, light, overlay, red, green, blue, alpha);
            hat.render(poseStack, buffer, light, overlay, red, green, blue, alpha);
        }
        poseStack.popPose();
    }

    static ModelPart createRoot(float g) {
        Map<String, ModelPart> root = new HashMap<>();
        root.put("head", part(0, 0, 0, List.of(cube(0, 0, -4, -8, -4, 8, 8, 8, g, false, ALL)), Map.of()));
        root.put("hat", part(0, 0, 0, List.of(cube(32, 0, -4, -8, -4, 8, 8, 8, g + 0.5f, false, ALL)), Map.of()));
        ModelPart upper = part(0, JOINT, 0, List.of(), Map.of());
        root.put("body", part(0, 0, 0, List.of(new BendBox(upper, true, 16, 16, -4, 0, -2, 8, 4, g, g, false, 64f, 32f, true)), Map.of("upper", upper)));
        root.put("right_arm", limb(40, 16, -5, 2, -3, -2, g, false, "forearm"));
        root.put("left_arm", limb(40, 16, 5, 2, -1, -2, g, true, "forearm"));
        root.put("right_leg", limb(0, 16, -1.9f, 12, -2, 0, g, false, "shin"));
        root.put("left_leg", limb(0, 16, 1.9f, 12, -2, 0, g, true, "shin"));
        return new ModelPart(List.of(), root);
    }

    private static ModelPart limb(int u, int v, float pivotX, float pivotY, float boxX, float boxTop, float g, boolean mirror, String lowerName) {
        ModelPart lower = part(boxX + 2, boxTop + JOINT, 0, List.of(), Map.of());
        return part(pivotX, pivotY, 0, List.of(new BendBox(lower, false, u, v, boxX, boxTop, -2, 4, 4, g, g, mirror, 64f, 32f, true)), Map.of(lowerName, lower));
    }

    private static ModelPart.Cube cube(int u, int v, float x, float y, float z, float w, float h, float d, float g, boolean mirror, Set<Direction> faces) {
        return new ModelPart.Cube(u, v, x, y, z, w, h, d, g, g, g, mirror, 64f, 32f, faces);
    }

    private static ModelPart part(float x, float y, float z, List<ModelPart.Cube> cubes, Map<String, ModelPart> children) {
        ModelPart part = new ModelPart(cubes, new HashMap<>(children));
        PartPose pose = PartPose.offset(x, y, z);
        part.setInitialPose(pose);
        part.loadPose(pose);
        return part;
    }
}
