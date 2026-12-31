package com.noirm.client.creator;

import com.noirm.client.LookPictures;
import com.noirm.client.creator.Parts.Part;
import com.noirm.client.creator.Parts.Section;
import com.noirm.client.ui.Theme;
import com.noirm.creator.PlayerLook;
import com.noirm.creator.PlayerLook.Dial;
import com.noirm.creator.PlayerLook.Slot;
import com.noirm.creator.PlayerLook.Tone;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** The Look step: a rack of wooden name tags for the sections, and a page with a picture of yourself for every option. */
final class LookPage {
    private static final int GAP = 3;

    private final CreatorScreen screen;
    Section section = Section.FACE;
    private final Map<Section, Integer> part = new EnumMap<>(Section.class);
    /** Which of the three scars, paints or tattoos is being changed. */
    private int which;
    /** The colour the bars below the swatches change. */
    private Tone tuned;
    private float[] hsv;
    private int tunedRgb = -1;
    private float scroll;
    private float scrollTo;
    private int tall;
    private int room;
    /** Slides in when a section or part is opened. */
    private float open;
    /** What the mouse rests on: tried on by the big figure. */
    private String hovered = "";
    private float rested;

    LookPage(CreatorScreen screen) {
        this.screen = screen;
    }

    Part part() {
        return parts().get(Math.min(part.getOrDefault(section, 0), parts().size() - 1));
    }

    /** With scissors a beard is hair too. */
    private List<Part> parts() {
        if (!screen.hairOnly()) {
            return screen.dressing() ? section.parts : section.parts.stream().filter(p -> !Parts.dresses(p)).toList();
        }
        List<Part> hair = new java.util.ArrayList<>(Section.HAIR.parts);
        Section.FACE.parts.stream().filter(p -> p.key().equals("beard")).forEach(hair::add);
        return hair;
    }

    private Section[] sections() {
        return screen.hairOnly() ? new Section[] {Section.HAIR} : Section.values();
    }

    private void show(Section to, int index) {
        if (to != section || index != part.getOrDefault(to, 0)) {
            open = 0f;
            scroll = 0f;
            scrollTo = 0f;
            which = 0;
            tuned = null;
        }
        section = to;
        part.put(to, index);
        screen.look(part().view());
    }

    void next(int by) {
        if (!screen.hairOnly()) {
            Section to = Section.values()[Math.floorMod(section.ordinal() + by, Section.values().length)];
            show(to, part.getOrDefault(to, 0));
        }
    }

    // ------------------------------------------------------------ the rack

    void rack(Pad p, int x, int y, int h) {
        Section[] all = sections();
        int step = Math.min(46, (h - 40) / Math.max(1, all.length - 1));
        Desk.draw(p.g, "rope", x + 9, y - 14, 4, h + 14);
        Desk.draw(p.g, "rope", x + 45, y - 14, 4, h + 14);
        for (int i = 0; i < all.length; i++) {
            Section s = all[i];
            boolean chosen = s == section;
            int ty = y + i * step;
            boolean over = p.over(x, ty, 58, 40);
            float a = p.glow("tag" + i, over || chosen);
            int tx = x + Math.round(a * (chosen ? 5 : 2));
            Desk.draw(p.g, chosen ? "tag_chosen" : "tag", tx, ty, 58, 40);
            if (!chosen && a > 0f) {
                Desk.draw(p.g, "tag_hover", tx, ty, 58, 40, Desk.alpha(0xFFFFFF, a));
            }
            int ink = chosen ? 0xFFFFF0D0 : Desk.INK;
            Desk.icon(p.g, s.key, tx + 21, ty + 6, 16, ink);
            Desk.centred(p.g, p.font, Component.translatable("creator.noirm.tab." + s.key).getString(), tx + 29, ty + 25, ink, false);
            p.area(x, ty, 60, 40, () -> show(s, part.getOrDefault(s, 0)));
        }
    }

