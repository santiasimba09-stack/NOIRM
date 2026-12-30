package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.player.ShinobiCapability;
import com.noirm.world.Land;
import com.noirm.world.village.Settlers;
import com.noirm.world.village.VillageLoot;
import com.noirm.world.village.VillagePalette;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The holes in the world, remembered for good. Each has a name (whose it is, or what stood there), and a map shows it. For a day it smokes; water that lay
 * beside it finds its way in over the days that follow; after ten days somebody puts up a tent at its edge, after forty there are houses; and over months the
 * grass comes back. The shape never heals.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RinneScars extends SavedData {
    private static final String NAME = "noirm_scars";
    /** Smaller holes are nobody's business. */
    static final float LEAST = 16f;
    private static final int SMOKES = 24000;
    /** Days: the water begins to rise and has risen; the first tents; the houses; the grass begins and has done what it can. */
    static final int LAKE_FROM = 1, LAKE_FULL = 8, TENTS = 10, HOUSES = 40, GREEN_FROM = 7, GREEN_FULL = 80;
    private static final int COLUMNS_PER_TICK = 220, SEARCHES = 3;

    public static final class Scar {
        int id;
        String dimension = "";
        Vec3 at = Vec3.ZERO;
        float ground, depth, heat;
        RinneCrater.Kind kind = RinneCrater.Kind.ROCK;
        UUID by = new UUID(0, 0);
        String who = "", village = "";
        long day, born;
        /** How high water stands beside it (NONE: there is none). */
        int water = NONE;
        boolean tents, houses;
        long passed = -1;
        final List<BlockPos> embers = new ArrayList<>(), spots = new ArrayList<>();
        VillagePalette palette = VillagePalette.LEAF;
        private RinneCrater shape;
        private int cursor = -1;
        private RinneScars all;

        static final int NONE = Integer.MIN_VALUE;

        /** What people call it. */
        public Component named() {
            return village.isEmpty() ? Component.translatable(heat > 0.45f ? "scar.noirm.fallen" : "scar.noirm.hollow", who) : Component.translatable("scar.noirm.grave", Component.translatable(village));
        }

        /** And what they add when they say it to somebody who has never heard of it. */
        Component told() {
            return Component.translatable(village.isEmpty() ? "scar.noirm.day" : "scar.noirm.day.village", who, day);
        }

        /** Something lies under the rubble at {@code pos}. */
        void spot(BlockPos pos) {
            spots.add(pos);
            all.setDirty();
        }

        RinneCrater shape() {
            if (shape == null) {
                shape = new RinneCrater(at, ground, depth, heat, kind);
            }
            return shape;
        }

        double far(Vec3 from) {
            return Math.sqrt((from.x - at.x) * (from.x - at.x) + (from.z - at.z) * (from.z - at.z));
        }

        public Vec3 at() {
            return at;
        }

        public float ground() {
            return ground;
        }

        public UUID by() {
            return by;
        }
    }

    private final List<Scar> scars = new ArrayList<>();
    private int next;
    /** Who has been told which name, and when. */
    private static final Map<UUID, long[]> TOLD = new HashMap<>();
    private static final Map<BlockPos, Integer> SEARCHED = new HashMap<>();
    private static final Method MARK = mark();

    public static RinneScars of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(RinneScars::load, RinneScars::new, NAME);
    }

    public Collection<Scar> all() {
        return scars;
    }

    public List<Scar> by(UUID who) {
        return scars.stream().filter(s -> s.by.equals(who)).toList();
    }

    /** The village {@code who} broke last, as a translation key ("": none). */
    public String lastVillage(UUID who) {
        String out = "";
        for (Scar scar : scars) {
            out = scar.by.equals(who) && !scar.village.isEmpty() ? scar.village : out;
        }
        return out;
    }

    /** The hole {@code at} lies in, or null. */
    public Scar at(ServerLevel level, Vec3 at) {
        String dimension = level.dimension().location().toString();
        return scars.stream().filter(s -> s.dimension.equals(dimension) && s.far(at) < s.ground * 1.05f).findFirst().orElse(null);
    }

    /** The last one {@code who} left. */
    Scar last(UUID who) {
        Scar out = null;
        for (Scar scar : scars) {
            out = scar.by.equals(who) ? scar : out;
        }
        return out;
    }

    /** Forty days pass over what {@code who} broke, in one night: people move back, and the grass with them. Where that is (null: nowhere). */
    Component livesAgain(ServerLevel level, UUID who) {
        Component where = null;
        for (Scar scar : scars) {
            if (scar.by.equals(who) && !scar.village.isEmpty()) {
                scar.day = Math.min(scar.day, level.getDayTime() / 24000L + 1 - HOUSES);
                scar.tents = true;
                where = Component.translatable(scar.village);
            }
        }
        setDirty();
        return where;
    }

    // ---------------------------------------------------------------- one more

    /** {@code caster} has just made this one ({@code built}: how many blocks of houses went). Null: too small, or it heals. */
    Scar made(ServerLevel level, LivingEntity caster, Vec3 at, RinneCrater crater, int water, List<BlockPos> embers, int built) {
        if (crater.ground < LEAST || !com.noirm.world.Destruction.scars(level) || !com.noirm.world.Destruction.enabled(level)) {
            return null;
        }
        VillageAwe.Village village = null;
        for (int i = 0; i < 9 && village == null; i++) {
            village = VillageAwe.at(level, BlockPos.containing(at).offset((int) ((i % 3 - 1) * crater.ground * 0.7f), 0, (int) ((i / 3 - 1) * crater.ground * 0.7f)));
        }
        Scar scar = new Scar();
        scar.all = this;
        scar.id = next++;
        scar.dimension = level.dimension().location().toString();
        scar.at = at;
        scar.ground = crater.ground;
        scar.depth = crater.depth;
        scar.heat = crater.heat;
        scar.kind = crater.kind;
        scar.shape = crater;
        scar.born = level.getGameTime();
        scar.day = level.getDayTime() / 24000L + 1;
        scar.water = water;
        scar.embers.addAll(embers);
        if (caster != null) {
            scar.by = caster.getUUID();
            scar.who = caster.getName().getString();
        }
        if (village != null) {
            scar.palette = village.palette();
        }
        // a second one on top of the first is the same place
        for (Scar old : List.copyOf(scars)) {
            if (old.dimension.equals(scar.dimension) && old.far(at) < Math.max(old.ground, scar.ground) * 0.55f) {
                if (old.ground > scar.ground) {
                    old.spots.addAll(scar.spots);
                    old.embers.addAll(embers);
                    old.born = scar.born;
                    scar = old;
                } else {
                    scar.village = old.village;
                    scars.remove(old);
                }
            }
        }
        if (!scars.contains(scar)) {
            scars.add(scar);
        }
        boolean broke = scar.village.isEmpty() && village != null && built > 400 && breaks(level, village, scar);
        if (broke) {
            scar.village = name(village);
        }
        if (caster instanceof ServerPlayer player) {
            float wide = crater.ground * 2;
            ShinobiCapability.get(player).ifPresent(data -> {
                RinneData rinne = data.eyes().rinne();
                if (crater.heat < 0.45f) {
                    rinne.did(RinneDeed.CRATERS, 1);
                }
                rinne.most(RinneDeed.WIDEST, Math.round(wide));
                if (broke) {
                    rinne.did(RinneDeed.VILLAGES, 1);
                }
            });
        }
        setDirty();
        if (caster instanceof ServerPlayer player && village != null) {
            RinneReckoning.broken(level, player, village, built, broke);
            if (built > 60) {
                RinneCompany.sees(player, "broke");
            }
        }
        return scar;
    }

    /** Is so much of {@code village} gone that nobody will call it by its name any more? A hidden village takes more than one hole, unless it is a great one. */
    private boolean breaks(ServerLevel level, VillageAwe.Village village, Scar last) {
        double gone = 0;
        for (Scar scar : scars) {
            double far = scar.far(Vec3.atCenterOf(village.centre()));
            if (scar.dimension.equals(last.dimension) && far < village.wall() + scar.ground * 0.5) {
                gone += scar.ground * scar.ground * (far < scar.ground ? 2 : 1); // (its heart weighs double)
            }
        }
        return gone / ((double) village.wall() * village.wall()) > (village.wall() > 150 ? 0.09 : 0.3);
    }

    static String name(VillageAwe.Village village) {
        return "place.noirm." + village.palette().name().toLowerCase(java.util.Locale.ROOT) + (village.wall() > 150 ? ".hidden" : village.wall() > 30 ? ".town" : ".outpost");
    }

    // ---------------------------------------------------------------- as time goes by

    @SubscribeEvent
    public static void scarsTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || level.players().isEmpty()) {
            return;
        }
        RinneScars all = of(level.getServer());
        if (all.scars.isEmpty()) {
            return;
        }
        String dimension = level.dimension().location().toString();
        long now = level.getGameTime();
        for (Scar scar : List.copyOf(all.scars)) {
            if (!scar.dimension.equals(dimension)) {
                continue;
            }
            if (scar.cursor >= 0) {
                all.pass(level, scar);
            }
            if ((now + scar.id * 7L) % 20 != 0) {
                continue;
            }
            List<ServerPlayer> near = level.players().stream().filter(p -> scar.far(p.position()) < scar.ground + 170).toList();
            if (!near.isEmpty()) {
                all.near(level, scar, near, now);
            }
        }
        if (now % 20 == 11) {
            for (ServerPlayer player : level.players()) {
                all.mark(level, player, player.getMainHandItem(), dimension);
                all.mark(level, player, player.getOffhandItem(), dimension);
            }
        }
    }

    private void near(ServerLevel level, Scar scar, List<ServerPlayer> near, long now) {
        long age = now - scar.born;
        RandomSource random = level.random;
        if (age < SMOKES && !scar.embers.isEmpty()) {
            int many = 7 - (int) (5 * age / SMOKES);
            for (int i = 0; i < many; i++) {
                BlockPos at = scar.embers.get(random.nextInt(scar.embers.size()));
                near.forEach(p -> level.sendParticles(p, ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, true, at.getX() + 0.5, at.getY() + 1.2, at.getZ() + 0.5, 1, 0.6, 0.1, 0.6, 0.004));
                if (i < 2) {
                    near.forEach(p -> level.sendParticles(p, ParticleTypes.LARGE_SMOKE, true, at.getX() + 0.5, at.getY() + 1.2, at.getZ() + 0.5, 3, 0.7, 0.1, 0.7, 0.02));
                }
            }
        } else if (age >= SMOKES && !scar.embers.isEmpty()) { // it has gone cold
            if (scar.embers.removeIf(at -> Land.ready(level, at) && cools(level, at))) {
                setDirty();
            }
        }
        for (ServerPlayer player : near) {
            if (age > 1200 && scar.far(player.position()) < scar.ground * 1.02f && Math.abs(player.getY() - scar.at.y) < 40) {
                long[] told = TOLD.computeIfAbsent(player.getUUID(), id -> new long[] {-1, -9999});
                if ((told[0] != scar.id || now - told[1] > 12000) && !Rinnegan.isOpen(player)) {
                    player.connection.send(new ClientboundSetTitlesAnimationPacket(14, 60, 26));
                    player.connection.send(new ClientboundSetSubtitleTextPacket(scar.told().copy().withStyle(ChatFormatting.GRAY)));
                    player.connection.send(new ClientboundSetTitleTextPacket(scar.named().copy().withStyle(ChatFormatting.WHITE)));
                }
                told[0] = scar.id;
                told[1] = now;
            }
            for (BlockPos spot : scar.spots) {
                if (spot.distToCenterSqr(player.position()) < 100) { // something glints between the stones
                    level.sendParticles(player, ParticleTypes.WAX_OFF, false, spot.getX() + 0.5, spot.getY() + 1.1, spot.getZ() + 0.5, 2, 0.6, 0.4, 0.6, 0.0);
                    if (spot.distToCenterSqr(player.position()) < 9 && player.getMainHandItem().isEmpty() && now % 60 == 0) {
                        player.displayClientMessage(Component.translatable("message.noirm.rubble.look"), true);
                    }
                }
            }
        }
        long days = level.getDayTime() / 24000L + 1 - scar.day;
        if (days > scar.passed && scar.cursor < 0 && age > 2400 && near.stream().anyMatch(p -> scar.far(p.position()) < scar.ground + 60)) {
            scar.passed = days;
            scar.cursor = 0;
            setDirty();
        }
    }

    private static boolean cools(ServerLevel level, BlockPos at) {
        if (level.getBlockState(at).is(Blocks.MAGMA_BLOCK)) {
            level.setBlock(at, Blocks.BLACKSTONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        return true;
    }

    /** Once a day somebody is near, every column is looked at: a little more water, a little more grass. */
    private void pass(ServerLevel level, Scar scar) {
        int r = Mth.ceil(scar.ground * 1.3f), wide = 2 * r + 1, cx = Mth.floor(scar.at.x), cz = Mth.floor(scar.at.z);
        for (int i = 0; i < COLUMNS_PER_TICK; i++, scar.cursor++) {
            if (scar.cursor >= wide * wide) {
                scar.cursor = -1;
                settle(level, scar);
                return;
            }
            int x = cx - r + scar.cursor % wide, z = cz - r + scar.cursor / wide;
            if (Land.chunkReady(level, x >> 4, z >> 4)) {
                column(level, scar, x, z);
            }
        }
    }

    private static float share(long days, int from, int full) {
        return Mth.clamp((days - from) / (float) (full - from), 0f, 1f);
    }

    private void column(ServerLevel level, Scar scar, int x, int z) {
        RinneCrater shape = scar.shape();
        float u = shape.out(x, z);
        if (u > 1.3f) {
            return;
        }
        if (scar.water != Scar.NONE && u <= 1f) {
            float rises = share(scar.passed, LAKE_FROM, LAKE_FULL);
            int low = Mth.floor(scar.at.y - scar.depth) - 2, top = Mth.floor(Mth.lerp(rises, low, scar.water - 1f));
            if (rises > 0) {
                BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, top, z);
                for (int y = top; y >= low - 6 && level.getBlockState(p.set(x, y, z)).canBeReplaced(); y--) {
                    if (!level.getFluidState(p).isSource()) {
                        level.setBlock(p, Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    }
                }
            }
        }
        float green = share(scar.passed, GREEN_FROM, GREEN_FULL) * (scar.kind == RinneCrater.Kind.ROCK ? 0.86f : 0.5f) * Mth.clamp(0.55f + 0.7f * u, 0f, 1f);
        // it begins in patches, and the patches grow
        float mine = 0.55f * shape.chance(Mth.floor(x / 5f), Mth.floor(z / 5f), 30) + 0.45f * shape.chance(x, z, 31);
        if (green <= 0 || mine > green) {
            return;
        }
        int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
        BlockPos top = new BlockPos(x, y, z);
        BlockState state = level.getBlockState(top);
        if (!bare(state) || !level.getFluidState(top.above()).isEmpty()) {
            return;
        }
        float luck = shape.chance(x, z, 32);
        switch (scar.kind) {
            case SAND -> {
                level.setBlock(top, Blocks.SAND.defaultBlockState(), Block.UPDATE_ALL);
                if (luck < 0.03f) {
                    level.setBlock(top.above(), Blocks.DEAD_BUSH.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
            case ICE -> {
                level.setBlock(top, Blocks.SNOW_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
                if (luck < 0.012f) {
                    level.setBlock(top, Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
                    level.setBlock(top.above(), Blocks.SPRUCE_SAPLING.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
            case ROCK -> {
                level.setBlock(top, (luck > 0.9f ? Blocks.MOSS_BLOCK : Blocks.GRASS_BLOCK).defaultBlockState(), Block.UPDATE_ALL);
                Block plant = luck < 0.34f ? Blocks.GRASS : luck < 0.39f ? Blocks.FERN : luck < 0.405f ? Blocks.POPPY : luck < 0.415f ? Blocks.OXEYE_DAISY : luck < 0.43f ? luck < 0.422f ? Blocks.BIRCH_SAPLING : Blocks.OAK_SAPLING : null;
                if (plant != null) {
                    level.setBlock(top.above(), plant.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
        }
    }

    private static boolean bare(BlockState state) {
        return state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(Blocks.COBBLESTONE) || state.is(Blocks.GRAVEL) || state.is(Blocks.COARSE_DIRT) || state.is(Blocks.ROOTED_DIRT) || state.is(Blocks.DIRT) || state.is(Blocks.TUFF)
                || state.is(Blocks.BLACKSTONE) || state.is(Blocks.BASALT) || state.is(Blocks.COBBLED_DEEPSLATE) || state.is(Blocks.SANDSTONE) || state.is(Blocks.SMOOTH_SANDSTONE) || state.is(Blocks.PACKED_MUD) || state.is(Blocks.PACKED_ICE)
                || state.is(Blocks.CUT_SANDSTONE) || state.is(BlockTags.TERRACOTTA);
    }

    /** People come back to every place in the end. */
    private void settle(ServerLevel level, Scar scar) {
        RandomSource random = RandomSource.create(scar.id * 31L + scar.day);
        if (scar.passed >= TENTS && !scar.tents) {
            for (int i = 0; i < 60 && !scar.tents; i++) {
                BlockPos at = beside(scar, random, 1.24f + 0.3f * random.nextFloat());
                scar.tents = Land.chunkReady(level, at.getX() >> 4, at.getZ() >> 4) && Settlers.camp(level, at, scar.palette, random) > 0;
            }
        } else if (scar.passed >= HOUSES && scar.tents && !scar.houses) {
            int stand = 0;
            for (int i = 0; i < 90 && stand < 5; i++) {
                BlockPos at = beside(scar, random, 1.26f + 0.34f * random.nextFloat());
                double dx = scar.at.x - at.getX(), dz = scar.at.z - at.getZ();
                Direction front = Math.abs(dx) > Math.abs(dz) ? dx > 0 ? Direction.EAST : Direction.WEST : dz > 0 ? Direction.SOUTH : Direction.NORTH;
                if (Land.chunkReady(level, at.getX() >> 4, at.getZ() >> 4) && Settlers.house(level, at, front, scar.palette, random)) {
                    stand++;
                }
            }
            scar.houses = stand > 1;
        }
        setDirty();
    }

    private static BlockPos beside(Scar scar, RandomSource random, float u) {
        float a = random.nextFloat() * Mth.TWO_PI, d = scar.shape().edge(Math.round(Mth.cos(a) * 100), Math.round(Mth.sin(a) * 100)) * u;
        return BlockPos.containing(scar.at.x + Mth.cos(a) * d, scar.at.y, scar.at.z + Mth.sin(a) * d);
    }

    // ---------------------------------------------------------------- under the rubble

    @SubscribeEvent
    public static void searches(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getHand() != InteractionHand.MAIN_HAND || !player.getMainHandItem().isEmpty()) {
            return;
        }
        ServerLevel level = player.serverLevel();
        RinneScars all = of(level.getServer());
        String dimension = level.dimension().location().toString();
        for (Scar scar : all.scars) {
            if (scar.spots.isEmpty() || !scar.dimension.equals(dimension) || scar.far(player.position()) > scar.ground * 2 + 8) {
                continue;
            }
            BlockPos spot = scar.spots.stream().filter(s -> s.distSqr(event.getPos()) < 8).findFirst().orElse(null);
            if (spot == null) {
                continue;
            }
            BlockPos at = event.getPos();
            BlockState state = level.getBlockState(at);
            player.swing(InteractionHand.MAIN_HAND, true);
            level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, state), at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, 14, 0.4, 0.2, 0.4, 0.05);
            level.playSound(null, at, state.getSoundType(level, at, player).getHitSound(), SoundSource.PLAYERS, 1f, 0.7f + 0.15f * level.random.nextFloat());
            int n = SEARCHED.merge(spot, 1, Integer::sum);
            if (n >= SEARCHES) {
                SEARCHED.remove(spot);
                scar.spots.remove(spot);
                all.setDirty();
                all.find(level, player, spot);
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }
    }

    private void find(ServerLevel level, ServerPlayer player, BlockPos at) {
        RandomSource random = level.random;
        ResourceLocation[] tables = {VillageLoot.HOUSE, VillageLoot.HOUSE, VillageLoot.KITCHEN, VillageLoot.STREET, VillageLoot.SHOP, VillageLoot.STOREHOUSE, VillageLoot.SHRINE, VillageLoot.ARMORY};
        List<ItemStack> found = level.getServer().getLootData().getLootTable(tables[random.nextInt(tables.length)]).getRandomItems(new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(at)).create(LootContextParamSets.CHEST));
        int many = 0;
        for (ItemStack one : found) {
            if (many < 2 + random.nextInt(2)) {
                Block.popResource(level, at.above(), one);
                many++;
            }
        }
        level.playSound(null, at, SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.8f, 0.7f);
        player.displayClientMessage(Component.translatable(many == 0 ? "message.noirm.rubble.nothing" : "message.noirm.rubble.found." + random.nextInt(4)), true);
    }

    // ---------------------------------------------------------------- on a map

    private static Method mark() {
        try {
            return ObfuscationReflectionHelper.findMethod(MapItemSavedData.class, "m_77937_", MapDecoration.Type.class, LevelAccessor.class, String.class, double.class, double.class, double.class, Component.class);
        } catch (RuntimeException e) {
            Noirm.LOGGER.warn("NOIRM: maps don't show the great holes", e);
            return null;
        }
    }

    private void mark(ServerLevel level, ServerPlayer player, ItemStack stack, String dimension) {
        if (MARK == null || !stack.is(Items.FILLED_MAP)) {
            return;
        }
        MapItemSavedData map = MapItem.getSavedData(stack, level);
        if (map == null || map.dimension != level.dimension()) {
            return;
        }
        int half = 64 << map.scale;
        for (Scar scar : scars) {
            if (scar.dimension.equals(dimension) && Math.abs(scar.at.x - map.centerX) < half && Math.abs(scar.at.z - map.centerZ) < half) {
                try {
                    MARK.invoke(map, MapDecoration.Type.RED_X, level, "noirm-scar-" + scar.id, scar.at.x, scar.at.z, 180.0, Component.translatable("scar.noirm.map", scar.named(), scar.who, scar.day));
                } catch (ReflectiveOperationException e) {
                    Noirm.LOGGER.debug("NOIRM: a hole that can't be drawn on a map", e);
                }
            }
        }
    }

    // ---------------------------------------------------------------- kept

    private static RinneScars load(CompoundTag tag) {
        RinneScars out = new RinneScars();
        out.next = tag.getInt("Next");
        for (Tag t : tag.getList("Scars", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) t;
            Scar scar = new Scar();
            scar.all = out;
            scar.id = one.getInt("Id");
            scar.dimension = one.getString("In");
            scar.at = new Vec3(one.getDouble("X"), one.getDouble("Y"), one.getDouble("Z"));
            scar.ground = one.getFloat("Ground");
            scar.depth = one.getFloat("Depth");
            scar.heat = one.getFloat("Heat");
            scar.kind = RinneCrater.Kind.values()[Math.floorMod(one.getInt("Kind"), RinneCrater.Kind.values().length)];
            scar.by = one.getUUID("By");
            scar.who = one.getString("Who");
            scar.village = one.getString("Village");
            scar.palette = VillagePalette.values()[Math.floorMod(one.getInt("Palette"), VillagePalette.values().length)];
            scar.day = one.getLong("Day");
            scar.born = one.getLong("Born");
            scar.water = one.contains("Water") ? one.getInt("Water") : Scar.NONE;
            scar.tents = one.getBoolean("Tents");
            scar.houses = one.getBoolean("Houses");
            scar.passed = one.getLong("Passed");
            for (long p : one.getLongArray("Embers")) {
                scar.embers.add(BlockPos.of(p));
            }
            for (long p : one.getLongArray("Spots")) {
                scar.spots.add(BlockPos.of(p));
            }
            out.scars.add(scar);
        }
        return out;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putInt("Next", next);
        ListTag list = new ListTag();
        for (Scar scar : scars) {
            CompoundTag one = new CompoundTag();
            one.putInt("Id", scar.id);
            one.putString("In", scar.dimension);
            one.putDouble("X", scar.at.x);
            one.putDouble("Y", scar.at.y);
            one.putDouble("Z", scar.at.z);
            one.putFloat("Ground", scar.ground);
            one.putFloat("Depth", scar.depth);
            one.putFloat("Heat", scar.heat);
            one.putInt("Kind", scar.kind.ordinal());
            one.putUUID("By", scar.by);
            one.putString("Who", scar.who);
            one.putString("Village", scar.village);
            one.putInt("Palette", scar.palette.ordinal());
            one.putLong("Day", scar.day);
            one.putLong("Born", scar.born);
            if (scar.water != Scar.NONE) {
                one.putInt("Water", scar.water);
            }
            one.putBoolean("Tents", scar.tents);
            one.putBoolean("Houses", scar.houses);
            one.putLong("Passed", scar.passed);
            one.putLongArray("Embers", scar.embers.stream().mapToLong(BlockPos::asLong).toArray());
            one.putLongArray("Spots", scar.spots.stream().mapToLong(BlockPos::asLong).toArray());
            list.add(one);
        }
        tag.put("Scars", list);
        return tag;
    }

    @SubscribeEvent
    public static void scarsStopped(ServerStoppedEvent event) {
        TOLD.clear();
        SEARCHED.clear();
    }
}
