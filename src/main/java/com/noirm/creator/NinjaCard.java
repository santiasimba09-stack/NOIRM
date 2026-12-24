package com.noirm.creator;

import com.noirm.gear.StartingClothes;
import com.noirm.living.origin.LifeStory;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.run.RunCard;
import com.noirm.run.RunData;
import com.noirm.traits.Talents;
import com.noirm.world.lands.LandMap;
import com.noirm.world.lands.LandPlan;
import com.noirm.world.lands.Settlement;
import com.noirm.world.lands.SettlementRole;
import com.noirm.world.village.BuiltVillages;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A ninja card: who somebody is, on paper. Written by the server when a character is made and again whenever its owner looks at it; kept in
 * the card's own NBT, so anyone who holds it can read it. What the owner doesn't know (a hidden gift, a secret birth) the card doesn't either.
 *
 * @param owner  the account it belongs to
 * @param look   how they look, or null for someone who kept their own skin
 * @param worn   the ids of what they wear, for the picture
 * @param place  where they are from: {@code village}, {@code town} or {@code road}, a colon, and the land's kind
 * @param gifts  talent ids; {@code ?} for a hidden one
 * @param stats  reserves, taijutsu, speed, control, willpower
 * @param run    how rare each roll was, or null
 */
public record NinjaCard(String owner, PlayerLook look, List<String> worn, String name, String clan, String clanName, String secondName, String kekkei,
                        String place, String rank, String birth, String origin, String dream, List<String> childhood, List<String> gifts,
                        float[] stats, String pose, String light, RunCard run, long day) {
    /** How far from home a village still is home. */
    private static final int NEAR = 420;

    public static NinjaCard of(ServerPlayer player) {
        ShinobiData data = ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
        CreatorData made = data.creator();
        List<String> worn = new ArrayList<>();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = player.getItemBySlot(slot);
            if (slot.isArmor() && !stack.isEmpty()) {
                worn.add(ForgeRegistries.ITEMS.getKey(stack.getItem()).toString());
            }
        }
        List<String> gifts = new ArrayList<>();
        for (String raw : data.talents().marked()) {
            gifts.add(Talents.isHidden(raw) ? "?" : Talents.bare(raw));
        }
        float[] stats = {data.getReserves(), data.getTaijutsu(), data.getSpeed(), data.getControl(), data.getWillpower()};
        RunCard run = RunData.get(player.server).card(player.getUUID());
        return new NinjaCard(player.getUUID().toString(), made.hasLook() ? Stature.seen(data).copy() : null, worn, NinjaNames.of(player), data.identity().clanId(),
                data.identity().clanName(), data.identity().secondClanName(), data.identity().kekkeiGenkai(), place(player), data.career().rank().key(),
                made.birthSecret() ? "?" : made.birth(), LifeStory.of(player).origin, made.dream(), made.childhood(), gifts, stats, made.pose(), made.light(),
                run, run == null ? player.level().getDayTime() / 24000L : run.day());
    }

    /** Where they are from: the nearest village to the place they wake up in. */
    static String place(ServerPlayer player) {
        ServerLevel level = player.server.overworld();
        BlockPos home = player.getRespawnPosition() == null ? player.blockPosition() : player.getRespawnPosition();
        LandMap map = LandMap.forLevelSeed(level.getSeed());
        if (map != null) {
            Settlement best = null;
            for (LandPlan plan : map.plansAround(home.getX(), home.getZ())) {
                for (Settlement s : plan.settlements) {
                    if (best == null || s.distanceTo(home.getX(), home.getZ()) < best.distanceTo(home.getX(), home.getZ())) {
                        best = s;
                    }
                }
            }
            String land = map.column(home.getX(), home.getZ()).kind.id;
            if (best == null || best.distanceTo(home.getX(), home.getZ()) > NEAR) {
                return "road:" + land;
            }
            return (best.role() == SettlementRole.CAPITAL ? "village:" : "town:") + best.kind().id;
        }
        BuiltVillages.Entry built = BuiltVillages.of(level).nearest(home, NEAR);
        return built == null ? "road:" : "village:";
    }

    /** "A hidden village in the Land of Fire". */
    public MutableComponent from() {
        String[] at = place.split(":", 2);
        String land = at.length < 2 ? "" : at[1];
        return land.isEmpty() ? Component.translatable("card.noirm.place." + at[0]) : Component.translatable("card.noirm.place." + at[0] + ".in", Component.translatable("card.noirm.land." + land));
    }

    private static ListTag strings(List<String> list) {
        ListTag tag = new ListTag();
        list.forEach(s -> tag.add(StringTag.valueOf(s)));
        return tag;
    }

    private static List<String> strings(CompoundTag tag, String key) {
        return tag.getList(key, Tag.TAG_STRING).stream().map(Tag::getAsString).toList();
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putString("Owner", owner);
        if (look != null) {
            t.put("Look", look.save());
        }
        t.put("Worn", strings(worn));
        t.putString("Name", name);
        t.putString("Clan", clan);
        t.putString("ClanName", clanName);
        t.putString("Second", secondName);
        t.putString("Kekkei", kekkei);
        t.putString("Place", place);
        t.putString("Rank", rank);
        t.putString("Birth", birth);
        t.putString("Origin", origin);
        t.putString("Dream", dream);
        t.put("Childhood", strings(childhood));
        t.put("Gifts", strings(gifts));
        ListTag numbers = new ListTag();
        for (float s : stats) {
            numbers.add(net.minecraft.nbt.FloatTag.valueOf(s));
        }
        t.put("Stats", numbers);
        t.putString("Pose", pose);
        t.putString("Light", light);
        if (run != null) {
            t.put("Run", run.save());
        }
        t.putLong("Day", day);
        return t;
    }

    public static NinjaCard load(CompoundTag t) {
        ListTag numbers = t.getList("Stats", Tag.TAG_FLOAT);
        float[] stats = new float[5];
        for (int i = 0; i < 5; i++) {
            stats[i] = numbers.getFloat(i);
        }
        return new NinjaCard(t.getString("Owner"), t.contains("Look") ? PlayerLook.load(t.getCompound("Look")) : null, strings(t, "Worn"), t.getString("Name"),
                t.getString("Clan"), t.getString("ClanName"), t.getString("Second"), t.getString("Kekkei"), t.getString("Place"), t.getString("Rank"),
                t.getString("Birth"), t.getString("Origin"), t.getString("Dream"), strings(t, "Childhood"), strings(t, "Gifts"), stats, t.getString("Pose"),
                t.getString("Light"), t.contains("Run") ? RunCard.load(t.getCompound("Run")) : null, t.getLong("Day"));
    }

    /** What they wear in the picture. */
    public Map<EquipmentSlot, ItemStack> clothes() {
        return StartingClothes.worn("", worn);
    }

    /** The clans by name: "Uchiha", "Uchiha and Senju". */
    public Component clans() {
        return secondName.isEmpty() ? Component.literal(clanName) : Component.translatable("card.noirm.two_clans", clanName, secondName);
    }
}
