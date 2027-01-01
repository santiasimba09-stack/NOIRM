package com.senrigan.world;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.Arrays;

/**
 * The blocks one thread draws with, each under a small number. A chunk is drawn in those numbers: writing a number costs nothing, while
 * writing down a block itself makes the memory keeper note the place every single time.
 */
final class Ink {
    private static final ThreadLocal<Ink> EACH = ThreadLocal.withInitial(Ink::new);
    /** The numbers of the commonest blocks, the same in every ink. */
    static final char AIR = 0, STONE = 1, DEEP = 2;
    private static final int PLENTY = 60000;

    private BlockState[] states, keys;
    private char[] numbers;
    /** By number: what ores may do with it ({@link Veins#rock}). */
    private byte[] rock;
    private int many;
    private BlockState last;
    private char lastIs;
    private final ArrayDeque<char[]> sheets = new ArrayDeque<>();

    private Ink() {
        fresh();
    }

    /** This thread's ink, for a new drawing. */
    static Ink get() {
        Ink k = EACH.get();
        if (k.many > PLENTY) {
            k.fresh();
        }
        return k;
    }

    private void fresh() {
        states = new BlockState[256];
        rock = new byte[256];
        keys = new BlockState[1024];
        numbers = new char[1024];
        many = 0;
        last = null;
        of(Canvas.AIR);
        of(Blocks.STONE.defaultBlockState());
        of(Blocks.DEEPSLATE.defaultBlockState());
    }

    /** A block's number. */
    char of(BlockState s) {
        if (s == last) {
            return lastIs;
        }
        int mask = keys.length - 1, k = System.identityHashCode(s) & mask;
        for (BlockState at; (at = keys[k]) != s; k = k + 1 & mask) {
            if (at == null) {
                return add(s, k);
            }
        }
        last = s;
        return lastIs = numbers[k];
    }

    private char add(BlockState s, int k) {
        if (many == states.length) {
            states = Arrays.copyOf(states, many * 2);
            rock = Arrays.copyOf(rock, many * 2);
        }
        states[many] = s;
        rock[many] = (byte) Veins.rock(s);
        keys[k] = s;
        numbers[k] = (char) many;
        last = s;
        lastIs = (char) many++;
        if (many * 3 > keys.length) {
            keys = new BlockState[keys.length * 2];
            numbers = new char[keys.length];
            int mask = keys.length - 1;
            for (int i = 0; i < many; i++) {
                int at = System.identityHashCode(states[i]) & mask;
                while (keys[at] != null) {
                    at = at + 1 & mask;
                }
                keys[at] = states[i];
                numbers[at] = (char) i;
            }
        }
        return lastIs;
    }

    BlockState state(int number) {
        return states[number];
    }

    int rock(int number) {
        return rock[number];
    }

    /** How many different blocks there are so far. */
    int many() {
        return many;
    }

    /** A clean sheet of 16x16x16, all air. */
    char[] sheet() {
        char[] s = sheets.poll();
        if (s == null) {
            return new char[4096];
        }
        Arrays.fill(s, AIR);
        return s;
    }

    void done(char[] sheet) {
        sheets.push(sheet);
    }
}
