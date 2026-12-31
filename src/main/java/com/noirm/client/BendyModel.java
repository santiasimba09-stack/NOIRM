package com.noirm.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.client.anim.SkeletonPose;
import com.noirm.client.anim.SkeletonPose.Bone;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import org.joml.Quaternionf;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The ninja's body with more moving parts, in the spirit of Epic Fight's jointed armature and
 * Better Combat's bendy limbs: each arm and leg is an upper and a lower segment (elbow / knee
 * joints), and the torso bends at the waist (the head and arms ride along).
 *
 * <p>It reads the standard 64×64 player skin. Each 12-pixel box is one skin that curves around its joint ({@link BendBox}):
 * standing straight it is exactly Steve's box, and a bent elbow has no crack.
 *
 * <p>Still a {@link PlayerModel} with the vanilla part names, so armor, held items and the eye
 * layer keep working; the vanilla sleeve / pants / jacket parts are left empty because the
 * segments carry their own outer layer.
 */
public class BendyModel<T extends LivingEntity> extends PlayerModel<T> {
    private static final float TEX = 64f;
    private static final Set<Direction> ALL = EnumSet.allOf(Direction.class);
    /** How far the outer skin layer sits outside the inner one (vanilla: 0.25). */
    private static final float LAYER = 0.25f;
    /** Where each joint is, measured from the top of its 12-pixel limb. */
    private static final float JOINT = 6f;

    public final ModelPart rightForearm;
    public final ModelPart leftForearm;
    public final ModelPart rightShin;
    public final ModelPart leftShin;
    public final ModelPart upperTorso;
    private final SkeletonPose scratch = new SkeletonPose();

    private final boolean slimArms;
    /** This frame's final pose (after every animation layer and the hierarchy), for first-person arms. */
    public final SkeletonPose lastPose = new SkeletonPose();
    private final com.noirm.client.anim.Rig rig = new com.noirm.client.anim.Rig();

    public BendyModel() {
        this(false);
    }

    /** {@code slim}: the 3-pixel arms of "slim" (Alex-type) player skins. */
    public BendyModel(boolean slim) {
        this(createRoot(slim), slim);
    }

    private BendyModel(ModelPart root, boolean slim) {
        super(root, slim);
        this.slimArms = slim;
        rightForearm = rightArm.getChild("forearm");
        leftForearm = leftArm.getChild("forearm");
        rightShin = rightLeg.getChild("shin");
        leftShin = leftLeg.getChild("shin");
        upperTorso = body.getChild("upper");
    }

    // ------------------------------------------------------------ geometry

    /** UV origins (inner layer, outer layer) of each 64×64 skin region; see check_uv.py. */
    static final int[] BODY_UV = {16, 16, 16, 32};
    static final int[] RIGHT_ARM_UV = {40, 16, 40, 32};
    static final int[] LEFT_ARM_UV = {32, 48, 48, 48};
    static final int[] RIGHT_LEG_UV = {0, 16, 0, 32};
    static final int[] LEFT_LEG_UV = {16, 48, 0, 48};

    static ModelPart createRoot(boolean slim) {
        Map<String, ModelPart> root = new HashMap<>();
        root.put("head", part(0, 0, 0, List.of(cube(0, 0, -4, -8, -4, 8, 8, 8, 0, 0, ALL)), Map.of()));
        root.put("hat", part(0, 0, 0, List.of(cube(32, 0, -4, -8, -4, 8, 8, 8, 0.5f, 0.5f, ALL)), Map.of()));

        // Torso: the upper half bends at the waist, as far as the (empty) child says.
        ModelPart upper = part(0, JOINT, 0, List.of(), Map.of());
        root.put("body", part(0, 0, 0, skin(upper, true, BODY_UV, -4, 0, 8), Map.of("upper", upper)));

        int arm = slim ? 3 : 4;
        root.put("right_arm", limb(RIGHT_ARM_UV, -5, 2, slim ? -2 : -3, -2, arm, "forearm"));
        root.put("left_arm", limb(LEFT_ARM_UV, 5, 2, -1, -2, arm, "forearm"));
        root.put("right_leg", limb(RIGHT_LEG_UV, -1.9f, 12, -2, 0, 4, "shin"));
        root.put("left_leg", limb(LEFT_LEG_UV, 1.9f, 12, -2, 0, 4, "shin"));

        for (String empty : new String[]{"ear", "cloak", "left_sleeve", "right_sleeve", "left_pants", "right_pants", "jacket"}) {
            root.put(empty, part(0, 0, 0, List.of(), Map.of()));
        }
        return new ModelPart(List.of(), root);
    }

