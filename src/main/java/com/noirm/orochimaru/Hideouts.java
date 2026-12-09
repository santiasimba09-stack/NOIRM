package com.noirm.orochimaru;

import com.noirm.Noirm;
import com.noirm.dna.DnaRegistry;
import com.noirm.dna.Samples;
import com.noirm.entity.MasterNinja;
import com.noirm.entity.SparringNinja;
import com.noirm.master.Apprentices;
import com.noirm.master.MasterRoaming;
import com.noirm.master.MasterWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Orochimaru's hidden labs (docs/WAVE_OROCHIMARU.md): the builder and what happens inside.
 * <p>Layout (relative to the surface centre; the floor is {@link #DEPTH} blocks down): on the surface a ring of shed
 * snake skins round a mossy hatch; a ladder down to the entry hall (Kabuto's post); north a corridor to the lab (glass
 * tanks of murky water, brewing stands, cauldrons); east a corridor of barred cells; west his cold study (bookshelves, a
 * desk, the rare-sample chest; where he stands); south the snake pit (a sunken pool).
 * <p>Inside a lab, every second: the ambience (PG lab horror: a slow heartbeat, drips, a chain, glass ticking, whispers,
 * now and then the lights seem to breathe), Kabuto at his post and the Sound Four (once a day), Kabuto watching for
 * rivals' pupils, and Orochimaru appearing in his study (his {@code "home": "hideout"}).
 */
public final class Hideouts {
    public static final String HOME = "hideout";
    public static final int DEPTH = 14, ROOM_HEIGHT = 4;
    public static final int MIN_X = -24, MAX_X = 17, MIN_Z = -28, MAX_Z = 24;
    public static final int STUDY_X = -18, KABUTO_X = 2;
    public static final ResourceKey<Structure> KEY = ResourceKey.create(Registries.STRUCTURE, Noirm.id("snake_hideout"));
    public static final TagKey<Structure> TAG = TagKey.create(Registries.STRUCTURE, Noirm.id("snake_hideouts"));
    public static final List<String> SAMPLE_CLANS = List.of("uchiha", "hyuga", "kaguya", "hozuki", "uzumaki", "jugo", "yuki", "senju");

    private Hideouts() {}

    public static BoundingBox box(BlockPos origin) {
        return new BoundingBox(origin.getX() + MIN_X, origin.getY() - DEPTH - 4, origin.getZ() + MIN_Z,
                origin.getX() + MAX_X, origin.getY() + 2, origin.getZ() + MAX_Z);
    }

    /** The floor's level for a lab whose surface centre is {@code origin}. */
    public static int floor(BlockPos origin) {
        return origin.getY() - DEPTH;
    }

    public static BlockPos study(BlockPos origin) {
        return new BlockPos(origin.getX() + STUDY_X, floor(origin), origin.getZ());
    }

    public static BlockPos kabutoPost(BlockPos origin) {
        return new BlockPos(origin.getX() + KABUTO_X, floor(origin), origin.getZ() + 1);
    }

    // ================================================================ the builder

    /** A writer clipped to one chunk's box (or none, for a command build). */
    private record W(WorldGenLevel level, BoundingBox clip) {
        void set(BlockPos p, BlockState s) {
            if (clip == null || clip.isInside(p)) {
                level.setBlock(p, s, 2);
            }
        }

        void fill(int x0, int y0, int z0, int x1, int y1, int z1, BlockState s) {
            for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) {
                for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++) {
                    for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) {
                        set(new BlockPos(x, y, z), s);
                    }
                }
            }
        }
    }

    /** Builds the lab whose surface centre is {@code origin} (clipped to {@code clip}; null = everything). */
    public static void build(WorldGenLevel level, BoundingBox clip, BlockPos origin, long seed) {
        W w = new W(level, clip);
        RandomSource random = RandomSource.create(seed);
        int ox = origin.getX(), oz = origin.getZ(), fy = floor(origin);
        BlockState wall = Blocks.DEEPSLATE_BRICKS.defaultBlockState(), cracked = Blocks.CRACKED_DEEPSLATE_BRICKS.defaultBlockState();
        BlockState floorBlock = Blocks.DEEPSLATE_TILES.defaultBlockState(), ceil = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();
        // rooms and corridors: {x0, z0, x1, z1}
        int[][] rooms = {
                {-3, -3, 3, 3},        // entry hall
                {-1, -16, 1, -4},      // north corridor
                {-7, -27, 7, -17},     // the lab
                {4, -1, 16, 1},        // east corridor (cells)
                {-12, -1, -4, 1},      // west corridor
                {-23, -5, -13, 5},     // the study
                {-1, 4, 1, 12},        // south corridor
                {-6, 13, 6, 23},       // the snake pit
        };
        for (int[] r : rooms) {
            w.fill(ox + r[0] - 1, fy - 1, oz + r[1] - 1, ox + r[2] + 1, fy + ROOM_HEIGHT, oz + r[3] + 1, wall);
        }
        for (int[] r : rooms) {
            w.fill(ox + r[0], fy, oz + r[1], ox + r[2], fy + ROOM_HEIGHT - 1, oz + r[3], air);
            w.fill(ox + r[0], fy - 1, oz + r[1], ox + r[2], fy - 1, oz + r[3], floorBlock);
            w.fill(ox + r[0], fy + ROOM_HEIGHT, oz + r[1], ox + r[2], fy + ROOM_HEIGHT, oz + r[3], ceil);
        }
        // cracks and moss in the walls
        for (int i = 0; i < 120; i++) {
            int[] r = rooms[random.nextInt(rooms.length)];
            int x = ox + (random.nextBoolean() ? r[0] - 1 : r[2] + 1), z = oz + r[1] + random.nextInt(r[3] - r[1] + 1);
            w.set(new BlockPos(x, fy + random.nextInt(ROOM_HEIGHT), z), random.nextFloat() < 0.6f ? cracked : Blocks.MOSSY_COBBLESTONE.defaultBlockState());
        }
        // lanterns: dim soul light along the corridors
        BlockState lantern = Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
        for (int z = -4; z >= -16; z -= 4) {
            w.set(new BlockPos(ox, fy + ROOM_HEIGHT - 1, oz + z), lantern);
        }
        for (int x = 6; x <= 16; x += 5) {
            w.set(new BlockPos(ox + x, fy + ROOM_HEIGHT - 1, oz), lantern);
        }
        for (int z = 6; z <= 12; z += 6) {
            w.set(new BlockPos(ox, fy + ROOM_HEIGHT - 1, oz + z), lantern);
        }
        w.set(new BlockPos(ox - 8, fy + ROOM_HEIGHT - 1, oz), lantern);
        // ---- the shaft and the hatch
        int surface = origin.getY();
        for (int y = fy; y < surface; y++) {
            w.set(new BlockPos(ox, y, oz), air);
            w.set(new BlockPos(ox, y, oz - 1), Blocks.DEEPSLATE_BRICKS.defaultBlockState());
            w.set(new BlockPos(ox, y, oz), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.SOUTH));
            for (Direction d : new Direction[]{Direction.EAST, Direction.WEST, Direction.SOUTH}) {
                if (y > fy + ROOM_HEIGHT - 1) {
                    w.set(new BlockPos(ox, y, oz).relative(d), wall);
                }
            }
        }
        w.fill(ox - 1, surface - 1, oz - 1, ox + 1, surface - 1, oz + 1, Blocks.MOSSY_COBBLESTONE.defaultBlockState());
        w.set(new BlockPos(ox, surface - 1, oz), Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.HALF,
                net.minecraft.world.level.block.state.properties.Half.TOP));
        w.set(new BlockPos(ox, surface - 2, oz), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.SOUTH));
        // the ring of shed skins on the ground round it
        for (int i = 0; i < 14; i++) {
            double a = Math.PI * 2 * i / 14;
            int x = ox + (int) Math.round(Math.cos(a) * 3.6), z = oz + (int) Math.round(Math.sin(a) * 3.6);
            int y = clip == null ? surface : level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
            BlockPos p = new BlockPos(x, y, z);
            if (random.nextFloat() < 0.8f && level.getBlockState(p.below()).isSolidRender(level, p.below())) {
                w.set(p, OrochimaruRegistry.SHED_SKIN.get().defaultBlockState());
            }
        }
        // ---- the lab: four glass tanks of murky water, brewing stands, cauldrons
        for (int[] t : new int[][]{{-5, -20}, {5, -20}, {-5, -25}, {5, -25}}) {
            int tx = ox + t[0], tz = oz + t[1];
            w.fill(tx - 1, fy, tz - 1, tx + 1, fy + 2, tz + 1, Blocks.TINTED_GLASS.defaultBlockState());
            w.fill(tx - 1, fy, tz, tx + 1, fy + 2, tz, Blocks.GLASS.defaultBlockState());
            w.fill(tx, fy, tz, tx, fy + 2, tz, Blocks.WATER.defaultBlockState());
            w.set(new BlockPos(tx, fy, tz), Blocks.SEA_PICKLE.defaultBlockState());
        }
        w.set(new BlockPos(ox - 1, fy, oz - 22), Blocks.BREWING_STAND.defaultBlockState());
        w.set(new BlockPos(ox + 1, fy, oz - 22), Blocks.BREWING_STAND.defaultBlockState());
        w.set(new BlockPos(ox, fy, oz - 26), Blocks.CAULDRON.defaultBlockState());
        w.set(new BlockPos(ox, fy, oz - 22), Blocks.DARK_OAK_PLANKS.defaultBlockState());
        w.set(new BlockPos(ox, fy + 3, oz - 22), lantern);
        w.set(new BlockPos(ox, fy + 3, oz - 25), lantern);
        // ---- the cells: barred alcoves either side of the east corridor
        for (int x = 6; x <= 15; x += 3) {
            for (int side : new int[]{-1, 1}) {
                int z0 = side > 0 ? 2 : -4, z1 = side > 0 ? 4 : -2;
                w.fill(ox + x - 1, fy, oz + z0, ox + x + 1, fy + ROOM_HEIGHT - 1, oz + z1, wall);
                w.fill(ox + x, fy, oz + z0, ox + x, fy + 2, oz + z1, air);
                w.set(new BlockPos(ox + x, fy - 1, oz + (side > 0 ? 3 : -3)), floorBlock);
                w.fill(ox + x, fy, oz + side * 2, ox + x, fy + 1, oz + side * 2, Blocks.IRON_BARS.defaultBlockState());
                w.set(new BlockPos(ox + x, fy + 2, oz + side * 3), Blocks.CHAIN.defaultBlockState());
                if (random.nextFloat() < 0.4f) {
                    w.set(new BlockPos(ox + x, fy, oz + side * 4), Blocks.COBWEB.defaultBlockState());
                }
            }
        }
        // ---- the study: shelves, his desk, the sample chest, a lectern
        for (int z = -5; z <= 5; z++) {
            w.fill(ox - 23, fy, oz + z, ox - 23, fy + 2, oz + z, Blocks.BOOKSHELF.defaultBlockState());
        }
        for (int x = -22; x <= -14; x += 2) {
            w.fill(ox + x, fy, oz - 5, ox + x, fy + 2, oz - 5, Blocks.BOOKSHELF.defaultBlockState());
            w.fill(ox + x, fy, oz + 5, ox + x, fy + 2, oz + 5, Blocks.BOOKSHELF.defaultBlockState());
        }
        w.fill(ox - 21, fy, oz - 1, ox - 21, fy, oz + 1, Blocks.DARK_OAK_PLANKS.defaultBlockState());
        w.set(new BlockPos(ox - 21, fy + 1, oz - 1), Blocks.CANDLE.defaultBlockState()
                .setValue(net.minecraft.world.level.block.CandleBlock.LIT, true));
        w.set(new BlockPos(ox - 21, fy + 1, oz + 1), Blocks.BREWING_STAND.defaultBlockState());
        w.set(new BlockPos(ox - 15, fy, oz - 3), Blocks.LECTERN.defaultBlockState());
        w.set(new BlockPos(ox - 18, fy + 3, oz), lantern);
        BlockPos chest = new BlockPos(ox - 22, fy, oz + 3);
        w.set(chest, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.EAST));
        if ((clip == null || clip.isInside(chest)) && level.getBlockEntity(chest) instanceof Container c) {
            long now = level.getLevel().getGameTime();
            c.setItem(0, Samples.create(SAMPLE_CLANS.get(random.nextInt(SAMPLE_CLANS.size())), 0.85f, now));
            c.setItem(4, new ItemStack(Items.BOOK, 2 + random.nextInt(3)));
            c.setItem(8, new ItemStack(Items.GLASS_BOTTLE, 3));
            c.setItem(13, new ItemStack(Items.EGG, 2));
            if (random.nextFloat() < 0.15f) {
                c.setItem(22, new ItemStack(DnaRegistry.HASHIRAMA_CELLS.get()));
            }
            if (random.nextFloat() < 0.5f) {
                c.setItem(18, new ItemStack(OrochimaruRegistry.SHED_SKIN_ITEM.get(), 3));
            }
        }
        // ---- the snake pit: a sunken pool
        w.fill(ox - 4, fy - 3, oz + 15, ox + 4, fy - 1, oz + 21, Blocks.MOSSY_STONE_BRICKS.defaultBlockState());
        w.fill(ox - 3, fy - 2, oz + 16, ox + 3, fy - 1, oz + 20, air);
        w.fill(ox - 3, fy - 2, oz + 16, ox + 3, fy - 2, oz + 20, Blocks.WATER.defaultBlockState());
        w.set(new BlockPos(ox, fy + 3, oz + 18), lantern);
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
            if (piece instanceof HideoutPiece hp) {
                Registry.of(level).add(hp.origin());
                return hp.origin();
            }
        }
        return null;
    }

    /** Whether {@code player} stands inside a lab's rooms (below its floor line + room height). */
    public static boolean inside(ServerPlayer player) {
        BlockPos lab = labAt(player.serverLevel(), player.blockPosition());
        return lab != null && player.getY() < floor(lab) + ROOM_HEIGHT + 1;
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

    /** Every second from the player tick: ambience, residents, his arrival. */
    static void ambience(ServerPlayer player) {
        if (player.tickCount % 20 != 0 || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        BlockPos lab = labAt(level, player.blockPosition());
        if (lab == null || player.getY() > floor(lab) + ROOM_HEIGHT + 1) {
            return;
        }
        var random = player.getRandom();
        if (player.tickCount % 80 == 0) {
            player.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.AMBIENT, 0.25f, 0.6f);
        }
        switch (random.nextInt(12)) {
            case 0 -> player.playNotifySound(SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, SoundSource.AMBIENT, 0.8f, 0.8f);
            case 1 -> player.playNotifySound(SoundEvents.CHAIN_STEP, SoundSource.AMBIENT, 0.5f, 0.5f);
            case 2 -> player.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.AMBIENT, 0.3f, 0.4f);
            case 3 -> player.playNotifySound(SoundEvents.SOUL_ESCAPE, SoundSource.AMBIENT, 0.4f, 0.5f);
            default -> { }
        }
        if (random.nextInt(90) == 0) {
            player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 50, 0, false, false)); // the lights seem to breathe
        }
        residents(level, lab);
        Kabuto.guard(player);
        appear(level, player, lab);
        Registry r = Registry.of(level);
        if (!r.visited(lab, player)) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("message.noirm.hideout.enter")
                    .withStyle(net.minecraft.ChatFormatting.DARK_PURPLE, net.minecraft.ChatFormatting.ITALIC));
        }
    }

    /** Kabuto at his post (unless he left with someone), the Sound Four once a day. */
    static void residents(ServerLevel level, BlockPos lab) {
        AABB area = AABB.of(box(lab));
        if (level.getEntitiesOfClass(SparringNinja.class, area, n -> Kabuto.is(n)).isEmpty() && !Registry.of(level).kabutoGone(lab)) {
            Kabuto.spawn(level, Vec3.atBottomCenterOf(kabutoPost(lab)));
        }
        long today = Apprentices.day(level);
        Registry r = Registry.of(level);
        if (r.guardsDay(lab) != today && level.getEntitiesOfClass(SparringNinja.class, area, SoundFour::is).isEmpty()) {
            r.setGuardsDay(lab, today);
            SoundFour.spawn(level, Vec3.atBottomCenterOf(new BlockPos(lab.getX(), floor(lab), lab.getZ() - 22)));
        }
    }

    /** Orochimaru comes to his study when someone is inside (his home is the lab, any hour). */
    static void appear(ServerLevel level, ServerPlayer player, BlockPos lab) {
        if (MasterRoaming.paused || MasterWorld.of(level.getServer()).isDead(Orochimaru.ID, Apprentices.day(level))) {
            return;
        }
        MasterNinja body = MasterRoaming.body(level, Orochimaru.ID);
        if (body != null) {
            return;
        }
        BlockPos study = study(lab);
        MasterNinja master = MasterRoaming.bodyOrSpawn(level, Orochimaru.ID, Vec3.atBottomCenterOf(study), -90f);
        if (master != null) {
            master.restrictTo(study, MasterNinja.HOME_RADIUS);
        }
    }

    // ================================================================ what the world remembers

    /** Labs known to the server (found or built), the day the Sound Four last came, Kabuto's departure, who visited. */
    public static final class Registry extends SavedData {
        private static final String NAME = "noirm_snake_hideouts";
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

        long guardsDay(BlockPos origin) {
            CompoundTag t = tag(origin);
            return t.contains("Guards", Tag.TAG_LONG) ? t.getLong("Guards") : -1;
        }

        void setGuardsDay(BlockPos origin, long day) {
            tag(origin).putLong("Guards", day);
            setDirty();
        }

        public boolean kabutoGone(BlockPos origin) {
            return tag(origin).getBoolean("KabutoGone");
        }

        public void setKabutoGone(BlockPos origin) {
            tag(origin).putBoolean("KabutoGone", true);
            setDirty();
        }

        /** Whether {@code player} was here before (marks them now). */
        boolean visited(BlockPos origin, ServerPlayer player) {
            CompoundTag t = tag(origin);
            String key = "V" + player.getUUID();
            if (t.getBoolean(key)) {
                return true;
            }
            t.putBoolean(key, true);
            setDirty();
            return false;
        }
    }
}
