package com.noirm.science;

import com.noirm.clan.ClanIdentity;
import com.noirm.clan.Nature;
import com.noirm.dna.DnaData;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.training.Supplementary;
import com.noirm.training.TrainingSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The potential scan (docs/WAVE_SCIENCE.md): the body scanner reads your genes. It shows what you were born good at
 * (the growth rate of every stat, from clan, talents and genes, with a potential grade), your natures in numbers, your
 * blood (clans, a dormant kekkei genkai), your birth (a secret birth is revealed here, with its maker and kill switch)
 * and what has been done to your body (implants, Hashirama cells, genetic load, prosthetics, the curse mark, a Kāma, a
 * tailed beast).
 */
public final class PotentialScan {
    /** Sections of the scan, in order. */
    public static final String BORN = "born", NATURES = "natures", BLOOD = "blood", BIRTH = "birth", BODY = "body";

    /** One line of the scan. */
    public record Line(String section, Component text, int color) {}

    /** The whole scan: one growth rate per stat (in {@link ChakraGauge#STATS} order), the grade, the lines. */
    public record Result(float[] growth, String grade, List<Line> lines) {}

    private PotentialScan() {}

    /** The potential grade for an average growth rate. */
    public static String grade(float average) {
        if (average >= 1.4f) {
            return "S";
        }
        if (average >= 1.2f) {
            return "A";
        }
        if (average >= 1.05f) {
            return "B";
        }
        if (average >= 0.95f) {
            return "C";
        }
        return "D";
    }

