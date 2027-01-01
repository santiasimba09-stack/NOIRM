package com.noirm.client.arts;

import com.noirm.network.PowerPackets;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/** One page of the {@link ArtsScreen}. */
abstract class Page {
    final ArtsScreen screen;

    Page(ArtsScreen screen) {
        this.screen = screen;
    }

    Font font() {
        return screen.font();
    }

    int width() {
        return screen.width;
    }

    int height() {
        return screen.height;
    }

    /** It is on the screen from now on: sets the stage. */
    abstract void shown();

    void hidden() {}

    void tick() {}

    /** Before the stage is drawn. */
    void before(PowerPackets.SyncPowers powers) {}

    abstract void draw(GuiGraphics g, PowerPackets.SyncPowers powers, int mouseX, int mouseY, float partial);

    /** A click on nothing. */
    boolean clicked(double mx, double my, int button) {
        return false;
    }

    void dropped(String what, double mx, double my) {}

    boolean scrolled(double mx, double my, double delta) {
        return false;
    }

    boolean key(int key) {
        return false;
    }

    boolean typed(char c) {
        return false;
    }
}
