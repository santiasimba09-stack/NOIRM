package com.noirm.workout;

import com.noirm.economy.Shop;
import com.noirm.entity.TrainingDummy;
import com.noirm.entity.VillageMerchant;
import com.noirm.mission.PlayerRank;
import com.noirm.player.ShinobiCapability;
import com.noirm.registry.NoirmItems;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;

/**
 * The hall of a training ground: its loud owner sells stones, bars, posts and big meals, shouts at whoever trains outside, keeps the boards with the land's records
 * ({@link Records}) up to date, and feeds whoever's name is on them, once a day, for nothing.
 */
public final class GymHall {
    private static final int LINES = 12;
    private static final int HEARD = 24;

    private GymHall() {}

    public static void addRows(VillageMerchant merchant, List<Shop.Row> rows) {
        if (merchant.shop() != VillageMerchant.SHOP_GYM) {
            return;
        }
        for (Object[] thing : new Object[][] {{"ring", 30f, 120}, {"stone", 40f, 90}, {"stone", 80f, 160}, {"stone", 140f, 260}, {"stone", 300f, 520}, {"bar", 60f, 260}, {"bar", 120f, 420},
                {"bar", 240f, 780}, {"hammer", 12f, 140}, {"lock", 16f, 60}}) {
            row(rows, LiftItem.of(Lift.get((String) thing[0]), (Float) thing[1]), (Integer) thing[2]);
        }
        Map.of(TrainingDummy.Stuff.WOOD, 120, TrainingDummy.Stuff.STONE, 380, TrainingDummy.Stuff.IRON, 760, TrainingDummy.Stuff.MAN, 420, TrainingDummy.Stuff.PUPPET, 650,
                TrainingDummy.Stuff.LOG, 220, TrainingDummy.Stuff.TARGET, 90).entrySet().stream().sorted(Map.Entry.comparingByValue())
                .forEach(e -> row(rows, e.getKey().item(), e.getValue()));
        row(rows, new ItemStack(NoirmItems.TRAINING_WEIGHTS.get()), 180);
        row(rows, new ItemStack(NoirmItems.RUN_FLAG.get()), 30);
        row(rows, new ItemStack(NoirmItems.LEAPING_HEMP.get()), 90);
        long day = Math.floorDiv(merchant.level().getDayTime(), 24000L);
        List<String> menu = new ArrayList<>(Dishes.ALL.keySet());
        for (int i = 0; i < 6; i++) { // another menu every day
            Dishes.Dish dish = Dishes.ALL.get(menu.remove(Math.floorMod((int) (day * 7 + i * 11 + merchant.getUUID().hashCode()), menu.size())));
            row(rows, new ItemStack(Dishes.ITEMS.get(dish.id()).get(), dish.bowl() ? 1 : 2), (dish.special() == Dishes.Special.NONE ? 3 : 7) * dish.food() + 8);
        }
    }

    private static void row(List<Shop.Row> rows, ItemStack stack, int price) {
        rows.add(new Shop.Row(stack, price, false, PlayerRank.ACADEMY));
    }

    /** Now and then: the boards, and a word for whoever sweats outside. */
    public static void tick(VillageMerchant owner) {
        if (owner.shop() != VillageMerchant.SHOP_GYM || !(owner.level() instanceof ServerLevel level)) {
            return;
        }
        if (owner.tickCount % 200 == 40) {
            boards(level, owner);
        }
        if (owner.tickCount % 60 != 20 || owner.isTrading()) {
            return;
        }
        for (ServerPlayer player : level.getPlayers(p -> p.isAlive() && !p.isSpectator() && p.distanceToSqr(owner) < HEARD * HEARD)) {
            CompoundTag met = owner.getPersistentData().getCompound("noirm_met");
            String who = player.getStringUUID();
            long today = Math.floorDiv(level.getDayTime(), 24000L) + 1;
            boolean trains = Workouts.of(player) != null;
            if (player.distanceToSqr(owner) < 36 && met.getLong(who) != today) {
                boolean known = met.contains(who);
                met.putLong(who, today);
                owner.getPersistentData().put("noirm_met", met);
                greet(level, owner, player, known);
                return;
            }
            if (trains && owner.getRandom().nextInt(6) == 0) {
                owner.say(Component.translatable("villager.noirm.gym.shout." + owner.getRandom().nextInt(LINES), player.getDisplayName()), 70);
                level.playSound(null, owner.blockPosition(), SoundEvents.VILLAGER_CELEBRATE, SoundSource.NEUTRAL, 1.2f, 0.7f);
                return;
            }
        }
    }

    private static void greet(ServerLevel level, VillageMerchant owner, ServerPlayer player, boolean known) {
        boolean named = Records.of(level).held().values().stream().anyMatch(h -> h.player() && h.who().equals(player.getScoreboardName()));
        int strength = ShinobiCapability.get(player).map(d -> d.body().streak()).orElse(0);
        owner.say(named ? Component.translatable("villager.noirm.gym.champion", player.getDisplayName()) : !known ? Component.translatable("villager.noirm.gym.first")
                : strength >= 3 ? Component.translatable("villager.noirm.gym.streak", player.getDisplayName(), strength) : Component.translatable("villager.noirm.gym.back", player.getDisplayName()), 90);
        level.playSound(null, owner.blockPosition(), SoundEvents.VILLAGER_CELEBRATE, SoundSource.NEUTRAL, 1.2f, 0.7f);
        if (named) { // your name on the wall: you eat here for nothing
            ItemStack meal = new ItemStack(Dishes.ITEMS.get("beef_bowl").get());
            if (!player.getInventory().add(meal)) {
                player.drop(meal, false);
            }
        }
    }

    /** The boards by the hall's door say who holds what. */
    private static void boards(ServerLevel level, VillageMerchant owner) {
        List<Map.Entry<String, Records.Held>> held = new ArrayList<>(Records.of(level).held().entrySet());
        BlockPos home = owner.hasRestriction() ? owner.getRestrictCenter() : owner.blockPosition();
        List<SignBlockEntity> signs = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(home.offset(-9, -1, -9), home.offset(9, 4, 9))) {
            if (level.getBlockEntity(pos) instanceof SignBlockEntity sign && (sign.getPersistentData().getBoolean("noirm_board") || blank(sign))) {
                signs.add(sign);
            }
        }
        for (int i = 0; i < signs.size() && i < held.size(); i++) {
            String key = held.get(i).getKey();
            Records.Held h = held.get(i).getValue();
            SignBlockEntity sign = signs.get(i);
            String now = key + h.value() + h.who();
            if (sign.getPersistentData().getString("noirm_says").equals(now)) {
                continue;
            }
            sign.getPersistentData().putBoolean("noirm_board", true);
            sign.getPersistentData().putString("noirm_says", now);
            SignText text = new SignText().setColor(h.player() ? DyeColor.YELLOW : DyeColor.WHITE).setHasGlowingText(h.player())
                    .setMessage(0, Component.translatable("record.noirm." + key))
                    .setMessage(1, Component.literal(Journal.told(key, h.value())).withStyle(ChatFormatting.BOLD))
                    .setMessage(3, Component.literal(h.who()));
            sign.setText(text, true);
            sign.setWaxed(true);
            level.sendBlockUpdated(sign.getBlockPos(), sign.getBlockState(), sign.getBlockState(), 3);
        }
    }

    private static boolean blank(SignBlockEntity sign) {
        for (Component line : sign.getFrontText().getMessages(false)) {
            if (!line.getString().isEmpty()) {
                return false;
            }
        }
        return !sign.isWaxed();
    }
}
