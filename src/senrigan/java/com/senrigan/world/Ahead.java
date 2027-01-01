package com.senrigan.world;

import com.senrigan.Senrigan;
import com.senrigan.SenriganConfig;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Makes land before anybody needs it, a few chunks at a time and only while the game keeps up: round the place somebody wakes up,
 * what the "prepare this world" button asked for, ahead of whoever is walking, and round whoever stands still. It remembers what has
 * been made, so nothing is loaded twice for it.
 */
@Mod.EventBusSubscriber(modid = Senrigan.ID)
public final class Ahead {
    private static final TicketType<ChunkPos> TICKET = TicketType.create("senrigan_ahead", Comparator.comparingLong(ChunkPos::toLong));
    /** Chunks being made at once: while somebody waits for them, for the button, and for walking and idling. */
    private static final int WAITING = 96, ASKED = 128, QUIET = 8;

    /** The chunks this world has made already: one bit each, by region file. */
    private static final class Made extends SavedData {
        final Map<Long, BitSet> regions = new HashMap<>();

        static Made of(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(Made::read, Made::new, "senrigan_ahead");
        }

        static Made read(CompoundTag tag) {
            Made m = new Made();
            for (String k : tag.getAllKeys()) {
                if (tag.get(k) instanceof LongArrayTag bits) {
                    m.regions.put(Long.parseLong(k, 36), BitSet.valueOf(bits.getAsLongArray()));
                }
            }
            return m;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            regions.forEach((k, bits) -> tag.putLongArray(Long.toString(k, 36), bits.toLongArray()));
            return tag;
        }

        boolean has(int x, int z) {
            BitSet b = regions.get(ChunkPos.asLong(x >> 5, z >> 5));
            return b != null && b.get((z & 31) << 5 | x & 31);
        }

        void add(int x, int z) {
            BitSet b = regions.computeIfAbsent(ChunkPos.asLong(x >> 5, z >> 5), k -> new BitSet(1024));
            int bit = (z & 31) << 5 | x & 31;
            if (!b.get(bit)) {
                b.set(bit);
                setDirty();
            }
        }
    }

    /** Chunks to make, nearest first. */
    private static final class Job {
        final ArrayDeque<Long> left = new ArrayDeque<>();
        int all, waits;

        boolean done() {
            return left.isEmpty() && waits == 0;
        }
    }

    private record Going(Job job, int since) {}

    private static final Map<Long, Going> GOING = new HashMap<>();
    private static ServerLevel level;
    private static Made made;
    private static Job start, asked;
    private static final Map<java.util.UUID, Vec3> WAS = new HashMap<>();
    private static final Map<java.util.UUID, Job> QUIETS = new HashMap<>();
    private static int askedKm;
    private static long askedSince;
    private static int askedMade;

    private Ahead() {}

    /**
     * How much of the land asked for may be made at once with the memory there is. Land on its way in and out weighs a lot: on 4 GB with a hundred other mods it
     * once filled everything, and the game froze (2026-12-31). Above {@link #TIGHT} it slows down, above {@link #FULL} it waits for room.
     */
    private static final double TIGHT = 0.72, FULL = 0.84;
    private static final int ROOMY_MB = 5000;
    private static long waiting;
    private static int held;

    public static int fits(int most, double full, long maxMb) {
        int n = maxMb < ROOMY_MB ? most / 2 : most;
        return full > FULL ? 0 : full > TIGHT ? Math.max(QUIET, n / 4) : n;
    }

    private static int fits(int most) {
        Runtime r = Runtime.getRuntime();
        int n = fits(most, (r.totalMemory() - r.freeMemory()) / (double) r.maxMemory(), r.maxMemory() >> 20);
        held = n == 0 ? held + 1 : 0;
        waiting += n == 0 ? 1 : 0;
        return held > 200 ? QUIET : n; // (never stuck for good)
    }

    /** Whether this level's land is ours. */
    public static boolean ours(ServerLevel l) {
        return l != null && l.getChunkSource().getGenerator() instanceof SenriganGenerator;
    }

    private static boolean here(MinecraftServer server) {
        ServerLevel l = server.overworld();
        if (level != l) {
            forget();
            if (ours(l)) {
                level = l;
                made = Made.of(l);
            }
        }
        return level != null;
    }

    private static void forget() {
        GOING.clear();
        QUIETS.clear();
        WAS.clear();
        level = null;
        made = null;
        start = asked = null;
        askedKm = 0;
    }

    // ---------------------------------------------------------------- asking

    /** All chunks within {@code reach} chunks of a spot, nearest first, without those already made. */
    private static void ring(Job job, int cx, int cz, int reach) {
        List<long[]> all = new ArrayList<>();
        for (int x = -reach; x <= reach; x++) {
            for (int z = -reach; z <= reach; z++) {
                int d = x * x + z * z;
                if (d <= reach * reach && !made.has(cx + x, cz + z)) {
                    all.add(new long[] {d, ChunkPos.asLong(cx + x, cz + z)});
                }
            }
        }
        all.sort(Comparator.comparingLong(a -> a[0]));
        all.forEach(a -> job.left.add(a[1]));
        job.all += all.size();
    }

