package com.noirm.weapon;

import com.noirm.Noirm;
import com.noirm.sound.NoirmSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * What a smith does to a weapon: how well it was made (rough, good, fine, a masterwork), who made it, up to five upgrades that change how it
 * looks, the colours of its wrap, guard and cord, a line cut into the steel, and the short story a weapon gathers on the way.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Smithing {
    public static final String TAG = "NoirmSmith";
    public static final int TOP = 5, STORY = 5, ENGRAVING = 24;
    private static final float[] QUALITY = {0.94f, 1f, 1.07f, 1.15f};
    public static final float PER_STEP = 0.05f;
    /** What the three steps' mean must reach for good, fine and a masterwork; below {@link #SPOILT} an upgrade is lost with its metal. */
    public static final float GOOD = 0.45f, FINE = 0.72f, MASTER = 0.9f, SPOILT = 0.35f;
    private static final ChatFormatting[] COLOURS = {ChatFormatting.GRAY, ChatFormatting.WHITE, ChatFormatting.AQUA, ChatFormatting.GOLD};

    private Smithing() {}

    private static CompoundTag of(ItemStack stack) {
        return stack.getTag() == null || !stack.getTag().contains(TAG, Tag.TAG_COMPOUND) ? null : stack.getTag().getCompound(TAG);
    }

    /** 0 rough, 1 good, 2 fine, 3 a masterwork; -1: nobody's work in particular. */
    public static int quality(ItemStack stack) {
        CompoundTag t = of(stack);
        return t == null || !t.contains("Quality") ? -1 : Mth.clamp(t.getInt("Quality"), 0, 3);
    }

    public static int step(ItemStack stack) {
        CompoundTag t = of(stack);
        return t == null ? 0 : Mth.clamp(t.getInt("Step"), 0, TOP);
    }

    /** What the smith's work does to every hit. */
    public static float damage(ItemStack stack) {
        int q = quality(stack);
        return (q < 0 ? 1f : QUALITY[q]) * (1f + PER_STEP * step(stack));
    }

    /** The colour of part 1 (the wrap), 2 (the guard) or 3 (the cord), or -1 as it came. */
    public static int colour(ItemStack stack, int part) {
        CompoundTag t = of(stack);
        return t == null || !t.contains("Colour" + part) ? -1 : t.getInt("Colour" + part);
    }

    public static void made(ItemStack stack, int quality, String maker) {
        CompoundTag t = stack.getOrCreateTagElement(TAG);
        t.putInt("Quality", quality);
        t.putString("Maker", maker);
    }

    /** Somebody's weapon, as ninjas carry them: mostly rough or good work, with a village smith's name. */
    public static ItemStack found(ItemStack stack, RandomSource r) {
        float f = r.nextFloat();
        made(stack, f < 0.4f ? 0 : f < 0.85f ? 1 : f < 0.98f ? 2 : 3, com.noirm.bounty.BingoBook.name(r));
        return stack;
    }

    /** Another line of its story (the newest five stay). */
    public static void story(ItemStack stack, Component line) {
        CompoundTag t = stack.getOrCreateTagElement(TAG);
        ListTag list = t.getList("Story", Tag.TAG_STRING);
        list.add(StringTag.valueOf(Component.Serializer.toJson(line)));
        while (list.size() > STORY) {
            list.remove(0);
        }
        t.put("Story", list);
    }

    // ------------------------------------------------------------------ the work

    /** What the next upgrade asks: iron, and from the third on chakra metal. */
    public static ItemStack[] cost(ItemStack weapon) {
        int next = step(weapon) + 1;
        if (quality(weapon) < 0) {
            return new ItemStack[] {new ItemStack(Items.IRON_INGOT, 2)};
        }
        return next <= 2 ? new ItemStack[] {new ItemStack(Items.IRON_INGOT, 1 + next * 2)}
                : new ItemStack[] {new ItemStack(Items.IRON_INGOT, 4), new ItemStack(WardrobeArms.CHAKRA_METAL_INGOT.get(), next - 2)};
    }

    public static boolean canPay(Player player, ItemStack weapon) {
        if (player.getAbilities().instabuild) {
            return true;
        }
        for (ItemStack ask : cost(weapon)) {
            if (player.getInventory().countItem(ask.getItem()) < ask.getCount()) {
                return false;
            }
        }
        return true;
    }

    private static boolean anvilNear(Player player) {
        return BlockPos.betweenClosedStream(player.blockPosition().offset(-5, -3, -5), player.blockPosition().offset(5, 3, 5))
                .anyMatch(p -> player.level().getBlockState(p).is(BlockTags.ANVIL));
    }

    private static ItemStack weapon(Player player, int slot) {
        ItemStack stack = slot >= 0 && slot < player.getInventory().getContainerSize() ? player.getInventory().getItem(slot) : ItemStack.EMPTY;
        return WeaponCare.isWeapon(stack) ? stack : ItemStack.EMPTY;
    }

    private static boolean atWork(ServerPlayer player) {
        return anvilNear(player) && player.getInventory().contains(new ItemStack(WardrobeArms.SMITH_HAMMER.get()));
    }

    /**
     * The three steps are done: {@code heat}, {@code hammer} and {@code cool} say how well each went (0 to 1). The first time it settles how
     * well the weapon is made and by whom, then every time it is one upgrade further, or the metal is wasted.
     */
    public static void forge(ServerPlayer player, int slot, float heat, float hammer, float cool) {
        ItemStack weapon = weapon(player, slot);
        if (weapon.isEmpty() || !atWork(player) || !canPay(player, weapon) || quality(weapon) >= 0 && step(weapon) >= TOP) {
            return;
        }
        if (!player.getAbilities().instabuild) {
            for (ItemStack ask : cost(weapon)) {
                int left = ask.getCount();
                for (ItemStack in : player.getInventory().items) {
                    if (left > 0 && in.is(ask.getItem())) {
                        int take = Math.min(left, in.getCount());
                        in.shrink(take);
                        left -= take;
                    }
                }
            }
        }
        float mean = (Mth.clamp(heat, 0f, 1f) + Mth.clamp(hammer, 0f, 1f) + Mth.clamp(cool, 0f, 1f)) / 3f;
        int work = mean >= MASTER ? 3 : mean >= FINE ? 2 : mean >= GOOD ? 1 : 0;
        String me = com.noirm.creator.NinjaNames.of(player);
        CompoundTag t = weapon.getOrCreateTagElement(TAG);
        player.level().playSound(null, player.blockPosition(), NoirmSounds.WEAPON_QUENCH.get(), player.getSoundSource(), 1f, 1f);
        if (!t.contains("Quality")) {
            made(weapon, work, me);
            story(weapon, Component.translatable("story.noirm.forged", me, day(player)));
        } else if (mean < SPOILT) {
            player.displayClientMessage(Component.translatable("message.noirm.forge.spoilt").withStyle(ChatFormatting.RED), false);
            return;
        } else {
            t.putInt("Step", step(weapon) + 1);
            if (work > t.getInt("Quality")) {
                t.putInt("Quality", work);
                t.putString("Maker", me);
            }
            story(weapon, Component.translatable("story.noirm.upgraded", me, step(weapon), day(player)));
        }
        weapon.setDamageValue(0);
        player.displayClientMessage(Component.translatable("message.noirm.forge.done", weapon.getHoverName(), label(weapon)).withStyle(ChatFormatting.GOLD), false);
        player.getInventory().setChanged();
    }

    /** Paint and engraving cost nothing but the visit: {@code colours} for wrap, guard and cord (-1 as it came). */
    public static void dress(ServerPlayer player, int slot, int[] colours, String engraving) {
        ItemStack weapon = weapon(player, slot);
        if (weapon.isEmpty() || !atWork(player)) {
            return;
        }
        CompoundTag t = weapon.getOrCreateTagElement(TAG);
        for (int i = 0; i < Math.min(3, colours.length); i++) {
            if (colours[i] < 0) {
                t.remove("Colour" + (i + 1));
            } else {
                t.putInt("Colour" + (i + 1), colours[i] & 0xFFFFFF);
            }
        }
        String line = net.minecraft.SharedConstants.filterText(engraving).strip();
        if (line.isEmpty()) {
            t.remove("Engraving");
        } else {
            t.putString("Engraving", line.substring(0, Math.min(ENGRAVING, line.length())));
        }
        player.getInventory().setChanged();
    }

    public static String engraving(ItemStack stack) {
        CompoundTag t = of(stack);
        return t == null ? "" : t.getString("Engraving");
    }

    private static long day(Player player) {
        return player.level().getDayTime() / 24000L + 1;
    }

    // ------------------------------------------------------------------ its story

    @SubscribeEvent
    public static void remembers(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || event.getSource().getDirectEntity() != player) {
            return;
        }
        ItemStack weapon = player.getMainHandItem();
        CompoundTag t = of(weapon);
        if (t == null || !WeaponCare.isWeapon(weapon)) {
            return;
        }
        int kills = t.getInt("Kills") + 1;
        t.putInt("Kills", kills);
        boolean known = dead.hasCustomName() || dead.getMaxHealth() >= 150;
        if (kills == 1) {
            story(weapon, Component.translatable("story.noirm.first", dead.getDisplayName().getString(), day(player)));
        } else if (known) {
            story(weapon, Component.translatable("story.noirm.felled", dead.getDisplayName().getString(), day(player)));
        } else if (kills == 100 || kills == 500 || kills == 1000) {
            story(weapon, Component.translatable("story.noirm.count", kills, day(player)));
        }
    }

    public static Component label(ItemStack stack) {
        int q = quality(stack), step = step(stack);
        var out = Component.translatable("quality.noirm." + Math.max(0, q));
        if (step > 0) {
            out.append(" +" + step);
        }
        return out.withStyle(COLOURS[Math.max(0, q)]);
    }

    static void tooltip(ItemStack stack, List<Component> lines, int at) {
        CompoundTag t = of(stack);
        if (t == null) {
            return;
        }
        int i = at;
        if (quality(stack) >= 0) {
            lines.add(i++, label(stack).copy().append(Component.translatable("tooltip.noirm.maker", t.getString("Maker")).withStyle(ChatFormatting.DARK_GRAY)));
        }
        if (!engraving(stack).isEmpty()) {
            lines.add(i++, Component.literal("“" + engraving(stack) + "”").withStyle(ChatFormatting.ITALIC, ChatFormatting.WHITE));
        }
        for (Tag line : t.getList("Story", Tag.TAG_STRING)) {
            Component c = Component.Serializer.fromJson(line.getAsString());
            if (c != null) {
                lines.add(i++, c.copy().withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
            }
        }
    }

    /** The items a smith can be asked to look at. */
    public static boolean workable(Item item) {
        return WeaponCare.isWeapon(new ItemStack(item));
    }
}
