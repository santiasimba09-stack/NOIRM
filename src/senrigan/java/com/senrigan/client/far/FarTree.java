package com.senrigan.client.far;

import com.senrigan.far.FarSource;
import com.senrigan.far.FarTile;
import com.senrigan.far.Mesher;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.PriorityBlockingQueue;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Which tiles are drawn. Squares of 2 km are cut into four again and again until a step of land is no wider on the screen than "how fine"
 * asks. What isn't ready is stood in for by the square it was cut from, so there is never a hole, and a new cut melts in.
 */
final class FarTree {
    static final int TOP = FarTile.LEVELS - 1;
    private static final int NEW = 0, ASKED = 1, READY = 2;
    private static final float MELT = .4f;

    static final class Node {
        final int level, x, z;
        final Node parent;
        Node[] kids;
        volatile int state;
        /** Asked for again because what it shows has changed. */
        boolean stale;
        FarGpu.Piece piece;
        int low = FarTile.BOTTOM, high = 320;
        /** 0 shows itself, 1 its four parts. */
        float open;
        int fade;
        long seen;
        double urge;
        volatile boolean gone;

        Node(Node parent, int level, int x, int z) {
            this.parent = parent;
            this.level = level;
            this.x = x;
            this.z = z;
        }
    }

    private record Made(Node node, Mesher.Mesh mesh) {}

    private record Job(Node node, double urge) {}

    private final FarSource source;
    private final FarGpu gpu;
    private final Map<Long, Node> tops = new HashMap<>();
    private final PriorityBlockingQueue<Job> jobs = new PriorityBlockingQueue<>(64, Comparator.comparingDouble(j -> -j.urge));
    private final ConcurrentLinkedQueue<Made> made = new ConcurrentLinkedQueue<>();
    private final AtomicInteger waiting = new AtomicInteger();
    private final List<Thread> workers = new ArrayList<>();
    private volatile boolean closed;
    private final List<Node> asked = new ArrayList<>();
    private long frame;
    int nodes, drawn, facesDrawn, hidden;
    /** Set by the settings and by how full the card is: steps are at most this many pixels wide. */
    double fine = 4;

    FarTree(FarSource source, FarGpu gpu, int threads) {
        this.source = source;
        this.gpu = gpu;
        for (int i = 0; i < threads; i++) {
            Thread t = new Thread(this::work, "Senrigan far land " + i);
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            t.start();
            workers.add(t);
        }
    }

    private void work() {
        Mesher mesher = new Mesher();
        while (!closed) {
            Job job;
            try {
                job = jobs.take();
            } catch (InterruptedException e) {
                return;
            }
            Node n = job.node;
            Mesher.Mesh mesh = null;
            if (!n.gone && !closed) {
                try {
                    mesh = mesher.mesh(source.make(n.level, n.x, n.z));
                } catch (RuntimeException e) {
                    com.senrigan.Senrigan.LOG.error("Far land {} {} {} failed", n.level, n.x, n.z, e);
                }
            }
            made.add(new Made(n, mesh));
        }
    }

    // ================================================================ every frame

    /** What the walk needs to know. */
    private double cx, cy, cz, scale, reach;
    private float dt;
    private FarDraw draw;

    /**
     * @param pixels how many pixels a block one block away is high
     * @param range  how far to show, in blocks
     */
    void frame(FarDraw draw, double cx, double cy, double cz, double pixels, double range, float dt) {
        this.draw = draw;
        this.cx = cx;
        this.cy = cy;
        this.cz = cz;
        this.dt = dt;
        scale = pixels;
        reach = range;
        frame++;
        nodes = drawn = facesDrawn = hidden = 0;
        land();
        asked.clear();
        int span = FarTile.span(TOP), r = (int) Math.ceil(range / span), px = Mth.floor(cx / span), pz = Mth.floor(cz / span);
        List<Node> front = new ArrayList<>();
        for (int j = -r; j <= r; j++) {
            for (int i = -r; i <= r; i++) {
                int x = px + i, z = pz + j;
                if (away(x * (double) span, z * (double) span, span) < range) {
                    front.add(tops.computeIfAbsent(FarTile.key(TOP, x, z), k -> new Node(null, TOP, x, z)));
                }
            }
        }
        front.sort(Comparator.comparingDouble(n -> away(n.x * (double) span, n.z * (double) span, span)));
        for (Node n : front) {
            walk(n, 0);
        }
        ask();
        if (frame % 20 == 0) {
            forget();
        }
    }

    /** Blocks from the eye to a square, along the ground. */
    private double away(double x, double z, int span) {
        double dx = Math.max(0, Math.max(x - cx, cx - x - span)), dz = Math.max(0, Math.max(z - cz, cz - z - span));
        return Math.sqrt(dx * dx + dz * dz);
    }

