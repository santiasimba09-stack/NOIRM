package com.noirm.client.creator;

import com.noirm.creator.Childhood;
import com.noirm.creator.CreatorPackets;
import com.noirm.run.RunSettings;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.List;

/** Where you come from, and three moments you answered in your own way. */
final class ChildhoodPage extends FatePage {
    private static final List<String> ORIGINS = List.of("clan_heir", "orphan", "war_refugee", "merchant_kid", "root_recruit", "missing_nin_child", "hermit");

    final Reel reel = new Reel();
    /** 0 the origin, then the moments. */
    private int leaf;

    ChildhoodPage(CreatorScreen screen) {
        super(screen);
    }

    private boolean origin() {
        return !state().origin().isEmpty();
    }

    private int first() {
        return origin() ? 0 : 1;
    }

    static List<Reel.Cell> cells() {
        return ORIGINS.stream().map(o -> Reel.Cell.sign("origin." + o)).toList();
    }

    void spin() {
        reel.spin(cells(), Reel.Cell.sign("origin." + state().origin()), state().run().originTier());
    }

    /** How grown you are on this leaf: the figure is this much of its size. */
    float grown() {
        Childhood.View here = leaf == 0 || leaf > state().moments().size() ? null : state().moments().get(leaf - 1);
        return here == null ? 1f : 0.36f + 0.04f * Math.max(here.kind().equals(Childhood.FAMILY) ? 5 : 4, here.age());
    }

    @Override
    void opened() {
        super.opened();
        leaf = Math.max(leaf, first());
        look();
    }

    private void look() {
        if (leaf == 0 && reel.blank()) {
            spin();
        }
    }

    private void show(int to) {
        if (to != leaf) {
            leaf = to;
            turn();
            look();
        }
    }

    @Override
    boolean next() {
        if (leaf >= state().moments().size()) {
            return false;
        }
        show(leaf + 1);
        return true;
    }

    @Override
    boolean back() {
        if (leaf <= first()) {
            return false;
        }
        show(leaf - 1);
        return true;
    }

    @Override
    void draw(Pad p, int x, int y, int w, int h) {
        int bottom = y + h - 12;
        y = heading(p, "step.childhood", Component.translatable("creator.noirm.childhood.title"), x, y, w);
        int cx = x + 3;
        List<Component> names = new java.util.ArrayList<>();
        int wide = 0;
        for (int i = first(); i <= state().moments().size(); i++) {
            Component name = Component.translatable("creator.noirm.childhood.origin");
            if (i > 0) {
                Childhood.View m = state().moments().get(i - 1);
                name = m.kind().equals("moment") ? Component.translatable("creator.noirm.childhood.age", m.age()) : Component.translatable("creator.noirm.childhood.tab." + m.kind());
            }
            names.add(name);
            wide += p.font.width(name);
        }
        int gap = net.minecraft.util.Mth.clamp((w - 6 - wide) / Math.max(1, names.size() - 1), 4, 12);
        for (int i = 0; i < names.size(); i++) {
            int at = first() + i;
            cx += p.word("leaf" + at, names.get(i), cx, y, at == leaf, () -> show(at)) + gap;
        }
        y += 14;
        Desk.draw(p.g, "line", x, y - 1, w, 3, 0x605A3A22);
        y += 6;
        if (leaf == 0) {
            origin(p, x, y, w, bottom);
        } else if (leaf <= state().moments().size()) {
            Childhood.View m = state().moments().get(leaf - 1);
            switch (m.kind()) {
                case Childhood.FAMILY -> family(p, m, x, y, w, bottom);
                case Childhood.FRIEND -> friend(p, m, x, y, w, bottom);
                default -> moment(p, m, x, y, w, bottom);
            }
        }
    }

    /** What stands for a trade: something from their corner of the house. */
    private static final java.util.Map<String, net.minecraft.world.item.Item> TOOLS = java.util.Map.of("smith", net.minecraft.world.item.Items.ANVIL,
            "healer", net.minecraft.world.item.Items.BREWING_STAND, "farmer", net.minecraft.world.item.Items.HAY_BLOCK, "fisher", net.minecraft.world.item.Items.COD,
            "carpenter", net.minecraft.world.item.Items.STONECUTTER, "weaver", net.minecraft.world.item.Items.LOOM, "cook", net.minecraft.world.item.Items.SMOKER,
            "scribe", net.minecraft.world.item.Items.LECTERN);

