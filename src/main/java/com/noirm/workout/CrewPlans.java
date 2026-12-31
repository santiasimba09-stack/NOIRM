package com.noirm.workout;

import com.noirm.ally.AllyTraining;
import com.noirm.entity.SparringNinja;
import com.noirm.training.TrainingSystem;
import com.noirm.training.TrainingSystem.Stat;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * What each ninja of the crew trains by themselves, every day, wherever they were left: a plan the leader gives them in the journal. What they did while nobody was near is
 * counted when they are seen again (a month at most), and they say how it went.
 */
public final class CrewPlans {
    /** The plans, and what a day of each is worth: a share of the way to the next point. */
    public static final Map<String, Map<Stat, Float>> PLANS = new java.util.LinkedHashMap<>();
    public static final int MOST_DAYS = 30;

    static {
        PLANS.put("", Map.of());
        PLANS.put("arms", Map.of(Stat.TAIJUTSU, 0.5f, Stat.DURABILITY, 0.15f));
        PLANS.put("legs", Map.of(Stat.SPEED, 0.6f));
        PLANS.put("body", Map.of(Stat.VITALITY, 0.4f, Stat.DURABILITY, 0.3f));
        PLANS.put("chakra", Map.of(Stat.RESERVES, 0.6f));
        PLANS.put("all", Map.of(Stat.TAIJUTSU, 0.15f, Stat.SPEED, 0.15f, Stat.VITALITY, 0.15f, Stat.RESERVES, 0.15f, Stat.DURABILITY, 0.1f));
    }

    private CrewPlans() {}

    public static void set(ServerPlayer player, int ninja, String plan) {
        if (PLANS.containsKey(plan) && player.level().getEntity(ninja) instanceof SparringNinja n && player.getUUID().equals(n.leaderId())) {
            n.allyState().plan = plan;
            n.allyState().planDay = n.level().getDayTime() / Body.DAY;
            Journal.pages(player);
        }
    }

    /** Now and then for everybody of a crew: were there days in between? Public for tests; returns the days counted. */
    public static int tick(SparringNinja ninja) {
        var state = ninja.allyState();
        if (state.plan.isEmpty() || ninja.leaderId() == null) {
            return 0;
        }
        long today = ninja.level().getDayTime() / Body.DAY;
        int days = (int) Math.min(MOST_DAYS, today - state.planDay);
        if (days <= 0) {
            state.planDay = Math.min(state.planDay, today);
            return 0;
        }
        if (!(ninja.level().getPlayerByUUID(ninja.leaderId()) instanceof ServerPlayer leader)) {
            return 0; // it counts when there is somebody to tell
        }
        state.planDay = today;
        Map<Stat, Float> plan = PLANS.getOrDefault(state.plan, Map.of());
        for (int d = 0; d < days; d++) {
            plan.forEach((stat, share) -> AllyTraining.grant(ninja, stat, share * TrainingSystem.xpToNext(ninja.stat(stat))));
        }
        leader.sendSystemMessage(Component.translatable(days == 1 ? "crewplan.noirm.said.one" : "crewplan.noirm.said", ninja.getDisplayName(), days, Component.translatable("crewplan.noirm." + state.plan))
                .withStyle(ChatFormatting.GRAY));
        return days;
    }
}
