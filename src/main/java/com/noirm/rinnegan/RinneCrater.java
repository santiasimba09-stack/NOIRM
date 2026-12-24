package com.noirm.rinnegan;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/**
 * The shape of the hole a great art leaves, column by column: a bowl of broken plates that lie as they fell, streaks that all point away from the middle,
 * a lip of torn-up ground, and cracks that run on into the land around it. Nothing here touches the world; {@link GroundWave} asks and digs.
 */
final class RinneCrater {
    /** What a place was made of before: it decides what is left of it. */
    enum Kind { ROCK, SAND, ICE }

    /** The lip ends here, the ruins of houses here (in radii of the hole). */
    static final float LIP = 1.17f, RUINS = 1.42f;
    private static final float PLATE = 7.5f;

    private final int cx, cz, seed;
    final float ground, depth;
    /** How hot it was, 0-1: a push only breaks things, a star melts them. */
    final float heat;
    final Kind kind;
    private final float[] edges = new float[360];
    private final Map<Long, Integer> cracks = new HashMap<>();

    RinneCrater(ServerLevel level, Vec3 at, float ground, float depth, float heat) {
        this(at, ground, depth, heat, kind(level, at));
    }

    static Kind kind(ServerLevel level, Vec3 at) {
        var biome = level.getBiome(BlockPos.containing(at));
        BlockState under = level.getBlockState(BlockPos.containing(at).below());
        return under.is(BlockTags.SAND) || biome.is(BiomeTags.IS_BADLANDS) || biome.is(net.minecraft.world.level.biome.Biomes.DESERT) ? Kind.SAND
                : biome.value().coldEnoughToSnow(BlockPos.containing(at)) ? Kind.ICE : Kind.ROCK;
    }

    /** (The same numbers always give the same hole: whoever comes back to it years later finds its edge again.) */
    RinneCrater(Vec3 at, float ground, float depth, float heat, Kind kind) {
        this.cx = Mth.floor(at.x);
        this.cz = Mth.floor(at.z);
        this.ground = ground;
        this.depth = depth;
        this.heat = heat;
        this.seed = cx * 7349 ^ cz * 9151;
        this.kind = kind;
        for (int i = 0; i < 360; i++) {
            float a = i * Mth.DEG_TO_RAD;
            edges[i] = ground * (1f + 0.05f * Mth.sin(a * 3 + seed % 7) + 0.045f * Mth.sin(a * 7 + 1.3f) + 0.10f * (noise(Mth.cos(a) * 5.5f + 40, Mth.sin(a) * 5.5f + 40) - 0.5f));
        }
        crack();
    }

    // ---------------------------------------------------------------- chance that is always the same in the same place

    private float hash(int x, int z, int salt) {
        int h = x * 374761393 + z * 668265263 + (seed + salt * 1013) * 1274126177;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65535f;
    }

    private float noise(float x, float z) {
        int ix = Mth.floor(x), iz = Mth.floor(z);
        float fx = x - ix, fz = z - iz;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        return Mth.lerp(fz, Mth.lerp(fx, hash(ix, iz, 1), hash(ix + 1, iz, 1)), Mth.lerp(fx, hash(ix, iz + 1, 1), hash(ix + 1, iz + 1, 1)));
    }

    // ---------------------------------------------------------------- its shape

    float edge(int dx, int dz) {
        return edges[Math.floorMod(Math.round((float) Mth.atan2(dz, dx) * Mth.RAD_TO_DEG), 360)];
    }

    /** How far out a column is: 0 in the middle, 1 at the edge. */
    float out(int x, int z) {
        int dx = x - cx, dz = z - cz;
        return Mth.sqrt(dx * dx + dz * dz) / edge(dx, dz);
    }

    /** Everything was blown away from the middle: long rays, light and dark, that begin and end where they like. */
    float streak(int x, int z) {
        float px = x - cx, pz = z - cz, dx = 0.94f * px + 0.34f * pz, dz = 0.94f * pz - 0.34f * px, d = Math.max(1f, Mth.sqrt(dx * dx + dz * dz));
        float a = 11f + ground * 0.13f, rays = 0.68f * noise(dx / d * a + 90.4f, dz / d * a + d / 34f) + 0.32f * noise(dx / d * a * 2.1f + 9.4f, dz / d * a * 2.1f + d / 19f + 50);
        float near = Mth.clamp(1.25f - d / (a * 1.5f), 0f, 1f); // (right in the middle there is no room for rays)
        return Mth.lerp(near, rays, noise(x / 6.5f + 300, z / 6.5f + 300));
    }

