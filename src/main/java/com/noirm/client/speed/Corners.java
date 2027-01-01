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
    private static final int SIZE = 36, MOST = 4096;
    private static final long AT = MemoryUtil.nmemAlloc((long) MOST * SIZE);
    private static final ByteBuffer ALL = MemoryUtil.memByteBuffer(AT, MOST * SIZE);

    /** The scratch paper the door asks for; asking LWJGL for the thread's own each time costs more than the delivery. */
    private static final MemoryStack STACK = MemoryStack.create(1 << 20);

    private static final int SLOW = 0, DOOR = 1, PLAIN = 2;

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
        how = SLOW;
        try {
            if (!direct) {
                how = SLOW;
            } else if (DOOR_OF != null && (door = (Object) DOOR_OF.invokeExact(consumer)) != null) {
                how = DOOR;
            } else if (FORMAT != null && consumer instanceof BufferBuilder builder && (Object) FORMAT.invokeExact(builder) == DefaultVertexFormat.NEW_ENTITY) {
                how = PLAIN;
            }
        } catch (Throwable t) {
            how = SLOW;
        }
        colour(r, g, b, a);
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
        MemoryUtil.memPutLong(p, two(Float.floatToRawIntBits(x), Float.floatToRawIntBits(y)));
        MemoryUtil.memPutLong(p + 8, two(Float.floatToRawIntBits(z), colour));
        MemoryUtil.memPutLong(p + 16, two(Float.floatToRawIntBits(u), Float.floatToRawIntBits(v)));
        MemoryUtil.memPutLong(p + 24, lit);
        MemoryUtil.memPutInt(p + 32, way);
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

    private static void send() {
        if (n == 0) {
            return;
        }
        if (how == DOOR) {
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
