package com.noirm.client.run;

import com.noirm.client.ui.Anim;
import com.noirm.client.ui.NoirmStyled;
import com.noirm.client.ui.UiSounds;
import com.noirm.run.RunCard;
import com.noirm.run.RunOdds;
import com.noirm.run.RunPackets;
import com.noirm.run.RunSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/**
 * The run card (docs/WAVE_UNIQUE_RUNS.md): a parchment card with what this character rolled and how rare each part was
 * under the world's settings ("1 in 37"), the rerolls spent, the Child of Fate title, and the world's run (preset, era,
 * storyteller, rules, the quirk it rolled), with its share code. {@code /noirm run card}; it also flips open once the
 * character creator finishes.
 */
public final class RunCardScreen extends Screen implements NoirmStyled {
    private final RunPackets.Card data;
    private long openedAt = -1;
    private int cx, cy, cw, ch;
    private boolean copied;
    private long copiedAt;
    private int copyX, copyY, copyW;

    public RunCardScreen(RunPackets.Card data) {
        super(Component.translatable("run.noirm.card.title"));
        this.data = data;
    }

    @Override
    protected void init() {
        cw = Math.min(width - 24, 330);
        ch = Math.min(height - 16, 230);
        cx = (width - cw) / 2;
        cy = (height - ch) / 2;
        if (openedAt < 0) {
            openedAt = Anim.now();
            UiSounds.open();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        g.fill(0, 0, width, height, 0x99000000);
        float p = Anim.easeOutCubic(Anim.progress(openedAt, 380));
        // the card flips in: it turns around its middle
        g.pose().pushPose();
        float mid = cx + cw / 2f;
        g.pose().translate(mid, cy + ch / 2f, 0);
        g.pose().scale(Math.max(0.02f, p), 0.96f + 0.04f * p, 1f);
        g.pose().translate(-mid, -(cy + ch / 2f), 0);
        g.fill(cx + 4, cy + 5, cx + cw + 4, cy + ch + 5, 0x66000000);
        WorldTableSkin.parchment(g, cx, cy, cw, ch);
        if (p > 0.6f) {
            body(g, mx, my);
        }
        g.pose().popPose();
        super.render(g, mx, my, partial);
    }

    private void body(GuiGraphics g, int mx, int my) {
        RunSettings s = data.settings();
        RunCard card = data.card();
        int x = cx + 16;
        int w = cw - 32;
        int y = cy + 12;
        WorldTableSkin.hanko(g, font, x, y - 3, 20, "運", true, WorldTableSkin.SEAL_RED, 1f);
        String name = card == null ? Component.translatable("run.noirm.card.nobody").getString() : card.name();
        g.drawString(font, name, x + 25, y, WorldTableSkin.INK, false);
        if (card != null && card.childOfFate()) {
            Component title = Component.translatable("run.noirm.card.child_of_fate");
            g.drawString(font, title, x + w - font.width(title), y, WorldTableSkin.GOLD_INK, false);
        }
        y += 10;
        scaled(g, Component.translatable("run.noirm.card.subtitle"), x + 25, y, 0.75f, WorldTableSkin.INK_DIM);
        y += 12;
        if (card != null) {
            int labelW = 30; // the category column: as wide as its longest word (at 0.75 scale), Spanish included
            for (RunCard.Pick pick : card.picks()) {
                labelW = Math.max(labelW, Math.round(font.width(Component.translatable("run.noirm.card.part." + pick.category())) * 0.75f) + 6);
            }
            labelW = Math.min(labelW, w / 3);
            for (RunCard.Pick pick : card.picks()) {
                if (y + 10 > cy + ch - 70) {
                    break;
                }
                Component what = Component.translatable("run.noirm.card.part." + pick.category());
                scaled(g, what, x, y + 1, 0.75f, WorldTableSkin.INK_FAINT);
                Component label = pick.literal() ? Component.literal(pick.label()) : Component.translatable(pick.label());
                int nx = x + labelW;
                String lab = label.getString();
                int room = w - labelW - 92;
                if (font.width(lab) > room) {
                    lab = font.plainSubstrByWidth(lab, room - font.width("…")) + "…";
                }
                g.drawString(font, lab, nx, y, WorldTableSkin.INK, false);
                RunSettings.Tier tier = pick.tierEnum();
                if (pick.chance() >= 0f) {
                    Component t = Component.translatable("run.noirm.tier." + tier.key());
                    scaled(g, t, x + w - 90, y + 1, 0.75f, WorldTableSkin.TIER_INK[tier.ordinal()]);
                    String odds = Component.translatable("run.noirm.card.one_in", RunOdds.oneIn(pick.chance())).getString();
                    g.drawString(font, odds, x + w - font.width(odds), y, tier.rare() ? WorldTableSkin.SEAL_RED : WorldTableSkin.INK_DIM, false);
                }
                y += 10;
            }
            RunCard.Pick rarest = card.rarest();
            y += 2;
            Component spent = Component.translatable("run.noirm.card.rerolls", card.rerollsUsed(), card.rerollsGiven());
            scaled(g, spent, x, y, 0.75f, WorldTableSkin.INK_DIM);
            if (rarest != null && rarest.chance() > 0f) {
                Component r = Component.translatable("run.noirm.card.rarest", RunOdds.oneIn(rarest.chance()));
                scaled(g, r, x + w - Math.round(font.width(r) * 0.75f), y, 0.75f, WorldTableSkin.SEAL_RED);
            }
            y += 10;
        } else {
            g.drawString(font, Component.translatable("run.noirm.card.no_card"), x, y, WorldTableSkin.INK_DIM, false);
            y += 12;
        }
        // the world
        int wy = Math.max(y + 2, cy + ch - 68);
        WorldTableSkin.brushLine(g, x, wy - 4, w, 4, WorldTableSkin.INK_DIM, 0.5f);
        List<FormattedCharSequence> lines = font.split(s.summary(), w);
        for (int i = 0; i < Math.min(3, lines.size()); i++) {
            g.drawString(font, lines.get(i), x, wy + i * 9, WorldTableSkin.INK_DIM, false);
        }
        wy += Math.min(3, lines.size()) * 9 + 2;
        if (s.quirk() != null) {
            scaled(g, Component.translatable("run.noirm.card.quirk", Component.translatable("run.noirm.rule." + s.quirk().key())), x, wy, 0.75f,
                    WorldTableSkin.SEAL_RED);
            wy += 8;
        }
        if (s.legacy()) {
            scaled(g, Component.translatable("run.noirm.card.legacy"), x, wy, 0.75f, WorldTableSkin.INK_FAINT);
        }
        // the share code: click to copy
        int by = cy + ch - 24;
        Component copy = Component.translatable(copied && Anim.now() - copiedAt < 1500 ? "run.noirm.screen.copied" : "run.noirm.card.copy");
        copyW = Math.max(70, font.width(copy) + 12);
        copyX = x;
        copyY = by;
        boolean over = mx >= copyX && mx < copyX + copyW && my >= by && my < by + 14;
        WorldTableSkin.token(g, copyX, by, copyW, 14, over ? 1 : 0, false);
        g.drawString(font, copy, copyX + (copyW - font.width(copy)) / 2, by + 3, 0xFFF3E2C0, false);
        Component close = Component.translatable("run.noirm.card.close");
        int closeW = Math.max(56, font.width(close) + 12);
        boolean overClose = mx >= x + w - closeW && mx < x + w && my >= by && my < by + 14;
        WorldTableSkin.token(g, x + w - closeW, by, closeW, 14, overClose ? 1 : 2, false);
        g.drawString(font, close, x + w - closeW + (closeW - font.width(close)) / 2, by + 3, 0xFFFFE9C8, false);
    }

    private void scaled(GuiGraphics g, Component c, int x, int y, float scale, int colour) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1f);
        g.drawString(font, c, 0, 0, colour, false);
        g.pose().popPose();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0 && mx >= copyX && mx < copyX + copyW && my >= copyY && my < copyY + 14) {
            Minecraft.getInstance().keyboardHandler.setClipboard(data.code());
            copied = true;
            copiedAt = Anim.now();
            UiSounds.click();
            return true;
        }
        int x = cx + 16, w = cw - 32;
        int closeW = Math.max(56, font.width(Component.translatable("run.noirm.card.close")) + 12);
        if (button == 0 && mx >= x + w - closeW && mx < x + w && my >= copyY && my < copyY + 14) {
            UiSounds.close();
            onClose();
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public void renderBackground(GuiGraphics g) {
    }
}
