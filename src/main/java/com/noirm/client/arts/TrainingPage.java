package com.noirm.client.arts;

import com.noirm.arts.ArtsData;
import com.noirm.arts.ArtsSync;
import com.noirm.arts.ChakraShape;
import com.noirm.arts.FusionTrial;
import com.noirm.arts.ShapeTraining;
import com.noirm.arts.SpiritPaths;
import com.noirm.clan.Nature;
import com.noirm.clan.NatureSystem;
import com.noirm.client.ArtsScreens;
import com.noirm.client.ClientNatureTraining;
import com.noirm.client.ClientShinobiData;
import com.noirm.client.ui.HoverTracker;
import com.noirm.client.ui.Skin;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.nature.NatureDrills;
import com.noirm.nature.NaturePackets;
import com.noirm.network.NoirmNetwork;
import com.noirm.network.PowerPackets;
import com.noirm.network.SyncShinobiDataPacket;
import com.noirm.workshop.WorkshopPackets;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** What you work on alone: fusions, nature drills, chakra shapes. You sit there doing it, in the chakra of what you work on. */
final class TrainingPage extends Page {
    /** One step of a drill: 0 later, 1 now, 2 done. */
    private record Step(Component label, int state) {}

    private record Action(Component label, Runnable run, boolean primary) {}

    private static final class Card {
        String key;
        int accent;
        Component title;
        String badge = "";
        final List<Step> steps = new ArrayList<>();
        float share = -1f;
        Component progress;
        final List<Component> tips = new ArrayList<>();
        Component next;
        final List<Action> actions = new ArrayList<>();
    }

    private int scroll, tall, glow = 0xFF6FC8FF;
    private boolean confirmAbandon;

    TrainingPage(ArtsScreen screen) {
        super(screen);
    }

    @Override
    void shown() {
        screen.stage.alone("meditate", new Vec3(0, 1.2, 0), 5.4f, 4);
        confirmAbandon = false;
    }

    private int left() {
        return Mth.clamp(width() * 46 / 100, 190, 330);
    }

    private int right() {
        return Mth.clamp(width() * 24 / 100, 104, 170);
    }

    @Override
    void before(PowerPackets.SyncPowers powers) {
        screen.stage.aside = (left() - right()) / (float) width();
        screen.stage.above = -0.05f;
    }

    @Override
    void tick() {
        screen.stage.aura(0.95, 0.45, glow);
    }

    @Override
    boolean scrolled(double mx, double my, double delta) {
        if (mx < left() + 10) {
            scroll -= (int) Math.signum(delta) * 20;
            return true;
        }
        return false;
    }

    private static void act(WorkshopPackets.Action what, String target, int value) {
        NoirmNetwork.sendToServer(new WorkshopPackets.Act(what, target, value));
    }

    @Override
    void draw(GuiGraphics g, PowerPackets.SyncPowers powers, int mouseX, int mouseY, float partial) {
        int h = height(), w = left(), x = 12, top = ArtsScreen.TOP + 8, bottom = h - 6;
        ArtsScreen.wash(g, 0, 0, w, h, 0xE00A0B11, 0xC80A0B11);
        ArtsScreen.wash(g, w, 0, w + 46, h, 0xC80A0B11, 0x000A0B11);
        List<Card> cards = cards(powers);
        glow = cards.isEmpty() ? 0xFF6FC8FF : cards.get(0).accent;
        int list = screen.title(g, Component.translatable("screen.noirm.arts.tab.training"), x, top, w - 20, Theme.SEAL);
        int inner = w - x - 6;
        tall = 0;
        for (Card c : cards) {
            tall += measure(c, inner) + 8;
        }
        scroll = Mth.clamp(scroll, 0, Math.max(0, tall - (bottom - list)));
        if (cards.isEmpty()) {
            Ui.wrap(g, font(), Component.translatable("screen.noirm.arts.training.none"), x, list + 2, inner, bottom, Theme.TEXT_DIM);
        }
        g.enableScissor(0, list, w + 10, bottom);
        int y = list - scroll;
        for (Card c : cards) {
            int ch = measure(c, inner);
            if (y + ch > list && y < bottom) {
                card(g, c, x, y, inner, list, bottom, mouseX, mouseY);
            }
            y += ch + 8;
        }
        g.disableScissor();
        begin(g, powers, mouseX, mouseY, width() - right(), top, right() - 10, bottom);
    }

