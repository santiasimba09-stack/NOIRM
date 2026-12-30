package com.noirm.client.creator;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.noirm.Noirm;
import com.noirm.creator.NinjaCard;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

import java.io.File;
import java.io.IOException;

/** A ninja card in the air: it leans after the mouse, turns over when touched, and lands with a stamp when it is new. */
final class CardShow {
    final CardPainter painter;
    /** Degrees around its own middle: 0 the front, 180 the back. */
    private float turn;
    private float turnTo;
    private float leanX;
    private float leanY;
    /** The way in: ticks since it began, -1 when it simply lies there. */
    private float coming = -1f;
    private boolean stamped = true;
    private float stamp = 20f;
    Runnable onStamp = () -> {};
    private int left, top, right, bottom;

    static final float FLIGHT = 46f;

    CardShow(NinjaCard card, boolean arrives) {
        painter = new CardPainter(card);
        if (arrives) {
            coming = 0f;
            stamped = false;
            stamp = 0f;
            turn = 180f + 360f * 2f;
            turnTo = 0f;
        }
    }

    void release() {
        painter.release();
    }

    /** Is it down? */
    boolean landed() {
        return stamped;
    }

    /** Straight to the end of its flight. */
    void hurry() {
        if (!stamped) {
            coming = Math.max(coming, FLIGHT);
        }
    }

    void flip() {
        if (landed()) {
            turnTo = turnTo < 90f ? 180f : 0f;
            CreatorSounds.page();
        }
    }

    boolean over(double x, double y) {
        return x >= left && x < right && y >= top && y < bottom;
    }

    /**
     * @param cx   its middle
     * @param size GUI pixels to a card pixel
     */
    void draw(GuiGraphics g, float cx, float cy, float size, int mx, int my, float dt, float a) {
        float grow = 1f;
        float rise = 0f;
        if (coming >= 0f && coming < FLIGHT) {
            if (coming == 0f) {
                CreatorSounds.card();
            }
            coming += dt;
            float t = Mth.clamp(coming / FLIGHT, 0f, 1f);
            float out = 1f - (1f - t) * (1f - t) * (1f - t);
            turn = (180f + 720f) * (1f - out);
            grow = 0.25f + 0.75f * out + 0.10f * Mth.sin(t * Mth.PI);
            rise = (1f - out) * 190f;
        } else {
            turn += (turnTo - turn) * Math.min(1f, 0.16f * dt);
            if (!stamped) {
                stamp += dt;
                if (stamp > 7f) {
                    stamped = true;
                    CreatorSounds.stamp();
                    onStamp.run();
                }
            }
        }
        int half = Math.round(CardPainter.W * size / 2f);
        int tall = Math.round(CardPainter.H * size / 2f);
        left = Math.round(cx) - half;
        right = Math.round(cx) + half;
        top = Math.round(cy) - tall;
        bottom = Math.round(cy) + tall;
        boolean near = landed() && over(mx, my);
        float ease = Math.min(1f, 0.14f * dt);
        leanX += ((near ? (mx - cx) / half * 9f : 0f) - leanX) * ease;
        leanY += ((near ? (my - cy) / tall * 7f : 0f) - leanY) * ease;
        float around = turn + leanX;
        boolean front = Mth.cos(around * Mth.DEG_TO_RAD) >= 0f;
        g.flush();
        painter.paint(front, dt, Math.max(2, (int) Math.ceil(Minecraft.getInstance().getWindow().getGuiScale() * Math.max(1f, size))));

        g.pose().pushPose();
        g.pose().translate(cx, cy + rise, 0);
        float s = size * grow;
        // its shadow
        sheet(g, 0, around, leanY, s, 5f, 7f, 0x000000, 0.45f * a, front);
        sheet(g, painter.texture(front), around, leanY, s, 0f, 0f, 0xFFFFFF, a, front);
        shine(g, around, leanY, s, a, front);
        g.pose().popPose();
    }

