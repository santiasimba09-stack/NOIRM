package com.noirm.workout.mind;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Small shogi: the real game on five by five. Six pieces a side, what you take you may put back on your side, and pieces that reach the far row turn over. Squares are numbered 0 to 24
 * from the top left; pieces of the first player (below, moves up) are positive.
 */
public final class Shogi {
    public static final int KING = 1, GOLD = 2, SILVER = 3, BISHOP = 4, ROOK = 5, PAWN = 6, SILVER_UP = 7, HORSE = 8, DRAGON = 9, PAWN_UP = 10;
    private static final int[] WORTH = {0, 10000, 540, 470, 640, 760, 100, 560, 900, 1050, 320};
    private static final int[][] GOLD_STEPS = {{0, -1}, {-1, -1}, {1, -1}, {-1, 0}, {1, 0}, {0, 1}}, SILVER_STEPS = {{0, -1}, {-1, -1}, {1, -1}, {-1, 1}, {1, 1}},
            KING_STEPS = {{0, -1}, {-1, -1}, {1, -1}, {-1, 0}, {1, 0}, {0, 1}, {-1, 1}, {1, 1}}, SLANT = {{-1, -1}, {1, -1}, {-1, 1}, {1, 1}}, CROSS = {{0, -1}, {-1, 0}, {1, 0}, {0, 1}};

    /** {@code from} 0 to 24, or 100 + the piece when it comes from the hand. */
    public record Move(int from, int to, boolean turns) {
        public boolean drop() {
            return from >= 100;
        }
    }

    public final int[] at = new int[25];
    /** What each side has taken, by piece (0 the first player). */
    public final int[][] hand = new int[2][7];
    /** Whose turn: 1 the first player, -1 the other. */
    public int turn = 1;

    public Shogi() {
        int[] back = {KING, GOLD, SILVER, BISHOP, ROOK};
        for (int i = 0; i < 5; i++) {
            at[20 + i] = back[i];
            at[4 - i] = -back[i];
        }
        at[15] = PAWN;
        at[9] = -PAWN;
    }

    public Shogi(Shogi o) {
        System.arraycopy(o.at, 0, at, 0, 25);
        hand[0] = o.hand[0].clone();
        hand[1] = o.hand[1].clone();
        turn = o.turn;
    }

    public static int plain(int piece) {
        return switch (Math.abs(piece)) {
            case SILVER_UP -> SILVER;
            case HORSE -> BISHOP;
            case DRAGON -> ROOK;
            case PAWN_UP -> PAWN;
            default -> Math.abs(piece);
        };
    }

    private static int turned(int piece) {
        return switch (piece) {
            case SILVER -> SILVER_UP;
            case BISHOP -> HORSE;
            case ROOK -> DRAGON;
            case PAWN -> PAWN_UP;
            default -> piece;
        };
    }

    public static boolean canTurn(int piece) {
        return turned(Math.abs(piece)) != Math.abs(piece);
    }

    private static int far(int side) {
        return side > 0 ? 0 : 4;
    }

    public void play(Move m) {
        int side = turn > 0 ? 0 : 1;
        if (m.drop()) {
            hand[side][m.from - 100]--;
            at[m.to] = turn * (m.from - 100);
        } else {
            int piece = Math.abs(at[m.from]), taken = at[m.to];
            if (taken != 0) {
                hand[side][plain(taken)]++;
            }
            at[m.to] = turn * (m.turns ? turned(piece) : piece);
            at[m.from] = 0;
        }
        turn = -turn;
    }

    private void steps(List<Move> out, int from, int side, int[][] steps, boolean far) {
        int x = from % 5, y = from / 5, piece = Math.abs(at[from]);
        for (int[] s : steps) {
            int nx = x + s[0] * side, ny = y + s[1] * side;
            while (nx >= 0 && nx < 5 && ny >= 0 && ny < 5) {
                int to = ny * 5 + nx, there = at[to];
                if (there * side > 0) {
                    break;
                }
                boolean may = canTurn(piece) && (ny == far(side) || y == far(side));
                if (may) {
                    out.add(new Move(from, to, true));
                }
                if (!(piece == PAWN && ny == far(side))) {
                    out.add(new Move(from, to, false));
                }
                if (!far || there != 0) {
                    break;
                }
                nx += s[0] * side;
                ny += s[1] * side;
            }
        }
    }

