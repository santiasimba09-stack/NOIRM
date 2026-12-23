package com.noirm.client.impact;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.client.SpaceTimeDraw;
import com.noirm.client.SpaceTimeFx;
import com.noirm.impact.FeelSettings;
import com.noirm.impact.FeelSettings.DirectorLevel;
import com.noirm.network.DuelPackets.Fx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import com.noirm.sound.NoirmSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * What the anime director draws (combat.Director): the glint before a big blow, afterimages, what a vanish leaves
 * behind, the clash's ring of light and the marks two sliding fighters scrape into the ground. All of it is client only
 * and follows {@code /noirm feel director}.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class DirectorFx {
    /** Slide marks last this long (K12: 5 seconds), and are drawn for this many ticks after the push. */
    public static final int MARK_LIFE = 100, SLIDE_TICKS = 9;
    private static final int MAX_MARKS = 160, MAX_PROPS = 24;
    private static final RenderType MARK = RenderType.entityTranslucent(SpaceTimeDraw.WHITE);
    private static final RenderType LIGHT = RenderType.eyes(SpaceTimeDraw.WHITE);

    /** A scrape on the ground: from, to, half its width across. */
    private record Mark(Vec3 from, Vec3 to, Vec3 across, long born) {}

    /** A sliding fighter: its feet leave marks while it moves. */
    private static final class Slider {
        final int entity;
        int left = SLIDE_TICKS;
        Vec3 last;

        Slider(int entity, Vec3 at) {
            this.entity = entity;
            this.last = at;
        }
    }

    /** A thing a vanish leaves: a falling log, or a figure (water, dust) in the fighter's shape. */
    private record Prop(String kind, int entity, Vec3 at, int colour, long born, int life, Vec3 drift) {
        Prop(String kind, int entity, Vec3 at, int colour, long born, int life) {
            this(kind, entity, at, colour, born, life, new Vec3(0, -0.03, 0));
        }
    }

    /** The clash's ring: opens across the line between the two. */
    private record Ring(Vec3 at, Vec3 u, Vec3 v, int colour, long born) {}

    private static final List<Mark> MARKS = new ArrayList<>();
    private static final List<Slider> SLIDERS = new ArrayList<>();
    private static final List<Prop> PROPS = new ArrayList<>();
    private static final List<Ring> RINGS = new ArrayList<>();
    private static final int RING_LIFE = 8;
    private static ClientLevel world;
    private static long clock;

    private DirectorFx() {}

    public static void play(Fx fx) {
        Minecraft mc = Minecraft.getInstance();
        DirectorLevel level = FeelSettings.director();
        if (mc.level == null || level == DirectorLevel.OFF || level == DirectorLevel.LIGHT) {
            return;
        }
        fresh(mc.level);
        boolean cinematic = level == DirectorLevel.CINEMATIC;
        Entity entity = mc.level.getEntity(fx.entity());
        Vec3 from = fx.from(), to = fx.to();
        switch (fx.kind()) {
            case GLINT -> {
                boolean finisher = "finisher".equals(fx.object());
                Vec3 right = new Vec3(mc.gameRenderer.getMainCamera().getLeftVector()).scale(finisher ? 0.95 : 0.6);
                int life = finisher ? 6 : 4;
                SpaceTimeFx.streak(from.subtract(right), from.add(right), life, 0xFFFFFF, 0.1f);
                SpaceTimeFx.streak(from.add(0, -right.length() * 0.6, 0), from.add(0, right.length() * 0.6, 0), life, 0xFFFFFF, 0.08f);
                SpaceTimeFx.flash(from, life, finisher ? 1.5f : 0.9f, fx.colour(), false, false);
            }
            case AFTERIMAGES -> {
                if (entity == null || entity == mc.player && mc.options.getCameraType().isFirstPerson() && mc.getCameraEntity() == mc.player) {
                    return; // not over your own eyes
                }
                int n = cinematic ? 5 : 3;
                Vec3 back = Vec3.directionFromRotation(0, entity.getYRot()).scale(-0.28);
                for (int i = 1; i <= n; i++) {
                    SpaceTimeFx.ghost(fx.entity(), from.add(back.scale(i)), 3 + i, fx.colour(), 0.5f - 0.08f * i);
                }
            }
            case SLIDE -> SLIDERS.add(new Slider(fx.entity(), from));
            case VANISH -> {
                switch (fx.object()) {
                    case "log" -> prop(new Prop("log", fx.entity(), from, 0, clock, 26));
                    case "clone" -> {
                        // the Water Clone backs away from them for a second, then falls apart
                        Vec3 away = from.subtract(to).multiply(1, 0, 1);
                        away = away.lengthSqr() < 1e-4 ? Vec3.ZERO : away.normalize().scale(0.07);
                        prop(new Prop("clone", fx.entity(), from, 0x8FA8D8, clock, 20, away));
                    }
                    case "water", "dust", "mist" -> prop(new Prop("figure", fx.entity(), from, fx.colour(), clock, 9));
                    default -> SpaceTimeFx.ghost(fx.entity(), from, 10, fx.colour(), 0.8f);
                }
                trail(fx, from, to, cinematic ? 5 : 3);
            }
            case CHASE -> trail(fx, from, to, cinematic ? 6 : 4);
            case EXTENSION -> SpaceTimeFx.flash(from.add(0, 0.9, 0), 5, 2.4f, fx.colour(), false, false);
            case CLASH -> {
                Vec3 line = to.subtract(from);
                line = line.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : line.normalize();
                Vec3 u = line.cross(new Vec3(0, 1, 0));
                u = u.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : u.normalize();
                RINGS.add(new Ring(from, u, u.cross(line).normalize(), 0xFFF4D8, clock));
                SpaceTimeFx.flash(from, 5, 2.6f, 0xFFF4D8, false, false);
            }
            case DECOY -> SpaceTimeFx.ghost(fx.entity(), from, 14, fx.colour(), 0.75f);
        }
    }

    private static void trail(Fx fx, Vec3 from, Vec3 to, int n) {
        for (int i = 1; i <= n; i++) {
            SpaceTimeFx.ghost(fx.entity(), from.lerp(to, i / (n + 1.0)), 3 + i, fx.colour(), 0.3f);
        }
    }

    private static void prop(Prop prop) {
        if (PROPS.size() < MAX_PROPS) {
            PROPS.add(prop);
        }
    }

    private static void fresh(ClientLevel level) {
        if (world != level) {
            world = level;
            MARKS.clear();
            SLIDERS.clear();
            PROPS.clear();
            RINGS.clear();
        }
    }

    @SubscribeEvent
    public static void directorTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.level == null || mc.isPaused()) {
            return;
        }
        fresh(mc.level);
        clock++;
        MARKS.removeIf(m -> clock - m.born > MARK_LIFE);
        PROPS.removeIf(p -> {
            boolean over = clock - p.born >= p.life;
            if (over && p.kind.equals("clone")) {
                Vec3 at = p.at.add(p.drift.scale(p.life));
                for (int i = 0; i < 40; i++) {
                    mc.level.addParticle(ParticleTypes.SPLASH, at.x + (mc.level.random.nextDouble() - 0.5) * 0.6, at.y + mc.level.random.nextDouble() * 1.7,
                            at.z + (mc.level.random.nextDouble() - 0.5) * 0.6, 0, 0.1, 0);
                }
                mc.level.playLocalSound(at.x, at.y, at.z, NoirmSounds.WATER_SPLASH.get(), SoundSource.PLAYERS, 0.6f, 1.3f, false);
            }
            return over;
        });
        RINGS.removeIf(r -> clock - r.born >= RING_LIFE);
        SLIDERS.removeIf(s -> {
            Entity e = mc.level.getEntity(s.entity);
            if (e == null || --s.left <= 0) {
                return true;
            }
            Vec3 at = e.position(), moved = at.subtract(s.last).multiply(1, 0, 1);
            if (moved.lengthSqr() > 0.0025 && e.onGround()) {
                Vec3 across = new Vec3(-moved.z, 0, moved.x).normalize();
                for (int foot = -1; foot <= 1; foot += 2) {
                    Vec3 off = across.scale(foot * 0.14).add(0, 0.013, 0);
                    if (MARKS.size() < MAX_MARKS) {
                        MARKS.add(new Mark(s.last.add(off), at.add(off), across.scale(0.055), clock));
                    }
                }
            }
            s.last = at;
            return false;
        });
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.level != world) {
            return;
        }
        boolean ground = event.getStage() == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS && !MARKS.isEmpty();
        boolean air = event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES && !(PROPS.isEmpty() && RINGS.isEmpty());
        if (!ground && !air) {
            return;
        }
        Vec3 cam = event.getCamera().getPosition();
        float partial = event.getPartialTick();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        if (ground) {
            VertexConsumer out = buffers.getBuffer(MARK);
            for (Mark mark : MARKS) {
                float left = 1f - (clock - mark.born + partial) / MARK_LIFE;
                float alpha = 0.55f * Mth.clamp(left * 2.5f, 0f, 1f);
                int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(mark.from.x, mark.from.y + 0.1, mark.from.z));
                Vec3 a = mark.from.subtract(cam), b = mark.to.subtract(cam);
                quad(out, m, n, a.subtract(mark.across), a.add(mark.across), b.add(mark.across), b.subtract(mark.across), 0x2A2018, alpha, light);
            }
            buffers.endBatch(MARK);
        }
        if (!air) {
            return;
        }
        for (Prop prop : PROPS) {
            float age = clock - prop.born + partial;
            if (prop.kind.equals("log")) {
                // the Substitution's log: it hangs where the body was, tips over and drops
                double y = Math.max(0, 0.7 - 0.012 * age * age);
                pose.pushPose();
                pose.translate(prop.at.x - cam.x, prop.at.y + y - cam.y, prop.at.z - cam.z);
                pose.mulPose(Axis.YP.rotationDegrees(prop.entity * 37 % 360));
                pose.mulPose(Axis.ZP.rotationDegrees(Math.min(90f, age * 9f)));
                float shrink = Mth.clamp((prop.life - age) / 5f, 0f, 1f);
                pose.scale(0.42f * shrink, 1.1f * shrink, 0.42f * shrink);
                pose.translate(-0.5, -0.2, -0.5);
                mc.getBlockRenderer().renderSingleBlock(Blocks.OAK_LOG.defaultBlockState(), pose, buffers,
                        LevelRenderer.getLightColor(mc.level, BlockPos.containing(prop.at.add(0, 0.5, 0))), OverlayTexture.NO_OVERLAY);
                pose.popPose();
            } else {
                float fade = Mth.clamp(1f - age / prop.life, 0f, 1f);
                SpaceTimeDraw.silhouette(mc.level.getEntity(prop.entity), prop.at.add(prop.drift.scale(age)), cam, pose, buffers, partial,
                        prop.colour, prop.kind.equals("clone") ? 0.85f : 0.75f * fade, false);
            }
        }
        buffers.endBatch();
        if (!RINGS.isEmpty()) {
            VertexConsumer out = buffers.getBuffer(LIGHT);
            for (Ring ring : RINGS) {
                float t = (clock - ring.born + partial) / RING_LIFE;
                if (t >= 1f) {
                    continue;
                }
                double r = 0.3 + 2.6 * (1 - (1 - t) * (1 - t)), w = 0.16 * (1 - t);
                Vec3 at = ring.at.subtract(cam);
                int steps = 36;
                for (int i = 0; i < steps; i++) {
                    double a = i * Math.PI * 2 / steps, b = (i + 1) * Math.PI * 2 / steps;
                    Vec3 da = ring.u.scale(Math.cos(a)).add(ring.v.scale(Math.sin(a)));
                    Vec3 db = ring.u.scale(Math.cos(b)).add(ring.v.scale(Math.sin(b)));
                    Vec3 p0 = at.add(da.scale(r)), p1 = at.add(da.scale(r + w)), p2 = at.add(db.scale(r + w)), p3 = at.add(db.scale(r));
                    int c = scaled(ring.colour, 1 - t);
                    quad(out, m, n, p0, p1, p2, p3, c, 1f, 0xF000F0);
                    quad(out, m, n, p3, p2, p1, p0, c, 1f, 0xF000F0);
                }
            }
            buffers.endBatch(LIGHT);
        }
    }

    private static int scaled(int rgb, float k) {
        return (int) ((rgb >> 16 & 0xFF) * k) << 16 | (int) ((rgb >> 8 & 0xFF) * k) << 8 | (int) ((rgb & 0xFF) * k);
    }

    private static void quad(VertexConsumer out, Matrix4f m, Matrix3f n, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int rgb, float alpha, int light) {
        for (Vec3 p : new Vec3[]{a, b, c, d}) {
            out.vertex(m, (float) p.x, (float) p.y, (float) p.z).color(rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF, (int) (alpha * 255))
                    .uv(0.5f, 0.5f).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, 0f, 1f, 0f).endVertex();
        }
    }
}
