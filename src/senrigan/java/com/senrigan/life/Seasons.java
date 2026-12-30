package com.senrigan.life;

import com.senrigan.Senrigan;
import com.senrigan.SenriganConfig;
import com.senrigan.net.SenriganNet;
import com.senrigan.world.Ahead;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Four seasons, when the world is told to have them (config, off by itself): the colours of grass and leaves turn, and in winter snow
 * lies where it otherwise only rains. Nothing else changes: no crops die, nobody freezes.
 */
@Mod.EventBusSubscriber(modid = Senrigan.ID)
public final class Seasons {
    /** Whole numbers are the middles of spring, summer, autumn and winter. */
    public static final float WINTER = 3;
    /** Country warmer than this never sees snow, and doesn't change colour. */
    private static final float WARM = .95f;
    /** The season on this side (-1: none). In a world of one's own both sides read the same number. */
    public static volatile float now = -1;

    private Seasons() {}

    static float at(ServerLevel level) {
        if (!SenriganConfig.SEASONS.get() || !Ahead.ours(level)) {
            return -1;
        }
        return (float) (level.getDayTime() / 24000.0 / SenriganConfig.SEASON_DAYS.get() % 4);
    }

    /** How deep in winter, 0 to 1. */
    public static float winter() {
        if (now < 0) {
            return 0;
        }
        float d = Math.abs(now - WINTER);
        return Math.max(0, 1 - Math.min(d, 4 - d) / .5f);
    }

    /** Whether the season makes it snow in a country of this warmth (asked by the mixin on Biome). */
    public static boolean snows(float warmth) {
        return now >= 0 && warmth < WARM && winter() > 0;
    }

    @SubscribeEvent
    public static void year(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || level != level.getServer().overworld()) {
            return;
        }
        if (level.getGameTime() % 200 == 3) {
            float was = now;
            now = at(level);
            if (now != was && (now >= 0 || was >= 0)) {
                for (ServerPlayer p : level.getServer().getPlayerList().getPlayers()) {
                    SenriganNet.send(p, new SenriganNet.Season(now));
                }
            }
        }
        if (now >= 0) {
            for (ServerPlayer p : level.players()) {
                for (int i = 0; i < 160; i++) {
                    lie(level, p.blockPosition(), level.random);
                }
            }
        }
    }

    /** Snow comes to one column, or leaves it. */
    private static void lie(ServerLevel level, BlockPos near, RandomSource r) {
        int x = near.getX() + r.nextInt(225) - 112, z = near.getZ() + r.nextInt(225) - 112;
        BlockPos at = new BlockPos(x, 0, z);
        if (!level.isLoaded(at)) {
            return;
        }
        at = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, at);
        Biome biome = level.getBiome(at).value();
        float warmth = biome.getBaseTemperature();
        if (warmth >= WARM || warmth < .15f) {
            return;
        }
        BlockState there = level.getBlockState(at), below = level.getBlockState(at.below());
        if (winter() > 0) {
            if (r.nextFloat() < winter() && there.isAir() && Blocks.SNOW.defaultBlockState().canSurvive(level, at) && biome.shouldSnow(level, at)) {
                level.setBlockAndUpdate(at, Blocks.SNOW.defaultBlockState());
            } else if (below.is(Blocks.WATER) && biome.shouldFreeze(level, at.below())) {
                level.setBlockAndUpdate(at.below(), Blocks.ICE.defaultBlockState());
            }
        } else if (there.is(Blocks.SNOW) && !biome.coldEnoughToSnow(at)) {
            level.removeBlock(at, false);
        } else if (below.is(Blocks.SNOW) && !biome.coldEnoughToSnow(at)) {
            level.removeBlock(at.below(), false);
        } else if (below.is(Blocks.ICE) && !biome.coldEnoughToSnow(at)) {
            level.setBlockAndUpdate(at.below(), Blocks.WATER.defaultBlockState());
        }
    }

    @SubscribeEvent
    public static void joined(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            now = at(p.server.overworld());
            SenriganNet.send(p, new SenriganNet.Season(now));
        }
    }

    @SubscribeEvent
    public static void over(ServerStoppedEvent event) {
        now = -1;
    }
}