    /** The ground has come apart in plates: each lies a little higher or lower than the next, and leans. */
    private float plate(int x, int z) {
        float px = x / PLATE, pz = z / PLATE, best = 99, out = 0;
        int ix = Mth.floor(px), iz = Mth.floor(pz);
        for (int i = -1; i <= 1; i++) {
            for (int j = -1; j <= 1; j++) {
                float mx = ix + i + 0.15f + 0.7f * hash(ix + i, iz + j, 2), mz = iz + j + 0.15f + 0.7f * hash(ix + i, iz + j, 3);
                float d = (mx - px) * (mx - px) + (mz - pz) * (mz - pz);
                if (d < best) {
                    best = d;
                    out = 2f * hash(ix + i, iz + j, 4) - 1f + (px - mx) * 2.4f * (hash(ix + i, iz + j, 5) - 0.5f) + (pz - mz) * 2.4f * (hash(ix + i, iz + j, 6) - 0.5f);
                }
            }
        }
        return out;
    }

    /** How deep a column is dug, {@code u} from the middle. */
    float deep(int x, int z, float u) {
        float bowl = depth * (1f - (float) Math.pow(u, 2.3)), rough = Mth.clamp((1f - u) * 4f, 0.25f, 1f) * Math.min(1f, depth / 9f);
        return Math.max(u < 0.96f ? 1f : 0f, bowl + rough * (1.7f * plate(x, z) + 2.2f * (streak(x, z) - 0.5f)));
    }

    /** How high the lip stands: plates of the old ground, pushed up on edge. */
    int lip(int x, int z, float u) {
        float v = (u - 1f) / (LIP - 1f);
        if (v < 0 || v > 1) {
            return 0;
        }
        return Math.max(0, Math.round((1f - v) * Math.min(4.6f, depth * 0.34f) * (0.45f + 0.9f * hash(Mth.floor(x / 4f), Mth.floor(z / 4f), 7)) + 1.1f * plate(x, z) - 0.4f));
    }

    // ---------------------------------------------------------------- cracks

    private void crack() {
        int many = Mth.clamp(Math.round(ground / 7f), 6, 15);
        for (int i = 0; i < many; i++) {
            float a = (i + 0.7f * hash(i, 0, 8)) * Mth.TWO_PI / many;
            run(a, 0.2f + 0.3f * hash(i, 1, 8), 1.22f + 0.42f * hash(i, 2, 8), 1f + 0.5f * hash(i, 3, 8), i * 31, 2);
        }
    }

    private void run(float a, float from, float to, float wide, int salt, int splits) {
        float bend = 0;
        int steps = Math.round((to - from) * ground / 0.7f), split = splits > 0 ? Math.round(steps * (0.35f + 0.4f * hash(salt, 9, 8))) : -1;
        for (int i = 0; i < steps; i++) {
            float u = Mth.lerp(i / (float) steps, from, to), d = u * ground;
            bend += (noise(i / 7f + salt * 3.1f, salt * 1.7f) - 0.5f) * 0.9f / Math.max(6f, d) * 1.6f;
            float x = cx + Mth.cos(a + bend) * d, z = cz + Mth.sin(a + bend) * d;
            float out = Mth.clamp((u - 1f) / Math.max(0.05f, to - 1f), 0f, 1f), w = wide * (1f - 0.8f * out) * Math.min(1f, ground / 30f + 0.35f);
            int deep = Math.max(1, Math.round((u < 1 ? 2.4f : 7f * (1f - out) + 1f) * Math.min(1f, depth / 10f + 0.2f)));
            int r = Mth.ceil(w);
            for (int bx = -r; bx <= r; bx++) {
                for (int bz = -r; bz <= r; bz++) {
                    if (bx * bx + bz * bz <= w * w + 0.3f) {
                        cracks.merge(BlockPos.asLong(Mth.floor(x) + bx, 0, Mth.floor(z) + bz), deep, Math::max);
                    }
                }
            }
            if (i == split) {
                run(a + bend + (hash(salt, 10, 8) < 0.5f ? 0.16f : -0.16f) * (30f / Math.max(18f, ground) + 0.6f), u, u + (to - u) * 0.8f, wide * 0.7f, salt * 7 + 5, splits - 1);
            }
        }
    }

    /** How far a crack goes down here, 0: there is none. */
    int crack(int x, int z) {
        return cracks.getOrDefault(BlockPos.asLong(x, 0, z), 0);
    }

    /** Does it still glow at the bottom of a crack? */
    boolean glows(int x, int z, float u) {
        return noise(x / 5f + 70, z / 5f) > 0.56f - 0.22f * heat && u < 1.05f + 0.25f * heat && kind != Kind.ICE;
    }

    // ---------------------------------------------------------------- what is left

