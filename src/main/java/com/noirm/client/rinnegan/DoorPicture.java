package com.noirm.client.rinnegan;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.noirm.client.ui.Theme;
import com.noirm.rinnegan.DoorPlaces;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import org.joml.Matrix4f;

/**
 * A place painted in a round window, the way it is remembered: a sky, three ranges of land one before the other, and what stands
 * there. Drawn from the place's own biome (its sky, its grass, its water, how cold and how dry it is), column by column, so it
 * needs no pictures. The ranges slide when the window is looked at.
 */
final class DoorPicture {
    private static final int COLUMNS = 72;

    private enum Land {HILLS, TREES, DUNES, PEAKS, WATER, FIRE, ISLES, HOME}

    private final Land land;
    private final int high, low, far, mid, near, light;
    private final float seed;
    private final boolean day;

    DoorPicture(DoorPlaces.Place place) {
        Minecraft mc = Minecraft.getInstance();
        seed = (place.known() ? (place.at().getX() * 31 + place.at().getZ() * 17) % 997 : 0) * 0.37f + place.kind().ordinal() * 11;
        day = mc.level != null && DoorScene.daylight(mc.level.getDayTime()) > 0.45f;
        if (place.level() == Level.NETHER) {
            land = Land.FIRE;
            high = 0xFF2A0508;
            low = 0xFFA82A14;
            far = 0xFF5E1210;
            mid = 0xFF380A0C;
            near = 0xFF14040A;
            light = 0xFFFFB04A;
            return;
        }
        if (place.level() == Level.END) {
            land = Land.ISLES;
            high = 0xFF07050E;
            low = 0xFF1E1730;
            far = 0xFF5B5878;
            mid = 0xFFC9C79A;
            near = 0xFF8E8C66;
            light = 0xFFCDA6FF;
            return;
        }
        ResourceLocation id = ResourceLocation.tryParse(place.biome());
        Biome biome = mc.level == null || id == null || place.biome().isEmpty() ? null : mc.level.registryAccess().registryOrThrow(Registries.BIOME).get(id);
        String name = place.biome();
        int sky = 0xFF78A7FF, grass = 0xFF7DB255, water = 0xFF3F76E4;
        boolean cold = false, dry = false;
        if (biome != null) {
            sky = 0xFF000000 | biome.getSkyColor();
            grass = 0xFF000000 | biome.getGrassColor(0, 0);
            water = 0xFF000000 | biome.getWaterColor();
            cold = biome.getBaseTemperature() < 0.16f;
            dry = biome.getBaseTemperature() >= 1.9f || name.contains("desert") || name.contains("badlands");
        }
        land = place.kind() == DoorPlaces.Kind.HOME ? Land.HOME
                : name.contains("ocean") || name.contains("river") || name.contains("beach") || name.contains("swamp") ? Land.WATER
                : dry ? Land.DUNES
                : name.contains("peak") || name.contains("slope") || name.contains("windswept") || name.contains("mountain") || name.contains("grove") ? Land.PEAKS
                : name.contains("forest") || name.contains("taiga") || name.contains("jungle") || name.contains("wood") || name.contains("cherry") ? Land.TREES : Land.HILLS;
        int ground = cold ? 0xFFE6EEF6 : dry ? name.contains("badlands") ? 0xFFC0632E : 0xFFDDBB74 : name.contains("cherry") ? 0xFFF0A8C8 : grass;
        int air = day ? 0xFFF4E6CC : 0xFF3A3F66;
        high = day ? Theme.mix(sky, 0xFF1E3A78, 0.15f) : 0xFF0A0D22;
        low = Theme.mix(sky, air, day ? 0.7f : 0.92f);
        int night = day ? ground : Theme.mix(ground, 0xFF0A0E26, 0.72f);
        far = Theme.mix(night, low, 0.62f);
        mid = Theme.mix(night, 0xFF101426, 0.22f);
        near = land == Land.WATER ? Theme.mix(day ? water : Theme.mix(water, 0xFF060A1E, 0.7f), 0xFF0A1024, 0.25f) : Theme.mix(night, 0xFF0A0C18, 0.62f);
        light = day ? 0xFFFFF3D2 : 0xFFE4EAFF;
    }

    // ---------------------------------------------------------------- the ranges

    private float wave(float x, float a, float b) {
        return 0.5f * Mth.sin(x * a + seed) + 0.3f * Mth.sin(x * a * 2.3f + seed * 1.7f + b) + 0.2f * Mth.sin(x * a * 5.1f + seed * 0.6f + b * 2);
    }

