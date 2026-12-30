package com.noirm.client.creator;

import com.noirm.Noirm;
import com.noirm.client.impact.SceneCamera;
import com.noirm.creator.Dreams;
import com.noirm.impact.FeelSettings;
import com.noirm.player.ShinobiCapability;
import com.noirm.creator.NinjaNames;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The first moments of a life: the camera leaves your face, swings round and back until it has the land in it, then goes home into your
 * eyes. Moving, jumping or striking sends it home at once. {@code /noirm feel camera false} leaves it out.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
final class Waking {
    private static final float LASTS = 150f;
    private static final float HOME = 0.76f;
    private static final float EYE = 1.62f;
    /** The eyes shut just before the camera is home, and open again on the world. */
    private static final float SHUT = 14f, OPENS = 34f;

    private static Eye eye;
    private static CameraType before;
    /** Ticks since it began; -1 while the screen still fades. */
    private static float age = -1f;
    private static float lastFrame;
    private static boolean wanted;
    /** Ticks since the eyes were shut and the view became yours; -1 before. */
    private static float open = -1f;
    private static double room = 100;
    private static String name = "";
    private static Component dream = Component.empty();

    private static final class Eye extends Marker {
        Eye(ClientLevel level) {
            super(EntityType.MARKER, level);
        }

        @Override
        protected float getEyeHeight(Pose pose, EntityDimensions dimensions) {
            return EYE;
        }
    }

    private Waking() {}

