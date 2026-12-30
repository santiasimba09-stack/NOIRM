package com.noirm.speed;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Whether somebody could be seen at all: lines from an eye to the corners of a body, through the blocks between. */
public final class Sight {
    /** Closer than this everybody counts as seen; wider bodies too. */
    private static final double NEAR = 3, WIDEST = 4;
    private static final BlockPos.MutableBlockPos AT = new BlockPos.MutableBlockPos();

    private Sight() {}

    /** Whether no line from {@code eye} reaches {@code box}. */
    public static boolean behindWalls(Level level, Vec3 eye, AABB box) {
        if (box.getXsize() > WIDEST || box.getYsize() > WIDEST * 1.5) {
            return false;
        }
        AABB b = box.inflate(0.45); // hair, a cape, a sword, and the step they take before the next look
        if (b.inflate(NEAR).contains(eye)) {
            return false;
        }
        double mx = (b.minX + b.maxX) / 2, my = (b.minY + b.maxY) / 2, mz = (b.minZ + b.maxZ) / 2;
        if (open(level, eye, mx, my, mz) || open(level, eye, mx, b.maxY, mz) || open(level, eye, mx, b.minY + 0.5, mz)) {
            return false;
        }
        for (int i = 0; i < 8; i++) {
            if (open(level, eye, (i & 1) == 0 ? b.minX : b.maxX, (i & 2) == 0 ? b.minY + 0.5 : b.maxY, (i & 4) == 0 ? b.minZ : b.maxZ)) {
                return false;
            }
        }
        return true;
    }

    /** Whether nothing whole stands between {@code eye} and the point. Walks block by block. */
    private static boolean open(Level level, Vec3 eye, double tx, double ty, double tz) {
        double dx = tx - eye.x, dy = ty - eye.y, dz = tz - eye.z;
        int x = Mth.floor(eye.x), y = Mth.floor(eye.y), z = Mth.floor(eye.z);
        int ex = Mth.floor(tx), ey = Mth.floor(ty), ez = Mth.floor(tz);
        int sx = dx > 0 ? 1 : -1, sy = dy > 0 ? 1 : -1, sz = dz > 0 ? 1 : -1;
        double stepX = dx == 0 ? 1e9 : Math.abs(1 / dx), stepY = dy == 0 ? 1e9 : Math.abs(1 / dy), stepZ = dz == 0 ? 1e9 : Math.abs(1 / dz);
        double nextX = dx == 0 ? 1e9 : (dx > 0 ? x + 1 - eye.x : eye.x - x) * stepX;
        double nextY = dy == 0 ? 1e9 : (dy > 0 ? y + 1 - eye.y : eye.y - y) * stepY;
        double nextZ = dz == 0 ? 1e9 : (dz > 0 ? z + 1 - eye.z : eye.z - z) * stepZ;
        for (int i = 0; i < 400; i++) {
            if (x == ex && y == ey && z == ez) {
                return true;
            }
            if (nextX < nextY && nextX < nextZ) {
                x += sx;
                nextX += stepX;
            } else if (nextY < nextZ) {
                y += sy;
                nextY += stepY;
            } else {
                z += sz;
                nextZ += stepZ;
            }
            if (x == ex && y == ey && z == ez) {
                return true;
            }
            BlockState state = level.getBlockState(AT.set(x, y, z));
            if (state.canOcclude() && state.isSolidRender(level, AT)) {
                return false;
            }
        }
        return true;
    }
}
