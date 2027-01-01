package com.noirm.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.client.anim.HumanoidAnimator;
import com.noirm.client.anim.SkeletonPose;
import com.noirm.client.anim.SkeletonPose.Bone;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Players drawn with NOIRM's jointed model ({@link BendyModel}) and animation engine
 * ({@link HumanoidAnimator}), the same as NPC ninjas: elbows, knees and a waist, the torso
 * carrying the arms, our gait and ninja run, stances, moves, flinches and springs. It replaces
 * the vanilla player renderer at draw time (the vanilla one is still used for first-person hands).
 */
public class NoirmPlayerRenderer extends PlayerRenderer {
    private com.noirm.client.wear.WearLayer<net.minecraft.client.player.AbstractClientPlayer, net.minecraft.client.model.PlayerModel<net.minecraft.client.player.AbstractClientPlayer>> wear;

    /** The loose sleeves and gloves over arms drawn by themselves (first person): 1 the right, 2 the left, 3 both. */
    public void sleeves(com.mojang.blaze3d.vertex.PoseStack stack, net.minecraft.client.renderer.MultiBufferSource buffers, int light,
                        net.minecraft.client.player.AbstractClientPlayer player, int which) {
        wear.sleeves(stack, buffers, light, player, which);
    }

    /** An empty hand in first person is drawn by Minecraft's own renderer: this puts the sleeve and glove over it, on an arm held the same way. */
    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
    public static final class BareHandSleeve {
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void sleeveOverHand(net.minecraftforge.client.event.RenderArmEvent event) {
            NoirmPlayerRenderer renderer = Swap.rendererFor(event.getPlayer());
            if (renderer == null || !(renderer.getModel() instanceof BendyModel<?> model)) {
                return;
            }
            boolean right = event.getArm() == net.minecraft.world.entity.HumanoidArm.RIGHT;
            net.minecraft.client.model.geom.ModelPart arm = right ? model.rightArm : model.leftArm, elbow = right ? model.rightForearm : model.leftForearm;
            arm.setPos(right ? -5f : 5f, 2f, 0f);
            arm.setRotation(0f, 0f, right ? 0.1f : -0.1f);
            if (elbow != null) {
                elbow.setRotation(0f, 0f, 0f);
            }
            renderer.sleeves(event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight(), event.getPlayer(), right ? 1 : 2);
        }
    }

