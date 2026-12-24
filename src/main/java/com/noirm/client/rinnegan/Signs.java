package com.noirm.client.rinnegan;

import com.mojang.blaze3d.systems.RenderSystem;
import com.noirm.Noirm;
import com.noirm.rinnegan.RinnePath;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** The brush signs of the paths and what they do ({@code tools/eyegen/gen_signs.py}), white: whoever draws one gives it its colour. */
public final class Signs {
    private static final ResourceLocation SHEET = new ResourceLocation(Noirm.MOD_ID, "textures/gui/eyes/signs.png");
    public static final int SHADOWS = 7, STAR = 8, TRADE = 9, DOOR = 10, PUSH = 11, GREAT = 12, PULL = 13, MOON = 14, ARMS = 15, BEAM = 16, CALL = 17, EYE = 18,
            DRINK = 19, GIVE = 20, READ = 21, SOUL = 22, JUDGED = 23, WARM = 24, RODS = 25, SIX = 26, WAKE = 27, COLOSSUS = 28, FLIGHT = 29, STAYS = 30, WHEEL = 31;
    /** For each path: what its two powers show, tapped and held. */
    private static final int[][] POWERS = {{PUSH, GREAT, PULL, MOON}, {ARMS, ARMS, BEAM, BEAM}, {CALL, CALL, EYE, STAYS}, {DRINK, DRINK, GIVE, GIVE},
            {READ, READ, SOUL, SOUL}, {JUDGED, JUDGED, WARM, WARM}, {RODS, SIX, WAKE, COLOSSUS}};

    private Signs() {}

    public static int of(RinnePath path) {
        return path.ordinal();
    }

    /** {@code which}: 0 the first power, 1 the second; {@code held}: what comes of holding it. */
    public static int of(RinnePath path, int which, boolean held) {
        return POWERS[path.ordinal()][which * 2 + (held ? 1 : 0)];
    }

    /** Draws {@code sign} round ({@code cx}, {@code cy}), {@code size} pixels wide. */
    public static void draw(GuiGraphics g, int sign, float cx, float cy, float size, int color, float alpha) {
        if (alpha <= 0.02f) {
            return;
        }
        g.flush();
        g.pose().pushPose();
        g.pose().translate(cx - size / 2f, cy - size / 2f, 0);
        g.pose().scale(size / 128f, size / 128f, 1f);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.setColor((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, alpha);
        g.blit(SHEET, 0, 0, sign % 8 * 128, sign / 8 * 128, 128, 128, 1024, 512);
        g.setColor(1f, 1f, 1f, 1f);
        g.pose().popPose();
    }
}
