package com.noirm.registry;

import com.noirm.Noirm;
import com.noirm.entity.ShadowClone;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.TailedBeast;
import com.noirm.entity.TrainingDummy;
import com.noirm.jutsu.JutsuProjectile;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Every entity NOIRM adds. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class NoirmEntities {
    private static final DeferredRegister<EntityType<?>> ENTITY_TYPES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, Noirm.MOD_ID);

    public static final RegistryObject<EntityType<SparringNinja>> SPARRING_NINJA = ENTITY_TYPES.register("sparring_ninja",
            () -> EntityType.Builder.of(SparringNinja::new, MobCategory.MISC)
                    .sized(0.6f, 1.8f)
                    .clientTrackingRange(10)
                    .build(Noirm.id("sparring_ninja").toString()));

    public static final RegistryObject<EntityType<JutsuProjectile>> JUTSU_PROJECTILE = ENTITY_TYPES.register("jutsu_projectile",
            () -> EntityType.Builder.<JutsuProjectile>of(JutsuProjectile::new, MobCategory.MISC)
                    .sized(0.5f, 0.5f)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build(Noirm.id("jutsu_projectile").toString()));

    public static final RegistryObject<EntityType<TrainingDummy>> TRAINING_DUMMY = ENTITY_TYPES.register("training_dummy",
            () -> EntityType.Builder.of(TrainingDummy::new, MobCategory.MISC)
                    .sized(0.6f, 1.9f)
                    .clientTrackingRange(10)
                    .build(Noirm.id("training_dummy").toString()));

    /** A stone, a log, a bar with stone discs: something heavy to train with ({@code workout/LiftEntity}). */
    public static final RegistryObject<EntityType<com.noirm.workout.LiftEntity>> LIFT = ENTITY_TYPES.register("lift",
            () -> EntityType.Builder.<com.noirm.workout.LiftEntity>of(com.noirm.workout.LiftEntity::new, MobCategory.MISC)
                    .sized(0.6f, 0.6f)
                    .clientTrackingRange(8)
                    .updateInterval(2)
                    .build(Noirm.id("lift").toString()));

    /** Base size of a one-tailed beast; more tails scale it up (see {@link TailedBeast#scaleFor}). */
    public static final RegistryObject<EntityType<TailedBeast>> TAILED_BEAST = ENTITY_TYPES.register("tailed_beast",
            () -> EntityType.Builder.of(TailedBeast::new, MobCategory.MONSTER)
                    .sized(1.4f, 1.4f)
                    .clientTrackingRange(12)
                    .build(Noirm.id("tailed_beast").toString()));

    /** The crow that carries somebody's eye. */
    public static final RegistryObject<EntityType<com.noirm.entity.EyeCrow>> EYE_CROW = ENTITY_TYPES.register("eye_crow",
            () -> EntityType.Builder.<com.noirm.entity.EyeCrow>of(com.noirm.entity.EyeCrow::new, MobCategory.MISC)
                    .sized(0.5f, 0.55f)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .build(Noirm.id("eye_crow").toString()));

    public static final RegistryObject<EntityType<com.noirm.living.news.LetterHawk>> LETTER_HAWK = ENTITY_TYPES.register("letter_hawk",
            () -> EntityType.Builder.<com.noirm.living.news.LetterHawk>of(com.noirm.living.news.LetterHawk::new, MobCategory.MISC)
                    .sized(0.9f, 1.0f)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .noSave()
                    .build(Noirm.id("letter_hawk").toString()));

    public static final RegistryObject<EntityType<ShadowClone>> SHADOW_CLONE = ENTITY_TYPES.register("shadow_clone",
            () -> EntityType.Builder.<ShadowClone>of(ShadowClone::new, MobCategory.MISC)
                    .sized(0.6f, 1.8f)
                    .clientTrackingRange(10)
                    .build(Noirm.id("shadow_clone").toString()));

    /** A master who tests and teaches (Might Guy…); which one comes from {@code data/noirm/masters/}. */
    public static final RegistryObject<EntityType<com.noirm.entity.MasterNinja>> MASTER = ENTITY_TYPES.register("master",
            () -> EntityType.Builder.<com.noirm.entity.MasterNinja>of(com.noirm.entity.MasterNinja::new, MobCategory.MISC)
                    .sized(0.6f, 1.8f)
                    .clientTrackingRange(10)
                    .build(Noirm.id("master").toString()));

    /** A shopkeeper in a ninja village (see {@code com.noirm.world.village}). */
    /**
     * A toad of Mount Myōboku: the rare wild ones, the elders, and every summoned toad (wave "Jiraiya",
     * {@link com.noirm.summon.Toad}); the size here is the wild one's, each kind scales it.
     */
    public static final RegistryObject<EntityType<com.noirm.summon.Toad>> MYOBOKU_TOAD = ENTITY_TYPES.register("myoboku_toad",
            () -> EntityType.Builder.<com.noirm.summon.Toad>of(com.noirm.summon.Toad::new, MobCategory.CREATURE)
                    .sized(0.8f, 0.8f).clientTrackingRange(10).build(Noirm.id("myoboku_toad").toString()));
    /** Orochimaru's snakes (wave "Orochimaru"; one type for every kind, {@link com.noirm.orochimaru.Snake}). */
    public static final RegistryObject<EntityType<com.noirm.orochimaru.Snake>> SNAKE = ENTITY_TYPES.register("snake",
            () -> EntityType.Builder.<com.noirm.orochimaru.Snake>of(com.noirm.orochimaru.Snake::new, MobCategory.CREATURE)
                    .sized(0.8f, 0.5f).clientTrackingRange(10).build(Noirm.id("snake").toString()));

    public static final RegistryObject<EntityType<com.noirm.entity.VillageMerchant>> VILLAGE_MERCHANT = ENTITY_TYPES.register("village_merchant",
            () -> EntityType.Builder.of(com.noirm.entity.VillageMerchant::new, MobCategory.MISC)
                    .sized(0.6f, 1.8f)
                    .clientTrackingRange(10)
                    .build(Noirm.id("village_merchant").toString()));

    /** An invisible seat a villager sits on (a bench, a stool, a step). */
    public static final RegistryObject<EntityType<com.noirm.entity.SeatEntity>> SEAT = ENTITY_TYPES.register("seat",
            () -> EntityType.Builder.<com.noirm.entity.SeatEntity>of(com.noirm.entity.SeatEntity::new, MobCategory.MISC)
                    .sized(0.2f, 0.2f)
                    .noSummon()
                    .clientTrackingRange(8)
                    .build(Noirm.id("seat").toString()));

    /** A severed arm, leg or head (gore): a short-lived ragdoll, never saved, seen within 32 blocks. */
    public static final RegistryObject<EntityType<com.noirm.gore.SeveredLimb>> SEVERED_LIMB = ENTITY_TYPES.register("severed_limb",
            () -> EntityType.Builder.<com.noirm.gore.SeveredLimb>of(com.noirm.gore.SeveredLimb::new, MobCategory.MISC)
                    .sized(0.3f, 0.3f)
                    .noSummon()
                    .noSave()
                    .fireImmune()
                    .clientTrackingRange(2)
                    .updateInterval(2)
                    .setShouldReceiveVelocityUpdates(true)
                    .build(Noirm.id("severed_limb").toString()));

    /** A restless spirit the Stone Hermit's test sends at a meditating student (senjutsu). Never saved. */
    public static final RegistryObject<EntityType<com.noirm.senjutsu.NatureSpirit>> NATURE_SPIRIT = ENTITY_TYPES.register("nature_spirit",
            () -> EntityType.Builder.<com.noirm.senjutsu.NatureSpirit>of(com.noirm.senjutsu.NatureSpirit::new, MobCategory.MONSTER)
                    .sized(0.4f, 0.8f)
                    .noSave()
                    .fireImmune()
                    .clientTrackingRange(8)
                    .build(Noirm.id("nature_spirit").toString()));

    /** Wood Release: a wood clone (a shadow clone of grown wood). */
    public static final RegistryObject<EntityType<com.noirm.entity.WoodClone>> WOOD_CLONE = ENTITY_TYPES.register("wood_clone",
            () -> EntityType.Builder.<com.noirm.entity.WoodClone>of(com.noirm.entity.WoodClone::new, MobCategory.MISC)
                    .sized(0.6f, 1.8f)
                    .clientTrackingRange(10)
                    .build(Noirm.id("wood_clone").toString()));

    /** Wood Release: the Wood Dragon (a model drawn along a path; the entity itself never moves). Never saved. */
    public static final RegistryObject<EntityType<com.noirm.jutsu.WoodDragon>> WOOD_DRAGON = ENTITY_TYPES.register("wood_dragon",
            () -> EntityType.Builder.<com.noirm.jutsu.WoodDragon>of(com.noirm.jutsu.WoodDragon::new, MobCategory.MISC)
                    .sized(1f, 1f)
                    .noSummon()
                    .noSave()
                    .fireImmune()
                    .clientTrackingRange(10)
                    .updateInterval(20)
                    .build(Noirm.id("wood_dragon").toString()));

    /** Wood Release: the Thousand-Arm Colossus (one model entity, never blocks). Never saved. */
    public static final RegistryObject<EntityType<com.noirm.jutsu.WoodColossus>> WOOD_COLOSSUS = ENTITY_TYPES.register("wood_colossus",
            () -> EntityType.Builder.<com.noirm.jutsu.WoodColossus>of(com.noirm.jutsu.WoodColossus::new, MobCategory.MISC)
                    .sized(2f, 2f)
                    .noSummon()
                    .noSave()
                    .fireImmune()
                    .clientTrackingRange(16)
                    .updateInterval(20)
                    .build(Noirm.id("wood_colossus").toString()));

    private NoirmEntities() {}

    public static void register(IEventBus modBus) {
        ENTITY_TYPES.register(modBus);
    }

    @SubscribeEvent
    public static void attributes(EntityAttributeCreationEvent event) {
        event.put(SPARRING_NINJA.get(), SparringNinja.createAttributes().build());
        event.put(EYE_CROW.get(), com.noirm.entity.EyeCrow.createAttributes().build());
        event.put(LETTER_HAWK.get(), com.noirm.living.news.LetterHawk.createAttributes().build());
        event.put(SHADOW_CLONE.get(), SparringNinja.createAttributes().build());
        event.put(WOOD_CLONE.get(), SparringNinja.createAttributes().build());
        event.put(MASTER.get(), SparringNinja.createAttributes().build());
        event.put(TRAINING_DUMMY.get(), TrainingDummy.createAttributes().build());
        event.put(TAILED_BEAST.get(), TailedBeast.createAttributes().build());
        event.put(VILLAGE_MERCHANT.get(), com.noirm.entity.VillageMerchant.createAttributes().build());
        event.put(MYOBOKU_TOAD.get(), com.noirm.summon.Toad.createAttributes().build());
        event.put(com.noirm.rinnegan.RinneThings.BEAST.get(), com.noirm.rinnegan.RinneBeast.createAttributes().build());
        event.put(SNAKE.get(), com.noirm.orochimaru.Snake.createAttributes().build());
        event.put(NATURE_SPIRIT.get(), com.noirm.senjutsu.NatureSpirit.createAttributes().build());
    }

    /** Where natural spawns may put our mobs (the Myōboku toad: on grass, like any animal). */
    @SubscribeEvent
    public static void spawnPlacements(net.minecraftforge.event.entity.SpawnPlacementRegisterEvent event) {
        event.register(MYOBOKU_TOAD.get(), net.minecraft.world.entity.SpawnPlacements.Type.ON_GROUND,
                net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                net.minecraft.world.entity.animal.Animal::checkAnimalSpawnRules, net.minecraftforge.event.entity.SpawnPlacementRegisterEvent.Operation.REPLACE);
    }
}
