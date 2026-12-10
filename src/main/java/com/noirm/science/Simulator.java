package com.noirm.science;

import com.noirm.Noirm;
import com.noirm.entity.SparringNinja;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.training.Supplementary;
import com.noirm.training.TrainingSystem;
import com.noirm.vfx.Vfx;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * The training simulator (docs/WAVE_SCIENCE.md). Lie in a simulator pod and your mind enters the simulation, where
 * holographic copies of ninjas you've met ({@link SimRecords}) fight you the way the originals would.
 *
 * <ul>
 *   <li><b>XP:</b> a sim fight teaches like a real one × {@link #SHARE}, but only for stats below {@link #CAP} (solo
 *       drills stop at {@link TrainingSystem#DRILL_CAP}). The neural accelerator (boost {@code sim_xp}) multiplies the
 *       share and adds {@link #CAP_BONUS} to the cap.</li>
 *   <li><b>No harm:</b> when you would die, the simulation ends and you wake at full health. Copies drop nothing and
 *       bring no heat, bounty or kill credit; when beaten they break apart into light.</li>
 *   <li><b>Crew:</b> crew mates within {@link #CREW_REACH} blocks of you come in, fight with you, train, and can't die:
 *       a crew mate who would is thrown back out.</li>
 *   <li><b>Ending:</b> beat every copy, fall, run out of time ({@link #MAX_TICKS}), or hold sneak for
 *       {@link #EJECT_TICKS} ticks to eject.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Simulator {
    /** Stats at or above this stop learning in the simulation. */
    public static final float CAP = 60f;
    /** A sim fight teaches this share of a real one. */
    public static final float SHARE = 0.8f;
    /** The neural accelerator raises the cap by this much while it runs. */
    public static final float CAP_BONUS = 15f;
    public static final int MAX_TICKS = 20 * 60 * 10;
    public static final int COUNTDOWN = 60;
    public static final int END_DELAY = 50;
    public static final int EJECT_TICKS = 60;
    public static final int CREW_REACH = 12;
    public static final int POD_REACH = 6;
    public static final int MAX_COPIES = 3;
    public static final float[] LEVELS = {0.75f, 1f, 1.25f, 1.5f};
    /** Arenas sit this far apart along X, one slot per running session. */
    public static final int SLOT_SPACING = 1024;
    public static final int ARENA_Y = 80;

    /** The arena programs. */
    public enum Arena {
        GRID, FOREST, LAKE, RUINS;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Arena byKey(String key) {
            for (Arena a : values()) {
                if (a.key().equals(key)) {
                    return a;
                }
            }
            return null;
        }
    }

    /** How a start went. */
    public enum Result { OK, NO_RECORD, BUSY, NO_DIMENSION, NO_POD }

    /** One running simulation. */
    public static final class Session {
        final UUID player;
        final SimRecords.Record record;
        final int count;
        final float strength;
        final Arena arena;
        final boolean teleported;
        final ServerLevel level;
        final BlockPos origin;
        final int slot;
        final long startedAt;
        long spawnAt;
        final List<UUID> copies = new ArrayList<>();
        final List<UUID> crew = new ArrayList<>();
        final Map<String, float[]> before = new LinkedHashMap<>();
        int beaten;
        boolean spawned;
        boolean over;
        boolean won;
        String why = "";
        long endAt;
        long fightStart;
        int sneakTicks;

        public int beaten() {
            return beaten;
        }

        public String why() {
            return why;
        }

        Session(UUID player, SimRecords.Record record, int count, float strength, Arena arena, boolean teleported, ServerLevel level,
                BlockPos origin, int slot, long now) {
            this.player = player;
            this.record = record;
            this.count = count;
            this.strength = strength;
            this.arena = arena;
            this.teleported = teleported;
            this.level = level;
            this.origin = origin;
            this.slot = slot;
            this.startedAt = now;
            this.spawnAt = now + COUNTDOWN;
        }

        public int copiesLeft() {
            return copies.size();
        }

        public int count() {
            return count;
        }

        public boolean over() {
            return over;
        }

        public boolean won() {
            return won;
        }

        public SimRecords.Record record() {
            return record;
        }

        public ServerLevel level() {
            return level;
        }
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    /** Copy UUID → its player's UUID. */
    private static final Map<UUID, UUID> COPY_OWNER = new HashMap<>();

    private Simulator() {}

    // ---------------------------------------------------------------- queries

    public static boolean owns(SparringNinja copy) {
        return COPY_OWNER.containsKey(copy.getUUID());
    }

    public static boolean isCopy(Entity entity) {
        return entity instanceof SparringNinja ninja && ninja.isSimCopy();
    }

    public static boolean inSession(Player player) {
        return SESSIONS.containsKey(player.getUUID());
    }

    public static Session session(Player player) {
        return SESSIONS.get(player.getUUID());
    }

    /** The session {@code entity} is a crew mate in, or null. */
    private static Session crewSession(Entity entity) {
        for (Session s : SESSIONS.values()) {
            if (s.crew.contains(entity.getUUID())) {
                return s;
            }
        }
        return null;
    }

    /** The share of a real fight that a sim fight teaches {@code player} now (drugs included). */
    public static float share(Player player) {
        return SHARE * com.noirm.pills.PillEffects.simXpMultiplier(player);
    }

    /** The stat cap for sim XP for {@code player} now. */
    public static float cap(Player player) {
        return CAP + (com.noirm.pills.PillEffects.simXpMultiplier(player) > 1f ? CAP_BONUS : 0f);
    }

    /** Whether {@code player}'s stat (by save key: "Taijutsu", "Control"…) is still below the sim cap. */
    public static boolean belowCap(Player player, ShinobiData data, String statKey) {
        for (TrainingSystem.Stat stat : TrainingSystem.Stat.values()) {
            if (stat.key().equals(statKey)) {
                return TrainingSystem.stat(data, stat) < cap(player);
            }
        }
        for (Supplementary.Stat stat : Supplementary.Stat.values()) {
            if (stat.key().equals(statKey)) {
                return Supplementary.stat(data, stat) < cap(player);
            }
        }
        return true;
    }

    /** XP factor for hitting, dodging or parrying a copy: {@code base} × the share, or 0 at the cap. */
    public static float factor(Player player, TrainingSystem.Stat stat, float base) {
        return ShinobiCapability.get(player).map(d -> TrainingSystem.stat(d, stat) < cap(player) ? base * share(player) : 0f).orElse(0f);
    }

    // ---------------------------------------------------------------- starting

    /** Starts a simulation in the simulation dimension against record {@code index}. */
    public static Result start(ServerPlayer player, int index, Arena arena, int count, int levelIndex, boolean withCrew) {
        SimRecords.Record record = SimRecords.get(player, index);
        if (record == null) {
            return Result.NO_RECORD;
        }
        if (inSession(player) || InnerWorlds.inner(player.level())) {
            return Result.BUSY;
        }
        ServerLevel sim = InnerWorlds.level(player.server, InnerWorlds.SIMULATION);
        if (sim == null) {
            return Result.NO_DIMENSION;
        }
        int slot = freeSlot();
        BlockPos origin = new BlockPos(slot * SLOT_SPACING, ARENA_Y, 0);
        SimArena.build(sim, origin, arena == null ? Arena.GRID : arena, sim.getRandom());
        List<SparringNinja> crew = new ArrayList<>();
        if (withCrew) {
            for (SparringNinja ninja : player.level().getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(CREW_REACH),
                    n -> n.isAlive() && n.inCrew() && com.noirm.ally.Crew.sameSide(player, n))) {
                crew.add(ninja);
            }
        }
        Session s = new Session(player.getUUID(), record, clampCount(count), level(levelIndex), arena == null ? Arena.GRID : arena, true,
                sim, origin, slot, sim.getGameTime());
        snapshotStats(player, s);
        InnerWorlds.saveReturn(player);
        InnerWorlds.enter(player, sim, SimArena.playerSpot(origin), 180f);
        int i = 0;
        for (SparringNinja ninja : crew) {
            Entity moved = InnerWorlds.move(ninja, sim, SimArena.crewSpot(origin, i++), 180f);
            if (moved != null) {
                s.crew.add(moved.getUUID());
            }
        }
        SESSIONS.put(player.getUUID(), s);
        begin(player, s);
        return Result.OK;
    }

    /** Starts a simulation where {@code player} stands, with no arena or travel (the game tests). Copies appear at {@code origin}. */
    public static Result startHere(ServerPlayer player, BlockPos origin, int index, int count, int levelIndex) {
        SimRecords.Record record = SimRecords.get(player, index);
        if (record == null) {
            return Result.NO_RECORD;
        }
        if (inSession(player)) {
            return Result.BUSY;
        }
        ServerLevel level = player.serverLevel();
        Session s = new Session(player.getUUID(), record, clampCount(count), level(levelIndex), Arena.GRID, false, level, origin, -1,
                level.getGameTime());
        snapshotStats(player, s);
        SESSIONS.put(player.getUUID(), s);
        begin(player, s);
        return Result.OK;
    }

    private static void begin(ServerPlayer player, Session s) {
        ScienceData.usedTech(player, "sim");
        ScienceData.add(player, "SimSessions", 1);
        player.setHealth(player.getMaxHealth());
        player.sendSystemMessage(Component.translatable("sim.noirm.start", s.record.name(), s.count, Math.round(s.strength * 100),
                Component.translatable("sim.noirm.arena." + s.arena.key())).withStyle(ChatFormatting.AQUA));
        player.sendSystemMessage(Component.translatable("sim.noirm.eject_hint").withStyle(ChatFormatting.DARK_AQUA));
        player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.8f, 1.6f);
        SciencePackets.sendSimState(player, s);
    }

    private static int clampCount(int count) {
        return Math.max(1, Math.min(MAX_COPIES, count));
    }

    private static float level(int index) {
        return LEVELS[Math.max(0, Math.min(LEVELS.length - 1, index))];
    }

    private static int freeSlot() {
        for (int slot = 0; ; slot++) {
            boolean used = false;
            for (Session s : SESSIONS.values()) {
                used |= s.slot == slot;
            }
            if (!used) {
                return slot;
            }
        }
    }

    /** Stats before the fight, to show what it taught (value and XP of each). */
    private static void snapshotStats(Player player, Session s) {
        ShinobiCapability.get(player).ifPresent(data -> {
            for (TrainingSystem.Stat stat : TrainingSystem.Stat.values()) {
                s.before.put(stat.key(), new float[]{TrainingSystem.stat(data, stat), data.training().xp(stat)});
            }
            for (Supplementary.Stat stat : Supplementary.Stat.values()) {
                s.before.put(stat.key(), new float[]{Supplementary.stat(data, stat), data.training().xp(stat)});
            }
        });
    }

    /** XP gained since {@code before} (value, xp) for a stat now at (value, xp). */
    static float gained(float[] before, float value, float xp) {
        float total = 0f;
        for (float v = (float) Math.floor(before[0]); v < Math.floor(value); v++) {
            total += TrainingSystem.xpToNext(v);
        }
        return total + xp - before[1];
    }

    // ---------------------------------------------------------------- the copies

    /** Spawns the copies now (the countdown is over). */
    public static void spawnCopies(ServerPlayer player) {
        Session s = session(player);
        if (s == null || s.spawned) {
            return;
        }
        s.spawned = true;
        s.fightStart = s.level.getGameTime();
        for (int i = 0; i < s.count; i++) {
            SparringNinja copy = SimRecords.copy(s.level, s.record, s.strength);
            if (copy == null) {
                continue;
            }
            Vec3 at = s.teleported ? SimArena.copySpot(s.origin, i, s.count) : Vec3.atBottomCenterOf(s.origin).add(i * 2, 0, 0);
            copy.moveTo(at.x, at.y, at.z, 0f, 0f);
            copy.setYHeadRot(0f);
            COPY_OWNER.put(copy.getUUID(), player.getUUID());
            s.copies.add(copy.getUUID());
            s.level.addFreshEntity(copy);
            copy.setTarget(player);
            materialize(s.level, copy);
        }
        SciencePackets.sendSimState(player, s);
    }

    /** The copies alive now. */
    public static List<SparringNinja> copies(Session s) {
        List<SparringNinja> out = new ArrayList<>();
        for (UUID id : s.copies) {
            if (s.level.getEntity(id) instanceof SparringNinja n && n.isAlive()) {
                out.add(n);
            }
        }
        return out;
    }

    private static void materialize(ServerLevel level, LivingEntity copy) {
        Vec3 feet = copy.position();
        Vfx.spiral(level, feet, HOLO, 0.7f, 2.0f, 2.5f);
        Vfx.burst(level, Vfx.glow(0x6FF4FF, 0x1A6CFF, 0.35f, 0.05f, 18), feet.add(0, 1, 0), 30, 0.5, 0.05);
        level.playSound(null, copy.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 1f, 1.4f);
    }

    /** The hologram's colours (core, glow, shadow, flash). */
    public static final Vfx.Palette HOLO = new Vfx.Palette(0xC8FFFF, 0x4FE8FF, 0x0A2A44, 0xFFFFFF);

    /** A copy breaks apart into light. */
    static void shatter(ServerLevel level, LivingEntity copy) {
        Vec3 c = copy.position().add(0, copy.getBbHeight() * 0.5, 0);
        Vfx.burst(level, Vfx.shard(0x7FF6FF, 0.22f, 26), c, 60, 0.6, 0.35);
        Vfx.burst(level, Vfx.glow(0xFFFFFF, 0x2A8CFF, 0.5f, 0.02f, 14), c, 24, 0.4, 0.12);
        Vfx.shockwave(level, copy.position().add(0, 0.1, 0), HOLO, 3.0f);
        level.playSound(null, copy.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 1.2f, 0.7f);
        level.playSound(null, copy.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 0.8f, 1.6f);
    }

    /** {@code copy} was beaten (it would have died): it breaks apart and the fight's XP is given. */
    static void defeated(SparringNinja copy) {
        if (com.noirm.mind.Mindscape.figureDefeated(copy)) {
            return; // a mindscape figure: its trial decides
        }
        UUID owner = COPY_OWNER.remove(copy.getUUID());
        if (copy.level() instanceof ServerLevel level) {
            shatter(level, copy);
        }
        copy.discard();
        if (owner == null || copy.getServer() == null) {
            return;
        }
        ServerPlayer player = copy.getServer().getPlayerList().getPlayer(owner);
        Session s = SESSIONS.get(owner);
        if (s == null) {
            return;
        }
        s.copies.remove(copy.getUUID());
        s.beaten++;
        Player who = player != null ? player : testPlayer(owner);
        if (who != null) {
            com.noirm.training.KillXp.onDefeated(who, copy); // sim-scaled and capped (KillXp checks isCopy)
            if (s.copies.isEmpty()) {
                end(who, true, "won");
            } else if (who instanceof ServerPlayer sp) {
                SciencePackets.sendSimState(sp, s);
            }
        }
    }

    // ---------------------------------------------------------------- ending

    /** Ends {@code player}'s simulation ({@code why}: won, fallen, time, eject, left). The return comes after {@link #END_DELAY}. */
    public static void end(Player player, boolean won, String why) {
        Session s = session(player);
        if (s == null || s.over) {
            return;
        }
        s.over = true;
        s.won = won;
        s.why = why;
        s.endAt = s.level.getGameTime() + END_DELAY;
        for (SparringNinja copy : copies(s)) {
            COPY_OWNER.remove(copy.getUUID());
            shatter(s.level, copy);
            copy.discard();
        }
        s.copies.clear();
        player.setHealth(player.getMaxHealth());
        player.clearFire();
        player.level().playSound(null, player.blockPosition(), won ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.BEACON_DEACTIVATE,
                SoundSource.PLAYERS, 0.7f, won ? 1.2f : 0.8f);
        if (player instanceof ServerPlayer sp) {
            SciencePackets.sendSimState(sp, s);
        }
    }

    /** Ends at once (no delay): back to the pod, results shown. */
    public static void finish(Player player) {
        Session s = SESSIONS.remove(player.getUUID());
        if (s == null) {
            return;
        }
        for (UUID id : s.copies) {
            COPY_OWNER.remove(id);
            if (s.level.getEntity(id) instanceof SparringNinja n) {
                n.discard();
            }
        }
        int ticks = (int) Math.max(0, (s.over ? s.endAt - END_DELAY : s.level.getGameTime()) - (s.spawned ? s.fightStart : s.startedAt));
        boolean ejected = "eject".equals(s.why) || "left".equals(s.why) || "".equals(s.why);
        boolean best = false;
        if (!ejected) {
            best = SimRecords.result(player, s.record.id(), s.won, ticks);
            ScienceData.add(player, s.won ? "SimWins" : "SimLosses", 1);
        }
        // What it taught.
        List<SciencePackets.Gain> gains = new ArrayList<>();
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data != null) {
            float cap = cap(player);
            for (TrainingSystem.Stat stat : TrainingSystem.Stat.values()) {
                float[] b = s.before.get(stat.key());
                if (b != null) {
                    float value = TrainingSystem.stat(data, stat);
                    gains.add(new SciencePackets.Gain(stat.key(), gained(b, value, data.training().xp(stat)), (int) Math.floor(value) - (int) Math.floor(b[0]), value >= cap));
                }
            }
            for (Supplementary.Stat stat : Supplementary.Stat.values()) {
                float[] b = s.before.get(stat.key());
                if (b != null) {
                    float value = Supplementary.stat(data, stat);
                    gains.add(new SciencePackets.Gain(stat.key(), gained(b, value, data.training().xp(stat)), (int) Math.floor(value) - (int) Math.floor(b[0]), value >= cap));
                }
            }
        }
        if (player instanceof ServerPlayer sp) {
            if (s.teleported) {
                for (UUID id : s.crew) {
                    Entity crew = s.level.getEntity(id);
                    if (crew != null) {
                        sendCrewBack(sp, crew);
                    }
                }
                InnerWorlds.sendBack(sp);
                if (s.slot >= 0) {
                    SimArena.clear(s.level, s.origin);
                }
            }
            SciencePackets.sendSimResult(sp, s, ticks, gains, best);
            SciencePackets.sendSimState(sp, null);
            sp.sendSystemMessage(Component.translatable(ejected ? "sim.noirm.end.eject" : s.won ? "sim.noirm.end.won" : "sim.noirm.end.lost",
                    s.record.name(), s.beaten, s.count, formatTime(ticks)).withStyle(s.won ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        }
    }

    public static String formatTime(int ticks) {
        int seconds = ticks / 20;
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }

    /** A crew mate goes back to where its leader went in. */
    private static void sendCrewBack(ServerPlayer player, Entity crew) {
        net.minecraft.nbt.CompoundTag t = ScienceData.root(player).getCompound("Return");
        net.minecraft.resources.ResourceLocation dim = net.minecraft.resources.ResourceLocation.tryParse(t.getString("Dim"));
        ServerLevel to = dim == null ? null : player.server.getLevel(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, dim));
        if (to == null) {
            to = player.server.overworld();
        }
        Vec3 at = t.isEmpty() ? Vec3.atBottomCenterOf(to.getSharedSpawnPos()) : new Vec3(t.getDouble("X") + 1, t.getDouble("Y"), t.getDouble("Z"));
        if (crew instanceof LivingEntity living) {
            living.setHealth(living.getMaxHealth());
        }
        InnerWorlds.move(crew, to, at, t.getFloat("Yaw"));
    }

    // ---------------------------------------------------------------- ticking

    /** Every server tick of a player in a session (also called directly by the game tests). */
    public static void tick(ServerPlayer player) {
        Session s = session(player);
        if (s == null) {
            return;
        }
        long now = s.level.getGameTime();
        if (s.over) {
            if (now >= s.endAt) {
                finish(player);
            }
            return;
        }
        if (s.teleported && player.level() != s.level) {
            s.why = "left";
            finish(player); // they left the simulation some other way
            return;
        }
        if (!s.spawned && now >= s.spawnAt) {
            spawnCopies(player);
        }
        if (s.spawned) {
            List<SparringNinja> alive = copies(s);
            if (alive.size() < s.copies.size()) {
                s.copies.removeIf(id -> !(s.level.getEntity(id) instanceof SparringNinja n) || !n.isAlive());
            }
            for (SparringNinja copy : alive) {
                if (copy.getTarget() == null || !copy.getTarget().isAlive()) {
                    copy.setTarget(player);
                }
            }
            if (s.copies.isEmpty() && s.beaten > 0) {
                end(player, true, "won");
                return;
            }
            if (now - s.fightStart >= MAX_TICKS) {
                end(player, false, "time");
                return;
            }
        }
        if (com.noirm.downed.Downed.isDowned(player)) {
            end(player, false, "fallen");
            return;
        }
        if (player.isShiftKeyDown()) {
            if (++s.sneakTicks >= EJECT_TICKS) {
                end(player, false, "eject");
                return;
            }
        } else {
            s.sneakTicks = 0;
        }
        if (now % 20 == 0 && player.connection != null) {
            SciencePackets.sendSimState(player, s);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player && inSession(player)) {
            tick(player);
        }
    }

    // ---------------------------------------------------------------- no harm in the simulation

    private static boolean killing(DamageSource source) {
        return source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && !source.is(DamageTypes.FELL_OUT_OF_WORLD);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || event.getAmount() < entity.getHealth() || killing(event.getSource())) {
            return;
        }
        if (entity instanceof SparringNinja ninja && ninja.isSimCopy()) {
            event.setCanceled(true);
            defeated(ninja);
            return;
        }
        if (entity instanceof Player player && inSession(player) && !session(player).over) {
            event.setCanceled(true);
            end(player, false, "fallen");
            return;
        }
        Session crewOf = crewSession(entity);
        if (crewOf != null && !crewOf.over) {
            event.setCanceled(true);
            crewOf.crew.remove(entity.getUUID());
            entity.setHealth(entity.getMaxHealth());
            ServerPlayer owner = entity.getServer() == null ? null : entity.getServer().getPlayerList().getPlayer(crewOf.player);
            if (owner != null && crewOf.teleported) {
                shatter(crewOf.level, entity);
                sendCrewBack(owner, entity);
                owner.sendSystemMessage(Component.translatable("sim.noirm.crew_out", entity.getDisplayName()).withStyle(ChatFormatting.GRAY));
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof SparringNinja ninja && ninja.isSimCopy() && !killing(event.getSource())) {
            event.setCanceled(true);
            ninja.setHealth(1f);
            defeated(ninja);
        } else if (event.getEntity() instanceof Player player && inSession(player) && !event.isCanceled()) {
            Session s = SESSIONS.remove(player.getUUID()); // a real death in there (/kill): the simulation simply stops
            for (UUID id : s.copies) {
                COPY_OWNER.remove(id);
                if (s.level.getEntity(id) instanceof SparringNinja n) {
                    n.discard();
                }
            }
            ScienceData.root(player).remove("Return");
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDrops(LivingDropsEvent event) {
        if (isCopy(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onXpDrop(LivingExperienceDropEvent event) {
        if (isCopy(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && inSession(player)) {
            Session s = session(player);
            if (!s.over) {
                s.why = "left";
            }
            finish(player); // back to the pod before the save
        }
    }

    @SubscribeEvent
    public static void onStopping(ServerStoppingEvent event) {
        SESSIONS.clear();
        COPY_OWNER.clear();
    }

    // ---------------------------------------------------------------- records come from fights

    /** Who each player last recorded (so a long fight isn't recorded every second). */
    private static final Map<UUID, UUID> LAST_RECORDED = new HashMap<>();

    /** Once a second in a fight ({@code KillXp.tick}): the foe is recorded the first time. */
    public static void onFoe(Player player, LivingEntity foe) {
        if (!(foe instanceof SparringNinja ninja) || ninja.isSimCopy() || foe.getUUID().equals(LAST_RECORDED.get(player.getUUID()))) {
            return;
        }
        LAST_RECORDED.put(player.getUUID(), foe.getUUID());
        if (SimRecords.record(player, ninja, "fought") && player instanceof ServerPlayer sp && SimRecords.list(sp).size() <= 3) {
            sp.sendSystemMessage(Component.translatable("sim.noirm.recorded_first", ninja.getDisplayName()).withStyle(ChatFormatting.DARK_AQUA));
        }
    }

    // ---------------------------------------------------------------- tests

    private static final Map<UUID, Player> TEST_PLAYERS = new HashMap<>();

    /** Lets a test player (not in the player list) receive copy defeats. */
    public static void registerTestPlayer(Player player) {
        TEST_PLAYERS.put(player.getUUID(), player);
    }

    public static void unregisterTestPlayer(Player player) {
        TEST_PLAYERS.remove(player.getUUID());
    }

    static Player testPlayer(UUID id) {
        return id == null ? null : TEST_PLAYERS.get(id);
    }

    /** The copies near {@code at} (tests). */
    public static List<SparringNinja> copiesNear(ServerLevel level, Vec3 at, double reach) {
        return level.getEntitiesOfClass(SparringNinja.class, new AABB(at, at).inflate(reach), SparringNinja::isSimCopy);
    }
}
