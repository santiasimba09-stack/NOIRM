package com.noirm.client.speed;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.ByteBuffer;

/**
 * Corners of a model, gathered here and handed to a buffer all at once. Minecraft's way writes each corner number by number, checking
 * every one against the end of the buffer, and that was a quarter of the time a fight took to draw. Sodium and its kin have a door for such
 * deliveries (and Oculus stands behind it, adding what a shader pack wants); without them Minecraft's own buffer takes them, and anybody
 * else's gets them one by one as before.
 *
 * <p>Render thread only. {@link #open}, {@link #put} as often as needed, {@link #close}; nobody may open a second time in between.
 */
public final class Corners {
    static final int SIZE = 36;
    private static final int MOST = 4096;
    private static final long AT = MemoryUtil.nmemAlloc((long) MOST * SIZE);
    private static final ByteBuffer ALL = MemoryUtil.memByteBuffer(AT, MOST * SIZE);

    /** The scratch paper the door asks for; asking LWJGL for the thread's own each time costs more than the delivery. */
    private static final MemoryStack STACK = MemoryStack.create(1 << 20);

    private static final int SLOW = 0, DOOR = 1, PLAIN = 2, KEPT = 3;

    private static final MethodHandle DOOR_OF, PUSH, FORMAT;

    static {
        MethodHandle of = null, push = null;
        for (String writer : new String[] {"net.caffeinemc.mods.sodium.api.vertex.buffer.VertexBufferWriter"}) {
            try {
                Class<?> c = Class.forName(writer), f = Class.forName("net.caffeinemc.mods.sodium.api.vertex.format.VertexFormatDescription");
                Object model = Class.forName("net.caffeinemc.mods.sodium.api.vertex.format.common.ModelVertex").getField("FORMAT").get(null);
                int size = Class.forName("net.caffeinemc.mods.sodium.api.vertex.format.common.ModelVertex").getField("STRIDE").getInt(null);
                if (size == SIZE) {
                    MethodHandles.Lookup look = MethodHandles.publicLookup();
                    of = look.findStatic(c, "tryOf", MethodType.methodType(c, VertexConsumer.class)).asType(MethodType.methodType(Object.class, VertexConsumer.class));
                    push = MethodHandles.insertArguments(look.findVirtual(c, "push", MethodType.methodType(void.class, MemoryStack.class, long.class, int.class, f)), 4, model)
                            .asType(MethodType.methodType(void.class, Object.class, MemoryStack.class, long.class, int.class));
                }
            } catch (ReflectiveOperationException | LinkageError e) {
                of = null; // no such mod, or another age of it
            }
        }
        DOOR_OF = push == null ? null : of;
        PUSH = push;
        MethodHandle format = null;
        try {
            format = MethodHandles.lookup().unreflectGetter(ObfuscationReflectionHelper.findField(BufferBuilder.class, "f_85658_")).asType(MethodType.methodType(Object.class, BufferBuilder.class));
        } catch (ReflectiveOperationException | RuntimeException e) {
            com.noirm.Noirm.LOGGER.warn("Drawing characters the slow way", e);
        }
        FORMAT = format;
    }

    /** Off = everything one by one, to compare. */
    private static boolean direct = true;
    private static VertexConsumer out;
    private static Object door;
    private static int how, n;
    private static long to;
    private static float red, green, blue, alpha;
    private static int colour, over, glow;
    private static long lit;
    private static float left, top, wide = 1f, high = 1f;

    /** Starts a delivery to {@code consumer}; everything in it has this colour, overlay and light. */
    public static void open(VertexConsumer consumer, float r, float g, float b, float a, int overlay, int light) {
        out = consumer;
        n = 0;
        to = AT;
        over = overlay;
        glow = light;
        lit = two(overlay, light);
        how = how(consumer);
        colour(r, g, b, a);
    }

    private static int how(VertexConsumer consumer) {
        if (!direct) {
            return SLOW;
        }
        if (consumer instanceof Mould.Take) {
            return KEPT;
        }
        try {
            if (DOOR_OF != null && (door = (Object) DOOR_OF.invokeExact(consumer)) != null) {
                return DOOR;
            }
            if (FORMAT != null && consumer instanceof BufferBuilder builder && (Object) FORMAT.invokeExact(builder) == DefaultVertexFormat.NEW_ENTITY) {
                return PLAIN;
            }
        } catch (Throwable t) {
            return SLOW;
        }
        return SLOW;
    }

    /** The picture is a part of a shared one ({@link Sheet}): u and v from here on are the small one's own, until {@link #close}. */
    public static void on(Sheet.Spot spot) {
        if (spot != null) {
            left = spot.u;
            top = spot.v;
            wide = spot.w;
            high = spot.h;
        }
    }

    /** Another colour from here on. */
    public static void colour(float r, float g, float b, float a) {
        red = r;
        green = g;
        blue = b;
        alpha = a;
        colour = (int) (a * 255f) << 24 | ((int) (b * 255f) & 255) << 16 | ((int) (g * 255f) & 255) << 8 | (int) (r * 255f) & 255;
    }

    /** A side's direction, for {@link #put}. */
    public static int way(float x, float y, float z) {
        return one(x) | one(y) << 8 | one(z) << 16;
    }

    private static int one(float v) {
        int i = (int) (v * 127f); // (the usual clamp of numbers costs more than all the rest here)
        return (i > 127 ? 127 : i < -127 ? -127 : i) & 255;
    }

    /** Two numbers as they lie in memory, one after the other (every machine the game runs on puts the low one first). */
    private static long two(int first, int second) {
        return first & 0xFFFFFFFFL | (long) second << 32;
    }

