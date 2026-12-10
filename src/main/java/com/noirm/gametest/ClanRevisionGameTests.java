package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.clan.Clan;
import com.noirm.clan.ClanData;
import com.noirm.clan.ClanHouses;
import com.noirm.clan.ClanIdentity;
import com.noirm.clan.ClanOdds;
import com.noirm.clan.ClanRelations;
import com.noirm.clan.ClanSystem;
import com.noirm.clan.Nature;
import com.noirm.registry.NoirmEntities;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.JutsuData;
import com.noirm.jutsu.JutsuDefinition;
import com.noirm.jutsu.ModeSystem;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.traits.ClanCanonEvents;
import com.noirm.traits.Perk;
import com.noirm.traits.PerkEvents;
import com.noirm.traits.Perks;
import com.noirm.training.TrainingSystem;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Map;

/** The clan revision (docs/WAVE_CLAN_REVISION.md, docs/CLANS.md): power types, homes, canon fixes, new clans, relations. */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ClanRevisionGameTests {
    private static final String BATCH = "noirm_clan_revision";
    private static final List<String> NEW = List.of("tsuchigumo", "kedoin", "funato", "izuno", "wasabi", "wagarashi", "hagoromo");
    private static final List<String> FAMILY = List.of("hatake", "sarutobi", "shimura", "hoshigaki", "kazekage", "yotsuki", "might", "kurogane");

    private ClanRevisionGameTests() {}

    private static ShinobiData data(Player player) {
        return ShinobiCapability.get(player).orElseThrow();
    }

    private static Clan canon(String id) {
        return ClanData.canon(id).orElseThrow(() -> new IllegalStateException("no canon clan " + id));
    }

    private static Player member(GameTestHelper helper, String clan) {
        Player player = helper.makeMockPlayer();
        ShinobiData data = data(player);
        ClanSystem.assign(player, data, canon(clan));
        data.talents().set(List.of());
        TrainingSystem.applyReserves(data);
        PerkEvents.tick(player, data);
        return player;
    }

    // ---------------------------------------------------------------- the data

    /** The new clans load; every canon clan has a power type, a home and a source; the book's labels hold. */
    @GameTest(template = "empty", batch = BATCH)
    public static void everyClanHasPowerTypeAndHome(GameTestHelper helper) {
        for (String id : NEW) {
            Clan clan = canon(id);
            helper.assertTrue(clan.perks().size() >= 4, id + " has perks");
            clan.perks().keySet().forEach(k -> helper.assertTrue(Perk.byKey(k) != null, id + " names a real perk: " + k));
            helper.assertTrue(clan.look().isPresent(), id + " has a look");
        }
        for (Clan clan : ClanData.canonClans()) {
            helper.assertTrue(!clan.info().home().isEmpty(), clan.id() + " has a home");
            helper.assertTrue(!clan.info().source().isEmpty(), clan.id() + " has a source");
            clan.info().startItems().forEach(item -> helper.assertTrue(
                    net.minecraftforge.registries.ForgeRegistries.ITEMS.containsKey(item), clan.id() + " heirloom exists: " + item));
        }
        helper.assertTrue(ClanData.canon("otsutsuki").isEmpty(), "the Ōtsutsuki are never rollable");
        helper.assertTrue(canon("uchiha").powerType() == Clan.PowerType.BLOODLINE, "Uchiha: bloodline");
        helper.assertTrue(canon("nara").powerType() == Clan.PowerType.HIDEN, "Nara: hiden");
        helper.assertTrue(canon("aburame").powerType() == Clan.PowerType.PARTNERSHIP, "Aburame: partnership");
        helper.assertTrue(canon("kamizuru").info().home().equals("stone"), "Kamizuru: Stone");
        helper.assertTrue(canon("funato").info().home().equals("mist") && canon("wasabi").info().home().equals("tea")
                && canon("fuma").info().home().equals("rice"), "homes from the book");
        helper.assertTrue(canon("yuki").info().inheritance().equals("maternal"), "Yuki: Ice Release from the mother's line");
        helper.assertTrue(canon("jugo").name().contains("unnamed"), "Jūgo's clan stays unnamed: " + canon("jugo").name());
        helper.assertTrue(canon("jugo").id().equals("jugo"), "and keeps its id");
        helper.succeed();
    }

    /** The family-level names are lighter: family power type, small perks, no big pools, rarer rolls. */
    @GameTest(template = "empty", batch = BATCH)
    public static void familyPerksAreLighter(GameTestHelper helper) {
        ClanOdds odds = ClanOdds.get();
        int nara = odds.weight(canon("nara"));
        for (String id : FAMILY) {
            Clan clan = canon(id);
            helper.assertTrue(clan.isFamily(), id + " is a family");
            helper.assertTrue(clan.kekkeiGenkai().isEmpty(), id + " has no bloodline ability");
            helper.assertTrue(clan.perks().getOrDefault("chakra_pool", 0f) <= 1f, id + " no tailed-beast pool");
            helper.assertTrue(odds.weight(clan) < nara / 3, id + " rolls rarer: " + odds.weight(clan));
            float positive = (float) clan.perks().entrySet().stream().filter(e -> !e.getKey().startsWith("start_") && !e.getKey().equals("posture") && !e.getKey().equals("hound") && Perk.byKey(e.getKey()) != null && Perk.byKey(e.getKey()).good(e.getValue())
                    && !e.getKey().equals("max_stamina") && !e.getKey().equals("max_health") && e.getValue() > 0)
                    .mapToDouble(Map.Entry::getValue).sum();
            helper.assertTrue(positive <= 2.5f, id + " perks stay light: " + positive);
            helper.assertTrue(clan.style().isPresent() || !clan.info().startItems().isEmpty(), id + " has a style or an heirloom");
        }
        helper.assertTrue(!canon("kazekage").natures().containsKey(Nature.MAGNET), "the Kazekage household has no Magnet Release bloodline");
        helper.succeed();
    }

    /** An old save keeps its clan: the identity reloads and only the perks follow the lighter file. */
    @GameTest(template = "empty", batch = BATCH)
    public static void oldSavesKeepTheirClan(GameTestHelper helper) {
        Player player = member(helper, "hoshigaki");
        ShinobiData data = data(player);
        data.identity().setPerk("chakra_pool", 29f); // the old Hoshigaki file: a tailed beast's pool
        data.identity().setPerk("crew_respect", -0.3f);
        CompoundTag saved = data.identity().save();
        ClanIdentity loaded = new ClanIdentity();
        loaded.load(saved);
        helper.assertTrue(loaded.clanId().equals("hoshigaki") && loaded.isCanon(), "the clan survives a reload");
        data.identity().load(saved);
        helper.assertTrue(PerkEvents.refreshCanon(player, data), "the lighter perks arrive at login");
        helper.assertTrue(data.identity().clanId().equals("hoshigaki"), "still a Hoshigaki");
        helper.assertTrue(Perks.get(data, Perk.CHAKRA_POOL) <= 1f, "the pool is a family's now: " + Perks.get(data, Perk.CHAKRA_POOL));
        helper.succeed();
    }

    // ---------------------------------------------------------------- canon mechanics

    /** Lightning breaks a Hōzuki's hydrification: more damage, and the liquid body can't form for a while. */
    @GameTest(template = "empty", batch = BATCH)
    public static void lightningBreaksHydrification(GameTestHelper helper) {
        Player hozuki = member(helper, "hozuki");
        ClanCanonEvents.reset(hozuki);
        helper.assertTrue(!ClanCanonEvents.liquidBroken(hozuki), "whole at first");
        float fire = ClanCanonEvents.weakness(hozuki, Nature.FIRE);
        helper.assertTrue(Math.abs(fire - 1f) < 1e-3 && !ClanCanonEvents.liquidBroken(hozuki), "fire does nothing special");
        float lightning = ClanCanonEvents.weakness(hozuki, Nature.LIGHTNING);
        helper.assertTrue(lightning >= 1.45f, "lightning hits harder: x" + lightning);
        helper.assertTrue(ClanCanonEvents.liquidBroken(hozuki), "and breaks the liquid body");
        helper.assertTrue(ClanCanonEvents.liquidBlocked(hozuki, hozuki.damageSources().generic()), "no dodging through it now");
        ClanCanonEvents.reset(hozuki);
        helper.assertTrue(ClanCanonEvents.liquidBlocked(hozuki, hozuki.damageSources().lightningBolt()), "a lightning bolt is never dodged");
        Player plain = member(helper, "nara");
        helper.assertTrue(Math.abs(ClanCanonEvents.weakness(plain, Nature.LIGHTNING) - 1f) < 1e-3, "others take normal lightning damage");
        helper.succeed();
    }

    /** Wind scatters an Iburi's smoke body; they heal underground. */
    @GameTest(template = "empty", batch = BATCH)
    public static void windBreaksTheSmokeBody(GameTestHelper helper) {
        Player iburi = member(helper, "iburi");
        ClanCanonEvents.reset(iburi);
        helper.assertTrue(Perks.get(data(iburi), Perk.PHASE_DODGE) > 0f, "a smoke body");
        helper.assertTrue(!ClanCanonEvents.smokeBlocked(iburi, iburi.damageSources().generic()), "slips blows at first");
        float wind = ClanCanonEvents.weakness(iburi, Nature.WIND);
        helper.assertTrue(wind >= 1.45f, "wind hits harder: x" + wind);
        helper.assertTrue(ClanCanonEvents.smokeBroken(iburi) && ClanCanonEvents.smokeBlocked(iburi, iburi.damageSources().generic()),
                "and scatters the smoke body");
        helper.assertTrue(Perks.get(data(iburi), Perk.DARK_HOME) > 0f, "they live underground");
        helper.succeed();
    }

    /** The Hyūga roll a house at birth; the branch house carries the Caged Bird seal that shields the eyes. */
    @GameTest(template = "empty", batch = BATCH)
    public static void hyugaMainAndBranchHouses(GameTestHelper helper) {
        Clan hyuga = canon("hyuga");
        RandomSource random = RandomSource.create(42L);
        int main = 0, branch = 0;
        for (int i = 0; i < 1000; i++) {
            String house = ClanHouses.roll(hyuga, random);
            if ("main".equals(house)) main++;
            else if ("branch".equals(house)) branch++;
        }
        helper.assertTrue(main + branch == 1000 && main > 150 && branch > main, "both houses, branch more common: " + main + "/" + branch);
        Player player = member(helper, "hyuga");
        ShinobiData data = data(player);
        data.identity().setHouse("", Map.of());
        ClanHouses.ensure(player, data, hyuga);
        helper.assertTrue(data.identity().house().equals("main") || data.identity().house().equals("branch"), "a house after it");
        data.identity().setHouse("branch", hyuga.info().houses().get("branch").perks());
        helper.assertTrue(Perks.has(player, Perk.CAGED_BIRD), "the branch carries the Caged Bird seal");
        player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100));
        helper.assertTrue(!player.hasEffect(MobEffects.BLINDNESS), "the seal shields the eyes");
        CompoundTag saved = data.identity().save();
        ClanIdentity loaded = new ClanIdentity();
        loaded.load(saved);
        helper.assertTrue(loaded.house().equals("branch") && loaded.housePerks().containsKey("caged_bird"), "the house is saved");
        data.identity().setHouse("main", hyuga.info().houses().get("main").perks());
        helper.assertTrue(!Perks.has(player, Perk.CAGED_BIRD), "the main house has no seal");
        ClanSystem.assign(player, data, canon("nara"));
        helper.assertTrue(data.identity().house().isEmpty(), "a new clan clears the house");
        helper.succeed();
    }

    /** The Akimichi pills: born knowing all three, and the stronger the pill, the heavier the body's bill. */
    @GameTest(template = "empty", batch = BATCH)
    public static void akimichiPillsCostTheBody(GameTestHelper helper) {
        Player akimichi = member(helper, "akimichi");
        ShinobiData data = data(akimichi);
        float last = 0f;
        for (String pill : List.of("spinach_pill", "curry_pill", "chili_pill")) {
            ResourceLocation id = Noirm.id("clan/" + pill);
            JutsuDefinition def = JutsuData.get(id);
            helper.assertTrue(def != null && def.mode().isPresent(), pill + " is a mode");
            helper.assertTrue(data.jutsu().knows(id), "born knowing the " + pill);
            helper.assertTrue(def.mode().get().damage() > last, pill + " is stronger than the last");
            last = def.mode().get().damage();
        }
        akimichi.setHealth(akimichi.getMaxHealth());
        ModeSystem.crash(akimichi, JutsuData.get(Noirm.id("clan/chili_pill")).mode().orElseThrow());
        helper.assertTrue(akimichi.hasEffect(MobEffects.WEAKNESS) && akimichi.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "the chili pill's crash");
        helper.assertTrue(akimichi.getHealth() < akimichi.getMaxHealth() * 0.5f, "and it burns the body: " + akimichi.getHealth());
        helper.succeed();
    }

    /** The Kaguya illness flares; Jūgo's kin surge and a Kurama's second self breaks loose when badly hurt. */
    @GameTest(template = "empty", batch = BATCH)
    public static void illnessSurgeAndSecondSelf(GameTestHelper helper) {
        Player kaguya = member(helper, "kaguya");
        helper.assertTrue(Perks.get(data(kaguya), Perk.ILLNESS) > 0f, "the Kaguya illness");
        kaguya.removeAllEffects(); // member()'s first perk tick (tickCount 0) may already have rolled a flare
        helper.assertTrue(ClanCanonEvents.illness(kaguya, true) && kaguya.hasEffect(MobEffects.WEAKNESS), "a flare weakens");
        Player jugo = member(helper, "jugo");
        ClanCanonEvents.reset(jugo);
        helper.assertTrue(ClanCanonEvents.episode(jugo, 0.99f) == null, "a high roll: nothing");
        helper.assertTrue(ClanCanonEvents.episode(jugo, 0f) == Perk.NATURE_SURGE && jugo.hasEffect(MobEffects.DAMAGE_BOOST)
                && jugo.hasEffect(MobEffects.CONFUSION), "nature energy surges, uncontrolled");
        helper.assertTrue(ClanCanonEvents.episode(jugo, 0f) == null, "not again right away");
        Player kurama = member(helper, "kurama");
        ClanCanonEvents.reset(kurama);
        data(kurama).setChakra(100f);
        helper.assertTrue(ClanCanonEvents.episode(kurama, 0f) == Perk.SECOND_SELF, "the second self breaks loose");
        helper.assertTrue(data(kurama).getChakra() < 100f && kurama.hasEffect(MobEffects.CONFUSION), "and it costs the user");
        helper.assertTrue(ClanCanonEvents.episode(member(helper, "nara"), 0f) == null, "nobody else has episodes");
        helper.succeed();
    }

    /** Jūgo's kin soak up nature energy on their own, never fade or turn to stone, and a full body overflows into a rage. */
    @GameTest(template = "empty", batch = BATCH)
    public static void jugosKinAbsorbNatureEnergy(GameTestHelper helper) {
        Player jugo = member(helper, "jugo");
        ShinobiData d = data(jugo);
        helper.assertTrue(Perks.get(d, Perk.NATURE_ABSORB) > 0f && com.noirm.senjutsu.Sage.vessel(d), "Jūgo's kin are vessels");
        d.senjutsu().setNatureEnergy(0f);
        for (int i = 0; i < 200; i++) {
            com.noirm.senjutsu.Meditation.tick(jugo, d);
        }
        float after = d.senjutsu().natureEnergy();
        helper.assertTrue(after > 0.5f, "ten seconds without meditating fill it: " + after);
        Player nara = member(helper, "nara");
        data(nara).senjutsu().setNatureEnergy(10f);
        for (int i = 0; i < 200; i++) {
            com.noirm.senjutsu.Meditation.tick(nara, data(nara));
        }
        helper.assertTrue(data(nara).senjutsu().natureEnergy() < 10f, "anyone else's fades");
        // Far past the safe limit: no stone for them.
        d.senjutsu().setNatureEnergy(90f);
        for (int i = 0; i < 40; i++) {
            com.noirm.senjutsu.Sage.tick(jugo, d);
        }
        helper.assertTrue(d.senjutsu().sage().petrification() == 0f && d.senjutsu().natureEnergy() >= 89.9f,
                "held without venting or petrifying: " + d.senjutsu().natureEnergy());
        // Full to the brim: the rage breaks out and the energy drops to the safe limit.
        d.senjutsu().setNatureEnergy(com.noirm.senjutsu.Meditation.NATURE_MAX - 0.001f);
        com.noirm.senjutsu.Meditation.absorb(jugo, d, 1f);
        helper.assertTrue(jugo.hasEffect(MobEffects.DAMAGE_BOOST) && jugo.hasEffect(MobEffects.CONFUSION), "the overflow rage");
        helper.assertTrue(d.senjutsu().natureEnergy() <= com.noirm.senjutsu.Sage.safeLimit(d) + 0.01f,
                "drained back to the safe limit: " + d.senjutsu().natureEnergy());
        helper.assertTrue(com.noirm.senjutsu.Meditation.absorbFactor(helper.getLevel(), helper.absolutePos(new net.minecraft.core.BlockPos(1, 1, 1)), 1f) > 0f,
                "a factor anywhere");
        helper.succeed();
    }

    // ---------------------------------------------------------------- relations

    /** Rivals, the Chinoike grudge, Senju–Uzumaki kin. */
    @GameTest(template = "empty", batch = BATCH)
    public static void rivalsGrudgesAndKin(GameTestHelper helper) {
        helper.assertTrue(Math.abs(ClanRelations.damageBonus("senju", "uchiha") - 0.05f) < 1e-3
                && Math.abs(ClanRelations.damageBonus("uchiha", "senju") - 0.05f) < 1e-3, "Senju and Uchiha: rivals both ways");
        helper.assertTrue(ClanRelations.damageBonus("aburame", "kamizuru") > 0f && ClanRelations.damageBonus("wagarashi", "wasabi") > 0f,
                "the other rivals");
        helper.assertTrue(Math.abs(ClanRelations.damageBonus("chinoike", "uchiha") - 0.15f) < 1e-3, "the Chinoike grudge");
        helper.assertTrue(ClanRelations.damageBonus("uchiha", "chinoike") == 0f, "is one way");
        helper.assertTrue(ClanRelations.damageBonus("nara", "uchiha") == 0f, "no relation, no bonus");
        helper.assertTrue(ClanRelations.between("senju", "uzumaki").stream().anyMatch(r -> r.kind() == ClanRelations.Kind.KIN), "Senju–Uzumaki kin");
        helper.assertTrue(ClanRelations.all().stream().allMatch(r -> r.clans().stream().allMatch(c -> ClanData.canon(c).isPresent())),
                "every relation names real clans");
        helper.succeed();
    }

    /** Ino–Shika–Chō: a Nara fights better with a Yamanaka beside them, better still with an Akimichi too. */
    @GameTest(template = "empty", batch = "noirm_clan_revision_formation")
    public static void inoShikaChoFormation(GameTestHelper helper) {
        java.util.UUID leader = java.util.UUID.randomUUID();
        SparringNinja nara = ninja(helper, "nara", leader, 0.5f);
        helper.assertTrue(ClanRelations.formation(nara).partners() == 0, "alone: no formation");
        SparringNinja yamanaka = ninja(helper, "yamanaka", leader, 1.5f);
        ClanRelations.Formation two = ClanRelations.formation(nara);
        helper.assertTrue(two.partners() == 1 && two.damage() > 0f && two.guard() > 0f, "with a Yamanaka: " + two);
        SparringNinja akimichi = ninja(helper, "akimichi", leader, 2.5f);
        ClanRelations.Formation three = ClanRelations.formation(nara);
        helper.assertTrue(three.partners() == 2 && three.damage() > two.damage(), "the full trio: " + three);
        SparringNinja stranger = ninja(helper, "uchiha", java.util.UUID.randomUUID(), 1.5f);
        helper.assertTrue(ClanCanonEvents.relationMultiplier(nara, stranger) > 1.15f, "the trio hits harder");
        helper.assertTrue(ClanCanonEvents.relationMultiplier(stranger, nara) < 1f, "and takes less");
        List.of(nara, yamanaka, akimichi, stranger).forEach(SparringNinja::discard);
        helper.succeed();
    }

    // ---------------------------------------------------------------- with Bloodlines (power types, relations)

    /** Rivals and grudges are rare pairs; the extras stay in rules.json; specials follow kin and the partnership. */
    @GameTest(template = "empty", batch = BATCH)
    public static void relationsDriveRarePairsAndSpecials(GameTestHelper helper) {
        com.noirm.clan.BloodlineRules rules = com.noirm.clan.BloodlineRules.get();
        helper.assertTrue(rules.rarePair("aburame", "kamizuru").isPresent() && rules.rarePair("wagarashi", "wasabi").isPresent(),
                "every rivals relation is a rare pair");
        helper.assertTrue(rules.rarePair("uchiha", "chinoike").isPresent(), "a grudge is a rare pair");
        helper.assertTrue(Math.abs(rules.rarePair("senju", "uchiha").orElseThrow().keep() - 0.04f) < 1e-4, "Senju–Uchiha keeps its 4%");
        helper.assertTrue(rules.rarePair("uchiha", "hyuga").isPresent() && rules.rarePair("uchiha", "uzumaki").isPresent()
                && rules.rarePair("uzumaki", "senju").isPresent(), "the extra powerful pairs stay");
        helper.assertTrue(rules.rarePair("nara", "inuzuka").isEmpty(), "an ordinary pair isn't rare");
        helper.assertTrue(rules.rarePairs().stream().noneMatch(p -> p.matches("senju", "uchiha")), "rules.json no longer repeats a relation");
        for (String[] pair : new String[][]{{"nara", "yamanaka"}, {"akimichi", "nara"}, {"yamanaka", "akimichi"}}) {
            helper.assertTrue(rules.special(pair[0], pair[1]).map(sp -> sp.id().equals("ino_shika_cho")).orElse(false),
                    "Ino–Shika–Chō special from the partnership: " + pair[0] + "+" + pair[1]);
        }
        helper.assertTrue(rules.special("uzumaki", "senju").map(sp -> sp.id().equals("blood_of_the_first")).orElse(false), "kin keeps its special");
        helper.succeed();
    }

    private static List<com.noirm.clan.Bloodline.PerkPick> secondPicks(com.noirm.clan.Bloodline b) {
        return b.picks().stream().filter(p -> p.source() == com.noirm.clan.Bloodline.SECOND).toList();
    }

    /** A hiden second clan's arts aren't born, but can be taught; a family passes reputation only. */
    @GameTest(template = "empty", batch = BATCH)
    public static void hidenIsTaughtFamilyIsReputation(GameTestHelper helper) {
        RandomSource random = RandomSource.create(7L);
        for (int i = 0; i < 20; i++) {
            com.noirm.clan.Bloodline hiden = com.noirm.clan.Bloodlines.mix(canon("uchiha"), canon("nara"), true, random);
            helper.assertTrue(secondPicks(hiden).isEmpty(), "no Nara art is born: " + secondPicks(hiden));
            com.noirm.clan.Bloodline family = com.noirm.clan.Bloodlines.mix(canon("nara"), canon("sarutobi"), true, random);
            helper.assertTrue(secondPicks(family).stream().allMatch(p -> com.noirm.clan.Bloodlines.REPUTATION.contains(p.key())),
                    "a family passes reputation only: " + secondPicks(family));
            helper.assertTrue(!secondPicks(family).isEmpty(), "and its reputation does pass");
        }
        Player player = helper.makeMockPlayer();
        ShinobiData data = data(player);
        Clan uchiha = canon("uchiha"), nara = canon("nara");
        com.noirm.clan.Bloodline blood = com.noirm.clan.Bloodlines.mix(uchiha, nara, true, random);
        ClanSystem.assign(player, data, uchiha, blood, nara);
        ResourceLocation shadow = Noirm.id("clan/shadow_possession");
        helper.assertTrue(!data.identity().clanJutsu().contains(shadow) && !data.jutsu().knows(shadow), "the shadow art isn't born");
        helper.assertTrue(com.noirm.clan.Bloodlines.teachHiden(player, "nara") >= 1, "a teacher passes it on");
        helper.assertTrue(data.identity().clanJutsu().contains(shadow) && data.jutsu().knows(shadow), "now it's yours");
        helper.assertTrue(com.noirm.clan.Bloodlines.teachHiden(player, "uchiha") == 0, "a bloodline can't be taught");
        helper.succeed();
    }

    /** A partnership's bond comes with the blood, and a half-blood counts as either clan for the formation. */
    @GameTest(template = "empty", batch = "noirm_clan_revision_partners")
    public static void partnershipBondAndHalfBloodFormation(GameTestHelper helper) {
        RandomSource random = RandomSource.create(11L);
        for (int i = 0; i < 20; i++) {
            com.noirm.clan.Bloodline b = com.noirm.clan.Bloodlines.mix(canon("nara"), canon("inuzuka"), true, random);
            helper.assertTrue(secondPicks(b).stream().anyMatch(p -> p.key().equals("hound") && p.kept()), "the Inuzuka hound comes with the blood");
        }
        java.util.UUID leader = java.util.UUID.randomUUID();
        SparringNinja yamanaka = ninja(helper, "yamanaka", leader, 0.5f);
        SparringNinja half = ninja(helper, "uchiha", leader, 1.5f);
        half.joinLineage(com.noirm.clan.Bloodlines.mix(canon("uchiha"), canon("akimichi"), true, random));
        helper.assertTrue(ClanRelations.bloodsOf(half).contains("akimichi"), "the half-blood carries Akimichi blood: " + ClanRelations.bloodsOf(half));
        helper.assertTrue(ClanRelations.formation(yamanaka).partners() == 1, "and counts as an Akimichi beside a Yamanaka");
        List.of(yamanaka, half).forEach(SparringNinja::discard);
        helper.succeed();
    }

    private static SparringNinja ninja(GameTestHelper helper, String clan, java.util.UUID leader, float z) {
        SparringNinja ninja = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 1.5f, 1f, z);
        ninja.joinClan(canon(clan));
        ninja.sealBeast(0);
        ninja.joinCrew(leader);
        return ninja;
    }
}
