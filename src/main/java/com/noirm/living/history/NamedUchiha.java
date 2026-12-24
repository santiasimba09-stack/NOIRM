package com.noirm.living.history;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.noirm.bounty.BingoBook;
import com.noirm.bounty.BingoEntry;
import com.noirm.bounty.Legendary;
import com.noirm.clan.Clan;
import com.noirm.clan.ClanData;
import com.noirm.dojutsu.MangekyoPattern;
import com.noirm.living.LivingData;
import com.noirm.living.news.NewsTier;
import com.noirm.living.news.WorldNews;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;

/**
 * The Uchiha everyone has heard of (docs/WAVE_MANGEKYO.md; {@code data/noirm/living/named/uchiha.json}): Itachi, Shisui,
 * Obito, Madara, Izuna and Fugaku. Each walks a world once, as a legend of the bingo book with their own eyes, Susanoo and
 * face. One is about from the start; now and then another is seen, until the world has met them all.
 */
public final class NamedUchiha {
    /** The bingo page's role; its data is the member's id (also {@link MangekyoPattern#canon()}). */
    public static final String ROLE = "uchiha";

    private NamedUchiha() {}

    static List<JsonObject> members() {
        List<JsonObject> all = new ArrayList<>();
        for (JsonElement el : LivingData.arr(LivingData.named().get("uchiha"), "members")) {
            if (el.isJsonObject() && MangekyoPattern.byCanon(LivingData.str(el.getAsJsonObject(), "id", "")) != null) {
                all.add(el.getAsJsonObject());
            }
        }
        return all;
    }

    /** A new day: maybe one more of them is seen. Returns their page, or null. */
    public static BingoEntry newDay(ServerLevel level, RandomSource random) {
        JsonObject file = LivingData.named().get("uchiha");
        BingoBook book = BingoBook.get(level.getServer());
        if (file == null || BingoBook.legendCount() <= 0) {
            return null; // no legends in this world
        }
        long ever = book.entries().stream().filter(e -> ROLE.equals(e.role)).count();
        long about = book.entries().stream().filter(e -> ROLE.equals(e.role) && e.active()).count();
        if (ever > 0 && (about >= LivingData.num(file, "most_at_once", 2) || random.nextFloat() >= LivingData.num(file, "daily_chance", 0.08f))) {
            return null;
        }
        BingoEntry page = appear(level, random, null);
        if (page != null && ever > 0) {
            WorldNews.post(level.getServer(), NewsTier.REGIONAL, "living.news.uchiha_seen", page.name());
        }
        return page;
    }

    /** Puts one of them (that id, or any not seen yet) in the book. Null when this world has had them all. */
    public static BingoEntry appear(ServerLevel level, RandomSource random, String id) {
        BingoBook book = BingoBook.get(level.getServer());
        boolean been = com.noirm.rinnegan.RinneFate.madaraCame(level.getServer()); // (he has shown himself already, his own way)
        List<JsonObject> left = members().stream().filter(m -> !been || id != null || !"madara".equals(LivingData.str(m, "id", ""))).filter(m -> id == null || id.equals(LivingData.str(m, "id", "")))
                .filter(m -> book.entries().stream().noneMatch(e -> ROLE.equals(e.role) && e.roleData.equals(LivingData.str(m, "id", "")))).toList();
        Clan clan = ClanData.canon("uchiha").orElse(null);
        if (left.isEmpty() || clan == null) {
            return null;
        }
        JsonObject m = left.get(random.nextInt(left.size()));
        BlockPos area = BingoBook.pickArea(level, random, BingoBook.LEGEND_MIN_DISTANCE, BingoBook.LEGEND_MAX_DISTANCE);
        BingoEntry e = book.add(level, random, true, Legendary.Kind.MANGEKYO, area);
        e.role = ROLE;
        e.roleData = LivingData.str(m, "id", "");
        e.given = LivingData.str(m, "given", e.given);
        e.epithet = "uchiha." + e.roleData;
        e.clanId = clan.id();
        e.clanName = clan.name();
        e.mangekyo = true;
        e.tails = 0;
        e.look = LivingData.str(m, "look", "");
        e.strength = LivingData.num(m, "strength", e.strength);
        e.bounty = Math.round(LivingData.num(m, "bounty", e.bounty));
        book.setDirty();
        return e;
    }

    /** Gives {@code ninja} the face, name and strength of the member {@code id} (the command's ninja; nothing for an unknown id). */
    public static void dress(com.noirm.entity.SparringNinja ninja, String id) {
        members().stream().filter(m -> id.equals(LivingData.str(m, "id", ""))).findFirst().ifPresent(m -> {
            float strength = LivingData.num(m, "strength", 200);
            ninja.setCombatStats(strength, strength);
            ninja.setHealth(ninja.getMaxHealth());
            ninja.changeOutfit(LivingData.str(m, "look", ""));
            ownClothes(ninja);
            ninja.setCustomName(Component.literal(LivingData.str(m, "given", "")));
        });
    }

    /** Off with whatever a ninja of their class happened to wear over it: everybody knows these people by their clothes. */
    public static void ownClothes(com.noirm.entity.SparringNinja ninja) {
        for (net.minecraft.world.entity.EquipmentSlot slot : net.minecraft.world.entity.EquipmentSlot.values()) {
            if (slot.isArmor()) {
                ninja.setItemSlot(slot, net.minecraft.world.item.ItemStack.EMPTY);
            }
        }
    }

    /** The eyes page {@code e} was drawn with, or null when it isn't one of them. */
    public static MangekyoPattern eyes(BingoEntry e) {
        return ROLE.equals(e.role) ? MangekyoPattern.byCanon(e.roleData) : null;
    }
}
