package com.noirm.world.lands;

import com.noirm.Noirm;
import com.noirm.world.wild.Encounters;
import com.noirm.world.wild.WildSpawner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Life on the NOIRM world's roads and in its lands, using the systems we already have:
 * <ul>
 *   <li><b>Travellers and patrols:</b> some wild ninja groups (config {@code world.roadTravellers})
 *   turn up on a road near the player instead of in the open, as travellers or a patrol, and any wild
 *   group near a road walks along it ({@code WildTravelGoal} asks {@link #nextAlongRoad}).</li>
 *   <li><b>Storms over the Lightning peaks:</b> now and then lightning strikes the peaks around a
 *   player there (just the flash and the thunder: nothing burns).</li>
 * </ul>
 * Nothing here happens outside a NOIRM world.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class LandRoads {
    /** A group within this many blocks of a road follows it. */
    public static final int FOLLOW_DISTANCE = 20;
    public static final int STORM_TICKS = 100;
    public static final float STORM_CHANCE = 0.3f;
    private static final ResourceKey<Biome> LIGHTNING_PEAKS = ResourceKey.create(Registries.BIOME, Noirm.id("lightning_peaks"));

    private LandRoads() {}

    /** The level's land map, or null if it isn't a NOIRM world. */
    public static LandMap mapOf(ServerLevel level) {
        return LandDensity.mapOf(level.getChunkSource().randomState());
    }

    /** Whether a road passes within {@code reach} of (x, z) in a world made like this; false in worlds without roads. */
    public static boolean near(net.minecraft.world.level.levelgen.RandomState state, int x, int z, int reach) {
        LandMap map = LandDensity.mapOf(state);
        return map != null && nearestRoad(map, x, z, reach) != null;
    }

    /** The nearest road within {@code reach} of (x, z): {road, x, z, segment, fraction}, or null. */
    static Object[] nearestRoad(LandMap map, double x, double z, int reach) {
        Road best = null;
        double[] bestPoint = null;
        double bestD = reach;
        for (LandPlan plan : map.plansAround((int) x, (int) z)) {
            for (Road road : plan.roads) {
                if (!road.touches((int) x, (int) z, (int) x, (int) z, reach)) {
                    continue;
                }
                double[] p = road.nearest(x, z);
                double d = Math.hypot(p[0] - x, p[1] - z);
                if (d < bestD) {
                    bestD = d;
                    best = road;
                    bestPoint = p;
                }
            }
        }
        return best == null ? null : new Object[] {best, bestPoint};
    }

    /** A spot on a road {@code min}-{@code max} blocks from {@code origin} where a group can turn up, or null. */
    public static BlockPos spotOnRoad(ServerLevel level, BlockPos origin, RandomSource random, int min, int max) {
        LandMap map = mapOf(level);
        if (map == null) {
            return null;
        }
        for (int i = 0; i < 6; i++) {
            double angle = random.nextDouble() * Math.PI * 2, distance = (min + max) / 2.0;
            double px = origin.getX() + Math.cos(angle) * distance, pz = origin.getZ() + Math.sin(angle) * distance;
            Object[] near = nearestRoad(map, px, pz, max);
            if (near == null) {
                continue;
            }
            double[] q = (double[]) near[1];
            double fromPlayer = Math.hypot(q[0] - origin.getX(), q[1] - origin.getZ());
            if (fromPlayer < min - 4 || fromPlayer > max + 24) {
                continue;
            }
            int x = (int) Math.floor(q[0]), z = (int) Math.floor(q[1]);
            BlockPos column = new BlockPos(x, origin.getY(), z);
            if (!level.hasChunkAt(column) || !level.isPositionEntityTicking(column)) {
                continue;
            }
            BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
            if (WildSpawner.isGoodSpot(level, pos)) {
                return pos;
            }
        }
        return null;
    }

    /** Who walks the roads: travellers mostly, sometimes a patrol. */
    public static ResourceLocation roadEncounter(RandomSource random) {
        return random.nextInt(5) < 3 ? Encounters.TRAVELLERS : Encounters.SQUAD;
    }

    /**
     * Where a group at {@code pos} walks next if it's near a road: {@code leg} blocks along the road, in
     * the direction closest to its heading (degrees, Minecraft's yaw). Null when there's no road near
     * or it has reached the road's end.
     */
    public static BlockPos nextAlongRoad(ServerLevel level, BlockPos pos, float heading, int leg) {
        LandMap map = mapOf(level);
        if (map == null) {
            return null;
        }
        Object[] near = nearestRoad(map, pos.getX() + 0.5, pos.getZ() + 0.5, FOLLOW_DISTANCE);
        if (near == null) {
            return null;
        }
        Road road = (Road) near[0];
        double[] q = (double[]) near[1];
        int seg = (int) q[2];
        double dx = road.xs[seg + 1] - road.xs[seg], dz = road.zs[seg + 1] - road.zs[seg];
        double hx = -Math.sin(Math.toRadians(heading)), hz = Math.cos(Math.toRadians(heading));
        int dir = dx * hx + dz * hz >= 0 ? 1 : -1;
        // Walk `leg` blocks along the line of points.
        double x = q[0], z = q[1], left = leg;
        int next = dir > 0 ? seg + 1 : seg;
        while (left > 0 && next >= 0 && next < road.xs.length) {
            double tx = road.xs[next], tz = road.zs[next];
            double d = Math.hypot(tx - x, tz - z);
            if (d >= left) {
                x += (tx - x) * left / d;
                z += (tz - z) * left / d;
                left = 0;
            } else {
                x = tx;
                z = tz;
                left -= d;
                next += dir;
            }
        }
        if (Math.hypot(x - pos.getX(), z - pos.getZ()) < 6) {
            return null; // the road's end
        }
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        BlockPos column = new BlockPos(bx, pos.getY(), bz);
        if (!level.hasChunkAt(column) || !level.isPositionEntityTicking(column)) {
            return null;
        }
        return new BlockPos(bx, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz), bz);
    }

    @SubscribeEvent
    public static void storms(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || level.getGameTime() % STORM_TICKS != 0
                || mapOf(level) == null) {
            return;
        }
        RandomSource random = level.getRandom();
        for (ServerPlayer player : level.players()) {
            if (random.nextFloat() >= STORM_CHANCE || !level.getBiome(player.blockPosition()).is(LIGHTNING_PEAKS)) {
                continue;
            }
            double angle = random.nextDouble() * Math.PI * 2, distance = 30 + random.nextInt(50);
            int x = player.getBlockX() + (int) (Math.cos(angle) * distance), z = player.getBlockZ() + (int) (Math.sin(angle) * distance);
            if (!level.hasChunkAt(new BlockPos(x, 0, z))) {
                continue;
            }
            LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
            if (bolt != null) {
                bolt.moveTo(x + 0.5, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z + 0.5);
                bolt.setVisualOnly(true);
                level.addFreshEntity(bolt);
            }
        }
    }
}
