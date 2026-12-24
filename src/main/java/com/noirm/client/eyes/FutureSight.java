package com.noirm.client.eyes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.Noirm;
import com.noirm.client.SpaceTimeDraw;
import com.noirm.dojutsu.EyeSkill;
import com.noirm.dojutsu.Sharingan;
import com.noirm.genjutsu.GazePackets;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Seeing what is about to be (docs/WAVE_BOTH_EYES.md). With three tomoe every fighter near you throws a red shadow of
 * where they will be in half a second (a whole one with Far future); Aim lines draws the way of everything thrown or shot.
 * After a glimpse ({@code dojutsu/Glimpse}) the shadows act out what you lived through, a breath ahead of the real ones.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class FutureSight {
    private static final double RANGE = 18, AIM_RANGE = 40;
    private static final int AHEAD = 10, FAR_AHEAD = 20, MEMORY = 5, LEAD = 7;
    private static final int RED = 0xFF1C14;

    private record Shade(Vec3 at, float yaw) {}

    private static final Map<Integer, Deque<Vec3>> TRACKS = new HashMap<>();
    private static final Map<Integer, Shade> SHADES = new HashMap<>();
    private static final Map<Integer, Shade> BEFORE = new HashMap<>();
    /** What the glimpse showed, tick by tick. */
    private static final List<Map<Integer, Shade>> VISION = new ArrayList<>();
    private static int seeing, seeingMax, replay = -1, flash;

    private FutureSight() {}

    public static void vision(GazePackets.Vision packet) {
        if (packet.ticks() > 0) {
            VISION.clear();
            seeing = seeingMax = packet.ticks();
            replay = -1;
        } else {
            seeing = 0;
            replay = 0;
        }
        flash = 12;
    }

    private static boolean sees() {
        return ClientEyes.state().active() && ClientGrowth.now().stage() >= Sharingan.COPY_STAGE;
    }

    @SubscribeEvent
    public static void clientTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.player == null || mc.level == null || mc.isPaused()) {
            return;
        }
        flash = Math.max(0, flash - 1);
        if (seeing > 0) {
            seeing--;
            Map<Integer, Shade> now = new HashMap<>();
            for (LivingEntity e : near(mc, 26)) {
                now.put(e.getId(), new Shade(e.position(), e.yBodyRot));
            }
            VISION.add(now);
        } else if (replay >= 0 && ++replay + LEAD >= VISION.size()) {
            replay = -1;
            VISION.clear();
        }
        BEFORE.clear();
        BEFORE.putAll(SHADES);
        SHADES.clear();
        if (!sees() || seeing > 0) {
            TRACKS.clear();
            return;
        }
        int ahead = ClientGrowth.uses(EyeSkill.FAR_FUTURE) ? FAR_AHEAD : AHEAD;
        List<LivingEntity> near = near(mc, RANGE);
        TRACKS.keySet().removeIf(id -> near.stream().noneMatch(e -> e.getId() == id));
        for (LivingEntity e : near) {
            Deque<Vec3> track = TRACKS.computeIfAbsent(e.getId(), k -> new ArrayDeque<>());
            track.addLast(e.position());
            if (track.size() > MEMORY) {
                track.removeFirst();
            }
            if (track.size() < 3 || !fights(e, mc.player)) {
                continue;
            }
            Vec3 speed = track.peekLast().subtract(track.peekFirst()).scale(1.0 / (track.size() - 1));
            Vec3 flat = new Vec3(speed.x, 0, speed.z);
            if (e.swinging) { // the blow they are throwing carries them on
                flat = flat.add(Vec3.directionFromRotation(0, e.yBodyRot).scale(0.05));
            }
            if (flat.length() < 0.055 && Math.abs(speed.y) < 0.12) {
                continue;
            }
            double rise = e.onGround() ? 0 : speed.y * ahead * 0.5 - 0.02 * ahead * ahead;
            Vec3 to = e.position().add(flat.scale(ahead)).add(0, rise, 0);
            HitResult hit = mc.level.clip(new ClipContext(e.position().add(0, 0.6, 0), to.add(0, 0.6, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
            if (hit.getType() != HitResult.Type.MISS) {
                to = hit.getLocation().add(0, -0.6, 0).subtract(flat.normalize().scale(e.getBbWidth() / 2));
            }
            SHADES.put(e.getId(), new Shade(to, e.yBodyRot));
        }
    }

    private static List<LivingEntity> near(Minecraft mc, double range) {
        return mc.level.getEntitiesOfClass(LivingEntity.class, mc.player.getBoundingBox().inflate(range), e -> e != mc.player && e.isAlive() && !e.isSpectator()
                && !e.isInvisible());
    }

    /** Worth a shadow: another player, or a creature that is fighting or coming for you. */
    private static boolean fights(LivingEntity e, Player me) {
        if (e instanceof Player) {
            return true;
        }
        if (e.isBaby()) {
            return false; // (nobody is afraid of where a child will be)
        }
        Vec3 to = me.position().subtract(e.position());
        return e instanceof Mob mob && (mob.isAggressive() || mob instanceof net.minecraft.world.entity.monster.Enemy || e instanceof com.noirm.entity.SparringNinja)
                && (mob.isAggressive() || e.swinging || Vec3.directionFromRotation(0, e.yHeadRot).dot(to.normalize()) > 0.3);
    }

    // ---------------------------------------------------------------- drawing

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || AwakeningScene.eyesShut()) {
            return;
        }
        float partial = event.getPartialTick();
        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        if (replay >= 0 && replay + LEAD < VISION.size()) {
            Map<Integer, Shade> now = VISION.get(replay + LEAD), next = VISION.get(Math.min(VISION.size() - 1, replay + LEAD + 1));
            now.forEach((id, shade) -> {
                Shade then = next.getOrDefault(id, shade);
                shade(mc, id, shade.at().lerp(then.at(), partial), shade.yaw(), cam, pose, buffers, partial, 0.55f);
            });
        } else {
            SHADES.forEach((id, shade) -> {
                Shade was = BEFORE.getOrDefault(id, shade);
                Vec3 at = was.at().lerp(shade.at(), partial);
                Entity e = mc.level.getEntity(id);
                float apart = e == null ? 0 : (float) at.distanceTo(e.getPosition(partial));
                shade(mc, id, at, shade.yaw(), cam, pose, buffers, partial, Mth.clamp((apart - 0.35f) * 0.45f, 0f, 0.38f));
            });
        }
        if (sees() && ClientGrowth.uses(EyeSkill.AIM_LINES)) {
            Matrix4f m = pose.last().pose();
            VertexConsumer glow = buffers.getBuffer(RenderType.eyes(SpaceTimeDraw.GLOW));
            for (Projectile p : mc.level.getEntitiesOfClass(Projectile.class, mc.player.getBoundingBox().inflate(AIM_RANGE), p -> p.getOwner() != mc.player)) {
                line(mc, p, glow, m, cam, partial);
            }
            for (LivingEntity e : near(mc, AIM_RANGE)) { // and of the ones still drawing their bow
                if (e.isUsingItem() && e.getUseItem().getItem() instanceof net.minecraft.world.item.ProjectileWeaponItem) {
                    Vec3 from = e.getEyePosition(partial);
                    SpaceTimeDraw.ribbon(glow, m, from, from.add(e.getViewVector(partial).scale(Math.min(24, e.distanceTo(mc.player)))), cam, 0.03f, RED, 0.5f);
                }
            }
            buffers.endBatch(RenderType.eyes(SpaceTimeDraw.GLOW));
        }
    }

    private static void shade(Minecraft mc, int id, Vec3 at, float yaw, Vec3 cam, PoseStack pose, MultiBufferSource.BufferSource buffers, float partial, float alpha) {
        if (alpha > 0.03f && mc.level.getEntity(id) instanceof LivingEntity e) {
            SpaceTimeDraw.silhouette(e, at, cam, pose, buffers, partial, RED, alpha, true);
        }
    }

    /** The way a shot will take, until it meets something. */
    private static void line(Minecraft mc, Projectile p, VertexConsumer glow, Matrix4f m, Vec3 cam, float partial) {
        Vec3 at = p.getPosition(partial), speed = p.getDeltaMovement();
        if (speed.lengthSqr() < 0.02) {
            return;
        }
        double drop = p.isNoGravity() ? 0 : p instanceof AbstractArrow ? 0.05 : 0.03;
        for (int i = 0; i < 40; i++) {
            Vec3 next = at.add(speed);
            HitResult hit = mc.level.clip(new ClipContext(at, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            boolean end = hit.getType() != HitResult.Type.MISS;
            next = end ? hit.getLocation() : next;
            boolean near = mc.player.getBoundingBox().inflate(0.4).clip(at, next).isPresent();
            SpaceTimeDraw.ribbon(glow, m, at, next, cam, near ? 0.09f : 0.045f, near ? 0xFF6040 : RED, 0.75f * (1 - i / 44f));
            if (end || near) {
                SpaceTimeDraw.billboard(glow, m, near ? mc.player.getEyePosition(partial).add(0, -0.5, 0) : next, cam,
                        new org.joml.Vector3f(1, 0, 0), new org.joml.Vector3f(0, 0, 1), near ? 0.9f : 0.5f, RED, 0.7f, 0, 1);
                return;
            }
            at = next;
            speed = speed.scale(0.99).add(0, -drop, 0);
        }
    }

    static void overlay(ForgeGui gui, GuiGraphics g, float partial, int width, int height) {
        float cx = width / 2f, cy = height / 2f, far = Mth.sqrt(cx * cx + cy * cy);
        if (flash > 0) {
            float f = (flash - partial) / 12f;
            g.fill(0, 0, width, height, (int) (150 * Mth.clamp(f, 0, 1)) << 24 | 0xF8E0DC);
            IrisArt.sharingan(g, cx, cy, far * (0.25f + 1.1f * (1 - f)), 3, (1 - f) * 5, Mth.clamp(f * 1.4f, 0, 1));
        }
        if (seeing <= 0) {
            return;
        }
        float left = (seeing - partial) / Math.max(1, seeingMax), pulse = 0.5f + 0.5f * Mth.sin((seeing - partial) * 0.5f);
        g.fill(0, 0, width, height, 0x22400818);
        IrisArt.halo(g, cx, cy, far * (0.45f + 0.35f * left), far * 1.05f, 0x00180008, 0xD8180008, 1f);
        IrisArt.halo(g, cx, cy, far * 0.86f, far * 0.87f, 0x60E02020, 0x20E02020, 0.6f + 0.4f * pulse);
        IrisArt.wedge(g, cx, 26, 9, 12, -Mth.HALF_PI, -Mth.HALF_PI + Mth.TWO_PI * Mth.clamp(left, 0, 1), 0xFFFF5040, 0xFFFFB090, 1f);
        Component text = Component.translatable("hud.noirm.glimpse");
        var font = Minecraft.getInstance().font;
        g.drawString(font, text, Math.round(cx - font.width(text) / 2f), 43, 0xE0FFD0C8, true);
    }

    @SubscribeEvent
    public static void loggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        seeing = 0;
        replay = -1;
        VISION.clear();
        TRACKS.clear();
        SHADES.clear();
        BEFORE.clear();
    }
}
