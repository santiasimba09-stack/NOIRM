package com.noirm.science;

import com.noirm.Noirm;
import com.noirm.combat.CombatPhase;
import com.noirm.combat.CombatState;
import com.noirm.combat.CombatStates;
import com.noirm.combat.CombatSystem;
import com.noirm.player.ShinobiCapability;
import com.noirm.training.Supplementary;
import com.noirm.training.TrainingSystem;
import com.noirm.vfx.Vfx;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The three small lab machines (docs/WAVE_SCIENCE.md, S1): the body scanner's potential scan, the reflex trainer (a
 * turret that shoots blunt darts faster and faster: dodge them) and the chakra press (stop a swinging needle inside a
 * band that keeps shrinking: a control drill). All three teach like the simulator: × {@link Simulator#share} and only
 * below the sim cap, so they're a way past the solo-drill cap, not to the top.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Machines {
    // ---------------------------------------------------------------- body scanner
    /** How long a scan takes. */
    public static final int SCAN_TICKS = 100;
    /** Stepping this far off the plate stops the scan. */
    public static final double SCAN_LEAVE = 1.5;

    // ---------------------------------------------------------------- reflex trainer
    /** One round. */
    public static final int REFLEX_TICKS = 20 * 60;
    /** Ticks between darts at the start and at the end of a round. */
    public static final int REFLEX_START_INTERVAL = 30, REFLEX_END_INTERVAL = 8;
    /** Dart speed, blocks per tick. */
    public static final double DART_SPEED = 0.9;
    /** Past half the round, this share of shots are two darts at once. */
    public static final float DOUBLE_SHOT_CHANCE = 0.3f;
    /** Going farther than this from the turret ends the round. */
    public static final double REFLEX_RANGE = 16;
    /** Speed XP for a dart dodged with a dodge (× the sim share), for a perfect dodge, and for one slipped by moving. */
    public static final float REFLEX_DODGE_XP = TrainingSystem.DODGE_REAL_XP * 1.5f, REFLEX_PERFECT_XP = TrainingSystem.DODGE_REAL_XP * 3f,
            REFLEX_SLIP_XP = TrainingSystem.DODGE_XP;
    /** Posture a dart that lands takes (it's blunt: no damage). */
    public static final float DART_POSTURE = 8f;

    // ---------------------------------------------------------------- chakra press
    /** The band's width at the start, how much each hit shrinks it, and how narrow it gets. */
    public static final double PRESS_WIDTH = 0.24, PRESS_SHRINK = 0.85, PRESS_MIN_WIDTH = 0.05;
    /** The needle's speed (dial per tick) at the start, and how much faster each hit makes it. */
    public static final double PRESS_SPEED = 0.025, PRESS_SPEEDUP = 1.08;
    /** CTL XP for a hit (× the sim share; × (1 + streak × {@link #PRESS_STREAK_BONUS})), chakra a miss costs. */
    public static final float PRESS_XP = 4f, PRESS_STREAK_BONUS = 0.25f, PRESS_MISS_CHAKRA = 3f;
    /** A round ends after this many misses, this long without a press, or this far from the press. */
    public static final int PRESS_MAX_MISSES = 10, PRESS_IDLE_TICKS = 20 * 30;
    public static final double PRESS_RANGE = 5;
    /** Presses closer together than this are ignored (no mashing). */
    public static final int PRESS_MIN_GAP = 4;

    private static final DustParticleOptions SCAN_DUST = new DustParticleOptions(new Vector3f(0.35f, 0.95f, 1f), 0.8f);
    private static final DustParticleOptions SCAN_DUST_DIM = new DustParticleOptions(new Vector3f(0.1f, 0.45f, 0.8f), 0.6f);

    private static final Map<UUID, Scan> SCANS = new HashMap<>();
    private static final Map<UUID, Reflex> REFLEX = new HashMap<>();
    private static final Map<UUID, Press> PRESSES = new HashMap<>();

    private Machines() {}

    // ================================================================ body scanner

    static final class Scan {
        final BlockPos pos;
        final Vec3 at;
        final long start;

        Scan(BlockPos pos, Vec3 at, long start) {
            this.pos = pos;
            this.at = at;
            this.start = start;
        }
    }

    /** {@code player} steps onto the scanner's plate and holds still while the light sweeps them. */
    public static void startScan(ServerPlayer player, BlockPos pos) {
        if (SCANS.containsKey(player.getUUID())) {
            player.displayClientMessage(Component.translatable("scan.noirm.busy").withStyle(ChatFormatting.AQUA), true);
            return;
        }
        Vec3 at = new Vec3(pos.getX() + 0.5, pos.getY() + 0.125, pos.getZ() + 0.5);
        if (player.position().distanceTo(at) > 0.6) {
            player.teleportTo(at.x, at.y, at.z);
        }
        SCANS.put(player.getUUID(), new Scan(pos.immutable(), at, player.level().getGameTime()));
        player.level().playSound(null, pos, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 0.8f, 1.5f);
        player.displayClientMessage(Component.translatable("scan.noirm.start").withStyle(ChatFormatting.AQUA), true);
    }

    public static boolean scanning(Player player) {
        return SCANS.containsKey(player.getUUID());
    }

    /** Ticks into the scan (for the HUD and tests), or -1. */
    public static int scanTicks(Player player) {
        Scan s = SCANS.get(player.getUUID());
        return s == null ? -1 : (int) (player.level().getGameTime() - s.start);
    }

    private static void tickScan(ServerPlayer player, Scan s) {
        ServerLevel level = player.serverLevel();
        long t = level.getGameTime() - s.start;
        if (player.position().distanceTo(s.at) > SCAN_LEAVE || player.isDeadOrDying()) {
            SCANS.remove(player.getUUID());
            player.displayClientMessage(Component.translatable("scan.noirm.moved").withStyle(ChatFormatting.RED), true);
            level.playSound(null, s.pos, SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, 0.6f, 1.6f);
            return;
        }
        // A ring of light sweeps up and down the body, with a dimmer echo; sparks where it crosses.
        double h = player.getBbHeight();
        double phase = t / (double) SCAN_TICKS * Math.PI * 4;
        double y = s.at.y + h * (0.5 - 0.5 * Math.cos(phase));
        double echo = s.at.y + h * (0.5 - 0.5 * Math.cos(phase - 0.6));
        int points = 18;
        for (int i = 0; i < points; i++) {
            double a = (i / (double) points) * Math.PI * 2 + t * 0.15;
            level.sendParticles(SCAN_DUST, s.at.x + Math.cos(a) * 0.65, y, s.at.z + Math.sin(a) * 0.65, 1, 0, 0, 0, 0);
            if (i % 2 == 0) {
                level.sendParticles(SCAN_DUST_DIM, s.at.x + Math.cos(a) * 0.75, echo, s.at.z + Math.sin(a) * 0.75, 1, 0, 0, 0, 0);
            }
        }
        if (t % 6 == 0) {
            Vfx.burst(level, Vfx.spark(0xBFFFFF, 0.08f, 6), new Vec3(s.at.x, y, s.at.z), 4, 0.3, 0.02);
        }
        if (t % 20 == 0) {
            level.playSound(null, s.pos, SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.BLOCKS, 0.5f, 1.2f + t / (float) SCAN_TICKS);
        }
        if (t >= SCAN_TICKS) {
            SCANS.remove(player.getUUID());
            Vfx.burst(level, Vfx.glow(0xFFFFFF, 0x4FE8FF, 0.5f, 0.05f, 12), s.at.add(0, h * 0.5, 0), 20, 0.4, 0.05);
            level.playSound(null, s.pos, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.6f, 1.8f);
            PotentialScan.use(player);
        }
    }

    // ================================================================ reflex trainer

    static final class Reflex {
        final BlockPos pos;
        final long start;
        long nextShot;
        int fired, dodged, perfect, slipped, hit, blocked, streak, bestStreak;

        Reflex(BlockPos pos, long start) {
            this.pos = pos;
            this.start = start;
            this.nextShot = start + 40; // a breath before the first dart
        }

        int score() {
            return dodged + perfect * 2 + slipped;
        }
    }

    public static boolean reflexRunning(Player player) {
        return REFLEX.containsKey(player.getUUID());
    }

    /** Starts a round: darts for {@link #REFLEX_TICKS} ticks, faster and faster. */
    public static void startReflex(ServerPlayer player, BlockPos pos) {
        if (REFLEX.containsKey(player.getUUID())) {
            return;
        }
        Reflex r = new Reflex(pos.immutable(), player.level().getGameTime());
        REFLEX.put(player.getUUID(), r);
        ScienceData.usedTech(player, "reflex");
        player.level().playSound(null, pos, SoundEvents.CROSSBOW_LOADING_END, SoundSource.BLOCKS, 1f, 0.8f);
        player.level().playSound(null, pos, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 0.6f, 1.8f);
        player.sendSystemMessage(Component.translatable("reflex.noirm.start", REFLEX_TICKS / 20).withStyle(ChatFormatting.AQUA));
        SciencePackets.sendReflex(player, r, true, REFLEX_TICKS);
    }

    /** Ends the round ({@code why}: time, stop, left, fallen) and reports the score. */
    public static void stopReflex(ServerPlayer player, String why) {
        Reflex r = REFLEX.remove(player.getUUID());
        if (r == null) {
            return;
        }
        for (TrainingDart dart : player.serverLevel().getEntitiesOfClass(TrainingDart.class, player.getBoundingBox().inflate(REFLEX_RANGE * 2),
                d -> player.getUUID().equals(d.trainee()))) {
            dart.discard();
        }
        int score = r.score();
        boolean best = ScienceData.offerBest(player, "Reflex", score);
        ScienceData.add(player, "ReflexRounds", 1);
        player.level().playSound(null, r.pos, SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, 0.6f, 1.4f);
        player.sendSystemMessage(Component.translatable("reflex.noirm.end." + why, score, r.dodged + r.perfect + r.slipped, r.fired, r.hit,
                r.bestStreak).withStyle(ChatFormatting.AQUA));
        if (best && score > 0) {
            player.sendSystemMessage(Component.translatable("reflex.noirm.best", score).withStyle(ChatFormatting.GOLD));
        }
        SciencePackets.sendReflex(player, r, false, 0);
    }

    /** The round's score so far (tests, commands), or -1. */
    public static int reflexScore(Player player) {
        Reflex r = REFLEX.get(player.getUUID());
        return r == null ? -1 : r.score();
    }

    /** Darts fired so far this round, or -1. */
    public static int reflexFired(Player player) {
        Reflex r = REFLEX.get(player.getUUID());
        return r == null ? -1 : r.fired;
    }

    /** Ticks between darts {@code t} ticks into a round. */
    public static int reflexInterval(long t) {
        float p = Mth.clamp(t / (float) REFLEX_TICKS, 0f, 1f);
        return Math.round(Mth.lerp(p * p * (3 - 2 * p), REFLEX_START_INTERVAL, REFLEX_END_INTERVAL));
    }

    private static void tickReflex(ServerPlayer player, Reflex r) {
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        long t = now - r.start;
        if (t >= REFLEX_TICKS) {
            stopReflex(player, "time");
            return;
        }
        Vec3 muzzle = Vec3.atCenterOf(r.pos).add(0, 0.45, 0);
        if (player.position().distanceTo(muzzle) > REFLEX_RANGE || player.level() != level || player.isDeadOrDying()) {
            stopReflex(player, "left");
            return;
        }
        if (now >= r.nextShot) {
            boolean twin = t > REFLEX_TICKS / 2 && level.random.nextFloat() < DOUBLE_SHOT_CHANCE;
            fireDart(level, player, muzzle, r, twin ? -0.08 : 0);
            if (twin) {
                fireDart(level, player, muzzle, r, 0.08);
            }
            r.nextShot = now + reflexInterval(t);
        }
        if (t % 10 == 0) {
            SciencePackets.sendReflex(player, r, true, (int) (REFLEX_TICKS - t));
        }
    }

    /** Aims ahead of where {@code player} is going (a lead shot), with a little spread, {@code yaw} radians to the side. */
    static void fireDart(ServerLevel level, ServerPlayer player, Vec3 muzzle, Reflex r, double yaw) {
        Vec3 chest = player.position().add(0, player.getBbHeight() * 0.55, 0);
        double travel = chest.distanceTo(muzzle) / DART_SPEED;
        Vec3 aim = chest.add(player.getDeltaMovement().multiply(1, 0, 1).scale(travel * 0.7));
        Vec3 dir = aim.subtract(muzzle).normalize();
        double spread = 0.04;
        dir = dir.add(level.random.nextGaussian() * spread, level.random.nextGaussian() * spread * 0.5, level.random.nextGaussian() * spread)
                .normalize().yRot((float) yaw);
        TrainingDart dart = new TrainingDart(Science.TRAINING_DART.get(), level);
        dart.setup(player, dir.scale(DART_SPEED));
        dart.moveTo(muzzle.x, muzzle.y, muzzle.z, 0, 0);
        level.addFreshEntity(dart);
        r.fired++;
        level.playSound(null, r.pos, SoundEvents.DISPENSER_LAUNCH, SoundSource.BLOCKS, 0.7f, 1.6f + level.random.nextFloat() * 0.3f);
        Vfx.burst(level, Vfx.spark(0x8FF6FF, 0.1f, 5), muzzle, 5, 0.05, 0.08);
    }

    /** What a dart reaching its trainee did. */
    public enum DartOutcome { DODGED, PERFECT, PARRIED, BLOCKED, HIT }

    /**
     * A dart reached {@code player}: dodged inside the dodge's invulnerable frames (it flies through), parried, blocked
     * or landed. Returns whether the dart flies on (dodged).
     */
    public static boolean dartReached(TrainingDart dart, ServerPlayer player) {
        DartOutcome outcome = classify(player, dart);
        Reflex r = REFLEX.get(player.getUUID());
        ServerLevel level = player.serverLevel();
        Vec3 at = dart.position();
        switch (outcome) {
            case PERFECT, DODGED -> {
                boolean perfect = outcome == DartOutcome.PERFECT;
                if (r != null) {
                    if (perfect) {
                        r.perfect++;
                    } else {
                        r.dodged++;
                    }
                    r.streak++;
                    r.bestStreak = Math.max(r.bestStreak, r.streak);
                }
                speedXp(player, perfect ? REFLEX_PERFECT_XP : REFLEX_DODGE_XP);
                Vfx.burst(level, Vfx.glow(0xDFFFFF, 0x4FE8FF, 0.25f, 0.02f, 8), at, perfect ? 10 : 5, 0.15, 0.04);
                level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.4f, perfect ? 2f : 1.6f);
                return true;
            }
            case PARRIED -> {
                if (r != null) {
                    r.dodged++;
                    r.streak++;
                    r.bestStreak = Math.max(r.bestStreak, r.streak);
                }
                speedXp(player, REFLEX_DODGE_XP);
                Vfx.burst(level, Vfx.spark(0xFFFFFF, 0.12f, 6), at, 8, 0.1, 0.15);
                level.playSound(null, player.blockPosition(), SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 0.35f, 2f);
            }
            case BLOCKED -> {
                if (r != null) {
                    r.blocked++;
                    r.streak = 0;
                }
                CombatSystem.addPostureDamage(player, DART_POSTURE * 0.5f);
                level.playSound(null, player.blockPosition(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.5f, 1.5f);
            }
            case HIT -> {
                if (r != null) {
                    r.hit++;
                    r.streak = 0;
                }
                CombatSystem.addPostureDamage(player, DART_POSTURE); // blunt: posture, no damage
                Vfx.burst(level, Vfx.glow(0xFF9A6A, 0xC0402A, 0.2f, 0.02f, 6), at, 6, 0.1, 0.05);
                level.playSound(null, player.blockPosition(), SoundEvents.ARROW_HIT_PLAYER, SoundSource.PLAYERS, 0.5f, 1.4f);
            }
        }
        return false;
    }

    /** A dart flew past {@code player} without touching them: they slipped it by moving. */
    static void dartSlipped(ServerPlayer player) {
        Reflex r = REFLEX.get(player.getUUID());
        if (r == null) {
            return;
        }
        r.slipped++;
        r.streak++;
        r.bestStreak = Math.max(r.bestStreak, r.streak);
        speedXp(player, REFLEX_SLIP_XP);
    }

    /** How a dart arriving now would meet {@code player}. */
    public static DartOutcome classify(ServerPlayer player, net.minecraft.world.entity.Entity dart) {
        CombatState state = CombatStates.getIfPresent(player);
        if (state == null) {
            return DartOutcome.HIT;
        }
        if (state.phase() == CombatPhase.DODGE && state.phaseTime() < state.dodgeIframes()) {
            return state.phaseTime() < state.dodgePerfect() ? DartOutcome.PERFECT : DartOutcome.DODGED;
        }
        return switch (CombatSystem.classify(player, state, dart)) {
            case PARRIED -> DartOutcome.PARRIED;
            case GUARDED -> DartOutcome.BLOCKED;
            case DODGED -> DartOutcome.DODGED;
            case HIT -> DartOutcome.HIT;
        };
    }

    /** Speed XP from the machines: × the sim share, × the blindfold, and only below the sim cap. */
    static void speedXp(ServerPlayer player, float base) {
        ShinobiCapability.get(player).ifPresent(data -> {
            if (TrainingSystem.stat(data, TrainingSystem.Stat.SPEED) < Simulator.cap(player)) {
                TrainingSystem.grant(player, TrainingSystem.Stat.SPEED, base * Simulator.share(player) * TrainingGear.blindMultiplier(player));
            }
        });
    }

    // ================================================================ chakra press

    static final class Press {
        final BlockPos pos;
        final long start;
        double needle, dir = 1, speed = PRESS_SPEED, centre, width = PRESS_WIDTH;
        long lastPress, lastActive;
        int streak, bestStreak, hits, misses;

        Press(BlockPos pos, long start, double centre) {
            this.pos = pos;
            this.start = start;
            this.centre = centre;
            this.lastActive = start;
            this.lastPress = start;
        }

        void step() {
            needle += dir * speed;
            if (needle >= 1) {
                needle = 2 - needle;
                dir = -1;
            } else if (needle <= 0) {
                needle = -needle;
                dir = 1;
            }
        }

        boolean inBand() {
            return Math.abs(needle - centre) <= width / 2;
        }
    }

    public static boolean pressing(Player player) {
        return PRESSES.containsKey(player.getUUID());
    }

    /**
     * Using the press: the first use starts a round, each use after that is a press (stop the needle in the band), and
     * using it while sneaking stops the round.
     */
    public static void press(ServerPlayer player, BlockPos pos) {
        Press p = PRESSES.get(player.getUUID());
        long now = player.level().getGameTime();
        if (p == null) {
            p = new Press(pos.immutable(), now, randomCentre(player, PRESS_WIDTH));
            PRESSES.put(player.getUUID(), p);
            ScienceData.usedTech(player, "press");
            player.level().playSound(null, pos, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 0.7f, 1.2f);
            player.sendSystemMessage(Component.translatable("press.noirm.start").withStyle(ChatFormatting.AQUA));
            SciencePackets.sendPress(player, p, true, 0);
            return;
        }
        if (player.isShiftKeyDown()) {
            stopPress(player, "stop");
            return;
        }
        if (now - p.lastPress < PRESS_MIN_GAP) {
            return;
        }
        pressNow(player, p, now);
    }

    /** A press at the needle's current spot. Returns whether it was a hit (tests). */
    static boolean pressNow(ServerPlayer player, Press p, long now) {
        p.lastPress = now;
        p.lastActive = now;
        ServerLevel level = player.serverLevel();
        Vec3 top = Vec3.atCenterOf(p.pos).add(0, 0.4, 0);
        int result;
        if (p.inBand()) {
            p.hits++;
            p.streak++;
            p.bestStreak = Math.max(p.bestStreak, p.streak);
            float xp = PRESS_XP * (1 + Math.min(p.streak, 12) * PRESS_STREAK_BONUS);
            ShinobiCapability.get(player).ifPresent(data -> {
                if (data.getControl() < Simulator.cap(player)) {
                    Supplementary.grant(player, data, Supplementary.Stat.CONTROL, xp * Simulator.share(player));
                }
            });
            p.width = Math.max(PRESS_MIN_WIDTH, p.width * PRESS_SHRINK);
            p.speed *= PRESS_SPEEDUP;
            p.centre = randomCentre(player, p.width);
            Vfx.burst(level, Vfx.glow(0xBFF4FF, 0x2A7CFF, 0.3f, 0.02f, 10), top, 8 + p.streak, 0.2, 0.06);
            Vfx.shockwave(level, top.add(0, -0.3, 0), Simulator.HOLO, 1.2f + p.streak * 0.1f);
            level.playSound(null, p.pos, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.BLOCKS, 0.8f,
                    Math.min(2f, 0.8f + p.streak * 0.08f));
            result = 1;
        } else {
            p.misses++;
            p.streak = 0;
            p.width = Math.min(PRESS_WIDTH, p.width / PRESS_SHRINK);
            p.speed = Math.max(PRESS_SPEED, p.speed / PRESS_SPEEDUP);
            ShinobiCapability.get(player).ifPresent(data -> data.setChakra(Math.max(0f, data.getChakra() - PRESS_MISS_CHAKRA)));
            Vfx.burst(level, Vfx.smoke(0x30405A, 0.3f, 14), top, 6, 0.15, 0.02);
            level.playSound(null, p.pos, SoundEvents.NOTE_BLOCK_BASS.value(), SoundSource.BLOCKS, 0.8f, 0.6f);
            result = -1;
            if (p.misses >= PRESS_MAX_MISSES) {
                SciencePackets.sendPress(player, p, true, result);
                stopPress(player, "misses");
                return false;
            }
        }
        SciencePackets.sendPress(player, p, true, result);
        return result > 0;
    }

    private static double randomCentre(Player player, double width) {
        return width / 2 + player.getRandom().nextDouble() * (1 - width);
    }

    public static void stopPress(ServerPlayer player, String why) {
        Press p = PRESSES.remove(player.getUUID());
        if (p == null) {
            return;
        }
        boolean best = ScienceData.offerBest(player, "Press", p.bestStreak);
        ScienceData.add(player, "PressRounds", 1);
        player.level().playSound(null, p.pos, SoundEvents.BEACON_DEACTIVATE, SoundSource.BLOCKS, 0.5f, 1.3f);
        player.sendSystemMessage(Component.translatable("press.noirm.end." + why, p.hits, p.misses, p.bestStreak).withStyle(ChatFormatting.AQUA));
        if (best && p.bestStreak > 0) {
            player.sendSystemMessage(Component.translatable("press.noirm.best", p.bestStreak).withStyle(ChatFormatting.GOLD));
        }
        SciencePackets.sendPress(player, p, false, 0);
    }

    private static void tickPress(ServerPlayer player, Press p) {
        long now = player.level().getGameTime();
        p.step();
        if (now - p.lastActive > PRESS_IDLE_TICKS) {
            stopPress(player, "idle");
        } else if (player.position().distanceTo(Vec3.atCenterOf(p.pos)) > PRESS_RANGE || player.isDeadOrDying()) {
            stopPress(player, "left");
        } else if (now % 40 == 0) {
            SciencePackets.sendPress(player, p, true, 0); // keeps the client's needle in step
        }
    }

    // ---------------------------------------------------------------- test and command hooks

    /** Puts the needle at {@code at} (0–1) and presses (tests, {@code /noirm press}). Starts a round if none. */
    public static boolean pressAt(ServerPlayer player, BlockPos pos, double at) {
        Press p = PRESSES.get(player.getUUID());
        if (p == null) {
            press(player, pos);
            p = PRESSES.get(player.getUUID());
        }
        p.needle = Mth.clamp(at, 0, 1);
        return pressNow(player, p, player.level().getGameTime());
    }

    /** The current band's centre and width, or null. */
    public static double[] pressBand(Player player) {
        Press p = PRESSES.get(player.getUUID());
        return p == null ? null : new double[]{p.centre, p.width, p.speed, p.streak, p.misses};
    }

    // ---------------------------------------------------------------- ticking

    /** Every machine round {@code player} has going (public for test players, who aren't ticked by the server). */
    public static void tick(ServerPlayer player) {
        Scan scan = SCANS.get(player.getUUID());
        if (scan != null) {
            tickScan(player, scan);
        }
        Reflex reflex = REFLEX.get(player.getUUID());
        if (reflex != null) {
            tickReflex(player, reflex);
        }
        Press press = PRESSES.get(player.getUUID());
        if (press != null) {
            tickPress(player, press);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player
                && (SCANS.containsKey(player.getUUID()) || REFLEX.containsKey(player.getUUID()) || PRESSES.containsKey(player.getUUID()))) {
            tick(player);
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        clear(event.getEntity());
    }

    @SubscribeEvent
    public static void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            stopReflex(player, "left");
            stopPress(player, "left");
            SCANS.remove(player.getUUID());
        }
    }

    /** Drops every round {@code player} has going, without results. */
    public static void clear(Player player) {
        SCANS.remove(player.getUUID());
        REFLEX.remove(player.getUUID());
        PRESSES.remove(player.getUUID());
    }

}
