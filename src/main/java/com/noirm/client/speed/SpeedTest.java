package com.noirm.client.speed;

import com.mojang.authlib.GameProfile;
import com.noirm.Noirm;
import com.noirm.client.Underfoot;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.creator.PlayerLook;
import com.noirm.gear.StartingClothes;
import com.noirm.player.ShinobiCapability;
import com.noirm.speed.SpeedSettings;
import com.noirm.speed.SpeedSettings.Level;
import com.noirm.vfx.Vfx;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The 30 second speed test. Twenty ninjas who exist only on this screen run and fight in front of you while the view turns once round for
 * each of the four levels, dearest first; the dearest level that stays smooth is yours. Nothing of it happens in the world.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class SpeedTest {
    /** What one level gave: its frames a second, and those of its worst twentieth. */
    public record Result(int fps, int worst) {
        public boolean smooth(int cap) {
            return fps >= Math.min(75, cap) && worst >= 45;
        }
    }

    private static final int NINJAS = 20, TURN = 130, SETTLE = 24;
    private static final Level[] ORDER = {Level.INSANE, Level.HIGH, Level.MEDIUM, Level.LOW};

    private static final List<RemotePlayer> RUNNERS = new ArrayList<>();
    private static final List<Float> FRAMES = new ArrayList<>();
    private static final Map<Level, Result> RESULTS = new EnumMap<>(Level.class);
    private static final RandomSource RANDOM = RandomSource.create();
    private static boolean running;
    private static int phase, tick;
    private static long lastFrame;
    private static float yaw, pitch;
    private static Level before;
    private static ClientLevel in;
    private static int ids = -600_000;

    private SpeedTest() {}

    public static boolean running() {
        return running;
    }

    /** What the last test of this game measured, or empty. */
    public static Map<Level, Result> results() {
        return RESULTS;
    }

    public static void start() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer me = mc.player;
        if (running || me == null || mc.level == null) {
            return;
        }
        if (me.hurtTime > 0 || !me.isAlive() || me.isPassenger()) {
            me.displayClientMessage(Component.translatable("speed.noirm.test.busy"), true);
            return;
        }
        mc.setScreen(null);
        in = mc.level;
        before = SpeedSettings.level();
        yaw = me.getYRot();
        pitch = me.getXRot();
        phase = tick = 0;
        RESULTS.clear();
        FRAMES.clear();
        for (int i = 0; i < NINJAS; i++) {
            RemotePlayer ninja = new RemotePlayer(in, new GameProfile(UUID.randomUUID(), "ninja")) {
                @Override
                public boolean isVehicle() {
                    return true; // no name over them
                }
            };
            ninja.setId(ids--);
            ShinobiCapability.get(ninja).ifPresent(d -> d.creator().setLook(PlayerLook.random(RANDOM)));
            com.noirm.client.wear.WornBy.dress(ninja, StartingClothes.worn(StartingClothes.outfit(i % 2 == 0 ? "uchiha" : "", List.of(), null)));
            place(ninja, i, me, true);
            in.addPlayer(ninja.getId(), ninja);
            RUNNERS.add(ninja);
        }
        mc.getWindow().updateVsync(false);
        mc.getWindow().setFramerateLimit(260);
        SpeedSettings.trial(ORDER[0]);
        running = true;
    }

    /** They run to and fro in front of the view, from 8 to 65 blocks away. */
    private static void place(RemotePlayer ninja, int i, LocalPlayer me, boolean first) {
        double far = 8 + i * 3, side = Mth.sin((tick + i * 37) * 0.06f) * Math.min(12, far * 0.45);
        float to = yaw * Mth.DEG_TO_RAD;
        double x = me.getX() - Mth.sin(to) * far + Mth.cos(to) * side, z = me.getZ() + Mth.cos(to) * far + Mth.sin(to) * side;
        double y = Mth.clamp(Underfoot.height(in, Mth.floor(x), Mth.floor(z)), me.getY() - 14, me.getY() + 14);
        float facing = yaw + (Mth.cos((tick + i * 37) * 0.06f) > 0 ? -90f : 90f);
        if (first) {
            ninja.moveTo(x, y, z, facing, 0f);
        } else {
            ninja.setPos(x, y, z);
            ninja.setYRot(facing);
        }
        ninja.setYBodyRot(facing);
        ninja.setYHeadRot(facing);
        ninja.setOnGround(true);
        ninja.setSprinting(true);
    }

    @SubscribeEvent
    public static void speedTestTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !running) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer me = mc.player;
        if (me == null || mc.level != in || !me.isAlive()) {
            stop();
            return;
        }
        if (mc.screen != null || me.hurtTime > 0 || !mc.isWindowActive() && SpeedSettings.restInBackground()) {
            stop();
            me.displayClientMessage(Component.translatable("speed.noirm.test.stopped").withStyle(ChatFormatting.GOLD), false);
            return;
        }
        tick++;
        for (int i = 0; i < RUNNERS.size(); i++) {
            RemotePlayer ninja = RUNNERS.get(i);
            place(ninja, i, me, false);
            if ((tick + i * 3) % 12 == 0) {
                Vfx.hit(in, ninja.position().add(0, 1.2, 0), i % 2 == 0 ? Vfx.HIT : Vfx.NEUTRAL, i % 5 == 0);
                ninja.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            }
        }
        if (tick >= TURN) {
            RESULTS.put(ORDER[phase], measured());
            FRAMES.clear();
            tick = 0;
            if (++phase >= ORDER.length) {
                finish(mc);
            } else {
                SpeedSettings.trial(ORDER[phase]);
            }
        }
    }

    private static Result measured() {
        if (FRAMES.isEmpty()) {
            return new Result(0, 0);
        }
        List<Float> sorted = new ArrayList<>(FRAMES);
        sorted.sort(null);
        float sum = 0f, worst = 0f;
        int tail = Math.max(1, sorted.size() / 20);
        for (int i = 0; i < sorted.size(); i++) {
            sum += sorted.get(i);
            worst += i >= sorted.size() - tail ? sorted.get(i) : 0f;
        }
        return new Result(Math.round(sorted.size() / sum), Math.round(tail / worst));
    }

    /** The dearest level that stays smooth; if none does, the cheapest. */
    public static Level best(Map<Level, Result> results, int cap) {
        for (Level level : ORDER) {
            Result r = results.get(level);
            if (r != null && r.smooth(cap)) {
                return level;
            }
        }
        return Level.LOW;
    }

    private static void finish(Minecraft mc) {
        Level best = best(RESULTS, 75);
        stop();
        SpeedSettings.setLevel(best);
        SpeedSettings.setTested();
        mc.setScreen(new SpeedScreen());
    }

    private static void stop() {
        Minecraft mc = Minecraft.getInstance();
        running = false;
        SpeedSettings.trial(before);
        for (RemotePlayer ninja : RUNNERS) {
            if (in != null) {
                in.removeEntity(ninja.getId(), Entity.RemovalReason.DISCARDED);
            }
        }
        RUNNERS.clear();
        mc.getWindow().updateVsync(mc.options.enableVsync().get());
        mc.getWindow().setFramerateLimit(mc.options.framerateLimit().get());
        if (mc.player != null) {
            mc.player.setYRot(yaw);
            mc.player.setXRot(pitch);
        }
        in = null;
    }

    @SubscribeEvent
    public static void speedTestFrame(TickEvent.RenderTickEvent event) {
        if (!running || event.phase != TickEvent.Phase.START) {
            return;
        }
        long now = System.nanoTime();
        float took = (now - lastFrame) / 1e9f;
        lastFrame = now;
        if (tick >= SETTLE && took > 0f && took < 2f) {
            FRAMES.add(took);
        }
        LocalPlayer me = Minecraft.getInstance().player;
        if (me != null) { // the view turns by itself, once round for each level
            float turn = Math.min(took, 0.2f) * 360f / (TURN / 20f);
            yaw += turn;
            me.setYRot(yaw);
            me.yRotO = yaw;
            me.setXRot(4f);
            me.xRotO = 4f;
        }
    }

    @SubscribeEvent
    public static void speedTestHud(RenderGuiEvent.Post event) {
        if (!running) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        GuiGraphics g = event.getGuiGraphics();
        int w = 190, x = (g.guiWidth() - w) / 2, y = 14;
        Ui.panel(g, x, y, w, 36);
        Component level = Component.translatable("speed.noirm.level." + SpeedSettings.level().id());
        g.drawCenteredString(mc.font, Component.translatable("speed.noirm.test.running", level, phase + 1, ORDER.length), x + w / 2, y + 7, Theme.TEXT);
        Ui.bar(g, x + 10, y + 21, w - 20, 5, (phase + tick / (float) TURN) / ORDER.length, Theme.GOLD);
    }
}
