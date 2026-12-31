package com.senrigan.client.life;

import com.senrigan.life.Seasons;
import net.minecraft.client.Minecraft;

/** What the season does to the green of the land. The land is drawn anew a little at a time when the colours have moved on. */
public final class SeasonColours {
    /** Spring, summer, autumn, winter: the colour leaves and grass lean to, and how far (in winter they are white with frost). */
    private static final int[] LEAF = {0x9CCB5E, 0x4F8F3A, 0xF5963A, 0xE4EAEC}, GRASS = {0x92C95A, 0x6FA544, 0xC9A548, 0xF2F6FA};
    private static final float[] LEAF_BY = {.30f, 0, .85f, .78f}, GRASS_BY = {.22f, 0, .62f, .88f};
    /** What the land was last drawn with. */
    private static float drawn = -1;

    private SeasonColours() {}

    public static void now(float at) {
        Seasons.now = at;
        if (at < 0 != drawn < 0 || at >= 0 && Math.abs(at - drawn) > .12f) {
            drawn = at;
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.player == null) {
                return;
            }
            mc.level.clearTintCaches();
            com.senrigan.client.far.FarView.again();
            int view = mc.options.getEffectiveRenderDistance(), cx = mc.player.chunkPosition().x, cz = mc.player.chunkPosition().z;
            for (int x = -view; x <= view; x++) {
                for (int z = -view; z <= view; z++) {
                    for (int y = 3; y < mc.level.getMaxSection(); y++) {
                        mc.levelRenderer.setSectionDirty(cx + x, y, cz + z);
                    }
                }
            }
        }
    }

    public static int grass(int was, float warmth) {
        return turn(was, warmth, GRASS, GRASS_BY);
    }

    public static int leaves(int was, float warmth) {
        return turn(was, warmth, LEAF, LEAF_BY);
    }

    private static int turn(int was, float warmth, int[] to, float[] by) {
        if (drawn < 0 || warmth >= .95f || warmth < .1f) {
            return was;
        }
        int a = (int) drawn % 4, b = (a + 1) % 4;
        float k = drawn - (int) drawn;
        k = k * k * (3 - 2 * k);
        float share = by[a] + (by[b] - by[a]) * k, wa = by[a] * (1 - k) + 1e-4f, wb = by[b] * k + 1e-4f;
        int out = 0;
        for (int s = 0; s <= 16; s += 8) {
            float goal = ((to[a] >> s & 255) * wa + (to[b] >> s & 255) * wb) / (wa + wb);
            out |= Math.round((was >> s & 255) * (1 - share) + goal * share) << s;
        }
        return out;
    }
}
