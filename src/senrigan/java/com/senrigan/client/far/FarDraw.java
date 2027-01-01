package com.senrigan.client.far;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.senrigan.Senrigan;
import com.senrigan.far.Mesher;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.PointerBuffer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL32;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Draws the far land into a picture of its own and lays that picture behind the near world. */
final class FarDraw {
    static final int SQUARE = 128;
    /** Nearest and farthest the far picture can show. */
    private static final float NEAR = 4, FAR = 60000;
    private static final int MOST = 16384;

    /** The shaders are read again: a resource pack changed. */
    void again() {
        try {
            int a = program("land", "land"), b = program("screen", "ink"), c = program("spark", "spark");
            GL20.glDeleteProgram(spark);
            spark = c;
            GL20.glDeleteProgram(land);
            GL20.glDeleteProgram(ink);
            land = a;
            ink = b;
            places.clear();
        } catch (RuntimeException | IOException e) {
            Senrigan.LOG.error("The far view's shaders could not be read again", e);
        }
    }

    private int land, ink, spark, sparks, sparkArray, white, frame, colour, depth, near, empty, width, height;
    private final Map<Integer, Map<String, Integer>> places = new HashMap<>();
    private final FloatBuffer sixteen = MemoryUtil.memAllocFloat(16);
    private final IntBuffer counts = MemoryUtil.memAllocInt(MOST), bases = MemoryUtil.memAllocInt(MOST);
    private final PointerBuffer zeros = MemoryUtil.memCallocPointer(MOST);
    private final ByteBuffer squares = MemoryUtil.memCalloc(SQUARE * SQUARE);
    /** Whether {@link #squares} has changed since the card last saw it. */
    boolean moved = true;
    private int last;
    private final Vector4f[] planes = new Vector4f[4];
    private double ex, ey, ez;
    boolean broken;
    double tall;

