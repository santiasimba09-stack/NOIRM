package com.noirm.client.rinnegan;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.noirm.Noirm;
import com.noirm.rinnegan.DoorSight;
import com.noirm.rinnegan.RinneDoor;
import com.noirm.rinnegan.RinnePackets;
import com.noirm.sound.NoirmSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Draws doors in the air ({@link RinneDoor}). The land behind one ({@link DoorScene}) is drawn into a picture of its own, from
 * exactly where the camera would be over there; then the disc is drawn in this world and shows that picture where it stands
 * (shader {@code rinne_door}), with ripples, black water at its edge and the rings round it. So it is a window: walk round it and
 * the land behind it moves as a land does.
 */
public class DoorRenderer extends EntityRenderer<RinneDoor> {
    private static final Map<Integer, DoorScene> SCENES = new HashMap<>();
    private static final Map<Integer, Hum> HUMS = new HashMap<>();
    /** The disc is drawn this much wider than the water: room for the rings. */
    private static final float ROOM = 1.5f;
    private static ShaderInstance shader;
    private static TextureTarget picture;

    public DoorRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0f;
    }

    @Override
    public ResourceLocation getTextureLocation(RinneDoor door) {
        return TextureAtlas.LOCATION_BLOCKS;
    }

    @Override
    public boolean shouldRender(RinneDoor door, Frustum frustum, double x, double y, double z) {
        return false; // drawn below, once everything solid stands
    }

    public static void view(RinnePackets.DoorView view) {
        DoorScene old = SCENES.put(view.entity(), new DoorScene(view));
        if (old != null && !old.held) {
            old.close();
        }
    }

    /** The land behind {@code door}, or null while nothing is known of it. */
    static DoorScene scene(RinneDoor door) {
        return SCENES.get(door.getId());
    }

    static List<RinneDoor> doors(Minecraft mc) {
        List<RinneDoor> all = new ArrayList<>();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof RinneDoor door) {
                all.add(door);
            }
        }
        return all;
    }

    // ---------------------------------------------------------------- every tick

    private static void doorTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) {
            return;
        }
        if (mc.level == null) {
            SCENES.values().forEach(DoorScene::close);
            SCENES.clear();
            HUMS.clear();
            return;
        }
        SCENES.entrySet().removeIf(one -> {
            boolean gone = !one.getValue().held && !(mc.level.getEntity(one.getKey()) instanceof RinneDoor) && one.getValue().age++ > 40;
            if (gone) {
                one.getValue().close();
            }
            return gone;
        });
        HUMS.values().removeIf(Hum::isStopped);
        RandomSource random = mc.level.random;
        for (RinneDoor door : doors(mc)) {
            if (!HUMS.containsKey(door.getId())) {
                Hum hum = new Hum(door, NoirmSounds.RINNE_DOOR_LOOP.get(), 0.55f);
                HUMS.put(door.getId(), hum);
                mc.getSoundManager().play(hum);
            }
            DoorScene scene = SCENES.get(door.getId());
            if (scene == null || !scene.ready() || door.clearness(0f) < 0.6f || door.left() < RinneDoor.SHUTS) {
                continue;
            }
            if (!scene.heard) { // what that place sounds like, quietly
                scene.heard = true;
                scene.biome.getAmbientLoop().ifPresent(loop -> mc.getSoundManager().play(new Hum(door, loop.value(), 0.5f)));
            }
            if (random.nextInt(3) == 0) { // and something of its air
                ParticleOptions what = scene.biome.getAmbientParticle().map(p -> p.getOptions()).orElse(scene.nether ? ParticleTypes.ASH : scene.end ? ParticleTypes.REVERSE_PORTAL : null);
                if (what != null) {
                    float a = random.nextFloat() * Mth.TWO_PI, r = Mth.sqrt(random.nextFloat());
                    Vec3 n = Vec3.directionFromRotation(0, door.facing()), side = new Vec3(-n.z, 0, n.x);
                    double way = random.nextBoolean() ? 1 : -1;
                    Vec3 at = door.middle().add(side.scale(Mth.cos(a) * r * RinneDoor.WIDE)).add(0, Mth.sin(a) * r * RinneDoor.TALL, 0).add(n.scale(way * 0.1));
                    mc.level.addParticle(what, at.x, at.y, at.z, n.x * way * 0.09, 0.02, n.z * way * 0.09);
                }
            }
        }
    }

    /** A sound that stays with a door and goes with it. */
    private static final class Hum extends AbstractTickableSoundInstance {
        private final RinneDoor door;
        private final float loud;

        Hum(RinneDoor door, SoundEvent sound, float loud) {
            super(sound, SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            this.door = door;
            this.loud = loud;
            looping = true;
            delay = 0;
            volume = 0.01f;
            Vec3 at = door.middle();
            x = at.x;
            y = at.y;
            z = at.z;
        }

        @Override
        public void tick() {
            if (door.isRemoved() || Minecraft.getInstance().level != door.level()) {
                stop();
                return;
            }
            volume = Math.max(0.01f, loud * door.openness(0f));
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }
    }

    // ---------------------------------------------------------------- drawn

    private static void drawDoors(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        DoorCrossing.draw(event);
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || shader == null || DoorCrossing.covers()) {
            return;
        }
        Vec3 eye = event.getCamera().getPosition();
        float partial = event.getPartialTick();
        List<RinneDoor> all = doors(mc);
        if (all.isEmpty()) {
            return;
        }
        all.sort((a, b) -> Double.compare(b.distanceToSqr(eye), a.distanceToSqr(eye)));
        mc.renderBuffers().bufferSource().endBatch();
        float[] fog = RenderSystem.getShaderFogColor().clone();
        float start = RenderSystem.getShaderFogStart(), stop = RenderSystem.getShaderFogEnd();
        for (RinneDoor door : all) {
            float open = door.openness(partial);
            if (open <= 0.001f || !event.getFrustum().isVisible(door.getBoundingBox().inflate(1.5)) || between(mc, door, eye, partial)) {
                continue;
            }
            Vec3 n = Vec3.directionFromRotation(0, door.facing()), way = eye.subtract(door.middle());
            boolean front = way.dot(n) >= 0;
            DoorScene scene = SCENES.get(door.getId());
            boolean there = scene != null && scene.half(front) != null;
            Matrix4f turn = event.getPoseStack().last().pose();
            if (there) {
                RenderTarget main = mc.getMainRenderTarget();
                if (picture == null || picture.width != main.width || picture.height != main.height) {
                    if (picture != null) {
                        picture.destroyBuffers();
                    }
                    picture = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
                    picture.setFilterMode(org.lwjgl.opengl.GL11.GL_LINEAR);
                }
                picture.bindWrite(true);
                land(mc, scene, front, !front, door.position().subtract(eye), true, turn, event.getProjectionMatrix());
            }
            RenderSystem.setShaderFogColor(fog[0], fog[1], fog[2], fog[3]);
            RenderSystem.setShaderFogStart(start);
            RenderSystem.setShaderFogEnd(stop);
            mc.getMainRenderTarget().bindWrite(true);
            disc(mc, door, scene, there, n, eye, turn, event.getProjectionMatrix(), open, partial);
        }
        RenderSystem.setShaderFogColor(fog[0], fog[1], fog[2], fog[3]);
        RenderSystem.setShaderFogStart(start);
        RenderSystem.setShaderFogEnd(stop);
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
    }

    /** Seen from behind one's own back: a door between the camera and the player would hide them who have just come out of it. */
    private static boolean between(Minecraft mc, RinneDoor door, Vec3 eye, float partial) {
        if (mc.options.getCameraType().isFirstPerson() || mc.player == null) {
            return false;
        }
        Vec3 n = Vec3.directionFromRotation(0, door.facing()), me = mc.player.getEyePosition(partial);
        double a = eye.subtract(door.position()).dot(n), b = me.subtract(door.position()).dot(n);
        if (a > 0 == b > 0 || Math.abs(b) > 5) {
            return false;
        }
        Vec3 d = eye.lerp(me, a / (a - b)).subtract(door.middle());
        double x = Math.sqrt(d.x * d.x + d.z * d.z) / RinneDoor.WIDE, y = d.y / RinneDoor.TALL;
        return x * x + y * y < 1.4;
    }

    /**
     * The land behind a door is all there is ({@link DoorCrossing}). {@code off}: the door's foot from the eye, on this side of it
     * ({@code here}) or on that one. {@code gone}: how far the real land has come through already, from the middle outwards.
     */
    static void whole(Minecraft mc, DoorScene scene, Vec3 off, boolean here, RenderLevelStageEvent event, float gone) {
        if (!scene.ready()) {
            return;
        }
        float[] fog = RenderSystem.getShaderFogColor().clone();
        float start = RenderSystem.getShaderFogStart(), stop = RenderSystem.getShaderFogEnd();
        RenderTarget main = mc.getMainRenderTarget();
        if (gone > 0f) {
            if (picture == null || picture.width != main.width || picture.height != main.height) {
                return;
            }
            picture.bindWrite(true);
        } else {
            mc.renderBuffers().bufferSource().endBatch();
            main.bindWrite(true);
        }
        land(mc, scene, true, true, off, here, event.getPoseStack().last().pose(), event.getProjectionMatrix());
        if (gone > 0f) {
            main.bindWrite(true);
            TradeView.through(picture, gone);
        }
        RenderSystem.setShaderFogColor(fog[0], fog[1], fog[2], fog[3]);
        RenderSystem.setShaderFogStart(start);
        RenderSystem.setShaderFogEnd(stop);
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
    }

    /** The land on the other side, into whatever is being drawn to, as it would be seen from there. */
    private static void land(Minecraft mc, DoorScene scene, boolean front, boolean back, Vec3 off, boolean here, Matrix4f turn, Matrix4f proj) {
        RenderSystem.depthMask(true);
        RenderSystem.clearColor(scene.fog[0], scene.fog[1], scene.fog[2], 1f);
        RenderSystem.clear(org.lwjgl.opengl.GL11.GL_COLOR_BUFFER_BIT | org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        // over there everything is turned: what lies before the other door lies behind this one
        float by = here ? (float) Math.toRadians(-(scene.view.here() - scene.view.there() - 180f)) : 0f;
        air(scene, new Matrix4f(turn).rotateY(by), proj);
        Matrix4f place = new Matrix4f(turn).translate((float) off.x, (float) off.y, (float) off.z).rotateY(by);
        float far = front && back ? 0f : (float) off.length();
        RenderSystem.setShaderFogColor(scene.fog[0], scene.fog[1], scene.fog[2], 1f);
        RenderSystem.setShaderFogStart(far + DoorSight.FAR * (scene.nether ? 0.30f : 0.45f));
        RenderSystem.setShaderFogEnd(far + DoorSight.FAR * 0.94f);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_BLOCKS);
        mc.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).setFilter(false, true);
        mc.gameRenderer.lightTexture().turnOnLightLayer();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(515);
        RenderSystem.enableCull();
        for (int i = 0; i < 2; i++) { // all that is solid, then what one sees through
            RenderSystem.depthMask(i == 0);
            if (i == 0) {
                RenderSystem.disableBlend();
            } else {
                RenderSystem.enableBlend();
                RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);
            }
            for (int side = 0; side < 2; side++) {
                VertexBuffer mesh = (side == 0 ? front : back) ? scene.half(side == 0)[i] : null;
                if (mesh != null) {
                    mesh.bind();
                    mesh.drawWithShader(place, proj, i == 0 ? GameRenderer.getRendertypeCutoutMippedShader() : GameRenderer.getRendertypeTranslucentShader());
                }
            }
        }
        VertexBuffer.unbind();
        RenderSystem.depthMask(true);
        mc.gameRenderer.lightTexture().turnOffLightLayer();
    }

    /** The sky there: the haze at the horizon, the colour overhead, stars where there are any. */
    private static void air(DoorScene scene, Matrix4f turn, Matrix4f proj) {
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.disableBlend();
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(proj, com.mojang.blaze3d.vertex.VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float[] ups = {-90, -4, 6, 18, 38, 90}, mix = {0, 0, 0.28f, 0.66f, 1f, 1f};
        for (int k = 0; k + 1 < ups.length; k++) {
            for (int i = 0; i < 24; i++) {
                corner(b, turn, i, ups[k], mix[k], scene);
                corner(b, turn, i + 1, ups[k], mix[k], scene);
                corner(b, turn, i + 1, ups[k + 1], mix[k + 1], scene);
                corner(b, turn, i, ups[k + 1], mix[k + 1], scene);
            }
        }
        if (scene.end) { // the End's sky is a weave of dim sparks
            RandomSource random = RandomSource.create(41);
            for (int i = 0; i < 420; i++) {
                float yaw = random.nextFloat() * Mth.TWO_PI, up = (random.nextFloat() * 1.7f - 0.5f), s = 0.10f + 0.16f * random.nextFloat();
                int c = 40 + random.nextInt(60), alpha = 255;
                float x = Mth.cos(yaw) * Mth.cos(up) * 40, y = Mth.sin(up) * 40, z = Mth.sin(yaw) * Mth.cos(up) * 40, rx = -Mth.sin(yaw) * s, rz = Mth.cos(yaw) * s;
                b.vertex(turn, x - rx, y - s, z - rz).color(c, (int) (c * 0.8f), (int) (c * 1.2f), alpha).endVertex();
                b.vertex(turn, x + rx, y - s, z + rz).color(c, (int) (c * 0.8f), (int) (c * 1.2f), alpha).endVertex();
                b.vertex(turn, x + rx, y + s, z + rz).color(c, (int) (c * 0.8f), (int) (c * 1.2f), alpha).endVertex();
                b.vertex(turn, x - rx, y + s, z - rz).color(c, (int) (c * 0.8f), (int) (c * 1.2f), alpha).endVertex();
            }
        }
        BufferUploader.drawWithShader(b.end());
        RenderSystem.restoreProjectionMatrix();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    private static void corner(BufferBuilder b, Matrix4f turn, int i, float up, float mix, DoorScene s) {
        float a = i * Mth.TWO_PI / 24, e = up * Mth.DEG_TO_RAD;
        b.vertex(turn, Mth.cos(a) * Mth.cos(e) * 60, Mth.sin(e) * 60, Mth.sin(a) * Mth.cos(e) * 60)
                .color(Mth.lerp(mix, s.fog[0], s.sky[0]), Mth.lerp(mix, s.fog[1], s.sky[1]), Mth.lerp(mix, s.fog[2], s.sky[2]), 1f).endVertex();
    }

    private static void disc(Minecraft mc, RinneDoor door, DoorScene scene, boolean there, Vec3 n, Vec3 eye, Matrix4f turn, Matrix4f proj, float open, float partial) {
        Vec3 m = door.middle().subtract(eye), side = new Vec3(-n.z, 0, n.x);
        float time = door.tickCount + partial;
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(proj, com.mojang.blaze3d.vertex.VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(515);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        if (there && door.clearness(partial) > 0f) { // its light on the ground, on both sides
            RenderSystem.depthMask(false);
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            float strong = 0.30f * open * door.clearness(partial);
            Vec3 foot = door.position().subtract(eye).add(0, 0.03, 0);
            for (int i = 0; i < 40; i++) {
                float a0 = i * Mth.TWO_PI / 40, a1 = (i + 1) * Mth.TWO_PI / 40;
                for (int k = 0; k < 3; k++) {
                    float r0 = k / 3f, r1 = (k + 1) / 3f;
                    spill(b, turn, foot, n, side, a0, r0, scene.glow, strong);
                    spill(b, turn, foot, n, side, a1, r0, scene.glow, strong);
                    spill(b, turn, foot, n, side, a1, r1, scene.glow, strong);
                    spill(b, turn, foot, n, side, a0, r1, scene.glow, strong);
                }
            }
            BufferUploader.drawWithShader(b.end());
        }
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderTexture(0, there ? picture.getColorTextureId() : mc.getMainRenderTarget().getColorTextureId());
        shader.safeGetUniform("Time").set(time / 20f);
        shader.safeGetUniform("Open").set(open);
        shader.safeGetUniform("Clear").set(there ? door.clearness(partial) : 0f);
        shader.safeGetUniform("Near").set((float) Mth.clamp(1.6 / Math.max(0.4, m.length()), 0, 1));
        int glow = scene == null ? 0xCDBEFF : scene.glow;
        shader.safeGetUniform("Glow").set((glow >> 16 & 255) / 255f, (glow >> 8 & 255) / 255f, (glow & 255) / 255f);
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        float[][] corners = {{-ROOM, -ROOM}, {ROOM, -ROOM}, {ROOM, ROOM}, {-ROOM, ROOM}};
        for (float[] c : corners) {
            Vec3 p = m.add(side.scale(c[0] * RinneDoor.WIDE)).add(0, c[1] * RinneDoor.TALL, 0);
            b.vertex(turn, (float) p.x, (float) p.y, (float) p.z).uv(c[0], c[1]).endVertex();
        }
        BufferUploader.drawWithShader(b.end());
        RenderSystem.restoreProjectionMatrix();
    }

    private static void spill(BufferBuilder b, Matrix4f turn, Vec3 foot, Vec3 n, Vec3 side, float a, float r, int color, float strong) {
        Vec3 p = foot.add(side.scale(Mth.cos(a) * r * 2.4)).add(n.scale(Mth.sin(a) * r * 3.4));
        float alpha = strong * (1 - r) * (1 - r) * (0.35f + 0.65f * Math.abs(Mth.sin(a)));
        b.vertex(turn, (float) p.x, (float) p.y, (float) p.z).color((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, alpha).endVertex();
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
    public static final class DoorEvents {
        private DoorEvents() {}

        @SubscribeEvent
        public static void doorsTick(TickEvent.ClientTickEvent event) {
            doorTick(event);
        }

        @SubscribeEvent
        public static void doorsDrawn(RenderLevelStageEvent event) {
            drawDoors(event);
        }
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class DoorShaderRegistration {
        private DoorShaderRegistration() {}

        @SubscribeEvent
        public static void registerDoorShader(RegisterShadersEvent event) throws IOException {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), Noirm.id("rinne_door"), DefaultVertexFormat.POSITION_TEX), loaded -> shader = loaded);
        }
    }
}
