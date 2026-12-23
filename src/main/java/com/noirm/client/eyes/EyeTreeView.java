package com.noirm.client.eyes;

import com.noirm.client.ClientPowers;
import com.noirm.client.MangekyoEffects;
import com.noirm.client.ui.Anim;
import com.noirm.client.ui.HoverTracker;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.client.ui.UiSounds;
import com.noirm.dojutsu.EyePackets;
import com.noirm.dojutsu.EyeSkill;
import com.noirm.sound.NoirmSounds;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The Sharingan's skill tree, drawn as the eye itself: your own pupil turns in the middle, the six paths are six parts of
 * the iris, the five stages five rings outwards. What you learn burns along the fibres that lead to it; what the eyes are
 * not ready for lies in the dark. Hold the mouse on a skill to take it.
 */
final class EyeTreeView {
    /** How long the button is held to learn, in milliseconds. */
    private static final float HOLD_MS = 650f;
    private static final int RED = 0xFFE0242A, EMBER = 0xFFFF7A4A, DIM = 0xFF5A1A1E, PRICE = 0xFFB040D0;
    /** One character for each skill, on its node. */
    private static final Map<EyeSkill, String> GLYPHS = new EnumMap<>(Map.ofEntries(
            Map.entry(EyeSkill.FAR_HANDS, "印"), Map.entry(EyeSkill.EARLY_WARNING, "危"), Map.entry(EyeSkill.CHAKRA_LEVEL, "量"),
            Map.entry(EyeSkill.OPENING, "隙"), Map.entry(EyeSkill.TRUTH, "真"), Map.entry(EyeSkill.AIM_LINES, "線"),
            Map.entry(EyeSkill.FAR_FUTURE, "遠"), Map.entry(EyeSkill.ALREADY_GONE, "避"), Map.entry(EyeSkill.GLIMPSE, "未"),
            Map.entry(EyeSkill.LONG_GLIMPSE, "来"), Map.entry(EyeSkill.STEADY_HANDS, "静"), Map.entry(EyeSkill.QUICK_STUDY, "速"),
            Map.entry(EyeSkill.TRUE_MIRROR, "鏡"), Map.entry(EyeSkill.SAME_SEALS, "同"), Map.entry(EyeSkill.BLOOD_SECRETS, "血"),
            Map.entry(EyeSkill.LONG_GAZE, "視"), Map.entry(EyeSkill.DEEP_GAZE, "深"), Map.entry(EyeSkill.SILVER_TONGUE, "言"),
            Map.entry(EyeSkill.SECOND_MIND, "双"), Map.entry(EyeSkill.PUPPETEER, "操"), Map.entry(EyeSkill.NO_ESCAPE, "縛"),
            Map.entry(EyeSkill.DREAM_IN_DREAM, "夢"), Map.entry(EyeSkill.LIGHT_FEET, "足"), Map.entry(EyeSkill.SHARP_TIMING, "刻"),
            Map.entry(EyeSkill.RED_TRAIL, "残"), Map.entry(EyeSkill.SPARE_BREATH, "息"), Map.entry(EyeSkill.SLOW_WORLD, "緩"),
            Map.entry(EyeSkill.DRY_EYES, "涙"), Map.entry(EyeSkill.FIRE_HANDS, "炎"), Map.entry(EyeSkill.GUARDIAN_BOND, "守"),
            Map.entry(EyeSkill.SECOND_LIGHT, "光"), Map.entry(EyeSkill.TWIN_GAZE, "対"), Map.entry(EyeSkill.BOUNDLESS, "無")));

    private final HoverTracker hover = new HoverTracker();
    private final Map<EyeSkill, Long> learnedAt = new EnumMap<>(EyeSkill.class);
    private final long born = Anim.now();
    private long seen = -1;
    private EyeSkill pointed, chosen, holding;
    private long heldSince;
    private float spin;
    private long last = Anim.now();
    private float cx, cy, r;

