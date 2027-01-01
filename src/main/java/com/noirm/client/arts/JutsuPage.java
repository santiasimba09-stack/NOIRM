package com.noirm.client.arts;

import com.noirm.clan.Nature;
import com.noirm.client.ArtsScreens;
import com.noirm.client.ClientJutsuCatalog;
import com.noirm.client.ClientNatureTraining;
import com.noirm.client.ClientPowers;
import com.noirm.client.jutsu.JutsuIcon;
import com.noirm.client.jutsu.QuickBar;
import com.noirm.client.ui.HoverTracker;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.client.ui.UiSounds;
import com.noirm.dojutsu.Sharingan;
import com.noirm.jutsu.CastType;
import com.noirm.jutsu.JutsuBook;
import com.noirm.network.JutsuCatalogPacket;
import com.noirm.network.NoirmNetwork;
import com.noirm.network.PowerPackets;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Every jutsu as a picture on the left, the chosen one cast on the stage, what it is on the right, the sixteen slots along the bottom. */
final class JutsuPage extends Page {
    private static final int ALL = -2, NONE = -1, SLOT = 22;
    private static ResourceLocation chosen;
    private static int filter = ALL;

    private String search = "";
    private boolean typing;
    /** Chosen from the grid a moment ago: the next slot clicked takes it. */
    private boolean inHand;
    private int scroll, rows, seenRows, gridX, gridY, gridW, gridH;
    private int slotsY;
    private final int[] slotX = new int[JutsuBook.SLOTS];
    private ResourceLocation lastClick;
    private long clickedAt;

    JutsuPage(ArtsScreen screen) {
        super(screen);
    }

    @Override
    void shown() {
        if (chosen == null || ClientJutsuCatalog.get(chosen.toString()) == null) {
            chosen = QuickBar.slot(QuickBar.page() * JutsuBook.PAGE);
            for (int i = 0; chosen == null && i < JutsuBook.SLOTS; i++) {
                chosen = QuickBar.slot(i);
            }
            PowerPackets.SyncPowers powers = ClientPowers.get();
            if (chosen == null && powers != null && !powers.learned().isEmpty()) {
                chosen = powers.learned().get(0).id();
            }
        }
        play();
    }

    private void play() {
        if (chosen == null || !screen.stage.play(chosen)) {
            screen.stage.play(chosen == null ? com.noirm.Noirm.id("none") : chosen);
        }
    }

    void choose(ResourceLocation id, boolean fresh) {
        inHand = ClientPowers.entry(id.toString()) != null;
        if (!id.equals(chosen)) {
            chosen = id;
            play();
        } else if (!fresh) {
            screen.stage.again();
        }
        if (fresh) {
            filter = ALL;
            search = "";
        }
    }

    // ------------------------------------------------------------------ the list

    private record Tile(JutsuCatalogPacket.Entry info, PowerPackets.JutsuEntry known) {}

    private List<Tile> tiles(PowerPackets.SyncPowers powers) {
        List<Tile> out = new ArrayList<>();
        String want = search.toLowerCase(Locale.ROOT);
        for (JutsuCatalogPacket.Entry info : ClientJutsuCatalog.all()) {
            PowerPackets.JutsuEntry known = ClientPowers.entry(info.id().toString());
            boolean owned = info.nature() < 0 || powers.natures().contains(info.nature());
            if (known == null && (!owned || !info.requires().isEmpty() || info.unlockAfter().isEmpty() && !info.starter())) {
                continue; // only those one could really work towards
            }
            int nature = known != null ? known.nature() : info.nature();
            if (filter != ALL && nature != filter && info.nature() != filter) {
                continue;
            }
            if (!want.isEmpty() && !Sharingan.jutsuName(info.id()).getString().toLowerCase(Locale.ROOT).contains(want)) {
                continue;
            }
            out.add(new Tile(info, known));
        }
        out.sort(Comparator.comparing((Tile t) -> t.known == null).thenComparingInt(t -> order(t.info.nature())).thenComparing(t -> "EDCBAS".indexOf(t.info.rank())));
        return out;
    }

    private static int order(int nature) {
        return nature < 0 ? 99 : nature;
    }

    // ------------------------------------------------------------------ drawing

    private int left() {
        return Mth.clamp(width() * 34 / 100, 138, 262);
    }

