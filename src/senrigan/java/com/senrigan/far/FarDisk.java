package com.senrigan.far;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.DataLayer;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntPredicate;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * Reads land the game has already made and put away on disk, without waking it up: only blocks, biomes and light are picked out of a chunk,
 * the rest is skipped. It never writes. One reader belongs to one thread.
 */
public final class FarDisk implements AutoCloseable {
    /** Chunks along one side of a file of the game. */
    public static final int EDGE = 32;
    private static final int SECTOR = 4096;
    private static final ConcurrentHashMap<String, BlockState> STATES = new ConcurrentHashMap<>();

    private final Inflater zlib = new Inflater();
    private byte[] packed = new byte[1 << 16], data = new byte[1 << 20];
    private int at, end;

    /** One height of 16 blocks as it lies in the file. */
    static final class Layer {
        BlockState[] blocks = {Blocks.AIR.defaultBlockState()};
        int[] biomes = {0};
        long[] which, whose;
        byte[] sky, lamps;

        BlockState at(int x, int y, int z) {
            return which == null ? blocks[0] : blocks[Math.min(blocks.length - 1, pick(which, Math.max(4, bits(blocks.length)), y << 8 | z << 4 | x))];
        }

        int biome(int x, int y, int z) {
            return whose == null ? biomes[0] : biomes[Math.min(biomes.length - 1, pick(whose, bits(biomes.length), y << 4 | z << 2 | x))];
        }

        boolean air() {
            return which == null && blocks[0].isAir();
        }

        private static int bits(int n) {
            return 32 - Integer.numberOfLeadingZeros(n - 1);
        }

        private static int pick(long[] from, int bits, int i) {
            int each = 64 / bits, w = i / each;
            return w < from.length ? (int) (from[w] >>> (i - w * each) * bits) & (1 << bits) - 1 : 0;
        }
    }

    /**
     * The chunks of one file that were written after a moment, as far land keeps them; null where there is nothing new or whole.
     *
     * @param after seconds since 1970, as the file counts them
     * @param want  asked with z * 32 + x for each chunk that could be read
     */
    public FarCell[] read(Path file, long after, IntPredicate want) throws IOException {
        FarCell[] cells = new FarCell[EDGE * EDGE];
        try (FileChannel in = FileChannel.open(file, StandardOpenOption.READ)) {
            long size = in.size();
            if (size < SECTOR * 2) {
                return cells;
            }
            ByteBuffer head = ByteBuffer.allocate(SECTOR * 2);
            fill(in, head, 0);
            for (int i = 0; i < cells.length; i++) {
                int place = head.getInt(i * 4), sectors = place & 255;
                long from = (long) (place >>> 8) * SECTOR, when = head.getInt(SECTOR + i * 4) & 0xFFFFFFFFL;
                if (place == 0 || when < after || from + 5 > size || !want.test(i)) {
                    continue;
                }
                int room = (int) Math.min((long) sectors * SECTOR, size - from);
                if (packed.length < room) {
                    packed = new byte[room * 2];
                }
                ByteBuffer b = ByteBuffer.wrap(packed, 0, room);
                fill(in, b, from);
                int length = b.getInt(0) - 1, kind = packed[4];
                if (kind != 2 || length <= 0 || length > room - 5) {
                    continue; // (a chunk too large for its file, or squeezed another way: it is remembered when somebody walks there)
                }
                try {
                    cells[i] = chunk(length);
                } catch (DataFormatException | RuntimeException e) {
                    cells[i] = null; // half written just now: the next look finds it whole
                }
            }
        }
        return cells;
    }

    private static void fill(FileChannel in, ByteBuffer b, long from) throws IOException {
        int start = b.position();
        while (b.hasRemaining()) {
            if (in.read(b, from + b.position() - start) < 0) {
                break;
            }
        }
        b.position(start);
    }

    private FarCell chunk(int length) throws DataFormatException {
        zlib.reset();
        zlib.setInput(packed, 5, length);
        int n = 0;
        while (!zlib.finished()) {
            int got = zlib.inflate(data, n, data.length - n);
            n += got;
            if (n == data.length) {
                data = Arrays.copyOf(data, n * 2);
            } else if (got == 0) {
                throw new DataFormatException("cut short");
            }
        }
        at = 0;
        end = n;
        if (data[at++] != 10) {
            return null;
        }
        at += 2 + u2(at);
        Layer[] layers = new Layer[64];
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        boolean full = false;
        for (int t; (t = data[at++]) != 0; ) {
            int name = at;
            at += 2 + u2(at);
            if (t == 8 && is(name, "Status")) {
                int s = at;
                at += 2 + u2(at);
                if (!is(s, "minecraft:full") && !is(s, "full")) {
                    return null;
                }
                full = true;
            } else if (t == 9 && is(name, "sections")) {
                int of = data[at], many = i4(at + 1);
                at += 5;
                if (of != 10 && many > 0) {
                    return null;
                }
                for (int i = 0; i < many; i++) {
                    Layer l = new Layer();
                    int y = section(l);
                    if (y >= FarTile.BOTTOM >> 4 && y < (FarTile.BOTTOM >> 4) + layers.length) {
                        layers[y - (FarTile.BOTTOM >> 4)] = l;
                        low = Math.min(low, y);
                        high = Math.max(high, y);
                    }
                }
            } else {
                skip(t);
            }
        }
        if (!full || low > high) {
            return null;
        }
        int first = low - (FarTile.BOTTOM >> 4);
        return new FarSeen(Arrays.copyOfRange(layers, first, high - (FarTile.BOTTOM >> 4) + 1), low * 16).cell();
    }