    /** Every move of whoever's turn it is, also those that leave their king to be taken. */
    private List<Move> all() {
        List<Move> out = new ArrayList<>(48);
        for (int i = 0; i < 25; i++) {
            if (at[i] * turn <= 0) {
                continue;
            }
            switch (Math.abs(at[i])) {
                case KING -> steps(out, i, turn, KING_STEPS, false);
                case GOLD, SILVER_UP, PAWN_UP -> steps(out, i, turn, GOLD_STEPS, false);
                case SILVER -> steps(out, i, turn, SILVER_STEPS, false);
                case PAWN -> steps(out, i, turn, new int[][] {{0, -1}}, false);
                case BISHOP -> steps(out, i, turn, SLANT, true);
                case ROOK -> steps(out, i, turn, CROSS, true);
                case HORSE -> {
                    steps(out, i, turn, SLANT, true);
                    steps(out, i, turn, CROSS, false);
                }
                case DRAGON -> {
                    steps(out, i, turn, CROSS, true);
                    steps(out, i, turn, SLANT, false);
                }
                default -> {}
            }
        }
        int[] mine = hand[turn > 0 ? 0 : 1];
        for (int p = GOLD; p <= PAWN; p++) {
            if (mine[p] <= 0) {
                continue;
            }
            for (int to = 0; to < 25; to++) {
                if (at[to] != 0 || p == PAWN && (to / 5 == far(turn) || pawnOn(to % 5))) {
                    continue;
                }
                out.add(new Move(100 + p, to, false));
            }
        }
        return out;
    }

    private boolean pawnOn(int file) {
        for (int y = 0; y < 5; y++) {
            if (at[y * 5 + file] == turn * PAWN) {
                return true;
            }
        }
        return false;
    }

    /** Could {@code side}'s king be taken now? */
    public boolean check(int side) {
        int king = -1;
        for (int i = 0; i < 25; i++) {
            if (at[i] == side * KING) {
                king = i;
            }
        }
        if (king < 0) {
            return true;
        }
        int was = turn;
        turn = -side;
        boolean hit = false;
        for (Move m : all()) {
            if (m.to == king) {
                hit = true;
                break;
            }
        }
        turn = was;
        return hit;
    }

    /** The moves that are allowed. */
    public List<Move> moves() {
        List<Move> out = new ArrayList<>();
        for (Move m : all()) {
            Shogi next = new Shogi(this);
            next.play(m);
            if (next.check(turn)) {
                continue;
            }
            if (m.from == 100 + PAWN && next.check(next.turn) && next.stuck()) { // a pawn from the hand may not end the game
                continue;
            }
            out.add(m);
        }
        return out;
    }

    private boolean stuck() {
        for (Move m : all()) {
            Shogi next = new Shogi(this);
            next.play(m);
            if (!next.check(turn)) {
                return false;
            }
        }
        return true;
    }

    private int worth() {
        int v = 0;
        for (int i = 0; i < 25; i++) {
            int p = at[i];
            if (p != 0) {
                int s = Integer.signum(p), y = i / 5, x = i % 5;
                v += s * (WORTH[s * p] + (s * p == KING ? 0 : (2 - Math.abs(x - 2)) * 6 + (s > 0 ? 4 - y : y) * 5));
            }
        }
        for (int p = GOLD; p <= PAWN; p++) {
            v += (hand[0][p] - hand[1][p]) * (WORTH[p] * 11 / 10);
        }
        return v * turn;
    }

    private int search(int depth, int alpha, int beta) {
        if (depth == 0) {
            return worth();
        }
        List<Move> all = all();
        all.sort((a, b) -> Integer.compare(gain(b), gain(a)));
        for (Move m : all) {
            if (at[m.to] == -turn * KING) {
                return 90000 + depth;
            }
        }
        int best = -99999;
        for (Move m : all) {
            Shogi next = new Shogi(this);
            next.play(m);
            int v = -next.search(depth - 1, -beta, -alpha);
            if (v > best) {
                best = v;
            }
            alpha = Math.max(alpha, v);
            if (alpha >= beta) {
                break;
            }
        }
        return best;
    }

    private int gain(Move m) {
        return m.drop() ? 0 : WORTH[Math.abs(at[m.to])] * 8 - WORTH[Math.abs(at[m.from])] / 10 + (m.turns ? 300 : 0) + 1;
    }

    /** What a player of {@code level} 1 to 10 would do; null: nothing left, they lost. */
    public Move think(int level, Random random) {
        List<Move> moves = moves();
        if (moves.isEmpty()) {
            return null;
        }
        int depth = level <= 2 ? 1 : level <= 5 ? 2 : level <= 8 ? 3 : 4;
        float slips = new float[] {.5f, .3f, .3f, .18f, .08f, .16f, .08f, .02f, .04f, 0f}[Math.max(0, Math.min(9, level - 1))];
        if (random.nextFloat() < slips) {
            return moves.get(random.nextInt(moves.size()));
        }
        moves.sort((a, b) -> Integer.compare(gain(b), gain(a)));
        Move best = null;
        int top = -999999;
        for (Move m : moves) {
            Shogi next = new Shogi(this);
            next.play(m);
            int v = -next.search(depth - 1, -999999, -top) + random.nextInt(12);
            if (v > top) {
                top = v;
                best = m;
            }
        }
        return best;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Shogi s && s.turn == turn && Arrays.equals(s.at, at) && Arrays.deepEquals(s.hand, hand);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(at) * 31 + Arrays.deepHashCode(hand) * 7 + turn;
    }
}