    private static float spike(float x, float every, float sharp) {
        float f = Math.abs(Mth.frac(x / every) - 0.5f) * 2;
        return (float) Math.pow(1 - f, sharp);
    }

    /** How high the land of range {@code k} (0 far, 2 near) stands at {@code x}; both from -1 to 1. */
    private float ground(int k, float x) {
        float base = -0.02f - 0.30f * k, w = wave(x, 1.7f + k * 0.5f, k * 2.1f);
        return switch (land) {
            case TREES -> base + 0.10f * w + (k == 0 ? 0.10f : 0.17f + 0.05f * k) * spike(x + seed + 0.03f * w, 0.16f + 0.07f * k, 1.2f) * (0.65f + 0.35f * Mth.sin((float) Math.floor((x + seed) / (0.16f + 0.07f * k)) * 7.3f));
            case DUNES -> base + 0.02f + 0.16f * Mth.sin(x * (1.9f - k * 0.3f) + seed + k * 2) + 0.05f * w;
            case PEAKS -> base + (k == 0 ? 0.62f : 0.30f) * spike(x + seed * 0.3f + k * 0.4f, 0.92f - k * 0.12f, 1.1f) + 0.07f * wave(x, 6f, k) - 0.08f;
            case WATER -> k == 2 ? -0.34f : k == 1 ? -0.28f + Math.max(0, 0.16f * wave(x, 2.2f, 1) - 0.03f) : -0.06f + 0.07f * w;
            case FIRE -> base - 0.06f + 0.13f * w + 0.10f * spike(x + seed, 0.34f, 2.2f);
            case HOME -> base + 0.03f + 0.10f * w * (k == 1 ? 0.3f : 1f);
            default -> base + 0.12f * w;
        };
    }

    private interface Height {
        float at(float x);
    }

    // ---------------------------------------------------------------- painted

    /** {@code look}: how far the window is looked at (0-1). {@code dim}: how much of the dark water lies over it still. */
    void draw(GuiGraphics g, float cx, float cy, float r, float look, float slide, float time, float dim, float alpha) {
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        Matrix4f m = g.pose().last().pose();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Pen pen = new Pen(b, m, cx, cy, r, dim, alpha);
        pen.fill(x -> -0.02f, x -> 2f, low, high);
        pen.fill(x -> -2f, x -> -0.02f, low, low);
        switch (land) {
            case ISLES -> isles(pen, slide, time);
            case FIRE -> fire(pen, slide, time);
            default -> {
                pen.disc(-0.36f + slide * 0.03f, 0.46f, 0.20f, light & 0xFFFFFF | 0x40000000, light & 0xFFFFFF);
                pen.disc(-0.36f + slide * 0.03f, 0.46f, 0.12f, light, light);
                if (!day) {
                    for (int i = 0; i < 14; i++) {
                        float a = i * 2.4f + seed, d = 0.35f + 0.6f * Mth.frac(i * 0.618f), tw = 0.6f + 0.4f * Mth.sin(time * 2 + i * 1.9f);
                        pen.disc(Mth.cos(a) * d, Math.abs(Mth.sin(a) * d) * 0.8f + 0.15f, 0.014f, Theme.alpha(0xFFFFFFFF, tw), Theme.alpha(0xFFFFFFFF, tw));
                    }
                }
                pen.fill(x -> -2f, x -> ground(0, x + slide * 0.05f), Theme.mix(far, low, 0.5f), far);
                pen.fill(x -> -2f, x -> ground(1, x + slide * 0.10f), Theme.mix(mid, low, 0.35f), mid);
                if (land == Land.HOME) {
                    house(pen, slide * 0.10f, time);
                }
                pen.fill(x -> -2f, x -> ground(2, x + slide * 0.18f), Theme.mix(near, 0xFF000000, 0.4f), near);
                if (land == Land.WATER) {
                    for (int i = 0; i < 6; i++) {
                        float y = -0.40f - i * 0.09f, at = 0.5f * Mth.sin(i * 2.3f + seed + time * 0.25f), len = 0.12f + 0.05f * i;
                        pen.box(at - len, y, at + len, y + 0.012f + 0.003f * i, Theme.alpha(light, 0.55f));
                    }
                }
            }
        }
        BufferUploader.drawWithShader(b.end());
        RenderSystem.enableCull();
    }

