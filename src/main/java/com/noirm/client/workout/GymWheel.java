package com.noirm.client.workout;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.noirm.Noirm;
import com.noirm.client.CombatKeys;
import com.noirm.client.ui.HudKit;
import com.noirm.client.ui.Theme;
import com.noirm.network.NoirmNetwork;
import com.noirm.workout.Exercise;
import com.noirm.workout.GymPackets;
import com.noirm.workout.GymWish;
import com.noirm.workout.LiftEntity;
import com.noirm.workout.Load;
import com.noirm.workout.Weights;
import com.noirm.workout.Workouts;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/**
 * What to train: hold the key, move the mouse to a movement, let go. It only offers what makes sense where you stand: the floor, the wall before you, the water you're
 * in, the bar over you, the stone you look at. Hands on a weight open it too, with what can be done with that weight.
 */
public final class GymWheel extends Screen {
    public static final KeyMapping KEY = new KeyMapping("key.noirm.train", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_SEMICOLON, CombatKeys.CATEGORY);
    public static final KeyMapping DROP = new KeyMapping("key.noirm.drop_weights", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_APOSTROPHE, CombatKeys.CATEGORY);
    private static final ResourceLocation MOVES = Noirm.id("textures/gui/gym/moves.png"), RING = Noirm.id("textures/gui/gym/ring.png");
    private static Map<String, Integer> cells;
    private static int rows = 5;

    /** One place on the wheel: an exercise, or a wish. */
    private record Spot(String icon, Component label, Component note, boolean can, Runnable go) {}

    private final LiftEntity lift;
    private final List<Spot> spots = new ArrayList<>();
    private final long opened = System.currentTimeMillis();
    private int over = -1;
    private float[] grown = new float[0];

    private boolean mind;

    /** The games for hands and head. */
    static GymWheel mind() {
        GymWheel w = new GymWheel(null);
        w.mind = true;
        return w;
    }

    GymWheel(LiftEntity lift) {
        super(Component.translatable("key.noirm.train"));
        this.lift = lift;
    }

    @Override
    protected void init() {
        spots.clear();
        LocalPlayer player = minecraft.player;
        if (player == null) {
            onClose();
            return;
        }
        if (mind) {
            for (com.noirm.workout.Mind.Game m : com.noirm.workout.Mind.GAMES) {
                if (!m.id().equals("shogi")) {
                    spots.add(new Spot(m.pose(), Component.translatable("mind.noirm." + m.id()), Component.empty(), true, () -> com.noirm.client.workout.mind.MindClient.begin(m.id())));
                }
            }
        } else if (lift != null) {
            String kind = lift.lift().id();
            for (Exercise e : Exercise.group("weight")) {
                if (e.id().equals("hammer") == kind.equals("hammer")) {
                    add(player, e);
                }
            }
            wish("carry", "carry", lift.kilos() <= Load.most(player, Exercise.get("carry")), GymWish.CARRY, lift.getId());
        } else if (player.isInWater() && !com.noirm.workout.WildPlaces.underFall(player)) {
            Exercise.group("water").forEach(e -> add(player, e));
        } else {
            boolean wall = !Float.isNaN(Workouts.wall(player)), bar = Workouts.bar(player) != null;
            if (wall) {
                Exercise.group("climb").forEach(e -> add(player, e));
            }
            if (!Float.isNaN(com.noirm.workout.TreeRun.trunk(player))) {
                spots.add(new Spot("tree_run", Component.translatable("hud.noirm.gym.wish.tree"), Component.empty(), true, TreeRunPlay::begin));
            }
            if (bar) {
                Exercise.group("bar").forEach(e -> add(player, e));
            }
            Exercise.group("floor").forEach(e -> add(player, e));
            spots.add(new Spot("seals", Component.translatable("hud.noirm.gym.wish.mind"), Component.empty(), true, () -> minecraft.setScreen(mind())));
            wish("read", "journal", true, GymWish.JOURNAL, 0);
            boolean runs = GymClient.run != null;
            wish("run", runs ? "run_stop" : "run", true, GymWish.RUN, 0);
            if (!runs) {
                wish("handwalk", "handwalk", true, GymWish.RUN, 1);
            }
            if (player.pick(4.5, 1f, false) instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
                BlockState s = player.level().getBlockState(hit.getBlockPos());
                if (com.noirm.workout.Uproot.weighs(s) > 0f) {
                    wish("deadlift", "tear", true, GymWish.TEAR, 0);
                }
            }
        }
        grown = new float[spots.size()];
    }

