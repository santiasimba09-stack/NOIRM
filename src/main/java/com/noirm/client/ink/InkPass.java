package com.noirm.client.ink;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.shaders.Uniform;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.noirm.Noirm;
import com.noirm.client.speed.Speed;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Draws jutsu as solid, drawn bodies (docs/WAVE_CHAKRA_LOOKS.md): flat bands of colour, an ink line, everything moving twelve times a
 * second on the game's pixel grid. Whoever wants something drawn this frame asks for a {@link Body} with {@link #body}, places it and
 * sets its numbers; all of them are drawn at once after the world's living things, far ones first. What the numbers mean stands
 * in {@code shaders/core/noirm_ink.vsh} (shapes) and {@code .fsh} (stuffs).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class InkPass {
    public static final int LUMP = 0, SPINE = 1, PIECES = 2, GROWN = 3, WAVE = 4, LINES = 5, FLAMES = 6, BOLT = 7, WHIRL = 8, SHEET = 9, CLOUD = 10;
    public static final int FIRE = 1, WATER = 2, LIGHTNING = 3, WIND = 4, STONE = 5, ICE = 6, SMOKE = 7, LAVA = 8, BLACK_FIRE = 9, CHAKRA = 10, SAND = 11,
            AURA = 12, WOOD = 13, SHADOW = 14, MUD = 15, METAL = 16, PLAIN = 17, SEAL = 18, STROKE = 19;
    /** How many bodies are drawn at most in one frame (the farthest fall away first). */
    private static final int MOST = 700;
    /** Drawings a second: what is drawn by hand moves on twos. */
    public static final float DRAWINGS = 12f;

    private static final List<Body> POOL = new ArrayList<>(), DRAWN = new ArrayList<>();
    private static ShaderInstance shader;
    /** How much light a stuff throws round it, and how hot the air over it gets (InkShine); by stuff. */
    private static final float[] SHINES = {0, 1, 0.1f, 1.25f, 0.08f, 0, 0.16f, 0.9f, 0.8f, 0.35f, 1, 0, 0.7f, 0, 0, 0, 0, 0.9f, 0.6f, 0.35f},
            HOT = {0, 1, 0, 0.25f, 0, 0, 0, 0.6f, 1, 0.8f, 0.2f, 0, 0, 0, 0, 0, 0, 0.3f, 0, 0};
    private static Uniform[] u;
    private static final String[] NAMES = {"ModelViewMat", "Shape", "Stuff", "Seed", "Grow", "Break", "Line", "Day", "Solid", "Size", "P", "Q", "Core", "Light", "Mid", "Dark", "InkColor", "SpineA", "SpineB", "SpineC", "Time"};
    private static final Body NOBODY = new Body();
    private static int used;
    /** What is drawn into, if not the game's own picture. */
    static com.mojang.blaze3d.pipeline.RenderTarget canvas;
    private static Vec3 eye = Vec3.ZERO;
    private static final Matrix4f LENS = new Matrix4f(), VIEW = new Matrix4f();

    private InkPass() {}

    /** One thing to draw this frame. */
    public static final class Body {
        InkMesh mesh;
        int shape, stuff;
        final Matrix4f place = new Matrix4f();
        final float[] spine = new float[48];
        boolean hasSpine;
        float grow, broken, line, day, solid, seed, far, clock;
        final float[] size = new float[3], p = new float[4], q = new float[4];
        InkTones tones;
        ResourceLocation picture;
        boolean twoSided, glow, behind;
        /** Over 0: not drawn itself, only the air bends where it is, this much. */
        float air;

        void reset(InkMesh mesh, int shape, int stuff, InkTones tones) {
            this.mesh = mesh;
            this.shape = shape;
            this.stuff = stuff;
            this.tones = tones;
            place.identity();
            hasSpine = false;
            grow = 1;
            broken = 0;
            line = 0;
            day = -1;
            solid = 1;
            seed = 0;
            far = 0;
            clock = -1;
            size(1, 1, 1);
            p(0, 0, 0, 0);
            q(0, 0, 0, 0);
            picture = null;
            twoSided = stuff == WIND || stuff == AURA || stuff == SEAL;
            glow = false;
            behind = false;
            air = 0;
        }

        Body air(float much) {
            this.air = much;
            return this;
        }

        /** Where it stands in the world. The turns after it are around that place. */
        public Body at(double x, double y, double z) {
            float dx = (float) (x - eye.x), dy = (float) (y - eye.y), dz = (float) (z - eye.z);
            place.translation(dx, dy, dz);
            far = dx * dx + dy * dy + dz * dz;
            return this;
        }

        public Body at(Vec3 v) {
            return at(v.x, v.y, v.z);
        }

        /** Turns its +z to {@code dir}. */
        public Body facing(Vec3 dir) {
            double flat = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
            place.rotateY((float) Math.atan2(dir.x, dir.z));
            place.rotateX((float) -Math.atan2(dir.y, flat));
            return this;
        }

        public Body turn(float x, float y, float z) {
            place.rotateY(y).rotateX(x).rotateZ(z);
            return this;
        }

        public Body size(float x, float y, float z) {
            size[0] = x;
            size[1] = y;
            size[2] = z;
            return this;
        }

        public Body size(float all) {
            return size(all, all, all);
        }

        public Body p(float a, float b, float c, float d) {
            p[0] = a;
            p[1] = b;
            p[2] = c;
            p[3] = d;
            return this;
        }

        public Body q(float a, float b, float c, float d) {
            q[0] = a;
            q[1] = b;
            q[2] = c;
            q[3] = d;
            return this;
        }

        /** How far it has grown (0-1) and how far it has come apart (0-1). */
        public Body life(float grow, float broken) {
            this.grow = Math.max(0, grow);
            this.broken = Mth.clamp(broken, 0, 1);
            return this;
        }

        /** An ink line this many blocks thick (it thins with the distance by itself). */
        public Body ink(float line) {
            this.line = line;
            return this;
        }

        public Body seed(float seed) {
            this.seed = seed % 97f;
            return this;
        }

        public Body solid(float solid) {
            this.solid = solid;
            return this;
        }

        /** How light the day is on it (0-1); not set: looked up where it stands. */
        public Body day(float day) {
            this.day = day;
            return this;
        }

        public Body picture(ResourceLocation picture) {
            this.picture = picture;
            return this;
        }

        /** Light only: added to what is behind it, hiding nothing. */
        public Body glow() {
            this.glow = true;
            return this;
        }

        public Body bothSides() {
            this.twoSided = true;
            return this;
        }

        /** Its own clock in seconds, instead of the world's (to hold it still or run it slower). */
        public Body clock(float seconds) {
            this.clock = seconds;
            return this;
        }

        /** One of the twelve points of its spine, in the world, and how thick it is there. Its place stays the camera. */
        public Body spine(int i, double x, double y, double z, float thick) {
            hasSpine = true;
            spine[i * 4] = (float) (x - eye.x);
            spine[i * 4 + 1] = (float) (y - eye.y);
            spine[i * 4 + 2] = (float) (z - eye.z);
            spine[i * 4 + 3] = thick;
            if (i == 5) {
                far = spine[20] * spine[20] + spine[21] * spine[21] + spine[22] * spine[22];
            }
            return this;
        }
    }

    /** A new body for this frame; also from inside entity renderers. */
    public static Body body(InkMesh mesh, int shape, int stuff, InkTones tones) {
        if (Speed.inShadowPass()) { // (a shader pack draws everybody once more from where the sun is)
            NOBODY.reset(mesh, shape, stuff, tones);
            return NOBODY;
        }
        if (used >= POOL.size()) {
            POOL.add(new Body());
        }
        Body b = POOL.get(used++);
        b.reset(mesh, shape, stuff, tones);
        return b;
    }

    public static Vec3 eye() {
        return eye;
    }

    /** The world's clock in seconds, going on by drawings (twelve a second). */
    public static float seconds(float partial) {
        Minecraft mc = Minecraft.getInstance();
        float t = (InkWorld.clock % 24000L + partial) / 20f;
        return (float) Math.floor(t * DRAWINGS) / DRAWINGS;
    }

    @SubscribeEvent
    public static void drawInk(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            eye = event.getCamera().getPosition();
            InkBlades.view(event.getPoseStack().last().pose());
            LENS.set(event.getProjectionMatrix()); // (by the end of the picture the matrices are no longer the camera's)
            VIEW.set(event.getPoseStack().last().pose());
            used = 0;
            return;
        }
        // before the water's surface, so that it covers what is under it; with a shader pack only after the pack is done with its picture
        RenderLevelStageEvent.Stage when = Speed.shaderPack() ? RenderLevelStageEvent.Stage.AFTER_LEVEL : RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES;
        if (event.getStage() != when) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || shader == null) {
            return;
        }
        InkWorld.gather(event.getPartialTick(), event.getCamera());
        if (used == 0) {
            return;
        }
        draw(mc, VIEW, LENS, event.getCamera(), event.getPartialTick());
        used = 0;
    }

    static com.mojang.blaze3d.pipeline.RenderTarget canvas(Minecraft mc) {
        return canvas == null ? mc.getMainRenderTarget() : canvas;
    }

    /** Draws a stage's bodies: {@code view} only turns, {@code from} is where it is looked at from. */
    static void stage(Minecraft mc, Matrix4f view, Matrix4f proj, Vec3 from, float partial, Runnable more) {
        Vec3 was = eye;
        eye = from;
        used = 0;
        InkWorld.gather(partial, null);
        more.run();
        if (used > 0 && shader != null) {
            draw(mc, view, proj, null, partial);
        }
        used = 0;
        eye = was;
    }

    private static boolean hands;

    /** What belongs to your own hands, over them. */
    static void hands(Minecraft mc, Matrix4f view, Matrix4f proj, Runnable more) {
        if (shader == null || mc.level == null) {
            return;
        }
        used = 0;
        more.run();
        hands = true;
        draw(mc, view, proj, null, mc.getFrameTime());
        hands = false;
        used = 0;
    }

    private static void draw(Minecraft mc, Matrix4f view, Matrix4f proj, Camera camera, float partial) {
        DRAWN.clear();
        for (int i = 0; i < used; i++) {
            DRAWN.add(POOL.get(i));
        }
        DRAWN.sort((a, b) -> a.glow != b.glow ? (a.glow ? 1 : -1) : Float.compare(b.far, a.far));
        int from = Math.max(0, DRAWN.size() - MOST);
        ShaderInstance s = shader;
        if (u == null) {
            u = new Uniform[NAMES.length];
            for (int i = 0; i < NAMES.length; i++) {
                u[i] = s.getUniform(NAMES[i]);
            }
        }
        float time = seconds(partial);
        s.PROJECTION_MATRIX.set(proj);
        Vector3f up = view.transformDirection(new Vector3f(0, 1, 0));
        s.safeGetUniform("Up").set(up.x, up.y, up.z);
        s.safeGetUniform("Hand").set(hands ? 1f : 0f);
        float reach = mc.gameRenderer.getRenderDistance();
        boolean pack = Speed.shaderPack(); // (a shader pack leaves the game's own fog at nothing)
        s.safeGetUniform("FogStart").set(hands ? 1e6f : pack ? reach * 0.8f : RenderSystem.getShaderFogStart());
        s.safeGetUniform("FogEnd").set(hands ? 2e6f : pack ? reach * 1.1f : RenderSystem.getShaderFogEnd());
        float[] fog = RenderSystem.getShaderFogColor();
        s.safeGetUniform("FogColor").set(fog[0], fog[1], fog[2], fog[3]);
        s.setSampler("Sampler0", mc.getTextureManager().getTexture(InkTones.WHITE).getId());
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(515);
        RenderSystem.depthMask(true);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.enableCull();
        s.apply();
        paint(mc, view, from, time, false);
        VertexBuffer.unbind();
        s.clear();
        boolean shines = false;
        for (int i = from; i < DRAWN.size() && !shines; i++) {
            shines = (SHINES[DRAWN.get(i).stuff] >= 0.3f || DRAWN.get(i).air > 0) && DRAWN.get(i).far < 9216;
        }
        float much = InkShine.shader == null ? 0 : com.noirm.vfx.VfxSettings.jutsuGlow();
        float grey = InkWorld.stage == null && !hands ? InkWorld.hush() : 0;
        if (shines && much > 0 || grey > 0 && InkShine.shader != null) {
            RenderSystem.disableBlend();
            InkShine.draw(mc, much, grey, time, depth -> {
                RenderSystem.disableBlend();
                RenderSystem.enableDepthTest();
                RenderSystem.depthFunc(515);
                RenderSystem.depthMask(true);
                s.setSampler("Sampler2", depth);
                s.safeGetUniform("Page").set((float) (canvas(mc).width / 3), (float) (canvas(mc).height / 3));
                s.apply();
                paint(mc, view, from, time, true);
                VertexBuffer.unbind();
                s.clear();
            });
        }
        s.safeGetUniform("Shine").set(-1f, 0f);
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    /** Draws all of them; {@code glowing}: only the light they throw, for {@link InkShine}. */
    private static void paint(Minecraft mc, Matrix4f view, int from, float time, boolean glowing) {
        Uniform shine = shader.getUniform("Shine");
        shine.set(-1f, 0f);
        shine.upload();
        Matrix4f model = new Matrix4f();
        boolean light = false;
        for (int i = from; i < DRAWN.size(); i++) {
            Body b = DRAWN.get(i);
            if (b.air > 0 && !glowing) {
                continue;
            }
            if (glowing) {
                shine.set(b.air > 0 ? 0 : SHINES[b.stuff], b.air > 0 ? b.air : HOT[b.stuff]);
                shine.upload();
            }
            if (b.glow && !light && !glowing) {
                light = true;
                RenderSystem.depthMask(false);
                RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            }
            if (b.hasSpine) {
                model.set(view);
            } else {
                model.set(view).mul(b.place);
            }
            up(0).set(model);
            up(1).set(b.shape);
            up(2).set(b.stuff);
            up(3).set(b.seed);
            up(4).set(b.grow);
            up(5).set(b.broken);
            up(7).set(b.day >= 0 ? b.day : day(mc, b));
            up(8).set(b.solid);
            up(9).set(b.size[0], b.size[1], b.size[2]);
            up(10).set(b.p[0], b.p[1], b.p[2], b.p[3]);
            up(11).set(b.q[0], b.q[1], b.q[2], b.q[3]);
            tone(12, b.tones.core());
            tone(13, b.tones.light());
            tone(14, b.tones.mid());
            tone(15, b.tones.dark());
            tone(16, b.tones.ink());
            if (b.hasSpine) {
                for (int m = 0; m < 3; m++) {
                    up(17 + m).set(new Matrix4f().set(b.spine, m * 16));
                }
            }
            up(20).set(b.clock >= 0 ? b.clock : time);
            for (int k = 1; k <= 20; k++) {
                if (k != 6 && (k < 17 || k == 20 || b.hasSpine)) {
                    u[k].upload();
                }
            }
            u[0].upload();
            if (b.picture != null) {
                RenderSystem.activeTexture(33984);
                RenderSystem.bindTexture(mc.getTextureManager().getTexture(b.picture).getId());
            }
            VertexBuffer mesh = b.mesh.buffer();
            mesh.bind();
            float dist = Mth.sqrt(b.far);
            if (b.line > 0 && dist < 90 && !glowing) {
                float line = Mth.clamp(dist * 0.0032f, 0.012f, Math.max(0.012f, b.line)); // never thicker than asked, never finer than a point
                up(6).set(b.shape == BOLT ? b.line : line);
                u[6].upload();
                if (b.shape == LINES || b.shape == BOLT) {
                    RenderSystem.disableCull();
                    mesh.draw();
                } else {
                    RenderSystem.enableCull();
                    org.lwjgl.opengl.GL11.glCullFace(1028);
                    mesh.draw();
                    org.lwjgl.opengl.GL11.glCullFace(1029);
                }
            }
            up(6).set(0f);
            u[6].upload();
            if (b.twoSided || b.shape == LINES || b.shape == BOLT) {
                RenderSystem.disableCull();
            } else {
                RenderSystem.enableCull();
            }
            mesh.draw();
        }
    }

    private static Uniform up(int i) {
        return u[i];
    }

    private static void tone(int i, int rgb) {
        u[i].set((rgb >> 16 & 0xFF) / 255f, (rgb >> 8 & 0xFF) / 255f, (rgb & 0xFF) / 255f);
    }

    private static final BlockPos.MutableBlockPos SPOT = new BlockPos.MutableBlockPos();

    /** How light it is where the body stands (0.18-1), from the block light and the sky. */
    private static float day(Minecraft mc, Body b) {
        float x, y, z;
        if (b.hasSpine) {
            x = b.spine[20];
            y = b.spine[21];
            z = b.spine[22];
        } else {
            x = b.place.m30();
            y = b.place.m31();
            z = b.place.m32();
        }
        SPOT.set(Mth.floor(eye.x + x), Mth.floor(eye.y + y + 0.5), Mth.floor(eye.z + z));
        float here = light(mc, SPOT);
        if (b.hasSpine && here < 0.5f) { // its middle may still be under the ground
            SPOT.set(Mth.floor(eye.x + b.spine[44]), Mth.floor(eye.y + b.spine[45] + 0.5), Mth.floor(eye.z + b.spine[46]));
            here = Math.max(here, light(mc, SPOT));
        }
        return here;
    }

    public static float light(Minecraft mc, BlockPos at) {
        if (InkWorld.stage != null) {
            return InkStage.DAY;
        }
        int packed = LevelRenderer.getLightColor(mc.level, at);
        float block = (packed >> 4 & 15) / 15f, sky = (packed >> 20 & 15) / 15f * (mc.level.getSkyDarken(1f));
        return Mth.clamp(0.2f + 0.85f * Math.max(block * 0.9f, sky), 0.2f, 1f);
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class InkShaderRegistration {
        private InkShaderRegistration() {}

        @SubscribeEvent
        public static void registerInkShader(RegisterShadersEvent event) throws IOException {
            com.noirm.client.speed.Early.HANDS.execute(InkShapes::ready); // or the first blow of a fight waits for all of them
            event.registerShader(new ShaderInstance(event.getResourceProvider(), Noirm.id("noirm_ink"), InkMesh.FORMAT), loaded -> {
                shader = loaded;
                u = null;
            });
            event.registerShader(new ShaderInstance(event.getResourceProvider(), Noirm.id("noirm_shine"), com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION), loaded -> InkShine.shader = loaded);
        }
    }
}
