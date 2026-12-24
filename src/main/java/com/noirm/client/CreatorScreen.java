package com.noirm.client;

import com.noirm.clan.ClanTrait;
import com.noirm.clan.Nature;
import com.noirm.client.ui.HoverTracker;
import com.noirm.client.ui.NoirmStyled;
import com.noirm.client.ui.ScreenMotion;
import com.noirm.client.ui.TabStrip;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.creator.CreatorData;
import com.noirm.creator.CreatorPackets;
import com.noirm.traits.Perk;
import com.noirm.traits.ProfileSync;
import net.minecraft.resources.ResourceLocation;
import java.util.Map;
import com.noirm.creator.PlayerLook;
import com.noirm.creator.PlayerLook.Dial;
import com.noirm.creator.PlayerLook.Slot;
import com.noirm.creator.PlayerLook.Tone;
import com.noirm.network.NoirmNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import org.joml.Quaternionf;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The character creation screen (blueprint §6), in the blueprint's "ash, iron and chakra" style,
 * drawn with the NOIRM kit: flat charcoal panels with one iron hairline, text tabs with a sliding
 * chakra underline, ash drifting up the screen; it fades in and out.
 *
 * <p>On the left, your character in 3D: drag to turn, scroll to zoom (each tab also eases the
 * camera toward what it edits). On the right, four tabs: Face, Body, Hair and Genetics. New
 * characters wear only their underwear (picked on Body): clothes are gear worn later.
 * Colours are picked from swatches and fine-tuned with hue / saturation / brightness bars.
 * Everything you change is a draft shown only on your screen until you confirm; the server
 * decides the genetics (clan rolls) and saves the look.
 */
public class CreatorScreen extends Screen implements NoirmStyled {
    // The kit's palette (the ninja look: lacquer, paper and ink), with the seal's red as this screen's accent.
    private static final int SOOT = Theme.darken(Theme.SURFACE, 0.7f);
    private static final int IRON = Theme.IRON;
    private static final int RAISED = Theme.RAISED;
    private static final int RAISED_HOVER = Theme.RAISED_HOVER;
    private static final int PAPER = Theme.TEXT;
    private static final int DIM = Theme.TEXT_DIM;
    private static final int FAINT = Theme.TEXT_FAINT;
    /** The selection colour: the seal's red, lifted so outlines read on dark paper. */
    private static final int CHAKRA = 0xFFE0554A;
    private static final int GOLD = Theme.GOLD;
    private static final int RED = Theme.RED;
    /** Talents (and their rerolls): the teal the talent count already uses. */
    private static final int TALENT = 0xFF7FD3C8;

    private static final int ROW = 13;
    private static final int LABEL_W = 66;

    private enum Tab {
        FACE("face", 1.75f), EYES("eyes", 2.3f), BODY("body", 1f), MARKS("marks", 1.25f), HAIR("hair", 1.6f),
        GENETICS("genetics", 1f), CLAN("clan", 1f), BIRTH("birth", 1f), ORIGIN("origin", 1f);

        final String key;
        final float zoom;

        Tab(String key, float zoom) {
            this.key = key;
            this.zoom = zoom;
        }
    }

    private record Hit(int x, int y, int w, int h, Runnable click, List<Component> tip) {
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    /** A draggable bar: value 0..1. */
    private record Bar(String id, int x, int y, int w, int h, Consumer<Float> set) {
        boolean contains(double mx, double my) {
            return mx >= x - 2 && mx < x + w + 2 && my >= y - 1 && my < y + h + 1;
        }
    }

    private CreatorPackets.State state;
    private PlayerLook draft;
    private Tab tab = Tab.FACE;
    private Tone activeTone = Tone.SKIN;
    /** How far each tab's body is scrolled (GUI px), and how tall it was last frame. */
    private final float[] scroll = new float[Tab.values().length];
    /** The clan roll list's first shown roll when there are more rolls than fit (wheel to scroll), and the count last seen. */
    private int rollScroll;
    private int rollsSeenLast = -1;
    private int contentHeight;
    private final List<Hit> hits = new ArrayList<>();
    private final List<Bar> bars = new ArrayList<>();
    private String dragBar;
    private boolean draggingView;
    private float yaw = 20f;
    private float zoom = 1f;
    private float zoomTarget = Tab.FACE.zoom;
    private boolean closing;
    private final List<float[]> ash = new ArrayList<>();
    private long lastFrame;
    private final RandomSource random = RandomSource.create();
    private final ScreenMotion motion = new ScreenMotion();
    private final TabStrip tabStrip = new TabStrip();
    private final HoverTracker hover = new HoverTracker();
    private String[] tabLabels;

    // layout
    private int vx;
    private int vy;
    private int vw;
    private int vh;
    private int px;
    private int pw;

    public CreatorScreen(CreatorPackets.State state) {
        super(Component.translatable("creator.noirm.title"));
        this.state = state;
        this.draft = ClientCreator.draft(state);
        applyClanColours();
    }

    /** The clan the draft's colours were last set for (so a clan's red hair is only the default). */
    private String colouredFor = "";

    /**
     * A newly chosen roll's clan sets the draft's hair (and eyes) to the clan's colours: Uzumaki red,
     * Hyūga pale eyes. Only when the clan changes, so the player's own pick afterwards stays.
     */
    private void applyClanColours() {
        if (!state.modeEnum().genetics() || state.rolls().isEmpty()) {
            return;
        }
        CreatorPackets.RollView roll = state.rolls().get(Mth.clamp(state.chosen(), 0, state.rolls().size() - 1));
        if (roll.colourKey().equals(colouredFor)) {
            return;
        }
        colouredFor = roll.colourKey(); // a new pair or new rolled colours (docs/WAVE_UNIQUE.md A.7)
        if (roll.skin() >= 0) {
            draft.setColor(Tone.SKIN, roll.skin());
        }
        if (roll.hair() >= 0) {
            draft.setColor(Tone.HAIR, roll.hair());
        }
        if (roll.eyes() >= 0) {
            draft.setColor(Tone.EYE, roll.eyes());
        }
    }

    /** The look shown on your character while the screen is open. */
    public PlayerLook draft() {
        return draft;
    }

    /** New rolls or a new mode from the server (the draft look is kept). */
    void update(CreatorPackets.State state) {
        this.state = state;
        if (!state.modeEnum().genetics() && tab == Tab.GENETICS && state.rolls().isEmpty()) {
            tab = Tab.FACE;
        }
        applyClanColours();
    }

    void closeFromServer() {
        closing = true;
        onClose();
    }

    private boolean held() {
        return state.held();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false; // handled in keyPressed
    }

    @Override
    protected void init() {
        int top = 32; // title, then the subtitle on its own line (no cut-off at 1280×720)
        int bottom = height - 24;
        vw = Mth.clamp((int) (width * 0.38f), 120, 220);
        vx = 8;
        vy = top;
        vh = bottom - top;
        px = vx + vw + 8;
        pw = width - px - 8;
        if (ash.isEmpty()) {
            for (int i = 0; i < 60; i++) {
                ash.add(newAsh(true));
            }
        }
        tabLabels = new String[Tab.values().length];
        for (Tab t : Tab.values()) {
            tabLabels[t.ordinal()] = Component.translatable("creator.noirm.tab." + t.key).getString();
        }
        if (!motion.started()) {
            motion.open();
        }
    }

    @Override
    public void tick() {
        motion.tick();
    }

    // ================================================================ drawing

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        hits.clear();
        bars.clear();
        long now = net.minecraft.Util.getMillis();
        float dt = lastFrame == 0 ? 0f : Math.min(100f, now - lastFrame) / 16.6f;
        lastFrame = now;
        zoom += (zoomTarget - zoom) * Math.min(1f, 0.15f * dt);