    private void house(Pen pen, float slide, float time) {
        float x = 0.26f - slide, y = ground(1, x + slide) - 0.05f;
        int wall = 0xFF1A1420, roof = 0xFF0C0A12, lamp = Theme.mix(0xFFFFC257, 0xFFFFE9A8, 0.5f + 0.5f * Mth.sin(time * 5.3f) * Mth.sin(time * 3.1f));
        pen.box(x - 0.17f, y, x + 0.17f, y + 0.22f, wall);
        for (int i = 0; i < 8; i++) { // a roof with its corners turned up
            float t = i / 8f, half = Mth.lerp((float) Math.sqrt(t), 0.29f, 0.05f);
            pen.box(x - half, y + 0.20f + t * 0.20f, x + half, y + 0.20f + (t + 0.13f) * 0.20f, roof);
        }
        pen.box(x - 0.31f, y + 0.215f, x - 0.25f, y + 0.25f, roof);
        pen.box(x + 0.25f, y + 0.215f, x + 0.31f, y + 0.25f, roof);
        pen.disc(x, y + 0.11f, 0.24f, Theme.alpha(lamp, 0.35f), lamp & 0xFFFFFF);
        pen.box(x - 0.09f, y + 0.05f, x - 0.01f, y + 0.15f, lamp);
        pen.box(x + 0.01f, y + 0.05f, x + 0.09f, y + 0.15f, lamp);
    }

    /** The world below: a roof of stone, fire that falls from it, a sea of it. */
    private void fire(Pen pen, float slide, float time) {
        pen.fill(x -> 0.62f + 0.16f * wave(x + slide * 0.05f, 2.4f, 1) - 0.22f * spike(x + slide * 0.05f + seed, 0.27f, 3f), x -> 2f, far, near);
        float fall = 0.34f - slide * 0.05f;
        pen.box(fall - 0.10f, -0.4f, fall + 0.10f, 0.74f, 0x30FF8A30);
        pen.box(fall - 0.035f, -0.4f, fall + 0.035f, 0.76f, 0xFFFF9A3A);
        pen.box(fall - 0.012f, -0.4f, fall + 0.012f, 0.76f, 0xFFFFE08A);
        pen.fill(x -> -2f, x -> ground(0, x + slide * 0.05f), Theme.mix(far, 0xFFFF7A28, 0.45f), far);
        pen.fill(x -> -2f, x -> -0.40f, 0xFFFF6A1C, 0xFFFFA63E);
        for (int i = 0; i < 7; i++) {
            float y = -0.46f - i * 0.075f, at = 0.6f * Mth.sin(i * 2.1f + seed + time * 0.18f), len = 0.10f + 0.05f * i;
            pen.box(at - len, y, at + len, y + 0.016f, 0xC0FFE59A);
        }
        pen.fill(x -> -2f, x -> -0.62f + 0.34f * Math.max(0, wave(x + slide * 0.18f, 2.1f, 3)) + 0.10f * Math.abs(x), 0xFF090206, near);
        for (int i = 0; i < 9; i++) { // sparks
            float t = Mth.frac(time * 0.11f + i * 0.37f);
            pen.disc(0.8f * Mth.sin(i * 4.1f + t), -0.45f + t * 1.1f, 0.012f, Theme.alpha(light, 1 - t), Theme.alpha(light, 0.6f * (1 - t)));
        }
    }

    /** The end of everything: pale islands hung in the dark, towers with a light on each. */
    private void isles(Pen pen, float slide, float time) {
        for (int i = 0; i < 46; i++) {
            float a = i * 2.39996f + seed, d = Mth.sqrt(i / 46f) * 0.97f;
            int c = Theme.alpha(0xFF8A78B8, 0.25f + 0.35f * Mth.frac(i * 0.7f) * (0.6f + 0.4f * Mth.sin(time + i)));
            pen.box(Mth.cos(a) * d - 0.012f, Mth.sin(a) * d - 0.012f, Mth.cos(a) * d + 0.012f, Mth.sin(a) * d + 0.012f, c);
        }
        isle(pen, -0.52f - slide * 0.03f, 0.20f, 0.20f, 0.05f, far, Theme.mix(far, high, 0.6f));
        isle(pen, 0.62f - slide * 0.04f, 0.02f, 0.16f, 0.04f, far, Theme.mix(far, high, 0.6f));
        float[][] towers = {{-0.42f, 0.30f}, {-0.17f, 0.46f}, {0.14f, 0.38f}, {0.40f, 0.26f}};
        for (float[] t : towers) {
            float x = t[0] - slide * 0.10f, top = -0.24f + t[1];
            pen.box(x - 0.045f, -0.30f, x + 0.045f, top, 0xFF120C20);
            pen.box(x - 0.045f, -0.30f, x - 0.020f, top, 0xFF241A3C);
            pen.disc(x, top + 0.05f, 0.09f, Theme.alpha(light, 0.45f), light & 0xFFFFFF);
            pen.disc(x, top + 0.05f, 0.025f, 0xFFFFFFFF, light);
        }
        isle(pen, -slide * 0.10f, -0.26f, 0.76f, 0.10f, mid, near);
    }

