package com.noirm.client.impact;

import com.noirm.Noirm;
import com.noirm.impact.FeelSettings;
import com.noirm.network.DuelPackets;
import net.minecraft.ChatFormatting;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The side camera of a finisher or an ultimate (combat.Scenes): while you are one of the two, the view cuts to the
 * side, drifts around the pair and comes back by itself. Only the camera moves: it is a client-only marker the game
 * looks through. {@code /noirm feel camera false} keeps your own view; the HUD hides either way.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class SceneCamera {
    private static final float EYE = 1.62f;
    /** Height of the black bars, as a share of the screen. */
    private static final float BARS = 0.11f;
    private static final double MARGIN = 0.25, NEAREST = 0.8;

    private static DuelPackets.Scene scene;
    private static int age;
    private static float baseYaw;
    private static Lens lens;
    private static CameraType before;
    private static Vec3 focus;
    /** The line being spoken (a lang key), and the scene tick it began. */
    private static String line = "";
    private static int lineAt;
    private static final int LINE_TICKS = 24;

    /** A marker with a player's eye height, so the camera doesn't sink when the view changes hands. */
    private static final class Lens extends Marker {
        Lens(ClientLevel level) {
            super(EntityType.MARKER, level);
        }

        @Override
        protected float getEyeHeight(Pose pose, EntityDimensions dimensions) {
            return EYE;
        }
    }

    private SceneCamera() {}

    public static void scene(DuelPackets.Scene s) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || (s.attacker() != mc.player.getId() && s.victim() != mc.player.getId())) {
            return;
        }
        stop();
        Entity a = mc.level.getEntity(s.attacker()), v = mc.level.getEntity(s.victim());
        if (s.ticks() <= 0 || a == null || v == null) {
            return;
        }
        scene = s;
        age = 0;
        Vec3 line = v.position().subtract(a.position());
        baseYaw = (float) Math.toDegrees(Math.atan2(-line.x, line.z));
        focus = middle(a, v, 1f);
        if (FeelSettings.sceneCamera() && mc.getCameraEntity() == mc.player) {
            lens = new Lens(mc.level);
            before = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            aim(mc, 0f);
            mc.setCameraEntity(lens);
        }
    }

    /** A line spoken in the scene you are in: a subtitle over the lower bar. */
    public static void line(String key) {
        line = key;
        lineAt = age;
    }

    /** Whether a scene you are in is playing. */
    public static boolean playing() {
        return scene != null;
    }

    private static void stop() {
        Minecraft mc = Minecraft.getInstance();
        if (lens != null) {
            if (mc.getCameraEntity() == lens && mc.player != null) {
                mc.setCameraEntity(mc.player);
            }
            if (before != null) {
                mc.options.setCameraType(before);
            }
        }
        lens = null;
        before = null;
        scene = null;
        line = "";
    }

    private static Vec3 middle(Entity a, Entity v, float partial) {
        return a.getPosition(partial).add(v.getPosition(partial)).scale(0.5).add(0, 1.0, 0);
    }

    private static void aim(Minecraft mc, float partial) {
        Entity a = mc.level.getEntity(scene.attacker()), v = mc.level.getEntity(scene.victim());
        if (a != null && v != null) {
            Vec3 middle = middle(a, v, partial);
            // the one who flies off is followed only part of the way: the shot stays on the blow
            focus = focus.lerp(middle, 0.12);
        }
        float t = Mth.clamp((age + partial) / scene.ticks(), 0f, 1f);
        float yaw = baseYaw + 90f * scene.side() + scene.orbit() * (t - 0.35f);
        Vec3 out = Vec3.directionFromRotation(0, yaw);
        double reach = scene.distance() * (1.08 - 0.16 * t);
        Vec3 wanted = focus.add(out.scale(reach)).add(0, scene.height() - 1.0, 0);
        BlockHitResult wall = mc.level.clip(new ClipContext(focus, wanted, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        if (wall.getType() != HitResult.Type.MISS) {
            Vec3 to = wanted.subtract(focus);
            double room = Math.max(NEAREST, wall.getLocation().distanceTo(focus) - MARGIN);
            wanted = focus.add(to.normalize().scale(Math.min(room, to.length())));
        }
        Vec3 look = focus.subtract(wanted);
        float lookYaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(look.y, look.horizontalDistance()));
        lens.setPos(wanted.x, wanted.y - EYE, wanted.z);
        lens.xo = lens.xOld = lens.getX();
        lens.yo = lens.yOld = lens.getY();
        lens.zo = lens.zOld = lens.getZ();
        lens.setYRot(lookYaw);
        lens.setXRot(pitch);
        lens.yRotO = lookYaw;
        lens.xRotO = pitch;
    }

    @SubscribeEvent
    public static void sceneTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || scene == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !mc.player.isAlive() || lens != null && lens.level() != mc.level) {
            stop();
            return;
        }
        if (!mc.isPaused() && ++age >= scene.ticks()) {
            stop();
        }
    }

    @SubscribeEvent
    public static void sceneFrame(TickEvent.RenderTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase == TickEvent.Phase.START && scene != null && lens != null && mc.level != null && mc.getCameraEntity() == lens) {
            aim(mc, event.renderTickTime);
        }
    }

    /** The HUD steps aside for the length of it. */
    @SubscribeEvent
    public static void sceneHud(RenderGuiOverlayEvent.Pre event) {
        if (scene != null && !event.getOverlay().id().getPath().contains("impact")) {
            event.setCanceled(true);
        }
    }

    /** Black bars above and below while the camera is out, and the scene's name on the lower one. */
    @SubscribeEvent
    public static void sceneBars(RenderGuiEvent.Post event) {
        if (scene == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        float t = age + event.getPartialTick();
        float open = Mth.clamp(Math.min(t / 3f, (scene.ticks() - t) / 3f), 0f, 1f);
        int bar = Math.round(h * BARS * open);
        if (lens != null) {
            g.fill(0, 0, w, bar, 0xFF000000);
            g.fill(0, h - bar, w, h, 0xFF000000);
        }
        if (!line.isEmpty() && t - lineAt < LINE_TICKS) {
            Component said = Component.translatable(line).withStyle(ChatFormatting.ITALIC);
            float fade = Mth.clamp((LINE_TICKS - (t - lineAt)) / 6f, 0.05f, 1f);
            g.pose().pushPose();
            g.pose().translate(w / 2f, h - h * BARS - 22, 0);
            g.pose().scale(1.6f, 1.6f, 1f);
            g.drawString(mc.font, said, -mc.font.width(said) / 2, 0, (int) (fade * 255) << 24 | 0xD8D4F4, true);
            g.pose().popPose();
        }
        if (!scene.title().isEmpty() && open >= 1f) {
            Component name = Component.translatable(scene.title()).withStyle(ChatFormatting.BOLD);
            g.pose().pushPose();
            g.pose().translate(w / 2f, h - h * BARS / 2f, 0);
            g.pose().scale(1.5f, 1.5f, 1f);
            g.drawString(mc.font, name, -mc.font.width(name) / 2, -4, 0xFFF0E0B0, true);
            g.pose().popPose();
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void sceneHand(RenderHandEvent event) {
        if (lens != null) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void sceneLeft(ClientPlayerNetworkEvent.LoggingOut event) {
        stop();
    }
}