    public NoirmPlayerRenderer(EntityRendererProvider.Context context, boolean slim) {
        super(context, slim);
        this.model = new BendyModel<>(slim);
        // Armor that bends at the elbows, knees and waist like the body under it.
        this.layers.removeIf(layer -> layer instanceof net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer<?, ?, ?>);
        addLayer(new net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer<>(this,
                new BendyArmorModel<>(0.5f), new BendyArmorModel<>(1.0f), context.getModelManager()));
        this.layers.removeIf(layer -> layer instanceof net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer<?, ?>);
        addLayer(new net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer<>(this, context.getItemInHandRenderer()) {
            @Override
            public void render(com.mojang.blaze3d.vertex.PoseStack stack, net.minecraft.client.renderer.MultiBufferSource buffers, int light,
                               net.minecraft.client.player.AbstractClientPlayer player, float swing, float amount, float partial, float age, float yaw, float pitch) {
                if (!com.noirm.client.anim.HumanoidAnimator.inRinneGesture(player) && !com.noirm.client.workout.GymView.handsBusy(player)) { // the Rinnegan's gestures are made with bare hands
                    super.render(stack, buffers, light, player, swing, amount, partial, age, yaw, pitch);
                }
            }

            @Override
            protected void renderArmWithItem(net.minecraft.world.entity.LivingEntity who, net.minecraft.world.item.ItemStack item, net.minecraft.world.item.ItemDisplayContext how,
                                             net.minecraft.world.entity.HumanoidArm arm, com.mojang.blaze3d.vertex.PoseStack stack, net.minecraft.client.renderer.MultiBufferSource buffers, int light) {
                net.minecraft.world.item.ItemStack seen = arm == who.getMainArm() ? com.noirm.client.wear.Drawing.shown(who, item) : com.noirm.client.wear.Drawing.sealing(who) ? net.minecraft.world.item.ItemStack.EMPTY : item;
                if (!com.noirm.client.wear.Drawing.hold(who, getParentModel(), seen, how, arm, stack, buffers, light, context.getItemInHandRenderer())) {
                    super.renderArmWithItem(who, seen, how, arm, stack, buffers, light);
                }
            }
        });
        addLayer(new SharinganEyesLayer<>(this)); // the living face, and the eyes that glow in it
        addLayer(new com.noirm.client.flow.StyleTrails.Layer<>(this)); // the flow styles' limb trails
        addLayer(new GoreMarksLayer<>(this)); // bruises, dirt, soot, cuts and blood
        addLayer(new GoreArmorLayer<>(this)); // and on worn clothes
        addLayer(new com.noirm.client.ink.BodyCoat<>(this)); // the Earth Spear's stone skin (docs/WAVE_CHAKRA_LOOKS.md)
        addLayer(new com.noirm.client.star.StarWearLayer<>(this)); // the star armour's hot rings, and its splinters (0.58.0)
        wear = new com.noirm.client.wear.WearLayer<>(this);
        addLayer(wear); // what stands off the body of the clothes (docs/WAVE_WARDROBE.md)
        addLayer(new com.noirm.client.wear.CarryLayer<>(this)); // weapons on the back and hips
        addLayer(new com.noirm.client.workout.LoadLayer<>(this)); // what they are lifting (docs/WAVE_TRAINING.md)
        addLayer(new DrapeLayer<>(this)); // capes, robe skirts, collars, hoods, hats in 3D (gear/Drapes)
        addLayer(new HairLayer<>(this)); // 3D hair from the look
        addLayer(new SageLayer<>(this)); // sage marks and eyes, the stone skin of petrification
        addLayer(new CellsLayer<>(this)); // Hashirama cells: wood grain creeping over the skin (docs/WAVE_DNA.md)
        addLayer(new ProstheticLayer<>(this)); // prosthetic arms (docs/WAVE_GENETICS.md G2 part 2)
        addLayer(new CurseMarkLayer<>(this)); // the Curse Mark spreading over the skin (docs/WAVE_OROCHIMARU.md)
        addLayer(new com.noirm.client.rinnegan.ArmsLayer<>(this)); // the Warriors' four other arms and two other faces (0.57.0)
        addLayer(new com.noirm.client.rinnegan.JetsLayer<>(this)); // and what carries them in the air (0.58.0)
        addLayer(new com.noirm.client.rinnegan.HoardLayer<>(this)); // what the Hungry path has eaten, as rings round the arms (0.57.0)
        addLayer(new com.noirm.client.eyes.HyugaLayer<>(this)); // lion heads on the fists, the Gentle Gates' veins (0.56.0)
        addLayer(new com.noirm.client.vfx.CloakLayer<>(this)); // the beast's chakra cloak, its scars, the seal (wave 4)
    }

    /** Character creation height (0.85-1.15x); the hitbox follows on both sides ({@code creator.CreatorEvents}). */
    @Override
    protected void scale(AbstractClientPlayer player, PoseStack poseStack, float partialTick) {
        super.scale(player, poseStack, partialTick);
        float height = PlayerSkins.renderHeight(player) * com.noirm.client.flow.MonsterSize.scale(player, partialTick);
        if (height != 1f) {
            poseStack.scale(height, height, height);
        }
    }

    /** The clock of the body: while the world stands still for somebody, their own goes on ({@code rinnegan/RinneOpening}). */
    @Override
    protected float getBob(AbstractClientPlayer player, float partialTick) {
        return com.noirm.client.rinnegan.RinneOpening.clock(player, super.getBob(player, partialTick));
    }

