package com.noirm.client.giant;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.noirm.dojutsu.SusanooMove;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * The burning arc a giant's fist or blade leaves behind it. It isn't remembered from frame to frame: the blow is played again
 * in small steps for the moments just gone, so the arc is as smooth on a slow computer as on a fast one.
 */
public final class BlowTrail {
    /** How long a place in the arc burns, in ticks, and in how many steps the arc is drawn. */
    private static final float LASTS = 6.5f;
    private static final int STEPS = 22;
    private static final int MATERIAL = 13;
    private static final Set<String> BLADES = Set.of("w_blade_r", "w_blade_l", "w_sword", "w_totsuka", "w_spear");
    private static final List<VertexBuffer> POOL = new ArrayList<>();
    private static final Matrix4f HERE = new Matrix4f();
    private static int used;
    private static Rig again;

    private BlowTrail() {}

    /** Once a frame, before the first giant. */
    public static void begin() {
        used = 0;
    }

    /** Adds the arcs of the blow in {@code now} to {@code f}. {@code root}: where the giant stands, from the camera. */
    public static void add(GiantPass.Figure f, GiantPose pose, GiantPose.Now now, GiantPose.Body body, Matrix4f root, int seed) {
        SusanooMove move = now.move;
        String hands = hands(move);
        float tick = now.tick, from = Math.max(move.hit - 3f, tick - LASTS), to = Math.min(tick, move.hit + 2.2f);
        if (hands.isEmpty() || to <= from) {
            return;
        }
        GiantMesh mesh = GiantMesh.get();
        if (again == null || again.mesh != mesh) {
            again = new Rig(mesh);
        }
        Vector3f[][] arc = new Vector3f[hands.length()][(STEPS + 1) * 2];
        for (int i = 0; i <= STEPS; i++) {
            now.tick = Mth.lerp(i / (float) STEPS, from, to);
            again.rest();
            pose.apply(again, now, body, seed);
            again.settle(root);
            for (int h = 0; h < hands.length(); h++) {
                ends(mesh, now, hands.charAt(h), arc[h], i);
            }
        }
        now.tick = tick;
        for (Vector3f[] places : arc) {
            f.add(ribbon(places, tick, from, to), HERE, 1f);
        }
    }

    /** Which hands cut the air: r, l, or both. */
    private static String hands(SusanooMove move) {
        return switch (move) {
            case PUNCH_R, SLASH_R, CLEAVE, HURL, THROW -> "r";
            case PUNCH_L -> "l";
            case BACKHAND, SLASH_L -> "r";
            case SLAM -> "rl";
            default -> "";
        };
    }

    private static void ends(GiantMesh mesh, GiantPose.Now now, char side, Vector3f[] out, int i) {
        int fore = again.bone("fore_" + side), hand = again.bone("hand_" + side), end = hand;
        if (now.armed) {
            for (String weapon : now.arms.bones()) {
                if (BLADES.contains(weapon) && mesh.parent[mesh.bone(weapon)] == hand) {
                    end = mesh.bone(weapon);
                }
            }
        }
        boolean armed = end != hand;
        Vector3f tip = at(mesh.tip, end), grip = at(mesh.pivot, armed ? hand : fore);
        if (!armed) { // a fist: a little past its knuckles
            tip = at(mesh.pivot, hand).lerp(tip, 0.9f);
        }
        again.place(end).transformPosition(tip);
        again.place(armed ? hand : fore).transformPosition(grip);
        out[i * 2] = tip.lerp(grip, armed ? -0.5f : -0.7f); // chakra flies on past the edge: as far as the blow really reaches
        out[i * 2 + 1] = grip;
    }

    private static Vector3f at(float[] places, int bone) {
        return new Vector3f(places[bone * 3], places[bone * 3 + 1], places[bone * 3 + 2]);
    }

    private static VertexBuffer ribbon(Vector3f[] places, float tick, float from, float to) {
        BufferBuilder out = new BufferBuilder(STEPS * 8 * DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL.getVertexSize() + 64);
        out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
        for (int i = 0; i < STEPS; i++) {
            for (int side = 0; side < 2; side++) { // it is seen from both
                boolean back = side == 1;
                corner(out, places, back ? i + 1 : i, 0, tick, from, to);
                corner(out, places, back ? i + 1 : i, 1, tick, from, to);
                corner(out, places, back ? i : i + 1, 1, tick, from, to);
                corner(out, places, back ? i : i + 1, 0, tick, from, to);
            }
        }
        if (used == POOL.size()) {
            POOL.add(new VertexBuffer(VertexBuffer.Usage.DYNAMIC));
        }
        VertexBuffer buffer = POOL.get(used++);
        buffer.bind();
        buffer.upload(out.end());
        VertexBuffer.unbind();
        return buffer;
    }

    private static void corner(BufferBuilder out, Vector3f[] places, int i, int inner, float tick, float from, float to) {
        float age = Mth.clamp((tick - Mth.lerp(i / (float) STEPS, from, to)) / LASTS, 0f, 1f);
        float wide = (float) Math.pow(1f - age, 0.8) * 0.92f;
        Vector3f tip = places[i * 2], p = inner == 0 ? tip : new Vector3f(tip).lerp(places[i * 2 + 1], wide);
        out.vertex(p.x, p.y, p.z).uv(inner, i).color(255, MATERIAL * 16, (int) (age * 255), 0).normal(0, 0, 1).endVertex();
    }
}
