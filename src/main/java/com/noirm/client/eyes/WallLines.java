package com.noirm.client.eyes;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.BitSet;

/**
 * The rooms behind the walls (docs/WAVE_BOTH_EYES.md; the owner: "thin outlines, so you still know where the room is"): the edges
 * of everything solid round the eye as thin lines, drawn only where something stands in front of them (what is in plain sight has
 * its outlines from {@code white_sight.fsh}). The blocks are read a slice per tick while the focus is held; an edge is a line of the
 * grid with one or three of its four cells solid, or two that only touch at the corner.
 */
final class WallLines {
    /** Blocks read to each side and up and down, and how many a tick. */
    static final int SIDE = 26, UP = 14;
    private static final int PER_TICK = 16_000;
    /** Read again when the eye has moved this far, or after this long (ticks). */
    private static final int MOVED = 5, STALE = 80;
    private static final int W = 2 * SIDE + 1, H = 2 * UP + 1;
    private static final int MOST = 30_000;

    private final BitSet solid = new BitSet(W * W * H);
    private BlockPos centre;
    private int cursor = -1;
    private long finished = Long.MIN_VALUE / 2;
    private VertexBuffer lines;
    private BlockPos drawnAt;

    void reset() {
        centre = null;
        cursor = -1;
        finished = Long.MIN_VALUE / 2;
        drawnAt = null;
        if (lines != null) {
            VertexBuffer old = lines;
            lines = null;
            if (RenderSystem.isOnRenderThread()) {
                old.close();
            } else {
                RenderSystem.recordRenderCall(old::close);
            }
        }
    }

    private static int index(int x, int y, int z) {
        return (y * W + z) * W + x;
    }

    /** One tick of reading round {@code eye}. */
    void step(Level level, BlockPos eye, long now) {
        if (cursor < 0) {
            boolean moved = drawnAt == null || Math.abs(eye.getX() - drawnAt.getX()) >= MOVED || Math.abs(eye.getZ() - drawnAt.getZ()) >= MOVED
                    || Math.abs(eye.getY() - drawnAt.getY()) >= MOVED;
            if (!moved && now - finished < STALE && now >= finished) {
                return;
            }
            centre = eye.immutable();
            cursor = 0;
            solid.clear();
        }
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        int end = Math.min(W * W * H, cursor + PER_TICK);
        for (int i = cursor; i < end; i++) {
            at.set(centre.getX() + i % W - SIDE, centre.getY() + i / (W * W) - UP, centre.getZ() + i / W % W - SIDE);
            if (wall(level, at)) {
                solid.set(i);
            }
        }
        cursor = end;
        if (cursor >= W * W * H) {
            cursor = -1;
            finished = now;
            build();
        }
    }

    private static boolean wall(BlockGetter level, BlockPos at) {
        BlockState state = level.getBlockState(at);
        return !state.isAir() && !(state.getBlock() instanceof LeavesBlock) && state.isCollisionShapeFullBlock(level, at);
    }

    private boolean at(int x, int y, int z) {
        return x >= 0 && y >= 0 && z >= 0 && x < W && y < H && z < W && solid.get(index(x, y, z));
    }

    private static boolean edge(boolean a, boolean b, boolean c, boolean d) { // a b over c d
        int n = (a ? 1 : 0) + (b ? 1 : 0) + (c ? 1 : 0) + (d ? 1 : 0);
        return n == 1 || n == 3 || n == 2 && a == d;
    }

    private void build() {
        BufferBuilder out = new BufferBuilder(1 << 18);
        out.begin(VertexFormat.Mode.LINES, DefaultVertexFormat.POSITION_COLOR_NORMAL);
        int count = 0;
        // (the outermost cells are left out: the end of what was read isn't a wall)
        for (int a = 1; a < H && count < MOST; a++) {
            for (int b = 1; b < W && count < MOST; b++) {
                int from = -1, alongZ = -1;
                for (int i = 0; i <= W; i++) {
                    boolean x = i < W && edge(at(i, a - 1, b - 1), at(i, a - 1, b), at(i, a, b - 1), at(i, a, b));
                    if (x && from < 0) {
                        from = i;
                    } else if (!x && from >= 0) {
                        line(out, from, a, b, i, a, b);
                        count++;
                        from = -1;
                    }
                    boolean z = i < W && edge(at(b - 1, a - 1, i), at(b, a - 1, i), at(b - 1, a, i), at(b, a, i));
                    if (z && alongZ < 0) {
                        alongZ = i;
                    } else if (!z && alongZ >= 0) {
                        line(out, b, a, alongZ, b, a, i);
                        count++;
                        alongZ = -1;
                    }
                }
            }
        }
        for (int a = 1; a < W && count < MOST; a++) {
            for (int b = 1; b < W && count < MOST; b++) {
                int from = -1;
                for (int i = 0; i <= H; i++) {
                    boolean y = i < H && edge(at(a - 1, i, b - 1), at(a, i, b - 1), at(a - 1, i, b), at(a, i, b));
                    if (y && from < 0) {
                        from = i;
                    } else if (!y && from >= 0) {
                        line(out, a, from, b, a, i, b);
                        count++;
                        from = -1;
                    }
                }
            }
        }
        if (lines == null) {
            lines = new VertexBuffer(VertexBuffer.Usage.STATIC);
        }
        lines.bind();
        lines.upload(out.end());
        VertexBuffer.unbind();
        drawnAt = centre;
    }

    private static void line(BufferBuilder out, int x0, int y0, int z0, int x1, int y1, int z1) {
        float nx = Math.signum(x1 - x0), ny = Math.signum(y1 - y0), nz = Math.signum(z1 - z0);
        out.vertex(x0, y0, z0).color(255, 255, 255, 255).normal(nx, ny, nz).endVertex();
        out.vertex(x1, y1, z1).color(255, 255, 255, 255).normal(nx, ny, nz).endVertex();
    }

    /** Where they are hidden; {@code pose} turns with the camera and has the eye at its origin. */
    void draw(PoseStack pose, Matrix4f projection, Vec3 eye, float alpha) {
        if (lines == null || drawnAt == null || alpha <= 0.01f) {
            return;
        }
        pose.pushPose();
        pose.translate(drawnAt.getX() - SIDE - eye.x, drawnAt.getY() - UP - eye.y, drawnAt.getZ() - SIDE - eye.z);
        float fogStart = RenderSystem.getShaderFogStart(), fogEnd = RenderSystem.getShaderFogEnd();
        float[] fog = RenderSystem.getShaderFogColor().clone(), tint = RenderSystem.getShaderColor().clone();
        RenderSystem.setShaderFogStart(4f); // added light that fades into black: gone with the distance
        RenderSystem.setShaderFogEnd(SIDE + 4f);
        RenderSystem.setShaderFogColor(0, 0, 0, 1);
        RenderSystem.setShaderColor(0.36f, 0.55f, 0.95f, alpha);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_GREATER);
        RenderSystem.lineWidth(Math.max(1.5f, Minecraft.getInstance().getWindow().getHeight() / 540f));
        RenderSystem.setShader(GameRenderer::getRendertypeLinesShader);
        lines.bind();
        lines.drawWithShader(pose.last().pose(), projection, RenderSystem.getShader());
        VertexBuffer.unbind();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(tint[0], tint[1], tint[2], tint[3]);
        RenderSystem.setShaderFogStart(fogStart);
        RenderSystem.setShaderFogEnd(fogEnd);
        RenderSystem.setShaderFogColor(fog[0], fog[1], fog[2], fog[3]);
        pose.popPose();
    }
}
