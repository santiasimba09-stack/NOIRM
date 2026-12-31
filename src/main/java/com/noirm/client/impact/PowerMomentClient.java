package com.noirm.client.impact;

import com.noirm.Noirm;
import com.noirm.client.ClientCombat;
import com.noirm.client.run.WorldTableSkin;
import com.noirm.impact.FeelSettings;
import com.noirm.impact.ImpactPackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Power moments on the client (docs/WAVE_UNIQUE_RUNS.md wave 2): the view punches outward, the camera shakes (never
 * for the Gates), the sky turns for the big forms (red: the beast's cloak from two tails and the curse mark's second
 * stage; gold: Sage Mode), the edges of the screen close in for a few slow frames, and the first time a character
 * takes a form its name is inked across the screen with an impact frame. Letting a form go: steam off the body.
 * {@code powerMoments}: FULL, SHORT (no title card or slow frames, shorter sky) or OFF (only the steam).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class PowerMomentClient {
    public static final int TITLE_TICKS = 70, SKY_TICKS = 110, SKY_TICKS_SHORT = 45, VIGNETTE_TICKS = 16, STEAM_TICKS = 40;

    private record Steam(int entity, long until) {}

    private static final List<Steam> STEAM = new ArrayList<>();
    private static float fovPunch;
    private static int skyColour, skyTicks, skyTotal;
    private static int vignetteTicks, vignetteColour;
    private static int titleTicks;
    private static Component title = Component.empty();
    private static int titleColour;

    private PowerMomentClient() {}

    public static void moment(ImpactPackets.Moment m) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        Entity entity = mc.level.getEntity(m.entity());
        if (m.exhale()) {
            if (entity != null) {
                STEAM.add(new Steam(entity.getId(), mc.level.getGameTime() + STEAM_TICKS));
            }
            return;
        }
        FeelSettings.Moments mode = FeelSettings.moments();
        if (mode == FeelSettings.Moments.OFF) {
            return;
        }
        boolean me = m.entity() == mc.player.getId();
        double d = entity == null ? 0 : entity.distanceTo(mc.player);
        float near = me ? 1f : (float) Mth.clamp(1 - d / 32, 0, 1);
        float scale = mode == FeelSettings.Moments.SHORT ? 0.6f : 1f;
        float beside = me ? 1f : (float) Mth.clamp(1 - d / 12, 0, 1); // somebody else's moment moves your view only from close by
        fovPunch = Math.max(fovPunch, beside * scale);
        if (m.shake() && beside > 0.2f) {
            ClientCombat.addShake((me ? 0.7f : 0.45f) * beside * scale);
        }
        if (m.sky() != 0 && FeelSettings.flashes()) {
            skyColour = m.sky();
            skyTotal = mode == FeelSettings.Moments.SHORT ? SKY_TICKS_SHORT : SKY_TICKS;
            skyTicks = skyTotal;
        }
        if (me && mode == FeelSettings.Moments.FULL) {
            vignetteTicks = VIGNETTE_TICKS;
            vignetteColour = m.colour();
            if (m.first()) {
                titleTicks = TITLE_TICKS;
                title = Component.translatable("moment.noirm." + m.form());
                titleColour = m.colour();
                Vec3 chest = entity == null ? mc.player.position() : entity.position().add(0, entity.getBbHeight() * 0.6, 0);
                ImpactFrame.trigger(chest, m.colour());
            }
        }
    }

    static void tick(Minecraft mc) {
        fovPunch = fovPunch < 0.01f ? 0f : fovPunch * 0.8f;
        if (skyTicks > 0) {
            skyTicks--;
        }
        if (vignetteTicks > 0) {
            vignetteTicks--;
        }
        if (titleTicks > 0) {
            titleTicks--;
        }
        if (mc.level == null) {
            STEAM.clear();
            return;
        }
        long now = mc.level.getGameTime();
        for (Iterator<Steam> it = STEAM.iterator(); it.hasNext(); ) {
            Steam s = it.next();
            Entity e = mc.level.getEntity(s.entity());
            if (e == null || now >= s.until()) {
                it.remove();
                continue;
            }
            float left = (s.until() - now) / (float) STEAM_TICKS;
            for (int i = 0; i < 2 + Math.round(3 * left); i++) {
                double ox = (mc.level.random.nextDouble() - 0.5) * e.getBbWidth() * 1.4;
                double oz = (mc.level.random.nextDouble() - 0.5) * e.getBbWidth() * 1.4;
                double oy = e.getBbHeight() * (0.3 + 0.7 * mc.level.random.nextDouble());
                mc.level.addParticle(com.noirm.vfx.Vfx.smoke(0xE8E8E8, 0.35f + 0.3f * left, 24), e.getX() + ox, e.getY() + oy, e.getZ() + oz,
                        0, 0.05 + 0.04 * left, 0);
            }
        }
    }

    /** The sky tint's strength now (0–1): in fast, held, out slow. */
    public static float sky() {
        if (skyTicks <= 0 || skyTotal <= 0) {
            return 0f;
        }
        float u = 1f - skyTicks / (float) skyTotal;
        return u < 0.1f ? u / 0.1f : u > 0.6f ? 1f - (u - 0.6f) / 0.4f : 1f;
    }

    @SubscribeEvent
    public static void fov(ViewportEvent.ComputeFov event) {
        if (fovPunch > 0f) {
            event.setFOV(event.getFOV() * (1.0 + 0.14 * fovPunch));
        }
    }

    @SubscribeEvent
    public static void fog(ViewportEvent.ComputeFogColor event) {
        float s = sky();
        if (s <= 0f) {
            return;
        }
        float k = s * 0.65f;
        event.setRed(Mth.lerp(k, event.getRed(), ((skyColour >> 16) & 0xFF) / 255f));
        event.setGreen(Mth.lerp(k, event.getGreen(), ((skyColour >> 8) & 0xFF) / 255f));
        event.setBlue(Mth.lerp(k, event.getBlue(), (skyColour & 0xFF) / 255f));
    }

    /** The HUD layer: the sky's wash from the top, the slow-frame vignette, the title card. */
    static void render(ForgeGui gui, GuiGraphics g, float partialTick, int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        float s = sky();
        if (s > 0f) {
            int a = Math.round(s * 110);
            g.fillGradient(0, 0, w, h, a << 24 | skyColour & 0xFFFFFF, (a / 3) << 24 | skyColour & 0xFFFFFF);
        }
        if (vignetteTicks > 0) {
            float v = (vignetteTicks - partialTick) / VIGNETTE_TICKS;
            int a = Math.round(Mth.clamp(v, 0, 1) * 200);
            int edge = Math.max(8, Math.round(Math.min(w, h) * 0.16f * v));
            int dark = a << 24 | (vignetteColour >> 2) & 0x3F3F3F;
            g.fillGradient(0, 0, w, edge, dark, 0);
            g.fillGradient(0, h - edge, w, h, 0, dark);
        }
        if (titleTicks > 0 && !mc.options.hideGui) {
            title(g, mc.font, w, h, (titleTicks - partialTick) / TITLE_TICKS);
        }
    }

    private static void title(GuiGraphics g, Font font, int w, int h, float left) {
        float u = 1f - left;
        float alpha = u < 0.08f ? u / 0.08f : left < 0.25f ? left / 0.25f : 1f;
        float slam = u < 0.06f ? 1f + (0.06f - u) * 12f : 1f; // lands big, then settles
        int y = Math.round(h * 0.34f);
        int lineW = Math.round(w * 0.62f);
        WorldTableSkin.brushLine(g, (w - lineW) / 2, y - 14, lineW, 34, 0x0A0A0A, alpha * 0.85f);
        WorldTableSkin.brushLine(g, (w - lineW) / 2 + 6, y + 14, lineW - 12, 6, titleColour, alpha);
        float scale = 2.4f * slam;
        int tw = font.width(title);
        g.pose().pushPose();
        g.pose().translate(w / 2f - tw * scale / 2f, y - 4 * scale + 3, 0);
        g.pose().scale(scale, scale, 1f);
        g.drawString(font, title, 0, 0, Math.round(alpha * 255) << 24 | 0xF4EEDD, false);
        g.pose().popPose();
        WorldTableSkin.hanko(g, font, (w + lineW) / 2 - 30, y - 22, 26, "力", true, 0xB0201A, alpha); // 力, power
    }

    /** Clears every effect (leaving a world). */
    static void reset() {
        STEAM.clear();
        fovPunch = 0f;
        skyTicks = 0;
        vignetteTicks = 0;
        titleTicks = 0;
    }
}
