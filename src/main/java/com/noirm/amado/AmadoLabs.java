package com.noirm.amado;

import com.noirm.Noirm;
import com.noirm.dna.DnaRegistry;
import com.noirm.dna.Samples;
import com.noirm.entity.MasterNinja;
import com.noirm.master.Apprentices;
import com.noirm.master.MasterRoaming;
import com.noirm.master.MasterWorld;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EndRodBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Amado's hidden labs (docs/WAVE_GENETICS.md, G2): the science path, where Orochimaru's hideouts are the occult one.
 * A large two-floor bunker under a ruined weather station. Built in code (like the snake hideouts), so
 * {@code /noirm amado lab} can build one anywhere and the tests can check every room.
 * <p><b>Surface:</b> a cracked concrete hut with a radio mast and a dish, rusted barrels and a fence; inside, an iron
 * hatch and a ladder down {@link #DEPTH} blocks.
 * <p><b>Upper floor</b> (white, clean, cold light): the airlock (decontamination lights, an iris scanner), the cryo hall
 * (two rows of frosted pods with sleeping subjects, Akebi's pod at the end), the surgery theatre (the table, the lamps,
 * instrument trays, monitors, a viewing gallery), the workshop (prosthetic racks, benches, the parts chest), Amado's
 * office (desk, his journal, the archive) and the staff quarters. A stairwell goes down {@link #LOWER} blocks.
 * <p><b>Lower floor:</b> the hub (the Kara intel table), the clone vats (tall tanks, the spare body), the server room
 * (racks, a cold floor, the data chest), the Kāma chamber (obsidian, a containment ring, the core), the generator
 * (a copper reactor), the specimen freezer (sample chests) and the test arena (targets, scorched floor).
 */
public final class AmadoLabs {
    public static final String HOME = "amado_lab";
    /** Upper floor depth below the surface; the lower floor is {@link #LOWER} further down. */
    public static final int DEPTH = 12, LOWER = 9, ROOM_HEIGHT = 5;
    public static final int MIN_X = -30, MAX_X = 32, MIN_Z = -32, MAX_Z = 28;
    public static final ResourceKey<Structure> KEY = ResourceKey.create(Registries.STRUCTURE, Noirm.id("amado_lab"));
    public static final TagKey<Structure> TAG = TagKey.create(Registries.STRUCTURE, Noirm.id("amado_labs"));
    /** The DNA in his freezer (anything a scientist would want). */
    public static final List<String> SAMPLE_CLANS = List.of("uchiha", "hyuga", "uzumaki", "kaguya", "hozuki", "yuki", "senju",
            "aburame", "akimichi", "nara", "inuzuka", "yamanaka");

    /** A room: its floor (0 upper, 1 lower) and its {x0, z0, x1, z1} relative to the surface centre. */
    public record Room(String id, int level, int x0, int z0, int x1, int z1, boolean named) {
        public int cx() {
            return (x0 + x1) / 2;
        }

        public int cz() {
            return (z0 + z1) / 2;
        }
    }

    /** Every room and corridor, in build order. Named rooms can be visited with {@code /noirm amado room <id>}. */
    public static final List<Room> ROOMS = List.of(
            // ---- upper floor
            new Room("airlock", 0, -3, -3, 3, 3, true),
            new Room("u_north", 0, -1, -12, 1, -4, false),
            new Room("cryo", 0, -15, -30, 15, -13, true),
            new Room("u_east", 0, 4, -1, 10, 1, false),
            new Room("surgery", 0, 11, -10, 27, 10, true),
            new Room("u_west", 0, -10, -1, -4, 1, false),
            new Room("workshop", 0, -27, -10, -11, 10, true),
            new Room("u_south", 0, -1, 4, 1, 10, false),
            new Room("office", 0, -9, 11, 9, 22, true),
            new Room("u_quarters_hall", 0, -13, 15, -10, 17, false),
            new Room("quarters", 0, -27, 12, -14, 25, true),
            new Room("u_stair_hall", 0, 10, 15, 14, 17, false),
            new Room("stairs", 0, 15, 12, 21, 25, true),
            // ---- lower floor
            new Room("l_stair_foot", 1, 15, 12, 21, 25, false),
            new Room("l_south", 1, 2, 22, 14, 24, false),
            new Room("l_spine", 1, -1, 6, 1, 24, false),
            new Room("hub", 1, -5, -5, 5, 5, true),
            new Room("l_north", 1, -1, -12, 1, -6, false),
            new Room("vats", 1, -16, -30, 16, -13, true),
            new Room("l_east", 1, 6, -1, 10, 1, false),
            new Room("servers", 1, 11, -10, 25, 10, true),
            new Room("l_arena_hall", 1, 18, -13, 20, -11, false),
            new Room("arena", 1, 17, -30, 30, -14, true),
            new Room("l_west", 1, -10, -1, -6, 1, false),
            new Room("kama", 1, -26, -10, -11, 10, true),
            new Room("l_gen_hall", 1, -5, 17, -2, 19, false),
            new Room("generator", 1, -21, 12, -6, 26, true),
            new Room("l_freezer_hall", 1, 2, 12, 3, 14, false),
            new Room("freezer", 1, 4, 8, 12, 18, true));

    private AmadoLabs() {}

    public static BoundingBox box(BlockPos origin) {
        return new BoundingBox(origin.getX() + MIN_X, lowerFloor(origin) - 5, origin.getZ() + MIN_Z,
                origin.getX() + MAX_X, origin.getY() + 14, origin.getZ() + MAX_Z);
    }

    public static int upperFloor(BlockPos origin) {
        return origin.getY() - DEPTH;
    }

    public static int lowerFloor(BlockPos origin) {
        return upperFloor(origin) - LOWER;
    }

    public static Room room(String id) {
        for (Room r : ROOMS) {
            if (r.id().equals(id)) {
                return r;
            }
        }
        return null;
    }

    /** Where to stand in a room (its middle, on its floor). */
    public static BlockPos spot(BlockPos origin, Room r) {
        return new BlockPos(origin.getX() + r.cx(), r.level() == 0 ? upperFloor(origin) : lowerFloor(origin), origin.getZ() + r.cz());
    }

    /** Where Amado stands: behind his desk. */
    public static BlockPos desk(BlockPos origin) {
        return new BlockPos(origin.getX(), upperFloor(origin), origin.getZ() + 19);
    }

    // ================================================================ the builder

    /** A writer clipped to one chunk's box (or none, for a command build). */
    private record W(WorldGenLevel level, BoundingBox clip, int ox, int oz) {
        boolean in(BlockPos p) {
            return clip == null || clip.isInside(p);
        }

        void set(int x, int y, int z, BlockState s) {
            BlockPos p = new BlockPos(ox + x, y, oz + z);
            if (in(p)) {
                level.setBlock(p, s, 2);
            }
        }

        void set(int x, int y, int z, Block b) {
            set(x, y, z, b.defaultBlockState());
            BlockPos p = new BlockPos(ox + x, y, oz + z);
            if (b == Blocks.BARREL && in(p)) {
                // A plain barrel (his own crates are filled by barrel()/chest()): reagents, parts, rations.
                com.noirm.world.village.VillageLoot.stock(level, p, com.noirm.world.village.VillageLoot.LAB);
            }
        }

        void fill(int x0, int y0, int z0, int x1, int y1, int z1, BlockState s) {
            for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) {
                for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++) {
                    for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) {
                        set(x, y, z, s);
                    }
                }
            }
        }

        void fill(int x0, int y0, int z0, int x1, int y1, int z1, Block b) {
            fill(x0, y0, z0, x1, y1, z1, b.defaultBlockState());
        }

        /** A chest facing {@code facing}, filled by {@code filler} if this chunk holds it. */
        void chest(int x, int y, int z, Direction facing, java.util.function.Consumer<Container> filler) {
            BlockPos p = new BlockPos(ox + x, y, oz + z);
            set(x, y, z, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing));
            if (in(p) && level.getBlockEntity(p) instanceof Container c) {
                filler.accept(c);
            }
        }

        void barrel(int x, int y, int z, java.util.function.Consumer<Container> filler) {
            BlockPos p = new BlockPos(ox + x, y, oz + z);
            set(x, y, z, Blocks.BARREL.defaultBlockState());
            if (in(p) && level.getBlockEntity(p) instanceof Container c) {
                filler.accept(c);
            }
        }

        void lectern(int x, int y, int z, Direction facing, ItemStack book) {
            BlockPos p = new BlockPos(ox + x, y, oz + z);
            set(x, y, z, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, facing).setValue(LecternBlock.HAS_BOOK, true));
            if (in(p) && level.getBlockEntity(p) instanceof LecternBlockEntity lectern) {
                lectern.setBook(book);
            }
        }
    }

    /** A written book whose pages are translation keys (so it reads in the player's language). */
    public static ItemStack book(String key, int pages) {
        ItemStack stack = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag tag = stack.getOrCreateTag();
        tag.putString("title", "Amado");
        tag.putString("author", "Amado");
        ListTag list = new ListTag();
        for (int i = 1; i <= pages; i++) {
            list.add(StringTag.valueOf(Component.Serializer.toJson(Component.translatable(key + "." + i))));
        }
        tag.put("pages", list);
        tag.putBoolean("resolved", false);
        stack.setHoverName(Component.translatable(key + ".title"));
        return stack;
    }

    /** Builds the lab whose surface centre is {@code origin} (clipped to {@code clip}; null = everything). */
    public static void build(WorldGenLevel level, BoundingBox clip, BlockPos origin, long seed) {
        W w = new W(level, clip, origin.getX(), origin.getZ());
        RandomSource random = RandomSource.create(seed);
        int up = upperFloor(origin), low = lowerFloor(origin), surface = origin.getY();
        long now = level.getLevel().getGameTime();
        BlockState wall = Blocks.WHITE_CONCRETE.defaultBlockState();
        BlockState trim = Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState();
        BlockState floor = Blocks.SMOOTH_QUARTZ.defaultBlockState();
        BlockState ceil = Blocks.SMOOTH_STONE.defaultBlockState();
        BlockState light = Blocks.SEA_LANTERN.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();
        // shells first (so neighbouring rooms join), then the air, floors, trim and ceiling lights
        for (Room r : ROOMS) {
            if (stairwell(r)) {
                continue;
            }
            int fy = r.level() == 0 ? up : low;
            int top = fy + ROOM_HEIGHT;
            w.fill(r.x0() - 1, fy - 1, r.z0() - 1, r.x1() + 1, top, r.z1() + 1, Blocks.STONE_BRICKS.defaultBlockState());
            w.fill(r.x0() - 1, fy, r.z0() - 1, r.x1() + 1, top - 1, r.z1() + 1, wall);
        }
        for (Room r : ROOMS) {
            if (stairwell(r)) {
                continue;
            }
            int fy = r.level() == 0 ? up : low;
            int top = fy + ROOM_HEIGHT;
            w.fill(r.x0(), fy, r.z0(), r.x1(), top - 1, r.z1(), air);
            w.fill(r.x0(), fy - 1, r.z0(), r.x1(), fy - 1, r.z1(), floor);
            w.fill(r.x0(), top, r.z0(), r.x1(), top, r.z1(), ceil);
            if (r.named()) {
                // a grey stripe round the floor's edge and lights in the ceiling every four blocks
                for (int x = r.x0(); x <= r.x1(); x++) {
                    w.set(x, fy - 1, r.z0(), trim);
                    w.set(x, fy - 1, r.z1(), trim);
                }
                for (int z = r.z0(); z <= r.z1(); z++) {
                    w.set(r.x0(), fy - 1, z, trim);
                    w.set(r.x1(), fy - 1, z, trim);
                }
            }
            for (int x = r.x0() + 1; x < r.x1(); x += 4) {
                for (int z = r.z0() + 1; z < r.z1(); z += 4) {
                    w.set(x, top, z, light);
                }
            }
            if (r.x1() - r.x0() <= 2 || r.z1() - r.z0() <= 2) {
                w.set(r.cx(), top, r.cz(), light); // corridors: one light in the middle at least
            }
        }
        surface(w, random, surface, up);
        airlock(w, up);
        cryo(w, random, up);
        surgery(w, random, up);
        workshop(w, random, up, now);
        office(w, random, up, now);
        quarters(w, random, up);
        stairs(w, up, low);
        hub(w, random, low, now);
        vats(w, random, low);
        servers(w, random, low, now);
        arena(w, random, low);
        kama(w, random, low);
        generator(w, random, low);
        freezer(w, random, low, now);
    }

    private static boolean stairwell(Room r) {
        return r.id().equals("stairs") || r.id().equals("l_stair_foot");
    }

    // ---------------------------------------------------------------- surface: a ruined weather station

    private static void surface(W w, RandomSource random, int surface, int up) {
        int fy = surface;
        // the hut: 7x7, cracked concrete, half a roof
        w.fill(-3, fy - 1, -3, 3, fy - 1, 3, Blocks.GRAY_CONCRETE);
        for (int y = fy; y <= fy + 3; y++) {
            for (int i = -3; i <= 3; i++) {
                for (int[] p : new int[][]{{i, -3}, {i, 3}, {-3, i}, {3, i}}) {
                    BlockState s = random.nextFloat() < 0.15f ? Blocks.CRACKED_STONE_BRICKS.defaultBlockState()
                            : random.nextFloat() < 0.2f ? Blocks.ANDESITE.defaultBlockState() : Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState();
                    w.set(p[0], y, p[1], s);
                }
            }
        }
        w.fill(-2, fy, -2, 2, fy + 3, 2, Blocks.AIR);
        w.fill(-2, fy, 3, -1, fy + 1, 3, Blocks.AIR); // the doorway
        w.fill(-3, fy + 4, -3, 3, fy + 4, 0, Blocks.SMOOTH_STONE_SLAB);
        w.set(2, fy + 1, -3, Blocks.GLASS);
        w.set(-3, fy + 1, 0, Blocks.GLASS);
        // inside: a broken console and the hatch
        w.set(2, fy, -2, Blocks.OBSERVER.defaultBlockState().setValue(ObserverBlock.FACING, Direction.SOUTH));
        w.set(1, fy, -2, Blocks.LIGHT_GRAY_CONCRETE);
        w.set(1, fy + 1, -2, Blocks.LEVER.defaultBlockState().setValue(net.minecraft.world.level.block.LeverBlock.FACE,
                net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
        w.set(-2, fy, -2, Blocks.BARREL);
        w.set(-2, fy, 1, Blocks.COBWEB);
        // the mast: a lattice of bars with a rod on top, and a dish on the roof
        for (int y = fy + 5; y <= fy + 12; y++) {
            w.set(3, y, 3, Blocks.IRON_BARS);
        }
        w.fill(3, fy, 3, 3, fy + 4, 3, Blocks.IRON_BARS);
        w.set(3, fy + 13, 3, Blocks.LIGHTNING_ROD);
        w.set(-2, fy + 5, -2, Blocks.SMOOTH_STONE);
        w.set(-2, fy + 6, -2, Blocks.SMOOTH_STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
        w.set(-1, fy + 6, -2, Blocks.SMOOTH_STONE_SLAB);
        w.set(-3, fy + 6, -2, Blocks.SMOOTH_STONE_SLAB);
        w.set(-2, fy + 6, -1, Blocks.SMOOTH_STONE_SLAB);
        w.set(-2, fy + 6, -3, Blocks.SMOOTH_STONE_SLAB);
        // rusty barrels and a broken fence outside
        w.set(5, fy, 1, Blocks.BARREL);
        w.set(5, fy, 2, Blocks.WAXED_EXPOSED_COPPER);
        w.set(-5, fy, -1, Blocks.WAXED_WEATHERED_COPPER);
        for (int i = -6; i <= 6; i += 2) {
            if (random.nextFloat() < 0.6f) {
                w.set(i, fy, 6, Blocks.IRON_BARS);
            }
        }
        // the shaft: an iron hatch, a ladder down to the airlock
        for (int y = up; y < fy; y++) {
            w.set(0, y, 0, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.SOUTH));
            w.set(0, y, -1, Blocks.STONE_BRICKS);
            if (y >= up + ROOM_HEIGHT) {
                w.set(1, y, 0, Blocks.STONE_BRICKS);
                w.set(-1, y, 0, Blocks.STONE_BRICKS);
                w.set(0, y, 1, Blocks.STONE_BRICKS);
            }
        }
        w.set(0, fy - 1, 0, Blocks.IRON_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.HALF, Half.TOP));
    }

    // ---------------------------------------------------------------- upper floor

    private static void airlock(W w, int fy) {
        // decontamination lights down both walls, an iris scanner by the inner gate, warning stripes at the threshold
        for (int z = -2; z <= 2; z += 2) {
            w.set(-3, fy + 2, z, Blocks.END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, Direction.EAST));
            w.set(3, fy + 2, z, Blocks.END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, Direction.WEST));
        }
        w.set(2, fy + 1, -3, Blocks.OBSERVER.defaultBlockState().setValue(ObserverBlock.FACING, Direction.SOUTH)); // the iris scanner
        w.set(2, fy + 2, -3, Blocks.LIGHT_BLUE_STAINED_GLASS);
        for (int x = -1; x <= 1; x++) {
            w.set(x, fy - 1, -3, (x & 1) == 0 ? Blocks.YELLOW_CONCRETE : Blocks.BLACK_CONCRETE);
            w.set(x, fy - 1, 3, (x & 1) == 0 ? Blocks.YELLOW_CONCRETE : Blocks.BLACK_CONCRETE);
            w.set(-3, fy - 1, x, (x & 1) == 0 ? Blocks.YELLOW_CONCRETE : Blocks.BLACK_CONCRETE);
            w.set(3, fy - 1, x, (x & 1) == 0 ? Blocks.YELLOW_CONCRETE : Blocks.BLACK_CONCRETE);
        }
        w.set(-2, fy, 2, Blocks.CAULDRON); // the wash basin
        w.set(-2, fy, -2, Blocks.LIGHT_GRAY_CONCRETE);
        w.set(-2, fy + 1, -2, Blocks.END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, Direction.UP));
    }

    private static void cryo(W w, RandomSource random, int fy) {
        // two rows of pods along the long walls, frosted glass fronts, a sleeper in each
        for (int x : new int[]{-13, -9, -5, 5, 9, 13}) { // (the middle stays clear: the corridor comes in there)
            pod(w, random, fy, x, -29, Direction.SOUTH, false);
            pod(w, random, fy, x, -15, Direction.NORTH, x == 13);
        }
        // frost on the floor down the middle, and the control desk
        for (int x = -14; x <= 14; x++) {
            for (int z = -24; z <= -20; z++) {
                if (random.nextFloat() < 0.35f) {
                    w.set(x, fy, z, Blocks.SNOW);
                }
            }
        }
        w.fill(-2, fy, -22, 2, fy, -22, Blocks.LIGHT_GRAY_CONCRETE);
        w.set(-1, fy + 1, -22, Blocks.OBSERVER.defaultBlockState().setValue(ObserverBlock.FACING, Direction.SOUTH));
        w.set(1, fy + 1, -22, Blocks.BLACK_STAINED_GLASS);
        w.set(0, fy + 1, -22, Blocks.COMPARATOR);
        w.fill(-15, fy - 1, -22, -15, fy - 1, -21, Blocks.BLUE_ICE);
        w.fill(15, fy - 1, -22, 15, fy - 1, -21, Blocks.BLUE_ICE);
    }

    /** One cryo pod: a white casing, a frosted window, ice above and below, a sleeper's head behind the glass. */
    private static void pod(W w, RandomSource random, int fy, int x, int z, Direction front, boolean akebi) {
        int back = front == Direction.SOUTH ? -1 : 1;
        w.fill(x - 1, fy, z, x + 1, fy + 3, z, Blocks.WHITE_CONCRETE);
        w.fill(x - 1, fy, z + back, x + 1, fy + 3, z + back, Blocks.WHITE_CONCRETE);
        w.set(x, fy, z, Blocks.PACKED_ICE);
        w.set(x, fy + 3, z, Blocks.PACKED_ICE);
        w.set(x, fy + 1, z, Blocks.WHITE_CONCRETE);
        boolean empty = !akebi && random.nextFloat() < 0.25f;
        w.set(x, fy + 2, z, empty ? Blocks.AIR.defaultBlockState()
                : akebi ? Blocks.PLAYER_HEAD.defaultBlockState() : Blocks.SKELETON_SKULL.defaultBlockState());
        int fz = z - back;
        BlockState glass = akebi ? Blocks.PINK_STAINED_GLASS.defaultBlockState() : Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState();
        w.set(x, fy + 1, fz, glass);
        w.set(x, fy + 2, fz, glass);
        w.set(x - 1, fy, fz, Blocks.QUARTZ_PILLAR);
        w.set(x + 1, fy, fz, Blocks.QUARTZ_PILLAR);
        w.fill(x - 1, fy + 1, fz, x - 1, fy + 3, fz, Blocks.QUARTZ_PILLAR);
        w.fill(x + 1, fy + 1, fz, x + 1, fy + 3, fz, Blocks.QUARTZ_PILLAR);
        w.set(x, fy, fz, Blocks.SMOOTH_QUARTZ_SLAB);
        w.set(x, fy + 3, fz, Blocks.QUARTZ_BLOCK);
        if (akebi) {
            w.lectern(x - 2, fy, fz, front, book("lore.noirm.amado.akebi", 2));
        }
    }

    private static void surgery(W w, RandomSource random, int fy) {
        // the operating table under a ring of lamps
        w.set(17, fy, 0, Blocks.WHITE_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.EAST).setValue(BedBlock.PART, BedPart.HEAD));
        w.set(16, fy, 0, Blocks.WHITE_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.EAST).setValue(BedBlock.PART, BedPart.FOOT));
        for (int[] p : new int[][]{{15, -1}, {18, -1}, {15, 1}, {18, 1}, {16, 0}, {17, 0}}) {
            w.set(p[0], fy + ROOM_HEIGHT - 1, p[1], Blocks.END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, Direction.DOWN));
        }
        // instrument trays, IV stands, monitors
        for (int x = 15; x <= 18; x++) {
            w.set(x, fy, -3, Blocks.LIGHT_GRAY_CONCRETE);
            w.set(x, fy + 1, -3, Blocks.IRON_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.HALF, Half.BOTTOM));
        }
        for (int[] p : new int[][]{{19, 2}, {14, 2}}) {
            w.fill(p[0], fy, p[1], p[0], fy + 1, p[1], Blocks.CHAIN);
            w.set(p[0], fy + 2, p[1], Blocks.END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, Direction.UP));
        }
        for (int x = 14; x <= 20; x += 2) {
            w.set(x, fy + 2, -10, Blocks.BLACK_STAINED_GLASS);
            w.set(x, fy + 1, -10, Blocks.OBSERVER.defaultBlockState().setValue(ObserverBlock.FACING, Direction.SOUTH));
        }
        // the viewing gallery: a raised floor behind a glass wall on the east side
        w.fill(23, fy, -10, 27, fy, 10, Blocks.SMOOTH_QUARTZ);
        w.fill(22, fy + 1, -9, 22, fy + 3, 9, Blocks.GLASS);
        w.fill(22, fy, -10, 22, fy, 10, Blocks.LIGHT_GRAY_CONCRETE);
        w.set(23, fy + 1, -10, Blocks.SMOOTH_QUARTZ_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
        for (int z = -8; z <= 8; z += 2) {
            w.set(25, fy + 1, z, Blocks.QUARTZ_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
        }
        // the medical cabinets and the recovery beds along the west wall
        for (int z = -9; z <= -3; z += 2) {
            w.barrel(11, fy, z, c -> {
                c.setItem(0, new ItemStack(Items.PAPER, 2 + random.nextInt(4)));
                c.setItem(1, new ItemStack(Items.GLASS_BOTTLE, 1 + random.nextInt(3)));
            });
        }
        for (int z = 5; z <= 9; z += 2) {
            w.set(13, fy, z, Blocks.LIGHT_GRAY_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.WEST).setValue(BedBlock.PART, BedPart.HEAD));
            w.set(14, fy, z, Blocks.LIGHT_GRAY_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.WEST).setValue(BedBlock.PART, BedPart.FOOT));
        }
    }

    private static void workshop(W w, RandomSource random, int fy, long now) {
        // benches down the middle
        w.set(-19, fy, -4, Blocks.SMITHING_TABLE);
        w.set(-18, fy, -4, Blocks.ANVIL);
        w.set(-17, fy, -4, Blocks.GRINDSTONE);
        w.set(-16, fy, -4, com.noirm.prosthetic.BodyTech.TOOL_BENCH.get()); // Kotes, modules, scrolls (G2 part 2)
        w.set(-19, fy, 4, Blocks.BLAST_FURNACE);
        w.set(-18, fy, 4, Blocks.STONECUTTER);
        w.set(-17, fy, 4, Blocks.FLETCHING_TABLE);
        w.set(-16, fy, 4, Blocks.CARTOGRAPHY_TABLE);
        // prosthetic arm racks along the west wall: steel frames holding arms (rods)
        for (int z = -8; z <= 8; z += 3) {
            w.fill(-27, fy, z, -27, fy + 2, z, Blocks.IRON_BARS);
            w.set(-27, fy + 3, z, Blocks.LIGHTNING_ROD);
            w.set(-26, fy + 1, z, Blocks.IRON_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.HALF, Half.TOP));
        }
        // crates of parts, copper drums, a cable spool
        for (int z : new int[]{-8, -4, 4, 8}) {
            w.set(-12, fy, z, random.nextBoolean() ? Blocks.WAXED_COPPER_BLOCK : Blocks.WAXED_CUT_COPPER);
            w.set(-12, fy + 1, z, Blocks.BARREL);
        }
        w.set(-13, fy, -9, Blocks.TARGET);
        w.fill(-22, fy + ROOM_HEIGHT - 1, -10, -22, fy + ROOM_HEIGHT - 1, 10, Blocks.CHAIN); // cables along the ceiling
        // the chakra press (docs/WAVE_SCIENCE.md)
        w.set(-19, fy, 0, com.noirm.science.Science.CHAKRA_PRESS.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, Direction.EAST));
        w.chest(-25, fy, 0, Direction.EAST, c -> {
            c.setItem(0, new ItemStack(Items.IRON_INGOT, 4 + random.nextInt(8)));
            c.setItem(1, new ItemStack(Items.COPPER_INGOT, 6 + random.nextInt(10)));
            c.setItem(2, new ItemStack(Items.REDSTONE, 8 + random.nextInt(16)));
            c.setItem(3, new ItemStack(Items.COMPARATOR, 1 + random.nextInt(2)));
            c.setItem(4, new ItemStack(Items.OBSERVER, 1));
            c.setItem(9, new ItemStack(AmadoRegistry.LAB_NOTES.get(), 1));
            if (random.nextFloat() < 0.4f) {
                c.setItem(13, new ItemStack(Items.DIAMOND, 1));
            }
            c.setItem(10, new ItemStack(com.noirm.prosthetic.BodyTech.SCIENTIFIC_PARTS.get(), 4 + random.nextInt(6)));
            com.noirm.prosthetic.Prosthetics.Module[] modules = com.noirm.prosthetic.Prosthetics.Module.values();
            c.setItem(11, com.noirm.prosthetic.ModuleItem.of(modules[random.nextInt(modules.length)]));
            net.minecraft.resources.ResourceLocation jutsu = com.noirm.prosthetic.Kote.randomShopJutsu(random);
            if (jutsu != null) {
                c.setItem(12, com.noirm.prosthetic.Kote.scroll(jutsu, com.noirm.prosthetic.Kote.rollTier(random,
                        com.noirm.prosthetic.Kote.Tier.MASTERWORK)));
            }
        });
    }

    private static void office(W w, RandomSource random, int fy, long now) {
        // his desk (he stands behind it), the journal, a cold cigarette in the tray
        w.fill(-2, fy, 17, 2, fy, 17, Blocks.SPRUCE_PLANKS);
        w.set(-2, fy + 1, 17, Blocks.FLOWER_POT);
        w.set(2, fy + 1, 17, Blocks.CANDLE.defaultBlockState().setValue(net.minecraft.world.level.block.CandleBlock.LIT, true));
        w.lectern(0, fy, 21, Direction.NORTH, book("lore.noirm.amado.journal", 4));
        w.set(-1, fy + 1, 17, Blocks.BLACK_STAINED_GLASS); // a screen
        // the archive: shelves, filing cabinets, the safe
        for (int x = -9; x <= 9; x++) {
            if (Math.abs(x) > 2) {
                w.fill(x, fy, 22, x, fy + 2, 22, Blocks.BOOKSHELF);
            }
        }
        for (int z : new int[]{12, 13, 19, 20}) { // (the door to the quarters is between them)
            w.set(-9, fy, z, Blocks.BARREL);
            w.set(-9, fy + 1, z, Blocks.BARREL);
        }
        // a wall of screens on the east side, a sofa, a coffee table
        for (int z : new int[]{12, 13, 19, 20}) { // (the stairwell's door is between them)
            w.fill(9, fy + 1, z, 9, fy + 2, z, Blocks.BLACK_STAINED_GLASS);
        }
        for (int x = 4; x <= 6; x++) {
            w.set(x, fy, 13, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH));
        }
        w.set(5, fy, 15, Blocks.SPRUCE_SLAB);
        w.chest(-8, fy, 20, Direction.EAST, c -> {
            c.setItem(0, book("lore.noirm.amado.kara", 3));
            c.setItem(1, new ItemStack(AmadoRegistry.LAB_NOTES.get(), 2 + random.nextInt(2)));
            c.setItem(4, Samples.create(SAMPLE_CLANS.get(random.nextInt(SAMPLE_CLANS.size())), 0.9f, now));
            if (random.nextFloat() < 0.2f) {
                c.setItem(13, new ItemStack(DnaRegistry.HASHIRAMA_CELLS.get()));
            }
        });
    }

    private static void quarters(W w, RandomSource random, int fy) {
        // bunks, lockers, a small kitchen
        for (int z = 13; z <= 23; z += 2) {
            w.set(-27, fy, z, Blocks.WHITE_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.WEST).setValue(BedBlock.PART, BedPart.HEAD));
            w.set(-26, fy, z, Blocks.WHITE_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.WEST).setValue(BedBlock.PART, BedPart.FOOT));
        }
        for (int x = -24; x <= -18; x++) {
            w.set(x, fy, 25, Blocks.BARREL);
        }
        w.set(-16, fy, 12, Blocks.SMOKER);
        w.set(-15, fy, 12, Blocks.CAULDRON);
        w.set(-14, fy, 12, Blocks.LIGHT_GRAY_CONCRETE);
        w.set(-20, fy, 18, Blocks.SPRUCE_FENCE);
        w.set(-20, fy + 1, 18, Blocks.SPRUCE_PRESSURE_PLATE);
        w.set(-21, fy, 18, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
        w.set(-19, fy, 18, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST));
        w.set(-14, fy, 24, Blocks.POTTED_FERN);
        w.barrel(-17, fy, 25, c -> c.setItem(0, new ItemStack(Items.BREAD, 3 + random.nextInt(5))));
    }

    /** The stairwell: a shaft through both floors, a full-width flight down it, landings top and bottom. */
    private static void stairs(W w, int up, int low) {
        w.fill(14, low - 1, 11, 22, up + ROOM_HEIGHT, 26, Blocks.STONE_BRICKS);
        w.fill(14, low, 11, 22, up + ROOM_HEIGHT - 1, 26, Blocks.WHITE_CONCRETE);
        w.fill(15, low, 12, 21, up + ROOM_HEIGHT - 1, 25, Blocks.AIR);
        w.fill(14, up, 15, 14, up + ROOM_HEIGHT - 1, 17, Blocks.AIR); // the door from the upper hall
        w.fill(14, low, 22, 14, low + ROOM_HEIGHT - 1, 24, Blocks.AIR); // the door to the lower hall
        w.fill(15, low - 1, 12, 21, low - 1, 25, Blocks.SMOOTH_QUARTZ);
        w.fill(15, up - 1, 12, 21, up - 1, 13, Blocks.SMOOTH_QUARTZ); // the top landing
        w.fill(15, up + ROOM_HEIGHT, 12, 21, up + ROOM_HEIGHT, 25, Blocks.SMOOTH_STONE);
        for (int k = 1; k <= LOWER; k++) {
            int z = 13 + k, y = up - 1 - k;
            for (int x = 15; x <= 21; x++) {
                w.set(x, y, z, Blocks.SMOOTH_QUARTZ_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH));
                if (y - 1 >= low) {
                    w.fill(x, low, z, x, y - 1, z, Blocks.STONE_BRICKS);
                }
            }
        }
        for (int z = 13; z <= 25; z += 4) {
            w.set(18, up + ROOM_HEIGHT, z, Blocks.SEA_LANTERN);
        }
        w.set(15, low + 2, 24, Blocks.END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, Direction.EAST));
    }

    // ---------------------------------------------------------------- lower floor

    private static void hub(W w, RandomSource random, int fy, long now) {
        // the Kara intel table: a map table with screens round it
        w.fill(-1, fy, -1, 1, fy, 1, Blocks.LIGHT_GRAY_CONCRETE);
        w.set(0, fy + 1, 0, Blocks.CARTOGRAPHY_TABLE);
        w.set(-1, fy + 1, -1, Blocks.END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, Direction.UP));
        w.set(1, fy + 1, 1, Blocks.END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, Direction.UP));
        for (int i = -4; i <= 4; i += 2) {
            w.set(i, fy + 2, -5, Blocks.BLACK_STAINED_GLASS);
            w.set(i, fy + 2, 5, Blocks.BLACK_STAINED_GLASS);
        }
        w.chest(-4, fy, -4, Direction.EAST, c -> {
            c.setItem(0, new ItemStack(AmadoRegistry.LAB_NOTES.get(), 1 + random.nextInt(2)));
            c.setItem(2, new ItemStack(Items.MAP, 1));
            c.setItem(4, book("lore.noirm.amado.kara", 3));
        });
    }

    private static void vats(W w, RandomSource random, int fy) {
        // tall glass tanks in two rows, each a 3x3 column of water with something growing in it
        for (int x = -13; x <= 13; x += 5) {
            for (int z : new int[]{-27, -17}) {
                vat(w, random, fy, x, z);
            }
        }
        // the spare body: a pink tank at the head of the hall, lit from below
        int x = 0, z = -22;
        w.fill(x - 1, fy, z - 1, x + 1, fy + 4, z + 1, Blocks.PINK_STAINED_GLASS);
        w.fill(x, fy + 1, z, x, fy + 3, z, Blocks.WATER);
        w.set(x, fy, z, Blocks.SEA_LANTERN);
        w.set(x, fy + 2, z, Blocks.PLAYER_HEAD);
        w.set(x, fy + 4, z, Blocks.IRON_BLOCK);
        // oxidised pipes along the floor
        w.fill(-16, fy, -22, -3, fy, -22, Blocks.WAXED_OXIDIZED_CUT_COPPER_SLAB);
        w.fill(3, fy, -22, 16, fy, -22, Blocks.WAXED_OXIDIZED_CUT_COPPER_SLAB);
    }

    private static void vat(W w, RandomSource random, int fy, int x, int z) {
        w.fill(x - 1, fy, z - 1, x + 1, fy + 3, z + 1, Blocks.GLASS);
        w.fill(x, fy, z, x, fy + 3, z, Blocks.WATER);
        w.set(x, fy, z, random.nextBoolean() ? Blocks.SEA_PICKLE.defaultBlockState() : Blocks.KELP_PLANT.defaultBlockState());
        if (random.nextFloat() < 0.5f) {
            w.set(x, fy + 1, z, Blocks.KELP);
        }
        w.fill(x - 1, fy + 4, z - 1, x + 1, fy + 4, z + 1, Blocks.IRON_BLOCK);
        w.set(x - 1, fy - 1, z - 1, Blocks.SEA_LANTERN);
    }

    private static void servers(W w, RandomSource random, int fy, long now) {
        // rows of racks with a cold floor between them
        for (int x = 13; x <= 23; x += 3) {
            for (int z = -9; z <= 9; z++) {
                if (Math.abs(z) <= 1) {
                    continue; // the aisle across
                }
                w.set(x, fy, z, Blocks.BLACK_CONCRETE);
                w.set(x, fy + 1, z, (z & 1) == 0 ? Blocks.OBSERVER.defaultBlockState().setValue(ObserverBlock.FACING, Direction.EAST)
                        : Blocks.BLACK_CONCRETE.defaultBlockState());
                w.set(x, fy + 2, z, random.nextFloat() < 0.3f ? Blocks.VERDANT_FROGLIGHT : Blocks.GRAY_CONCRETE);
                w.set(x, fy + 3, z, Blocks.CHAIN);
            }
            w.fill(x + 1, fy - 1, -9, x + 1, fy - 1, 9, Blocks.BLUE_ICE);
        }
        w.chest(24, fy, 0, Direction.WEST, c -> {
            c.setItem(0, new ItemStack(AmadoRegistry.LAB_NOTES.get(), 2 + random.nextInt(3)));
            c.setItem(4, new ItemStack(Items.REDSTONE, 16));
            c.setItem(8, new ItemStack(Items.AMETHYST_SHARD, 2 + random.nextInt(4)));
            c.setItem(12, new ItemStack(com.noirm.science.Science.DRUG_NOTES.get())); // the training drugs' recipes
            c.setItem(16, new ItemStack(com.noirm.science.Science.LAB_REAGENT.get(), 3 + random.nextInt(4)));
            c.setItem(20, new ItemStack(com.noirm.science.Science.CHAKRA_GAUGE.get()));
        });
        // the body scanner (docs/WAVE_SCIENCE.md)
        w.set(24, fy, 6, com.noirm.science.Science.BODY_SCANNER.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, Direction.WEST));
    }

    private static void arena(W w, RandomSource random, int fy) {
        // targets on the walls, a scorched floor, an observation window at the south end
        for (int x = 18; x <= 29; x += 3) {
            w.set(x, fy + 1, -30, Blocks.TARGET);
            w.set(x, fy + 2, -30, Blocks.TARGET);
        }
        for (int z = -28; z <= -16; z += 3) {
            w.set(30, fy + 1, z, Blocks.TARGET);
        }
        for (int i = 0; i < 40; i++) {
            int x = 18 + random.nextInt(12), z = -29 + random.nextInt(14);
            w.set(x, fy - 1, z, random.nextBoolean() ? Blocks.BLACKSTONE : Blocks.COAL_BLOCK);
        }
        w.fill(22, fy + 1, -14, 26, fy + 2, -14, Blocks.TINTED_GLASS);
        w.fill(23, fy, -24, 24, fy + 1, -23, Blocks.IRON_BLOCK); // a battered test block
        // a simulator pod by the window and a reflex trainer facing the floor (docs/WAVE_SCIENCE.md)
        w.set(18, fy, -16, com.noirm.science.Science.SIMULATOR_POD.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, Direction.SOUTH));
        w.set(29, fy, -27, com.noirm.science.Science.REFLEX_TRAINER.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, Direction.WEST));
    }

    private static void kama(W w, RandomSource random, int fy) {
        // obsidian walls, a containment ring on the floor, the core in the middle, warning stripes at the door
        w.fill(-26, fy, -10, -26, fy + ROOM_HEIGHT - 1, 10, Blocks.OBSIDIAN);
        w.fill(-26, fy, -10, -11, fy + ROOM_HEIGHT - 1, -10, Blocks.OBSIDIAN);
        w.fill(-26, fy, 10, -11, fy + ROOM_HEIGHT - 1, 10, Blocks.OBSIDIAN);
        for (int i = 0; i < 20; i++) {
            int x = -25 + random.nextInt(14);
            w.set(x, fy + random.nextInt(ROOM_HEIGHT), random.nextBoolean() ? -10 : 10, Blocks.CRYING_OBSIDIAN);
        }
        int cx = -19, cz = 0;
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                int d = Math.abs(dx) + Math.abs(dz);
                if (d == 5) {
                    w.set(cx + dx, fy - 1, cz + dz, Blocks.PURPLE_CONCRETE);
                } else if (d <= 2) {
                    w.set(cx + dx, fy - 1, cz + dz, Blocks.BLACK_CONCRETE);
                } else if (d < 5) {
                    w.set(cx + dx, fy - 1, cz + dz, Blocks.POLISHED_BLACKSTONE);
                }
            }
        }
        w.set(cx, fy, cz, Blocks.LODESTONE);
        w.set(cx, fy + 1, cz, Blocks.RESPAWN_ANCHOR);
        for (int[] p : new int[][]{{-3, 0}, {3, 0}, {0, -3}, {0, 3}}) {
            w.fill(cx + p[0], fy, cz + p[1], cx + p[0], fy + 3, cz + p[1], Blocks.CHAIN);
        }
        // the observation booth: tinted glass between it and the ring
        w.fill(-13, fy, -9, -13, fy + 3, 9, Blocks.TINTED_GLASS);
        w.fill(-13, fy, -1, -13, fy + 2, 1, Blocks.AIR);
        for (int z = -1; z <= 1; z++) {
            w.set(-11, fy - 1, z, (z & 1) == 0 ? Blocks.YELLOW_CONCRETE : Blocks.BLACK_CONCRETE);
            w.set(-12, fy - 1, z, (z & 1) == 0 ? Blocks.BLACK_CONCRETE : Blocks.YELLOW_CONCRETE);
        }
        w.lectern(-12, fy, 6, Direction.WEST, book("lore.noirm.amado.kama", 3));
    }

    private static void generator(W w, RandomSource random, int fy) {
        // a copper reactor on a magma bed behind glass, rods on top, redstone round it, pipes away
        int cx = -14, cz = 19;
        w.fill(cx - 3, fy - 1, cz - 3, cx + 3, fy - 1, cz + 3, Blocks.MAGMA_BLOCK);
        w.fill(cx - 1, fy, cz - 1, cx + 1, fy + 2, cz + 1, Blocks.WAXED_COPPER_BLOCK);
        w.set(cx, fy + 1, cz, Blocks.REDSTONE_BLOCK);
        for (int[] p : new int[][]{{-1, -1}, {1, -1}, {-1, 1}, {1, 1}}) {
            w.set(cx + p[0], fy + 3, cz + p[1], Blocks.LIGHTNING_ROD);
        }
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) == 3) {
                    w.set(cx + dx, fy, cz + dz, Blocks.GLASS);
                }
            }
        }
        for (int x = cx + 4; x <= -6; x++) {
            w.set(x, fy + ROOM_HEIGHT - 1, cz, Blocks.WAXED_EXPOSED_CUT_COPPER);
        }
        w.set(-20, fy, 13, Blocks.LEVER);
        w.set(-20, fy, 14, Blocks.LIGHT_GRAY_CONCRETE);
        w.set(-20, fy + 1, 14, Blocks.COMPARATOR);
    }

    private static void freezer(W w, RandomSource random, int fy, long now) {
        // packed-ice walls, a frosted floor and sample chests on shelves
        w.fill(4, fy, 8, 4, fy + ROOM_HEIGHT - 1, 18, Blocks.PACKED_ICE);
        w.fill(12, fy, 8, 12, fy + ROOM_HEIGHT - 1, 18, Blocks.PACKED_ICE);
        w.fill(4, fy, 12, 4, fy + 2, 14, Blocks.AIR); // the door from the hall
        w.fill(5, fy - 1, 9, 11, fy - 1, 17, Blocks.PACKED_ICE);
        for (int z = 9; z <= 17; z += 4) {
            int zz = z;
            w.chest(11, fy, z, Direction.WEST, c -> {
                for (int i = 0; i < 2 + random.nextInt(2); i++) {
                    c.setItem(i * 2, Samples.create(SAMPLE_CLANS.get(random.nextInt(SAMPLE_CLANS.size())), 0.6f + random.nextFloat() * 0.35f, now));
                }
                if (zz == 17 && random.nextFloat() < 0.3f) {
                    c.setItem(13, new ItemStack(DnaRegistry.HASHIRAMA_CELLS.get()));
                }
            });
            w.set(11, fy + 1, z, Blocks.BARREL);
        }
        for (int z = 9; z <= 17; z++) {
            if (random.nextFloat() < 0.4f) {
                w.set(7 + random.nextInt(3), fy, z, Blocks.SNOW);
            }
        }
    }

    /** Builds a lab around {@code at} (the surface centre) now (commands, tests). Returns the origin. */
    public static BlockPos buildNow(ServerLevel level, BlockPos at) {
        build(level, null, at, level.getRandom().nextLong());
        Registry.of(level).add(at);
        return at;
    }

    // ================================================================ finding them

    /** The surface centre of the lab {@code pos} is inside (generated or built by command), or null. */
    public static BlockPos labAt(ServerLevel level, BlockPos pos) {
        for (BlockPos o : Registry.of(level).labs()) {
            if (box(o).isInside(pos)) {
                return o;
            }
        }
        Structure structure = level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(KEY);
        if (structure == null) {
            return null;
        }
        StructureStart start = level.structureManager().getStructureWithPieceAt(pos, structure);
        if (start == null || !start.isValid()) {
            return null;
        }
        for (var piece : start.getPieces()) {
            if (piece instanceof AmadoLabPiece lp) {
                Registry.of(level).add(lp.origin());
                return lp.origin();
            }
        }
        return null;
    }

    /** The named room {@code pos} is in, or null. */
    public static Room roomAt(BlockPos origin, BlockPos pos) {
        for (Room r : ROOMS) {
            int fy = r.level() == 0 ? upperFloor(origin) : lowerFloor(origin);
            int x = pos.getX() - origin.getX(), z = pos.getZ() - origin.getZ();
            if (r.named() && x >= r.x0() && x <= r.x1() && z >= r.z0() && z <= r.z1() && pos.getY() >= fy - 1 && pos.getY() <= fy + ROOM_HEIGHT) {
                return r;
            }
        }
        return null;
    }

    /** Whether {@code player} is down in a lab's rooms (below the surface). */
    public static boolean inside(ServerPlayer player) {
        BlockPos lab = labAt(player.serverLevel(), player.blockPosition());
        return lab != null && player.getY() < upperFloor(lab) + ROOM_HEIGHT + 1;
    }

    /** The nearest lab to {@code pos} (known, or by structure search), or null. */
    public static BlockPos nearest(ServerLevel level, BlockPos pos) {
        BlockPos best = null;
        for (BlockPos o : Registry.of(level).labs()) {
            if (best == null || o.distSqr(pos) < best.distSqr(pos)) {
                best = o;
            }
        }
        if (best != null) {
            return best;
        }
        return level.findNearestMapStructure(TAG, pos, 64, false);
    }

    // ================================================================ inside a lab

    /** Every second from the player tick: the hum, the first-visit line, Amado at his desk. */
    static void ambience(ServerPlayer player) {
        if (player.tickCount % 20 != 0 || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        BlockPos lab = labAt(level, player.blockPosition());
        if (lab == null || player.getY() > upperFloor(lab) + ROOM_HEIGHT + 1) {
            return;
        }
        var random = player.getRandom();
        if (player.tickCount % 100 == 0) {
            player.playNotifySound(SoundEvents.BEACON_AMBIENT, SoundSource.AMBIENT, 0.35f, 0.7f); // the lab's hum
        }
        Room room = roomAt(lab, player.blockPosition());
        String id = room == null ? "" : room.id();
        switch (random.nextInt(10)) {
            case 0 -> player.playNotifySound(id.equals("cryo") ? SoundEvents.FIRE_EXTINGUISH : SoundEvents.COMPARATOR_CLICK,
                    SoundSource.AMBIENT, 0.3f, 1.4f); // a pod's hiss, a relay's click
            case 1 -> player.playNotifySound(SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.AMBIENT, 0.25f, 1.8f); // a chirp
            case 2 -> {
                if (id.equals("generator") || id.equals("servers")) {
                    player.playNotifySound(SoundEvents.CONDUIT_AMBIENT_SHORT, SoundSource.AMBIENT, 0.4f, 0.6f);
                }
            }
            case 3 -> {
                if (id.equals("kama")) {
                    player.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.AMBIENT, 0.3f, 0.5f);
                }
            }
            default -> { }
        }
        Registry r = Registry.of(level);
        if (!r.visited(lab, player)) {
            player.sendSystemMessage(Component.translatable("message.noirm.amado_lab.enter").withStyle(ChatFormatting.AQUA, ChatFormatting.ITALIC));
        }
        if (room != null && r.firstRoom(lab, player, room.id())) {
            player.displayClientMessage(Component.translatable("room.noirm.amado_lab." + room.id()).withStyle(ChatFormatting.AQUA), true);
        }
        appear(level, lab);
    }

    /** Amado comes to his office when someone is inside (his home is the lab). */
    static void appear(ServerLevel level, BlockPos lab) {
        if (MasterRoaming.paused || MasterWorld.of(level.getServer()).isDead(Amado.ID, Apprentices.day(level))) {
            return;
        }
        if (MasterRoaming.body(level, Amado.ID) != null) {
            return;
        }
        BlockPos desk = desk(lab);
        MasterNinja master = MasterRoaming.bodyOrSpawn(level, Amado.ID, Vec3.atBottomCenterOf(desk), 180f);
        if (master != null) {
            master.restrictTo(desk, MasterNinja.HOME_RADIUS);
        }
    }

    // ================================================================ what the world remembers

    /** Labs known to the server (found or built) and who visited which rooms. */
    public static final class Registry extends SavedData {
        private static final String NAME = "noirm_amado_labs";
        private final Map<Long, CompoundTag> labs = new HashMap<>();

        public static Registry of(ServerLevel level) {
            return level.getServer().overworld().getDataStorage().computeIfAbsent(Registry::load, Registry::new, NAME);
        }

        static Registry load(CompoundTag tag) {
            Registry r = new Registry();
            CompoundTag all = tag.getCompound("Labs");
            for (String k : all.getAllKeys()) {
                r.labs.put(Long.parseLong(k), all.getCompound(k));
            }
            return r;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            CompoundTag all = new CompoundTag();
            labs.forEach((k, v) -> all.put(String.valueOf(k), v));
            tag.put("Labs", all);
            return tag;
        }

        public List<BlockPos> labs() {
            return labs.keySet().stream().map(BlockPos::of).toList();
        }

        public void add(BlockPos origin) {
            if (labs.putIfAbsent(origin.asLong(), new CompoundTag()) == null) {
                setDirty();
            }
        }

        private CompoundTag tag(BlockPos origin) {
            add(origin);
            return labs.get(origin.asLong());
        }

        /** Whether {@code player} was here before (marks them now). */
        boolean visited(BlockPos origin, ServerPlayer player) {
            return mark(origin, "V" + player.getUUID());
        }

        /** Whether this is {@code player}'s first time in {@code room} (marks it). */
        boolean firstRoom(BlockPos origin, ServerPlayer player, String room) {
            return !mark(origin, "R" + room + player.getUUID());
        }

        private boolean mark(BlockPos origin, String key) {
            CompoundTag t = tag(origin);
            if (t.getBoolean(key)) {
                return true;
            }
            t.putBoolean(key, true);
            setDirty();
            return false;
        }

        /** Rooms {@code player} has seen in this lab. */
        public Map<String, Boolean> seen(BlockPos origin, ServerPlayer player) {
            Map<String, Boolean> out = new LinkedHashMap<>();
            CompoundTag t = tag(origin);
            for (Room r : ROOMS) {
                if (r.named()) {
                    out.put(r.id(), t.getBoolean("R" + r.id() + player.getUUID()));
                }
            }
            return out;
        }
    }
}
