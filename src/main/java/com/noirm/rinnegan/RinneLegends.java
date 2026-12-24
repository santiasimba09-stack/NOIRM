package com.noirm.rinnegan;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.noirm.bounty.BingoBook;
import com.noirm.bounty.BingoEntry;
import com.noirm.bounty.Legendary;
import com.noirm.clan.Clan;
import com.noirm.clan.ClanData;
import com.noirm.entity.SparringNinja;
import com.noirm.living.LivingData;
import com.noirm.living.history.NamedUchiha;
import com.noirm.living.news.NewsTier;
import com.noirm.living.news.WorldNews;
import com.noirm.registry.NoirmEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

/** The two everybody has heard of ({@code data/noirm/living/named/rings.json}): Nagato, who never gets up, and Madara, who does. */
public final class RinneLegends {
    public static final String ROLE = "rings";

    private RinneLegends() {}

    static JsonObject member(String id) {
        for (JsonElement el : LivingData.arr(LivingData.named().get("rings"), "members")) {
            if (el.isJsonObject() && id.equals(LivingData.str(el.getAsJsonObject(), "id", ""))) {
                return el.getAsJsonObject();
            }
        }
        return null;
    }

    /** A new day: maybe somebody has seen him. Once in a world. */
    public static BingoEntry newDay(ServerLevel level, RandomSource random) {
        JsonObject file = LivingData.named().get("rings"), m = member("nagato");
        BingoBook book = BingoBook.get(level.getServer());
        if (file == null || m == null || BingoBook.legendCount() <= 0 || book.entries().stream().anyMatch(e -> ROLE.equals(e.role))
                || random.nextFloat() >= LivingData.num(file, "daily_chance", 0.02f)) {
            return null;
        }
        BingoEntry page = appear(level, random, m);
        if (page != null) {
            WorldNews.post(level.getServer(), NewsTier.WORLD, "living.news.nagato_seen", page.name());
        }
        return page;
    }

    static BingoEntry appear(ServerLevel level, RandomSource random, JsonObject m) {
        Clan clan = ClanData.canon(LivingData.str(m, "clan", "uzumaki")).orElse(null);
        if (clan == null) {
            return null;
        }
        BingoBook book = BingoBook.get(level.getServer());
        BingoEntry e = book.add(level, random, true, Legendary.Kind.RINGS, BingoBook.pickArea(level, random, BingoBook.LEGEND_MIN_DISTANCE, BingoBook.LEGEND_MAX_DISTANCE));
        e.role = ROLE;
        e.roleData = LivingData.str(m, "id", "");
        e.given = LivingData.str(m, "given", e.given);
        e.epithet = "rings." + e.roleData;
        e.clanId = clan.id();
        e.clanName = clan.name();
        e.mangekyo = false;
        e.tails = 0;
        e.look = LivingData.str(m, "look", "");
        e.strength = LivingData.num(m, "strength", e.strength);
        e.bounty = Math.round(LivingData.num(m, "bounty", e.bounty));
        book.setDirty();
        return e;
    }

    /** A page's body has come into the world: his, or Madara's, whose own eyes come first. */
    public static void onSpawn(SparringNinja ninja, BingoEntry e) {
        if (ROLE.equals(e.role)) {
            JsonObject m = member(e.roleData);
            settle(ninja, m == null ? 560 : LivingData.num(m, "health", 560));
        } else if (NamedUchiha.ROLE.equals(e.role) && "madara".equals(e.roleData)) {
            RinneNpcs.make(ninja, RinneNpcs.Kind.MADARA, RinnePath.DEVA, 2, false);
        }
    }

    /** He sits down, and that is all he does; the rest is for the others to do. */
    private static void settle(SparringNinja ninja, double health) {
        NamedUchiha.ownClothes(ninja);
        ninja.setItemSlot(EquipmentSlot.CHEST, gear("tattered_cloak"));
        ninja.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        ninja.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ninja.setDropChance(slot, 0f);
        }
        ninja.setGearRolled(true);
        RinneNpcs.strong(ninja, health);
        RinneNpcs.make(ninja, RinneNpcs.Kind.NAGATO, RinnePath.DEVA, 2, true);
        ninja.setNoAi(true);
        RinneClock.later((ServerLevel) ninja.level(), 2, () -> sit(ninja));
    }

    static void sit(SparringNinja ninja) {
        if (!ninja.isAlive() || ninja.isRemoved() || ninja.isPassenger()) {
            return;
        }
        var seat = NoirmEntities.SEAT.get().create(ninja.level());
        if (seat != null) {
            seat.moveTo(ninja.getX(), ninja.getY() + 0.1, ninja.getZ(), 0, 0);
            ninja.level().addFreshEntity(seat);
            ninja.startRiding(seat, true);
        }
    }

    private static ItemStack gear(String id) {
        return new ItemStack(ForgeRegistries.ITEMS.getValue(com.noirm.Noirm.id(id)));
    }

    // ---------------------------------------------------------------- by command

    static SparringNinja nagato(ServerLevel level, BlockPos at) {
        JsonObject m = member("nagato");
        SparringNinja ninja = com.noirm.clanlife.ClanPeople.make(level, "uzumaki", at, m == null ? 240 : LivingData.num(m, "strength", 240));
        if (ninja != null) {
            ninja.changeOutfit(m == null ? "nagato:1" : LivingData.str(m, "look", "nagato:1"));
            ninja.setCustomName(Component.literal(m == null ? "Nagato" : LivingData.str(m, "given", "Nagato")));
            ninja.setPersistenceRequired();
            settle(ninja, m == null ? 560 : LivingData.num(m, "health", 560)); // (dressed before anybody sees him: the game never tells of a hat that is gone by the first tick)
            level.addFreshEntity(ninja);
        }
        return ninja;
    }

    static SparringNinja madara(ServerLevel level, BlockPos at) {
        SparringNinja ninja = com.noirm.clanlife.ClanPeople.make(level, "uchiha", at, 270);
        if (ninja != null) {
            ninja.setSharinganStage(3);
            com.noirm.dojutsu.MangekyoNpcs.makeMangekyo(ninja, level.random, com.noirm.dojutsu.MangekyoPattern.byCanon("madara"));
            NamedUchiha.dress(ninja, "madara");
            RinneNpcs.make(ninja, RinneNpcs.Kind.MADARA, RinnePath.DEVA, 2, false);
            ninja.setPersistenceRequired();
            level.addFreshEntity(ninja);
        }
        return ninja;
    }
}
