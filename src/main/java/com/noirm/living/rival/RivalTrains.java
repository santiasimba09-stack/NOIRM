package com.noirm.living.rival;

import com.noirm.entity.SparringNinja;
import com.noirm.registry.NoirmEntities;
import com.noirm.workout.Exercise;
import com.noirm.workout.GymPackets;
import com.noirm.workout.LiftEntity;
import com.noirm.workout.Load;
import com.noirm.workout.Running;
import com.noirm.workout.Workouts;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.phys.Vec3;

/** Your rival trains too: now and then they are there when you do, a stone's throw away, with more on their arms than last time. They leave when they have made their point. */
public final class RivalTrains {
    /** Days between two such meetings, at least. */
    public static final int EVERY = 3;
    private static final int STAYS = 60;
    static final String TAG = "NoirmRivalTrains";

    private static final class There {
        SparringNinja who;
        Exercise doing;
        String lift = "";
        float kilos;
        int seconds;
        Vec3 way;
    }

    private static final Map<UUID, There> THERE = new HashMap<>();

    private RivalTrains() {}

    /** Once a second. Returns whether they are here and busy. */
    static boolean tick(ServerPlayer player, Rival r) {
        There t = THERE.get(player.getUUID());
        if (t == null) {
            boolean runs = Running.of(player) != null, trains = Workouts.of(player) != null && Workouts.of(player).reps >= 5;
            if ((runs || trains) && com.noirm.master.Apprentices.day(player.level()) - r.trainedDay >= EVERY && !r.showUp && player.getRandom().nextInt(40) == 0) {
                come(player, r, runs);
            }
            return false;
        }
        SparringNinja n = t.who;
        if (!n.isAlive() || n.isRemoved() || n.level() != player.level()) {
            THERE.remove(player.getUUID());
            return false;
        }
        if (n.getLastHurtByMob() == player) { // well, if they want it...
            THERE.remove(player.getUUID());
            stop(n);
            Rivals.keep(player, n);
            n.setTarget(player);
            return true;
        }
        n.setTarget(null);
        t.seconds++;
        if (t.way != null) {
            n.getNavigation().moveTo(n.getX() + t.way.x * 12, n.getY(), n.getZ() + t.way.z * 12, 1.35);
        } else if (t.seconds % 2 == 0) {
            GymPackets.show(n, new GymPackets.Show(n.getId(), t.doing.id(), t.lift, t.kilos, n.getYRot(), 0.75f / t.doing.pace()));
        }
        if (t.seconds > STAYS || n.distanceTo(player) < 5 || n.distanceTo(player) > 60) {
            boolean ahead = r.level >= Rivals.powerOf(player);
            if (n.distanceTo(player) < 30) {
                player.sendSystemMessage(Component.translatable("living.rival.trains." + (ahead ? "ahead." : "behind.") + player.getRandom().nextInt(3), r.name).withStyle(ChatFormatting.RED));
            }
            stop(n);
            ((ServerLevel) n.level()).sendParticles(net.minecraft.core.particles.ParticleTypes.POOF, n.getX(), n.getY() + 1, n.getZ(), 20, 0.4, 0.7, 0.4, 0.03);
            n.discard();
            THERE.remove(player.getUUID());
        }
        return true;
    }

    private static void stop(SparringNinja n) {
        GymPackets.show(n, new GymPackets.Show(n.getId(), "", "", 0f));
    }

    private static void come(ServerPlayer player, Rival r, boolean runs) {
        ServerLevel level = player.serverLevel();
        Vec3 look = Vec3.directionFromRotation(0, player.getYRot()), side = Vec3.directionFromRotation(0, player.getYRot() + (player.getRandom().nextBoolean() ? 90 : -90));
        Vec3 at = player.position().add(runs ? side.scale(7).subtract(look.scale(10)) : look.scale(7).add(side.scale(8)));
        BlockPos spot = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(at));
        SparringNinja n = Math.abs(spot.getY() - player.getY()) > 5 || !com.noirm.world.wild.WildSpawner.standable(level, spot) ? null : NoirmEntities.SPARRING_NINJA.get().create(level);
        if (n == null) {
            return;
        }
        float stat = Mth.clamp(r.level, 5f, com.noirm.player.ShinobiData.MAX_STAT);
        n.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, player.getYRot() + (runs ? 0 : 160), 0f);
        n.setCombatStats(stat, stat);
        n.finalizeSpawn(level, level.getCurrentDifficultyAt(spot), MobSpawnType.EVENT, null, null);
        OldFriend.dress(n, r);
        n.setCustomName(Component.translatable("living.rival.name", r.name));
        n.setCustomNameVisible(true);
        n.getPersistentData().putBoolean(TAG, true);
        if (!level.addFreshEntity(n)) {
            return;
        }
        There t = new There();
        t.who = n;
        float strength = 14f + r.level * 0.9f;
        if (runs) {
            t.way = look;
            player.sendSystemMessage(Component.translatable("living.rival.trains.run", r.name).withStyle(ChatFormatting.RED));
        } else {
            t.doing = Exercise.get("press");
            t.lift = "stone";
            t.kilos = Math.round(Load.press(strength) * 0.8f / 5f) * 5f;
            player.sendSystemMessage(Component.translatable("living.rival.trains.lift", r.name, LiftEntity.kilos(t.kilos)).withStyle(ChatFormatting.RED));
        }
        r.trainedDay = com.noirm.master.Apprentices.day(level);
        RivalBook.get(player.server).setDirty();
        THERE.put(player.getUUID(), t);
    }

    static void clear() {
        THERE.clear();
    }

    static void forget(ServerPlayer player) {
        There t = THERE.remove(player.getUUID());
        if (t != null) {
            t.who.discard();
        }
    }
}