    /** Land for somebody who is about to wake up at a spot. The answer turns true when {@code blocks} round it are made. */
    public static java.util.function.BooleanSupplier wake(ServerLevel l, int x, int z, int blocks) {
        if (!here(l.getServer())) {
            return () -> true;
        }
        Job job = new Job();
        ring(job, x >> 4, z >> 4, blocks >> 4);
        start = job;
        return job::done;
    }

    /** The button: everything within {@code km} of the middle, villages and the roads between them first. 0 stops it. */
    public static void prepare(MinecraftServer server, int km) {
        if (!here(server)) {
            return;
        }
        asked = null;
        askedKm = km;
        askedSince = System.nanoTime();
        askedMade = 0;
        waiting = 0;
        if (km <= 0) {
            return;
        }
        var mid = server.getPlayerList().getPlayers().isEmpty() ? level.getSharedSpawnPos() : server.getPlayerList().getPlayers().get(0).blockPosition();
        int cx = mid.getX() >> 4, cz = mid.getZ() >> 4, reach = km * 1000 >> 4;
        java.util.LinkedHashSet<Long> first = new java.util.LinkedHashSet<>();
        {
            Tile t = SenriganGenerator.map(level.getChunkSource().randomState()).tileAt(mid.getX(), mid.getZ());
            for (var s : t.plan.places) {
                int around = around(s);
                if (s.distanceTo(mid.getX(), mid.getZ()) < km * 1000) {
                    for (int x = -around; x <= around; x++) {
                        for (int z = -around; z <= around; z++) {
                            first.add(ChunkPos.asLong((s.x() >> 4) + x, (s.z() >> 4) + z));
                        }
                    }
                }
            }
            for (var w : t.plan.ways) {
                for (int i = 0; i < w.xs.length; i++) {
                    int x = (int) w.xs[i] >> 4, z = (int) w.zs[i] >> 4;
                    if (Math.hypot(x - cx, z - cz) < reach) {
                        for (int k = 0; k < 9; k++) {
                            first.add(ChunkPos.asLong(x + k % 3 - 1, z + k / 3 - 1));
                        }
                    }
                }
            }
        }
        Job job = new Job();
        for (long k : first) {
            if (!made.has(ChunkPos.getX(k), ChunkPos.getZ(k))) {
                job.left.add(k);
            }
        }
        job.all = job.left.size();
        ring(job, cx, cz, reach);
        asked = job;
    }

    /** What the button's screen shows: kilometres asked for (0: nothing), chunks left, of how many, chunks a second. */
    public record Progress(int km, int left, int all, float speed) {}

    public static Progress progress() {
        Job job = asked;
        if (job == null || askedKm == 0) {
            return new Progress(0, 0, 0, 0);
        }
        double s = (System.nanoTime() - askedSince) / 1e9;
        return new Progress(askedKm, job.left.size() + job.waits, job.all, (float) ((job.all - job.left.size() - job.waits) / Math.max(1, s)));
    }

