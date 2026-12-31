package com.noirm.workout;

import com.noirm.config.NoirmConfig;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.TrainingDummy;
import com.noirm.player.ShinobiCapability;
import com.noirm.workout.Exercise.Part;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.world.entity.player.Player;

/** Everything that makes the same repetition worth more: days in a row, being in shape, company, your own yard, a good meal before, the clan's blood. */
public final class Multipliers {
    /** At most: twenty days in a row, being in shape, company, a yard with every kind of tool. */
    public static final float STREAK = 0.2f, SHAPE = 0.1f, COMPANY = 0.2f, YARD = 0.15f;

    private Multipliers() {}

    public static float of(Player player, Body body, Exercise e) {
        float m = 1f + Math.min(STREAK, body.streak * 0.02f) + SHAPE * body.shape + company(player) + yard(player);
        long now = player.level().getGameTime();
        if (body.fuelUntil > now) {
            m += body.fuel; // the curry
        }
        m += Books.read(body, "body") ? 0.05f : 0f;
        m += e.parts().containsKey(Part.LUNGS) && Books.read(body, "breath") ? 0.1f : 0f;
        m += WildPlaces.teaches(player, e);
        m += Programme.teaches(player, body, e);
        return m * clan(player, e);
    }

    /** Others at it beside them: another player, somebody of the crew, a partner, a shadow clone. */
    public static float company(Player player) {
        float with = 0f;
        for (Player other : player.level().getEntitiesOfClass(Player.class, player.getBoundingBox().inflate(8), p -> p != player)) {
            with += Workouts.of(other) != null ? 0.1f : 0f;
        }
        for (SparringNinja ninja : player.level().getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(8), n -> n.isAlive() && !n.drill().isEmpty())) {
            with += com.noirm.ally.Crew.sameSide(player, ninja) ? 0.1f : 0.05f;
        }
        with += 0.05f * player.level().getEntitiesOfClass(com.noirm.entity.ShadowClone.class, player.getBoundingBox().inflate(8), c -> c.ownerEntity() == player).size();
        return Math.min(COMPANY, with);
    }

    /** At least four different tools close together, more kinds better. */
    public static float yard(Player player) {
        Set<String> kinds = new HashSet<>();
        for (LiftEntity l : player.level().getEntitiesOfClass(LiftEntity.class, player.getBoundingBox().inflate(12, 4, 12))) {
            if (!l.rough()) {
                kinds.add(l.lift().id());
            }
        }
        for (TrainingDummy d : player.level().getEntitiesOfClass(TrainingDummy.class, player.getBoundingBox().inflate(12, 4, 12))) {
            kinds.add("dummy_" + d.stuff());
        }
        return kinds.size() < 4 ? 0f : Math.min(YARD, 0.05f + (kinds.size() - 4) * 0.025f);
    }

    /** The great clans have their own ways: the Akimichi lift, the Hoshigaki swim, the Inuzuka run, the Lee-like work harder than anybody. */
    private static float clan(Player player, Exercise e) {
        String clan = ShinobiCapability.get(player).map(d -> d.identity().clanId() == null ? "" : d.identity().clanId().toString()).orElse("");
        boolean lifts = e.group().equals("weight"), swims = e.inWater(), runs = e.group().equals("run");
        return clan.contains("akimichi") && lifts || clan.contains("hoshigaki") && swims || clan.contains("inuzuka") && runs
                || clan.contains("uzumaki") && e.parts().containsKey(Part.LUNGS) || clan.contains("senju") && lifts ? 1.1f : 1f;
    }

    static boolean tiredness() {
        return NoirmConfig.TRAINING_TIREDNESS.get();
    }
}
