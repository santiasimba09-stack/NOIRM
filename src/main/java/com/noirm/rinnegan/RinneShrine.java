package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.entity.SparringNinja;
import com.noirm.gametest.TestWorld;
import com.noirm.player.ShinobiCapability;
import com.noirm.registry.NoirmBlocks;
import com.noirm.world.Land;
import com.noirm.world.village.VillagePalette;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Where a village prays to somebody, something begins to stand (docs/WAVE_RINNEGAN_2.md, answer 74): first a stone with an eye on it and two candles, then a
 * floor and four posts, and in the end a small house with ringed eyes over its door. People go there by themselves. Not everybody likes that.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RinneShrine extends SavedData {
    private static final String NAME = "noirm_rinne_shrines", ENEMY = "noirm_shrine_enemy";
    /** Days of prayer until each part stands. */
    private static final int[] DAYS = {1, 3, 6};
    private static final int HALF = 3, SPOTS = 3000;
    /** How far from it people come to pray, how near its owner has to be for it to help them, and what it gives them a second. */
    private static final double CALLS = 30, HELPS = 9;
    private static final float GIVES = 0.02f;
    /** One day of prayer in so many, somebody comes to break it. */
    private static final int HATED = 7;

    static final class Shrine {
        long village;
        BlockPos at = BlockPos.ZERO;
        Direction front = Direction.SOUTH;
        VillagePalette palette = VillagePalette.LEAF;
        UUID of = new UUID(0, 0);
        int days, stage;
    }

    private final List<Shrine> all = new ArrayList<>();

    static RinneShrine of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(RinneShrine::load, RinneShrine::new, NAME);
    }

    private Shrine find(BlockPos centre, UUID who) {
        return all.stream().filter(s -> s.village == centre.asLong() && s.of.equals(who)).findFirst().orElse(null);
    }

    /** One more day somebody prayed in {@code village}. */
    static void grows(ServerLevel level, VillageAwe.Village village, ServerPlayer player) {
        RinneShrine shrines = of(level.getServer());
        Shrine one = shrines.find(village.centre(), player.getUUID());
        if (one == null) {
            one = site(level, village, player);
            if (one == null) {
                return;
            }
            shrines.all.add(one);
        }
        one.days++;
        shrines.setDirty();
        int stage = 0;
        for (int need : DAYS) {
            stage += one.days >= need ? 1 : 0;
        }
        if (stage > one.stage || !stands(level, one)) {
            one.stage = stage;
            Shrine built = one;
            RinneClock.later(level, 160, () -> {
                build(level, built);
                tell(player, built);
            });
        } else if (stage == DAYS.length && level.random.nextInt(HATED) == 0) {
            Shrine hated = one;
            RinneClock.later(level, 400, () -> enemies(level, hated, player));
        }
    }

    /** For the command: all of it, now. */
    public static boolean now(ServerPlayer player) {
        VillageAwe.Village village = VillageAwe.at(player.serverLevel(), player.blockPosition());
        if (village == null) {
            return false;
        }
        RinneShrine shrines = of(player.server);
        Shrine one = shrines.find(village.centre(), player.getUUID());
        if (one == null) {
            one = site(player.serverLevel(), village, player);
            if (one == null) {
                return false;
            }
            shrines.all.add(one);
        }
        one.stage = Math.min(DAYS.length, one.stage + 1);
        one.days = Math.max(one.days, DAYS[one.stage - 1]);
        shrines.setDirty();
        build(player.serverLevel(), one);
        tell(player, one);
        return true;
    }

    private static void tell(ServerPlayer player, Shrine one) {
        player.sendSystemMessage(Component.translatable("message.noirm.rinnegan.shrine." + one.stage, one.at.getX(), one.at.getZ(), com.noirm.master.MasterRoaming.compass(player.blockPosition(), one.at)).withStyle(ChatFormatting.GRAY));
    }

    private static boolean stands(ServerLevel level, Shrine one) {
        return !Land.ready(level, one.at) || level.getBlockState(one.at.above(2)).is(NoirmBlocks.WHEEL_PLAQUE.get());
    }

    // ---------------------------------------------------------------- where

    /** Somewhere open and level near {@code player}, off the road, that nobody has built on. */
    private static Shrine site(ServerLevel level, VillageAwe.Village village, ServerPlayer player) {
        RandomSource random = level.random;
        for (int i = 0; i < SPOTS; i++) { // the nearest one there is; if the whole village is built over, right outside its wall
            double far = 7 + 125.0 * i / SPOTS, a = random.nextDouble() * Math.PI * 2;
            BlockPos column = BlockPos.containing(player.getX() + Math.cos(a) * far, 0, player.getZ() + Math.sin(a) * far);
            if (Math.sqrt(column.atY(village.centre().getY()).distSqr(village.centre())) > village.wall() + (i > SPOTS / 2 ? 26 : -6) || !Land.ready(level, column)) {
                continue;
            }
            BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column).below();
            if (Math.abs(top.getY() - player.getBlockY()) > 14 || !free(level, top, village.palette())) {
                continue;
            }
            Shrine one = new Shrine();
            one.village = village.centre().asLong();
            one.at = top;
            one.of = player.getUUID();
            one.palette = village.palette();
            Vec3 to = player.position().subtract(Vec3.atCenterOf(top));
            one.front = Direction.getNearest(to.x, 0, to.z);
            return one;
        }
        return null;
    }

    private static boolean free(ServerLevel level, BlockPos mid, VillagePalette palette) {
        for (int x = -HALF; x <= HALF; x++) {
            for (int z = -HALF; z <= HALF; z++) {
                BlockPos p = level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE, mid.offset(x, 0, z)).below();
                BlockState state = level.getBlockState(p);
                while (state.canBeReplaced() && p.getY() > mid.getY() - 2) { // (grass and flowers)
                    p = p.below();
                    state = level.getBlockState(p);
                }
                if (Math.abs(p.getY() - mid.getY()) > 1 || state.is(palette.road) || !(state.is(palette.ground) || state.is(net.minecraft.tags.BlockTags.DIRT) || state.is(net.minecraft.tags.BlockTags.SAND)
                        || state.is(Blocks.SNOW_BLOCK))) {
                    return false;
                }
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- what

    private record Draw(ServerLevel level, Shrine one) {
        /** {@code side} to the right, {@code out} towards the front. */
        BlockPos at(int side, int up, int out) {
            Direction right = one.front.getClockWise();
            return one.at.relative(right, side).relative(one.front, out).above(up);
        }

        void set(int side, int up, int out, BlockState state) {
            level.setBlock(at(side, up, out), state, Block.UPDATE_ALL);
        }

        void set(int side, int up, int out, Block block) {
            set(side, up, out, block.defaultBlockState());
        }
    }

    /** Everything up to its stage; whatever stood in that place before (its own last stage) goes. */
    private static void build(ServerLevel level, Shrine one) {
        if (!Land.ready(level, one.at)) {
            return;
        }
        Draw draw = new Draw(level, one);
        VillagePalette p = one.palette;
        BlockState eye = NoirmBlocks.WHEEL_PLAQUE.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, one.front);
        BlockState candles = Blocks.WHITE_CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true);
        if (one.stage >= 2) {
            for (int side = -HALF; side <= HALF; side++) {
                for (int out = -HALF; out <= HALF; out++) {
                    for (int up = 1; up <= 7; up++) {
                        BlockState old = level.getBlockState(draw.at(side, up, out));
                        if (!old.isAir()) {
                            draw.set(side, up, out, Blocks.AIR);
                        }
                    }
                    draw.set(side, 0, out, Math.abs(side) == HALF || Math.abs(out) == HALF ? p.rock : Math.abs(side) == 2 || Math.abs(out) == 2 ? p.carved : p.planks);
                }
            }
            for (int side = -2; side <= 2; side += 4) {
                for (int out = -2; out <= 2; out += 4) {
                    for (int up = 1; up <= 4; up++) {
                        draw.set(side, up, out, p.log);
                    }
                }
            }
        }
        // the stone, and the eye on it
        draw.set(0, 1, -1, p.carved);
        draw.set(0, 2, -1, eye);
        draw.set(-1, 1, -1, candles);
        draw.set(1, 1, -1, candles);
        if (one.stage == 1) {
            draw.set(0, 1, 0, Blocks.POTTED_WHITE_TULIP);
        }
        if (one.stage == 2) {
            for (int k = -1; k <= 1; k++) {
                draw.set(k, 1, -2, p.fence);
                draw.set(-2, 1, k, p.fence);
                draw.set(2, 1, k, p.fence);
                draw.set(k, 4, -2, p.log);
                draw.set(k, 4, 2, p.log);
                draw.set(-2, 4, k, p.log);
                draw.set(2, 4, k, p.log);
            }
        }
        if (one.stage >= 3) {
            Block wall = p.houseWalls.get(0), roof = p.roofs.get(0);
            for (int k = -1; k <= 1; k++) {
                for (int up = 1; up <= 4; up++) {
                    draw.set(k, up, -2, wall);
                    draw.set(-2, up, k, up == 2 && k == 0 ? Blocks.GLASS : wall);
                    draw.set(2, up, k, up == 2 && k == 0 ? Blocks.GLASS : wall);
                }
            }
            // over the door: an eye on each side, and the stone between them
            draw.set(-1, 4, 2, eye);
            draw.set(1, 4, 2, eye);
            draw.set(0, 4, 2, p.paint);
            for (int side = -HALF; side <= HALF; side++) {
                for (int out = -HALF; out <= HALF; out++) {
                    int ring = Math.max(Math.abs(side), Math.abs(out));
                    draw.set(side, 5, out, ring == HALF ? eaves(p, one.front, side, out) : roof.defaultBlockState());
                    if (ring <= 2) {
                        draw.set(side, 6, out, ring == 2 ? eaves(p, one.front, side, out) : roof.defaultBlockState());
                    }
                    if (ring <= 1) {
                        draw.set(side, 7, out, ring == 1 ? tiles(p)[1].defaultBlockState() : p.log.defaultBlockState());
                    }
                }
            }
            draw.set(0, 8, 0, Blocks.LIGHTNING_ROD);
            BlockState lantern = Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true);
            draw.set(0, 4, 0, lantern);
            draw.set(-HALF, 4, HALF, lantern);
            draw.set(HALF, 4, HALF, lantern);
            draw.set(0, 1, 0, Blocks.PURPLE_CARPET);
            draw.set(0, 1, 1, Blocks.PURPLE_CARPET);
            draw.set(-1, 1, 1, Blocks.POTTED_WHITE_TULIP);
            draw.set(1, 1, 1, Blocks.POTTED_ALLIUM);
            draw.set(0, 0, HALF, p.slab.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.DOUBLE));
        }
        Vec3 mid = Vec3.atCenterOf(one.at.above(2));
        level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, mid.x, mid.y, mid.z, 24, 2, 1.2, 2, 0.01);
        level.playSound(null, one.at, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 1.6f, 0.7f);
        Rinnegan.ripple(level, Vec3.atBottomCenterOf(one.at.above()).add(0, 0.05, 0), 0.4f, 7f, 40, 0.5f, 0.4f, 0xB9A4FF, RinnePackets.Ripple.FLAT);
    }

    /** What the roof is tiled with: steps and slabs of one colour. */
    private static Block[] tiles(VillagePalette p) {
        return switch (p) {
            case LEAF -> new Block[] {Blocks.MANGROVE_STAIRS, Blocks.MANGROVE_SLAB};
            case SAND -> new Block[] {Blocks.RED_SANDSTONE_STAIRS, Blocks.RED_SANDSTONE_SLAB};
            case SNOW, CLOUD -> new Block[] {Blocks.WARPED_STAIRS, Blocks.WARPED_SLAB};
            case MIST -> new Block[] {Blocks.DARK_PRISMARINE_STAIRS, Blocks.DARK_PRISMARINE_SLAB};
            case STONE -> new Block[] {Blocks.BRICK_STAIRS, Blocks.BRICK_SLAB};
        };
    }

    /** A step of the roof that looks outwards; its corners look along the longer way. */
    private static BlockState eaves(VillagePalette p, Direction front, int side, int out) {
        Direction right = front.getClockWise();
        Direction in = Math.abs(out) >= Math.abs(side) ? out > 0 ? front.getOpposite() : front : side > 0 ? right.getOpposite() : right;
        if (Math.abs(side) == Math.abs(out)) {
            return tiles(p)[1].defaultBlockState();
        }
        return tiles(p)[0].defaultBlockState().setValue(StairBlock.FACING, in).setValue(StairBlock.HALF, Half.BOTTOM);
    }

    // ---------------------------------------------------------------- those who go there

    @SubscribeEvent
    public static void shrineTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || level.getGameTime() % 20 != 9 || TestWorld.isTestServer(level.getServer())) {
            return;
        }
        RinneShrine shrines = of(level.getServer());
        for (Shrine one : shrines.all) {
            if (one.stage == 0 || !level.isPositionEntityTicking(one.at)) {
                continue;
            }
            if (level.getPlayerByUUID(one.of) instanceof ServerPlayer player && player.distanceToSqr(Vec3.atCenterOf(one.at)) < HELPS * HELPS && one.stage == DAYS.length) {
                ShinobiCapability.get(player).filter(d -> d.getChakra() < d.getMaxChakra()).ifPresent(d -> {
                    d.setChakra(Math.min(d.getMaxChakra(), d.getChakra() + d.getMaxChakra() * GIVES));
                    level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, one.at.getX() + 0.5, one.at.getY() + 2.4, one.at.getZ() + 0.5, 2, 0.6, 0.4, 0.6, 0.01);
                });
            }
            if (level.isDay() && level.getGameTime() % 600 < 20 && level.getNearestPlayer(one.at.getX(), one.at.getY(), one.at.getZ(), 48, false) != null) {
                visits(level, one);
            }
        }
    }

    /** One or two of them walk over, kneel for a while, and go back to what they were doing. */
    private static void visits(ServerLevel level, Shrine one) {
        List<SparringNinja> near = level.getEntitiesOfClass(SparringNinja.class, new AABB(one.at).inflate(CALLS, 10, CALLS), n -> n.isResident() && n.isAlive() && !n.isBaby() && !n.isNoAi() && n.getTarget() == null
                && !n.isYielded() && !n.isPassenger() && !RinneNpcs.has(n));
        for (int i = 0; i < 2 && !near.isEmpty(); i++) {
            SparringNinja who = near.remove(level.random.nextInt(near.size()));
            Vec3 spot = Vec3.atBottomCenterOf(one.at.relative(one.front, HALF + 1).relative(one.front.getClockWise(), i * 2 - 1).above());
            for (int t = 0; t < 42; t++) {
                RinneClock.later(level, 1 + t * 10, () -> {
                    if (who.isAlive() && who.getTarget() == null && who.position().distanceTo(spot) > 1.8) {
                        who.getNavigation().moveTo(spot.x, spot.y, spot.z, 0.7);
                    }
                });
            }
            RinneClock.later(level, 430, () -> {
                if (who.isAlive() && who.getTarget() == null && who.position().distanceTo(spot) < 4) {
                    who.getNavigation().stop();
                    Vec3 to = Vec3.atCenterOf(one.at).subtract(who.position());
                    float yaw = (float) Math.toDegrees(net.minecraft.util.Mth.atan2(-to.x, to.z));
                    who.setYRot(yaw);
                    who.setYBodyRot(yaw);
                    who.setYHeadRot(yaw);
                    RinneArts.pose(who, "pray", VillageAwe.PRAYER);
                    Voices.say(who, "village.noirm.shrine.pray", 4, 80);
                }
            });
        }
    }

    // ---------------------------------------------------------------- those who hate it

    /** Three of them, for the shrine and for whoever kneels in front of it. */
    static void enemies(ServerLevel level, Shrine one, ServerPlayer player) {
        if (!level.isPositionEntityTicking(one.at) || !player.isAlive()) {
            return;
        }
        BlockPos from = RinneFate.spot(level, one.at, level.random, 12, 20);
        if (from == null) {
            return;
        }
        SparringNinja prey = level.getEntitiesOfClass(SparringNinja.class, new AABB(one.at).inflate(CALLS), n -> n.isResident() && n.isAlive() && !n.isBaby()).stream()
                .min(java.util.Comparator.comparingDouble(n -> n.distanceToSqr(Vec3.atCenterOf(one.at)))).orElse(null);
        for (int i = 0; i < 3; i++) {
            BlockPos at = RinneFate.ground(level, from.offset(i * 2 - 2, 0, 0));
            SparringNinja enemy = RinneFate.somebody(level, at == null ? from : at, 45 + level.random.nextInt(25), null, null, null);
            if (enemy != null) {
                enemy.getPersistentData().putUUID(ENEMY, player.getUUID());
                level.addFreshEntity(enemy);
                RinneFate.flicker(level, enemy);
                enemy.setTarget(prey != null ? prey : player);
                if (i == 0) {
                    RinneNpcs.say(level, enemy, "shrine.enemy");
                }
            }
        }
        player.sendSystemMessage(Component.translatable("message.noirm.rinnegan.shrine.enemy").withStyle(ChatFormatting.RED));
    }

    @SubscribeEvent
    public static void shrineSaved(LivingDeathEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel level) || !event.getEntity().getPersistentData().hasUUID(ENEMY)
                || !(level.getPlayerByUUID(event.getEntity().getPersistentData().getUUID(ENEMY)) instanceof ServerPlayer player)) {
            return;
        }
        boolean more = !level.getEntitiesOfClass(SparringNinja.class, event.getEntity().getBoundingBox().inflate(60), n -> n != event.getEntity() && n.isAlive() && !n.isYielded() && n.getPersistentData().hasUUID(ENEMY)).isEmpty();
        VillageAwe.Village village = VillageAwe.at(level, event.getEntity().blockPosition());
        if (!more) {
            player.sendSystemMessage(Component.translatable("message.noirm.rinnegan.shrine.saved").withStyle(ChatFormatting.GREEN));
            var built = village == null ? null : com.noirm.world.village.BuiltVillages.of(level).at(village.centre());
            if (built != null) {
                com.noirm.heart.Standing standing = com.noirm.heart.Standing.of(level);
                standing.set(player.getUUID(), built, Math.min(100, standing.get(player.getUUID(), built) + 6));
            }
        }
    }

    // ---------------------------------------------------------------- kept

    private static RinneShrine load(CompoundTag tag) {
        RinneShrine shrines = new RinneShrine();
        for (Tag t : tag.getList("Shrines", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            Shrine one = new Shrine();
            one.village = c.getLong("Village");
            one.at = BlockPos.of(c.getLong("At"));
            one.front = Direction.from2DDataValue(c.getInt("Front"));
            one.palette = VillagePalette.values()[Math.floorMod(c.getInt("Palette"), VillagePalette.values().length)];
            one.of = c.getUUID("Of");
            one.days = c.getInt("Days");
            one.stage = c.getInt("Stage");
            shrines.all.add(one);
        }
        return shrines;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Shrine one : all) {
            CompoundTag c = new CompoundTag();
            c.putLong("Village", one.village);
            c.putLong("At", one.at.asLong());
            c.putInt("Front", one.front.get2DDataValue());
            c.putInt("Palette", one.palette.ordinal());
            c.putUUID("Of", one.of);
            c.putInt("Days", one.days);
            c.putInt("Stage", one.stage);
            list.add(c);
        }
        tag.put("Shrines", list);
        return tag;
    }
}
