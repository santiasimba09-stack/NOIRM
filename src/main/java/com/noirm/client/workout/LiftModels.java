package com.noirm.client.workout;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.workout.Lift;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Draws the stones, logs and bars ({@link Lift}) with their kilos painted on. */
public final class LiftModels {
    private static final ItemStack ANY = new ItemStack(Items.STONE);

    private LiftModels() {}

    /** Around the place where hands hold it, y up, at the size those kilos make it. */
    public static void draw(PoseStack stack, MultiBufferSource buffers, int light, Lift lift, float size, float kilos) {
        BakedModel model = Minecraft.getInstance().getModelManager().getModel(Noirm.id("item/3d/" + lift.model()));
        stack.pushPose();
        stack.scale(size, size, size);
        Minecraft.getInstance().getItemRenderer().render(ANY, ItemDisplayContext.NONE, false, stack, buffers, light, OverlayTexture.NO_OVERLAY, model);
        stack.popPose();
        if (kilos > 0f) {
            String text = kilos(kilos);
            Font font = Minecraft.getInstance().font;
            for (int side = 0; side < 2; side++) { // front and back
                stack.pushPose();
                stack.mulPose(Axis.YP.rotationDegrees(side * 180f));
                stack.translate(0, 0.02f * size, (lift.front() * size + 0.35f) / 16f);
                float k = 0.0105f * Mth.clamp(size, 0.8f, 2.2f);
                stack.scale(k, -k, k);
                font.drawInBatch(text, -font.width(text) / 2f, 0f, 0xFFF1EADB, false, stack.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, light);
                stack.popPose();
            }
        }
    }

    public static String kilos(float kilos) {
        return kilos >= 1000f ? String.format(java.util.Locale.ROOT, kilos >= 10000f ? "%.0f t" : "%.1f t", kilos / 1000f) : Math.round(kilos) + " kg";
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class LiftModelRegistration {
        private LiftModelRegistration() {}

        @SubscribeEvent
        public static void registerLiftModels(ModelEvent.RegisterAdditional event) {
            Lift.all().values().forEach(l -> event.register(Noirm.id("item/3d/" + l.model())));
        }
    }
}