    /** The animation's {@code body} bone moves the whole character (lunges, spins, bob, lean). */
    @Override
    protected void setupRotations(AbstractClientPlayer player, PoseStack poseStack, float ageInTicks, float rotationYaw, float partialTicks) {
        float gym = com.noirm.client.workout.GymView.weight(player, partialTicks);
        if (gym > 0.5f && com.noirm.client.workout.GymView.swims(player) || !player.isInWater() && (com.noirm.client.DownedClient.isDowned(player) || HumanoidAnimator.lyingWeight(player) > 0f)) {
            // Down or carried: our posture lays the body down; vanilla's swim tilt (the prone pose) would double it.
            poseStack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180f - rotationYaw));
        } else {
            super.setupRotations(player, poseStack, ageInTicks, rotationYaw, partialTicks);
        }
        applyBody(HumanoidAnimator.bodyTransform(player, ageInTicks, player.walkAnimation.position(partialTicks),
                player.walkAnimation.speed(partialTicks)), poseStack, net.minecraft.util.Mth.lerp(gym, 1f, PlayerSkins.renderHeight(player)));
    }

    /** Offset, then roll / yaw / pitch around a point 0.7 blocks above the feet (as PlayerAnimator did). */
    static void applyBody(SkeletonPose body, PoseStack poseStack) {
        applyBody(body, poseStack, 1f);
    }

    /** {@code size}: how tall they are drawn, where the pose has to touch the ground (an exercise). */
    static void applyBody(SkeletonPose body, PoseStack poseStack, float size) {
        if (!body.isSet(Bone.BODY, SkeletonPose.RX) && !body.isSet(Bone.BODY, SkeletonPose.PX)
                && !body.isSet(Bone.BODY, SkeletonPose.PY) && !body.isSet(Bone.BODY, SkeletonPose.RZ)) {
            return;
        }
        poseStack.translate(body.get(Bone.BODY, SkeletonPose.PX) * size, (body.get(Bone.BODY, SkeletonPose.PY) + 0.7f) * size,
                body.get(Bone.BODY, SkeletonPose.PZ) * size);
        poseStack.mulPose(Axis.ZP.rotation(body.get(Bone.BODY, SkeletonPose.RZ)));
        poseStack.mulPose(Axis.YP.rotation(body.get(Bone.BODY, SkeletonPose.RY)));
        poseStack.mulPose(Axis.XP.rotation(body.get(Bone.BODY, SkeletonPose.RX)));
        poseStack.translate(0, -0.7f * size, 0);
    }

    /** Swaps our renderer in for every player drawn in the world (and in the inventory). */
    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
    public static final class Swap {
        private static NoirmPlayerRenderer wide;
        private static NoirmPlayerRenderer slim;
        private static boolean drawing;

        private Swap() {}

        @SubscribeEvent(priority = EventPriority.HIGH)
        public static void renderPlayer(RenderPlayerEvent.Pre event) {
            if (drawing || wide == null || event.getRenderer() instanceof NoirmPlayerRenderer
                    || !(event.getEntity() instanceof AbstractClientPlayer player)) {
                return;
            }
            NoirmPlayerRenderer renderer = "slim".equals(player.getModelName()) ? slim : wide;
            event.setCanceled(true);
            drawing = true;
            event.getPoseStack().pushPose();
            try {
                float partial = event.getPartialTick();
                event.getPoseStack().translate(0, com.noirm.client.rinnegan.RinneOpening.lift(player, partial), 0);
                renderer.render(player, Mth.lerp(partial, player.yRotO, player.getYRot()), partial,
                        event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight());
            } finally {
                event.getPoseStack().popPose();
                drawing = false;
            }
        }

        /** Our renderer for this player's skin type (null before the renderers are built). */
        public static NoirmPlayerRenderer rendererFor(AbstractClientPlayer player) {
            return "slim".equals(player.getModelName()) ? slim : wide;
        }

        static void create(EntityRendererProvider.Context context) {
            wide = new NoirmPlayerRenderer(context, false);
            slim = new NoirmPlayerRenderer(context, true);
        }
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class PlayerRendererSetup {
        private PlayerRendererSetup() {}

        @SubscribeEvent
        public static void addLayers(EntityRenderersEvent.AddLayers event) {
            Swap.create(event.getContext());
        }
    }
}