    /** Scans {@code player} (a secret birth is revealed if {@code reveal}). */
    public static Result scan(Player player, boolean reveal) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        List<Line> lines = new ArrayList<>();
        float[] growth = new float[ChakraGauge.STATS.length];
        if (data == null) {
            return new Result(growth, "?", lines);
        }
        // Born strengths.
        float sum = 0f;
        int i = 0;
        for (TrainingSystem.Stat stat : TrainingSystem.Stat.values()) {
            growth[i++] = com.noirm.traits.Perks.statXpMultiplier(data, stat);
        }
        for (Supplementary.Stat stat : Supplementary.Stat.values()) {
            growth[i++] = com.noirm.traits.Perks.statXpMultiplier(data, stat.key().toLowerCase(Locale.ROOT), Supplementary.stat(data, stat));
        }
        float best = 0f, worst = 99f;
        int bestAt = 0, worstAt = 0;
        for (int k = 0; k < growth.length; k++) {
            sum += growth[k];
            if (growth[k] > best) {
                best = growth[k];
                bestAt = k;
            }
            if (growth[k] < worst) {
                worst = growth[k];
                worstAt = k;
            }
        }
        String grade = grade(sum / growth.length);
        lines.add(new Line(BORN, Component.translatable("scan.noirm.grade", grade), 0xFFD870));
        if (best > 1.001f) {
            lines.add(new Line(BORN, Component.translatable("scan.noirm.best", stat(bestAt), pct(best)), 0x7DFFB0));
        }
        if (worst < 0.999f) {
            lines.add(new Line(BORN, Component.translatable("scan.noirm.worst", stat(worstAt), pct(worst)), 0xFF8A8A));
        }
        if (reveal) {
            com.noirm.gifts.Gifts.revealAll(player, data, "scan"); // the scan finds hidden gifts (wave 3)
        }
        for (String id : data.talents().talents()) {
            if (data.talents().isSleeping(id)) { // a late bloomer's gift: the scan sees something, not what
                lines.add(new Line(BORN, Component.translatable("scan.noirm.sleeping"), 0xC8B070));
                continue;
            }
            if (data.talents().isHidden(id)) {
                lines.add(new Line(BORN, Component.translatable("scan.noirm.talent", com.noirm.gifts.Gifts.view(data.talents(), id).name()), 0x9A9AA8));
                continue;
            }
            com.noirm.traits.Talent t = com.noirm.traits.Talents.get(id);
            int color = t == null ? 0xC8D8E8 : t.kind().color();
            lines.add(new Line(BORN, Component.translatable("scan.noirm.talent", Component.translatable(com.noirm.traits.Talent.translationKey(id))), color & 0xFFFFFF));
        }
        // Natures.
        ClanIdentity identity = data.identity();
        Map<Nature, Float> natures = identity.natures();
        if (natures.isEmpty()) {
            lines.add(new Line(NATURES, Component.translatable("scan.noirm.no_nature"), 0x8899AA));
        }
        for (Map.Entry<Nature, Float> e : natures.entrySet()) {
            lines.add(new Line(NATURES, Component.translatable("scan.noirm.nature", Component.translatable("nature.noirm." + e.getKey().getSerializedName()),
                    String.format(Locale.ROOT, "%.0f", e.getValue() * 100)), com.noirm.vfx.Vfx.palette(e.getKey()).mid()));
        }
        // Blood.
        if (identity.isAssigned()) {
            lines.add(new Line(BLOOD, Component.translatable(identity.isPure() ? "scan.noirm.blood_pure" : "scan.noirm.blood_two",
                    identity.clanName(), identity.secondClanName()), 0xE8C8FF));
            if (!identity.kekkeiGenkai().isEmpty()) {
                lines.add(new Line(BLOOD, Component.translatable("scan.noirm.kekkei",
                        Component.translatable("kekkei.noirm." + identity.kekkeiGenkai())), 0xFFB070));
            }
            if (identity.hasDormant() && !identity.dormantAwakened()) {
                lines.add(new Line(BLOOD, Component.translatable("scan.noirm.dormant", identity.lineage().dormantPerks().size()), 0xFF6AD5));
            } else if (identity.dormantAwakened()) {
                lines.add(new Line(BLOOD, Component.translatable("scan.noirm.dormant_awake"), 0xFF9AE5));
            }
        }
        // Birth.
        DnaData dna = data.dna();
        String birth = com.noirm.dna.Births.orVillage(dna.birth());
        boolean wasSecret = dna.birthSecret();
        if (wasSecret && reveal) {
            com.noirm.dna.Births.reveal(player, data, "scan");
        }
        lines.add(new Line(BIRTH, Component.translatable(wasSecret && reveal ? "scan.noirm.birth_revealed" : "scan.noirm.birth",
                Component.translatable("birth.noirm." + birth)), wasSecret ? 0xFF6AD5 : 0xC8D8E8));
        String maker = com.noirm.dna.Births.maker(dna);
        if (!maker.isEmpty()) {
            lines.add(new Line(BIRTH, Component.translatable("scan.noirm.maker", Component.translatable("birth.noirm.maker." + maker)), 0xFFB070));
        }
        if (dna.killSwitch() && !dna.killSwitchUsed()) {
            lines.add(new Line(BIRTH, Component.translatable("scan.noirm.kill_switch"), 0xFF4040));
        }
        if (!dna.mutation().isEmpty()) {
            lines.add(new Line(BIRTH, Component.translatable("scan.noirm.mutation", dna.mutation()), 0xB0FFB0));
        }
        // Body.
        for (DnaData.Implant implant : dna.implants()) {
            lines.add(new Line(BODY, Component.translatable(implant.clean() ? "scan.noirm.implant_clean" : "scan.noirm.implant_rough",
                    implant.clan(), Math.round(implant.purity() * 100), Math.round(implant.expression() * 100)), implant.clean() ? 0x7DFFB0 : 0xFFB070));
        }
        if (dna.hasCells()) {
            lines.add(new Line(BODY, Component.translatable("scan.noirm.cells", Math.round(dna.takeover())), 0x9ADC6A));
        }
        float load = com.noirm.dna.Genome.load(data);
        if (load > 0f) {
            lines.add(new Line(BODY, Component.translatable("scan.noirm.load", String.format(Locale.ROOT, "%.1f", load)), load >= 3f ? 0xFF8A8A : 0xC8D8E8));
        }
        if (com.noirm.prosthetic.Prosthetics.worn(data) || dna.prosthetics().any()) {
            lines.add(new Line(BODY, Component.translatable("scan.noirm.prosthetic"), 0xA8C8E8));
        }
        if (com.noirm.orochimaru.CurseMark.marked(player)) {
            lines.add(new Line(BODY, Component.translatable("scan.noirm.curse_mark"), 0xB070FF));
        }
        if (dna.kama() > 0f) {
            lines.add(new Line(BODY, Component.translatable("scan.noirm.kama", Math.round(dna.kama())), 0xF0F0F0));
        }
        if (data.biju().tails() > 0) {
            lines.add(new Line(BODY, Component.translatable("scan.noirm.beast", com.noirm.biju.BijuSystem.beastName(data.biju().tails())), 0xFF7A3A));
        }
        if (lines.stream().noneMatch(l -> BODY.equals(l.section()))) {
            lines.add(new Line(BODY, Component.translatable("scan.noirm.body_clean"), 0x7DFFB0));
        }
        return new Result(growth, grade, lines);
    }

    private static Component stat(int index) {
        return Component.translatable("stat.noirm." + ChakraGauge.STATS[index].toLowerCase(Locale.ROOT));
    }

    private static String pct(float multiplier) {
        int p = Math.round((multiplier - 1f) * 100);
        return (p >= 0 ? "+" : "") + p + "%";
    }

    /** Runs the scan for {@code player}: the screen, a sound, and a reveal. */
    public static void use(ServerPlayer player) {
        Result result = scan(player, true);
        SciencePackets.sendScan(player, result);
        ScienceData.usedTech(player, "scan");
        player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 0.9f, 1.7f);
    }

    /** The scan as chat lines (the command). */
    public static List<Component> lines(Result r) {
        List<Component> out = new ArrayList<>();
        out.add(Component.translatable("scan.noirm.chat.head", r.grade()).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
        String section = "";
        for (Line line : r.lines()) {
            if (!line.section().equals(section)) {
                section = line.section();
                out.add(Component.translatable("scan.noirm.section." + section).withStyle(ChatFormatting.DARK_AQUA));
            }
            out.add(Component.literal("  ").append(line.text().copy().withStyle(s -> s.withColor(line.color()))));
        }
        return out;
    }
}
