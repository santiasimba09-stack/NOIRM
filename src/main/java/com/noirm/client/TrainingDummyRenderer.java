package com.noirm.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.client.workout.GymView;
import com.noirm.entity.TrainingDummy;
import com.noirm.entity.TrainingDummy.Stuff;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Draws what stands in a training yard (models: {@code tools/weapongen/posts.py}): it shakes when hit, the puppet turns round, the log swings at who trains under it. */
public class TrainingDummyRenderer extends EntityRenderer<TrainingDummy> {
    private static final ItemStack ANY = new ItemStack(Items.STONE);

    public TrainingDummyRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.4f;
    }

    @Override
    public void render(TrainingDummy e, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        Stuff stuff = e.stuff();
        shadowRadius = stuff == Stuff.LOG ? 0f : 0.4f;
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, e.yRotO, e.getYRot())));
        float hurt = e.hurtTime > 0 ? Math.min(10f, e.hurtTime) - partial : 0f;
        float shake = hurt > 0f ? Mth.sin(hurt * 1.4f) * hurt : 0f, give = switch (stuff) {
            case STRAW, TARGET -> 0.9f;
            case WOOD, MAN, PUPPET -> 0.22f;
            default -> 0.05f;
        };
        if (stuff != Stuff.LOG) {
            stack.mulPose(Axis.XP.rotationDegrees(-shake * give));
        }
        switch (stuff) {
            case PUPPET -> {
                part(stack, buffers, light, "post_puppet_foot");
                stack.mulPose(Axis.YP.rotationDegrees(Mth.lerp(partial, e.turnBefore, e.turn)));
                part(stack, buffers, light, "post_puppet");
            }
            case LOG -> {
                if (logs(e) > 1) { // five beams like the spokes of a wheel, five logs held up by their ropes
                    for (int i = 0; i < 5; i++) {
                        stack.pushPose();
                        stack.mulPose(Axis.YP.rotationDegrees(i * 36f));
                        stack.translate(0, i * 0.9 / 16.0, 0);
                        part(stack, buffers, light, "post_log_frame");
                        stack.translate(0, 44.0 / 16.0, 0);
                        stack.mulPose(Axis.ZP.rotationDegrees(com.noirm.client.workout.GymPlay.log(i, partial)));
                        stack.mulPose(Axis.YP.rotationDegrees(90f));
                        part(stack, buffers, light, "post_log");
                        stack.popPose();
                    }
                    break;
                }
                part(stack, buffers, light, "post_log_frame");
                stack.translate(0, 44.0 / 16.0, 0);
                stack.mulPose(Axis.ZP.rotationDegrees(swing(e, partial)));
                stack.mulPose(Axis.YP.rotationDegrees(90f)); // its end comes at them
                part(stack, buffers, light, "post_log");
            }
            default -> part(stack, buffers, light, "post_" + stuff.key());
        }
        stack.popPose();
        super.render(e, yaw, partial, stack, buffers, light);
    }

    /** How many logs swing here: five when somebody good enough stands among them. */
    private static int logs(TrainingDummy e) {
        for (LivingEntity who : e.level().getEntitiesOfClass(LivingEntity.class, e.getBoundingBox().inflate(0.6), w -> w != e)) {
            GymView.Shown s = GymView.of(who);
            if (s != null && s.exercise.id().equals("dodge") && !s.leaving()) {
                return s.logs;
            }
        }
        return 1;
    }

    /** Through the place where they stand, from side to side in time with their steps; still when nobody is there. */
    private static float swing(TrainingDummy e, float partial) {
        for (LivingEntity who : e.level().getEntitiesOfClass(LivingEntity.class, e.getBoundingBox().inflate(1.4), w -> w != e)) {
            GymView.Shown s = GymView.of(who);
            if (s != null && s.exercise.id().equals("dodge")) {
                return Mth.cos(s.phase(partial) * Mth.TWO_PI) * 52f; // through the middle while they lean away
            }
        }
        return Mth.sin((e.tickCount + partial) * 0.05f) * 2f;
    }

    private static void part(PoseStack stack, MultiBufferSource buffers, int light, String model) {
        Minecraft mc = Minecraft.getInstance();
        mc.getItemRenderer().render(ANY, ItemDisplayContext.NONE, false, stack, buffers, light, OverlayTexture.NO_OVERLAY, mc.getModelManager().getModel(Noirm.id("item/3d/" + model)));
    }

    @Override
    public ResourceLocation getTextureLocation(TrainingDummy dummy) {
        return Noirm.id("textures/item/3d/post_" + dummy.stuff().key() + ".png");
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class PostModelRegistration {
        private PostModelRegistration() {}

        @SubscribeEvent
        public static void registerPostModels(ModelEvent.RegisterAdditional event) {
            for (String s : new String[] {"straw", "wood", "stone", "iron", "man", "puppet_foot", "puppet", "log_frame", "log", "target", "flag"}) {
                event.register(Noirm.id("item/3d/post_" + s));
            }
        }
    }
}
