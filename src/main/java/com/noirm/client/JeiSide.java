package com.noirm.client;

import com.noirm.Noirm;
import com.noirm.client.wear.WardrobePanel;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/** Tells JEI (if it is there: only JEI loads this class) where our clothes window is, so its lists go round it. */
@JeiPlugin
public final class JeiSide implements IModPlugin {
    @Override
    public ResourceLocation getPluginUid() {
        return Noirm.id("side");
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGuiContainerHandler(InventoryScreen.class, new IGuiContainerHandler<>() {
            @Override
            public List<Rect2i> getGuiExtraAreas(InventoryScreen screen) {
                return WardrobePanel.area(screen);
            }
        });
        registration.addGuiContainerHandler(CreativeModeInventoryScreen.class, new IGuiContainerHandler<>() {
            @Override
            public List<Rect2i> getGuiExtraAreas(CreativeModeInventoryScreen screen) {
                return WardrobePanel.area(screen);
            }
        });
    }
}