    /** Where a point of the card is on the screen: turned, leaning, and a little smaller when it is further off. */
    private static float[] at(float u, float v, float around, float lean, float s) {
        float x = (u - 0.5f) * CardPainter.W * s;
        float y = (v - 0.5f) * CardPainter.H * s;
        float a = around * Mth.DEG_TO_RAD;
        float b = lean * Mth.DEG_TO_RAD;
        float z = x * Mth.sin(a);
        x = x * Mth.cos(a);
        float z2 = z * Mth.cos(b) + y * Mth.sin(b);
        y = y * Mth.cos(b) - z * Mth.sin(b);
        float k = 900f * s / (900f * s + z2);
        return new float[] {x * k, y * k};
    }

    private static void sheet(GuiGraphics g, int texture, float around, float lean, float s, float dx, float dy, int rgb, float a, boolean front) {
        Matrix4f m = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        int alpha = Math.round(255 * Mth.clamp(a, 0f, 1f));
        int red = rgb >> 16 & 255;
        int green = rgb >> 8 & 255;
        int blue = rgb & 255;
        if (texture != 0) {
            // the side turned away from the light is darker
            float light = 0.72f + 0.28f * Math.abs(Mth.cos((around + 18f) * Mth.DEG_TO_RAD));
            red = Math.round(red * light);
            green = Math.round(green * light);
            blue = Math.round(blue * light);
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, texture);
            b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        } else {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        }
        int across = 16;
        int down = 8;
        for (int i = 0; i < across; i++) {
            for (int j = 0; j < down; j++) {
                for (int c = 0; c < 4; c++) {
                    float u = (i + (c == 1 || c == 2 ? 1 : 0)) / (float) across;
                    float v = (j + (c < 2 ? 1 : 0)) / (float) down;
                    float[] p = at(u, v, around, lean, s);
                    var vertex = b.vertex(m, p[0] + dx, p[1] + dy, 0);
                    if (texture != 0) {
                        vertex.uv(front ? u : 1f - u, 1f - v);
                    }
                    vertex.color(red, green, blue, alpha).endVertex();
                }
            }
        }
        BufferUploader.drawWithShader(b.end());
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
    }

    /** A band of light that runs over the paper as it turns. */
    private static void shine(GuiGraphics g, float around, float lean, float s, float a, boolean front) {
        float at = Mth.sin(around * Mth.DEG_TO_RAD) * 1.7f + 0.5f + lean * 0.02f;
        Matrix4f m = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int n = 16;
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                for (int c = 0; c < 4; c++) {
                    float u = (i + (c == 1 || c == 2 ? 1 : 0)) / (float) n;
                    float v = (j + (c < 2 ? 1 : 0)) / (float) n;
                    float d = Math.abs(u + v * 0.35f - 0.17f - at) / 0.16f;
                    int alpha = Math.round(70 * a * Math.max(0f, 1f - d));
                    float[] p = at(u, v, around, lean, s);
                    b.vertex(m, p[0], p[1], 0).color(255, 250, 235, alpha).endVertex();
                }
            }
        }
        BufferUploader.drawWithShader(b.end());
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
    }

    /** Saves both sides as a picture in the screenshots folder and says so in the chat. */
    void save() {
        Minecraft mc = Minecraft.getInstance();
        NativeImage picture = painter.picture();
        String name = painter.card.name().replaceAll("[^\\p{L}\\p{N}]+", "_");
        File folder = new File(mc.gameDirectory, "screenshots");
        Util.ioPool().execute(() -> {
            Component said;
            try (picture) {
                folder.mkdirs();
                File file = new File(folder, "ninja_card_" + name + "_" + Util.getFilenameFormattedDateTime() + ".png");
                picture.writeToFile(file);
                Component link = Component.literal(file.getName()).withStyle(ChatFormatting.UNDERLINE)
                        .withStyle(style -> style.withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_FILE, file.getAbsolutePath())));
                said = Component.translatable("card.noirm.saved", link);
            } catch (IOException e) {
                Noirm.LOGGER.warn("Could not save the ninja card", e);
                said = Component.translatable("card.noirm.not_saved");
            }
            Component line = said;
            mc.execute(() -> mc.gui.getChat().addMessage(line));
        });
    }
}
