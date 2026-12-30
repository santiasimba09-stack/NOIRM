package com.noirm.world.lands;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One land's plan: its settlements (the hidden village, towns, outposts, checkpoints and, in some
 * lands, Mount Myōboku's elders' seat) and the roads between them. Worked out once per land by
 * {@link LandPlanner} and remembered.
 */
public final class LandPlan {
    /** A Mount Myōboku region: its middle and radius (blocks). */
    public record Myoboku(int x, int z, int radius) {}

    public final long land;
    public final LandKind kind;
    /** The hidden village (null for a neutral land). */
    public final Settlement capital;
    public final List<Settlement> settlements;
    public final List<Road> roads;
    public final Myoboku myoboku;
    private final Map<Long, Settlement> byChunk = new HashMap<>();

    public LandPlan(long land, LandKind kind, Settlement capital, List<Settlement> settlements, List<Road> roads, Myoboku myoboku) {
        this.land = land;
        this.kind = kind;
        this.capital = capital;
        this.settlements = List.copyOf(settlements);
        this.roads = List.copyOf(roads);
        this.myoboku = myoboku;
        for (Settlement s : this.settlements) {
            byChunk.putIfAbsent(s.chunkKey(), s);
        }
    }

    /** The settlement whose middle is in chunk (cx, cz), or null. */
    public Settlement at(int cx, int cz) {
        return byChunk.get(net.minecraft.world.level.ChunkPos.asLong(cx, cz));
    }

    public long count(SettlementRole role) {
        return settlements.stream().filter(s -> s.role() == role).count();
    }
}
