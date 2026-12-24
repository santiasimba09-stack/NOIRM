package com.noirm.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.noirm.Noirm;
import com.noirm.creator.LookLayers;
import com.noirm.creator.PlayerLook;
import com.noirm.creator.SkinPaint;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Small pictures of a look, drawn live in the creator and on the ninja card: your own head (or all of you) with one thing changed, in 3D,
 * with the same painter and the same hair as in the game. The skins are painted beside the game's own work and kept for a while.
 */
public final class LookPictures {
    /**
     * Where the camera stands for a picture.
     *
     * @param x     the middle of the picture, in sixteenths of a block on the model: 0 is the middle of the body,
     * @param y     0 the neck, -8 the top of the head, 24 the soles
     * @param tall  how many sixteenths fit in its height
     * @param yaw   turned by this many degrees (positive shows their left side)
     * @param pitch looked at from above
     * @param head  with the head
     * @param body  with the body
     * @param hair  with hair
     */
    public record Shot(float x, float y, float tall, float yaw, float pitch, boolean head, boolean body, boolean hair) {}

    private static final int MAX = 96;

    private static final class Entry {
        CompletableFuture<SkinPaint.Skin> painting;
        SkinComposer.Painted image;
        ResourceLocation id;
        long ready;
    }

    private static final Map<String, Entry> KEPT = new LinkedHashMap<>(64, 0.75f, true);
    private static PlayerModel<AbstractClientPlayer> model;
    private static int counter;
    private static long window;
    private static int sent;

    private LookPictures() {}

    /** What a picture showed last: it stays until the newer skin is ready, so nothing blinks while a colour is dragged. */
    private static final Map<String, String> SHOWN = new HashMap<>();

    private static Entry skin(String place, PlayerLook look) {
        String key = look.key();
        Entry wanted = KEPT.get(key);
        String before = SHOWN.get(place);
        Entry old = before == null ? null : KEPT.get(before);
        if (wanted == null) {
            if (old != null && old.id == null && old.painting != null && !old.painting.isDone()) {
                return old; // still busy with the one before
            }
            wanted = new Entry();
            PlayerLook copy = look.copy();
            wanted.painting = CompletableFuture.supplyAsync(() -> SkinComposer.paint(LookLayers.portrait(copy)), Util.backgroundExecutor());
            KEPT.put(key, wanted);
            trim();
        }
        long now = Util.getMillis();
        if (wanted.id == null && wanted.painting != null && wanted.painting.isDone()) {
            if (now - window > 12) {
                window = now;
                sent = 0;
            }
            if (sent++ < 4) { // a megabyte each: a few a frame
                try {
                    SkinPaint.Skin painted = wanted.painting.join();
                    wanted.image = new SkinComposer.Painted(painted.pixels);
                    wanted.id = Noirm.id("dynamic/look_picture_" + counter++);
                    Minecraft.getInstance().getTextureManager().register(wanted.id, wanted.image);
                    wanted.ready = old != null && old.id != null ? 0 : now;
                } catch (RuntimeException e) {
                    Noirm.LOGGER.warn("Could not paint a picture of a look", e);
                }
                wanted.painting = null;
            }
        }
        if (wanted.id != null || old == null || old.id == null) {
            SHOWN.put(place, key);
            return wanted;
        }
        return old;
    }

    private static void trim() {
        Iterator<Entry> it = KEPT.values().iterator();
        while (KEPT.size() > MAX && it.hasNext()) {
            Entry old = it.next();
            it.remove();
            release(old);
        }
    }

    private static void release(Entry e) {
        if (e.painting != null) {
            e.painting.cancel(false);
        }
        if (e.id != null) {
            Minecraft.getInstance().getTextureManager().release(e.id);
        }
    }

    /** Gives every picture back (the creator closed). */
    public static void clear() {
        KEPT.values().forEach(LookPictures::release);
        KEPT.clear();
        SHOWN.clear();
    }

    /**
     * Draws a look into a rectangle of the screen. {@code turn} is added to the shot's yaw.
     *
     * @param place a name for this rectangle, the same every frame
     * @return false while it is still being painted (nothing drawn)
     */
    public static boolean draw(GuiGraphics g, String place, PlayerLook look, Shot shot, int x, int y, int w, int h, float turn) {
        Entry e = skin(place, look);
        if (e.id == null) {
            return false;
        }
        float k = h / shot.tall();
        g.flush();
        g.enableScissor(x, y, x + w, y + h);
        PoseStack pose = g.pose();
        pose.pushPose();
        float in = Mth.clamp((Util.getMillis() - e.ready) / 140f, 0f, 1f);
        pose.translate(x + w / 2f, y + h / 2f + (1f - in) * (1f - in) * 3f, 150);
        pose.mulPoseMatrix(new Matrix4f().scaling(k * 16f, k * 16f, -k * 16f));
        pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(180f)); // as the game turns a body it draws on a screen
        pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-shot.pitch()));
        pose.scale(-1f, -1f, 1f);
        pose.translate(0, -shot.y() / 16f, 0);
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(shot.yaw() + turn));
        pose.translate(-shot.x() / 16f, 0, 0);
        light();
        MultiBufferSource.BufferSource out = g.bufferSource();
        figure(pose, out, look, e.id, shot.head(), shot.body(), shot.hair());
        out.endBatch();
        Lighting.setupFor3DItems();
        pose.popPose();
        g.disableScissor();
        return true;
    }

    private static final Vector3f KEY = new Vector3f(-0.35f, -0.5f, -0.85f).normalize();
    private static final Vector3f FILL = new Vector3f(0.65f, -0.45f, -0.35f).normalize();

    /** A clear light from the front and a little from the side: the inventory's own leaves faces grey. */
    public static void light() {
        RenderSystem.setShaderLights(KEY, FILL);
    }

    /** The plain figure: Steve's boxes in this skin, and the hair. */
    private static void figure(PoseStack pose, MultiBufferSource out, PlayerLook look, ResourceLocation skin, boolean head, boolean body, boolean hair) {
        if (model == null) {
            model = new PlayerModel<>(LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE, false), 64, 64).bakeRoot(), false);
            model.young = false;
        }
        var consumer = out.getBuffer(RenderType.entityCutoutNoCull(skin));
        int light = LightTexture.FULL_BRIGHT;
        int none = OverlayTexture.NO_OVERLAY;
        if (head) {
            model.head.render(pose, consumer, light, none);
        }
        if (body) {
            model.rightArm.setPos(-5f, 2f, 0f);
            model.leftArm.setPos(5f, 2f, 0f);
            BodyShape.shape(model, look.dial(PlayerLook.Dial.WIDTH), look.dial(PlayerLook.Dial.MUSCLE));
            model.rightArm.zRot = 0.06f;
            model.leftArm.zRot = -0.06f;
            model.body.render(pose, consumer, light, none);
            model.rightArm.render(pose, consumer, light, none);
            model.leftArm.render(pose, consumer, light, none);
            model.rightLeg.render(pose, consumer, light, none);
            model.leftLeg.render(pose, consumer, light, none);
        }
        if (hair) {
            HairLayer.picture(pose, out, look, light);
        }
    }
}