    private void walk(Node n, int fade) {
        nodes++;
        n.seen = frame;
        int span = FarTile.span(n.level);
        double x = n.x * (double) span, z = n.z * (double) span, flat = away(x, z, span);
        if (flat > reach) {
            return;
        }
        double up = Math.max(0, Math.max(n.low - cy, cy - n.high)), far = Math.max(1, Math.sqrt(flat * flat + up * up));
        double size = (1 << n.level) * scale / far;
        boolean seen = draw.sees(x, n.low, z, x + span, n.high, z + span);
        if (n.state != READY) {
            want(n, size, seen);
            return;
        }
        if (n.stale) {
            want(n, size * 4, seen);
        }
        boolean cut = n.level > 0 && size > fine && (n.piece != null || n.stale || n.kids != null);
        if (cut) {
            if (n.kids == null) {
                n.kids = new Node[4];
                for (int i = 0; i < 4; i++) {
                    n.kids[i] = new Node(n, n.level - 1, n.x * 2 + (i & 1), n.z * 2 + (i >> 1));
                }
            }
            for (Node k : n.kids) {
                k.seen = frame;
                if (k.state != READY) {
                    cut = false;
                    want(k, size, seen);
                }
            }
        }
        n.open = seen ? Mth.clamp(n.open + (cut ? dt : -dt) / MELT, 0, 1) : cut ? 1 : 0;
        if (n.open < 1) {
            int own = n.open > 0 ? 64 + (int) (n.open * 62) + 1 : fade;
            if (seen) {
                show(n, own);
            }
        }
        if (n.open > 0 && n.kids != null) {
            int melt = n.open < 1 ? 1 + (int) (n.open * 62) : fade;
            // nearest part first
            int first = (cx > x + span / 2.0 ? 1 : 0) + (cz > z + span / 2.0 ? 2 : 0);
            for (int i = 0; i < 4; i++) {
                walk(n.kids[first ^ i], melt);
            }
        }
    }

    private void show(Node n, int fade) {
        if (n.piece == null) {
            return;
        }
        if (fade != n.fade) {
            n.fade = fade;
            gpu.fade(n.piece, fade);
        }
        drawn++;
        facesDrawn += draw.add(n.piece, cx, cy, cz);
    }

    // ================================================================ asking and getting

    private void want(Node n, double size, boolean seen) {
        if (n.state == ASKED) {
            return;
        }
        n.urge = size * (seen ? 4 : 1) + (n.level == TOP ? 1000 : 0);
        asked.add(n);
    }

    private void ask() {
        int room = 24 - waiting.get();
        if (room <= 0 || asked.isEmpty()) {
            return;
        }
        asked.sort(Comparator.comparingDouble(n -> -n.urge));
        for (int i = 0; i < Math.min(room, asked.size()); i++) {
            Node n = asked.get(i);
            if (n.state == NEW) {
                n.state = ASKED;
            }
            n.stale = false;
            waiting.incrementAndGet();
            jobs.add(new Job(n, n.urge));
        }
    }

    /** Takes what the workers finished, for at most a moment a frame. */
    private void land() {
        long until = System.nanoTime() + 2_000_000;
        Made m;
        while (System.nanoTime() < until && (m = made.poll()) != null) {
            waiting.decrementAndGet();
            Node n = m.node;
            if (n.gone || m.mesh == null) {
                n.state = READY;
                continue;
            }
            FarGpu.Piece p = null;
            if (m.mesh.faces.length > 0) {
                p = gpu.add(m.mesh);
                if (p == null) { // no room: forget what isn't used and try again later
                    if (n.piece == null) {
                        n.state = NEW;
                    } else {
                        n.stale = true;
                    }
                    fine = Math.min(24, fine * 1.1);
                    forget();
                    return;
                }
            }
            if (n.piece != null) {
                gpu.remove(n.piece);
            }
            n.piece = p;
            n.fade = 0;
            n.low = FarTile.BOTTOM + (m.mesh.tile.low << n.level);
            n.high = FarTile.BOTTOM + (m.mesh.tile.high << n.level);
            n.state = READY;
        }
    }

    boolean idle() {
        return waiting.get() == 0 && asked.isEmpty();
    }

    int waiting() {
        return waiting.get() + asked.size();
    }

    /** Lets go of what hasn't been needed for a while; sooner when the card fills up. */
    private void forget() {
        long keep = gpu.full() > .85 ? 5 : gpu.full() > .6 ? 120 : 1200;
        tops.values().removeIf(n -> {
            prune(n, frame - keep);
            if (n.seen < frame - keep) {
                drop(n);
                return true;
            }
            return false;
        });
    }

    private void prune(Node n, long before) {
        if (n.kids == null) {
            return;
        }
        boolean old = n.open == 0;
        for (Node k : n.kids) {
            prune(k, before);
            old &= k.seen < before;
        }
        if (old) {
            for (Node k : n.kids) {
                drop(k);
            }
            n.kids = null;
        }
    }

    private void drop(Node n) {
        n.gone = true;
        if (n.kids != null) {
            for (Node k : n.kids) {
                drop(k);
            }
            n.kids = null;
        }
        if (n.piece != null) {
            gpu.remove(n.piece);
            n.piece = null;
        }
    }

    /** What lies at a tile of the finest level has changed: show it anew at every size. */
    void changed(int level, int x, int z) {
        Node n = tops.get(FarTile.key(TOP, x >> TOP - level, z >> TOP - level));
        while (n != null) {
            n.stale = true;
            if (n.level <= level || n.kids == null) {
                stale(n);
                return;
            }
            int d = n.level - 1 - level;
            n = n.kids[(x >> d & 1) + 2 * (z >> d & 1)];
        }
    }

    private static void stale(Node n) {
        n.stale = true;
        if (n.kids != null) {
            for (Node k : n.kids) {
                stale(k);
            }
        }
    }

    void close() {
        closed = true;
        for (Thread t : workers) {
            t.interrupt();
        }
        tops.values().forEach(this::drop);
        tops.clear();
    }
}
