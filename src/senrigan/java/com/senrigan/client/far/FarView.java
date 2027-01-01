package com.senrigan.client.far;

import com.noirm.client.ClientPowers;
import com.noirm.client.eyes.ClientEyes;
import com.noirm.client.speed.Speed;
import com.noirm.speed.SpeedSettings;
import com.senrigan.Senrigan;
import com.senrigan.SenriganClientConfig;
import com.senrigan.far.FarCell;
import com.senrigan.far.FarReader;
import com.senrigan.far.FarSeen;
import com.senrigan.far.FarStore;
import com.senrigan.far.FarTile;
import com.senrigan.world.AtlasMap;
import com.senrigan.world.FarLand;
import com.senrigan.world.SenriganGenerator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The far view of the world you are in: starts and stops it, keeps count of where near land stands, and hands each frame to {@link FarDraw}. */
@Mod.EventBusSubscriber(modid = Senrigan.ID, value = Dist.CLIENT)
public final class FarView {
    private static ClientLevel world;
    private static FarTree tree;
    private static FarGpu gpu;
    private static FarDraw draw;
    private static FarLook look;
    private static FarStore store;
    private static AtlasMap map;
    /** Reads what the game has on disk, or null where there is none. */
    private static FarReader disk;
    private static Sparks sparks;
    private static MistWall wall = new MistWall();
    private static int looked;
    /** Remembering happens here, one thing after the other. */
    private static final ExecutorService MEMORY = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Senrigan memory");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    private static final Set<ChunkPos> changed = ConcurrentHashMap.newKeySet();
    private static long lastFrame;
    private static final FarDraw.Air AIR = new FarDraw.Air();
    static double drawMs;
    /** A resource pack or the season changed: pictures and shaders are read again. */
    private static volatile boolean again;

    public static void again() {
        again = true;
    }

    private FarView() {}

    /** Blocks the far view reaches, 0 when it is off. */
    public static int range() {
        return SenriganClientConfig.FAR.get() * 1000;
    }

    /** Whether far land is being drawn now. */
    public static boolean on() {
        return tree != null && range() > 0 && draw != null && !draw.broken;
    }

    // ================================================================ starting and stopping

