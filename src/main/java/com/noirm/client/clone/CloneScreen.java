package com.noirm.client.clone;

import com.noirm.client.jutsu.JutsuIcon;
import com.noirm.client.ui.HoverTracker;
import com.noirm.client.ui.NoirmStyled;
import com.noirm.client.ui.ScreenMotion;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.client.ui.UiSounds;
import com.noirm.clone.CloneJob;
import com.noirm.clone.CloneOrders;
import com.noirm.clone.ClonePackets;
import com.noirm.clan.Nature;
import com.noirm.network.NoirmNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * What your shadow clones do (docs/WAVE_CLONES.md): on the left all of them, on the right the jobs. A job goes to the ones you picked, or to
 * all of them. With no clone there, a job is what the next ones start with.
 */
public class CloneScreen extends Screen implements NoirmStyled {
    private static final int W = 386, H = 206, PAD = Theme.S5, LIST = 126, ROW = 17, TILE = 28, JOB_H = 20;

    private final ScreenMotion motion = new ScreenMotion();
    private final HoverTracker hover = new HoverTracker();
    private final Set<Integer> picked = new HashSet<>();
    private ClonePackets.Page page;
    /** The job we are choosing a jutsu or a nature for, or null. */
    private CloneJob asking;
    private int listScroll, pickScroll, ticks;
    private final List<Spot> spots = new ArrayList<>();

    /** Something to press, as drawn in this frame. */
    private record Spot(int x, int y, int w, int h, Runnable press) {}

    private CloneScreen(ClonePackets.Page page) {
        super(Component.translatable("screen.noirm.clones"));
        this.page = page;
    }

