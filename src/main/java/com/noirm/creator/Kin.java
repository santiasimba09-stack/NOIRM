package com.noirm.creator;

import com.noirm.clan.Bloodline;
import com.noirm.entity.NinjaLook;
import com.noirm.living.Lineage;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.RandomSource;

import java.util.List;

/**
 * The people a new character already knows (docs/WAVE_ROOTS.md), rolled with their childhood so the creator can show them: what your
 * parents are called, and the friend you grew up with: their name, blood and face. The same friend is later the world's rival
 * ({@code living/rival}).
 */
public record Kin(String father, String mother, String friend, List<String> friendClans, String friendLook) {
    public static final Kin NOBODY = new Kin("", "", "", List.of(), "");

    public boolean known() {
        return !friend.isEmpty();
    }

    public static Kin roll(MinecraftServer server, RandomSource random) {
        List<String> clans = Lineage.rollMix(server, random);
        String look = NinjaLook.random(clans.isEmpty() ? "" : clans.get(0), random);
        for (int i = 0; i < 12 && NinjaLook.decode(look).or("age", "adult").equals("older"); i++) {
            look = NinjaLook.random(clans.isEmpty() ? "" : clans.get(0), random); // you are the same age
        }
        return new Kin(NinjaNames.random(random, false), NinjaNames.random(random, true), NinjaNames.random(random, woman(look)), clans, look);
    }

    public static boolean woman(String look) {
        return NinjaLook.decode(look).or("frame", "masculine").equals("feminine");
    }

    CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putString("Father", father);
        t.putString("Mother", mother);
        t.putString("Friend", friend);
        ListTag clans = new ListTag();
        friendClans.forEach(c -> clans.add(StringTag.valueOf(c)));
        t.put("FriendClans", clans);
        t.putString("FriendLook", friendLook);
        return t;
    }

    static Kin load(CompoundTag t) {
        return t.getString("Friend").isEmpty() ? NOBODY : new Kin(t.getString("Father"), t.getString("Mother"), t.getString("Friend"),
                t.getList("FriendClans", Tag.TAG_STRING).stream().map(Tag::getAsString).toList(), t.getString("FriendLook"));
    }

    /**
     * What the screen shows of them, with whole names.
     *
     * @param fate      how the parents are, as the origin has it: alive, dead, lost, rogue
     * @param friendId  the friend's clan, for its crest
     */
    public record View(String father, String mother, String fate, String friend, String friendId, String friendLook) {
        static final View NOBODY = new View("", "", "", "", "", "");

        static View of(MinecraftServer server, CreatorData creator) {
            Kin kin = creator.kin();
            if (!kin.known()) {
                return NOBODY;
            }
            GeneticRoll roll = creator.chosenRoll();
            com.noirm.clan.Lineage blood = roll != null && roll.hasBlood() ? com.noirm.clan.Lineage.of(roll.blood()) : com.noirm.clan.Lineage.of(Bloodline.NONE);
            String his = blood.fatherClan(), hers = blood.motherClan();
            if (his == null || his.isEmpty()) {
                his = hers = roll == null ? "" : roll.clanId();
            }
            String theirs = kin.friendClans.isEmpty() ? "" : kin.friendClans.get(0);
            return new View(whole(server, his, kin.father), whole(server, hers, kin.mother), com.noirm.living.origin.Origins.parents(creator.origin()),
                    whole(server, theirs, kin.friend), theirs, kin.friendLook);
        }

        private static String whole(MinecraftServer server, String clan, String name) {
            return clan == null || clan.isEmpty() ? name : Lineage.clanName(server, clan) + " " + name;
        }

        void encode(FriendlyByteBuf buf) {
            for (String s : new String[] {father, mother, fate, friend, friendId, friendLook}) {
                buf.writeUtf(s, 128);
            }
        }

        static View decode(FriendlyByteBuf buf) {
            return new View(buf.readUtf(128), buf.readUtf(128), buf.readUtf(128), buf.readUtf(128), buf.readUtf(128), buf.readUtf(128));
        }
    }
}
