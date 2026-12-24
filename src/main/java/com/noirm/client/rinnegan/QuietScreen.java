package com.noirm.client.rinnegan;

import com.noirm.Noirm;
import com.noirm.client.ClientCombat;
import com.noirm.client.eyes.IrisArt;
import com.noirm.client.ui.Theme;
import com.noirm.rinnegan.RinneArts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.client.event.ToastAddEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Set;

/**
 * Room for the great powers (docs/WAVE_RINNEGAN_2.md, answers 22-24): while the push, the moon, the stars or the husk is
 * being called, everything on the screen but one thin line of health goes away; the names over people's heads stay away
 * three seconds longer; and the little pop-up cards wait until nobody is fighting.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class QuietScreen {
    /** The names come back so long after the screen does; the rest so long after the power is let go. */
    private static final int NAMES = 60, AFTER = 34;
    /** A fight is over when nobody has hit anybody for so long. */
    private static final int CALM = 160;
    private static final int MOST_CARDS = 24;

    /** What tells you something, as against what is part of the picture (speed lines, tears, snow over the eyes). */
    private static final Set<ResourceLocation> VANILLA = Set.of(VanillaGuiOverlay.HOTBAR.id(), VanillaGuiOverlay.PLAYER_HEALTH.id(), VanillaGuiOverlay.ARMOR_LEVEL.id(),
            VanillaGuiOverlay.FOOD_LEVEL.id(), VanillaGuiOverlay.AIR_LEVEL.id(), VanillaGuiOverlay.MOUNT_HEALTH.id(), VanillaGuiOverlay.JUMP_BAR.id(), VanillaGuiOverlay.EXPERIENCE_BAR.id(),
            VanillaGuiOverlay.ITEM_NAME.id(), VanillaGuiOverlay.POTION_ICONS.id(), VanillaGuiOverlay.BOSS_EVENT_PROGRESS.id(), VanillaGuiOverlay.SCOREBOARD.id(), VanillaGuiOverlay.RECORD_OVERLAY.id(),
            VanillaGuiOverlay.CROSSHAIR.id(), VanillaGuiOverlay.CHAT_PANEL.id());
    private static final Set<String> OURS = Set.of("solo_arts", "sensor_radar", "shinobi_bars", "career", "powers", "eyes", "centre_bar", "hiraishin_hud", "byakugan_strip", "nature_drill",
            "science_sim", "science_result", "palms_rhythm", "mindscape", "world_news", "mangekyo_charge");

    private static float quiet, quietBefore;
    private static int left, names, fought = CALM;
    private static int hits = -1;
    /** From behind, a great power lies under your feet or high above you: the view steps back while it gathers, and stays there to see what it did. */
    private static final double BACK = 15;
    private static final int LOOKS = 150;
    private static int grows, looks;
    private static final Deque<Toast> WAITING = new ArrayDeque<>();
    private static boolean giving;

    private QuietScreen() {}

    /** The screen stays empty for {@code ticks}. */
    static void hush(int ticks) {
        left = Math.max(left, ticks);
    }

    /** How empty it is, 0-1. */
    static float quiet(float partial) {
        return Mth.lerp(partial, quietBefore, quiet);
    }

    /** Somebody hit you, or you hit somebody, a moment ago. */
    public static boolean fighting() {
        return fought < CALM || RinneOpening.running();
    }

    static double back() {
        return looks > 0 ? BACK * Mth.smoothstep(Mth.clamp((grows - 20) / 140.0, 0, 1)) : 0;
    }

    private static boolean great() {
        int what = ClientRinne.holding();
        return ClientRinne.held(0) > RinneArts.TAP + 4 && (what == 0 || what == 1 || what == 101);
    }

    @SubscribeEvent
    public static void quietTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (mc.level == null || mc.player == null) {
            quiet = quietBefore = 0;
            left = names = grows = looks = 0;
            fought = CALM;
            WAITING.clear();
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        if (great()) {
            left = Math.max(left, AFTER);
        } else if (left > 0) {
            left--;
        }
        if (great()) {
            grows++;
            looks = LOOKS;
        } else if (looks > 0 && --looks == 0) {
            grows = 0;
        }
        names = left > 0 ? NAMES : Math.max(0, names - 1);
        quietBefore = quiet;
        quiet = Mth.clamp(quiet + (left > 0 ? 0.14f : -0.07f), 0f, 1f);
        int hit = ClientCombat.lastTargetId();
        boolean now = mc.player.hurtTime > 0 || hit != -1 && hit != hits || ClientRinne.holding() >= 0 || left > 0;
        hits = hit;
        fought = now ? 0 : Math.min(CALM, fought + 1);
        if (!fighting() && !WAITING.isEmpty() && mc.screen == null) {
            giving = true;
            try {
                mc.getToasts().addToast(WAITING.poll());
            } finally {
                giving = false;
            }
        }
    }

    @SubscribeEvent
    public static void cardsWait(ToastAddEvent event) {
        if (!giving && fighting() && WAITING.size() < MOST_CARDS) {
            WAITING.add(event.getToast());
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void quietHud(RenderGuiOverlayEvent.Pre event) {
        if (quiet <= 0.35f) {
            return;
        }
        ResourceLocation id = event.getOverlay().id();
        if (VANILLA.contains(id) || id.getNamespace().equals(Noirm.MOD_ID) && OURS.contains(id.getPath())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void quietNames(RenderNameTagEvent event) {
        if (names > 0 && event.getEntity() instanceof LivingEntity) {
            event.setResult(Event.Result.DENY);
        }
    }

    private static void line(GuiGraphics g, float partial, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        float there = quiet(partial);
        if (there <= 0.01f || mc.player == null || mc.options.hideGui) {
            return;
        }
        there = there * there * (3 - 2 * there);
        if (quiet > 0.35f) {
            RinneHud.holding(g, mc, partial);
        }
        float health = Mth.clamp(mc.player.getHealth() / Math.max(1f, mc.player.getMaxHealth()), 0f, 1f), half = 62 * (0.4f + 0.6f * there), cx = width / 2f, y = height - 13;
        int color = Theme.mix(0xFFE0485A, 0xFFF1EBFF, Mth.clamp((health - 0.25f) * 1.8f, 0f, 1f));
        float beat = health < 0.3f ? 0.7f + 0.3f * Mth.sin((mc.player.tickCount + partial) * 0.4f) : 1f;
        IrisArt.halo(g, cx, y, 0, half * 1.25f, Theme.alpha(0xFF0A0716, 0.24f), 0x000A0716, there);
        slim(g, cx, y, half, Theme.alpha(0xFF6A6282, 0.5f * there), 0.5f);
        slim(g, cx, y, half * health, Theme.alpha(color, there * beat), 1f);
    }

    /** A line from the middle outwards that thins to nothing at both ends. */
    private static void slim(GuiGraphics g, float cx, float y, float half, int color, float high) {
        g.pose().pushPose();
        g.pose().translate(cx, y, 0);
        g.pose().scale(0.5f, 0.5f * high, 1f);
        int h = Math.round(half * 2), fade = Math.min(18, h / 3);
        g.fill(-h + fade, -1, h - fade, 1, color);
        for (int i = 0; i < fade; i++) {
            int c = Theme.alpha(color, (color >>> 24) / 255f * (1 - (i + 1f) / fade));
            g.fill(-h + fade - i - 1, -1, -h + fade - i, 1, c);
            g.fill(h - fade + i, -1, h - fade + i + 1, 1, c);
        }
        g.pose().popPose();
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class QuietRegistration {
        private QuietRegistration() {}

        @SubscribeEvent
        public static void quietOverlay(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("quiet_line", (gui, g, partial, width, height) -> line(g, partial, width, height));
        }
    }
}