    /** The page as the server sees it now: opens it, or refreshes the open one. */
    public static void show(ClonePackets.Page page) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof CloneScreen open) {
            open.page = page;
            open.picked.removeIf(id -> page.rows().stream().noneMatch(r -> r.entity() == id));
        } else if (page.open() && mc.screen == null) {
            CloneScreen screen = new CloneScreen(page);
            if (page.picked() >= 0) {
                screen.picked.add(page.picked());
            }
            mc.setScreen(screen);
        }
    }

    public static void ask() {
        send(ClonePackets.Tell.What.LOOK, "open", List.of());
    }

    private static void send(ClonePackets.Tell.What what, String order, List<Integer> clones) {
        NoirmNetwork.sendToServer(new ClonePackets.Tell(what, order, clones));
    }

    @Override
    protected void init() {
        if (!motion.started()) {
            motion.open();
        }
    }

    @Override
    public void tick() {
        motion.tick();
        if (++ticks % 20 == 0 && !motion.closing()) {
            send(ClonePackets.Tell.What.LOOK, "", List.of());
        }
    }

    @Override
    public void onClose() {
        motion.close(super::onClose);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return (height - H) / 2;
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        spots.clear();
        int mx = motion.closing() ? -999 : mouseX, my = motion.closing() ? -999 : mouseY;
        int x0 = left() + PAD, y0 = top() + PAD, inner = W - PAD * 2;
        List<Component> tip = new ArrayList<>();
        motion.scrim(g, width, height);
        motion.begin(g);
        Ui.panel(g, left(), top(), W, H);
        int tired = Math.round(page.fatigue());
        Component mind = Component.translatable("screen.noirm.clones.mind", tired);
        Ui.header(g, font, x0, y0, inner, "影", Theme.SEAL, title, mind, tired >= 75 ? Theme.RED : tired >= 40 ? Theme.AMBER : Theme.TEXT_DIM);
        if (Ui.in(mx, my, x0 + inner - font.width(mind), y0, font.width(mind), 14)) {
            tip.add(Component.translatable("screen.noirm.clones.mind.tip"));
        }
        int y = y0 + Theme.ROW + Theme.S4;
        clones(g, x0, y, mx, my, tip);
        Ui.vline(g, x0 + LIST + Theme.S3, y, H - PAD - (y - top()));
        int rx = x0 + LIST + Theme.S5, rw = inner - LIST - Theme.S5;
        if (asking != null) {
            about(g, rx, y, rw, mx, my, tip);
        } else {
            jobs(g, rx, y, rw, mx, my, tip);
        }
        motion.end(g);
        super.render(g, mouseX, mouseY, partialTick);
        if (!tip.isEmpty() && !motion.closing()) {
            List<net.minecraft.util.FormattedCharSequence> lines = new ArrayList<>();
            tip.forEach(line -> lines.addAll(font.split(line, 210)));
            g.renderTooltip(font, lines, mouseX, mouseY);
        }
    }

    private void clones(GuiGraphics g, int x, int y, int mx, int my, List<Component> tip) {
        List<ClonePackets.Row> rows = page.rows();
        Component head = picked.isEmpty() ? Component.translatable("screen.noirm.clones.all", rows.size()) : Component.translatable("screen.noirm.clones.picked", picked.size(), rows.size());
        y = Ui.section(g, font, x, y, LIST, head, Theme.TEXT_DIM) + 1;
        int bottom = top() + H - PAD, fit = (bottom - 22 - y) / ROW;
        listScroll = Mth.clamp(listScroll, 0, Math.max(0, rows.size() - fit));
        if (rows.isEmpty()) {
            Ui.wrap(g, font, Component.translatable("screen.noirm.clones.none"), x, y + 2, LIST, bottom, Theme.TEXT_DIM);
        }
        for (int i = 0; i < fit && listScroll + i < rows.size(); i++) {
            ClonePackets.Row row = rows.get(listScroll + i);
            CloneJob.Order order = CloneJob.Order.of(row.order());
            int ry = y + i * ROW, w = LIST - (rows.size() > fit ? 4 : 0);
            boolean over = Ui.in(mx, my, x, ry, w, ROW - 1), on = picked.contains(row.entity());
            Ui.row(g, x, ry, w, ROW - 1, hover.get(HoverTracker.key(1, row.entity()), over), on, order.job().color);
            g.drawString(font, order.job().glyph, x + 4, ry + 3, order.job().color, false);
            String time = order.job().works() ? time(row.left()) : row.away() + " m";
            Ui.text(g, font, order.label(), x + 16, ry + 3, w - 22 - font.width(time), on ? Theme.TEXT : Theme.mix(Theme.TEXT_DIM, Theme.TEXT, 0.5f));
            g.drawString(font, time, x + w - 3 - font.width(time), ry + 3, Theme.TEXT_FAINT, false);
            int bar = Math.round((w - 20) * Mth.clamp(row.chakra(), 0, 1)); // what is left of its chakra
            g.fill(x + 16, ry + ROW - 4, x + w - 4, ry + ROW - 3, Theme.WELL);
            g.fill(x + 16, ry + ROW - 4, x + 16 + bar, ry + ROW - 3, row.chakra() < 0.25f ? Theme.RED : Theme.CHAKRA);
            if (over) {
                tip.add(order.label());
                if (order.job().works()) {
                    tip.add(Component.translatable("screen.noirm.clones.at_it", time(row.seconds()), time(row.left())).withStyle(net.minecraft.ChatFormatting.GRAY));
                }
                tip.add(Component.translatable("screen.noirm.clones.chakra", Math.round(row.chakra() * 100)).withStyle(net.minecraft.ChatFormatting.GRAY));
                tip.add(Component.translatable("screen.noirm.clones.learnt", Math.round(row.learnt())).withStyle(net.minecraft.ChatFormatting.GRAY));
            }
            int id = row.entity();
            spot(x, ry, w, ROW - 1, () -> {
                if (!picked.remove(id)) {
                    picked.add(id);
                }
            });
        }
        Ui.scrollbar(g, x + LIST - 1, y, fit * ROW - 1, listScroll, fit, rows.size(), Theme.SEAL);
        if (!rows.isEmpty()) {
            int by = bottom - 18;
            boolean over = Ui.in(mx, my, x, by, LIST, 18);
            Ui.button(g, font, x, by, LIST, 18, Component.translatable(picked.isEmpty() ? "screen.noirm.clones.back_all" : "screen.noirm.clones.back"), hover.get(2, over), true, Theme.SEAL, false);
            if (over) {
                tip.add(Component.translatable("screen.noirm.clones.back.tip"));
            }
            spot(x, by, LIST, 18, () -> {
                send(ClonePackets.Tell.What.POP, "", List.copyOf(picked));
                picked.clear();
            });
        }
    }

    private void jobs(GuiGraphics g, int x, int y, int w, int mx, int my, List<Component> tip) {
        boolean none = page.rows().isEmpty();
        y = Ui.section(g, font, x, y, w, Component.translatable(none ? "screen.noirm.clones.next" : "screen.noirm.clones.jobs"), Theme.TEXT_DIM) + 1;
        CloneJob[] jobs = CloneJob.values();
        int cw = (w - Theme.S2) / 2;
        for (int i = 0; i < jobs.length; i++) {
            CloneJob job = jobs[i];
            int jx = x + i % 2 * (cw + Theme.S2), jy = y + i / 2 * (JOB_H + 3);
            boolean can = can(job), over = Ui.in(mx, my, jx, jy, cw, JOB_H), on = active(job);
            float h = hover.get(HoverTracker.key(3, i), over && can);
            Ui.row(g, jx, jy, cw, JOB_H, h, on, job.color);
            int color = can ? Theme.mix(job.color, 0xFFFFFFFF, h * 0.3f) : Theme.TEXT_FAINT;
            int there = (int) page.rows().stream().filter(r -> CloneJob.Order.of(r.order()).job() == job).count();
            g.pose().pushPose();
            g.pose().translate(jx + 5, jy + 4, 0);
            g.pose().scale(1.35f, 1.35f, 1);
            g.drawString(font, job.glyph, 0, 0, color, false);
            g.pose().popPose();
            Ui.text(g, font, job.label(), jx + 22, jy + 6, cw - (there > 0 ? 34 : 25), can ? Theme.mix(Theme.TEXT_DIM, Theme.TEXT, 0.6f + 0.4f * h) : Theme.TEXT_FAINT);
            if (there > 0) {
                String n = "" + there;
                g.drawString(font, n, jx + cw - 4 - font.width(n), jy + 6, job.color, false);
            }
            if (over) {
                tip.add(job.label());
                tip.add(Component.translatable("clone.noirm.job." + job.key() + ".desc").withStyle(net.minecraft.ChatFormatting.GRAY));
                if (!can) {
                    tip.add(Component.translatable("clone.noirm.job." + job.key() + ".cant").withStyle(net.minecraft.ChatFormatting.RED));
                }
            }
            if (can) {
                spot(jx, jy, cw, JOB_H, () -> choose(job));
            }
        }
        // the next ones
        int by = top() + H - PAD - 18;
        List<String> plan = page.plan();
        Component now = plan.isEmpty() ? Component.translatable("screen.noirm.clones.plan.none")
                : Component.translatable("screen.noirm.clones.plan.is", plan(plan));
        Ui.text(g, font, now, x, by - 12, w, plan.isEmpty() ? Theme.TEXT_FAINT : Theme.GOLD);
        if (Ui.in(mx, my, x, by - 13, w, 11) && !plan.isEmpty()) {
            tip.add(now);
        }
        boolean keep = !none, forget = !plan.isEmpty();
        int half = keep && forget ? cw : w;
        if (keep) {
            boolean over = Ui.in(mx, my, x, by, half, 18);
            Ui.button(g, font, x, by, half, 18, Component.translatable("screen.noirm.clones.plan.keep"), hover.get(4, over), true, Theme.GOLD, false);
            if (over) {
                tip.add(Component.translatable("screen.noirm.clones.plan.tip"));
            }
            spot(x, by, half, 18, () -> send(ClonePackets.Tell.What.PLAN, "", List.of()));
        }
        if (forget) {
            int fx = keep ? x + cw + Theme.S2 : x;
            boolean over = Ui.in(mx, my, fx, by, half, 18);
            Ui.button(g, font, fx, by, half, 18, Component.translatable("screen.noirm.clones.plan.forget"), hover.get(5, over), true, Theme.SEAL, false);
            spot(fx, by, half, 18, () -> send(ClonePackets.Tell.What.PLAN, "-", List.of()));
        }
    }

    /** Which jutsu, or which nature. */
    private void about(GuiGraphics g, int x, int y, int w, int mx, int my, List<Component> tip) {
        y = Ui.section(g, font, x, y, w, Component.translatable(asking == CloneJob.JUTSU ? "screen.noirm.clones.which_jutsu" : "screen.noirm.clones.which_nature"), asking.color) + 2;
        List<String> all = choices(asking);
        int across = (w - 4) / (TILE + 4), fit = (top() + H - PAD - 24 - y) / (TILE + 4), lines = (all.size() + across - 1) / across;
        pickScroll = Mth.clamp(pickScroll, 0, Math.max(0, lines - fit));
        for (int i = 0; i < across * fit && pickScroll * across + i < all.size(); i++) {
            String about = all.get(pickScroll * across + i);
            int tx = x + i % across * (TILE + 4), ty = y + i / across * (TILE + 4);
            boolean over = Ui.in(mx, my, tx, ty, TILE, TILE);
            float h = hover.get(HoverTracker.key(6, about.hashCode()), over);
            CloneJob.Order order = new CloneJob.Order(asking, about);
            if (asking == CloneJob.JUTSU) {
                JutsuIcon.tile(g, ResourceLocation.tryParse(about), tx, ty, TILE, 0, 1, h, 1);
            } else {
                Nature nature = CloneOrders.nature(order);
                int color = nature == null ? Theme.GOLD : 0xFF000000 | nature.color();
                Ui.row(g, tx, ty, TILE, TILE, h, h > 0.5f, color);
                g.pose().pushPose();
                g.pose().translate(tx + TILE / 2f, ty + 7, 0);
                g.pose().scale(1.8f, 1.8f, 1);
                String sign = nature == null ? "合" : nature.kanji();
                g.drawString(font, sign, -font.width(sign) / 2, 0, color, false);
                g.pose().popPose();
            }
            if (over) {
                tip.add(order.label());
            }
            spot(tx, ty, TILE, TILE, () -> {
                order(order);
                asking = null;
            });
        }
        Ui.scrollbar(g, x + w - 1, y, fit * (TILE + 4) - 4, pickScroll, fit, lines, asking.color);
        int by = top() + H - PAD - 18;
        Ui.button(g, font, x, by, w, 18, Component.translatable("gui.back"), hover.get(7, Ui.in(mx, my, x, by, w, 18)), true, Theme.SEAL, false);
        spot(x, by, w, 18, () -> asking = null);
    }

    // ------------------------------------------------------------------ what is pressed

    private List<String> choices(CloneJob job) {
        if (job == CloneJob.JUTSU) {
            return page.jutsu();
        }
        List<String> all = new ArrayList<>(page.natures());
        if (page.fusion()) {
            all.add(0, CloneOrders.FUSION);
        }
        return all;
    }

    private boolean can(CloneJob job) {
        return job != CloneJob.JUTSU && job != CloneJob.NATURE || !choices(job).isEmpty();
    }

    /** All the picked ones do this already (or, with none there, the next ones will). */
    private boolean active(CloneJob job) {
        if (page.rows().isEmpty()) {
            return page.plan().size() == 1 && CloneJob.Order.of(page.plan().get(0)).job() == job;
        }
        return page.rows().stream().filter(r -> picked.isEmpty() || picked.contains(r.entity())).allMatch(r -> CloneJob.Order.of(r.order()).job() == job);
    }

    private void choose(CloneJob job) {
        if (job == CloneJob.JUTSU || job == CloneJob.NATURE) {
            List<String> all = choices(job);
            if (all.size() == 1) {
                order(new CloneJob.Order(job, all.get(0)));
            } else {
                asking = job;
                pickScroll = 0;
            }
        } else {
            order(new CloneJob.Order(job, ""));
        }
    }

    private void order(CloneJob.Order order) {
        send(page.rows().isEmpty() ? ClonePackets.Tell.What.PLAN : ClonePackets.Tell.What.ORDER, order.code(), List.copyOf(picked));
    }

    private void spot(int x, int y, int w, int h, Runnable press) {
        spots.add(new Spot(x, y, w, h, press));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (motion.closing()) {
            return true;
        }
        if (button == 0) {
            for (Spot s : spots) {
                if (Ui.in((int) mouseX, (int) mouseY, s.x(), s.y(), s.w(), s.h())) {
                    UiSounds.click();
                    s.press().run();
                    return true;
                }
            }
            if (Ui.in((int) mouseX, (int) mouseY, left(), top(), LIST + PAD, H)) {
                picked.clear(); // beside the rows: all of them again
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (mouseX < left() + PAD + LIST + Theme.S3) {
            listScroll -= (int) Math.signum(delta);
        } else {
            pickScroll -= (int) Math.signum(delta);
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (!motion.closing() && minecraft != null && minecraft.options.keyInventory.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private static String time(int seconds) {
        return seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
    }

    /** "Sparring ×4, Rasengan ×2". */
    private static Component plan(List<String> codes) {
        java.util.Map<String, Integer> many = new java.util.LinkedHashMap<>();
        codes.forEach(c -> many.merge(c, 1, Integer::sum));
        net.minecraft.network.chat.MutableComponent text = Component.empty();
        int i = 0;
        for (var e : many.entrySet()) {
            text.append(i++ == 0 ? "" : ", ").append(CloneJob.Order.of(e.getKey()).label());
            if (codes.size() > 1) {
                text.append(" ×" + e.getValue());
            }
        }
        return text;
    }
}
