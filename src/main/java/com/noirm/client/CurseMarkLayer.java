package com.noirm.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.noirm.Noirm;
import com.noirm.orochimaru.OrochimaruRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The Curse Mark on the skin (docs/WAVE_OROCHIMARU.md): while level 1 is active the black flame marks spread from the
 * neck over the first second ({@code textures/entity/curse/curse_mark_1.png}); level 2 turns the skin ash-grey with
 * marks everywhere ({@code curse_mark_2.png}). Both by {@code tools/skingen/gen_curse_marks.py}. Drawn from the mob
 * effects, which reach the marked player's own client (no packet). The takeover tints the screen a pulsing dark red.
 */
public class CurseMarkLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    private static final RenderType MARK_1 = RenderType.entityTranslucent(Noirm.id("textures/entity/curse/curse_mark_1.png"));
    private static final RenderType MARK_2 = RenderType.entityTranslucent(Noirm.id("textures/entity/curse/curse_mark_2.png"));

    public CurseMarkLayer(RenderLayerParent<T, M> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbSwingAmount,
                       float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (entity.isInvisible() || !OrochimaruRegistry.CURSE_MARK_1.isPresent()) {
            return;
        }
        MobEffectInstance l2 = entity.getEffect(OrochimaruRegistry.CURSE_MARK_2.get());
        MobEffectInstance l1 = entity.getEffect(OrochimaruRegistry.CURSE_MARK_1.get());
        MobEffectInstance takeover = entity.getEffect(OrochimaruRegistry.CURSE_TAKEOVER.get());
        MobEffectInstance fever = entity.getEffect(OrochimaruRegistry.MARK_FEVER.get());
        int overlay = LivingEntityRenderer.getOverlayCoords(entity, 0f);
        M model = getParentModel();
        if (l2 != null) {
            model.renderToBuffer(poseStack, buffers.getBuffer(MARK_2), light, overlay, 1f, 1f, 1f, 1f);
        } else if (l1 != null || takeover != null || fever != null) {
            float alpha = 1f;
            if (fever != null) {
                alpha = 0.35f + 0.35f * Mth.sin(ageInTicks * 0.3f); // the marks crawl and fade with the fever's pulse
            } else if (l1 != null) {
                alpha = 1f;
            }
            model.renderToBuffer(poseStack, buffers.getBuffer(MARK_1), light, overlay, 1f, 1f, 1f, Math.max(0.05f, alpha));
        }
    }

    /** The takeover's tint over the screen. */
    public static void renderTint(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !OrochimaruRegistry.CURSE_TAKEOVER.isPresent()) {
            return;
        }
        if (mc.player.hasEffect(OrochimaruRegistry.CURSE_TAKEOVER.get())) {
            float pulse = 0.28f + 0.12f * Mth.sin((mc.player.tickCount + partialTick) * 0.5f);
            g.fill(0, 0, width, height, ((int) (pulse * 255) << 24) | 0x3A0010);
        } else if (mc.player.hasEffect(OrochimaruRegistry.MARK_FEVER.get())) {
            float pulse = 0.12f + 0.08f * Mth.sin((mc.player.tickCount + partialTick) * 0.21f);
            g.fill(0, 0, width, height, ((int) (pulse * 255) << 24) | 0x1A0820);
        }
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class CurseTintRegistration {
        private CurseTintRegistration() {}

        @SubscribeEvent
        public static void registerCurseTint(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("curse_takeover", CurseMarkLayer::renderTint);
        }
    }
}
