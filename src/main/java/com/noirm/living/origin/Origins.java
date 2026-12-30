package com.noirm.living.origin;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.noirm.Noirm;
import com.noirm.economy.Ryo;
import com.noirm.entity.SparringNinja;
import com.noirm.living.LivingData;
import com.noirm.living.news.NewsTier;
import com.noirm.living.news.WorldNews;
import com.noirm.senjutsu.Meditation;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.Map;

/**
 * Origin stories (docs/WAVE_UNIQUE.md, "Origins"): rolled in the creator, applied when a new character finishes it.
 * Each origin ({@code data/noirm/living/origins/<id>.json}) sets where you start, your gear and ryo, your first quest,
 * who trusts you (shop prices, starting heat) and your parents ({@link Parents}).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Origins {
    /** The seven origins in display order (the data may add more). */
    public static final List<String> CANON = List.of("clan_heir", "orphan", "war_refugee", "merchant_kid", "root_recruit",
            "missing_nin_child", "hermit");

    private Origins() {}

    /** A weighted random origin under the run's odds (docs/WAVE_UNIQUE_RUNS.md); clan_heir-or-canon if none loaded. */
    public static String roll(RandomSource r) {
        Map<String, JsonObject> all = LivingData.origins();
        if (all.isEmpty()) {
            return CANON.get(r.nextInt(CANON.size()));
        }
        String id = com.noirm.run.RunCatalog.pick(com.noirm.run.RunSettings.Category.ORIGINS,
                com.noirm.run.RunCatalog.serverItems(com.noirm.run.RunSettings.Category.ORIGINS), 1f, r);
        return id == null ? all.keySet().stream().sorted().findFirst().orElse("clan_heir") : id;
    }

    public static boolean exists(String id) {
        return LivingData.origins().containsKey(id);
    }

    public static float shopFactor(Player player) {
        return player.getServer() == null ? 1f : LifeStory.of(player).shopFactor;
    }

    public static float heat(Player player) {
        return player.getServer() == null ? 0f : LifeStory.of(player).heat;
    }

    /**
     * Gives {@code player} the origin {@code id}: the start spot (and respawn point), gear, ryo, trust, parents and the
     * first quest. {@code move}: whether to teleport them (off for tests that keep the player in place).
     */
    public static boolean apply(ServerPlayer player, String id, boolean move) {
        JsonObject o = LivingData.origins().get(id);
        if (o == null) {
            return false;
        }
        RandomSource r = player.getRandom();
        LifeStory story = new LifeStory();
        story.origin = id;
        story.quest = LivingData.str(o, "quest", "");
        JsonObject trust = LivingData.obj(o, "trust");
        story.shopFactor = LivingData.num(trust, "shop", 1f);
        story.heat = LivingData.num(trust, "heat", 0f);
        BlockPos home = player.blockPosition();
        if (move) {
            home = Birthplace.send(player, id);
        }
        for (JsonElement el : LivingData.arr(o, "gear")) {
            JsonObject g = el.getAsJsonObject();
            Item item = ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(LivingData.str(g, "item", "minecraft:air")));
            if (item != null && item != net.minecraft.world.item.Items.AIR) {
                ItemStack stack = new ItemStack(item, Math.max(1, (int) LivingData.num(g, "count", 1)));
                if (!player.addItem(stack)) {
                    player.drop(stack, false);
                }
            }
        }
        com.noirm.gear.StartingClothes.dress(player, com.noirm.player.ShinobiCapability.get(player).map(d -> d.identity().clanId()).orElse(""), clothes(id));
        int ryo = (int) LivingData.num(o, "ryo", 0);
        if (ryo > 0) {
            Ryo.give(player, ryo);
        }
        if ("earn_ryo".equals(story.quest)) {
            story.progress = Ryo.balance(player);
        }
        com.noirm.player.ShinobiCapability.get(player).ifPresent(d -> story.trade = com.noirm.creator.Childhood.answer(d.creator().childhood(), com.noirm.creator.Childhood.FAMILY));
        Parents.create(player, story, LivingData.str(o, "parents", "dead"), home, r);
        story.save(player);
        player.sendSystemMessage(Component.translatable("living.origin.story." + id).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        if (!story.quest.isEmpty()) {
            player.sendSystemMessage(Component.translatable("living.quest.start", Component.translatable("living.quest." + story.quest))
                    .withStyle(ChatFormatting.GOLD));
        }
        return true;
    }

    /** How an origin has your parents: alive, dead, lost or rogue. */
    public static String parents(String id) {
        JsonObject o = LivingData.origins().get(id);
        return o == null ? "dead" : LivingData.str(o, "parents", "dead");
    }

    /** The plain clothes somebody of this origin starts in (item ids). */
    public static java.util.List<String> clothes(String id) {
        JsonObject o = LivingData.origins().get(id);
        java.util.List<String> out = new java.util.ArrayList<>();
        if (o != null) {
            LivingData.arr(o, "clothes").forEach(e -> out.add(e.getAsString()));
        }
        return out;
    }

    // ---------------------------------------------------------------- the first quest

    /** Checks {@code player}'s first quest (once a second). Returns whether it was finished now. */
    public static boolean checkQuest(ServerPlayer player) {
        LifeStory story = LifeStory.of(player);
        if (story.quest.isEmpty() || story.questDone) {
            return false;
        }
        boolean done = switch (story.quest) {
            case "earn_ryo" -> Ryo.balance(player) >= story.progress + LivingData.integer("origin.earn_ryo", 300);
            case "root_test" -> story.progress >= LivingData.integer("origin.root_kills", 3);
            case "meditate" -> {
                if (Meditation.isMeditating(player)) {
                    story.progress++;
                    story.save(player);
                }
                yield story.progress >= LivingData.integer("origin.meditate_seconds", 60);
            }
            default -> false; // the others are finished by what happens (Parents, the keepsake)
        };
        if (done) {
            finishQuest(player, story);
        }
        return done;
    }

    /** Finishes the first quest {@code quest} if it is {@code player}'s (Parents and the keepsake call this). */
    public static void finish(ServerPlayer player, String quest) {
        LifeStory story = LifeStory.of(player);
        if (quest.equals(story.quest) && !story.questDone) {
            finishQuest(player, story);
        }
    }

    private static void finishQuest(ServerPlayer player, LifeStory story) {
        story.questDone = true;
        story.save(player);
        int ryo = com.noirm.config.NoirmConfig.ryoReward(LivingData.integer("origin.quest_ryo", 200));
        Ryo.give(player, ryo);
        WorldNews.tell(player, NewsTier.LOCAL, "living.news.quest_done", Component.translatable("living.quest." + story.quest));
        player.sendSystemMessage(Component.translatable("living.quest.reward", Ryo.format(ryo)).withStyle(ChatFormatting.GOLD));
    }

    @SubscribeEvent
    public static void originTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player && player.tickCount % 20 == 5) {
            checkQuest(player);
            FamilyHome.tick(player);
            Parents.tick(player);
        }
    }

    /** Root's test counts beaten ninjas. */
    @SubscribeEvent
    public static void originKill(LivingDeathEvent event) {
        if (event.getEntity() instanceof SparringNinja && event.getSource().getEntity() instanceof ServerPlayer player) {
            LifeStory story = LifeStory.of(player);
            if ("root_test".equals(story.quest) && !story.questDone) {
                story.progress++;
                story.save(player);
            }
        }
    }
}
