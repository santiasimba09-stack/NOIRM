package com.noirm.world.wild;

import com.mojang.serialization.Codec;
import com.noirm.entity.TrainingDummy;
import com.noirm.registry.NoirmWorldgen;
import com.noirm.workout.Lift;
import com.noirm.workout.LiftEntity;
import com.noirm.world.village.VillageCanvas;
import com.noirm.world.village.VillageResidents;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.phys.Vec3;

/**
 * Places far from any village where the old ones trained ({@code noirm:wild_training}): a waterfall to stand under, a field of boulders with the stones of
 * the strong, a crater where everything weighs more, and the overgrown ground of a master nobody remembers. What they do to whoever trains there:
 * {@link com.noirm.workout.WildPlaces}.
 */
public final class WildTraining extends Structure {
    public static final Codec<WildTraining> CODEC = simpleCodec(WildTraining::new);

    /** What it is, how far it reaches, and how uneven the land may be under it. */
    public enum Kind {
        FALL(17, 9), BOULDERS(21, 9), CRATER(17, 7), OLD_GROUND(14, 4);

        public final int reach;
        final int steep;

        Kind(int reach, int steep) {
            this.reach = reach;
            this.steep = steep;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public WildTraining(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        Kind kind = Kind.values()[context.random().nextInt(Kind.values().length)];
        int x = context.chunkPos().getMiddleBlockX(), z = context.chunkPos().getMiddleBlockZ(), low = Integer.MAX_VALUE, high = Integer.MIN_VALUE, sum = 0, r = kind.reach - 4;
        for (int[] c : new int[][] {{0, 0}, {-r, -r}, {r, -r}, {-r, r}, {r, r}}) {
            int y = context.chunkGenerator().getFirstOccupiedHeight(x + c[0], z + c[1], Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
            if (context.chunkGenerator().getFirstOccupiedHeight(x + c[0], z + c[1], Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState()) > y) {
                return Optional.empty(); // water
            }
            low = Math.min(low, y);
            high = Math.max(high, y);
            sum += y;
        }
        if (high - low > kind.steep || com.noirm.world.lands.LandRoads.near(context.randomState(), x, z, kind.reach + 5)) {
            return Optional.empty();
        }
        BlockPos origin = new BlockPos(x, Math.round(sum / 5f) + 1, z);
        int turn = context.random().nextInt(4);
        return Optional.of(new GenerationStub(origin, pieces -> pieces.addPiece(new Piece(kind, origin, turn))));
    }

    @Override
    public StructureType<?> type() {
        return NoirmWorldgen.WILD_TRAINING.get();
    }

    /** Draws it, one chunk at a time. */
    public static final class Piece extends StructurePiece {
        public final Kind kind;
        public final BlockPos origin;
        private final int turn;

        Piece(Kind kind, BlockPos origin, int turn) {
            super(NoirmWorldgen.WILD_TRAINING_PIECE.get(), 0, new BoundingBox(origin.getX() - kind.reach, origin.getY() - 10, origin.getZ() - kind.reach,
                    origin.getX() + kind.reach, origin.getY() + 26, origin.getZ() + kind.reach));
            this.kind = kind;
            this.origin = origin;
            this.turn = turn;
        }

        public Piece(CompoundTag tag) {
            super(NoirmWorldgen.WILD_TRAINING_PIECE.get(), tag);
            this.kind = Kind.values()[Math.floorMod(tag.getInt("What"), Kind.values().length)];
            this.origin = new BlockPos(tag.getInt("OX"), tag.getInt("OY"), tag.getInt("OZ"));
            this.turn = tag.getInt("Turn");
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putInt("What", kind.ordinal());
            tag.putInt("OX", origin.getX());
            tag.putInt("OY", origin.getY());
            tag.putInt("OZ", origin.getZ());
            tag.putInt("Turn", turn);
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos pivot) {
            draw(kind, new VillageCanvas(level, box, origin, Rotation.values()[turn]));
        }
    }

    // ================================================================ drawing: x, z from the middle, y 0 the first block of air

    /** The first block of air over the land there, whatever grows on it. */
    public static BlockPos ground(net.minecraft.world.level.LevelReader level, BlockPos at) {
        BlockPos p = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
        while (p.getY() > level.getMinBuildHeight() && (level.getBlockState(p.below()).is(net.minecraft.tags.BlockTags.LOGS) || level.getBlockState(p.below()).isAir() || level.getBlockState(p.below()).is(net.minecraft.tags.BlockTags.LEAVES))) {
            p = p.below();
        }
        return p;
    }

    public static void draw(Kind kind, VillageCanvas c) {
        switch (kind) {
            case FALL -> fall(c);
            case BOULDERS -> boulders(c);
            case CRATER -> crater(c);
            case OLD_GROUND -> oldGround(c);
        }
    }

    /** A number from 0 to 1 that is always the same for this place and these three. */
    private static double dice(VillageCanvas c, int x, int y, int z) {
        long h = c.origin.asLong() * 31 + x * 73428767L ^ y * 912931L ^ z * 42317861L;
        h = (h ^ h >>> 33) * 0xff51afd7ed558ccdL;
        h = (h ^ h >>> 33) * 0xc4ceb9fe1a85ec53L;
        return ((h ^ h >>> 33) >>> 11) / (double) (1L << 53);
    }

    /** The same, soft from place to place (blobs about four blocks wide). */
    private static double soft(VillageCanvas c, double x, double z, int salt) {
        int x0 = (int) Math.floor(x / 4), z0 = (int) Math.floor(z / 4);
        double fx = x / 4 - x0, fz = z / 4 - z0;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double a = dice(c, x0, salt, z0), b = dice(c, x0 + 1, salt, z0), d = dice(c, x0, salt, z0 + 1), e = dice(c, x0 + 1, salt, z0 + 1);
        return (a * (1 - fx) + b * fx) * (1 - fz) + (d * (1 - fx) + e * fx) * fz;
    }

    private static Block rock(VillageCanvas c, int x, int y, int z) {
        double d = dice(c, x, y, z);
        return d < 0.52 ? Blocks.STONE : d < 0.74 ? Blocks.ANDESITE : d < 0.9 ? Blocks.COBBLESTONE : Blocks.MOSSY_COBBLESTONE;
    }

    private static final BlockState FALLING = Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 8);

    /** Clears the air over a column, and puts ground under it down to the land. */
    private static void bed(VillageCanvas c, int x, int z, int floor, Block top, Block under, int air) {
        for (int y = floor + 1; y <= air; y++) {
            c.set(x, y, z, Blocks.AIR);
        }
        c.set(x, floor, z, top);
        for (int y = floor - 1; y >= -10 && c.inside(x, y, z); y--) {
            BlockState s = c.get(x, y, z);
            if (y < floor - 2 && !s.isAir() && s.getFluidState().isEmpty()) {
                break;
            }
            c.set(x, y, z, under);
        }
    }

    /** A horseshoe of rock seventeen high, water over its lip onto a flat stone in the pool. */
    private static void fall(VillageCanvas c) {
        for (int x = -17; x <= 17; x++) {
            for (int z = -17; z <= 17; z++) {
                double far = Math.sqrt(x * x * 0.8 + z * z), edge = far + 3 * soft(c, x, z, 1);
                if (edge > 16.5) {
                    continue;
                }
                double pool = Math.sqrt(x * x + (z + 1.5) * (z + 1.5)) + soft(c, x * 2, z * 2, 2);
                // the wall stands behind and curls round the sides
                double wall = (-z - 5.2) * 1.0 + Math.max(0, Math.abs(x) - 6.5) * 0.95 - Math.max(0, z + 1) * 1.6 + 1.6 * (soft(c, x, z, 3) - 0.5);
                if (wall > 0 && z < 6) {
                    double out = Math.max(0, edge - 12.5);
                    int top = (int) Math.round(Math.min(17, 6 + wall * 4.6) - out * 3.2 + 1.6 * soft(c, x * 1.7, z * 1.7, 4));
                    boolean stream = Math.abs(x) <= 1 && z < -5;
                    if (stream) {
                        top = Math.max(16, top);
                    }
                    for (int y = -6; y <= Math.max(0, top); y++) {
                        c.set(x, y, z, rock(c, x, y, z));
                    }
                    if (stream && z >= -13) { // the stream on top, and over the lip
                        c.set(x, top, z, Blocks.WATER);
                        for (int y = top + 1; y <= top + 3; y++) {
                            c.set(x, y, z, Blocks.AIR);
                        }
                    } else if (top > 1) {
                        c.set(x, top, z, dice(c, x, 90, z) < 0.7 ? Blocks.GRASS_BLOCK : Blocks.MOSS_BLOCK);
                        if (dice(c, x, 91, z) < 0.22) {
                            c.set(x, top + 1, z, dice(c, x, 92, z) < 0.5 ? Blocks.FERN : Blocks.MOSS_CARPET);
                        }
                    }
                } else if (pool < 6.4) {
                    boolean deep = pool < 5.2;
                    bed(c, x, z, deep ? -3 : -2, dice(c, x, 3, z) < 0.5 ? Blocks.GRAVEL : Blocks.CLAY, Blocks.STONE, 20);
                    for (int y = deep ? -2 : -1; y <= -1; y++) {
                        c.set(x, y, z, Blocks.WATER);
                    }
                } else {
                    double d = dice(c, x, 5, z);
                    bed(c, x, z, -1, pool < 8 ? d < 0.5 ? Blocks.GRAVEL : Blocks.MOSSY_COBBLESTONE : d < 0.2 ? Blocks.MOSS_BLOCK : Blocks.GRASS_BLOCK, Blocks.DIRT, 20);
                }
            }
        }
        // the lip hangs over the pool; the water falls clear of the wall
        for (int x = -2; x <= 2; x++) {
            for (int z = -6; z <= -4; z++) {
                boolean stream = Math.abs(x) <= 1;
                for (int y = 13; y <= 16; y++) {
                    c.set(x, y, z, y == 16 && stream ? Blocks.WATER : y > 14 || z < -4 ? rock(c, x, y, z) : Blocks.AIR);
                }
                if (!stream) {
                    c.set(x, 17, z, Blocks.MOSSY_COBBLESTONE);
                }
            }
            if (Math.abs(x) <= 1) {
                c.set(x, 15, -3, Blocks.AIR);
                for (int y = 0; y <= 16; y++) {
                    c.set(x, y, -3, FALLING);
                }
                // the stone they stand on, a hand over the water
                for (int z = -4; z <= -2; z++) {
                    for (int y = -3; y <= -1; y++) {
                        c.set(x, y, z, Blocks.SMOOTH_STONE);
                    }
                }
            }
        }
        for (int[] at : new int[][] {{0, 1}, {-1, 3}, {1, 5}}) { // stepping stones
            c.set(at[0], -2, at[1], Blocks.STONE);
            c.set(at[0], -1, at[1], Blocks.STONE);
        }
        sign(c, 4, 7, 6);
    }

    /** Round rocks from a fist to a house, and five stones on plinths with the names of who lifted them. */
    private static void boulders(VillageCanvas c) {
        for (int x = -21; x <= 21; x++) {
            for (int z = -21; z <= 21; z++) {
                double far = Math.sqrt(x * x + z * z) + 3 * soft(c, x, z, 1);
                if (far < 8) {
                    double d = dice(c, x, 2, z);
                    bed(c, x, z, -1, d < 0.45 ? Blocks.GRAVEL : d < 0.8 ? Blocks.COARSE_DIRT : Blocks.ANDESITE, Blocks.STONE, 12);
                } else if (far < 20 && c.inside(x, 0, z)) {
                    int y = surface(c, x, z);
                    if (dice(c, x, 2, z) < 0.4 && !c.get(x, y, z).isAir()) {
                        c.set(x, y, z, dice(c, x, 3, z) < 0.5 ? Blocks.COARSE_DIRT : Blocks.GRAVEL);
                    }
                }
            }
        }
        for (int i = 0; i < 26; i++) {
            double a = i * 2.39996, far = 10.5 + 8.0 * dice(c, i, 40, 0);
            double size = i % 9 == 0 ? 3.6 : i % 4 == 0 ? 2.4 : 0.9 + 0.8 * dice(c, i, 41, 0);
            if (far + size > 20) {
                far = 20 - size;
            }
            boulder(c, Math.cos(a) * far, Math.sin(a) * far, size, i);
        }
        float[] kilos = {60, 180, 500, 1500, 5000};
        for (int i = 0; i < 5; i++) {
            double a = Math.PI * (0.15 + 0.175 * i) + Math.PI;
            int x = (int) Math.round(Math.cos(a) * 5.5), z = (int) Math.round(Math.sin(a) * 5.5);
            c.set(x, -1, z, Blocks.POLISHED_ANDESITE);
            stone(c, x, z, "stone", kilos[i], true);
            int sx = (int) Math.round(Math.cos(a) * 3.6), sz = (int) Math.round(Math.sin(a) * 3.6);
            sign(c, sx, sz, 0);
        }
    }

    private static int surface(VillageCanvas c, int x, int z) {
        for (int y = 12; y > -10; y--) {
            BlockState s = c.get(x, y, z);
            if (!s.isAir() && s.getFluidState().isEmpty() && !s.canBeReplaced()) {
                return y;
            }
        }
        return -10;
    }

    private static void boulder(VillageCanvas c, double mx, double mz, double size, int salt) {
        int r = (int) Math.ceil(size) + 1, cx = (int) Math.round(mx), cz = (int) Math.round(mz);
        // the same height in every chunk that draws a part of it
        double up = size * 0.45 + 1.5 * soft(c, mx, mz, 9) - 1;
        for (int x = cx - r; x <= cx + r; x++) {
            for (int z = cz - r; z <= cz + r; z++) {
                for (int y = (int) (up - r); y <= up + r; y++) {
                    double d = Math.sqrt((x - mx) * (x - mx) + (y - up) * (y - up) * 1.35 + (z - mz) * (z - mz)) + 0.5 * dice(c, x + salt, y, z) - 0.2;
                    if (d <= size) {
                        c.set(x, y, z, y > up + size * 0.45 && dice(c, x, y + 77, z) < 0.35 ? Blocks.MOSS_BLOCK : rock(c, x, y, z));
                    }
                }
            }
        }
    }

    /** A bowl of dark glass-hard rock. Pebbles don't bounce here. */
    private static void crater(VillageCanvas c) {
        for (int x = -17; x <= 17; x++) {
            for (int z = -17; z <= 17; z++) {
                double far = Math.sqrt(x * x + z * z) + 2.4 * soft(c, x, z, 1);
                if (far > 17.5) {
                    continue;
                }
                double d = dice(c, x, 2, z);
                if (far > 13.5) { // the rim
                    int y = (int) Math.round((17.5 - far) * 0.8 - 0.6);
                    for (int k = -4; k <= y; k++) {
                        c.set(x, k, z, d < 0.5 ? Blocks.TUFF : Blocks.COBBLED_DEEPSLATE);
                    }
                    continue;
                }
                int floor = -1 - (int) Math.round(5.5 * (1 - Math.pow(far / 13.5, 2)));
                bed(c, x, z, floor, far < 3 ? d < 0.25 ? Blocks.CRYING_OBSIDIAN : Blocks.OBSIDIAN : d < 0.12 ? Blocks.MAGMA_BLOCK : d < 0.5 ? Blocks.COBBLED_DEEPSLATE : d < 0.8 ? Blocks.BLACKSTONE : Blocks.TUFF,
                        Blocks.DEEPSLATE, 14);
                // cracks that run outward
                double a = Math.atan2(z, x) * 7 / (2 * Math.PI) + 0.35 * soft(c, x * 2, z * 2, 6);
                if (Math.abs(a - Math.rint(a)) < 0.35 / Math.max(2, far) && far > 2) {
                    c.set(x, floor, z, Blocks.BLACK_CONCRETE_POWDER);
                }
            }
        }
        stone(c, 5, 2, "boulder", 900, true);
        stone(c, -4, 4, "stone", 220, true);
        stone(c, 2, -6, "stone", 70, true);
        sign(c, 0, 15, 8);
    }

    /** Posts gone green, a hut without a roof, and a grave. */
    private static void oldGround(VillageCanvas c) {
        for (int x = -14; x <= 14; x++) {
            for (int z = -14; z <= 14; z++) {
                double far = Math.max(Math.abs(x), Math.abs(z)) + 2.5 * soft(c, x, z, 1);
                if (far > 13) {
                    continue;
                }
                double d = dice(c, x, 2, z);
                bed(c, x, z, -1, d < 0.42 ? Blocks.GRASS_BLOCK : d < 0.62 ? Blocks.COARSE_DIRT : d < 0.8 ? Blocks.MOSS_BLOCK : Blocks.PODZOL, Blocks.DIRT, 12);
                if (dice(c, x, 4, z) < 0.13 && far > 5) {
                    c.set(x, 0, z, dice(c, x, 5, z) < 0.6 ? Blocks.GRASS : Blocks.FERN);
                }
                if (far > 11 && dice(c, x, 6, z) < 0.45) { // what is left of the fence
                    c.set(x, 0, z, Blocks.SPRUCE_FENCE);
                }
            }
        }
        // the hut
        for (int x = -11; x <= -5; x++) {
            for (int z = -11; z <= -6; z++) {
                c.set(x, -1, z, Blocks.SPRUCE_PLANKS);
                boolean wall = x == -11 || x == -5 || z == -11 || z == -6;
                boolean door = x == -8 && z == -6, corner = (x == -11 || x == -5) && (z == -11 || z == -6);
                int high = corner ? 3 : wall && !door ? (int) (dice(c, x, 11, z) * 3.6) : 0;
                for (int y = 0; y < high; y++) {
                    c.set(x, y, z, corner ? Blocks.STRIPPED_SPRUCE_LOG : dice(c, x, y + 20, z) < 0.3 ? Blocks.MOSSY_COBBLESTONE : Blocks.SPRUCE_PLANKS);
                }
            }
        }
        c.set(-10, 0, -10, Blocks.HAY_BLOCK);
        c.set(-9, 0, -10, Blocks.HAY_BLOCK);
        BlockPos chest = c.world(-6, 0, -10);
        if (c.clip.isInside(chest)) {
            c.set(-6, 0, -10, Blocks.CHEST);
            net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity.setLootTable(c.level, RandomSource.create(chest.asLong()), chest, com.noirm.Noirm.id("chests/old_ground"));
        }
        // the grave of whoever trained here
        c.set(8, 0, -9, Blocks.MOSSY_STONE_BRICK_WALL);
        c.set(8, 1, -9, Blocks.STONE_BRICK_SLAB);
        c.set(7, -1, -8, Blocks.ROOTED_DIRT);
        c.set(8, -1, -8, Blocks.ROOTED_DIRT);
        c.set(8, 0, -7, Blocks.POPPY);
        sign(c, 9, -8, 0);
        dummy(c, 0, 0, TrainingDummy.Stuff.MAN);
        dummy(c, 5, 1, TrainingDummy.Stuff.WOOD);
        dummy(c, 5, 5, TrainingDummy.Stuff.STONE);
        dummy(c, 0, -10, TrainingDummy.Stuff.TARGET);
        dummy(c, -5, 4, TrainingDummy.Stuff.LOG);
        stone(c, -9, 1, "stone", 45, true);
        stone(c, -9, 4, "stone", 110, true);
        stone(c, -8, 7, "lock", 24, true);
    }

    private static void sign(VillageCanvas c, int x, int z, int turn) {
        c.set(x, 0, z, Blocks.SPRUCE_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, turn));
    }

