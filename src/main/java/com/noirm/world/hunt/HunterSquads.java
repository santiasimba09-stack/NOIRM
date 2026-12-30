package com.noirm.world.hunt;

import com.noirm.Noirm;
import com.noirm.clan.Nature;
import com.noirm.config.NoirmConfig;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.JutsuClash;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.traits.Perk;
import com.noirm.traits.Perks;
import com.noirm.world.Land;
import com.noirm.world.wild.Encounters;
import com.noirm.world.wild.WildSpawner;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Hunter squads (docs/WAVE_WORLD.md): a scout <b>shadows</b> a player with enough {@link Heat}, <b>gathers</b>
 * what it can about how they fight, reports, and a prepared squad <b>ambushes</b> them at a bad moment.
 *
 * <p>Server side only. The hunts live in memory (one per player at most); their ninjas are ordinary wild
 * ninjas (so they fight as a group) made persistent and tagged with {@link #TAG}, so the hunt removes them
 * itself, and any tagged ninja the hunts don't know (after a restart) is removed when it loads. Everything
 * ticks once a second per hunted player, with no world scans.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class HunterSquads {
    public static final String TAG = "NoirmHunt";

    public enum Phase { SHADOW, GATHER, WAIT, WARN, AMBUSH }

    /** What the scout learned. {@code counter} is the nature that beats {@code main} (null if none). */
    public record Intel(Nature main, Nature counter, String style, boolean sharingan, boolean byakugan, boolean beast) {}

    /** One hunt: whom, which phase since when, and its ninjas. */
    public static final class Hunt {
        public final UUID player;
        public Phase phase = Phase.SHADOW;
        public long phaseStart;
        public UUID scout;
        public final Set<UUID> hunters = new LinkedHashSet<>();
        public float heat;
        /** The squad's base stat (the area's danger × the heat's strength), set at the strike. */
        public float power;
        public Intel intel;
        public int combatTicks;
        public int fled;
        public int killed;
        public long glimpseUntil;
        public boolean revealed;
        /** Extra hunters because survivors got away last time. */
        public int reinforcements;
        long lastNear;
        /** The hunted player as last seen (the player list is asked first; a respawn makes a new object). */
        java.lang.ref.WeakReference<ServerPlayer> ref = new java.lang.ref.WeakReference<>(null);

        Hunt(UUID player) {
            this.player = player;
        }
    }

    // ------------------------------------------------------------ numbers (docs/TUNING.md)
    public static final int SCOUT_MIN = 36, SCOUT_MAX = 48;
    /** The scout keeps this far from you. */
    public static final double KEEP_NEAR = 24, KEEP_FAR = 42, KEEP_AT = 32;
    /** Further than this, the scout slips round to a new spot behind you. */
    public static final double LOST = 72;
    /** A scout below this share of its health flees, and the hunt is off. */
    public static final float SCOUT_FLEE_HEALTH = 0.5f;
    /** Seconds of you fighting the scout needs to see before it reports early. */
    public static final int COMBAT_TO_LEARN = 20 * 20;
    /** The squad waits at most this long for a bad moment (ticks). */
    public static final int MAX_WAIT = 20 * 60 * 10;
    /** The warning comes this long before the strike (ticks). */
    public static final int WARN_TICKS = 60;
    public static final int RING_MIN = 10, RING_MAX = 14;
    /** Hunters under this share of their health may flee (once each, at this chance per second). */
    public static final float FLEE_HEALTH = 1f / 3f;
    public static final float FLEE_CHANCE = 0.15f;
    /** The ambush is over when nobody is within this of you for {@link #ESCAPE_TICKS}, or after {@link #AMBUSH_TIMEOUT}. */
    public static final double ESCAPE_RANGE = 96;
    public static final int ESCAPE_TICKS = 20 * 30;
    public static final int AMBUSH_TIMEOUT = 20 * 60 * 5;
    /** Ryo per hunter killed: this × the squad's power ÷ 10. */
    public static final float RYO_PER_POWER = 40f;
    public static final float SCROLL_CHANCE = 0.25f;
    /** No hunts within this of the world spawn for the first {@link #SPAWN_SAFE_MINUTES} of play. */
    public static final int SPAWN_SAFE_RADIUS = 300;
    public static final int SPAWN_SAFE_MINUTES = 120;
    public static final float BAD_HEALTH = 0.5f, BAD_CHAKRA = 0.3f;
    /** Fighting means hurt or hurting within this many ticks. */
    public static final int FIGHT_TICKS = 60;

    private static final Map<UUID, Hunt> HUNTS = new HashMap<>();
    /** Ninja UUID → the hunted player's UUID. */
    private static final Map<UUID, UUID> MEMBERS = new HashMap<>();

    private HunterSquads() {}

    // ------------------------------------------------------------ questions

    public static Hunt hunt(Player player) {
        return HUNTS.get(player.getUUID());
    }

    public static Hunt huntOf(Entity ninja) {
        UUID player = MEMBERS.get(ninja.getUUID());
        return player == null ? null : HUNTS.get(player);
    }

    public static boolean isHuntNinja(Entity entity) {
        return MEMBERS.containsKey(entity.getUUID());
    }

    public static boolean isScout(Entity entity) {
        Hunt hunt = huntOf(entity);
        return hunt != null && entity.getUUID().equals(hunt.scout);
    }

    /** The hunt moves this ninja itself (the scout), so the wild travel goal leaves it alone. */
    public static boolean steers(SparringNinja ninja) {
        return isScout(ninja);
    }

    /** For a hunt ninja: whether it attacks {@code target} (null = not a hunt ninja: the usual rules). */
    public static Boolean wouldAttack(SparringNinja ninja, LivingEntity target) {
        Hunt hunt = huntOf(ninja);
        if (hunt == null) {
            return null;
        }
        if (ninja.getUUID().equals(hunt.scout)) {
            return false; // a scout watches; it never starts a fight
        }
        if (target.getUUID().equals(hunt.player)) {
            return !(target instanceof Player p) || !p.isCreative() && !p.isSpectator();
        }
        Entity hunted = ninja.level() instanceof ServerLevel level ? hunted(level, hunt) : null;
        return hunted instanceof LivingEntity h && com.noirm.ally.Crew.sameSide(h, target); // whoever helps them
    }

    /** Hunters who studied a Sharingan avoid its eyes: genjutsu from it catch them half as often. */
    public static float gazeMultiplier(LivingEntity caster, LivingEntity target) {
        Hunt hunt = huntOf(target);
        return hunt != null && hunt.intel != null && hunt.intel.sharingan() && com.noirm.dojutsu.Sharingan.activeStage(caster) > 0 ? 0.5f : 1f;
    }

    /** The nature that beats {@code nature} on the clash wheel (a combined nature: its first part's), or null. */
    public static Nature counterTo(Nature nature) {
        if (nature == null) {
            return null;
        }
        List<Nature> look = nature.isBasic() ? List.of(nature) : new ArrayList<>(nature.components());
        for (Nature target : look) {
            for (Nature n : Nature.BASIC) {
                if (JutsuClash.beats(n, target)) {
                    return n;
                }
            }
        }
        return null;
    }

    /** What a scout learns watching {@code player}. */
    public static Intel observe(Player player) {
        ShinobiData d = ShinobiCapability.get(player).orElse(null);
        if (d == null) {
            return new Intel(null, null, "", false, false, false);
        }
        Nature main = null;
        float best = 0f;
        for (Map.Entry<Nature, Float> e : d.identity().natures().entrySet()) {
            if (e.getValue() > best) {
                best = e.getValue();
                main = e.getKey();
            }
        }
        return new Intel(main, counterTo(main), d.getCombatStyle() == null ? "" : d.getCombatStyle(),
                d.eyes().sharinganStage() > 0, d.eyes().hasByakugan(), d.biju().isJinchuriki());
    }

    /** Whether now is a bad moment for {@code player}: night, hurt, low on chakra, or in a fight. */
    public static boolean badMoment(ServerPlayer player) {
        if (player.level().isNight() || player.getHealth() < player.getMaxHealth() * BAD_HEALTH || fighting(player)) {
            return true;
        }
        ShinobiData d = ShinobiCapability.get(player).orElse(null);
        return d != null && d.getMaxChakra() > 0 && d.getChakra() < d.getMaxChakra() * BAD_CHAKRA;
    }

    static boolean fighting(Player player) {
        int now = player.tickCount;
        return player.getLastHurtByMob() != null && now - player.getLastHurtByMobTimestamp() < FIGHT_TICKS
                || player.getLastHurtMob() != null && now - player.getLastHurtMobTimestamp() < FIGHT_TICKS;
    }

    // ------------------------------------------------------------ ticking

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD
                || level.getGameTime() % 20 != 11) {
            return;
        }
        boolean test = com.noirm.gametest.TestWorld.isTestServer(level.getServer());
        for (ServerPlayer player : level.players()) {
            Hunt hunt = HUNTS.get(player.getUUID());
            if (hunt != null) {
                tick(level, player, hunt);
            } else if (!test && (level.getGameTime() / 20 + player.getUUID().hashCode()) % 60 == 0) {
                maybeStart(level, player); // once a minute per player
            }
        }
    }

    /** Whether {@code player} may be hunted now (everything but the dice). */
    public static boolean eligible(ServerLevel level, ServerPlayer player) {
        if (!NoirmConfig.HUNTS_ENABLED.get() || NoirmConfig.HUNT_RATE.get() <= 0 || player.isCreative() || player.isSpectator()
                || HUNTS.containsKey(player.getUUID())) {
            return false;
        }
        long played = WildSpawner.playedTicks(player);
        if (played < NoirmConfig.HUNT_SAFE_MINUTES.get() * 1200L || played < Heat.nextHunt(player) || level.getGameTime() < Heat.graceUntil(player)) {
            return false;
        }
        if (WildSpawner.fromSpawn(level, player.blockPosition()) < SPAWN_SAFE_RADIUS && played < SPAWN_SAFE_MINUTES * 1200L) {
            return false;
        }
        return Heat.of(player) >= Heat.MIN_TO_HUNT;
    }

    static void maybeStart(ServerLevel level, ServerPlayer player) {
        if (eligible(level, player) && level.getRandom().nextFloat() < Heat.chancePerMinute(Heat.of(player), NoirmConfig.HUNT_RATE.get())) {
            start(player, false);
        }
    }

    /**
     * Starts a hunt on {@code player}: a scout turns up behind them. {@code force} (commands, tests) skips the
     * checks and, when no open ground is found, puts the scout right next to the player. Returns the hunt or null.
     */
    public static Hunt start(ServerPlayer player, boolean force) {
        if (!(player.level() instanceof ServerLevel level) || HUNTS.containsKey(player.getUUID())) {
            return null;
        }
        RandomSource random = level.getRandom();
        BlockPos spot = WildSpawner.findSpot(level, player.blockPosition(), random, SCOUT_MIN, SCOUT_MAX);
        if (spot == null) {
            if (!force) {
                return null;
            }
            spot = nextTo(level, player.blockPosition());
        }
        float heat = Math.max(Heat.of(player), force ? Heat.MIN_TO_HUNT : 0f);
        float danger = WildSpawner.danger(level, spot, WildSpawner.playedTicks(player));
        List<SparringNinja> group = WildSpawner.spawn(level, Encounters.HUNTER_SCOUT, spot, danger, random);
        if (group.isEmpty()) {
            return null;
        }
        Hunt hunt = new Hunt(player.getUUID());
        hunt.ref = new java.lang.ref.WeakReference<>(player);
        hunt.heat = heat;
        hunt.phaseStart = level.getGameTime();
        hunt.reinforcements = Heat.data(player).getInt("Reinforce");
        SparringNinja scout = group.get(0);
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            scout.setItemSlot(slot, ItemStack.EMPTY); // nothing to give them away
        }
        hide(scout);
        HUNTS.put(player.getUUID(), hunt);
        adopt(hunt, scout);
        hunt.scout = scout.getUUID();
        Noirm.LOGGER.info("A hunt begins on {} (heat {})", player.getName().getString(), Math.round(heat));
        return hunt;
    }

    private static void adopt(Hunt hunt, SparringNinja ninja) {
        ninja.setPersistenceRequired();
        ninja.getPersistentData().putUUID(TAG, hunt.player);
        MEMBERS.put(ninja.getUUID(), hunt.player);
    }

    private static void hide(SparringNinja scout) {
        scout.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 60, 0, false, false));
        scout.setTarget(null);
    }

    public static void tick(ServerLevel level, ServerPlayer player, Hunt hunt) {
        if (!player.isAlive() || player.level() != level) {
            return; // (death is handled by the death event; another dimension pauses the hunt)
        }
        long now = level.getGameTime();
        long elapsed = now - hunt.phaseStart;
        switch (hunt.phase) {
            case SHADOW, GATHER -> {
                SparringNinja scout = ninja(level, hunt.scout);
                if (scout == null) {
                    end(level, player, hunt, Heat.TIME_TICKS, null); // lost track of you: try again later
                    return;
                }
                if (scout.getHealth() < scout.getMaxHealth() * SCOUT_FLEE_HEALTH) {
                    poof(level, scout);
                    cancel(level, player, hunt, "hunt.noirm.scout_fled");
                    return;
                }
                shadow(level, player, hunt, scout, now);
                cues(level, player, hunt, scout, now);
                sense(player, hunt, scout);
                if (hunt.phase == Phase.SHADOW && elapsed >= NoirmConfig.HUNT_SHADOW_SECONDS.get() * 20L) {
                    setPhase(hunt, Phase.GATHER, now);
                } else if (hunt.phase == Phase.GATHER) {
                    if (fighting(player)) {
                        hunt.combatTicks += 20;
                    }
                    if (hunt.combatTicks >= COMBAT_TO_LEARN || elapsed >= NoirmConfig.HUNT_GATHER_SECONDS.get() * 20L) {
                        report(level, player, hunt);
                    }
                }
            }
            case WAIT -> {
                if (badMoment(player) || elapsed >= MAX_WAIT) {
                    warn(level, player, hunt, now);
                }
            }
            case WARN -> {
                if (elapsed >= WARN_TICKS) {
                    strike(level, player, hunt);
                }
            }
            case AMBUSH -> ambush(level, player, hunt, now, elapsed);
        }
    }

    private static void setPhase(Hunt hunt, Phase phase, long now) {
        hunt.phase = phase;
        hunt.phaseStart = now;
    }

    private static SparringNinja ninja(ServerLevel level, UUID id) {
        Entity e = id == null ? null : level.getEntity(id);
        return e instanceof SparringNinja n && n.isAlive() ? n : null;
    }

    /** Keeps the scout hidden, at a distance, behind the player. */
    private static void shadow(ServerLevel level, ServerPlayer player, Hunt hunt, SparringNinja scout, long now) {
        if (now >= hunt.glimpseUntil) {
            hide(scout);
        }
        scout.setTarget(null);
        double d = scout.distanceTo(player);
        if (d > LOST) {
            BlockPos spot = WildSpawner.findSpot(level, player.blockPosition(), level.getRandom(), SCOUT_MIN, SCOUT_MAX);
            if (spot != null) {
                scout.teleportTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
                scout.getNavigation().stop();
            }
        } else if (d > KEEP_FAR || d < KEEP_NEAR) {
            Vec3 back = player.getLookAngle().multiply(1, 0, 1);
            back = back.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : back.normalize();
            Vec3 at = player.position().subtract(back.scale(KEEP_AT));
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(at.x), Mth.floor(at.z));
            scout.getNavigation().moveTo(at.x, y, at.z, d > KEEP_FAR ? 1.0 : 0.8);
        }
    }

    /** Subtle signs you're being watched: rustling, "you feel watched…", a short glimpse. */
    private static void cues(ServerLevel level, ServerPlayer player, Hunt hunt, SparringNinja scout, long now) {
        RandomSource r = level.getRandom();
        if (now - hunt.phaseStart == 20 && hunt.phase == Phase.SHADOW || r.nextInt(70) == 0) {
            player.displayClientMessage(Component.translatable("hunt.noirm.watched").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
        }
        if (r.nextInt(25) == 0) {
            Vec3 toward = scout.position().subtract(player.position()).normalize().scale(6).add(player.position());
            level.playSound(null, toward.x, toward.y, toward.z, SoundEvents.AZALEA_LEAVES_STEP, SoundSource.HOSTILE, 0.8f, 0.8f);
        }
        if (r.nextInt(45) == 0 && now >= hunt.glimpseUntil) {
            scout.removeEffect(MobEffects.INVISIBILITY);
            hunt.glimpseUntil = now + 40;
        }
    }

    /** Sensing reveals the scout: an open Byakugan, the sensor perk, your hound's nose. */
    static void sense(ServerPlayer player, Hunt hunt, SparringNinja scout) {
        String by = senses(player, scout);
        if (by == null) {
            return;
        }
        com.noirm.hound.HoundSmell.mark(scout, 100);
        if (!hunt.revealed) {
            hunt.revealed = true;
            player.displayClientMessage(Component.translatable("hunt.noirm.revealed." + by, Math.round(scout.distanceTo(player)))
                    .withStyle(ChatFormatting.GOLD), false);
        }
    }

    /** Which sense finds {@code scout} ("byakugan", "sensor", "hound"), or null. */
    public static String senses(ServerPlayer player, SparringNinja scout) {
        double d = scout.distanceTo(player);
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data != null && data.eyes().isByakuganActive() && d <= com.noirm.dojutsu.Byakugan.sightRange(data.getControl())) {
            return "byakugan";
        }
        float sensor = Perks.get(player, Perk.SENSOR);
        if (sensor > 0f && d <= 24 + 16 * sensor) {
            return "sensor";
        }
        com.noirm.hound.NinjaHound hound = com.noirm.hound.Hounds.find(player);
        if (hound != null && hound.isAlive() && hound.level() == scout.level() && hound.distanceTo(scout) <= hound.smellRange()) {
            return "hound";
        }
        return null;
    }

    /** The scout reports what it learned and leaves; the squad gets ready. */
    static void report(ServerLevel level, ServerPlayer player, Hunt hunt) {
        hunt.intel = observe(player);
        SparringNinja scout = ninja(level, hunt.scout);
        if (scout != null) {
            forget(scout);
            scout.discard();
        }
        hunt.scout = null;
        setPhase(hunt, Phase.WAIT, level.getGameTime());
        player.displayClientMessage(Component.translatable("hunt.noirm.reported").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC), true);
        com.noirm.jiraiya.ToadLetters.warnAmbush(player); // Jiraiya's spy network: a toad brings warning before they strike
    }

    /** The fair warning: a whistle, a smoke puff, "Ambush!". */
    static void warn(ServerLevel level, ServerPlayer player, Hunt hunt, long now) {
        if (hunt.intel == null) {
            hunt.intel = observe(player);
        }
        setPhase(hunt, Phase.WARN, now);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.NOTE_BLOCK_FLUTE.value(), SoundSource.HOSTILE, 1.5f, 2f);
        Vec3 puff = player.position().add(player.getLookAngle().multiply(1, 0, 1).scale(8)).add(0, 1, 0);
        com.noirm.vfx.Vfx.burst(level, com.noirm.vfx.Vfx.smoke(0xD8D8D8, 1.2f, 30), puff, 14, 0.8, 0.05);
        player.connection.send(new ClientboundSetTitlesAnimationPacket(5, 40, 10));
        player.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("hunt.noirm.ambush").withStyle(ChatFormatting.RED, ChatFormatting.BOLD)));
        player.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("hunt.noirm.ambush.sub")));
    }

    /** The squad encircles the player and opens with traps. */
    static void strike(ServerLevel level, ServerPlayer player, Hunt hunt) {
        com.noirm.master.MasterBoss.comeToAid(player, "ambush"); // a master may come to their pupil's side
        RandomSource random = level.getRandom();
        int size = Math.min(NoirmConfig.HUNT_MAX_SQUAD.get(), Heat.squadSize(hunt.heat, NoirmConfig.HUNT_MAX_SQUAD.get()) + hunt.reinforcements);
        float danger = WildSpawner.danger(level, player.blockPosition(), WildSpawner.playedTicks(player));
        hunt.power = danger * Heat.strength(hunt.heat);
        BlockPos centre = player.blockPosition();
        List<SparringNinja> squad = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            BlockPos at = ring(level, centre, i, size, random);
            List<SparringNinja> one = WildSpawner.spawn(level, Encounters.HUNTERS, at, hunt.power, random);
            squad.addAll(one);
        }
        // One group: re-tag everyone with the first one's group so they fight together.
        UUID group = null;
        for (SparringNinja hunter : squad) {
            com.noirm.world.wild.WildNinjas.Member m = com.noirm.world.wild.WildNinjas.member(hunter);
            if (m == null) {
                continue;
            }
            if (group == null) {
                group = m.group;
            } else {
                com.noirm.world.wild.WildNinjas.forget(hunter);
                com.noirm.world.wild.WildNinjas.mark(hunter, new com.noirm.world.wild.WildNinjas.Member(group, m.type, false, true, false, false, squad.indexOf(hunter)));
            }
            prepare(hunter, hunt.intel, random);
            adopt(hunt, hunter);
            hunt.hunters.add(hunter.getUUID());
            hunter.setTarget(player);
        }
        traps(level, player, random);
        setPhase(hunt, Phase.AMBUSH, level.getGameTime());
        hunt.lastNear = level.getGameTime();
        Noirm.LOGGER.info("Hunters ambush {}: {} at power {}", player.getName().getString(), squad.size(), Math.round(hunt.power));
    }

    /** A hunter ready for what the scout saw: the nature that beats yours, and a set rolled with it. */
    static void prepare(SparringNinja hunter, Intel intel, RandomSource random) {
        if (intel != null && intel.counter() != null) {
            hunter.learnNature(intel.counter(), 1f);
            hunter.setJutsuSeed(random.nextLong());
        }
    }

    /** Spot {@code i} of {@code n} on a ring around {@code centre}, or (no open ground there) next to it. */
    public static BlockPos ring(ServerLevel level, BlockPos centre, int i, int n, RandomSource random) {
        double angle = Math.PI * 2 * i / Math.max(1, n) + random.nextDouble() * 0.4;
        double r = RING_MIN + random.nextDouble() * (RING_MAX - RING_MIN);
        int x = centre.getX() + (int) Math.round(Math.cos(angle) * r), z = centre.getZ() + (int) Math.round(Math.sin(angle) * r);
        BlockPos column = new BlockPos(x, centre.getY(), z);
        if (Land.ready(level, column)) {
            BlockPos top = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
            if (Math.abs(top.getY() - centre.getY()) <= 8 && WildSpawner.standable(level, top)) {
                return top;
            }
        }
        return nextTo(level, centre);
    }

    /** A standable block within two of {@code pos} (or {@code pos}). */
    static BlockPos nextTo(ServerLevel level, BlockPos pos) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                BlockPos p = pos.offset(dx, 0, dz);
                if ((dx != 0 || dz != 0) && WildSpawner.standable(level, p)) {
                    return p;
                }
            }
        }
        return pos;
    }

    /** The opening: a smoke bomb, ninja wire, an explosive tag nearby (no terrain damage). */
    static void traps(ServerLevel level, ServerPlayer player, RandomSource random) {
        com.noirm.vfx.Vfx.burst(level, com.noirm.vfx.Vfx.smoke(0xC8C8C8, 1.6f, 40), player.position().add(0, 1, 0), 30, 1.5, 0.04);
        player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 25, 0, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 2, false, false));
        double a = random.nextDouble() * Math.PI * 2;
        level.explode(null, player.getX() + Math.cos(a) * 3, player.getY(), player.getZ() + Math.sin(a) * 3, 1.5f, Level.ExplosionInteraction.NONE);
        player.displayClientMessage(Component.translatable("hunt.noirm.traps").withStyle(ChatFormatting.RED), true);
    }

    static void ambush(ServerLevel level, ServerPlayer player, Hunt hunt, long now, long elapsed) {
        boolean near = false;
        for (UUID id : new ArrayList<>(hunt.hunters)) {
            SparringNinja hunter = ninja(level, id);
            if (hunter == null) {
                if (level.getEntity(id) == null) {
                    hunt.hunters.remove(id); // unloaded or gone
                }
                continue;
            }
            if (hunter.getTarget() == null) {
                hunter.setTarget(player);
            }
            if (hunter.getHealth() < hunter.getMaxHealth() * FLEE_HEALTH && level.getRandom().nextFloat() < FLEE_CHANCE) {
                poof(level, hunter); // "this isn't over"
                hunt.hunters.remove(id);
                hunt.fled++;
                continue;
            }
            near |= hunter.distanceTo(player) < ESCAPE_RANGE;
        }
        if (near) {
            hunt.lastNear = now;
        }
        if (hunt.hunters.isEmpty()) {
            boolean back = hunt.fled > 0;
            setReinforce(player, back ? hunt.reinforcements + 1 : 0);
            end(level, player, hunt, cooldownTicks() / (back ? 2 : 1), back ? "hunt.noirm.survivors" : "hunt.noirm.won");
        } else if (now - hunt.lastNear > ESCAPE_TICKS || elapsed > AMBUSH_TIMEOUT) {
            end(level, player, hunt, cooldownTicks() / 2, "hunt.noirm.escaped");
        }
    }

    private static void setReinforce(Player player, int n) {
        net.minecraft.nbt.CompoundTag t = Heat.data(player);
        t.putInt("Reinforce", Math.min(3, n));
        Heat.save(player, t);
    }

    public static long cooldownTicks() {
        return NoirmConfig.HUNT_COOLDOWN_MINUTES.get() * 1200L;
    }

    private static void poof(ServerLevel level, SparringNinja ninja) {
        com.noirm.vfx.Vfx.burst(level, com.noirm.vfx.Vfx.smoke(0xE8E8E8, 0.9f, 22), ninja.position().add(0, 1, 0), 10, 0.4, 0.03);
        forget(ninja);
        ninja.discard();
    }

    private static void forget(Entity ninja) {
        MEMBERS.remove(ninja.getUUID());
        ninja.getPersistentData().remove(TAG);
    }

    /** The hunt is off before the ambush (the scout was killed or fled): heat for you, the usual cooldown. */
    static void cancel(ServerLevel level, ServerPlayer player, Hunt hunt, String message) {
        end(level, player, hunt, cooldownTicks(), message);
    }

    /** Ends {@code hunt}: its ninjas leave in smoke, the cooldown starts, and {@code message} (if any) is shown. */
    public static void end(ServerLevel level, Player player, Hunt hunt, long cooldown, String message) {
        HUNTS.remove(hunt.player);
        List<UUID> ids = new ArrayList<>(hunt.hunters);
        if (hunt.scout != null) {
            ids.add(hunt.scout);
        }
        for (UUID id : ids) {
            SparringNinja n = ninja(level, id);
            if (n != null) {
                poof(level, n);
            }
            MEMBERS.remove(id);
        }
        if (player != null) {
            Heat.huntEnded(player, cooldown);
            if (message != null) {
                player.sendSystemMessage(Component.translatable(message).withStyle(ChatFormatting.YELLOW));
            }
        }
    }

    /** Stops {@code player}'s hunt, if any (commands, tests). */
    public static boolean stop(ServerPlayer player) {
        Hunt hunt = HUNTS.get(player.getUUID());
        if (hunt == null || !(player.level() instanceof ServerLevel level)) {
            return false;
        }
        end(level, player, hunt, 0L, null);
        return true;
    }

    /** Moves {@code player}'s hunt on to its next phase right away (commands, tests). Returns the new phase. */
    public static Phase advance(ServerPlayer player) {
        Hunt hunt = HUNTS.get(player.getUUID());
        if (hunt == null || !(player.level() instanceof ServerLevel level)) {
            return null;
        }
        long now = level.getGameTime();
        switch (hunt.phase) {
            case SHADOW -> setPhase(hunt, Phase.GATHER, now);
            case GATHER -> report(level, player, hunt);
            case WAIT -> warn(level, player, hunt, now);
            case WARN -> strike(level, player, hunt);
            case AMBUSH -> {
            }
        }
        return hunt.phase;
    }

    // ------------------------------------------------------------ events

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (!(dead.level() instanceof ServerLevel level)) {
            return;
        }
        if (com.noirm.training.KillXp.isNinja(dead)) {
            Player famous = credit(level, event.getSource().getEntity());
            if (famous != null && !com.noirm.ally.Crew.sameSide(famous, dead)) {
                Heat.ninjaKilled(famous, com.noirm.bounty.NinjaClass.of(dead)); // fame and fear: any ninja, not only hunters
            }
        }
        if (dead instanceof ServerPlayer player) {
            Hunt hunt = HUNTS.get(player.getUUID());
            if (hunt != null) {
                end(level, player, hunt, cooldownTicks(), null); // they got you (or something did): they leave
            }
            return;
        }
        Hunt hunt = huntOf(dead);
        if (hunt == null) {
            return;
        }
        ServerPlayer hunted = hunted(level, hunt);
        Player killer = killer(event.getSource().getEntity(), hunted);
        MEMBERS.remove(dead.getUUID());
        if (dead.getUUID().equals(hunt.scout)) {
            hunt.scout = null;
            if (killer != null) {
                Heat.hunterKilled(killer);
            }
            if (hunted != null) {
                cancel(level, hunted, hunt, "hunt.noirm.scout_killed");
            } else {
                end(level, null, hunt, 0L, null);
            }
            return;
        }
        if (hunt.hunters.remove(dead.getUUID())) {
            hunt.killed++;
            if (killer != null) {
                Heat.hunterKilled(killer);
                int ryo = NoirmConfig.ryoReward(Math.round(RYO_PER_POWER * hunt.power / 10f));
                com.noirm.economy.Ryo.give(killer, ryo);
                killer.displayClientMessage(Component.translatable("hunt.noirm.reward", com.noirm.economy.Ryo.format(ryo)).withStyle(ChatFormatting.GOLD), true);
                if (dead instanceof SparringNinja ninja && com.noirm.world.wild.WildNinjas.leaderOf(ninja) == ninja
                        && level.getRandom().nextFloat() < SCROLL_CHANCE && ninja.combatStyle() != null) {
                    dead.spawnAtLocation(com.noirm.combat.StyleItems.named(ninja.combatStyle()));
                }
            }
        }
    }

    static ServerPlayer hunted(ServerLevel level, Hunt hunt) {
        ServerPlayer p = level.getServer().getPlayerList().getPlayer(hunt.player);
        return p != null ? p : hunt.ref.get();
    }

    /** Who gets the credit: a player who struck it, else the hunted player when a crew mate, hound or clone did. */
    /** Who gets the name for a kill by {@code source}: a player, or the leader of the crew mate or hound that did it. */
    static Player credit(ServerLevel level, Entity source) {
        if (source instanceof Player p) {
            return p;
        }
        if (source instanceof SparringNinja ninja && ninja.leaderId() != null) {
            return level.getPlayerByUUID(ninja.leaderId());
        }
        if (source instanceof com.noirm.hound.NinjaHound hound && hound.getOwner() instanceof Player owner) {
            return owner;
        }
        return null;
    }

        static Player killer(Entity source, ServerPlayer hunted) {
        if (source instanceof Player p) {
            return p;
        }
        if (source instanceof LivingEntity living && hunted != null && com.noirm.ally.Crew.sameSide(hunted, living)) {
            return hunted;
        }
        return null;
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!event.isEndConquered() && event.getEntity().level() instanceof ServerLevel level) {
            Heat.setGrace(event.getEntity(), level.getGameTime() + NoirmConfig.HUNT_GRACE_MINUTES.get() * 1200L);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Hunt hunt = HUNTS.get(event.getEntity().getUUID());
        if (hunt != null && event.getEntity().level() instanceof ServerLevel level) {
            end(level, event.getEntity(), hunt, cooldownTicks() / 2, null);
        }
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof SparringNinja ninja)) {
            return;
        }
        if (ninja.getPersistentData().hasUUID(TAG) && !MEMBERS.containsKey(ninja.getUUID())) {
            event.setCanceled(true); // a hunt ninja from a hunt that's over (a restart): gone
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        HUNTS.clear();
        MEMBERS.clear();
    }
}
