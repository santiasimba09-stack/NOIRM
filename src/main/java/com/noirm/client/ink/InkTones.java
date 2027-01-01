package com.noirm.client.ink;

import com.noirm.client.vfx.Chakra;
import net.minecraft.resources.ResourceLocation;

/** The five colours a drawn body is made of: hottest, light, middle, dark, and its ink line. */
public record InkTones(int core, int light, int mid, int dark, int ink) {
    static final ResourceLocation WHITE = new ResourceLocation("textures/misc/white.png");

    /** The caster's colour on the edges: {@code much} 0-1. */
    public InkTones edged(int colour, float much) {
        return colour == 0 || much <= 0 ? this : new InkTones(core, light, Chakra.lerp(mid, colour, much * 0.45f), Chakra.lerp(dark, colour, much), Chakra.lerp(ink, colour, much * 0.6f));
    }
}