    private int right() {
        return Mth.clamp(width() * 28 / 100, 116, 196);
    }

    @Override
    void before(PowerPackets.SyncPowers powers) {
        float a = left() + 10, b = width() - right() - 8;
        screen.stage.aside = (a + b) / width() - 1;
        screen.stage.above = 0.1f;
    }

    @Override
    void draw(GuiGraphics g, PowerPackets.SyncPowers powers, int mouseX, int mouseY, float partial) {
        int w = width(), h = height(), l = left(), r = right();
        ArtsScreen.wash(g, 0, 0, l + 2, h, 0xE60A0B11, 0xC80A0B11);
        ArtsScreen.wash(g, l + 2, 0, l + 46, h, 0xC80A0B11, 0x000A0B11);
        ArtsScreen.wash(g, w - r - 46, 0, w - r, h, 0x000A0B11, 0xDC0A0B11);
        ArtsScreen.wash(g, w - r, 0, w, h, 0xDC0A0B11, 0xEC0A0B11);
        g.fillGradient(0, h - 52, w, h, 0x000A0B11, 0xF00A0B11);
        slotsY = h - SLOT - 7;
        filters(g, powers, 10, ArtsScreen.TOP + 4, l - 8, mouseX, mouseY);
        List<Tile> tiles = tiles(powers);
        JutsuCatalogPacket.Entry under = grid(g, powers, tiles, mouseX, mouseY);
        slots(g, powers, mouseX, mouseY);
        JutsuCatalogPacket.Entry shown = chosen == null ? null : ClientJutsuCatalog.get(chosen.toString());
        if (shown != null) {
            about(g, shown, w - r, ArtsScreen.TOP + 8, r - 10, slotsY - 14, mouseX, mouseY);
        }
        if (under != null && !screen.dragging) {
            screen.tip(Sharingan.jutsuName(under.id()));
        }
    }

    private void filters(GuiGraphics g, PowerPackets.SyncPowers powers, int x, int y, int w, int mouseX, int mouseY) {
        // the box to write in
        int bw = 58;
        boolean over = Ui.in(mouseX, mouseY, x, y, w, 13);
        g.fill(x, y, x + w, y + 13, Theme.alpha(0xFF000000, typing ? 0.6f : over ? 0.45f : 0.3f));
        g.fill(x, y + 12, x + w, y + 13, typing ? Theme.GOLD : Theme.HAIRLINE);
        String say = search.isEmpty() && !typing ? Component.translatable("screen.noirm.arts.search").getString() : search + (typing && System.currentTimeMillis() / 400 % 2 == 0 ? "_" : "");
        g.drawString(font(), Ui.fit(font(), say, w - 8), x + 4, y + 3, search.isEmpty() && !typing ? Theme.TEXT_FAINT : Theme.TEXT, false);
        screen.hit(x, y, w, 13, () -> typing = true, () -> {
            search = "";
            typing = false;
        });
        y += 17;
        int size = 15, fx = x;
        List<Integer> show = new ArrayList<>(List.of(ALL, NONE));
        for (Nature n : Nature.values()) {
            if (powers.natures().contains(n.ordinal()) || powers.learned().stream().anyMatch(e -> e.nature() == n.ordinal())) {
                show.add(n.ordinal());
            }
        }
        for (int value : show) {
            if (fx + size > x + w) {
                fx = x;
                y += size + 2;
            }
            boolean on = filter == value;
            boolean in = Ui.in(mouseX, mouseY, fx, y, size, size);
            float hv = screen.hover.get(HoverTracker.key(1, value), in);
            int color = value < 0 ? 0xFFD8CDB8 : 0xFF000000 | Nature.values()[value].color();
            Ui.roundRect(g, fx, y, size, size, on ? Theme.mix(0xFF0C0A0D, color, 0.45f) : Theme.alpha(0xFF0C0A0D, 0.55f + 0.3f * hv));
            if (on) {
                g.fill(fx + 2, y + size - 1, fx + size - 2, y + size, color);
            }
            NatureSign.draw(g, font(), value < 0 ? null : Nature.values()[value], value == ALL ? "全" : "忍", fx, y, size, on ? 1f : 0.55f + 0.45f * hv);
            screen.hit(fx, y, size, size, () -> {
                filter = value;
                scroll = 0;
            }, null);
            if (in) {
                screen.tip(value == ALL ? Component.translatable("screen.noirm.jutsu.filter.all") : value == NONE ? Component.translatable("screen.noirm.jutsu.filter.universal")
                        : Component.translatable(Nature.values()[value].translationKey()));
            }
            fx += size + 3;
        }
        gridX = x;
        gridY = y + size + 6;
        gridW = w;
        gridH = slotsY - 16 - gridY;
    }