        g.fill(0, 0, width, height, Theme.fade(SOOT, motion.visibility()));
        // a faint shoji lattice across the background
        int lattice = Theme.fade(Theme.mix(SOOT, Theme.HAIRLINE, 0.35f), motion.visibility());
        for (int lx = 24; lx < width; lx += 48) {
            g.fill(lx, 0, lx + 1, height, lattice);
        }
        for (int ly = 30; ly < height; ly += 64) {
            g.fill(0, ly, width, ly + 1, lattice);
        }
        motion.begin(g);
        drawAsh(g, dt, false);
        drawHeader(g, mouseX, mouseY);
        drawViewport(g, mouseX, mouseY);
        panel(g, px, vy, pw, vh);
        drawTabs(g, mouseX, mouseY);
        int top = contentTop();
        int bottom = contentBottom();
        boolean scrolls = tab != Tab.GENETICS && tab != Tab.CLAN && tab != Tab.ORIGIN && tab != Tab.BIRTH;
        int max = Math.max(0, contentHeight - (bottom - top));
        scroll[tab.ordinal()] = Mth.clamp(scroll[tab.ordinal()], 0, max);
        int cy = top - (scrolls ? Math.round(scroll[tab.ordinal()]) : 0);
        int firstHit = hits.size();
        int firstBar = bars.size();
        motion.beginContent(g);
        if (scrolls) {
            g.enableScissor(px + 1, top - 1, px + pw - 1, bottom);
        }
        int end = switch (tab) {
            case FACE -> drawFace(g, cy, mouseX, mouseY);
            case EYES -> drawEyes(g, cy, mouseX, mouseY);
            case BODY -> drawBody(g, cy, mouseX, mouseY);
            case MARKS -> drawMarks(g, cy, mouseX, mouseY);
            case HAIR -> drawHair(g, cy, mouseX, mouseY);
            case GENETICS -> {
                drawGenetics(g, cy, mouseX, mouseY);
                yield cy;
            }
            case CLAN -> {
                drawClan(g, cy, mouseX, mouseY);
                yield cy;
            }
            case BIRTH -> {
                drawBirthTab(g, cy, mouseX, mouseY);
                yield cy;
            }
            case ORIGIN -> {
                drawOrigin(g, cy, mouseX, mouseY);
                yield cy;
            }
        };
        if (scrolls) {
            g.disableScissor();
            contentHeight = end - cy;
            clipHits(firstHit, firstBar, top, bottom);
            if (max > 0) {
                Ui.scrollbar(g, px + pw - 3, top, bottom - top, Math.round(scroll[tab.ordinal()]), bottom - top, contentHeight, Theme.IRON);
            }
        }
        motion.endContent(g);
        drawFooter(g, mouseX, mouseY);
        drawAsh(g, 0f, true); // a few embers in front
        motion.end(g);
        if (motion.closing()) {
            return;
        }
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit hit = hits.get(i);
            if (hit.tip() != null && !hit.tip().isEmpty() && hit.contains(mouseX, mouseY)) {
                List<FormattedCharSequence> lines = new ArrayList<>();
                for (Component line : hit.tip()) {
                    lines.addAll(font.split(line, 200));
                }
                g.renderTooltip(font, lines, mouseX, mouseY);
                break;
            }
        }
    }

    /** The options panel: the kit's panel. */
    private void panel(GuiGraphics g, int x, int y, int w, int h) {
        Ui.panel(g, x, y, w, h);
    }

    private int contentTop() {
        return vy + 26;
    }

    private int contentBottom() {
        return vy + vh - 9;
    }

    /** Hit boxes and bars drawn in the scrolled body are cut to what shows (and dropped when scrolled away). */
    private void clipHits(int firstHit, int firstBar, int top, int bottom) {
        for (int i = hits.size() - 1; i >= firstHit; i--) {
            Hit h = hits.get(i);
            int y0 = Math.max(h.y(), top);
            int y1 = Math.min(h.y() + h.h(), bottom);
            if (y1 <= y0) {
                hits.remove(i);
            } else if (y0 != h.y() || y1 != h.y() + h.h()) {
                hits.set(i, new Hit(h.x(), y0, h.w(), y1 - y0, h.click(), h.tip()));
            }
        }
        for (int i = bars.size() - 1; i >= firstBar; i--) {
            Bar b = bars.get(i);
            if (b.y() < top || b.y() + b.h() > bottom) {
                bars.remove(i);
            }
        }
    }

    /**
     * The title, and the subtitle on its own line below it (they used to share one line and the
     * subtitle was cut at 1280×720). If the subtitle still doesn't fit, it's cut and shown whole
     * as a tooltip.
     */
    private void drawHeader(GuiGraphics g, int mouseX, int mouseY) {
        // the title on a red brush swash, a hanko seal before it
        int tw = font.width(title);
        com.noirm.client.ui.Skin.swash(g, 20, 4, tw + 22, 15);
        Ui.seal(g, font, 6, 5, "忍", Theme.SEAL);
        g.drawString(font, title, 26, 8, PAPER, true);
        String key = switch (state.modeEnum()) {
            case APPEARANCE -> "creator.noirm.subtitle.appearance";
            case FULL -> "creator.noirm.subtitle.full";
            default -> "creator.noirm.subtitle.first_join";
        };
        Component sub = Component.translatable(key);
        int max = width - 20;
        g.drawString(font, cut(sub, max), 10, 19, DIM, false);
        if (font.width(sub) > max) {
            hits.add(new Hit(10, 19, max, 9, null, List.of(sub)));
        }
    }

    // ---------------------------------------------------------------- the 3D view

    private void drawViewport(GuiGraphics g, int mouseX, int mouseY) {
        Ui.panel(g, vx, vy, vw, vh);
        Player player = Minecraft.getInstance().player;
        // floor glow: a faint warm lantern light under the feet
        int floorY = vy + vh - 14;
        g.fillGradient(vx + 7, floorY - 30, vx + vw - 7, vy + vh - 7, 0x00000000, 0x30E0803A);
        if (player != null) {
            float height = draft.height();
            float base = vh * 0.41f; // not divided by height: taller characters look taller
            float scale = base * zoom;
            float focus = Mth.lerp(Mth.clamp((zoom - 1f) / 0.7f, 0f, 1f), 0.95f, 1.6f) * height;
            int cx = vx + vw / 2;
            int cyCenter = vy + vh / 2 + 6;
            int feetY = (int) (cyCenter + focus * scale * 0.9375f);
            g.enableScissor(vx + 7, vy + 7, vx + vw - 7, vy + vh - 7);
            renderCharacter(g, cx, feetY, (int) scale, player);
            g.disableScissor();
        }
        Component hint = Component.translatable("creator.noirm.hint.view");
        Component shownHint = cut(hint, vw - 18);
        g.drawString(font, shownHint, vx + vw / 2 - font.width(shownHint) / 2, vy + vh - 17, FAINT, false);
        String h = String.format("%.2f×", draft.height());
        g.drawString(font, h, vx + vw - 10 - font.width(h), vy + 10, DIM, false);
    }

    /** Like {@link InventoryScreen#renderEntityInInventoryFollowsAngle}, but turned by our yaw. */
    private void renderCharacter(GuiGraphics g, int x, int y, int scale, Player player) {
        Quaternionf pose = new Quaternionf().rotateZ((float) Math.PI);
        Quaternionf camera = new Quaternionf().rotateX(-6f * Mth.DEG_TO_RAD);
        pose.mul(camera);
        float bodyRot = player.yBodyRot;
        float bodyRotO = player.yBodyRotO;
        float yRot = player.getYRot();
        float yRotO = player.yRotO;
        float xRot = player.getXRot();
        float xRotO = player.xRotO;
        float headO = player.yHeadRotO;
        float head = player.yHeadRot;
        float facing = 180f + yaw;
        player.yBodyRot = facing;
        player.yBodyRotO = facing;
        player.setYRot(facing);
        player.yRotO = facing;
        player.setXRot(0f);
        player.xRotO = 0f;
        player.yHeadRot = facing;
        player.yHeadRotO = facing;
        try {
            InventoryScreen.renderEntityInInventory(g, x, y, scale, pose, camera, player);
        } finally {
            player.yBodyRot = bodyRot;
            player.yBodyRotO = bodyRotO;
            player.setYRot(yRot);
            player.yRotO = yRotO;
            player.setXRot(xRot);
            player.xRotO = xRotO;
            player.yHeadRotO = headO;
            player.yHeadRot = head;
        }
    }

    // ---------------------------------------------------------------- tabs

    /** Text tabs with a chakra underline that slides to the active one. */
    private void drawTabs(GuiGraphics g, int mouseX, int mouseY) {
        tabStrip.draw(g, font, px + 11, vy + 9, pw - 22, tabLabels, tab.ordinal(), new int[]{CHAKRA}, mouseX, mouseY);
    }

    private void selectTab(Tab t) {
        if (t != tab) {
            motion.tabChanged();
        }
        tab = t;
        zoomTarget = t.zoom;
        activeTone = switch (t) {
            case FACE, BODY -> Tone.SKIN;
            case EYES -> Tone.EYE;
            case MARKS -> Tone.PAINT;
            case HAIR -> Tone.HAIR;
            case GENETICS, CLAN, BIRTH, ORIGIN -> activeTone;
        };
    }

    private int drawFace(GuiGraphics g, int y, int mx, int my) {
        y = colorGrid(g, y, Tone.SKIN, mx, my);
        y = section(g, y, "creator.noirm.section.features");
        y = option(g, y, Slot.BROWS, mx, my);
        y = option(g, y, Slot.NOSE, mx, my);
        y = option(g, y, Slot.JAW, mx, my);
        y = option(g, y, Slot.MOUTH, mx, my);
        y = option(g, y, Slot.LIPS, mx, my);
        if (draft.get(Slot.LIPS) > 0) {
            y = color(g, y, Tone.LIPS, mx, my);
        }
        y = option(g, y, Slot.BEARD, mx, my);
        y = option(g, y, Slot.EXPRESSION, mx, my);
        y = option(g, y, Slot.AGE, mx, my);
        y = option(g, y, Slot.BROW_COLOUR, mx, my);
        if (draft.get(Slot.BROW_COLOUR) > 0) {
            y = color(g, y, Tone.BROW, mx, my);
        }
        y = dial(g, y, Dial.NOSE_HEIGHT, mx, my);
        y = dial(g, y, Dial.MOUTH_HEIGHT, mx, my);
        y = section(g, y, "creator.noirm.section.worn");
        y = option(g, y, Slot.EYEWEAR, mx, my);
        y = option(g, y, Slot.EARRINGS, mx, my);
        return fineTune(g, y + 4, mx, my);
    }

    private int drawEyes(GuiGraphics g, int y, int mx, int my) {
        y = eyeShapes(g, y, mx, my);
        y = pupils(g, y, mx, my);
        y = colorGrid(g, y, Tone.EYE, mx, my);
        y = option(g, y, Slot.IRIS, mx, my);
        y = option(g, y, Slot.ODD_EYE, mx, my);
        if (draft.get(Slot.ODD_EYE) > 0) {
            y = color(g, y, Tone.EYE2, mx, my);
        }
        y = option(g, y, Slot.LASHES, mx, my);
        y = option(g, y, Slot.EYE_DETAIL, mx, my);
        y = dial(g, y, Dial.EYE_SIZE, mx, my);
        y = dial(g, y, Dial.EYE_HEIGHT, mx, my);
        y = dial(g, y, Dial.EYE_SPACE, mx, my);
        return fineTune(g, y + 4, mx, my);
    }

    private int drawBody(GuiGraphics g, int y, int mx, int my) {
        y = colorGrid(g, y, Tone.SKIN, mx, my);
        y = section(g, y, "creator.noirm.section.build");
        y = option(g, y, Slot.FRAME, mx, my);
        y = dial(g, y, Dial.WIDTH, mx, my);
        y = dial(g, y, Dial.MUSCLE, mx, my);
        y = heightRow(g, y, mx, my);
        y = section(g, y, "creator.noirm.section.underwear");
        y = option(g, y, Slot.UNDERWEAR, mx, my);
        y = color(g, y, Tone.UNDERWEAR, mx, my);
        y = option(g, y, Slot.WRAPS, mx, my);
        if (draft.get(Slot.WRAPS) > 0) {
            y = option(g, y, Slot.WRAP_STYLE, mx, my);
            y = color(g, y, Tone.WRAP, mx, my);
        }
        y = option(g, y, Slot.NAILS, mx, my);
        if (draft.get(Slot.NAILS) > 0) {
            y = color(g, y, Tone.NAILS, mx, my);
        }
        y = fineTune(g, y + 4, mx, my);
        for (FormattedCharSequence line : font.split(Component.translatable("creator.noirm.underwear_note"), pw - 22)) {
            g.drawString(font, line, px + 11, y, FAINT, false);
            y += 10;
        }
        return y;
    }

    private int drawMarks(GuiGraphics g, int y, int mx, int my) {
        y = section(g, y, "creator.noirm.section.scars");
        y = upToThree(g, y, mx, my, Slot.SCAR, Slot.SCAR2, Slot.SCAR3);
        y = option(g, y, Slot.MARKING, mx, my);
        y = option(g, y, Slot.WEATHERING, mx, my);
        y = section(g, y, "creator.noirm.section.paint");
        y = upToThree(g, y, mx, my, Slot.FACE_PAINT, Slot.FACE_PAINT2, Slot.FACE_PAINT3);
        y = upToThree(g, y, mx, my, Slot.TATTOO, Slot.TATTOO2, Slot.TATTOO3);
        y = colorGrid(g, y, Tone.PAINT, mx, my);
        return fineTune(g, y + 4, mx, my);
    }

    private int drawHair(GuiGraphics g, int y, int mx, int my) {
        y = hairStyles(g, y, mx, my);
        y = option(g, y, Slot.HAIR_FRINGE, mx, my);
        y = dial(g, y, Dial.HAIR_LENGTH, mx, my);
        y = option(g, y, Slot.HAIR_VOLUME, mx, my);
        y = colorGrid(g, y, Tone.HAIR, mx, my);
        y = section(g, y, "creator.noirm.section.dye");
        y = option(g, y, Slot.HAIR_DYE, mx, my);
        if (draft.get(Slot.HAIR_DYE) > 0) {
            y = colorGrid(g, y, Tone.HAIR2, mx, my);
        } else {
            g.drawString(font, cut(Component.translatable("creator.noirm.dye_note"), pw - 22), px + 11, y + 1, FAINT, false);
            y += 12;
        }
        return fineTune(g, y + 2, mx, my);
    }

    /** A choice you can make up to three times: the next row shows once the one before is used. */
    private int upToThree(GuiGraphics g, int y, int mx, int my, Slot... slots) {
        for (int i = 0; i < slots.length; i++) {
            if (i == 0 || draft.get(slots[i - 1]) > 0 || draft.get(slots[i]) > 0) {
                y = option(g, y, slots[i], mx, my);
            }
        }
        return y;
    }

    /** A slider in steps: "Label  ‹ ---|--- ›". Click a place on the bar, or the arrows. */
    private int dial(GuiGraphics g, int y, Dial dial, int mx, int my) {
        int x = px + 11;
        int right = px + pw - 11;
        boolean over = mx >= x && mx < right && my >= y && my < y + ROW - 1;
        float hv = this.hover.get(HoverTracker.key(8, dial.ordinal()), over);
        g.drawString(font, cut(Component.translatable("creator.noirm.dial." + dial.key()), LABEL_W - 4), x, y + 2, Theme.mix(DIM, PAPER, hv * 0.6f), false);
        int bx = x + LABEL_W;
        int bw = right - bx;
        g.fill(bx, y, bx + bw, y + ROW - 2, Theme.mix(RAISED, RAISED_HOVER, hv));
        g.drawString(font, "‹", bx + 4, y + 2, Theme.mix(FAINT, DIM, hv), false);
        g.drawString(font, "›", bx + bw - 7, y + 2, Theme.mix(FAINT, DIM, hv), false);
        int value = draft.dial(dial);
        int steps = Dial.REACH * 2 + 1;
        int from = bx + 14;
        int step = Math.max(2, (bw - 28) / steps);
        int mid = y + (ROW - 2) / 2;
        g.fill(from, mid, from + step * steps, mid + 1, IRON);
        for (int i = 0; i < steps; i++) {
            int cx = from + i * step + step / 2;
            boolean here = i - Dial.REACH == value;
            g.fill(cx, mid - (here ? 3 : i == Dial.REACH ? 2 : 1), cx + (here ? 2 : 1), mid + (here ? 4 : i == Dial.REACH ? 3 : 2), here ? CHAKRA : IRON);
            int to = i - Dial.REACH;
            hits.add(new Hit(from + i * step, y, step, ROW - 2, () -> setDial(dial, to), null));
        }
        hits.add(new Hit(bx, y, 13, ROW - 2, () -> setDial(dial, value - 1), null));
        hits.add(new Hit(bx + bw - 13, y, 13, ROW - 2, () -> setDial(dial, value + 1), null));
        return y + ROW;
    }

    private void setDial(Dial dial, int value) {
        draft.setDial(dial, value);
        changed();
    }

    /** A small upper-case section label with a rule (the kit's section header). */
    private int section(GuiGraphics g, int y, String key) {
        return Ui.section(g, font, px + 11, y + 3, pw - 22, Component.translatable(key), FAINT) - 1;
    }

    private static final net.minecraft.resources.ResourceLocation HAIR_ICONS = com.noirm.Noirm.id("textures/gui/hair_styles.png");
    private static final int ICON = 48;
    private static final int ICON_COLS = 8;
    private static final int ICON_ROWS = (Slot.HAIR.size() + ICON_COLS - 1) / ICON_COLS;

    /**
     * Every hair style as a small picture (drawn by tools/skingen/gen_hair.py, tinted with the chosen colour),
     * in a grid; the chosen one outlined, its name on hover.
     */
    private int hairStyles(GuiGraphics g, int y, int mx, int my) {
        int x = px + 11;
        int w = pw - 22;
        int count = Slot.HAIR.size();
        int tile = Mth.clamp(w / 8 - 2, 18, 30);   // big enough to read each style
        int cols = Math.max(1, (w + 2) / (tile + 2));
        int rows = (count + cols - 1) / cols;
        int current = draft.get(Slot.HAIR);
        int rgb = draft.color(Tone.HAIR);
        // The pictures are dark strands on a dark tile: lift the tint well toward white so every
        // style's shape reads, while keeping a hint of the chosen colour.
        float r = 0.6f + 0.4f * ((rgb >> 16) & 0xFF) / 255f;
        float gr = 0.6f + 0.4f * ((rgb >> 8) & 0xFF) / 255f;
        float b = 0.6f + 0.4f * (rgb & 0xFF) / 255f;
        for (int i = 0; i < count; i++) {
            int tx = x + (i % cols) * (tile + 2);
            int ty = y + (i / cols) * (tile + 2);
            boolean over = mx >= tx && mx < tx + tile && my >= ty && my < ty + tile;
            float hv = hover.get(HoverTracker.key(5, i), over);
            g.fill(tx, ty, tx + tile, ty + tile, Theme.mix(RAISED, RAISED_HOVER, hv));
            int u = (i % ICON_COLS) * ICON;
            int v = (i / ICON_COLS) * ICON;
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            g.setColor(r, gr, b, 1f);
            g.blit(HAIR_ICONS, tx + 1, ty + 1, tile - 2, tile - 2, u, v, ICON, ICON, ICON * ICON_COLS, ICON * ICON_ROWS);
            g.setColor(1f, 1f, 1f, 1f);
            if (i == current) {
                g.renderOutline(tx - 1, ty - 1, tile + 2, tile + 2, CHAKRA);
            } else if (over) {
                g.renderOutline(tx - 1, ty - 1, tile + 2, tile + 2, DIM);
            }
            int index = i;
            hits.add(new Hit(tx, ty, tile, tile, () -> {
                draft.set(Slot.HAIR, index);
                changed();
            }, List.of(Component.translatable(Slot.HAIR.translationKey(i)))));
        }
        return y + rows * (tile + 2) + 3;
    }

    /** All of a tone's swatches in wrapped rows (the hair's 40), and the current colour at the end. */
    private int colorGrid(GuiGraphics g, int y, Tone tone, int mx, int my) {
        int x = px + 11;
        Component label = Component.translatable("creator.noirm.tone." + tone.key());
        g.drawString(font, cut(label, LABEL_W - 4), x, y + 1, tone == activeTone ? CHAKRA : DIM, false);
        hits.add(new Hit(x, y, LABEL_W, 10, () -> activeTone = tone, null));
        int sx = x + LABEL_W;
        int size = 8;
        int cols = Math.max(1, (px + pw - 11 - sx) / (size + 1));
        int[] palette = tone.palette();
        int current = draft.color(tone);
        boolean inPalette = false;
        for (int i = 0; i <= palette.length; i++) {
            int cx = sx + (i % cols) * (size + 1);
            int cy = y + (i / cols) * (size + 1);
            boolean custom = i == palette.length;
            int c = custom ? current : palette[i];
            g.fill(cx, cy, cx + size, cy + size, 0xFF000000 | c);
            boolean over = mx >= cx && mx < cx + size && my >= cy && my < cy + size;
            if (!custom && c == current) {
                inPalette = true;
                g.renderOutline(cx - 1, cy - 1, size + 2, size + 2, PAPER);
            } else if (custom) {
                g.renderOutline(cx - 1, cy - 1, size + 2, size + 2, inPalette ? IRON : PAPER);
            } else if (over) {
                g.renderOutline(cx - 1, cy - 1, size + 2, size + 2, DIM);
            }
            if (custom) {
                hits.add(new Hit(cx, cy, size, size, () -> activeTone = tone,
                        List.of(Component.literal(String.format("#%06X", current)), Component.translatable("creator.noirm.custom_color"))));
            } else {
                hits.add(new Hit(cx, cy, size, size, () -> {
                    draft.setColor(tone, c);
                    activeTone = tone;
                    changed();
                }, null));
            }
        }
        int rows = (palette.length + 1 + cols - 1) / cols;
        return y + rows * (size + 1) + 3;
    }

    /**
     * The eye shapes as chips in rows, each showing the eye itself (the in-game high-detail atlas, in your eye
     * colour and with your pupil).
     */
    private int eyeShapes(GuiGraphics g, int y, int mx, int my) {
        int x = px + 11;
        int right = px + pw - 11;
        g.drawString(font, cut(Component.translatable("creator.noirm.slot.eyes"), LABEL_W - 4), x, y + 5, DIM, false);
        int bx = x + LABEL_W;
        int n = Slot.EYES.size();
        int cw = 30;
        int cols = Math.max(1, (right - bx + 2) / (cw + 2));
        cw = (right - bx - (cols - 1) * 2) / cols;
        int ch = 18;
        int current = draft.get(Slot.EYES);
        int pupil = draft.get(Slot.PUPIL);
        for (int i = 0; i < n; i++) {
            int cx = bx + (i % cols) * (cw + 2);
            int cy = y + (i / cols) * (ch + 2);
            boolean over = mx >= cx && mx < cx + cw && my >= cy && my < cy + ch;
            float hv = hover.get(HoverTracker.key(6, i), over);
            eyeChip(g, cx, cy, cw, ch, Slot.EYES.option(i), pupil, hv, i == current);
            int index = i;
            hits.add(new Hit(cx, cy, cw, ch, () -> {
                draft.set(Slot.EYES, index);
                changed();
            }, List.of(Component.translatable(Slot.EYES.translationKey(index)))));
        }
        return y + ((n + cols - 1) / cols) * (ch + 2) + 2;
    }

    /** The pupils as chips: your eye shape with each pupil. */
    private int pupils(GuiGraphics g, int y, int mx, int my) {
        int x = px + 11;
        int right = px + pw - 11;
        g.drawString(font, cut(Component.translatable("creator.noirm.slot.pupil"), LABEL_W - 4), x, y + 5, DIM, false);
        int bx = x + LABEL_W;
        int n = Slot.PUPIL.size();
        int cw = Math.max(16, (right - bx - (n - 1) * 2) / n);
        int ch = 18;
        int current = draft.get(Slot.PUPIL);
        String shape = draft.id(Slot.EYES);
        for (int i = 0; i < n; i++) {
            int cx = bx + i * (cw + 2);
            boolean over = mx >= cx && mx < cx + cw && my >= y && my < y + ch;
            float hv = hover.get(HoverTracker.key(7, i), over);
            eyeChip(g, cx, y, cw, ch, shape, i, hv, i == current);
            int index = i;
            hits.add(new Hit(cx, y, cw, ch, () -> {
                draft.set(Slot.PUPIL, index);
                changed();
            }, List.of(Component.translatable(Slot.PUPIL.translationKey(index)))));
        }
        return y + ch + 3;
    }

    /** One eye as the face painter draws it on your face. */
    private void eyeChip(GuiGraphics g, int cx, int cy, int cw, int ch, String shape, int pupil, float hv, boolean chosen) {
        g.fill(cx, cy, cx + cw, cy + ch, Theme.mix(Theme.RAISED, Theme.RAISED_HOVER, hv));
        net.minecraft.resources.ResourceLocation face = FaceChips.eye(draft, shape, Slot.PUPIL.option(pupil));
        if (face != null) {
            int w = cw - 2;
            int h = ch - 2;
            float sw = 28f; // of the face's 64 pixels: one eye and its brow
            float sh = Math.min(26f, sw * h / w);
            g.blit(face, cx + 1, cy + 1, w, h, 3f, 36f - sh * 0.55f, (int) sw, (int) sh, 64, 64);
        }
        if (chosen) {
            g.renderOutline(cx - 1, cy - 1, cw + 2, ch + 2, CHAKRA);
        }
    }

    /** "Label   <  value  >": click the arrows (or scroll over the row) to change it. */
    private int option(GuiGraphics g, int y, Slot slot, int mx, int my) {
        int x = px + 11;
        int right = px + pw - 11;
        boolean hover = mx >= x && mx < right && my >= y && my < y + ROW - 1;
        float hv = this.hover.get(HoverTracker.key(1, slot.ordinal()), hover);
        g.drawString(font, cut(Component.translatable("creator.noirm.slot." + slot.key()), LABEL_W - 4), x, y + 2,
                Theme.mix(DIM, PAPER, hv * 0.6f), false);
        int value = draft.get(slot);
        if (slot.canMirror() && (value > 0 || slot == Slot.HAIR)) { // the other side of the body
            right -= 14;
            boolean overSwap = mx >= right + 2 && mx < right + 14 && my >= y && my < y + ROW - 2;
            g.fill(right + 2, y, right + 14, y + ROW - 2, Theme.mix(RAISED, RAISED_HOVER, overSwap ? 1f : 0f));
            g.drawString(font, "⇄", right + 5, y + 2, draft.mirrored(slot) ? CHAKRA : overSwap ? PAPER : DIM, false);
            hits.add(new Hit(right + 2, y, 12, ROW - 2, () -> {
                draft.setMirrored(slot, !draft.mirrored(slot));
                changed();
            }, List.of(Component.translatable("creator.noirm.mirror"))));
        }
        int bx = x + LABEL_W;
        int bw = right - bx;
        g.fill(bx, y, bx + bw, y + ROW - 2, Theme.mix(RAISED, RAISED_HOVER, hv));
        Component text = cut(Component.translatable(slot.translationKey(value)), bw - 24);
        g.drawString(font, text, bx + bw / 2 - font.width(text) / 2, y + 2, PAPER, false);
        boolean overLeft = hover && mx < bx + bw / 2;
        g.drawString(font, "‹", bx + 4, y + 2, Theme.mix(FAINT, overLeft ? CHAKRA : DIM, hv), false);
        g.drawString(font, "›", bx + bw - 7, y + 2, Theme.mix(FAINT, !overLeft ? CHAKRA : DIM, hv), false);
        String count = (value + 1) + "/" + slot.size();
        hits.add(new Hit(bx, y, bw / 2, ROW - 2, () -> change(slot, -1),
                List.of(Component.translatable("creator.noirm.option_tip", count))));
        hits.add(new Hit(bx + bw / 2, y, bw - bw / 2, ROW - 2, () -> change(slot, 1),
                List.of(Component.translatable("creator.noirm.option_tip", count))));
        return y + ROW;
    }

    private void change(Slot slot, int step) {
        draft.set(slot, draft.get(slot) + step);
        changed();
    }

    /** "Label  ■■■■■■…": swatches; the chosen one is outlined. Clicking makes it the fine-tuned colour. */
    private int color(GuiGraphics g, int y, Tone tone, int mx, int my) {
        int x = px + 11;
        boolean active = tone == activeTone;
        Component label = Component.translatable("creator.noirm.tone." + tone.key());
        g.drawString(font, cut(label, LABEL_W - 4), x, y + 2, active ? CHAKRA : DIM, false);
        hits.add(new Hit(x, y, LABEL_W, ROW - 1, () -> activeTone = tone, null));
        int sx = x + LABEL_W;
        int current = draft.color(tone);
        int[] palette = tone.palette();
        int size = 9;
        int room = (px + pw - 11 - sx) / (size + 1);
        boolean inPalette = false;
        for (int i = 0; i < palette.length && i < room - 1; i++) {
            int c = palette[i];
            int cx = sx + i * (size + 1);
            g.fill(cx, y + 1, cx + size, y + 1 + size, 0xFF000000 | c);
            if (c == current) {
                inPalette = true;
                g.renderOutline(cx - 1, y, size + 2, size + 2, PAPER);
            } else if (mx >= cx && mx < cx + size && my >= y + 1 && my < y + 1 + size) {
                g.renderOutline(cx - 1, y, size + 2, size + 2, DIM);
            }
            hits.add(new Hit(cx, y + 1, size, size, () -> {
                draft.setColor(tone, c);
                activeTone = tone;
                changed();
            }, null));
        }
        // the current colour (custom ones show here)
        int cx = sx + Math.min(palette.length, room - 1) * (size + 1) + 2;
        if (cx + size <= px + pw - 6) {
            g.fill(cx, y + 1, cx + size, y + 1 + size, 0xFF000000 | current);
            g.renderOutline(cx - 1, y, size + 2, size + 2, inPalette ? IRON : PAPER);
            hits.add(new Hit(cx, y + 1, size, size, () -> activeTone = tone,
                    List.of(Component.literal(String.format("#%06X", current)))));
        }
        return y + ROW;
    }

    /** Hue / saturation / brightness bars for the active colour. */
    private int fineTune(GuiGraphics g, int y, int mx, int my) {
        Tone tone = activeTone;
        int x = px + 11;
        Ui.section(g, font, x, y, pw - 22, Component.translatable("creator.noirm.fine_tune",
                Component.translatable("creator.noirm.tone." + tone.key())), FAINT);
        y += 11;
        float[] hsv = hsv(draft.color(tone));
        String[] names = {"creator.noirm.hue", "creator.noirm.saturation", "creator.noirm.brightness"};
        for (int i = 0; i < 3; i++) {
            int bx = x + LABEL_W;
            int bw = px + pw - 11 - bx;
            g.drawString(font, cut(Component.translatable(names[i]), LABEL_W - 4), x, y, DIM, false);
            int segments = 24;
            for (int s = 0; s < segments; s++) {
                float t = (s + 0.5f) / segments;
                float[] c = hsv.clone();
                c[i] = t;
                int x0 = bx + bw * s / segments;
                int x1 = bx + bw * (s + 1) / segments;
                g.fill(x0, y + 2, x1, y + 6, 0xFF000000 | Mth.hsvToRgb(c[0], c[1], c[2]));
            }
            int knob = bx + (int) (hsv[i] * (bw - 1));
            g.fill(knob - 1, y, knob + 2, y + 8, PAPER);
            int channel = i;
            bars.add(new Bar("hsv" + i, bx, y, bw, 8, v -> {
                float[] now = hsv(draft.color(tone));
                now[channel] = v;
                draft.setColor(tone, Mth.hsvToRgb(now[0], now[1], Math.max(0.02f, now[2])));
                changed();
            }));
            y += 10;
        }
        return y + 4;
    }

    private int heightRow(GuiGraphics g, int y, int mx, int my) {
        int x = px + 11;
        g.drawString(font, cut(Component.translatable("creator.noirm.height"), LABEL_W - 4), x, y + 2, DIM, false);
        int bx = x + LABEL_W;
        int bw = px + pw - 11 - bx - 30;
        float t = (draft.height() - PlayerLook.MIN_HEIGHT) / (PlayerLook.MAX_HEIGHT - PlayerLook.MIN_HEIGHT);
        int mid = bx + bw / 2;
        g.fill(mid, y + 2, mid + 1, y + 8, FAINT);
        Ui.slider(g, bx, y + 1, bw, t, CHAKRA, hover.get(HoverTracker.key(2, 0), mx >= bx && mx < bx + bw && my >= y && my < y + ROW - 1));
        g.drawString(font, String.format("%.2f×", draft.height()), bx + bw + 5, y + 2, PAPER, false);
        bars.add(new Bar("height", bx, y + 1, bw, 8, v -> {
            draft.setHeight(Math.round(Mth.lerp(v, PlayerLook.MIN_HEIGHT, PlayerLook.MAX_HEIGHT) * 100f) / 100f);
            changed();
        }));
        hits.add(new Hit(bx, y, bw, ROW - 1, null, List.of(Component.translatable("creator.noirm.height_tip"))));
        return y + ROW;
    }

    // ---------------------------------------------------------------- genetics

    private void drawGenetics(GuiGraphics g, int y, int mx, int my) {
        int x = px + 11;
        int w = pw - 22;
        List<CreatorPackets.RollView> rolls = state.rolls();
        if (!state.modeEnum().genetics()) {
            for (FormattedCharSequence line : font.split(Component.translatable("creator.noirm.genetics.locked"), w)) {
                g.drawString(font, line, x, y, DIM, false);
                y += 10;
            }
            if (!rolls.isEmpty()) {
                rollCard(g, x, y + 4, w, rolls.get(0), true, -1, mx, my);
            }
            return;
        }
        int seen = rolls.size();
        // Two counters: clan rolls (each a new clan, stats and talents) and talent rerolls (new talents, same clan).
        y = rollCounters(g, x, y, w, seen, mx, my);
        int cardH = 31;
        int room = vy + vh - 30 - y;
        int fit = Math.max(1, room / 22);
        int step = seen <= fit ? Math.min(cardH + 3, Math.max(22, room / Math.max(1, seen))) : 22;
        // more rolls than fit (a run with many rerolls): a window over them, following the newest; the wheel scrolls it
        if (seen != rollsSeenLast) {
            rollsSeenLast = seen;
            rollScroll = Math.max(0, seen - fit);
        }
        rollScroll = Mth.clamp(rollScroll, 0, Math.max(0, seen - fit));
        int first = seen <= fit ? 0 : rollScroll;
        int listTop = y;
        for (int i = first; i < Math.min(seen, first + fit); i++) {
            rollCard(g, x, y, w, rolls.get(i), i == state.chosen(), i, mx, my);
            y += step;
        }
        if (seen > fit) {
            int trackH = fit * step;
            int thumb = Math.max(8, trackH * fit / seen);
            int ty = listTop + (trackH - thumb) * first / Math.max(1, seen - fit);
            g.fill(x + w + 2, listTop, x + w + 3, listTop + trackH, FAINT);
            g.fill(x + w + 1, ty, x + w + 4, ty + thumb, CHAKRA);
        }
        // the two reroll buttons, side by side
        int by = vy + vh - 25;
        int half = (w - 4) / 2;
        boolean can = canReroll(state.rerollsLeft());
        Component label = rerollLabel("creator.noirm.genetics.reroll", "creator.noirm.genetics.no_rerolls", state.rerollsLeft());
        button(g, x, by, half, 14, cut(label, half - 8), can, mx, my, () -> send(CreatorPackets.Action.Kind.REROLL, 0),
                List.of(label, Component.translatable("creator.noirm.genetics.reroll_tip", state.run().total(com.noirm.run.RunSettings.Part.CLAN) + 1)));
        boolean canTalents = canReroll(state.talentRerollsLeft()) && !rolls.isEmpty();
        Component talentLabel = rerollLabel("creator.noirm.genetics.talent_reroll", "creator.noirm.genetics.no_talent_rerolls",
                state.talentRerollsLeft());
        button(g, x + w - half, by, half, 14, cut(talentLabel, half - 8), canTalents, mx, my,
                () -> send(CreatorPackets.Action.Kind.TALENT_REROLL, 0),
                List.of(talentLabel, Component.translatable("creator.noirm.genetics.talent_reroll_tip",
                        state.run().total(com.noirm.run.RunSettings.Part.GIFTS))));
    }

    /**
     * "Clan rolls 3/5 · Talent rerolls 5/5" as two chips (how many are left of each, out of the total), so
     * the player always sees what's left. Returns the y below them.
     */
    private int rollCounters(GuiGraphics g, int x, int y, int w, int seen, int mx, int my) {
        int clanTotal = state.run().total(com.noirm.run.RunSettings.Part.CLAN) + 1;
        int talentTotal = state.run().total(com.noirm.run.RunSettings.Part.GIFTS);
        String clan = Component.translatable("creator.noirm.genetics.clan_left", state.rerollsLeft(), clanTotal - 1).getString();
        String talents = Component.translatable("creator.noirm.genetics.talents_left", state.talentRerollsLeft(), talentTotal).getString();
        int cw = Ui.chip(g, font, x, y, clan, state.rerollsLeft() > 0 ? CHAKRA : FAINT);
        hits.add(new Hit(x, y, cw, 11, null, List.of(Component.translatable("creator.noirm.genetics.rolls", seen, clanTotal),
                Component.translatable("creator.noirm.genetics.clan_left_tip"))));
        int tx = x + cw + 4;
        if (tx + font.width(talents) + 6 > x + w) { // too narrow: the second chip goes below
            tx = x;
            y += 13;
        }
        int tw = Ui.chip(g, font, tx, y, talents, state.talentRerollsLeft() > 0 ? TALENT : FAINT);
        hits.add(new Hit(tx, y, tw, 11, null, List.of(Component.translatable("creator.noirm.genetics.talents_left_tip"))));
        // the run's shared pool and pity (docs/WAVE_UNIQUE_RUNS.md)
        int ex = tx + tw + 4;
        if (state.run().sharedTotal() > 0) {
            String shared = Component.translatable("creator.noirm.run.shared_chip", state.run().sharedLeft(), state.run().sharedTotal()).getString();
            if (ex + font.width(shared) + 6 > x + w) {
                ex = x;
                y += 13;
            }
            int sw = Ui.chip(g, font, ex, y, shared, state.run().sharedLeft() > 0 ? GOLD : FAINT);
            hits.add(new Hit(ex, y, sw, 11, null, List.of(Component.translatable("creator.noirm.run.shared_tip"))));
            ex += sw + 4;
        }
        if (state.run().pity()) {
            int misses = state.run().misses(com.noirm.run.RunSettings.Part.CLAN);
            String pity = Component.translatable("creator.noirm.run.pity_chip", Math.round(misses * com.noirm.run.RunSettings.PITY_STEP * 100)).getString();
            if (ex + font.width(pity) + 6 > x + w) {
                ex = x;
                y += 13;
            }
            int pw2 = Ui.chip(g, font, ex, y, pity, misses > 0 ? GOLD : FAINT);
            hits.add(new Hit(ex, y, pw2, 11, null, List.of(Component.translatable("creator.noirm.run.pity_tip"))));
        }
        return y + 14;
    }

    private static final String[] STATS = {"res", "tai", "spd", "ctl", "wil"};

    private void rollCard(GuiGraphics g, int x, int y, int w, CreatorPackets.RollView roll, boolean chosen, int index, int mx, int my) {
        int h = 31;
        boolean hover = mx >= x && mx < x + w && my >= y && my < y + h;
        float hv = this.hover.get(HoverTracker.key(3, index), hover);
        g.fill(x, y, x + w, y + h, chosen ? Theme.mix(RAISED, CHAKRA, 0.14f) : Theme.mix(RAISED, RAISED_HOVER, hv));
        if (chosen) {
            g.fill(x, y, x + 1, y + h, CHAKRA);
        }
        MutableComponent name = bloodName(roll);
        // the real odds of this roll's clan under the run's settings (docs/WAVE_UNIQUE_RUNS.md)
        String odds = index >= 0 && index < state.run().clanChances().length
                ? Component.translatable("creator.noirm.run.one_in", com.noirm.run.RunOdds.oneIn(state.run().clanChances()[index])).getString() : "";
        int oddsW = odds.isEmpty() ? 0 : font.width(odds) + 6;
        if (!odds.isEmpty()) {
            com.noirm.run.RunSettings.Tier tier = tierOf(state.run().clanTiers()[index]);
            g.drawString(font, odds, x + w - 5 - font.width(odds), y + 3, tier.colour, false);
        }
        g.drawString(font, cut(name, w - 60 - oddsW), x + 5, y + 3, roll.canon() ? RED : GOLD, false);
        int pickerHit = -1;
        if (chosen) {
            Component kept = Component.translatable("creator.noirm.genetics.kept");
            int kx = x + w - 5 - oddsW - font.width(kept);
            g.drawString(font, kept, kx, y + 3, CHAKRA, false);
            if (index >= 0 && roll.talentSets() > 1) {
                pickerHit = talentPicker(g, kx - 4, y + 3, roll, mx, my);
            }
        }
        // natures as coloured names, kekkei genkai, trait count
        int nx = x + 5;
        for (Nature nature : roll.natureList()) {
            Component n = Component.translatable(nature.translationKey());
            if (nx + font.width(n) > x + w - 40) {
                break;
            }
            g.drawString(font, n, nx, y + 12, 0xFF000000 | nature.color(), false);
            nx += font.width(n) + 5;
        }
        if (!roll.kekkeiGenkai().isEmpty()) {
            Component k = Component.translatable("creator.noirm.genetics.kekkei." + roll.kekkeiGenkai());
            g.drawString(font, cut(k, x + w - 5 - nx), Math.max(nx, x + w - 5 - font.width(k)), y + 12, 0xFFD06AD0, false);
        } else if (!roll.talents().isEmpty()) {
            Component t = Component.translatable("creator.noirm.genetics.talent_count", roll.talents().size());
            g.drawString(font, t, x + w - 5 - font.width(t), y + 12, 0xFF7FD3C8, false);
        }
        // stats
        int sx = x + 5;
        int cell = (w - 10) / 5;
        for (int i = 0; i < 5; i++) {
            float value = roll.stats()[i];
            boolean boosted = value > roll.base()[i] + 0.01f;
            String text = Component.translatable("creator.noirm.stat." + STATS[i]).getString() + " " + Math.round(value);
            g.drawString(font, text, sx + i * cell, y + 21, boosted ? 0xFF7FD3C8 : PAPER, false);
        }
        List<Component> tip = new ArrayList<>();
        tip.add(Component.literal(roll.clanName()).withStyle(s -> s.withColor(roll.canon() ? RED : GOLD)));
        if (!odds.isEmpty()) {
            com.noirm.run.RunSettings.Tier tier = tierOf(state.run().clanTiers()[index]);
            tip.add(Component.translatable("creator.noirm.run.odds_tip", Component.translatable("run.noirm.tier." + tier.key()),
                    com.noirm.run.RunOdds.percent(state.run().clanChances()[index]), com.noirm.run.RunOdds.oneIn(state.run().clanChances()[index]))
                    .withStyle(st -> st.withColor(tier.colour & 0xFFFFFF)));
        }
        if (roll.canon()) {
            tip.add(Component.translatable("creator.noirm.genetics.canon"));
        }
        bloodTips(roll, tip);
        MutableComponent natures = Component.empty();
        boolean first = true;
        for (var e : roll.natures()) {
            if (e.getKey() < 0 || e.getKey() >= Nature.values().length) {
                continue;
            }
            Nature n = Nature.values()[e.getKey()];
            if (!first) {
                natures.append(", ");
            }
            String strength = e.getValue() >= com.noirm.clan.Clan.PRIMARY_AFFINITY ? "nature.noirm.strength.primary"
                    : e.getValue() >= com.noirm.clan.Clan.SECONDARY_AFFINITY ? "nature.noirm.strength.secondary" : "nature.noirm.strength.trained";
            natures.append(Component.translatable(n.translationKey()).withStyle(s -> s.withColor(n.color())))
                    .append(" (").append(Component.translatable(strength)).append(")");
            first = false;
        }
        tip.add(Component.translatable("creator.noirm.genetics.natures", natures));
        if (roll.traitList().isEmpty()) {
            tip.add(Component.translatable("creator.noirm.genetics.no_traits"));
        } else {
            for (ClanTrait trait : roll.traitList()) {
                tip.add(Component.literal("• ").append(Component.translatable(trait.translationKey())).withStyle(s -> s.withColor(0x7FD3C8)));
            }
        }
        if (!roll.kekkeiGenkai().isEmpty()) {
            tip.add(Component.translatable("creator.noirm.genetics.kekkei." + roll.kekkeiGenkai()).withStyle(s -> s.withColor(0xD06AD0)));
        }
        for (ProfileSync.TalentView t : roll.talents()) { // personal talents (details on the Clan tab)
            tip.add(Component.literal("◆ ").append(t.name()).withStyle(s -> s.withColor(t.color())));
        }
        if (!roll.perks().isEmpty() || !roll.talents().isEmpty()) {
            tip.add(Component.translatable("creator.noirm.genetics.see_clan").withStyle(s -> s.withColor(0x808080)));
        }
        for (int i = 0; i < 5; i++) {
            int bonus = Math.round(roll.stats()[i] - roll.base()[i]);
            tip.add(Component.translatable("creator.noirm.stat_line", Component.translatable("creator.noirm.stat_name." + STATS[i]),
                    Math.round(roll.stats()[i]), roll.base()[i], bonus));
        }
        if (index >= 0 && !chosen) {
            tip.add(Component.translatable("creator.noirm.genetics.pick").withStyle(s -> s.withColor(CHAKRA)));
        }
        hits.add(new Hit(x, y, w, h, index >= 0 ? () -> send(CreatorPackets.Action.Kind.CHOOSE, index) : null, tip));
        if (pickerHit >= 0) { // the arrows sit on top of the card
            addPickerHits(roll, pickerHit, y + 3);
        }
    }

    /**
     * "◀ 2/3 ▶" ending at {@code right}: which talent set (of those seen for this roll) it holds. Drawn
     * now; its click areas are added after the card's ({@link #addPickerHits}). Returns its left x.
     */
    private int talentPicker(GuiGraphics g, int right, int y, CreatorPackets.RollView roll, int mx, int my) {
        String count = (roll.talentSet() + 1) + "/" + roll.talentSets();
        int arrowW = font.width("◀");
        int width = arrowW + 3 + font.width(count) + 3 + arrowW;
        int left = right - width;
        boolean canBack = roll.talentSet() > 0;
        boolean canNext = roll.talentSet() < roll.talentSets() - 1;
        boolean overBack = mx >= left - 1 && mx < left + arrowW + 1 && my >= y - 1 && my < y + 9;
        boolean overNext = mx >= right - arrowW - 1 && mx < right + 1 && my >= y - 1 && my < y + 9;
        g.drawString(font, "◀", left, y, canBack ? (overBack ? PAPER : TALENT) : FAINT, false);
        g.drawString(font, count, left + arrowW + 3, y, TALENT, false);
        g.drawString(font, "▶", right - arrowW, y, canNext ? (overNext ? PAPER : TALENT) : FAINT, false);
        return left;
    }

    private void addPickerHits(CreatorPackets.RollView roll, int left, int y) {
        int arrowW = font.width("◀");
        String count = (roll.talentSet() + 1) + "/" + roll.talentSets();
        int right = left + arrowW + 3 + font.width(count) + 3 + arrowW;
        List<Component> tip = List.of(Component.translatable("creator.noirm.genetics.talent_sets", roll.talentSet() + 1, roll.talentSets()));
        hits.add(new Hit(left - 1, y - 1, right - left + 2, 10, null, tip));
        if (roll.talentSet() > 0) {
            hits.add(new Hit(left - 1, y - 1, arrowW + 2, 10, () -> send(CreatorPackets.Action.Kind.CHOOSE_TALENTS, roll.talentSet() - 1), tip));
        }
        if (roll.talentSet() < roll.talentSets() - 1) {
            hits.add(new Hit(right - arrowW - 1, y - 1, arrowW + 2, 10,
                    () -> send(CreatorPackets.Action.Kind.CHOOSE_TALENTS, roll.talentSet() + 1), tip));
        }
    }

    // ---------------------------------------------------------------- clan page

    /**
     * The chosen roll's clan, plainly: what its blood gives (green helps, red costs), its secret
     * techniques, and the character's own talents (hover one for what it does). In appearance mode,
     * your current clan and talents.
     */
    /** Where wrapped line {@code index} starts in {@code text} (by the lengths of the lines before it). */
    private static int lineStart(String text, List<FormattedCharSequence> lines, int index) {
        int start = 0;
        for (int i = 0; i < index; i++) {
            StringBuilder b = new StringBuilder();
            lines.get(i).accept((pos, style, cp) -> {
                b.appendCodePoint(cp);
                return true;
            });
            start += b.length();
            while (start < text.length() && text.charAt(start) == ' ') {
                start++;
            }
        }
        return start;
    }

    // ---------------------------------------------------------------- origin (docs/WAVE_UNIQUE.md)

    /** The origin story rolled for a new character: its name, what it means, and a reroll button. */
    private void drawOrigin(GuiGraphics g, int y, int mx, int my) {
        int x = px + 11;
        int w = pw - 22;
        if (state.origin().isEmpty()) {
            for (FormattedCharSequence line : font.split(Component.translatable("creator.noirm.origin.none"), w)) {
                g.drawString(font, line, x, y, DIM, false);
                y += 10;
            }
            return;
        }
        String id = state.origin();
        MutableComponent name = Component.translatable("living.origin." + id).withStyle(s -> s.withBold(true));
        g.drawString(font, cut(name, w), x, y, GOLD, false);
        y += 11;
        y = oddsLine(g, x, y, w, state.run().originChance(), state.run().originTier(), com.noirm.run.RunSettings.Part.ORIGIN) + 3;
        for (String part : new String[] {"desc", "start", "parents", "quest"}) {
            for (FormattedCharSequence line : font.split(Component.translatable("living.origin." + id + "." + part), w)) {
                if (y > vy + vh - 40) {
                    break;
                }
                g.drawString(font, line, x, y, part.equals("desc") ? PAPER : DIM, false);
                y += 10;
            }
            y += 4;
        }
        int by = vy + vh - 25;
        boolean can = canReroll(state.originRerollsLeft());
        Component label = rerollLabel("creator.noirm.origin.reroll", "creator.noirm.origin.no_rerolls", state.originRerollsLeft());
        button(g, x, by, w, 14, cut(label, w - 8), can, mx, my, () -> send(CreatorPackets.Action.Kind.REROLL_ORIGIN, 0),
                List.of(label, Component.translatable("creator.noirm.origin.reroll_tip")));
    }

    /**
     * The Birth tab (docs/WAVE_GENETICS.md G1): what your body is, in its rarity colour, what it means, and a reroll
     * button with its own rerolls. A secret birth shows as a village birth here too.
     */
    private void drawBirthTab(GuiGraphics g, int y, int mx, int my) {
        int x = px + 11;
        int w = pw - 22;
        if (state.birth().isEmpty()) {
            for (FormattedCharSequence line : font.split(Component.translatable("creator.noirm.birth.none"), w)) {
                g.drawString(font, line, x, y, DIM, false);
                y += 10;
            }
            return;
        }
        String id = state.birth();
        int colour = birthColour(state.birthRarity());
        Component name = Component.translatable("birth.noirm." + id).withStyle(s -> s.withBold(true));
        g.drawString(font, cut(name, w), x, y, colour, false);
        y += 12;
        Component rarity = Component.translatable("creator.noirm.birth.rarity." + (state.birthRarity().isEmpty() ? "common" : state.birthRarity()));
        g.drawString(font, cut(rarity, w), x, y, colour, false);
        y += 11;
        y = oddsLine(g, x, y, w, state.run().birthChance(), state.run().birthTier(), com.noirm.run.RunSettings.Part.BIRTH) + 3;
        if ("perfect_clone".equals(id)) {
            g.drawString(font, cut(Component.translatable("creator.noirm.birth.quality_line", Math.round(state.birthQuality() * 100)), w),
                    x, y, PAPER, false);
            y += 12;
        }
        for (FormattedCharSequence line : font.split(Component.translatable("birth.noirm." + id + ".desc"), w)) {
            if (y > vy + vh - 52) {
                break;
            }
            g.drawString(font, line, x, y, PAPER, false);
            y += 10;
        }
        y += 6;
        for (FormattedCharSequence line : font.split(Component.translatable("creator.noirm.birth.note"), w)) {
            if (y > vy + vh - 58) {
                break;
            }
            g.drawString(font, line, x, y, FAINT, false);
            y += 10;
        }
        int by = vy + vh - 25;
        boolean trade = state.originRerollsLeft() > 0;
        Component tradeLabel = Component.translatable("creator.noirm.birth.trade", state.originRerollsLeft());
        button(g, x, by - 18, w, 14, cut(tradeLabel, w - 8), trade, mx, my, () -> send(CreatorPackets.Action.Kind.TRADE_FOR_BIRTH, 0),
                List.of(tradeLabel, Component.translatable("creator.noirm.birth.trade_tip")));
        boolean can = canReroll(state.birthRerollsLeft());
        Component label = rerollLabel("creator.noirm.birth.reroll", "creator.noirm.birth.no_rerolls", state.birthRerollsLeft());
        button(g, x, by, w, 14, cut(label, w - 8), can, mx, my, () -> send(CreatorPackets.Action.Kind.REROLL_BIRTH, 0),
                List.of(label, Component.translatable("creator.noirm.birth.reroll_tip")));
    }

    // ---------------------------------------------------------------- the run (docs/WAVE_UNIQUE_RUNS.md)

    /** A reroll is possible: its own pool, or the run's shared pool. */
    private boolean canReroll(int own) {
        return own > 0 || state.run().sharedLeft() > 0;
    }

    /** "Reroll (3 left)", "Reroll (shared pool: 2)" or "No rerolls left". */
    private Component rerollLabel(String key, String noneKey, int own) {
        if (own > 0) {
            return Component.translatable(key, own);
        }
        if (state.run().sharedLeft() > 0) {
            return Component.translatable("creator.noirm.run.shared_reroll", state.run().sharedLeft());
        }
        return Component.translatable(noneKey);
    }

    private static com.noirm.run.RunSettings.Tier tierOf(int ordinal) {
        com.noirm.run.RunSettings.Tier[] tiers = com.noirm.run.RunSettings.Tier.values();
        return ordinal >= 0 && ordinal < tiers.length ? tiers[ordinal] : com.noirm.run.RunSettings.Tier.CIVILIAN;
    }

    /** "Jōnin · 1 in 74" in the tier's colour, and the pity line while pity is on. Returns the y below. */
    private int oddsLine(GuiGraphics g, int x, int y, int w, float chance, int tierOrdinal, com.noirm.run.RunSettings.Part part) {
        if (chance > 0f) {
            com.noirm.run.RunSettings.Tier tier = tierOf(tierOrdinal);
            Component line = Component.translatable("creator.noirm.run.odds_line", Component.translatable("run.noirm.tier." + tier.key()),
                    com.noirm.run.RunOdds.oneIn(chance), com.noirm.run.RunOdds.percent(chance));
            g.drawString(font, cut(line, w), x, y, tier.colour, false);
            y += 10;
        }
        if (state.run().pity()) {
            int misses = state.run().misses(part);
            g.drawString(font, cut(Component.translatable("creator.noirm.run.pity_line", Math.round(misses * com.noirm.run.RunSettings.PITY_STEP * 100)),
                    w), x, y, misses > 0 ? GOLD : FAINT, false);
            y += 10;
        }
        return y;
    }

    private static int birthColour(String rarity) {
        return switch (rarity == null ? "" : rarity) {
            case "uncommon" -> 0xFF7FD67C;
            case "rare" -> 0xFF5FD3E8;
            case "legendary" -> 0xFFD06AD0;
            default -> 0xFFB8B4AA;
        };
    }

    private void drawClan(GuiGraphics g, int y, int mx, int my) {
        int x = px + 11;
        int w = pw - 22;
        List<CreatorPackets.RollView> rolls = state.rolls();
        if (rolls.isEmpty()) {
            g.drawString(font, cut(Component.translatable("creator.noirm.clan.none"), w), x, y, DIM, false);
            return;
        }
        CreatorPackets.RollView roll = rolls.get(Mth.clamp(state.chosen(), 0, rolls.size() - 1));
        MutableComponent name = bloodName(roll);
        g.drawString(font, cut(name, w), x, y, roll.canon() ? RED : GOLD, false);
        if (!roll.kekkeiGenkai().isEmpty()) {
            Component k = Component.translatable("creator.noirm.genetics.kekkei." + roll.kekkeiGenkai());
            g.drawString(font, cut(k, w / 2), x + w - Math.min(w / 2, font.width(k)), y, 0xFFD06AD0, false);
        }
        y += 12;
        y = drawParents(g, x, y, w, roll); // both clans, the sleeping blood, a special, the chakra colour
        y = com.noirm.client.aburame.NestCard.draw(g, font, x, y, w, roll); // an Aburame's nest (docs/ABURAME.md)
        // The flavour line only gets the room the perks and talents leave (two lines at most).
        int bottom = vy + vh - 9;
        int perkRows = (roll.perks().size() + 1) / 2;
        int needed = (roll.mixed() ? 10 : 0) + 10 + Math.max(1, perkRows) * 10 + 2 + (roll.clanJutsu().isEmpty() ? 0 : 12) + 10
                + Math.max(1, roll.talents().size()) * 11;
        int flavourLines = Mth.clamp((bottom - y - needed - 3) / 9, 0, 2);
        Component flavour = roll.canon() ? Component.translatable("clan.noirm." + roll.clanId() + ".desc")
                : Component.translatable("creator.noirm.clan.generated");
        List<FormattedCharSequence> lines = font.split(flavour, w);
        for (int i = 0; i < Math.min(flavourLines, lines.size()); i++) {
            boolean last = i == flavourLines - 1 && lines.size() > flavourLines;
            if (last) {
                g.drawString(font, cut(Component.literal(flavour.getString().substring(Math.min(flavour.getString().length(),
                        lineStart(flavour.getString(), lines, i)))), w), x, y, FAINT, false);
            } else {
                g.drawString(font, lines.get(i), x, y, FAINT, false);
            }
            y += 9;
        }
        if (flavourLines > 0) {
            hits.add(new Hit(x, y - 9 * flavourLines, w, 9 * flavourLines, null, List.of(flavour)));
            y += 3;
        }
        // the blood: two columns of perks
        g.drawString(font, Component.translatable("creator.noirm.clan.blood"), x, y, DIM, false);
        y += 10;
        List<Map.Entry<Perk, Float>> perks = new ArrayList<>(roll.perks().entrySet());
        if (perks.isEmpty()) {
            g.drawString(font, cut(Component.translatable("creator.noirm.clan.no_perks"), w), x + 4, y, FAINT, false);
            y += 10;
        }
        int col = (w - 4) / 2;
        int rowsUsed = (perks.size() + 1) / 2;
        for (int i = 0; i < perks.size(); i++) {
            Perk perk = perks.get(i).getKey();
            float value = perks.get(i).getValue();
            Component line = Component.translatable(perk.translationKey(), perk.format(value));
            int cx = x + 4 + (i / Math.max(1, rowsUsed)) * col;
            int cy = y + (i % Math.max(1, rowsUsed)) * 10;
            int colour = perk.good(value) ? 0xFF7FD38A : 0xFFE06A5A;
            Component from = null;
            if (roll.mixed()) { // which parent this perk came from (F / M, or ✦ the half-blood special)
                byte source = perkSource(roll, perk);
                Component tag = parentTag(roll, source);
                g.drawString(font, tag, cx - 3, cy, parentColour(roll, source), false);
                cx += font.width(tag) + 1;
                from = Component.translatable(source == com.noirm.clan.Bloodline.SPECIAL ? "bloodline.noirm.from_special" : "bloodline.noirm.from",
                        Component.translatable(isFather(roll, source) ? "bloodline.noirm.father" : "bloodline.noirm.mother"),
                        clanOf(roll, source)).withStyle(st -> st.withColor(0xFF000000 | parentColour(roll, source)));
            }
            int room = col - 4 - (roll.mixed() ? font.width("M") + 4 : 0); // the parent tag takes a little room
            int width = font.width(line);
            if (width <= room) {
                g.drawString(font, line, cx, cy, colour, false);
            } else {
                // A long perk shrinks to fit (down to 3/4 size) before it is cut; hovering shows it in full.
                float scale = Math.max(0.75f, room / (float) width);
                g.pose().pushPose();
                g.pose().translate(cx, cy + (1 - scale) * 4, 0);
                g.pose().scale(scale, scale, 1);
                g.drawString(font, cut(line, (int) (room / scale)), 0, 0, colour, false);
                g.pose().popPose();
            }
            List<Component> perkTip = new ArrayList<>(List.of(line, Component.translatable(perk.translationKey() + ".desc")
                    .withStyle(s -> s.withColor(0xA0A0A0))));
            if (from != null) {
                perkTip.add(from);
            }
            hits.add(new Hit(cx, cy, col - 4, 10, null, perkTip));
        }
        y += rowsUsed * 10 + 2;
        y = drawMissed(g, x, y, w, roll); // the perks this child did not inherit
        if (!roll.clanJutsu().isEmpty()) {
            MutableComponent jutsu = Component.empty();
            for (int i = 0; i < roll.clanJutsu().size(); i++) {
                ResourceLocation id = ResourceLocation.tryParse(roll.clanJutsu().get(i));
                if (id == null) {
                    continue;
                }
                if (i > 0) {
                    jutsu.append(", ");
                }
                jutsu.append(Component.translatable("jutsu." + id.getNamespace() + "." + id.getPath().replace('/', '.')));
            }
            Component line = Component.translatable("creator.noirm.clan.jutsu", jutsu);
            g.drawString(font, cut(line, w), x, y, GOLD, false);
            hits.add(new Hit(x, y, w, 10, null, List.of(line, Component.translatable("creator.noirm.clan.jutsu_tip")
                    .withStyle(s -> s.withColor(0xA0A0A0)))));
            y += 12;
        }
        // the character's own talents, with which set this is and the talent rerolls left
        g.drawString(font, Component.translatable("creator.noirm.clan.talents"), x, y, DIM, false);
        if (state.modeEnum().genetics()) {
            String left = Component.translatable("creator.noirm.clan.talent_rerolls_short", state.talentRerollsLeft(),
                    state.run().total(com.noirm.run.RunSettings.Part.GIFTS)).getString();
            int lw = font.width(left);
            g.drawString(font, left, x + w - lw, y, state.talentRerollsLeft() > 0 ? TALENT : FAINT, false);
            hits.add(new Hit(x + w - lw, y, lw, 9, null, List.of(Component.translatable("creator.noirm.genetics.talents_left_tip"))));
            if (roll.talentSets() > 1) {
                int pickerLeft = talentPicker(g, x + w - lw - 8, y, roll, mx, my);
                addPickerHits(roll, pickerLeft, y);
            }
        }
        y += 10;
        if (roll.talents().isEmpty()) {
            g.drawString(font, cut(Component.translatable("talent.noirm.none"), w), x + 4, y, FAINT, false);
            y += 10;
        }
        for (int ti = 0; ti < roll.talents().size(); ti++) {
            ProfileSync.TalentView t = roll.talents().get(ti);
            if (y + 10 > vy + vh - 2 && ti < roll.talents().size() - 1) {
                g.drawString(font, "+" + (roll.talents().size() - ti), x + 4, y, FAINT, false);
                y += 11;
                break;
            }
            Component tname = t.name(); // "??? (Body)" while hidden (wave 3)
            MutableComponent mods = Component.empty();
            boolean first = true;
            for (Map.Entry<Perk, Float> e : t.modifiers().entrySet()) {
                if (!first) {
                    mods.append(", ");
                }
                mods.append(Component.translatable(e.getKey().translationKey(), e.getKey().format(e.getValue()))
                        .withStyle(s -> s.withColor(e.getKey().good(e.getValue()) ? 0x7FD38A : 0xE06A5A)));
                first = false;
            }
            int nameW = Math.min(w / 2, font.width(tname) + 6);
            g.drawString(font, cut(tname, nameW), x + 4, y, 0xFF000000 | t.color(), false);
            g.drawString(font, cut(mods, w - nameW - 8), x + 4 + nameW, y, FAINT, false);
            List<Component> tip = new ArrayList<>();
            tip.add(tname.copy().withStyle(s -> s.withColor(t.color())));
            tip.add(t.kindLine().withStyle(s -> s.withColor(0x808080)));
            tip.add(t.description());
            if (!t.hidden()) {
                tip.add(mods);
            }
            hits.add(new Hit(x, y, w, 10, null, tip));
            y += 11;
        }
        y += 2;
        for (FormattedCharSequence line : font.split(Component.translatable("creator.noirm.clan.talents_note"), w)) {
            if (y > vy + vh - 12) {
                break;
            }
            g.drawString(font, line, x, y, FAINT, false);
            y += 9;
        }
    }

    // ---------------------------------------------------------------- bloodlines (docs/WAVE_UNIQUE.md Part A)

    private static final int FATHER = 0x6FA8DC;
    private static final int MOTHER = 0xE08AB8;
    private static final int SPECIAL = 0xF0C850;

    /** "Uzumaki × Hōzuki" (dominant first), or the single clan's name. */
    private MutableComponent bloodName(CreatorPackets.RollView roll) {
        MutableComponent name = Component.literal(roll.clanName()).withStyle(s -> s.withBold(true));
        if (roll.mixed()) {
            name.append(Component.literal(" × ").withStyle(s -> s.withBold(false).withColor(0xA0A0A0)))
                    .append(Component.literal(roll.secondName()).withStyle(s -> s.withColor(roll.secondCanon() ? RED : GOLD)));
        }
        if (roll.blood() != null && roll.blood().rarePair()) {
            name.append(Component.literal(" ★").withStyle(s -> s.withColor(0xC060F0)));
        }
        return name;
    }

    private static boolean isFather(CreatorPackets.RollView roll, byte source) {
        boolean dominantSide = source == com.noirm.clan.Bloodline.DOMINANT;
        return dominantSide == roll.blood().fatherDominant();
    }

    private static int parentColour(CreatorPackets.RollView roll, byte source) {
        if (source == com.noirm.clan.Bloodline.SPECIAL) {
            return SPECIAL;
        }
        return isFather(roll, source) ? FATHER : MOTHER;
    }

    private static Component parentTag(CreatorPackets.RollView roll, byte source) {
        return Component.translatable(source == com.noirm.clan.Bloodline.SPECIAL ? "bloodline.noirm.tag.special"
                : isFather(roll, source) ? "bloodline.noirm.tag.father" : "bloodline.noirm.tag.mother");
    }

    private static Component clanOf(CreatorPackets.RollView roll, byte source) {
        if (source == com.noirm.clan.Bloodline.SPECIAL) {
            return Component.translatable("bloodline.noirm.special." + roll.blood().special());
        }
        return Component.literal(source == com.noirm.clan.Bloodline.DOMINANT ? roll.clanName() : roll.secondName());
    }

    /** Where this perk's (largest) share came from. */
    private static byte perkSource(CreatorPackets.RollView roll, Perk perk) {
        byte best = com.noirm.clan.Bloodline.DOMINANT;
        float most = -1f;
        for (com.noirm.clan.Bloodline.PerkPick p : roll.blood().picks()) {
            if (p.kept() && p.source() != com.noirm.clan.Bloodline.DORMANT && perk == Perk.byKey(p.key()) && Math.abs(p.value()) > most) {
                most = Math.abs(p.value());
                best = p.source() == com.noirm.clan.Bloodline.SECOND ? com.noirm.clan.Bloodline.SECOND : p.source();
            }
        }
        return best;
    }

    /** "Father: Uzumaki ★ · Mother: Hōzuki", the sleeping kekkei genkai, the special, rare pair and chakra colour. */
    private int drawParents(GuiGraphics g, int x, int y, int w, CreatorPackets.RollView roll) {
        com.noirm.clan.Bloodline blood = roll.blood();
        if (blood == null || blood.dominant().isEmpty()) {
            return y;
        }
        if (roll.mixed()) {
            String father = blood.fatherDominant() ? roll.clanName() : roll.secondName();
            String mother = blood.fatherDominant() ? roll.secondName() : roll.clanName();
            MutableComponent line = Component.empty()
                    .append(Component.translatable("bloodline.noirm.father_of", father + (blood.fatherDominant() ? " ★" : "")).withStyle(s -> s.withColor(FATHER)))
                    .append(Component.literal("  ·  ").withStyle(s -> s.withColor(0x808080)))
                    .append(Component.translatable("bloodline.noirm.mother_of", mother + (blood.fatherDominant() ? "" : " ★")).withStyle(s -> s.withColor(MOTHER)));
            g.drawString(font, cut(line, w - 24), x, y, PAPER, false);
            hits.add(new Hit(x, y, w - 24, 9, null, List.of(line, Component.translatable("bloodline.noirm.dominant_tip", roll.clanName())
                    .withStyle(s -> s.withColor(0xA0A0A0)), Component.translatable("bloodline.noirm.perks_tip").withStyle(s -> s.withColor(0xA0A0A0)))));
        } else {
            Component pure = Component.translatable("bloodline.noirm.pure", roll.clanName());
            g.drawString(font, cut(pure, w - 24), x, y, DIM, false);
            hits.add(new Hit(x, y, w - 24, 9, null, List.of(pure, Component.translatable("bloodline.noirm.pure_tip").withStyle(s -> s.withColor(0xA0A0A0)))));
        }
        if (blood.chakraColor() != 0) { // the chakra swatch at the right
            int sx = x + w - 18;
            g.fill(sx - 1, y - 1, sx + 17, y + 9, 0xFF101010);
            g.fill(sx, y, sx + 16, y + 8, 0xFF000000 | blood.chakraColor());
            hits.add(new Hit(sx, y, 16, 8, null, List.of(Component.translatable("bloodline.noirm.chakra")
                    .withStyle(s -> s.withColor(blood.chakraColor())), Component.translatable("bloodline.noirm.chakra_tip").withStyle(s -> s.withColor(0xA0A0A0)))));
        }
        y += 10;
        if (!blood.dormantKekkei().isEmpty()) {
            Component line = Component.translatable("bloodline.noirm.dormant_line",
                    Component.translatable("creator.noirm.genetics.kekkei." + blood.dormantKekkei()));
            g.drawString(font, cut(line, w), x, y, 0xFF9A6AD0, false);
            hits.add(new Hit(x, y, w, 9, null, List.of(line, Component.translatable("bloodline.noirm.dormant_tip").withStyle(s -> s.withColor(0xA0A0A0)))));
            y += 10;
        }
        if (!blood.special().isEmpty()) {
            Component line = Component.translatable("bloodline.noirm.special_line", Component.translatable("bloodline.noirm.special." + blood.special()));
            g.drawString(font, cut(line, w), x, y, 0xFF000000 | SPECIAL, false);
            hits.add(new Hit(x, y, w, 9, null, List.of(line, Component.translatable("bloodline.noirm.special." + blood.special() + ".desc")
                    .withStyle(s -> s.withColor(0xA0A0A0)))));
            y += 10;
        }
        if (blood.rarePair()) {
            Component line = Component.translatable("bloodline.noirm.rare_line");
            g.drawString(font, cut(line, w), x, y, 0xFFC060F0, false);
            hits.add(new Hit(x, y, w, 9, null, List.of(line, Component.translatable("bloodline.noirm.rare_tip").withStyle(s -> s.withColor(0xA0A0A0)))));
            y += 10;
        }
        return y + 2;
    }

    /** "Not inherited: 4 perks" (hover for the list, each with the parent who had it). */
    private int drawMissed(GuiGraphics g, int x, int y, int w, CreatorPackets.RollView roll) {
        if (!roll.mixed()) {
            return y;
        }
        List<Component> tip = new ArrayList<>();
        tip.add(Component.translatable("bloodline.noirm.missed_title"));
        int count = 0;
        int held = 0;
        for (com.noirm.clan.Bloodline.PerkPick p : roll.blood().picks()) {
            Perk perk = Perk.byKey(p.key());
            if (perk == null) {
                continue;
            }
            if (p.kept() && p.source() == com.noirm.clan.Bloodline.DORMANT) {
                held++;
                tip.add(Component.literal("◇ ").append(Component.translatable(perk.translationKey(), perk.format(p.value())))
                        .append(Component.translatable("bloodline.noirm.held")).withStyle(s -> s.withColor(0x9A6AD0)));
            } else if (!p.kept()) {
                count++;
                byte source = p.source() == com.noirm.clan.Bloodline.DORMANT ? com.noirm.clan.Bloodline.SECOND : p.source();
                tip.add(Component.literal("✗ ").append(Component.translatable(perk.translationKey(), perk.format(p.value())))
                        .append(" (").append(clanOf(roll, source)).append(")").withStyle(s -> s.withColor(0x707070)));
            }
        }
        if (count + held == 0) {
            return y;
        }
        Component line = Component.translatable("bloodline.noirm.missed", count, held);
        g.drawString(font, cut(line, w), x + 4, y, FAINT, false);
        hits.add(new Hit(x, y, w, 9, null, tip));
        return y + 10;
    }

    /** The roll card's tooltip lines for the blood. */
    private void bloodTips(CreatorPackets.RollView roll, List<Component> tip) {
        com.noirm.clan.Bloodline blood = roll.blood();
        if (blood == null || blood.dominant().isEmpty()) {
            return;
        }
        if (roll.mixed()) {
            tip.add(Component.translatable("bloodline.noirm.father_of", blood.fatherDominant() ? roll.clanName() : roll.secondName()).withStyle(s -> s.withColor(FATHER)));
            tip.add(Component.translatable("bloodline.noirm.mother_of", blood.fatherDominant() ? roll.secondName() : roll.clanName()).withStyle(s -> s.withColor(MOTHER)));
            tip.add(Component.translatable("bloodline.noirm.dominant_tip", roll.clanName()).withStyle(s -> s.withColor(0xA0A0A0)));
        } else {
            tip.add(Component.translatable("bloodline.noirm.pure", roll.clanName()).withStyle(s -> s.withColor(0xA0A0A0)));
        }
        if (!blood.dormantKekkei().isEmpty()) {
            tip.add(Component.translatable("bloodline.noirm.dormant_line", Component.translatable("creator.noirm.genetics.kekkei." + blood.dormantKekkei()))
                    .withStyle(s -> s.withColor(0x9A6AD0)));
        }
        if (!blood.special().isEmpty()) {
            tip.add(Component.translatable("bloodline.noirm.special_line", Component.translatable("bloodline.noirm.special." + blood.special()))
                    .withStyle(s -> s.withColor(SPECIAL)));
        }
        if (blood.rarePair()) {
            tip.add(Component.translatable("bloodline.noirm.rare_line").withStyle(s -> s.withColor(0xC060F0)));
        }
    }

    // ---------------------------------------------------------------- footer

    private void drawFooter(GuiGraphics g, int mx, int my) {
        int y = height - 20;
        button(g, vx, y, vw, 15, Component.translatable("creator.noirm.randomize"), true, mx, my, this::randomize, null);
        boolean genetics = state.modeEnum().genetics();
        Component confirm = Component.translatable(state.modeEnum() == CreatorData.Mode.FIRST_JOIN ? "creator.noirm.confirm"
                : "creator.noirm.confirm.save");
        int cw = Math.max(80, font.width(confirm) + 20);
        int cx = px + pw - cw;
        List<Component> tip = new ArrayList<>();
        if (genetics && !state.rolls().isEmpty()) {
            int chosen = Mth.clamp(state.chosen(), 0, state.rolls().size() - 1);
            tip.add(Component.translatable("creator.noirm.confirm_tip", state.rolls().get(chosen).clanName()));
        }
        button(g, cx, y, cw, 15, confirm, true, mx, my, this::confirm, tip, true);
        if (!held()) {
            Component cancel = Component.translatable("creator.noirm.cancel");
            int w = font.width(cancel) + 16;
            button(g, cx - w - 6, y, w, 15, cancel, true, mx, my, this::cancel, null);
        } else {
            // The note wraps onto two lines beside the button instead of being cut.
            Component note = Component.translatable("creator.noirm.held");
            int room = cx - px - 8;
            List<FormattedCharSequence> lines = font.split(note, Math.max(20, room));
            if (lines.size() == 1) {
                g.drawString(font, lines.get(0), px, y + 4, FAINT, false);
            } else {
                g.drawString(font, lines.get(0), px, y - 2, FAINT, false);
                if (lines.size() == 2) {
                    g.drawString(font, lines.get(1), px, y + 7, FAINT, false);
                } else {
                    g.drawString(font, cut(note.copy(), room), px, y + 7, FAINT, false);
                }
            }
        }
    }

    private void button(GuiGraphics g, int x, int y, int w, int h, Component label, boolean enabled, int mx, int my, Runnable click,
                        List<Component> tip) {
        button(g, x, y, w, h, label, enabled, mx, my, click, tip, false);
    }

    private void button(GuiGraphics g, int x, int y, int w, int h, Component label, boolean enabled, int mx, int my, Runnable click,
                        List<Component> tip, boolean primary) {
        boolean over = enabled && mx >= x && mx < x + w && my >= y && my < y + h;
        Ui.button(g, font, x, y, w, h, label, hover.get(HoverTracker.key(4, x, y), over), enabled, CHAKRA, primary);
        hits.add(new Hit(x, y, w, h, enabled ? click : null, tip));
    }

    // ---------------------------------------------------------------- ash

    private float[] newAsh(boolean anywhere) {
        boolean ember = random.nextFloat() < 0.12f;
        return new float[]{
                random.nextFloat() * Math.max(1, width),
                anywhere ? random.nextFloat() * Math.max(1, height) : height + 4,
                -0.15f - random.nextFloat() * 0.35f, // rise speed
                random.nextFloat() * 6.28f,          // sway phase
                ember ? 1 : 0,
                1 + random.nextInt(2),               // size
                0.25f + random.nextFloat() * 0.6f};  // alpha
    }

    private void drawAsh(GuiGraphics g, float dt, boolean embersOnly) {
        for (int i = 0; i < ash.size(); i++) {
            float[] p = ash.get(i);
            boolean ember = p[4] > 0;
            if (embersOnly != ember) {
                continue;
            }
            if (dt > 0) {
                p[1] += p[2] * dt;
                p[3] += 0.03f * dt;
                p[0] += Mth.sin(p[3]) * 0.25f * dt;
            }
            if (!embersOnly && p[1] < -4) {
                ash.set(i, newAsh(false));
                continue;
            }
            if (embersOnly) {
                // embers move in the first pass too: update them here
                p[1] += p[2] * 1.4f;
                p[3] += 0.04f;
                p[0] += Mth.sin(p[3]) * 0.3f;
                if (p[1] < -4) {
                    ash.set(i, newAsh(false));
                    continue;
                }
            }
            int size = (int) p[5];
            int alpha = (int) (p[6] * (ember ? 200 : 120));
            int color = ember ? 0xE8803A : (i % 3 == 0 ? 0x8A8F96 : 0x5E6369);
            g.fill((int) p[0], (int) p[1], (int) p[0] + size, (int) p[1] + size, (alpha << 24) | color);
        }
    }

    // ================================================================ input

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (motion.closing()) {
            return true;
        }
        if (button == 0) {
            int t = tabStrip.at(mouseX, mouseY);
            if (t >= 0) {
                if (t != tab.ordinal()) {
                    com.noirm.client.ui.UiSounds.click();
                    selectTab(Tab.values()[t]);
                }
                return true;
            }
            for (Bar bar : bars) {
                if (bar.contains(mouseX, mouseY)) {
                    dragBar = bar.id();
                    bar.set().accept(Mth.clamp((float) (mouseX - bar.x()) / Math.max(1, bar.w() - 1), 0f, 1f));
                    return true;
                }
            }
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit hit = hits.get(i);
                if (hit.click() != null && hit.contains(mouseX, mouseY)) {
                    com.noirm.client.ui.UiSounds.click();
                    hit.click().run();
                    return true;
                }
            }
            if (inViewport(mouseX, mouseY)) {
                draggingView = true;
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (dragBar != null) {
            for (Bar bar : bars) {
                if (bar.id().equals(dragBar)) {
                    bar.set().accept(Mth.clamp((float) (mouseX - bar.x()) / Math.max(1, bar.w() - 1), 0f, 1f));
                }
            }
            return true;
        }
        if (draggingView) {
            yaw = Mth.wrapDegrees(yaw - (float) dx * 2.2f);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        dragBar = null;
        draggingView = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (inViewport(mouseX, mouseY)) {
            zoomTarget = Mth.clamp(zoomTarget + (float) delta * 0.25f, 0.8f, 2.8f);
            return true;
        }
        // the genetics tab's roll list, when there are more rolls than fit
        if (tab == Tab.GENETICS && mouseX >= px && mouseX < px + pw && mouseY >= contentTop() && mouseY < contentBottom()) {
            rollScroll -= (int) Math.signum(delta);
            return true;
        }
        // over a tab body that's longer than the panel, the wheel scrolls it
        if (mouseX >= px && mouseX < px + pw && mouseY >= contentTop() && mouseY < contentBottom()
                && contentHeight > contentBottom() - contentTop() && tab != Tab.GENETICS && tab != Tab.CLAN && tab != Tab.ORIGIN) {
            scroll[tab.ordinal()] -= (float) delta * 18f;
            return true;
        }
        // otherwise scrolling over an option row cycles it
        for (Hit hit : hits) {
            if (hit.contains(mouseX, mouseY) && hit.tip() != null && hit.click() != null && hit.w() < pw && hit.h() == ROW - 2) {
                hit.click().run();
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, delta);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (held()) {
                // A newcomer can't skip creation; Esc opens the pause menu (to quit), and the
                // creator comes back afterwards with the draft kept.
                Minecraft.getInstance().pauseGame(false);
            } else {
                cancel();
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_LEFT) {
            yaw -= 15f;
            return true;
        }
        if (key == GLFW.GLFW_KEY_RIGHT) {
            yaw += 15f;
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    private boolean inViewport(double x, double y) {
        return x >= vx && x < vx + vw && y >= vy && y < vy + vh;
    }

    // ================================================================ actions

    private void changed() {
        ClientCreator.setDraft(draft);
    }

    private void randomize() {
        float keep = draft.height();
        draft = PlayerLook.random(random).setHeight(keep);
        changed();
    }

    private void send(CreatorPackets.Action.Kind kind, int arg) {
        NoirmNetwork.sendToServer(new CreatorPackets.Action(kind, arg));
    }

    private void confirm() {
        NoirmNetwork.sendToServer(new CreatorPackets.Finish(draft.copy()));
        ClientCreator.closed();
        closing = true;
        onClose();
    }

    private void cancel() {
        if (held()) {
            return;
        }
        send(CreatorPackets.Action.Kind.CANCEL, 0);
        ClientCreator.closed();
        closing = true;
        onClose();
    }

    @Override
    public void onClose() {
        if (!closing && !held()) {
            send(CreatorPackets.Action.Kind.CANCEL, 0);
            ClientCreator.closed();
        }
        closing = true; // the cancel (if any) was sent once; the fade then closes the screen
        motion.close(super::onClose);
    }

    // ================================================================ helpers

    private Component cut(Component text, int max) {
        if (font.width(text) <= max) {
            return text;
        }
        String s = text.getString();
        while (!s.isEmpty() && font.width(s + "…") > max) {
            s = s.substring(0, s.length() - 1);
        }
        return Component.literal(s + "…").withStyle(text.getStyle());
    }

    /** RGB → {hue, saturation, value}, each 0..1. */
    private static float[] hsv(int rgb) {
        float r = ((rgb >> 16) & 0xFF) / 255f;
        float g = ((rgb >> 8) & 0xFF) / 255f;
        float b = (rgb & 0xFF) / 255f;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float d = max - min;
        float h;
        if (d == 0) {
            h = 0;
        } else if (max == r) {
            h = ((g - b) / d) % 6f;
        } else if (max == g) {
            h = (b - r) / d + 2f;
        } else {
            h = (r - g) / d + 4f;
        }
        h /= 6f;
        if (h < 0) {
            h += 1f;
        }
        return new float[]{h, max == 0 ? 0 : d / max, max};
    }
}
