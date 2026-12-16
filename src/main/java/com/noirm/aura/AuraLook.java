package com.noirm.aura;

import net.minecraft.network.FriendlyByteBuf;

/**
 * How one character's aura looks right now, as the server sends it (docs/WAVE_UNIQUE_RUNS.md wave 6).
 *
 * @param color     the chakra colour (0xRRGGBB, never 0: a pale blue when the blood has none)
 * @param particle  how the chakra texture shows (the texture file's {@code particle}: spark, frost, ember, dust, shard,
 *                  glow, ink, light, gold)
 * @param state     what it is doing
 * @param size      1 = a normal pool; 0.85 (small) to 2.2 (huge), from the chakra pool
 * @param shape     a shaped aura ({@code assets/noirm/vfx/aura_shapes/<shape>.json}), "" for none; only while charging,
 *                  angry or powered up
 * @param school    the Sage Mode school ({@code data/noirm/sage/schools/<school>.json}), "" out of Sage Mode
 * @param imperfect 0 (a perfect Sage Mode) to 3 (deep animal features, nearly stone)
 */
public record AuraLook(int color, String particle, AuraState state, float size, String shape, String school, int imperfect) {
    public static final AuraLook NONE = new AuraLook(0x9AD8FF, "glow", AuraState.HIDDEN, 1f, "", "", 0);

    public AuraLook {
        particle = particle == null ? "glow" : particle;
        shape = shape == null ? "" : shape;
        school = school == null ? "" : school;
        imperfect = Math.max(0, Math.min(3, imperfect));
        size = Math.round(size * 20f) / 20f; // steps of 0.05, so a pool growing by a point doesn't resend
    }

    public boolean visible() {
        return state.visible();
    }

    public AuraLook withState(AuraState value) {
        return new AuraLook(color, particle, value, size, shape, school, imperfect);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeInt(color);
        buf.writeUtf(particle, 32);
        buf.writeByte(state.ordinal());
        buf.writeFloat(size);
        buf.writeUtf(shape, 64);
        buf.writeUtf(school, 64);
        buf.writeByte(imperfect);
    }

    public static AuraLook decode(FriendlyByteBuf buf) {
        int color = buf.readInt();
        String particle = buf.readUtf(32);
        int state = buf.readByte();
        AuraState[] states = AuraState.values();
        return new AuraLook(color, particle, states[Math.max(0, Math.min(states.length - 1, state))], buf.readFloat(), buf.readUtf(64),
                buf.readUtf(64), buf.readByte());
    }
}
