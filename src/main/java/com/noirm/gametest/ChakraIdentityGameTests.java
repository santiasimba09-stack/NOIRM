package com.noirm.gametest;

import com.mojang.authlib.GameProfile;
import com.noirm.Noirm;
import com.noirm.chakra.ChakraColours;
import com.noirm.chakra.ChakraEvents;
import com.noirm.chakra.ChakraIdentity;
import com.noirm.chakra.ChakraLooks;
import com.noirm.clan.Nature;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.jutsu.JutsuData;
import com.noirm.jutsu.JutsuDefinition;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import com.noirm.traits.NpcTalents;
import com.noirm.traits.Perk;
import com.noirm.traits.Perks;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Chakra identity (docs/WAVE_UNIQUE_RUNS.md, wave 5): the textures and qualities load, rolls follow natures and rare
 * colours are rare, the small perks count, nature strengths scale jutsu, hatred and peace move the shade and turn
 * the quality, ninjas remember your chakra and sensors feel them come, NPCs carry one, and the commands.
 */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ChakraIdentityGameTests {
    private ChakraIdentityGameTests() {}

    private static FakePlayer player(GameTestHelper helper, String name) {
        TestKit.floor(helper);
        FakePlayer p = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        p.moveTo(at.x, at.y, at.z, 0f, 90f);
        return p;
    }

    private static ShinobiData data(FakePlayer p) {
        return ShinobiCapability.get(p).orElseThrow();
    }

    private static boolean near(float a, float b) {
        return Math.abs(a - b) < 0.0005f;
    }

    @GameTest(template = "empty", batch = "noirm_chakra")
    public static void everyTextureAndQualityLoads(GameTestHelper helper) {
        helper.assertTrue(ChakraLooks.textures().size() == 9 && ChakraLooks.qualities().size() == 4,
                "nine textures, four qualities: " + ChakraLooks.textures().keySet() + " " + ChakraLooks.qualities().keySet());
        for (String q : List.of("thin", "dense", "dark", "pure")) {
            helper.assertTrue(ChakraLooks.quality(q).isPresent(), "quality " + q);
        }
        long rare = ChakraLooks.textures().values().stream().filter(ChakraLooks.Texture::rare).count();
        helper.assertTrue(rare == 3, "three rare textures: " + rare);
        ChakraLooks.textures().forEach((id, t) -> {
            helper.assertTrue(!t.rare() || t.colour() != 0, id + " brings its colour");
            t.modifiers().keySet().forEach(k -> helper.assertTrue(Perk.byKey(k) != null, id + ": a real perk " + k));
        });
        helper.assertTrue("black".equals(ChakraColours.name(ChakraLooks.texture("abyssal").orElseThrow().colour()))
                && "white".equals(ChakraColours.name(ChakraLooks.texture("radiant").orElseThrow().colour()))
                && "gold".equals(ChakraColours.name(ChakraLooks.texture("regal").orElseThrow().colour())), "black, white and gold");
        helper.assertTrue("blue".equals(ChakraColours.name(0x3A8CFF)) && "red".equals(ChakraColours.name(0xFF3A2A)), "colour names");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_chakra")
    public static void rollsFollowNaturesAndRareColoursAreRare(GameTestHelper helper) {
        RandomSource r = RandomSource.create(5);
        Map<String, Integer> textures = new HashMap<>(), qualities = new HashMap<>();
        int rare = 0, weak = 0, strong = 0, n = 3000;
        for (int i = 0; i < n; i++) {
            ChakraIdentity id = new ChakraIdentity();
            id.roll(r, Map.of(Nature.LIGHTNING, 1.5f));
            textures.merge(id.texture(), 1, Integer::sum);
            qualities.merge(id.quality(), 1, Integer::sum);
            if (id.color() != 0) {
                rare++;
            }
            weak += id.strength(Nature.LIGHTNING) < 0 ? 1 : 0;
            strong += id.strength(Nature.LIGHTNING) > 0 ? 1 : 0;
        }
        String top = textures.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse("");
        helper.assertTrue("electric".equals(top), "lightning leans electric: " + textures);
        helper.assertTrue(rare > 30 && rare < 200, "about 3 % rare colours: " + rare);
        helper.assertTrue(qualities.size() == 4, "all four qualities come up: " + qualities);
        helper.assertTrue(weak > n * 0.18 && weak < n * 0.32 && strong > n * 0.18 && strong < n * 0.32, "a quarter weak, a quarter strong: " + weak + "/" + strong);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_chakra")
    public static void textureAndQualityCarrySmallPerks(GameTestHelper helper) {
        FakePlayer p = player(helper, "noirm_chakra_perks");
        ShinobiData data = data(p);
        float power = Perks.totals(data).getOrDefault(Perk.JUTSU_POWER, 0f);
        float cost = Perks.totals(data).getOrDefault(Perk.JUTSU_COST, 0f);
        data.chakraIdentity().setTexture("smooth");
        data.chakraIdentity().setQuality("dense");
        EnumMap<Perk, Float> after = Perks.totals(data);
        helper.assertTrue(near(after.getOrDefault(Perk.JUTSU_POWER, 0f) - power, 0.06f), "dense: +6 % jutsu power: " + after);
        helper.assertTrue(near(after.getOrDefault(Perk.JUTSU_COST, 0f) - cost, 0.01f), "smooth -3 % and dense +4 % cost: " + after);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_chakra")
    public static void natureStrengthScalesJutsu(GameTestHelper helper) {
        FakePlayer p = player(helper, "noirm_chakra_strength");
        ShinobiData data = data(p);
        ResourceLocation id = Noirm.id("katon/ember_net");
        JutsuDefinition def = JutsuData.get(id);
        helper.assertTrue(def != null && def.nature().orElse(null) == Nature.FIRE, "a fire jutsu");
        data.identity().addNature(Nature.FIRE, 1.5f);
        float base = JutsuCaster.affinity(p, id, def);
        data.chakraIdentity().setTexture("warm"); // rolled now
        data.chakraIdentity().setStrength(Nature.FIRE, 1);
        helper.assertTrue(near(JutsuCaster.affinity(p, id, def), base * ChakraIdentity.STRONG), "strong: ×1.15 (" + JutsuCaster.affinity(p, id, def) + ")");
        data.chakraIdentity().setStrength(Nature.FIRE, -1);
        helper.assertTrue(near(JutsuCaster.affinity(p, id, def), base * ChakraIdentity.WEAK), "weak: ×0.85");
        data.chakraIdentity().setStrength(Nature.FIRE, 0);
        helper.assertTrue(near(JutsuCaster.affinity(p, id, def), base), "normal: as before");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_chakra")
    public static void hatredDarkensAndPeaceBrightens(GameTestHelper helper) {
        FakePlayer p = player(helper, "noirm_chakra_shade");
        ShinobiData data = data(p);
        data.identity().setChakraColor(0x3A8CFF);
        data.chakraIdentity().setTexture("cold");
        data.chakraIdentity().setQuality("thin");
        int even = ChakraIdentity.displayColor(data);
        ChakraEvents.shift(p, data, ChakraEvents.MANGEKYO * 3);
        helper.assertTrue(ChakraLooks.DARK.equals(data.chakraIdentity().quality()), "hatred past -60: dark (" + data.chakraIdentity().shade() + ")");
        int dark = ChakraIdentity.displayColor(data);
        helper.assertTrue(brightness(dark) < brightness(even), "the colour darkens: " + Integer.toHexString(dark));
        ChakraEvents.shift(p, data, 60f);
        helper.assertTrue("thin".equals(data.chakraIdentity().quality()), "back past -30: thin again (" + data.chakraIdentity().shade() + ")");
        ChakraEvents.shift(p, data, ChakraEvents.DARK_SELF_ACCEPTED * 3);
        helper.assertTrue(ChakraLooks.PURE.equals(data.chakraIdentity().quality()) && brightness(ChakraIdentity.displayColor(data)) > brightness(even),
                "peace past 60: pure and brighter");
        helper.assertTrue(data.chakraIdentity().shade() <= ChakraIdentity.MAX_SHADE, "capped");
        helper.succeed();
    }

    private static int brightness(int rgb) {
        return ((rgb >> 16) & 0xFF) + ((rgb >> 8) & 0xFF) + (rgb & 0xFF);
    }

    @GameTest(template = "empty", batch = "noirm_chakra_signature")
    public static void ninjasRememberYourChakra(GameTestHelper helper) {
        FakePlayer p = player(helper, "noirm_chakra_sig");
        ShinobiData data = data(p);
        data.chakraIdentity().setTexture("jagged");
        data.chakraIdentity().setQuality("dense");
        SparringNinja known = helper.spawn(NoirmEntities.SPARRING_NINJA.get(), new Vec3(1.5, 1, 1.5));
        SparringNinja sensor = helper.spawn(NoirmEntities.SPARRING_NINJA.get(), new Vec3(0.5, 1, 0.5));
        SparringNinja plain = helper.spawn(NoirmEntities.SPARRING_NINJA.get(), new Vec3(2.5, 1, 2.5));
        for (SparringNinja n : List.of(known, sensor, plain)) {
            n.setNoAi(true);
        }
        NpcTalents.set(sensor, List.of("chakra_sensor"));
        NpcTalents.set(plain, List.of());
        ChakraEvents.meet(p, known);
        helper.assertTrue(ChakraEvents.knows(known, p) && data.chakraIdentity().known().contains(known.getUUID()), "both remember the fight");
        helper.assertTrue(ChakraEvents.recognise(known, p) != null, "the ninja names your chakra");
        helper.assertTrue(ChakraEvents.recognise(known, p) == null, "once a minute at most");
        helper.assertTrue(ChakraEvents.recognise(sensor, p) != null, "a sensor describes a stranger's chakra");
        helper.assertTrue(ChakraEvents.recognise(plain, p) == null, "anyone else says nothing");
        helper.assertTrue(ChakraEvents.sense(p, data, 16f) == 1, "a sensor feels the ninja it knows come");
        helper.assertTrue(ChakraEvents.sense(p, data, 16f) == 0, "only once while it stays");
        for (SparringNinja n : List.of(known, sensor, plain)) {
            n.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_chakra_signature")
    public static void ninjasCarryAnIdentityToo(GameTestHelper helper) {
        TestKit.floor(helper);
        SparringNinja n = helper.spawn(NoirmEntities.SPARRING_NINJA.get(), new Vec3(1.5, 1, 1.5));
        n.setNoAi(true);
        helper.assertTrue(ChakraIdentity.of((net.minecraft.world.entity.LivingEntity) n) == null, "test ninjas don't roll by themselves");
        float before = Perks.totals(n).getOrDefault(Perk.PERCEPTION, 0f);
        ChakraIdentity id = new ChakraIdentity();
        id.roll(RandomSource.create(3), Map.of(Nature.FIRE, 1.5f));
        id.setTexture("electric");
        id.setColor(0xFFC830);
        ChakraIdentity.save(n, id);
        helper.assertTrue(ChakraIdentity.of((net.minecraft.world.entity.LivingEntity) n) != null && "electric".equals(ChakraIdentity.of(n).texture()),
                "it keeps one in its data");
        helper.assertTrue(ChakraIdentity.displayColor(n) != 0, "its colour shows: " + Integer.toHexString(ChakraIdentity.displayColor(n)));
        helper.assertTrue(Perks.totals(n).getOrDefault(Perk.PERCEPTION, 0f) > before, "and its texture counts");
        helper.assertTrue(ChakraIdentity.describe(n).getString().length() > 3, "sensing can describe it");
        n.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_chakra_command", timeoutTicks = 60)
    public static void chakraCommandsDoWhatTheySay(GameTestHelper helper) {
        FakePlayer p = player(helper, "noirm_chakra_cmd");
        ShinobiData data = data(p);
        CommandSourceStack source = p.createCommandSourceStack().withPermission(4).withSuppressedOutput();
        var dispatcher = helper.getLevel().getServer().getCommands().getDispatcher();
        try {
            dispatcher.execute("noirm chakra texture electric", source);
            helper.assertTrue(data.chakraIdentity().rolled() && "electric".equals(data.chakraIdentity().texture()), "texture (and a roll first)");
            dispatcher.execute("noirm chakra quality pure", source);
            helper.assertTrue("pure".equals(data.chakraIdentity().quality()), "quality");
            dispatcher.execute("noirm chakra colour crimson", source);
            helper.assertTrue("crimson".equals(ChakraColours.name(data.identity().chakraColor())), "colour by name");
            dispatcher.execute("noirm chakra colour 22cc88", source);
            helper.assertTrue(data.identity().chakraColor() == 0x22CC88, "colour by RRGGBB");
            dispatcher.execute("noirm chakra shade -70", source);
            helper.assertTrue(near(data.chakraIdentity().shade(), -70f) && "dark".equals(data.chakraIdentity().quality()), "shade turns the quality");
            dispatcher.execute("noirm chakra strength fire strong", source);
            helper.assertTrue(data.chakraIdentity().strength(Nature.FIRE) == 1, "strength");
            dispatcher.execute("noirm chakra texture regal", source);
            helper.assertTrue(data.identity().chakraColor() == 0xFFC830, "a rare texture brings its gold");
            dispatcher.execute("noirm chakra reroll", source);
            dispatcher.execute("noirm chakra", source);
            dispatcher.execute("noirm chakra list", source);
            dispatcher.execute("noirm chakra sense", source);
        } catch (Exception e) {
            throw new IllegalStateException("a /noirm chakra command failed: " + e.getMessage(), e);
        }
        helper.succeed();
    }
}
