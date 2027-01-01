package com.noirm.client.arts;

import com.noirm.arts.ArtsSync;
import com.noirm.clan.Nature;
import com.noirm.clan.NatureSystem;
import com.noirm.client.ArtsScreens;
import com.noirm.client.ClientJutsuCatalog;
import com.noirm.client.ClientNatureTraining;
import com.noirm.client.ClientPowers;
import com.noirm.client.ink.InkOrbs;
import com.noirm.client.jutsu.JutsuIcon;
import com.noirm.client.ui.HoverTracker;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.dojutsu.Sharingan;
import com.noirm.network.JutsuCatalogPacket;
import com.noirm.network.NoirmNetwork;
import com.noirm.network.PowerPackets;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.EnumMap;
import java.util.Map;

/** You, sitting, and every nature hanging in the air over you: the five in a ring, what two of them make between them, Yin and Yang at the side. */
final class NaturePage extends Page {
    private static final Map<Nature, Vec3> PLACES = new EnumMap<>(Nature.class);
    private static final double HIGH = 3.0, WIDE = 1.95;

    static {
        Nature[] ring = {Nature.FIRE, Nature.WIND, Nature.LIGHTNING, Nature.EARTH, Nature.WATER};
        for (int i = 0; i < ring.length; i++) {
            double a = Math.PI / 2 - i * Mth.TWO_PI / 5;
            PLACES.put(ring[i], new Vec3(Math.cos(a) * WIDE, HIGH + Math.sin(a) * WIDE * 0.96, -0.6));
        }
        for (Nature n : Nature.combined()) {
            if (!n.isElemental()) {
                continue;
            }
            if (n.tier() == 3) {
                PLACES.put(n, new Vec3(0, HIGH, -0.6));
                continue;
            }
            Vec3 a = PLACES.get(com.noirm.arts.FusionTrial.parts(n).get(0)), b = PLACES.get(com.noirm.arts.FusionTrial.parts(n).get(1));
            Vec3 way = new Vec3((a.x + b.x) / 2, (a.y + b.y) / 2 - HIGH, 0);
            double far = way.length();
            way = way.normalize().scale(far > WIDE * 0.55 ? WIDE * 0.86 : WIDE * 0.42); // two neighbours' lies between them, two far ones' nearer to the middle
            PLACES.put(n, new Vec3(way.x, HIGH + way.y, -0.6));
        }
        PLACES.put(Nature.YIN, new Vec3(-3.15, 1.75, -0.4));
        PLACES.put(Nature.YIN_YANG, new Vec3(-3.35, 2.95, -0.4));
        PLACES.put(Nature.YANG, new Vec3(-3.15, 4.15, -0.4));
    }

    private Nature chosen, under;
    private Map<Nature, NatureSystem.Status> status = new EnumMap<>(Nature.class);

    NaturePage(ArtsScreen screen) {
        super(screen);
    }

    static float size(Nature n) {
        return n.isBasic() && n.isElemental() ? 0.34f : n.isElemental() ? n.tier() == 3 ? 0.29f : 0.225f : 0.27f;
    }

    @Override
    void shown() {
        screen.stage.alone("meditate", new Vec3(-0.45, 2.7, 0), 9.1f, -5);
        screen.stage.more = this::orbs;
    }

    private int right() {
        return Mth.clamp(width() * 32 / 100, 126, 216);
    }

    @Override
    void before(PowerPackets.SyncPowers powers) {
        screen.stage.aside = -right() / (float) width();
        screen.stage.above = -0.03f;
        if (powers != null) {
            Map<Nature, Float> owned = owned(powers);
            Map<Nature, Integer> best = ArtsScreens.bestMastery(powers);
            for (Nature n : Nature.values()) {
                status.put(n, NatureSystem.status(n, owned, best));
            }
        }
    }

    static Map<Nature, Float> owned(PowerPackets.SyncPowers powers) {
        Map<Nature, Float> owned = new EnumMap<>(Nature.class);
        for (int i = 0; i < powers.natures().size(); i++) {
            owned.put(Nature.values()[powers.natures().get(i)], powers.affinities().get(i));
        }
        return owned;
    }