    /** The ground at the bottom of the hole, {@code u} from its middle; {@code far}: how deep it lies under what was once grass. */
    BlockState floor(int x, int z, float u, float far) {
        float s = streak(x, z), n = noise(x / 4.5f + 11, z / 4.5f + 23), h = hash(x, z, 11);
        float dark = 0.95f - u * 0.75f + 0.5f * heat + (s - 0.5f) * 1.5f + (h - 0.5f) * 0.22f;
        if (ring(x, z, u)) { // the mark of the eye: not steps, only where the rock is burnt
            dark += 0.75f;
        }
        Block block = switch (kind) {
            case SAND -> dark > 1.25f ? heat > 0.5f && n > 0.55f ? Blocks.BROWN_STAINED_GLASS : Blocks.BROWN_TERRACOTTA : dark > 0.95f ? Blocks.PACKED_MUD : dark > 0.7f ? n > 0.5f ? Blocks.CUT_SANDSTONE : Blocks.TERRACOTTA
                    : dark > 0.42f ? Blocks.SMOOTH_SANDSTONE : dark > 0.2f ? Blocks.SANDSTONE : far > 3 ? Blocks.SANDSTONE : Blocks.SAND;
            case ICE -> dark > 1.25f ? Blocks.COBBLED_DEEPSLATE : dark > 0.95f ? Blocks.BLUE_ICE : dark > 0.7f ? n > 0.5f ? Blocks.TUFF : Blocks.PACKED_ICE : dark > 0.42f ? Blocks.ANDESITE : dark > 0.2f ? Blocks.STONE : Blocks.SNOW_BLOCK;
            case ROCK -> dark > 1.35f ? Blocks.BLACKSTONE : dark > 1.12f ? n > 0.5f ? Blocks.BASALT : Blocks.BLACKSTONE : dark > 0.92f ? Blocks.COBBLED_DEEPSLATE : dark > 0.72f ? Blocks.TUFF
                    : dark > 0.52f ? n > 0.52f ? Blocks.ANDESITE : Blocks.COBBLESTONE : dark > 0.34f ? Blocks.STONE : dark > 0.18f ? Blocks.GRAVEL : far > 5 ? Blocks.COBBLESTONE : Blocks.COARSE_DIRT;
        };
        return block.defaultBlockState();
    }

    private boolean ring(int x, int z, float u) {
        float w = u + (noise(x / 9f + 5, z / 9f + 5) - 0.5f) * 0.05f;
        return (Math.abs(w - 0.30f) < 0.016f || Math.abs(w - 0.56f) < 0.014f || Math.abs(w - 0.80f) < 0.012f) && noise(x / 6f + 31, z / 6f + 3) > 0.36f;
    }

    /** What the lip is heaped from. */
    BlockState heaped(int x, int z, boolean top) {
        float n = noise(x / 3.5f + 3, z / 3.5f + 77);
        Block block = switch (kind) {
            case SAND -> n > 0.62f ? Blocks.SMOOTH_SANDSTONE : n > 0.4f ? Blocks.SANDSTONE : Blocks.PACKED_MUD;
            case ICE -> n > 0.6f ? Blocks.PACKED_ICE : n > 0.4f ? Blocks.STONE : top ? Blocks.SNOW_BLOCK : Blocks.DIRT;
            case ROCK -> n > 0.66f ? Blocks.STONE : n > 0.5f ? Blocks.COBBLESTONE : n > 0.38f && !top ? Blocks.TUFF : top ? Blocks.COARSE_DIRT : Blocks.ROOTED_DIRT;
        };
        return block.defaultBlockState();
    }

    /** The bottom of a crack. */
    BlockState bed(int x, int z, float u) {
        return glows(x, z, u) ? Blocks.MAGMA_BLOCK.defaultBlockState() : kind == Kind.SAND ? Blocks.BROWN_TERRACOTTA.defaultBlockState() : Blocks.BLACKSTONE.defaultBlockState();
    }

    /** How dead the grass is outside, 0-1: in rays, as far as the push went. */
    float dead(int x, int z, float u, float far) {
        return Mth.clamp((1f - (u - 1f) / Math.max(0.1f, far - 1f)) * 1.5f + (streak(x, z) - 0.5f) * 2.4f - 0.35f, 0f, 1f);
    }

    /** How many blocks of a wall are left standing outside. */
    float stump(int x, int z, float u) {
        float v = Mth.clamp((u - LIP) / (RUINS - LIP), 0f, 1.6f);
        return 0.6f + 2.4f * noise(x / 2.6f, z / 2.6f) * (0.4f + v) + 6.5f * v * v + 1.2f * hash(x, z, 12);
    }

    float chance(int x, int z, int salt) {
        return hash(x, z, 20 + salt);
    }
}
