package com.noirm.weapon;

import com.noirm.Noirm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.List;

/**
 * The seven blades of the Seven Swordsmen of the Mist (canon; docs/WAVE_UNIQUE.md). Only their swordsmen carry them,
 * and you take one by beating its swordsman (or finding a fallen one's blade in a ruin). Damage = 4 + the number here
 * (the legendary tier adds 3, swords 1); speed is swings/s − 4.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class MistBlades {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, Noirm.MOD_ID);
    public static final List<RegistryObject<MistBladeItem>> ALL = new ArrayList<>();

    /** 11 damage, 0.8 swings/s, +0.75 reach. */
    public static final RegistryObject<MistBladeItem> KUBIKIRIBOCHO = blade("kubikiribocho", 7, -3.2f, Moveset.GREATSWORD, 0.75, MistBladeItem.Power.BLOOD_MEND);
    /** 10 damage, 1 swing/s, +0.5 reach. */
    public static final RegistryObject<MistBladeItem> SAMEHADA = blade("samehada", 6, -3.0f, Moveset.SHARK, 0.5, MistBladeItem.Power.DEVOUR);
    /** 7 damage, 1.9 swings/s. */
    public static final RegistryObject<MistBladeItem> KIBA = blade("kiba", 3, -2.1f, Moveset.SWORD, 0, MistBladeItem.Power.TWIN_THUNDER);
    /** 7 damage, 2 swings/s, +1.5 reach. */
    public static final RegistryObject<MistBladeItem> NUIBARI = blade("nuibari", 3, -2.0f, Moveset.SPEAR, 1.5, MistBladeItem.Power.NEEDLE);
    /** 11 damage, 0.7 swings/s. */
    public static final RegistryObject<MistBladeItem> KABUTOWARI = blade("kabutowari", 7, -3.3f, Moveset.HAMMER, 0.25, MistBladeItem.Power.SPLIT);
    /** 9 damage, 1 swing/s, +0.5 reach. */
    public static final RegistryObject<MistBladeItem> SHIBUKI = blade("shibuki", 5, -3.0f, Moveset.GREATSWORD, 0.5, MistBladeItem.Power.BLAST);
    /** 9 damage, 1.2 swings/s, +0.5 reach. */
    public static final RegistryObject<MistBladeItem> HIRAMEKAREI = blade("hiramekarei", 5, -2.8f, Moveset.GREATSWORD, 0.5, MistBladeItem.Power.STORE);

    /** The other great weapons (0.65.0): lightning in a hilt, a sword nobody has seen, and four of the Sage's five tools. */
    public static final List<RegistryObject<MistBladeItem>> LEGENDS = new ArrayList<>();
    public static final RegistryObject<MistBladeItem> RAIJIN_SWORD = legend("raijin_sword", 4, -2.0f, Moveset.SWORD, 0.25, MistBladeItem.Power.RAIJIN);
    public static final RegistryObject<MistBladeItem> TOTSUKA = legend("totsuka", 6, -2.4f, Moveset.KATANA, 2.0, MistBladeItem.Power.TOTSUKA);
    public static final RegistryObject<MistBladeItem> SEVEN_STAR_SWORD = legend("seven_star_sword", 5, -2.3f, Moveset.SWORD, 0.25, MistBladeItem.Power.SEVEN_STAR);
    public static final RegistryObject<MistBladeItem> BANANA_FAN = legend("banana_fan", 2, -2.6f, Moveset.FAN, 0.25, MistBladeItem.Power.BANANA_FAN);
    public static final RegistryObject<MistBladeItem> GOLDEN_ROPE = legend("golden_rope", 1, -2.4f, Moveset.CHAIN, 1.5, MistBladeItem.Power.GOLDEN_ROPE);
    public static final RegistryObject<MistBladeItem> CRIMSON_GOURD = legend("crimson_gourd", 3, -3.0f, Moveset.HAMMER, 0, MistBladeItem.Power.GOURD);

    private MistBlades() {}

    private static RegistryObject<MistBladeItem> legend(String id, int damage, float speed, Moveset moveset, double reach, MistBladeItem.Power power) {
        RegistryObject<MistBladeItem> item = ITEMS.register(id, () -> new MistBladeItem(damage, speed, moveset, reach, power));
        LEGENDS.add(item);
        return item;
    }

    /** All thirteen. */
    public static java.util.stream.Stream<RegistryObject<MistBladeItem>> great() {
        return java.util.stream.Stream.concat(ALL.stream(), LEGENDS.stream());
    }

    private static RegistryObject<MistBladeItem> blade(String id, int damage, float speed, Moveset moveset, double reach, MistBladeItem.Power power) {
        RegistryObject<MistBladeItem> item = ITEMS.register(id, () -> new MistBladeItem(damage, speed, moveset, reach, power));
        ALL.add(item);
        return item;
    }

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
    }

    /** The blade with this id ({@code noirm:samehada}), or null. */
    public static MistBladeItem byId(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        return rl == null ? null : great().filter(r -> r.getId().equals(rl)).map(RegistryObject::get).findFirst().orElse(null);
    }

    /** All of it: Kiba is two swords, everything else is one. */
    public static java.util.List<ItemStack> whole(MistBladeItem blade) {
        ItemStack one = new ItemStack(blade);
        return blade.power() == MistBladeItem.Power.TWIN_THUNDER ? java.util.List.of(one, one.copy()) : java.util.List.of(one);
    }

    /** {@code to} gets it, whole. */
    public static void give(net.minecraft.world.entity.player.Player to, MistBladeItem blade) {
        for (ItemStack stack : whole(blade)) {
            if (!to.addItem(stack)) {
                to.drop(stack, false);
            }
        }
    }

    /** {@code who} carries it from now on: the second sword of a pair goes to the other hand. */
    public static void arm(net.minecraft.world.entity.Mob who, MistBladeItem blade) {
        java.util.List<ItemStack> all = whole(blade);
        who.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, all.get(0));
        who.setDropChance(net.minecraft.world.entity.EquipmentSlot.MAINHAND, 0f);
        if (all.size() > 1) {
            who.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, all.get(1));
            who.setDropChance(net.minecraft.world.entity.EquipmentSlot.OFFHAND, 0f);
        }
    }

    @SubscribeEvent
    public static void addMistBladesToTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.COMBAT) {
            great().forEach(item -> event.accept(item.get()));
        }
    }
}