    private void isle(Pen pen, float x, float y, float half, float thick, int top, int under) {
        pen.fill(at -> {
            float t = (at - x) / half;
            return Math.abs(t) >= 1 ? 9f : y - thick * (3.2f * (float) Math.pow(1 - t * t, 1.4) + 0.6f * wave(at, 9f, 2) * (1 - t * t));
        }, at -> Math.abs((at - x) / half) >= 1 ? -9f : y + thick * 0.45f * (1 - (float) Math.pow((at - x) / half, 4)), under, top);
    }

    /** Draws in the round of the window and nowhere else. */
    private record Pen(BufferBuilder b, Matrix4f m, float cx, float cy, float r, float dim, float alpha) {
        /** Everything between two heights, column by column. */
        void fill(Height from, Height to, int below, int above) {
            for (int i = 0; i < COLUMNS; i++) {
                float x0 = -1 + 2f * i / COLUMNS, x1 = -1 + 2f * (i + 1) / COLUMNS, h0 = round(x0), h1 = round(x1);
                float a0 = Mth.clamp(from.at(x0), -h0, h0), a1 = Mth.clamp(from.at(x1), -h1, h1), b0 = Mth.clamp(to.at(x0), -h0, h0), b1 = Mth.clamp(to.at(x1), -h1, h1);
                if (b0 <= a0 && b1 <= a1) {
                    continue;
                }
                point(x0, a0, below);
                point(x1, a1, below);
                point(x1, Math.max(a1, b1), above);
                point(x0, Math.max(a0, b0), above);
            }
        }

        void box(float x0, float y0, float x1, float y1, int color) {
            int n = Math.max(1, Mth.ceil((x1 - x0) * COLUMNS / 2));
            for (int i = 0; i < n; i++) {
                float a = Mth.clamp(Mth.lerp(i / (float) n, x0, x1), -1, 1), c = Mth.clamp(Mth.lerp((i + 1) / (float) n, x0, x1), -1, 1), h0 = round(a), h1 = round(c);
                point(a, Mth.clamp(y0, -h0, h0), color);
                point(c, Mth.clamp(y0, -h1, h1), color);
                point(c, Mth.clamp(y1, -h1, h1), color);
                point(a, Mth.clamp(y1, -h0, h0), color);
            }
        }

        /** A light, which must lie wholly in the window. */
        void disc(float x, float y, float size, int middle, int edge) {
            if (x * x + y * y > 0.98f) {
                return;
            }
            for (int i = 0; i < 20; i++) {
                float a = i * Mth.TWO_PI / 20, c = (i + 1) * Mth.TWO_PI / 20;
                point(x, y, middle);
                inside(x + Mth.cos(a) * size, y + Mth.sin(a) * size, edge);
                inside(x + Mth.cos(c) * size, y + Mth.sin(c) * size, edge);
                point(x, y, middle);
            }
        }

        private void inside(float x, float y, int color) {
            float d = Mth.sqrt(x * x + y * y);
            point(d > 1 ? x / d : x, d > 1 ? y / d : y, color);
        }

        private static float round(float x) {
            return Mth.sqrt(Math.max(0, 1 - x * x));
        }

        private void point(float x, float y, int c) {
            float d = 1 - Mth.clamp(dim + 0.35f * dim * (x * x + y * y), 0f, 0.94f);
            b.vertex(m, cx + x * r, cy - y * r, 0).color((int) ((c >> 16 & 255) * d + 9 * (1 - d)), (int) ((c >> 8 & 255) * d + 6 * (1 - d)), (int) ((c & 255) * d + 17 * (1 - d)),
                    (int) ((c >>> 24) * alpha)).endVertex();
        }
    }
}
