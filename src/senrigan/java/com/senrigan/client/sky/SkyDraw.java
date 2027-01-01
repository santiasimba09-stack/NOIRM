package com.senrigan.client.sky;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.senrigan.Senrigan;
import com.senrigan.SenriganClientConfig;
import com.senrigan.atlas.Noise2;
import com.senrigan.sky.Weather;
import com.senrigan.sky.Weather.Kind;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * What the weathers look like: the wall of cloud, sand or fog you see coming on the horizon (with its lightning), the rainbow
 * of a sun shower, and the sand, snow, leaves and wisps that fly past you. The flying things are one box of dots that repeats
 * round the camera and slides with the wind, drawn in one go, so a thick storm costs about as much as a thin one.
 */
final class SkyDraw {
    private static final ResourceLocation SHEET = Senrigan.id("textures/sky/drift.png");
    private static final Noise2 LUMPS = new Noise2(4711);

    // ------------------------------------------------------------------ the horizon
    private static final Kind[] WALLS = {Kind.STORM, Kind.SAND, Kind.FOG, Kind.SNOW};
    private static final float[] TALL = {260, 125, 50, 150};
    private static final int WAYS = 160, ROWS = 9;
    private static final double[] FAR = {300, 600, 1000, 1500};
    private static final float[][] THICK = new float[4][WAYS], HIGH = new float[4][WAYS], THICKS = new float[4][WAYS], HIGHS = new float[4][WAYS];
    private static int turn;
    private static float most;
    /** The flash inside a far storm: which way, how long still. */
    private static int flashWay, flash, rumble = -1;

    // ------------------------------------------------------------------ what flies past
    private static final int BOX = 28, HALF = BOX / 2;
    private static final int[] ROOF = new int[(BOX + 4) * (BOX + 4)];
    private static int roofX, roofZ;
    /** How far the wind has carried the box, per weather. */
    private static final double[] GONE_X = new double[6], GONE_Z = new double[6], WAS_X = new double[6], WAS_Z = new double[6];
    private static double wind;

    private SkyDraw() {}

    static void clear() {
        for (int k = 0; k < 4; k++) {
            java.util.Arrays.fill(THICK[k], 0);
            java.util.Arrays.fill(HIGH[k], 0);
            java.util.Arrays.fill(THICKS[k], 0);
            java.util.Arrays.fill(HIGHS[k], 0);
        }
        most = 0;
        flash = 0;
        rumble = -1;
    }

    static boolean busy() {
        return most > .01f;
    }

    private static final double[] RUSH = {.35, .62, .03, .5, 0, .24};

    static void tick(Minecraft mc, ClientLevel level) {
        double time = level.getGameTime();
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        wind = Weather.heading(time, SkyClient.salt);
        double gust = .8 + .35 * Math.sin(time * .021) + .2 * Math.sin(time * .073);
        for (int i = 0; i < 6; i++) {
            WAS_X[i] = GONE_X[i];
            WAS_Z[i] = GONE_Z[i];
            GONE_X[i] += Math.cos(wind) * RUSH[i] * gust;
            GONE_Z[i] += Math.sin(wind) * RUSH[i] * gust;
        }
        // The horizon, a tenth of it a tick.
        float top = 0;
        for (int n = 0; n < WAYS / 10; n++) {
            int w = turn++ % WAYS;
            double a = w * Math.PI * 2 / WAYS, cx = Math.cos(a), cz = Math.sin(a);
            for (int k = 0; k < 4; k++) {
                double share = SkyClient.SHARE[WALLS[k].ordinal()] * (1 - com.noirm.client.creator.FirstSight.fair());
                float thick = 0, high = 0;
                if (share > .1) {
                    for (double d : FAR) {
                        float s = Weather.at(WALLS[k], cam.x + cx * d, cam.z + cz * d, time, SkyClient.salt, share);
                        thick = Math.max(thick, s * (float) (1.12 - d / 2100));
                        high = Math.max(high, (float) Math.atan2(TALL[k] * (.3 + .7 * s) * Math.min(1, s * 4), d));
                    }
                }
                double near = SkyClient.coming(WALLS[k]);
                if (near >= 0) {
                    // A called weather comes up over the horizon first, from where the wind blows.
                    float s = (float) Mth.clamp(-Math.cos(a - wind) * 1.5 + near * 1.6, 0, 1);
                    thick = Math.max(thick, s);
                    high = Math.max(high, (float) Math.atan2(TALL[k] * (.4 + .6 * s), 1500 - 1250 * near));
                } else if (WALLS[k] == Kind.FOG) {
                    thick *= Weather.dawn(level.getDayTime());
                }
                THICK[k][w] += (thick - THICK[k][w]) * .12f;
                HIGH[k][w] += (high - HIGH[k][w]) * .12f;
            }
        }
        for (int k = 0; k < 4; k++) {
            for (float f : THICK[k]) {
                top = Math.max(top, f);
            }
        }
        // Rounded off along the ring, one kind a tick: weather has no corners.
        int k0 = (int) (level.getGameTime() & 3);
        for (int w = 0; w < WAYS; w++) {
            float thick = 0, high = 0, all = 0;
            for (int o = -12; o <= 12; o++) {
                float g = (float) Math.exp(-o * o / 50.0);
                int v = (w + o + WAYS) % WAYS;
                thick += THICK[k0][v] * g;
                high += HIGH[k0][v] * g;
                all += g;
            }
            THICKS[k0][w] = thick / all;
            HIGHS[k0][w] = high / all;
        }
        most = top * SenriganClientConfig.WEATHER.get().floatValue();
        thunder(mc, level, cam);
        roofs(level, cam);
    }

