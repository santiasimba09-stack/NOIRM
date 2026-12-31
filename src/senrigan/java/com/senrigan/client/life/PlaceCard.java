package com.senrigan.client.life;

import com.noirm.client.run.WorldTableSkin;
import com.noirm.client.NewsPopups;
import com.senrigan.Senrigan;
import com.senrigan.SenriganClientConfig;
import com.senrigan.net.SenriganNet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** The name of the place you walk into, written with a brush high on the screen; a wonder's is larger and stays longer. */
@Mod.EventBusSubscriber(modid = Senrigan.ID, value = Dist.CLIENT)
public final class PlaceCard {
    private static Component name, under;
    private static boolean wonder;
    private static int age, last;

    private PlaceCard() {}

    public static void show(SenriganNet.Place p) {
        boolean great = p.what().startsWith("wonder.");
        if (!great && (!SenriganClientConfig.NAMES.get() || name != null && wonder)) {
            return;
        }
        wonder = great;
        name = great ? Component.translatable("senrigan." + p.what())
                : Component.translatable("senrigan.region." + p.what(), Component.translatable("senrigan.name." + p.word()));
        under = great ? Component.translatable("senrigan." + p.what() + ".line") : Component.translatable("card.noirm.land." + p.land());
        age = 0;
        last = great ? 150 : 84;
    }

    @SubscribeEvent
    public static void cardTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || name == null || Minecraft.getInstance().isPaused()) {
            return;
        }
        if (NewsPopups.busy()) { // a letter hangs in the same place: wait for it, or make room
            if (age == 0) {
                return;
            }
            age = Math.max(age, last - 22);
        }
        if (++age > last) {
            name = null;
        }
    }

    @SubscribeEvent
    public static void card(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (name == null || age == 0 || mc.options.hideGui || mc.screen != null || com.noirm.client.creator.FirstSight.fair() >= 1) {
            return;
        }
        float t = age + event.getPartialTick(), in = Mth.clamp(t / 14, 0, 1), out = Mth.clamp((last - t) / 22, 0, 1), a = in * out;
        if (a < .03f) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        Font font = mc.font;
        float scale = wonder ? 2.2f : 1.45f;
        int w = font.width(name), cx = g.guiWidth() / 2, y = g.guiHeight() / 5 - (wonder ? 8 : 0);
        int alpha = Math.max(5, Math.round(a * 255)) << 24;
        float stroke = 1 - (1 - in) * (1 - in);
        int wide = Math.round((w * scale + 34) * stroke);
        WorldTableSkin.brushLine(g, cx - Math.round((w * scale + 34) / 2), y + Math.round(9 * scale), Math.max(2, wide), wonder ? 9 : 6, WorldTableSkin.SEAL_RED, a * .95f);
        g.pose().pushPose();
        g.pose().translate(cx, y, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, name, -w / 2, 0, alpha | 0xF6ECD2, true);
        g.pose().popPose();
        float s2 = wonder ? 1 : .8f;
        g.pose().pushPose();
        g.pose().translate(cx, y + 9 * scale + (wonder ? 13 : 9), 0);
        g.pose().scale(s2, s2, 1);
        g.drawString(font, under, -font.width(under) / 2, 0, alpha | 0xC9B98F, true);
        g.pose().popPose();
    }
}