    /** Reads one height into a layer and returns which it is. */
    private int section(Layer l) {
        int y = Integer.MIN_VALUE;
        for (int t; (t = data[at++]) != 0; ) {
            int name = at;
            at += 2 + u2(at);
            if (t == 1 && is(name, "Y")) {
                y = data[at++];
            } else if (t == 10 && is(name, "block_states")) {
                blocks(l);
            } else if (t == 10 && is(name, "biomes")) {
                biomes(l);
            } else if (t == 7 && is(name, "SkyLight")) {
                l.sky = bytes();
            } else if (t == 7 && is(name, "BlockLight")) {
                l.lamps = bytes();
            } else {
                skip(t);
            }
        }
        return y;
    }

    private void blocks(Layer l) {
        for (int t; (t = data[at++]) != 0; ) {
            int name = at;
            at += 2 + u2(at);
            if (t == 9 && is(name, "palette")) {
                int n = i4(at + 1);
                at += 5;
                l.blocks = new BlockState[Math.max(1, n)];
                l.blocks[0] = Blocks.AIR.defaultBlockState();
                for (int i = 0; i < n; i++) {
                    int from = at;
                    while ((t = data[at++]) != 0) {
                        at += 2 + u2(at);
                        skip(t);
                    }
                    l.blocks[i] = STATES.computeIfAbsent(new String(data, from, at - from, StandardCharsets.ISO_8859_1), k -> state(from));
                }
            } else if (t == 12 && is(name, "data")) {
                l.which = longs();
            } else {
                skip(t);
            }
        }
    }

    private void biomes(Layer l) {
        for (int t; (t = data[at++]) != 0; ) {
            int name = at;
            at += 2 + u2(at);
            if (t == 9 && is(name, "palette")) {
                int n = i4(at + 1);
                at += 5;
                l.biomes = new int[Math.max(1, n)];
                for (int i = 0; i < n; i++) {
                    l.biomes[i] = Mats.biome(text());
                }
            } else if (t == 12 && is(name, "data")) {
                l.whose = longs();
            } else {
                skip(t);
            }
        }
    }

    /** A block as the game writes it down: its name and how it stands. What is no longer in the game is air, as the game itself has it. */
    private BlockState state(int from) {
        int back = at;
        at = from;
        BlockState s = Blocks.AIR.defaultBlockState();
        int properties = -1;
        for (int t; (t = data[at++]) != 0; ) {
            int name = at;
            at += 2 + u2(at);
            if (t == 8 && is(name, "Name")) {
                ResourceLocation id = ResourceLocation.tryParse(text());
                if (id != null && BuiltInRegistries.BLOCK.containsKey(id)) {
                    s = BuiltInRegistries.BLOCK.get(id).defaultBlockState();
                }
            } else {
                if (t == 10 && is(name, "Properties")) {
                    properties = at;
                }
                skip(t);
            }
        }
        if (properties >= 0) {
            at = properties;
            while (data[at++] == 8) {
                String key = text(), value = text();
                Property<?> p = s.getBlock().getStateDefinition().getProperty(key);
                if (p != null) {
                    s = with(s, p, value);
                }
            }
        }
        at = back;
        return s;
    }

    private static <T extends Comparable<T>> BlockState with(BlockState s, Property<T> p, String value) {
        return p.getValue(value).map(v -> s.setValue(p, v)).orElse(s);
    }

    // ================================================================ the game's own way of writing

    private int u2(int i) {
        return (data[i] & 255) << 8 | data[i + 1] & 255;
    }

    private int i4(int i) {
        return data[i] << 24 | (data[i + 1] & 255) << 16 | (data[i + 2] & 255) << 8 | data[i + 3] & 255;
    }

    private boolean is(int i, String s) {
        if (u2(i) != s.length()) {
            return false;
        }
        for (int k = 0; k < s.length(); k++) {
            if (data[i + 2 + k] != s.charAt(k)) {
                return false;
            }
        }
        return true;
    }

    private String text() {
        int n = u2(at);
        at += 2 + n;
        return new String(data, at - n, n, StandardCharsets.UTF_8);
    }

    private byte[] bytes() {
        int n = i4(at);
        at += 4 + n;
        return n == DataLayer.SIZE ? Arrays.copyOfRange(data, at - n, at) : null;
    }

    private long[] longs() {
        int n = i4(at);
        at += 4;
        if (n < 0 || n > 1 << 13 || at + n * 8 > end) {
            throw new IllegalStateException("Not a chunk");
        }
        long[] v = new long[n];
        ByteBuffer.wrap(data, at, n * 8).asLongBuffer().get(v);
        at += n * 8;
        return v;
    }

    private void skip(int type) {
        switch (type) {
            case 1 -> at++;
            case 2 -> at += 2;
            case 3, 5 -> at += 4;
            case 4, 6 -> at += 8;
            case 7 -> at += 4 + i4(at);
            case 8 -> at += 2 + u2(at);
            case 9 -> {
                int of = data[at], n = i4(at + 1);
                at += 5;
                for (int i = 0; i < n; i++) {
                    skip(of);
                }
            }
            case 10 -> {
                for (int t; (t = data[at++]) != 0; ) {
                    at += 2 + u2(at);
                    skip(t);
                }
            }
            case 11 -> at += 4 + i4(at) * 4;
            case 12 -> at += 4 + i4(at) * 8;
            default -> throw new IllegalStateException("Not a chunk");
        }
        if (at > end || at < 0) {
            throw new IllegalStateException("Not a chunk");
        }
    }

    @Override
    public void close() {
        zlib.end();
    }
}
