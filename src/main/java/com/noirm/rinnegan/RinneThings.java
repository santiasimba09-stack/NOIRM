package com.noirm.rinnegan;

import com.noirm.Noirm;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** What the Rinnegan adds to the game's lists. */
public final class RinneThings {
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, Noirm.MOD_ID);

    public static final RegistryObject<EntityType<LittleMoon>> LITTLE_MOON = ENTITIES.register("little_moon",
            () -> EntityType.Builder.<LittleMoon>of(LittleMoon::new, MobCategory.MISC).sized(1f, 1f).clientTrackingRange(20).updateInterval(20).fireImmune()
                    .build(Noirm.id("little_moon").toString()));

    public static final RegistryObject<EntityType<RinneDoor>> DOOR = ENTITIES.register("rinne_door",
            () -> EntityType.Builder.<RinneDoor>of(RinneDoor::new, MobCategory.MISC).sized(2.7f, 3.8f).clientTrackingRange(8).updateInterval(20).fireImmune()
                    .build(Noirm.id("rinne_door").toString()));

    /** The eight animals of the wheel ({@link BeastKind}): one type, eight bodies. */
    public static final RegistryObject<EntityType<RinneBeast>> BEAST = ENTITIES.register("rinne_beast",
            () -> EntityType.Builder.<RinneBeast>of(RinneBeast::new, MobCategory.MISC).sized(2f, 2.5f).clientTrackingRange(10).updateInterval(2).fireImmune()
                    .build(Noirm.id("rinne_beast").toString()));

    /** The judge of the dead ({@link RinneBell}): as wide and as high as whoever it comes down over needs. */
    public static final RegistryObject<EntityType<RinneBell>> BELL = ENTITIES.register("rinne_bell",
            () -> EntityType.Builder.<RinneBell>of(RinneBell::new, MobCategory.MISC).sized(4.8f, 6.6f).clientTrackingRange(12).updateInterval(2).fireImmune()
                    .build(Noirm.id("rinne_bell").toString()));

    /** A black rod out of a palm ({@link RinneRod}). */
    public static final RegistryObject<EntityType<RinneRod>> ROD = ENTITIES.register("rinne_rod",
            () -> EntityType.Builder.<RinneRod>of(RinneRod::new, MobCategory.MISC).sized(0.25f, 0.25f).clientTrackingRange(8).updateInterval(1).fireImmune()
                    .build(Noirm.id("rinne_rod").toString()));

    /** Utsuro, the Hollow ({@link RinneHusk}). */
    public static final RegistryObject<EntityType<RinneHusk>> HUSK = ENTITIES.register("rinne_husk",
            () -> EntityType.Builder.<RinneHusk>of(RinneHusk::new, MobCategory.MISC).sized(22f, 38f).clientTrackingRange(24).updateInterval(4).fireImmune()
                    .build(Noirm.id("rinne_husk").toString()));

    /** What it breathes out ({@link RinneBreath}). */
    public static final RegistryObject<EntityType<RinneBreath>> BREATH = ENTITIES.register("rinne_breath",
            () -> EntityType.Builder.<RinneBreath>of(RinneBreath::new, MobCategory.MISC).sized(3f, 3f).clientTrackingRange(16).updateInterval(1).fireImmune()
                    .build(Noirm.id("rinne_breath").toString()));

    /** A star called down ({@link RinneStar}). */
    public static final RegistryObject<EntityType<RinneStar>> STAR = ENTITIES.register("rinne_star",
            () -> EntityType.Builder.<RinneStar>of(RinneStar::new, MobCategory.MISC).sized(20f, 20f).clientTrackingRange(32).updateInterval(10).fireImmune()
                    .build(Noirm.id("rinne_star").toString()));

    /** What only the same rings see ({@link RinneShade}). */
    public static final RegistryObject<EntityType<RinneShade>> SHADE = ENTITIES.register("rinne_shade",
            () -> EntityType.Builder.<RinneShade>of(RinneShade::new, MobCategory.MISC).sized(0.6f, 1.9f).clientTrackingRange(8).updateInterval(1).fireImmune()
                    .build(Noirm.id("rinne_shade").toString()));

    private RinneThings() {}

    public static void register(IEventBus bus) {
        ENTITIES.register(bus);
    }
}
