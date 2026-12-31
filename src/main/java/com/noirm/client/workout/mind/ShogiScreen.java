package com.noirm.client.workout.mind;

import com.noirm.Noirm;
import com.noirm.client.ui.HudKit;
import com.noirm.client.ui.Theme;
import com.noirm.player.ShinobiCapability;
import com.noirm.workout.Books;
import com.noirm.workout.mind.Shogi;
import com.noirm.workout.mind.Shogi.Move;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;

/** The board of small shogi, seen from above, against the old player (or whoever sits there). Click a piece, then a square; a promoted piece shows its red side. */
public final class ShogiScreen extends MindScreen {
    private static final ResourceLocation PIECES = Noirm.id("textures/gui/gym/shogi.png");
    private static final int CELL = 34;
    private final int level;
    private Shogi board = new Shogi();
    private List<Move> moves = board.moves();
    private int from = -1, won, waits;
    private Move last, choice;
    private long movedAt;
    private CompletableFuture<Move> thinking;
    private boolean check, hints;

    private ShogiScreen(int level) {
        super("shogi");
        this.level = level;
    }

    public static void open() {
        Minecraft mc = Minecraft.getInstance();
        int level = mc.player == null ? 1 : ShinobiCapability.get(mc.player).map(d -> Math.max(1, d.body().count("shogi_level"))).orElse(1);
        ShogiScreen s = new ShogiScreen(level);
        s.hints = mc.player != null && ShinobiCapability.get(mc.player).map(d -> Books.read(d.body(), "shogi")).orElse(false);
        mc.setScreen(s);
    }

    @Override
    boolean front() {
        return false;
    }

    @Override
    boolean showsPoints() {
        return false;
    }

    @Override
    int score() {
        return won > 0 ? level : 0;
    }

    @Override
    void play() {
        if (board.turn > 0) {
            return;
        }
        if (thinking == null) {
            waits = 16 + random.nextInt(22);
            Shogi copy = new Shogi(board);
            thinking = CompletableFuture.supplyAsync(() -> copy.think(level, new java.util.Random()));
        }
        if (--waits <= 0 && thinking.isDone()) {
            Move m = thinking.join();
            thinking = null;
            if (m == null) {
                ends(1);
            } else {
                move(m);
            }
        }
    }

    private void move(Move m) {
        boolean takes = !m.drop() && board.at[m.to()] != 0;
        board.play(m);
        last = m;
        from = -1;
        choice = null;
        movedAt = System.currentTimeMillis();
        moves = board.moves();
        check = board.check(board.turn);
        sound(SoundEvents.WOOD_PLACE, takes ? 1.1f : 0.8f, takes ? 1.2f : 1.5f);
        if (moves.isEmpty()) {
            ends(-board.turn);
        } else if (check) {
            sound(SoundEvents.NOTE_BLOCK_HAT.value(), 0.8f, 0.7f);
        }
    }

    private void ends(int who) {
        won = who;
        overAt = System.currentTimeMillis() + 1800;
        sound(who > 0 ? SoundEvents.AMETHYST_BLOCK_CHIME : SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 1.2f, who > 0 ? 0.8f : 0.5f);
    }

    private int left() {
        return width / 2 - CELL * 5 / 2;
    }

    private int top() {
        return height / 2 - CELL * 5 / 2;
    }

    /** The square under the mouse, 100 + the piece in your hand, or -1. */
    private int under(double mx, double my) {
        int x = (int) Math.floor((mx - left()) / CELL), y = (int) Math.floor((my - top()) / CELL);
        if (x >= 0 && x < 5 && y >= 0 && y < 5) {
            return y * 5 + x;
        }
        int hx = left() + CELL * 5 + 16;
        if (mx >= hx && mx < hx + 64) {
            int i = 0;
            for (int p = Shogi.GOLD; p <= Shogi.PAWN; p++) {
                if (board.hand[0][p] > 0) {
                    int px = hx + i % 2 * 32, py = top() + CELL * 5 - 34 - i / 2 * 36;
                    if (mx >= px && mx < px + 30 && my >= py && my < py + 34) {
                        return 100 + p;
                    }
                    i++;
                }
            }
        }
        return -1;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (overAt > 0 || board.turn < 0) {
            return true;
        }
        if (choice != null) { // turn it over? left half yes, right half no
            boolean yes = mx < width / 2.0;
            move(new Move(choice.from(), choice.to(), yes));
            return true;
        }
        int at = under(mx, my);
        if (at < 0) {
            from = -1;
            return true;
        }
        if (from >= 0 && at < 25) {
            List<Move> fit = new ArrayList<>();
            for (Move m : moves) {
                if (m.from() == from && m.to() == at) {
                    fit.add(m);
                }
            }
            if (fit.size() == 1) {
                move(fit.get(0));
                return true;
            } else if (fit.size() > 1) {
                choice = fit.get(0);
                return true;
            }
        }
        from = at >= 100 || board.at[at] > 0 ? at : -1;
        if (from >= 0) {
            sound(SoundEvents.WOODEN_BUTTON_CLICK_ON, 0.4f, 1.6f);
        }
        return true;
    }

