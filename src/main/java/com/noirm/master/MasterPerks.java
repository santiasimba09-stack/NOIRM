package com.noirm.master;

import com.noirm.clan.Nature;
import com.noirm.medical.EyeSurgery;
import com.noirm.medical.MedicalItems;
import com.noirm.nature.NatureDrills;
import com.noirm.nature.NatureTraining;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Set;

/**
 * What masters teach besides jutsu: <b>perks</b> (lasting skills, learned once) and <b>services</b>
 * (something the master does for you, each time you ask and pay). A lesson names one with
 * {@code "perk"} or {@code "service"} in its master's JSON.
 *
 * <table>
 *   <tr><th>Perk / service</th><th>Who</th><th>What it does</th></tr>
 *   <tr><td>{@value #SWIFT_SEALS}</td><td>the ninjutsu master</td><td>hand seals take {@link #SWIFT_SEAL_FACTOR} of the time</td></tr>
 *   <tr><td>{@value #CHAKRA_EFFICIENCY}</td><td>the ninjutsu master</td><td>jutsu cost less: {@link #EFFICIENCY_PER_CTL} per point of
 *       chakra control (CTL), at most {@link #EFFICIENCY_MAX}</td></tr>
 *   <tr><td>{@value #NATURE_INSIGHT}</td><td>the ninjutsu master</td><td>puts {@link #INSIGHT_BOOST} of a nature drill behind you
 *       (your active drill, or your first hidden nature; never the last bit)</td></tr>
 *   <tr><td>{@value #POISON_LORE}</td><td>the medical ninja</td><td>poisons last half as long and hit one level weaker; your
 *       antidotes work (anyone else's come out botched); two antidotes to start</td></tr>
 *   <tr><td>{@value #EYE_TRANSPLANT} (service)</td><td>the medical ninja</td><td>a safe eye transplant ({@link EyeSurgery})</td></tr>
 *   <tr><td>{@code pill_lore}, {@code high_grade_pills}</td><td>the medical ninja</td><td>pill recipes and pharmacology
 *       ({@code pills.PillLore})</td></tr>
 *   <tr><td>{@code pill_supply} (service)</td><td>the medical ninja</td><td>a few soldier and blood pills</td></tr>
 *   <tr><td>{@code fit_veteran_arm} (service)</td><td>the medical ninja</td><td>a veteran's prosthetic arm (needs a lost arm and
 *       scientific parts, {@code prosthetic.Prosthetics})</td></tr>
 *   <tr><td>{@code fit_combat_arm}, {@code fit_scientific_arm}, {@code repair_prosthetic} (services)</td><td>Amado</td><td>the
 *       stronger arms, and a full repair</td></tr>
 *   <tr><td>{@code drug_lore}</td><td>Amado</td><td>the training drugs' recipes ({@code science.Drugs})</td></tr>
 *   <tr><td>{@code water_stream_stone}, {@code water_stream_rock_smash}, {@code water_stream_ultimate}</td><td>Silver
 *       Fang</td><td>Stone in the Stream, Rock Smash and the Rock Smashing Fist ({@code combat.WaterStreamStyle})</td></tr>
 *   <tr><td>{@code void_fist_hard_point}, {@code void_fist_legs_only}, {@code void_fist_earth_splitter}</td><td>Suiryu</td>
 *       <td>Hard Point, Legs Only and Earth Splitter ({@code combat.VoidFistStyle})</td></tr>
 *   <tr><td>{@code silent_killing_smoke_palm}, {@code _wire_trip}, {@code _collar_throw}, {@code _eight_points}</td>
 *       <td>Zabuza; a Mist swordsman (all but the last)</td><td>three moves and the ultimate ({@code combat.SilentKillingStyle})</td></tr>
 * </table>
 */
public final class MasterPerks {
    public static final String SWIFT_SEALS = "swift_seals";
    public static final String CHAKRA_EFFICIENCY = "chakra_efficiency";
    public static final String NATURE_INSIGHT = "nature_insight";
    public static final String POISON_LORE = "poison_lore";
    public static final String EYE_TRANSPLANT = "eye_transplant";
    /** The medic's pill-making lessons and her pill supply ({@code pills.PillLore}). */
    public static final String PILL_LORE = com.noirm.pills.PillLore.PILL_LORE;
    public static final String HIGH_GRADE_PILLS = com.noirm.pills.PillLore.HIGH_GRADE_PILLS;
    public static final String PILL_SUPPLY = com.noirm.pills.PillLore.PILL_SUPPLY;