    private void orbs(Vec3 origin, float age) {
        for (Nature n : Nature.values()) {
            NatureSystem.Status s = status.getOrDefault(n, NatureSystem.Status.LOCKED);
            Vec3 at = at(n, age).add(origin);
            boolean mine = s == NatureSystem.Status.OWNED, lit = n == under || n == chosen;
            for (Nature part : n.isBasic() ? java.util.List.<Nature>of() : n.components()) {
                InkOrbs.flow(part, at(part, age).add(origin), at, mine ? 1 : 0, s == NatureSystem.Status.AVAILABLE, age, n.ordinal() * 3 + part.ordinal());
            }
            float r = size(n) * (lit ? 1.22f : 1f);
            if (s == NatureSystem.Status.AVAILABLE) {
                r *= 1.06f + 0.06f * Mth.sin(age * 0.2f);
            }
            InkOrbs.draw(n, at, r, mine || n == chosen && s == NatureSystem.Status.AVAILABLE ? 1 : 0, age, 3 + n.ordinal() * 5);
        }
    }

    private static Vec3 at(Nature n, float age) {
        return PLACES.get(n).add(0, 0.045 * Mth.sin(age * 0.06f + n.ordinal() * 1.7f), 0);
    }

    @Override
    void draw(GuiGraphics g, PowerPackets.SyncPowers powers, int mouseX, int mouseY, float partial) {
        int w = width(), h = height(), r = right();
        ArtsScreen.wash(g, w - r - 40, 0, w - r + 8, h, 0x000A0B11, 0xC80A0B11);
        ArtsScreen.wash(g, w - r + 8, 0, w, h, 0xC80A0B11, 0xE00A0B11);
        under = null;
        int free = 0;
        float small = Math.min(1f, Ui.smallScale() * (h < 300 ? 0.95f : 1f));
        for (Nature n : Nature.values()) {
            Vec3 place = PLACES.get(n);
            float[] at = screen.stage.on(place.x, place.y, place.z);
            float px = at[0] * w, py = at[1] * h, pr = Math.max(9, size(n) * at[2] * h * 1.25f);
            NatureSystem.Status s = status.getOrDefault(n, NatureSystem.Status.LOCKED);
            boolean in = Math.abs(mouseX - px) < pr && Math.abs(mouseY - py) < pr && mouseX < w - r;
            if (in) {
                under = n;
            }
            free += s == NatureSystem.Status.AVAILABLE ? 1 : 0;
            int color = s == NatureSystem.Status.OWNED ? Theme.mix(0xFF000000 | n.color(), 0xFFFFFFFF, 0.45f) : s == NatureSystem.Status.AVAILABLE ? Theme.GOLD : 0xFF8A8690;
            boolean always = n.isBasic() || s != NatureSystem.Status.LOCKED || in || n == chosen;
            if (always) {
                Component name = Component.translatable(n.translationKey());
                float tw = font().width(name) * small;
                g.pose().pushPose();
                g.pose().translate(px - tw / 2, py + pr * 1.02f, 0);
                g.pose().scale(small, small, 1);
                g.drawString(font(), name, 0, 0, in || n == chosen ? 0xFFFFFFFF : color, true);
                float share = s == NatureSystem.Status.LOCKED && n.isBasic() ? ClientNatureTraining.share(n) : 0;
                if (share > 0) {
                    String pct = Math.round(share * 100) + "%";
                    g.drawString(font(), pct, (int) (tw / small - font().width(pct)) / 2, 9, Theme.AMBER, true);
                }
                g.pose().popPose();
            }
            screen.hit(Math.round(px - pr), Math.round(py - pr), Math.round(pr * 2), Math.round(pr * 2), () -> chosen = n == chosen ? null : n, null);
        }
        Nature shown = under != null ? under : chosen;
        int x = w - r, y = ArtsScreen.TOP + 8, in = r - 10, bottom = h - 8;
        if (shown == null) {
            y = screen.title(g, Component.translatable("screen.noirm.arts.tab.natures"), x, y, in, Theme.SEAL);
            y = Ui.wrap(g, font(), Component.translatable("screen.noirm.arts.natures.hint"), x, y, in, bottom, Theme.TEXT) + 6;
            y = count(g, x, y, Theme.GREEN, powers.natures().size(), "owned");
            y = count(g, x, y, Theme.GOLD, free, "available");
            count(g, x, y, 0xFF8A8690, Nature.values().length - powers.natures().size() - free, "locked");
            return;
        }
        about(g, shown, powers, x, y, in, bottom, mouseX, mouseY);
    }

    private int count(GuiGraphics g, int x, int y, int color, int n, String what) {
        g.fill(x, y + 2, x + 4, y + 6, color);
        g.drawString(font(), Component.translatable("screen.noirm.arts.natures." + what, n), x + 9, y, color, false);
        return y + 12;
    }

