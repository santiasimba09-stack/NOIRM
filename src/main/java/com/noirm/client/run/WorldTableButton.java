package com.noirm.client.run;

import com.noirm.Noirm;
import com.noirm.run.PendingRunSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.lang.ref.WeakReference;

/**
 * Create World gets the NOIRM World screen (docs/WAVE_UNIQUE_RUNS.md): it unfolds by itself the first time a new
 * world's Create World screen opens (the owner: "make this the first of all"), and a button in the corner opens it
 * again. A fresh Create World forgets what an earlier, cancelled one chose.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class WorldTableButton {
    private static WeakReference<CreateWorldScreen> seen = new WeakReference<>(null);

    private WorldTableButton() {}

    @SubscribeEvent
    public static void init(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof CreateWorldScreen create)) {
            return;
        }
        if (seen.get() != create) {
            seen = new WeakReference<>(create);
            PendingRunSettings.clear(); // a new world: start from Canon story
            Minecraft.getInstance().tell(() -> {
                if (Minecraft.getInstance().screen == create) {
                    Minecraft.getInstance().setScreen(new NoirmWorldScreen(create));
                }
            });
        }
        int room = (create.width - 308) / 2 - 8;
        boolean wide = room >= 104;
        int w = Math.max(44, Math.min(120, room));
        Component label = Component.translatable(wide ? "run.noirm.button" : "run.noirm.button.short");
        Button button = Button.builder(label, b -> Minecraft.getInstance().setScreen(new NoirmWorldScreen(create)))
                .bounds(4, create.height - 28, w, 20)
                .tooltip(Tooltip.create(Component.translatable("run.noirm.button.tip")))
                .build();
        event.addListener(button);
    }
}