    private float angle(EyeSkill skill) {
        return -Mth.HALF_PI + skill.path().ordinal() * Mth.TWO_PI / 6 + skill.slot() * 0.40f;
    }

    private float radius(int ring) {
        return r * (0.355f + 0.137f * (ring - 1));
    }

    private static int tint(EyeSkill.Path path) {
        return path == EyeSkill.Path.PRICE ? PRICE : RED;
    }

    static Component name(EyeSkill skill) {
        return Component.translatable("eyetree.noirm." + skill.key());
    }

    private static boolean ready(EyePackets.Growth now, EyeSkill skill) {
        return !now.has(skill) && skill.ring() <= now.ceiling() && (skill.after().isEmpty() || skill.after().stream().anyMatch(now::has));
    }

    // ---------------------------------------------------------------- drawing

    void render(GuiGraphics g, Font font, int x, int y, int w, int h, int mx, int my, EyePackets.Growth now) {
        long time = Anim.now();
        float dt = Math.min(100, time - last);
        last = time;
        notice(now, time);
        int cardW = Math.min(164, w - h);
        r = Math.min(h, w - cardW - 6) / 2f - 3;
        cx = x + (w - cardW) / 2f - 2;
        cy = y + h / 2f;
        float open = Anim.easeOutCubic(Anim.clamp01((time - born) / 700f));
        point(mx, my);
        iris(g, now, time, open);
        List<IrisArt.Strand> strands = new ArrayList<>();
        for (EyeSkill skill : EyeSkill.values()) {
            links(strands, now, skill, time);
        }
        IrisArt.strands(g, cx, cy, strands, open);
        spin += dt / 1000f * (holding != null ? 6f : 0.6f);
        pupil(g, now, open);
        for (EyeSkill.Path path : EyeSkill.Path.values()) {
            float a = -Mth.HALF_PI + path.ordinal() * Mth.TWO_PI / 6;
            boolean mine = pointed != null && pointed.path() == path;
            MangekyoWheel.glyph(g, font, path.kanji(), cx + Mth.cos(a) * r * 0.985f, cy + Mth.sin(a) * r * 0.985f, 1f,
                    mine ? 0xFFFFFFFF : Theme.mix(tint(path), 0xFFD8C8C0, 0.45f), open);
        }
        for (EyeSkill skill : EyeSkill.values()) {
            node(g, font, now, skill, time, open);
        }
        hold(now, time);
        card(g, font, x + w - cardW, y, cardW, h, now);
    }

    /** A skill that has just been learned (the server said so) flares. */
    private void notice(EyePackets.Growth now, long time) {
        if (seen >= 0 && now.skills() != seen) {
            for (EyeSkill skill : EyeSkill.values()) {
                if (now.has(skill) && (seen & skill.bit()) == 0) {
                    learnedAt.put(skill, time);
                    UiSounds.play(NoirmSounds.EYE_MANGEKYO, 0.6f);
                }
            }
        }
        seen = now.skills();
    }