    /** The creator is closing: be ready behind it. */
    static void begin() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || SceneCamera.playing() || !FeelSettings.sceneCamera() || mc.getCameraEntity() != mc.player) {
            return;
        }
        name = NinjaNames.of(mc.player);
        String id = ShinobiCapability.get(mc.player).map(d -> d.creator().dream()).orElse("");
        if (id.isEmpty() && com.noirm.client.ClientCreator.life() != null) {
            id = com.noirm.client.ClientCreator.life().dream;
        }
        dream = Dreams.known(id) ? Dreams.title(id) : Component.empty();
        eye = new Eye(mc.level);
        before = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        age = 0f;
        room = 100;
        wanted = true;
        place(mc, 1f);
        mc.setCameraEntity(eye);
    }

    /** Another way of waking up takes over. */
    static void leave() {
        if (wanted) {
            stop();
        }
    }

    private static void stop() {
        Minecraft mc = Minecraft.getInstance();
        if (eye != null && mc.getCameraEntity() == eye && mc.player != null) {
            mc.setCameraEntity(mc.player);
        }
        if (before != null) {
            mc.options.setCameraType(before);
        }
        eye = null;
        before = null;
        wanted = false;
        age = -1f;
        open = -1f;
    }

    /** Through your own eyes from here on: they still have to open. */
    private static void own(Minecraft mc) {
        if (mc.getCameraEntity() == eye) {
            mc.setCameraEntity(mc.player);
        }
        mc.options.setCameraType(before);
        eye = null;
        before = null;
        open = 0f;
    }

    /** Is the camera out there, looking at you? */
    static boolean out() {
        return wanted && open < 0f;
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0f, 1f);
        return t * t * t * (t * (t * 6f - 15f) + 10f);
    }

    private static void place(Minecraft mc, float partial) {
        Vec3 head = mc.player.getEyePosition(partial);
        float t = Mth.clamp(age / LASTS, 0f, 1f);
        float yaw = mc.player.getViewYRot(partial);
        float up = mc.player.getViewXRot(partial);
        // out from the face, round to the back, then home into the eyes
        float round = smooth(t / HOME);
        float home = smooth((t - HOME) / (1f - HOME));
        double far = Mth.lerp(home, Mth.lerp(smooth(t / (HOME * 0.9f)), 1.15, 9.5), 0.02);
        float tilt = Mth.lerp(home, 24f * smooth(t / HOME), up);
        Vec3 out = Vec3.directionFromRotation(-tilt, yaw + 180f * round);
        Vec3 to = head.add(out.scale(far));
        BlockHitResult wall = mc.level.clip(new ClipContext(head, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        double free = wall.getType() == HitResult.Type.MISS ? 100 : Math.max(0.35, wall.getLocation().distanceTo(head) - 0.25);
        room = free < room ? free : room + (free - room) * 0.08; // in front of a wall at once, away from it slowly
        to = head.add(out.scale(Math.min(far, room)));
        eye.setPos(to.x, to.y - EYE, to.z);
        eye.xo = eye.xOld = eye.getX();
        eye.yo = eye.yOld = eye.getY();
        eye.zo = eye.zOld = eye.getZ();
        float look = (float) Math.toDegrees(Math.atan2(out.x, -out.z));
        float down = (float) Math.toDegrees(Math.asin(Mth.clamp(out.y, -1, 1)));
        eye.setYRot(look);
        eye.yRotO = look;
        eye.setXRot(down);
        eye.xRotO = down;
    }

    @SubscribeEvent
    public static void wakingFrame(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START || !wanted) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !mc.player.isAlive() || open < 0f && (eye == null || eye.level() != mc.level || mc.getCameraEntity() != eye)) {
            stop();
            return;
        }
        float now = mc.player.tickCount + event.renderTickTime;
        float dt = Mth.clamp(now - lastFrame, 0f, 4f);
        lastFrame = now;
        if (open >= 0f) {
            open += mc.isPaused() ? 0f : dt;
            if (open >= OPENS) {
                stop();
            }
            return;
        }
        if (!mc.isPaused() && !(mc.screen instanceof CreatorScreen)) {
            boolean go = mc.options.keyUp.isDown() || mc.options.keyDown.isDown() || mc.options.keyLeft.isDown() || mc.options.keyRight.isDown() || mc.options.keyJump.isDown()
                    || mc.options.keyAttack.isDown() || mc.options.keyUse.isDown();
            if (go && age > 8f && age < LASTS * HOME) {
                age = LASTS * HOME;
            }
            float was = age;
            age += dt * (go ? 2.2f : 1f);
            if (was < LASTS - SHUT && age >= LASTS - SHUT) {
                CreatorSounds.wake();
            }
        }
        if (age >= LASTS) {
            own(mc);
            return;
        }
        place(mc, event.renderTickTime);
    }

    @SubscribeEvent
    public static void wakingHud(RenderGuiOverlayEvent.Pre event) {
        if (wanted) {
            event.setCanceled(true);
        }
    }

    /** No hand and no name while the camera is out. */
    @SubscribeEvent
    public static void wakingHand(RenderHandEvent event) {
        if (out()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void wakingTag(RenderNameTagEvent event) {
        if (out() && event.getEntity() == Minecraft.getInstance().player) {
            event.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);
        }
    }

    /** How far the lids are down (0-1): shut as the camera comes home, then open, half shut again, open. */
    private static float lids() {
        if (open < 0f) {
            return smooth((age - (LASTS - SHUT)) / (SHUT - 2f));
        }
        if (open < 12f) {
            return 1f - 0.55f * smooth(open / 12f);
        }
        return open < 18f ? 0.45f + 0.35f * smooth((open - 12f) / 6f) : 0.8f * (1f - smooth((open - 18f) / (OPENS - 18f)));
    }

    /** Who opens their eyes here. */
    @SubscribeEvent
    public static void wakingWords(RenderGuiEvent.Post event) {
        if (!wanted || age <= 0f && open < 0f) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        Font font = Minecraft.getInstance().font;
        int w = g.guiWidth();
        int h = g.guiHeight();
        float lids = lids();
        int bar = open < 0f ? Math.round(h * 0.1f) : Math.round(h * 0.1f * Mth.clamp(1f - open / OPENS, 0f, 1f));
        for (int x = 0; x < w; x += 4) {
            float side = x * 2f / w - 1f;
            // a lid is round: it comes down in the corners first
            float down = Mth.clamp(lids * (1f + 0.5f * side * side), 0f, 1f);
            int to = Math.round(Mth.lerp(down, bar, h * 0.52f));
            to = Math.max(to, bar);
            g.fill(x, 0, x + 4, to, 0xFF000000);
            g.fill(x, h - to, x + 4, h, 0xFF000000);
        }
        if (open >= 0f) {
            return;
        }
        float a = Mth.clamp(Math.min((age - 34f) / 16f, (LASTS * HOME - age) / 14f), 0f, 1f);
        if (a > 0.03f) {
            float k = Math.min(2.4f, w * 0.8f / Math.max(1, font.width(name)));
            int y = Math.round(h * 0.66f);
            Desk.stroke(g, w / 2 - Math.round(font.width(name) * k / 2f) - 14, y + Math.round(k * 7), Math.round(font.width(name) * k) + 28, 9, Desk.alpha(0xB0281E, a * 0.9f));
            Desk.scaled(g, font, name, w / 2f - font.width(name) * k / 2f, y, k, Desk.alpha(0xFFF6E4, a), true);
            Desk.centred(g, font, dream.getString(), w / 2, y + Math.round(k * 9) + 9, Desk.alpha(0xE8CFA0, a), true);
        }
    }

    /** "New recipes" doesn't slide over your ninja card: the first clothes in your bag set it off at that very moment. */
    @SubscribeEvent
    public static void onRecipeToast(net.minecraftforge.client.event.ToastAddEvent event) {
        if (event.getToast() instanceof net.minecraft.client.gui.components.toasts.RecipeToast
                && Minecraft.getInstance().screen instanceof CreatorScreen) {
            event.setCanceled(true);
        }
    }
}
