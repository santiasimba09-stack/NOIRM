package com.noirm.client.rinnegan;

import com.noirm.Noirm;
import com.noirm.rinnegan.RinneDoor;
import com.noirm.rinnegan.RinnePackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ProgressScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Walking through a door without a break. The land behind it is already built here ({@link DoorScene}), so from the moment the eye
 * passes the water that land is what is drawn, all of it and live: while the server still has to notice, while the other world is
 * being sent, until the real one stands there and takes its place from the middle outwards. No "Loading terrain" in between, and
 * the step, the turn of the head and the speed one had go on over there.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class DoorCrossing {
    /** How long the real land takes to come through (ms), how long it is waited for at most, and how long for the server's word. */
    private static final long COMES = 650, WAITS = 9000, WORD = 900;
    /** This close to the water the eye is already in it (blocks). */
    private static final double SKIN = 0.16;

    private static DoorScene scene;
    private static boolean active, said, arrived, front;
    /** The door here: its foot and its way, and how far the world is turned on the other side. */
    private static Vec3 foot = Vec3.ZERO;
    private static float facing, by;
    private static String level = "";
    private static long since, arrivedAt, there;
    /** How the player went, the moment before. */
    private static Vec3 at = Vec3.ZERO, speed = Vec3.ZERO;
    private static float yaw, pitch;
    /** Where they wait over there until there is ground. */
    private static Vec3 stood;
    /** The side of the door nearest to the player on which they were a frame ago, and that door. */
    private static int near = -1;
    private static double side;
    /** The eye is in the water of this door right now. */
    private static RinneDoor skin;

    private DoorCrossing() {}

    // ---------------------------------------------------------------- where things are

    /** {@code p} as the door sees it: x across, y up from its foot, z before it. */
    private static Vec3 from(Vec3 foot, float facing, Vec3 p) {
        Vec3 d = p.subtract(foot);
        float a = facing * Mth.DEG_TO_RAD, sin = Mth.sin(a), cos = Mth.cos(a);
        return new Vec3(d.x * cos + d.z * sin, d.y, -d.x * sin + d.z * cos);
    }

    private static boolean within(Vec3 local, double height, double more) {
        double x = local.x / (RinneDoor.WIDE + more), y = (local.y + height - RinneDoor.LIFT - RinneDoor.TALL) / (RinneDoor.TALL + more);
        return x * x + y * y <= 1;
    }

    private static Vec3 turned(Vec3 v) {
        return v.yRot(-by * Mth.DEG_TO_RAD);
    }

    /** Is the land behind a door all that is drawn now? Then no door is drawn over it. */
    static boolean covers() {
        return active && scene != null && !arrived || skin != null;
    }

    // ---------------------------------------------------------------- it begins and ends

    /** The server took the player through: whatever they have not been told yet, they are over there now. */
    public static void start(RinnePackets.DoorPass pass) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        if (!active) {
            RinneDoor door = nearest(mc.player.position());
            if (door == null) {
                return;
            }
            begin(door, from(door.position(), door.facing(), mc.player.position()).z >= 0);
        }
        said = true;
        level = pass.level();
        remember(mc.player);
    }

    private static RinneDoor nearest(Vec3 to) {
        RinneDoor best = null;
        double least = 36;
        for (RinneDoor door : DoorRenderer.doors(Minecraft.getInstance())) {
            double far = door.distanceToSqr(to);
            if (far < least) {
                least = far;
                best = door;
            }
        }
        return best;
    }

    private static void begin(RinneDoor door, boolean before) {
        end();
        scene = DoorRenderer.scene(door);
        if (scene != null) {
            scene.held = true;
            by = scene.view.there() - scene.view.here() + 180f;
        }
        foot = door.position();
        facing = door.facing();
        front = before;
        active = true;
        since = System.currentTimeMillis();
    }

    private static void end() {
        if (scene != null) {
            scene.held = false;
        }
        scene = null;
        active = said = arrived = false;
        stood = null;
        there = 0;
    }

    private static void remember(LocalPlayer me) {
        at = me.position();
        speed = me.getDeltaMovement();
        yaw = me.getYRot();
        pitch = me.getXRot();
    }

    /** Over there now: the same step goes on. */
    private static void arrive(Minecraft mc, LocalPlayer me) {
        arrived = true;
        arrivedAt = System.currentTimeMillis();
        if (scene == null) {
            return;
        }
        boolean far = !scene.view.level().equals(from);
        Vec3 before = me.position();
        if (!far) { // the client was a step further than the server knew
            Vec3 local = from(foot, facing, at), to = scene.view.at().add(turned(new Vec3(at.x - foot.x, 0, at.z - foot.z))).add(0, local.y, 0);
            if (to.distanceToSqr(before) < 1.5 && mc.level.noCollision(me, me.getDimensions(me.getPose()).makeBoundingBox(to))) {
                me.setPos(to);
                me.xo = me.xOld = to.x;
                me.yo = me.yOld = to.y;
                me.zo = me.zOld = to.z;
            }
        }
        me.setDeltaMovement(turned(speed));
        float turn = yaw + by;
        me.setYRot(turn);
        me.setXRot(pitch);
        me.yRotO = turn;
        me.xRotO = pitch;
        me.setYHeadRot(turn);
        me.yHeadRotO = turn;
        me.yBob = me.yBobO = turn;
        me.xBob = me.xBobO = pitch;
        me.setYBodyRot(turn);
        me.yBodyRotO = turn;
        stood = sent(mc, me.blockPosition()) ? null : me.position();
    }

    /** The world the player was in while they went. */
    private static String from = "";

    @SubscribeEvent
    public static void everyFrame(TickEvent.RenderTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.START) {
            return;
        }
        LocalPlayer me = mc.player;
        skin = null;
        if (me == null || mc.level == null) {
            end();
            near = -1;
            return;
        }
        long now = System.currentTimeMillis();
        if (active) {
            if (!arrived) {
                if (said && scene == null) {
                    end();
                    return;
                }
                if (over(mc, me)) {
                    arrive(mc, me);
                } else if (now - since > (said ? WAITS : WORD) || !said && from(foot, facing, me.getPosition(event.renderTickTime)).z > 0 == front) {
                    end(); // it wasn't taken after all, or they stepped back
                } else {
                    from = mc.level.dimension().location().toString();
                    remember(me);
                }
            } else if (there == 0 && (now - arrivedAt > WAITS || stands(mc, me))) {
                there = now;
            } else if (there != 0 && now - there > COMES) {
                end();
            }
            near = -1;
            return;
        }
        from = mc.level.dimension().location().toString();
        // does the eye go through one, ahead of the server's word?
        RinneDoor door = me.isPassenger() || me.isSpectator() ? null : nearest(me.position());
        if (door == null || door.openness(0f) < 0.6f || DoorRenderer.scene(door) == null || !DoorRenderer.scene(door).ready()) {
            near = -1;
            return;
        }
        Vec3 local = from(door.position(), door.facing(), me.getPosition(event.renderTickTime));
        boolean within = within(local, me.getBbHeight() * 0.5, 0.05);
        if (near == door.getId() && within && side > 0 != local.z > 0 && Math.abs(side - local.z) < 4) {
            begin(door, side > 0);
            remember(me);
            near = -1;
            return;
        }
        near = door.getId();
        side = local.z;
        if (within && Math.abs(local.z) < SKIN && mc.options.getCameraType().isFirstPerson()) {
            skin = door;
        }
    }

    /** Has the server's word reached the body: is it standing over there? */
    private static boolean over(Minecraft mc, LocalPlayer me) {
        return said && scene != null && mc.level.dimension().location().toString().equals(level) && me.position().distanceToSqr(scene.view.at()) < 25
                && (!level.equals(from) || me.position().distanceToSqr(at) > 1 || foot.distanceToSqr(scene.view.at()) < 16);
    }

    /** Has the server sent the land at {@code pos} yet? (The client's own {@code hasChunkAt} always says yes.) */
    private static boolean sent(Minecraft mc, BlockPos pos) {
        return mc.level.getChunkSource().getChunk(pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.FULL, false) != null;
    }

    /** Does the land round the player stand, all that is near? */
    private static boolean stands(Minecraft mc, LocalPlayer me) {
        BlockPos pos = me.blockPosition();
        long waited = System.currentTimeMillis() - arrivedAt;
        if (waited < 150 || !sent(mc, pos)) { // the pieces of the old land are still there for a frame or two
            return false;
        }
        for (int x = -2; x <= 2 && waited < 4000; x++) {
            for (int z = -2; z <= 2; z++) {
                if (!sent(mc, pos.offset(x * 16, 0, z * 16))) {
                    return false;
                }
            }
        }
        return mc.levelRenderer.isChunkCompiled(pos) && (mc.levelRenderer.hasRenderedAllChunks() || waited > 3000);
    }

    /** With nothing under their feet yet, nobody falls: they wait in the step they took, and then go on with it. */
    @SubscribeEvent
    public static void holdStill(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer me = mc.player;
        if (!active || me == null || mc.level == null) {
            return;
        }
        if (event.phase == TickEvent.Phase.START) { // before the first step over there: several of them may pass until the next picture
            if (!arrived && over(mc, me)) {
                arrive(mc, me);
            }
            return;
        }
        if (!arrived) {
            return;
        }
        if (stood == null && !sent(mc, me.blockPosition())) {
            stood = me.position();
        }
        if (stood == null) {
            return;
        }
        if (me.position().distanceToSqr(stood) > 9) { // the server knows better
            stood = null;
        } else if (sent(mc, me.blockPosition())) {
            stood = null;
            me.setDeltaMovement(turned(speed));
        } else {
            me.setPos(stood);
            me.setDeltaMovement(Vec3.ZERO);
            me.xo = me.xOld = stood.x;
            me.yo = me.yOld = stood.y;
            me.zo = me.zOld = stood.z;
        }
    }

    /** The screens that would come between the two worlds stay away: there is something better to look at. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void noScreens(ScreenEvent.Opening event) {
        if (!active || !said || scene == null) {
            return;
        }
        if (event.getNewScreen() instanceof ProgressScreen) {
            event.setCanceled(true); // the last picture stays for the moment it takes
        } else if (event.getNewScreen() instanceof ReceivingLevelScreen) {
            event.setNewScreen(null);
        }
    }

    // ---------------------------------------------------------------- drawn

    /** From {@link DoorRenderer}, at every stage of the world. */
    static void draw(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 eye = event.getCamera().getPosition();
        // the last stage that still tells how the camera is turned (what AFTER_LEVEL hands over is the lens instead)
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER) {
            if (skin != null && !skin.isRemoved() && DoorRenderer.scene(skin) != null) {
                DoorRenderer.whole(mc, DoorRenderer.scene(skin), skin.position().subtract(eye), true, event, 0f);
            } else if (active && !arrived && scene != null && mc.level.dimension().location().toString().equals(from)) {
                DoorRenderer.whole(mc, scene, foot.subtract(eye), true, event, 0f);
            }
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS && active && arrived && scene != null) {
            // under the bodies: one's own is really there already
            float t = there == 0 ? 0f : Mth.clamp((System.currentTimeMillis() - there) / (float) COMES, 0f, 1f);
            if (t < 1f) {
                DoorRenderer.whole(mc, scene, scene.view.at().subtract(eye), false, event, t);
            }
        }
    }

    /** The water closes behind the eye: rings of light that run outwards. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void water(RenderGuiEvent.Pre event) {
        float t = (System.currentTimeMillis() - since) / 420f;
        if (active && t >= 0f && t < 1f) {
            TradeView.rings(0.05f + 2.4f * (float) Math.pow(t, 0.8), 0.75f * (1 - t) * (1 - t));
        }
    }
}
