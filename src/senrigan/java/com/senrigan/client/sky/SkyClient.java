package com.senrigan.client.sky;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.senrigan.Senrigan;
import com.senrigan.SenriganClientConfig;
import com.senrigan.sky.Climate;
import com.senrigan.sky.Weather;
import com.senrigan.sky.Weather.Kind;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Locale;

/**
 * The new land's weathers as this player sees them ({@link Weather} says where they are): how strong each is where the camera
 * stands, eased in and out, and from that the fog, the light, the rain, the sounds and what flies past ({@link SkyDraw}).
 */
@Mod.EventBusSubscriber(modid = Senrigan.ID, value = Dist.CLIENT)
public final class SkyClient {
    /** How far you see in the heart of each weather (blocks; 0 = as far as ever). */
    private static final float[] SEE = {120, 38, 34, 34, 0, 0};
    /** What each does to the light and to the rain (0 to 1). */
    private static final float[] DARK = {1, .55f, .25f, .7f, .12f, 0}, RAIN = {1, 0, 0, 1, .55f, 0};
    private static final float[][] HUE = {{.30f, .33f, .39f}, null, {.84f, .87f, .90f}, {.83f, .87f, .93f}, null, null};

    /** What you feel of each weather now and a tick ago, and what the country here gives it. */
    static final float[] FELT = new float[6], BEFORE = new float[6];
    static final double[] SHARE = new double[6];
    static Climate climate = Climate.NONE;
    static long salt;
    static float dustR = .86f, dustG = .72f, dustB = .5f;
    private static ClientLevel world;
    private static Kind called;
    private static int calledFor, calledAge;
    /** How long a called weather takes to arrive (ticks). */
    private static final int COMING = 300;
    /** Set while the game draws or plays the rain itself, so a sun shower rains without darkening the sky. */
    public static boolean wet;

    private SkyClient() {}

    /** How near a called weather has come, 0 to 1, or -1 when none of this kind was called. */
    static double coming(Kind kind) {
        return kind == called ? Math.min(1, calledAge / (double) COMING) : -1;
    }

    static float felt(Kind kind, float partial) {
        return Mth.lerp(partial, BEFORE[kind.ordinal()], FELT[kind.ordinal()]);
    }

    /** What the game is told about the rain, on top of what the server says (see the mixin on Level). */
    public static float rain(float was, float partial) {
        float most = was;
        for (int i = 0; i < 6; i++) {
            float f = Mth.lerp(partial, BEFORE[i], FELT[i]);
            if (f > .02f) {
                most = Math.max(most, f * (wet ? RAIN[i] : DARK[i]));
            }
        }
        return most;
    }

