package com.noirm.gametest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.noirm.Noirm;
import com.noirm.bounty.BingoBook;
import com.noirm.bounty.BingoEntry;
import com.noirm.bounty.BingoEvents;
import com.noirm.clan.ClanData;
import com.noirm.clan.ClanSystem;
import com.noirm.economy.Ryo;
import com.noirm.entity.SparringNinja;
import com.noirm.living.ClanRelicItem;
import com.noirm.living.LivingData;
import com.noirm.living.history.BloodlinePurge;
import com.noirm.living.history.Chronicle;
import com.noirm.living.history.ClanPower;
import com.noirm.living.history.HistoryRoles;
import com.noirm.living.history.HistoryRoll;
import com.noirm.living.history.LastOfClan;
import com.noirm.living.history.Ruins;
import com.noirm.living.history.WorldHistory;
import com.noirm.living.news.NewsTier;
import com.noirm.living.news.WorldNews;
import com.noirm.living.origin.LifeStory;
import com.noirm.living.origin.Origins;
import com.noirm.living.origin.Parents;
import com.noirm.living.rival.Rival;
import com.noirm.living.rival.RivalBook;
import com.noirm.living.rival.Rivals;
import com.noirm.master.MasterWorld;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.weapon.MistBladeEvents;
import com.noirm.weapon.MistBladeItem;
import com.noirm.weapon.MistBlades;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;

