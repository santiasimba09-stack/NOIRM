package com.noirm.rinnegan;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * What can be seen round a door, as the blocks that are really there: from the door the air is followed outwards, and everything it
 * touches is written down with the light on it. That goes to whoever looks into the door on the other side, who builds the place
 * again from it, so that the water is a window and not a picture. It is worked out over a few ticks.
 */
public final class DoorSight {
    /** How far is seen (blocks), how many cells of air are followed a tick, and how many blocks are told at most. */
    public static final int FAR = 32, HIGH = 22;
    private static final int STEP = 14000, MOST = 15000, SIDE = FAR * 2 + 1, UP = HIGH * 2 + 1;
    private static final Direction[] WAYS = Direction.values();

    private final ServerLevel level;
    private final Vec3 door;
    private final float facing;
    private final BlockPos middle;
    private final BitSet met = new BitSet(SIDE * SIDE * UP);
    private int[] next = new int[4096];
    private int head, tail;
    private final Map<BlockState, Integer> ids = new IdentityHashMap<>();
    private final List<BlockState> states = new ArrayList<>();
    private int[] where = new int[2048], what = new int[2048];
    private byte[] light = new byte[2048];
    private final Map<Integer, Integer> told = new java.util.HashMap<>();
    private int count;
    private boolean done;
    private LevelChunk chunk;
    private int chunkX = Integer.MIN_VALUE, chunkZ;

    DoorSight(ServerLevel level, RinneDoor door) {
        this.level = level;
        this.door = door.position();
        this.facing = door.facing();
        this.middle = BlockPos.containing(door.position().add(0, 1.2, 0));
        reach(0, 0, 0);
    }

    public boolean done() {
        return done;
    }

    /** How many blocks are seen from there. */
    public int count() {
        return count;
    }

    private static int cell(int x, int y, int z) {
        return ((y + HIGH) * SIDE + z + FAR) * SIDE + x + FAR;
    }

    private void reach(int x, int y, int z) {
        int cell = cell(x, y, z);
        if (met.get(cell)) {
            return;
        }
        met.set(cell);
        if (tail == next.length) {
            if (head > next.length / 2) {
                System.arraycopy(next, head, next, 0, tail - head);
                tail -= head;
                head = 0;
            } else {
                next = java.util.Arrays.copyOf(next, next.length * 2);
            }
        }
        next[tail++] = cell;
    }

    private BlockState at(int x, int y, int z) {
        int cx = x >> 4, cz = z >> 4;
        if (cx != chunkX || cz != chunkZ) {
            chunk = level.getChunkSource().getChunkNow(cx, cz);
            chunkX = cx;
            chunkZ = cz;
        }
        return chunk == null || level.isOutsideBuildHeight(y) ? null : chunk.getBlockState(new BlockPos(x, y, z));
    }

    /** Is the land there as far as it is seen? */
    boolean stands() {
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                if (level.getChunkSource().getChunkNow((middle.getX() >> 4) + x, (middle.getZ() >> 4) + z) == null) {
                    return false;
                }
            }
        }
        return true;
    }

    /** A little more of it. */
    void work() {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int n = 0; n < STEP && head < tail && count < MOST; n++) {
            int cell = next[head++], x = cell % SIDE - FAR, z = cell / SIDE % SIDE - FAR, y = cell / (SIDE * SIDE) - HIGH;
            pos.set(middle.getX() + x, middle.getY() + y, middle.getZ() + z);
            int bright = -1;
            for (Direction way : WAYS) {
                int nx = x + way.getStepX(), ny = y + way.getStepY(), nz = z + way.getStepZ();
                if (Math.abs(ny) > HIGH || nx * nx + nz * nz + ny * ny > FAR * FAR) {
                    continue;
                }
                BlockState state = at(middle.getX() + nx, middle.getY() + ny, middle.getZ() + nz);
                if (state == null) {
                    continue;
                }
                boolean shut = state.canOcclude() && state.isSolidRender(level, pos);
                if (!state.isAir()) {
                    if (bright < 0) {
                        bright = level.getBrightness(LightLayer.SKY, pos) << 4 | level.getBrightness(LightLayer.BLOCK, pos);
                    }
                    tell(nx, ny, nz, state, shut ? bright : lightAt(nx, ny, nz));
                }
                if (!shut) {
                    reach(nx, ny, nz);
                }
            }
        }
        done = head >= tail || count >= MOST;
        if (done) {
            next = new int[0];
            told.clear();
        }
    }

    private int lightAt(int x, int y, int z) {
        BlockPos at = middle.offset(x, y, z);
        return level.getBrightness(LightLayer.SKY, at) << 4 | level.getBrightness(LightLayer.BLOCK, at);
    }

    private void tell(int x, int y, int z, BlockState state, int bright) {
        int cell = cell(x, y, z);
        Integer have = told.get(cell);
        if (have != null) { // seen from another side too: the brighter one counts
            int old = light[have] & 255;
            light[have] = (byte) (Math.max(old >> 4, bright >> 4) << 4 | Math.max(old & 15, bright & 15));
            return;
        }
        if (count >= MOST) {
            return;
        }
        if (count == where.length) {
            where = java.util.Arrays.copyOf(where, count * 2);
            what = java.util.Arrays.copyOf(what, count * 2);
            light = java.util.Arrays.copyOf(light, count * 2);
        }
        told.put(cell, count);
        where[count] = cell;
        what[count] = ids.computeIfAbsent(state, s -> {
            states.add(s);
            return states.size() - 1;
        });
        light[count++] = (byte) bright;
    }

    /** As it is told about the door {@code entity} (whose front looks to {@code front}) on the other side. */
    RinnePackets.DoorView told(int entity, float front) {
        String biome = level.getBiome(middle).unwrapKey().map(k -> k.location().toString()).orElse("minecraft:plains");
        return new RinnePackets.DoorView(entity, level.dimension().location().toString(), biome, front, facing, door, middle, List.copyOf(states),
                java.util.Arrays.copyOf(where, count), java.util.Arrays.copyOf(what, count), java.util.Arrays.copyOf(light, count));
    }

    /** A cell's place from the middle, as it was packed: x, y, z. */
    public static BlockPos place(int cell) {
        return new BlockPos(cell % SIDE - FAR, cell / (SIDE * SIDE) - HIGH, cell / SIDE % SIDE - FAR);
    }
}
