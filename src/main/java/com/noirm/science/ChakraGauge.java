package com.noirm.science;

import com.noirm.bounty.NinjaClass;
import com.noirm.combat.Perception;
import com.noirm.entity.SparringNinja;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.training.Supplementary;
import com.noirm.training.TrainingSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The chakra gauge (docs/WAVE_SCIENCE.md): exact numbers. On yourself it reads every trained stat to one decimal with
 * its XP, what's still needed, your growth rate, what still teaches it (drills to {@link TrainingSystem#DRILL_CAP}, the
 * simulator to {@link Simulator#CAP}, then only real fights), your boosts and your chakra numbers. On a ninja or player
 * it reads their stats, class and power next to yours, and records a ninja for the simulator.
 */
public final class ChakraGauge {
    /** What still teaches a stat. */
    public static final int CAP_DRILL = 0, CAP_SIM = 1, CAP_REAL = 2, CAP_MAX = 3;
    /** Stat save keys, in the gauge's order (the radar chart goes round them). */
    public static final String[] STATS = {"Taijutsu", "Speed", "Vitality", "Reserves", "Durability", "Control", "Willpower"};

    /** One stat's line. */
    public record Row(String key, float value, float xp, float toNext, float growth, float boost, int cap, boolean known) {}

    /** Everything one reading shows. */
    public record Reading(Component name, boolean self, int classCode, float power, float ratio, List<Row> rows, float chakra,
                          float maxChakra, float regen, float costCut, float strainCut, List<Component> boosts, boolean modern) {}

    private ChakraGauge() {}

    /** Reads {@code target} for {@code viewer}. */
    public static Reading read(Player viewer, LivingEntity target) {
        boolean self = target == viewer;
        float viewerPower = Math.max(1f, NinjaClass.power(viewer));
        float power = NinjaClass.power(target);
        List<Row> rows = new ArrayList<>();
        List<Component> boosts = new ArrayList<>();
        float chakra = 0, max = 0, regen = 0, costCut = 0, strainCut = 0;
        ShinobiData data = target instanceof Player p ? ShinobiCapability.get(p).orElse(null) : null;
        if (data != null) {
            Player p = (Player) target;
            for (TrainingSystem.Stat stat : TrainingSystem.Stat.values()) {
                float value = TrainingSystem.stat(data, stat);
                rows.add(new Row(stat.key(), value, data.training().xp(stat), TrainingSystem.xpToNext(value),
                        com.noirm.traits.Perks.statXpMultiplier(data, stat), boost(p, data, stat.key(), stat), capOf(p, value), true));
            }
            for (Supplementary.Stat stat : Supplementary.Stat.values()) {
                float value = Supplementary.stat(data, stat);
                rows.add(new Row(stat.key(), value, data.training().xp(stat), TrainingSystem.xpToNext(value),
                        com.noirm.traits.Perks.statXpMultiplier(data, stat.key().toLowerCase(Locale.ROOT), value), boost(p, data, stat.key(), null),
                        capOf(p, value), true));
            }
            chakra = data.getChakra();
            max = data.getMaxChakra();
            regen = ShinobiData.CHAKRA_REGEN_PER_TICK * data.chakraRegenMultiplier() * 20f;
            costCut = 1f - Supplementary.costMultiplier(data.getControl());
            strainCut = 1f - Supplementary.strainMultiplier(data);
            for (com.noirm.pills.Boost b : data.pills().boosts()) {
                if (b.active() && !b.crash) {
                    boosts.add(Component.translatable(com.noirm.pills.PillEffects.itemKey(b.source)));
                }
            }
            if (WeightedTraining_weighted(p)) {
                boosts.add(Component.translatable("item.noirm.training_weights"));
            }
            if (TrainingGear.suitLevel(p) > 0) {
                boosts.add(Component.translatable("gauge.noirm.boost.suit", TrainingGear.suitLevel(p)));
            }
            if (data.training().drainActive()) {
                boosts.add(Component.translatable("item.noirm.chakra_drain_band"));
            }
            if (TrainingGear.blindfolded(p)) {
                boosts.add(Component.translatable("item.noirm.blindfold"));
            }
        } else if (target instanceof SparringNinja ninja) {
            for (TrainingSystem.Stat stat : TrainingSystem.Stat.values()) {
                float value = switch (stat) {
                    case SPEED -> ninja.combatSpeed();
                    case TAIJUTSU -> ninja.combatTaijutsu();
                    case VITALITY -> ninja.combatVitality();
                    case RESERVES -> ninja.combatReserves();
                    case DURABILITY -> ninja.combatDurability();
                };
                rows.add(new Row(stat.key(), value, 0, 0, 1f, 1f, CAP_REAL, true));
            }
            rows.add(new Row("Control", 0, 0, 0, 1f, 1f, CAP_REAL, false));
            rows.add(new Row("Willpower", 0, 0, 0, 1f, 1f, CAP_REAL, false));
            chakra = ninja.chakra();
            max = ninja.maxChakra();
        } else {
            float base = Perception.basePower(target);
            for (String key : STATS) {
                rows.add(new Row(key, base, 0, 0, 1f, 1f, CAP_REAL, false));
            }
        }
        return new Reading(target.getDisplayName().copy(), self, NinjaClass.code(target), power, power / viewerPower, rows,
                chakra, max, regen, costCut, strainCut, boosts, TechAge.modern(viewer.level()));
    }

    private static boolean WeightedTraining_weighted(Player p) {
        return com.noirm.training.WeightedTraining.weighted(p);
    }

    /** Everything multiplying this stat's XP right now: meals and drugs, weights or the suit, the drain band. */
    private static float boost(Player p, ShinobiData data, String key, TrainingSystem.Stat stat) {
        float m = com.noirm.pills.PillEffects.trainingXpMultiplier(data) * com.noirm.pills.PillEffects.statXpMultiplier(data, key)
                * TrainingGear.drainMultiplier(data, key);
        if (stat != null) {
            m *= com.noirm.training.WeightedTraining.xpMultiplier(p, stat);
        }
        return m;
    }

    private static int capOf(Player player, float value) {
        if (value >= ShinobiData.MAX_STAT) {
            return CAP_MAX;
        }
        if (value < TrainingSystem.DRILL_CAP) {
            return CAP_DRILL;
        }
        return value < Simulator.cap(player) ? CAP_SIM : CAP_REAL;
    }

    /** {@code player} reads {@code target}: the hologram on their screen, a sound, a record for the simulator. */
    public static void use(ServerPlayer player, LivingEntity target) {
        Reading reading = read(player, target);
        SciencePackets.sendGauge(player, reading);
        ScienceData.usedTech(player, "gauge");
        player.level().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, 1.8f);
        if (target instanceof SparringNinja ninja && target != player && SimRecords.record(player, ninja, "gauge")) {
            player.sendSystemMessage(Component.translatable("gauge.noirm.recorded", ninja.getDisplayName()).withStyle(ChatFormatting.DARK_AQUA));
        }
    }

    /** The reading as chat lines (the command). */
    public static List<Component> lines(Reading r) {
        List<Component> out = new ArrayList<>();
        out.add(Component.translatable("gauge.noirm.chat.head", r.name(), NinjaClass.tag(r.classCode()), Math.round(r.power()),
                String.format(Locale.ROOT, "%.2f", r.ratio())).withStyle(ChatFormatting.AQUA));
        for (Row row : r.rows()) {
            MutableComponent line = Component.literal("  ").append(Component.translatable("stat.noirm." + row.key().toLowerCase(Locale.ROOT)))
                    .append(Component.literal(row.known() ? String.format(Locale.ROOT, " %.1f", row.value()) : " ?").withStyle(ChatFormatting.WHITE));
            if (r.self()) {
                line.append(Component.translatable("gauge.noirm.chat.xp", Math.round(row.xp()), Math.round(row.toNext()),
                        String.format(Locale.ROOT, "%.2f", row.growth()), String.format(Locale.ROOT, "%.2f", row.boost()),
                        Component.translatable("gauge.noirm.cap." + row.cap())).withStyle(ChatFormatting.GRAY));
            }
            out.add(line);
        }
        if (r.self()) {
            out.add(Component.translatable("gauge.noirm.chat.chakra", Math.round(r.chakra()), Math.round(r.maxChakra()),
                    String.format(Locale.ROOT, "%.1f", r.regen()), Math.round(r.costCut() * 100), Math.round(r.strainCut() * 100))
                    .withStyle(ChatFormatting.DARK_AQUA));
        }
        return out;
    }
}