    /** Kakashi: copy with a two-tomoe Sharingan (not only three). */
    public static final String COPY_MASTERY = "copy_mastery";
    /** Kakashi: your crew and you hit harder on what the other just hit ({@link #TEAM_WINDOW} ticks). */
    public static final String TEAM_TACTICS = "team_tactics";
    /** Kakashi's eye lessons: an open Sharingan drains less; and one eye that isn't yours obeys you (docs/WAVE_BOTH_EYES.md). */
    public static final String STEADY_EYE = "steady_eye", BORROWED_LIGHT = "borrowed_light";
    public static final float STEADY_DRAIN = 0.7f, BORROWED_DRAIN = 0.5f, BORROWED_STRAIN = 0.75f;
    public static final float TEAM_ALLY_BONUS = 1.25f, TEAM_OWN_BONUS = 1.15f;
    public static final int TEAM_WINDOW = 60;
    /** Amado (docs/WAVE_SCIENCE.md): the training drugs' recipes. */
    public static final String DRUG_LORE = com.noirm.science.Drugs.DRUG_LORE;
    private static final Set<String> PERKS = Set.of(ChakraStrength.PERK, SWIFT_SEALS, CHAKRA_EFFICIENCY, NATURE_INSIGHT, POISON_LORE, PILL_LORE, HIGH_GRADE_PILLS,
            COPY_MASTERY, TEAM_TACTICS, STEADY_EYE, BORROWED_LIGHT, DRUG_LORE, com.noirm.mind.MindWays.MIND_WAY, com.noirm.mind.MindWays.MIND_OVER_ILLUSION,
            com.noirm.mind.MindWays.BEAST_RHYTHM, com.noirm.combat.WaterStreamStyle.PERK_STONE,
            com.noirm.combat.WaterStreamStyle.PERK_ROCK_SMASH, com.noirm.combat.WaterStreamStyle.PERK_ULTIMATE,
            com.noirm.combat.VoidFistStyle.PERK_HARD_POINT, com.noirm.combat.VoidFistStyle.PERK_LEGS_ONLY,
            com.noirm.combat.VoidFistStyle.PERK_EARTH_SPLITTER, com.noirm.combat.SilentKillingStyle.PERK_SMOKE,
            com.noirm.combat.SilentKillingStyle.PERK_WIRE, com.noirm.combat.SilentKillingStyle.PERK_THROW,
            com.noirm.combat.SilentKillingStyle.PERK_EIGHT_POINTS);
    /** Amado (docs/WAVE_GENETICS.md G2): the engineered body, and taking a maker's kill switch out. */
    public static final String ENGINEERED_SURGERY = "engineered_surgery", REMOVE_KILL_SWITCH = "remove_kill_switch";
    /** Prosthetic arms (G2 part 2): fitting one of each kind, and a full repair. */
    public static final String FIT_VETERAN_ARM = "fit_veteran_arm", FIT_COMBAT_ARM = "fit_combat_arm",
            FIT_SCIENTIFIC_ARM = "fit_scientific_arm", REPAIR_PROSTHETIC = "repair_prosthetic";
    /** Every master (wave 5, trait growth): raise one of your gifts of their families a tier ({@code gifts.GiftGrowth}). */
    public static final String RAISE_GIFT = "raise_gift";
    private static final Set<String> SERVICES = Set.of(EYE_TRANSPLANT, PILL_SUPPLY, ENGINEERED_SURGERY, REMOVE_KILL_SWITCH,
            FIT_VETERAN_ARM, FIT_COMBAT_ARM, FIT_SCIENTIFIC_ARM, REPAIR_PROSTHETIC, com.noirm.mind.MindWays.MIND_SEAL, RAISE_GIFT);

    /** The arm a fitting service gives (null if it isn't one). */
    static com.noirm.prosthetic.Prosthetics.Kind armOf(String service) {
        return switch (service) {
            case FIT_VETERAN_ARM -> com.noirm.prosthetic.Prosthetics.Kind.VETERAN;
            case FIT_COMBAT_ARM -> com.noirm.prosthetic.Prosthetics.Kind.COMBAT;
            case FIT_SCIENTIFIC_ARM -> com.noirm.prosthetic.Prosthetics.Kind.SCIENTIFIC;
            default -> null;
        };
    }

    // ---------------------------------------------------------------- tuning
    /** Swift Seals: the seal phase takes this share of its time. */
    public static final float SWIFT_SEAL_FACTOR = 0.6f;
    /** Chakra Efficiency: this much cheaper per point of CTL... */
    public static final float EFFICIENCY_PER_CTL = 0.008f;
    /** ...up to this (reached at CTL 31). */
    public static final float EFFICIENCY_MAX = 0.25f;
    /** Nature Insight: this share of a drill. */
    public static final float INSIGHT_BOOST = 0.5f;
    /** Poison Lore: antidotes you're handed when you learn it. */
    public static final int LORE_ANTIDOTES = 2;

