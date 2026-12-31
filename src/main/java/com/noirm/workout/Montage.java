package com.noirm.workout;

import com.noirm.network.NoirmNetwork;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.monster.Monster;

/**
 * Days that pass in one scene: twenty-five seconds of their own training through sun, rain and snow. For somebody on a master's {@link Programme}; it gives about
 * seven tenths of what those days would have, more with food eaten ahead. Time really passes, so only for somebody alone in the world, and with nothing hunting them.
 */
public final class Montage {
    public static final int TICKS = 500;
    public static final int[] DAYS = {3, 7, 30};
    /** Of what playing the days would give: hungry, and with enough eaten ahead. */
    public static final float HUNGRY = 0.5f, FED = 0.7f;
    /** Hunger points a day of it asks for. */
    public static final float EATS = 4f;

    private record On(int days, long over, @javax.annotation.Nullable com.noirm.entity.MasterNinja master) {}

    private static final Map<UUID, On> ON = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> WOKE = new ConcurrentHashMap<>();

    private Montage() {}

    public static boolean on(net.minecraft.world.entity.player.Player player) {
        return !ON.isEmpty() && ON.containsKey(player.getUUID());
    }

    /** Why not now, or null. */
    public static Component refuses(ServerPlayer player) {
        Body body = Body.of(player);
        if (body == null || body.programme.programme() == null) {
            return Component.translatable("programme.noirm.skip.none");
        }
        if (player.server.getPlayerList().getPlayerCount() > 1) {
            return Component.translatable("programme.noirm.skip.others");
        }
        if (!player.onGround() || player.isPassenger() || player.isSleeping() || !player.level().dimensionType().natural() || com.noirm.training.Supplementary.fighting(player)
                || !player.level().getEntitiesOfClass(Monster.class, player.getBoundingBox().inflate(8, 4, 8)).isEmpty()) {
            return Component.translatable("programme.noirm.skip.danger");
        }
        return null;
    }

    public static boolean begin(ServerPlayer player, int days) {
        Component no = refuses(player);
        if (no != null) {
            player.displayClientMessage(no.copy().withStyle(ChatFormatting.RED), true);
            return false;
        }
        Body body = Body.of(player);
        Programme p = body.programme.programme();
        days = Mth.clamp(days, 1, Math.max(1, p.days() - body.programme.day));
        Workouts.end(player, false);
        Running.end(player);
        List<String> shows = new ArrayList<>();
        for (Map<String, Integer> s : p.sessions()) {
            for (String what : s.keySet()) {
                Exercise e = Exercise.get(what.equals("weight") ? "press" : what);
                // things that only show in the water, on a wall or at a post stay out of it
                if (e != null && (e.group().equals("floor") || e.group().equals("weight") || e.id().equals("run")) && !e.id().equals("kata")) {
                    shows.add(e.id());
                }
            }
        }
        for (String more : new String[] {"run", "press", "pushup", "handstand", "squat"}) {
            if (shows.size() < 6 && !shows.contains(more)) {
                shows.add(more);
            }
        }
        com.noirm.entity.MasterNinja master = watches(player, p.id());
        ON.put(player.getUUID(), new On(days, player.level().getGameTime() + TICKS, master));
        player.setDeltaMovement(0, player.getDeltaMovement().y, 0);
        NoirmNetwork.sendToPlayer(player, new GymPackets.Scene(days, body.programme.day, p.days(), p.id(), String.join(",", shows)));
        return true;
    }

    /** The master is near: they stand a few steps away and watch. */
    @javax.annotation.Nullable
    private static com.noirm.entity.MasterNinja watches(ServerPlayer player, String id) {
        var near = player.level().getEntitiesOfClass(com.noirm.entity.MasterNinja.class, player.getBoundingBox().inflate(24), m -> m.masterId().getPath().equals(id));
        if (near.isEmpty()) {
            return null;
        }
        var master = near.get(0);
        for (int turn : new int[] {35, -35, 75, -75, 110, -110}) {
            var at = player.position().add(net.minecraft.world.phys.Vec3.directionFromRotation(0f, player.getYRot() + turn).scale(3.2));
            var box = master.getDimensions(master.getPose()).makeBoundingBox(at);
            if (player.level().noCollision(master, box) && !player.level().noCollision(master, box.move(0, -0.6, 0))) {
                master.getNavigation().stop();
                master.teleportTo(at.x, at.y, at.z);
                master.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
                return master;
            }
        }
        return null;
    }

    static void tick(ServerPlayer player) {
        On on = ON.get(player.getUUID());
        if (on != null && on.master != null && on.master.isAlive()) {
            on.master.getNavigation().stop();
            on.master.getLookControl().setLookAt(player);
        }
        if (on != null && player.level().getGameTime() >= on.over) {
            ON.remove(player.getUUID());
            pass(player, on.days);
        }
    }

    /** They pass, all at once. Public for tests. */
    public static List<Gains.Grew> pass(ServerPlayer player, int days) {
        Body body = Body.of(player);
        Programme p = body == null ? null : body.programme.programme();
        List<Gains.Grew> grew = new ArrayList<>();
        if (p == null) {
            return grew;
        }
        float fed = Mth.clamp(body.stored / (days * EATS), 0f, 1f), share = HUNGRY + (FED - HUNGRY) * fed;
        body.stored = Math.max(0f, body.stored - days * EATS);
        p.work(body, days).forEach((key, much) -> {
            float before = Gains.exact(player, key);
            Gains.give(player, key, much * share);
            float after = Gains.exact(player, key);
            if (after - before >= 0.05f) {
                grew.add(new Gains.Grew(key, before, after));
            }
        });
        grew.sort((a, b) -> Float.compare(b.after() - b.before(), a.after() - a.before()));
        for (int d = 1; d < days; d++) {
            body.page(); // the journal knows of them
        }
        WOKE.put(player.getUUID(), player.level().getGameTime());
        // the clock: the morning after the last of them
        ServerLevel over = player.server.overworld();
        long day = over.getDayTime() / Body.DAY;
        over.setDayTime((day + days) * Body.DAY + 200);
        body.streak += days;
        body.bestStreak = Math.max(body.bestStreak, body.streak);
        body.shape = 1f;
        body.lastDay = day + days - 1;
        body.lastSlept = day + days;
        body.newestDay = day + days;
        java.util.Arrays.fill(body.tired, 0.15f);
        java.util.Arrays.fill(body.sore, 0.5f);
        player.getFoodData().setFoodLevel(Math.min(player.getFoodData().getFoodLevel(), 8));
        com.noirm.living.rival.Rivals.grow(player, com.noirm.living.rival.Rivals.of(player), days - 1);
        Programme.Going g = body.programme;
        g.day += days;
        g.session = g.missed = 0;
        g.did.clear();
        g.date = day + days;
        body.touch();
        NoirmNetwork.sendToPlayer(player, new GymPackets.Moment("arc", Integer.toString(days), grew.subList(0, Math.min(7, grew.size()))));
        if (g.day >= p.days()) {
            Programme.finish(player, body);
        } else {
            Programme.tells(player, body);
        }
        return grew;
    }

    /** Days went by a moment ago: what they learned comes first, dreams and gifts wait a little. */
    public static boolean justOver(net.minecraft.world.entity.player.Player player) {
        Long at = WOKE.get(player.getUUID());
        return at != null && Math.abs(player.level().getGameTime() - at) < 240;
    }

    static void gone(net.minecraft.world.entity.player.Player player) {
        ON.remove(player.getUUID());
        WOKE.remove(player.getUUID());
    }
}