    private void iris(GuiGraphics g, EyePackets.Growth now, long time, float open) {
        IrisArt.halo(g, cx, cy, r * 0.96f, r * 1.12f, 0xFF050102, 0x00050102, open);
        IrisArt.halo(g, cx, cy, 0, r, 0xFF2A0508, 0xFF0E0204, open);
        float t = (time % 1000000) / 1000f;
        List<IrisArt.Strand> fibres = new ArrayList<>();
        RandomSource random = RandomSource.create(77);
        int n = 210;
        for (int i = 0; i < n; i++) {
            float a = Mth.TWO_PI * i / n + (random.nextFloat() - 0.5f) * 0.04f;
            int path = Math.floorMod(Math.round((a + Mth.HALF_PI) / (Mth.TWO_PI / 6)), 6);
            float fed = share(now, EyeSkill.Path.values()[path]);
            float glow = 0.10f + 0.10f * random.nextFloat() + fed * (0.35f + 0.10f * Mth.sin(t * 1.3f + i * 0.21f));
            int tint = tint(EyeSkill.Path.values()[path]);
            float r0 = r * (0.24f + 0.05f * random.nextFloat()), r1 = r * (0.62f + 0.32f * random.nextFloat());
            fibres.add(new IrisArt.Strand(a, r0, a + (random.nextFloat() - 0.5f) * 0.10f, r1, r * 0.006f, Theme.alpha(Theme.mix(tint, EMBER, 0.4f * fed), glow),
                    Theme.alpha(tint, 0.02f)));
        }
        IrisArt.strands(g, cx, cy, fibres, open);
        for (int ring = 1; ring <= EyeSkill.RINGS; ring++) {
            float at = radius(ring);
            boolean lit = ring <= now.ceiling();
            IrisArt.halo(g, cx, cy, at - 0.35f, at + 0.35f, Theme.alpha(lit ? RED : 0xFF3A2226, lit ? 0.42f : 0.35f), Theme.alpha(lit ? RED : 0xFF3A2226, lit ? 0.42f : 0.35f), open);
        }
        if (now.ceiling() < EyeSkill.RINGS) { // the stages still to come lie in the dark
            float from = radius(now.ceiling()) + r * 0.066f;
            IrisArt.halo(g, cx, cy, from, r * 0.96f, 0x90000000, 0xB8000000, open);
        }
        IrisArt.halo(g, cx, cy, r * 0.935f, r * 1.03f, 0xFF120305, 0xFF080102, open);
        IrisArt.halo(g, cx, cy, r * 0.93f, r * 0.937f, Theme.alpha(RED, 0.8f), Theme.alpha(RED, 0.2f), open);
    }

    private static float share(EyePackets.Growth now, EyeSkill.Path path) {
        int all = 0, has = 0;
        for (EyeSkill skill : EyeSkill.values()) {
            if (skill.path() == path) {
                all++;
                has += now.has(skill) ? 1 : 0;
            }
        }
        return has / (float) all;
    }

    private void links(List<IrisArt.Strand> out, EyePackets.Growth now, EyeSkill skill, long time) {
        float a = angle(skill), to = radius(skill.ring());
        boolean has = now.has(skill), ready = ready(now, skill);
        int tint = tint(skill.path());
        float flare = flare(skill, time);
        if (skill.after().isEmpty()) {
            float centre = -Mth.HALF_PI + skill.path().ordinal() * Mth.TWO_PI / 6;
            link(out, centre + skill.slot() * 0.10f, r * 0.25f, a, to, has, ready, tint, flare);
        }
        for (EyeSkill before : skill.after()) {
            link(out, angle(before), radius(before.ring()), a, to, has && now.has(before), ready && now.has(before), tint, flare);
        }
    }

    private void link(List<IrisArt.Strand> out, float a0, float r0, float a1, float r1, boolean has, boolean ready, int tint, float flare) {
        int from = has ? Theme.mix(tint, EMBER, 0.6f) : ready ? Theme.alpha(EMBER, 0.55f) : Theme.alpha(DIM, 0.55f);
        int to = has ? tint : ready ? Theme.alpha(tint, 0.35f) : Theme.alpha(DIM, 0.35f);
        if (has) {
            out.add(new IrisArt.Strand(a0, r0, a1, r1, r * (0.030f + 0.05f * flare), Theme.alpha(tint, 0.22f + 0.5f * flare), Theme.alpha(tint, 0.16f + 0.5f * flare)));
        }
        out.add(new IrisArt.Strand(a0, r0, a1, r1, r * (has ? 0.012f : 0.007f), from, to));
    }

    private float flare(EyeSkill skill, long time) {
        Long at = learnedAt.get(skill);
        return at == null ? 0 : Math.max(0, 1 - (time - at) / 900f);
    }

