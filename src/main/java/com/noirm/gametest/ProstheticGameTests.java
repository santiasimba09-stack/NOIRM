package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.clan.ClanData;
import com.noirm.clan.ClanSystem;
import com.noirm.dna.Births;
import com.noirm.dna.DnaData;
import com.noirm.dna.HashiramaCells;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.jutsu.JutsuData;
import com.noirm.master.MasterData;
import com.noirm.master.MasterDefinition;
import com.noirm.master.MasterPerks;
import com.noirm.player.ShinobiData;
import com.noirm.prosthetic.BodyTech;
import com.noirm.prosthetic.Kote;
import com.noirm.prosthetic.ModuleItem;
import com.noirm.prosthetic.ProstheticData;
import com.noirm.prosthetic.ProstheticData.Side;
import com.noirm.prosthetic.Prosthetics;
import com.noirm.prosthetic.ToolBench;
import com.noirm.traits.Perk;
import com.noirm.traits.Perks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** Prosthetic arms, the Kote and the tool bench (docs/WAVE_GENETICS.md G2 part 2). */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ProstheticGameTests {
    private static final String BATCH = "noirm_prosthetic";
    private static final ResourceLocation CANNON = Noirm.id("prosthetic/arm_cannon");
    private static final ResourceLocation FIREBALL = Noirm.id("katon/great_fireball");

    private ProstheticGameTests() {}

    /** Losing an arm throws it (a SeveredLimb, not a mob): remove them, or they lie there into later tests. */
    private static void clearLimbs(GameTestHelper helper) {
        net.minecraft.world.phys.AABB area = new net.minecraft.world.phys.AABB(helper.absolutePos(new BlockPos(1, 1, 1))).inflate(16);
        helper.getLevel().getEntitiesOfClass(com.noirm.gore.SeveredLimb.class, area, e -> true).forEach(e -> e.discard());
    }

    private static ServerPlayer player(GameTestHelper helper) {
        TestKit.floor(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        player.setGameMode(GameType.SURVIVAL);
        ShinobiData data = ProgressGameTests.data(player);
        ClanSystem.assign(player, data, ClanData.canon("nara").orElseThrow());
        data.dna().clear();
        data.dna().prosthetics().clear();
        data.dna().changed();
        data.talents().set(List.of());
        return player;
    }

    /** Lost arms and fitted ones survive a save, and the client gets them packed: a stump hides the arm, a prosthetic doesn't. */
    @GameTest(template = "empty", batch = BATCH)
    public static void armsAreSavedAndPackedForTheClient(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        ShinobiData d = ProgressGameTests.data(p);
        helper.assertTrue(Prosthetics.loseArm(p, d, Side.LEFT), "the left arm comes off");
        helper.assertFalse(Prosthetics.loseArm(p, d, Side.LEFT), "only once");
        helper.assertTrue(Prosthetics.loseArm(p, d, Side.RIGHT), "and the right");
        helper.assertTrue(Prosthetics.fit(p, d, Prosthetics.Kind.COMBAT, Side.RIGHT) == Prosthetics.Result.OK, "a combat arm on the right");
        helper.assertTrue(Prosthetics.install(p, d, Prosthetics.Module.CANNON, null) == Prosthetics.Result.OK, "a cannon in it");
        int packed = Prosthetics.packArms(d.dna().prosthetics());
        helper.assertTrue(Prosthetics.kindCode(packed, Side.RIGHT) == Prosthetics.Kind.COMBAT.code(), "the client sees the combat arm");
        helper.assertTrue(Prosthetics.kindCode(packed, Side.LEFT) == 0, "and nothing on the left");
        int stumps = Prosthetics.stumpParts(packed);
        helper.assertTrue(stumps == com.noirm.gore.SeveredLimb.Part.LEFT_ARM.bit(), "only the bare left arm is hidden: " + stumps);

        DnaData copy = new DnaData();
        copy.load(d.dna().save());
        ProstheticData c = copy.prosthetics();
        helper.assertTrue(c.lost(Side.LEFT) && c.lost(Side.RIGHT), "both losses saved");
        helper.assertTrue(c.arm(Side.RIGHT) != null && "combat".equals(c.arm(Side.RIGHT).kind), "the arm saved");
        helper.assertTrue(c.arm(Side.RIGHT).modules().contains("cannon"), "with its module");
        helper.assertTrue(c.arm(Side.LEFT) == null, "the stump stays a stump");
        clearLimbs(helper);
        helper.succeed();
    }

    /** A bare stump hits weaker and makes seals clumsy; a fitted arm is better than a real one. */
    @GameTest(template = "empty", batch = BATCH)
    public static void aStumpWeakensAndAFittedArmStrengthens(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        ShinobiData d = ProgressGameTests.data(p);
        float melee = Perks.get(d, Perk.MELEE_DAMAGE);
        float cost = Perks.get(d, Perk.JUTSU_COST);
        Prosthetics.loseArm(p, d, Side.RIGHT);
        helper.assertTrue(Perks.get(d, Perk.MELEE_DAMAGE) < melee - 0.1f, "a stump hits weaker");
        helper.assertTrue(Perks.get(d, Perk.JUTSU_COST) > cost + 0.1f, "and one-handed seals cost more");
        Prosthetics.fit(p, d, Prosthetics.Kind.SCIENTIFIC, null);
        helper.assertTrue(Perks.get(d, Perk.MELEE_DAMAGE) > melee + 0.2f, "Amado's arm hits harder than the real one did");
        helper.assertTrue(Math.abs(Perks.get(d, Perk.JUTSU_COST) - cost) < 0.01f, "and seals are two-handed again");
        helper.assertTrue(Prosthetics.fit(p, d, Prosthetics.Kind.VETERAN, null) == Prosthetics.Result.ALREADY_BETTER, "no downgrade");
        clearLimbs(helper);
        helper.succeed();
    }

    /** A module teaches its jutsu; a broken arm blocks it until repaired; taking the module out forgets it. */
    @GameTest(template = "empty", batch = BATCH)
    public static void modulesTeachTheirJutsuAndABrokenArmBlocksThem(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        ShinobiData d = ProgressGameTests.data(p);
        helper.assertTrue(Prosthetics.install(p, d, Prosthetics.Module.CANNON, null) == Prosthetics.Result.NO_ARM, "no arm, no module");
        Prosthetics.loseArm(p, d, Side.RIGHT);
        Prosthetics.fit(p, d, Prosthetics.Kind.VETERAN, null);
        helper.assertTrue(Prosthetics.install(p, d, Prosthetics.Module.CANNON, null) == Prosthetics.Result.OK, "the cannon goes in");
        helper.assertTrue(Prosthetics.install(p, d, Prosthetics.Module.BLADE, null) == Prosthetics.Result.NO_ROOM, "a veteran's arm has one slot");
        helper.assertTrue(d.jutsu().knows(CANNON), "the cannon's jutsu is known");
        var def = JutsuData.get(CANNON);
        helper.assertTrue(def != null, "prosthetic/arm_cannon loads");
        helper.assertTrue(JutsuCaster.checkRequirements(p, CANNON, def) == JutsuCaster.Result.OK, "usable with a whole arm");
        Prosthetics.wear(p, d, 1000f);
        helper.assertTrue(d.dna().prosthetics().arm(Side.RIGHT).broken(), "worn down to nothing: broken");
        helper.assertTrue(JutsuCaster.checkRequirements(p, CANNON, def) == JutsuCaster.Result.NEEDS_ARM, "a broken arm blocks it");
        helper.assertTrue(Perks.get(d, Perk.MELEE_DAMAGE) < 0f, "and counts as a stump");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BodyTech.SCIENTIFIC_PARTS.get(), 4));
        for (int i = 0; i < 4; i++) {
            p.getMainHandItem().use(helper.getLevel(), p, InteractionHand.MAIN_HAND);
        }
        helper.assertTrue(!d.dna().prosthetics().arm(Side.RIGHT).broken(), "four parts patch it up");
        helper.assertTrue(p.getMainHandItem().isEmpty(), "the parts are used");
        helper.assertTrue(JutsuCaster.checkRequirements(p, CANNON, def) == JutsuCaster.Result.OK, "usable again");
        helper.assertTrue(Prosthetics.uninstall(p, d, Prosthetics.Module.CANNON), "the cannon comes out");
        helper.assertFalse(d.jutsu().knows(CANNON), "and its jutsu with it");
        clearLimbs(helper);
        helper.succeed();
    }

    /** Using a module item installs it. */
    @GameTest(template = "empty", batch = BATCH)
    public static void aModuleItemInstallsItself(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        ShinobiData d = ProgressGameTests.data(p);
        Prosthetics.loseArm(p, d, Side.LEFT);
        Prosthetics.fit(p, d, Prosthetics.Kind.COMBAT, null);
        p.setItemInHand(InteractionHand.MAIN_HAND, ModuleItem.of(Prosthetics.Module.ABSORB));
        p.getMainHandItem().use(helper.getLevel(), p, InteractionHand.MAIN_HAND);
        helper.assertTrue(Prosthetics.carries(d.dna().prosthetics(), Prosthetics.Module.ABSORB, true), "the absorber is in");
        helper.assertTrue(p.getMainHandItem().isEmpty(), "the item is used up");
        clearLimbs(helper);
        helper.succeed();
    }

    /** Scientists fit arms as a service: the medic the veteran's, Amado the better ones; they need a lost arm and parts. */
    @GameTest(template = "empty", batch = BATCH)
    public static void scientistsFitArmsForPartsAndRyo(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        ShinobiData d = ProgressGameTests.data(p);
        MasterDefinition amado = MasterData.get(Noirm.id("amado"));
        MasterDefinition medic = MasterData.get(Noirm.id("medic_tsubaki"));
        helper.assertTrue(amado != null && medic != null, "both masters load");
        helper.assertTrue(MasterPerks.offers(medic, MasterPerks.FIT_VETERAN_ARM), "the medic fits veterans' arms");
        helper.assertTrue(MasterPerks.offers(amado, MasterPerks.FIT_COMBAT_ARM) && MasterPerks.offers(amado, MasterPerks.FIT_SCIENTIFIC_ARM)
                && MasterPerks.offers(amado, MasterPerks.REPAIR_PROSTHETIC), "Amado fits and repairs the better ones");
        MasterDefinition.Lesson fit = amado.lesson(MasterPerks.FIT_COMBAT_ARM).orElseThrow();
        helper.assertTrue(MasterPerks.known(fit), "a known service");
        helper.assertTrue(MasterPerks.serviceBlocker(p, d, fit) != null, "no lost arm: nothing to fit");
        Prosthetics.loseArm(p, d, Side.RIGHT);
        helper.assertTrue(MasterPerks.serviceBlocker(p, d, fit) != null, "no parts: can't build it");
        p.getInventory().add(new ItemStack(BodyTech.SCIENTIFIC_PARTS.get(), Prosthetics.Kind.COMBAT.parts));
        helper.assertTrue(MasterPerks.serviceBlocker(p, d, fit) == null, "a lost arm and the parts: he can");
        helper.assertTrue(MasterPerks.perform(p, d, amado, fit), "he fits it");
        helper.assertTrue(BodyTech.count(p, BodyTech.SCIENTIFIC_PARTS.get()) == 0, "the parts are spent");
        helper.assertTrue("combat".equals(d.dna().prosthetics().arm(Side.RIGHT).kind), "a combat arm now");
        clearLimbs(helper);
        helper.succeed();
    }

    /** Hashirama cells grow back an arm that has nothing fitted. */
    @GameTest(template = "empty", batch = BATCH)
    public static void hashiramaCellsGrowABareArmBack(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        ShinobiData d = ProgressGameTests.data(p);
        Prosthetics.loseArm(p, d, Side.LEFT);
        HashiramaCells.regrowOne(p);
        helper.assertFalse(d.dna().prosthetics().lost(Side.LEFT), "the arm grew back");
        Prosthetics.loseArm(p, d, Side.RIGHT);
        Prosthetics.fit(p, d, Prosthetics.Kind.VETERAN, null);
        HashiramaCells.regrowOne(p);
        helper.assertTrue(d.dna().prosthetics().lost(Side.RIGHT), "a fitted prosthetic is left alone");
        clearLimbs(helper);
        helper.succeed();
    }

    /** Amado's lab child: born without the right arm, his scientific arm with a blade in its place, his kill switch. */
    @GameTest(template = "empty", batch = BATCH)
    public static void amadosLabChildIsBornWithHisArm(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        ShinobiData d = ProgressGameTests.data(p);
        Births.apply(p, d, "amado_lab_child", 1f, false, RandomSource.create(3L));
        ProstheticData pr = d.dna().prosthetics();
        helper.assertTrue(pr.lost(Side.RIGHT) && pr.arm(Side.RIGHT) != null, "the right arm is his");
        helper.assertTrue("scientific".equals(pr.arm(Side.RIGHT).kind), "his best arm");
        helper.assertTrue(pr.arm(Side.RIGHT).modules().contains("blade"), "with a blade");
        helper.assertTrue(d.jutsu().knows(Noirm.id("prosthetic/arm_blade")), "the blade's jutsu is known");
        helper.assertTrue(d.dna().killSwitch() && "amado".equals(Births.maker(d.dna())), "and Amado keeps a kill switch");
        helper.succeed();
    }

    /** What a scroll can hold: open jutsu yes; clan arts, modes, modules and channelled jutsu no. */
    @GameTest(template = "empty", batch = BATCH)
    public static void onlyOpenJutsuFitInAScroll(GameTestHelper helper) {
        helper.assertTrue(Kote.recordable(FIREBALL), "the Great Fireball fits");
        helper.assertFalse(Kote.recordable(CANNON), "a prosthetic's module doesn't");
        helper.assertFalse(Kote.recordable(Noirm.id("engineered/limb_blade")), "nor an engineered body's limbs");
        int clan = 0, modes = 0;
        for (var e : JutsuData.all().entrySet()) {
            if (com.noirm.traits.ClanJutsu.isClanJutsu(e.getKey())) {
                helper.assertFalse(Kote.recordable(e.getKey()), "no clan jutsu: " + e.getKey());
                clan++;
            }
            if ("mode".equals(e.getValue().behavior())) {
                helper.assertFalse(Kote.recordable(e.getKey()), "no modes: " + e.getKey());
                modes++;
            }
            if (e.getValue().cast() == com.noirm.jutsu.CastType.CHANNEL) {
                helper.assertFalse(Kote.recordable(e.getKey()), "nothing channelled: " + e.getKey());
            }
        }
        helper.assertTrue(clan > 0 && modes > 0, "checked clan jutsu and modes");
        ResourceLocation shop = Kote.randomShopJutsu(RandomSource.create(1L));
        helper.assertTrue(shop != null && Kote.recordable(shop), "shops stock recordable jutsu: " + shop);
        helper.succeed();
    }

    /** A recorded scroll follows your mastery: new → crude, fully mastered → fine or a masterwork. Shops rarely sell masterworks. */
    @GameTest(template = "empty", batch = BATCH)
    public static void scrollsTierByMastery(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        ShinobiData d = ProgressGameTests.data(p);
        d.jutsu().learn(FIREBALL, false);
        helper.assertTrue(Kote.recordTier(d, FIREBALL, RandomSource.create(1L)) == Kote.Tier.CRUDE, "fresh: a crude scroll");
        d.jutsu().addXp(FIREBALL, 1_000_000);
        Kote.Tier best = Kote.recordTier(d, FIREBALL, RandomSource.create(1L));
        helper.assertTrue(best == Kote.Tier.FINE || best == Kote.Tier.MASTERWORK, "mastered: fine or better, got " + best);
        RandomSource r = RandomSource.create(9L);
        int master = 0, crude = 0;
        for (int i = 0; i < 2000; i++) {
            Kote.Tier t = Kote.rollTier(r, Kote.Tier.MASTERWORK);
            master += t == Kote.Tier.MASTERWORK ? 1 : 0;
            crude += t == Kote.Tier.CRUDE ? 1 : 0;
        }
        helper.assertTrue(master > 0 && master < 200 && crude > 600, "masterworks are rare, crude ones common: " + master + "/" + crude);
        for (int i = 1; i < Kote.Tier.values().length; i++) {
            helper.assertTrue(Kote.Tier.values()[i].power > Kote.Tier.values()[i - 1].power, "each tier is stronger");
        }
        helper.succeed();
    }

    /** At a tool bench: a Kote from iron and parts, a scroll from a jutsu you know. Away from it: nothing. */
    @GameTest(template = "empty", batch = BATCH)
    public static void theToolBenchMakesKotesAndScrolls(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        ShinobiData d = ProgressGameTests.data(p);
        helper.assertTrue(ToolBench.makeKote(p) == ToolBench.Result.NO_BENCH, "no bench, no Kote");
        helper.setBlock(new BlockPos(0, 1, 0), BodyTech.TOOL_BENCH.get());
        helper.assertTrue(ToolBench.makeKote(p) == ToolBench.Result.NO_MATERIALS, "no materials, no Kote");
        p.getInventory().add(new ItemStack(Items.IRON_INGOT, Kote.KOTE_IRON));
        p.getInventory().add(new ItemStack(BodyTech.SCIENTIFIC_PARTS.get(), Kote.KOTE_PARTS + Kote.RECORD_PARTS));
        helper.assertTrue(ToolBench.makeKote(p) == ToolBench.Result.OK, "the Kote is made");
        helper.assertTrue(BodyTech.count(p, BodyTech.KOTE.get()) == 1, "and in the bag");
        helper.assertTrue(ToolBench.record(p, FIREBALL) == ToolBench.Result.NOT_KNOWN, "you can only record what you know");
        d.jutsu().learn(FIREBALL, false);
        p.getInventory().add(new ItemStack(Items.PAPER, Kote.RECORD_PAPER));
        d.setChakra(d.getMaxChakra());
        helper.assertTrue(ToolBench.record(p, FIREBALL) == ToolBench.Result.OK, "the scroll is recorded");
        helper.assertTrue(BodyTech.count(p, BodyTech.KOTE_SCROLL.get()) == 1, "a scroll in the bag");
        helper.succeed();
    }

    /** A Kote fires its scroll with no chakra at all, and needs reloading after. */
    @GameTest(template = "empty", batch = "noirm_prosthetic_kote", timeoutTicks = 80)
    public static void aKoteFiresWithoutChakra(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        ShinobiData d = ProgressGameTests.data(p);
        ItemStack kote = new ItemStack(BodyTech.KOTE.get());
        p.setItemInHand(InteractionHand.MAIN_HAND, kote);
        p.getInventory().add(Kote.scroll(FIREBALL, Kote.Tier.STANDARD));
        helper.assertTrue(Kote.reload(p, kote) == 1, "the scroll loads");
        d.setChakra(0f);
        p.setXRot(10f);
        helper.assertTrue(Kote.fire(p, kote), "it fires");
        helper.assertTrue(Kote.loaded(kote).isEmpty(), "the scroll is spent");
        helper.assertTrue(d.getChakra() == 0f, "no chakra was needed");
        helper.assertFalse(Kote.caught(p), "nobody watching: nobody caught it");
        helper.runAfterDelay(30, () -> {
            TestKit.clearStrays(helper, 24);
            helper.succeed();
        });
    }

    /** "Seen": in range, in sight and turned your way. With its back turned, an examiner misses the Kote. */
    @GameTest(template = "empty", batch = "noirm_prosthetic_seen")
    public static void anObserverMustFaceYouToSeeTheKote(GameTestHelper helper) {
        ServerPlayer p = player(helper);
        SparringNinja watcher = helper.spawn(com.noirm.registry.NoirmEntities.SPARRING_NINJA.get(), new BlockPos(1, 1, 1).offset(0, 0, 0));
        watcher.moveTo(p.getX() + 3, p.getY(), p.getZ(), 0f, 0f);
        watcher.setNoAi(true);
        Vec3 to = p.getEyePosition().subtract(watcher.getEyePosition());
        float facing = (float) (Math.atan2(to.z, to.x) * 180 / Math.PI) - 90f;
        watcher.setYRot(facing);
        watcher.setYHeadRot(facing);
        watcher.yHeadRotO = facing;
        helper.assertTrue(Kote.sees(watcher, p), "facing you: it sees");
        watcher.setYRot(facing + 180f);
        watcher.setYHeadRot(facing + 180f);
        watcher.yHeadRotO = facing + 180f;
        helper.assertFalse(Kote.sees(watcher, p), "back turned: it doesn't");
        watcher.discard();
        helper.succeed();
    }

    /** A Kara cell all carry Kotes with good scrolls, worn on the off hand, and fire them. */
    @GameTest(template = "empty", batch = "noirm_prosthetic_kara", timeoutTicks = 80)
    public static void aKaraCellCarriesKotes(GameTestHelper helper) {
        TestKit.floor(helper);
        var group = com.noirm.world.wild.WildSpawner.spawn(helper.getLevel(), Noirm.id("kara_cell"), helper.absolutePos(new BlockPos(1, 1, 1)),
                20f, RandomSource.create(7L));
        helper.assertTrue(group.size() >= 2, "a cell of two or three: " + group.size());
        for (SparringNinja n : group) {
            helper.assertTrue(Kote.npcShots(n) >= 2, "every member has scrolls loaded");
            helper.assertTrue(n.getItemBySlot(EquipmentSlot.OFFHAND).is(BodyTech.KOTE.get()), "a Kote on the off hand");
            n.setNoAi(true);
        }
        SparringNinja first = group.get(0);
        int before = Kote.npcShots(first);
        helper.assertTrue(Kote.npcFire(first), "a member fires a scroll");
        helper.assertTrue(Kote.npcShots(first) == before - 1, "one scroll fewer");
        helper.runAfterDelay(30, () -> {
            group.forEach(SparringNinja::discard);
            TestKit.clearStrays(helper, 24);
            helper.succeed();
        });
    }
}
