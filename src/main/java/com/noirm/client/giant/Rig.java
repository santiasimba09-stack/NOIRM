package com.noirm.client.giant;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Arrays;

/**
 * Where the giant's bones are in one frame. A pose turns, moves and scales bones ({@link #turn}, {@link #move}); then
 * {@link #settle} works out each bone's place from its parent's. Turns are radians, x lifts a hanging arm forward, y swings,
 * z tips; front is -z, its right hand is at +x.
 */
public final class Rig {
    final GiantMesh mesh;
    private final float[] turn, move, size;
    private final Matrix4f[] places;
    /** Where a bone has been pointed before its own turn; mostly nowhere. */
    private final Quaternionf[] aims;

    public Rig(GiantMesh mesh) {
        this.mesh = mesh;
        int n = mesh.names.length;
        turn = new float[n * 3];
        move = new float[n * 3];
        size = new float[n];
        places = new Matrix4f[n];
        aims = new Quaternionf[n];
        for (int i = 0; i < n; i++) {
            places[i] = new Matrix4f();
        }
    }

    public void rest() {
        Arrays.fill(turn, 0);
        Arrays.fill(move, 0);
        Arrays.fill(size, 1);
        Arrays.fill(aims, null);
    }

    public int bone(String name) {
        return mesh.bone(name);
    }

    public boolean has(String name) {
        return mesh.has(name);
    }

    public void turn(int bone, float x, float y, float z) {
        turn[bone * 3] += x;
        turn[bone * 3 + 1] += y;
        turn[bone * 3 + 2] += z;
    }

    /** In blocks. */
    public void move(int bone, float x, float y, float z) {
        move[bone * 3] += x;
        move[bone * 3 + 1] += y;
        move[bone * 3 + 2] += z;
    }

    public void size(int bone, float by) {
        size[bone] *= by;
    }

    /** Points {@code bone}, from how it lies at rest, before any other turn of its own; null: not. */
    public void aim(int bone, Quaternionf way) {
        aims[bone] = way;
    }

    public float turnX(int bone) {
        return turn[bone * 3];
    }

    public void settle(Matrix4f root) {
        float[] p = mesh.pivot;
        for (int i = 0; i < places.length; i++) {
            int o = i * 3;
            places[i].set(mesh.parent[i] < 0 ? root : places[mesh.parent[i]])
                    .translate(p[o] + move[o], p[o + 1] + move[o + 1], p[o + 2] + move[o + 2]);
            if (aims[i] != null) {
                places[i].rotate(aims[i]);
            }
            places[i].rotateZ(turn[o + 2]).rotateY(turn[o + 1]).rotateX(turn[o])
                    .scale(size[i])
                    .translate(-p[o], -p[o + 1], -p[o + 2]);
        }
    }

    /** From the bone's own space (the model at rest) to where it is now. */
    public Matrix4f place(int bone) {
        return places[bone];
    }

    /** Where a point of the model at rest (pixels) on {@code bone} is now. */
    public Vector3f point(int bone, float x, float y, float z) {
        return places[bone].transformPosition(new Vector3f(x / 16f, y / 16f, z / 16f));
    }
}
