package com.noirm.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.client.anim.HumanoidAnimator;
import com.noirm.client.anim.SkeletonPose;
import com.noirm.client.anim.SkeletonPose.Bone;
import com.noirm.entity.SparringNinja;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

/**
 * Draws the sparring ninja with a jointed player-skin model ({@link BendyModel}: elbows,
 * knees and a waist) that plays the very same keyframe animations as the player
 * ({@link HumanoidAnimator}): the style's stance in a fight, each move's animation at the server's
 * timing, rolls on dodges, a guard and a hit flinch, all cross-faded.
 * Its skin is built from its look ({@link NinjaSkins}), with any worn gear on top.
 */
public class SparringNinjaRenderer extends HumanoidMobRenderer<SparringNinja, PlayerModel<SparringNinja>> {
    /** One of vanilla's default player skins. */
    private static final ResourceLocation TEXTURE = Noirm.vanillaId("textures/entity/player/wide/kai.png");

    public SparringNinjaRenderer(EntityRendererProvider.Context context) {
        super(context, new BendyModel<>(), 0.5f);
        addLayer(new com.noirm.client.rinnegan.SixLayer<>(this, true)); // the ash-grey skin of the six, under everything (0.58.0)
        addLayer(new SharinganEyesLayer<>(this)); // the living face, and the eyes that glow in it
        addLayer(new com.noirm.client.flow.StyleTrails.Layer<>(this)); // the flow styles' limb trails
        addLayer(new GoreMarksLayer<>(this)); // bruises, dirt, soot and cuts
        // What their leader dresses them in.
        addLayer(new net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer<>(this,
                new BendyArmorModel<>(0.5f), new BendyArmorModel<>(1.0f), // bends with the body
                context.getModelManager()));
        addLayer(new GoreArmorLayer<>(this)); // dirt, soot, cuts and blood on their clothes
        addLayer(new com.noirm.client.ink.BodyCoat<>(this)); // the Earth Spear's stone skin (docs/WAVE_CHAKRA_LOOKS.md)
        addLayer(new com.noirm.client.star.StarWearLayer<>(this)); // the star armour's hot rings, and its splinters (0.58.0)
        addLayer(new com.noirm.client.wear.SkinLayer<>(this, true)); // the clothes that lie on the skin (docs/WAVE_WARDROBE.md)
        addLayer(new com.noirm.client.wear.WearLayer<>(this)); // and what stands off the body
        layers.removeIf(layer -> layer.getClass() == net.minecraft.client.renderer.entity.layers.ItemInHandLayer.class);
        addLayer(new com.noirm.client.wear.Drawing.HandLayer<>(this, context.getItemInHandRenderer())); // (a weapon is in the hand only once it is drawn)
        addLayer(new com.noirm.client.wear.CarryLayer<>(this)); // weapons on the back and hips
        addLayer(new com.noirm.client.workout.LoadLayer<>(this)); // what they are lifting (docs/WAVE_TRAINING.md)
        addLayer(new DrapeLayer<>(this)); // capes, robe skirts, collars, hoods, hats in 3D (gear/Drapes)
        addLayer(new HairLayer<>(this)); // 3D hair from their look
        addLayer(new com.noirm.client.rinnegan.SixLayer<>(this, false)); // and the black rods that hold them up
        addLayer(new com.noirm.client.rinnegan.ArmsLayer<>(this)); // the Warriors' four other arms and two other faces (0.57.0)
        addLayer(new com.noirm.client.rinnegan.JetsLayer<>(this)); // and what carries them in the air (0.58.0)
        addLayer(new com.noirm.client.rinnegan.HoardLayer<>(this)); // what the Hungry path has eaten, as rings round the arms (0.57.0)
        addLayer(new com.noirm.client.eyes.HyugaLayer<>(this)); // lion heads on the fists, the Gentle Gates' veins (0.56.0)
        addLayer(new com.noirm.client.vfx.CloakLayer<>(this)); // a jinchūriki's chakra cloak, the seal (wave 4)
    }

    /**
     * A figure in someone's mind is drawn in its form's look over rippling water (client/mind/MindFigures); someone
     * remembered in a dream as they were, with ink running off them (client/science/DreamInk).
     */
    @Override
    public void render(SparringNinja ninja, float yaw, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light) {
        if (ninja.mindForm() > 0) {
            com.noirm.client.mind.MindFigures.ripple(ninja, partialTick, poseStack, buffers);
            super.render(ninja, yaw, partialTick, poseStack,
                    com.noirm.client.mind.MindFigures.buffers(buffers, ninja, com.noirm.client.mind.MindFigures.texture(ninja)), LightTexture.FULL_BRIGHT);
            return;
        }
        if (ninja.isSimCopy()) {
            com.noirm.client.science.DreamInk.trails(ninja);
        }
        com.noirm.client.speed.Mould.render(this, ninja, partialTick, poseStack, buffers, light, to -> super.render(ninja, yaw, partialTick, poseStack, to, light));
    }

    @Override
    public ResourceLocation getTextureLocation(SparringNinja ninja) {
        ResourceLocation mind = ninja.mindForm() > 0 ? com.noirm.client.mind.MindFigures.texture(ninja) : null;
        if (mind != null) {
            return mind; // the dark self wears your skin
        }
        String look = com.noirm.entity.NinjaLook.drawn(ninja);
        return look.isEmpty() ? TEXTURE : NinjaSkins.texture(look); // built from their look key
    }

    /** Garou's Monster Mode draws him bigger (client/flow/MonsterSize). */
    @Override
    protected void scale(SparringNinja ninja, PoseStack poseStack, float partialTick) {
        super.scale(ninja, poseStack, partialTick);
        float size = com.noirm.client.flow.MonsterSize.scale(ninja, partialTick);
        if (size != 1f) {
            poseStack.scale(size, size, size);
        }
    }

    /**
     * The animation's {@code body} bone moves the whole character, exactly like PlayerAnimator does
     * for players: offset, then roll / yaw / pitch around a point 0.7 blocks above the feet.
     */
    @Override
    protected void setupRotations(SparringNinja ninja, PoseStack poseStack, float ageInTicks, float rotationYaw, float partialTicks) {
        super.setupRotations(ninja, poseStack, ageInTicks, rotationYaw, partialTicks);
        NoirmPlayerRenderer.applyBody(HumanoidAnimator.bodyTransform(ninja, ageInTicks, ninja.walkAnimation.position(partialTicks),
                ninja.walkAnimation.speed(partialTicks)), poseStack, bodySize(ninja, partialTicks));
    }

    /** How tall they are drawn, where a pose has to touch the ground (an exercise). */
    protected float bodySize(SparringNinja ninja, float partialTick) {
        return 1f;
    }
}
