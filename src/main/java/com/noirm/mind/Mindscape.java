package com.noirm.mind;

import com.noirm.Noirm;
import com.noirm.entity.SparringNinja;
import com.noirm.genjutsu.GenjutsuMinds;
import com.noirm.master.Apprentices;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.science.InnerWorlds;
import com.noirm.traits.Talent;
import com.noirm.traits.Talents;
import com.noirm.training.Supplementary;
import com.noirm.vfx.Vfx;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The mindscape (docs/WAVE_SCIENCE.md, S2): a real dimension ({@link InnerWorlds#MINDSCAPE}) you enter with your mind,
 * by meditating ({@link MindWays}), at a waterfall, through a master's seal or with a mind seal scroll. You wake in a
 * dark, flooded hall ({@link MindHall}) whose look follows what lives in you; doors stand open for the trials you may face
 * today (the chain of five in order, one per inhabitant). Walk through one and its trial begins ({@link TrialLogic}).
 * <ul>
 *   <li><b>Time outside stands still</b> while everyone online is in there: the day and the weather wait.</li>
 *   <li><b>Winning</b> gives Willpower and Control (and, for the fear, a chance to lose a weakness; for an inhabitant, a
 *       lasting hold over it). <b>Failing</b> (going down in there, the trial's own loss, leaving mid-trial) wakes you
 *       shaken (weak, slow, chakra halved) and that door stays shut until tomorrow. Nobody dies in there.</li>
 *   <li>A session lasts at most {@link #MAX_TICKS}; sneaking in the hall for {@link #WAKE_SNEAK_TICKS} wakes you.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Mindscape {
    public static final int SLOT_SPACING = 1024;
    public static final int HALL_Y = 64;
    public static final int MAX_TICKS = 20 * 60 * 10;
    /** Between walking through a door and the trial's first figure. */
    public static final int COUNTDOWN = 50;
    /** Between a result and waking up. */
    public static final int END_DELAY = 60;
    public static final int WAKE_SNEAK_TICKS = 60;
    /** Shaken after a failure: weakness and slowness this long, and chakra halved. */
    public static final int SHAKEN_TICKS = 20 * 180;
    public static final float SHAKEN_CHAKRA = 0.5f;
    /** A chain trial won: this many points of Willpower and Control. */
    public static final int CHAIN_WIL = 2, CHAIN_CTL = 1;
    /** The dark self accepted: this much more Willpower. An inhabitant's trial won: this much. */
    public static final int ACCEPT_WIL = 3, INHABITANT_WIL = 1;
    /** The fear beaten: the chance to lose a weakness, growing with each win, up to the max. */
    public static final float WEAKNESS_CHANCE = 0.35f, WEAKNESS_CHANCE_STEP = 0.15f, WEAKNESS_CHANCE_MAX = 0.8f;
    /** Figures that drift this far from the hall are pulled back. */
    public static final double LEASH = 22;

    public enum Result { OK, BUSY, NO_DIMENSION, LOCKED }

    /** One stay in the mindscape. */
    public static final class Session {
        final UUID player;
        final ServerLevel level;
        final BlockPos origin;
        final int slot;
        final boolean teleported;
        final long startedAt;
        final Map<Trial, BlockPos> doors = new EnumMap<>(Trial.class);
        final List<UUID> displays = new ArrayList<>();
        final List<UUID> figures = new ArrayList<>();
        Trial trial;
        long trialStart, spawnAt, trialEnd;
        boolean spawned;
        /** The trial's gauge, 0..100 (grip, tug, acceptance, takeover; see {@link TrialLogic.Gauge}). */
        float meter;
        int phase;
        long lastSpawn, lastPlayerHit, nextLine;
        int line, hitsOnDark, sneakTicks, downed;
        UUID beast;
        boolean over, won;
        String why = "";
        long endAt;

        Session(UUID player, ServerLevel level, BlockPos origin, int slot, boolean teleported, long now) {
            this.player = player;
            this.level = level;
            this.origin = origin;
            this.slot = slot;
            this.teleported = teleported;
            this.startedAt = now;
        }

        public Trial trial() {
            return trial;
        }

        public float meter() {
            return meter;
        }

        public boolean over() {
            return over;
        }

        public boolean won() {
            return won;
        }

        public String why() {
            return why;
        }

        public BlockPos origin() {
            return origin;
        }

        public ServerLevel level() {
            return level;
        }

        public Map<Trial, BlockPos> doors() {
            return doors;
        }

        public boolean spawned() {
            return spawned;
        }

        public List<UUID> figureIds() {
            return figures;
        }

        /** The trial's seconds left (0 with no clock). */
        public int secondsLeft() {
            return trial == null || trialEnd <= 0 ? 0 : (int) Math.max(0, (trialEnd - level.getGameTime() + 19) / 20);
        }
    }

    static final Map<UUID, Session> SESSIONS = new HashMap<>();
    /** Figure UUID → its player's UUID. */
    static final Map<UUID, UUID> FIGURE_OWNER = new HashMap<>();
    private static final Map<UUID, Player> TEST_PLAYERS = new HashMap<>();
    private static long frozenDay = -1;
    private static int[] frozenWeather;

    private Mindscape() {}

    // ---------------------------------------------------------------- queries

    public static boolean inSession(Player player) {
        return player != null && SESSIONS.containsKey(player.getUUID());
    }

    public static Session session(Player player) {
        return player == null ? null : SESSIONS.get(player.getUUID());
    }

    /** Whether {@code entity} is a figure of a running mindscape. */
    public static boolean owns(Entity entity) {
        return entity != null && FIGURE_OWNER.containsKey(entity.getUUID());
    }

    /** Whether {@code entity} is a mindscape figure (owned or not). */
    public static boolean isFigure(Entity entity) {
        return entity instanceof SparringNinja n && n.mindForm() > 0;
    }

    public static long today(net.minecraft.world.level.Level level) {
        return Apprentices.day(level);
    }

    /** Whether {@code player} may face {@code trial} today. */
    public static boolean available(Player player, Trial trial, long today) {
        if (!trial.present(player)) {
            return false;
        }
        if (MindData.lastDay(player, trial) >= today) {
            return false; // failed (or faced) today: tomorrow
        }
        if (trial.chain()) {
            if (MindData.won(player, trial)) {
                return trial == Trial.FEAR && weakness(player) != null; // the fear again, for another chance
            }
            return Trial.nextInChain(player) == trial;
        }
        return !MindData.won(player, trial);
    }

    /** The trials {@code player} may face today, in door order. */
    public static List<Trial> availableTrials(Player player) {
        long today = today(player.level());
        List<Trial> out = new ArrayList<>();
        for (Trial t : Trial.values()) {
            if (available(player, t, today)) {
                out.add(t);
            }
        }
        return out;
    }

    /** One of {@code player}'s weaknesses (negative talents), or null. */
    public static String weakness(Player player) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return null;
        }
        for (String id : data.talents().talents()) {
            Talent t = Talents.get(id);
            if (t != null && t.kind() == Talent.Kind.NEGATIVE) {
                return id;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- going in

    /** Opens {@code player}'s mind: the hall is built in the mindscape and they wake in it. {@code start}: a trial to begin at once. */
    public static Result enter(ServerPlayer player, Trial start) {
        if (inSession(player) || InnerWorlds.inner(player.level()) || com.noirm.science.Simulator.inSession(player)) {
            return Result.BUSY;
        }
        ServerLevel mind = InnerWorlds.level(player.server, InnerWorlds.MINDSCAPE);
        if (mind == null) {
            return Result.NO_DIMENSION;
        }
        if (start != null && !available(player, start, today(player.level())) && !player.hasPermissions(2)) {
            return Result.LOCKED;
        }
        int slot = freeSlot();
        BlockPos origin = new BlockPos(slot * SLOT_SPACING, HALL_Y, 0);
        Session s = new Session(player.getUUID(), mind, origin, slot, true, mind.getGameTime());
        List<Trial> open = availableTrials(player);
        if (start != null && !open.contains(start)) {
            open.add(start);
        }
        MindHall.build(mind, origin, player, open, s);
        InnerWorlds.saveReturn(player);
        if (com.noirm.senjutsu.Meditation.isMeditating(player)) {
            com.noirm.senjutsu.Meditation.stop(player);
        }
        InnerWorlds.enter(player, mind, MindHall.entry(origin), 0f);
        SESSIONS.put(player.getUUID(), s);
        welcome(player, s, open);
        if (start != null) {
            startTrial(player, start);
        }
        return Result.OK;
    }

    /** Opens a mind where {@code player} stands, with no hall or travel (the game tests). Figures appear around {@code origin}. */
    public static Result enterHere(Player player, BlockPos origin) {
        if (inSession(player)) {
            return Result.BUSY;
        }
        if (!(player.level() instanceof ServerLevel level)) {
            return Result.NO_DIMENSION;
        }
        Session s = new Session(player.getUUID(), level, origin, -1, false, level.getGameTime());
        SESSIONS.put(player.getUUID(), s);
        return Result.OK;
    }

    private static void welcome(ServerPlayer player, Session s, List<Trial> open) {
        player.sendSystemMessage(Component.translatable("mind.noirm.enter").withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.ITALIC));
        if (open.isEmpty()) {
            player.sendSystemMessage(Component.translatable("mind.noirm.quiet").withStyle(ChatFormatting.GRAY));
        } else {
            List<Component> names = new ArrayList<>();
            for (Trial t : open) {
                names.add(Component.translatable(t.nameKey()));
            }
            player.sendSystemMessage(Component.translatable("mind.noirm.doors", net.minecraft.network.chat.ComponentUtils.formatList(names,
                    Component.literal(", "))).withStyle(ChatFormatting.AQUA));
        }
        player.sendSystemMessage(Component.translatable("mind.noirm.wake_hint").withStyle(ChatFormatting.DARK_GRAY));
        player.level().playSound(null, player.blockPosition(), SoundEvents.AMBIENT_UNDERWATER_ENTER, SoundSource.PLAYERS, 1f, 0.6f);
        player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 0.6f, 0.5f);
        MindPackets.sendState(player, s);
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

    // ---------------------------------------------------------------- trials

    /** Begins {@code trial} (the door was walked through, or a command). */
    public static boolean startTrial(Player player, Trial trial) {
        Session s = session(player);
        if (s == null || s.trial != null || s.over) {
            return false;
        }
        long now = s.level.getGameTime();
        s.trial = trial;
        s.trialStart = now;
        s.spawnAt = now + COUNTDOWN;
        s.trialEnd = 0;
        s.spawned = false;
        s.meter = 0f;
        s.phase = 0;
        s.line = 0;
        s.hitsOnDark = 0;
        s.downed = 0;
        s.lastSpawn = now;
        s.nextLine = now;
        MindData.add(player, "Faced", 1);
        player.sendSystemMessage(Component.translatable(trial.nameKey()).withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
        player.sendSystemMessage(Component.translatable(trial.descKey()).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        player.level().playSound(null, player.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.2f, 0.7f);
        TrialLogic.begin(s, player);
        if (player instanceof ServerPlayer sp) {
            MindPackets.sendState(sp, s);
        }
        return true;
    }

    /** The trial is won: the gifts, then waking up after {@link #END_DELAY}. */
    public static void win(Player player) {
        Session s = session(player);
        if (s == null || s.over || s.trial == null) {
            return;
        }
        s.over = true;
        s.won = true;
        s.why = "won";
        s.endAt = s.level.getGameTime() + END_DELAY;
        Trial t = s.trial;
        clearFigures(s);
        player.setHealth(player.getMaxHealth());
        List<Component> gifts = reward(player, t);
        player.sendSystemMessage(Component.translatable("mind.noirm.won", Component.translatable(t.nameKey())).withStyle(ChatFormatting.GOLD));
        for (Component gift : gifts) {
            player.sendSystemMessage(gift);
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.8f, 0.8f);
        Vfx.shockwave(s.level, player.position().add(0, 0.1, 0), new Vfx.Palette(0xFFFFFF, 0xA8E8FF, 0x2A4A8A, 0xFFF4C0), 6f);
        Apprentices.progress(player, "mind_trial", 1f);
        if (player instanceof ServerPlayer sp) {
            MindPackets.sendState(sp, s);
        }
    }

    /** The trial is lost ({@code why}: fallen, swallowed, pulled, taken, time, left): wake shaken; the door waits a day. */
    public static void fail(Player player, String why) {
        Session s = session(player);
        if (s == null || s.over || s.trial == null) {
            return;
        }
        s.over = true;
        s.won = false;
        s.why = why;
        s.endAt = s.level.getGameTime() + END_DELAY;
        MindData.setLastDay(player, s.trial, today(player.level()));
        clearFigures(s);
        player.setHealth(Math.max(1f, player.getHealth()));
        player.sendSystemMessage(Component.translatable("mind.noirm.failed." + why).withStyle(ChatFormatting.RED));
        player.sendSystemMessage(Component.translatable("mind.noirm.retry_tomorrow", Component.translatable(s.trial.nameKey()))
                .withStyle(ChatFormatting.GRAY));
        player.level().playSound(null, player.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.5f, 0.6f);
        if (player instanceof ServerPlayer sp) {
            MindPackets.sendState(sp, s);
        }
    }

    /** What winning {@code t} gives (and records it); one line per gift. */
    static List<Component> reward(Player player, Trial t) {
        List<Component> out = new ArrayList<>();
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        boolean first = !MindData.won(player, t);
        MindData.setWon(player, t, true);
        MindData.addWin(player, t);
        if (data == null) {
            return out;
        }
        if (t.chain()) {
            if (first) {
                out.add(raise(data, Supplementary.Stat.WILLPOWER, CHAIN_WIL));
                out.add(raise(data, Supplementary.Stat.CONTROL, CHAIN_CTL));
            }
            switch (t) {
                case HALL -> out.add(Component.translatable("mind.noirm.gift.hall").withStyle(ChatFormatting.AQUA));
                case FEAR -> {
                    MindData.setLastDay(player, t, today(player.level())); // the fear can be faced again tomorrow
                    out.add(loseWeakness(player, data));
                }
                case DARK_SELF -> {
                    MindData.setFlag(player, MindData.ACCEPTED, true);
                    out.add(raise(data, Supplementary.Stat.WILLPOWER, ACCEPT_WIL));
                    out.add(Component.translatable("mind.noirm.gift.accepted").withStyle(ChatFormatting.AQUA));
                    com.noirm.chakra.ChakraEvents.shift(player, data, com.noirm.chakra.ChakraEvents.DARK_SELF_ACCEPTED); // at peace with yourself (wave 5)
                }
                default -> { }
            }
        } else {
            out.add(raise(data, Supplementary.Stat.WILLPOWER, INHABITANT_WIL));
            String flag = switch (t) {
                case BEAST -> MindData.BEAST_CONTROL;
                case KAMA -> MindData.KAMA_RESOLVE;
                case CURSE -> MindData.CURSE_QUIET;
                case CELLS -> MindData.CELLS_HOLD;
                default -> null;
            };
            if (flag != null) {
                MindData.setFlag(player, flag, true);
            }
            out.add(Component.translatable("mind.noirm.gift." + t.id()).withStyle(ChatFormatting.AQUA));
        }
        out.removeIf(c -> c == null);
        data.markDirty();
        data.markPowersDirty();
        return out;
    }

    private static Component raise(ShinobiData data, Supplementary.Stat stat, int points) {
        float before = Supplementary.stat(data, stat);
        float after = Math.min(ShinobiData.MAX_STAT, before + points);
        if (after <= before) {
            return null;
        }
        Supplementary.setStat(data, stat, after);
        return Component.translatable("mind.noirm.gift.stat", Math.round(after - before),
                Component.translatable("stat.noirm." + (stat == Supplementary.Stat.CONTROL ? "control" : "willpower"))).withStyle(ChatFormatting.GREEN);
    }

    /** The fear beaten: a chance to lose one weakness (better each win). */
    static Component loseWeakness(Player player, ShinobiData data) {
        String weak = weakness(player);
        if (weak == null) {
            return Component.translatable("mind.noirm.gift.fear_none").withStyle(ChatFormatting.AQUA);
        }
        int wins = MindData.wins(player, Trial.FEAR);
        float chance = Math.min(WEAKNESS_CHANCE_MAX, WEAKNESS_CHANCE + WEAKNESS_CHANCE_STEP * Math.max(0, wins - 1));
        if (forceWeaknessRoll >= 0f ? forceWeaknessRoll < chance : player.getRandom().nextFloat() < chance) {
            data.talents().remove(weak);
            MindData.add(player, "WeaknessesLost", 1);
            com.noirm.gifts.GiftGrowth.overcome(player, data, weak); // it flips into its strength (wave 5)
            return Component.translatable("mind.noirm.gift.weakness_lost", Component.translatable(Talent.translationKey(weak)))
                    .withStyle(ChatFormatting.GOLD);
        }
        return Component.translatable("mind.noirm.gift.weakness_stays", Component.translatable(Talent.translationKey(weak)),
                Math.round(Math.min(WEAKNESS_CHANCE_MAX, chance + WEAKNESS_CHANCE_STEP) * 100)).withStyle(ChatFormatting.GRAY);
    }

    /** Tests: the weakness roll's value (below the chance = lost); negative = random. */
    public static float forceWeaknessRoll = -1f;

    // ---------------------------------------------------------------- waking up

    /** Wakes {@code player} at once: back where they meditated (shaken if they failed). */
    public static void finish(Player player) {
        Session s = SESSIONS.remove(player.getUUID());
        if (s == null) {
            return;
        }
        clearFigures(s);
        for (UUID id : s.displays) {
            Entity e = s.level.getEntity(id);
            if (e != null) {
                e.discard();
            }
        }
        boolean failed = s.trial != null && s.over && !s.won;
        if (s.teleported && player instanceof ServerPlayer sp) {
            InnerWorlds.sendBack(sp);
        }
        player.setHealth(Math.max(player.getHealth(), Math.min(player.getMaxHealth(), 6f)));
        if (failed) {
            shaken(player);
        } else {
            player.sendSystemMessage(Component.translatable("mind.noirm.wake").withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.ITALIC));
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.AMBIENT_UNDERWATER_EXIT, SoundSource.PLAYERS, 1f, 0.8f);
        if (player instanceof ServerPlayer sp) {
            MindPackets.sendClear(sp);
        }
    }

    /** Leaving on purpose: mid-trial it counts as a loss. */
    public static void leave(Player player) {
        Session s = session(player);
        if (s == null) {
            return;
        }
        if (s.trial != null && !s.over) {
            fail(player, "left");
        }
        finish(player);
    }

    /** Woken shaken: weak, slow, half your chakra. */
    public static void shaken(Player player) {
        player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, SHAKEN_TICKS, 0));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SHAKEN_TICKS, 0));
        ShinobiCapability.get(player).ifPresent(d -> d.setChakra(d.getChakra() * SHAKEN_CHAKRA));
        player.sendSystemMessage(Component.translatable("mind.noirm.shaken").withStyle(ChatFormatting.DARK_RED, ChatFormatting.ITALIC));
    }

    static void clearFigures(Session s) {
        for (UUID id : s.figures) {
            FIGURE_OWNER.remove(id);
            Entity e = s.level.getEntity(id);
            if (e != null) {
                if (e instanceof LivingEntity l) {
                    TrialLogic.dissolve(s.level, l);
                }
                e.discard();
            }
        }
        s.figures.clear();
        if (s.beast != null) {
            Entity e = s.level.getEntity(s.beast);
            if (e != null) {
                e.discard();
            }
            s.beast = null;
        }
    }

    /** Adds a figure to {@code s} (spawns it). */
    static void addFigure(Session s, Player player, SparringNinja figure) {
        FIGURE_OWNER.put(figure.getUUID(), player.getUUID());
        s.figures.add(figure.getUUID());
        s.level.addFreshEntity(figure);
    }

    /** The figures alive now. */
    public static List<SparringNinja> figures(Session s) {
        List<SparringNinja> out = new ArrayList<>();
        for (UUID id : s.figures) {
            if (s.level.getEntity(id) instanceof SparringNinja n && n.isAlive()) {
                out.add(n);
            }
        }
        return out;
    }

    /** A figure was beaten (it would have died; from {@code Simulator.defeated}). Returns false if it isn't a mind figure. */
    public static boolean figureDefeated(SparringNinja figure) {
        if (figure.mindForm() <= 0) {
            return false;
        }
        UUID owner = FIGURE_OWNER.remove(figure.getUUID());
        if (figure.level() instanceof ServerLevel level) {
            TrialLogic.dissolve(level, figure);
        }
        figure.discard();
        Session s = owner == null ? null : SESSIONS.get(owner);
        if (s == null) {
            return true;
        }
        s.figures.remove(figure.getUUID());
        Player player = player(figure.getServer(), owner);
        if (player != null && !s.over) {
            TrialLogic.figureDown(s, player, figure);
        }
        return true;
    }

    static Player player(MinecraftServer server, UUID id) {
        Player p = server == null ? null : server.getPlayerList().getPlayer(id);
        return p != null ? p : TEST_PLAYERS.get(id);
    }

    // ---------------------------------------------------------------- every tick

    public static void tick(Player player) {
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
            SESSIONS.remove(player.getUUID()); // they left some other way
            clearFigures(s);
            return;
        }
        if (now - s.startedAt > MAX_TICKS) {
            player.sendSystemMessage(Component.translatable("mind.noirm.time_up").withStyle(ChatFormatting.GRAY));
            if (s.trial != null) {
                fail(player, "time");
            } else {
                finish(player);
            }
            return;
        }
        if (s.trial == null) {
            if (s.teleported) {
                Trial door = MindHall.doorAt(s, player.position());
                if (door != null) {
                    startTrial(player, door);
                    return;
                }
            }
            s.sneakTicks = player.isShiftKeyDown() ? s.sneakTicks + 1 : 0;
            if (s.sneakTicks >= WAKE_SNEAK_TICKS) {
                finish(player);
            }
            return;
        }
        if (!s.spawned && now >= s.spawnAt) {
            s.spawned = true;
            TrialLogic.spawn(s, player);
        }
        if (s.spawned) {
            TrialLogic.tick(s, player, now);
            leash(s);
        }
        if (now % 10 == 0 && player instanceof ServerPlayer sp && session(player) == s) {
            MindPackets.sendState(sp, s);
        }
    }

    /** Figures that wander off the hall are brought back near the player. */
    private static void leash(Session s) {
        if (!s.teleported || s.level.getGameTime() % 20 != 0) {
            return;
        }
        Vec3 centre = Vec3.atBottomCenterOf(s.origin);
        for (SparringNinja n : figures(s)) {
            if (n.position().distanceTo(centre) > LEASH || n.getY() < s.origin.getY() - 3) {
                n.teleportTo(centre.x, centre.y, centre.z + 2);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide()) {
            return;
        }
        Player player = event.player;
        if (inSession(player)) {
            tick(player);
        }
        if (player.tickCount % 20 == 0 && GenjutsuMinds.inScene(player)) {
            endure(player, 1);
        }
    }

    /** {@code seconds} more of genjutsu endured (anywhere): resistance grows, Taiko's lesson counts. */
    public static void endure(Player player, int seconds) {
        MindData.setEndured(player, MindData.endured(player) + seconds);
        Apprentices.progress(player, "endure", seconds);
    }

    /** Time outside stands still while everyone online is in the mindscape. */
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        MinecraftServer server = event.getServer();
        boolean freeze = false;
        if (!SESSIONS.isEmpty()) {
            List<ServerPlayer> online = server.getPlayerList().getPlayers();
            freeze = !online.isEmpty();
            for (ServerPlayer p : online) {
                Session s = SESSIONS.get(p.getUUID());
                freeze &= s != null && s.teleported;
            }
        }
        ServerLevel overworld = server.overworld();
        if (!freeze) {
            frozenDay = -1;
            frozenWeather = null;
            return;
        }
        ServerLevelData info = (ServerLevelData) overworld.getLevelData();
        if (frozenDay < 0) {
            frozenDay = overworld.getDayTime();
            frozenWeather = new int[]{info.getClearWeatherTime(), info.getRainTime(), info.getThunderTime()};
        }
        overworld.setDayTime(frozenDay);
        info.setClearWeatherTime(frozenWeather[0]);
        info.setRainTime(frozenWeather[1]);
        info.setThunderTime(frozenWeather[2]);
    }

    /** Whether time outside is standing still right now. */
    public static boolean frozen() {
        return frozenDay >= 0;
    }

    // ---------------------------------------------------------------- harm in the mind

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onHurt(LivingHurtEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) {
            return;
        }
        Entity attacker = event.getSource().getEntity();
        if (victim instanceof Player player && inSession(player) && attacker != null && owns(attacker)) {
            TrialLogic.figureHitsPlayer(session(player), player, attacker, event);
        } else if (victim instanceof SparringNinja figure && owns(figure) && attacker instanceof Player player && inSession(player)) {
            TrialLogic.playerHitsFigure(session(player), player, figure, event);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onDamage(LivingDamageEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || !(entity instanceof Player player) || event.getAmount() < player.getHealth()) {
            return;
        }
        Session s = session(player);
        if (s == null || s.over || event.getSource().is(net.minecraft.world.damagesource.DamageTypes.FELL_OUT_OF_WORLD) && !s.teleported) {
            return;
        }
        event.setCanceled(true); // nobody dies in here
        player.setHealth(1f);
        if (s.trial != null) {
            fail(player, "fallen");
        } else {
            finish(player);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof Player player && inSession(player) && !event.isCanceled()) {
            Session s = SESSIONS.remove(player.getUUID()); // a real death in there (/kill): the mind simply closes
            clearFigures(s);
            com.noirm.science.ScienceData.root(player).remove("Return");
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (inSession(event.getEntity())) {
            finish(event.getEntity());
        }
    }

    @SubscribeEvent
    public static void onStopping(ServerStoppingEvent event) {
        for (ServerPlayer p : event.getServer().getPlayerList().getPlayers()) {
            if (inSession(p)) {
                finish(p);
            }
        }
        SESSIONS.clear();
        FIGURE_OWNER.clear();
        TEST_PLAYERS.clear();
        frozenDay = -1;
    }

    // ---------------------------------------------------------------- tests

    /** Tests: the trial's figures come now (no countdown). */
    public static void spawnNow(Player player) {
        Session s = session(player);
        if (s != null && s.trial != null && !s.spawned) {
            s.spawnAt = s.level.getGameTime();
            s.spawned = true;
            TrialLogic.spawn(s, player);
        }
    }

    /** Tests: builds a hall at {@code origin} with {@code open} doors (a session that isn't anyone's). */
    public static Session hallForTest(ServerLevel level, BlockPos origin, Player player, List<Trial> open) {
        Session s = new Session(player.getUUID(), level, origin, -1, false, level.getGameTime());
        MindHall.build(level, origin, player, open, s);
        return s;
    }

    /** Tests: the door {@code pos} stands in, or null. */
    public static Trial doorAt(Session s, net.minecraft.world.phys.Vec3 pos) {
        return MindHall.doorAt(s, pos);
    }

    /** Tests: takes a hall's labels away. */
    public static void closeHallForTest(Session s) {
        for (UUID id : s.displays) {
            Entity e = s.level.getEntity(id);
            if (e != null) {
                e.discard();
            }
        }
    }

    public static void registerTestPlayer(Player player) {
        TEST_PLAYERS.put(player.getUUID(), player);
    }

    public static void unregisterTestPlayer(Player player) {
        TEST_PLAYERS.remove(player.getUUID());
        Session s = SESSIONS.remove(player.getUUID());
        if (s != null) {
            clearFigures(s);
        }
    }
}
