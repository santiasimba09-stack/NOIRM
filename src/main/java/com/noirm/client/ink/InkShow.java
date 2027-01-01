package com.noirm.client.ink;

import com.noirm.Noirm;
import com.noirm.vfx.ink.Ink;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One cast of a jutsu, written down while it really happened ({@link InkRecorder}) so that {@link InkStage} can play it again anywhere: what was
 * drawn and when, what flew, which blocks came and went, how the two of them stood. The caster's feet are 0/0/0 and they look along +x.
 * Lies in {@code assets/noirm/shows/<jutsu>.nbt}; made by the recorder, never by hand.
 */
public final class InkShow {
    public static final int CASTER = 1, TARGET = 2;
    /** Places are kept in sixty-fourths of a block. */
    static final float FINE = 64f;

    /** Something drawn, asked for at tick {@code t}. */
    record Asked(int t, InkKind kind, InkLook look, int on, int key, int life, int edge, int seed, float[] n) {
        Ink ask(Vec3 origin, int onId) {
            Ink i = Ink.of(kind, look);
            Vec3 at = new Vec3(n[0], n[1], n[2]);
            i.at = on > 0 ? at : at.add(origin);
            i.to = i.at.add(n[3], n[4], n[5]);
            i.size = n[6];
            i.wide = n[7];
            i.power = n[8];
            i.life = life;
            i.on = on > 0 ? onId : -1;
            i.key = key;
            i.edge = edge;
            i.seed = seed;
            return i;
        }
    }

    /** Somebody or something that moves: a place (and a way it looks) for every tick from {@code from} on. Seven numbers a tick: x, y, z, yaw, head, pitch, hurt. */
    static final class Track {
        static final int EACH = 7;
        int from;
        int[] way = new int[0];
        /** What it is, unless it is one of the two: an entity's name and what it was saved as; a jutsu in the air has {@code ball}. */
        String type = "";
        CompoundTag saved, ball;
        int id;

        int ticks() {
            return way.length / EACH;
        }

        Vec3 at(int t) {
            int i = Math.max(0, Math.min(ticks() - 1, t - from)) * EACH;
            return new Vec3(way[i] / FINE, way[i + 1] / FINE, way[i + 2] / FINE);
        }

        float turn(int t, int which) {
            int i = Math.max(0, Math.min(ticks() - 1, t - from)) * EACH;
            return way[i + 3 + which];
        }

        boolean there(int t) {
            return t >= from && t < from + ticks();
        }
    }

    record Moved(int t, int who, String animation, int ticks) {}

    record Laid(int t, int x, int y, int z, int state) {}

    int length;
    final List<Asked> asked = new ArrayList<>();
    final List<Moved> moved = new ArrayList<>();
    final List<Laid> laid = new ArrayList<>();
    final List<CompoundTag> states = new ArrayList<>();
    Track caster = new Track(), target = new Track();
    final List<Track> others = new ArrayList<>();

    private static final Map<ResourceLocation, InkShow> KEPT = new HashMap<>();
    private static final InkShow NONE = new InkShow();

    /** The show of {@code jutsu}, or null: it has none. */
    public static InkShow of(ResourceLocation jutsu) {
        InkShow show = KEPT.computeIfAbsent(jutsu, id -> {
            var file = Minecraft.getInstance().getResourceManager().getResource(new ResourceLocation(id.getNamespace(), "shows/" + id.getPath() + ".nbt"));
            if (file.isEmpty()) {
                return NONE;
            }
            try (InputStream in = file.get().open()) {
                return load(NbtIo.readCompressed(in));
            } catch (IOException | RuntimeException e) {
                Noirm.LOGGER.warn("Couldn't read the show of {}", id, e);
                return NONE;
            }
        });
        return show == NONE ? null : show;
    }

    public static void forget() {
        KEPT.clear();
    }

