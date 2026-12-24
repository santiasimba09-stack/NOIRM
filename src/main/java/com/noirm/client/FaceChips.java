package com.noirm.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.noirm.Noirm;
import com.noirm.creator.FacePaint;
import com.noirm.creator.LookLayers;
import com.noirm.creator.PlayerLook;
import com.noirm.creator.Tones;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/** Small painted faces for the creator's buttons: your own face with one thing changed, each painted once and kept a while. */
final class FaceChips {
    private static final int MAX = 128;
    private static final Map<String, ResourceLocation> CHIPS = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, ResourceLocation> eldest) {
            if (size() > MAX) {
                Minecraft.getInstance().getTextureManager().release(eldest.getValue());
                return true;
            }
            return false;
        }
    };
    private static long window;
    private static int painted;
    private static int counter;

    private FaceChips() {}

    /** The front of the face (64 x 64) with these eyes, or null for a moment while others are painted. */
    static ResourceLocation eye(PlayerLook look, String shape, String pupil) {
        String key = String.format("%x_%x_%x_%x_%s_%s_%s_%s_%s_%s", look.color(PlayerLook.Tone.SKIN), look.color(PlayerLook.Tone.EYE), look.color(PlayerLook.Tone.EYE2),
                look.color(PlayerLook.Tone.HAIR), look.id(PlayerLook.Slot.ODD_EYE), look.id(PlayerLook.Slot.IRIS), look.id(PlayerLook.Slot.LASHES), look.id(PlayerLook.Slot.BROWS), shape, pupil);
        ResourceLocation id = CHIPS.get(key);
        if (id != null) {
            return id;
        }
        long now = Util.getMillis();
        if (now - window > 12) {
            window = now;
            painted = 0;
        }
        if (painted++ >= 3) {
            return null;
        }
        FacePaint.Face face = LookLayers.portrait(look).face;
        face.eyes = shape;
        face.pupil = pupil;
        face.detail = "none";
        face.noRight = false;
        int[] picture = new int[FacePaint.SIZE * FacePaint.SIZE];
        Arrays.fill(picture, 0xFF000000 | face.skin[Tones.BASE]);
        FacePaint.paint(picture, face, FacePaint.Mood.CALM);
        NativeImage image = new NativeImage(FacePaint.SIZE, FacePaint.SIZE, false);
        for (int i = 0; i < picture.length; i++) {
            int c = picture[i];
            image.setPixelRGBA(i % FacePaint.SIZE, i / FacePaint.SIZE, c & 0xFF00FF00 | (c & 0xFF) << 16 | c >> 16 & 0xFF);
        }
        id = Noirm.id("dynamic/face_chip_" + counter++);
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(image));
        CHIPS.put(key, id);
        return id;
    }
}
