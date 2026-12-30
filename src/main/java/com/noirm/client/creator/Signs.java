package com.noirm.client.creator;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.noirm.Noirm;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Signs written with a brush ({@code tools/uigen/gen_glyphs.py}), one for each birth, origin and dream, and the ink pictures of childhood. */
final class Signs {
    private static final ResourceLocation SHEET = Noirm.id("textures/gui/creator/glyphs.png");
    private static final ResourceLocation SCENES = Noirm.id("textures/gui/creator/scenes.png");
    /** The pictures in {@code tools/uigen/gen_scenes.py}'s order. */
    private static final List<String> MOMENTS = List.of("river", "stray", "storm", "academy", "bully", "scroll", "bells", "exam", "grave");
    private static final int SCENE_W = 678;
    private static final int SCENE_H = 174;
    private static final Map<String, Integer> PLACES = new HashMap<>();
    private static int cell = 96;
    private static int columns = 8;
    private static int rows = 6;

    static {
        try (InputStream in = Signs.class.getResourceAsStream("/assets/noirm/textures/gui/creator/glyphs.json")) {
            JsonObject file = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            cell = file.get("cell").getAsInt();
            columns = file.get("columns").getAsInt();
            rows = file.get("rows").getAsInt();
            file.getAsJsonArray("signs").forEach(s -> PLACES.put(s.getAsString(), PLACES.size()));
        } catch (Exception e) {
            Noirm.LOGGER.error("Could not read the creator's signs", e);
        }
    }

    private Signs() {}

    static boolean known(String sign) {
        return PLACES.containsKey(sign);
    }

    static void draw(GuiGraphics g, String sign, int x, int y, int size, int argb) {
        Integer i = PLACES.getOrDefault(sign, PLACES.get("unknown"));
        if (i == null) {
            return;
        }
        Desk.tint(g, argb);
        g.blit(SHEET, x, y, size, size, i % columns * cell, i / columns * cell, cell, cell, columns * cell, rows * cell);
        Desk.untint(g);
    }

    /** A moment's picture, {@code w} wide; returns its height. */
    static int scene(GuiGraphics g, String moment, int x, int y, int w, float a) {
        int h = Math.round(w * SCENE_H / (float) SCENE_W);
        int i = MOMENTS.indexOf(moment);
        if (i >= 0) {
            Desk.tint(g, Desk.alpha(0xFFFFFF, a));
            g.blit(SCENES, x, y, w, h, 0, i * SCENE_H, SCENE_W, SCENE_H, SCENE_W, SCENE_H * MOMENTS.size());
            Desk.untint(g);
        }
        return h;
    }
}
