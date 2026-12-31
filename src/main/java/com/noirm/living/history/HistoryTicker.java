package com.noirm.living.history;

import com.noirm.Noirm;
import com.noirm.entity.TailedBeast;
import com.noirm.gametest.TestWorld;
import com.noirm.living.LivingData;
import com.noirm.living.Lineage;
import com.noirm.living.news.NewsTier;
import com.noirm.living.news.WorldNews;
import com.noirm.master.Apprentices;
import com.noirm.master.MasterWorld;
import com.noirm.registry.NoirmEntities;
import com.noirm.world.Land;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Keeps the living world going (docs/WAVE_UNIQUE.md): rolls the world the first time someone plays, starts each new
 * day (masters come home, the chronicle, parents, the rival), and builds what a player comes near (ruins, a free
 * beast, a refugee camp). The game tests call {@link #newDay} and {@link #near} themselves.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class HistoryTicker {
    public static final String BEAST_TAG = "NoirmFreeBeast";
    /** Free beasts in the world now (tails → body), and camps already brought in this session. */
    private static final Map<Integer, UUID> BEASTS = new HashMap<>();
    private static final Set<Long> CAMPS = new HashSet<>();

    private static boolean uchihaChecked;

    private HistoryTicker() {}

    @SubscribeEvent
    public static void livingWorldTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        if (level.getGameTime() % 20 != 11 || TestWorld.isTestServer(server) || level.players().isEmpty()) {
            return;
        }
        WorldHistory h = WorldHistory.get(server);
        if (!h.rolled) {
            HistoryRoll.ensure(level);
        } else if (h.legends.isEmpty()) {
            FamousBlades.roll(level, h, h.seed); // a world from before 0.65.0
        }
        long day = Apprentices.day(level);
        if (day > h.lastDay) {
            long from = Math.max(h.lastDay + 1, day - 2); // a long sleep catches up at most three days
            for (long d = from; d <= day; d++) {
                newDay(level, d);
            }
        }
        if (!uchihaChecked) { // one of them is about from the first day, in older worlds too
            uchihaChecked = true;
            if (com.noirm.bounty.BingoBook.get(server).entries().stream().noneMatch(e -> NamedUchiha.ROLE.equals(e.role))) {
                NamedUchiha.newDay(level, level.getRandom());
            }
        }
        if (level.getGameTime() % 40 == 11) {
            for (ServerPlayer p : level.players()) {
                if (!p.isSpectator()) {
                    LastOfClan.tellStory(p);
                    near(level, p);
                    BladeDuels.arrives(p);
                }
            }
        }
    }

    /** A new day: masters come home, the chronicle rolls, parents heal, the rival grows. */
    public static void newDay(ServerLevel level, long day) {
        WorldHistory h = WorldHistory.get(level.getServer());
        h.lastDay = day;
        h.setDirty();
        MasterWorld masters = MasterWorld.of(level.getServer());
        for (Map.Entry<String, Long> e : new HashMap<>(h.masterReturn).entrySet()) {
            ResourceLocation id = ResourceLocation.tryParse(e.getKey());
            if (id != null && day >= e.getValue() && masters.awayReason(id).startsWith(HistoryRoll.AWAY_PREFIX)) {
                masters.setAway(id, "");
                h.masterReturn.remove(e.getKey());
                h.masters.put(e.getKey(), "present");
                WorldNews.post(level.getServer(), NewsTier.LOCAL, "living.news.master_back", Component.translatable("master.noirm." + id.getPath()));
            }
        }
        Chronicle.rollDay(level, h, level.getRandom());
        FamousBlades.newDay(level, h, level.getRandom());
        BladeDuels.newDay(level);
        NamedUchiha.newDay(level, level.getRandom());
        com.noirm.rinnegan.RinneLegends.newDay(level, level.getRandom());
        com.noirm.living.origin.Parents.newDay(level, day);
        com.noirm.living.rival.Rivals.newDay(level, day);
    }

    /** What {@code player} brings into the world by coming near: ruins, a free beast, a refugee camp. */
    public static void near(ServerLevel level, ServerPlayer player) {
        WorldHistory h = WorldHistory.get(level.getServer());
        if (!h.rolled) {
            return;
        }
        BlockPos at = player.blockPosition();
        double cacheRange = LivingData.num("last_of_clan.cache_build_range", 48f);
        for (WorldHistory.Cache c : h.caches) {
            if (!c.built && !c.taken && flatDist(at, c.pos) < cacheRange && ("blade".equals(c.kind) || Lineage.clans(player).contains(c.what))
                    && Ruins.build(level, c) != null) {
                h.setDirty();
                player.sendSystemMessage(Component.translatable("blade".equals(c.kind) ? "living.ruin.blade" : "living.ruin.relic",
                        Lineage.clanName(level.getServer(), c.what)).withStyle(ChatFormatting.AQUA));
            }
        }
        double beastRange = LivingData.num("roll.beast_spawn_range", 80f);
        for (int t = 1; t <= 9; t++) {
            if (h.beasts[t] == WorldHistory.BeastState.FREE && flatDist(at, h.beastPos[t]) < beastRange && Land.ready(level, h.beastPos[t])) {
                UUID body = BEASTS.get(t);
                if (body == null || level.getEntity(body) == null) {
                    spawnBeast(level, h, t);
                }
            }
        }
        if (h.purgeActive()) {
            double campRange = LivingData.num("purge.camp_spawn_range", 40f);
            for (WorldHistory.Camp camp : h.camps) {
                if (camp.left > 0 && !CAMPS.contains(camp.pos.asLong()) && flatDist(at, camp.pos) < campRange
                        && !BloodlinePurge.spawnCamp(level, camp).isEmpty()) {
                    CAMPS.add(camp.pos.asLong());
                    player.sendSystemMessage(Component.translatable("living.purge.camp_found").withStyle(ChatFormatting.YELLOW));
                }
            }
        }
    }

    /** Free beast {@code tails} turns up at its spot. */
    public static TailedBeast spawnBeast(ServerLevel level, WorldHistory h, int tails) {
        TailedBeast beast = NoirmEntities.TAILED_BEAST.get().create(level);
        if (beast == null) {
            return null;
        }
        BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, h.beastPos[tails]);
        beast.setTails(tails);
        beast.moveTo(ground.getX() + 0.5, ground.getY(), ground.getZ() + 0.5, level.getRandom().nextFloat() * 360f, 0f);
        beast.finalizeSpawn(level, level.getCurrentDifficultyAt(ground), MobSpawnType.EVENT, null, null);
        beast.getPersistentData().putInt(BEAST_TAG, tails);
        if (!level.addFreshEntity(beast)) {
            return null;
        }
        BEASTS.put(tails, beast.getUUID());
        return beast;
    }

    /** A free beast brought down is sealed away for good (this world's version of history moves on). */
    @SubscribeEvent
    public static void freeBeastDies(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof TailedBeast beast) || beast.level().isClientSide() || !beast.getPersistentData().contains(BEAST_TAG)
                || beast.getServer() == null) {
            return;
        }
        int tails = beast.getPersistentData().getInt(BEAST_TAG);
        WorldHistory h = WorldHistory.get(beast.getServer());
        if (tails >= 1 && tails <= 9 && h.beasts[tails] == WorldHistory.BeastState.FREE) {
            h.beasts[tails] = WorldHistory.BeastState.CAPTURED;
            h.setDirty();
            BEASTS.remove(tails);
            WorldNews.post(beast.getServer(), NewsTier.WORLD, "living.news.beast_subdued", com.noirm.biju.BijuSystem.beastName(tails));
        }
    }

    static double flatDist(BlockPos a, BlockPos b) {
        double dx = a.getX() - b.getX(), dz = a.getZ() - b.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    @SubscribeEvent
    public static void livingWorldStopped(ServerStoppedEvent event) {
        BEASTS.clear();
        CAMPS.clear();
        WorldNews.clear();
        WorldHistory.forgetCurrent();
    }
}