    /** Your parents by name, how they are, and what the family did. */
    private void family(Pad p, Childhood.View m, int x, int y, int w, int bottom) {
        GuiGraphics g = p.g;
        com.noirm.creator.Kin.View kin = state().kin();
        int half = w / 2;
        for (int i = 0; i < 2; i++) {
            int px = x + i * half;
            Desk.scaled(g, p.font, Component.translatable("creator.noirm.childhood." + (i == 0 ? "father" : "mother")).getString(), px, y, 0.75f, Desk.INK_FAINT, false);
            Desk.ink(g, p.font, Component.literal(i == 0 ? kin.father() : kin.mother()), px, y + 8, half - 4, Desk.INK);
        }
        y = words(p, Component.translatable("creator.noirm.childhood.fate." + kin.fate()), x, y + 21, w, kin.fate().equals("alive") ? GOOD : BAD, open) + 4;
        Desk.draw(g, "line", x, y - 1, w, 3, 0x605A3A22);
        y += 5;
        String chosen = screen.answer(m.id());
        scrolling(p, x, y, w, bottom, sy -> {
            int yy = words(p, Component.translatable(m.key()), x, sy, w, Desk.INK, open) + 4;
            int col = (w - 4) / 2, row = 0;
            for (Childhood.ChoiceView c : m.choices()) {
                int tx = x + (row % 2) * (col + 4), ty = yy + row / 2 * 23;
                boolean on = c.id().equals(chosen);
                strip(p, "trade_" + c.id(), tx, ty, col, 21, on, () -> {
                    screen.answer(m.id(), c.id());
                    CreatorSounds.brush();
                }, does(c));
                g.renderItem(new net.minecraft.world.item.ItemStack(TOOLS.getOrDefault(c.id(), net.minecraft.world.item.Items.CRAFTING_TABLE)), tx + 4, ty + 2);
                Desk.ink(g, p.font, Component.translatable(m.key() + "." + c.id()), tx + 24, ty + 7, col - 28, on ? Desk.RED : Desk.INK);
                row++;
            }
            yy += (row + 1) / 2 * 23 + 3;
            for (Childhood.ChoiceView c : m.choices()) {
                if (c.id().equals(chosen)) {
                    yy = words(p, Component.translatable(m.key() + "." + c.id() + ".then"), x, yy, w, Desk.INK, 1f) + 2;
                    yy = Desk.words(g, p.font, does(c), x, yy, w, Desk.INK_DIM) + 4;
                }
            }
            return words(p, Component.translatable("creator.noirm.childhood.house_tip"), x, yy, w, Desk.INK_FAINT, open) + 2;
        });
    }

    private com.noirm.entity.SparringNinja body;
    private String whose = "";

    /** The one you grew up with, as they will stand in front of you, and how it was between you. */
    private void friend(Pad p, Childhood.View m, int x, int y, int w, int bottom) {
        GuiGraphics g = p.g;
        com.noirm.creator.Kin.View kin = state().kin();
        int tall = 78, wide = 64;
        Desk.nine(g, "card", x, y, wide, tall, 9, 1f);
        portrait(p, kin, x + wide / 2, y + tall - 6, x, y, wide, tall);
        int tx = x + wide + 8, room = w - wide - 8;
        Crests.draw(g, kin.friendId(), tx, y + 2, 16, 0xFF000000 | Crests.colour(kin.friendId()));
        Desk.ink(g, p.font, Component.literal(kin.friend()), tx + 20, y + 6, room - 20, Desk.INK);
        words(p, Component.translatable(m.key()), tx, y + 24, room, Desk.INK, open);
        choices(p, m, x, y + tall + 5, w, bottom, sy -> sy, yy -> words(p, Component.translatable("creator.noirm.childhood.friend_tip"), x, yy + 2, w, Desk.INK_FAINT, open) + 2);
    }

