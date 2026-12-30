package com.senrigan.client.far;

import com.senrigan.far.Mesher;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.system.MemoryUtil;

import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.util.Map;
import java.util.TreeMap;

/**
 * The far land on the graphics card: one big buffer of faces, one small one that says where every cube of 32 steps lies, and a list of
 * numbers that turns four corners into two triangles. All of it is read as plain numbers by the shader (buffer textures, OpenGL 3.1).
 */
final class FarGpu {
    /** The most faces one entry of a draw call may have. */
    static final int RUN = 32768, CUBES = 65536;
    private static final int GRAIN = 32;

    /** A tile's faces on the card. */
    static final class Piece {
        final Mesher.Mesh mesh;
        final int at, room;
        final int[] cubes;

        private Piece(Mesher.Mesh mesh, int at, int room, int[] cubes) {
            this.mesh = mesh;
            this.at = at;
            this.room = room;
            this.cubes = cubes;
        }
    }

    final int capacity;
    private int faces, facesTexture, cubes, cubesTexture, vao, corners;
    private final TreeMap<Integer, Integer> free = new TreeMap<>();
    private final int[] spare = new int[CUBES];
    private int spares;
    private long used;
    private LongBuffer scratch = MemoryUtil.memAllocLong(65536);
    private final IntBuffer four = MemoryUtil.memAllocInt(4);

    FarGpu(int megabytes) {
        capacity = (int) Math.min(megabytes * 131072L, GL11.glGetInteger(GL31.GL_MAX_TEXTURE_BUFFER_SIZE) & 0x7FFFFFFFL);
        faces = GL15.glGenBuffers();
        GL15.glBindBuffer(GL31.GL_TEXTURE_BUFFER, faces);
        GL15.glBufferData(GL31.GL_TEXTURE_BUFFER, capacity * 8L, GL15.GL_DYNAMIC_DRAW);
        facesTexture = GL11.glGenTextures();
        GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, facesTexture);
        GL31.glTexBuffer(GL31.GL_TEXTURE_BUFFER, GL30.GL_RG32UI, faces);
        cubes = GL15.glGenBuffers();
        GL15.glBindBuffer(GL31.GL_TEXTURE_BUFFER, cubes);
        GL15.glBufferData(GL31.GL_TEXTURE_BUFFER, CUBES * 16L, GL15.GL_DYNAMIC_DRAW);
        cubesTexture = GL11.glGenTextures();
        GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, cubesTexture);
        GL31.glTexBuffer(GL31.GL_TEXTURE_BUFFER, GL30.GL_RGBA32I, cubes);
        GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, 0);
        GL15.glBindBuffer(GL31.GL_TEXTURE_BUFFER, 0);
        vao = GL30.glGenVertexArrays();
        GL30.glBindVertexArray(vao);
        corners = GL15.glGenBuffers();
        GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, corners);
        IntBuffer c = MemoryUtil.memAllocInt(RUN * 6);
        for (int i = 0; i < RUN; i++) {
            int v = i * 4;
            c.put(v).put(v + 1).put(v + 2).put(v + 2).put(v + 3).put(v);
        }
        GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, c.flip(), GL15.GL_STATIC_DRAW);
        MemoryUtil.memFree(c);
        GL30.glBindVertexArray(0);
        free.put(0, capacity);
        for (int i = CUBES - 1; i >= 0; i--) {
            spare[spares++] = i;
        }
    }

    int facesTexture() {
        return facesTexture;
    }

    int cubesTexture() {
        return cubesTexture;
    }

    int vao() {
        return vao;
    }

    /** How full the buffer is, 0 to 1. */
    double full() {
        return Math.max(used / (double) capacity, 1 - spares / (double) CUBES);
    }

    long used() {
        return used * 8;
    }

    /** Sends a tile to the card, or returns null when there is no room. */
    Piece add(Mesher.Mesh m) {
        int need = (m.faces.length + GRAIN - 1) / GRAIN * GRAIN;
        if (spares < m.cubes) {
            return null;
        }
        int at = -1;
        for (Map.Entry<Integer, Integer> e : free.entrySet()) {
            if (e.getValue() >= need) {
                at = e.getKey();
                break;
            }
        }
        if (at < 0) {
            return null;
        }
        int room = free.remove(at);
        if (room > need) {
            free.put(at + need, room - need);
        }
        used += need;
        int[] own = new int[m.cubes];
        int step = 1 << m.tile.level, span = 32 * step;
        GL15.glBindBuffer(GL31.GL_TEXTURE_BUFFER, cubes);
        for (int i = 0; i < own.length; i++) {
            own[i] = spare[--spares];
            place(own[i], m.tile.x * span, com.senrigan.far.FarTile.BOTTOM + (m.low + i) * span, m.tile.z * span, m.tile.level, 0);
        }
        if (scratch.capacity() < m.faces.length) {
            scratch = MemoryUtil.memRealloc(scratch, m.faces.length * 2);
        }
        scratch.clear();
        for (int c = 0; c < own.length; c++) {
            long bits = (long) own[c] << Mesher.CUBE_SHIFT;
            for (int i = m.first[c * Mesher.SIDES], end = m.first[(c + 1) * Mesher.SIDES]; i < end; i++) {
                scratch.put(m.faces[i] | bits);
            }
        }
        GL15.glBindBuffer(GL31.GL_TEXTURE_BUFFER, faces);
        GL15.glBufferSubData(GL31.GL_TEXTURE_BUFFER, at * 8L, scratch.flip());
        GL15.glBindBuffer(GL31.GL_TEXTURE_BUFFER, 0);
        return new Piece(m, at, need, own);
    }

    private void place(int cube, int x, int y, int z, int level, int fade) {
        four.clear();
        four.put(x).put(y).put(z).put(level | fade << 4).flip();
        GL15.glBufferSubData(GL31.GL_TEXTURE_BUFFER, cube * 16L, four);
    }

    /** How much of a tile shows: 0 all of it, 1 to 63 melting in, 65 to 127 melting out. */
    void fade(Piece p, int fade) {
        int step = 1 << p.mesh.tile.level, span = 32 * step;
        GL15.glBindBuffer(GL31.GL_TEXTURE_BUFFER, cubes);
        for (int i = 0; i < p.cubes.length; i++) {
            place(p.cubes[i], p.mesh.tile.x * span, com.senrigan.far.FarTile.BOTTOM + (p.mesh.low + i) * span, p.mesh.tile.z * span, p.mesh.tile.level, fade);
        }
        GL15.glBindBuffer(GL31.GL_TEXTURE_BUFFER, 0);
    }

    void remove(Piece p) {
        for (int c : p.cubes) {
            spare[spares++] = c;
        }
        if (p.room == 0) {
            return;
        }
        used -= p.room;
        int at = p.at, room = p.room;
        Map.Entry<Integer, Integer> before = free.lowerEntry(at);
        if (before != null && before.getKey() + before.getValue() == at) {
            at = before.getKey();
            room += before.getValue();
        }
        Integer after = free.remove(p.at + p.room);
        free.put(at, room + (after == null ? 0 : after));
    }

    void close() {
        GL15.glDeleteBuffers(faces);
        GL15.glDeleteBuffers(cubes);
        GL15.glDeleteBuffers(corners);
        GL11.glDeleteTextures(facesTexture);
        GL11.glDeleteTextures(cubesTexture);
        GL30.glDeleteVertexArrays(vao);
        MemoryUtil.memFree(scratch);
        MemoryUtil.memFree(four);
    }
}
