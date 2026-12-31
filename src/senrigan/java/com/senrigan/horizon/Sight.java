package com.senrigan.horizon;

import net.minecraft.network.FriendlyByteBuf;

/**
 * Something that can be seen from kilometres away. The server says where and what; every client draws it on its horizon.
 *
 * @param id     the same number again replaces it (a war that goes on), 0 ticks ends it
 * @param colour of the chakra, the fire or the smoke
 * @param power  0 to 1 and more for the greatest
 */
public record Sight(Kind kind, int id, double x, double y, double z, int colour, float power, int ticks) {
    public enum Kind {
        /** Two sides fight: flashes, smoke, thunder that arrives late. */
        WAR,
        /** A great technique: a pillar of chakra into the sky. */
        PILLAR,
        /** A signal fire with coloured smoke. */
        FIRE,
        /** What is left of a battle: thin smoke. */
        ASHES
    }

    public void write(FriendlyByteBuf b) {
        b.writeEnum(kind).writeVarInt(id);
        b.writeDouble(x).writeDouble(y).writeDouble(z);
        b.writeInt(colour).writeFloat(power);
        b.writeVarInt(ticks);
    }

    public static Sight read(FriendlyByteBuf b) {
        return new Sight(b.readEnum(Kind.class), b.readVarInt(), b.readDouble(), b.readDouble(), b.readDouble(), b.readInt(), b.readFloat(), b.readVarInt());
    }
}