    /**
     * An arm or leg at the shoulder / hip pivot; the lower segment is a child at the joint (on the limb's centre line, halfway
     * down) that holds nothing itself but says how far the skin is bent ({@link BendBox}).
     */
    private static ModelPart limb(int[] uv, float pivotX, float pivotY, float boxX, float boxTop, int width, String lowerName) {
        ModelPart lower = part(boxX + width / 2f, boxTop + JOINT, 0, List.of(), Map.of());
        return part(pivotX, pivotY, 0, skin(lower, false, uv, boxX, boxTop, width), Map.of(lowerName, lower));
    }

    /** Both skin layers of a 12-pixel box that bends in the middle. */
    private static List<ModelPart.Cube> skin(ModelPart joint, boolean topBends, int[] uv, float x, float top, int w) {
        return List.of(new BendBox(joint, topBends, uv[0], uv[1], x, top, -2, w, 4, 0f, 0f, false, TEX, TEX, true),
                new BendBox(joint, topBends, uv[2], uv[3], x, top, -2, w, 4, LAYER, LAYER, false, TEX, TEX, true));
    }

    private static ModelPart.Cube cube(int u, int v, float x, float y, float z, float w, float h, float d, float grow, float growY, Set<Direction> faces) {
        return new ModelPart.Cube(u, v, x, y, z, w, h, d, grow, growY, grow, false, TEX, TEX, faces);
    }

    private static ModelPart part(float x, float y, float z, List<ModelPart.Cube> cubes, Map<String, ModelPart> children) {
        ModelPart part = new ModelPart(cubes, new HashMap<>(children));
        PartPose pose = PartPose.offset(x, y, z);
        part.setInitialPose(pose);
        part.loadPose(pose);
        return part;
    }

    // ------------------------------------------------------------ posing

    private ModelPart partFor(Bone bone) {
        return switch (bone) {
            case TORSO -> body;
            case HEAD -> head;
            case RIGHT_ARM -> rightArm;
            case LEFT_ARM -> leftArm;
            case RIGHT_LEG -> rightLeg;
            case LEFT_LEG -> leftLeg;
            default -> null;
        };
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        // Vanilla doesn't reset every position it never touches (leg x, head x/z…); last frame's
        // animated values must not leak into this frame's base pose.
        for (ModelPart part : new ModelPart[]{body, head, hat, rightArm, leftArm, rightLeg, leftLeg}) {
            part.resetPose();
        }
        super.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
        SkeletonPose pose = scratch;
        captureVanilla(pose);
        // Our layers: gait, stance, moves, guard, flinch, landing… then springs (HumanoidAnimator).
        com.noirm.client.anim.HumanoidAnimator.animateParts(entity, this, pose, limbSwing, limbSwingAmount, ageInTicks);
        lastPose.copyFrom(pose);
        applyPose(pose);
        severedMask = GoreClient.severed(entity.getId()) | ClientCells.stumps(entity.getId()); // gore; arms lost for good
        BodyShape.apply(this, entity); // creator body types: torso and arm width
    }

    /** Parts this body has lost (gore, {@code SeveredLimb.Part} bits): not drawn, nor their armor. */
    public int severedMask;

