package com.noirm.wear;

import com.noirm.Noirm;
import com.noirm.gear.GearItem;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The rules of wearing things (docs/WAVE_WARDROBE.md): what goes where, putting on, who sees it, and what it does for you. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Wearables {
    /** Clothes in the clothes places protect this share of what they would as armour. */
    public static final double CLOTHES_ARMOUR = 0.5;
    /** On a headband: where it is tied, and the ending of its garment there. */
    public static final String BAND = "NoirmBand";
    public static final String[] BAND_PLACES = {"", "_neck", "_arm", "_waist", "_tilt"};
    public static final EquipmentSlot[] ARMOUR = {EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD};
    /** What each player's clothes last did for them (server; per player object, which is remade on respawn). */
    private static final Map<UUID, Counted> COUNTED = new HashMap<>();

    private record Counted(int player, int revision, List<Attribute> on) {}

    private Wearables() {}

    // ------------------------------------------------------------ what goes where

    /** How an item looks when worn, or null if it is none of ours. */
    public static Wardrobe.Look look(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id.getNamespace().equals(Noirm.MOD_ID) ? Wardrobe.look(id.getPath()) : null;
    }

    /** The place an item belongs in, or null if it can't be worn. */
    public static WearSlot place(ItemStack stack) {
        if (stack.getItem() instanceof com.noirm.workout.Weights.WeightsItem) {
            return WearSlot.WEIGHTS;
        }
        Wardrobe.Look look = look(stack);
        if (look != null) {
            return look.slot();
        }
        if (stack.getItem() instanceof ArmorItem armour) {
            return armour(armour.getEquipmentSlot());
        }
        return Carry.place(stack);
    }

    /** May it hang in this place of ours? Weapons go on either hip, and most on the back too. */
    public static boolean fits(ItemStack stack, WearSlot slot) {
        return place(stack) == slot || Carry.fits(stack, slot);
    }

    public static WearSlot armour(EquipmentSlot slot) {
        return switch (slot) {
            case FEET -> WearSlot.ARMOR_FEET;
            case LEGS -> WearSlot.ARMOR_LEGS;
            case HEAD -> WearSlot.ARMOR_HEAD;
            default -> WearSlot.ARMOR_CHEST;
        };
    }

    /** The other way round: Minecraft's own slot for a place, or null if the place is ours. */
    public static EquipmentSlot vanilla(WearSlot place) {
        for (EquipmentSlot at : ARMOUR) {
            if (armour(at) == place) {
                return at;
            }
        }
        return null;
    }

    public static WardrobeData of(Player player) {
        return ShinobiCapability.get(player).map(d -> d.wear()).orElse(null);
    }

    /** Does somebody not want this piece of armour seen? */
    public static boolean hidden(LivingEntity entity, EquipmentSlot slot) {
        WardrobeData data = entity instanceof Player player ? of(player) : null;
        return data != null && data.hidden(armour(slot));
    }

    /** Has it another way to be worn: a headband's five places, a mask pushed aside? */
    public static boolean turns(ItemStack stack) {
        Wardrobe.Look look = look(stack);
        return look != null && !look.garments().isEmpty() && (look.garments().get(0).garment().id().startsWith("band_") || Wardrobe.garment(look.garments().get(0).garment().id() + "_aside") != null);
    }

    /** Wears it the next way. The words to tell the wearer. */
    public static net.minecraft.network.chat.Component turn(ItemStack stack) {
        if (look(stack).garments().get(0).garment().id().startsWith("band_")) {
            int at = (stack.getOrCreateTag().getInt(BAND) + 1) % BAND_PLACES.length;
            stack.getTag().putInt(BAND, at);
            return net.minecraft.network.chat.Component.translatable("wear.noirm.band." + (at == 0 ? "forehead" : BAND_PLACES[at].substring(1)));
        }
        boolean aside = !com.noirm.gear.MaskItem.isAside(stack);
        com.noirm.gear.MaskItem.setAside(stack, aside);
        return net.minecraft.network.chat.Component.translatable(aside ? "message.noirm.mask.aside" : "message.noirm.mask.face");
    }

    /** What a player wears in a place, armour too. */
    public static ItemStack worn(Player player, WearSlot slot) {
        if (vanilla(slot) != null) {
            return player.getItemBySlot(vanilla(slot));
        }
        WardrobeData data = of(player);
        return data == null ? ItemStack.EMPTY : data.get(slot);
    }

    /** Has it sleeves or legs that can be rolled up? */
    public static boolean rolls(ItemStack stack) {
        Wardrobe.Look look = look(stack);
        return look != null && !look.garments().isEmpty() && (look.garments().get(0).garment().sleeve() > Garment.SHORTEST || look.garments().get(0).garment().leg() > Garment.SHORTEST);
    }

    /** Rolls a worn thing's sleeves or legs to a length, or (below 0) wears it the next way. */
    public static void adjust(Player player, WearSlot slot, float length) {
        ItemStack stack = worn(player, slot);
        WardrobeData data = of(player);
        if (data == null || stack.isEmpty()) {
            return;
        }
        if (length < 0f) {
            if (!turns(stack)) {
                return;
            }
            turn(stack);
        } else if (rolls(stack)) {
            stack.getOrCreateTagElement(Worn.TAG).putFloat("L", Math.min(1f, length));
        }
        data.touch();
    }

    /** Does something somebody wears hide their face (and their name)? */
    public static boolean masked(LivingEntity entity) {
        for (ItemStack stack : all(entity)) {
            Wardrobe.Look look = look(stack);
            if (look != null && !com.noirm.gear.MaskItem.isAside(stack)) {
                for (Worn worn : look.garments()) {
                    if (worn.garment().hides().contains("face")) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Everything somebody wears, armour and clothes alike. */
    public static List<ItemStack> all(LivingEntity entity) {
        List<ItemStack> out = new ArrayList<>(8);
        for (EquipmentSlot slot : ARMOUR) {
            ItemStack stack = entity.getItemBySlot(slot);
            if (!stack.isEmpty()) {
                out.add(stack);
            }
        }
        if (entity instanceof Player player) {
            WardrobeData data = of(player);
            if (data != null) {
                for (WearSlot slot : WearSlot.OURS) {
                    if (slot != WearSlot.WEIGHTS && !data.get(slot).isEmpty() && Carry.way(data.get(slot)) == null) {
                        out.add(data.get(slot));
                    }
                }
            }
        }
        return out;
    }

    // ------------------------------------------------------------ putting on

    /** Used in the hand: it goes on, and what was there comes back into the hand. */
    public static InteractionResultHolder<ItemStack> putOn(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        WearSlot slot = place(held);
        WardrobeData data = of(player);
        if (slot == null || data == null) {
            return InteractionResultHolder.pass(held);
        }
        if (player.isShiftKeyDown() && turns(held)) {
            player.displayClientMessage(turn(held), true);
            return InteractionResultHolder.sidedSuccess(held, player.level().isClientSide());
        }
        EquipmentSlot armour = vanilla(slot);
        ItemStack before = armour != null ? player.getItemBySlot(armour) : data.get(slot);
        if (armour == null) {
            data.set(slot, held.copyWithCount(1));
        } else if (before.isEmpty() || !net.minecraft.world.item.enchantment.EnchantmentHelper.hasBindingCurse(before)) {
            player.setItemSlot(armour, held.copyWithCount(1));
        } else {
            return InteractionResultHolder.fail(held);
        }
        player.playSound(SoundEvents.ARMOR_EQUIP_LEATHER, 1f, 1.1f);
        return InteractionResultHolder.sidedSuccess(before.copy(), player.level().isClientSide());
    }

    /** Dresses a player in something (server side): in its place if that is free, else into the bag. True if it is on. */
    public static boolean wear(Player player, ItemStack stack) {
        WearSlot slot = place(stack);
        WardrobeData data = of(player);
        if (slot != null && slot.index() >= 0 && data != null && data.get(slot).isEmpty()) {
            data.set(slot, stack);
            return true;
        }
        if (slot != null && slot.kind == WearSlot.Kind.ARMOUR) {
            EquipmentSlot at = LivingEntity.getEquipmentSlotForItem(stack);
            if (player.getItemBySlot(at).isEmpty()) {
                player.setItemSlot(at, stack);
                return true;
            }
        }
        if (!player.addItem(stack)) {
            player.drop(stack, false);
        }
        return false;
    }

    // ------------------------------------------------------------ who sees it, what it does

    @SubscribeEvent
    public static void wardrobeTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        WardrobeData data = of(player);
        if (data == null) {
            return;
        }
        if (player.tickCount % 3 == 0 && data.hang(Carry.hang(player, data))) {
            data.touch();
        }
        Counted before = COUNTED.get(player.getUUID());
        if (before == null || before.player != System.identityHashCode(player) || before.revision != data.revision()) {
            if (before == null || before.player != System.identityHashCode(player)) {
                moveOldClothes(player, data);
            }
            List<Attribute> on = count(player, data, before == null ? List.of() : before.on);
            COUNTED.put(player.getUUID(), new Counted(System.identityHashCode(player), data.revision(), on));
            NoirmNetwork.sendToTrackingAndSelf(player, new WearPackets.Sync(player.getId(), data.sync()));
        }
    }

    /** Clothes put on before there were places for them sit in the armour slots: they move over. */
    private static void moveOldClothes(ServerPlayer player, WardrobeData data) {
        for (EquipmentSlot at : ARMOUR) {
            ItemStack stack = player.getItemBySlot(at);
            Wardrobe.Look look = look(stack);
            if (look != null && look.slot().index() >= 0 && data.get(look.slot()).isEmpty()) {
                player.setItemSlot(at, ItemStack.EMPTY);
                data.set(look.slot(), stack);
            }
        }
    }

    /** Adds up what the clothes give (a gear piece's own numbers, its armour halved) and puts it on the player. */
    private static List<Attribute> count(ServerPlayer player, WardrobeData data, List<Attribute> before) {
        Map<Attribute, double[]> sum = new HashMap<>();
        for (WearSlot slot : WearSlot.OURS) {
            ItemStack stack = data.get(slot);
            if (stack.getItem() instanceof SpecialPieces.PieceItem piece && piece.gives() != null) {
                Attribute attribute = net.minecraftforge.registries.ForgeRegistries.ATTRIBUTES.getValue(piece.gives().attribute());
                if (attribute != null) {
                    sum.computeIfAbsent(attribute, a -> new double[3])[piece.gives().how().toValue()] += piece.gives().amount();
                }
            }
            if (slot.kind == WearSlot.Kind.CARRIED || !(stack.getItem() instanceof GearItem gear)) {
                continue;
            }
            stack.getAttributeModifiers(gear.getEquipmentSlot()).forEach((attribute, m) -> {
                double k = attribute == Attributes.ARMOR || attribute == Attributes.ARMOR_TOUGHNESS || attribute == Attributes.KNOCKBACK_RESISTANCE ? CLOTHES_ARMOUR : 1;
                sum.computeIfAbsent(attribute, a -> new double[3])[m.getOperation().toValue()] += m.getAmount() * k;
            });
        }
        for (Attribute old : before) {
            put(player, old, null);
        }
        sum.forEach((attribute, v) -> put(player, attribute, v));
        return List.copyOf(sum.keySet());
    }

    private static void put(ServerPlayer player, Attribute attribute, double[] v) {
        AttributeInstance on = player.getAttribute(attribute);
        if (on == null) {
            return;
        }
        for (AttributeModifier.Operation op : AttributeModifier.Operation.values()) {
            UUID id = UUID.nameUUIDFromBytes(("noirm clothes " + attribute.getDescriptionId() + op.toValue()).getBytes(StandardCharsets.UTF_8));
            on.removeModifier(id);
            if (v != null && v[op.toValue()] != 0) {
                on.addTransientModifier(new AttributeModifier(id, "Clothes", v[op.toValue()], op));
            }
        }
    }

    @SubscribeEvent
    public static void wardrobeSeen(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof Player target) {
            WardrobeData data = of(target);
            if (data != null) {
                NoirmNetwork.sendToPlayer(viewer, new WearPackets.Sync(target.getId(), data.sync()));
            }
        }
    }

    /** The client makes a new body in a new dimension: tell it again. */
    @SubscribeEvent
    public static void wardrobeMoved(PlayerEvent.PlayerChangedDimensionEvent event) {
        COUNTED.computeIfPresent(event.getEntity().getUUID(), (id, c) -> new Counted(c.player, -1, c.on));
    }

    @SubscribeEvent
    public static void wardrobeLeft(PlayerEvent.PlayerLoggedOutEvent event) {
        COUNTED.remove(event.getEntity().getUUID());
    }
}
