package com.noirm.rinnegan;

import com.noirm.entity.SparringNinja;
import com.noirm.training.TrainingSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * What a second life is for (the owner's round 2, 61): most of them thank whoever gave it back and live on. One in five can't forgive whoever took the first one.
 * They walk away without a word more than they need, train for a week or two, and come.
 */
public final class RinneGrudge {
    /** In a body's own data: whoever killed it. */
    static final String HATES = "noirm_hates";
    static final int ONE_IN = 5, LINES = 3;
    private static final int LEAST = 6, MOST = 12;
    /** How much better they are after those days. */
    private static final float BETTER = 1.35f, MORE = 14f;

    private RinneGrudge() {}

    /** Does {@code ninja}, who has just been given back, think only of {@code by}? */
    static boolean takes(ServerLevel level, SparringNinja ninja, UUID by) {
        if (by == null || ninja.leaderId() != null || ninja.isBaby() || RinneNpcs.has(ninja) || level.random.nextInt(ONE_IN) != 0) {
            return false;
        }
        ninja.getPersistentData().putUUID(HATES, by);
        return true;
    }

    /** They get up, look at them, and go. */
    static void goes(ServerLevel level, SparringNinja ninja) {
        UUID by = ninja.getPersistentData().getUUID(HATES);
        ServerPlayer killer = level.getServer().getPlayerList().getPlayer(by);
        Vec3 from = killer != null && killer.level() == level ? killer.position() : ninja.position().add(ninja.getLookAngle());
        if (killer != null && killer.level() == level && killer.distanceTo(ninja) < 48) {
            RinneTeachers.look(ninja, killer);
            killer.sendSystemMessage(Component.translatable("message.noirm.rinnegan.grudge." + level.random.nextInt(LINES), ninja.getDisplayName()).withStyle(ChatFormatting.GRAY));
        }
        for (int i = 0; i < 8; i++) {
            RinneClock.later(level, 50 + i * 20, () -> {
                if (ninja.isAlive() && ninja.getTarget() == null) {
                    Vec3 away = ninja.position().subtract(from).multiply(1, 0, 1).normalize().scale(12).add(ninja.position());
                    ninja.getNavigation().moveTo(away.x, away.y, away.z, 0.9);
                }
            });
        }
        RinneClock.later(level, 220, () -> {
            if (ninja.isAlive() && !ninja.isRemoved()) {
                trains(level, ninja, by, LEAST + level.random.nextInt(MOST - LEAST + 1));
            }
        });
    }

    /** They are gone, and come back after so many days. */
    static void trains(ServerLevel level, SparringNinja ninja, UUID by, int days) {
        CompoundTag with = WheelDead.page(level, ninja, null).save();
        with.putInt("Days", days);
        RinneFate.of(level.getServer()).add(by, RinneFate.Guest.GRUDGE, RinneFate.sun(level.getServer()) + (long) days * RinneFate.DAY, with);
        RinneFate.leaves(level, ninja);
    }

    /** For the command: nobody hates them yet, so somebody they never met does. */
    static boolean now(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        SparringNinja ninja = RinneFate.somebody(level, player.blockPosition(), 60 + level.random.nextInt(30), null, com.noirm.bounty.BingoBook.name(level.random), player);
        return ninja != null && comes(player, WheelDead.page(level, ninja, null).save());
    }

    /** The day. */
    static boolean comes(ServerPlayer player, CompoundTag with) {
        ServerLevel level = player.serverLevel();
        BlockPos front = RinneFate.before(player, 16, 0), spot = front != null ? front : RinneFate.spot(level, player.blockPosition(), level.random, 18, 30);
        if (spot == null) {
            return false;
        }
        if (!(WheelDead.Dead.load(with).rise(level, Vec3.atBottomCenterOf(spot), 0f) instanceof SparringNinja ninja)) {
            return true; // their kind is gone
        }
        CompoundTag own = ninja.getPersistentData();
        own.remove(RinneReturn.BY); // whoever gave it back is also whoever took it, and they have thought about that
        own.remove(HATES);
        own.putBoolean(RinneReturn.BACK, true);
        ninja.leaveHome();
        ninja.setYielded(null, 0L);
        ninja.setPose(net.minecraft.world.entity.Pose.STANDING);
        ninja.setNoAi(false);
        ninja.setCombatStats(ninja.stat(TrainingSystem.Stat.SPEED) * BETTER + MORE, ninja.stat(TrainingSystem.Stat.TAIJUTSU) * BETTER + MORE);
        ninja.setHealth(ninja.getMaxHealth());
        ninja.setCustomNameVisible(true);
        RinneTeachers.look(ninja, player);
        level.addFreshEntity(ninja);
        RinneFate.flicker(level, ninja);
        RinneNpcs.say(level, ninja, "grudge." + level.random.nextInt(LINES));
        RinneClock.later(level, 50, () -> {
            if (ninja.isAlive() && player.isAlive()) {
                RinneFate.after(ninja, player);
            }
        });
        return true;
    }
}
