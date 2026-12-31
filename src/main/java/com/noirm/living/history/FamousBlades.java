package com.noirm.living.history;

import com.noirm.Noirm;
import com.noirm.bounty.BingoBook;
import com.noirm.bounty.BingoEntry;
import com.noirm.bounty.Legendary;
import com.noirm.clan.Nature;
import com.noirm.living.LivingData;
import com.noirm.living.news.NewsTier;
import com.noirm.living.news.WorldNews;
import com.noirm.weapon.MistBladeItem;
import com.noirm.weapon.MistBlades;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * Who has the famous weapons (docs/WEAPONS.md). There is one of each in a world. The seven of the Mist go with their swordsmen
 * ({@link HistoryRoll}); the six other great ones are rolled here: some have an owner on the road, some lie in a grave, and of some
 * nobody can say. What people know is less than what is true: ask a villager and you may hear a name, or "we don't know who the owner is".
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class FamousBlades {
    /** Of an owner on the road or a grave, how many do people know about. */
    static final float KNOWN = 0.55f;
    static final int TALK_COOLDOWN = 600;
    private static final String TALKED = "noirm_blade_talk";

    private FamousBlades() {}

    /** Every famous weapon's record in this world. */
    public static List<WorldHistory.Swordsman> all(WorldHistory h) {
        List<WorldHistory.Swordsman> all = new ArrayList<>(h.swordsmen);
        all.addAll(h.legends);
        return all;
    }

    /** The six that aren't the Mist's. They draw from their own source, so older worlds' rolls stay the same. */
    static void roll(ServerLevel level, WorldHistory h, long seed) {
        RandomSource r = RandomSource.create(seed ^ 0x5EA1B1ADEL);
        h.legends.clear();
        h.swordsmen.forEach(s -> s.known = r.nextFloat() < KNOWN);
        BingoBook book = BingoBook.get(level.getServer());
        int near = LivingData.integer("swordsmen.min_distance", 900), far = LivingData.integer("swordsmen.max_distance", 3000);
        for (var item : MistBlades.LEGENDS) {
            RandomSource one = RandomSource.create(r.nextLong());
            WorldHistory.Swordsman s = new WorldHistory.Swordsman();
            s.id = item.getId().getPath();
            s.blade = item.getId().toString();
            s.known = one.nextFloat() < KNOWN;
            float fate = one.nextFloat();
            if (fate < LivingData.num("legends.owner_chance", 0.35f)) {
                Legendary.Kind kind = item.get().power() == MistBladeItem.Power.RAIJIN ? Legendary.Kind.LIGHTNING : Legendary.Kind.SHADOW;
                BingoEntry e = book.add(level, RandomSource.create(one.nextLong()), true, kind, BingoBook.pickArea(level, one, near, far));
                e.role = HistoryRoll.SWORDSMAN;
                e.roleData = s.id;
                e.given = BingoBook.name(one);
                e.epithet = "swordsman." + (s.known ? s.id : "unnamed");
                e.tails = 0;
                e.mangekyo = false;
                e.strength = LivingData.num("swordsmen.strength_min", 120f) + one.nextFloat() * 60f;
                e.bounty = LivingData.integer("swordsmen.bounty", 9000);
                if (item.get().power() == MistBladeItem.Power.RAIJIN) {
                    e.extraNature = Nature.LIGHTNING;
                }
                s.entry = e.id;
            } else {
                s.fallen = true;
                if (fate < LivingData.num("legends.owner_chance", 0.35f) + LivingData.num("legends.grave_chance", 0.4f)) {
                    h.caches.add(grave(s.blade, BingoBook.pickArea(level, one, near, far)));
                } else {
                    s.known = false; // nobody has it, nobody knows: it may turn up one day
                }
            }
            h.legends.add(s);
        }
        book.setDirty();
        h.setDirty();
    }

    static WorldHistory.Cache grave(String blade, BlockPos at) {
        WorldHistory.Cache c = new WorldHistory.Cache();
        c.kind = "blade";
        c.what = blade;
        c.pos = at;
        return c;
    }

    /** The grave where this weapon lies, if it does and nobody has been there. */
    static WorldHistory.Cache graveOf(WorldHistory h, WorldHistory.Swordsman s) {
        return h.caches.stream().filter(c -> "blade".equals(c.kind) && c.what.equals(s.blade) && !c.built && !c.taken).findFirst().orElse(null);
    }

    /** A weapon nobody could account for turns up in somebody's hands. Rare: at most one a week. */
    static void newDay(ServerLevel level, WorldHistory h, RandomSource r) {
        if (r.nextFloat() > LivingData.num("legends.turns_up_chance", 0.05f)) {
            return;
        }
        for (WorldHistory.Swordsman s : h.legends) {
            MistBladeItem blade = MistBlades.byId(s.blade);
            if (s.entry < 0 && s.holder.isEmpty() && blade != null && h.caches.stream().noneMatch(c -> c.what.equals(s.blade))) {
                h.caches.add(grave(s.blade, BingoBook.pickArea(level, r, 700, 2200)));
                s.known = true;
                h.setDirty();
                WorldNews.post(level.getServer(), NewsTier.REGIONAL, "living.news.blade_heard", new ItemStack(blade).getHoverName());
                return;
            }
        }
    }

    /** What people say about one of them. */
    public static Component said(MinecraftServer server, WorldHistory.Swordsman s) {
        MistBladeItem blade = MistBlades.byId(s.blade);
        Component name = blade == null ? Component.literal(s.blade) : new ItemStack(blade).getHoverName();
        if (!s.holder.isEmpty()) {
            return s.holder.startsWith("rival:") ? Component.translatable("living.blade.rival", name) : Component.translatable("living.blade.held", name, s.holder);
        }
        if (!s.known) {
            return Component.translatable("living.blade.unknown", name);
        }
        BingoEntry e = s.fallen ? null : BingoBook.get(server).find(s.entry);
        if (e != null && e.active()) {
            return Component.translatable("living.blade.owner", name, e.given, round(e.area.getX()), round(e.area.getZ()));
        }
        WorldHistory.Cache grave = graveOf(WorldHistory.get(server), s);
        return grave == null ? Component.translatable("living.blade.unknown", name)
                : Component.translatable("living.blade.grave", name, round(grave.pos.getX()), round(grave.pos.getZ()));
    }

    private static int round(int at) {
        return Math.round(at / 100f) * 100;
    }

    /** The famous weapon {@code player} carries (in a hand first), or null. */
    public static MistBladeItem carried(Player player) {
        if (player.getMainHandItem().getItem() instanceof MistBladeItem held) {
            return held;
        }
        for (ItemStack stack : player.getInventory().items) {
            if (stack.getItem() instanceof MistBladeItem one) {
                return one;
            }
        }
        return null;
    }

    /** A villager who sees one in your hand can't believe it; otherwise they may tell what they have heard. */
    @SubscribeEvent
    public static void villagersTalkOfBlades(PlayerInteractEvent.EntityInteract event) {
        if (event.getLevel().isClientSide() || !(event.getTarget() instanceof AbstractVillager) || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        CompoundTag data = player.getPersistentData();
        long now = player.level().getGameTime();
        WorldHistory h = WorldHistory.get(player.server);
        List<WorldHistory.Swordsman> all = all(h);
        if (now - data.getLong(TALKED) < TALK_COOLDOWN || all.isEmpty() || player.getRandom().nextFloat() > LivingData.num("legends.talk_chance", 0.3f)) {
            return;
        }
        data.putLong(TALKED, now);
        Component line = player.getMainHandItem().getItem() instanceof MistBladeItem held
                ? Component.translatable("living.blade.awe." + player.getRandom().nextInt(3), new ItemStack(held).getHoverName())
                : said(player.server, all.get(player.getRandom().nextInt(all.size())));
        player.sendSystemMessage(line.copy().withStyle(ChatFormatting.YELLOW));
    }
}