    @SubscribeEvent
    public static void skyTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) {
            return;
        }
        if (mc.level != world) {
            world = mc.level;
            java.util.Arrays.fill(FELT, 0);
            java.util.Arrays.fill(BEFORE, 0);
            java.util.Arrays.fill(SHARE, 0);
            SkyDraw.clear();
            called = null;
        }
        if (world == null || mc.player == null) {
            return;
        }
        BlockPos at = mc.gameRenderer.getMainCamera().getBlockPosition();
        var biome = world.getBiome(at).unwrapKey().map(k -> k.location()).orElse(null);
        climate = biome != null && biome.getNamespace().equals(Senrigan.ID) ? Climate.of(biome.getPath()) : Climate.NONE;
        salt = com.senrigan.atlas.Rand.hash(world.getSharedSpawnPos().getX(), world.getSharedSpawnPos().getZ(), 5, 77);
        double much = SenriganClientConfig.WEATHER.get(), time = world.getGameTime();
        // In a cave no weather reaches you; under a roof it only goes on outside.
        float sky = at.getY() < 40 && world.getBrightness(LightLayer.SKY, at) == 0 ? 0 : 1;
        calledAge++;
        if (called != null && --calledFor <= 0) {
            called = null;
        }
        for (Kind kind : Weather.KINDS) {
            int i = kind.ordinal();
            SHARE[i] += (climate.of(kind) - SHARE[i]) * .02;
            float want = Weather.at(kind, at.getX(), at.getZ(), time, salt, SHARE[i] < .05 ? 0 : SHARE[i]);
            if (kind != Kind.LEAVES && kind != Kind.SUN_SHOWER) {
                want *= 1 - com.noirm.client.creator.FirstSight.fair();
            }
            if (kind == Kind.FOG) {
                want *= Weather.dawn(world.getDayTime());
            } else if (kind == Kind.SUN_SHOWER) {
                want *= 1 - FELT[0];
            }
            want *= sky * (float) much;
            if (called != null) {
                want = kind == called && (calledAge > COMING || kind == Kind.LEAVES || kind == Kind.SUN_SHOWER) ? 1 : 0;
            }
            BEFORE[i] = FELT[i];
            FELT[i] += (want - FELT[i]) * (called != null ? .05f : .012f);
            if (FELT[i] < .002f && want == 0) {
                FELT[i] = 0;
            }
        }
        dustR += ((climate.dust() >> 16 & 255) / 255f - dustR) * .02f;
        dustG += ((climate.dust() >> 8 & 255) / 255f - dustG) * .02f;
        dustB += ((climate.dust() & 255) / 255f - dustB) * .02f;
        SkyDraw.tick(mc, world);
        SkySounds.tick(mc);
    }

    /** Daylight as the weather's colours see it: .12 at night to 1 at noon. */
    static float day(ClientLevel level, float partial) {
        return .12f + .88f * Mth.clamp(Mth.cos(level.getTimeOfDay(partial) * Mth.TWO_PI) * 2f + .5f, 0f, 1f);
    }

    @SubscribeEvent
    public static void skyFog(ViewportEvent.RenderFog event) {
        if (event.getCamera().getFluidInCamera() != net.minecraft.world.level.material.FogType.NONE) {
            return;
        }
        float partial = (float) event.getPartialTick(), far = event.getFarPlaneDistance(), near = event.getNearPlaneDistance();
        if (!event.isCanceled() && com.senrigan.client.far.FarView.on()) { // the weather closes in from the horizon, not from the last chunk
            far = com.senrigan.client.far.FarView.range();
            near = far * .8f;
        }
        float was = far;
        for (int i = 0; i < 6; i++) {
            float f = Mth.lerp(partial, BEFORE[i], FELT[i]);
            if (f > .01f && SEE[i] > 0 && SEE[i] < was) {
                // Halving steps: the last stretch closes in as slowly as the first.
                float end = (float) (was * Math.pow(SEE[i] / was, f));
                if (end < far) {
                    far = end;
                    near = Math.min(near, end * (.6f - .55f * f));
                }
            }
        }
        if (far < was) {
            event.setFarPlaneDistance(far);
            event.setNearPlaneDistance(event.getMode() == FogRenderer.FogMode.FOG_SKY ? 0 : near);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void skyColour(ViewportEvent.ComputeFogColor event) {
        if (world == null || event.getCamera().getFluidInCamera() != net.minecraft.world.level.material.FogType.NONE) {
            return;
        }
        float partial = (float) event.getPartialTick(), day = day(world, partial);
        for (Kind kind : Weather.KINDS) {
            float k = felt(kind, partial) * .9f;
            float[] hue = kind == Kind.SAND ? new float[] {dustR * .95f, dustG * .92f, dustB * .86f} : HUE[kind.ordinal()];
            if (k > .01f && hue != null) {
                event.setRed(Mth.lerp(k, event.getRed(), hue[0] * day));
                event.setGreen(Mth.lerp(k, event.getGreen(), hue[1] * day));
                event.setBlue(Mth.lerp(k, event.getBlue(), hue[2] * day));
            }
        }
    }

    @SubscribeEvent
    public static void skyDraw(RenderLevelStageEvent event) {
        if (world == null || climate == Climate.NONE && called == null && !SkyDraw.busy()) {
            return;
        }
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            SkyDraw.horizon(event.getPoseStack(), world, event.getPartialTick());
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER) {
            Vec3 cam = event.getCamera().getPosition();
            SkyDraw.drift(event.getPoseStack(), event.getCamera(), cam, world, event.getPartialTick());
        }
    }

    /** {@code /senrigan weather <kind> [seconds]}: call a weather down on yourself (only you see it). */
    @SubscribeEvent
    public static void skyCommand(RegisterClientCommandsEvent event) {
        var kinds = Commands.literal("weather");
        for (Kind kind : Weather.KINDS) {
            String name = kind.name().toLowerCase(Locale.ROOT);
            kinds.then(Commands.literal(name).executes(c -> call(kind, 60)).then(Commands.argument("seconds", IntegerArgumentType.integer(1, 3600))
                    .executes(c -> call(kind, IntegerArgumentType.getInteger(c, "seconds")))));
        }
        event.getDispatcher().register(Commands.literal("senrigan").then(kinds.then(Commands.literal("clear").executes(c -> call(null, 0)))));
    }

    private static int call(Kind kind, int seconds) {
        called = kind;
        calledAge = 0;
        calledFor = seconds * 20 + COMING;
        var player = Minecraft.getInstance().player;
        if (player != null) {
            player.displayClientMessage(kind == null ? Component.translatable("senrigan.weather.own")
                    : Component.translatable("senrigan.weather." + kind.name().toLowerCase(Locale.ROOT)), true);
        }
        return 1;
    }
}