    private void about(GuiGraphics g, Nature n, PowerPackets.SyncPowers powers, int x, int y, int w, int bottom, int mouseX, int mouseY) {
        int color = 0xFF000000 | n.color();
        NatureSystem.Status s = status.getOrDefault(n, NatureSystem.Status.LOCKED);
        Map<Nature, Float> owned = owned(powers);
        Map<Nature, Integer> best = ArtsScreens.bestMastery(powers);
        y = screen.title(g, Component.translatable(n.translationKey()), x, y, w, color);
        g.drawString(font(), n.japanese() + " · " + n.kanji(), x, y, Theme.TEXT_DIM, false);
        y += 12;
        y = Ui.wrap(g, font(), Component.translatable("nature.noirm." + n.getSerializedName() + ".about"), x, y, w, bottom, Theme.TEXT) + 4;
        if (s != NatureSystem.Status.OWNED) {
            if (n.isBasic()) {
                for (Component line : ClientNatureTraining.drillLines(n)) {
                    y = Ui.wrap(g, font(), line, x, y, w, bottom, Theme.TEXT_DIM) + 1;
                }
            } else {
                y = Ui.wrap(g, font(), Component.translatable("screen.noirm.arts.natures.needs"), x, y, w, bottom, Theme.TEXT_DIM) + 1;
                for (Nature part : n.components()) {
                    boolean has = owned.containsKey(part), good = has && best.getOrDefault(part, 0) >= NatureSystem.requiredMastery(n);
                    mark(g, x, y + 1, good ? Theme.GREEN : has ? Theme.AMBER : 0xFF8A8690, good);
                    Component line = has && !good ? Component.translatable("screen.noirm.arts.natures.part_mastery", Component.translatable(part.translationKey()), NatureSystem.requiredMastery(n), best.getOrDefault(part, 0))
                            : Component.translatable(part.translationKey());
                    y = Ui.wrap(g, font(), line, x + 11, y, w - 11, bottom, good ? Theme.GREEN : Theme.TEXT) + 1;
                }
                ArtsSync arts = ArtsScreens.arts();
                y += 2;
                if (n.isElemental()) {
                    boolean running = arts.trialNature() == n.ordinal();
                    y = Ui.wrap(g, font(), Component.translatable(running ? "screen.noirm.arts.natures.fusing" : "screen.noirm.arts.natures.how_fuse", Math.round(FusionView.done(arts) * 100)), x, y, w, bottom,
                            running ? Theme.GOLD : Theme.TEXT_DIM) + 3;
                }
                if (s == NatureSystem.Status.AVAILABLE && y + 16 < bottom) {
                    boolean over = Ui.in(mouseX, mouseY, x, y, w, 16);
                    Ui.button(g, font(), x, y, w, 16, Component.translatable(n.isElemental() ? arts.trialNature() == n.ordinal() ? "screen.noirm.arts.natures.go_on" : "screen.noirm.arts.natures.fuse" : "screen.noirm.tree.begin_drill"),
                            screen.hover.get(HoverTracker.key(5, 0), over), true, Theme.GOLD, true);
                    screen.hit(x, y, w, 16, () -> begin(n), null);
                    y += 22;
                }
            }
            y += 3;
        }
        // its jutsu, as pictures
        int size = 20, gap = 3, cx = x;
        g.drawString(font(), Component.translatable("screen.noirm.arts.natures.jutsu"), x, y, Theme.TEXT_DIM, false);
        y += 12;
        for (JutsuCatalogPacket.Entry e : ClientJutsuCatalog.all()) {
            if (e.nature() != n.ordinal() || !e.requires().isEmpty() && ClientPowers.entry(e.id().toString()) == null) {
                continue;
            }
            if (cx + size > x + w) {
                cx = x;
                y += size + gap;
            }
            if (y + size > bottom) {
                break;
            }
            boolean knows = ClientPowers.entry(e.id().toString()) != null, in = Ui.in(mouseX, mouseY, cx, y, size, size);
            JutsuIcon.tile(g, e.id(), cx, y, size, 0, knows ? 1f : 0.35f, in ? 1f : 0, 1f);
            if (in) {
                screen.tip(Sharingan.jutsuName(e.id()));
            }
            screen.hit(cx, y, size, size, () -> screen.showJutsu(e.id()), null);
            cx += size + gap;
        }
    }

    private void begin(Nature n) {
        if (n.isElemental()) {
            FusionView.open(n);
        } else {
            NoirmNetwork.sendToServer(new PowerPackets.UnlockNature(n.ordinal()));
            screen.training();
        }
    }

    static void mark(GuiGraphics g, int x, int y, int color, boolean done) {
        JutsuPage.frame(g, x, y, 7, 7, color);
        if (done) {
            g.fill(x + 2, y + 2, x + 5, y + 5, color);
        }
    }
}