    private MasterPerks() {}

    /** Whether the lesson's perk or service is one we know how to give. */
    public static boolean known(MasterDefinition.Lesson lesson) {
        if (lesson.teachesStyle()) {
            return com.noirm.combat.CombatData.style(lesson.style()) != null; // a style lesson (combat.StyleSystem)
        }
        return lesson.isService() ? SERVICES.contains(lesson.service()) : PERKS.contains(lesson.perk());
    }

    /** Whether {@code data}'s owner learned {@code perk} from any master. */
    public static boolean has(ShinobiData data, String perk) {
        if (data == null) {
            return false;
        }
        for (var entry : MasterData.all().entrySet()) {
            for (MasterDefinition.Lesson lesson : entry.getValue().lessons()) {
                if (perk.equals(lesson.perk()) && data.masters().learned(entry.getKey().toString(), lesson.id())) {
                    return true;
                }
            }
        }
        return false;
    }

    public static boolean has(LivingEntity entity, String perk) {
        return entity instanceof Player player && has(ShinobiCapability.get(player).orElse(null), perk);
    }

    // ---------------------------------------------------------------- effects (one hook each)

    /** The seal phase for {@code caster} ({@code ticks} without Swift Seals; called from {@code JutsuCaster}). */
    public static int sealTicks(LivingEntity caster, int ticks) {
        if (ticks <= 0 || !has(caster, SWIFT_SEALS)) {
            return ticks;
        }
        return Math.max(1, Math.round(ticks * SWIFT_SEAL_FACTOR));
    }

    /** The chakra-cost multiplier from Chakra Efficiency (1 without it; called from {@code JutsuCaster.cost}). */
    public static float costMultiplier(ShinobiData data) {
        return has(data, CHAKRA_EFFICIENCY) ? efficiency(data.getControl()) : 1f;
    }

    public static float efficiency(float control) {
        return 1f - Mth.clamp(control * EFFICIENCY_PER_CTL, 0f, EFFICIENCY_MAX);
    }

    // ---------------------------------------------------------------- lessons

    /** Why a perk can't be learned yet, beyond the usual requirements (null if it can). */
    public static Component blocker(ShinobiData data, MasterDefinition.Lesson lesson) {
        if (NATURE_INSIGHT.equals(lesson.perk()) && insightTarget(data) == null) {
            return Component.translatable("screen.noirm.master.why.insight");
        }
        return null;
    }

    /** Why a service can't be done now (null if it can). */
    public static Component serviceBlocker(Player player, ShinobiData data, MasterDefinition.Lesson lesson) {
        return serviceBlocker(player, data, null, lesson);
    }

    /** As the other {@code serviceBlocker}, for the master {@code masterId} (null: unknown). */
    public static Component serviceBlocker(Player player, ShinobiData data, net.minecraft.resources.ResourceLocation masterId,
                                           MasterDefinition.Lesson lesson) {
        if (RAISE_GIFT.equals(lesson.service())) {
            return masterId != null && com.noirm.gifts.GiftGrowth.masterPick(data, masterId.getPath()) != null ? null
                    : Component.translatable("screen.noirm.master.why.no_gift");
        }
        if (EYE_TRANSPLANT.equals(lesson.service())) {
            return EyeSurgery.blocker(player, data);
        }
        if (ENGINEERED_SURGERY.equals(lesson.service()) && com.noirm.dna.Births.body(data, com.noirm.dna.Engineered.KIND)) {
            return Component.translatable("screen.noirm.master.why.engineered");
        }
        if (REMOVE_KILL_SWITCH.equals(lesson.service()) && !data.dna().killSwitch()) {
            return Component.translatable("screen.noirm.master.why.no_kill_switch");
        }
        if (armOf(lesson.service()) != null) {
            return com.noirm.prosthetic.Prosthetics.fitBlocker(player, data, armOf(lesson.service()));
        }
        if (REPAIR_PROSTHETIC.equals(lesson.service()) && !com.noirm.prosthetic.Prosthetics.worn(data)) {
            return Component.translatable("screen.noirm.master.why.arm_whole");
        }
        if (com.noirm.mind.MindWays.MIND_SEAL.equals(lesson.service()) && com.noirm.mind.MindData.flag(player, com.noirm.mind.MindData.SEAL)) {
            return Component.translatable("screen.noirm.master.why.mind_sealed");
        }
        return null;
    }

    /** Performs a service. Returns whether it was done (it's paid for only then). */
    public static boolean perform(Player player, ShinobiData data, MasterDefinition master, MasterDefinition.Lesson lesson) {
        return perform(player, data, null, master, lesson);
    }

