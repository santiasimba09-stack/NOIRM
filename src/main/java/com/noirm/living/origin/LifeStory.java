package com.noirm.living.origin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * A character's life story (docs/WAVE_UNIQUE.md): their origin, parents and first quest. Server only, kept through
 * death in the persisted player NBT under {@code noirm_story} (skill {@code add-player-data}). Read with {@link #of},
 * change, then {@link #save}.
 */
public final class LifeStory {
    public static final String TAG = "noirm_story";

    public enum ParentState { ALIVE, HURT, DEAD, LOST, ROGUE }

    public static final class Parent {
        public String name = "";
        public String clan = "";
        public ParentState state = ParentState.ALIVE;
        public BlockPos home = BlockPos.ZERO;
        public long taughtDay = -1;
        public long hurtUntil = -1;
        /** A rogue parent's bingo page (-1 = none). */
        public int entry = -1;

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putString("Name", name);
            t.putString("Clan", clan);
            t.putString("State", state.name());
            t.put("Home", NbtUtils.writeBlockPos(home));
            t.putLong("Taught", taughtDay);
            t.putLong("HurtUntil", hurtUntil);
            t.putInt("Entry", entry);
            return t;
        }

        static Parent load(CompoundTag t) {
            Parent p = new Parent();
            p.name = t.getString("Name");
            p.clan = t.getString("Clan");
            try {
                p.state = ParentState.valueOf(t.getString("State"));
            } catch (IllegalArgumentException e) {
                p.state = ParentState.DEAD;
            }
            p.home = NbtUtils.readBlockPos(t.getCompound("Home"));
            p.taughtDay = t.getLong("Taught");
            p.hurtUntil = t.getLong("HurtUntil");
            p.entry = t.contains("Entry") ? t.getInt("Entry") : -1;
            return p;
        }

        public boolean living() {
            return state == ParentState.ALIVE || state == ParentState.HURT;
        }
    }

    public String origin = "";
    public String quest = "";
    public boolean questDone;
    /** Quest progress (ninjas beaten for root_test; meditation ticks; the ryo you started with). */
    public int progress;
    public float shopFactor = 1f;
    public float heat;
    public final List<Parent> parents = new ArrayList<>();
    /** The house you grew up in ({@link FamilyHome}): what the family does there, where it stands (null: not built yet) and how. */
    public String trade = "";
    public BlockPos house;
    public Direction houseFront = Direction.SOUTH;
    public String houseState = "";
    /** Where it was looked for already, and the day somebody last gave you something of the family's work. */
    public int houseTries;
    public long giftDay = -1;

    public static LifeStory of(Player player) {
        CompoundTag t = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(TAG);
        LifeStory s = new LifeStory();
        s.origin = t.getString("Origin");
        s.quest = t.getString("Quest");
        s.questDone = t.getBoolean("QuestDone");
        s.progress = t.getInt("Progress");
        s.shopFactor = t.contains("Shop") ? t.getFloat("Shop") : 1f;
        s.heat = t.getFloat("Heat");
        s.trade = t.getString("Trade");
        if (t.contains("House")) {
            s.house = NbtUtils.readBlockPos(t.getCompound("House"));
            s.houseFront = Direction.from2DDataValue(t.getInt("HouseFront"));
        }
        s.houseState = t.getString("HouseState");
        s.houseTries = t.getInt("HouseTries");
        s.giftDay = t.contains("GiftDay") ? t.getLong("GiftDay") : -1;
        for (Tag p : t.getList("Parents", Tag.TAG_COMPOUND)) {
            s.parents.add(Parent.load((CompoundTag) p));
        }
        return s;
    }

    public void save(Player player) {
        CompoundTag t = new CompoundTag();
        t.putString("Origin", origin);
        t.putString("Quest", quest);
        t.putBoolean("QuestDone", questDone);
        t.putInt("Progress", progress);
        t.putFloat("Shop", shopFactor);
        t.putFloat("Heat", heat);
        t.putString("Trade", trade);
        if (house != null) {
            t.put("House", NbtUtils.writeBlockPos(house));
            t.putInt("HouseFront", houseFront.get2DDataValue());
        }
        t.putString("HouseState", houseState);
        t.putInt("HouseTries", houseTries);
        t.putLong("GiftDay", giftDay);
        ListTag list = new ListTag();
        parents.forEach(p -> list.add(p.save()));
        t.put("Parents", list);
        CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        persisted.put(TAG, t);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
    }

    public boolean hasOrigin() {
        return !origin.isEmpty();
    }

    /** Forgets everything (tests, a new character). */
    public static void clear(Player player) {
        new LifeStory().save(player);
    }
}
