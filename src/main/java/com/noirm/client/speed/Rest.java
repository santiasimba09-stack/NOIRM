package com.noirm.client.speed;

import com.noirm.Noirm;
import com.noirm.speed.SpeedSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/**
 * Who gets the computer. While you look at another window the game draws few frames (the world goes on); while you play, the threads that
 * make land and build far pieces step back behind the picture and the world, and while something loads they get all they want.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class Rest {
    private static final int IN_ANOTHER_WINDOW = 20, MINIMISED = 5, WAIT = 40, LOOK_EVERY = 60;
    /** Windows knows two steps under normal; 3 is the first of them. */
    private static final int BEHIND = 3;

    private static int away, ticks, given = Thread.NORM_PRIORITY;

    private Rest() {}

    /** The frames allowed a second. Loading isn't slowed: its work is done between frames. */
    public static int limit(int plain) {
        Minecraft mc = Minecraft.getInstance();
        if (away < WAIT || mc.level == null || mc.getOverlay() != null || loading(mc.screen)) {
            return plain;
        }
        boolean minimised = GLFW.glfwGetWindowAttrib(mc.getWindow().getWindow(), GLFW.GLFW_ICONIFIED) == GLFW.GLFW_TRUE;
        return Math.min(plain, minimised ? MINIMISED : IN_ANOTHER_WINDOW);
    }

    /** Whether the frames are few on purpose. */
    static boolean resting() {
        return away >= WAIT;
    }

    private static boolean loading(Screen screen) {
        return screen instanceof ReceivingLevelScreen || screen instanceof LevelLoadingScreen || screen instanceof ProgressScreen;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        away = !mc.isWindowActive() && SpeedSettings.restInBackground() ? Math.min(away + 1, WAIT) : 0;
        boolean playing = mc.level != null && mc.getOverlay() == null && !loading(mc.screen);
        if (ticks++ % LOOK_EVERY == 0 || playing != (given == BEHIND)) {
            give(playing ? BEHIND : Thread.NORM_PRIORITY);
            SpeedSettings.writeNext();
        }
    }

    private static void give(int priority) {
        given = priority;
        ThreadGroup group = Thread.currentThread().getThreadGroup();
        while (group.getParent() != null) {
            group = group.getParent();
        }
        Thread[] all = new Thread[group.activeCount() + 32];
        int n = group.enumerate(all);
        for (int i = 0; i < n; i++) {
            if (all[i].getName().startsWith("Worker-Main") && all[i].getPriority() != priority) {
                all[i].setPriority(priority);
            }
        }
    }
}