    private void portrait(Pad p, com.noirm.creator.Kin.View kin, int cx, int feet, int x, int y, int w, int h) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        if (body == null || !whose.equals(kin.friendLook())) {
            whose = kin.friendLook();
            body = com.noirm.registry.NoirmEntities.SPARRING_NINJA.get().create(mc.level);
            if (body == null) {
                return;
            }
            body.previewLook(whose);
        }
        float turn = net.minecraft.util.Mth.clamp((cx - p.mx) * 0.4f, -35f, 35f);
        body.tickCount = (int) (net.minecraft.Util.getMillis() / 50L);
        body.yBodyRot = body.yBodyRotO = 180f + turn * 0.6f;
        body.yHeadRot = body.yHeadRotO = 180f + turn;
        body.setYRot(180f + turn);
        p.g.flush();
        p.g.enableScissor(x + 4, y + 4, x + w - 4, y + h - 4);
        com.noirm.client.anim.HumanoidAnimator.portrait(body, () -> net.minecraft.client.gui.screens.inventory.InventoryScreen.renderEntityInInventory(p.g, cx, feet + 26, 42,
                new org.joml.Quaternionf().rotateZ((float) Math.PI), null, body));
        p.g.flush();
        p.g.disableScissor();
    }

    private void origin(Pad p, int x, int y, int w, int bottom) {
        reel.draw(p, x, y, w);
        y += Reel.HEIGHT + 9;
        String id = state().origin();
        float a = reel.shown();
        if (a > 0f) {
            int cx = x + w / 2;
            String name = Component.translatable("living.origin." + id).getString();
            Desk.scaled(p.g, p.font, name, cx - p.font.width(name) * 0.75f, y, 1.5f, Desk.alpha(Desk.INK, Math.max(a, 0.03f)), false);
            y += 16;
            y = odds(p, state().run().originChance(), state().run().originTier(), RunSettings.Part.ORIGIN, cx, y) + 4;
            scrolling(p, x, y, w, bottom - 22, sy -> {
                int yy = words(p, Component.translatable("living.origin." + id + ".desc"), x, sy, w, Desk.INK, a) + 4;
                for (String part : new String[] {"start", "parents", "quest"}) {
                    yy = words(p, Component.translatable("living.origin." + id + "." + part), x, yy, w, Desk.INK_DIM, a) + 3;
                }
                return yy;
            });
        }
        reroll(p, "origin_dice", rerollText("creator.noirm.origin.reroll", "creator.noirm.origin.no_rerolls", state().originRerollsLeft()), state().originRerollsLeft(),
                reel.spinning(), x, bottom - 18, w, CreatorPackets.Action.Kind.REROLL_ORIGIN, Component.translatable("creator.noirm.origin.reroll_tip"));
    }

    private void moment(Pad p, Childhood.View moment, int x, int y, int w, int bottom) {
        GuiGraphics g = p.g;
        // the picture is painted from left to right
        int seen = Math.round(w * Math.min(1f, open * 1.05f));
        g.enableScissor(x, y - 4, x + seen, y + 80);
        y += Signs.scene(g, moment.id(), x, y - 3, w, 0.92f) + 2;
        g.disableScissor();
        choices(p, moment, x, y, w, bottom, sy -> words(p, Component.translatable(moment.key()), x, sy, w, Desk.INK, open) + 6, yy -> yy);
    }

    /** The answers to a moment on strips of paper, between what stands over them and what stands under. */
    private void choices(Pad p, Childhood.View moment, int x, int top, int w, int bottom, java.util.function.IntUnaryOperator over, java.util.function.IntUnaryOperator under) {
        GuiGraphics g = p.g;
        String chosen = screen.answer(moment.id());
        scrolling(p, x, top, w, bottom, sy -> {
            int yy = over.applyAsInt(sy);
            for (Childhood.ChoiceView choice : moment.choices()) {
                boolean on = choice.id().equals(chosen);
                String key = moment.key() + "." + choice.id();
                Component does = does(choice);
                List<net.minecraft.util.FormattedCharSequence> says = p.font.split(Component.translatable(key), w - 18);
                List<net.minecraft.util.FormattedCharSequence> then = on ? p.font.split(Component.translatable(key + ".then"), w - 18) : List.of();
                int sh = 9 + says.size() * 10 + (on ? then.size() * 10 + 1 : 0) + 11;
                strip(p, "answer_" + choice.id(), x, yy, w, sh, on, () -> {
                    screen.answer(moment.id(), choice.id());
                    CreatorSounds.brush();
                });
                int ty = yy + 5;
                for (var line : says) {
                    g.drawString(p.font, line, x + 9, ty, on ? Desk.RED : Desk.INK, false);
                    ty += 10;
                }
                if (on) {
                    ty += 1;
                    for (var line : then) {
                        g.drawString(p.font, line, x + 9, ty, Desk.INK_DIM, false);
                        ty += 10;
                    }
                }
                g.drawString(p.font, Desk.fitted(p.font, does, w - 18), x + 9, ty + 1, Desk.INK_DIM, false);
                yy += sh + 3;
            }
            return under.applyAsInt(yy);
        });
    }

    static Component does(Childhood.ChoiceView choice) {
        MutableComponent out = effects(choice.perks());
        if (choice.ryo() > 0) {
            if (!choice.perks().isEmpty()) {
                out.append(", ");
            }
            out.append(Component.translatable("creator.noirm.childhood.ryo", choice.ryo()).withStyle(s -> s.withColor(GOOD & 0xFFFFFF)));
        }
        return out;
    }
}