    private void card(GuiGraphics g, Card c, int x, int y, int inner, int clipTop, int clipBottom, int mouseX, int mouseY) {
        int bw = c.badge.isEmpty() ? 0 : font().width(c.badge) + 6;
        g.drawString(font(), Ui.fit(font(), c.title, inner - bw), x, y, 0xFFFFFFFF, true);
        if (bw > 0) {
            g.drawString(font(), c.badge, x + inner - bw + 6, y, Theme.GOLD, true);
        }
        Skin.stroke(g, x - 2, y + 7, Math.min(inner, font().width(c.title) + 10), 5, c.accent, 0.9f);
        y += 15;
        int sx = x;
        for (Step step : c.steps) {
            int cw = Math.min(inner, font().width(step.label()) + 15);
            if (sx + cw > x + inner && sx > x) {
                sx = x;
                y += 11;
            }
            int color = step.state() == 2 ? Theme.GREEN : step.state() == 1 ? Theme.GOLD : 0xFF77736F;
            NaturePage.mark(g, sx, y, color, step.state() == 2);
            g.drawString(font(), Ui.fit(font(), step.label(), cw - 12), sx + 10, y, color, false);
            sx += cw;
        }
        y += c.steps.isEmpty() ? 0 : 13;
        if (c.share >= 0f) {
            Ui.bar(g, x, y, inner, 3, Math.min(1f, c.share), c.accent);
            y += 7;
        }
        if (c.progress != null) {
            y = lines(g, c.progress, x, y, inner, Theme.TEXT);
        }
        for (Component tip : c.tips) {
            y = lines(g, tip, x, y, inner, Theme.TEXT_DIM);
        }
        if (c.next != null) {
            y = lines(g, Component.translatable("screen.noirm.training.next").append(" ").append(c.next), x, y + 1, inner, 0xFF90C090);
        }
        int bx = x;
        y += 3;
        for (int i = 0; i < c.actions.size(); i++) {
            Action a = c.actions.get(i);
            int aw = Math.min(inner, font().width(a.label()) + 14);
            boolean seen = y >= clipTop && y + 14 <= clipBottom, over = seen && Ui.in(mouseX, mouseY, bx, y, aw, 14);
            Ui.button(g, font(), bx, y, aw, 14, a.label(), screen.hover.get(HoverTracker.key(7, c.key.hashCode(), i), over), true, a.primary() ? Theme.SEAL : c.accent, a.primary());
            if (seen) {
                screen.hit(bx, y, aw, 14, a.run(), null);
            }
            bx += aw + 5;
        }
    }

    private int measure(Card c, int inner) {
        int y = 15, sx = 0;
        for (Step step : c.steps) {
            int cw = Math.min(inner, font().width(step.label()) + 15);
            if (sx + cw > inner && sx > 0) {
                sx = 0;
                y += 11;
            }
            sx += cw;
        }
        y += (c.steps.isEmpty() ? 0 : 13) + (c.share >= 0f ? 7 : 0) + (c.progress == null ? 0 : count(c.progress, inner) * 9);
        for (Component tip : c.tips) {
            y += count(tip, inner) * 9;
        }
        if (c.next != null) {
            y += 1 + count(Component.translatable("screen.noirm.training.next").append(" ").append(c.next), inner) * 9;
        }
        return y + (c.actions.isEmpty() ? 0 : 18);
    }

    private int count(Component text, int w) {
        return font().split(FormattedText.composite(text), Math.max(10, w)).size();
    }

    private int lines(GuiGraphics g, Component text, int x, int y, int w, int color) {
        for (FormattedCharSequence line : font().split(FormattedText.composite(text), Math.max(10, w))) {
            g.drawString(font(), line, x, y, color, false);
            y += 9;
        }
        return y;
    }

    // ---------------------------------------------------------------- the cards

    private List<Card> cards(PowerPackets.SyncPowers powers) {
        List<Card> out = new ArrayList<>();
        ArtsSync arts = ArtsScreens.arts();
        SyncShinobiDataPacket stats = ClientShinobiData.get();
        Map<Nature, Integer> best = ArtsScreens.bestMastery(powers);
        if (arts.trialNature() >= 0 && arts.trialNature() < Nature.values().length) {
            out.add(trialCard(Nature.values()[arts.trialNature()], arts));
        }
        NaturePackets.Sync drills = ClientNatureTraining.get();
        for (Nature nature : NatureDrills.DRILLABLE) {
            if (ArtsScreens.owns(powers, nature)) {
                continue;
            }
            boolean active = drills.active() == nature.ordinal();
            if (active || ClientNatureTraining.share(nature) > 0f) {
                out.add(drillCard(nature, active, drills, stats));
            }
        }
        for (ChakraShape shape : ChakraShape.values()) {
            if (arts.stage(shape) > 0 || arts.share(shape) > 0f || arts.activeShape() == shape.ordinal()) {
                out.add(shapeCard(shape, arts, powers, best));
            }
        }
        return out;
    }

