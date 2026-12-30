package com.noirm.combat;

import com.noirm.Noirm;
import com.noirm.config.NoirmConfig;
import com.noirm.economy.Ryo;
import com.noirm.entity.SparringNinja;
import com.noirm.gear.Drapes;
import com.noirm.gear.NoirmGear;
import com.noirm.master.Apprentices;
import com.noirm.master.LessonTrials;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.training.KillXp;
import com.noirm.training.TrainingSystem;
import com.noirm.training.TrainingSystem.Stat;
import com.noirm.vfx.Vfx;
import com.noirm.world.Land;
import com.noirm.world.wild.Encounters;
import com.noirm.world.wild.WildNinjas;
import com.noirm.world.wild.WildSpawner;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeableLeatherItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The Hero Hunt (GA12, docs/COMBAT_DESIGN.md "Flow styles"): Garou's gauntlet. Ninjas who mean to stop you come in
 * {@link #WAVES} waves, each a little bigger and a little stronger, always measured against <b>your</b> stats (never
 * the area's danger), so it's a fair fight at any level. The heroes are ranked like the
 * Hero Association's: wave 1 is C-Class, wave 2 B-Class, wave 3 A-Class. Clear every wave and the hunt is yours: ryo (once
 * a Minecraft day, {@link #REWARD_COOLDOWN}, so it isn't a ryo farm) and a {@code hero_hunt} event that master lessons
 * can count.
 *
 * <p>A wave only falls to heroes that die (or are removed for good): a hero in an unloaded chunk or another dimension
 * still stands, and counts as out of reach. You lose by dying, being further than {@link #ESCAPE_RANGE} from every
 * hero for {@link #ESCAPE_TICKS}, logging out or running out of time; the heroes leave in smoke. Server side, in memory,
 * one hunt per player; the heroes are ordinary wild ninjas (group AI for free) tagged with {@link #TAG}, and a tagged
 * hero whose hunt is over is removed wherever it turns up (loaded again after a restart, or left behind).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class HeroHunt {
    public static final String TAG = "NoirmHeroHunt";
    /** Set on the hero who leads a wave (see {@link #markLeader}). */
    public static final String LEADER_TAG = "NoirmHeroLeader";

    // ------------------------------------------------------------ numbers (docs/TUNING.md)
    public static final int WAVES = 3;
    /** Heroes in wave 1, 2, 3. */
    public static final int[] WAVE_SIZE = {1, 2, 3};
    /** Each wave's stats as a share of yours (speed, taijutsu, vitality). */
    public static final float[] WAVE_STRENGTH = {0.85f, 0.9f, 1.0f};
    /** Nobody spawns weaker than this, so a brand-new character still gets a fight. */
    public static final float MIN_STAT = 12f;
    /** Ticks between one wave falling and the next arriving. */
    public static final int WAVE_GAP = 60;
    public static final int RING_MIN = 8, RING_MAX = 11;
    public static final double ESCAPE_RANGE = 64;
    public static final int ESCAPE_TICKS = 20 * 30;
    public static final int TIMEOUT = 20 * 60 * 6;
    /** Ryo for clearing the hunt, before the server's ryo setting. */
    public static final int RYO = 300;
    /** Game ticks after a paid win before another win pays (a Minecraft day). The lesson event always counts. */
    public static final long REWARD_COOLDOWN = 24000L;
    /** Player persistent data: the game time of the last paid win. */
    static final String LAST_PAID = "NoirmHeroHuntPaid";
    /** A new hunt can't be called (without cheats) until this long after the last one started: 5 minutes. */
    public static final long START_COOLDOWN = 6000L;
    static final String LAST_START = "NoirmHeroHuntStart";
    /** The hero ranks per wave (lang {@code hero.noirm.rank.<rank>}, and each wave's opening line {@code hero.noirm.line.<rank>}). */
    public static final String[] WAVE_RANK = {"c", "b", "a"};
    /**
     * Each rank's cape (a travel cloak with a cape sewn on, the Hero Association's colours as we picture them): C-Class
     * white, B-Class blue, A-Class gold. Heroes wear no mask: they want to be seen.
     */
    public static final int[] RANK_CAPE = {0xD8D8D8, 0x2A5BD7, 0xD4A017};
    /** The trial step Garou's lesson waits on; talking to him starts it. */
    public static final String EVENT = "hero_hunt";
    /** Garou the master (data/noirm/masters/garou.json): beating his lesson lets you call the heroes yourself. */
    public static final ResourceLocation MASTER = Noirm.id("garou");

    /** One hunt: whose, which wave, its live heroes, and when things happened. */
    public static final class Hunt {
        public final UUID player;
        public int wave;
        public final Set<UUID> heroes = new LinkedHashSet<>();
        public long started;
        /** When the next wave comes (0 = a wave is on the field). */
        public long nextWaveAt;
        long lastNear;
        /** Where each hero was last seen loaded: one in an unloaded chunk still counts as near if the player is near it. */
        final Map<UUID, Seen> lastSeen = new HashMap<>();

        Hunt(UUID player) {
            this.player = player;
        }
    }

    /** Where a hero was last seen: its dimension and position. */
    record Seen(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension, Vec3 pos) {}

    private static final Map<UUID, Hunt> HUNTS = new HashMap<>();
    /** Hero UUID → the hunted player's UUID. */
    private static final Map<UUID, UUID> MEMBERS = new HashMap<>();

    private HeroHunt() {}

    // ------------------------------------------------------------ questions

    public static Hunt hunt(Player player) {
        return HUNTS.get(player.getUUID());
    }

    public static boolean isHero(Entity entity) {
        return MEMBERS.containsKey(entity.getUUID());
    }

    /** For a hero: whether it attacks {@code target} (null = not a hero: the usual rules). Only the hunter, and whoever helps them. */
    public static Boolean wouldAttack(SparringNinja ninja, LivingEntity target) {
        UUID hunter = MEMBERS.get(ninja.getUUID());
        if (hunter == null) {
            return null;
        }
        if (target.getUUID().equals(hunter)) {
            return !(target instanceof Player p) || !p.isCreative() && !p.isSpectator();
        }
        Player hunted = ninja.level().getPlayerByUUID(hunter);
        return hunted != null && com.noirm.ally.Crew.sameSide(hunted, target);
    }

    /** One hero's stats: the player's, times the wave's share, never under {@link #MIN_STAT}. */
    public static float heroStat(float player, int wave) {
        return Math.max(MIN_STAT, player * WAVE_STRENGTH[Math.min(wave, WAVES - 1)]);
    }

    // ------------------------------------------------------------ start, waves, end

    /** Ticks until {@code player} may call another hunt without cheats (0 = now). */
    public static long cooldownLeft(Player player) {
        var saved = player.getPersistentData();
        if (!saved.contains(LAST_START)) {
            return 0;
        }
        long since = player.level().getGameTime() - saved.getLong(LAST_START);
        return since < 0 || since >= START_COOLDOWN ? 0 : START_COOLDOWN - since;
    }

    /** Starts {@code player}'s hunt (its first wave comes at once). Null if one is already running. */
    public static Hunt start(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level) || HUNTS.containsKey(player.getUUID())) {
            return null;
        }
        Hunt hunt = new Hunt(player.getUUID());
        hunt.started = level.getGameTime();
        player.getPersistentData().putLong(LAST_START, hunt.started);
        hunt.lastNear = hunt.started;
        HUNTS.put(player.getUUID(), hunt);
        title(player, "title.noirm.hero_hunt", "title.noirm.hero_hunt.sub", ChatFormatting.DARK_RED);
        spawnWave(level, player, hunt);
        Noirm.LOGGER.info("A hero hunt begins for {}", player.getName().getString());
        return hunt;
    }

    private static void spawnWave(ServerLevel level, ServerPlayer player, Hunt hunt) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        RandomSource random = level.getRandom();
        int size = WAVE_SIZE[Math.min(hunt.wave, WAVES - 1)];
        BlockPos centre = player.blockPosition();
        List<SparringNinja> wave = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            BlockPos at = ring(level, centre, i, size, random);
            for (SparringNinja hero : WildSpawner.spawn(level, Encounters.HUNTERS, at, MIN_STAT, random)) {
                if (data != null) {
                    for (Stat stat : new Stat[] {Stat.SPEED, Stat.TAIJUTSU, Stat.VITALITY}) {
                        hero.setStat(stat, heroStat(TrainingSystem.stat(data, stat), hunt.wave));
                    }
                    hero.setHealth(hero.getMaxHealth());
                }
                hero.setPersistenceRequired();
                hero.setCustomName(Component.translatable("hero.noirm.rank." + WAVE_RANK[Math.min(hunt.wave, WAVES - 1)])
                        .withStyle(ChatFormatting.GOLD));
                hero.setCustomNameVisible(true);
                dress(hero, hunt.wave);
                hero.getPersistentData().putUUID(TAG, hunt.player);
                // the hunt pays once a day (ryo); its heroes give no kill XP, or a restart loop would farm it
                hero.getPersistentData().putBoolean(KillXp.REWARDED_TAG, true);
                MEMBERS.put(hero.getUUID(), hunt.player);
                hunt.heroes.add(hero.getUUID());
                hero.setTarget(player);
                wave.add(hero);
                Vfx.burst(level, Vfx.smoke(0xE8E8E8, 0.9f, 22), hero.position().add(0, 1, 0), 10, 0.4, 0.03);
            }
        }
        // One group: everyone takes the first hero's group, so the wave fights together.
        UUID group = null;
        for (SparringNinja hero : wave) {
            WildNinjas.Member m = WildNinjas.member(hero);
            if (m == null) {
                continue;
            }
            if (group == null) {
                group = m.group;
            } else {
                WildNinjas.forget(hero);
                WildNinjas.mark(hero, new WildNinjas.Member(group, m.type, false, true, false, false, wave.indexOf(hero)));
            }
        }
        hunt.nextWaveAt = 0;
        if (!wave.isEmpty()) {
            // the wave's first hero leads it: a glowing outline and a leader title, so the player
            // can tell at a glance who opens the wave and who speaks for it
            String rank = WAVE_RANK[Math.min(hunt.wave, WAVES - 1)];
            markLeader(wave.get(0), rank);
            player.sendSystemMessage(Component.translatable("apprentice.noirm.says", wave.get(0).getDisplayName(),
                    Component.translatable("hero.noirm.line." + rank)).withStyle(ChatFormatting.WHITE));
        }
        player.displayClientMessage(Component.translatable("message.noirm.hero_hunt.wave", hunt.wave + 1, WAVES, wave.size())
                .withStyle(ChatFormatting.RED), true);
        level.playSound(null, player.blockPosition(), SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 0.6f, 1.4f);
    }

    /**
     * Marks a wave's leader: glowing (no particles) for the whole hunt, its outline gold (the {@value #LEADER_TEAM}
     * scoreboard team, which only colours the glow), and a leader title.
     */
    static void markLeader(SparringNinja hero, String rank) {
        hero.addEffect(new MobEffectInstance(MobEffects.GLOWING, MobEffectInstance.INFINITE_DURATION, 0, false, false));
        hero.setCustomName(Component.translatable("hero.noirm.leader." + rank).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        hero.getPersistentData().putBoolean(LEADER_TAG, true);
        Scoreboard board = hero.level().getScoreboard();
        PlayerTeam team = board.getPlayerTeam(LEADER_TEAM);
        if (team == null) {
            team = board.addPlayerTeam(LEADER_TEAM);
            team.setColor(ChatFormatting.GOLD);
        }
        if (board.getPlayersTeam(hero.getScoreboardName()) == null) {
            board.addPlayerToTeam(hero.getScoreboardName(), team); // never takes it out of a team it was already in
        }
    }

    /** Takes a leader out of the gold team when it's gone for good (the team would otherwise keep its name forever). */
    static void unmarkLeader(Entity hero) {
        Scoreboard board = hero.level().getScoreboard();
        PlayerTeam team = board.getPlayersTeam(hero.getScoreboardName());
        if (team != null && LEADER_TEAM.equals(team.getName())) {
            board.removePlayerFromTeam(hero.getScoreboardName(), team);
        }
    }

    /** The scoreboard team that colours the leaders' glow gold. */
    public static final String LEADER_TEAM = "noirm_hero_leader";

    /** True if this hero leads its wave. */
    public static boolean isLeader(Entity hero) {
        return hero.getPersistentData().getBoolean(LEADER_TAG);
    }

    /** Spot {@code i} of {@code n} on a ring around {@code centre} with open ground, or next to the centre. */
    static BlockPos ring(ServerLevel level, BlockPos centre, int i, int n, RandomSource random) {
        double angle = Math.PI * 2 * i / Math.max(1, n) + random.nextDouble() * 0.5;
        double r = RING_MIN + random.nextDouble() * (RING_MAX - RING_MIN);
        int x = centre.getX() + (int) Math.round(Math.cos(angle) * r), z = centre.getZ() + (int) Math.round(Math.sin(angle) * r);
        if (Land.ready(level, new BlockPos(x, centre.getY(), z))) {
            BlockPos top = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
            if (Math.abs(top.getY() - centre.getY()) <= 6 && WildSpawner.standable(level, top)) {
                return top;
            }
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                BlockPos p = centre.offset(dx, 0, dz);
                if ((dx != 0 || dz != 0) && WildSpawner.standable(level, p)) {
                    return p;
                }
            }
        }
        return centre;
    }

    /**
     * A hero's look: no mask, and a travel cloak with a cape in the rank's colour sewn on (so a wave reads as heroes,
     * not rogues). Nothing of it drops.
     */
    static void dress(SparringNinja hero, int wave) {
        ItemStack cloak = new ItemStack(NoirmGear.TRAVEL_CLOAK.get());
        ItemStack cape = new ItemStack(NoirmGear.CAPE.get());
        if (cape.getItem() instanceof DyeableLeatherItem dye) {
            dye.setColor(cape, RANK_CAPE[Math.min(wave, RANK_CAPE.length - 1)]);
        }
        cloak.getOrCreateTag().put(Drapes.SEWN_CAPE, cape.save(new CompoundTag()));
        hero.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        hero.setItemSlot(EquipmentSlot.CHEST, cloak);
        hero.setDropChance(EquipmentSlot.HEAD, 0f);
        hero.setDropChance(EquipmentSlot.CHEST, 0f);
    }

    /**
     * Talking to Garou while his lesson waits on the Hero Hunt: he sends the heroes (a line, then the hunt), or says
     * why not yet (one is on, or the last one started too recently).
     */
    static void startFromMaster(ServerPlayer player, ResourceLocation master) {
        if (hunt(player) != null) {
            Apprentices.say(player, master, Component.translatable("hero.noirm.garou.running"));
            return;
        }
        long wait = cooldownLeft(player);
        if (wait > 0) {
            Apprentices.say(player, master, Component.translatable("hero.noirm.garou.wait", (wait + 1199) / 1200));
            return;
        }
        Apprentices.say(player, master, Component.translatable("hero.noirm.garou.go"));
        start(player);
    }

    /** Common setup (from {@code Noirm}): Garou's lesson step starts the hunt when you talk to him. */
    public static void setup(FMLCommonSetupEvent event) {
        LessonTrials.FIELD_STARTERS.put(EVENT, HeroHunt::startFromMaster);
    }

    /** Clears the hunt: ryo (once a day), the {@code hero_hunt} event for master lessons. */
    static void win(ServerLevel level, ServerPlayer player, Hunt hunt) {
        end(level, hunt);
        Apprentices.progress(player, EVENT, 1f);
        title(player, "title.noirm.hero_hunt.won", "title.noirm.hero_hunt.won.sub", ChatFormatting.GOLD);
        long now = level.getGameTime();
        var saved = player.getPersistentData();
        if (saved.contains(LAST_PAID) && now - saved.getLong(LAST_PAID) < REWARD_COOLDOWN && now >= saved.getLong(LAST_PAID)) {
            player.sendSystemMessage(Component.translatable("message.noirm.hero_hunt.won_unpaid").withStyle(ChatFormatting.GOLD));
            return;
        }
        saved.putLong(LAST_PAID, now);
        int ryo = Ryo.give(player, NoirmConfig.ryoReward(RYO));
        player.sendSystemMessage(Component.translatable("message.noirm.hero_hunt.won", ryo).withStyle(ChatFormatting.GOLD));
    }

    /** Forgets the last paid win (commands, tests): the next win pays. */
    public static void resetReward(Player player) {
        player.getPersistentData().remove(LAST_PAID);
    }

    /** Ends {@code hunt}: the heroes left standing leave in smoke. */
    static void end(ServerLevel level, Hunt hunt) {
        HUNTS.remove(hunt.player);
        for (UUID id : new ArrayList<>(hunt.heroes)) {
            MEMBERS.remove(id);
            if (level.getEntity(id) instanceof SparringNinja hero) {
                Vfx.burst(level, Vfx.smoke(0xE8E8E8, 0.9f, 22), hero.position().add(0, 1, 0), 10, 0.4, 0.03);
                hero.getPersistentData().remove(TAG);
                hero.discard();
            }
        }
        hunt.heroes.clear();
    }

    /** Lost (or called off): the heroes leave, and {@code message} says why. */
    static void lose(ServerLevel level, Player player, Hunt hunt, String message) {
        end(level, hunt);
        if (player != null && message != null) {
            player.sendSystemMessage(Component.translatable(message).withStyle(ChatFormatting.GRAY));
        }
    }

    /** Stops {@code player}'s hunt, if any (commands, tests). */
    public static boolean stop(ServerPlayer player) {
        Hunt hunt = HUNTS.get(player.getUUID());
        if (hunt == null || !(player.level() instanceof ServerLevel level)) {
            return false;
        }
        lose(level, player, hunt, "message.noirm.hero_hunt.stopped");
        return true;
    }

    /**
     * Once a second: the next wave, the win, running away, the time limit. Heroes leave {@link Hunt#heroes} only by
     * dying or being removed for good ({@link #fallen}); one this level can't see (unloaded, another dimension) still
     * stands, and isn't near.
     */
    public static void tick(ServerLevel level, ServerPlayer player, Hunt hunt) {
        long now = level.getGameTime();
        boolean near = false;
        for (UUID id : hunt.heroes) {
            if (level.getEntity(id) instanceof SparringNinja hero) {
                hunt.lastSeen.put(id, new Seen(level.dimension(), hero.position()));
                near |= hero.distanceTo(player) <= ESCAPE_RANGE;
                if (hero.getTarget() == null) {
                    hero.setTarget(player);
                }
            } else {
                Seen seen = hunt.lastSeen.get(id); // its chunk unloaded: near if the player stayed near where it was
                near |= seen != null && seen.dimension().equals(player.level().dimension())
                        && seen.pos().distanceTo(player.position()) <= ESCAPE_RANGE;
            }
        }
        if (near || hunt.heroes.isEmpty()) {
            hunt.lastNear = now;
        }
        if (now - hunt.lastNear > ESCAPE_TICKS) {
            lose(level, player, hunt, "message.noirm.hero_hunt.fled");
        } else if (now - hunt.started > TIMEOUT) {
            lose(level, player, hunt, "message.noirm.hero_hunt.timeout");
        } else if (hunt.heroes.isEmpty()) {
            advance(level, player, hunt, now);
        }
    }

    /** The wave on the field is down: the next one after {@link #WAVE_GAP}, or the win after the last. */
    static void advance(ServerLevel level, ServerPlayer player, Hunt hunt, long now) {
        if (hunt.wave + 1 >= WAVES) {
            win(level, player, hunt);
        } else if (hunt.nextWaveAt == 0) {
            hunt.nextWaveAt = now + WAVE_GAP;
            player.displayClientMessage(Component.translatable("message.noirm.hero_hunt.breathe").withStyle(ChatFormatting.GRAY), true);
        } else if (now >= hunt.nextWaveAt) {
            hunt.wave++;
            spawnWave(level, player, hunt);
        }
    }

    /** Clears the wave on the field and moves on (commands, tests). Returns the wave now on the field, or -1 if won. */
    public static int skipWave(ServerPlayer player) {
        Hunt hunt = HUNTS.get(player.getUUID());
        if (hunt == null || !(player.level() instanceof ServerLevel level)) {
            return -1;
        }
        for (UUID id : new ArrayList<>(hunt.heroes)) {
            if (level.getEntity(id) instanceof SparringNinja hero) {
                hero.discard();
            }
            MEMBERS.remove(id);
        }
        hunt.heroes.clear();
        if (hunt.wave + 1 >= WAVES) {
            win(level, player, hunt);
            return -1;
        }
        hunt.wave++;
        spawnWave(level, player, hunt);
        return hunt.wave;
    }

    private static void title(ServerPlayer player, String title, String sub, ChatFormatting colour) {
        player.connection.send(new ClientboundSetTitlesAnimationPacket(8, 40, 12));
        player.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable(sub).withStyle(ChatFormatting.GRAY)));
        player.connection.send(new ClientboundSetTitleTextPacket(Component.translatable(title).withStyle(colour, ChatFormatting.BOLD)));
    }

    // ------------------------------------------------------------ events

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || HUNTS.isEmpty() || event.getServer().getTickCount() % 20 != 0) {
            return;
        }
        for (Hunt hunt : new ArrayList<>(HUNTS.values())) {
            ServerPlayer player = event.getServer().getPlayerList().getPlayer(hunt.player);
            if (player == null || !(player.level() instanceof ServerLevel level)) {
                HUNTS.remove(hunt.player);
                List<UUID> heroes = new ArrayList<>(hunt.heroes);
                heroes.forEach(MEMBERS::remove);
                hunt.heroes.clear();
                for (ServerLevel any : event.getServer().getAllLevels()) {
                    for (UUID id : heroes) {
                        if (any.getEntity(id) instanceof SparringNinja hero) {
                            hero.getPersistentData().remove(TAG);
                            hero.discard(); // the rest go when they next load (onJoin) or tick (onLivingTick)
                        }
                    }
                }
                continue;
            }
            tick(level, player, hunt);
        }
    }

    /** A hero is down: it leaves its hunt's wave (the wave falls when none is left). */
    static void fallen(Entity hero) {
        UUID hunter = MEMBERS.remove(hero.getUUID());
        Hunt hunt = hunter == null ? null : HUNTS.get(hunter);
        if (hunt != null) {
            hunt.heroes.remove(hero.getUUID());
        }
    }

    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        Entity.RemovalReason reason = event.getEntity().getRemovalReason();
        if (!event.getLevel().isClientSide() && reason != null && reason.shouldDestroy() && isLeader(event.getEntity())) {
            unmarkLeader(event.getEntity());
        }
        if (!event.getLevel().isClientSide() && reason != null && reason.shouldDestroy() && MEMBERS.containsKey(event.getEntity().getUUID())) {
            fallen(event.getEntity()); // killed or discarded; unloaded or changing dimension doesn't count
        }
    }

    /** A tagged hero whose hunt is over (left behind in a loaded chunk) leaves within two seconds. */
    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        if (event.getEntity() instanceof SparringNinja ninja && ninja.tickCount % 40 == 0 && !ninja.level().isClientSide()
                && ninja.getPersistentData().hasUUID(TAG) && !MEMBERS.containsKey(ninja.getUUID())) {
            ninja.getPersistentData().remove(TAG);
            ninja.discard();
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (MEMBERS.containsKey(event.getEntity().getUUID())) {
            fallen(event.getEntity());
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player) || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        Hunt hunt = HUNTS.get(player.getUUID());
        if (hunt != null) {
            lose(level, player, hunt, "message.noirm.hero_hunt.lost");
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Hunt hunt = HUNTS.get(event.getEntity().getUUID());
        if (hunt != null && event.getEntity().level() instanceof ServerLevel level) {
            lose(level, null, hunt, null);
        }
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof SparringNinja ninja
                && ninja.getPersistentData().hasUUID(TAG) && !MEMBERS.containsKey(ninja.getUUID())) {
            if (isLeader(ninja)) {
                unmarkLeader(ninja);
            }
            event.setCanceled(true); // a hero from a hunt that's over (a restart): gone
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        HUNTS.clear();
        MEMBERS.clear();
    }
}
