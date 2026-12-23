package com.noirm.regent;

import com.noirm.world.village.BuiltVillages;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The field where the last war burnt out, one in a world (docs/WAVE_BOTH_EYES.md). Its place is chosen from the shape of the
 * land the first time anybody asks, {@link #NEAREST}–{@link #FARTHEST} blocks from the spawn; it is built, column by column,
 * when a player first comes near ({@link AshArena}).
 */
public final class AshField extends SavedData {
    private static final String NAME = "noirm_ash_field";
    public static final int NEAREST = 900, FARTHEST = 1700, TRIES = 48;
    /** How uneven the land may be there (blocks), and how far villages must be. */
    public static final int UNEVEN = 9, VILLAGE = 170;

    private BlockPos centre;
    /** Columns laid so far; {@link #BUILT} once it stands. */
    private int laid;
    private boolean level, called, over;
    public static final int BUILT = Integer.MAX_VALUE;

    public static AshField of(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(AshField::load, AshField::new, NAME);
    }

    /** The middle of the field: x and z are sure, y only once it is built. */
    public BlockPos centre(ServerLevel world) {
        if (centre == null) {
            place(choose(world));
        }
        return centre;
    }

    public boolean chosen() {
        return centre != null;
    }

    /** It will be here (the command, tests, or the search). */
    public void place(BlockPos at) {
        centre = at.immutable();
        laid = 0;
        level = false;
        setDirty();
    }

    /** Its floor's height is known from now on. */
    public void setFloor(int y) {
        centre = new BlockPos(centre.getX(), y, centre.getZ());
        level = true;
        setDirty();
    }

    boolean hasFloor() {
        return level;
    }

    int laid() {
        return laid;
    }

    void setLaid(int columns) {
        laid = columns;
        setDirty();
    }

    public boolean built() {
        return laid == BUILT;
    }

    /** Has the letter gone out? */
    public boolean called() {
        return called;
    }

    void setCalled(boolean called) {
        this.called = called;
        setDirty();
    }

    /** He is gone: the seat stays empty in this world. */
    public boolean over() {
        return over;
    }

    public void setOver(boolean over) {
        this.over = over;
        setDirty();
    }

    /** Where he sits, before the skull. */
    public Vec3 seat() {
        return Vec3.atBottomCenterOf(centre.offset(AshArena.SEAT));
    }

    public boolean holds(Vec3 at, double wide) {
        return centre != null && Math.abs(at.y - centre.getY()) < 60 && at.subtract(Vec3.atCenterOf(centre)).multiply(1, 0, 1).lengthSqr() < wide * wide;
    }

    /** Is {@code at} on the laid field or its rim? Nobody else wanders in there. */
    public static boolean quiet(ServerLevel level, BlockPos at) {
        if (level.dimension() != net.minecraft.world.level.Level.OVERWORLD) {
            return false;
        }
        AshField field = of(level);
        return field.built() && field.holds(Vec3.atCenterOf(at), AshArena.EDGE + 40);
    }

    // ---------------------------------------------------------------- where

    private static BlockPos choose(ServerLevel world) {
        RandomSource random = RandomSource.create(world.getSeed() ^ 0x5A17F1E1DL);
        BlockPos spawn = world.getSharedSpawnPos(), best = null;
        double turn = random.nextDouble() * Math.PI * 2;
        int least = Integer.MAX_VALUE;
        for (int i = 0; i < TRIES; i++) {
            double a = turn + i * 2.399963, r = NEAREST + (FARTHEST - NEAREST) * ((i * 0.618034) % 1.0);
            BlockPos at = spawn.offset((int) (Math.cos(a) * r), 0, (int) (Math.sin(a) * r));
            int uneven = uneven(world, at);
            if (uneven < least && BuiltVillages.of(world).nearest(at, VILLAGE) == null && (uneven > UNEVEN || empty(world, at))) {
                least = uneven;
                best = at;
                if (uneven <= UNEVEN) {
                    break;
                }
            }
        }
        return best == null ? spawn.offset(NEAREST, 0, 0) : best;
    }

    /** Will nothing else be built there? (asks the generator where its buildings begin; that makes no land) */
    private static boolean empty(ServerLevel world, BlockPos at) {
        AABB field = new AABB(at).inflate(AshArena.EDGE + 6, 400, AshArena.EDGE + 6);
        for (int x = -7; x <= 7; x++) {
            for (int z = -7; z <= 7; z++) {
                var chunk = world.getChunk((at.getX() >> 4) + x, (at.getZ() >> 4) + z, ChunkStatus.STRUCTURE_STARTS);
                for (var start : chunk.getAllStarts().values()) {
                    if (start.isValid() && start.getStructure().step() == GenerationStep.Decoration.SURFACE_STRUCTURES && field.intersects(AABB.of(start.getBoundingBox()))) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** How much the land at {@code at} rises and falls, from the generator alone (no chunk is made); a lot for water. */
    private static int uneven(ServerLevel world, BlockPos at) {
        var generator = world.getChunkSource().getGenerator();
        RandomState state = world.getChunkSource().randomState();
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE, wet = 0;
        for (int i = 0; i < 13; i++) {
            double a = i * 1.0472, r = i == 0 ? 0 : i < 7 ? 22 : 42;
            int x = at.getX() + (int) (Math.cos(a) * r), z = at.getZ() + (int) (Math.sin(a) * r);
            int y = generator.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, world, state);
            low = Math.min(low, y);
            high = Math.max(high, y);
            if (y <= world.getSeaLevel()) {
                wet++;
            }
        }
        var biome = generator.getBiomeSource().getNoiseBiome(QuartPos.fromBlock(at.getX()), QuartPos.fromBlock(high), QuartPos.fromBlock(at.getZ()), state.sampler());
        boolean sea = biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_RIVER);
        return high - low + wet * 12 + (sea ? 200 : 0);
    }

    // ---------------------------------------------------------------- keeping

    private static AshField load(CompoundTag tag) {
        AshField field = new AshField();
        if (tag.contains("Centre")) {
            field.centre = BlockPos.of(tag.getLong("Centre"));
        }
        field.laid = tag.getInt("Laid");
        field.level = tag.getBoolean("Level");
        field.called = tag.getBoolean("Called");
        field.over = tag.getBoolean("Over");
        return field;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        if (centre != null) {
            tag.putLong("Centre", centre.asLong());
        }
        tag.putInt("Laid", laid);
        tag.putBoolean("Level", level);
        tag.putBoolean("Called", called);
        tag.putBoolean("Over", over);
        return tag;
    }
}