    // ------------------------------------------------------------ the page

    void draw(Pad p, int x, int y, int w, int h) {
        open += (1f - open) * Math.min(1f, 0.16f * p.dt);
        GuiGraphics g = p.g;
        int left = x + 12;
        int wide = w - 24;
        // the section's name, written large, and what the whole section can do
        Desk.icon(g, section.key, left, y + 9, 16, Desk.INK);
        Desk.scaled(g, p.font, Component.translatable("creator.noirm.tab." + section.key).getString(), left + 21, y + 11, 1.5f, Desk.INK, false);
        p.inkIcon("section_dice", "dice", left + wide - 15, y + 9, 14, false, () -> screen.randomise(section), Component.translatable("creator.noirm.random_section"));
        Desk.draw(g, "line", left, y + 27, wide, 4, 0xC05A3A22);

        // its parts
        int cx = left + 3;
        int cy = y + 35;
        List<Part> parts = parts();
        for (int i = 0; i < parts.size(); i++) {
            Part part = parts.get(i);
            Component name = Component.translatable("creator.noirm.part." + part.key());
            int tw = p.font.width(name);
            if (cx + tw > left + wide) {
                cx = left + 3;
                cy += 14;
            }
            int at = i;
            p.word("part_" + part.key(), name, cx, cy, part == part(), () -> show(section, at));
            cx += tw + 12;
        }
        int top = cy + 14;
        Desk.draw(g, "line", left, top - 1, wide, 3, 0x605A3A22);
        top += 3;
        room = y + h - 9 - top;

        // the part itself
        scroll += (scrollTo - scroll) * Math.min(1f, 0.3f * p.dt);
        scrollTo = Mth.clamp(scrollTo, 0, Math.max(0, tall - room));
        String restedOn = "";
        int start = top + 3 - Math.round(scroll) + Math.round((1f - open) * 7);
        p.clip(x + 4, top, w - 8, top + room);
        int end = part(p, part(), left, start, wide);
        p.unclip();
        tall = end - start + 6;
        if (tall > room) {
            int bar = Math.max(16, room * room / tall);
            int by = top + Math.round((room - bar) * scroll / Math.max(1, tall - room));
            g.fill(x + w - 8, top, x + w - 7, top + room, 0x30402010);
            g.fill(x + w - 9, by, x + w - 6, by + bar, 0x905A3A22);
        }
        rested = trying == null || !trying.equals(hovered) ? 0f : rested + p.dt;
        hovered = trying == null ? restedOn : trying;
        screen.tryOn(rested > 6f ? tried : null);
        trying = null;
        tried = null;
    }

    private String trying;
    private PlayerLook tried;

    private int part(Pad p, Part part, int x, int y, int w) {
        if (part.three()) {
            Slot slot = part.slots()[which];
            y = three(p, part, x, y, w);
            y = grid(p, part, slot, x, y, w, false);
        } else {
            for (int i = 0; i < part.slots().length; i++) {
                y = grid(p, part, part.slots()[i], x, y, w, true);
            }
        }
        if (part.height()) {
            y = height(p, x, y, w);
        }
        for (Dial dial : part.dials()) {
            y = dial(p, dial, x, y, w);
        }
        for (Tone tone : part.tones()) {
            y = colour(p, tone, x, y, w);
        }
        return y;
    }

