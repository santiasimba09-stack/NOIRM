package com.noirm.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.noirm.Noirm;
import com.noirm.network.NoirmNetwork;
import com.noirm.network.PowerPackets;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/**
 * Power keys: G = Sharingan (sneaking: the Eyes screen), B = chakra cloak, J = jutsu screen, N = meditate (held: gather chakra, client/chakra/ChargeClient). The jutsu themselves (keys 1-4 in combat mode, the wheel): client/jutsu/QuickBar.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class PowerKeys {
    public static final KeyMapping SHARINGAN = key("sharingan", GLFW.GLFW_KEY_G);
    /** The Eyes screen; sneaking + the eye key opens it too (every letter near the hand is taken). */
    public static final KeyMapping EYES_SCREEN = key("eyes_screen", GLFW.GLFW_KEY_UNKNOWN);
    public static final KeyMapping CLOAK = key("cloak", GLFW.GLFW_KEY_B);
    public static final KeyMapping JUTSU_SCREEN = key("jutsu_screen", GLFW.GLFW_KEY_J);
    public static final KeyMapping MEDITATE = key("meditate", GLFW.GLFW_KEY_N);

    /** The inventory with its clothes part open. */
    public static final KeyMapping CLOTHES = key("clothes", GLFW.GLFW_KEY_UNKNOWN);

    private PowerKeys() {}

    private static KeyMapping key(String name, int defaultKey) {
        return new KeyMapping("key.noirm." + name, KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, defaultKey, CombatKeys.CATEGORY);
    }

    @SubscribeEvent
    public static void clientTickEnd(TickEvent.ClientTickEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || minecraft.player == null) {
            return;
        }
        ClientPowers.tick();
        // (the Sharingan's own key: client/eyes/GazeWheel, which tells a tap from a hold)
        while (CLOTHES.consumeClick()) {
            com.noirm.vfx.VfxSettings.setClothesPanel(true);
            minecraft.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(minecraft.player));
        }
        while (EYES_SCREEN.consumeClick()) {
            minecraft.setScreen(new com.noirm.client.eyes.EyesScreen());
        }
        while (CLOAK.consumeClick()) {
            NoirmNetwork.sendToServer(new PowerPackets.TogglePower(PowerPackets.Toggle.CLOAK));
        }
        while (JUTSU_SCREEN.consumeClick()) {
            minecraft.setScreen(new com.noirm.client.arts.ArtsScreen(-1));
        }
    }

    @SubscribeEvent
    public static void loggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientPowers.reset();
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Registration {
        private Registration() {}

        @SubscribeEvent
        public static void register(RegisterKeyMappingsEvent event) {
            event.register(SHARINGAN);
            event.register(EYES_SCREEN);
            event.register(CLOTHES);
            event.register(CLOAK);
            event.register(JUTSU_SCREEN);
            event.register(MEDITATE);
        }
    }
}
