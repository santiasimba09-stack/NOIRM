package com.noirm.client.eyes;

import com.noirm.Noirm;
import com.noirm.dojutsu.EyePackets;
import com.noirm.impact.FeelSettings;
import net.minecraft.ChatFormatting;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ClipContext;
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
 * The moment your Sharingan opens (questions 38 and 39): a second and a half. The view cuts to your face, eyes shut,
 * the world grey; on the heartbeat they open, the tomoe spin up, and you are back behind your own eyes with a red
 * ring running out from the middle, the world sharp behind it. A new tomoe later is the short version, from your own
 * eyes. {@code /noirm feel camera false} keeps your own view.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class AwakeningScene {
    /** The awakening, in ms: the eyes open at {@link #OPEN}, the view comes back at {@link #BACK}. */
    static final int OPEN = 560, BACK = 1120, LENGTH = 1500;
    /** A new tomoe starts here: no shut eyes. */
    static final int SHORT_FROM = 620;
    /** The title stays a little longer than the scene. */
    static final int TITLE_UNTIL = 3800;
    private static final float EYE = 1.62f;

    private static EyePackets.Opened scene;
    private static long startedAt;
    private static Lens lens;
    private static CameraType before;
    private static boolean struck;

    private static final class Lens extends Marker {
        Lens(ClientLevel level) {
            super(EntityType.MARKER, level);
        }

        @Override
        protected float getEyeHeight(Pose pose, EntityDimensions dimensions) {
            return EYE;
        }
    }

    private AwakeningScene() {}

    public static void start(EyePackets.Opened packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        release();
        scene = packet;
        boolean first = packet.stage() <= 1;
        startedAt = System.currentTimeMillis() - (first ? 0 : SHORT_FROM);
        struck = false;
        if (first && FeelSettings.sceneCamera() && mc.getCameraEntity() == mc.player && !mc.player.isSleeping()) {
            lens = new Lens(mc.level);
            before = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            aim(mc, 1f);
            mc.setCameraEntity(lens);
        }
        mc.player.playSound(SoundEvents.WARDEN_HEARTBEAT, 1f, 0.7f);
    }

    private static long age() {
        return scene == null ? Long.MAX_VALUE : System.currentTimeMillis() - startedAt;
    }

    /** Whether the moment itself is running (not only its title). */
    public static boolean playing() {
        return age() < LENGTH;
    }

    /** The local player's own eyes, held shut for the first part. */
    public static boolean eyesShut() {
        return age() < OPEN && scene.stage() <= 1;
    }

    static float blur() {
        long t = age();
        return t < OPEN ? 0.5f : t < BACK ? 0.5f * (1 - (t - OPEN) / (float) (BACK - OPEN)) : 0.85f;
    }

    static float grey() {
        return playing() ? 1f : 0f;
    }

    static float beat() {
        long t = age();
        return t < OPEN ? Mth.clamp(1 - Math.abs(t - 120) / 160f, 0f, 1f) : Mth.clamp(1 - (t - OPEN) / 260f, 0f, 1f);
    }

    /** The red ring's radius in screen heights; below 0 before it starts. */
    static float ring() {
        long t = age();
        return t < BACK ? -1f : (t - BACK) / (float) (LENGTH - BACK) * 1.35f;
    }

    private static void release() {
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
    }

    /** In front of the face, coming closer. */
    private static void aim(Minecraft mc, float partial) {
        LocalPlayer me = mc.player;
        float t = Mth.clamp(age() / (float) BACK, 0f, 1f);
        float ease = 1 - (1 - t) * (1 - t);
        Vec3 face = me.getPosition(partial).add(0, me.getEyeHeight() + 0.02, 0);
        float yaw = Mth.rotLerp(partial, me.yHeadRotO, me.getYHeadRot());
        float pitch = Mth.lerp(partial, me.xRotO, me.getXRot());
        Vec3 look = Vec3.directionFromRotation(pitch, yaw + 14f * (1 - ease));
        double far = 1.15 - 0.42 * ease;
        var wall = mc.level.clip(new ClipContext(face, face.add(look.scale(far + 0.1)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, me));
        if (wall.getType() != HitResult.Type.MISS) {
            far = Math.max(0.45, wall.getLocation().distanceTo(face) - 0.12);
        }
        Vec3 at = face.add(look.scale(far));
        Vec3 back = face.subtract(at);
        lens.setPos(at.x, at.y - EYE, at.z);
        lens.xo = lens.xOld = lens.getX();
        lens.yo = lens.yOld = lens.getY();
        lens.zo = lens.zOld = lens.getZ();
        lens.setYRot((float) Math.toDegrees(Math.atan2(-back.x, back.z)));
        lens.setXRot((float) -Math.toDegrees(Math.atan2(back.y, back.horizontalDistance())));
        lens.yRotO = lens.getYRot();
        lens.xRotO = lens.getXRot();
    }

    @SubscribeEvent
    public static void awakeningFrame(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START || scene == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !mc.player.isAlive() || lens != null && lens.level() != mc.level) {
            release();
            scene = null;
            return;
        }
        long t = age();
        if (t >= OPEN && !struck) {
            struck = true;
            mc.player.playSound(SoundEvents.WARDEN_HEARTBEAT, 1f, 1.1f);
            mc.player.playSound(com.noirm.sound.NoirmSounds.SHARINGAN.get(), 1f, 1f);
        }
        if (lens != null) {
            if (t >= BACK) {
                release();
            } else if (mc.getCameraEntity() == lens) {
                aim(mc, event.renderTickTime);
            }
        }
        if (t >= TITLE_UNTIL) {
            scene = null;
        }
    }

    @SubscribeEvent
    public static void awakeningHud(RenderGuiOverlayEvent.Pre event) {
        if (playing()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void awakeningHand(RenderHandEvent event) {
        if (lens != null) {
            event.setCanceled(true);
        }
    }

    /** The bars, the great iris that opens over the face, and the title after it. */
    @SubscribeEvent
    public static void awakeningDraw(RenderGuiEvent.Post event) {
        if (scene == null) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        Minecraft mc = Minecraft.getInstance();
        int w = g.guiWidth(), h = g.guiHeight();
        long t = age();
        if (lens != null) {
            int bar = Math.round(h * 0.11f * Mth.clamp(t / 140f, 0f, 1f));
            g.fill(0, 0, w, bar, 0xFF000000);
            g.fill(0, h - bar, w, h, 0xFF000000);
        }
        if (t >= OPEN && t < LENGTH) {
            float in = Mth.clamp((t - OPEN) / 170f, 0f, 1f);
            float u = (t - OPEN) / (float) (LENGTH - OPEN);
            float out = t < BACK ? 0f : (t - BACK) / (float) (LENGTH - BACK);
            float r = h * (0.13f + 0.12f * (1 - (1 - in) * (1 - in)) + 0.9f * out * out);
            // the tomoe turn fast, then slow into place; the newest one grows in as they do
            float spin = 9.5f * (1 - (1 - u) * (1 - u) * (1 - u));
            float tomoe = scene.stage() - 1 + Mth.clamp((t - OPEN - 120) / 260f, 0f, 1f);
            float alpha = in * (1 - out);
            IrisArt.halo(g, w / 2f, h / 2f, r * 0.9f, r * 1.9f, 0x90E01018, 0x00E01018, alpha);
            IrisArt.sharingan(g, w / 2f, h / 2f, r, Math.max(0.01f, tomoe), spin, alpha * 0.93f);
            if (FeelSettings.flashes() && t < OPEN + 130) {
                g.fill(0, 0, w, h, (int) (150 * (1 - (t - OPEN) / 130f)) << 24 | 0xFF4040);
            }
        }
        if (t >= BACK && t < TITLE_UNTIL) {
            float a = Mth.clamp(Math.min((t - BACK) / 250f, (TITLE_UNTIL - t) / 700f), 0f, 1f);
            if (a > 0.05f) {
                Component title = scene.stage() <= 1 ? Component.translatable("title.noirm.awakening.sharingan")
                        : Component.translatable("title.noirm.sharingan.tomoe", scene.stage());
                g.pose().pushPose();
                g.pose().translate(w / 2f, h * 0.24f, 0);
                g.pose().scale(2.4f, 2.4f, 1f);
                title = title.copy().withStyle(ChatFormatting.BOLD);
                g.drawString(mc.font, title, -mc.font.width(title) / 2, 0, (int) (a * 255) << 24 | 0xF03028, true);
                g.pose().popPose();
                Component why = Component.translatable(scene.why());
                g.drawString(mc.font, why, (w - mc.font.width(why)) / 2, Math.round(h * 0.24f) + 26, (int) (a * 255) << 24 | 0xEADAD4, true);
            }
        }
    }

    @SubscribeEvent
    public static void awakeningLeft(ClientPlayerNetworkEvent.LoggingOut event) {
        release();
        scene = null;
        ClientGrowth.reset();
        InsightView.reset();
    }
}