    private static MutableComponent natureName(Nature n) {
        return Component.translatable(n.translationKey()).withStyle(s -> s.withColor(n.color()));
    }

    private static int pct(float share) {
        return Math.round(Math.min(1f, share) * 100);
    }

    private Card trialCard(Nature nature, ArtsSync arts) {
        Card c = new Card();
        c.key = "trial";
        c.accent = 0xFF000000 | nature.color();
        c.title = Component.translatable("training.noirm.card.trial", natureName(nature));
        List<FusionTrial.Stage> stages = FusionTrial.stages(nature);
        int current = Math.min(stages.size() - 1, arts.trialStage());
        c.badge = pct(FusionView.done(arts)) + "%";
        for (int i = 0; i < stages.size(); i++) {
            c.steps.add(new Step(FusionView.name(stages.get(i)), i < current ? 2 : i == current ? 1 : 0));
        }
        c.share = FusionView.done(arts);
        c.progress = FusionView.waiting(arts);
        c.tips.add(Component.translatable("screen.noirm.fusion.rest_tip"));
        if (arts.trialSessions() > 0) {
            c.tips.add(Component.translatable("screen.noirm.fusion.quality", pct(arts.trialQuality()), pct(FusionTrial.FLAWLESS)));
        }
        c.next = Component.translatable("training.noirm.next.fused", natureName(nature));
        c.actions.add(new Action(Component.translatable("screen.noirm.arts.natures.go_on"), () -> FusionView.open(nature), true));
        c.actions.add(new Action(Component.translatable(confirmAbandon ? "training.noirm.action.abandon_sure" : "training.noirm.action.abandon"), () -> {
            if (confirmAbandon) {
                act(WorkshopPackets.Action.ABANDON_FUSION, "", -1);
            }
            confirmAbandon = !confirmAbandon;
        }, false));
        return c;
    }

    private Card drillCard(Nature nature, boolean active, NaturePackets.Sync drills, SyncShinobiDataPacket stats) {
        Card c = new Card();
        c.key = "drill:" + nature.getSerializedName();
        c.accent = 0xFF000000 | nature.color();
        c.title = Component.translatable("training.noirm.card.drill", natureName(nature));
        float share = ClientNatureTraining.share(nature);
        c.badge = pct(share) + "%";
        boolean moving = active && drills.pace() > 0f;
        String gate = gateText(nature, stats);
        if (gate != null) {
            c.steps.add(new Step(Component.translatable(gate, gateNeed(nature), Math.round(gateHave(nature, stats))), gateOk(nature, stats) ? 2 : 1));
        }
        c.steps.add(new Step(Component.translatable("training.noirm.drill.step.setting"), moving ? 2 : 1));
        c.steps.add(new Step(Component.translatable("training.noirm.drill.step.meditate"), moving ? 1 : 0));
        c.steps.add(new Step(Component.translatable("training.noirm.drill.step.learn", natureName(nature)), 0));
        c.share = share;
        c.progress = moving ? Component.translatable("training.noirm.progress.pace", pct(share), String.format(Locale.ROOT, "%.1f", drills.pace()))
                : Component.translatable("training.noirm.progress.moving", pct(share), Component.translatable("training.noirm.state.paused"));
        c.tips.add(Component.translatable("drill.noirm." + nature.getSerializedName()));
        if (ClientNatureTraining.isHidden(nature)) {
            c.tips.add(Component.translatable("training.noirm.drill.tip.hidden", Math.round(NatureDrills.HIDDEN_PACE)));
        }
        c.tips.add(Component.translatable("training.noirm.drill.tip.teacher"));
        if (nature == Nature.YIN || nature == Nature.YANG) {
            c.tips.add(Component.translatable("training.noirm.drill.tip.strong_" + nature.getSerializedName(), Math.round(SpiritPaths.STRONG_STAT)));
        }
        c.next = Component.translatable("training.noirm.next.nature", natureName(nature));
        if (!active) {
            c.actions.add(new Action(Component.translatable("training.noirm.action.focus"),
                    () -> act(WorkshopPackets.Action.START_DRILL, "", nature.ordinal()), false));
        }
        return c;
    }

