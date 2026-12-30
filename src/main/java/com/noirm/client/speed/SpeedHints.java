package com.noirm.client.speed;

import com.noirm.Noirm;
import com.noirm.speed.OtherMods;
import com.noirm.speed.SpeedSettings;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Locale;

/** What the speed side says by itself: one line on the title screen about mods that can go, and the offer of the speed test, once. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class SpeedHints {
    /** The test is offered after this many quiet ticks in a world. */
    private static final int OFFER_AFTER = 3600;

    private static int quiet;
    private static boolean offered;

    private SpeedHints() {}

    /** {@code /noirm speed ...} */
    public static void told(String what) {
        Minecraft mc = Minecraft.getInstance();
        switch (what) {
            case "open" -> mc.tell(() -> mc.setScreen(new SpeedScreen()));
            case "test" -> mc.tell(SpeedTest::start);
            case "later" -> {
                SpeedSettings.setTested();
                say(Component.translatable("speed.noirm.offer.later").withStyle(ChatFormatting.GRAY));
            }
            default -> {
                SpeedSettings.setLevel(SpeedSettings.Level.valueOf(what.toUpperCase(Locale.ROOT)));
                say(Component.translatable("speed.noirm.level.set", Component.translatable("speed.noirm.level." + what)).withStyle(ChatFormatting.GREEN));
            }
        }
    }

    private static void say(Component text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.displayClientMessage(text, false);
        }
    }

    @SubscribeEvent
    public static void speedOffer(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || offered || mc.player == null || SpeedSettings.tested()) {
            return;
        }
        quiet = mc.screen != null || mc.player.hurtTime > 0 || !mc.player.isAlive() ? Math.max(0, quiet - 5) : quiet + 1;
        if (quiet < OFFER_AFTER) {
            return;
        }
        offered = true;
        MutableComponent yes = Component.translatable("speed.noirm.offer.yes").withStyle(s -> s.withColor(ChatFormatting.GREEN)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/noirm speed test")));
        MutableComponent no = Component.translatable("speed.noirm.offer.no").withStyle(s -> s.withColor(ChatFormatting.GRAY)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/noirm speed later")));
        say(Component.translatable("speed.noirm.offer").withStyle(ChatFormatting.GOLD).append(" ").append(yes).append(" ").append(no));
    }

    @SubscribeEvent
    public static void speedTitleLine(ScreenEvent.Render.Post event) {
        if (!(event.getScreen() instanceof TitleScreen)) {
            return;
        }
        List<String> names = OtherMods.names();
        if (names.isEmpty()) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        Font font = Minecraft.getInstance().font;
        int width = event.getScreen().width, y = 3;
        for (FormattedCharSequence line : font.split(Component.translatable("speed.noirm.title_line", String.join(", ", names)), width - 40)) {
            int w = font.width(line);
            g.fill((width - w) / 2 - 4, y - 2, (width + w) / 2 + 4, y + 9, 0x90000000);
            g.drawString(font, line, (width - w) / 2, y, 0xFFE8C060);
            y += 11;
        }
    }
}