    /** Performs a service for the master {@code masterId} (null: unknown; "Raise a gift" needs it). */
    public static boolean perform(Player player, ShinobiData data, net.minecraft.resources.ResourceLocation masterId, MasterDefinition master,
                                  MasterDefinition.Lesson lesson) {
        if (RAISE_GIFT.equals(lesson.service())) {
            return masterId != null && com.noirm.gifts.GiftGrowth.masterRaise(player, data, masterId.getPath(), Component.translatable(master.name()));
        }
        if (EYE_TRANSPLANT.equals(lesson.service())) {
            return EyeSurgery.byMedic(player, data, Component.translatable(master.name()));
        }
        if (PILL_SUPPLY.equals(lesson.service())) {
            return com.noirm.pills.PillLore.supply(player);
        }
        if (ENGINEERED_SURGERY.equals(lesson.service())) {
            return com.noirm.dna.Engineered.surgery(player, data, "amado");
        }
        if (armOf(lesson.service()) != null) {
            return com.noirm.prosthetic.Prosthetics.fitByScientist(player, data, armOf(lesson.service()));
        }
        if (REPAIR_PROSTHETIC.equals(lesson.service())) {
            return com.noirm.prosthetic.Prosthetics.repair(player, data, 100f);
        }
        if (com.noirm.mind.MindWays.MIND_SEAL.equals(lesson.service())) {
            com.noirm.mind.MindData.setFlag(player, com.noirm.mind.MindData.SEAL, true);
            player.sendSystemMessage(Component.translatable("message.noirm.mind.sealed").withStyle(net.minecraft.ChatFormatting.DARK_AQUA));
            return true;
        }
        if (REMOVE_KILL_SWITCH.equals(lesson.service())) {
            boolean done = com.noirm.dna.Births.removeKillSwitch(data);
            if (done) {
                player.sendSystemMessage(Component.translatable("message.noirm.amado.kill_switch_out").withStyle(net.minecraft.ChatFormatting.AQUA));
            }
            return done;
        }
        return false;
    }

    /** A perk was just learned: what happens at once. */
    public static void granted(Player player, ShinobiData data, MasterDefinition.Lesson lesson) {
        switch (lesson.perk()) {
            case NATURE_INSIGHT -> {
                Nature nature = insightTarget(data);
                if (nature != null) {
                    NatureTraining t = data.natureTraining();
                    float needed = NatureDrills.secondsNeeded(nature);
                    t.setActive(nature);
                    t.setProgress(nature, Math.min(needed * NatureDrills.SCROLL_CAP, t.progress(nature) + needed * INSIGHT_BOOST));
                    t.markDirty();
                    player.sendSystemMessage(Component.translatable("message.noirm.perk.insight",
                            Component.translatable(nature.translationKey()), Math.round(NatureDrills.share(data, nature) * 100))
                            .withStyle(ChatFormatting.AQUA));
                }
            }
            case POISON_LORE -> {
                ItemStack antidotes = new ItemStack(MedicalItems.ANTIDOTE.get(), LORE_ANTIDOTES);
                if (!player.getInventory().add(antidotes)) {
                    player.drop(antidotes, false);
                }
            }
            case PILL_LORE, HIGH_GRADE_PILLS -> com.noirm.pills.PillLore.granted(player, data, lesson.perk());
            default -> { }
        }
        player.sendSystemMessage(Component.translatable("perk.noirm." + lesson.perk() + ".got").withStyle(ChatFormatting.GRAY));
    }

    /**
     * The drill Nature Insight would speed up: the active drill (if you lack its nature), else the
     * first hidden nature you lack (once the chakra paper showed it). Null if there's nothing to
     * study, or it's as far as a teacher can take it.
     */
    public static Nature insightTarget(ShinobiData data) {
        NatureTraining t = data.natureTraining();
        Nature active = t.active();
        if (usable(data, active)) {
            return active;
        }
        if (t.revealed()) {
            for (Nature n : t.hidden()) {
                if (usable(data, n)) {
                    return n;
                }
            }
        }
        return null;
    }

    private static boolean usable(ShinobiData data, Nature nature) {
        return nature != null && data.identity().affinity(nature) <= 0f
                && data.natureTraining().progress(nature) < NatureDrills.secondsNeeded(nature) * NatureDrills.SCROLL_CAP;
    }

    /** The masters (ids) that offer a service (the medic for eye transplants). */
    public static boolean offers(MasterDefinition def, String service) {
        return def != null && def.lessons().stream().anyMatch(l -> service.equals(l.service()));
    }
}
