package com.noirm.wear;

/** A crest of the wearer's own: 16 × 16 pixels in 15 colours, two pixels to a byte (0: nothing there). Good for a team or a crew. */
public final class OwnCrest {
    public static final int SIZE = 16, BYTES = SIZE * SIZE / 2;
    /** Its colours; the first stands for "nothing". */
    public static final int[] COLOURS = {0, 0xF4EFE4, 0x17181E, 0xB8232C, 0xE07A2A, 0xE9C84A, 0x4F8A45, 0x2C8F8A, 0x2F5FA8, 0x33306E, 0x6B3F8C, 0xD87AA0, 0x7A4A2C, 0x8D95A1, 0x4A4F5C, 0xC9A03A};

    private OwnCrest() {}

    public static int get(byte[] crest, int x, int y) {
        int i = y * SIZE + x;
        return crest.length != BYTES ? 0 : crest[i / 2] >> (i % 2 * 4) & 15;
    }

    public static void set(byte[] crest, int x, int y, int colour) {
        int i = y * SIZE + x;
        int shift = i % 2 * 4;
        crest[i / 2] = (byte) (crest[i / 2] & ~(15 << shift) | (colour & 15) << shift);
    }

    public static boolean isEmpty(byte[] crest) {
        for (byte b : crest) {
            if (b != 0) {
                return false;
            }
        }
        return true;
    }
}
