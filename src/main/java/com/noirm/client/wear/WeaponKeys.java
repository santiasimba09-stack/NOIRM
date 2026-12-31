package com.noirm.client.wear;

import com.mojang.blaze3d.platform.InputConstants;
import com.noirm.Noirm;
import com.noirm.client.CombatKeys;
import com.noirm.network.NoirmNetwork;
import com.noirm.weapon.WeaponCare;
import com.noirm.weapon.WeaponPackets;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/** The small keys around weapons and clothes: draw or put away, pour chakra into the blade (tap: a famous weapon's great move), pouch, gather, hood, cloak. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class WeaponKeys {
    public static final KeyMapping DRAW = key("draw_weapon", GLFW.GLFW_KEY_GRAVE_ACCENT), POUR = key("pour_chakra", GLFW.GLFW_KEY_CAPS_LOCK), POUCH = key("pouch_throw", GLFW.GLFW_KEY_COMMA),
            GATHER = key("gather_weapons", GLFW.GLFW_KEY_PERIOD), HOOD = key("hood", GLFW.GLFW_KEY_LEFT_BRACKET), CLOAK_OFF = key("cloak_off", GLFW.GLFW_KEY_RIGHT_BRACKET);
    /** Held shorter than this it was a tap. */
    private static final int TAP = 6;
    private static int held, sheathed = -1;
    private static boolean pouring;

    private WeaponKeys() {}

    private static KeyMapping key(String name, int key) {
        return new KeyMapping("key.noirm." + name, KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, key, CombatKeys.CATEGORY);
    }

    @SubscribeEvent
    public static void weaponKeys(TickEvent.ClientTickEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (event.phase != TickEvent.Phase.END || player == null) {
            return;
        }
        while (DRAW.consumeClick()) {
            draw(player.getInventory());
        }
        while (POUCH.consumeClick()) {
            send(WeaponPackets.Key.POUCH);
        }
        while (GATHER.consumeClick()) {
            send(WeaponPackets.Key.GATHER);
        }
        while (HOOD.consumeClick()) {
            send(WeaponPackets.Key.HOOD);
        }
        while (CLOAK_OFF.consumeClick()) {
            send(WeaponPackets.Key.CLOAK);
        }
        boolean down = POUR.isDown() && minecraft.screen == null;
        if (down) {
            if (++held == TAP) {
                pouring = true;
                send(WeaponPackets.Key.POUR);
            }
        } else {
            if (held > 0 && held < TAP) {
                send(WeaponPackets.Key.GREAT);
            }
            if (pouring) {
                pouring = false;
                send(WeaponPackets.Key.POUR_OFF);
            }
            held = 0;
        }
    }

    private static void send(WeaponPackets.Key key) {
        NoirmNetwork.sendToServer(new WeaponPackets.Press(key));
    }

    /** Out with the weapon (the last one put away, or the first in the hotbar); with one in hand: to an empty slot, hands free. */
    private static void draw(Inventory in) {
        if (WeaponCare.isWeapon(in.getSelected())) {
            sheathed = in.selected;
            for (int pass = 0; pass < 2; pass++) {
                for (int i = 0; i < 9; i++) {
                    ItemStack s = in.items.get(i);
                    if (pass == 0 ? s.isEmpty() : !WeaponCare.isWeapon(s)) {
                        in.selected = i;
                        return;
                    }
                }
            }
            return;
        }
        if (sheathed >= 0 && WeaponCare.isWeapon(in.items.get(sheathed))) {
            in.selected = sheathed;
            return;
        }
        for (int i = 0; i < 9; i++) {
            if (WeaponCare.isWeapon(in.items.get(i))) {
                in.selected = i;
                return;
            }
        }
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class WeaponKeyRegistration {
        private WeaponKeyRegistration() {}

        @SubscribeEvent
        public static void registerWeaponKeys(RegisterKeyMappingsEvent event) {
            for (KeyMapping key : new KeyMapping[] {DRAW, POUR, POUCH, GATHER, HOOD, CLOAK_OFF}) {
                event.register(key);
            }
        }
    }
}