    /** "Nose  hooked", the lock and the mirror. */
    private int title(Pad p, Part part, Slot slot, int x, int y, int w, boolean named) {
        PlayerLook look = screen.draft();
        int shown = overOption >= 0 && overSlot == slot ? overOption : slot == Slot.BODY ? -1 : look.get(slot);
        int tx = x;
        if (named) {
            Component name = Component.translatable("creator.noirm.slot." + slot.key());
            p.g.drawString(p.font, name, tx, y, Desk.INK, false);
            tx += p.font.width(name) + 6;
        }
        if (shown >= 0) {
            Desk.ink(p.g, p.font, Component.translatable(slot.translationKey(shown)), tx, y, x + w - 34 - tx, overSlot == slot ? Desk.RED : Desk.INK_DIM);
        }
        int ix = x + w - 11;
        boolean locked = screen.locked(slot);
        p.inkIcon("lock_" + slot.key(), locked ? "lock" : "open", ix, y - 2, 11, locked, () -> screen.lock(slot),
                Component.translatable(locked ? "creator.noirm.unlock" : "creator.noirm.lock"));
        if (slot.canMirror() && look.get(slot) > 0 || slot == Slot.HAIR && look.get(slot) == 0) {
            p.inkIcon("flip_" + slot.key(), "flip", ix - 15, y - 2, 11, look.mirrored(slot), () -> {
                screen.remember();
                screen.draft().setMirrored(slot, !screen.draft().mirrored(slot));
            }, Component.translatable("creator.noirm.mirror"));
        }
        return y + 12;
    }

    private Slot overSlot;
    private int overOption = -1;

    private int three(Pad p, Part part, int x, int y, int w) {
        int cx = x + 4;
        for (int i = 0; i < 3; i++) {
            Slot slot = part.slots()[i];
            boolean used = screen.draft().get(slot) > 0;
            int at = i;
            Component name = Component.literal((i + 1) + (used ? " •" : ""));
            p.word("three" + i, name, cx, y + 1, which == i, () -> which = at, Component.translatable("creator.noirm.three_tip"));
            cx += 26;
        }
        return y + 15;
    }

    // ------------------------------------------------------------ pictures

    private int grid(Pad p, Part part, Slot slot, int x, int y, int w, boolean named) {
        y = title(p, part, slot, x, y, w, named);
        List<Integer> options = Parts.options(slot);
        Parts.Grid shape = Parts.grid(slot);
        int columns = shape.columns();
        int tw = (w - GAP * (columns - 1)) / columns;
        int th = Math.round(tw * shape.tall());
        int now = screen.draft().get(slot);
        boolean any = false;
        for (int i = 0; i < options.size(); i++) {
            int option = options.get(i);
            int tx = x + i % columns * (tw + GAP);
            int ty = y + i / columns * (th + GAP);
            if (!p.shows(ty, th)) {
                continue;
            }
            boolean chosen = slot == Slot.BODY ? screen.draft().copy().setBuild(option).key().equals(screen.draft().key()) : option == now;
            boolean over = p.over(tx, ty, tw, th);
            float a = p.glow("tile_" + slot.key() + option, over);
            Desk.nine(p.g, chosen ? "tile_chosen" : "tile", tx, ty, tw, th, 8, 1f);
            if (a > 0f && !chosen) {
                Desk.nine(p.g, "tile_hover", tx, ty, tw, th, 8, a);
            }
            PlayerLook look = Parts.picture(screen.draft(), slot, option);
            LookPictures.Shot shot = Parts.shot(slot, slot.option(option));
            if (Parts.moves(slot)) {
                mover(p, slot, option, tx, ty, tw, th);
            }
            boolean ready = Parts.moves(slot) || LookPictures.draw(p.g, slot.key() + "/" + option, look, shot, tx + 2, ty + 2, tw - 4, th - 4, a * -14f);
            if (!ready) {
                float t = (net.minecraft.Util.getMillis() % 900) / 900f;
                Desk.draw(p.g, "ring", tx + tw / 2 - 7, ty + th / 2 - 7, 14, 14, Desk.alpha(Desk.INK_FAINT, 0.25f + 0.25f * Mth.sin(t * Mth.TWO_PI)));
            }
            if (over) {
                any = true;
                overSlot = slot;
                overOption = option;
                trying = slot.key() + option;
                tried = Parts.with(screen.draft(), slot, option);
            }
            p.area(tx, ty, tw, th, () -> {
                screen.remember();
                screen.change(Parts.with(screen.draft(), slot, option));
            });
        }
        if (!any && overSlot == slot) {
            overSlot = null;
            overOption = -1;
        }
        return y + (options.size() + columns - 1) / columns * (th + GAP) + 6;
    }