    @SubscribeEvent
    public static void farTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        com.senrigan.world.AtlasMap.breathe();
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != world || world != null && range() == 0 && tree != null) {
            stop();
            world = mc.level;
        }
        if (world != null && tree == null && range() > 0 && world.dimension() == Level.OVERWORLD && (draw == null || !draw.broken)) {
            FarStore found = find(mc);
            if (found != null) {
                if (draw == null) {
                    draw = new FarDraw();
                }
                if (draw.broken) {
                    return;
                }
                changed.clear();
                looked = 0;
                if (sparks == null) {
                    sparks = new Sparks();
                }
                gpu = new FarGpu(SenriganClientConfig.FAR_MEMORY.get());
                look = new FarLook();
                java.util.Arrays.fill(NEAR, 0);
                nearX = NOWHERE;
                store = found;
                tree = new FarTree(store, gpu, Mth.clamp(Runtime.getRuntime().availableProcessors() / 3, 1, 4));
            }
        }
        OtherHorizon.rest(tree != null);
        if (tree != null && !mc.isPaused()) {
            near(mc);
            Sights.tick(mc, world);
            if (looked-- <= 0) {
                looked = 200;
                Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
                AtlasMap m = map;
                FarStore s = store;
                int range = range();
                later(() -> Sights.look(m, s, wall, Mth.floor(eye.x), Mth.floor(eye.z), range));
            }
            if (disk != null) {
                Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
                disk.tick(eye.x, eye.z, range(), (x, z) -> HERE.containsKey(ChunkPos.asLong(x, z)));
                for (long r; (r = disk.news()) != Long.MIN_VALUE; ) {
                    tree.changed(3, ChunkPos.getX(r) << 1, ChunkPos.getZ(r) << 1); // 256 blocks a tile
                    tree.changed(3, (ChunkPos.getX(r) << 1) + 1, ChunkPos.getZ(r) << 1);
                    tree.changed(3, ChunkPos.getX(r) << 1, (ChunkPos.getZ(r) << 1) + 1);
                    tree.changed(3, (ChunkPos.getX(r) << 1) + 1, (ChunkPos.getZ(r) << 1) + 1);
                }
            }
            if (world.getGameTime() % 20 == 0) {
                for (var it = changed.iterator(); it.hasNext(); it.remove()) {
                    ChunkPos p = it.next();
                    tree.changed(0, p.x >> 1, p.z >> 1);
                }
            }
            if (world.getGameTime() % 2400 == 0) {
                later(store::save);
            }
        }
    }

    /** The chunks that are here now. */
    private static final Map<Long, LevelChunk> HERE = new ConcurrentHashMap<>();
    private static LevelAccessor hereOf;

    @SubscribeEvent
    public static void farCame(ChunkEvent.Load event) {
        if (event.getLevel().isClientSide() && event.getChunk() instanceof LevelChunk chunk && !chunk.isEmpty()) {
            if (hereOf != event.getLevel()) {
                HERE.clear();
                hereOf = event.getLevel();
            }
            HERE.put(chunk.getPos().toLong(), chunk);
        }
    }

    /** A piece of land is left behind: it is remembered as it is now. */
    public static void left(int x, int z) {
        LevelChunk chunk = HERE.remove(ChunkPos.asLong(x, z));
        if (chunk != null && store != null && chunk.getLevel() == world) {
            remember(chunk);
        }
    }

    private static void remember(LevelChunk chunk) {
        FarStore to = store;
        FarSeen seen = new FarSeen(chunk);
        later(() -> {
            try {
                FarCell c = seen.cell();
                if (c != null && to.keep(seen.pos.x, seen.pos.z, c)) {
                    changed.add(seen.pos);
                }
            } catch (RuntimeException e) {
                Senrigan.LOG.error("Can't remember the land at {}", seen.pos, e);
            }
        });
    }

    /** Leaving the world: everything in sight is remembered. */
    @SubscribeEvent
    public static void farLeave(LevelEvent.Unload event) {
        if (store != null && event.getLevel() == world) {
            HERE.values().forEach(FarView::remember);
            stop();
        }
        if (event.getLevel() == hereOf) {
            HERE.clear();
            hereOf = null;
        }
    }

    private static FarStore find(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        map = null;
        disk = null;
        if (world.getMinBuildHeight() < FarTile.BOTTOM || world.getMaxBuildHeight() > FarTile.BOTTOM + 576) {
            return null;
        }
        FarStore s;
        if (server == null) { // somebody else's world: what you have seen of it
            var where = mc.getCurrentServer();
            if (where == null || OtherHorizon.here()) {
                return null;
            }
            s = new FarStore(mc.gameDirectory.toPath().resolve("senrigan").resolve("far").resolve(where.ip.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9.-]", "_")), null);
        } else {
            if (server.overworld() == null) {
                return null;
            }
            boolean ours = server.overworld().getChunkSource().getGenerator() instanceof SenriganGenerator;
            if (!ours && OtherHorizon.here()) {
                return null; // other worlds stay with Distant Horizons when it is there
            }
            map = ours ? SenriganGenerator.map(server.overworld().getChunkSource().randomState()) : null;
            var root = server.getWorldPath(LevelResource.ROOT);
            s = new FarStore(root.resolve("senrigan").resolve("far"), ours ? new FarLand(map, com.senrigan.world.SenriganBiomes.names()) : null);
            disk = new FarReader(root.resolve("region"), root.resolve("senrigan").resolve("far"), s);
        }
        later(() -> s.tidy(SenriganClientConfig.FAR_DISK.get() * 1000000L));
        return s;
    }

    private static void later(Runnable what) {
        MEMORY.execute(() -> {
            try {
                what.run();
            } catch (RuntimeException e) {
                Senrigan.LOG.error("The far view lost a thought", e);
            }
        });
    }

    private static void stop() {
        if (disk != null) {
            disk.close();
            disk = null;
        }
        if (tree != null) {
            FarStore s = store;
            later(s::save);
            store = null;
            Sights.clear();
            tree.close();
            gpu.close();
            look.close();
            tree = null;
            gpu = null;
            look = null;
        }
    }

    // ================================================================ where the near world stands

    /** The speed page's four levels, from Low to Insane: how much wider a step of far land may be. */
    private static final double[] FINER = {2, 1.35, 1, .7};
    private static float eyes;
    private static final float[] NEAR = new float[FarDraw.SQUARE * FarDraw.SQUARE];
    private static final int NOWHERE = 99_999_999;
    private static int nearX = NOWHERE, nearZ, nearR;
    private static double eyeY, deep;

    /**
     * A chunk has taken over when it is there and drawn; it melts in over half a second. Only the squares round the near world are looked at,
     * and those that have long taken over one tick in eight.
     */
    private static void near(Minecraft mc) {
        ByteBuffer out = draw.squares();
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        int cx = Mth.floor(eye.x) >> 4, cz = Mth.floor(eye.z) >> 4, r = Math.min(62, mc.options.getEffectiveRenderDistance());
        if (Math.abs(cx - nearX) > 1 || Math.abs(cz - nearZ) > 1 || r != nearR) { // a great step, or another view distance
            for (int k = 0; k < NEAR.length; k++) {
                int dx = wrap(k % FarDraw.SQUARE - cx), dz = wrap(k / FarDraw.SQUARE - cz);
                if (dx * dx + dz * dz > (r + 1) * (r + 1)) {
                    NEAR[k] = 0;
                }
                out.put(k, (byte) (int) (NEAR[k] * 255));
            }
            draw.moved = true;
        }
        nearX = cx;
        nearZ = cz;
        nearR = r;
        eyeY = eye.y;
        deep = r * 16 - 20;
        int turn = (int) (world.getGameTime() & 7), reach = Math.min(63, r + 3);
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int dz = -reach; dz <= reach; dz++) {
            for (int dx = -reach; dx <= reach; dx++) {
                int x = cx + dx, z = cz + dz, k = (z & FarDraw.SQUARE - 1) * FarDraw.SQUARE + (x & FarDraw.SQUARE - 1), far = dx * dx + dz * dz;
                float was = NEAR[k];
                if (far > r * r && was == 0 || was == 1 && far <= r * r && (x + z * 3 & 7) != turn) {
                    continue;
                }
                boolean there = far <= r * r && drawn(mc, x, z, at);
                float now = there ? Math.min(1, was + .1f) : far > (r + 1) * (r + 1) ? 0 : Math.max(0, was - .25f);
                if (now != was) {
                    NEAR[k] = now;
                    draw.moved = true;
                    out.put(k, (byte) (int) (now * 255));
                }
            }
        }
    }

    private static boolean drawn(Minecraft mc, int x, int z, BlockPos.MutableBlockPos at) {
        var chunk = world.getChunkSource().getChunkNow(x, z);
        if (chunk == null) {
            return false;
        }
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        for (int p = 0; p < 16; p++) {
            int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, (p & 3) * 5, (p >> 2) * 5);
            low = Math.min(low, top);
            high = Math.max(high, top);
        }
        if (Math.abs(low - eyeY) > deep) {
            return false; // speed mods leave out what lies farther below than you can see ahead
        }
        for (int y = Math.max(world.getMinBuildHeight(), low); ; y += 16) { // every height the surface runs through
            at.set((x << 4) + 8, Math.min(y, high), (z << 4) + 8);
            if (!mc.levelRenderer.isChunkCompiled(at)) {
                return false;
            }
            if (y >= high) {
                break;
            }
        }
        return true;
    }

    private static int wrap(int d) {
        return (d + 64 & 127) - 64;
    }

    // ================================================================ the frame

    /** The near world no longer ends in fog. Whoever wants fog nearer than that (mist, water, dreams) has spoken before us. */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void farFog(ViewportEvent.RenderFog event) {
        if (!on() || event.getMode() != FogRenderer.FogMode.FOG_TERRAIN) {
            return;
        }
        float edge = Minecraft.getInstance().options.getEffectiveRenderDistance() * 16f;
        float end = event.getFarPlaneDistance(), near = event.getNearPlaneDistance(), all = range();
        if (event.getCamera().getFluidInCamera() == FogType.NONE) {
            if (!event.isCanceled()) {
                near = all * 8;
                end = all * 16;
            } else if (end < edge * 1.02f) { // fog that knows only the near world: its last part reaches out to the horizon
                float t = Mth.clamp((end / edge - .5f) * 2, 0, 1), k = (float) Math.pow(all / edge, t * t);
                near *= k;
                end *= k;
            }
            event.setNearPlaneDistance(near);
            event.setFarPlaneDistance(end);
            event.setCanceled(true);
        }
        float white = wall.at(event.getCamera().getPosition().x, event.getCamera().getPosition().y, event.getCamera().getPosition().z);
        if (white > .02f && event.getCamera().getFluidInCamera() == FogType.NONE) { // inside the wall of the Mist: about twenty blocks
            near = 2;
            end = (float) Math.min(end, all * Math.pow(26 / all, Math.min(1, white * 1.4)));
            event.setNearPlaneDistance(near);
            event.setFarPlaneDistance(end);
        }
        AIR.fogNear = near;
        AIR.fogEnd = end;
    }

    /** Inside the wall of the Mist the world is white. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void farWhite(ViewportEvent.ComputeFogColor event) {
        Vec3 eye = event.getCamera().getPosition();
        float k = on() && event.getCamera().getFluidInCamera() == FogType.NONE ? Math.min(1, wall.at(eye.x, eye.y, eye.z) * 1.6f) : 0;
        if (k > 0) {
            float day = .06f + .84f * world.getSkyDarken((float) event.getPartialTick());
            event.setRed(Mth.lerp(k, event.getRed(), .90f * day));
            event.setGreen(Mth.lerp(k, event.getGreen(), .94f * day));
            event.setBlue(Mth.lerp(k, event.getBlue(), .97f * day));
        }
    }

    private static final Matrix4f LENS = new Matrix4f(), VIEW = new Matrix4f();

    @SubscribeEvent
    public static void farDraw(RenderLevelStageEvent event) {
        // A shader pack paints the whole picture itself, sky and all, when the world is done: then far land comes last, behind what stands there.
        boolean late = Speed.shaderPack();
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) { // (by the end of the picture the matrices are no longer the camera's)
            LENS.set(event.getProjectionMatrix());
            VIEW.set(event.getPoseStack().last().pose());
        }
        if (event.getStage() != (late ? RenderLevelStageEvent.Stage.AFTER_LEVEL : RenderLevelStageEvent.Stage.AFTER_SKY) || !on() || Speed.inShadowPass()) {
            return;
        }
        long now = System.nanoTime();
        float dt = Math.min(.1f, (now - lastFrame) / 1e9f);
        lastFrame = now;
        Minecraft mc = Minecraft.getInstance();
        Vec3 eye = event.getCamera().getPosition();
        Matrix4f projection = new Matrix4f(LENS), view = VIEW;
        draw.tall = AIR.tall = SenriganClientConfig.FAR_TALL.get().floatValue();
        draw.look(new Matrix4f(projection).mul(view), eye.x, eye.y, eye.z);
        double pixels = projection.m11() == 0 ? 700 : Math.abs(new Vector3f(projection.m01(), projection.m11(), projection.m21()).length()) * mc.getMainRenderTarget().height / 2.0;
        pixels = Math.min(pixels, mc.getMainRenderTarget().height * 1.3); // a spyglass sees no finer than this
        if (again) {
            again = false;
            look.again();
            draw.again();
        }
        look.refresh(world);
        boolean pale = ClientPowers.localByakuganActive();
        float open = pale || ClientEyes.state().active() ? 1 : 0; // an eye that is open sees far land finer and through the haze
        eyes += (open * (pale ? 1 : .6f) - eyes) * Math.min(1, dt * 3);
        double fine = SenriganClientConfig.FAR_FINE.get() * FINER[SpeedSettings.level().ordinal()] * (1 + .5 * Speed.strain()) * (1 - .45 * eyes);
        tree.fine = Math.max(tree.fine * (eyes > .05f ? .98 : .999), fine);
        tree.frame(draw, eye.x, eye.y, eye.z, pixels, range(), dt);
        if (AIR.fogEnd > mc.options.getEffectiveRenderDistance() * 8 || wall.at(eye.x, eye.y, eye.z) > .1f) {
            air(mc, event.getPartialTick());
            lights(mc, eye, event.getPartialTick());
            draw.draw(gpu, look, projection, new Matrix4f(view), AIR, sparks, wall, late);
        }
        drawMs += ((System.nanoTime() - now) / 1e6 - drawMs) * .05;
    }

    static MistWall wall() {
        return wall;
    }

    private static void lights(Minecraft mc, Vec3 eye, float partial) {
        float light = world.getSkyDarken(partial), night = Mth.clamp((.75f - light) / .5f, 0, 1);
        sparks.start(eye.x, eye.y, eye.z, AIR.thick);
        if (AIR.fogEnd < range()) {
            sparks.thick = Math.max(sparks.thick, 3 / AIR.fogEnd);
        }
        Vec3 day = new Vec3(AIR.haze.x, AIR.haze.y, AIR.haze.z).scale(.55).add(new Vec3(.38, .37, .36).scale(light)).add(.03, .03, .045);
        Sights.draw(sparks, world, partial, night, day, mc.options.getEffectiveRenderDistance() * 16, ClientEyes.state().active() && !ClientPowers.localByakuganActive());
    }

    private static void air(Minecraft mc, float partial) {
        float angle = world.getSunAngle(partial);
        AIR.sun.set(-Mth.sin(angle), Mth.cos(angle), 0);
        float[] fog = com.mojang.blaze3d.systems.RenderSystem.getShaderFogColor();
        Vec3 sky = world.getSkyColor(mc.gameRenderer.getMainCamera().getPosition(), partial);
        AIR.up.set((float) sky.x, (float) sky.y, (float) sky.z);
        AIR.haze.set(fog[0], fog[1], fog[2]);
        float[] dusk = world.effects().getSunriseColor(world.getTimeOfDay(partial), partial);
        AIR.glow.set(AIR.haze);
        float low = Mth.clamp(1 - Math.abs(AIR.sun.y) * 3, 0, 1);
        if (dusk != null) {
            AIR.glow.lerp(new Vector3f(dusk[0], dusk[1], dusk[2]), dusk[3]);
        } else if (AIR.sun.y > 0) {
            AIR.glow.lerp(new Vector3f(1, .97f, .88f), .35f);
        }
        boolean morning = AIR.sun.x < 0;
        AIR.reach = range();
        AIR.thick = (.00015f + .00012f * low * (morning ? 1 : .5f)) * 16000 / Math.max(4000, range()) * (1 + 2 * world.getRainLevel(partial)) * (1 - .8f * eyes);
        AIR.valley = .35f + .9f * low * (morning ? 1 : .4f);
        AIR.ink = SenriganClientConfig.FAR_INK.get().floatValue() * (1 - eyes);
        AIR.time = (world.getGameTime() % 240000 + partial) / 20f;
    }

    static FarTree tree() {
        return tree;
    }

    static FarGpu gpu() {
        return gpu;
    }

    /** One line for F3 and {@code /senrigan far}. */
    public static String state() {
        if (!on()) {
            return "off";
        }
        return String.format(java.util.Locale.ROOT, "%d km, %d tiles, %.2f M faces, %d MB, %d to come, %.1f ms, mist %s %.3f", SenriganClientConfig.FAR.get(), tree.drawn, tree.facesDrawn / 1e6,
                gpu.used() >> 20, tree.waiting(), drawMs, Sights.mist() == null ? "-" : Sights.mist().x() + " " + Sights.mist().z(), wall.thick);
    }

    @SubscribeEvent
    public static void farText(net.minecraftforge.client.event.CustomizeGuiOverlayEvent.DebugText event) {
        if (Minecraft.getInstance().options.renderDebug && tree != null) {
            event.getLeft().add("Senrigan far view: " + state());
        }
    }
}