    private void piece(GuiGraphics g, int piece, float cx, float cy, float size) {
        boolean theirs = piece < 0;
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        if (theirs) {
            g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(180));
        }
        cell(g, PIECES, 0, 0, size * 48f / 54f, size, Math.abs(piece) - 1, 48, 54, 10, 0xFFFFFFFF, 1f);
        g.pose().popPose();
    }

    @Override
    void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.fill(0, 0, width, height, 0xA00A0706);
        int x = left(), y = top(), n = CELL * 5;
        g.fill(x - 7, y - 5, x + n + 11, y + n + 12, 0x80000000);
        g.fill(x - 9, y - 9, x + n + 9, y + n + 9, 0xFF3A2212);
        g.fill(x - 8, y - 8, x + n + 8, y + n + 5, 0xFFD2A05C);
        for (int i = 0; i < n + 12; i += 5) { // the grain
            g.fill(x - 8 + i, y - 8, x - 6 + i, y + n + 5, 0x14704010);
        }
        for (int i = 0; i <= 5; i++) {
            g.fill(x + i * CELL, y, x + i * CELL + 1, y + n + 1, 0xFF2A1810);
            g.fill(x, y + i * CELL, x + n + 1, y + i * CELL + 1, 0xFF2A1810);
        }
        if (last != null) {
            mark(g, last.to(), 0x50FFC94A);
            if (!last.drop()) {
                mark(g, last.from(), 0x28FFC94A);
            }
        }
        if (from >= 0 && from < 25) {
            mark(g, from, 0x70FFC94A);
        }
        int over = under(mouseX, mouseY);
        for (int i = 0; i < 25; i++) {
            if (board.at[i] == 0 || last != null && i == last.to() && System.currentTimeMillis() - movedAt < 130) {
                continue;
            }
            piece(g, board.at[i], x + i % 5 * CELL + CELL / 2f, y + i / 5 * CELL + CELL / 2f, i == over && board.at[i] > 0 && board.turn > 0 ? 35 : 32);
        }
        if (last != null && System.currentTimeMillis() - movedAt < 130) { // it comes down on the board
            float k = (System.currentTimeMillis() - movedAt) / 130f;
            piece(g, board.at[last.to()], x + last.to() % 5 * CELL + CELL / 2f, y + last.to() / 5 * CELL + CELL / 2f - 10 * (1 - k), 32 + 12 * (1 - k));
        }
        if (from >= 0 && choice == null) {
            for (Move m : moves) {
                if (m.from() == from) {
                    int cx = x + m.to() % 5 * CELL + CELL / 2, cy = y + m.to() / 5 * CELL + CELL / 2, r = board.at[m.to()] == 0 ? 3 : 5;
                    g.fill(cx - r, cy - r, cx + r, cy + r, board.at[m.to()] == 0 ? 0xA0201410 : 0xC0C23A2C);
                }
            }
        }
        if (hints && from < 0 && board.turn > 0) { // the book: which of yours stand in somebody's way
            Shogi other = new Shogi(board);
            other.turn = -1;
            for (Move m : other.moves()) {
                if (!m.drop() && board.at[m.to()] > 0) {
                    int cx = x + m.to() % 5 * CELL, cy = y + m.to() / 5 * CELL;
                    g.fill(cx + CELL - 6, cy + 3, cx + CELL - 2, cy + 7, 0xFFC23A2C);
                }
            }
        }
        hand(g, 0, x + n + 16, y + n - 34, -36);
        hand(g, 1, x - 16 - 62, y, 36);
        Component who = Component.translatable("mind.noirm.shogi.old", level);
        HudKit.text(g, font, who, x, y - 24, Theme.TEXT_DIM, 1f);
        Component says = won > 0 ? Component.translatable("mind.noirm.shogi.won") : won < 0 ? Component.translatable("mind.noirm.shogi.lost")
                : choice != null ? Component.translatable("mind.noirm.shogi.turn") : check ? Component.translatable("mind.noirm.shogi.check")
                : board.turn > 0 ? Component.translatable("mind.noirm.shogi.yours") : Component.translatable("mind.noirm.shogi.thinks");
        HudKit.text(g, font, says, (width - font.width(says)) / 2, y + n + 18, won != 0 || check || choice != null ? GOLD : Theme.TEXT, 1f);
        if (choice != null) {
            int p = Math.abs(board.at[choice.from()]);
            g.fill(0, 0, width, height, 0x70000000);
            piece(g, turnedOver(p), width / 2f - 34, height / 2f, mouseX < width / 2 ? 58 : 46);
            piece(g, p, width / 2f + 34, height / 2f, mouseX >= width / 2 ? 58 : 46);
        }
    }

    private static int turnedOver(int p) {
        return switch (p) {
            case Shogi.SILVER -> Shogi.SILVER_UP;
            case Shogi.BISHOP -> Shogi.HORSE;
            case Shogi.ROOK -> Shogi.DRAGON;
            default -> Shogi.PAWN_UP;
        };
    }

    private void mark(GuiGraphics g, int at, int color) {
        g.fill(left() + at % 5 * CELL + 1, top() + at / 5 * CELL + 1, left() + at % 5 * CELL + CELL, top() + at / 5 * CELL + CELL, color);
    }

    private void hand(GuiGraphics g, int side, int x, int y, int step) {
        int i = 0;
        for (int p = Shogi.GOLD; p <= Shogi.PAWN; p++) {
            int n = board.hand[side][p];
            if (n > 0) {
                int px = x + i % 2 * 32, py = y + i / 2 * step;
                if (side == 0 && from == 100 + p) {
                    g.fill(px, py, px + 30, py + 34, 0x70FFC94A);
                }
                piece(g, side == 0 ? p : -p, px + 15, py + 17, 32);
                if (n > 1) {
                    HudKit.text(g, font, Integer.toString(n), px + 24, py + 26, INK, 1f);
                }
                i++;
            }
        }
    }

    @Override
    public void tick() {
        if (won != 0 && System.currentTimeMillis() > overAt + 1200) {
            onClose();
            return;
        }
        if (won == 0) {
            super.tick();
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        draw(g, mouseX, mouseY, partial);
    }
}