    public static void put(float x, float y, float z, float u, float v, int way) {
        u = left + u * wide;
        v = top + v * high;
        if (how == SLOW) {
            out.vertex(x, y, z, red, green, blue, alpha, u, v, over, glow, (byte) way / 127f, (byte) (way >> 8) / 127f, (byte) (way >> 16) / 127f);
            return;
        }
        if (n == MOST) {
            send();
        }
        long p = to;
        lay(p, x, y, z, colour, u, v, lit, way);
        to = p + SIZE;
        n++;
    }

    /** How far the picture may sway from the eye (walking bobs it), in blocks. */
    public static final float SWAY = 0.25f;

    /** Whether the face a b c d, counted from the eye, turns its back on it for sure. */
    public static boolean away(float[] m, int a, int b, int c, int d) {
        float x1 = m[c] - m[a], y1 = m[c + 1] - m[a + 1], z1 = m[c + 2] - m[a + 2]; // its two diagonals
        float x2 = m[d] - m[b], y2 = m[d + 1] - m[b + 1], z2 = m[d + 2] - m[b + 2];
        float x = y1 * z2 - z1 * y2, y = z1 * x2 - x1 * z2, z = x1 * y2 - y1 * x2;
        float to = x * m[a] + y * m[a + 1] + z * m[a + 2];
        return to > 0f && to * to > SWAY * SWAY * (x * x + y * y + z * z);
    }

    static void lay(long p, float x, float y, float z, int colour, float u, float v, int overlay, int light, int way) {
        lay(p, x, y, z, colour, u, v, two(overlay, light), way);
    }

    private static void lay(long p, float x, float y, float z, int colour, float u, float v, long lit, int way) {
        MemoryUtil.memPutLong(p, two(Float.floatToRawIntBits(x), Float.floatToRawIntBits(y)));
        MemoryUtil.memPutLong(p + 8, two(Float.floatToRawIntBits(z), colour));
        MemoryUtil.memPutLong(p + 16, two(Float.floatToRawIntBits(u), Float.floatToRawIntBits(v)));
        MemoryUtil.memPutLong(p + 24, lit);
        MemoryUtil.memPutInt(p + 32, way);
    }

    /**
     * Corners kept from before ({@link Mould}), moved by {@code m} as one piece.
     *
     * @param model whether the buffer takes a model's corners whole; if not it gets what it asks for, one by one
     */
    static void move(VertexConsumer consumer, long from, int count, org.joml.Matrix4f m, boolean model) {
        out = consumer;
        n = 0;
        to = AT;
        how = model ? how(consumer) : SLOW;
        float m00 = m.m00(), m01 = m.m01(), m02 = m.m02(), m10 = m.m10(), m11 = m.m11(), m12 = m.m12();
        float m20 = m.m20(), m21 = m.m21(), m22 = m.m22(), m30 = m.m30(), m31 = m.m31(), m32 = m.m32();
        int last = 0, turned = 0;
        for (int i = 0; i < count; i++, from += SIZE) {
            float x = MemoryUtil.memGetFloat(from), y = MemoryUtil.memGetFloat(from + 4), z = MemoryUtil.memGetFloat(from + 8);
            int way = MemoryUtil.memGetInt(from + 32);
            if (way != last) { // (the four corners of a side mostly look the same way)
                last = way;
                float nx = (byte) way / 127f, ny = (byte) (way >> 8) / 127f, nz = (byte) (way >> 16) / 127f;
                turned = way(m00 * nx + m10 * ny + m20 * nz, m01 * nx + m11 * ny + m21 * nz, m02 * nx + m12 * ny + m22 * nz);
            }
            float px = m00 * x + m10 * y + m20 * z + m30, py = m01 * x + m11 * y + m21 * z + m31, pz = m02 * x + m12 * y + m22 * z + m32;
            if (how == SLOW) {
                int c = MemoryUtil.memGetInt(from + 12);
                out.vertex(px, py, pz).color(c & 255, c >> 8 & 255, c >> 16 & 255, c >>> 24).uv(MemoryUtil.memGetFloat(from + 16), MemoryUtil.memGetFloat(from + 20))
                        .overlayCoords(MemoryUtil.memGetInt(from + 24)).uv2(MemoryUtil.memGetInt(from + 28))
                        .normal((byte) turned / 127f, (byte) (turned >> 8) / 127f, (byte) (turned >> 16) / 127f).endVertex();
                continue;
            }
            if (n == MOST) {
                send();
            }
            long p = to;
            MemoryUtil.memPutLong(p, two(Float.floatToRawIntBits(px), Float.floatToRawIntBits(py)));
            MemoryUtil.memPutLong(p + 8, two(Float.floatToRawIntBits(pz), MemoryUtil.memGetInt(from + 12)));
            MemoryUtil.memPutLong(p + 16, MemoryUtil.memGetLong(from + 16));
            MemoryUtil.memPutLong(p + 24, MemoryUtil.memGetLong(from + 24));
            MemoryUtil.memPutInt(p + 32, turned);
            to = p + SIZE;
            n++;
        }
        close();
    }

    private static void send() {
        if (n == 0) {
            return;
        }
        if (how == KEPT) {
            ((Mould.Take) out).add(AT, n);
        } else if (how == DOOR) {
            STACK.push();
            try {
                PUSH.invokeExact(door, STACK, AT, n);
            } catch (Throwable t) {
                throw new IllegalStateException("The speed mod refused a model", t);
            } finally {
                STACK.pop();
            }
        } else {
            ALL.clear().limit(n * SIZE);
            ((BufferBuilder) out).putBulkData(ALL);
        }
        n = 0;
        to = AT;
    }

    /** Hands over what was gathered; nothing happens if nothing is open. */
    public static void close() {
        if (out == null) {
            return;
        }
        send();
        out = null;
        door = null;
        left = top = 0f;
        wide = high = 1f;
    }

    private Corners() {}
}
