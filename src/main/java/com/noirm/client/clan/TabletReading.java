package com.noirm.client.clan;

import com.noirm.Noirm;
import com.noirm.clanlife.ClanPackets;
import com.noirm.client.ClientPowers;
import com.noirm.clanlife.NakaLore;
import com.noirm.network.NoirmNetwork;
import com.noirm.network.PowerPackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Reading the Naka tablet: no page, no list. An open Sharingan makes the lines on the stone fall into place; look at the
 * spark where a figure begins and follow its line with your eyes, and it lights up behind your gaze. At its end the stone
 * gives up that chapter. Look away and the light runs back.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class TabletReading {
    /** How far apart the points of a figure are, and how near a gaze must be to its light. */
    static final float STEP = 0.04f, NEAR = 0.17f;
    private static final double REACH = 7;
    private static final int PER_TICK = 2;

    static final Vec2[][] FIGURES = {even(story()), even(flame()), even(pair()), even(guardian()), even(ripples())};

    private static BlockPos stone;
    private static Direction front = Direction.SOUTH;
    private static long seen;
    static int chapter = -1;
    static float at;
    private static int away;
    static int flare, flared = -1;
    /** 0: scratches on a rock, 1: every sign in its place. */
    static float clear, clearBefore;
    static boolean red;

    private TabletReading() {}

    // ================================================================ the figures (x right, y up, in blocks on the stone's face)

    private static Vec2[] curve(int n, java.util.function.Function<Float, Vec2> f) {
        Vec2[] out = new Vec2[n + 1];
        for (int i = 0; i <= n; i++) {
            out[i] = f.apply(i / (float) n);
        }
        return out;
    }

    /** One river that parts and closes round itself: a ring, and the bend that divides it. */
    private static Vec2[] story() {
        return curve(120, t -> {
            if (t < 0.62f) {
                float a = Mth.HALF_PI + Mth.TWO_PI * t / 0.62f;
                return new Vec2(-0.72f + 0.42f * Mth.cos(a), 2.42f + 0.42f * Mth.sin(a));
            }
            float s = (t - 0.62f) / 0.38f;
            float a = s < 0.5f ? Mth.HALF_PI - Mth.TWO_PI * s : Mth.HALF_PI + Mth.TWO_PI * (s - 0.5f);
            float cy = s < 0.5f ? 2.63f : 2.21f;
            return new Vec2(-0.72f + 0.21f * Mth.cos(a), cy + 0.21f * Mth.sin(a));
        });
    }

    private static Vec2[] flame() {
        return line(0.72f, 2.0f, 0.42f, 2.06f, 0.33f, 2.3f, 0.44f, 2.52f, 0.5f, 2.72f, 0.58f, 2.5f, 0.72f, 2.62f, 0.78f, 2.88f, 0.92f, 2.6f, 1.08f, 2.42f, 1.08f, 2.18f,
                0.98f, 2.04f, 0.8f, 2.0f, 0.68f, 2.12f, 0.64f, 2.28f, 0.74f, 2.4f, 0.82f, 2.26f, 0.84f, 2.14f);
    }

    /** Two that are one: a ribbon that never ends. */
    private static Vec2[] pair() {
        return curve(140, t -> {
            float a = Mth.TWO_PI * t + Mth.HALF_PI, k = 1 + Mth.sin(a) * Mth.sin(a);
            return new Vec2(1.0f * Mth.cos(a) / k, 1.5f + 0.95f * Mth.sin(a) * Mth.cos(a) / k);
        });
    }

    /** A horned mask over crossed ribs. */
    private static Vec2[] guardian() {
        return line(-1.14f, 1.02f, -0.98f, 0.72f, -0.92f, 0.44f, -0.72f, 0.22f, -0.52f, 0.44f, -0.46f, 0.72f, -0.3f, 1.02f, -0.5f, 0.9f, -0.62f, 0.78f, -0.72f, 0.92f, -0.82f, 0.78f,
                -0.94f, 0.9f, -0.86f, 0.62f, -0.58f, 0.62f, -0.72f, 0.4f);
    }

    private static Vec2[] ripples() {
        return curve(170, t -> {
            float a = -Mth.HALF_PI + 3 * Mth.TWO_PI * t, r = 0.06f + 0.36f * t;
            return new Vec2(0.72f + r * Mth.cos(a), 0.64f + r * Mth.sin(a));
        });
    }

    private static Vec2[] line(float... xy) {
        Vec2[] out = new Vec2[xy.length / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = new Vec2(xy[2 * i], xy[2 * i + 1]);
        }
        return smooth(out);
    }

    /** Rounds a rough outline (Catmull-Rom). */
    private static Vec2[] smooth(Vec2[] p) {
        int per = 8;
        return curve((p.length - 1) * per, t -> {
            float s = t * (p.length - 1);
            int i = Math.min((int) s, p.length - 2);
            float f = s - i;
            Vec2 a = p[Math.max(0, i - 1)], b = p[i], c = p[i + 1], d = p[Math.min(p.length - 1, i + 2)];
            return new Vec2(Mth.catmullrom(f, a.x, b.x, c.x, d.x), Mth.catmullrom(f, a.y, b.y, c.y, d.y));
        });
    }

    /** The same line, its points all {@link #STEP} apart. */
    private static Vec2[] even(Vec2[] p) {
        java.util.List<Vec2> out = new java.util.ArrayList<>();
        out.add(p[0]);
        float left = STEP;
        for (int i = 1; i < p.length; i++) {
            Vec2 a = p[i - 1], b = p[i];
            float len = Mth.sqrt((b.x - a.x) * (b.x - a.x) + (b.y - a.y) * (b.y - a.y)), at = 0;
            while (len - at >= left && len > 0) {
                at += left;
                left = STEP;
                out.add(new Vec2(Mth.lerp(at / len, a.x, b.x), Mth.lerp(at / len, a.y, b.y)));
            }
            left -= len - at;
        }
        return out.toArray(new Vec2[0]);
    }

    // ================================================================ following

    /** The renderer drew this stone just now. */
    static void near(BlockPos pos, Direction facing, long time) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && (stone == null || pos.equals(stone) || player.distanceToSqr(pos.getCenter()) < player.distanceToSqr(stone.getCenter()) || time - seen > 5)) {
            stone = pos.immutable();
            front = facing;
            seen = time;
        }
    }

    static int stage() {
        PowerPackets.SyncPowers powers = ClientPowers.get();
        return powers == null || !powers.eyesActive() || powers.sharinganStage() <= 0 ? -1 : NakaLore.deepest(powers.sharinganStage(), powers.mangekyo(), powers.eternal());
    }

    /** Where {@code player} looks on the stone's face, or null. */
    private static Vec2 gaze(LocalPlayer player) {
        Vec3 eye = player.getEyePosition().subtract(stone.getX() + 0.5, stone.getY(), stone.getZ() + 0.5), look = player.getViewVector(1f);
        int fx = front.getStepX(), fz = front.getStepZ();
        double x = eye.x * fz - eye.z * fx, z = eye.x * fx + eye.z * fz, dx = look.x * fz - look.z * fx, dz = look.x * fx + look.z * fz;
        if (dz > -0.05 || z < 0.3) {
            return null;
        }
        double t = (z - TabletRenderer.FACE) / -dz;
        return new Vec2((float) (x + dx * t), (float) (eye.y + look.y * t));
    }

    @SubscribeEvent
    public static void readingTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) {
            return;
        }
        clearBefore = clear;
        flare = Math.max(0, flare - 1);
        if (mc.player == null || mc.level == null) {
            stone = null;
            return;
        }
        if (stone == null || mc.level.getGameTime() - seen > 20) {
            chapter = -1;
            clear = 0;
            red = false;
            return;
        }
        int deepest = stage();
        red = deepest >= NakaLore.GUARDIAN;
        clear = Mth.clamp(clear + (deepest >= 0 ? 0.035f : -0.06f), 0f, 1f);
        if (deepest < 0 || clear < 0.9f || mc.screen != null || mc.player.distanceToSqr(stone.getCenter()) > REACH * REACH) {
            chapter = -1;
            at = 0;
            return;
        }
        Vec2 gaze = gaze(mc.player);
        if (gaze == null) {
            away++;
        } else if (chapter < 0) {
            for (int c = 0; c <= deepest; c++) {
                if (near(gaze, FIGURES[c][0], 0.12f) && flare < 40) {
                    chapter = c;
                    at = 0;
                    away = 0;
                }
            }
        } else {
            Vec2[] line = FIGURES[chapter];
            boolean moved = false;
            for (int k = 0; k < PER_TICK && at < line.length - 1 && near(gaze, line[(int) at + 1], NEAR); k++) {
                at++;
                moved = true;
            }
            away = moved || near(gaze, line[(int) at], NEAR * 1.6f) ? 0 : away + 1;
            if (moved && (int) at % 6 == 0) {
                mc.player.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.35f, 0.5f + 0.9f * at / line.length);
            }
            if (at >= line.length - 1) {
                NoirmNetwork.CHANNEL.sendToServer(new ClanPackets.TabletRead(stone, chapter));
                flare = 60;
                flared = chapter;
                chapter = -1;
                at = 0;
                return;
            }
        }
        if (chapter >= 0 && away > 12) { // the light runs back to where it began
            at -= 3;
            if (at <= 0) {
                chapter = -1;
                at = 0;
            }
        }
    }

    /** The square around the block would lie across the signs. */
    @SubscribeEvent
    public static void readingOutline(net.minecraftforge.client.event.RenderHighlightEvent.Block event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getBlockState(event.getTarget().getBlockPos()).is(com.noirm.registry.NoirmBlocks.NAKA_TABLET.get())) {
            event.setCanceled(true);
        }
    }

    private static boolean near(Vec2 a, Vec2 b, float within) {
        return (a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y) < within * within;
    }

    // ================================================================ the room, to eyes that have seen too much

    @SubscribeEvent
    public static void hallColour(ViewportEvent.ComputeFogColor event) {
        Minecraft mc = Minecraft.getInstance();
        if (red && clear > 0 && stone != null && mc.player != null && mc.player.distanceToSqr(stone.getCenter()) < 22 * 22 && Math.abs(mc.player.getY() - stone.getY()) < 8) {
            float k = 0.8f * clear;
            event.setRed(Mth.lerp(k, event.getRed(), 0.20f));
            event.setGreen(Mth.lerp(k, event.getGreen(), 0.01f));
            event.setBlue(Mth.lerp(k, event.getBlue(), 0.03f));
        }
    }

    @SubscribeEvent
    public static void hallFog(ViewportEvent.RenderFog event) {
        Minecraft mc = Minecraft.getInstance();
        if (red && clear > 0 && stone != null && mc.player != null && mc.player.distanceToSqr(stone.getCenter()) < 22 * 22 && Math.abs(mc.player.getY() - stone.getY()) < 8) {
            event.setNearPlaneDistance(Mth.lerp(clear, event.getNearPlaneDistance(), 3f));
            event.setFarPlaneDistance(Mth.lerp(clear, event.getFarPlaneDistance(), 30f));
            event.setCanceled(true);
        }
    }
}
