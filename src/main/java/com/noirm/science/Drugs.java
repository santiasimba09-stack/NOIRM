package com.noirm.science;

import com.noirm.Noirm;
import com.noirm.pills.Grade;
import com.noirm.pills.PillDefinition;
import com.noirm.pills.PillRegistry;
import com.noirm.player.ShinobiData;
import com.noirm.training.Supplementary;
import com.noirm.training.TrainingSystem;
import com.noirm.vfx.Vfx;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Training drugs (docs/WAVE_SCIENCE.md): pills like any other ({@code data/noirm/pills/}, brewed at the apothecary from
 * herbs and lab reagents), whose effects multiply one stat's training XP. What makes one a drug is its recipe's unlock:
 * {@value #DRUG_LORE} (Amado's lesson, or drug notes) or {@value #OVERDRIVE_FORMULA} (Kara's formula, nowhere else).
 * Taking one counts as tech training ({@link TechViews}); the overdrive serum can also cost a stat point for good, more
 * likely the worse it was brewed.
 */
public final class Drugs {
    public static final String DRUG_LORE = "drug_lore";
    public static final String OVERDRIVE_FORMULA = "overdrive_formula";
    public static final ResourceLocation OVERDRIVE = Noirm.id("overdrive_serum");
    /** Stat points the overdrive's lasting harm takes. */
    public static final float HARM_POINTS = 1f;

    private Drugs() {}

    /** The overdrive serum's chance to take a stat point for good, by grade. */
    public static float harmChance(Grade grade) {
        return switch (grade) {
            case CRUDE -> 0.25f;
            case STANDARD -> 0.12f;
            case REFINED -> 0.05f;
            case PERFECT -> 0f;
        };
    }

    /** Whether pill {@code id} is a training drug. */
    public static boolean isDrug(ResourceLocation id) {
        PillDefinition def = PillRegistry.pill(id);
        if (def == null || def.recipe().isEmpty()) {
            return false;
        }
        String perk = def.recipe().get().perk();
        return DRUG_LORE.equals(perk) || OVERDRIVE_FORMULA.equals(perk);
    }

    /** The recipes a lesson or notes item named {@code perk} teaches. */
    public static List<ResourceLocation> recipesFor(String perk) {
        List<ResourceLocation> out = new ArrayList<>();
        for (Map.Entry<ResourceLocation, PillDefinition> e : PillRegistry.recipes()) {
            if (perk.equals(e.getValue().recipe().get().perk())) {
                out.add(e.getKey());
            }
        }
        return out;
    }

    /** After a pill went down ({@code PillEffects.take}): the hiss and veins, the tech mark, the overdrive's roll. */
    public static void onTaken(Player player, ShinobiData data, ResourceLocation id, Grade grade) {
        if (!isDrug(id)) {
            return;
        }
        ScienceData.usedTech(player, "drug");
        ScienceData.add(player, "Drugs", 1);
        PillDefinition def = PillRegistry.pill(id);
        int color = def == null ? 0x7FE0FF : def.rgb();
        Vec3 chest = player.position().add(0, player.getBbHeight() * 0.6, 0);
        // Coloured veins: thin lines of light running out from the arm, then a pulse.
        for (int i = 0; i < 6; i++) {
            double a = player.getRandom().nextDouble() * Math.PI * 2;
            Vec3 to = chest.add(Math.cos(a) * 0.45, (player.getRandom().nextDouble() - 0.5) * 1.1, Math.sin(a) * 0.45);
            Vfx.line(player.level(), chest, to, new Vfx.Palette(0xFFFFFF, color, 0x101018), 0.06f);
        }
        Vfx.burst(player.level(), Vfx.glow(color, 0x101018, 0.25f, 0.02f, 14), chest, 10, 0.3, 0.02);
        player.level().playSound(null, player.blockPosition(), SoundEvents.BREWING_STAND_BREW, SoundSource.PLAYERS, 0.5f, 1.8f);
        player.level().playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.35f, 1.9f);
        if (id.equals(OVERDRIVE)) {
            rollHarm(player, data, grade, player.getRandom());
        }
    }

    /** The overdrive's roll: maybe a stat point gone for good. Returns the stat key it took, or null. */
    public static String rollHarm(Player player, ShinobiData data, Grade grade, RandomSource random) {
        if (random.nextFloat() >= harmChance(grade)) {
            return null;
        }
        return harm(player, data, random);
    }

    /** Takes {@link #HARM_POINTS} from a random stat that has them to spare. Returns its key, or null. */
    public static String harm(Player player, ShinobiData data, RandomSource random) {
        List<Runnable> cuts = new ArrayList<>();
        List<String> keys = new ArrayList<>();
        for (TrainingSystem.Stat stat : TrainingSystem.Stat.values()) {
            float v = TrainingSystem.stat(data, stat);
            if (v >= ShinobiData.DEFAULT_STAT + HARM_POINTS) {
                keys.add(stat.key());
                cuts.add(() -> TrainingSystem.setStat(data, stat, v - HARM_POINTS));
            }
        }
        for (Supplementary.Stat stat : Supplementary.Stat.values()) {
            float v = Supplementary.stat(data, stat);
            if (v >= ShinobiData.DEFAULT_STAT + HARM_POINTS) {
                keys.add(stat.key());
                cuts.add(() -> Supplementary.setStat(data, stat, v - HARM_POINTS));
            }
        }
        if (keys.isEmpty()) {
            return null;
        }
        int pick = random.nextInt(keys.size());
        cuts.get(pick).run();
        data.markDirty();
        String key = keys.get(pick);
        player.sendSystemMessage(Component.translatable("drug.noirm.overdrive.harm",
                Component.translatable("stat.noirm." + key.toLowerCase(Locale.ROOT))).withStyle(ChatFormatting.DARK_RED));
        player.level().playSound(null, player.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1f, 0.7f);
        ScienceData.add(player, "OverdriveHarm", 1);
        return key;
    }
}
