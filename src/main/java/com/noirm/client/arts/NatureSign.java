package com.noirm.client.arts;

import com.mojang.blaze3d.systems.RenderSystem;
import com.noirm.Noirm;
import com.noirm.clan.Nature;
import com.noirm.client.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

import java.util.EnumMap;
import java.util.Map;

/** The small picture of a nature ({@code textures/gui/nature/<name>.png}, 32 pixels, made on the stage like the jutsu's), or its sign while there is none. */
public final class NatureSign {
    private static final Map<Nature, Boolean> THERE = new EnumMap<>(Nature.class);

    private NatureSign() {}

    public static void forget() {
        THERE.clear();
    }

    /** {@code nature} null: {@code otherwise} is written. */
    public static void draw(GuiGraphics g, Font font, Nature nature, String otherwise, int x, int y, int size, float light) {
        if (nature != null) {
            ResourceLocation at = Noirm.id("textures/gui/nature/" + nature.getSerializedName() + ".png");
            if (THERE.computeIfAbsent(nature, n -> Minecraft.getInstance().getResourceManager().getResource(at).isPresent())) {
                RenderSystem.enableBlend();
                RenderSystem.setShaderColor(light, light, light, 1);
                g.blit(at, x, y, size, size, 0, 0, 32, 32, 32, 32);
                RenderSystem.setShaderColor(1, 1, 1, 1);
                return;
            }
        }
        String sign = nature == null ? otherwise : nature.kanji();
        int color = nature == null ? 0xFFE8DCC8 : 0xFF000000 | nature.color();
        g.drawString(font, sign, x + (size - font.width(sign)) / 2 + 1, y + (size - 8) / 2, Theme.mix(0xFF000000, color, light), false);
    }
}