    private void pupil(GuiGraphics g, EyePackets.Growth now, float open) {
        float size = r * 0.235f;
        IrisArt.halo(g, cx, cy, size * 0.9f, size * 1.25f, 0xFF050102, 0x00050102, open);
        var powers = ClientPowers.get();
        if (powers != null && powers.mangekyo()) {
            MangekyoEffects.drawPattern(g, cx, cy, Math.round(size * 2), powers.mangekyoPattern(), spin * 50, open);
        } else {
            IrisArt.sharingan(g, cx, cy, size, Math.max(1, now.stage()), spin, open);
        }
    }

    private void node(GuiGraphics g, Font font, EyePackets.Growth now, EyeSkill skill, long time, float open) {
        float a = angle(skill), at = radius(skill.ring()) * (0.6f + 0.4f * open);
        float x = cx + Mth.cos(a) * at, y = cy + Mth.sin(a) * at;
        boolean has = now.has(skill), ready = ready(now, skill), afford = ready && now.free() >= skill.cost();
        float hv = hover.get(skill.ordinal(), pointed == skill || chosen == skill);
        int tint = tint(skill.path());
        float size = nodeSize() * (1 + 0.16f * hv);
        float pulse = afford ? 0.5f + 0.5f * Mth.sin((time % 100000) / 240f + skill.ordinal()) : 0f;
        float flare = flare(skill, time);
        if (has || afford || hv > 0.02f || flare > 0) {
            float glow = Math.max(has ? 0.5f : 0.35f * pulse, Math.max(0.6f * hv, flare));
            IrisArt.halo(g, x, y, size, size * (1.9f + 2.6f * flare), Theme.alpha(has ? tint : EMBER, glow), (has ? tint : EMBER) & 0xFFFFFF, open);
        }
        int fill = has ? Theme.mix(tint, 0xFF1A0204, 0.25f) : ready ? 0xFF2A0C0E : 0xFF120608;
        IrisArt.halo(g, x, y, 0, size, has ? Theme.mix(fill, EMBER, 0.45f) : fill, fill, open);
        int edge = has ? EMBER : afford ? Theme.mix(RED, 0xFFFFD0A0, pulse) : ready ? 0xFF9A3A34 : 0xFF46262A;
        IrisArt.halo(g, x, y, size - 0.9f, size, edge, edge, open);
        if (holding == skill) {
            float f = Anim.clamp01((time - heldSince) / HOLD_MS);
            IrisArt.wedge(g, x, y, size + 1.2f, size + 3.2f, -Mth.HALF_PI, -Mth.HALF_PI + Mth.TWO_PI * f, 0xFFFFE0B0, EMBER, open);
        }
        MangekyoWheel.glyph(g, font, GLYPHS.getOrDefault(skill, "眼"), x + 0.5f, y + 0.5f, Math.max(0.5f, Math.round(size / 8f * 2) / 2f),
                has ? 0xFFFFF4E8 : ready ? 0xFFE8B8A8 : 0xFF7A5A5C, open);
    }

    private float nodeSize() {
        return Mth.clamp(r * 0.068f, 5.5f, 11f);
    }

    // ---------------------------------------------------------------- the card beside it

