package com.noirm.client.ink;

import com.noirm.vfx.ink.InkLook;
import net.minecraft.world.phys.Vec3;

/**
 * Chakra you can see: flames that hug the body and tear upward, drawn on a sheet that stands behind it and turns to the eye, a few licks
 * before it. How much and how wild comes from the one it belongs to (docs/WAVE_CHAKRA_LOOKS.md, "Aura").
 */
public final class InkAura {
    private InkAura() {}

    /** {@code much} 0-1.6, {@code wild} 0-1.5. */
    public static void draw(InkTones t, Vec3 feet, float wide, float high, float much, float wild, float seed, int style) {
        if (much <= 0.02f) {
            return;
        }
        Vec3 way = InkPass.eye().subtract(feet.add(0, high * 0.5, 0));
        double flat = Math.sqrt(way.x * way.x + way.z * way.z);
        float yaw = (float) Math.atan2(way.x, way.z), pitch = (float) Math.max(-0.7, Math.min(0.7, -Math.atan2(way.y, flat) * 0.8));
        float w = wide * 0.5f + 0.02f;
        for (int layer = 0; layer < 2; layer++) {
            InkPass.Body b = InkPass.body(InkShapes.SHEET, InkPass.SHEET, InkPass.AURA, t).at(feet);
            b.place.rotateY(yaw).translate(0, high * 0.5f, 0).rotateX(pitch).translate(0, -high * 0.5f, layer == 0 ? -wide * 0.62f : wide * 0.75f);
            float reach = 1.3f + 2f * much;
            b.size(reach, high + 1.2f + 3.2f * much, 1).p(w, high, Math.min(1.6f, much), wild).q(layer, 0.5f, style, 0).seed(seed + layer * 11).bothSides();
        }
    }

    public static InkTones tones(int colour) {
        InkTones base = InkLooks.tones(InkLook.CHAKRA);
        return colour == 0 ? base : of(colour);
    }

    /** Five tones of one colour. */
    public static InkTones of(int c) {
        return new InkTones(0xFFFFFF, com.noirm.client.vfx.Chakra.lerp(c, 0xFFFFFF, 0.62f), com.noirm.client.vfx.Chakra.lerp(c, 0xFFFFFF, 0.08f), com.noirm.client.vfx.Chakra.lerp(c, 0x080418, 0.35f), com.noirm.client.vfx.Chakra.lerp(c, 0x000000, 0.75f));
    }
}