    public int length() {
        return length;
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Length", length);
        ListTag list = new ListTag();
        for (Asked a : asked) {
            CompoundTag c = new CompoundTag();
            c.putShort("T", (short) a.t);
            c.putString("K", a.kind.name());
            c.putString("L", a.look.name());
            int[] n = new int[9];
            for (int i = 0; i < 9; i++) {
                n[i] = Float.floatToIntBits(Math.round(a.n[i] * 256f) / 256f);
            }
            c.putIntArray("N", n);
            c.putIntArray("I", new int[]{a.on, a.key, a.life, a.edge, a.seed});
            list.add(c);
        }
        tag.put("Asked", list);
        list = new ListTag();
        for (Moved m : moved) {
            CompoundTag c = new CompoundTag();
            c.putShort("T", (short) m.t);
            c.putByte("W", (byte) m.who);
            c.putString("A", m.animation);
            c.putShort("N", (short) m.ticks);
            list.add(c);
        }
        tag.put("Moved", list);
        int[] blocks = new int[laid.size() * 5];
        for (int i = 0; i < laid.size(); i++) {
            Laid l = laid.get(i);
            blocks[i * 5] = l.t;
            blocks[i * 5 + 1] = l.x;
            blocks[i * 5 + 2] = l.y;
            blocks[i * 5 + 3] = l.z;
            blocks[i * 5 + 4] = l.state;
        }
        tag.putIntArray("Laid", blocks);
        list = new ListTag();
        list.addAll(states);
        tag.put("States", list);
        tag.put("Caster", save(caster));
        tag.put("Target", save(target));
        list = new ListTag();
        for (Track o : others) {
            list.add(save(o));
        }
        tag.put("Others", list);
        return tag;
    }

    private static CompoundTag save(Track t) {
        CompoundTag c = new CompoundTag();
        c.putInt("From", t.from);
        int[] steps = t.way.clone(); // as differences: they pack far better
        for (int i = steps.length - 1; i >= Track.EACH; i--) {
            steps[i] -= steps[i - Track.EACH];
        }
        c.putIntArray("Way", steps);
        c.putInt("Id", t.id);
        if (!t.type.isEmpty()) {
            c.putString("Type", t.type);
        }
        if (t.saved != null) {
            c.put("Saved", t.saved);
        }
        if (t.ball != null) {
            c.put("Ball", t.ball);
        }
        return c;
    }

    private static Track track(CompoundTag c) {
        Track t = new Track();
        t.from = c.getInt("From");
        t.way = c.getIntArray("Way");
        for (int i = Track.EACH; i < t.way.length; i++) {
            t.way[i] += t.way[i - Track.EACH];
        }
        t.id = c.getInt("Id");
        t.type = c.getString("Type");
        t.saved = c.contains("Saved") ? c.getCompound("Saved") : null;
        t.ball = c.contains("Ball") ? c.getCompound("Ball") : null;
        return t;
    }

    static InkShow load(CompoundTag tag) {
        InkShow s = new InkShow();
        s.length = tag.getInt("Length");
        for (Tag each : tag.getList("Asked", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) each;
            int[] n = c.getIntArray("N"), i = c.getIntArray("I");
            float[] f = new float[9];
            for (int k = 0; k < 9; k++) {
                f[k] = Float.intBitsToFloat(n[k]);
            }
            try {
                s.asked.add(new Asked(c.getShort("T"), InkKind.valueOf(c.getString("K")), InkLook.valueOf(c.getString("L")), i[0], i[1], i[2], i[3], i[4], f));
            } catch (IllegalArgumentException e) {
                Noirm.LOGGER.debug("A show knows a drawing the game doesn't: {}", c.getString("K"));
            }
        }
        for (Tag each : tag.getList("Moved", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) each;
            s.moved.add(new Moved(c.getShort("T"), c.getByte("W"), c.getString("A"), c.getShort("N")));
        }
        int[] blocks = tag.getIntArray("Laid");
        for (int i = 0; i + 4 < blocks.length; i += 5) {
            s.laid.add(new Laid(blocks[i], blocks[i + 1], blocks[i + 2], blocks[i + 3], blocks[i + 4]));
        }
        for (Tag each : tag.getList("States", Tag.TAG_COMPOUND)) {
            s.states.add((CompoundTag) each);
        }
        s.caster = track(tag.getCompound("Caster"));
        s.target = track(tag.getCompound("Target"));
        for (Tag each : tag.getList("Others", Tag.TAG_COMPOUND)) {
            s.others.add(track((CompoundTag) each));
        }
        return s;
    }
}
