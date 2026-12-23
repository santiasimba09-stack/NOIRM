package com.noirm.client.eyes;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.genjutsu.GazePackets;
import com.noirm.genjutsu.PlantedThought;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Kotoamatsukami as its victim sees it (docs/WAVE_BOTH_EYES.md): one feather, falling. And a week later all of them again,
 * going up: the colour leaves the world, the feathers rise from below and the sentences come one after the other.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class FeatherView {
    private static final ResourceLocation FEATHER = Noirm.id("textures/gui/eyes/feather.png");
    private static final int FALLS = 5200, TRUTH = 15000, LINE = 2300;

    private static long fellAt = -1, truthAt = -1;
    private static float fromX;
    private static final List<Component> LINES = new ArrayList<>();

    private FeatherView() {}

    public static void fall(int late) {
        if (fellAt < 0 && truthAt < 0) {
            fellAt = System.currentTimeMillis() + late * 50L;
            fromX = 0.28f + 0.44f * new Random().nextFloat();
        }
    }

    public static void truth(GazePackets.Truth packet) {
        PlantedThought.Rule rule = PlantedThought.Rule.values()[Mth.clamp(packet.rule(), 0, PlantedThought.Rule.values().length - 1)];
        LINES.clear();
        LINES.add(Component.translatable("thought.noirm.truth.1", PlantedThought.DAYS));
        LINES.add(Component.translatable("thought.noirm.truth.2"));
        LINES.add(Component.translatable("thought.noirm.truth." + rule.key(), packet.name(), packet.what()));
        LINES.add(Component.translatable("thought.noirm.truth.3", packet.name()));
        truthAt = System.currentTimeMillis();
        fellAt = -1;
        play(SoundEvents.WARDEN_HEARTBEAT, 0.6f, 1.2f);
        play(SoundEvents.PORTAL_TRIGGER, 0.55f, 0.35f);
    }

    private static void play(net.minecraft.sounds.SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    /** One feather with its middle at ({@code x}, {@code y}), {@code h} tall, turned by {@code roll} degrees and by {@code spin} (radians) round its own shaft. */
    private static void feather(GuiGraphics g, float x, float y, float h, float roll, float spin, float alpha) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(roll));
        float w = h * 0.4f * Math.max(0.12f, Math.abs(Mth.cos(spin)));
        g.pose().scale(w / 64f, h / 160f, 1);
        float light = 0.65f + 0.35f * Math.abs(Mth.cos(spin));
        RenderSystem.enableBlend();
        g.setColor(light, light, light, alpha);
        g.blit(FEATHER, -32, -80, 0, 0, 64, 160, 64, 160);
        g.setColor(1, 1, 1, 1);
        g.pose().popPose();
    }

    private static void overlayFeathers(ForgeGui gui, GuiGraphics g, float partial, int width, int height) {
        long now = System.currentTimeMillis();
        if (fellAt >= 0 && now >= fellAt) {
            float t = (now - fellAt) / (float) FALLS;
            if (t >= 1) {
                fellAt = -1;
            } else { // it swings from side to side as it comes down, fastest in the middle of each swing
                float swing = t * 4.2f * Mth.PI, side = Mth.sin(swing);
                float y = -60 + (height + 120) * (t + 0.018f * Mth.sin(swing * 2));
                feather(g, width * fromX + side * width * 0.075f, y, 62, 74 * Mth.cos(swing) * 0.6f + 22, swing * 0.5f + 0.4f, 0.96f);
            }
        }
        if (truthAt >= 0) {
            truthOverlay(g, width, height, now - truthAt);
        }
    }

    private static void truthOverlay(GuiGraphics g, int width, int height, long t) {
        if (t > TRUTH) {
            truthAt = -1;
            return;
        }
        float in = Mth.clamp(t / 1100f, 0, 1), out = Mth.clamp((TRUTH - t) / 1500f, 0, 1), k = in * out;
        g.fillGradient(0, 0, width, height, (int) (238 * k) << 24 | 0x0B0A10, (int) (222 * k) << 24 | 0x1A0C12);
        Random r = new Random(77);
        for (int i = 0; i < 46; i++) { // every feather that ever fell, going back up
            float depth = 0.35f + 0.65f * r.nextFloat(), start = r.nextFloat() * 9000, x = r.nextFloat(), sway = r.nextFloat() * 6;
            float life = (t - start + 1200) / (5200f / depth);
            if (life <= 0 || life >= 1) {
                continue;
            }
            float swing = life * 9 + sway;
            feather(g, width * x + Mth.sin(swing) * 26 * depth, height + 60 - (height + 120) * life, 74 * depth, 180 + 40 * Mth.cos(swing), swing * 0.6f, k * depth * 0.95f);
        }
        Font font = Minecraft.getInstance().font;
        int y = height / 2 - 52;
        for (int i = 0; i < LINES.size(); i++) {
            float a = Mth.clamp((t - 1300 - i * LINE) / 700f, 0, 1) * out;
            boolean big = i == 2;
            List<FormattedCharSequence> rows = font.split(LINES.get(i), Math.min(width - 60, big ? 230 : 320));
            float scale = big ? 1.35f : 1f;
            for (FormattedCharSequence row : rows) {
                if (a > 0.03f) {
                    g.pose().pushPose();
                    g.pose().translate(width / 2f, y + 6 * (1 - a), 0);
                    g.pose().scale(scale, scale, 1);
                    g.drawString(font, row, -font.width(row) / 2, 0, (int) (255 * a) << 24 | (big ? 0xF0504A : 0xE6E0DC), false);
                    g.pose().popPose();
                }
                y += Math.round(11 * scale);
            }
            y += 12;
        }
    }

    @SubscribeEvent
    public static void feathersLeft(ClientPlayerNetworkEvent.LoggingOut event) {
        fellAt = truthAt = -1;
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class FeatherRegistration {
        @SubscribeEvent
        public static void registerFeathers(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("planted_thought", FeatherView::overlayFeathers);
        }
    }
}