    private JutsuCatalogPacket.Entry grid(GuiGraphics g, PowerPackets.SyncPowers powers, List<Tile> tiles, int mouseX, int mouseY) {
        if (tiles.isEmpty()) {
            Ui.wrap(g, font(), Component.translatable("screen.noirm.jutsu.none"), gridX, gridY + 4, gridW, gridY + gridH, Theme.TEXT_FAINT);
            rows = 0;
            return null;
        }
        int gap = 3, n = Math.max(4, (gridW - 4 + gap) / 31), size = (gridW - 5 - gap * (n - 1)) / n, high = size + 5 + gap;
        int known = (int) tiles.stream().filter(t -> t.known != null).count();
        int knownRows = (known + n - 1) / n;
        int band = known > 0 && known < tiles.size() ? 13 : 0; // "not learned yet"
        rows = knownRows + (tiles.size() - known + n - 1) / n;
        seenRows = Math.max(1, (gridH - band) / high);
        scroll = Mth.clamp(scroll, 0, Math.max(0, rows - seenRows));
        JutsuCatalogPacket.Entry under = null;
        g.enableScissor(gridX - 2, gridY - 2, gridX + gridW + 2, gridY + gridH);
        for (int i = 0; i < tiles.size(); i++) {
            Tile t = tiles.get(i);
            boolean mine = t.known != null;
            int at = mine ? i : i - known, row = at / n + (mine ? 0 : knownRows) - scroll;
            if (row < 0 || row > seenRows) {
                continue;
            }
            int x = gridX + at % n * (size + gap), y = gridY + row * high + (mine ? 0 : band);
            if (!mine && at == 0 && band > 0) {
                g.drawString(font(), Component.translatable("screen.noirm.arts.not_yet"), gridX, y - 11, Theme.TEXT_FAINT, false);
            }
            boolean in = Ui.in(mouseX, mouseY, x, y, size, size + 4) && mouseY < gridY + gridH, on = t.info.id().equals(chosen);
            float hv = screen.hover.get(HoverTracker.key(2, t.info.id().hashCode()), in);
            JutsuIcon.tile(g, t.info.id(), x, y, size, 0, mine ? 0.86f + 0.14f * hv : 0.32f + 0.15f * hv, on ? 1f : hv * 0.6f, mine ? 1f : 0.85f);
            if (on) {
                frame(g, x - 1, y - 1, size + 2, size + 2, 0xFFFFFFFF);
            }
            if (mine) {
                pips(g, t.known, x + 1, y + size + 1, size - 2);
                int slot = powers.loadout().indexOf(t.info.id().toString());
                if (slot >= 0) { // where it lies
                    String key = QuickBar.sign(slot / JutsuBook.PAGE) + (slot % JutsuBook.PAGE + 1);
                    int kw = font().width(key);
                    float s = 0.75f;
                    g.fill(x + size - Math.round(kw * s) - 3, y + 1, x + size - 1, y + 9, 0xD0000000);
                    g.pose().pushPose();
                    g.pose().translate(x + size - kw * s - 2, y + 2, 0);
                    g.pose().scale(s, s, 1);
                    g.drawString(font(), key, 0, 0, Theme.GOLD, false);
                    g.pose().popPose();
                }
            } else {
                lock(g, x + size / 2, y + size / 2);
            }
            if (in) {
                under = t.info;
            }
            ResourceLocation id = t.info.id();
            if (y + size <= gridY + gridH) {
                screen.hit(x, y, size, size + 4, () -> pick(id), null, mine ? id.toString() : null);
            }
        }
        g.disableScissor();
        Ui.scrollbar(g, gridX + gridW - 2, gridY, gridH, scroll, seenRows, rows, Theme.IRON);
        return under;
    }

