package com.noirm.weapon;

import com.noirm.Noirm;
import com.noirm.clan.Nature;
import com.noirm.combat.CombatSystem;
import com.noirm.player.ShinobiCapability;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.ink.Ink;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Locale;

/**
 * What a weapon carries besides its steel: a coating (a dozen hits of it), a fresh edge off the whetstone, and the chakra its owner has slowly
 * poured into it (hold the key for it).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class WeaponCare {
    public enum Coat {
        NUMBING(0x7FD8C8), WEAKENING(0xB070E0), FIRE(0xFF8A30);

        public final int colour;

        Coat(int colour) {
            this.colour = colour;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final int COAT_HITS = 12, EDGE_HITS = 80;
    public static final float EDGE = 1.12f, STONE_MENDS = 0.3f;
    /** A blade full of its owner's chakra hits this much harder; filling it takes about six seconds, and it fades in a minute and a half. */
    public static final float POURED = 1.6f, POUR_TICK = 1 / 120f, POUR_CHAKRA = 0.45f, FADES = 1 / 90f;
    private static final String COAT = "NoirmCoat", COAT_LEFT = "NoirmCoatLeft", EDGE_LEFT = "NoirmEdge", POUR = "NoirmPour";

    private WeaponCare() {}

    /** Something with an edge or a weight to it (not a kunai to throw away). */
    public static boolean isWeapon(ItemStack stack) {
        return !stack.isEmpty() && stack.getMaxStackSize() == 1 && WeaponMoves.movesetFor(stack) != null;
    }

    public static Coat coat(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag == null || tag.getInt(COAT_LEFT) <= 0 ? null : Coat.values()[Mth.clamp(tag.getInt(COAT), 0, 2)];
    }

    public static void coat(ItemStack stack, Coat coat) {
        stack.getOrCreateTag().putInt(COAT, coat.ordinal());
        stack.getOrCreateTag().putInt(COAT_LEFT, COAT_HITS);
    }

    public static float poured(ItemStack stack) {
        return stack.getTag() == null ? 0f : stack.getTag().getFloat(POUR);
    }

    static void pour(ItemStack stack, float amount) {
        if (amount <= 0.001f) {
            if (stack.getTag() != null) {
                stack.getTag().remove(POUR);
                stack.getTag().remove("NoirmPourColour");
                stack.getTag().remove("NoirmPourNature");
                if (stack.getTag().isEmpty()) {
                    stack.setTag(null);
                }
            }
            return;
        }
        stack.getOrCreateTag().putFloat(POUR, Math.min(1f, amount));
    }

    @SubscribeEvent
    public static void cut(LivingHurtEvent event) {
        if (!(event.getSource().getEntity() instanceof LivingEntity attacker) || event.getSource().getDirectEntity() != attacker || attacker.level().isClientSide()) {
            return;
        }
        ItemStack weapon = attacker.getMainHandItem();
        CompoundTag tag = weapon.getTag();
        if (tag == null || !isWeapon(weapon)) {
            return;
        }
        LivingEntity target = event.getEntity();
        float more = Smithing.damage(weapon);
        if (tag.getInt(EDGE_LEFT) > 0) {
            tag.putInt(EDGE_LEFT, tag.getInt(EDGE_LEFT) - 1);
            more *= EDGE;
        }
        float poured = poured(weapon);
        if (poured > 0) {
            more *= 1 + (POURED - 1) * poured;
            nature(attacker, target, poured);
            pour(weapon, poured - 0.02f);
        }
        event.setAmount(event.getAmount() * more);
        Coat coat = coat(weapon);
        if (coat != null) {
            tag.putInt(COAT_LEFT, tag.getInt(COAT_LEFT) - 1);
            switch (coat) {
                case NUMBING -> {
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1, false, false), attacker);
                    target.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 60, 1, false, false), attacker);
                }
                case WEAKENING -> {
                    target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 0, false, false), attacker);
                    if (target instanceof ServerPlayer p) {
                        ShinobiCapability.get(p).ifPresent(d -> d.tryConsumeChakra(Math.min(4f, d.getUsableChakra())));
                    }
                }
                case FIRE -> target.setSecondsOnFire(4);
            }
        }
    }

    /** What the chakra in the blade does on top, by its owner's nature. */
    private static void nature(LivingEntity attacker, LivingEntity target, float poured) {
        ServerLevel level = (ServerLevel) attacker.level();
        Vec3 chest = target.position().add(0, target.getBbHeight() * 0.6, 0);
        Nature nature = pouredNature(attacker.getMainHandItem());
        if (nature == Nature.FIRE) {
            target.setSecondsOnFire(1 + Math.round(3 * poured));
        } else if (nature == Nature.LIGHTNING && poured > 0.5f) {
            CombatSystem.stun(target, 5);
        } else if (nature == Nature.EARTH) {
            CombatSystem.addPostureDamage(target, 6f * poured);
        } else if (nature == Nature.WATER) {
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 0, false, false), attacker);
        }
        struck(level, nature, chest, target.position().subtract(attacker.position()), 0.5f + 0.5f * poured);
    }

    /** The nature in a blade where it cuts: a stroke of it through the air and what flies off. */
    static void struck(ServerLevel level, Nature nature, Vec3 at, Vec3 way, float much) {
        if (nature == null) {
            return;
        }
        InkLook look = InkLook.of(nature);
        Vec3 flat = new Vec3(way.x, 0, way.z).normalize(), side = new Vec3(-flat.z, 0, flat.x).scale(level.random.nextBoolean() ? 1 : -1);
        double lift = level.random.nextDouble() * 1.2 - 0.6;
        Vec3 from = at.add(side.scale(1.1)).add(0, lift, 0), to = at.subtract(side.scale(1.1)).add(0, -lift, 0);
        switch (nature) {
            case LIGHTNING -> {
                Ink.of(InkKind.BOLT, look).at(from).to(to).size(0.05f * much).wide(0.5f).life(7).seed(level.random.nextInt(90)).send(level);
                Ink.of(InkKind.ARCS, look).at(at).size(0.7f * much).life(10).send(level);
            }
            case EARTH -> Ink.of(InkKind.STONES, look).at(at).size(0.9f * much).life(14).send(level);
            case WATER -> Ink.of(InkKind.SPLASH, look).at(at).size(0.8f * much).life(12).send(level);
            case FIRE -> {
                Ink.of(InkKind.CUT, look).at(from).to(to).size(0.22f * much).life(6).send(level);
                Ink.of(InkKind.BLAST, look).at(at).size(0.55f * much).life(12).send(level);
            }
            default -> Ink.of(InkKind.CUT, look).at(from.add(side.scale(0.4))).to(to.subtract(side.scale(0.4))).size(0.14f * much).life(6).send(level);
        }
    }

    private static final java.util.Map<LivingEntity, Nature> LAST = com.noirm.data.BodyMaps.weak();

    /** What somebody cast last is what runs into their blade next (if it is one of their own five). */
    public static void cast(LivingEntity one, Nature nature) {
        if (nature == Nature.WIND || nature == Nature.FIRE || nature == Nature.LIGHTNING || nature == Nature.WATER || nature == Nature.EARTH) {
            LAST.put(one, nature);
        }
    }

    /** What is in this blade now, or null. */
    public static Nature pouredNature(ItemStack stack) {
        String name = stack.getTag() == null ? "" : stack.getTag().getString("NoirmPourNature");
        for (Nature n : Nature.values()) {
            if (n.name().equals(name)) {
                return n;
            }
        }
        return null;
    }

    public static Nature natureOf(LivingEntity one) {
        Nature last = LAST.get(one);
        if (last != null && BladeEvents.hasNature(one, last)) {
            return last;
        }
        for (Nature n : new Nature[] {Nature.LIGHTNING, Nature.FIRE, Nature.WIND, Nature.WATER, Nature.EARTH}) {
            if (BladeEvents.hasNature(one, n)) {
                return n;
            }
        }
        return null;
    }

    public static int colour(LivingEntity one) {
        return colour(natureOf(one));
    }

    public static int colour(Nature n) {
        return n == null ? 0x7FD0FF : switch (n) {
            case FIRE -> 0xFF8A3A;
            case LIGHTNING -> 0xB8E4FF;
            case WIND -> 0xCFF5DC;
            case WATER -> 0x4FA8FF;
            case EARTH -> 0xD8A860;
            default -> 0x7FD0FF;
        };
    }

    private static void fill(ItemStack weapon, Nature nature) {
        weapon.getOrCreateTag().putInt("NoirmPourColour", colour(nature));
        if (nature == null) {
            weapon.getTag().remove("NoirmPourNature");
        } else {
            weapon.getTag().putString("NoirmPourNature", nature.name());
        }
    }

    /** A strong ninja lets their own nature into the weapon they fight with. */
    public static void imbue(LivingEntity one, float much) {
        ItemStack weapon = one.getMainHandItem();
        Nature nature = natureOf(one);
        if (nature != null && isWeapon(weapon)) {
            fill(weapon, nature);
            pour(weapon, Math.max(poured(weapon), much));
        }
    }

    /** The key held, a weapon in hand: it goes into the steel instead of into you. True: this tick was the blade's. */
    public static boolean pouring(ServerPlayer player, boolean charging) {
        ItemStack weapon = player.getMainHandItem();
        if (!charging || !isWeapon(weapon)) {
            return false;
        }
        float now = poured(weapon);
        if (now >= 1f) {
            return true;
        }
        float cost = POUR_CHAKRA;
        if (!player.getAbilities().instabuild && !ShinobiCapability.get(player).map(d -> d.tryConsumeChakra(cost)).orElse(false)) {
            return true;
        }
        Nature nature = now > 0 && pouredNature(weapon) != null && weapon.getTag().getInt("NoirmPourColour") != 0 && now > 0.3f ? pouredNature(weapon) : natureOf(player);
        fill(weapon, nature);
        pour(weapon, now + POUR_TICK * (weapon.is(WardrobeArms.CHAKRA_METAL_MADE) ? 2f : 1f));
        ServerLevel level = player.serverLevel();
        if (now < 1f && poured(weapon) >= 1f) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), NoirmSounds.WEAPON_DRAW.get(), player.getSoundSource(), 0.7f, 1.7f);
        }
        return true;
    }

    @SubscribeEvent
    public static void fades(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide() || event.player.tickCount % 20 != 0) {
            return;
        }
        for (ItemStack stack : event.player.getInventory().items) {
            float p = poured(stack);
            if (p > 0) {
                pour(stack, p - FADES);
            }
        }
    }

    @SubscribeEvent
    public static void tooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (stack.getTag() == null || !isWeapon(stack)) {
            return;
        }
        List<Component> lines = event.getToolTip();
        int at = Math.min(1, lines.size());
        Smithing.tooltip(stack, lines, at);
        Coat coat = coat(stack);
        if (coat != null) {
            lines.add(Component.translatable("tooltip.noirm.coat." + coat.key(), stack.getTag().getInt(COAT_LEFT)).withStyle(s -> s.withColor(coat.colour)));
        }
        if (stack.getTag().getInt(EDGE_LEFT) > 0) {
            lines.add(Component.translatable("tooltip.noirm.edge", stack.getTag().getInt(EDGE_LEFT)).withStyle(ChatFormatting.WHITE));
        }
        if (poured(stack) > 0) {
            lines.add(Component.translatable("tooltip.noirm.poured", Math.round(poured(stack) * 100)).withStyle(ChatFormatting.AQUA));
        }
    }

    /** A little pot of something for the blade in the other hand. */
    public static class CoatingItem extends Item {
        private final Coat coat;

        public CoatingItem(Coat coat) {
            super(new Properties().stacksTo(16));
            this.coat = coat;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack pot = player.getItemInHand(hand);
            ItemStack weapon = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
            if (!isWeapon(weapon)) {
                player.displayClientMessage(Component.translatable("message.noirm.care.other_hand").withStyle(ChatFormatting.GRAY), true);
                return InteractionResultHolder.fail(pot);
            }
            if (!level.isClientSide()) {
                coat(weapon, coat);
                level.playSound(null, player.getX(), player.getY(), player.getZ(), net.minecraft.sounds.SoundEvents.HONEY_BLOCK_SLIDE, player.getSoundSource(), 0.6f, 1.4f);
                if (!player.getAbilities().instabuild) {
                    pot.shrink(1);
                }
                player.getCooldowns().addCooldown(this, 20);
            }
            return InteractionResultHolder.sidedSuccess(pot, level.isClientSide());
        }

        @Override
        public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("tooltip.noirm.coating." + coat.key()).withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.translatable("tooltip.noirm.coating").withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    /** A stone for the blade in the other hand: a fresh edge, and a third of what it has worn off. */
    public static class WhetstoneItem extends Item {
        public WhetstoneItem() {
            super(new Properties().durability(24));
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack stone = player.getItemInHand(hand);
            ItemStack weapon = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
            if (!isWeapon(weapon)) {
                player.displayClientMessage(Component.translatable("message.noirm.care.other_hand").withStyle(ChatFormatting.GRAY), true);
                return InteractionResultHolder.fail(stone);
            }
            if (!level.isClientSide()) {
                weapon.getOrCreateTag().putInt(EDGE_LEFT, EDGE_HITS);
                weapon.setDamageValue(Math.max(0, weapon.getDamageValue() - Math.round(weapon.getMaxDamage() * STONE_MENDS)));
                stone.hurtAndBreak(1, player, p -> p.broadcastBreakEvent(hand));
                level.playSound(null, player.getX(), player.getY(), player.getZ(), net.minecraft.sounds.SoundEvents.GRINDSTONE_USE, player.getSoundSource(), 0.5f, 1.5f);
                player.getCooldowns().addCooldown(this, 30);
            }
            return InteractionResultHolder.sidedSuccess(stone, level.isClientSide());
        }

        @Override
        public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("tooltip.noirm.whetstone").withStyle(ChatFormatting.GRAY));
        }
    }
}
