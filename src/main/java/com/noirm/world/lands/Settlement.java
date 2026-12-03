package com.noirm.world.lands;

/**
 * A planned place: where it is (the middle of a chunk), the height its ground is levelled to, its
 * land and that land's kind. {@code facing} (0-3) turns the village toward its main road.
 */
public record Settlement(SettlementRole role, int x, int z, int y, LandKind kind, long land, int facing) {
    public int chunkX() {
        return x >> 4;
    }

    public int chunkZ() {
        return z >> 4;
    }

    public long chunkKey() {
        return net.minecraft.world.level.ChunkPos.asLong(x >> 4, z >> 4);
    }

    public double distanceTo(double px, double pz) {
        double dx = px - x, dz = pz - z;
        return Math.sqrt(dx * dx + dz * dz);
    }
}