    private static String gateText(Nature nature, SyncShinobiDataPacket stats) {
        return switch (nature) {
            case YIN -> "training.noirm.drill.step.gate_wil";
            case YANG -> "training.noirm.drill.step.gate_vit";
            default -> null;
        };
    }

    private static int gateNeed(Nature nature) {
        return Math.round(nature == Nature.YIN ? SpiritPaths.YIN_MIN_WIL : SpiritPaths.YANG_MIN_VITALITY);
    }

    private static float gateHave(Nature nature, SyncShinobiDataPacket stats) {
        if (stats == null) {
            return 0f;
        }
        return nature == Nature.YIN ? stats.willpower() : stats.vitality();
    }

    private static boolean gateOk(Nature nature, SyncShinobiDataPacket stats) {
        return gateHave(nature, stats) >= gateNeed(nature);
    }

    private Card shapeCard(ChakraShape shape, ArtsSync arts, PowerPackets.SyncPowers powers, Map<Nature, Integer> best) {
        Card c = new Card();
        c.key = "shape:" + shape.key();
        c.accent = 0xFF000000 | shape.color();
        int stage = arts.stage(shape);
        c.title = Component.literal(shape.kanji() + " ").append(Component.translatable(shape.translationKey()));
        c.badge = stage >= ShapeTraining.STAGES ? Component.translatable("training.noirm.badge.mastered").getString()
                : Component.translatable("training.noirm.badge.stage", stage, ShapeTraining.STAGES).getString();
        for (int i = 0; i < ShapeTraining.STAGES; i++) {
            c.steps.add(new Step(Component.translatable(ShapeTraining.stepKey(shape, i)), i < stage ? 2 : i == stage ? 1 : 0));
        }
        List<Nature> fused = new ArrayList<>();
        for (Nature n : Nature.values()) {
            if (arts.fused(shape, n)) {
                fused.add(n);
            }
        }
        c.steps.add(new Step(Component.translatable("training.noirm.shape.step.fusion"),
                !fused.isEmpty() ? 2 : stage >= ShapeTraining.STAGES ? 1 : 0));
        Component focus = new ItemStack(shape.focus()).getHoverName();
        boolean moving = arts.movingShape() == shape.ordinal();
        if (stage < ShapeTraining.STAGES) {
            c.share = arts.share(shape);
            c.progress = Component.translatable("training.noirm.progress.shape", Component.translatable(ShapeTraining.stepKey(shape, stage)),
                    pct(c.share), Component.translatable(moving ? "training.noirm.state.moving" : "training.noirm.state.paused"),
                    String.format(Locale.ROOT, "%.1f", ShapeTraining.STAGE_DRAIN[stage]));
            c.tips.add(Component.translatable("training.noirm.shape.tip.hold", focus));
            c.tips.add(Component.translatable("training.noirm.shape.tip." + ShapeTraining.STEP_KEYS[stage],
                    Math.round(ShapeTraining.POWER_CAST_SECONDS), pct(ShapeTraining.CONTAIN_MIN_SHARE)));
            c.next = Component.translatable("training.noirm.next.shape_canon", Math.round(ShapeTraining.CANON_POWER_PER_STAGE * 100 * (stage + 1)), Math.round(ShapeTraining.CANON_COST_CUT_PER_STAGE * 100 * (stage + 1)));
        } else {
            int bestPair = -1;
            float bestShare = 0f;
            for (int i = 0; i < arts.pairs().size(); i++) {
                int p = arts.pairs().get(i);
                if (ArtsData.pairShape(p) == shape && (arts.pairShares().get(i) > bestShare || p == arts.movingPair())) {
                    bestPair = p;
                    bestShare = arts.pairShares().get(i);
                }
            }
            if (bestPair >= 0) {
                c.share = bestShare;
                c.progress = Component.translatable("training.noirm.progress.pair", natureName(ArtsData.pairNature(bestPair)), pct(bestShare),
                        Component.translatable(arts.movingPair() == bestPair ? "training.noirm.state.moving" : "training.noirm.state.paused"));
            }
            MutableComponent ready = Component.empty();
            int count = 0;
            for (Nature n : Nature.values()) {
                if (!arts.fused(shape, n) && ArtsScreens.owns(powers, n) && best.getOrDefault(n, 0) >= ShapeTraining.FUSION_NATURE_MASTERY) {
                    if (count++ > 0) {
                        ready.append(", ");
                    }
                    ready.append(natureName(n));
                }
            }
            c.tips.add(Component.translatable("training.noirm.shape.tip.fusion", focus, ShapeTraining.FUSION_NATURE_MASTERY));
            c.tips.add(count > 0 ? Component.translatable("training.noirm.shape.tip.fusion_ready", ready)
                    : Component.translatable("training.noirm.shape.tip.fusion_none", ShapeTraining.FUSION_NATURE_MASTERY));
            if (!fused.isEmpty()) {
                MutableComponent list = Component.empty();
                for (int i = 0; i < fused.size(); i++) {
                    if (i > 0) {
                        list.append(", ");
                    }
                    list.append(natureName(fused.get(i)));
                }
                c.tips.add(Component.translatable("training.noirm.shape.fused", list));
            }
            c.next = Component.translatable("training.noirm.next.fusion", Component.translatable(shape.translationKey()));
        }
        if (arts.activeShape() != shape.ordinal()) {
            c.actions.add(new Action(Component.translatable("training.noirm.action.focus"),
                    () -> act(WorkshopPackets.Action.PICK_SHAPE, shape.key(), -1), false));
        }
        return c;
    }

