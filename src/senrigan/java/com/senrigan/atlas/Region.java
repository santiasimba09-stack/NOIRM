package com.senrigan.atlas;

import com.noirm.world.lands.LandKind;

/** A named part of a land: one kind of country, a few kilometres across. Positions are blocks from the tile's corner. */
public final class Region {
    /** The land it belongs to (its heart's number in the tile) and that land's kind. */
    public final int land;
    public final LandKind kind;
    public final double x, z;
    public int id;
    public Terrain terrain;

    Region(int land, LandKind kind, double x, double z) {
        this.land = land;
        this.kind = kind;
        this.x = x;
        this.z = z;
    }
}
