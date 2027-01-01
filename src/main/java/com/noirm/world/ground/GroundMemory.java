package com.noirm.world.ground;

import com.noirm.Noirm;
import com.noirm.config.NoirmConfig;
import com.noirm.world.Land;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * How high the land was before anybody fought on it, column by column, wherever jutsu have dug. Two things need it:
 * <ul>
 *   <li>{@link Craters} never digs more than a few blocks below <em>that</em> height, so a hundred jutsu on one spot don't add up
 *       to a shaft (the owner's "fights with big jutsu just go underground");</li>
 *   <li>the scars stay, and after a long time, with nobody near, grass creeps over them and their edges round off ({@link #age}).
 *       Then the land is as it is now, and its old height is forgotten.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class GroundMemory extends SavedData {
    private static final String NAME = "noirm_ground";
    /** A floor this much higher or lower than the remembered one is another floor (a cellar, a bridge, the bottom of a great hole). */
    public static final int SAME_FLOOR = 5;
    private static final short NONE = Short.MIN_VALUE;
    private static final long DAY = 24000;
    /** Nobody sees the land heal: no player this near. */
    private static final double UNSEEN = 48;

    private static final class Scarred {
        final short[] ground = new short[256];
        final byte[] top = new byte[256];
        final List<BlockState> tops = new ArrayList<>();
        long since;
        /** How far the green has come: 0 bare, 1 creeping in from the edges, 2 grown over, 3 in flower. */
        int green;

        Scarred() {
            Arrays.fill(ground, NONE);
        }
    }

    private final Long2ObjectOpenHashMap<Scarred> chunks = new Long2ObjectOpenHashMap<>();

    public static GroundMemory of(ServerLevel level) {
        HolderLookup<Block> blocks = level.holderLookup(Registries.BLOCK);
        return level.getDataStorage().computeIfAbsent(tag -> load(tag, blocks), GroundMemory::new, NAME);
    }

    private static int index(int x, int z) {
        return (x & 15) << 4 | z & 15;
    }

    /**
     * The height of the ground at this column before any fight, given that it is {@code now} today (the highest solid block's y).
     * Remembers it if this is the first time.
     */
    int ground(ServerLevel level, int x, int z, int now, BlockState top) {
        Scarred chunk = chunks.computeIfAbsent(ChunkPos.asLong(x >> 4, z >> 4), k -> new Scarred());
        int i = index(x, z);
        chunk.since = level.getGameTime();
        chunk.green = 0;
        setDirty();
        if (chunk.ground[i] != NONE && Math.abs(chunk.ground[i] - now) <= SAME_FLOOR) {
            return chunk.ground[i];
        }
        int kind = chunk.tops.indexOf(top);
        if (kind < 0 && chunk.tops.size() < 120) {
            kind = chunk.tops.size();
            chunk.tops.add(top);
        }
        chunk.ground[i] = (short) now;
        chunk.top[i] = (byte) kind;
        return now;
    }

    /** The remembered height, or null if nobody has dug here. */
    public Integer remembered(int x, int z) {
        Scarred chunk = chunks.get(ChunkPos.asLong(x >> 4, z >> 4));
        return chunk == null || chunk.ground[index(x, z)] == NONE ? null : (int) chunk.ground[index(x, z)];
    }

    /** Forgets the columns round {@code at} (tests clean up after themselves). */
    public void forget(BlockPos at, int radius) {
        for (int x = at.getX() - radius; x <= at.getX() + radius; x++) {
            for (int z = at.getZ() - radius; z <= at.getZ() + radius; z++) {
                Scarred chunk = chunks.get(ChunkPos.asLong(x >> 4, z >> 4));
                if (chunk != null) {
                    chunk.ground[index(x, z)] = NONE;
                }
            }
        }
        setDirty();
    }

    // ---------------------------------------------------------------- the long time after

    @SubscribeEvent
    public static void groundAges(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || level.getGameTime() % 40 != 7) {
            return;
        }
        GroundMemory memory = of(level);
        if (memory.chunks.isEmpty()) {
            return;
        }
        long[] keys = memory.chunks.keySet().toLongArray();
        for (int tries = 0; tries < 6; tries++) { // one or two chunks every two seconds: nobody is waiting for it
            ChunkPos pos = new ChunkPos(keys[level.random.nextInt(keys.length)]);
            if (Land.chunkReady(level, pos.x - 1, pos.z - 1) && Land.chunkReady(level, pos.x + 1, pos.z + 1) && Land.chunkReady(level, pos.x, pos.z)
                    && level.getNearestPlayer(pos.getMiddleBlockX(), level.getSeaLevel(), pos.getMiddleBlockZ(), -1, false) != null
                    && nobodyNear(level, pos) && memory.age(level, pos, level.getGameTime())) {
                return;
            }
        }
    }

    private static boolean nobodyNear(ServerLevel level, ChunkPos pos) {
        return level.players().stream().noneMatch(p -> {
            double dx = p.getX() - pos.getMiddleBlockX(), dz = p.getZ() - pos.getMiddleBlockZ();
            return dx * dx + dz * dz < UNSEEN * UNSEEN;
        });
    }

    /** Lets time work on one chunk's scars, as if it were {@code now}. Returns whether anything was due. */
    public boolean age(ServerLevel level, ChunkPos pos, long now) {
        Scarred chunk = chunks.get(pos.toLong());
        if (chunk == null) {
            return false;
        }
        long age = now - chunk.since;
        long step = Math.max(1, NoirmConfig.SCAR_GRASS_DAYS.get() * DAY);
        int green = (int) Math.min(3, age / step);
        boolean soft = age >= NoirmConfig.SCAR_SOFT_DAYS.get() * DAY;
        if (green <= chunk.green && !soft) {
            return false;
        }
        if (soft) {
            soften(level, pos, chunk);
            green = 3;
        }
        for (int stage = chunk.green + 1; stage <= green; stage++) {
            grass(level, pos, chunk, stage);
        }
        chunk.green = green;
        if (soft) { // what it looks like now is how this land is
            chunks.remove(pos.toLong());
        }
        setDirty();
        return true;
    }

    /** The edges round off: a step of two blocks or more gets earth at its foot, and loose slabs crumble. */
    private static void soften(ServerLevel level, ChunkPos pos, Scarred chunk) {
        List<BlockPos> raise = new ArrayList<>();
        for (int i = 0; i < 256; i++) {
            if (chunk.ground[i] == NONE) {
                continue;
            }
            int x = pos.getMinBlockX() + (i >> 4), z = pos.getMinBlockZ() + (i & 15);
            int top = Craters.top(level, x, chunk.ground[i], z, 2, SAME_FLOOR + 2);
            if (top == Craters.NOTHING) {
                continue;
            }
            BlockPos at = new BlockPos(x, top, z);
            if (Craters.loose(level.getBlockState(at))) {
                boolean notch = top <= chunk.ground[i]; // a crack closes, a raised slab is gone
                level.setBlock(at, notch ? Blocks.DIRT.defaultBlockState() : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                continue;
            }
            int steep = 0;
            for (int[] side : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int next = Craters.top(level, x + side[0], top, z + side[1], 3, 0);
                steep += next != Craters.NOTHING && next >= top + 2 ? 1 : 0;
            }
            if (steep > 0 && top < chunk.ground[i] && level.getBlockState(at.above()).isAir()) {
                raise.add(at.above());
            }
        }
        for (BlockPos at : raise) {
            if (level.getEntitiesOfClass(LivingEntity.class, new AABB(at)).isEmpty()) {
                BlockState below = level.getBlockState(at.below());
                level.setBlock(at, below.is(BlockTags.SAND) || below.is(Blocks.GRAVEL) ? below : Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
    }

    /**
     * Green comes back where grass grew: first it creeps in from the edges, then it covers the earth and tall grass stands in it, and in the
     * end what flowers here flowers in the scar too; bare rock gets moss. The shape of the ground stays.
     */
    private static void grass(ServerLevel level, ChunkPos pos, Scarred chunk, int stage) {
        List<BlockPos> turned = new ArrayList<>();
        List<BlockState> into = new ArrayList<>();
        for (int i = 0; i < 256; i++) {
            int kind = chunk.top[i];
            if (chunk.ground[i] == NONE || kind < 0 || kind >= chunk.tops.size()) {
                continue;
            }
            BlockState was = chunk.tops.get(kind);
            if (!was.is(BlockTags.DIRT) || was.is(Blocks.DIRT) || was.is(Blocks.COARSE_DIRT)) {
                continue;
            }
            int x = pos.getMinBlockX() + (i >> 4), z = pos.getMinBlockZ() + (i & 15);
            int top = Craters.top(level, x, chunk.ground[i], z, 2, SAME_FLOOR + 2);
            BlockPos at = new BlockPos(x, top, z);
            if (top == Craters.NOTHING || !level.getFluidState(at.above()).isEmpty() || level.getBlockState(at.above()).canOcclude()) {
                continue;
            }
            BlockState now = level.getBlockState(at);
            if (now.is(Blocks.DIRT) || now.is(Blocks.COARSE_DIRT) || now.getBlock() instanceof TornEarthBlock && now.isCollisionShapeFullBlock(level, at)) {
                if (stage >= 2 || level.random.nextInt(3) > 0 && besideGreen(level, at)) {
                    turned.add(at);
                    into.add(was);
                }
            } else if (stage == 2 && level.random.nextInt(4) == 0 && level.getBlockState(at.above()).isAir() && now.is(BlockTags.BASE_STONE_OVERWORLD)) {
                turned.add(at.above());
                into.add(Blocks.MOSS_CARPET.defaultBlockState());
            }
            if (stage >= 2 && was.is(Blocks.GRASS_BLOCK) && level.getBlockState(at.above()).isAir()) {
                int n = level.random.nextInt(stage == 2 ? 6 : 9);
                if (n == 0 || n == 1 && stage == 2) {
                    turned.add(at.above());
                    into.add(level.random.nextInt(7) == 0 ? Blocks.FERN.defaultBlockState() : Blocks.GRASS.defaultBlockState());
                } else if (n == 1) {
                    turned.add(at.above());
                    into.add(flower(level, at.above()));
                }
            }
        }
        for (int i = 0; i < turned.size(); i++) {
            BlockState state = into.get(i);
            if (state.canSurvive(level, turned.get(i))) {
                level.setBlock(turned.get(i), state, Block.UPDATE_CLIENTS);
            }
        }
    }

    private static boolean besideGreen(ServerLevel level, BlockPos at) {
        for (BlockPos near : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 2, 1))) {
            BlockState state = level.getBlockState(near);
            if (state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.PODZOL) || state.is(Blocks.MYCELIUM) || state.is(Blocks.MOSS_BLOCK)) {
                return true;
            }
        }
        return false;
    }

    /** One that grows wild here (as bone meal would bring it up), else a dandelion. */
    private static BlockState flower(ServerLevel level, BlockPos at) {
        var wild = level.getBiome(at).value().getGenerationSettings().getFlowerFeatures();
        if (!wild.isEmpty() && wild.get(level.random.nextInt(wild.size())).config() instanceof net.minecraft.world.level.levelgen.feature.configurations.RandomPatchConfiguration patch
                && patch.feature().value().feature().value().config() instanceof net.minecraft.world.level.levelgen.feature.configurations.SimpleBlockConfiguration simple) {
            BlockState state = simple.toPlace().getState(level.random, at);
            if (!(state.getBlock() instanceof net.minecraft.world.level.block.DoublePlantBlock)) {
                return state;
            }
        }
        return Blocks.DANDELION.defaultBlockState();
    }

    // ---------------------------------------------------------------- saving

    private static GroundMemory load(CompoundTag tag, HolderLookup<Block> blocks) {
        GroundMemory memory = new GroundMemory();
        for (Tag each : tag.getList("chunks", Tag.TAG_COMPOUND)) {
            CompoundTag saved = (CompoundTag) each;
            Scarred chunk = new Scarred();
            int[] ground = saved.getIntArray("ground");
            byte[] top = saved.getByteArray("top");
            for (int i = 0; i < 256 && i < ground.length && i < top.length; i++) {
                chunk.ground[i] = (short) ground[i];
                chunk.top[i] = top[i];
            }
            saved.getList("tops", Tag.TAG_COMPOUND).forEach(t -> chunk.tops.add(NbtUtils.readBlockState(blocks, (CompoundTag) t)));
            chunk.since = saved.getLong("since");
            chunk.green = saved.getInt("green");
            memory.chunks.put(saved.getLong("at"), chunk);
        }
        return memory;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        chunks.forEach((at, chunk) -> {
            CompoundTag saved = new CompoundTag();
            int[] ground = new int[256];
            for (int i = 0; i < 256; i++) {
                ground[i] = chunk.ground[i];
            }
            ListTag tops = new ListTag();
            chunk.tops.forEach(state -> tops.add(NbtUtils.writeBlockState(state)));
            saved.putLong("at", at);
            saved.putIntArray("ground", ground);
            saved.putByteArray("top", chunk.top.clone());
            saved.put("tops", tops);
            saved.putLong("since", chunk.since);
            saved.putInt("green", chunk.green);
            list.add(saved);
        });
        tag.put("chunks", list);
        return tag;
    }

    static BlockState slab(Block block) {
        return block.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
    }
}