    FarDraw() {
        try {
            land = program("land", "land");
            ink = program("screen", "ink");
            spark = program("spark", "spark");
        } catch (RuntimeException | IOException e) {
            Senrigan.LOG.error("The far view can't draw on this graphics card", e);
            broken = true;
            return;
        }
        empty = GL30.glGenVertexArrays();
        sparkArray = GL30.glGenVertexArrays();
        sparks = GL15.glGenBuffers();
        int vao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        GL30.glBindVertexArray(sparkArray);
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, sparks);
        int[] sizes = {3, 4, 4, 2};
        for (int i = 0, at = 0; i < 4; at += sizes[i++] * 4) {
            GL20.glEnableVertexAttribArray(i);
            GL20.glVertexAttribPointer(i, sizes[i], GL11.GL_FLOAT, false, Sparks.FLOATS * 4, at);
        }
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        GL30.glBindVertexArray(vao);
        white = GL11.glGenTextures();
        GlStateManager._bindTexture(white);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
        near = GL11.glGenTextures();
        GlStateManager._bindTexture(near);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
        unpack();
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_R8UI, SQUARE, SQUARE, 0, GL30.GL_RED_INTEGER, GL11.GL_UNSIGNED_BYTE, squares);
        GlStateManager._bindTexture(0);
    }

    private static void unpack() {
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 1);
    }

    private static int program(String vertex, String fragment) throws IOException {
        int p = GL20.glCreateProgram(), v = shader(GL20.GL_VERTEX_SHADER, vertex + ".vsh"), f = shader(GL20.GL_FRAGMENT_SHADER, fragment + ".fsh");
        GL20.glAttachShader(p, v);
        GL20.glAttachShader(p, f);
        String[] in = {"Place", "Shape", "Colour", "Kind"};
        for (int i = 0; i < in.length; i++) {
            GL20.glBindAttribLocation(p, i, in[i]);
        }
        GL20.glLinkProgram(p);
        GL20.glDeleteShader(v);
        GL20.glDeleteShader(f);
        if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == 0) {
            throw new IOException(vertex + " and " + fragment + ": " + GL20.glGetProgramInfoLog(p));
        }
        return p;
    }

    private static int shader(int kind, String name) throws IOException {
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(Senrigan.id("shaders/far/" + name))) {
            int s = GL20.glCreateShader(kind);
            GL20.glShaderSource(s, new String(in.readAllBytes(), StandardCharsets.UTF_8));
            GL20.glCompileShader(s);
            if (GL20.glGetShaderi(s, GL20.GL_COMPILE_STATUS) == 0) {
                throw new IOException(name + ": " + GL20.glGetShaderInfoLog(s));
            }
            return s;
        }
    }

    // ================================================================ what is seen

    /** The camera of this frame: its matrix without the eye's place, and the eye. */
    void look(Matrix4f m, double x, double y, double z) {
        ex = x;
        ey = y;
        ez = z;
        for (int i = 0; i < 4; i++) {
            Vector4f p = new Vector4f();
            m.frustumPlane(i, p);
            planes[i] = p;
        }
        counts.clear();
        bases.clear();
        last = -1;
    }

    /** Whether any of a box may be on the screen. */
    boolean sees(double ax, double ay, double az, double bx, double by, double bz) {
        by += tall * Math.max(0, by - 80);
        for (Vector4f p : planes) {
            double x = (p.x > 0 ? bx : ax) - ex, y = (p.y > 0 ? by : ay) - ey, z = (p.z > 0 ? bz : az) - ez;
            if (p.x * x + p.y * y + p.z * z + p.w < 0) {
                return false;
            }
        }
        return true;
    }

    /** Puts the sides of a tile that can face the eye on the list. Returns how many faces that is. */
    int add(FarGpu.Piece p, double cx, double cy, double cz) {
        Mesher.Mesh m = p.mesh;
        int span = 32 << m.tile.level, n = 0;
        double x = m.tile.x * (double) span, z = m.tile.z * (double) span;
        for (int c = 0; c < m.cubes; c++) {
            double y = com.senrigan.far.FarTile.BOTTOM + (m.low + c) * (double) span;
            for (int side = 0; side < Mesher.SIDES; side++) {
                boolean faces = switch (side) {
                    case Mesher.UP -> cy > y;
                    case Mesher.DOWN -> cy < y + span;
                    case Mesher.WEST -> cx < x + span;
                    case Mesher.EAST -> cx > x;
                    case Mesher.NORTH -> cz < z + span;
                    default -> cz > z;
                };
                int from = m.first[c * Mesher.SIDES + side], count = m.first[c * Mesher.SIDES + side + 1] - from;
                if (faces && count > 0) {
                    n += count;
                    range(p.at + from, count);
                }
            }
        }
        return n;
    }

    private void range(int from, int count) {
        int k = counts.position() - 1;
        if (from == last && counts.get(k) / 6 + count <= FarGpu.RUN) {
            counts.put(k, counts.get(k) + count * 6);
        } else {
            for (; count > 0 && counts.hasRemaining(); count -= FarGpu.RUN, from += FarGpu.RUN) {
                counts.put(Math.min(count, FarGpu.RUN) * 6);
                bases.put(from * 4);
                last = from + Math.min(count, FarGpu.RUN);
            }
            return;
        }
        last = from + count;
    }

    // ================================================================ drawing

    /** How the air and the ink look this frame. */
    static final class Air {
        final Vector3f sun = new Vector3f(), haze = new Vector3f(), glow = new Vector3f(), up = new Vector3f();
        float inkFrom = 1400, inkFull = 3200, reach = 16000, ink = 1, thick = .00011f, high = 90, valley = .5f, paper = 1, tall = 1.5f, time, fogNear = 1e6f, fogEnd = 1e7f;
    }

    /** What has become of the loaded chunks: 0 nothing there, 255 the near world stands. */
    ByteBuffer squares() {
        return squares;
    }

    void draw(FarGpu gpu, FarLook look, Matrix4f projection, Matrix4f view, Air air, Sparks lights, MistWall wall, boolean late) {
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        int target = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING), program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM), vao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        size(main.width, main.height);

        // The near world's own picture has a far edge of a few hundred blocks: same lens, longer reach.
        Matrix4f far = new Matrix4f(projection);
        float a = -(FAR + NEAR) / (FAR - NEAR), b = -2 * FAR * NEAR / (FAR - NEAR);
        Vector4f row2 = new Vector4f(), row3 = new Vector4f();
        projection.getRow(2, row2);
        projection.getRow(3, row3);
        float square = row3.x * row3.x + row3.y * row3.y + row3.z * row3.z;
        float oldA = -(row2.x * row3.x + row2.y * row3.y + row2.z * row3.z) / square, oldB = row2.w + oldA * row3.w;
        far.setRow(2, new Vector4f(-a * row3.x, -a * row3.y, -a * row3.z, b - a * row3.w));
        Matrix4f all = new Matrix4f(far).mul(view);

        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LESS);
        RenderSystem.depthMask(true);
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.disableCull();
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, frame);
        GlStateManager._viewport(0, 0, width, height);
        GlStateManager._clearColor(0, 0, 0, 0);
        GlStateManager._clearDepth(1);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);

        int[] was = new int[6];
        for (int i = 0; i < 6; i++) {
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + i);
            was[i] = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        }
        counts.flip();
        bases.flip();
        if (counts.hasRemaining()) {
            GL20.glUseProgram(land);
            GlStateManager._activeTexture(GL13.GL_TEXTURE0);
            GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, gpu.facesTexture());
            GlStateManager._activeTexture(GL13.GL_TEXTURE1);
            GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, gpu.cubesTexture());
            GlStateManager._activeTexture(GL13.GL_TEXTURE2);
            GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, look.texture());
            GlStateManager._activeTexture(GL13.GL_TEXTURE3);
            GlStateManager._bindTexture(mc.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getId());
            GlStateManager._activeTexture(GL13.GL_TEXTURE4);
            GlStateManager._bindTexture(lightmap());
            GlStateManager._activeTexture(GL13.GL_TEXTURE5);
            GlStateManager._bindTexture(near);
            if (moved) { // only when a chunk came or went
                moved = false;
                unpack();
                GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, SQUARE, SQUARE, GL30.GL_RED_INTEGER, GL11.GL_UNSIGNED_BYTE, squares);
            }
            number(land, "Faces", 0);
            number(land, "Cubes", 1);
            number(land, "Mats", 2);
            number(land, "Blocks", 3);
            number(land, "Lightmap", 4);
            number(land, "Near", 5);
            matrix(land, "Matrix", all);
            int bx = (int) Math.floor(ex), by = (int) Math.floor(ey), bz = (int) Math.floor(ez);
            GL20.glUniform3i(place(land, "Eye"), bx, by, bz);
            GL20.glUniform3f(place(land, "EyePart"), (float) (ex - bx), (float) (ey - by), (float) (ez - bz));
            vector(land, "Sun", air.sun);
            vector(land, "Sky", air.haze);
            vector(land, "Up", air.up);
            GL20.glUniform1f(place(land, "Time"), air.time);
            GL20.glUniform1f(place(land, "Tall"), air.tall);
            GL20.glUniform1f(place(land, "Edge"), Minecraft.getInstance().options.getEffectiveRenderDistance() * 16f);
            GL30.glBindVertexArray(gpu.vao());
            zeros.position(0).limit(counts.remaining());
            GL32.glMultiDrawElementsBaseVertex(GL11.GL_TRIANGLES, counts, GL11.GL_UNSIGNED_INT, zeros, bases);
            zeros.clear();
        }

        // Under the near world.
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, target);
        GlStateManager._viewport(0, 0, main.viewWidth, main.viewHeight);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        GL20.glUseProgram(ink);
        GlStateManager._activeTexture(GL13.GL_TEXTURE1);
        GlStateManager._bindTexture(depth);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        GlStateManager._bindTexture(colour);
        number(ink, "Land", 0);
        number(ink, "Deep", 1);
        matrix(ink, "Back", new Matrix4f(all).invert());
        GL20.glUniform4f(place(ink, "Lens"), a, b, -oldA, oldB);
        GL20.glUniform2f(place(ink, "Pixel"), 1f / width, 1f / height);
        GL20.glUniform3f(place(ink, "EyeAt"), (float) wrap(ex), (float) ey, (float) wrap(ez));
        vector(ink, "Haze", air.haze);
        vector(ink, "Glow", air.glow);
        vector(ink, "Sun", air.sun);
        GL20.glUniform4f(place(ink, "Look"), air.inkFrom, air.inkFull, air.reach, air.ink);
        GL20.glUniform4f(place(ink, "Air"), air.thick, air.high, air.valley, air.paper);
        GL20.glUniform1f(place(ink, "Time"), air.time);
        GL20.glUniform1f(place(ink, "Within"), Math.min(1, wall.at(ex, ey, ez) * 2.5f));
        GL20.glUniform2f(place(ink, "Fog"), air.fogNear, air.fogEnd);
        GlStateManager._activeTexture(GL13.GL_TEXTURE2);
        GlStateManager._bindTexture(white);
        ByteBuffer fresh = wall.fresh();
        if (fresh != null) {
            unpack();
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_R8, MistWall.SIDE, MistWall.SIDE, 0, GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, fresh);
            MemoryUtil.memFree(fresh);
        }
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        number(ink, "White", 2);
        GL20.glUniform4f(place(ink, "Wall"), (float) (wall.x - ex), (float) (wall.z - ez), MistWall.SIDE * MistWall.CELL, wall.thick);
        GL30.glBindVertexArray(empty);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);

        if (lights.count > 0) {
            RenderSystem.depthMask(false);
            if (!late) {
                RenderSystem.disableDepthTest();
            }
            RenderSystem.blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
            GL20.glUseProgram(spark);
            number(spark, "Deep", 1);
            matrix(spark, "Matrix", all);
            GL20.glUniform2f(place(spark, "Pixel"), 1f / width, 1f / height);
            GL20.glUniform4f(place(spark, "Lens"), a, b, -oldA, oldB);
            GL20.glUniform1f(place(spark, "High"), (float) ey);
            GL20.glUniform1f(place(spark, "Tall"), air.tall);
            GL20.glUniform1f(place(spark, "Fine"), 2 / (height * Math.max(.2f, projection.m11())));
            GL20.glUniform1f(place(spark, "Time"), air.time);
            GL30.glBindVertexArray(sparkArray);
            GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, sparks);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, lights.data(), GL15.GL_STREAM_DRAW);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, lights.count * 6);
            GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
        }

        for (int i = 5; i >= 0; i--) {
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + i);
            GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, 0);
            GlStateManager._bindTexture(was[i]);
        }
        GL30.glBindVertexArray(vao);
        GL20.glUseProgram(program);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
    }

    private static double wrap(double v) {
        return v - Math.floor(v / 16384) * 16384;
    }

    private static int lightmap() {
        Minecraft.getInstance().gameRenderer.lightTexture().turnOnLightLayer();
        return RenderSystem.getShaderTexture(2);
    }

    private void size(int w, int h) {
        if (w == width && h == height) {
            return;
        }
        shut();
        width = w;
        height = h;
        colour = picture(GL11.GL_RGBA8, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, GL11.GL_LINEAR);
        depth = picture(GL30.GL_DEPTH_COMPONENT32F, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, GL11.GL_NEAREST);
        frame = GL30.glGenFramebuffers();
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, frame);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, colour, 0);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, depth, 0);
        if (GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) {
            broken = true;
        }
    }

    private int picture(int inside, int format, int type, int filter) {
        int was = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D), t = GL11.glGenTextures();
        GlStateManager._bindTexture(t);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, filter);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, filter);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_COMPARE_MODE, 0);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, inside, width, height, 0, format, type, (ByteBuffer) null);
        GlStateManager._bindTexture(was);
        return t;
    }

    private int place(int program, String name) {
        return places.computeIfAbsent(program, k -> new HashMap<>()).computeIfAbsent(name, k -> GL20.glGetUniformLocation(program, name));
    }

    private void number(int program, String name, int v) {
        GL20.glUniform1i(place(program, name), v);
    }

    private void vector(int program, String name, Vector3f v) {
        GL20.glUniform3f(place(program, name), v.x, v.y, v.z);
    }

    private void matrix(int program, String name, Matrix4f m) {
        GL20.glUniformMatrix4fv(place(program, name), false, m.get(sixteen));
    }

    private void shut() {
        if (frame != 0) {
            GL30.glDeleteFramebuffers(frame);
            GL11.glDeleteTextures(colour);
            GL11.glDeleteTextures(depth);
            frame = 0;
        }
    }

    void close() {
        shut();
        GL20.glDeleteProgram(land);
        GL20.glDeleteProgram(ink);
        GL20.glDeleteProgram(spark);
        GL15.glDeleteBuffers(sparks);
        GL30.glDeleteVertexArrays(sparkArray);
        GL11.glDeleteTextures(white);
        GL30.glDeleteVertexArrays(empty);
        GL11.glDeleteTextures(near);
        MemoryUtil.memFree(sixteen);
        MemoryUtil.memFree(counts);
        MemoryUtil.memFree(bases);
        MemoryUtil.memFree(zeros);
        MemoryUtil.memFree(squares);
    }
}