    private final Map<String, StandIn> movers = new java.util.HashMap<>();

    /** A small you, standing or running in one of the ways there are. */
    private void mover(Pad p, Slot slot, int option, int x, int y, int w, int h) {
        String shown = slot.key() + "/" + slot.option(option);
        StandIn you = movers.computeIfAbsent(shown, k -> StandIn.moving(screen.draft(), k));
        PlayerLook look = screen.draft().copy();
        look.set(slot, option);
        var things = Parts.dresses(slot) ? screen.wardrobe(look) : screen.worn();
        look.set(Slot.STANCE, 0).set(Slot.RUN, 0).set(Slot.OUTFIT, 0).set(Slot.NECKLACE, 0); // one skin for all of them
        you.wear(look, things);
        you.live(p.dt / 3f);
        p.g.flush();
        p.g.pose().pushPose();
        p.g.pose().translate(0, 0, 60);
        if (slot == Slot.NECKLACE) { // from the chin to the belt
            float scale = h * 0.95f;
            p.g.enableScissor(x + 3, y + 3, x + w - 3, y + h - 3);
            you.draw(p.g.pose(), p.g.bufferSource(), x + w * 0.5f, y + h * 0.42f + scale * 1.28f, scale, 14f, 0f, 0f);
            p.g.flush();
            p.g.disableScissor();
            p.g.pose().popPose();
            return;
        }
        you.draw(p.g.pose(), p.g.bufferSource(), x + w * (slot == Slot.RUN ? 0.63f : 0.52f), y + h - 9, (h - 17) / (slot == Slot.RUN ? 2.15f : 1.95f), slot == Slot.RUN ? 58f : 30f, 0f, 0f);
        p.g.pose().popPose();
        p.g.flush();
    }

    /** The screen closes: nobody is posing any more. */
    void leave() {
        movers.values().forEach(StandIn::leave);
        movers.clear();
    }

    // ------------------------------------------------------------ sliders

    private int height(Pad p, int x, int y, int w) {
        float at = (screen.draft().height() - PlayerLook.MIN_HEIGHT) / (PlayerLook.MAX_HEIGHT - PlayerLook.MIN_HEIGHT);
        float metres = 1.75f * screen.draft().height();
        slider(p, "height", Component.translatable("creator.noirm.height"), String.format(java.util.Locale.ROOT, "%.2f m", metres), x, y, w, at, 0,
                v -> screen.draft().setHeight(Math.round((PlayerLook.MIN_HEIGHT + v * (PlayerLook.MAX_HEIGHT - PlayerLook.MIN_HEIGHT)) * 100f) / 100f),
                () -> screen.draft().setHeight(1f), Component.translatable("creator.noirm.height_tip"));
        y += 15;
        float reach = com.noirm.creator.Stature.reach(screen.draft().height());
        int speed = Math.round(com.noirm.creator.Stature.speed(screen.draft().height()) * 100);
        Component does = Math.abs(reach) < 0.02f && speed == 0 ? Component.translatable("creator.noirm.height_plain")
                : Component.translatable("creator.noirm.height_does", String.format(java.util.Locale.ROOT, "%+.1f", reach), String.format(java.util.Locale.ROOT, "%+d", speed));
        Desk.scaled(p.g, p.font, does.getString(), x + 78, y, 0.75f, Desk.INK_DIM, false);
        return y + 11;
    }

