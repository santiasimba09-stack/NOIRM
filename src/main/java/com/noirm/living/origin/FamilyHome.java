package com.noirm.living.origin;

import com.noirm.gametest.TestWorld;
import com.noirm.living.LivingData;
import com.noirm.master.Apprentices;
import com.noirm.world.village.FamilyHouse;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The house you grew up in (docs/WAVE_ROOTS.md): built once, a short walk from where you wake up, as soon as the land there is made
 * and there is free ground for it. Your parents live in it, or it stands dark until they come back.
 */
public final class FamilyHome {
    /** Never nearer to where you wake up than this, spots looked at in a second, and how many before giving up. */
    private static final int NEAR = 26, A_SECOND = 24, ENOUGH = 1600;

    private FamilyHome() {}

    /** Once a second for a player whose story has a family trade. */
    static void tick(ServerPlayer player) {
        if (TestWorld.isTestServer(player.server) || player.level() != player.server.overworld() || Birthplace.onTheWay(player)) {
            return;
        }
        LifeStory story = LifeStory.of(player);
        if (story.trade.isEmpty()) {
            return;
        }
        if (story.house == null) {
            if (story.houseTries < ENOUGH) {
                BlockPos from = player.getRespawnPosition() != null ? player.getRespawnPosition() : player.blockPosition();
                if (player.blockPosition().distSqr(from) < 160 * 160) { // nobody looks for it from the other end of the world
                    build(player, story, from, story.houseTries, A_SECOND);
                }
            }
            return;
        }
        String now = state(story).name();
        if (!now.equals(story.houseState) && com.noirm.world.Land.ready(player.level(), story.house)
                && player.blockPosition().distSqr(story.house) > 14 * 14) { // not under your eyes
            FamilyHouse.refurnish(player.serverLevel(), site(story), seed(player), state(story), FamilyTrades.get(story.trade).blocks(), 2);
            story.houseState = now;
            story.save(player);
        }
    }

    /** Looks at {@code tries} more spots and builds on the first good one. Returns whether the house stands. */
    public static boolean build(ServerPlayer player, LifeStory story, BlockPos from, int first, int tries) {
        ServerLevel level = player.serverLevel();
        FamilyHouse.Site site = FamilyHouse.find(level, from, NEAR, first, tries);
        story.houseTries = first + tries;
        if (site == null) {
            story.save(player);
            return false;
        }
        FamilyHouse.State state = state(story);
        FamilyTrades.Trade trade = FamilyTrades.get(story.trade);
        FamilyHouse.build(level, site, seed(player), state, trade.blocks(), 2);
        story.house = site.centre();
        story.houseFront = site.front();
        story.houseState = state.name();
        for (int i = 0; i < story.parents.size(); i++) {
            LifeStory.Parent p = story.parents.get(i);
            if (p.living()) {
                p.home = porch(story, i);
            }
        }
        story.save(player);
        if (level.getBlockEntity(FamilyHouse.chest(level, site)) instanceof Container chest) {
            stock(chest, trade, level);
        }
        player.sendSystemMessage(Component.translatable("living.home.built." + state.name().toLowerCase(java.util.Locale.ROOT), way(player, story)).withStyle(ChatFormatting.YELLOW));
        return true;
    }

    /** {@code /noirm home build}: a house near here, now (another trade when the story has none). */
    public static boolean again(ServerPlayer player) {
        LifeStory story = LifeStory.of(player);
        if (story.trade.isEmpty()) {
            java.util.List<String> all = java.util.List.copyOf(FamilyTrades.all().keySet());
            story.trade = all.isEmpty() ? "" : all.get(player.getRandom().nextInt(all.size()));
        }
        story.house = null;
        story.houseTries = 0;
        return !story.trade.isEmpty() && build(player, story, player.blockPosition(), 0, 400);
    }

