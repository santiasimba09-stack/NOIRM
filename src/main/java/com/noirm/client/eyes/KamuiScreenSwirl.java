package com.noirm.client.eyes;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.dojutsu.kamui.KamuiVortex;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * What the right eye's flash looks like from inside, in first person: the world vortex would sit on the camera and
 * fill the screen with a dark disc, so {@link KamuiVortexRenderer} skips it there and this draws a swirl round the
 * edges of the screen instead (three rims of the vortex texture turning against each other), closing in and back
 * out while the middle of the view stays clear. A phased wall pass
 * ({@link KamuiTwist#start}) gives a lighter one.
 */
public final class KamuiScreenSwirl {
    /** The vortex's rim at 512 px: it's stretched across the whole screen, where the 64 px one would show its pixels. */
    private static final ResourceLocation RING = Noirm.id("textures/entity/kamui_vortex_ring_screen.png");
    private static final int RING_SIZE = 512;

    private KamuiScreenSwirl() {}

    static void render(ForgeGui gui, GuiGraphics graphics, float partial, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.options.getCameraType().isFirstPerson() || mc.getCameraEntity() != mc.player) {
            return;
        }
        float strength = 0f;
        KamuiVortex vortex = KamuiTwist.vortexOn(mc.player);
        if (vortex != null && vortex.mode() == 3) {
            strength = vortex.flashWave(partial);
        }
        strength = Math.max(strength, 0.6f * KamuiTwist.localWave(mc.player, partial));
        if (strength <= 0.02f) {
            return;
        }
        float t = mc.player.tickCount + partial;
        float cx = width / 2f;
        float cy = height / 2f;
        // The rim texture's ripple sits at 70-85% of its radius with a clear middle; sized so the ripples close in
        // from the screen corners to its sides as the flash peaks, and never reach the middle of the view.
        float diagonal = (float) Math.hypot(width, height);
        float size = diagonal * (1.6f - 0.45f * strength);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        layer(graphics, RING, cx, cy, size * 1.25f, -t * 9f, 0.62f, 0.64f, 0.72f, 0.45f * strength); // pale outer arm
        layer(graphics, RING, cx, cy, size, t * 6f, 0.10f, 0.10f, 0.14f, 0.9f * strength);            // the dark rim
        layer(graphics, RING, cx, cy, size * 0.9f, -t * 14f, 0.05f, 0.04f, 0.08f, 0.6f * strength);   // inner, faster
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static void layer(GuiGraphics graphics, ResourceLocation texture, float cx, float cy, float size, float degrees,
                              float r, float g, float b, float a) {
        int s = Mth.ceil(size);
        graphics.pose().pushPose();
        graphics.pose().translate(cx, cy, 0);
        graphics.pose().mulPose(Axis.ZP.rotationDegrees(degrees));
        RenderSystem.setShaderColor(r, g, b, Mth.clamp(a, 0f, 1f));
        graphics.blit(texture, -s / 2, -s / 2, s, s, 0f, 0f, RING_SIZE, RING_SIZE, RING_SIZE, RING_SIZE);
        graphics.pose().popPose();
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class KamuiSwirlRegistration {
        private KamuiSwirlRegistration() {}

        @SubscribeEvent
        public static void registerKamuiSwirl(RegisterGuiOverlaysEvent event) {
            event.registerBelowAll("kamui_swirl", KamuiScreenSwirl::render);
        }
    }
}
