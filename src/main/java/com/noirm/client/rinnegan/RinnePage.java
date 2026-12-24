package com.noirm.client.rinnegan;

import net.minecraft.client.gui.GuiGraphics;

/** One page of the {@link RinneScreen}. */
interface RinnePage {
    void render(RinneScreen screen, GuiGraphics g, int x, int y, int w, int h, int mx, int my, float time);

    default void scroll(double mx, double my, double delta) {}
}
