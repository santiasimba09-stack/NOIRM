package com.senrigan.world;

import com.noirm.world.lands.BorderKind;
import com.noirm.world.lands.LandKind;
import com.noirm.world.lands.LandMap;
import com.senrigan.atlas.Ground;
import com.senrigan.atlas.Terrain;

/** One finished column of the new land: everything NOIRM asks of a column, and what kind of country it is. */
public final class Spot extends LandMap.Column {
    /** Flags of its own, beside {@link LandMap}'s and {@link Ground}'s. */
    public static final int ROAD = 1 << 20, WONDER = 1 << 21;

    public final Terrain terrain, next;
    /** {@link Ground}'s flags, and {@link #ROAD}. */
    public final int is;
    /** The top water block of the river, lake or sea here, or {@link Ground#DRY}. */
    public final int water, from;
    public final float flowX, flowZ, half, rough, inland;
    public final int region;
    /** Blocks to the next region's border. */
    public final double far;

    Spot(int x, int z, double height, double smooth, double jag, long land, LandKind kind, long other, double border, int flags,
         Terrain terrain, Terrain next, int is, int water, int from, float flowX, float flowZ, float half, float rough, float inland, int region, double far) {
        super(x, z, height, smooth, jag, land, kind, land, other, border, BorderKind.RIVER, flags, -1e9);
        this.terrain = terrain;
        this.next = next;
        this.is = is;
        this.water = water;
        this.from = from;
        this.flowX = flowX;
        this.flowZ = flowZ;
        this.half = half;
        this.rough = rough;
        this.inland = inland;
        this.region = region;
        this.far = far;
    }

    public boolean on(int flag) {
        return (is & flag) != 0;
    }

    /** The top solid block's height. */
    public int top() {
        return (int) Math.floor(height);
    }

    public boolean wet() {
        return water != Ground.DRY && water > top();
    }
}
