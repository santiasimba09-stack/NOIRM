package com.noirm.prosthetic;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A body's arms (docs/WAVE_GENETICS.md, G2 part 2): which arms are gone for good, and the prosthetic fitted in each
 * place. Saved inside the DNA data ({@code Dna/Prosthetics}); the logic is in {@link Prosthetics}.
 */
public final class ProstheticData {
    /** The two sides, in bit order: right is bit 0, left is bit 1. */
    public enum Side {
        RIGHT, LEFT;

        public int bit() {
            return 1 << ordinal();
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        public static Side byKey(String key) {
            for (Side s : values()) {
                if (s.key().equals(key)) {
                    return s;
                }
            }
            return null;
        }
    }

    /** A fitted arm: its kind ({@link Prosthetics.Kind} key), how whole it is (0–100) and its modules. */
    public static final class Arm {
        public final String kind;
        private float integrity;
        private final List<String> modules = new ArrayList<>();

        public Arm(String kind, float integrity) {
            this.kind = kind;
            this.integrity = integrity;
        }

        public float integrity() {
            return integrity;
        }

        void setIntegrity(float value) {
            integrity = Math.max(0f, Math.min(100f, value));
        }

        public boolean broken() {
            return integrity <= 0f;
        }

        public List<String> modules() {
            return Collections.unmodifiableList(modules);
        }

        boolean addModule(String module) {
            return !modules.contains(module) && modules.add(module);
        }

        boolean removeModule(String module) {
            return modules.remove(module);
        }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putString("Kind", kind);
            t.putFloat("Integrity", integrity);
            ListTag list = new ListTag();
            modules.forEach(m -> list.add(StringTag.valueOf(m)));
            t.put("Modules", list);
            return t;
        }

        static Arm load(CompoundTag t) {
            Arm arm = new Arm(t.getString("Kind"), t.contains("Integrity") ? t.getFloat("Integrity") : 100f);
            t.getList("Modules", Tag.TAG_STRING).forEach(e -> arm.modules.add(e.getAsString()));
            return arm;
        }
    }

    /** Arms lost for good (Side bits); a fitted prosthetic stands in for one. */
    private int lost;
    private final Arm[] arms = new Arm[2];

    public int lost() {
        return lost;
    }

    public boolean lost(Side side) {
        return (lost & side.bit()) != 0;
    }

    void setLost(Side side, boolean gone) {
        lost = gone ? lost | side.bit() : lost & ~side.bit();
        if (!gone) {
            arms[side.ordinal()] = null; // a real arm again: no prosthetic
        }
    }

    public Arm arm(Side side) {
        return arms[side.ordinal()];
    }

    void setArm(Side side, Arm arm) {
        arms[side.ordinal()] = arm;
    }

    /** Lost arms with nothing in their place (Side bits): drawn as stumps. */
    public int bare() {
        int bare = 0;
        for (Side s : Side.values()) {
            if (lost(s) && arm(s) == null) {
                bare |= s.bit();
            }
        }
        return bare;
    }

    public boolean any() {
        return lost != 0;
    }

    public void clear() {
        lost = 0;
        arms[0] = arms[1] = null;
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putInt("Lost", lost);
        for (Side s : Side.values()) {
            if (arm(s) != null) {
                t.put("Arm" + s.ordinal(), arm(s).save());
            }
        }
        return t;
    }

    public void load(CompoundTag t) {
        clear();
        lost = t.getInt("Lost") & 3;
        for (Side s : Side.values()) {
            if (t.contains("Arm" + s.ordinal()) && lost(s)) {
                arms[s.ordinal()] = Arm.load(t.getCompound("Arm" + s.ordinal()));
            }
        }
    }
}