    private static void stock(Container chest, FamilyTrades.Trade trade, ServerLevel level) {
        int slot = 10;
        for (int i = 0; i < 2; i++) {
            ItemStack gift = trade.gift(level.getRandom());
            if (!gift.isEmpty()) {
                chest.setItem(slot, gift);
                slot += 2;
            }
        }
        chest.setItem(slot, new ItemStack(Items.BREAD, 2));
        chest.setItem(slot + 1, new ItemStack(Items.TORCH, 6));
    }

    /** Before the porch, one beside the other. */
    static BlockPos porch(LifeStory story, int index) {
        return site(story).yard().relative(story.houseFront.getClockWise(), index == 0 ? 2 : -2);
    }

    static FamilyHouse.Site site(LifeStory story) {
        return new FamilyHouse.Site(story.house, story.houseFront);
    }

    private static long seed(ServerPlayer player) {
        return player.getUUID().getLeastSignificantBits() ^ player.serverLevel().getSeed();
    }

    /** Somebody home, both dead, or everybody away. */
    static FamilyHouse.State state(LifeStory story) {
        if (story.parents.stream().anyMatch(p -> p.living() && (story.house == null || p.home.distSqr(new BlockPos(story.house.getX(), p.home.getY(), story.house.getZ())) < 40 * 40))) {
            return FamilyHouse.State.LIVED;
        }
        return story.parents.stream().allMatch(p -> p.state == LifeStory.ParentState.DEAD) ? FamilyHouse.State.MOURNING : FamilyHouse.State.DARK;
    }

    /** Parents who were found or came back go home the next day. */
    static boolean homeward(LifeStory story) {
        boolean changed = false;
        if (story.house != null) {
            for (int i = 0; i < story.parents.size(); i++) {
                LifeStory.Parent p = story.parents.get(i);
                BlockPos porch = porch(story, i);
                if (p.living() && !p.home.equals(porch)) {
                    p.home = porch;
                    changed = true;
                }
            }
        }
        return changed;
    }

    /** Now and then a parent hands you something of the family's work; null when there is nothing today. */
    static Component gift(ServerPlayer player, LifeStory story, LifeStory.Parent from) {
        long today = Apprentices.day(player.level());
        if (story.trade.isEmpty() || story.giftDay >= 0 && today < story.giftDay + LivingData.integer("parents.gift_days", 3)) {
            return null;
        }
        ItemStack gift = FamilyTrades.get(story.trade).gift(player.getRandom());
        if (gift.isEmpty()) {
            return null;
        }
        story.giftDay = today;
        story.save(player);
        Component name = gift.getHoverName();
        int count = gift.getCount();
        if (!player.addItem(gift)) {
            player.drop(gift, false);
        }
        return Component.translatable("living.home.gift", from.name, count, name).withStyle(ChatFormatting.GREEN);
    }

    /** "north-east, 42 blocks". */
    public static Component way(ServerPlayer player, LifeStory story) {
        double dx = story.house.getX() - player.getX(), dz = story.house.getZ() - player.getZ();
        int i = Mth.floor(Math.toDegrees(Math.atan2(dx, -dz)) / 45.0 + 0.5) & 7;
        String[] names = {"north", "north_east", "east", "south_east", "south", "south_west", "west", "north_west"};
        return Component.translatable("living.home.way", Component.translatable("living.home.way." + names[i]), (int) Math.round(Math.sqrt(dx * dx + dz * dz)));
    }

    /** What {@code /noirm home} says. */
    public static Component describe(ServerPlayer player) {
        LifeStory story = LifeStory.of(player);
        if (story.house == null) {
            return Component.translatable(story.trade.isEmpty() ? "living.home.none" : "living.home.not_yet").withStyle(ChatFormatting.GRAY);
        }
        return Component.translatable("living.home.line", Component.translatable("childhood.noirm.family." + story.trade), way(player, story)).withStyle(ChatFormatting.YELLOW);
    }
}
