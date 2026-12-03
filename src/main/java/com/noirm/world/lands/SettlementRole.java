package com.noirm.world.lands;

/**
 * What a planned place is. The numbers are the flattened ground's radius and how far past it the
 * land blends back into the wild (blocks).
 */
public enum SettlementRole {
    /** The land's hidden village (one per great land). */
    CAPITAL("capital", 290, 150),
    TOWN("town", 82, 70),
    OUTPOST("outpost", 26, 36),
    /** An outpost guarding a road where it crosses into the next land. */
    CHECKPOINT("checkpoint", 26, 36),
    /** Mount Myōboku's elders' seat (the masters wave builds the Sage training here). */
    ELDERS("elders", 30, 40);

    public final String id;
    public final int flat;
    public final int blend;

    SettlementRole(String id, int flat, int blend) {
        this.id = id;
        this.flat = flat;
        this.blend = blend;
    }

    public static SettlementRole byId(String id) {
        for (SettlementRole role : values()) {
            if (role.id.equals(id)) {
                return role;
            }
        }
        return OUTPOST;
    }
}