    private int dial(Pad p, Dial dial, int x, int y, int w) {
        int value = screen.draft().dial(dial);
        slider(p, dial.key(), Component.translatable("creator.noirm.dial." + dial.key()), value > 0 ? "+" + value : "" + value, x, y, w,
                (value + Dial.REACH) / (2f * Dial.REACH), 2 * Dial.REACH, v -> screen.draft().setDial(dial, most(dial, Math.round(v * 2 * Dial.REACH) - Dial.REACH)),
                () -> screen.draft().setDial(dial, most(dial, 0)), Component.translatable(cuts(dial) ? "creator.noirm.hair.shorter" : "creator.noirm.dial_tip"));
        return y + 17;
    }

    private boolean cuts(Dial dial) {
        return dial == Dial.HAIR_LENGTH && screen.hairOnly();
    }

    /** Scissors make nothing longer. */
    private int most(Dial dial, int value) {
        return cuts(dial) ? Math.min(value, screen.grownHair()) : value;
    }

    private void slider(Pad p, String id, Component name, String value, int x, int y, int w, float at, int ticks, java.util.function.Consumer<Float> set,
                        Runnable reset, Component tip) {
        int label = 78;
        Desk.ink(p.g, p.font, name, x, y + 3, label - 4, Desk.INK);
        p.area(x, y, label - 4, 13, () -> {
            screen.remember();
            reset.run();
        }, tip);
        int bx = x + label;
        int bw = w - label - 34;
        Desk.draw(p.g, "line", bx - 2, y + 5, bw + 4, 4, 0xD03A2418);
        for (int i = 0; i <= ticks; i++) {
            int tx = bx + Math.round(bw * i / (float) ticks);
            boolean middle = i * 2 == ticks;
            p.g.fill(tx, y + (middle ? 3 : 5), tx + 1, y + (middle ? 11 : 9), middle ? 0xB05A3A22 : 0x705A3A22);
        }
        boolean over = p.over(bx - 4, y, bw + 8, 13) || p.dragging(id);
        float a = p.glow("knob_" + id, over);
        int kx = bx + Math.round(bw * at) - 4;
        Desk.draw(p.g, "knob", kx, y + 1, 9, 11);
        if (a > 0f) {
            Desk.draw(p.g, "knob_hover", kx, y + 1, 9, 11, Desk.alpha(0xFFFFFF, a));
        }
        p.g.drawString(p.font, value, x + w - p.font.width(value), y + 3, Desk.INK_DIM, false);
        p.bar(id, bx, y, bw, 13, set);
    }

    // ------------------------------------------------------------ colours

    private int colour(Pad p, Tone tone, int x, int y, int w) {
        GuiGraphics g = p.g;
        PlayerLook look = screen.draft();
        int now = look.color(tone);
        g.drawString(p.font, Component.translatable("creator.noirm.tone." + tone.key()), x, y + 1, Desk.INK, false);
        String hex = String.format("#%06X", now);
        g.drawString(p.font, hex, x + w - p.font.width(hex) - 15, y + 1, Desk.INK_FAINT, false);
        blot(g, x + w - 12, y - 1, 12, now, 0f, false);
        y += 14;
        int[] palette = tone.palette();
        int px = 13;
        int columns = (w + 2) / (px + 2);
        for (int i = 0; i < palette.length; i++) {
            int bx = x + i % columns * (px + 2);
            int by = y + i / columns * (px + 2);
            if (!p.shows(by, px)) {
                continue;
            }
            int rgb = palette[i];
            boolean over = p.over(bx, by, px + 1, px + 1);
            float a = p.glow("ink_" + tone.key() + i, over);
            blot(g, bx, by, px, rgb, a, rgb == now);
            if (over) {
                trying = tone.key() + i;
                tried = look.copy().setColor(tone, rgb);
            }
            p.area(bx, by, px + 1, px + 1, () -> {
                screen.remember();
                wear(tone, rgb);
            });
        }
        y += (palette.length + columns - 1) / columns * (px + 2) + 5;
        // any other colour: hue, strength, light
        if (tuned != tone && part().tones().length > 0 && Arrays.asList(part().tones()).indexOf(tone) == 0 && tuned == null) {
            tuned = tone;
            tunedRgb = -1;
        }
        if (tuned == tone) {
            if (tunedRgb != now) {
                hsv = Colours.hsv(now);
                tunedRgb = now;
            }
            String[] names = {"hue", "saturation", "brightness"};
            for (int i = 0; i < 3; i++) {
                y = rainbow(p, tone, i, names[i], x, y, w);
            }
        }
        return y + 4;
    }

