package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.clan.Clan;
import com.noirm.clan.ClanData;
import com.noirm.clan.ClanSystem;
import com.noirm.clan.Nature;
import com.noirm.config.NoirmConfig;
import com.noirm.dna.BlackMarket;
import com.noirm.dna.Desecration;
import com.noirm.dna.DnaData;
import com.noirm.dna.DnaEvents;
import com.noirm.dna.DnaRegistry;
import com.noirm.dna.GeneLabBlock;
import com.noirm.dna.GeneLabBlockEntity;
import com.noirm.dna.Genome;
import com.noirm.dna.HashiramaCells;
import com.noirm.dna.LabProcedure;
import com.noirm.dna.Samples;
import com.noirm.economy.Shop;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.VillageMerchant;
import com.noirm.gore.Gore;
import com.noirm.gore.SeveredLimb;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import com.noirm.traits.ClanJutsu;
import com.noirm.traits.Perk;
import com.noirm.traits.Perks;
import com.noirm.world.hunt.Heat;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

import static com.noirm.gametest.TestKit.floor;

/** Clan DNA and Hashirama cells (docs/WAVE_DNA.md). */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DnaGameTests {
    private DnaGameTests() {}

    /** A random source whose every float is {@code value} (0 = every roll "succeeds" below a chance, 0.999 = fails). */
    private static RandomSource fixed(float value) {
        return new LegacyRandomSource(7L) {
            @Override
            public float nextFloat() {
                return value;
            }
        };
    }

    private static final RandomSource ALWAYS = fixed(0f);
    private static final RandomSource NEVER = fixed(0.999f);

    private static Clan canon(String id) {
        return ClanData.canon(id).orElseThrow(() -> new IllegalStateException("no canon clan " + id));
    }

    private static ServerPlayer player(GameTestHelper helper, String clan) {
        floor(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        player.setGameMode(GameType.SURVIVAL);
        ShinobiData data = ProgressGameTests.data(player);
        ClanSystem.assign(player, data, canon(clan));
        data.dna().clear();
        data.pills().setPharmacology(1f);
        return player;
    }

    private static ShinobiData data(ServerPlayer player) {
        return ProgressGameTests.data(player);
    }

    private static void done(GameTestHelper helper, ServerPlayer player) {
        NoirmConfig.resetAll();
        data(player).dna().clear();
        Desecration.clear(player);
        ProgressGameTests.leave(helper, player);
    }

    /** Implants {@code clan} with the roll forced to succeed. */
    private static void force(ServerPlayer player, String clan, float purity) {
        Genome.implant(player, data(player), clan, purity, Genome.Context.BARE, NEVER);
    }

    private static void near(GameTestHelper helper, float expected, float actual, String what) {
        helper.assertTrue(Math.abs(expected - actual) < 0.011f, what + ": expected " + expected + ", got " + actual);
    }

    private static void clearItems(GameTestHelper helper) {
        AABB box = new AABB(helper.absolutePos(BlockPos.ZERO)).inflate(8);
        helper.getLevel().getEntitiesOfClass(ItemEntity.class, box).forEach(e -> e.discard());
        helper.getLevel().getEntitiesOfClass(SeveredLimb.class, box).forEach(e -> e.discard());
    }

    // ---------------------------------------------------------------- harvesting and desecration

    @GameTest(template = "empty", batch = "noirm_dna_harvest", timeoutTicks = 100)
    public static void aKitHarvestsADownedClanNinja(GameTestHelper helper) {
        ServerPlayer player = player(helper, "nara");
        SparringNinja enemy = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), new BlockPos(1, 1, 0));
        SparringNinja mate = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), new BlockPos(0, 1, 2));
        SparringNinja villager = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), new BlockPos(2, 1, 2));
        try {
            enemy.joinClan(canon("uchiha"));
            mate.joinCrew(player.getUUID());
            mate.setRespect(50f);
            villager.makeResident(villager.blockPosition(), 8);
            ItemStack kit = new ItemStack(DnaRegistry.SAMPLE_KIT.get());
            helper.assertTrue(DnaEvents.harvest(player, enemy, kit).isEmpty(), "a ninja still standing can't be harvested");
            enemy.setYielded(player.getUUID(), helper.getLevel().getGameTime() + 600);
            ItemStack sample = DnaEvents.harvest(player, enemy, kit);
            helper.assertTrue(Samples.isSample(sample) && Samples.clan(sample).equals("uchiha"), "the sample is Uchiha blood");
            long now = helper.getLevel().getGameTime();
            float rank = DnaEvents.rankPurity(com.noirm.bounty.NinjaClass.of(enemy));
            helper.assertTrue(Math.abs(Samples.purity(sample, now) - rank) <= DnaEvents.PURITY_SPREAD + 0.01f,
                    "purity follows rank: " + Samples.purity(sample, now) + " vs " + rank);
            helper.assertTrue(DnaEvents.harvest(player, enemy, kit).isEmpty(), "a body gives its DNA once");
            helper.assertTrue(mate.respect() < 50f, "a crew mate is sickened: " + mate.respect());
            helper.assertTrue(Desecration.marked(player), "a villager saw it: the village turns hostile");
            helper.assertTrue(villager.getTarget() == player, "the witness goes for the desecrator");
            helper.succeed();
        } finally {
            enemy.discard();
            mate.discard();
            villager.discard();
            clearItems(helper);
            done(helper, player);
        }
    }

    @GameTest(template = "empty", batch = "noirm_dna_drop", timeoutTicks = 100)
    public static void aClanNinjasDeathMayDropASample(GameTestHelper helper) {
        ServerPlayer player = player(helper, "nara");
        SparringNinja enemy = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), new BlockPos(1, 1, 0));
        try {
            enemy.joinClan(canon("hyuga"));
            NoirmConfig.DNA_DROP_CHANCE.override(1.0);
            List<ItemEntity> drops = new ArrayList<>();
            MinecraftForge.EVENT_BUS.post(new LivingDropsEvent(enemy, player.damageSources().playerAttack(player), drops, 0, true));
            helper.assertTrue(drops.stream().anyMatch(d -> Samples.clan(d.getItem()).equals("hyuga")), "a Hyūga's death drops Hyūga blood");
            NoirmConfig.DNA_DROP_CHANCE.override(0.0);
            List<ItemEntity> none = new ArrayList<>();
            MinecraftForge.EVENT_BUS.post(new LivingDropsEvent(enemy, player.damageSources().playerAttack(player), none, 0, true));
            helper.assertTrue(none.stream().noneMatch(d -> Samples.isSample(d.getItem())),
                    "no sample at a 0 chance (other drops like ryo, pills or scrolls are their own rolls)");
            helper.succeed();
        } finally {
            enemy.discard();
            done(helper, player);
        }
    }

    // ---------------------------------------------------------------- samples and the lab

    @GameTest(template = "empty", batch = "noirm_dna", timeoutTicks = 60)
    public static void samplesSpoilUnlessSealed(GameTestHelper helper) {
        long now = helper.getLevel().getGameTime();
        long spoil = Samples.spoilTicks();
        ItemStack open = Samples.create("uchiha", 0.8f, now);
        Samples.age(open, spoil / 2);
        near(helper, 0.8f * (1f - Samples.DECAY / 2f), Samples.purity(open, now), "half-way to spoiling it lost a quarter");
        helper.assertTrue(!Samples.spoiled(open, now), "not spoiled yet");
        Samples.age(open, spoil);
        helper.assertTrue(Samples.spoiled(open, now) && Samples.purity(open, now) == 0f, "spoiled after spoilDays");
        ItemStack sealed = Samples.create("senju", 0.8f, now);
        Samples.seal(sealed, now);
        sealed.getTag().putLong("Since", now - spoil * 2);
        helper.assertTrue(!Samples.spoiled(sealed, now) && Samples.purity(sealed, now) > 0.79f, "a sealed jar stops the clock");
        Samples.unseal(sealed, now);
        sealed.getTag().putLong("Since", now - spoil * 2);
        helper.assertTrue(Samples.spoiled(sealed, now), "opened again, time runs");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_dna_lab", timeoutTicks = 100)
    public static void theLabStoresAndPurifies(GameTestHelper helper) {
        ServerPlayer player = player(helper, "nara");
        BlockPos at = new BlockPos(1, 1, 1);
        try {
            helper.setBlock(at, DnaRegistry.GENE_LAB.get());
            GeneLabBlockEntity lab = (GeneLabBlockEntity) helper.getBlockEntity(at);
            long now = helper.getLevel().getGameTime();
            ItemStack sample = Samples.create("uzumaki", 0.6f, now);
            player.setItemInHand(InteractionHand.MAIN_HAND, sample);
            player.setShiftKeyDown(false);
            GeneLabBlock.interact(player, lab, player.getMainHandItem());
            helper.assertTrue(lab.samples().size() == 1 && player.getMainHandItem().isEmpty(), "use with a sample: stored");
            ItemStack inside = lab.samples().get(0);
            helper.assertTrue(Samples.sealed(inside), "nothing spoils in the lab");
            inside.getTag().putLong("LabSince", now - 2 * Samples.DAY);
            near(helper, 0.6f + 2 * GeneLabBlockEntity.PURIFY_PER_DAY, Samples.basePurity(lab.samples().get(0)), "two days purify it");
            inside.getTag().putLong("LabSince", now - 100 * Samples.DAY);
            near(helper, GeneLabBlockEntity.PURIFY_CAP, Samples.basePurity(lab.samples().get(0)), "up to the cap");
            GeneLabBlock.interact(player, lab, player.getMainHandItem());
            ItemStack back = player.getMainHandItem();
            helper.assertTrue(Samples.isSample(back) && !Samples.sealed(back) && lab.samples().isEmpty(), "empty hand: taken back, open again");
            helper.succeed();
        } finally {
            helper.setBlock(at, Blocks.AIR);
            clearItems(helper);
            done(helper, player);
        }
    }

    @GameTest(template = "empty", batch = "noirm_dna_lab2", timeoutTicks = 100)
    public static void theLabProcedureIsATimingGame(GameTestHelper helper) {
        ServerPlayer player = player(helper, "nara");
        BlockPos at = new BlockPos(1, 1, 1);
        try {
            helper.setBlock(at, DnaRegistry.GENE_LAB.get());
            GeneLabBlockEntity lab = (GeneLabBlockEntity) helper.getBlockEntity(at);
            player.setItemInHand(InteractionHand.MAIN_HAND, Samples.create("akimichi", 0.9f, helper.getLevel().getGameTime()));
            player.setShiftKeyDown(true);
            GeneLabBlock.interact(player, lab, player.getMainHandItem());
            LabProcedure.Run run = LabProcedure.running(player);
            helper.assertTrue(run != null && player.getMainHandItem().isEmpty(), "sneak + use with a sample starts the procedure");
            float width = LabProcedure.zoneWidth(data(player));
            near(helper, run.width(), width, "the zone width");
            LabProcedure.setNeedle(player, run.zoneStart() + run.width() / 2);
            GeneLabBlock.interact(player, lab, ItemStack.EMPTY);
            helper.assertTrue(run.hits() == 1 && run.beat() == 1, "in the green: a clean beat");
            LabProcedure.setNeedle(player, Math.max(0f, run.zoneStart() - 0.2f));
            GeneLabBlock.interact(player, lab, ItemStack.EMPTY);
            helper.assertTrue(run.hits() == 1 && run.beat() == 2, "outside it: a miss");
            LabProcedure.setNeedle(player, run.zoneStart() + run.width() / 2);
            GeneLabBlock.interact(player, lab, ItemStack.EMPTY);
            helper.assertTrue(LabProcedure.running(player) == null, "three beats and it's done");
            helper.assertTrue(data(player).dna().carries("akimichi") || data(player).dna().rejectedUntil() > 0L,
                    "the implant happened (taken or rejected)");
            // walking away aborts and gives the sample back
            player.setItemInHand(InteractionHand.MAIN_HAND, Samples.create("inuzuka", 0.9f, helper.getLevel().getGameTime()));
            GeneLabBlock.interact(player, lab, player.getMainHandItem());
            player.moveTo(player.getX() + 20, player.getY(), player.getZ());
            LabProcedure.tick(player);
            helper.assertTrue(LabProcedure.running(player) == null
                    && player.getInventory().items.stream().anyMatch(s -> Samples.clan(s).equals("inuzuka")), "walking off gives it back");
            helper.succeed();
        } finally {
            player.setShiftKeyDown(false);
            LabProcedure.abort(player);
            helper.setBlock(at, Blocks.AIR);
            clearItems(helper);
            done(helper, player);
        }
    }

    // ---------------------------------------------------------------- the odds

    @GameTest(template = "empty", batch = "noirm_dna", timeoutTicks = 60)
    public static void rejectionRisesWithBloodsAndImpurityAndFallsWithMedicine(GameTestHelper helper) {
        ServerPlayer player = player(helper, "nara");
        try {
            ShinobiData data = data(player);
            Genome.Context bare = Genome.Context.BARE;
            float pure = Genome.rejectionChance(data, "aburame", 1f, bare);
            float impure = Genome.rejectionChance(data, "aburame", 0.4f, bare);
            helper.assertTrue(impure > pure + 0.2f, "impurity raises it: " + pure + " -> " + impure);
            force(player, "akimichi", 0.9f);
            force(player, "yamanaka", 0.9f);
            float more = Genome.rejectionChance(data, "aburame", 1f, bare);
            helper.assertTrue(more > pure + 0.2f, "every blood you carry raises it: " + pure + " -> " + more);
            float lab = Genome.rejectionChance(data, "aburame", 1f, new Genome.Context(true, true, Genome.MINIGAME[3]));
            helper.assertTrue(lab < more * 0.4f, "the lab, a medic and a clean procedure cut it: " + lab);
            data.pills().setPharmacology(100f);
            data.setControl(100f);
            float medic = Genome.rejectionChance(data, "aburame", 1f, bare);
            helper.assertTrue(com.noirm.dna.Medicine.skill(data) >= 50f && medic < more * 0.7f,
                    "medical skill 50 cuts it by a third: " + more + " -> " + medic);
            helper.succeed();
        } finally {
            done(helper, player);
        }
    }

    @GameTest(template = "empty", batch = "noirm_dna", timeoutTicks = 60)
    public static void relatedBloodTakesEasierAndRivalsClash(GameTestHelper helper) {
        ServerPlayer uzumaki = player(helper, "uzumaki");
        ServerPlayer senju = ProgressGameTests.player(helper);
        try {
            ClanSystem.assign(senju, data(senju), canon("senju"));
            data(senju).dna().clear();
            Genome.Context bare = Genome.Context.BARE;
            float cousin = Genome.rejectionChance(data(uzumaki), "senju", 0.9f, bare);
            float stranger = Genome.rejectionChance(data(uzumaki), "nara", 0.9f, bare);
            helper.assertTrue(cousin < stranger, "Senju blood takes easier in an Uzumaki: " + cousin + " < " + stranger);
            float rival = Genome.rejectionChance(data(senju), "uchiha", 0.9f, bare);
            float other = Genome.rejectionChance(data(senju), "nara", 0.9f, bare);
            helper.assertTrue(rival > other, "Uchiha blood fights a Senju body: " + rival + " > " + other);
            helper.assertTrue(com.noirm.dna.Lineages.get().compatibility("hyuga", "uchiha") < 0f, "the Hyūga and Uchiha share a root");
            helper.succeed();
        } finally {
            done(helper, senju);
            done(helper, uzumaki);
        }
    }

    // ---------------------------------------------------------------- implants

    @GameTest(template = "empty", batch = "noirm_dna", timeoutTicks = 60)
    public static void anImplantGivesPerksAndDrawbacksThatGrowOverDays(GameTestHelper helper) {
        ServerPlayer player = player(helper, "nara");
        try {
            NoirmConfig.DNA_CLEAN_CHANCE.override(0.0); // a rough implant (done badly): see aCleanImplantHasNoSideEffects
            ShinobiData data = data(player);
            float melee = Perks.get(data, Perk.MELEE_DAMAGE), dot = Perks.get(data, Perk.DOT_RESIST);
            var bullets = Noirm.id("clan/finger_bone_bullets");
            helper.assertTrue(!ClanJutsu.allowed(player, bullets), "a Nara can't use Kaguya jutsu");
            helper.assertTrue(Genome.implant(player, data, "kaguya", 0.9f, Genome.Context.BARE, NEVER) == Genome.Result.SUCCESS, "implanted");
            near(helper, melee + 0.4f * Genome.START_EXPRESSION, Perks.get(data, Perk.MELEE_DAMAGE), "good perks start at 20%");
            near(helper, dot - 0.5f, Perks.get(data, Perk.DOT_RESIST), "the canon drawback (Kaguya illness) comes in full");
            helper.assertTrue(ClanJutsu.allowed(player, bullets), "the clan's jutsu become learnable");
            helper.assertTrue(!data.jutsu().knows(bullets), "…but aren't known yet");
            helper.assertTrue(!data.identity().hasSharingan(), "no eyes come with DNA");
            data.dna().age(Math.round(NoirmConfig.DNA_EXPRESSION_DAYS.get() * Samples.DAY));
            Genome.tick(player, data, NEVER);
            near(helper, melee + 0.4f, Perks.get(data, Perk.MELEE_DAMAGE), "full expression after the days");
            helper.assertTrue(data.jutsu().knows(bullets), "at full expression the blood remembers its technique");
            helper.assertTrue(Genome.implant(player, data, "kaguya", 0.9f, Genome.Context.BARE, NEVER) == Genome.Result.ALREADY, "once per clan");
            helper.assertTrue(Genome.implant(player, data, "nara", 0.9f, Genome.Context.BARE, NEVER) == Genome.Result.OWN_BLOOD, "not your own");
            helper.succeed();
        } finally {
            done(helper, player);
        }
    }

    /** Done well (low odds): full strength at once, none of the clan's weaknesses, no load, nothing to glitch. */
    @GameTest(template = "empty", batch = "noirm_dna", timeoutTicks = 60)
    public static void aCleanImplantHasNoSideEffects(GameTestHelper helper) {
        ServerPlayer player = player(helper, "nara");
        try {
            ShinobiData data = data(player);
            float melee = Perks.get(data, Perk.MELEE_DAMAGE), dot = Perks.get(data, Perk.DOT_RESIST), illness = Perks.get(data, Perk.ILLNESS);
            Genome.Context best = new Genome.Context(true, true, Genome.MINIGAME[3]);
            data.pills().setPharmacology(100f);
            data.setControl(100f);
            float odds = Genome.rejectionChance(data, "kaguya", 1f, best);
            helper.assertTrue(odds <= Genome.cleanChance(), "the lab, a medic, a clean procedure and medicine: low odds " + odds);
            helper.assertTrue(Genome.implant(player, data, "kaguya", 1f, best, NEVER) == Genome.Result.SUCCESS, "implanted");
            DnaData.Implant implant = data.dna().implants().get(0);
            helper.assertTrue(implant.clean() && implant.expression() >= 1f, "it went in clean, at full strength");
            near(helper, melee + 0.4f, Perks.get(data, Perk.MELEE_DAMAGE), "every good perk in full at once");
            near(helper, dot, Perks.get(data, Perk.DOT_RESIST), "none of the Kaguya weaknesses");
            near(helper, illness, Perks.get(data, Perk.ILLNESS), "no Kaguya illness");
            helper.assertTrue(Genome.load(data) == 0f, "no genetic load");
            Genome.tick(player, data, NEVER);
            helper.assertTrue(data.dna().implants().get(0).expression() >= 1f, "it stays full");
            helper.assertTrue(data.jutsu().knows(Noirm.id("clan/finger_bone_bullets")), "and the blood remembers its technique right away");
            for (String clan : List.of("akimichi", "yamanaka", "aburame", "inuzuka")) {
                Genome.implant(player, data, clan, 1f, best, NEVER, true);
            }
            helper.assertTrue(Genome.load(data) == 0f && Genome.checkLoad(player, data, ALWAYS) == null, "five clean bloods: still no glitch");
            // a rough one (bad odds) still brings its weaknesses
            NoirmConfig.DNA_CLEAN_CHANCE.override(0.0);
            Genome.implant(player, data, "hozuki", 0.9f, Genome.Context.BARE, NEVER);
            helper.assertTrue(!data.dna().implants().get(data.dna().implants().size() - 1).clean() && Genome.load(data) > 0f, "done badly: rough");
            // an implant saved before clean implants existed loads as clean
            net.minecraft.nbt.CompoundTag tag = data.dna().save();
            net.minecraft.nbt.ListTag list = tag.getList("Implants", net.minecraft.nbt.Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                list.getCompound(i).remove("Clean");
            }
            DnaData old = new DnaData();
            old.load(tag);
            helper.assertTrue(old.implants().stream().allMatch(DnaData.Implant::clean), "old implants count as clean");
            helper.succeed();
        } finally {
            done(helper, player);
        }
    }

    @GameTest(template = "empty", batch = "noirm_dna", timeoutTicks = 60)
    public static void rejectionWeakensForDaysAndMilkWontHelp(GameTestHelper helper) {
        ServerPlayer player = player(helper, "nara");
        try {
            ShinobiData data = data(player);
            float taken = Perks.get(data, Perk.DAMAGE_TAKEN);
            helper.assertTrue(Genome.implant(player, data, "inuzuka", 0.9f, Genome.Context.BARE, ALWAYS) == Genome.Result.REJECTED, "rejected");
            long now = helper.getLevel().getGameTime();
            helper.assertTrue(data.dna().rejected(now) && !data.dna().carries("inuzuka"), "rejected: no blood, a weakness");
            near(helper, (float) (NoirmConfig.DNA_REJECTION_DAYS.get() * Samples.DAY), data.dna().rejectedUntil() - now, "for rejectionDays");
            near(helper, taken + Genome.REJECT_DAMAGE_TAKEN, Perks.get(data, Perk.DAMAGE_TAKEN), "you take more damage");
            helper.assertTrue(player.hasEffect(DnaRegistry.REJECTION.get()), "the Rejection effect shows");
            player.curePotionEffects(new ItemStack(Items.MILK_BUCKET));
            helper.assertTrue(player.hasEffect(DnaRegistry.REJECTION.get()), "milk doesn't cure it");
            helper.succeed();
        } finally {
            done(helper, player);
        }
    }

    @GameTest(template = "empty", batch = "noirm_dna", timeoutTicks = 60)
    public static void aHeavyGeneticLoadGlitches(GameTestHelper helper) {
        ServerPlayer player = player(helper, "nara");
        try {
            NoirmConfig.DNA_CLEAN_CHANCE.override(0.0); // rough implants carry load; clean ones none
            ShinobiData data = data(player);
            for (String clan : List.of("akimichi", "yamanaka", "aburame", "inuzuka")) {
                force(player, clan, 0.9f);
            }
            helper.assertTrue(Genome.load(data) > Genome.threshold(data), "four clans: over the threshold");
            helper.assertTrue(Genome.checkLoad(player, data, ALWAYS) != null, "over it, the body glitches");
            data.dna().clear();
            force(player, "akimichi", 0.9f);
            helper.assertTrue(Genome.checkLoad(player, data, ALWAYS) == null, "one clan: no glitch");
            for (String clan : List.of("yamanaka", "aburame", "inuzuka")) {
                force(player, clan, 0.9f);
            }
            float threshold = Genome.threshold(data);
            data.pills().setPharmacology(100f);
            data.setControl(100f);
            helper.assertTrue(Genome.threshold(data) > threshold + 1f, "medical skill raises the threshold");
            data.setChakra(data.getMaxChakra());
            Genome.glitch(player, data, Genome.Glitch.HICCUP, ALWAYS);
            helper.assertTrue(data.getChakra() < data.getMaxChakra() * 0.8f, "a chakra hiccup");
            Genome.glitch(player, data, Genome.Glitch.FLICKER, ALWAYS);
            helper.assertTrue(!data.dna().flickerPerk().isEmpty(), "a stat flicker turns a perk against you");
            Genome.glitch(player, data, Genome.Glitch.FLARE, ALWAYS);
            helper.assertTrue(data.dna().rejected(helper.getLevel().getGameTime()), "a rejection flare");
            helper.succeed();
        } finally {
            done(helper, player);
        }
    }

    @GameTest(template = "empty", batch = "noirm_dna", timeoutTicks = 60)
    public static void foreignBloodDrawsHunters(GameTestHelper helper) {
        ServerPlayer player = player(helper, "nara");
        try {
            helper.assertTrue(Heat.parts(player).get("dna") == 0f, "no foreign blood, no heat");
            force(player, "akimichi", 0.9f);
            force(player, "yamanaka", 0.9f);
            near(helper, 2 * NoirmConfig.f(NoirmConfig.DNA_HEAT_PER_CLAN), Heat.parts(player).get("dna"), "heat per clan");
            helper.succeed();
        } finally {
            done(helper, player);
        }
    }

    // ---------------------------------------------------------------- Hashirama cells

    @GameTest(template = "empty", batch = "noirm_dna", timeoutTicks = 60)
    public static void hashiramaSurvivalFavoursSenjuAndUzumakiBlood(GameTestHelper helper) {
        ServerPlayer player = player(helper, "senju");
        try {
            ShinobiData data = data(player);
            Genome.Context bare = Genome.Context.BARE;
            data.setVitality(10f);
            float senju = HashiramaCells.survivalChance(data, bare);
            ClanSystem.assign(player, data, canon("uzumaki"));
            data.setVitality(10f);
            float uzumaki = HashiramaCells.survivalChance(data, bare);
            ClanSystem.assign(player, data, canon("uchiha"));
            data.setVitality(10f);
            float uchiha = HashiramaCells.survivalChance(data, bare);
            helper.assertTrue(senju > uzumaki && uzumaki > uchiha, "Senju > Uzumaki > others: " + senju + ", " + uzumaki + ", " + uchiha);
            helper.assertTrue(uchiha > 0.05f && uchiha < 0.2f, "anyone can survive, but most die: " + uchiha);
            data.setVitality(600f);
            float tough = HashiramaCells.survivalChance(data, bare);
            helper.assertTrue(tough > uchiha + 0.2f, "huge vitality helps: " + tough);
            float prepared = HashiramaCells.survivalChance(data, new Genome.Context(true, true, Genome.MINIGAME[3]));
            helper.assertTrue(prepared > tough + 0.15f, "the lab and a medic help: " + prepared);
            force(player, "senju", 0.9f);
            helper.assertTrue(HashiramaCells.survivalChance(data, prepared > 0 ? bare : bare) > tough, "implanted Senju blood counts");
            helper.succeed();
        } finally {
            done(helper, player);
        }
    }

    @GameTest(template = "empty", batch = "noirm_dna", timeoutTicks = 60)
    public static void theCellsTakeOverUnlessHeldOrSealed(GameTestHelper helper) {
        ServerPlayer player = player(helper, "nara");
        try {
            ShinobiData data = data(player);
            float health = Perks.get(data, Perk.MAX_HEALTH);
            helper.assertTrue(HashiramaCells.implant(player, data, Genome.Context.BARE, ALWAYS) == HashiramaCells.Outcome.SURVIVED, "survived");
            helper.assertTrue(data.dna().hasCells() && data.identity().affinity(Nature.WOOD) > 0f, "Wood Release comes with the cells");
            helper.assertTrue(Perks.get(data, Perk.MAX_HEALTH) >= health + 29f, "the First's vitality");
            near(helper, HashiramaCells.START_TAKEOVER, data.dna().takeover(), "the takeover starts");
            data.setControl(10f);
            data.setWillpower(10f);
            HashiramaCells.tick(player, data, 60);
            helper.assertTrue(data.dna().takeover() > HashiramaCells.START_TAKEOVER + 1f, "without control the wood grows: " + data.dna().takeover());
            data.setControl(120f);
            data.setWillpower(120f);
            float before = data.dna().takeover();
            HashiramaCells.tick(player, data, 60);
            helper.assertTrue(data.dna().takeover() < before, "enough control and will hold it back");
            data.setControl(10f);
            data.setWillpower(10f);
            helper.assertTrue(!HashiramaCells.canSeal(player), "a Nara is no sealer");
            ClanSystem.assign(player, data, canon("uzumaki"));
            helper.assertTrue(HashiramaCells.canSeal(player), "an Uzumaki can write the limiter");
            HashiramaCells.applyLimiter(player, data);
            helper.assertTrue(HashiramaCells.perMinute(data, helper.getLevel().getGameTime()) < 0f, "the limiter seal holds the cells");
            data.dna().setTakeover(60f);
            HashiramaCells.tick(player, data, 1);
            helper.assertTrue(player.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN), "past half, wood slows you");
            helper.assertTrue(HashiramaCells.implant(player, data, Genome.Context.BARE, ALWAYS) == HashiramaCells.Outcome.ALREADY, "once");
            helper.succeed();
        } finally {
            done(helper, player);
        }
    }

    @GameTest(template = "empty", batch = "noirm_dna_tree", timeoutTicks = 60)
    public static void atFullTakeoverYouBecomeATree(GameTestHelper helper) {
        ServerPlayer player = player(helper, "nara");
        BlockPos feet = player.blockPosition();
        try {
            ShinobiData data = data(player);
            HashiramaCells.implant(player, data, Genome.Context.BARE, ALWAYS);
            data.setControl(10f);
            data.setWillpower(10f);
            data.dna().setTakeover(99.9f);
            HashiramaCells.tick(player, data, 60);
            helper.assertTrue(!player.isAlive() || player.getHealth() <= 0f, "the cells won: dead, not downed");
            helper.assertTrue(helper.getLevel().getBlockState(feet).is(Blocks.DARK_OAK_LOG), "a tree stands where you were");
            helper.succeed();
        } finally {
            for (BlockPos p : BlockPos.betweenClosed(feet.offset(-2, 0, -2), feet.offset(2, 7, 2))) {
                if (helper.getLevel().getBlockState(p).is(Blocks.DARK_OAK_LOG) || helper.getLevel().getBlockState(p).is(Blocks.AZALEA_LEAVES)) {
                    helper.getLevel().setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                }
            }
            clearItems(helper);
            done(helper, player);
        }
    }

    @GameTest(template = "empty", batch = "noirm_dna_limb", timeoutTicks = 60)
    public static void theCellsRegrowLimbsAndFeedTheEye(GameTestHelper helper) {
        ServerPlayer player = player(helper, "uchiha");
        try {
            ShinobiData data = data(player);
            float strain = Perks.get(data, Perk.STRAIN);
            HashiramaCells.implant(player, data, Genome.Context.BARE, ALWAYS);
            near(helper, strain - 0.4f, Perks.get(data, Perk.STRAIN), "less Mangekyō strain");
            helper.assertTrue(HashiramaCells.izanagiMultiplier(player) < 1f, "Izanagi's rewrite costs less");
            helper.assertTrue(Genome.rinneganPath(data), "Uchiha blood with the cells: the (future) Rinnegan path is recorded");
            if (Gore.enabled(helper.getLevel())) {
                Gore.sever(helper.getLevel(), player, SeveredLimb.Part.RIGHT_ARM, null);
                helper.assertTrue((Gore.severed(player) & SeveredLimb.Part.RIGHT_ARM.bit()) != 0, "the arm is gone");
                helper.assertTrue(HashiramaCells.regrowOne(player) == SeveredLimb.Part.RIGHT_ARM, "the cells grow it back");
                helper.assertTrue(Gore.severed(player) == 0, "whole again");
            }
            helper.succeed();
        } finally {
            clearItems(helper);
            done(helper, player);
        }
    }

    // ---------------------------------------------------------------- the black market

    @GameTest(template = "empty", batch = "noirm_dna_market", timeoutTicks = 100)
    public static void theBlackMarketDealsInBlood(GameTestHelper helper) {
        ServerPlayer player = player(helper, "nara");
        VillageMerchant dealer = BlackMarket.spawnDealer(helper.getLevel(), helper.absolutePos(new BlockPos(1, 1, 0)));
        VillageMerchant baker = NoirmEntities.VILLAGE_MERCHANT.get().create(helper.getLevel());
        try {
            helper.assertTrue(dealer != null && dealer.shop() == VillageMerchant.SHOP_BLACK_MARKET, "a dealer");
            List<Shop.Row> rows = Shop.rows(dealer, player);
            helper.assertTrue(rows.stream().filter(r -> !r.sell() && Samples.isSample(r.stack())).count() == BlackMarket.STOCK,
                    "it sells samples");
            helper.assertTrue(rows.stream().anyMatch(r -> r.sell() && Samples.isSample(r.stack())), "and buys them");
            Desecration.mark(player);
            helper.assertTrue(!Desecration.refuses(player, dealer), "the black market doesn't care what you did");
            helper.assertTrue(Desecration.refuses(player, baker), "an honest merchant won't trade with a grave robber");
            helper.succeed();
        } finally {
            if (dealer != null) {
                dealer.discard();
            }
            baker.discard();
            done(helper, player);
        }
    }
}
