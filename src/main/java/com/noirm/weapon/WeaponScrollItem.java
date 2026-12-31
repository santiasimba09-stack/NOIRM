package com.noirm.weapon;

import com.noirm.combat.CombatSystem;
import com.noirm.sound.NoirmSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/** A scroll with thirty throwing weapons sealed in it. Crouch and use: it takes them from your pockets. Use: ten of them leave at once. */
public class WeaponScrollItem extends Item {
    public static final int HOLDS = 30, AT_ONCE = 10, COOLDOWN = 24;
    private static final String KEPT = "Sealed";

    public WeaponScrollItem(Properties properties) {
        super(properties);
    }

    public static List<ItemStack> kept(ItemStack scroll) {
        List<ItemStack> out = new ArrayList<>();
        if (scroll.hasTag()) {
            for (Tag t : scroll.getTag().getList(KEPT, Tag.TAG_COMPOUND)) {
                ItemStack stack = ItemStack.of((CompoundTag) t);
                if (!stack.isEmpty()) {
                    out.add(stack);
                }
            }
        }
        return out;
    }

    public static int count(ItemStack scroll) {
        return kept(scroll).stream().mapToInt(ItemStack::getCount).sum();
    }

    public static void keep(ItemStack scroll, List<ItemStack> all) {
        ListTag list = new ListTag();
        all.stream().filter(s -> !s.isEmpty()).forEach(s -> list.add(s.save(new CompoundTag())));
        scroll.getOrCreateTag().put(KEPT, list);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack scroll = player.getItemInHand(hand);
        if (level.isClientSide()) {
            return InteractionResultHolder.consume(scroll);
        }
        if (player.isShiftKeyDown()) {
            int before = count(scroll);
            fill(scroll, player);
            player.displayClientMessage(Component.translatable("message.noirm.weapon_scroll.filled", count(scroll) - before, count(scroll), HOLDS).withStyle(ChatFormatting.GOLD), true);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), NoirmSounds.WEAPON_SHEATHE.get(), player.getSoundSource(), 0.6f, 1.3f);
            return InteractionResultHolder.consume(scroll);
        }
        if (count(scroll) == 0) {
            player.displayClientMessage(Component.translatable("message.noirm.weapon_scroll.empty").withStyle(ChatFormatting.GRAY), true);
            return InteractionResultHolder.fail(scroll);
        }
        if (!CombatSystem.canAct(player)) {
            return InteractionResultHolder.fail(scroll);
        }
        burst((ServerLevel) level, player, scroll);
        player.getCooldowns().addCooldown(this, COOLDOWN);
        return InteractionResultHolder.consume(scroll);
    }

    static void fill(ItemStack scroll, Player player) {
        List<ItemStack> all = kept(scroll);
        int room = HOLDS - all.stream().mapToInt(ItemStack::getCount).sum();
        for (ItemStack in : player.getInventory().items) {
            if (room <= 0) {
                break;
            }
            if (in.getItem() instanceof ThrowingWeaponItem) {
                ItemStack take = in.split(room);
                room -= take.getCount();
                ItemStack same = all.stream().filter(s -> ItemStack.isSameItemSameTags(s, take)).findFirst().orElse(null);
                if (same == null) {
                    all.add(take);
                } else {
                    same.grow(take.getCount());
                }
            }
        }
        keep(scroll, all);
    }

    /** Ten of them, in two rows, out of the smoke. */
    static void burst(ServerLevel level, Player player, ItemStack scroll) {
        List<ItemStack> all = kept(scroll);
        int n = Math.min(AT_ONCE, all.stream().mapToInt(ItemStack::getCount).sum());
        for (int i = 0; i < n; i++) {
            ItemStack from = all.stream().filter(s -> !s.isEmpty()).findFirst().orElseThrow();
            ThrownWeapon weapon = ThrownWeapon.thrownBy(player, from);
            ThrowStats stats = weapon.stats();
            int row = i % 2, place = i / 2;
            weapon.shootFromRotation(player, player.getXRot() - row * 3.5f, player.getYRot() + (place - (n - 1) / 4f) * 6.5f, 0f, stats.speed(), 1f);
            level.addFreshEntity(weapon);
            if (!player.getAbilities().instabuild) {
                from.shrink(1);
            }
        }
        keep(scroll, all);
        var at = player.getEyePosition().add(player.getLookAngle().scale(0.9));
        level.sendParticles(ParticleTypes.CLOUD, at.x, at.y - 0.3, at.z, 22, 0.5, 0.35, 0.5, 0.03);
        level.playSound(null, at.x, at.y, at.z, NoirmSounds.WEAPON_SMOKE.get(), player.getSoundSource(), 0.7f, 1.5f);
        level.playSound(null, at.x, at.y, at.z, NoirmSounds.THROW.get(), player.getSoundSource(), 1f, 1.1f);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return stack.hasTag();
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13f * count(stack) / HOLDS);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0xE8B848;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        kept(stack).forEach(s -> tooltip.add(Component.literal(s.getCount() + " × ").append(s.getHoverName()).withStyle(ChatFormatting.GOLD)));
        tooltip.add(Component.translatable("tooltip.noirm.weapon_scroll").withStyle(ChatFormatting.GRAY));
    }
}