    /**
     * Vanilla's pose as the base layer, rewritten for our hierarchy: vanilla fakes a torso twist
     * (attacks) and a crouch by moving the arms and head by hand; here the torso carries them, so
     * those hand-made offsets are taken back out and only the torso's own rotation is kept.
     */
    private void captureVanilla(SkeletonPose pose) {
        pose.clear();
        float twist = body.yRot;
        boolean crouch = crouching;
        for (Bone bone : Bone.values()) {
            ModelPart part = partFor(bone);
            if (part == null) {
                continue;
            }
            float[] rest = com.noirm.client.anim.Rig.REST[bone.ordinal()];
            boolean upper = bone == Bone.HEAD || bone == Bone.RIGHT_ARM || bone == Bone.LEFT_ARM;
            pose.set(bone, SkeletonPose.RX, part.xRot);
            pose.set(bone, SkeletonPose.RY, part.yRot);
            pose.set(bone, SkeletonPose.RZ, part.zRot);
            boolean resetPosition = bone == Bone.TORSO || upper || crouch;
            pose.set(bone, SkeletonPose.PX, resetPosition ? 0 : part.x - rest[0]);
            pose.set(bone, SkeletonPose.PY, resetPosition ? 0 : part.y - rest[1]);
            pose.set(bone, SkeletonPose.PZ, resetPosition ? 0 : part.z - rest[2]);
        }
        if (twist != 0f) { // the arms turned with the torso by hand; the hierarchy does it now
            pose.set(Bone.RIGHT_ARM, SkeletonPose.RY, rightArm.yRot - twist);
            pose.set(Bone.LEFT_ARM, SkeletonPose.RY, leftArm.yRot - twist);
            pose.set(Bone.LEFT_ARM, SkeletonPose.RX, leftArm.xRot - twist);
        }
        if (crouch) { // lean from the hips with soft knees, instead of vanilla's shifted parts
            pose.set(Bone.TORSO, SkeletonPose.RX, 0.42f);
            pose.set(Bone.RIGHT_LEG, SkeletonPose.BEND, 0.6f);
            pose.set(Bone.LEFT_LEG, SkeletonPose.BEND, 0.6f);
            pose.set(Bone.RIGHT_LEG, SkeletonPose.RX, rightLeg.xRot - 0.3f);
            pose.set(Bone.LEFT_LEG, SkeletonPose.RX, leftLeg.xRot - 0.3f);
        }
    }

    /** The final pose onto the model parts, through the hierarchy ({@link com.noirm.client.anim.Rig}). */
    private void applyPose(SkeletonPose pose) {
        rig.bake(pose);
        copy(rig.torso, body);
        copy(rig.head, head);
        copy(rig.rightArm, rightArm);
        copy(rig.leftArm, leftArm);
        copy(rig.rightLeg, rightLeg);
        copy(rig.leftLeg, leftLeg);
        setBends(pose.get(Bone.RIGHT_ARM, SkeletonPose.BEND), pose.get(Bone.LEFT_ARM, SkeletonPose.BEND),
                pose.get(Bone.RIGHT_LEG, SkeletonPose.BEND), pose.get(Bone.LEFT_LEG, SkeletonPose.BEND),
                pose.get(Bone.TORSO, SkeletonPose.BEND));
        hat.copyFrom(head);
    }

    private static void copy(com.noirm.client.anim.Rig.Part from, ModelPart to) {
        to.x = from.x;
        to.y = from.y;
        to.z = from.z;
        to.xRot = from.xRot;
        to.yRot = from.yRot;
        to.zRot = from.zRot;
    }

    /** Positive bends flex the joints: forearms curl forward, shins fold back, the chest leans in. */
    private void setBends(float rightElbow, float leftElbow, float rightKnee, float leftKnee, float waist) {
        rightForearm.setRotation(-rightElbow, 0, 0);
        leftForearm.setRotation(-leftElbow, 0, 0);
        rightShin.setRotation(rightKnee, 0, 0);
        leftShin.setRotation(leftKnee, 0, 0);
        upperTorso.setRotation(waist, 0, 0);
    }

