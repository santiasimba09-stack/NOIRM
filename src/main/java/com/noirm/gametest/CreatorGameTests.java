package com.noirm.gametest;

import com.mojang.authlib.GameProfile;
import com.noirm.Noirm;
import com.noirm.clan.Clan;
import com.noirm.clan.WorldClans;
import com.noirm.creator.CharacterCreator;
import com.noirm.creator.CreatorData;
import com.noirm.creator.GeneticRoll;
import com.noirm.creator.PlayerLook;
import com.noirm.player.ShinobiCapability;
import com.noirm.living.origin.Birthplace;
import com.noirm.player.ShinobiData;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** Character creation: the clan rolls, the stats they give, height and the hitbox, saving looks, the hold. */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CreatorGameTests {
    private CreatorGameTests() {}

    /** A fresh fake (server) player in the test area: never logged in, so never held by itself. */
    private static FakePlayer newcomer(GameTestHelper helper) {
        FakePlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "noirm_newcomer"));
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        player.moveTo(at.x, at.y, at.z, 0f, 0f);
        return player;
    }

    private static ShinobiData data(FakePlayer player) {
        return ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
    }

    /** Five clan rolls in all (one, then four rerolls); every roll stays pickable and comes from the world's clan list. */
    @GameTest(template = "empty", batch = "noirm_creator")
    public static void rollsAreLimitedToFiveInAll(GameTestHelper helper) {
        FakePlayer player = newcomer(helper);
        ShinobiData data = data(player);
        CharacterCreator.beginFirstJoin(player, data);
        CreatorData creator = data.creator();
        helper.assertTrue(creator.mode() == CreatorData.Mode.FIRST_JOIN, "the screen opens for a newcomer");
        helper.assertTrue(creator.rolls().size() == 1, "the first roll is given");
        helper.assertTrue(data.identity().isAssigned(), "the first roll's clan is applied straight away");
        for (int i = 0; i < CharacterCreator.MAX_REROLLS; i++) {
            helper.assertTrue(CharacterCreator.reroll(player, data), "reroll " + (i + 1) + " is allowed");
        }
        helper.assertFalse(CharacterCreator.reroll(player, data), "a fifth reroll is refused");
        helper.assertTrue(CharacterCreator.MAX_ROLLS == 5 && creator.rolls().size() == 5, "five rolls seen");
        helper.assertTrue(creator.rerollsLeft() == 0, "none left");
        helper.assertTrue(creator.chosen() == 4, "the newest roll is picked by default");
        helper.assertTrue(CharacterCreator.choose(player, data, 1), "an earlier roll can be picked");
        helper.assertFalse(CharacterCreator.choose(player, data, 5), "a roll that doesn't exist can't");
        WorldClans clans = WorldClans.get(helper.getLevel().getServer());
        for (GeneticRoll roll : creator.rolls()) {
            helper.assertTrue(clans.find(roll.clanId()).isPresent(), "roll clan " + roll.clanId() + " is in the world's list");
        }
        helper.succeed();
    }

    /** One of two clans kept: the other changes, for two rolls; side, numbers and gifts stay. A pure child has nothing to keep. */
    @GameTest(template = "empty", batch = "noirm_creator")
    public static void aKeptClanStaysAndCostsTwoRolls(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        WorldClans clans = WorldClans.get(server);
        var uchiha = clans.find("uchiha").orElseThrow();
        var hoshigaki = clans.find("hoshigaki").orElseThrow();
        for (boolean keepSecond : new boolean[] {false, true}) {
            FakePlayer player = newcomer(helper);
            ShinobiData data = data(player);
            CharacterCreator.beginFirstJoin(player, data);
            CreatorData creator = data.creator();
            creator.addRoll(new GeneticRoll("uchiha", 9, 8, 7, 6, 5, java.util.List.of("prodigy"),
                    com.noirm.clan.Bloodlines.mix(uchiha, hoshigaki, false, player.getRandom())));
            creator.setChosen(1);
            int spins = CharacterCreator.MAX_REROLLS / CharacterCreator.LOCKED_SPIN_COST;
            for (int i = 1; i <= spins; i++) {
                GeneticRoll before = creator.chosenRoll();
                helper.assertTrue(CharacterCreator.rerollPartner(player, data, keepSecond), "locked spin " + i);
                GeneticRoll now = creator.chosenRoll();
                helper.assertTrue(creator.rerollsLeft() + creator.sharedLeft() == CharacterCreator.MAX_REROLLS - i * CharacterCreator.LOCKED_SPIN_COST, "two rolls gone");
                String stays = keepSecond ? now.blood().second() : now.blood().dominant();
                String other = keepSecond ? now.blood().dominant() : now.blood().second();
                String was = keepSecond ? before.blood().dominant() : before.blood().second();
                helper.assertTrue(stays.equals(keepSecond ? "hoshigaki" : "uchiha"), "the kept clan stays, on its side: " + stays);
                helper.assertTrue(!other.isEmpty() && !other.equals(was) && !other.equals(stays), "the other is new: " + was + " -> " + other);
                helper.assertTrue(now.clanId().equals(now.blood().dominant()) && !now.blood().fatherDominant(), "the parents keep their sides");
                helper.assertTrue(java.util.Arrays.equals(before.stats(), now.stats()) && now.talents().equals(before.talents()), "numbers and gifts stay");
            }
            helper.assertFalse(CharacterCreator.rerollPartner(player, data, keepSecond), "no rolls left");
            helper.assertTrue(CharacterCreator.choose(player, data, 1), "the first pair can still be taken back");
        }
        FakePlayer pure = newcomer(helper);
        CharacterCreator.beginFirstJoin(pure, data(pure));
        data(pure).creator().addRoll(new GeneticRoll("uchiha", 9, 8, 7, 6, 5, java.util.List.of(), com.noirm.clan.Bloodlines.rolledPure(uchiha, pure.getRandom())));
        data(pure).creator().setChosen(1);
        helper.assertFalse(CharacterCreator.rerollPartner(pure, data(pure), false), "one clan only: nothing to keep");
        helper.succeed();
    }

    /** Finishing keeps the chosen roll: its clan and its stats; the screen closes and the hold ends. */
    @GameTest(template = "empty", batch = "noirm_creator")
    public static void chosenRollIsApplied(GameTestHelper helper) {
        FakePlayer player = newcomer(helper);
        ShinobiData data = data(player);
        CharacterCreator.beginFirstJoin(player, data);
        CharacterCreator.reroll(player, data);
        CharacterCreator.reroll(player, data);
        CharacterCreator.choose(player, data, 0);
        GeneticRoll kept = data.creator().rolls().get(0);
        Clan clan = CharacterCreator.clanOf(helper.getLevel().getServer(), kept).orElseThrow();
        float[] expected = CharacterCreator.finalStats(kept, clan);
        PlayerLook look = PlayerLook.random(RandomSource.create(7));
        helper.assertTrue(CharacterCreator.finish(player, data, look), "finish works");
        helper.assertTrue(data.identity().clanId().equals(kept.clanId()), "joined the kept roll's clan " + kept.clanId()
                + ", got " + data.identity().clanId());
        helper.assertTrue(data.getReserves() == expected[0] && data.getTaijutsu() == expected[1] && data.getSpeed() == expected[2]
                && data.getControl() == expected[3] && data.getWillpower() == expected[4], "the kept roll's stats are set");
        helper.assertTrue(data.creator().mode() == CreatorData.Mode.NONE, "the screen closed");
        helper.assertFalse(data.creator().held(), "no longer held");
        helper.assertTrue(look.equals(data.creator().look()), "the look was saved");
        helper.assertFalse(CharacterCreator.reroll(player, data), "no rerolls once finished");
        helper.succeed();
    }

    /** Blank stats are rolled within bounds; traits only ever add, by at most the clan bonus and trait bonuses. */
    @GameTest(template = "empty", batch = "noirm_creator")
    public static void statsAreRandomizedWithinBounds(GameTestHelper helper) {
        FakePlayer player = newcomer(helper);
        boolean varied = false;
        int first = -1;
        for (int i = 0; i < 60; i++) {
            GeneticRoll roll = CharacterCreator.roll(player);
            Clan clan = CharacterCreator.clanOf(helper.getLevel().getServer(), roll).orElseThrow();
            int[] base = roll.stats();
            float[] stats = CharacterCreator.finalStats(roll, clan);
            for (int s = 0; s < 5; s++) {
                helper.assertTrue(base[s] >= CharacterCreator.STAT_MIN && base[s] <= CharacterCreator.STAT_MAX,
                        "rolled stat " + s + " = " + base[s] + " is within bounds");
                // the clan's and the talents' starting stats (perks, docs/CLANS.md) come on top, up or down
                com.noirm.traits.Perk start = new com.noirm.traits.Perk[]{com.noirm.traits.Perk.START_RESERVES, com.noirm.traits.Perk.START_TAIJUTSU,
                        com.noirm.traits.Perk.START_SPEED, com.noirm.traits.Perk.START_CONTROL, com.noirm.traits.Perk.START_WILLPOWER}[s];
                float perk = com.noirm.traits.Perks.resolve(CharacterCreator.bloodPerks(roll, clan), roll.talents()).getOrDefault(start, 0f);
                float bonus = stats[s] - base[s] - perk;
                helper.assertTrue(bonus >= -0.001f && bonus <= 3 + Math.max(clan.speedBonus(), clan.taijutsuBonus()) + 0.001f, // traits: the blood's (docs/WAVE_UNIQUE.md)
                        "traits add a small bonus to stat " + s + ": +" + bonus);
            }
            if (first < 0) {
                first = base[0];
            } else if (base[0] != first) {
                varied = true;
            }
        }
        helper.assertTrue(varied, "the rolls are random");
        // Applying a roll sets exactly its stats; vitality stays at the default.
        ShinobiData data = data(player);
        GeneticRoll roll = new GeneticRoll(com.noirm.gametest.TestClans.PLAIN.id(), 8, 9, 10, 11, 12);
        WorldClans clans = WorldClans.get(helper.getLevel().getServer());
        if (clans.find(roll.clanId()).isEmpty()) {
            roll = new GeneticRoll(clans.allClans().get(0).id(), 8, 9, 10, 11, 12);
        }
        Clan clan = clans.find(roll.clanId()).orElseThrow();
        CharacterCreator.apply(player, data, roll);
        float[] stats = CharacterCreator.finalStats(roll, clan);
        helper.assertTrue(data.getReserves() == stats[0] && data.getWillpower() == stats[4], "apply sets the stats");
        helper.assertTrue(data.getVitality() == ShinobiData.DEFAULT_STAT, "vitality isn't rolled");
        helper.succeed();
    }

    /** Height 0.80–1.25 scales the hitbox and the eyes, but nobody gets too tall for a door (0.60.0); values outside are clamped. */
    @GameTest(template = "empty", batch = "noirm_creator")
    public static void heightScalesTheHitbox(GameTestHelper helper) {
        FakePlayer player = newcomer(helper);
        ShinobiData data = data(player);
        player.refreshDimensions();
        float baseHeight = player.getBbHeight();
        float baseWidth = player.getBbWidth();
        float baseEyes = player.getEyeHeight();
        CharacterCreator.setLook(player, data, new PlayerLook().setHeight(1.15f));
        helper.assertTrue(Math.abs(player.getBbHeight() - com.noirm.creator.Stature.TALLEST_BOX) < 0.01f, "tall: hitbox " + player.getBbHeight());
        helper.assertTrue(Math.abs(player.getBbWidth() - baseWidth * 1.15f) < 0.01f, "tall: wider too");
        helper.assertTrue(Math.abs(player.getEyeHeight() - com.noirm.creator.Stature.HIGHEST_EYES) < 0.01f, "tall: eyes " + player.getEyeHeight());
        CharacterCreator.setLook(player, data, new PlayerLook().setHeight(1.05f));
        helper.assertTrue(Math.abs(player.getBbHeight() - baseHeight * 1.05f) < 0.01f && Math.abs(player.getEyeHeight() - baseEyes * 1.05f) < 0.01f, "a little taller: all of it");
        CharacterCreator.setLook(player, data, new PlayerLook().setHeight(0.85f));
        helper.assertTrue(Math.abs(player.getBbHeight() - baseHeight * 0.85f) < 0.01f, "short: hitbox " + player.getBbHeight());
        helper.assertTrue(Math.abs(player.getEyeHeight() - baseEyes * 0.85f) < 0.01f, "short: eyes");
        helper.assertTrue(new PlayerLook().setHeight(3f).height() == PlayerLook.MAX_HEIGHT, "too tall is clamped");
        helper.assertTrue(new PlayerLook().setHeight(0.1f).height() == PlayerLook.MIN_HEIGHT, "too short is clamped");
        helper.assertTrue(new PlayerLook().setHeight(Float.NaN).height() == 1f, "nonsense is ignored");
        CharacterCreator.setLook(player, data, null);
        helper.assertTrue(Math.abs(player.getBbHeight() - baseHeight) < 0.001f, "no look: normal size again");
        helper.succeed();
    }

    /** A look survives saving (light NBT ids), the player's whole save and the network packet. */
    @GameTest(template = "empty", batch = "noirm_creator")
    public static void looksSaveAndLoad(GameTestHelper helper) {
        RandomSource random = RandomSource.create(42);
        for (int i = 0; i < 20; i++) {
            PlayerLook look = PlayerLook.random(random);
            helper.assertTrue(PlayerLook.load(look.save()).equals(look), "NBT round trip " + look);
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            look.encode(buf);
            helper.assertTrue(buf.readableBytes() < 128, "the packet is small (a byte per part and slider, 3 per colour): " + buf.readableBytes() + " bytes");
            helper.assertTrue(PlayerLook.decode(buf).equals(look), "packet round trip");
        }
        // Unknown ids (an option removed in a later version) fall back instead of failing.
        net.minecraft.nbt.CompoundTag tag = new PlayerLook().save();
        tag.putString("hair", "no_such_style");
        helper.assertTrue(PlayerLook.load(tag).get(PlayerLook.Slot.HAIR) == 0, "unknown ids fall back to the first option");
        // Through the whole player save (and a respawn copy).
        FakePlayer player = newcomer(helper);
        ShinobiData data = data(player);
        PlayerLook look = PlayerLook.random(random).setHeight(0.9f);
        data.creator().setLook(look);
        ShinobiData copy = new ShinobiData();
        copy.load(data.save());
        helper.assertTrue(look.equals(copy.creator().look()), "the look is part of the player's save");
        helper.succeed();
    }

    /** A newcomer is held: put back in place, can't be hurt or hurt anything, until they finish. */
    @GameTest(template = "empty", batch = "noirm_creator")
    public static void newcomerIsHeldUntilDone(GameTestHelper helper) {
        FakePlayer player = newcomer(helper);
        ShinobiData data = data(player);
        helper.assertFalse(CharacterCreator.isHeld(player), "a fake player that never logged in isn't held");
        Vec3 spot = player.position();
        CharacterCreator.beginFirstJoin(player, data);
        helper.assertTrue(CharacterCreator.isHeld(player), "held while creating");
        player.setPos(spot.x + 2, spot.y + 1, spot.z);
        player.setDeltaMovement(0, 1, 0);
        CharacterCreator.enforceHold(player, data.creator());
        helper.assertTrue(player.position().distanceTo(spot) < 0.01, "put back on the spot: " + player.position());
        helper.assertTrue(player.getDeltaMovement().lengthSqr() == 0, "no momentum");
        Pig pig = EntityType.PIG.create(helper.getLevel());
        helper.assertFalse(ForgeHooks.onLivingAttack(pig, player.damageSources().playerAttack(player), 4f), "can't hit anything while held");
        helper.assertFalse(ForgeHooks.onPlayerAttack(player, player.damageSources().generic(), 4f), "can't be hurt while held");
        helper.assertFalse(CharacterCreator.cancel(player, data), "a newcomer can't cancel creation");
        helper.assertTrue(CharacterCreator.skip(player, data), "finishing (skip) works");
        helper.assertFalse(data.creator().held(), "the creator is done with them");
        for (int i = 0; i < 1300 && Birthplace.onTheWay(player); i++) { // a far origin whose land isn't made yet: they are kept safe until they arrive
            Birthplace.tick(player, data.creator());
        }
        helper.assertFalse(CharacterCreator.isHeld(player), "free once they have arrived");
        helper.assertTrue(data.creator().hasLook(), "skip keeps a look");
        helper.assertTrue(ForgeHooks.onLivingAttack(pig, player.damageSources().playerAttack(player), 4f), "can fight again");
        // Reopening for appearance only: not held, the clan stays.
        String clan = data.identity().clanId();
        CharacterCreator.open(player, data, false);
        helper.assertTrue(data.creator().mode() == CreatorData.Mode.APPEARANCE, "appearance mode");
        helper.assertFalse(CharacterCreator.isHeld(player), "appearance mode never holds");
        helper.assertFalse(CharacterCreator.reroll(player, data), "no rerolls in appearance mode");
        helper.assertTrue(CharacterCreator.finish(player, data, new PlayerLook().setHeight(1.1f)), "save the new look");
        helper.assertTrue(data.identity().clanId().equals(clan), "the clan stayed");
        helper.assertTrue(Math.abs(data.creator().height() - 1.1f) < 0.001f, "the new height was saved");
        if (pig != null) {
            pig.discard();
        }
        helper.succeed();
    }

    /** The gamerule is on by default; the screen's option tables are sane. */
    @GameTest(template = "empty", batch = "noirm_creator")
    public static void creationIsOnByDefault(GameTestHelper helper) {
        helper.assertTrue(CharacterCreator.enabled(helper.getLevel().getServer()), "noirmCharacterCreation defaults to true");
        for (PlayerLook.Slot slot : PlayerLook.Slot.values()) {
            // top, bottom and feet are retired (clothes are gear now) and keep a single "nothing" option
            boolean retired = slot == PlayerLook.Slot.TOP || slot == PlayerLook.Slot.BOTTOM || slot == PlayerLook.Slot.FEET;
            helper.assertTrue(slot.size() >= (retired ? 1 : 2) && slot.size() <= 127, slot.key() + " has options");
        }
        List<String> hair = List.of("spiky", "long", "none");
        hair.forEach(h -> helper.assertTrue(PlayerLook.Slot.HAIR.indexOf(h) >= 0, "hair option " + h));
        helper.succeed();
    }

    /** New characters start in just their underwear: no top, no bottom, bare feet (clothes are gear). */
    @GameTest(template = "empty", batch = "noirm_creator")
    public static void newCharactersStartInUnderwear(GameTestHelper helper) {
        RandomSource random = RandomSource.create(5);
        java.util.List<PlayerLook> looks = new java.util.ArrayList<>();
        looks.add(new PlayerLook());
        for (int i = 0; i < 60; i++) {
            looks.add(PlayerLook.random(random));
        }
        FakePlayer player = newcomer(helper);
        ShinobiData data = data(player);
        CharacterCreator.beginFirstJoin(player, data);
        helper.assertTrue(data.creator().hasLook(), "a newcomer gets a starting look");
        looks.add(data.creator().look());
        for (PlayerLook look : looks) {
            helper.assertTrue(look.id(PlayerLook.Slot.TOP).equals("none") && look.id(PlayerLook.Slot.BOTTOM).equals("none")
                    && look.id(PlayerLook.Slot.FEET).equals("bare"), "no clothes on a new look: " + look);
            // the default underwear: black boxers (the owner's pick)
            helper.assertTrue(look.id(PlayerLook.Slot.UNDERWEAR).equals("boxers"), "new looks wear boxers: " + look);
            helper.assertTrue(look.color(PlayerLook.Tone.UNDERWEAR) == 0x1A1A1E, "the boxers are black: " + look);
        }
        helper.succeed();
    }

    /** A look saved before characters started in underwear (with base clothes) loads without them, the rest kept. */
    @GameTest(template = "empty", batch = "noirm_creator")
    public static void oldLooksWithClothesLoadInUnderwear(GameTestHelper helper) {
        net.minecraft.nbt.CompoundTag tag = new PlayerLook().save();
        tag.putString("top", "turtleneck");
        tag.putString("bottom", "long");
        tag.putString("feet", "sandals");
        tag.putString("eyes", "sharp");
        tag.putString("hair", "spiky");
        tag.putString("underwear", "fundoshi");
        tag.putInt("top_color", 0x3E7A2E);
        PlayerLook look = PlayerLook.load(tag);
        helper.assertTrue(look.id(PlayerLook.Slot.TOP).equals("none"), "the old top is dropped");
        helper.assertTrue(look.id(PlayerLook.Slot.BOTTOM).equals("none"), "the old pants are dropped");
        helper.assertTrue(look.id(PlayerLook.Slot.FEET).equals("bare"), "the old sandals are dropped");
        helper.assertTrue(look.id(PlayerLook.Slot.EYES).equals("sharp") && look.id(PlayerLook.Slot.HAIR).equals("spiky")
                && look.id(PlayerLook.Slot.UNDERWEAR).equals("fundoshi"), "everything else is kept");
        helper.succeed();
    }

    /**
     * Every ninja of every clan (and every fixed look) has art for all of it: each part image exists at 8 pixels per model pixel,
     * each eye, brow, nose and mouth has its shape. (Players' choices: {@link CreatorWaveGameTests}.)
     */
    @GameTest(template = "empty", batch = "noirm_creator")
    public static void everyNinjaLookHasItsArt(GameTestHelper helper) {
        java.util.Set<String> parts = new java.util.TreeSet<>();
        java.util.List<String> folders = new java.util.ArrayList<>(com.noirm.entity.NinjaLook.FOLDERS);
        folders.addAll(com.noirm.entity.NinjaLook.FIXED_FOLDERS);
        folders.add(com.noirm.entity.NinjaLook.SHROUD);
        RandomSource random = RandomSource.create(5);
        for (String folder : folders) {
            for (int i = 0; i < 80; i++) {
                String key = com.noirm.entity.NinjaLook.key(folder, random.nextLong() >>> 16);
                com.noirm.creator.Portrait who = com.noirm.creator.LookLayers.portrait(com.noirm.entity.NinjaLook.decode(key));
                who.layers.forEach(l -> parts.add(l.part()));
                helper.assertTrue(com.noirm.creator.FacePaint.has("eyes", who.face.eyes) && com.noirm.creator.FacePaint.has("brows", who.face.brows)
                        && com.noirm.creator.FacePaint.has("noses", who.face.nose) && com.noirm.creator.FacePaint.has("mouths", who.face.mouth), "a drawn face for " + key);
                helper.assertTrue(who.hair.equals("none") || com.noirm.creator.HairStyles.get(who.hair) != null, "hair for " + key);
            }
        }
        for (String part : parts) {
            int[] size = pngSize("/assets/noirm/textures/entity/look/" + part + ".png");
            helper.assertTrue(size != null, "the part " + part + " exists");
            helper.assertTrue(size[0] == com.noirm.creator.SkinPaint.SIZE && size[1] == com.noirm.creator.SkinPaint.SIZE, part + " is " + size[0] + "x" + size[1]);
        }
        helper.succeed();
    }

    /** Ninja differ: many hairstyles, men and women, beards on men only, builds; whoever is known keeps their first features; a clan keeps its traits. */
    @GameTest(template = "empty", batch = "noirm_creator")
    public static void ninjaLooksVary(GameTestHelper helper) {
        RandomSource random = RandomSource.create(11);
        java.util.Set<String> hair = new java.util.HashSet<>();
        java.util.Set<String> faces = new java.util.HashSet<>();
        int women = 0;
        int beards = 0;
        for (int i = 0; i < 600; i++) {
            com.noirm.entity.NinjaLook.Features f = com.noirm.entity.NinjaLook.decode(com.noirm.entity.NinjaLook.key("generic", random.nextLong() >>> 16));
            boolean woman = f.get("frame").equals("feminine");
            boolean beard = !f.get("beard").equals("none");
            women += woman ? 1 : 0;
            beards += beard ? 1 : 0;
            helper.assertTrue(!beard || !woman && !f.get("age").equals("young"), "beards are for grown men");
            hair.add(f.get("hair_style"));
            faces.add(f.get("jaw") + f.get("eyes") + f.get("brows") + f.get("nose") + f.get("mouth"));
        }
        helper.assertTrue(hair.size() >= 40, "hairstyles among 600 ninja: " + hair.size());
        helper.assertTrue(faces.size() >= 450, "different faces among 600 ninja: " + faces.size());
        helper.assertTrue(women > 120 && women < 360 && beards > 40, "women " + women + ", beards " + beards);
        // the first features never change: who is in a world already stays that person
        com.noirm.entity.NinjaLook.Features known = com.noirm.entity.NinjaLook.decode("uchiha:5f3a9c21");
        helper.assertTrue((known.get("skin") + known.get("eye_color") + known.get("shirt") + known.get("mark")).equals("#e0ac84#1e1a1fturtleneckscar_eye"), "a known Uchiha: " + known.values());
        for (int i = 0; i < 60; i++) {
            long seed = random.nextLong() >>> 16;
            com.noirm.entity.NinjaLook.Features child = com.noirm.entity.NinjaLook.decode("young+" + com.noirm.entity.NinjaLook.key("generic", seed));
            helper.assertTrue(child.get("beard").equals("none") && child.get("age").equals("young")
                    && child.get("hair_color").equals(com.noirm.entity.NinjaLook.decode(com.noirm.entity.NinjaLook.key("generic", seed)).get("hair_color")), "a child is the same person, younger");
            helper.assertTrue(Integer.parseInt(com.noirm.entity.NinjaLook.decode(com.noirm.entity.NinjaLook.key("akimichi", seed)).get("width")) >= 3, "Akimichi are wide");
            helper.assertTrue(com.noirm.entity.NinjaLook.decode(com.noirm.entity.NinjaLook.key("might", seed)).get("brows").equals("bushy"), "Might have those brows");
            for (String name : com.noirm.entity.NinjaLook.FIXED_FOLDERS) {
                java.util.Map<String, String> one = new java.util.HashMap<>(com.noirm.entity.NinjaLook.decode(com.noirm.entity.NinjaLook.key(name, seed)).values());
                java.util.Map<String, String> other = new java.util.HashMap<>(com.noirm.entity.NinjaLook.decode(name + ":1").values());
                if (!com.noirm.entity.NinjaLook.tintedAccessory(one.get("accessory"))) { // nothing to see that colour on
                    one.remove("accessory_color");
                    other.remove("accessory_color");
                }
                helper.assertTrue(one.equals(other), name + " always looks the same: " + one + " " + other);
            }
        }
        helper.succeed();
    }

    /** A PNG's width and height from its header, or null if the file is missing. */
    private static int[] pngSize(String resource) {
        try (java.io.InputStream in = CreatorGameTests.class.getResourceAsStream(resource)) {
            if (in == null) {
                return null;
            }
            byte[] head = in.readNBytes(24);
            java.nio.ByteBuffer b = java.nio.ByteBuffer.wrap(head);
            return new int[]{b.getInt(16), b.getInt(20)};
        } catch (java.io.IOException e) {
            return null;
        }
    }
}