    // ---------------------------------------------------------------- what you could begin

    private void begin(GuiGraphics g, PowerPackets.SyncPowers powers, int mouseX, int mouseY, int x, int y, int w, int bottom) {
        ArtsScreen.wash(g, x - 36, 0, x - 4, height(), 0x000A0B11, 0xB80A0B11);
        ArtsScreen.wash(g, x - 4, 0, width(), height(), 0xB80A0B11, 0xD80A0B11);
        ArtsSync arts = ArtsScreens.arts();
        g.drawString(font(), Component.translatable("screen.noirm.training.begin"), x, y, Theme.TEXT_DIM, false);
        y += 13;
        Map<Nature, Integer> best = ArtsScreens.bestMastery(powers);
        Map<Nature, Float> owned = NaturePage.owned(powers);
        for (Nature n : Nature.values()) {
            if (FusionTrial.fusable(n) && arts.trialNature() < 0 && NatureSystem.status(n, owned, best) == NatureSystem.Status.AVAILABLE) {
                y = row(g, x, y, w, bottom, Component.translatable("screen.noirm.training.begin_trial", natureName(n)), n.color(), mouseX, mouseY, () -> FusionView.open(n));
            }
        }
        for (Nature n : NatureDrills.DRILLABLE) {
            if (!owned.containsKey(n) && ClientNatureTraining.share(n) <= 0f && ClientNatureTraining.get().active() != n.ordinal()) {
                y = row(g, x, y, w, bottom, Component.translatable("screen.noirm.training.begin_drill", natureName(n)), n.color(), mouseX, mouseY,
                        () -> act(WorkshopPackets.Action.START_DRILL, "", n.ordinal()));
            }
        }
        for (ChakraShape shape : ChakraShape.values()) {
            if (arts.stage(shape) == 0 && arts.share(shape) <= 0f && arts.activeShape() != shape.ordinal()) {
                y = row(g, x, y, w, bottom, Component.literal(shape.kanji() + " ").append(Component.translatable(shape.translationKey())).append(" · ").append(new ItemStack(shape.focus()).getHoverName()),
                        shape.color(), mouseX, mouseY, () -> act(WorkshopPackets.Action.PICK_SHAPE, shape.key(), -1));
            }
        }
    }

    private int row(GuiGraphics g, int x, int y, int w, int bottom, Component label, int color, int mouseX, int mouseY, Runnable run) {
        if (y + 13 > bottom) {
            return y;
        }
        boolean over = Ui.in(mouseX, mouseY, x - 4, y, w + 4, 13);
        float in = screen.hover.get(label.getString().hashCode(), over);
        g.fill(x - 4, y + 2, x - 2, y + 10, 0xFF000000 | color);
        g.drawString(font(), Ui.fit(font(), label, w - 4), x + 1 + Math.round(in * 2), y + 2, Theme.mix(Theme.TEXT_DIM, 0xFFFFFFFF, in), false);
        if (over) {
            screen.tip(label);
        }
        screen.hit(x - 4, y, w + 4, 13, run, null);
        return y + 13;
    }
}