    private void pick(ResourceLocation id) {
        long now = System.currentTimeMillis();
        if (id.equals(lastClick) && now - clickedAt < 320 && ClientPowers.entry(id.toString()) != null) { // twice: into the first empty slot
            for (int i = 0; i < JutsuBook.SLOTS; i++) {
                if (QuickBar.slot(i) == null) {
                    equip(i, id);
                    inHand = false;
                    return;
                }
            }
        }
        lastClick = id;
        clickedAt = now;
        choose(id, false);
    }

    static void frame(GuiGraphics g, int x, int y, int w, int h, int c) {
        g.fill(x + 1, y, x + w - 1, y + 1, c);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, c);
        g.fill(x, y + 1, x + 1, y + h - 1, c);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, c);
    }

    private static void lock(GuiGraphics g, int x, int y) {
        g.fill(x - 3, y - 1, x + 4, y + 4, 0xE0B8AEA0);
        g.fill(x - 2, y - 4, x - 1, y - 1, 0xE0B8AEA0);
        g.fill(x + 2, y - 4, x + 3, y - 1, 0xE0B8AEA0);
        g.fill(x - 1, y - 5, x + 2, y - 4, 0xE0B8AEA0);
        g.fill(x, y + 1, x + 1, y + 3, 0xFF1A1614);
    }

    /** How well it is known, as marks in a row. */
    static void pips(GuiGraphics g, PowerPackets.JutsuEntry known, int x, int y, int w) {
        int n = Math.max(1, known.maxMastery()), each = Math.max(1, (w - (n - 1)) / n);
        for (int i = 0; i < n; i++) {
            g.fill(x + i * (each + 1), y, x + i * (each + 1) + each, y + 2, i < known.mastery() ? Theme.GOLD : 0x90504840);
        }
    }

    // ------------------------------------------------------------------ the slots

    private void slots(GuiGraphics g, PowerPackets.SyncPowers powers, int mouseX, int mouseY) {
        int gap = 2, apart = Math.min(16, (width() - 20 - JutsuBook.SLOTS * (SLOT + gap)) / 3);
        int all = JutsuBook.SLOTS * (SLOT + gap) - gap + 3 * (apart - gap), x = (width() - all) / 2;
        float pulse = 0.5f + 0.5f * Mth.sin(System.currentTimeMillis() % 100000 / 220f);
        for (int i = 0; i < JutsuBook.SLOTS; i++) {
            int p = i / JutsuBook.PAGE;
            if (i % JutsuBook.PAGE == 0) {
                if (i > 0) {
                    x += apart - gap;
                }
                boolean top = p == QuickBar.page();
                g.drawString(font(), QuickBar.sign(p), x, slotsY - 10, top ? Theme.GOLD : Theme.TEXT_FAINT, true);
                int pw = JutsuBook.PAGE * (SLOT + gap) - gap;
                g.fill(x + 11, slotsY - 6, x + pw, slotsY - 5, top ? Theme.alpha(Theme.GOLD, 0.6f) : 0x50A09080);
                screen.hit(x, slotsY - 12, pw, 11, () -> QuickBar.turnTo(p), null);
            }
            slotX[i] = x;
            ResourceLocation id = QuickBar.slot(i);
            boolean in = Ui.in(mouseX, mouseY, x, slotsY, SLOT, SLOT), wants = inHand || screen.dragging;
            float hv = screen.hover.get(HoverTracker.key(3, i), in);
            JutsuIcon.tile(g, id, x, slotsY, SLOT, 0, 0.85f + 0.15f * hv, in ? 1f : 0, 1f);
            if (wants) {
                frame(g, x - 1, slotsY - 1, SLOT + 2, SLOT + 2, Theme.alpha(Theme.GOLD, in ? 1f : 0.25f + 0.3f * pulse));
            }
            g.drawString(font(), String.valueOf(i % JutsuBook.PAGE + 1), x + 2, slotsY + 2, id == null ? Theme.TEXT_FAINT : 0xFFFFFFFF, true);
            int slot = i;
            screen.hit(x, slotsY, SLOT, SLOT, () -> {
                if (inHand && chosen != null && !chosen.equals(QuickBar.slot(slot))) {
                    equip(slot, chosen);
                    inHand = false;
                } else if (QuickBar.slot(slot) != null) {
                    choose(QuickBar.slot(slot), false);
                    inHand = false;
                }
            }, () -> equip(slot, null), id == null ? null : id.toString());
            if (in && id != null && !screen.dragging) {
                screen.tip(Sharingan.jutsuName(id));
            }
            x += SLOT + gap;
        }
        Component hint = Component.translatable(inHand ? "screen.noirm.arts.hint.slot" : "screen.noirm.arts.hint.stage");
        if (height() > 250) {
            int l = left() + 14, room = width() - right() - 14 - l;
            String text = Ui.fit(font(), hint.getString(), room);
            g.drawString(font(), text, l + (room - font().width(text)) / 2, slotsY - 24, inHand ? Theme.GOLD : 0xB0A79E94, true);
        }
    }

    private static void equip(int slot, ResourceLocation id) {
        NoirmNetwork.sendToServer(new PowerPackets.EquipJutsu(slot, id == null ? "" : id.toString()));
    }

    @Override
    void dropped(String what, double mx, double my) {
        for (int i = 0; i < JutsuBook.SLOTS; i++) {
            if (Ui.in(mx, my, slotX[i] - 1, slotsY - 2, SLOT + 2, SLOT + 6)) {
                equip(i, ResourceLocation.tryParse(what));
                inHand = false;
                UiSounds.click();
                return;
            }
        }
        for (int i = 0; i < JutsuBook.SLOTS; i++) { // pulled out of its slot and let go of
            if (what.equals(String.valueOf(QuickBar.slot(i))) && my < slotsY - 14 && mx > left()) {
                equip(i, null);
                UiSounds.click();
                return;
            }
        }
    }

    // ------------------------------------------------------------------ what it is

    private void about(GuiGraphics g, JutsuCatalogPacket.Entry info, int x, int y, int w, int bottom, int mouseX, int mouseY) {
        PowerPackets.JutsuEntry known = ClientPowers.entry(info.id().toString());
        int color = JutsuIcon.color(info.id());
        y = screen.title(g, Sharingan.jutsuName(info.id()), x, y, w, color);
        Component nature = info.nature() >= 0 ? Component.translatable(Nature.values()[info.nature()].translationKey()) : Component.translatable("screen.noirm.jutsu.filter.universal");
        y = Ui.wrap(g, font(), Component.translatable("screen.noirm.jutsu.details.kind", info.rank(), nature), x, y, w, bottom, Theme.mix(color, 0xFFFFFFFF, 0.35f)) + 2;
        String key = "jutsu." + info.id().getNamespace() + "." + info.id().getPath().replace('/', '.') + ".about";
        Component what = I18n.exists(key) ? Component.translatable(key) : Component.translatable("screen.noirm.jutsu.behavior." + info.behavior());
        y = Ui.wrap(g, font(), what, x, y, w, bottom, Theme.TEXT) + 4;
        if (known != null) {
            g.drawString(font(), Component.translatable("screen.noirm.arts.mastery", known.mastery(), known.maxMastery()), x, y, Theme.GOLD, false);
            pips(g, known, x, y + 10, Math.min(w, 90));
            y += 17;
            if (known.copied()) {
                y = Ui.wrap(g, font(), Component.translatable("screen.noirm.arts.copied"), x, y, w, bottom, 0xFFE07060) + 1;
            }
        } else {
            y = Ui.wrap(g, font(), unlock(info), x, y, w, bottom, Theme.AMBER) + 1;
            Component scroll = ClientNatureTraining.scrollHint(info);
            if (scroll != null) {
                y = Ui.wrap(g, font(), scroll, x, y, w, bottom, 0xFFC8A870);
            }
            y += 3;
        }
        y = fact(g, x, y, w, bottom, "how", Component.translatable("screen.noirm.jutsu.cast." + cast(info.cast())));
        y = fact(g, x, y, w, bottom, "chakra", Component.literal(String.valueOf(Math.round(known != null ? known.cost() : info.chakraCost()))));
        y = fact(g, x, y, w, bottom, "rest", Component.literal(String.format(Locale.ROOT, "%.1f s", info.cooldown() / 20f))) + 4;
        // where it leads
        List<JutsuCatalogPacket.Entry> next = new ArrayList<>();
        for (JutsuCatalogPacket.Entry other : ClientJutsuCatalog.all()) {
            if (other.unlockAfter().equals(info.id().toString()) && ClientPowers.entry(other.id().toString()) == null && other.requires().isEmpty()) {
                next.add(other);
            }
        }
        if (!next.isEmpty() && y + 30 < bottom) {
            g.drawString(font(), Component.translatable("screen.noirm.arts.leads"), x, y, Theme.TEXT_DIM, false);
            y += 11;
            for (JutsuCatalogPacket.Entry other : next) {
                if (y + 18 > bottom) {
                    break;
                }
                boolean in = Ui.in(mouseX, mouseY, x, y, w, 18);
                if (in) {
                    g.fill(x - 2, y - 1, x + w, y + 17, 0x40FFFFFF);
                }
                JutsuIcon.tile(g, other.id(), x, y, 16, 0, in ? 1f : 0.6f, 0, 1f);
                Ui.text(g, font(), Sharingan.jutsuName(other.id()), x + 20, y, w - 22, in ? 0xFFFFFFFF : Theme.TEXT);
                Ui.small(g, font(), Component.translatable("screen.noirm.arts.at_mastery", other.unlockMastery()), x + 20, y + 9, Ui.smallScale(), Theme.TEXT_FAINT);
                screen.hit(x - 2, y - 1, w + 2, 18, () -> choose(other.id(), false), null);
                y += 19;
            }
        }
    }

    private int fact(GuiGraphics g, int x, int y, int w, int bottom, String key, Component value) {
        if (y + 10 > bottom) {
            return y;
        }
        Component name = Component.translatable("screen.noirm.arts.fact." + key);
        g.drawString(font(), name, x, y, Theme.TEXT_FAINT, false);
        int at = x + font().width(name) + 5;
        Ui.text(g, font(), value, at, y, w - (at - x), Theme.TEXT);
        return y + 11;
    }

    private static String cast(int cast) {
        return cast == CastType.CHARGE.ordinal() ? "charge" : cast == CastType.CHANNEL.ordinal() ? "channel" : "tap";
    }

    static Component unlock(JutsuCatalogPacket.Entry info) {
        if (info.unlockAfter().startsWith("stat:")) {
            return Component.translatable("screen.noirm.jutsu.unlock_stat", Component.translatable("stat.noirm." + info.unlockAfter().substring(5).toLowerCase(Locale.ROOT)), info.unlockMastery());
        }
        if (!info.unlockAfter().isEmpty()) {
            ResourceLocation after = ResourceLocation.tryParse(info.unlockAfter());
            return Component.translatable("screen.noirm.jutsu.unlock_after", after == null ? info.unlockAfter() : Sharingan.jutsuName(after), info.unlockMastery());
        }
        return Component.translatable("screen.noirm.jutsu.unlock_nature");
    }

    // ------------------------------------------------------------------ input

    @Override
    boolean clicked(double mx, double my, int button) {
        typing = false;
        if (button == 0) {
            inHand = false;
        }
        return false;
    }

    @Override
    boolean scrolled(double mx, double my, double delta) {
        if (mx > left() + 10) {
            return false;
        }
        scroll = Mth.clamp(scroll - (int) Math.signum(delta), 0, Math.max(0, rows - seenRows));
        return true;
    }

    @Override
    boolean key(int key) {
        if (typing) {
            if (key == GLFW.GLFW_KEY_BACKSPACE && !search.isEmpty()) {
                search = search.substring(0, search.length() - 1);
            } else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_ESCAPE) {
                typing = false;
                search = key == GLFW.GLFW_KEY_ESCAPE ? "" : search;
            }
            scroll = 0;
            return key != GLFW.GLFW_KEY_TAB;
        }
        if (key >= GLFW.GLFW_KEY_1 && key < GLFW.GLFW_KEY_1 + JutsuBook.PAGE && chosen != null && ClientPowers.entry(chosen.toString()) != null) {
            equip(QuickBar.page() * JutsuBook.PAGE + key - GLFW.GLFW_KEY_1, chosen);
            inHand = false;
            UiSounds.click();
            return true;
        }
        if (com.noirm.client.jutsu.QuickBar.WHEEL.getKey().getValue() == key) { // the same key turns the pages of slots as in a fight
            QuickBar.turnTo(QuickBar.page() + 1);
            return true;
        }
        if (key == GLFW.GLFW_KEY_SPACE) {
            screen.stage.again();
            return true;
        }
        return false;
    }

    @Override
    boolean typed(char c) {
        if (typing && c >= ' ' && search.length() < 24) {
            search += c;
            scroll = 0;
            return true;
        }
        return false;
    }
}