    private static void thunder(Minecraft mc, ClientLevel level, Vec3 cam) {
        RandomSource r = level.getRandom();
        flash--;
        float here = SkyClient.FELT[0];
        if (flash < -30 && r.nextInt(here > .5f ? 110 : 60) == 0) {
            int w = r.nextInt(WAYS);
            if (THICK[0][w] > .35f || here > .5f) {
                flashWay = w;
                flash = 7;
                rumble = 12 + r.nextInt(here > .5f ? 20 : 90);
                if (here > .5f && !mc.options.hideLightningFlash().get()) {
                    level.setSkyFlashTime(2);
                }
            }
        }
        if (rumble >= 0 && rumble-- == 0) {
            double a = flashWay * Math.PI * 2 / WAYS;
            float loud = .25f + .75f * here;
            level.playLocalSound(cam.x + Math.cos(a) * 12, cam.y + 6, cam.z + Math.sin(a) * 12, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER,
                    loud, .5f + r.nextFloat() * .25f, false);
        }
    }

    /** The highest thing over each column near the camera, a few columns a tick (nothing flies indoors). */
    private static void roofs(ClientLevel level, Vec3 cam) {
        int x0 = Mth.floor(cam.x) - HALF - 2, z0 = Mth.floor(cam.z) - HALF - 2, n = BOX + 4;
        if (x0 == roofX && z0 == roofZ && level.getGameTime() % 40 != 0) {
            return;
        }
        roofX = x0;
        roofZ = z0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int z = 0; z < n; z++) {
            for (int x = 0; x < n; x++) {
                ROOF[z * n + x] = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x0 + x, z0 + z);
            }
        }
    }

    // ------------------------------------------------------------------ drawing
    static void horizon(PoseStack pose, ClientLevel level, float partial) {
        float shower = SkyClient.felt(Kind.SUN_SHOWER, partial);
        boolean walls = most > .01f && SenriganClientConfig.HORIZON.get();
        if (!walls && shower < .05f) {
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        Matrix4f m = pose.last().pose();
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        if (walls) {
            // Inside a thick weather there is no horizon to see.
            float inside = 0;
            for (Kind k : WALLS) {
                inside = Math.max(inside, SkyClient.felt(k, partial));
            }
            float much = (1 - inside) * (1 - inside) * SenriganClientConfig.WEATHER.get().floatValue(), day = SkyClient.day(level, partial);
            double time = level.getGameTime() + partial;
            for (int k = 3; k >= 0; k--) {
                int kind = k;
                boolean flashes = k == 0 && (flash > 0 || flashed);
                RING[k].draw(m, level.getGameTime() + k, flashes ? 1 : SLOW, () -> wall(b, kind, much, day, time));
            }
            flashed = flash > 0; // (one more time when it is over)
        }
        if (shower > .05f) {
            BOWS.draw(m, level.getGameTime(), 3, () -> rainbow(b, level, partial, shower));
        }
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }

    /** A part of the sky that changes slowly: worked out now and then, kept on the card in between. */
    private static final class Kept {
        private com.mojang.blaze3d.vertex.VertexBuffer buffer;
        private long made = Long.MIN_VALUE;
        private boolean empty = true;

        /** @param time in ticks @param every how many ticks it may stay as it is @param shape fills the builder, or leaves it empty */
        void draw(Matrix4f pose, long time, int every, Runnable shape) {
            long turn = Math.floorDiv(time, every);
            if (turn != made) {
                made = turn;
                BufferBuilder b = Tesselator.getInstance().getBuilder();
                b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                shape.run();
                BufferBuilder.RenderedBuffer drawn = b.endOrDiscardIfEmpty();
                empty = drawn == null;
                if (!empty) {
                    if (buffer == null) {
                        buffer = new com.mojang.blaze3d.vertex.VertexBuffer(com.mojang.blaze3d.vertex.VertexBuffer.Usage.DYNAMIC);
                    }
                    buffer.bind();
                    buffer.upload(drawn);
                }
            }
            if (!empty) {
                buffer.bind();
                buffer.drawWithShader(new Matrix4f(RenderSystem.getModelViewMatrix()).mul(pose), RenderSystem.getProjectionMatrix(), RenderSystem.getShader());
            }
            com.mojang.blaze3d.vertex.VertexBuffer.unbind();
        }
    }

    /** The walls drift so slowly that five pictures a second are as good as sixty. */
    private static final int SLOW = 4;
    private static final Kept[] RING = {new Kept(), new Kept(), new Kept(), new Kept()};
    private static final Kept BOWS = new Kept();
    private static boolean flashed;
    /** One wall's points, worked out once each: x, y, z, and red, green, blue, alpha. */
    private static final float[] POINTS = new float[WAYS * (ROWS + 1) * 7];

    private static void wall(BufferBuilder b, int k, float much, float day, double time) {
        float r, g, bl;
        switch (WALLS[k]) {
            case STORM -> {
                r = .17f;
                g = .19f;
                bl = .25f;
            }
            case SAND -> {
                r = SkyClient.dustR * .92f;
                g = SkyClient.dustG * .88f;
                bl = SkyClient.dustB * .82f;
            }
            case FOG -> {
                r = .87f;
                g = .9f;
                bl = .93f;
            }
            default -> {
                r = .74f;
                g = .8f;
                bl = .88f;
            }
        }
        float light = day * .85f + .15f;
        for (int w = 0; w < WAYS; w++) {
            if (THICKS[k][w] < .01f && THICKS[k][(w + 1) % WAYS] < .01f && THICKS[k][(w + WAYS - 1) % WAYS] < .01f) {
                continue;
            }
            for (int row = 0; row <= ROWS; row++) {
                point(k, w, row, much, r, g, bl, light, time);
            }
        }
        for (int w = 0; w < WAYS; w++) {
            int v = (w + 1) % WAYS;
            if (THICKS[k][w] < .01f && THICKS[k][v] < .01f) {
                continue;
            }
            for (int row = 0; row < ROWS; row++) {
                put(b, w, row);
                put(b, v, row);
                put(b, v, row + 1);
                put(b, w, row + 1);
            }
        }
    }

    private static void put(BufferBuilder b, int w, int row) {
        int o = (w * (ROWS + 1) + row) * 7;
        b.vertex(POINTS[o], POINTS[o + 1], POINTS[o + 2]).color(POINTS[o + 3], POINTS[o + 4], POINTS[o + 5], POINTS[o + 6]).endVertex();
    }

    private static void point(int k, int w, int row, float much, float r, float g, float bl, float light, double time) {
        double a = w * Math.PI * 2 / WAYS, ca = Math.cos(a), sa = Math.sin(a);
        float t = row / (float) ROWS;
        // The top edge boils: round lumps that rise and drift.
        double lump = LUMPS.at(ca * 4 + time * .0006, sa * 4 + k * 9) * .65 + LUMPS.at(ca * 10 - time * .0011, sa * 10 + k * 5) * .35;
        double up = -.09 + (HIGHS[k][w] * (1 + .3 * lump) + .09) * t;
        double shade = LUMPS.at(ca * 11 + time * .0004, sa * 11 + t * 2.6 + k) * .5 + LUMPS.at(ca * 26, sa * 26 + t * 6 - time * .0015) * .3;
        float lit = light * (float) (1 + (k == 0 ? .30 : .12) * shade + (k == 0 ? .55 : .1) * t * t);
        float alpha = Math.min(1, THICKS[k][w] * 1.25f) * much * (row == ROWS ? 0 : 1 - .35f * t * t) * foot(t) * (k == 2 ? .85f : 1);
        if (k == 0 && flash > 0) {
            int d = Math.abs(w - flashWay);
            d = Math.min(d, WAYS - d);
            if (d < 9 && (flash & 2) != 0) {
                float f = (1 - d / 9f) * (.5f + .5f * (float) shade + .5f) * .9f;
                r += (.80f - r) * f;
                g += (.84f - g) * f;
                bl += (1f - bl) * f;
                lit = Math.max(lit, lit * (1 - f) + f);
            }
        }
        double c = Math.cos(up) * 90;
        int o = (w * (ROWS + 1) + row) * 7;
        POINTS[o] = (float) (ca * c);
        POINTS[o + 1] = (float) (Math.sin(up) * 90);
        POINTS[o + 2] = (float) (sa * c);
        POINTS[o + 3] = Mth.clamp(r * lit, 0, 1);
        POINTS[o + 4] = Mth.clamp(g * lit, 0, 1);
        POINTS[o + 5] = Mth.clamp(bl * lit, 0, 1);
        POINTS[o + 6] = alpha;
    }

    /** Its foot is lost in the haze, so it stands behind the land instead of floating over it. */
    private static float foot(float t) {
        float f = Math.min(1, t / .42f);
        return f * f * (3 - 2 * f);
    }

    private static final int[] BOW = {0xE8443C, 0xF08A34, 0xF4D84A, 0x63C35C, 0x4A9BE0, 0x5A5FD0, 0x9A55C4};

    private static void rainbow(BufferBuilder b, ClientLevel level, float partial, float much) {
        // Always opposite the sun, 42 degrees round its shadow: high in the morning's west, gone at noon.
        double sun = level.getTimeOfDay(partial) * Math.PI * 2;
        double sx = Math.sin(sun), sy = -Math.cos(sun);
        float show = much * (float) Mth.clamp(-sy * 5, 0, 1);
        if (show < .02f) {
            return;
        }
        // Two directions square to the shadow point (sx, sy, 0).
        double ux = -sy, uy = sx;
        for (int bow = 0; bow < 2; bow++) {
            for (int i = 0; i < 96; i++) {
                for (int c = -1; c < 7; c++) {
                    for (int q = 0; q < 4; q++) {
                        int at = i + (q == 1 || q == 2 ? 1 : 0), band = c + (q > 1 ? 1 : 0);
                        double p = at * Math.PI * 2 / 96, r = Math.toRadians(bow == 0 ? 43.4 - band * .42 : 50.6 + band * .6);
                        double cr = Math.cos(r), sr = Math.sin(r);
                        double x = sx * cr + ux * sr * Math.cos(p), y = sy * cr + uy * sr * Math.cos(p), z = sr * Math.sin(p);
                        int hue = BOW[Mth.clamp(band, 0, 6)];
                        float al = band < 0 || band > 6 ? 0 : (bow == 0 ? .42f : .15f) * show * (float) Mth.clamp((y + .06) * 6, 0, 1);
                        b.vertex((float) x * 88, (float) y * 88, (float) z * 88).color((hue >> 16 & 255) / 255f, (hue >> 8 & 255) / 255f, (hue & 255) / 255f, al).endVertex();
                    }
                }
            }
        }
    }

    static void drift(PoseStack pose, Camera camera, Vec3 cam, ClientLevel level, float partial) {
        double many = SenriganClientConfig.DRIFT.get();
        float any = 0;
        for (Kind k : Weather.KINDS) {
            any = Math.max(any, k == Kind.SUN_SHOWER ? 0 : SkyClient.felt(k, partial));
        }
        if (any < .02f || many <= 0) {
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, SHEET);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        Matrix4f m = pose.last().pose();
        float day = SkyClient.day(level, partial) * .85f + .15f;
        Flight f = new Flight(b, m, camera, cam, level.getGameTime() + partial, day, partial);
        float sand = SkyClient.felt(Kind.SAND, partial), snow = SkyClient.felt(Kind.SNOW, partial), storm = SkyClient.felt(Kind.STORM, partial),
                leaf = SkyClient.felt(Kind.LEAVES, partial), fog = SkyClient.felt(Kind.FOG, partial);
        float dr = SkyClient.dustR, dg = SkyClient.dustG, db = SkyClient.dustB;
        f.fly(Kind.SAND, (int) (60 * sand * many), 6, 1.9f, 5.2f, .30f * sand, dr * .74f, dg * .68f, db * .62f, 0);
        f.fly(Kind.SAND, (int) (700 * sand * many), 4, .05f, .2f, .9f, dr * .66f, dg * .58f, db * .48f, -.01);
        f.fly(Kind.SAND, (int) (500 * sand * many), 4, .045f, .2f, .9f, 1, .95f, .82f, -.012);
        f.fly(Kind.SAND, (int) (90 * sand * many), 7, .05f, 2.6f, .5f, 1, .95f, .84f, 0);
        f.fly(Kind.SNOW, (int) (800 * snow * many), 5, .05f, .08f, .95f, 1, 1, 1, -.09);
        f.fly(Kind.SNOW, (int) (60 * snow * many), 6, 2f, 3.4f, .16f * snow, .93f, .96f, 1, 0);
        f.fly(Kind.STORM, (int) (70 * storm * many), 7, .025f, 1.5f, .28f, .85f, .9f, 1, 0);
        f.fly(Kind.FOG, (int) (46 * fog * many), 6, 2.6f, 4.6f, .11f * fog, .92f, .94f, .96f, 0);
        f.leaves((int) (260 * leaf * many) + (int) (40 * storm * many));
        BufferUploader.drawWithShader(b.end());
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }

    /** One frame's worth of flying things. */
    private static final class Flight {
        final BufferBuilder b;
        final Matrix4f m;
        final Vec3 cam;
        final double time;
        final float day, partial;
        final Vector3f left, up;
        long seed;

        Flight(BufferBuilder b, Matrix4f m, Camera camera, Vec3 cam, double time, float day, float partial) {
            this.b = b;
            this.m = m;
            this.cam = cam;
            this.time = time;
            this.day = day;
            this.partial = partial;
            left = camera.getLeftVector();
            up = camera.getUpVector();
        }

        double next() {
            seed = seed * 6364136223846793005L + 1442695040888963407L;
            return (seed >>> 33) / (double) (1L << 31);
        }

        /** Where a dot of the box is now, seen from the camera. */
        static double wrap(double at) {
            return at - Math.floor(at / BOX + .5) * BOX;
        }

        boolean open(double x, double y, double z) {
            int cx = Mth.floor(cam.x + x) - roofX, cz = Mth.floor(cam.z + z) - roofZ, n = BOX + 4;
            return cx >= 0 && cz >= 0 && cx < n && cz < n && cam.y + y > ROOF[cz * n + cx] + .05;
        }

        void fly(Kind kind, int count, int cell, float thin, float length, float alpha, float r, float g, float bl, double fall) {
            int k = kind.ordinal();
            double gx = Mth.lerp(partial, WAS_X[k], GONE_X[k]), gz = Mth.lerp(partial, WAS_Z[k], GONE_Z[k]);
            seed = kind.ordinal() * 31L + cell;
            boolean soft = cell == 6;
            for (int i = 0; i < count; i++) {
                double fast = .8 + .5 * next(), px = next() * BOX, py = next() * BOX, pz = next() * BOX, p = next() * 6.3, size = .6 + .8 * next(), shade = .86 + .14 * next();
                double x = wrap(px + gx * fast - cam.x), z = wrap(pz + gz * fast - cam.z);
                double y = wrap(py + fall * time * fast + Math.sin(time * .06 + p) * .5 - cam.y);
                double far = Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z)));
                float al = alpha * (float) Mth.clamp((HALF - far) / 3, 0, 1);
                if (soft) {
                    // Wisps never fill the lens.
                    al *= (float) Mth.clamp((Math.sqrt(x * x + y * y + z * z) - 3) / 4, 0, 1);
                }
                if (al < .01f || !open(x, y, z)) {
                    continue;
                }
                float w = (float) (length * size / 2), h = (float) (thin * size / 2) * (soft ? 1 : 1.2f);
                float vr = Math.min(1, r * day * (float) shade), vg = Math.min(1, g * day * (float) shade), vb = Math.min(1, bl * day * (float) shade);
                if (soft) {
                    quad(cell, x, y, z, left.x * w, left.y * w, left.z * w, up.x * h, up.y * h, up.z * h, vr, vg, vb, al);
                } else {
                    // Drawn out along the wind, turned to face you.
                    double ax = Math.cos(wind), az = Math.sin(wind), ay = fall * 1.5 / Math.max(.1, RUSH[k]);
                    double nx = ay * z - az * y, ny = az * x - ax * z, nz = ax * y - ay * x, l = Math.sqrt(nx * nx + ny * ny + nz * nz);
                    if (l > 1e-4) {
                        h /= (float) l;
                        quad(cell, x, y, z, ax * w, ay * w, az * w, nx * h, ny * h, nz * h, vr, vg, vb, al);
                    }
                }
            }
        }

        void leaves(int count) {
            int k = Kind.LEAVES.ordinal();
            double gx = Mth.lerp(partial, WAS_X[k], GONE_X[k]), gz = Mth.lerp(partial, WAS_Z[k], GONE_Z[k]);
            int[] hues = SkyClient.climate.leaves();
            boolean petal = (hues[0] >> 16 & 255) > 0xE8 && (hues[0] & 255) > 0xA0, maple = !petal && (hues[0] >> 16 & 255) > 0xD0 && (hues[0] & 255) < 0x40;
            seed = 99;
            for (int i = 0; i < count; i++) {
                double fast = .7 + .7 * next(), px = next() * BOX, py = next() * BOX, pz = next() * BOX, p = next() * 6.3, spin = .09 + .16 * next(), size = .09 + .08 * next();
                int hue = hues[(int) (next() * hues.length)], cell = petal ? 3 : maple ? 1 : next() < .5 ? 0 : 2;
                double x = wrap(px + gx * fast + Math.sin(time * .05 + p) * .9 - cam.x), z = wrap(pz + gz * fast + Math.cos(time * .043 + p) * .9 - cam.z);
                double y = wrap(py - .028 * time * fast + Math.sin(time * .08 + p * 2) * .6 - cam.y);
                double far = Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z)));
                float al = (float) Mth.clamp((HALF - far) / 2.5, 0, 1);
                if (al < .02f || !open(x, y, z)) {
                    continue;
                }
                // Tumbling: a flat leaf turning about two axes.
                double a = time * spin + p, c = time * spin * .6 + p * 1.7, ca = Math.cos(a), sa = Math.sin(a), cc = Math.cos(c), sc = Math.sin(c);
                float lit = day * (float) (.8 + .2 * sc);
                quad(cell, x, y, z, ca * size, sa * cc * size, sa * sc * size, -sa * size, ca * cc * size, ca * sc * size,
                        (hue >> 16 & 255) / 255f * lit, (hue >> 8 & 255) / 255f * lit, (hue & 255) / 255f * lit, al);
            }
        }

        private void quad(int cell, double x, double y, double z, double ax, double ay, double az, double bx, double by, double bz, float r, float g, float bl, float al) {
            float u = (cell & 3) / 4f, v = (cell >> 2) / 2f;
            b.vertex(m, (float) (x - ax - bx), (float) (y - ay - by), (float) (z - az - bz)).uv(u, v + .5f).color(r, g, bl, al).endVertex();
            b.vertex(m, (float) (x + ax - bx), (float) (y + ay - by), (float) (z + az - bz)).uv(u + .25f, v + .5f).color(r, g, bl, al).endVertex();
            b.vertex(m, (float) (x + ax + bx), (float) (y + ay + by), (float) (z + az + bz)).uv(u + .25f, v).color(r, g, bl, al).endVertex();
            b.vertex(m, (float) (x - ax + bx), (float) (y - ay + by), (float) (z - az + bz)).uv(u, v).color(r, g, bl, al).endVertex();
        }
    }
}