    private void add(LocalPlayer player, Exercise e) {
        int n = Load.reps(player, e, lift == null ? 0f : lift.kilos());
        boolean heavy = lift != null && n < 1;
        spots.add(new Spot(e.id(), e.label(), heavy ? Component.translatable("hud.noirm.gym.too_heavy") : e.kind() == Exercise.Kind.REPS ? Component.translatable("hud.noirm.gym.in_you", n) : Component.empty(),
                !heavy, () -> GymClient.begin(e, lift)));
    }

    private void wish(String icon, String key, boolean can, GymWish wish, int number) {
        spots.add(new Spot(icon, Component.translatable("hud.noirm.gym.wish." + key), can ? Component.empty() : Component.translatable("hud.noirm.gym.too_heavy"), can,
                () -> NoirmNetwork.sendToServer(new GymPackets.Wish(wish, number, ""))));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static boolean held(KeyMapping key) {
        long window = Minecraft.getInstance().getWindow().getWindow();
        return key.getKey().getType() == InputConstants.Type.MOUSE ? GLFW.glfwGetMouseButton(window, key.getKey().getValue()) == GLFW.GLFW_PRESS
                : key.getKey().getValue() > 0 && InputConstants.isKeyDown(window, key.getKey().getValue());
    }

    @Override
    public void tick() {
        // quick: tap the key and it stays until a click; hold it and letting go chooses
        if (lift == null && !mind && !held(KEY) && System.currentTimeMillis() - opened > 220 && over >= 0) {
            choose();
        } else if (lift != null && (lift.isRemoved() || lift.holder() >= 0)) {
            onClose();
        }
    }

    private void choose() {
        Spot s = over >= 0 && over < spots.size() ? spots.get(over) : null;
        onClose();
        if (s != null) { // too heavy: they pull, and it stays where it is
            minecraft.player.playSound(SoundEvents.BOOK_PAGE_TURN, 0.7f, 0.8f);
            s.go().run();
        }
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        choose();
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_9 && key - GLFW.GLFW_KEY_1 < spots.size()) {
            over = key - GLFW.GLFW_KEY_1;
            choose();
            return true;
        }
        if (KEY.matches(key, scan) && System.currentTimeMillis() - opened > 220) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        int n = spots.size();
        if (n == 0) {
            return;
        }
        float in = Mth.clamp((System.currentTimeMillis() - opened) / 160f, 0f, 1f);
        in = 1f - (1f - in) * (1f - in);
        g.fill(0, 0, width, height, Theme.alpha(0xFF0A0706, 0.38f * in));
        float cx = width / 2f, cy = height / 2f, rx = Math.min(width * 0.36f, 44f + n * 8.5f), ry = Math.min(height * 0.37f, Math.max(82f, rx));
        rx = Math.max(rx, ry * 1.12f);
        double dx = (mouseX - cx) / rx, dy = (mouseY - cy) / ry;
        over = -1;
        if (dx * dx + dy * dy > 0.1) {
            double a = Math.atan2(dx, -dy) / (Math.PI * 2);
            over = Math.floorMod((int) Math.round(a * n), n);
        }
        for (int i = 0; i < n; i++) {
            Spot s = spots.get(i);
            grown[i] = Mth.lerp(0.35f, grown[i], i == over ? 1f : 0f);
            double a = Math.PI * 2 * i / n;
            float x = cx + (float) Math.sin(a) * rx * in, y = cy - (float) Math.cos(a) * ry * in, size = 40f * (1f + 0.35f * grown[i]);
            RenderSystem.enableBlend();
            float dark = s.can() ? 1f : 0.45f;
            disc(g, x, y, size * 0.62f, 0xFF15100D, 0.72f * in);
            tint(i == over ? s.can() ? 0xFFFFC94A : 0xFFC23A2C : 0xFFF1EADB, (0.35f + 0.65f * grown[i]) * in);
            blit(g, RING, x, y, size * 1.42f, 0, 0, 192, 384, 192);
            tint(0xFFFFFFFF, dark * in);
            int c = cell(s.icon());
            blit(g, MOVES, x, y, size, c % 8 * 96, c / 8 * 96, 96, 768, rows * 96);
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        }
        Spot s = over >= 0 ? spots.get(over) : null;
        Component title = s == null ? lift == null ? getTitle() : Component.literal(LiftEntity.kilos(lift.kilos())) : s.label();
        g.pose().pushPose();
        g.pose().translate(cx, cy - 8, 0);
        g.pose().scale(1.4f, 1.4f, 1f);
        HudKit.text(g, font, title, -font.width(title) / 2, 0, s == null ? Theme.TEXT_DIM : Theme.TEXT, in);
        g.pose().popPose();
        if (s != null && !s.note().getString().isEmpty()) {
            HudKit.text(g, font, s.note(), Math.round(cx - font.width(s.note()) / 2f), Math.round(cy + 8), s.can() ? Theme.TEXT_DIM : Theme.RED, in);
        }
    }

