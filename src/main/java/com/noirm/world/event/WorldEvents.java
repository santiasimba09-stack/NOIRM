package com.noirm.world.event;

import com.noirm.Noirm;
import com.noirm.clan.WorldClans;
import com.noirm.config.NoirmConfig;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.TailedBeast;
import com.noirm.registry.NoirmEntities;
import com.noirm.world.village.BuiltVillages;
import com.noirm.world.village.VillagePalette;
import com.noirm.world.wild.Encounters;
import com.noirm.world.wild.WildNinjas;
import com.noirm.world.wild.WildSpawner;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * World events (docs/WAVE_WORLD.md): the rare, big <b>Ninja War</b> between two villages, and the smaller
 * events between wars (a border skirmish, a rogue uprising, a tailed-beast rampage). Saved with the world
 * (overworld data {@value #NAME}); timers run on game time, which only moves while the world is played.
 *
 * <p>War ninjas are ordinary wild ninjas (the war squad encounter) tagged with {@link #TAG} (their side and
 * the war they belong to). A tagged ninja from a war that's over is removed when it loads. The registry of
 * loaded soldiers ({@link #SOLDIERS}) is how sides, caps and scores work, with no world scans.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class WorldEvents extends SavedData {
    public static final String NAME = "noirm_world_events";
    public static final String TAG = "NoirmWar";

    public enum Kind { NONE, WAR, SKIRMISH, UPRISING, RAMPAGE }

    public static final int SIDE_NEUTRAL = 0, SIDE_A = 1, SIDE_B = 2;

    // ------------------------------------------------------------ numbers (docs/TUNING.md)
    /** All event XP multipliers together never go above this. */
    public static final float MAX_XP = 10f;
    public static final float SKIRMISH_XP = 1.25f;
    /** The front reaches this far from its centre; players this close bring squads. */
    public static final int FRONT_RADIUS = 96;
    public static final int ACTIVE_RANGE = 160;
    /** Without two villages, the front is this far from a player. */
    public static final int FRONT_FROM_PLAYER = 120;
    /** Two villages at most this far from a player (and this far apart) make the sides. */
    public static final int VILLAGE_RANGE = 1500;
    /** Each side's squads turn up this far from the front's centre, on its own half. */
    public static final int SIDE_OFFSET = 40;
    /** A new squad every this many ticks while the front is active and under the cap. */
    public static final int SQUAD_EVERY = 20 * 20;
    public static final int WAR_SCORE_TO_WIN = 40;
    public static final int PLAYER_KILL_SCORE = 3;
    public static final float KAGE_STRENGTH = 2.2f;
    public static final int WAR_REWARD = 1500;
    public static final int SMALL_MINUTES = 15;
    public static final int UPRISING_RATE = 3;
    public static final int UPRISING_ROGUE_WEIGHT = 3;
    public static final float WARLORD_STRENGTH = 1.6f;

    // ------------------------------------------------------------ saved state
    Kind kind = Kind.NONE;
    long start, end;
    VillagePalette sideA = VillagePalette.LEAF, sideB = VillagePalette.SAND;
    BlockPos front = BlockPos.ZERO;
    /** Direction (radians) from the front's centre toward side A. */
    float axis;
    int scoreA, scoreB;
    boolean finalBattle;
    UUID boss;
    long nextWar, nextSmall;
    long lastSquad;
    final Map<UUID, Integer> sides = new HashMap<>();
    final Set<UUID> fought = new HashSet<>();

    // ------------------------------------------------------------ live state
    /** Loaded war ninjas → their side. */
    private static final Map<UUID, Integer> SOLDIERS = new HashMap<>();
    /** The event in force, cached for hot code (XP, spawn rates). */
    private static volatile Kind current = Kind.NONE;
    private static ServerBossEvent warBar, kageBar;

    public static WorldEvents get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(WorldEvents::load, WorldEvents::new, NAME);
    }

    // ------------------------------------------------------------ questions (hot code reads these)

    public static Kind current() {
        return current;
    }

    /** Combat XP multiplier now: the war's (config), a skirmish's, else 1; never above {@link #MAX_XP}. */
    public static float xpMultiplier(Player player) {
        return switch (current) {
            case WAR -> Mth.clamp(NoirmConfig.f(NoirmConfig.WAR_XP), 1f, MAX_XP);
            case SKIRMISH -> Math.min(MAX_XP, SKIRMISH_XP);
            default -> 1f;
        };
    }

    /** Wild groups turn up this many times as often (a rogue uprising). */
    public static float wildRateMultiplier() {
        return current == Kind.UPRISING ? UPRISING_RATE : 1f;
    }

    /** Hostile encounters weigh this much more (a rogue uprising). */
    public static int rogueWeightMultiplier() {
        return current == Kind.UPRISING ? UPRISING_ROGUE_WEIGHT : 1;
    }

    public static boolean isSoldier(Entity entity) {
        return SOLDIERS.containsKey(entity.getUUID());
    }

    public static int sideOf(Entity entity) {
        return SOLDIERS.getOrDefault(entity.getUUID(), SIDE_NEUTRAL);
    }

    /** The war moves its own ninjas toward the front when they have nobody to fight. */
    public static boolean steers(SparringNinja ninja) {
        return isSoldier(ninja);
    }

    public static boolean sameSide(Entity a, Entity b) {
        int sa = sideOf(a);
        return sa != SIDE_NEUTRAL && sa == sideOf(b);
    }

    /** For a war ninja: whether it attacks {@code target} (null = not a war ninja: the usual rules). */
    public static Boolean soldierWouldAttack(SparringNinja ninja, LivingEntity target) {
        Integer side = SOLDIERS.get(ninja.getUUID());
        if (side == null) {
            return null;
        }
        Integer other = SOLDIERS.get(target.getUUID());
        if (other != null) {
            return !other.equals(side);
        }
        if (target instanceof Player player && ninja.getServer() != null) {
            if (player.isCreative() || player.isSpectator() || current != Kind.WAR) {
                return false; // (a skirmish leaves players alone unless they join in)
            }
            return get(ninja.getServer()).playerSide(player) != side; // the other side, and neutrals, get attacked
        }
        return false;
    }

    public int playerSide(Player player) {
        return sides.getOrDefault(player.getUUID(), SIDE_NEUTRAL);
    }

    public Kind kind() {
        return kind;
    }

    public int score(int side) {
        return side == SIDE_A ? scoreA : scoreB;
    }

    public VillagePalette palette(int side) {
        return side == SIDE_A ? sideA : sideB;
    }

    public BlockPos front() {
        return front;
    }

    public boolean finalBattle() {
        return finalBattle;
    }

    public UUID boss() {
        return boss;
    }

    public long end() {
        return end;
    }

    public long nextWar() {
        return nextWar;
    }

    /** "the Leaf" for a side. */
    public static MutableComponent sideName(VillagePalette palette) {
        return Component.translatable("event.noirm.side." + palette.name().toLowerCase(java.util.Locale.ROOT));
    }

    /** The side whose village look is {@code palette}, or neutral. */
    public int sideFor(VillagePalette palette) {
        return palette == sideA ? SIDE_A : palette == sideB ? SIDE_B : SIDE_NEUTRAL;
    }

    /** {@code player} joins {@code side} of the war (neutral: {@link #SIDE_NEUTRAL}). */
    public void join(Player player, int side) {
        sides.put(player.getUUID(), side);
        setDirty();
        if (side != SIDE_NEUTRAL && player instanceof net.minecraft.server.level.ServerPlayer sp) {
            com.noirm.master.MasterBoss.comeToAid(sp, "war"); // a master may march beside their pupil
        }
    }

    /** How many war ninjas of {@code side} are loaded (0 = both). */
    public static int soldiers(int side) {
        int n = 0;
        for (int s : SOLDIERS.values()) {
            if (side == 0 || s == side) {
                n++;
            }
        }
        return n;
    }

    // ------------------------------------------------------------ ticking

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD
                || level.getGameTime() % 20 != 13) {
            return;
        }
        WorldEvents events = get(level.getServer());
        current = events.kind;
        long now = level.getGameTime();
        boolean test = com.noirm.gametest.TestWorld.isTestServer(level.getServer());
        if (!test && NoirmConfig.EVENTS_ENABLED.get() && !level.players().isEmpty()) {
            events.schedule(level, now);
        }
        events.tick(level, now);
    }

    /** Starts an event when its time comes. */
    void schedule(ServerLevel level, long now) {
        if (nextWar == 0) {
            nextWar = now + NoirmConfig.WAR_EVERY_MINUTES.get() * 1200L;
            nextSmall = now + NoirmConfig.SMALL_EVENT_MINUTES.get() * 1200L;
            setDirty();
        }
        if (kind != Kind.NONE) {
            return;
        }
        RandomSource r = level.getRandom();
        if (now >= nextWar) {
            start(level, Kind.WAR, null);
        } else if (now >= nextSmall) {
            Kind[] small = {Kind.SKIRMISH, Kind.UPRISING, Kind.RAMPAGE};
            if (!start(level, small[r.nextInt(small.length)], null)) {
                nextSmall = now + 1200L * 5; // nowhere to put it: try again in 5 minutes
                setDirty();
            }
        }
    }

    void tick(ServerLevel level, long now) {
        switch (kind) {
            case NONE -> {
                return;
            }
            case WAR -> tickWar(level, now);
            case SKIRMISH -> {
                steer(level);
                if (now >= end || now - start > 200 && soldiers(0) == 0) {
                    finish(level, SIDE_NEUTRAL);
                }
            }
            case UPRISING, RAMPAGE -> {
                if (now >= end) {
                    finish(level, SIDE_NEUTRAL);
                }
            }
        }
    }

    private void tickWar(ServerLevel level, long now) {
        List<ServerPlayer> near = new ArrayList<>();
        for (ServerPlayer p : level.players()) {
            if (!p.isSpectator() && p.blockPosition().distSqr(front) < (double) ACTIVE_RANGE * ACTIVE_RANGE) {
                near.add(p);
                if (fought.add(p.getUUID())) {
                    setDirty();
                }
            }
        }
        if (!near.isEmpty() && now - lastSquad >= SQUAD_EVERY && soldiers(0) < NoirmConfig.WAR_MAX_NINJAS.get()) {
            int side = soldiers(SIDE_A) <= soldiers(SIDE_B) ? SIDE_A : SIDE_B;
            if (!squad(level, side, near.get(level.getRandom().nextInt(near.size()))).isEmpty()) {
                lastSquad = now;
            }
        }
        steer(level);
        long duration = Math.max(1L, end - start);
        if (!finalBattle && (Math.max(scoreA, scoreB) >= WAR_SCORE_TO_WIN || now - start >= duration * 3 / 4)) {
            summonKage(level, scoreA < scoreB ? SIDE_A : SIDE_B);
        }
        if (finalBattle && boss != null && kageBar != null) {
            Entity kage = level.getEntity(boss);
            if (kage instanceof LivingEntity k && k.isAlive()) {
                kageBar.setProgress(Mth.clamp(k.getHealth() / k.getMaxHealth(), 0f, 1f));
                for (ServerPlayer p : near) {
                    kageBar.addPlayer(p);
                }
            }
        }
        updateWarBar(level, now);
        if (now >= end) {
            finish(level, scoreA >= scoreB ? SIDE_A : SIDE_B);
        }
    }

    private void updateWarBar(ServerLevel level, long now) {
        if (warBar == null) {
            warBar = new ServerBossEvent(Component.empty(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);
        }
        warBar.setName(Component.translatable("event.noirm.war.bar", sideName(sideA), scoreA, sideName(sideB), scoreB));
        warBar.setProgress(Mth.clamp(1f - (now - start) / (float) Math.max(1L, end - start), 0f, 1f));
        for (ServerPlayer p : level.players()) {
            warBar.addPlayer(p);
        }
    }

    /** Ninjas with nobody to fight walk toward the front's centre, where the sides meet. */
    private void steer(ServerLevel level) {
        for (Map.Entry<UUID, Integer> e : new ArrayList<>(SOLDIERS.entrySet())) {
            if (level.getEntity(e.getKey()) instanceof SparringNinja n && n.isAlive() && n.getTarget() == null
                    && n.getNavigation().isDone() && n.blockPosition().distSqr(front) > 36) {
                int dx = level.getRandom().nextInt(13) - 6, dz = level.getRandom().nextInt(13) - 6;
                n.getNavigation().moveTo(front.getX() + dx, front.getY(), front.getZ() + dz, 0.9);
            }
        }
    }

    // ------------------------------------------------------------ starting and ending

    /**
     * Starts {@code kind} now (anything already on is stopped). {@code at} picks the front (or where a small event
     * happens); null = worked out from the villages and players. Returns whether it started.
     */
    public boolean start(ServerLevel level, Kind kind, BlockPos at) {
        if (kind == Kind.NONE) {
            return false;
        }
        if (this.kind != Kind.NONE) {
            finish(level, SIDE_NEUTRAL);
        }
        RandomSource r = level.getRandom();
        ServerPlayer anchor = level.players().isEmpty() ? null : level.players().get(r.nextInt(level.players().size()));
        if (at == null && anchor == null) {
            return false;
        }
        long now = level.getGameTime();
        pickSides(level, anchor, r);
        if (at != null) {
            front = at;
            axis = r.nextFloat() * Mth.TWO_PI;
        } else if (kind != Kind.WAR || !frontBetweenVillages(level, anchor)) {
            front = awayFrom(level, anchor.blockPosition(), kind == Kind.WAR ? FRONT_FROM_PLAYER : 60, r);
            axis = r.nextFloat() * Mth.TWO_PI;
        }
        this.kind = kind;
        current = kind;
        start = now;
        scoreA = scoreB = 0;
        finalBattle = false;
        boss = null;
        lastSquad = 0;
        sides.clear();
        fought.clear();
        end = now + switch (kind) {
            case WAR -> NoirmConfig.WAR_DAYS.get() * 24000L;
            default -> SMALL_MINUTES * 1200L;
        };
        setDirty();
        switch (kind) {
            case WAR -> announce(level, "event.noirm.war.start", sideName(sideA), sideName(sideB));
            case SKIRMISH -> {
                squad(level, SIDE_A, null);
                squad(level, SIDE_B, null);
                announce(level, "event.noirm.skirmish.start", sideName(sideA), sideName(sideB));
            }
            case UPRISING -> {
                warlord(level, anchor);
                announce(level, "event.noirm.uprising.start");
            }
            case RAMPAGE -> {
                rampage(level, at != null ? at : front, r);
                announce(level, "event.noirm.rampage.start");
            }
            default -> {
            }
        }
        Noirm.LOGGER.info("World event {} started at {}", kind, front.toShortString());
        return true;
    }

    /** Ends the event; {@code winner} wins a war (players on that side near the front are paid). */
    public void finish(ServerLevel level, int winner) {
        Kind was = kind;
        if (was == Kind.WAR && winner != SIDE_NEUTRAL) {
            int ryo = NoirmConfig.ryoReward(WAR_REWARD);
            for (ServerPlayer p : level.players()) {
                if (fought.contains(p.getUUID()) && playerSide(p) == winner) {
                    com.noirm.economy.Ryo.give(p, ryo);
                    p.sendSystemMessage(Component.translatable("event.noirm.war.reward", com.noirm.economy.Ryo.format(ryo)).withStyle(ChatFormatting.GOLD));
                }
            }
            announce(level, "event.noirm.war.end", sideName(palette(winner)));
        } else if (was != Kind.NONE) {
            announce(level, "event.noirm.end." + was.name().toLowerCase(java.util.Locale.ROOT));
        }
        // The war ninjas go home.
        for (UUID id : new ArrayList<>(SOLDIERS.keySet())) {
            if (level.getEntity(id) instanceof SparringNinja n) {
                n.discard();
            }
        }
        SOLDIERS.clear();
        kind = Kind.NONE;
        current = Kind.NONE;
        boss = null;
        finalBattle = false;
        long now = level.getGameTime();
        if (was == Kind.WAR) {
            nextWar = now + NoirmConfig.WAR_EVERY_MINUTES.get() * 1200L;
        }
        nextSmall = now + NoirmConfig.SMALL_EVENT_MINUTES.get() * 1200L;
        clearBars();
        setDirty();
    }

    private static void clearBars() {
        if (warBar != null) {
            warBar.removeAllPlayers();
        }
        if (kageBar != null) {
            kageBar.removeAllPlayers();
            kageBar = null;
        }
    }

    private void pickSides(ServerLevel level, ServerPlayer anchor, RandomSource r) {
        VillagePalette[] all = VillagePalette.values();
        sideA = all[r.nextInt(all.length)];
        do {
            sideB = all[r.nextInt(all.length)];
        } while (sideB == sideA && all.length > 1);
    }

    /** Two built villages with different looks near {@code anchor}: the front is between them. */
    private boolean frontBetweenVillages(ServerLevel level, ServerPlayer anchor) {
        BuiltVillages.Entry near = BuiltVillages.of(level).nearest(anchor.blockPosition(), VILLAGE_RANGE);
        if (near == null) {
            return false;
        }
        BuiltVillages.Entry other = null;
        for (BuiltVillages.Entry e : BuiltVillages.of(level).all()) {
            if (e.palette() != near.palette() && e.centre().distSqr(anchor.blockPosition()) < (double) VILLAGE_RANGE * VILLAGE_RANGE
                    && (other == null || e.centre().distSqr(near.centre()) < other.centre().distSqr(near.centre()))) {
                other = e;
            }
        }
        if (other == null) {
            return false;
        }
        sideA = near.palette();
        sideB = other.palette();
        int x = (near.centre().getX() + other.centre().getX()) / 2, z = (near.centre().getZ() + other.centre().getZ()) / 2;
        front = surface(level, x, z, anchor.getBlockY());
        axis = (float) Math.atan2(near.centre().getZ() - z, near.centre().getX() - x);
        return true;
    }

    private static BlockPos awayFrom(ServerLevel level, BlockPos origin, int distance, RandomSource r) {
        double a = r.nextDouble() * Math.PI * 2;
        return surface(level, origin.getX() + (int) (Math.cos(a) * distance), origin.getZ() + (int) (Math.sin(a) * distance), origin.getY());
    }

    private static BlockPos surface(ServerLevel level, int x, int z, int fallbackY) {
        BlockPos column = new BlockPos(x, fallbackY, z);
        return level.hasChunkAt(column) ? new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z) : column;
    }

    private static void announce(ServerLevel level, String key, Object... args) {
        Component title = Component.translatable(key + ".title").withStyle(ChatFormatting.RED, ChatFormatting.BOLD);
        Component text = Component.translatable(key, args).withStyle(ChatFormatting.GOLD);
        for (ServerPlayer p : level.getServer().getPlayerList().getPlayers()) {
            p.sendSystemMessage(text);
            p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
            p.connection.send(new ClientboundSetTitleTextPacket(title));
            p.connection.send(new ClientboundSetSubtitleTextPacket(text));
        }
    }

    // ------------------------------------------------------------ bringing people in

    /** Where {@code side}'s squads turn up: its half of the front. */
    BlockPos sidePoint(ServerLevel level, int side, RandomSource r) {
        double a = axis + (side == SIDE_B ? Math.PI : 0) + (r.nextDouble() - 0.5) * 0.8;
        return surface(level, front.getX() + (int) (Math.cos(a) * SIDE_OFFSET), front.getZ() + (int) (Math.sin(a) * SIDE_OFFSET), front.getY());
    }

    /** A squad of {@code side} on its half of the front (near {@code player} for the danger level). */
    public List<SparringNinja> squad(ServerLevel level, int side, ServerPlayer player) {
        RandomSource r = level.getRandom();
        BlockPos point = sidePoint(level, side, r);
        BlockPos spot = WildSpawner.findSpot(level, point, r, 0, 12);
        if (spot == null) {
            spot = level.hasChunkAt(point) && WildSpawner.standable(level, point) ? point : null;
        }
        if (spot == null && level.hasChunkAt(front)) {
            spot = front; // (nothing better on that half: at the centre)
        }
        if (spot == null) {
            return List.of();
        }
        long played = player != null ? WildSpawner.playedTicks(player) : 0L;
        List<SparringNinja> squad = WildSpawner.spawn(level, Encounters.WAR_SQUAD, spot, WildSpawner.danger(level, spot, played), r, palette(side));
        for (SparringNinja n : squad) {
            enlist(n, side);
        }
        return squad;
    }

    private void enlist(SparringNinja ninja, int side) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Side", side);
        tag.putLong("War", start);
        ninja.getPersistentData().put(TAG, tag);
        SOLDIERS.put(ninja.getUUID(), side);
    }

    /** The losing side's Kage comes to the front: the final battle. */
    public SparringNinja summonKage(ServerLevel level, int side) {
        finalBattle = true;
        setDirty();
        RandomSource r = level.getRandom();
        SparringNinja kage = NoirmEntities.SPARRING_NINJA.get().create(level);
        if (kage == null) {
            return null;
        }
        BlockPos at = front;
        BlockPos spot = WildSpawner.findSpot(level, sidePoint(level, side, r), r, 0, 8);
        if (spot != null) {
            at = spot;
        }
        float strength = Mth.clamp(WildSpawner.danger(level, at, 0L) * KAGE_STRENGTH, 10f, com.noirm.player.ShinobiData.MAX_STAT);
        kage.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, r.nextFloat() * 360f, 0f);
        kage.setCombatStats(strength, strength);
        kage.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null, null);
        kage.joinClan(WorldClans.get(level.getServer()).rollForNewcomer(r));
        com.noirm.gear.ClanOutfits.dressResident(kage, "KAGE", palette(side), r);
        Component name = Component.translatable("event.noirm.kage", sideName(palette(side)));
        kage.setCustomName(name);
        kage.setCustomNameVisible(true);
        if (!level.addFreshEntity(kage)) {
            return null;
        }
        enlist(kage, side);
        boss = kage.getUUID();
        if (kageBar != null) {
            kageBar.removeAllPlayers();
        }
        kageBar = new ServerBossEvent(name, BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
        announce(level, "event.noirm.war.kage", sideName(palette(side)));
        return kage;
    }

    /** A strong rogue with a band, near {@code player}. */
    private void warlord(ServerLevel level, ServerPlayer player) {
        if (player == null) {
            return;
        }
        RandomSource r = level.getRandom();
        BlockPos spot = WildSpawner.findSpot(level, player.blockPosition(), r, 50, 70);
        if (spot == null) {
            return;
        }
        float danger = WildSpawner.danger(level, spot, WildSpawner.playedTicks(player)) * WARLORD_STRENGTH;
        List<SparringNinja> band = WildSpawner.spawn(level, Encounters.ROGUE_BAND, spot, danger, r);
        if (!band.isEmpty()) {
            band.get(0).setCustomName(Component.translatable("event.noirm.warlord"));
            band.get(0).setCustomNameVisible(true);
        }
    }

    /** A wild tailed beast (2-5 tails) near {@code at}. */
    private static void rampage(ServerLevel level, BlockPos at, RandomSource r) {
        TailedBeast beast = NoirmEntities.TAILED_BEAST.get().create(level);
        if (beast == null) {
            return;
        }
        beast.setTails(2 + r.nextInt(4));
        beast.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, r.nextFloat() * 360f, 0f);
        beast.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null, null);
        level.addFreshEntity(beast);
    }

    // ------------------------------------------------------------ events

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        Integer side = SOLDIERS.remove(dead.getUUID());
        if (side == null || !(dead.level() instanceof ServerLevel level) || level.getServer() == null) {
            return;
        }
        WorldEvents events = get(level.getServer());
        if (events.kind != Kind.WAR) {
            return;
        }
        int points = event.getSource().getEntity() instanceof Player ? PLAYER_KILL_SCORE : 1;
        if (side == SIDE_A) {
            events.scoreB += points;
        } else {
            events.scoreA += points;
        }
        events.setDirty();
        if (dead.getUUID().equals(events.boss)) {
            events.finish(level, side == SIDE_A ? SIDE_B : SIDE_A); // the Kage fell: the other side wins
        }
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof SparringNinja ninja) || SOLDIERS.containsKey(ninja.getUUID())) {
            return;
        }
        CompoundTag data = ninja.getPersistentData();
        if (!data.contains(TAG) || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        WorldEvents events = get(level.getServer());
        CompoundTag tag = data.getCompound(TAG);
        if (events.kind == Kind.NONE || tag.getLong("War") != events.start) {
            event.setCanceled(true); // from a war that's over
        } else {
            SOLDIERS.put(ninja.getUUID(), tag.getInt("Side"));
        }
    }

    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide()) {
            SOLDIERS.remove(event.getEntity().getUUID());
        }
    }

    /** Sneak + use on a Kage, patrol or guard of a side's village: you join that side. */
    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getLevel().isClientSide() || !event.getEntity().isShiftKeyDown() || current != Kind.WAR
                || !(event.getTarget() instanceof SparringNinja ninja) || !ninja.isResident()
                || !java.util.Set.of("KAGE", "PATROL", "GUARD").contains(ninja.villageRole())
                || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        WorldEvents events = get(level.getServer());
        int side = events.sideFor(WildSpawner.paletteNear(level, ninja.blockPosition()));
        if (side == SIDE_NEUTRAL) {
            return;
        }
        events.join(event.getEntity(), side);
        event.getEntity().sendSystemMessage(Component.translatable("event.noirm.joined", sideName(events.palette(side))).withStyle(ChatFormatting.GOLD));
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        SOLDIERS.clear();
        current = Kind.NONE;
        warBar = null;
        kageBar = null;
    }

    // ------------------------------------------------------------ saving

    public static WorldEvents load(CompoundTag tag) {
        WorldEvents e = new WorldEvents();
        try {
            e.kind = Kind.valueOf(tag.getString("Kind"));
        } catch (IllegalArgumentException ex) {
            e.kind = Kind.NONE;
        }
        e.start = tag.getLong("Start");
        e.end = tag.getLong("End");
        e.sideA = VillagePalette.byOrdinal(tag.getInt("SideA"));
        e.sideB = VillagePalette.byOrdinal(tag.getInt("SideB"));
        e.front = new BlockPos(tag.getInt("FX"), tag.getInt("FY"), tag.getInt("FZ"));
        e.axis = tag.getFloat("Axis");
        e.scoreA = tag.getInt("ScoreA");
        e.scoreB = tag.getInt("ScoreB");
        e.finalBattle = tag.getBoolean("Final");
        e.boss = tag.hasUUID("Boss") ? tag.getUUID("Boss") : null;
        e.nextWar = tag.getLong("NextWar");
        e.nextSmall = tag.getLong("NextSmall");
        for (Tag t : tag.getList("Sides", Tag.TAG_COMPOUND)) {
            CompoundTag s = (CompoundTag) t;
            e.sides.put(s.getUUID("Id"), s.getInt("Side"));
        }
        for (Tag t : tag.getList("Fought", Tag.TAG_COMPOUND)) {
            e.fought.add(((CompoundTag) t).getUUID("Id"));
        }
        return e;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putString("Kind", kind.name());
        tag.putLong("Start", start);
        tag.putLong("End", end);
        tag.putInt("SideA", sideA.ordinal());
        tag.putInt("SideB", sideB.ordinal());
        tag.putInt("FX", front.getX());
        tag.putInt("FY", front.getY());
        tag.putInt("FZ", front.getZ());
        tag.putFloat("Axis", axis);
        tag.putInt("ScoreA", scoreA);
        tag.putInt("ScoreB", scoreB);
        tag.putBoolean("Final", finalBattle);
        if (boss != null) {
            tag.putUUID("Boss", boss);
        }
        tag.putLong("NextWar", nextWar);
        tag.putLong("NextSmall", nextSmall);
        ListTag list = new ListTag();
        for (Map.Entry<UUID, Integer> s : sides.entrySet()) {
            CompoundTag c = new CompoundTag();
            c.putUUID("Id", s.getKey());
            c.putInt("Side", s.getValue());
            list.add(c);
        }
        tag.put("Sides", list);
        ListTag fought = new ListTag();
        for (UUID id : this.fought) {
            CompoundTag c = new CompoundTag();
            c.putUUID("Id", id);
            fought.add(c);
        }
        tag.put("Fought", fought);
        return tag;
    }
}