    private void wear(Tone tone, int rgb) {
        screen.draft().setColor(tone, rgb);
        if (tone == Tone.EYE2 && screen.draft().get(Slot.ODD_EYE) == 0) {
            screen.draft().set(Slot.ODD_EYE, 1);
        } else if (tone == Tone.LIPS) {
            screen.draft().set(Slot.LIPS, 1);
        } else if (tone == Tone.BROW) {
            screen.draft().set(Slot.BROW_COLOUR, 1);
        } else if (tone == Tone.HAIR2 && screen.draft().get(Slot.HAIR_DYE) == 0) {
            screen.draft().set(Slot.HAIR_DYE, 1);
        } else if (tone == Tone.NAILS && screen.draft().get(Slot.NAILS) == 0) {
            screen.draft().set(Slot.NAILS, 1);
        }
    }

    private int rainbow(Pad p, Tone tone, int channel, String name, int x, int y, int w) {
        int label = 78;
        Desk.ink(p.g, p.font, Component.translatable("creator.noirm." + name), x, y + 2, label - 4, Desk.INK_DIM);
        int bx = x + label;
        int bw = w - label - 3;
        p.g.fill(bx - 1, y + 2, bx + bw + 1, y + 10, 0xFF3A2418);
        for (int i = 0; i < bw; i += 2) {
            float[] c = hsv.clone();
            c[channel] = i / (float) bw;
            if (channel == 0) {
                c[1] = Math.max(0.55f, c[1]);
                c[2] = Math.max(0.6f, c[2]);
            }
            p.g.fill(bx + i, y + 3, Math.min(bx + i + 2, bx + bw), y + 9, 0xFF000000 | Colours.rgb(c));
        }
        String id = tone.key() + channel;
        float a = p.glow("knob_" + id, p.over(bx - 4, y, bw + 8, 12) || p.dragging(id));
        int kx = bx + Math.round(bw * hsv[channel]) - 4;
        Desk.draw(p.g, "knob", kx, y + 1, 9, 11);
        if (a > 0f) {
            Desk.draw(p.g, "knob_hover", kx, y + 1, 9, 11, Desk.alpha(0xFFFFFF, a));
        }
        p.bar(id, bx, y, bw, 12, v -> {
            hsv[channel] = v;
            tunedRgb = Colours.rgb(hsv);
            wear(tone, tunedRgb);
        });
        return y + 14;
    }

    /** A drop of dye. */
    private static void blot(GuiGraphics g, int x, int y, int px, int rgb, float over, boolean chosen) {
        int edge = chosen ? Desk.RED : Theme.mix(0xFF4A2E1C, Desk.INK, over);
        int grow = chosen ? 1 : Math.round(over);
        g.fill(x + 1 - grow, y - grow, x + px - 1 + grow, y + px + grow, edge);
        g.fill(x - grow, y + 1 - grow, x + px + grow, y + px - 1 + grow, edge);
        int c = 0xFF000000 | rgb;
        g.fill(x + 1, y + 1, x + px - 1, y + px - 1, c);
        g.fill(x + 2, y + 2, x + px - 4, y + 3, Theme.mix(c, 0xFFFFFFFF, 0.28f));
        g.fill(x + 1, y + px - 2, x + px - 1, y + px - 1, Theme.mix(c, 0xFF000000, 0.25f));
    }

    boolean scrolled(double delta) {
        scrollTo = Mth.clamp(scrollTo - (float) delta * 30f, 0, Math.max(0, tall - room));
        return true;
    }
}
