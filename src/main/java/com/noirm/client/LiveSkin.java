package com.noirm.client;

import com.noirm.Noirm;
import com.noirm.creator.FacePaint;
import com.noirm.creator.FacePaint.Mood;
import com.noirm.creator.SkinPaint;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

/**
 * Somebody's skin on the graphics card, whose face can move: {@link #show} paints the front of the head again when the mood it is given
 * differs from the one it wears. Ninjas with the same look share one, so whoever stands nearest the camera leads its face.
 */
final class LiveSkin {
    /** How many faces may be painted again in about one frame. */
    private static final int PER_FRAME = 4;
    private static final int[] FACE = new int[SkinPaint.FACE * SkinPaint.FACE];
    private static long frame;
    private static int painted;

    final ResourceLocation texture;
    private final SkinPaint.Skin skin;
    private final SkinComposer.Painted image;
    private Mood mood = Mood.CALM;
    private float[] iris;
    private int leader = Integer.MIN_VALUE;
    private double nearest;
    private long led;

    /** Puts a painted skin on the card (render thread). */
    LiveSkin(ResourceLocation texture, SkinPaint.Skin skin) {
        this.texture = texture;
        this.skin = skin;
        image = new SkinComposer.Painted(skin.pixels);
        skin.pixels = null; // it lives on the card now
        Minecraft.getInstance().getTextureManager().register(texture, image);
    }

    FacePaint.Face face() {
        return skin.face;
    }

    Mood mood() {
        return mood;
    }

    /** Where an iris sits in the wide open, calm eye: {x from the middle, y, radius, visible top, visible bottom}, in the head's space. */
    float[] iris() {
        if (iris == null) {
            FacePaint.Opening eye = FacePaint.opening(skin.face, Mood.CALM, 1);
            iris = new float[] {eye.x() - 4f, eye.y() - 8f, eye.r(), eye.upper()[5] - 8f, eye.lower()[5] - 8f};
        }
        return iris;
    }

    /** One of their eyes as it is painted right now. side -1: their right one. Null if something covers it. */
    FacePaint.Opening eye(int side) {
        return (side < 0 ? skin.face.noRight : skin.face.noLeft) ? null : FacePaint.opening(skin.face, mood, side);
    }

    /** Whether this one leads the face they share: the nearest who has asked lately. */
    boolean leads(int entityId, double distance) {
        long now = Util.getMillis();
        if (entityId == leader || distance < nearest || now - led > 300) {
            leader = entityId;
            nearest = distance;
            led = now;
            return true;
        }
        return false;
    }

    /** Wears a mood; false if there was no time left this frame. */
    boolean show(Mood wanted) {
        if (wanted.equals(mood)) {
            return true;
        }
        long now = Util.getMillis();
        if (now - frame > 12) {
            frame = now;
            painted = 0;
        }
        if (painted >= PER_FRAME) {
            return false;
        }
        painted++;
        try {
            skin.face(wanted, FACE);
            image.face(FACE);
        } catch (RuntimeException e) {
            Noirm.LOGGER.warn("Could not paint the face of {}", texture, e);
        }
        mood = wanted;
        return true;
    }

    void release() {
        Minecraft.getInstance().getTextureManager().release(texture);
    }
}