    private static void tint(int c, float a) {
        RenderSystem.setShaderColor((c >> 16 & 255) / 255f, (c >> 8 & 255) / 255f, (c & 255) / 255f, a);
    }

    private static void blit(GuiGraphics g, ResourceLocation tex, float cx, float cy, float size, int u, int v, int cell, int texW, int texH) {
        g.pose().pushPose();
        g.pose().translate(cx - size / 2f, cy - size / 2f, 0);
        g.pose().scale(size / cell, size / cell, 1f);
        g.blit(tex, 0, 0, u, v, cell, cell, texW, texH);
        g.pose().popPose();
    }

    private static void disc(GuiGraphics g, float cx, float cy, float r, int color, float alpha) {
        int c = Theme.alpha(color, alpha), n = Math.round(r);
        for (int y = -n; y <= n; y++) {
            int half = (int) Math.sqrt(Math.max(0f, r * r - y * y));
            g.fill(Math.round(cx) - half, Math.round(cy) + y, Math.round(cx) + half, Math.round(cy) + y + 1, c);
        }
    }

    private static int cell(String icon) {
        if (cells == null) {
            cells = new HashMap<>();
            try (var in = new InputStreamReader(GymWheel.class.getResourceAsStream("/assets/" + Noirm.MOD_ID + "/textures/gui/gym/moves.json"), StandardCharsets.UTF_8)) {
                com.google.gson.JsonParser.parseReader(in).getAsJsonObject().getAsJsonObject("cells").entrySet().forEach(e -> cells.put(e.getKey(), e.getValue().getAsInt()));
                rows = (cells.size() + 7) / 8;
            } catch (Exception e) {
                Noirm.LOGGER.error("Can't read the training pictures", e);
            }
        }
        return cells.getOrDefault(icon, 0);
    }

    /** The keys. */
    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
    public static final class GymKeys {
        private GymKeys() {}

        @SubscribeEvent
        public static void gymKeys(TickEvent.ClientTickEvent event) {
            Minecraft mc = Minecraft.getInstance();
            if (event.phase != TickEvent.Phase.END || mc.player == null) {
                return;
            }
            while (KEY.consumeClick()) {
                if (mc.screen != null || mc.player.isSpectator()) {
                    continue;
                }
                if (GymPlay.active()) {
                    GymPlay.leave();
                } else if (GymPlay.carrying()) {
                    NoirmNetwork.sendToServer(new GymPackets.Wish(GymWish.CARRY));
                } else {
                    mc.setScreen(new GymWheel(null));
                }
            }
            while (DROP.consumeClick()) {
                if (mc.screen == null && Weights.worn(mc.player) > 0f) {
                    NoirmNetwork.sendToServer(new GymPackets.Wish(GymWish.DROP_WEIGHTS));
                }
            }
        }
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class GymKeyRegistration {
        private GymKeyRegistration() {}

        @SubscribeEvent
        public static void registerGymKeys(RegisterKeyMappingsEvent event) {
            event.register(KEY);
            event.register(DROP);
        }
    }
}