    // ------------------------------------------------------------ drawing

    /**
     * Kept for callers from before the hierarchy was baked into the parts: the head and arms now
     * already ride the torso, so there is nothing left to add.
     */
    public void applyUpperBodyTransform(PoseStack poseStack) {
    }

    /** A child's body: half an adult's, feet on the ground (vanilla's baby scaling, which drawing the parts one by one skips). */
    public static void childBody(PoseStack poseStack) {
        poseStack.scale(0.5f, 0.5f, 0.5f);
        poseStack.translate(0f, 1.5f, 0f);
    }

    /** From a child's body to their head: larger than the rest, growing from the neck wherever the torso has carried it. */
    public static void childHead(PoseStack poseStack, ModelPart head) {
        float x = head.x / 16f;
        float y = head.y / 16f;
        float z = head.z / 16f;
        poseStack.translate(x, y, z);
        poseStack.scale(1.5f, 1.5f, 1.5f);
        poseStack.translate(-x, -y, -z);
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int light, int overlay, float red, float green, float blue, float alpha) {
        int cut = severedMask;
        poseStack.pushPose();
        if (young) {
            childBody(poseStack);
        }
        body.render(poseStack, buffer, light, overlay, red, green, blue, alpha);
        if ((cut & 8) == 0) {
            rightLeg.render(poseStack, buffer, light, overlay, red, green, blue, alpha);
        }
        if ((cut & 16) == 0) {
            leftLeg.render(poseStack, buffer, light, overlay, red, green, blue, alpha);
        }
        if ((cut & 2) == 0) {
            rightArm.render(poseStack, buffer, light, overlay, red, green, blue, alpha);
        }
        if ((cut & 4) == 0) {
            leftArm.render(poseStack, buffer, light, overlay, red, green, blue, alpha);
        }
        if ((cut & 1) == 0) {
            if (young) {
                childHead(poseStack, head);
            }
            head.render(poseStack, buffer, light, overlay, red, green, blue, alpha);
            hat.render(poseStack, buffer, light, overlay, red, green, blue, alpha);
        }
        poseStack.popPose();
    }

    /** Held items sit in the hand at the end of the bent forearm. */
    @Override
    public void translateToHand(HumanoidArm side, PoseStack poseStack) {
        ModelPart arm = getArm(side);
        ModelPart forearm = side == HumanoidArm.RIGHT ? rightForearm : leftForearm;
        float shift = slimArms ? 0.5f * (side == HumanoidArm.RIGHT ? 1 : -1) : 0f;
        arm.x += shift;
        arm.translateAndRotate(poseStack);
        arm.x -= shift;
        poseStack.translate(forearm.x / 16f, forearm.y / 16f, forearm.z / 16f);
        poseStack.mulPose(new Quaternionf().rotationZYX(forearm.zRot, forearm.yRot, forearm.xRot));
        poseStack.translate(-forearm.x / 16f, -forearm.y / 16f, -forearm.z / 16f);
    }

    /** Armor follows the joints too (the part poses are copied by vanilla; the bends here). */
    @Override
    public void copyPropertiesTo(net.minecraft.client.model.HumanoidModel<T> model) {
        super.copyPropertiesTo(model);
        if (model instanceof BendyArmorModel<T> armor) {
            armor.rightForearm.copyFrom(rightForearm);
            armor.leftForearm.copyFrom(leftForearm);
            armor.rightShin.copyFrom(rightShin);
            armor.leftShin.copyFrom(leftShin);
            armor.upperTorso.copyFrom(upperTorso);
            armor.severedMask = severedMask;
        }
    }

    public boolean slim() {
        return slimArms;
    }
}
