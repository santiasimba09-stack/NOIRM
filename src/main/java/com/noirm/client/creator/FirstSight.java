package com.noirm.client.creator;

import com.noirm.Noirm;
import com.noirm.client.anim.HumanoidAnimator;
import com.noirm.client.impact.SceneCamera;
import com.noirm.creator.Dreams;
import com.noirm.creator.NinjaNames;
import com.noirm.impact.FeelSettings;
import com.noirm.living.origin.Opening;
import com.noirm.player.ShinobiCapability;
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
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Waking up before a great view, four ways ({@link Opening}): the screen is black with the land's name on it until the land has
 * come, then your eyes open where you are, and you get up. Any key gets you up at once. The bodies' side is
 * {@code tools/animgen/gen_waking.py}; the times here follow it.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class FirstSight {
    private static final float EYE = 1.62f;
    /** The name stands at least this long; the land gets this long to be drawn; the longest night. */
    private static final int NAME = 64, DRAWN = 200, NIGHT = 1400;
    private static final float OPENS = 34f, SHUT = 12f;

    /**
     * The camera's path: time, then where it is (ahead, right, up from the feet), then where it looks (turned right, down).
     * The last key of each is your own eyes.
     */
    private static final float[][] LEDGE = {
            {0, .4f, 0, 1.02f, 4, 78}, {40, .4f, 0, 1.02f, 0, 70}, {70, .36f, 0, 1.05f, -34, 6}, {98, .36f, 0, 1.05f, 32, 1}, {122, .36f, 0, 1.05f, 6, 3},
            {146, .3f, .05f, 1.2f, 2, 15}, {162, .1f, .02f, 1.55f, 0, 5}, {175, 0, 0, EYE, 0, 0}};
    private static final float[][] HORIZON = {
            {0, -15, 5.4f, 5.6f, -13, 11}, {90, -8, 3.1f, 2.7f, -13, 4}, {158, -3.4f, 1.25f, 1.95f, -8, 2}, {204, -.7f, .1f, 1.7f, 0, 1}, {216, 0, 0, EYE, 0, 0}};
    private static final float[][] GRASS = {
            {0, -1.2f, .1f, 4.4f, 38, 88}, {68, -1.3f, 0, 2.5f, 4, 88}, {72, -1.3f, 0, 2.4f, 2, 88},
            {72.01f, -1.35f, 0, .42f, -4, -84}, {108, -1.35f, 0, .42f, 5, -80}, {134, .1f, 0, .98f, 0, -4}, {160, .2f, 0, 1.0f, -8, 3}, {184, .15f, .05f, 1.25f, 0, 13},
            {202, .05f, 0, 1.58f, 0, 2}, {215, 0, 0, EYE, 0, 0}};
    private static final float[][] FIRE = {
            {0, 3.9f, -.35f, .62f, 176, 4}, {66, 3.7f, .9f, .75f, 194, 4}, {118, 1.6f, 3.6f, 1.2f, 247, 7}, {164, -2.4f, 3.2f, 1.9f, 316, 7}, {204, -2.8f, .9f, 2.0f, 350, 5},
            {232, -.5f, .05f, 1.68f, 360, 1}, {242, 0, 0, EYE, 360, 0}};
    /** Where the way changes from one picture to another (a blink), and when you start to get up. */
    private static final float CUT = 72f;

    private static final class Eye extends Marker {
        Eye(ClientLevel level) {
            super(EntityType.MARKER, level);
        }

        @Override
        protected float getEyeHeight(Pose pose, EntityDimensions dimensions) {
            return EYE;
        }
    }

    private static Opening.Seen seen;
    private static boolean there;
    private static Eye eye;
    private static CameraType before;
    /** Ticks of black so far (-1: not playing), ticks since the eyes opened (-1: still black), ticks since the end. */
    private static float black = -1f, age = -1f, after = -1f;
    private static float arrived, lastFrame;
    private static long fairUntil;
    private static String name = "";
    private static Component dream = Component.empty();

    private FirstSight() {}

    /** The server's word: how it will be, then (with a height) that you are there. */
    public static void seen(Opening.Seen s) {
        seen = s;
        there = !Double.isNaN(s.y());
        if (black < 0f && !com.noirm.client.ClientCreator.busy()) { // the view was found after the creator had closed
            Waking.leave();
            begin();
        }
    }

    /** The creator is closing. False: this world has no view for you. */
    static boolean begin() {
        Minecraft mc = Minecraft.getInstance();
        if (seen == null || mc.player == null || mc.level == null || SceneCamera.playing() || !FeelSettings.sceneCamera() || mc.getCameraEntity() != mc.player) {
            seen = null;
            return false;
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
        black = 0f;
        age = after = -1f;
        arrived = -1f;
        lastFrame = mc.player.tickCount;
        eye.setPos(mc.player.getX(), mc.player.getY(), mc.player.getZ());
        mc.setCameraEntity(eye);
        return true;
    }

    /** How much of the sky's moods to leave out (1: all): you wake up to fair weather, and it takes a minute to turn. */
    public static float fair() {
        if (black >= 0f) {
            fairUntil = Minecraft.getInstance().level == null ? 0 : Minecraft.getInstance().level.getGameTime() + 1200;
            return 1f;
        }
        long left = Minecraft.getInstance().level == null ? 0 : fairUntil - Minecraft.getInstance().level.getGameTime();
        return left <= 0 || left > 1200 ? 0f : Math.min(1f, left / 600f);
    }

    static boolean out() {
        return black >= 0f && after < 0f;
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
        seen = null;
        there = false;
        black = age = after = -1f;
    }

    private static float[][] path() {
        return switch (seen.way()) {
            case LEDGE -> LEDGE;
            case HORIZON -> HORIZON;
            case GRASS -> GRASS;
            case FIRE -> FIRE;
        };
    }

    /** Do the eyes close as the camera comes home, or has it been your own eyes all along? */
    private static boolean closes() {
        return seen.way() == Opening.Way.HORIZON || seen.way() == Opening.Way.FIRE;
    }

    private static float rises() {
        return switch (seen.way()) {
            case LEDGE -> 122;
            case HORIZON -> 158;
            case GRASS -> 160;
            case FIRE -> 164;
        };
    }

    /** One number of the path at {@code t}: a smooth curve through the keys that never overshoots them. */
    private static float on(float[][] keys, int what, float t) {
        int i = 0;
        while (i < keys.length - 2 && t >= keys[i + 1][0]) {
            i++;
        }
        float[] a = keys[i], b = keys[i + 1];
        float h = b[0] - a[0], u = Mth.clamp((t - a[0]) / h, 0f, 1f);
        float ma = slope(keys, i, what), mb = slope(keys, i + 1, what), u2 = u * u, u3 = u2 * u;
        return (2 * u3 - 3 * u2 + 1) * a[what] + (u3 - 2 * u2 + u) * h * ma + (3 * u2 - 2 * u3) * b[what] + (u3 - u2) * h * mb;
    }

    private static float slope(float[][] keys, int i, int what) {
        if (i == 0 || i == keys.length - 1) {
            return 0f;
        }
        float l = (keys[i][what] - keys[i - 1][what]) / (keys[i][0] - keys[i - 1][0]), r = (keys[i + 1][what] - keys[i][what]) / (keys[i + 1][0] - keys[i][0]);
        if (l * r <= 0 || keys[i][0] - keys[i - 1][0] < .5f || keys[i + 1][0] - keys[i][0] < .5f) {
            return 0f;
        }
        return 2 * l * r / (l + r);
    }

    private static void place(Minecraft mc) {
        float[][] keys = path();
        float t = Math.min(age, keys[keys.length - 1][0]);
        Vec3 feet = new Vec3(mc.player.getX(), mc.player.getY(), mc.player.getZ());
        Vec3 ahead = Vec3.directionFromRotation(0, seen.yaw()), right = Vec3.directionFromRotation(0, seen.yaw() + 90);
        float tall = mc.player.getEyeHeight() / EYE;
        Vec3 at = feet.add(ahead.scale(on(keys, 1, t))).add(right.scale(on(keys, 2, t))).add(0, on(keys, 3, t) * tall, 0);
        // nothing between the camera and you: it comes nearer instead
        Vec3 head = feet.add(0, Math.min(1.5, on(keys, 3, t) + .3) * tall, 0);
        if (at.distanceToSqr(head) > 1.2) {
            var wall = mc.level.clip(new ClipContext(head, at, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
            if (wall.getType() != HitResult.Type.MISS) {
                at = head.add(at.subtract(head).scale(Math.max(.1, (wall.getLocation().distanceTo(head) - .3) / at.distanceTo(head))));
            }
        }
        eye.setPos(at.x, at.y - EYE, at.z);
        eye.xo = eye.xOld = eye.getX();
        eye.yo = eye.yOld = eye.getY();
        eye.zo = eye.zOld = eye.getZ();
        float yaw = seen.yaw() + on(keys, 4, t);
        eye.setYRot(yaw);
        eye.yRotO = yaw;
        eye.setXRot(on(keys, 5, t));
        eye.xRotO = eye.getXRot();
    }

    /** Enough of the land has come, and been drawn. */
    private static boolean drawn(Minecraft mc) {
        if (!there || mc.player.distanceToSqr(seen.x(), mc.player.getY(), seen.z()) > 400) {
            return false;
        }
        if (arrived < 0f) {
            arrived = black;
        }
        if (black - arrived > DRAWN) {
            return true;
        }
        int r = Math.min(mc.options.getEffectiveRenderDistance(), 12) - 1, cx = mc.player.chunkPosition().x, cz = mc.player.chunkPosition().z, have = 0, all = 0;
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                all++;
                have += mc.level.getChunkSource().hasChunk(cx + x, cz + z) ? 1 : 0;
            }
        }
        return have >= all * .97f && black - arrived > 30 && mc.levelRenderer.hasRenderedAllChunks();
    }

    @SubscribeEvent
    public static void firstFrame(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START || black < 0f) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !mc.player.isAlive() || eye != null && (eye.level() != mc.level || mc.getCameraEntity() != eye)) {
            stop();
            return;
        }
        float now = mc.player.tickCount + event.renderTickTime, dt = mc.isPaused() ? 0f : Mth.clamp(now - lastFrame, 0f, 3f);
        lastFrame = now;
        if (after >= 0f) {
            after += dt;
            if (after >= OPENS) {
                stop();
            }
            return;
        }
        if (there) { // land that comes late lets you sink into it: you stay where you were put
            if (mc.player.distanceToSqr(seen.x(), seen.y(), seen.z()) > 1e-4) {
                mc.player.setPos(seen.x(), seen.y(), seen.z());
                mc.player.setOldPosAndRot();
            }
            mc.player.setDeltaMovement(Vec3.ZERO);
        }
        if (age < 0f) {
            black += dt;
            eye.setPos(mc.player.getX(), mc.player.getY(), mc.player.getZ()); // the land is asked for where the camera is
            eye.xo = eye.xOld = eye.getX();
            eye.yo = eye.yOld = eye.getY();
            eye.zo = eye.zOld = eye.getZ();
            if (there) {
                eye.setYRot(seen.yaw());
                eye.yRotO = seen.yaw();
            }
            if (black >= NAME && drawn(mc)) {
                age = 0f;
                CreatorSounds.wake();
                HumanoidAnimator.playOnPlayer(mc.player.getId(), Noirm.id("wake_" + seen.way().name().toLowerCase(java.util.Locale.ROOT)),
                        switch (seen.way()) {
                            case LEDGE -> 175;
                            case HORIZON -> 230;
                            case GRASS -> 215;
                            case FIRE -> 250;
                        }, mc.level.getGameTime(), 1);
            } else if (black > NIGHT) {
                stop();
            }
            return;
        }
        boolean go = mc.screen == null && (mc.options.keyUp.isDown() || mc.options.keyDown.isDown() || mc.options.keyLeft.isDown() || mc.options.keyRight.isDown()
                || mc.options.keyJump.isDown() || mc.options.keyAttack.isDown() || mc.options.keyUse.isDown());
        if (go && age > 12f && age < rises()) { // up, now
            skip(mc, rises());
        }
        float was = age, end = path()[path().length - 1][0];
        age += dt;
        // your body looks where the scene looks, whatever the mouse does
        mc.player.setYRot(seen.yaw());
        mc.player.yRotO = mc.player.yHeadRot = mc.player.yHeadRotO = mc.player.yBodyRot = mc.player.yBodyRotO = seen.yaw();
        mc.player.setXRot(0);
        mc.player.xRotO = 0;
        if (closes() && was < end - SHUT && age >= end - SHUT) {
            CreatorSounds.wake();
        }
        if (age >= end) {
            mc.setCameraEntity(mc.player);
            mc.options.setCameraType(before);
            eye = null;
            before = null;
            after = closes() ? 0f : OPENS;
            return;
        }
        place(mc);
    }

    /** Jumps the scene, body and camera, to {@code to}. */
    private static void skip(Minecraft mc, float to) {
        int all = seen.way() == Opening.Way.LEDGE ? 175 : seen.way() == Opening.Way.HORIZON ? 230 : seen.way() == Opening.Way.GRASS ? 215 : 250;
        HumanoidAnimator.playOnPlayer(mc.player.getId(), Noirm.id("wake_" + seen.way().name().toLowerCase(java.util.Locale.ROOT)), all, mc.level.getGameTime() - (long) to, 1);
        age = to;
    }

    @SubscribeEvent
    public static void firstSteps(MovementInputUpdateEvent event) {
        if (!out()) {
            return;
        }
        var in = event.getInput();
        in.forwardImpulse = in.leftImpulse = 0;
        in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
    }

    @SubscribeEvent
    public static void firstHud(RenderGuiOverlayEvent.Pre event) {
        if (black >= 0f) {
            event.setCanceled(true);
        }
    }

    /** No name tags over the people in the picture. */
    @SubscribeEvent
    public static void firstNames(net.minecraftforge.client.event.RenderNameTagEvent event) {
        if (out()) {
            event.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);
        }
    }

    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.HIGHEST)
    public static void firstHand(RenderHandEvent event) {
        if (out()) {
            event.setCanceled(true);
        }
    }

    /** Getting up, your head passes where the camera is: from there on you are only a pair of eyes. */
    @SubscribeEvent
    public static void firstBody(net.minecraftforge.client.event.RenderPlayerEvent.Pre event) {
        if (out() && event.getEntity() == Minecraft.getInstance().player && (age < 0f || !closes() && age > (seen.way() == Opening.Way.GRASS ? CUT : 62f))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void firstTag(RenderNameTagEvent event) {
        if (out() && event.getEntity() == Minecraft.getInstance().player) {
            event.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);
        }
    }

    @SubscribeEvent
    public static void firstBlock(net.minecraftforge.client.event.RenderBlockScreenEffectEvent event) {
        if (out()) {
            event.setCanceled(true);
        }
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    /** Eyes that open, half shut again, and open. */
    private static float opening(float t) {
        if (t < 12f) {
            return 1f - .55f * smooth(t / 12f);
        }
        return t < 18f ? .45f + .35f * smooth((t - 12f) / 6f) : .8f * (1f - smooth((t - 18f) / (OPENS - 18f)));
    }

    private static float lids() {
        if (after >= 0f) {
            return opening(after);
        }
        float end = path()[path().length - 1][0], lids = opening(age);
        if (closes()) {
            lids = Math.max(lids, smooth((age - (end - SHUT)) / (SHUT - 2f)));
        } else if (seen.way() == Opening.Way.GRASS) {
            lids = Math.max(lids, 1.2f * smooth(1f - Math.abs(age - CUT) / 9f));
        }
        return Math.min(1f, lids);
    }

    @SubscribeEvent
    public static void firstWords(RenderGuiEvent.Post event) {
        if (black < 0f || seen == null) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        Font font = Minecraft.getInstance().font;
        int w = g.guiWidth(), h = g.guiHeight();
        if (age < 0f && after < 0f) {
            g.fill(0, 0, w, h, 0xFF000000);
            float a = Mth.clamp((black - 10f) / 18f, 0f, 1f);
            if (a > .03f) {
                String land = Component.translatable("card.noirm.land." + seen.land()).getString();
                float k = Math.min(3f, w * .8f / Math.max(1, font.width(land)));
                int y = Math.round(h * .42f), wide = Math.round(font.width(land) * k);
                Desk.stroke(g, w / 2 - wide / 2 - 18, y + Math.round(k * 7), Math.round((wide + 36) * smooth((black - 8f) / 22f)), 11, Desk.alpha(0xB0281E, a * .95f));
                Desk.scaled(g, font, land, w / 2f - wide / 2f, y, k, Desk.alpha(0xFFF6E4, a), true);
                Desk.centred(g, font, Component.translatable("creator.noirm.wake." + seen.way().name().toLowerCase(java.util.Locale.ROOT)).getString(), w / 2, y + Math.round(k * 9) + 14,
                        Desk.alpha(0xB9A98A, a * Mth.clamp((black - 26f) / 16f, 0f, 1f)), true);
            }
            return;
        }
        float end = path()[path().length - 1][0], lids = lids();
        float home = after >= 0f ? Mth.clamp(1f - after / OPENS, 0f, 1f) : closes() ? 1f : Mth.clamp((end - age) / 24f, 0f, 1f);
        int bar = Math.round(h * .1f * home);
        for (int x = 0; x < w; x += 4) {
            float side = x * 2f / w - 1f, down = Mth.clamp(lids * (1f + .5f * side * side), 0f, 1f);
            int to = Math.max(bar, Math.round(Mth.lerp(down, bar, h * .52f)));
            g.fill(x, 0, x + 4, to, 0xFF000000);
            g.fill(x, h - to, x + 4, h, 0xFF000000);
        }
        if (after >= 0f) {
            return;
        }
        float a = Mth.clamp(Math.min((age - 84f) / 16f, (rises() - 4f - age) / 14f), 0f, 1f);
        if (a > .03f) {
            float k = Math.min(2.2f, w * .8f / Math.max(1, font.width(name)));
            int y = Math.round(h * .7f), wide = Math.round(font.width(name) * k);
            Desk.stroke(g, w / 2 - wide / 2 - 14, y + Math.round(k * 7), wide + 28, 9, Desk.alpha(0xB0281E, a * .9f));
            Desk.scaled(g, font, name, w / 2f - wide / 2f, y, k, Desk.alpha(0xFFF6E4, a), true);
            Desk.centred(g, font, dream.getString(), w / 2, y + Math.round(k * 9) + 9, Desk.alpha(0xE8CFA0, a), true);
        }
    }

    @SubscribeEvent
    public static void firstLeft(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
        stop();
    }
}
