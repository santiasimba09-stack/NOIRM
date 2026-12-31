package com.noirm.client.jutsu;

import com.mojang.blaze3d.systems.RenderSystem;
import com.noirm.Noirm;
import com.noirm.clan.Nature;
import com.noirm.client.ClientJutsuCatalog;
import com.noirm.client.ui.Theme;
import com.noirm.network.JutsuCatalogPacket;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * A jutsu's own little picture, for the quick bar, the wheel and the J screen. The pictures are taken from the real effects
 * ({@code tools/jutsu/README.md}); one without a picture shows its nature's character.
 */
public final class JutsuIcon {
    private static final Map<ResourceLocation, ResourceLocation> PICTURES = new HashMap<>();
    private static final ResourceLocation NONE = Noirm.id("none");
    public static final int PIXELS = 64;

    private JutsuIcon() {}

    /** Forget what was found (resources reloaded). */
    public static void forget() {
        PICTURES.clear();
    }

    private static ResourceLocation picture(ResourceLocation id) {
        return PICTURES.computeIfAbsent(id, i -> {
            ResourceLocation at = new ResourceLocation(i.getNamespace(), "textures/gui/jutsu/" + i.getPath() + ".png");
            return Minecraft.getInstance().getResourceManager().getResource(at).isPresent() ? at : NONE;
        });
    }

    /** The colour of its nature; none: bone. */
    public static int color(ResourceLocation id) {
        JutsuCatalogPacket.Entry e = id == null ? null : ClientJutsuCatalog.get(id.toString());
        return e == null || e.nature() < 0 ? 0xFFD8CDB8 : 0xFF000000 | Nature.values()[e.nature()].color();
    }

    /** {@code light} 0-1: how bright (a resting or unknown jutsu is dark). */
    public static void draw(GuiGraphics g, ResourceLocation id, float x, float y, float size, float light, float alpha) {
        if (id == null || alpha <= 0.02f) {
            return;
        }
        ResourceLocation tex = picture(id);
        int color = color(id);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        if (tex == NONE) {
            JutsuCatalogPacket.Entry e = ClientJutsuCatalog.get(id.toString());
            String sign = e == null || e.nature() < 0 ? "忍" : Nature.values()[e.nature()].kanji();
            float s = size / 14f;
            g.pose().translate(size / 2, size / 2, 0);
            g.pose().scale(s, s, 1);
            var font = Minecraft.getInstance().font;
            g.drawString(font, sign, -font.width(sign) / 2, -4, Theme.fade(Theme.mix(0xFF000000, color, 0.35f + 0.65f * light), alpha), false);
        } else {
            RenderSystem.enableBlend();
            RenderSystem.setShaderColor(light, light, light, alpha);
            float s = size / PIXELS;
            g.pose().scale(s, s, 1);
            g.blit(tex, 0, 0, 0, 0, PIXELS, PIXELS, PIXELS, PIXELS);
            RenderSystem.setShaderColor(1, 1, 1, 1);
        }
        g.pose().popPose();
    }

    /**
     * A tile: the dark back, the picture, a rim of its nature's colour, and how much of its rest is left ({@code rest} 0-1) as a shade that sinks away.
     */
    public static void tile(GuiGraphics g, ResourceLocation id, int x, int y, int size, float rest, float light, float glow, float alpha) {
        int color = id == null ? Theme.IRON : color(id);
        com.noirm.client.ui.Ui.roundRect(g, x, y, size, size, Theme.alpha(0xFF0C0A0D, 0.78f * alpha));
        if (id != null) {
            g.fillGradient(x + 1, y + size / 3, x + size - 1, y + size - 1, 0, Theme.alpha(color, 0.30f * alpha * light));
            draw(g, id, x + 1, y + 1, size - 2, rest > 0 ? 0.45f * light : light, alpha);
            if (rest > 0) {
                int h = Mth.ceil((size - 2) * Math.min(1, rest));
                g.fill(x + 1, y + 1, x + size - 1, y + 1 + h, Theme.alpha(0xFF000000, 0.55f * alpha));
            }
        }
        int rim = Theme.mix(Theme.mix(0xFF000000, color, id == null ? 0.35f : rest > 0 ? 0.4f : 0.8f), 0xFFFFFFFF, glow * 0.6f);
        rim(g, x, y, size, Theme.alpha(rim, alpha * (id == null ? 0.5f : 1f)));
        if (glow > 0.02f) {
            rim(g, x - 1, y - 1, size + 2, Theme.alpha(rim, alpha * glow));
        }
    }

    private static void rim(GuiGraphics g, int x, int y, int s, int c) {
        g.fill(x + 1, y, x + s - 1, y + 1, c);
        g.fill(x + 1, y + s - 1, x + s - 1, y + s, c);
        g.fill(x, y + 1, x + 1, y + s - 1, c);
        g.fill(x + s - 1, y + 1, x + s, y + s - 1, c);
    }
}
