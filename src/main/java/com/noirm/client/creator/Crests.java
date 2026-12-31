package com.noirm.client.creator;

import com.noirm.Noirm;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Map;

/**
 * A crest and a colour for every clan ({@code tools/uigen/gen_crests.py}, in the same order). A clan a world made up gets one of 32
 * shapes, a frame round it and a dye from its own name, so it always has the same.
 */
public final class Crests {
    private static final ResourceLocation SHEET = Noirm.id("textures/gui/creator/crests.png");
    private static final int COLS = 8;
    private static final int ROWS = 9;
    private static final int CELL = 128;
    private static final List<String> CLANS = List.of("uchiha", "senju", "hyuga", "uzumaki", "nara", "akimichi", "yamanaka", "aburame", "inuzuka",
            "hatake", "sarutobi", "kaguya", "hozuki", "yuki", "chinoike", "kurama", "fuma", "iburi", "jugo", "kamizuru", "yotsuki", "kazekage",
            "kurogane", "shimura", "hoshigaki", "might", "funato", "hagoromo", "izuno", "kedoin", "tsuchigumo", "wagarashi", "wasabi");
    private static final int SHAPES = 32;
    private static final int FRAMES = 6;
    /** The cloth each clan dyes. */
    private static final Map<String, Integer> DYES = Map.ofEntries(Map.entry("uchiha", 0x8E1F1C), Map.entry("senju", 0x4A6440), Map.entry("hyuga", 0x7C7A9C),
            Map.entry("uzumaki", 0xB5402A), Map.entry("nara", 0x3E4F46), Map.entry("akimichi", 0xA3552B), Map.entry("yamanaka", 0x7A5A92),
            Map.entry("aburame", 0x4B5648), Map.entry("inuzuka", 0x8A4A30), Map.entry("hatake", 0x55606E), Map.entry("sarutobi", 0xA8482A),
            Map.entry("kaguya", 0x6E2F3A), Map.entry("hozuki", 0x3D6D8C), Map.entry("yuki", 0x6C93A8), Map.entry("chinoike", 0x7A1622),
            Map.entry("kurama", 0x5C3F6E), Map.entry("fuma", 0x35506A), Map.entry("iburi", 0x6A6470), Map.entry("jugo", 0x8A6236),
            Map.entry("kamizuru", 0xA67B22), Map.entry("yotsuki", 0x8C7A2E), Map.entry("kazekage", 0xA07A48), Map.entry("kurogane", 0x4C4650),
            Map.entry("shimura", 0x4A4034), Map.entry("hoshigaki", 0x38607A), Map.entry("might", 0x3F7A46), Map.entry("funato", 0x2F5E78),
            Map.entry("hagoromo", 0x8C8468), Map.entry("izuno", 0x6A4A34), Map.entry("kedoin", 0x64508A), Map.entry("tsuchigumo", 0x59402E),
            Map.entry("wagarashi", 0x9C5A28), Map.entry("wasabi", 0x5E7A3A));
    private static final int[] MADE_UP = {0x7A2E2A, 0x35506A, 0x4A6440, 0x6A4A80, 0x96642C, 0x3A6A68, 0x6A5A48, 0x8A3F5A, 0x4A4E6E, 0x7A6A2E};

    private Crests() {}

    /** The clans of the story, in the picture's order. */
    static List<String> clans() {
        return CLANS;
    }

    private static int hash(String clan) {
        int h = clan.hashCode() * 0x9E3779B1;
        return (h ^ h >>> 15) & 0x7FFFFFFF;
    }

    /** The dye of a clan's cloth. */
    public static int colour(String clan) {
        Integer own = DYES.get(clan);
        return own != null ? own : MADE_UP[hash(clan) / 251 % MADE_UP.length];
    }

    /** Draws a clan's crest in one colour. */
    public static void draw(GuiGraphics g, String clan, int x, int y, int size, int argb) {
        int known = CLANS.indexOf(clan);
        if (known >= 0) {
            cell(g, known, x, y, size, argb);
            return;
        }
        int h = hash(clan);
        int in = Math.round(size * 0.16f);
        cell(g, CLANS.size() + h % SHAPES, x + in, y + in, size - in * 2, argb);
        cell(g, CLANS.size() + SHAPES + h / SHAPES % FRAMES, x, y, size, argb);
    }

    /** A clan's crest as a picture of its own: how much of it is there (0 to 255), {@code size} pixels square. */
    public static int[] stencil(String clan, int size) {
        int[] out = new int[size * size];
        try (java.io.InputStream in = net.minecraft.client.Minecraft.getInstance().getResourceManager().open(SHEET);
             com.mojang.blaze3d.platform.NativeImage sheet = com.mojang.blaze3d.platform.NativeImage.read(in)) {
            int known = CLANS.indexOf(clan);
            int h = hash(clan);
            int inset = Math.round(size * 0.16f);
            stencil(out, size, sheet, known >= 0 ? known : CLANS.size() + h % SHAPES, known >= 0 ? 0 : inset);
            if (known < 0) {
                stencil(out, size, sheet, CLANS.size() + SHAPES + h / SHAPES % FRAMES, 0);
            }
        } catch (java.io.IOException e) {
            com.noirm.Noirm.LOGGER.warn("Could not read the crests", e);
        }
        return out;
    }

    private static void stencil(int[] out, int size, com.mojang.blaze3d.platform.NativeImage sheet, int cell, int inset) {
        int n = size - inset * 2;
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                int sum = 0;
                for (int k = 0; k < 4; k++) { // four looks into the bigger picture
                    int sx = (int) ((x + 0.25f + 0.5f * (k & 1)) / n * CELL), sy = (int) ((y + 0.25f + 0.5f * (k >> 1)) / n * CELL);
                    sum += sheet.getPixelRGBA(cell % COLS * CELL + sx, cell / COLS * CELL + sy) >>> 24;
                }
                int i = (y + inset) * size + x + inset;
                out[i] = Math.max(out[i], sum / 4);
            }
        }
    }

    private static void cell(GuiGraphics g, int i, int x, int y, int size, int argb) {
        Desk.tint(g, argb);
        g.blit(SHEET, x, y, size, size, i % COLS * CELL, i / COLS * CELL, CELL, CELL, COLS * CELL, ROWS * CELL);
        Desk.untint(g);
    }
}