    private static void stone(VillageCanvas c, int x, int z, String kind, float kilos, boolean named) {
        BlockPos at = c.world(x, 0, z);
        if (!c.clip.isInside(at)) {
            return;
        }
        int y = 0;
        while (y > -9 && c.get(x, y - 1, z).isAir()) {
            y--;
        }
        LiftEntity e = LiftEntity.make(c.level.getLevel(), Lift.get(kind), kilos, new Vec3(at.getX() + 0.5, at.getY() + y, at.getZ() + 0.5), (float) (360 * dice(c, x, 60, z))).stays();
        if (named) {
            e.addTag(com.noirm.workout.WildPlaces.NAMED);
        }
        c.level.addFreshEntity(e);
    }

    private static void dummy(VillageCanvas c, int x, int z, TrainingDummy.Stuff stuff) {
        BlockPos at = c.world(x, 0, z);
        if (c.clip.isInside(at)) {
            TrainingDummy d = VillageResidents.dummy(c.level, at, stuff);
            if (d != null) {
                float yaw = Direction.SOUTH.toYRot() + 90f * c.rotation.ordinal();
                d.moveTo(d.getX(), d.getY(), d.getZ(), yaw, 0f);
                d.yBodyRot = d.yBodyRotO = d.yHeadRot = d.yHeadRotO = yaw;
            }
        }
    }
}