    // ---------------------------------------------------------------- making

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        AtlasMap.breathe();
        if (event.phase != TickEvent.Phase.END || !here(event.getServer())) {
            return;
        }
        int now = event.getServer().getTickCount();
        for (Iterator<Map.Entry<Long, Going>> it = GOING.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            int x = ChunkPos.getX(e.getKey()), z = ChunkPos.getZ(e.getKey());
            boolean there = level.getChunkSource().getChunkNow(x, z) != null;
            if (there || now - e.getValue().since > 1200) {
                ChunkPos pos = new ChunkPos(x, z);
                level.getChunkSource().removeRegionTicket(TICKET, pos, 0, pos);
                e.getValue().job.waits--;
                if (there) {
                    made.add(x, z);
                    askedMade += e.getValue().job == asked ? 1 : 0;
                }
                it.remove();
            }
        }
        float ms = event.getServer().getAverageTickTime();
        if (start != null) {
            feed(start, WAITING, now);
            if (start.done()) {
                start = null;
            }
            return;
        }
        if (asked != null) {
            if (now % 1200 == 0) {
                Senrigan.LOG.info("Preparing: {} of {} chunks left, {} a second, {} ms a tick, waited {} ticks for memory", asked.left.size(), asked.all, Math.round(progress().speed), Math.round(ms), waiting);
            }
            feed(asked, fits(ms < 45 ? ASKED : ms < 90 ? ASKED / 3 : QUIET), now);
            if (asked.done()) {
                Senrigan.LOG.info("Prepared {} km: {} chunks in {} s", askedKm, askedMade, (System.nanoTime() - askedSince) / 1_000_000_000L);
                if (askedMade > 0) {
                    event.getServer().getPlayerList().broadcastSystemMessage(net.minecraft.network.chat.Component.translatable("senrigan.prepare.ready", askedKm).withStyle(net.minecraft.ChatFormatting.GOLD), false);
                }
                asked = null;
                askedKm = 0;
            }
            return;
        }
        if (!SenriganConfig.AHEAD.get() || ms > 30) {
            return;
        }
        if (now % 40 == 0) {
            QUIETS.keySet().removeIf(id -> event.getServer().getPlayerList().getPlayer(id) == null);
            for (ServerPlayer p : event.getServer().getPlayerList().getPlayers()) {
                if (p.level() == level) {
                    plan(p);
                }
            }
        }
        int quiet = fits(QUIET);
        QUIETS.values().forEach(job -> feed(job, quiet, now));
    }

    /** Where a player goes, a strip of land as wide as their view; where they stay, rings beyond it. */
    private static void plan(ServerPlayer p) {
        Vec3 is = p.position(), was = WAS.put(p.getUUID(), is);
        int view = p.server.getPlayerList().getViewDistance(), cx = p.chunkPosition().x, cz = p.chunkPosition().z, more = SenriganConfig.AHEAD_CHUNKS.get();
        Job job = new Job();
        village(job, is);
        double dx = was == null ? 0 : is.x - was.x, dz = was == null ? 0 : is.z - was.z, go = Math.hypot(dx, dz);
        if (go > 5 && go < 200) { // (two seconds' walk)
            dx /= go;
            dz /= go;
            for (int ahead = view; ahead <= view + more && job.left.size() < 160; ahead++) {
                for (int side = -view / 2; side <= view / 2; side++) {
                    int x = cx + (int) Math.round(dx * ahead - dz * side), z = cz + (int) Math.round(dz * ahead + dx * side);
                    if (!made.has(x, z)) {
                        job.left.add(ChunkPos.asLong(x, z));
                    }
                }
            }
        } else {
            for (int r = view; r <= view + more && job.left.size() < 160; r++) {
                for (int k = -r; k <= r; k++) {
                    for (long c : new long[] {ChunkPos.asLong(cx + k, cz - r), ChunkPos.asLong(cx + k, cz + r), ChunkPos.asLong(cx - r, cz + k), ChunkPos.asLong(cx + r, cz + k)}) {
                        if (!made.has(ChunkPos.getX(c), ChunkPos.getZ(c))) {
                            job.left.add(c);
                        }
                    }
                }
            }
        }
        QUIETS.put(p.getUUID(), job);
    }

    /** A village or town somebody comes near is made whole before they can make out its houses, so it never stands there as an empty field. */
    private static void village(Job job, Vec3 is) {
        com.noirm.world.lands.Settlement near = null;
        double best = VILLAGE_FROM;
        for (var s : SenriganGenerator.map(level.getChunkSource().randomState()).tileAt((int) is.x, (int) is.z).plan.places) {
            double d = s.role() == com.noirm.world.lands.SettlementRole.OUTPOST ? 1e9 : s.distanceTo((int) is.x, (int) is.z) - (s.role() == com.noirm.world.lands.SettlementRole.CAPITAL ? 300 : 0);
            if (d < best && !made.has((s.x() >> 4) + around(s), (s.z() >> 4) + around(s))) {
                best = d;
                near = s;
            }
        }
        if (near == null) {
            return;
        }
        int cx = near.x() >> 4, cz = near.z() >> 4;
        for (int r = 0; r <= around(near) && job.left.size() < 160; r++) {
            for (int x = -r; x <= r; x++) {
                for (int z = -r; z <= r; z++) {
                    if (Math.max(Math.abs(x), Math.abs(z)) == r && !made.has(cx + x, cz + z)) {
                        job.left.add(ChunkPos.asLong(cx + x, cz + z));
                    }
                }
            }
        }
    }

    private static final int VILLAGE_FROM = 800;

    /** Half a place's width in chunks. */
    private static int around(com.noirm.world.lands.Settlement s) {
        return s.role() == com.noirm.world.lands.SettlementRole.CAPITAL ? 9 : 4;
    }

    private static void feed(Job job, int most, int now) {
        while (GOING.size() < most && !job.left.isEmpty()) {
            long k = job.left.poll();
            int x = ChunkPos.getX(k), z = ChunkPos.getZ(k);
            if (made.has(x, z) || GOING.containsKey(k)) {
                continue;
            }
            ChunkPos pos = new ChunkPos(x, z);
            level.getChunkSource().addRegionTicket(TICKET, pos, 0, pos);
            GOING.put(k, new Going(job, now));
            job.waits++;
        }
    }

    @SubscribeEvent
    public static void loaded(ChunkEvent.Load event) {
        if (event.getLevel() == level && made != null) {
            made.add(event.getChunk().getPos().x, event.getChunk().getPos().z);
        }
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        forget();
    }
}
