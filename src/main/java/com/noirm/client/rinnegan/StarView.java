package com.noirm.client.rinnegan;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.noirm.Noirm;
import com.noirm.client.ClientCombat;
import com.noirm.client.eyes.FallingStarRenderer;
import com.noirm.client.impact.ImpactFrame;
import com.noirm.impact.FeelSettings;
import com.noirm.rinnegan.RinnePackets;
import com.noirm.rinnegan.RinneStar;
import com.noirm.sound.NoirmSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * A star called down ({@link RinneStar}) as it is seen: a second sun first, whose light runs over the whole land and turns every
 * shadow; then the stone with the rings cut into its face; then white, a still picture, a cloud that climbs higher than the clouds,
 * and only after all that the sound.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class StarView {
    /** Nobody hears it sooner than this many ticks after it landed. */
    private static final int STILL = 16;
    private static final int LASTS = 260, TRAIL = 46;
    /** Where along its fall the air breaks round it. */
    private static final float[] BREAKS = {0.50f, 0.66f, 0.78f, 0.87f, 0.94f};

    /** How a star fell: enough to know where it was at any time. */
    private record Path(Vec3 from, Vec3 to, float radius, long lands) {
        Vec3 at(float now) {
            float t = Mth.clamp(1f - (lands - now) / RinneStar.FALLS, 0f, 1f);
            return from.lerp(to, 0.12f * t + 0.88f * t * t * t);
        }

        Vec3 heading() {
            return to.subtract(from).normalize();
        }
    }

    /** What is left of one: where, how big, since when. */
    private static final class Blast {
        final Vec3 at;
        final float radius;
        final boolean broken;
        final Path path;
        int age, sound = -1;

        Blast(Vec3 at, float radius, boolean broken, Path path) {
            this.at = at;
            this.radius = radius;
            this.broken = broken;
            this.path = path;
        }

        /** How wide the hole is. */
        float ground() {
            return radius / RinneStar.WIDE;
        }
    }

    private static final List<Blast> BLASTS = new ArrayList<>();
    private static final List<Path> PATHS = new ArrayList<>();
    /** Those that were called, near or far: a star beyond the land this client holds has no entity here. */
    private static final List<RinneStar> CALLED = new ArrayList<>();
    private static ShaderInstance stone, puff, light;
    private static TextureTarget depth;
    private static VertexBuffer ball;
    private static float white;

    private StarView() {}

    /** The server says one has been called. */
    public static void comes(RinnePackets.StarComes said) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            CALLED.add(RinneStar.afar(mc.level, said.from(), said.to(), said.radius(), said.lands(), said.born()));
        }
    }

    /** The server says one is down, or was broken up there. */
    public static void landed(RinnePackets.Star said) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        boolean moon = said.what() == RinnePackets.Star.MOON, broken = moon || said.what() == RinnePackets.Star.BREAKS;
        Path path = PATHS.stream().filter(p -> p.to().distanceToSqr(said.at()) < 1 || (moon ? p.from().distanceTo(said.at()) < 400 : broken && Math.abs(p.radius() - said.radius()) < 0.01f)).findFirst().orElse(null);
        Blast blast = new Blast(said.at(), said.radius(), broken, path);
        BLASTS.add(blast);
        CALLED.removeIf(s -> path != null && Math.abs(s.radius() - path.radius()) < 0.01f && s.to().distanceToSqr(path.to()) < 1);
        double far = mc.player.position().distanceTo(said.at());
        if (!broken || moon) {
            blast.sound = Math.max(STILL, Math.round((float) far / RinneStar.SOUND));
            white = FeelSettings.flashes() ? Mth.clamp(1.15f - (float) far / 420f, 0.2f, 1f) : 0f;
            ImpactFrame.trigger(said.at().add(0, moon ? 0 : 4, 0), moon ? 0xE8DCFF : 0xFFB45A);
            ClientRinne.still(Math.min(blast.sound, 40));
        }
    }

    /** How dark the dust of the last one still keeps the sky (0-1), and where it came down. */
    static float dusk() {
        float much = 0f;
        for (Blast b : BLASTS) {
            much = Math.max(much, b.broken ? 0f : 0.62f * Mth.clamp(1.25f - b.age / 200f, 0f, 1f));
        }
        return much;
    }

    static Vec3 heart() {
        return BLASTS.isEmpty() ? Vec3.ZERO : BLASTS.get(BLASTS.size() - 1).at.add(0, 40, 0);
    }

    // ---------------------------------------------------------------- time

    @SubscribeEvent
    public static void starTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) {
            return;
        }
        if (mc.level == null || mc.player == null) {
            BLASTS.clear();
            PATHS.clear();
            CALLED.clear();
            return;
        }
        white = white < 0.02f ? 0f : white * 0.80f;
        long now = mc.level.getGameTime();
        CALLED.removeIf(s -> s.level() != mc.level || s.left(0f) < -3f || s.left(0f) > 4000f);
        for (RinneStar star : stars(mc)) {
            Path path = path(star);
            if (path != null && !PATHS.contains(path)) {
                PATHS.add(path);
            }
        }
        PATHS.removeIf(p -> now > p.lands() + 40 || p.lands() - now > 4000);
        for (Blast b : BLASTS) {
            b.age++;
            if (b.age == b.sound) {
                double far = mc.player.position().distanceTo(b.at);
                float loud = Mth.clamp(1.25f - (float) far / RinneStar.HEARD, 0.15f, 1f);
                Vec3 to = b.at.subtract(mc.player.position()).normalize().scale(4).add(mc.player.getEyePosition());
                mc.level.playLocalSound(to.x, to.y, to.z, NoirmSounds.RINNE_STAR_BLAST.get(), SoundSource.PLAYERS, loud * 1.6f, 1.05f - 0.25f * Mth.clamp((float) far / 300f, 0f, 1f), false);
                ClientCombat.addShake(2.6f * loud);
            }
        }
        BLASTS.removeIf(b -> b.age > LASTS);
    }

    private static Path path(RinneStar star) {
        long now = star.level().getGameTime();
        long lands = now + Math.round(star.left(0f));
        Vec3 from = star.from();
        return from.distanceToSqr(star.to()) < 1 ? null : new Path(from, star.to(), star.radius(), lands);
    }

    // ---------------------------------------------------------------- the picture

    @SubscribeEvent
    public static void starsInWorld(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || stone == null || puff == null || light == null || BLASTS.isEmpty() && PATHS.isEmpty()) {
            return;
        }
        float partial = event.getPartialTick();
        Vec3 eye = event.getCamera().getPosition();
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            Matrix4f view = event.getPoseStack().last().pose(), proj = event.getProjectionMatrix();
            shine(mc, view, proj, eye, partial);
            stones(mc, view, proj, eye, partial);
            clouds(mc, view, proj, eye, partial);
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER) {
            WorldDraw.draw(event, (stack, buffers) -> fires(mc, stack, buffers.getBuffer(FallingStarRenderer.flameType(true)), event.getCamera().rotation(), eye, partial));
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL && white > 0.02f) {
            over(white);
        }
    }

    /** All that are to be seen now, each once. */
    static List<RinneStar> stars(Minecraft mc) {
        List<RinneStar> out = new ArrayList<>();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof RinneStar star && star.radius() > 0f && star.shows(0f) > 0f && star.left(0f) > -3f && !star.isRemoved()) {
                out.add(star);
            }
        }
        int near = out.size();
        for (RinneStar star : CALLED) {
            boolean here = false;
            for (int i = 0; i < near && !here; i++) {
                here = out.get(i).from().distanceToSqr(star.from()) < 1;
            }
            if (!here && star.shows(0f) > 0f && star.left(0f) > -3f) {
                out.add(star);
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- its light on everything

    private static void shine(Minecraft mc, Matrix4f view, Matrix4f proj, Vec3 eye, float partial) {
        Vec3 from = null;
        float much = 0f, size = 1f, warm = 0f;
        for (RinneStar star : stars(mc)) {
            float t = star.fallen(partial), s = star.shows(partial) * (0.30f + 0.70f * t * t) * Mth.clamp(1.6f - (float) eye.distanceTo(star.to()) / 260f, 0f, 1f);
            if (s > much) {
                much = s;
                from = star.middle(partial);
                size = star.radius();
                warm = t;
            }
        }
        for (Blast b : BLASTS) {
            float t = (b.age + partial) / 46f, s = t >= 1 ? 0 : (1 - t) * (1 - t) * 1.25f * Mth.clamp(1.6f - (float) eye.distanceTo(b.at) / 260f, 0f, 1f);
            if (s > much) {
                much = s;
                from = b.at.add(0, b.broken ? 0 : b.radius * (0.7f + 1.4f * t), 0);
                size = b.radius * 0.6f;
                warm = 1f;
            }
        }
        if (from == null || much < 0.01f) {
            return;
        }
        RenderTarget main = mc.getMainRenderTarget();
        if (depth == null || depth.width != main.width || depth.height != main.height || depth.isStencilEnabled() != main.isStencilEnabled()) {
            if (depth != null) {
                depth.destroyBuffers();
            }
            depth = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
            if (main.isStencilEnabled()) {
                depth.enableStencil();
            }
        }
        depth.copyDepthFrom(main);
        main.bindWrite(false);
        Vector3f at = view.transformPosition(from.subtract(eye).toVector3f());
        ShaderInstance s = light;
        s.setSampler("DepthSampler", depth.getDepthTextureId());
        s.safeGetUniform("DepthK").set(proj.m22(), proj.m32());
        s.safeGetUniform("Focal").set(proj.m00(), proj.m11());
        s.safeGetUniform("Pixel").set(1f / main.width, 1f / main.height);
        s.safeGetUniform("Star").set(at.x, at.y, at.z, size);
        s.safeGetUniform("Shine").set(1f, Mth.lerp(warm, 0.93f, 0.72f), Mth.lerp(warm, 0.86f, 0.42f), 2.1f * much);
        s.safeGetUniform("Dims").set(0.52f * Math.min(1f, much * 1.2f));
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.DST_COLOR, GlStateManager.DestFactor.SRC_ALPHA, GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
        RenderSystem.setShader(() -> light);
        sheet(DefaultVertexFormat.POSITION, 0);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        com.noirm.client.FreshScreen.settle();
        RenderSystem.disableBlend();
    }

    private static void sheet(VertexFormat format, float alpha) {
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, format);
        for (float[] p : new float[][] {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}}) {
            b.vertex(p[0], p[1], 0);
            if (format == DefaultVertexFormat.POSITION_COLOR) {
                b.color(1f, 0.985f, 0.95f, alpha);
            }
            b.endVertex();
        }
        BufferUploader.drawWithShader(b.end());
    }

    /** White over everything, for the blink it lands in. */
    private static void over(float much) {
        PoseStack model = RenderSystem.getModelViewStack();
        model.pushPose();
        model.setIdentity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f(), com.mojang.blaze3d.vertex.VertexSorting.ORTHOGRAPHIC_Z);
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionColorShader);
        sheet(DefaultVertexFormat.POSITION_COLOR, Math.min(1f, much));
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.restoreProjectionMatrix();
        model.popPose();
        RenderSystem.applyModelViewMatrix();
    }

    // ---------------------------------------------------------------- the stone

    private static void stones(Minecraft mc, Matrix4f view, Matrix4f proj, Vec3 eye, float partial) {
        List<RinneStar> stars = stars(mc);
        if (stars.isEmpty()) {
            return;
        }
        solid();
        ShaderInstance s = stone;
        s.PROJECTION_MATRIX.set(proj);
        float[] fog = RenderSystem.getShaderFogColor();
        s.safeGetUniform("Time").set((mc.level.getGameTime() % 24000 + partial) / 20f);
        s.safeGetUniform("Sky").set(fog[0], fog[1], fog[2]);
        Vector3f sun = sun(mc, view, partial);
        s.safeGetUniform("Sun").set(sun.x, sun.y, sun.z);
        VertexBuffer mesh = StarMesh.get();
        for (RinneStar star : stars) {
            Vec3 at = star.middle(partial).subtract(eye);
            Vector3f way = star.heading().toVector3f();
            float t = star.fallen(partial), turn = star.age(partial) * 0.006f;
            Matrix4f m = new Matrix4f(view).translate(at.toVector3f())
                    .rotate(new Quaternionf().rotationTo(new Vector3f(0, -1, 0), way)).rotateY(turn).scale(star.radius() * 0.94f);
            s.MODEL_VIEW_MATRIX.set(m);
            s.safeGetUniform("Heat").set(Mth.clamp(t * 1.5f - 0.1f, 0f, 1f));
            s.safeGetUniform("Far").set(Mth.clamp(1f - star.shows(partial) * (0.45f + 0.75f * t), 0f, 1f) * 0.9f);
            s.apply();
            mesh.bind();
            mesh.draw();
            s.clear();
        }
        VertexBuffer.unbind();
        RenderSystem.disableBlend();
    }

    private static void solid() {
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(515);
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.disableCull();
    }

    private static Vector3f sun(Minecraft mc, Matrix4f view, float partial) {
        float a = mc.level.getSunAngle(partial);
        Vector3f sun = new Vector3f(-Mth.sin(a), Math.abs(Mth.cos(a)) + 0.35f, 0.35f).normalize();
        return view.transformDirection(sun);
    }

    // ---------------------------------------------------------------- dust and smoke

    /** Sets the billow shader up, then draws them one after the other. */
    private static final class Billows {
        final ShaderInstance s = puff;
        final Matrix4f view;
        final Vec3 eye;
        final Vector3f fire = new Vector3f();
        final float fogEnd = Math.max(60f, RenderSystem.getShaderFogEnd());
        final float[] fog = RenderSystem.getShaderFogColor();

        Billows(Minecraft mc, Matrix4f view, Matrix4f proj, Vec3 eye, float partial) {
            this.view = view;
            this.eye = eye;
            s.PROJECTION_MATRIX.set(proj);
            s.safeGetUniform("Time").set((mc.level.getGameTime() % 24000 + partial) / 20f);
            Vector3f sun = sun(mc, view, partial);
            s.safeGetUniform("Sun").set(sun.x, sun.y, sun.z);
        }

        void colours(int dark, int pale) {
            s.safeGetUniform("Dark").set((dark >> 16 & 255) / 255f, (dark >> 8 & 255) / 255f, (dark & 255) / 255f);
            s.safeGetUniform("Pale").set((pale >> 16 & 255) / 255f, (pale >> 8 & 255) / 255f, (pale & 255) / 255f);
        }

        void one(Vec3 at, float size, float tall, float seed, float heat, float gone, Vec3 fireAt) {
            if (gone >= 0.86f || size < 0.05f) {
                return;
            }
            Vector3f rel = at.subtract(eye).toVector3f();
            if (rel.length() < size * 0.8f && gone < 0.3f) {
                gone = 0.42f; // whoever stands in it still sees a little
            }
            view.transformDirection(fireAt.subtract(at).normalize().toVector3f(), fire);
            s.MODEL_VIEW_MATRIX.set(new Matrix4f(view).translate(rel).rotateY(seed * 5.1f).scale(size, size * tall, size));
            s.safeGetUniform("Look").set(seed, heat, gone, 0.62f);
            s.safeGetUniform("Fire").set(fire.x, fire.y, fire.z);
            s.safeGetUniform("Sky").set(fog[0], fog[1], fog[2], Mth.clamp((rel.length() - fogEnd * 0.55f) / (fogEnd * 0.75f), 0f, 0.8f));
            s.apply();
            ball.draw();
            s.clear();
        }
    }

    private static float hash(int i, int k) {
        return Mth.frac(Mth.sin(i * 12.9898f + k * 78.233f) * 43758.547f);
    }

    private static void clouds(Minecraft mc, Matrix4f view, Matrix4f proj, Vec3 eye, float partial) {
        float now = mc.level.getGameTime() + partial;
        solid();
        ball().bind();
        Billows out = new Billows(mc, view, proj, eye, partial);
        List<Path> left = new ArrayList<>(PATHS);
        for (Blast b : BLASTS) {
            if (b.path != null && !left.contains(b.path)) {
                left.add(b.path);
            }
        }
        out.colours(0x2A2230, 0x7C7078);
        for (Path p : left) {
            trail(out, p, now);
        }
        for (Blast b : BLASTS) {
            if (b.broken) {
                burst(out, b, b.age + partial);
            } else {
                cloud(out, b, b.age + partial);
            }
        }
        VertexBuffer.unbind();
        RenderSystem.enableCull();
    }

    /** What it drags behind it: the sky keeps the line long after. */
    private static void trail(Billows out, Path p, float now) {
        for (int i = 0; i < TRAIL; i++) {
            float t = 0.34f + 0.64f * i / TRAIL, when = p.lands() - RinneStar.FALLS * (1 - t), age = now - when;
            if (age < 1.2f || age > 170) {
                continue;
            }
            Vec3 at = p.at(when).subtract(p.heading().scale(p.radius() * 0.5));
            float a = hash(i, 3) * Mth.TWO_PI, wide = p.radius() * (0.30f + 0.007f * age);
            at = at.add(Mth.cos(a) * wide, 0.02 * age, Mth.sin(a) * wide);
            float grow = Mth.sqrt(Math.min(1f, age / 34f)), size = p.radius() * (0.40f + 0.62f * grow) * (0.65f + 0.7f * hash(i, 1));
            out.one(at, size, 1f, i * 0.37f, Mth.clamp(1.1f - age / 26f, 0f, 1f), Mth.clamp((age - 50) / 130f + 0.12f * hash(i, 2), 0f, 1f), at.add(p.heading().scale(10)));
        }
    }

    /** A wall that runs out over the land, a stem, and a crown that rolls over itself; higher than the clouds. */
    private static void cloud(Billows out, Blast b, float age) {
        float g = b.ground(), size = g * 0.19f;
        Vec3 fire = b.at.add(0, g * 0.1, 0);
        out.colours(0x4A3E38, 0xC2AE98);
        int wall = 40;
        for (int i = 0; i < wall; i++) {
            float born = hash(i, 5) * 5, t = age - born;
            if (t <= 0) {
                continue;
            }
            float a = (i + 0.7f * hash(i, 1)) * Mth.TWO_PI / wall, run = 1 - (float) Math.exp(-t / 24f);
            float far = g * (0.35f + (1.55f + 0.35f * hash(i, 2)) * run), grow = 0.55f + 1.05f * run;
            Vec3 at = b.at.add(Mth.cos(a) * far, size * (0.10f + 0.35f * run * hash(i, 4)), Mth.sin(a) * far);
            out.one(at, size * grow * (0.75f + 0.5f * hash(i, 3)), 0.86f, i * 0.61f, Mth.clamp(1.2f - t / 13f, 0f, 1f), Mth.clamp((t - 46 - 30 * hash(i, 6)) / 90f, 0f, 1f), fire);
        }
        out.colours(0x3A3034, 0xA8988E);
        float high = g * 3.1f * (1 - (float) Math.exp(-age / 46f)), cool = Mth.clamp(1.15f - age / 74f, 0f, 1f);
        int stem = 24;
        for (int i = 0; i < stem; i++) {
            float k = (i + 0.5f) / stem, up = high * k, t = age - 3 - k * 10;
            if (t <= 0) {
                continue;
            }
            float a = i * 2.4f + age * 0.012f, in = g * (0.30f - 0.16f * Mth.sin(k * Mth.PI) + 0.10f * (1 - k) * Math.min(1f, t / 30f));
            Vec3 at = b.at.add(Mth.cos(a) * in * 0.7, up, Mth.sin(a) * in * 0.7);
            out.one(at, in * (0.95f + 0.35f * hash(i, 7)), 1.1f, 40 + i * 0.43f, cool * (1.1f - 0.7f * k), Mth.clamp((t - 96 - 40 * hash(i, 8)) / 110f, 0f, 1f), fire);
        }
        int crown = 34;
        float wide = g * (0.32f + 0.95f * (1 - (float) Math.exp(-Math.max(0, age - 8) / 52f)));
        for (int i = 0; i < crown; i++) {
            float t = age - 2;
            if (t <= 0) {
                continue;
            }
            float a = i * Mth.TWO_PI * 0.381966f, roll = i * 1.7f + age * 0.045f, thick = wide * 0.36f;
            float r = wide * 0.62f * Mth.sqrt((i + 0.5f) / crown) + thick * 0.45f * Mth.cos(roll), y = high + thick * (0.55f * Mth.sin(roll) + 0.55f * (1 - (i + 0.5f) / crown));
            Vec3 at = b.at.add(Mth.cos(a) * r, y, Mth.sin(a) * r);
            float heat = cool * Mth.clamp(1.05f - 0.8f * (float) (at.y - b.at.y - high) / thick, 0.15f, 1.1f);
            out.one(at, wide * (0.27f + 0.10f * hash(i, 9)), 0.92f, 80 + i * 0.29f, heat, Mth.clamp((t - 120 - 50 * hash(i, 10)) / 95f, 0f, 1f), b.at.add(0, high - thick, 0));
        }
    }

    /** Broken in the air: a flower of smoke with fire in it. */
    private static void burst(Billows out, Blast b, float age) {
        out.colours(0x2A2230, 0x8C7E84);
        int n = 34;
        for (int i = 0; i < n; i++) {
            float y = 1 - 2 * (i + 0.5f) / n, in = Mth.sqrt(1 - y * y), a = i * 2.39996f, run = 1 - (float) Math.exp(-age / 9f);
            float far = b.radius * (0.3f + 2.0f * run * (0.7f + 0.5f * hash(i, 1)));
            Vec3 at = b.at.add(Mth.cos(a) * in * far, y * far - 0.006 * age * age, Mth.sin(a) * in * far);
            out.one(at, b.radius * (0.34f + 0.34f * run) * (0.8f + 0.4f * hash(i, 2)), 1f, i * 0.53f, Mth.clamp(1.2f - age / 22f, 0f, 1f), Mth.clamp((age - 28 - 20 * hash(i, 3)) / 60f, 0f, 1f), b.at);
        }
    }

    private static VertexBuffer ball() {
        if (ball == null) {
            BufferBuilder b = new BufferBuilder(1 << 18);
            b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
            int fine = 20;
            for (int face = 0; face < 6; face++) {
                for (int i = 0; i < fine; i++) {
                    for (int k = 0; k < fine; k++) {
                        for (int[] p : new int[][] {{i, k}, {i + 1, k}, {i + 1, k + 1}, {i, k + 1}}) {
                            Vector3f d = StarMesh.dir(face, p[0] / (float) fine, p[1] / (float) fine);
                            b.vertex(d.x, d.y, d.z).endVertex();
                        }
                    }
                }
            }
            ball = new VertexBuffer(VertexBuffer.Usage.STATIC);
            ball.bind();
            ball.upload(b.end());
        }
        return ball;
    }

    // ---------------------------------------------------------------- fire and glare

    private static void fires(Minecraft mc, PoseStack stack, VertexConsumer out, Quaternionf camera, Vec3 eye, float partial) {
        float time = mc.level.getGameTime() % 24000 + partial;
        for (RinneStar star : stars(mc)) {
            Vec3 at = star.middle(partial), way = star.heading();
            float t = star.fallen(partial), r = star.radius(), shows = star.shows(partial);
            stack.pushPose();
            stack.translate(at.x, at.y, at.z);
            Matrix4f m = stack.last().pose();
            float burns = Mth.clamp(t * 1.8f - 0.35f, 0f, 1f);
            if (burns > 0.01f) {
                Vector3f dir = way.toVector3f();
                float size = r * 1.95f;
                FallingStarRenderer.coat(out, m, dir, size, time * 0.5f, 0.78f, 2.4f + 2.6f * t, 0x6A3CFF, 0.34f * burns, 1f);
                FallingStarRenderer.coat(out, m, dir, size, time * 0.6f, 0.66f, 1.9f + 2.0f * t, 0xFF5A14, 0.40f * burns, 0f);
                FallingStarRenderer.coat(out, m, dir, size, time * 0.8f, 0.58f, 1.3f + 1.2f * t, 0xFFB040, 0.30f * burns, 2f);
            }
            stack.mulPose(camera);
            m = stack.last().pose();
            float far = (float) eye.distanceTo(at), beat = 0.92f + 0.08f * Mth.sin(time * 0.31f);
            float glare = shows * beat * Mth.lerp(t, 1f, 0.55f), wide = Math.max(r * 2.2f, far * 0.11f) * (0.4f + 0.6f * shows);
            glow(out, m, wide, 0xFFE6B8, 0.85f * glare);
            glow(out, m, wide * 2.6f, 0xFF8A4A, 0.30f * glare);
            glow(out, m, wide * 4.6f, 0x7A5CFF, 0.16f * glare);
            for (int i = 0; i < 10; i++) { // rays, no two alike
                float a = i * Mth.TWO_PI / 10 + 0.05f * Mth.sin(time * 0.05f + i * 3) + 0.2f * hash(i, 1), len = wide * (2.4f + 3.6f * hash(i, 2)) * (0.85f + 0.15f * Mth.sin(time * 0.23f + i * 2.1f));
                ray(out, m, a, len, 0.035f + 0.03f * hash(i, 3), i % 3 == 0 ? 0xCDB8FF : 0xFFE2B0, 0.42f * glare);
            }
            stack.popPose();
        }
        for (Path p : PATHS) {
            rings(stack, out, p, mc.level.getGameTime() + partial);
        }
    }

    /** The air breaks round it: rings square to its way, and one great one where it comes through the clouds. */
    private static void rings(PoseStack stack, VertexConsumer out, Path p, float now) {
        for (int i = 0; i < BREAKS.length; i++) {
            float age = now - (p.lands() - RinneStar.FALLS * (1 - BREAKS[i]));
            ring(stack, out, p.at(now - age), p.heading().toVector3f(), age / 34f, p.radius() * 1.05f, p.radius() * (2.6f + 0.35f * i), i % 2 == 0 ? 0xFFE9D0 : 0xC9B4FF, 0.55f);
        }
        double clouds = 192.3;
        if (p.from().y > clouds && p.to().y < clouds - 20) {
            float s = (float) ((p.from().y - clouds) / (p.from().y - p.to().y)), t = s;
            for (int i = 0; i < 8; i++) { // (when was it at that height? The curve only grows, so a few steps find it)
                t = (float) Math.cbrt(Math.max(0, (s - 0.12f * t) / 0.88f));
            }
            float when = p.lands() - RinneStar.FALLS * (1 - t), age = now - when;
            Vec3 at = p.at(when);
            ring(stack, out, at, new Vector3f(0, -1, 0), age / 90f, p.radius(), p.radius() * 9f, 0xFFD9A8, 0.75f);
            ring(stack, out, at, new Vector3f(0, -1, 0), (age - 7) / 90f, p.radius(), p.radius() * 6f, 0xC9B4FF, 0.55f);
        }
    }

    private static void ring(PoseStack stack, VertexConsumer out, Vec3 at, Vector3f square, float t, float from, float to, int color, float strong) {
        if (t <= 0 || t >= 1) {
            return;
        }
        float r = Mth.lerp(1 - (1 - t) * (1 - t) * (1 - t), from, to), wide = (to - from) * 0.20f * (1 - 0.55f * t), a = strong * (1 - t) * (1 - t);
        stack.pushPose();
        stack.translate(at.x, at.y, at.z);
        stack.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), square));
        Matrix4f m = stack.last().pose();
        int n = 72, red = color >> 16 & 255, green = color >> 8 & 255, blue = color & 255;
        for (int i = 0; i < n; i++) {
            float p = i * Mth.TWO_PI / n, q = (i + 1) * Mth.TWO_PI / n;
            band(out, m, p, q, r - wide, r - wide * 0.12f, red, green, blue, 0f, a);
            band(out, m, p, q, r - wide * 0.12f, r, red, green, blue, a, 0f);
        }
        stack.popPose();
    }

    private static void band(VertexConsumer out, Matrix4f m, float p, float q, float in, float far, int r, int g, int b, float a0, float a1) {
        int i0 = (int) (255 * Mth.clamp(a0, 0f, 1f)), i1 = (int) (255 * Mth.clamp(a1, 0f, 1f));
        out.vertex(m, Mth.cos(p) * in, 0, Mth.sin(p) * in).color(r, g, b, i0).endVertex();
        out.vertex(m, Mth.cos(p) * far, 0, Mth.sin(p) * far).color(r, g, b, i1).endVertex();
        out.vertex(m, Mth.cos(q) * far, 0, Mth.sin(q) * far).color(r, g, b, i1).endVertex();
        out.vertex(m, Mth.cos(q) * in, 0, Mth.sin(q) * in).color(r, g, b, i0).endVertex();
    }

    /** A soft round light, facing whoever looks. */
    private static void glow(VertexConsumer out, Matrix4f m, float r, int color, float strong) {
        int n = 40, red = color >> 16 & 255, green = color >> 8 & 255, blue = color & 255;
        float[] at = {0f, 0.18f, 0.42f, 0.7f, 1f}, a = {1f, 0.62f, 0.24f, 0.07f, 0f};
        for (int k = 0; k < 4; k++) {
            for (int i = 0; i < n; i++) {
                float p = i * Mth.TWO_PI / n, q = (i + 1) * Mth.TWO_PI / n;
                int i0 = (int) (255 * Mth.clamp(a[k] * strong, 0f, 1f)), i1 = (int) (255 * Mth.clamp(a[k + 1] * strong, 0f, 1f));
                out.vertex(m, Mth.cos(p) * r * at[k], Mth.sin(p) * r * at[k], 0).color(red, green, blue, i0).endVertex();
                out.vertex(m, Mth.cos(p) * r * at[k + 1], Mth.sin(p) * r * at[k + 1], 0).color(red, green, blue, i1).endVertex();
                out.vertex(m, Mth.cos(q) * r * at[k + 1], Mth.sin(q) * r * at[k + 1], 0).color(red, green, blue, i1).endVertex();
                out.vertex(m, Mth.cos(q) * r * at[k], Mth.sin(q) * r * at[k], 0).color(red, green, blue, i0).endVertex();
            }
        }
    }

    private static void ray(VertexConsumer out, Matrix4f m, float a, float len, float wide, int color, float strong) {
        int red = color >> 16 & 255, green = color >> 8 & 255, blue = color & 255, i0 = (int) (255 * Mth.clamp(strong, 0f, 1f));
        float x = Mth.cos(a), y = Mth.sin(a), w = len * wide;
        for (int side = -1; side <= 1; side += 2) {
            out.vertex(m, 0, 0, 0).color(red, green, blue, i0).endVertex();
            out.vertex(m, x * len * 0.12f - y * w * side, y * len * 0.12f + x * w * side, 0).color(red, green, blue, 0).endVertex();
            out.vertex(m, x * len, y * len, 0).color(red, green, blue, 0).endVertex();
            out.vertex(m, x * len * 0.12f, y * len * 0.12f, 0).color(red, green, blue, (int) (i0 * 0.8f)).endVertex();
        }
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class StarShaderRegistration {
        private StarShaderRegistration() {}

        @SubscribeEvent
        public static void registerStarShaders(RegisterShadersEvent event) throws IOException {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), Noirm.id("noirm_star"), DefaultVertexFormat.POSITION_COLOR_NORMAL), loaded -> stone = loaded);
            event.registerShader(new ShaderInstance(event.getResourceProvider(), Noirm.id("noirm_puff"), DefaultVertexFormat.POSITION), loaded -> puff = loaded);
            event.registerShader(new ShaderInstance(event.getResourceProvider(), Noirm.id("noirm_starlight"), DefaultVertexFormat.POSITION), loaded -> light = loaded);
        }
    }
}
