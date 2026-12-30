package com.noirm.client.speed;

import com.noirm.Noirm;
import com.noirm.client.EyesNow;
import com.noirm.speed.SpeedSettings;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Whoever is wholly behind walls isn't drawn: a village has most of its people indoors. A few straight lines go from the eye to
 * the corners of a body through the blocks between; if every one of them meets a whole block, nobody could see it. Asked anew ten times a
 * second for somebody hidden and four times for somebody in sight, so it costs almost nothing.
 * Never while your eyes are open (they look through walls), never for somebody who glows, and never outside the world's own picture.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class Unseen {
    private static final int SEEN_FOR = 250, HIDDEN_FOR = 50;
    /** Closer than this everybody is drawn; wider bodies too. */
    private static final double NEAR = 3, WIDEST = 4;

    private static final class Answer {
        long until;
        boolean hidden;
    }

    private static final Int2ObjectOpenHashMap<Answer> ANSWERS = new Int2ObjectOpenHashMap<>();
    private static final BlockPos.MutableBlockPos AT = new BlockPos.MutableBlockPos();
    private static boolean world, off;
    private static Level of;
    private static int hidden, hiddenBefore;

    private Unseen() {}

    /** How many weren't drawn in the last frame. */
    public static int count() {
        return hiddenBefore;
    }

    /** Only while the game draws the world's own bodies: other views (an eye that looks through walls, a scene) decide for themselves. */
    @SubscribeEvent
    public static void unseenWindow(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            Minecraft mc = Minecraft.getInstance();
            world = true;
            hiddenBefore = hidden;
            hidden = 0;
            off = !SpeedSettings.hideUnseen() || mc.player == null || mc.player.isSpectator() || EyesNow.open(mc.player);
            if (of != mc.level || ANSWERS.size() > 2000) {
                of = mc.level;
                ANSWERS.clear();
            }
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            world = false;
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void unseenBody(RenderLivingEvent.Pre<?, ?> event) {
        if (!world || off || Speed.inShadowPass()) {
            return;
        }
        LivingEntity body = event.getEntity();
        Minecraft mc = Minecraft.getInstance();
        if (body == mc.getCameraEntity() || body == mc.player || mc.shouldEntityAppearGlowing(body)) {
            return;
        }
        Answer answer = ANSWERS.get(body.getId());
        long now = Util.getMillis();
        if (answer == null) {
            ANSWERS.put(body.getId(), answer = new Answer());
        }
        if (now >= answer.until) {
            Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
            answer.hidden = behindWalls(body.level(), eye, body.getBoundingBoxForCulling());
            answer.until = now + (answer.hidden ? HIDDEN_FOR : SEEN_FOR + (body.getId() & 63)); // (not everybody in the same frame)
        }
        if (answer.hidden) {
            hidden++;
            event.setCanceled(true);
        }
    }

    /** Whether no line from {@code eye} reaches {@code box}. */
    public static boolean behindWalls(Level level, Vec3 eye, AABB box) {
        if (box.getXsize() > WIDEST || box.getYsize() > WIDEST * 1.5) {
            return false;
        }
        AABB b = box.inflate(0.45); // hair, a cape, a sword, and the step they take before the next look
        if (b.inflate(NEAR).contains(eye)) {
            return false;
        }
        double mx = (b.minX + b.maxX) / 2, my = (b.minY + b.maxY) / 2, mz = (b.minZ + b.maxZ) / 2;
        if (open(level, eye, mx, my, mz) || open(level, eye, mx, b.maxY, mz) || open(level, eye, mx, b.minY + 0.5, mz)) {
            return false;
        }
        for (int i = 0; i < 8; i++) {
            if (open(level, eye, (i & 1) == 0 ? b.minX : b.maxX, (i & 2) == 0 ? b.minY + 0.5 : b.maxY, (i & 4) == 0 ? b.minZ : b.maxZ)) {
                return false;
            }
        }
        return true;
    }

    /** Whether nothing whole stands between {@code eye} and the point. Walks block by block. */
    private static boolean open(Level level, Vec3 eye, double tx, double ty, double tz) {
        double dx = tx - eye.x, dy = ty - eye.y, dz = tz - eye.z;
        int x = Mth.floor(eye.x), y = Mth.floor(eye.y), z = Mth.floor(eye.z);
        int ex = Mth.floor(tx), ey = Mth.floor(ty), ez = Mth.floor(tz);
        int sx = dx > 0 ? 1 : -1, sy = dy > 0 ? 1 : -1, sz = dz > 0 ? 1 : -1;
        double stepX = dx == 0 ? 1e9 : Math.abs(1 / dx), stepY = dy == 0 ? 1e9 : Math.abs(1 / dy), stepZ = dz == 0 ? 1e9 : Math.abs(1 / dz);
        double nextX = dx == 0 ? 1e9 : (dx > 0 ? x + 1 - eye.x : eye.x - x) * stepX;
        double nextY = dy == 0 ? 1e9 : (dy > 0 ? y + 1 - eye.y : eye.y - y) * stepY;
        double nextZ = dz == 0 ? 1e9 : (dz > 0 ? z + 1 - eye.z : eye.z - z) * stepZ;
        for (int i = 0; i < 400; i++) {
            if (x == ex && y == ey && z == ez) {
                return true;
            }
            if (nextX < nextY && nextX < nextZ) {
                x += sx;
                nextX += stepX;
            } else if (nextY < nextZ) {
                y += sy;
                nextY += stepY;
            } else {
                z += sz;
                nextZ += stepZ;
            }
            if (x == ex && y == ey && z == ez) {
                return true;
            }
            BlockState state = level.getBlockState(AT.set(x, y, z));
            if (state.canOcclude() && state.isSolidRender(level, AT)) {
                return false;
            }
        }
        return true;
    }
}
