package com.noirm.master;

import com.noirm.Noirm;
import com.noirm.config.NoirmConfig;
import com.noirm.entity.MasterNinja;
import com.noirm.world.village.VillageAtmosphere;
import com.noirm.world.village.VillagePalette;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The canon masters roam every world (docs/WAVE_MASTERS.md, section A): each exists once, keeps a daily routine at
 * their canon place, and villagers drop rumours that lead to them.
 * <ul>
 *   <li><b>Kakashi</b> ({@code "home": "memorial_stone"}): the memorial stone on Leaf-style villages' training
 *       grounds (the column of polished deepslate with a chiseled cap; {@code /noirm master memorial} builds one).
 *       He turns up there in the early morning, late, and leaves before noon.</li>
 *   <li>Every {@link #CHECK_TICKS} ticks, a player near a known stone (or in a Leaf village, where stones are looked
 *       for) during the master's hours has {@code masters.spawnChance} of meeting them. Masters leave when their
 *       hours end or nobody is within {@link #LEAVE_RANGE}; killed masters stay away until they return.</li>
 *   <li><b>Rumours:</b> talking to a villager now and then ({@link #RUMOUR_CHANCE}, once per {@link #RUMOUR_COOLDOWN})
 *       tells you where a master is said to be.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class MasterRoaming {
    public static final String MEMORIAL_STONE = "memorial_stone";
    /** Jiraiya's home: a village hot spring (wave "Jiraiya"); he moves on to the next known one every {@link #SPRING_STAY_DAYS}. */
    public static final String HOT_SPRING = "hot_spring";
    public static final int SPRING_STAY_DAYS = 4;
    public static final int SPRING_SCAN_RADIUS = 40;
    public static final int SPRING_SCAN_HEIGHT = 6;
    public static final int CHECK_TICKS = 200;
    /** A stone this close to a player counts; stones are looked for this far around players in a Leaf village. */
    public static final int STONE_RANGE = 64;
    public static final int SCAN_RADIUS = 32;
    public static final int SCAN_HEIGHT = 8;
    /** Nobody within this many blocks: the master leaves (so they never sit in unloaded chunks). */
    public static final double LEAVE_RANGE = 96;
    public static final float RUMOUR_CHANCE = 0.35f;
    public static final long RUMOUR_COOLDOWN = 6000L;

    /** Set by tests: no natural spawning or leaving. */
    public static boolean paused;

    private static final Map<UUID, Long> lastRumour = new HashMap<>();

    private MasterRoaming() {}

    // ================================================================ the one body

    /** The master's loaded body, if any. */
    public static MasterNinja body(ServerLevel any, ResourceLocation id) {
        UUID uuid = MasterWorld.of(any.getServer()).body(id);
        if (uuid == null) {
            return null;
        }
        for (ServerLevel level : any.getServer().getAllLevels()) {
            Entity e = level.getEntity(uuid);
            if (e instanceof MasterNinja master && master.isAlive()) {
                return master;
            }
        }
        return null;
    }

    /** The master's body brought to {@code at} (or a new one made there); null if they're dead. */
    public static MasterNinja bodyOrSpawn(ServerLevel level, ResourceLocation id, Vec3 at, float yaw) {
        MasterWorld world = MasterWorld.of(level.getServer());
        if (world.isDead(id, Apprentices.day(level))) {
            return null;
        }
        MasterNinja existing = body(level, id);
        if (existing != null && existing.level() == level) {
            existing.teleportTo(at.x, at.y, at.z);
            return existing;
        }
        if (existing != null) {
            existing.discard();
        }
        MasterNinja master = MasterBoss.spawnAt(level, id, at, yaw);
        if (master != null) {
            world.setBody(id, master.getUUID());
        }
        return master;
    }

    /** Gone (back to their routine elsewhere): the body is removed and forgotten. */
    public static void leave(MasterNinja master) {
        if (master.getServer() != null && master.masterId() != null && master.getUUID().equals(MasterWorld.of(master.getServer()).body(master.masterId()))) {
            MasterWorld.of(master.getServer()).setBody(master.masterId(), null);
        }
        master.discard();
    }

    /** A roaming master that isn't the world's one body (a copy reloaded from an old chunk) goes away. */
    public static void checkBody(MasterNinja master) {
        if (!master.roaming() || master.getServer() == null || master.masterId() == null) {
            return;
        }
        UUID body = MasterWorld.of(master.getServer()).body(master.masterId());
        if (body == null || !body.equals(master.getUUID())) {
            master.discard();
        }
    }

    // ================================================================ the routine

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || paused || !NoirmConfig.MASTER_ROAMING.get()) {
            return;
        }
        var server = event.getServer();
        ServerLevel overworld = server.overworld();
        if (overworld.getGameTime() % CHECK_TICKS != 0) {
            return;
        }
        for (var entry : MasterData.all().entrySet()) {
            MasterDefinition def = entry.getValue();
            if (Apprentices.isCanon(def) && (MEMORIAL_STONE.equals(def.apprentice().home()) || HOT_SPRING.equals(def.apprentice().home())
                    || labHome(def.apprentice().home()))) {
                tickMaster(overworld, entry.getKey(), def);
            }
        }
    }

    /** Masters who live in their labs (Orochimaru's hideouts, Amado's bunkers): they appear when someone comes in. */
    public static boolean labHome(String home) {
        return com.noirm.orochimaru.Hideouts.HOME.equals(home) || com.noirm.amado.AmadoLabs.HOME.equals(home);
    }

    private static void tickMaster(ServerLevel level, ResourceLocation id, MasterDefinition def) {
        MasterWorld world = MasterWorld.of(level.getServer());
        long time = level.getDayTime();
        Apprenticeship.Routine routine = def.apprentice().routine();
        MasterNinja master = body(level, id);
        if (world.isAway(id)) {
            if (master != null && !master.isSparring() && master.mode() == MasterNinja.Mode.CALM) {
                leave(master);
            }
            return;
        }
        if (labHome(def.apprentice().home())) {
            // he lives in his labs: he comes when someone enters one (Hideouts.appear) and goes when nobody's near
            if (master != null && !master.isSparring() && master.mode() == MasterNinja.Mode.CALM && level.getNearestPlayer(master, LEAVE_RANGE) == null) {
                leave(master);
            }
            if (master == null && world.body(id) != null) {
                world.setBody(id, null);
            }
            if (world.returnDay(id) >= 0 && !world.isDead(id, Apprentices.day(level))) {
                world.revive(id);
            }
            return;
        }
        if (master != null) {
            boolean busy = master.isSparring() || master.mode() != MasterNinja.Mode.CALM;
            boolean nobody = level.getNearestPlayer(master, LEAVE_RANGE) == null;
            if (!busy && (nobody || !routine.about(time, 0) && level.getNearestPlayer(master, 6) == null)) {
                level.sendParticles(ParticleTypes.POOF, master.getX(), master.getY() + 1, master.getZ(), 16, 0.3, 0.6, 0.3, 0.02);
                leave(master);
            }
            return;
        }
        if (world.body(id) != null) {
            world.setBody(id, null); // the body was lost (an unloaded chunk): forget it
        }
        long today = Apprentices.day(level);
        if (world.isDead(id, today)) {
            return;
        }
        if (world.returnDay(id) >= 0) {
            world.revive(id); // back from the dead
        }
        int late = routine.lateMax() > routine.lateMin()
                ? routine.lateMin() + (int) Math.floorMod(today * 7919L + id.hashCode(), (long) (routine.lateMax() - routine.lateMin()))
                : routine.lateMin();
        if (!routine.about(time, late)) {
            return;
        }
        boolean spring = HOT_SPRING.equals(def.apprentice().home());
        for (ServerPlayer player : level.players()) {
            BlockPos stone = spring ? springNear(level, player, id) : stoneNear(level, player);
            if (stone != null && level.getRandom().nextFloat() < NoirmConfig.f(NoirmConfig.MASTER_SPAWN_CHANCE)) {
                MasterNinja arrived = appearAt(level, id, stone);
                if (arrived != null) {
                    arrived.setLate(late > 0);
                }
                return;
            }
        }
    }

    /** The master appears beside {@code stone} (facing it). */
    public static MasterNinja appearAt(ServerLevel level, ResourceLocation id, BlockPos stone) {
        BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, stone.offset(2, 0, 0));
        Vec3 at = Vec3.atBottomCenterOf(ground);
        MasterNinja master = bodyOrSpawn(level, id, at, 90f);
        if (master != null) {
            master.restrictTo(ground, MasterNinja.HOME_RADIUS);
            level.sendParticles(ParticleTypes.POOF, at.x, at.y + 1, at.z, 16, 0.3, 0.6, 0.3, 0.02);
        }
        return master;
    }

    /** A memorial stone near {@code player}: a known one, or one found in the Leaf village they stand in. */
    public static BlockPos stoneNear(ServerLevel level, ServerPlayer player) {
        MasterWorld world = MasterWorld.of(level.getServer());
        BlockPos known = world.nearestStone(player.blockPosition(), STONE_RANGE);
        if (known != null) {
            return known;
        }
        if (VillageAtmosphere.paletteAt(level, player) != VillagePalette.LEAF.ordinal()) {
            return null;
        }
        BlockPos found = scanForStone(level, player.blockPosition());
        if (found != null) {
            world.addStone(found);
        }
        return found;
    }

    /**
     * The hot spring {@code master} is staying at today, if {@code player} is near it. Springs are found (and remembered)
     * when a player stands in a village that has one: a campfire under iron bars, steaming beside water.
     */
    public static BlockPos springNear(ServerLevel level, ServerPlayer player, ResourceLocation master) {
        MasterWorld world = MasterWorld.of(level.getServer());
        if (VillageAtmosphere.paletteAt(level, player) >= 0 && world.nearestSpring(player.blockPosition(), SPRING_SCAN_RADIUS + 16) == null) {
            BlockPos found = scanForSpring(level, player.blockPosition());
            if (found != null) {
                world.addSpring(found);
            }
        }
        BlockPos current = currentSpring(level, master);
        return current != null && current.distSqr(player.blockPosition()) <= (double) STONE_RANGE * STONE_RANGE ? current : null;
    }

    /** Where a hot-spring master stays today: the known springs in turn, {@link #SPRING_STAY_DAYS} days each. Null if none known. */
    public static BlockPos currentSpring(ServerLevel level, ResourceLocation master) {
        List<BlockPos> springs = MasterWorld.of(level.getServer()).springs();
        if (springs.isEmpty()) {
            return null;
        }
        long slot = Apprentices.day(level) / SPRING_STAY_DAYS + Math.floorMod(master.hashCode(), 7);
        return springs.get((int) Math.floorMod(slot, (long) springs.size()));
    }

    /** Looks for a hot spring's steaming grate (a campfire under iron bars, with water within 4 blocks) around {@code centre}. */
    public static BlockPos scanForSpring(ServerLevel level, BlockPos centre) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -SPRING_SCAN_RADIUS; dx <= SPRING_SCAN_RADIUS; dx++) {
            for (int dz = -SPRING_SCAN_RADIUS; dz <= SPRING_SCAN_RADIUS; dz++) {
                if (!level.hasChunk(centre.getX() + dx >> 4, centre.getZ() + dz >> 4)) {
                    continue; // never make land just to look at it: that froze the world for a second or two
                }
                for (int dy = -SPRING_SCAN_HEIGHT; dy <= SPRING_SCAN_HEIGHT; dy++) {
                    pos.set(centre.getX() + dx, centre.getY() + dy, centre.getZ() + dz);
                    if (level.getBlockState(pos).is(Blocks.CAMPFIRE) && level.getBlockState(pos.above()).is(Blocks.IRON_BARS)
                            && waterNear(level, pos)) {
                        return pos.immutable();
                    }
                }
            }
        }
        return null;
    }

    private static boolean waterNear(ServerLevel level, BlockPos pos) {
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-4, -2, -4), pos.offset(4, 1, 4))) {
            if (level.getFluidState(p).is(net.minecraft.tags.FluidTags.WATER)) {
                return true;
            }
        }
        return false;
    }

    /** Builds a small hot spring at {@code base} (a 4×4 stone pool, a steaming grate beside it) and remembers it. */
    public static BlockPos buildHotSpring(ServerLevel level, BlockPos base) {
        for (int x = -1; x <= 4; x++) {
            for (int z = -1; z <= 4; z++) {
                boolean rim = x == -1 || x == 4 || z == -1 || z == 4;
                level.setBlockAndUpdate(base.offset(x, -2, z), Blocks.STONE_BRICKS.defaultBlockState());
                level.setBlockAndUpdate(base.offset(x, -1, z), rim ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : Blocks.WATER.defaultBlockState());
                level.setBlockAndUpdate(base.offset(x, 0, z), Blocks.AIR.defaultBlockState());
            }
        }
        BlockPos grate = base.offset(6, -1, 1);
        level.setBlockAndUpdate(grate.below(), Blocks.STONE_BRICKS.defaultBlockState());
        level.setBlockAndUpdate(grate, Blocks.CAMPFIRE.defaultBlockState());
        level.setBlockAndUpdate(grate.above(), Blocks.IRON_BARS.defaultBlockState());
        MasterWorld.of(level.getServer()).addSpring(grate);
        return grate;
    }

    /** Whether {@code pos} is in or right beside a hot spring's warm water (within 6 blocks of a steaming grate). */
    public static boolean inHotSpring(ServerLevel level, BlockPos pos) {
        return level.getFluidState(pos).is(net.minecraft.tags.FluidTags.WATER)
                && MasterWorld.of(level.getServer()).nearestSpring(pos, 12) != null;
    }

    /** Looks for a memorial stone (chiseled deepslate on polished deepslate) around {@code centre}. */
    public static BlockPos scanForStone(ServerLevel level, BlockPos centre) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -SCAN_RADIUS; dx <= SCAN_RADIUS; dx++) {
            for (int dz = -SCAN_RADIUS; dz <= SCAN_RADIUS; dz++) {
                if (!level.hasChunk(centre.getX() + dx >> 4, centre.getZ() + dz >> 4)) {
                    continue; // never make land just to look at it: that froze the world for a second or two
                }
                for (int dy = -SCAN_HEIGHT; dy <= SCAN_HEIGHT; dy++) {
                    pos.set(centre.getX() + dx, centre.getY() + dy, centre.getZ() + dz);
                    if (level.getBlockState(pos).is(Blocks.CHISELED_DEEPSLATE) && level.getBlockState(pos.below()).is(Blocks.POLISHED_DEEPSLATE)) {
                        return pos.immutable();
                    }
                }
            }
        }
        return null;
    }

    /** Builds a memorial stone at {@code base} (three polished deepslate, a chiseled cap, a white tulip) and remembers it. */
    public static BlockPos buildStone(ServerLevel level, BlockPos base) {
        for (int y = 0; y < 3; y++) {
            level.setBlockAndUpdate(base.above(y), Blocks.POLISHED_DEEPSLATE.defaultBlockState());
        }
        level.setBlockAndUpdate(base.above(3), Blocks.CHISELED_DEEPSLATE.defaultBlockState());
        level.setBlockAndUpdate(base.west(), Blocks.POTTED_WHITE_TULIP.defaultBlockState());
        MasterWorld.of(level.getServer()).addStone(base.above(3));
        return base.above(3);
    }

    // ================================================================ rumours

    @SubscribeEvent
    public static void onVillagerTalk(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof AbstractVillager) || !(event.getEntity() instanceof ServerPlayer player)
                || event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND) {
            return;
        }
        long now = player.level().getGameTime();
        Long last = lastRumour.get(player.getUUID());
        if (last != null && now - last < RUMOUR_COOLDOWN || player.getRandom().nextFloat() >= RUMOUR_CHANCE) {
            return;
        }
        Component rumour = rumour(player);
        if (rumour != null) {
            lastRumour.put(player.getUUID(), now);
            com.noirm.talk.Neighbours.aside(player, event.getTarget(), rumour);
        }
    }

    /** One rumour about a canon master: where they're said to be (with the nearest known stone), or that they're gone. */
    public static Component rumour(ServerPlayer player) {
        if (player.getRandom().nextInt(3) == 0) {
            Component camp = MasterCamps.rumour(player);
            if (camp != null) {
                return camp;
            }
        }
        List<ResourceLocation> canon = new ArrayList<>();
        MasterData.all().forEach((id, def) -> {
            if (Apprentices.isCanon(def)) {
                canon.add(id);
            }
        });
        if (MasterData.get(MistCamp.ZABUZA) != null && player.getRandom().nextInt(canon.size() + 1) == 0) {
            BlockPos camp = MasterWorld.of(player.getServer()).campOf(MistCamp.ZABUZA);
            return camp == null ? Component.translatable("master.noirm.zabuza.rumour") : Component.translatable("master.noirm.zabuza.rumour_near",
                    (int) Math.sqrt(camp.distSqr(player.blockPosition())), compass(player.blockPosition(), camp));
        }
        if (canon.isEmpty()) {
            return null;
        }
        ResourceLocation id = canon.get(player.getRandom().nextInt(canon.size()));
        MasterWorld world = MasterWorld.of(player.getServer());
        String base = "master.noirm." + id.getPath();
        if (world.isDead(id, Apprentices.day(player.level()))) {
            return Component.translatable(base + ".rumour_dead");
        }
        if (world.isAway(id)) {
            return Component.translatable(base + ".rumour_away");
        }
        MasterDefinition def = MasterData.get(id);
        boolean spring = def != null && HOT_SPRING.equals(def.apprentice().home());
        if (def != null && labHome(def.apprentice().home())) {
            // missing ninja (Orochimaru), a scientist's bunker (Amado): the rumour points at the nearest of his labs
            BlockPos lab = com.noirm.amado.AmadoLabs.HOME.equals(def.apprentice().home())
                    ? com.noirm.amado.AmadoLabs.nearest(player.serverLevel(), player.blockPosition())
                    : com.noirm.orochimaru.Hideouts.nearest(player.serverLevel(), player.blockPosition());
            return lab == null ? Component.translatable(base + ".rumour")
                    : Component.translatable(base + ".rumour_near", (int) Math.sqrt(lab.distSqr(player.blockPosition())), compass(player.blockPosition(), lab));
        }
        BlockPos stone = spring ? currentSpring(player.serverLevel(), id) : world.nearestStone(player.blockPosition(), 2000);
        if (stone == null && spring) {
            // No hot spring known yet: the nearest town (any village) is where he was last seen bathing.
            var village = com.noirm.world.village.BuiltVillages.of(player.serverLevel()).nearest(player.blockPosition(), 3000);
            stone = village == null ? null : village.centre();
            if (stone == null) {
                stone = player.serverLevel().findNearestMapStructure(VillageAtmosphere.VILLAGES, player.blockPosition(), 32, false);
            }
        }
        if (stone == null) {
            return Component.translatable(base + ".rumour");
        }
        int distance = (int) Math.sqrt(stone.distSqr(player.blockPosition()));
        return Component.translatable(base + ".rumour_near", distance, compass(player.blockPosition(), stone));
    }

    /** "north", "south-east"... from {@code from} to {@code to}, as a lang component. */
    public static Component compass(BlockPos from, BlockPos to) {
        double angle = Math.toDegrees(Math.atan2(to.getX() - from.getX(), from.getZ() - to.getZ()));
        String[] names = {"north", "north_east", "east", "south_east", "south", "south_west", "west", "north_west"};
        int index = (int) Math.floorMod(Math.round(angle / 45.0), 8L);
        return Component.translatable("apprentice.noirm.dir." + names[index]);
    }
}