    private void card(GuiGraphics g, Font font, int x, int y, int w, int h, EyePackets.Growth now) {
        EyeSkill skill = pointed != null ? pointed : chosen;
        Ui.well(g, x, y, w, h);
        int tx = x + Theme.S4, tw = w - 2 * Theme.S4, ty = y + Theme.S4, bottom = y + h - Theme.S4;
        if (skill == null) {
            g.drawString(font, Component.translatable("screen.noirm.eyes.tree"), tx, ty, Theme.TEXT, false);
            ty = Ui.wrap(g, font, Component.translatable("screen.noirm.eyes.tree.how"), tx, ty + 14, tw, bottom - 64, Theme.TEXT_DIM) + 4;
            for (EyeSkill.Path path : EyeSkill.Path.values()) {
                if (ty > bottom - 10) {
                    break;
                }
                g.drawString(font, path.kanji(), tx, ty, tint(path), false);
                g.drawString(font, Ui.fit(font, Component.translatable("eyetree.noirm.path." + path.key()), tw - 16), tx + 14, ty, Theme.TEXT_DIM, false);
                ty += 12;
            }
            return;
        }
        int tint = tint(skill.path());
        boolean has = now.has(skill), ready = ready(now, skill);
        g.pose().pushPose();
        g.pose().translate(tx, ty, 0);
        g.pose().scale(2f, 2f, 1f);
        g.drawString(font, GLYPHS.getOrDefault(skill, "眼"), 0, 0, tint, false);
        g.pose().popPose();
        Ui.text(g, font, Component.translatable("eyetree.noirm.path." + skill.path().key()), tx + 24, ty, tw - 24, Theme.TEXT_FAINT);
        Ui.text(g, font, Component.translatable("screen.noirm.eyes.cost", skill.cost()), tx + 24, ty + 9, tw - 24, now.free() >= skill.cost() || has ? Theme.GOLD : Theme.TEXT_FAINT);
        ty = Ui.wrap(g, font, name(skill), tx, ty + 22, tw, ty + 44, Theme.TEXT) + 3;
        ty = Ui.wrap(g, font, Component.translatable("eyetree.noirm." + skill.key() + ".tip"), tx, ty, tw, bottom - 32, Theme.TEXT_DIM) + 4;
        Component state;
        int ink = Theme.TEXT_DIM;
        if (has) {
            state = Component.translatable("screen.noirm.eyes.learned");
            ink = EMBER;
        } else if (skill.ring() > now.ceiling()) {
            state = Component.translatable(skill.ring() == 5 ? "screen.noirm.eyes.needs_eternal" : skill.ring() == 4 ? "screen.noirm.eyes.needs_mangekyo"
                    : "screen.noirm.eyes.needs_tomoe", skill.ring());
            ink = Theme.AMBER;
        } else if (!ready) {
            var names = Component.empty();
            for (int i = 0; i < skill.after().size(); i++) {
                names.append(i > 0 ? Component.translatable("screen.noirm.eyes.or") : Component.empty()).append(name(skill.after().get(i)));
            }
            state = Component.translatable("screen.noirm.eyes.needs_skill", names);
            ink = Theme.AMBER;
        } else if (now.free() < skill.cost()) {
            state = Component.translatable("screen.noirm.eyes.needs_points", skill.cost() - now.free());
            ink = Theme.AMBER;
        } else {
            state = Component.translatable("screen.noirm.eyes.hold");
            ink = Theme.GOLD;
        }
        Ui.wrap(g, font, state, tx, Math.min(ty, bottom - 20), tw, bottom, ink);
    }

    // ---------------------------------------------------------------- the mouse

    private void point(double mx, double my) {
        EyeSkill was = pointed;
        pointed = null;
        double best = nodeSize() * 1.5;
        for (EyeSkill skill : EyeSkill.values()) {
            float a = angle(skill), at = radius(skill.ring());
            double d = Math.hypot(mx - cx - Mth.cos(a) * at, my - cy - Mth.sin(a) * at);
            if (d < best) {
                best = d;
                pointed = skill;
            }
        }
        if (pointed != null && pointed != was) {
            UiSounds.hover();
        }
    }

    private void hold(EyePackets.Growth now, long time) {
        if (holding == null) {
            return;
        }
        if (pointed != holding || now.has(holding)) {
            holding = null;
        } else if (time - heldSince >= HOLD_MS) {
            ClientGrowth.take(holding);
            holding = null;
        }
    }

    boolean press(double mx, double my) {
        point(mx, my);
        chosen = pointed;
        EyePackets.Growth now = ClientGrowth.now();
        if (pointed != null && ready(now, pointed) && now.free() >= pointed.cost()) {
            holding = pointed;
            heldSince = Anim.now();
            UiSounds.play(NoirmSounds.SHARINGAN, 0.35f);
        }
        return pointed != null;
    }

    void release() {
        holding = null;
    }
}