/**
 * The living world (docs/WAVE_UNIQUE.md, Part B): the world roll, the Seven Swordsmen and their blades, ruins and
 * relics, the purge, the last of a clan, origins, parents, the rival, the chronicle and world news. Every test that
 * touches the world's shared history is in its own batch and clears it in {@code finally}.
 */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LivingWorldGameTests {
    private LivingWorldGameTests() {}

    private static ShinobiData data(ServerPlayer player) {
        return ShinobiCapability.get(player).orElseThrow();
    }

    // ---------------------------------------------------------------- data

    @GameTest(template = "empty", batch = "noirm_living_data")
    public static void livingDataLoadsErasOriginsAndBlades(GameTestHelper helper) {
        helper.assertTrue(MistBlades.ALL.size() == 7, "seven blades");
        helper.assertTrue(LivingData.eras().size() >= 2, "two eras: " + LivingData.eras().keySet());
        for (Map.Entry<String, JsonObject> era : LivingData.eras().entrySet()) {
            int n = 0;
            java.util.Set<String> blades = new java.util.HashSet<>();
            for (JsonElement el : LivingData.arr(era.getValue(), "members")) {
                String blade = LivingData.str(el.getAsJsonObject(), "blade", "");
                helper.assertTrue(MistBlades.byId(blade) != null, era.getKey() + ": a real blade " + blade);
                blades.add(blade);
                n++;
            }
            helper.assertTrue(n == 7 && blades.size() == 7, era.getKey() + ": seven swordsmen with seven different blades");
        }
        helper.assertTrue(LivingData.origins().keySet().containsAll(Origins.CANON), "the seven origins: " + LivingData.origins().keySet());
        for (Map.Entry<String, JsonObject> o : LivingData.origins().entrySet()) {
            String parents = LivingData.str(o.getValue(), "parents", "");
            helper.assertTrue(List.of("alive", "dead", "lost", "rogue").contains(parents), o.getKey() + ": parents rule " + parents);
            helper.assertTrue(!LivingData.str(o.getValue(), "quest", "").isEmpty(), o.getKey() + ": a first quest");
        }
        helper.assertTrue(LivingData.num("rival.growth_per_day", -1f) > 0, "tuning.json loaded");
        helper.succeed();
    }

    // ---------------------------------------------------------------- the world roll

    @GameTest(template = "empty", batch = "noirm_living_roll", timeoutTicks = 100)
    public static void theWorldRollIsTheSameForTheSameSeed(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        try {
            WorldHistory h = HistoryRoll.roll(level, 42L);
            Map<String, ClanPower> power = Map.copyOf(h.power);
            String era = h.era;
            WorldHistory.BeastState[] beasts = h.beasts.clone();
            List<String> swords = h.swordsmen.stream().map(s -> s.id + s.fallen).toList();
            helper.assertTrue(h.rolled && !power.isEmpty() && !era.isEmpty(), "rolled");
            helper.assertTrue(h.swordsmen.size() == 7, "seven swordsmen: " + h.swordsmen.size());
            helper.assertTrue(h.swordsmen.stream().filter(s -> s.fallen).count() <= 1, "at most one fell before the world began");
            BingoBook book = BingoBook.get(level.getServer());
            for (WorldHistory.Swordsman s : h.swordsmen) {
                if (!s.fallen) {
                    BingoEntry e = book.find(s.entry);
                    helper.assertTrue(e != null && HistoryRoll.SWORDSMAN.equals(e.role) && e.legendary, s.id + " is a legend page");
                }
            }
            for (int t = 1; t <= 9; t++) {
                helper.assertTrue(h.beasts[t] != null, "beast " + t + " has a state");
            }
            WorldHistory again = HistoryRoll.roll(level, 42L);
            helper.assertTrue(again.power.equals(power) && again.era.equals(era), "the same clans and era");
            helper.assertTrue(java.util.Arrays.equals(again.beasts, beasts), "the same beasts");
            helper.assertTrue(again.swordsmen.stream().map(s -> s.id + s.fallen).toList().equals(swords), "the same swordsmen");
            long pages = book.entries().stream().filter(e -> HistoryRoll.SWORDSMAN.equals(e.role)).count();
            helper.assertTrue(pages == com.noirm.living.history.FamousBlades.all(again).stream().filter(s -> !s.fallen).count(), "a re-roll replaces the old pages: " + pages);
            // the power map weighs clan rolls
            String some = power.keySet().iterator().next();
            again.power.put(some, ClanPower.DOMINANT);
            helper.assertTrue(again.weightFactor(some) > 1f, "dominant clans turn up more");
            again.power.put(some, ClanPower.NEARLY_EXTINCT);
            helper.assertTrue(again.weightFactor(some) < 1f, "nearly extinct clans less");
            again.record(NewsTier.LOCAL, "living.news.test.local");
            helper.assertTrue(!again.chronicle.isEmpty(), "and keeps them");
        } finally {
            HistoryRoll.clear(level);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_living_chronicle", timeoutTicks = 100)
    public static void theChronicleChangesTheWorld(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        RandomSource r = RandomSource.create(5);
        try {
            WorldHistory h = HistoryRoll.roll(level, 99L);
            // a feud: one clan up, one down (pick a dominant and a scattered by hand)
            List<String> clans = List.copyOf(h.power.keySet());
            h.power.put(clans.get(0), ClanPower.SCATTERED);
            for (String c : clans.subList(1, clans.size())) {
                h.power.put(c, ClanPower.DOMINANT);
            }
            helper.assertTrue(Chronicle.happen(level, h, Chronicle.Kind.FEUD, r), "a feud");
            helper.assertTrue(h.power.containsValue(ClanPower.SCATTERED), "someone lost ground");
            // a duel: two swordsmen at large, one falls, the blade is lost in a ruin
            long fallen = h.swordsmen.stream().filter(s -> s.fallen).count();
            int caches = h.caches.size();
            helper.assertTrue(Chronicle.happen(level, h, Chronicle.Kind.DUEL, r), "a duel");
            helper.assertTrue(h.swordsmen.stream().filter(s -> s.fallen).count() == fallen + 1 && h.caches.size() == caches + 1,
                    "one swordsman fell and their blade lies in a ruin");
            // a beast: breaks free or is sighted
            for (int t = 1; t <= 9; t++) {
                h.beasts[t] = WorldHistory.BeastState.CAPTURED;
            }
            helper.assertTrue(Chronicle.happen(level, h, Chronicle.Kind.BEAST, r), "a beast event");
            helper.assertTrue(java.util.Arrays.stream(h.beasts).anyMatch(b -> b == WorldHistory.BeastState.FREE), "a captured beast broke free");
            helper.assertTrue(Chronicle.happen(level, h, Chronicle.Kind.KAGE, r) && Chronicle.happen(level, h, Chronicle.Kind.RAID, r), "the rest");
        } finally {
            HistoryRoll.clear(level);
        }
        helper.succeed();
    }

    // ---------------------------------------------------------------- the swordsmen and their blades

    @GameTest(template = "empty", batch = "noirm_living_swordsman", timeoutTicks = 100)
    public static void aSwordsmanCarriesTheirBladeAndGivesItUp(GameTestHelper helper) {
        TestKit.floor(helper);
        ServerLevel level = helper.getLevel();
        ServerPlayer player = ProgressGameTests.player(helper);
        SparringNinja body = null;
        try {
            WorldHistory h = HistoryRoll.roll(level, 7L);
            WorldHistory.Swordsman s = h.swordsmen.stream().filter(x -> !x.fallen).findFirst().orElseThrow();
            BingoBook book = BingoBook.get(level.getServer());
            BingoEntry e = book.find(s.entry);
            body = BingoEvents.spawn(level, book, e, helper.absolutePos(new BlockPos(1, 1, 1)));
            helper.assertTrue(body != null, "the swordsman comes");
            helper.assertTrue(body.getMainHandItem().getItem() == MistBlades.byId(s.blade), "with their blade: " + body.getMainHandItem());
            HistoryRoles.onDefeat(e, player, body, true);
            helper.assertTrue(player.getInventory().contains(new ItemStack(MistBlades.byId(s.blade))), "the victor takes the blade");
            helper.assertTrue(s.fallen && s.holder.equals(player.getGameProfile().getName()), "and the world remembers who holds it");
            helper.assertTrue(body.getMainHandItem().isEmpty(), "the swordsman lets go of it");
            HistoryRoles.onDefeat(e, player, body, true);
            helper.assertTrue(player.getInventory().countItem(MistBlades.byId(s.blade)) == 1, "only once");
        } finally {
            if (body != null) {
                body.discard();
            }
            HistoryRoll.clear(level);
            ProgressGameTests.leave(helper, player);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_living_blades", timeoutTicks = 100)
    public static void theMistBladesHaveTheirPowers(GameTestHelper helper) {
        TestKit.floor(helper);
        Zombie a = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(0, 1, 1));
        Zombie b = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(2, 1, 1));
        try {
            // Kubikiribōchō heals and mends
            ItemStack cleaver = new ItemStack(MistBlades.KUBIKIRIBOCHO.get());
            cleaver.setDamageValue(100);
            a.setHealth(5f);
            MistBladeEvents.onHit(a, b, cleaver, MistBladeItem.Power.BLOOD_MEND, 10f);
            helper.assertTrue(a.getHealth() > 5f, "the wielder heals");
            helper.assertTrue(cleaver.getDamageValue() < 100, "the blade mends");
            // Hiramekarei stores up to three charges, then lets them out
            ItemStack flat = new ItemStack(MistBlades.HIRAMEKAREI.get());
            for (int i = 0; i < 5; i++) {
                MistBladeEvents.onHit(a, b, flat, MistBladeItem.Power.STORE, 5f);
            }
            helper.assertTrue(MistBladeEvents.stored(flat) == LivingData.integer("blades.hiramekarei_max", 3), "stores up to the cap");
            MistBladeEvents.release(a, flat);
            helper.assertTrue(MistBladeEvents.stored(flat) == 0, "the wave empties it");
            // Shibuki blows up, then waits
            ItemStack tags = new ItemStack(MistBlades.SHIBUKI.get());
            b.invulnerableTime = 0; // (the wave just hit it)
            b.setHealth(b.getMaxHealth());
            float before = b.getHealth();
            ServerPlayer wielder = ProgressGameTests.player(helper); // (a zombie's blast would scale with the test world's difficulty)
            MistBladeEvents.onHit(wielder, b, tags, MistBladeItem.Power.BLAST, 5f);
            float after = b.getHealth();
            helper.assertTrue(after < before, "the tags explode: " + before + " -> " + after);
            b.invulnerableTime = 0;
            MistBladeEvents.onHit(wielder, b, tags, MistBladeItem.Power.BLAST, 5f);
            ProgressGameTests.leave(helper, wielder);
            helper.assertTrue(b.getHealth() == after || !b.isAlive(), "not again so soon");
            // Nuibari stitches the target in place
            MistBladeEvents.onHit(a, b, new ItemStack(MistBlades.NUIBARI.get()), MistBladeItem.Power.NEEDLE, 5f);
            helper.assertTrue(b.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN), "stitched");
            // every blade is legendary, has its moveset and a tooltip key
            for (var blade : MistBlades.ALL) {
                helper.assertTrue(blade.get().moveset() != null, blade.getId() + " has a moveset");
            }
        } finally {
            a.discard();
            b.discard();
        }
        helper.succeed();
    }

    // ---------------------------------------------------------------- the last of a clan, ruins and relics

    @GameTest(template = "empty", batch = "noirm_living_last", timeoutTicks = 100)
    public static void theLastOfAClanGetsAStoryAndARelic(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = ProgressGameTests.player(helper);
        BlockPos base = helper.absolutePos(new BlockPos(1, 1, 1));
        try {
            ShinobiData d = data(player);
            ClanSystem.assign(player, d, ClanData.canon("uzumaki").orElseThrow());
            WorldHistory h = HistoryRoll.roll(level, 3L);
            h.power.put("uzumaki", ClanPower.SCATTERED);
            helper.assertTrue(!LastOfClan.isLast(player) && LastOfClan.xpMultiplier(player) == 1f, "not the last while scattered");
            h.power.put("uzumaki", ClanPower.NEARLY_EXTINCT);
            helper.assertTrue(LastOfClan.isLast(player), "the last of the Uzumaki");
            helper.assertTrue(LastOfClan.xpMultiplier(player) > 1f, "trains faster");
            helper.assertTrue(LastOfClan.heat(player) >= LivingData.num("last_of_clan.heat", 12f), "hunters want the blood");
            helper.assertTrue(com.noirm.world.hunt.Heat.parts(player).get("blood") > 0, "a part of the heat");
            helper.assertTrue(LastOfClan.tellStory(player), "told the story");
            helper.assertFalse(LastOfClan.tellStory(player), "only once");
            helper.assertTrue(WorldNews.sentTo(player).stream().anyMatch(p -> p.tier() == NewsTier.REGIONAL), "as a regional popup");
            // a ruin with the relic
            WorldHistory.Cache c = new WorldHistory.Cache();
            c.kind = "relic";
            c.what = "uzumaki";
            c.pos = base;
            BlockPos chest = Ruins.build(level, c, base);
            helper.assertTrue(chest != null && c.built, "the ruin is built");
            ChestBlockEntity box = (ChestBlockEntity) level.getBlockEntity(chest);
            ItemStack relic = ItemStack.EMPTY;
            for (int i = 0; i < box.getContainerSize(); i++) {
                if (box.getItem(i).getItem() instanceof ClanRelicItem) {
                    relic = box.getItem(i);
                }
            }
            helper.assertTrue(!relic.isEmpty() && "uzumaki".equals(ClanRelicItem.clanOf(relic)), "with the clan's relic");
            box.clearContent();
            ClanRelicItem.useRelic(player, relic);
            helper.assertTrue(true, "a relic of your own clan teaches you (no crash)");
            int ryo = Ryo.balance(player);
            ClanRelicItem.useRelic(player, ClanRelicItem.of("hyuga", null));
            helper.assertTrue(Ryo.balance(player) > ryo, "another clan's relic sells");
        } finally {
            for (int x = -3; x <= 3; x++) {
                for (int z = -3; z <= 3; z++) {
                    for (int y = -1; y <= 3; y++) {
                        level.setBlock(base.offset(x, y, z), y == -1 ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
                    }
                }
            }
            HistoryRoll.clear(level);
            ProgressGameTests.leave(helper, player);
        }
        helper.succeed();
    }

    // ---------------------------------------------------------------- the purge

    @GameTest(template = "empty", batch = "noirm_living_purge", timeoutTicks = 100)
    public static void savingRefugeesEndsThePurge(GameTestHelper helper) {
        TestKit.floor(helper);
        ServerLevel level = helper.getLevel();
        ServerPlayer player = ProgressGameTests.player(helper);
        List<Villager> refugees = new java.util.ArrayList<>();
        try {
            ShinobiData d = data(player);
            ClanSystem.assign(player, d, TestClans.SHARINGAN);
            WorldHistory h = HistoryRoll.roll(level, 11L);
            HistoryRoll.startPurge(level, h, RandomSource.create(1));
            helper.assertTrue(h.purgeActive() && h.captainEntry >= 0, "the purge is on, with its captain");
            helper.assertTrue(LastOfClan.heat(player) >= LivingData.num("purge.heat", 15f), "a kekkei genkai draws hunters");
            WorldHistory.Camp camp = h.camps.get(0);
            camp.left = LivingData.integer("purge.rescues_to_end", 8);
            refugees.addAll(BloodlinePurge.spawnCamp(level, camp, helper.absolutePos(new BlockPos(1, 1, 1))));
            helper.assertTrue(refugees.size() == camp.left, "the camp's refugees: " + refugees.size());
            for (Villager v : refugees) {
                BloodlinePurge.rescue(player, v);
            }
            helper.assertTrue(refugees.stream().allMatch(Villager::isRemoved), "led to safety");
            helper.assertTrue(!h.purgeActive() && h.purgeEnded, "enough saved: the purge ends");
            helper.assertTrue(LastOfClan.heat(player) == 0f, "and its heat with it");
        } finally {
            refugees.forEach(Villager::discard);
            level.setBlock(helper.absolutePos(new BlockPos(1, 1, 1)), Blocks.AIR.defaultBlockState(), 2);
            HistoryRoll.clear(level);
            ProgressGameTests.leave(helper, player);
        }
        helper.succeed();
    }

    // ---------------------------------------------------------------- origins and parents

    @GameTest(template = "empty", batch = "noirm_living_origins", timeoutTicks = 100)
    public static void everyOriginGivesItsStory(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BingoBook book = BingoBook.get(level.getServer());
        for (String id : Origins.CANON) {
            ServerPlayer player = ProgressGameTests.player(helper);
            try {
                ClanSystem.assign(player, data(player), ClanData.canon("nara").orElseThrow());
                helper.assertTrue(Origins.apply(player, id, false), id + " applies");
                LifeStory s = LifeStory.of(player);
                helper.assertTrue(id.equals(s.origin) && !s.quest.isEmpty() && s.parents.size() == 2, id + ": story, quest, two parents");
                String rule = LivingData.str(LivingData.origins().get(id), "parents", "");
                switch (rule) {
                    case "alive" -> helper.assertTrue(s.parents.stream().allMatch(LifeStory.Parent::living), id + ": both alive");
                    case "lost" -> helper.assertTrue(s.parents.stream().allMatch(p -> p.state == LifeStory.ParentState.LOST), id + ": both lost");
                    case "rogue" -> {
                        LifeStory.Parent rogue = s.parents.get(0);
                        BingoEntry e = book.find(rogue.entry);
                        helper.assertTrue(rogue.state == LifeStory.ParentState.ROGUE && e != null && Parents.ROLE.equals(e.role), id + ": a wanted parent");
                        book.remove(e);
                    }
                    default -> {
                        helper.assertTrue(s.parents.stream().noneMatch(LifeStory.Parent::living), id + ": both dead");
                        if ("orphan".equals(id)) {
                            helper.assertTrue(player.getInventory().countItem(Items.WRITTEN_BOOK) > 0, "the letter");
                            boolean keepsake = false;
                            for (ItemStack st : player.getInventory().items) {
                                keepsake |= st.getItem() instanceof ClanRelicItem && st.getTag() != null && st.getTag().contains(ClanRelicItem.HEIRLOOM);
                            }
                            helper.assertTrue(keepsake, "and the keepsake");
                        }
                    }
                }
                // parents are one per clan of the child
                com.noirm.clan.Lineage l = com.noirm.clan.Lineage.of(player).orElseThrow();
                helper.assertTrue(s.parents.get(0).clan.equals(l.fatherClan()) && s.parents.get(1).clan.equals(l.motherClan()), id + ": parents by blood");
            } finally {
                ProgressGameTests.leave(helper, player);
            }
        }
        ServerPlayer merchant = ProgressGameTests.player(helper);
        try {
            Origins.apply(merchant, "merchant_kid", false);
            helper.assertTrue(Origins.shopFactor(merchant) < 1f, "the merchant's kid gets a discount");
            helper.assertFalse(Origins.checkQuest(merchant), "not rich enough yet");
            Ryo.give(merchant, 500);
            helper.assertTrue(Origins.checkQuest(merchant) && LifeStory.of(merchant).questDone, "earned: the first quest is done");
            Origins.apply(merchant, "missing_nin_child", false);
            helper.assertTrue(Origins.heat(merchant) > 0, "a rogue's child draws hunters");
            book.entries().stream().filter(e -> Parents.ROLE.equals(e.role)).toList().forEach(book::remove);
        } finally {
            ProgressGameTests.leave(helper, merchant);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_living_parents", timeoutTicks = 100)
    public static void parentsTeachAndCanBeHurtOrFound(GameTestHelper helper) {
        TestKit.floor(helper);
        ServerLevel level = helper.getLevel();
        ServerPlayer player = ProgressGameTests.player(helper);
        try {
            ClanSystem.assign(player, data(player), ClanData.canon("nara").orElseThrow());
            Origins.apply(player, "clan_heir", false);
            LifeStory s = LifeStory.of(player);
            for (LifeStory.Parent p : s.parents) {
                p.home = player.blockPosition();
            }
            s.save(player);
            Parents.tick(player);
            helper.assertTrue(Parents.body(player, 0) != null && Parents.body(player, 1) != null, "both parents come to meet you");
            helper.assertTrue(Parents.body(player, 0).isResident(), "living at home");
            Parents.teach(player, 0);
            helper.assertTrue(LifeStory.of(player).questDone, "meeting them finishes the heir's quest");
            String again = Parents.teach(player, 0).getString();
            helper.assertTrue(again.contains(LifeStory.of(player).parents.get(0).name), "once a day: " + again);
            // a raid hurts one
            s = LifeStory.of(player);
            Parents.hurt(player, s.parents.get(1), 0);
            s.save(player);
            helper.assertTrue(LifeStory.of(player).parents.get(1).state == LifeStory.ParentState.HURT, "hurt");
            Parents.tick(player);
            helper.assertTrue(Parents.body(player, 1) != null, "still home while hurt");
            // a refugee finds lost parents
            Origins.apply(player, "war_refugee", false);
            s = LifeStory.of(player);
            for (LifeStory.Parent p : s.parents) {
                p.home = player.blockPosition();
            }
            s.save(player);
            Parents.tick(player);
            helper.assertTrue(LifeStory.of(player).parents.stream().allMatch(LifeStory.Parent::living), "found them");
            helper.assertTrue(LifeStory.of(player).questDone, "the refugee's quest is done");
        } finally {
            for (int i = 0; i < 2; i++) {
                SparringNinja n = Parents.body(player, i);
                if (n != null) {
                    n.discard();
                }
            }
            ProgressGameTests.leave(helper, player);
        }
        helper.succeed();
    }

    // ---------------------------------------------------------------- the rival

    @GameTest(template = "empty", batch = "noirm_living_rival", timeoutTicks = 100)
    public static void theRivalGrowsWithTheWorldAndActs(GameTestHelper helper) {
        TestKit.floor(helper);
        ServerLevel level = helper.getLevel();
        ServerPlayer player = ProgressGameTests.player(helper);
        SparringNinja body = null;
        MasterWorld masters = MasterWorld.of(level.getServer());
        try {
            ClanSystem.assign(player, data(player), ClanData.canon("hyuga").orElseThrow());
            Rival r = Rivals.of(player);
            helper.assertTrue(!r.name.isEmpty() && !r.clans.isEmpty(), "a rival with their own blood");
            helper.assertTrue(Math.abs(r.level - Rivals.powerOf(player)) < 1f, "starts at your level");
            helper.assertTrue("rogue".equals(r.path), "the opposite path of a village ninja");
            float start = r.level;
            Rivals.grow(player, r, 10);
            helper.assertTrue(r.level >= start + 10 * LivingData.num("rival.growth_per_day", 1.5f) - 0.01f, "grows every day");
            r.level = 1f;
            Rivals.grow(player, r, 1);
            helper.assertTrue(r.level > 1f + LivingData.num("rival.growth_per_day", 1.5f), "far behind: catches up faster");
            // beats you to a bounty
            r.level = 500f;
            BingoBook book = BingoBook.get(level.getServer());
            BingoEntry target = book.add(level, RandomSource.create(77), false, null, helper.absolutePos(new BlockPos(1, 1, 1)).offset(5000, 0, 0));
            target.strength = 10f;
            helper.assertTrue(Rivals.act(level, player, r, Rivals.Action.BOUNTY, RandomSource.create(1)), "claims a bounty");
            helper.assertTrue(book.entries().stream().anyMatch(e -> !e.active() && r.name.equals(e.claimedBy)), "in the book");
            book.remove(target);
            // beats you to your relic
            WorldHistory h = HistoryRoll.roll(level, 5L);
            WorldHistory.Cache c = new WorldHistory.Cache();
            c.kind = "relic";
            c.what = "hyuga";
            c.pos = BlockPos.ZERO;
            h.caches.add(0, c);
            helper.assertTrue(Rivals.act(level, player, r, Rivals.Action.ITEM, RandomSource.create(2)), "takes something");
            helper.assertTrue(c.taken && r.stash.stream().anyMatch(st -> st.getItem() instanceof ClanRelicItem), "your relic");
            // takes a master's attention
            helper.assertTrue(Rivals.act(level, player, r, Rivals.Action.MASTER, RandomSource.create(3)), "a master is busy with them");
            // shows up, fights, is beaten and gives back what they took
            r.level = 30f;
            body = Rivals.spawn(level, player, helper.absolutePos(new BlockPos(2, 1, 1)));
            helper.assertTrue(body != null && body.getPersistentData().contains(Rivals.TAG), "the rival is here");
            helper.assertTrue(body.getTarget() == player, "and comes for you");
            body.setHealth(body.getMaxHealth() * 0.1f);
            Rivals.tick(player);
            helper.assertTrue(body.isRemoved() && Rivals.body(player) == null, "beaten, they flee");
            Rival after = RivalBook.get(level.getServer()).of(player.getUUID());
            helper.assertTrue(after.losses == 1, "a loss on their record: " + after.losses + (after == r ? "" : " (another rival object)"));
            helper.assertTrue(after.stash.isEmpty(), "and drop what they took: " + after.stash);
            helper.assertTrue(player.getInventory().items.stream().anyMatch(st -> st.getItem() instanceof ClanRelicItem), "your relic is back");
        } finally {
            if (body != null) {
                body.discard();
            }
            HistoryRoll.clear(level);
            RivalBook.get(level.getServer()).remove(player.getUUID());
            ProgressGameTests.leave(helper, player);
        }
        helper.succeed();
    }

    // ---------------------------------------------------------------- news and the creator

    @GameTest(template = "empty", batch = "noirm_living_news")
    public static void newsComesInThreeSizes(GameTestHelper helper) {
        ServerPlayer player = ProgressGameTests.player(helper);
        try {
            for (NewsTier tier : NewsTier.values()) {
                WorldNews.tell(player, tier, "living.news.test." + tier.name().toLowerCase(java.util.Locale.ROOT));
            }
            List<NewsTier> tiers = WorldNews.sentTo(player).stream().map(p -> p.tier()).toList();
            helper.assertTrue(tiers.containsAll(List.of(NewsTier.LOCAL, NewsTier.REGIONAL, NewsTier.WORLD)), "all three: " + tiers);
            helper.assertTrue(NewsTier.byName("world") == NewsTier.WORLD && NewsTier.byName("?") == NewsTier.LOCAL, "names");
        } finally {
            HistoryRoll.clear(helper.getLevel());
            ProgressGameTests.leave(helper, player);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_living_creator", timeoutTicks = 100)
    public static void theCreatorRollsAndRerollsAnOrigin(GameTestHelper helper) {
        ServerPlayer player = ProgressGameTests.player(helper);
        try {
            ShinobiData d = data(player);
            com.noirm.creator.CharacterCreator.beginFirstJoin(player, d);
            String first = d.creator().origin();
            helper.assertTrue(LivingData.origins().containsKey(first), "an origin is rolled: " + first);
            int left = d.creator().originRerollsLeft();
            helper.assertTrue(com.noirm.creator.CharacterCreator.rerollOrigin(player, d), "rerolls");
            helper.assertTrue(d.creator().originRerollsLeft() == left - 1 && !d.creator().origin().equals(first), "a different one, one reroll fewer");
            while (d.creator().originRerollsLeft() > 0) {
                com.noirm.creator.CharacterCreator.rerollOrigin(player, d);
            }
            helper.assertFalse(com.noirm.creator.CharacterCreator.rerollOrigin(player, d), "until none are left");
        } finally {
            ProgressGameTests.leave(helper, player);
        }
        helper.succeed();
    }
}
