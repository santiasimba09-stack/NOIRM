package com.noirm.gametest;

import com.mojang.authlib.GameProfile;
import com.noirm.Noirm;
import com.noirm.clan.Nature;
import com.noirm.entity.SparringNinja;
import com.noirm.gifts.GiftRules;
import com.noirm.gifts.Gifts;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import com.noirm.run.RunEvents;
import com.noirm.run.RunSettings;
import com.noirm.traits.HitNature;
import com.noirm.traits.NpcTalents;
import com.noirm.traits.Perk;
import com.noirm.traits.Perks;
import com.noirm.traits.ProfileSync;
import com.noirm.traits.Talent;
import com.noirm.traits.Talents;
import io.netty.buffer.Unpooled;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Gifts and flaws (docs/WAVE_UNIQUE_RUNS.md, wave 3): the pool (families, a third mixed, no Seal-less), the run's
 * counts, born rolls with hidden and sleeping gifts, reveals (day, crisis, scan), waking, starts (envy, the dream),
 * cures, the share codes, and one test per rule gift.
 */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GiftGameTests {
    private GiftGameTests() {}

    private static FakePlayer player(GameTestHelper helper, String name) {
        TestKit.floor(helper);
        FakePlayer p = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        p.moveTo(at.x, at.y, at.z, 0f, 0f);
        return p;
    }

    private static ShinobiData data(FakePlayer p) {
        return ShinobiCapability.get(p).orElseThrow();
    }

    /** Runs {@code body} with {@code s} as the world's settings, then puts the classic numbers back. */
    private static void with(GameTestHelper helper, RunSettings s, Runnable body) {
        MinecraftServer server = helper.getLevel().getServer();
        RunEvents.changed(server, s);
        try {
            body.run();
        } finally {
            RunEvents.changed(server, RunSettings.classic());
        }
    }

    private static boolean near(float a, float b) {
        return Math.abs(a - b) < 0.01f;
    }

    // ---------------------------------------------------------------- the pool

    @GameTest(template = "empty", batch = "noirm_gift")
    public static void thePoolHasAboutOneHundredFiftyGiftsInSevenFamilies(GameTestHelper helper) {
        int rollable = 0, mixed = 0;
        Set<Talent.Family> families = EnumSet.noneOf(Talent.Family.class);
        for (Map.Entry<String, Talent> e : Talents.all().entrySet()) {
            Talent t = e.getValue();
            for (String key : t.modifiers().keySet()) {
                helper.assertTrue(Perk.byKey(key) != null, e.getKey() + " names a real perk: " + key);
            }
            for (String ex : t.excludes()) {
                helper.assertTrue(Talents.get(ex) != null, e.getKey() + " excludes a real gift: " + ex);
            }
            if (t.weight() > 0) {
                rollable++;
                families.add(t.family());
                if (t.kind() == Talent.Kind.MIXED) {
                    mixed++;
                }
            }
        }
        helper.assertTrue(rollable >= 145, "about 150 gifts and flaws can be rolled: " + rollable);
        helper.assertTrue(families.size() == Talent.Family.values().length, "every family has gifts: " + families);
        float share = mixed / (float) rollable;
        helper.assertTrue(share > 0.25f && share < 0.42f, "about a third are mixed: " + share);
        helper.assertTrue(Talents.get("sealless") != null && Talents.get("sealless").weight() == 0, "no Seal-less gift (the file stays for old saves)");
        for (String rule : List.of("fire_rod", "wind_rod", "lightning_rod", "earth_rod", "water_rod", "beast_tongue", "chakra_leak", "night_born",
                "sun_born", "photographic_memory", "blind", "afraid_of_water", "cant_swim", "hemophobia")) {
            helper.assertTrue(Talents.get(rule) != null && Talents.get(rule).weight() > 0, "the rule gift exists: " + rule);
        }
        helper.assertFalse(Talents.get("blind").hideable(), "Blind is never hidden");
        helper.assertTrue(Talents.get("bad_knees").cure().counts("speed") && !Talents.get("bad_knees").cure().counts("control"), "a cure has its stat");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_gift_run")
    public static void theRunDecidesHowManyGiftsAndFlaws(GameTestHelper helper) {
        net.minecraft.util.RandomSource r = net.minecraft.util.RandomSource.create(7);
        RunSettings many = RunSettings.classic();
        many.setGifts(4);
        many.setFlaws(0);
        with(helper, many, () -> {
            for (int i = 0; i < 200; i++) {
                List<String> gifts = Talents.roll(r, Map.of());
                helper.assertTrue(gifts.size() >= 4 && gifts.size() <= 6, "4 gifts, maybe 2 more: " + gifts);
                helper.assertTrue(gifts.stream().noneMatch(g -> Talents.get(g).kind() == Talent.Kind.NEGATIVE), "no flaws allowed: " + gifts);
            }
        });
        RunSettings cursed = RunSettings.classic();
        cursed.setGifts(5);
        cursed.setFlaws(3);
        with(helper, cursed, () -> {
            int most = 0;
            for (int i = 0; i < 300; i++) {
                List<String> gifts = Talents.roll(r, Map.of());
                long flaws = gifts.stream().filter(g -> Talents.get(g).kind() == Talent.Kind.NEGATIVE).count();
                helper.assertTrue(flaws <= 3, "never more than 3 flaws: " + gifts);
                most = Math.max(most, (int) flaws);
            }
            helper.assertTrue(most >= 2, "up to 3 flaws can come: " + most);
        });
        helper.assertTrue(near(Talents.stronger(Map.of("a", 2f)).get("a"), (float) Math.pow(2, 1.5)), "clans bias harder (×2 → ×2.8)");
        helper.assertTrue(Talents.stronger(Map.of("a", 0f)).get("a") == 0f, "a ×0 bias stays never");
        helper.succeed();
    }

    // ---------------------------------------------------------------- hidden and sleeping

    @GameTest(template = "empty", batch = "noirm_gift_run")
    public static void bornRollsHideSomeGiftsAndPutLateBloomsToSleep(GameTestHelper helper) {
        net.minecraft.util.RandomSource r = net.minecraft.util.RandomSource.create(11);
        for (int i = 0; i < 50; i++) {
            helper.assertTrue(Talents.rollBorn(r, Map.of()).stream().noneMatch(Talents::isHidden), "the classic numbers hide nothing");
        }
        RunSettings secret = RunSettings.classic();
        secret.setHidden(1f);
        with(helper, secret, () -> {
            int hidden = 0, sleeping = 0;
            for (int i = 0; i < 200; i++) {
                List<String> born = Talents.rollBorn(r, Map.of());
                for (String raw : born) {
                    Talent t = Talents.get(raw);
                    helper.assertTrue(t != null, "a marked id still names its gift: " + raw);
                    if (Talents.isSleeping(raw)) {
                        sleeping++;
                        helper.assertTrue(t.kind() == Talent.Kind.POSITIVE, "a late bloom is a real gift: " + raw);
                    } else if (Talents.isHidden(raw)) {
                        hidden++;
                        helper.assertTrue(t.hideable(), "only hideable gifts hide: " + raw);
                    }
                }
                if (Gifts.score(born) <= Gifts.WEAK_START) {
                    helper.assertTrue(born.stream().anyMatch(Talents::isSleeping), "every weak start sleeps on a gift: " + born);
                }
            }
            helper.assertTrue(hidden > 300 && sleeping > 50, "hidden " + hidden + ", sleeping " + sleeping);
        });
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_gift")
    public static void hiddenGiftsWorkButShowAsQuestionMarks(GameTestHelper helper) {
        FakePlayer p = player(helper, "gift_hidden");
        ShinobiData d = data(p);
        d.talents().set(List.of(Talents.HIDDEN + "tough_as_nails", Talents.SLEEPING + "deep_reserves", "keen_eyes"));
        helper.assertTrue(d.talents().talents().equals(List.of("tough_as_nails", "deep_reserves", "keen_eyes")), "stored bare: " + d.talents().talents());
        helper.assertTrue(d.talents().isHidden("tough_as_nails") && d.talents().isSleeping("deep_reserves"), "the marks are read");
        helper.assertTrue(near(Perks.get(d, Perk.MAX_HEALTH), 4f), "a hidden gift works: " + Perks.get(d, Perk.MAX_HEALTH));
        helper.assertTrue(Perks.get(d, Perk.MAX_CHAKRA) == 0f, "a sleeping gift doesn't yet");
        helper.assertTrue(d.talents().marked().equals(List.of("?tough_as_nails", "~deep_reserves", "keen_eyes")), "marks go back out: " + d.talents().marked());
        List<ProfileSync.TalentView> views = ProfileSync.of(d).talents();
        helper.assertTrue(views.get(0).hidden() && views.get(0).id().isEmpty() && views.get(0).modifiers().isEmpty()
                && views.get(0).family() == Talent.Family.BODY, "the client gets only the family of a hidden gift");
        helper.assertTrue(views.get(1).state() == ProfileSync.TalentView.SLEEPING && !views.get(2).hidden(), "sleeping and known views");
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        ProfileSync.writeTalents(buf, views);
        List<ProfileSync.TalentView> back = ProfileSync.readTalents(buf);
        buf.release();
        helper.assertTrue(back.equals(views), "views survive the packet");
        // saved and loaded
        com.noirm.traits.TalentData copy = new com.noirm.traits.TalentData();
        copy.load(d.talents().save());
        helper.assertTrue(copy.marked().equals(d.talents().marked()), "hidden and sleeping survive a save");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_gift")
    public static void aSleepingGiftWakesOnItsDay(GameTestHelper helper) {
        FakePlayer p = player(helper, "gift_bloom");
        ShinobiData d = data(p);
        d.talents().set(List.of(Talents.SLEEPING + "fleet_footed"));
        float speed = d.getSpeed();
        d.talents().setBornDay(Gifts.today(p));
        Gifts.tick(p, d);
        helper.assertTrue(d.talents().isSleeping("fleet_footed"), "it sleeps on day 0");
        int day = Gifts.wakeDay(p.getUUID(), "fleet_footed");
        helper.assertTrue(day >= Gifts.WAKE_MIN_DAY && day <= Gifts.WAKE_MAX_DAY, "it wakes after weeks: day " + day);
        d.talents().setBornDay(Gifts.today(p) - day);
        Gifts.tick(p, d);
        helper.assertFalse(d.talents().isHidden("fleet_footed"), "awake and known on its day");
        helper.assertTrue(near(d.getSpeed(), speed + 3f), "its starting stats arrive when it wakes: " + speed + " -> " + d.getSpeed());
        helper.assertTrue(Perks.get(d, Perk.XP_SPEED) > 0f, "it works now");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_gift")
    public static void hiddenGiftsShowOnTheirDayInACrisisOrUnderTheScan(GameTestHelper helper) {
        FakePlayer p = player(helper, "gift_reveal");
        ShinobiData d = data(p);
        d.talents().set(List.of(Talents.HIDDEN + "keen_eyes", Talents.HIDDEN + "iron_will", Talents.HIDDEN + "glutton"));
        int day = Gifts.revealDay(p.getUUID(), "keen_eyes");
        helper.assertTrue(day >= Gifts.REVEAL_MIN_DAY && day <= Gifts.REVEAL_MAX_DAY, "a reveal day in range: " + day);
        d.talents().setBornDay(Gifts.today(p) - day);
        Gifts.tick(p, d);
        helper.assertFalse(d.talents().isHidden("keen_eyes"), "keen eyes showed on its day");
        // a crisis (the others may have had their day too: hide two again)
        d.talents().set(List.of(Talents.HIDDEN + "iron_will", Talents.HIDDEN + "glutton"));
        d.talents().setBornDay(Gifts.today(p));
        Gifts.forgetCrisis(p);
        Gifts.forceCrisisRoll = 0f;
        String came;
        try {
            came = Gifts.crisis(p, d);
        } finally {
            Gifts.forceCrisisRoll = -1f;
        }
        helper.assertTrue(came != null && !d.talents().isHidden(came), "a crisis brought one out: " + came);
        helper.assertTrue(d.talents().hidden().size() == 1, "one left hidden");
        // the scan finds the rest
        com.noirm.science.PotentialScan.scan(p, true);
        helper.assertTrue(d.talents().hidden().isEmpty(), "the scan reveals what's left");
        helper.succeed();
    }

    // ---------------------------------------------------------------- starts and cures

    @GameTest(template = "empty", batch = "noirm_gift")
    public static void strongStartsDrawEnvyAndWeakStartsDream(GameTestHelper helper) {
        FakePlayer strong = player(helper, "gift_strong");
        ShinobiData s = data(strong);
        s.talents().set(List.of("keen_eyes", "iron_will", "glutton", "tough_as_nails"));
        helper.assertTrue(Gifts.strongStart(s) && Gifts.envyHeat(s) >= Gifts.ENVY_BASE, "4 gifts: a strong start");
        helper.assertTrue(com.noirm.world.hunt.Heat.parts(strong).getOrDefault("envy", 0f) > 0f, "envy shows in the hunters' heat");
        FakePlayer weak = player(helper, "gift_weak");
        ShinobiData w = data(weak);
        w.talents().set(List.of("glass_jaw", "sickly", Talents.SLEEPING + "prodigy"));
        helper.assertTrue(Gifts.weakStart(w) && Gifts.envyHeat(w) == 0f, "two flaws: a weak start, no envy");
        w.talents().setBornDay(Gifts.today(weak) - Gifts.DREAM_BY_DAY);
        Gifts.tick(weak, w);
        helper.assertTrue(w.talents().dreamt(), "the dream came by day 2");
        helper.assertTrue(w.talents().isSleeping("prodigy"), "the dream foretells; it doesn't wake the gift");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_gift")
    public static void trainingWearsAFlawAway(GameTestHelper helper) {
        FakePlayer p = player(helper, "gift_cure");
        ShinobiData d = data(p);
        d.talents().set(List.of("bad_knees", "glass_jaw"));
        Gifts.trained(p, d, "control", 50);
        helper.assertTrue(d.talents().has("bad_knees") && d.talents().cureProgress("bad_knees") == 0, "control training doesn't mend knees");
        Gifts.trained(p, d, "speed", 6);
        helper.assertTrue(d.talents().cureProgress("bad_knees") == 6, "6 of 10 speed points: " + d.talents().cureProgress("bad_knees"));
        List<String> cured = Gifts.trained(p, d, "speed", 4);
        helper.assertTrue(cured.equals(List.of("bad_knees")) && !d.talents().has("bad_knees"), "speed training mended the knees");
        helper.assertTrue(d.talents().has("glass_jaw"), "the other flaw stays");
        helper.succeed();
    }

    // ---------------------------------------------------------------- share codes

    @GameTest(template = "empty", batch = "noirm_gift")
    public static void giftSettingsTravelInCodesAndOldCodesStillRead(GameTestHelper helper) {
        RunSettings s = RunSettings.classic();
        s.setGifts(3);
        s.setFlaws(0);
        s.setHidden(0.4f);
        RunSettings.Decoded back = RunSettings.fromCode(s.toCode("seed42"));
        helper.assertTrue(back != null && back.settings().gifts() == 3 && back.settings().flaws() == 0 && near(back.settings().hidden(), 0.4f)
                && back.seed().equals("seed42"), "a new code keeps the gift settings");
        RunSettings loaded = new RunSettings();
        loaded.load(s.save(new net.minecraft.nbt.CompoundTag()));
        helper.assertTrue(loaded.equals(s), "saved and loaded");
        // an old (0.43–0.44) code: the same bytes without the three gift values, under NR1-
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        s.write(buf);
        buf.writerIndex(buf.writerIndex() - 6); // gifts (byte), flaws (byte), hidden (float)
        buf.writeUtf("oldseed", 64);
        byte[] raw = new byte[buf.readableBytes()];
        buf.readBytes(raw);
        buf.release();
        java.util.zip.Deflater deflater = new java.util.zip.Deflater(java.util.zip.Deflater.BEST_COMPRESSION, true);
        deflater.setInput(raw);
        deflater.finish();
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] chunk = new byte[256];
        while (!deflater.finished()) {
            out.write(chunk, 0, deflater.deflate(chunk));
        }
        deflater.end();
        String old = RunSettings.OLD_CODE_PREFIX + java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray());
        RunSettings.Decoded was = RunSettings.fromCode(old);
        helper.assertTrue(was != null && was.seed().equals("oldseed") && was.settings().gifts() == RunSettings.DEFAULT_GIFTS
                && was.settings().flaws() == RunSettings.DEFAULT_FLAWS, "an NR1 code reads with default gift settings");
        helper.assertTrue(RunSettings.preset(com.noirm.run.RunPreset.CANON_STORY).flaws() == 2
                && near(RunSettings.preset(com.noirm.run.RunPreset.CANON_STORY).hidden(), 0.25f), "the Canon preset: up to 2 flaws, 1 in 4 hidden");
        helper.succeed();
    }

    // ---------------------------------------------------------------- rule gifts

    private static SparringNinja ninja(GameTestHelper helper, double x, double z, List<String> gifts) {
        SparringNinja n = helper.spawn(NoirmEntities.SPARRING_NINJA.get(), new Vec3(x, 1, z));
        n.setNoAi(true);
        NpcTalents.set(n, gifts);
        return n;
    }

    @GameTest(template = "empty", batch = "noirm_gift_rod", timeoutTicks = 100)
    public static void aRodCatchesItsNatureAndThrowsItBack(GameTestHelper helper) {
        TestKit.floor(helper);
        SparringNinja rod = ninja(helper, 0.5, 0.5, List.of("lightning_rod"));
        SparringNinja plain = ninja(helper, 2.5, 0.5, List.of());
        Zombie caster = helper.spawn(EntityType.ZOMBIE, new Vec3(1.5, 1, 2.5));
        caster.setNoAi(true);
        helper.assertTrue(GiftRules.rodFor(rod, Nature.LIGHTNING) == Nature.LIGHTNING && GiftRules.rodFor(rod, Nature.STORM) == Nature.LIGHTNING,
                "lightning and storm (water and lightning) hits answer the rod");
        helper.assertTrue(GiftRules.rodFor(rod, Nature.FIRE) == null && GiftRules.rodFor(plain, Nature.LIGHTNING) == null, "other natures don't");
        float zombie = caster.getHealth(), mine = rod.getHealth();
        HitNature.push(Nature.LIGHTNING);
        GiftRules.forceRodRoll = 0f;
        try {
            rod.hurt(rod.damageSources().mobAttack(caster), 4f);
        } finally {
            GiftRules.forceRodRoll = -1f;
            HitNature.pop();
        }
        helper.assertTrue(rod.getHealth() == mine, "caught: no damage taken");
        helper.assertTrue(caster.getHealth() < zombie, "thrown back at the caster: " + zombie + " -> " + caster.getHealth());
        // not caught: it lands harder than on someone without the rod
        rod.invulnerableTime = 0;
        plain.invulnerableTime = 0;
        float before = rod.getHealth(), plainBefore = plain.getHealth();
        HitNature.push(Nature.LIGHTNING);
        GiftRules.forceRodRoll = 0.99f;
        try {
            rod.hurt(rod.damageSources().mobAttack(caster), 4f);
            plain.hurt(plain.damageSources().mobAttack(caster), 4f);
        } finally {
            GiftRules.forceRodRoll = -1f;
            HitNature.pop();
        }
        float took = before - rod.getHealth(), plainTook = plainBefore - plain.getHealth();
        helper.assertTrue(plainTook > 0f && Math.abs(took / plainTook - GiftRules.ROD_TAKEN) < 0.05f, "uncaught lands ×1.3: " + took + " vs " + plainTook);
        rod.discard();
        plain.discard();
        caster.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_gift_beast")
    public static void beastTongueHearsWhatAnimalsSay(GameTestHelper helper) {
        FakePlayer p = player(helper, "gift_beast");
        Cow cow = helper.spawn(EntityType.COW, new Vec3(1.5, 1, 2.5));
        cow.setNoAi(true);
        helper.assertTrue(GiftRules.beastTalk(p, cow) == null, "without the gift, a cow just moos");
        data(p).talents().set(List.of("beast_tongue"));
        String said = GiftRules.beastTalk(p, cow).getString();
        helper.assertTrue(said.contains("gift.noirm.beast.voice.cow") || said.contains("cow") || said.length() > 10, "the cow speaks: " + said);
        helper.assertTrue(said.contains("gift.noirm.beast.safe") || !said.contains("gift.noirm.beast.danger"), "no danger near: " + said);
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new Vec3(1.5, 1, 0.5));
        zombie.setNoAi(true);
        String warned = GiftRules.beastTalk(p, cow).getString();
        helper.assertTrue(warned.contains("gift.noirm.beast.danger") || warned.contains("danger"), "it smells the zombie: " + warned);
        helper.assertTrue(GiftRules.direction(Vec3.ZERO, new Vec3(0, 0, -5)).equals("north") && GiftRules.direction(Vec3.ZERO, new Vec3(5, 0, 0)).equals("east"),
                "directions read like a compass");
        cow.discard();
        zombie.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_gift")
    public static void chakraLeakRefillsFastButCallsAttention(GameTestHelper helper) {
        FakePlayer p = player(helper, "gift_leak");
        ShinobiData d = data(p);
        float regen = d.chakraRegenMultiplier();
        d.talents().set(List.of("chakra_leak"));
        helper.assertTrue(d.chakraRegenMultiplier() > regen * 1.4f, "chakra pours back: " + regen + " -> " + d.chakraRegenMultiplier());
        helper.assertTrue(Perks.beaconMultiplier(p) >= 2f, "and sensors and beasts notice from twice as far");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_gift_time")
    public static void nightBornAndSunBornFollowTheClock(GameTestHelper helper) {
        FakePlayer p = player(helper, "gift_moon");
        ShinobiData d = data(p);
        long time = helper.getLevel().getDayTime();
        try {
            d.talents().set(List.of("night_born"));
            helper.getLevel().setDayTime(time - time % 24000L + 18000L);
            helper.assertTrue(near(GiftRules.timeFactor(p), GiftRules.TIME_STRONG), "night-born at midnight: " + GiftRules.timeFactor(p));
            helper.getLevel().setDayTime(time - time % 24000L + 6000L);
            helper.assertTrue(near(GiftRules.timeFactor(p), GiftRules.TIME_WEAK), "night-born at noon: " + GiftRules.timeFactor(p));
            d.talents().set(List.of("sun_born"));
            helper.assertTrue(near(GiftRules.timeFactor(p), GiftRules.TIME_STRONG), "sun-born at noon");
            float before = d.chakraRegenMultiplier();
            d.talents().setTimeFactor(GiftRules.TIME_STRONG);
            helper.assertTrue(near(d.chakraRegenMultiplier(), before * GiftRules.TIME_STRONG), "the factor reaches chakra regen");
            d.talents().set(List.of());
            helper.assertTrue(GiftRules.timeFactor(p) == 1f, "nobody else cares about the time");
        } finally {
            helper.getLevel().setDayTime(time);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_gift_memory")
    public static void photographicMemoryLearnsOnTheThirdWatch(GameTestHelper helper) {
        FakePlayer p = player(helper, "gift_memory");
        ShinobiData d = data(p);
        Zombie caster = helper.spawn(EntityType.ZOMBIE, new Vec3(1.5, 1, 4.5));
        caster.setNoAi(true);
        p.lookAt(EntityAnchorArgument.Anchor.EYES, caster.getEyePosition());
        ResourceLocation fireball = new ResourceLocation(Noirm.MOD_ID, "katon/great_fireball");
        helper.assertTrue(GiftRules.memorable(fireball), "an ordinary jutsu can be memorised");
        helper.assertFalse(GiftRules.memorable(new ResourceLocation(Noirm.MOD_ID, "byakugan/air_palm")), "an eye technique can't");
        helper.assertFalse(GiftRules.memorable(new ResourceLocation(Noirm.MOD_ID, "aburame/insect_tornado")), "a clan secret can't");
        d.jutsu().forget(fireball);
        helper.assertTrue(GiftRules.watched(p, caster, fireball) == 0, "without the gift nothing counts");
        d.talents().set(List.of("photographic_memory"));
        for (int i = 1; i <= GiftRules.WATCHES_TO_LEARN; i++) {
            GiftRules.forgetWatchCooldown(p);
            helper.assertFalse(d.jutsu().knows(fireball), "not yet, before watch " + i);
            helper.assertTrue(GiftRules.watched(p, caster, fireball) == i, "watch " + i + " counted");
        }
        helper.assertTrue(d.jutsu().knows(fireball), "learned on the third watch");
        caster.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_gift")
    public static void blindEyesCantBeCaughtByEyeGenjutsu(GameTestHelper helper) {
        FakePlayer p = player(helper, "gift_blind");
        ShinobiData d = data(p);
        helper.assertFalse(GiftRules.blindTo(p), "seeing eyes can be caught");
        d.talents().set(List.of("blind"));
        helper.assertTrue(GiftRules.blindTo(p), "blind: eye genjutsu has nothing to hold");
        helper.assertTrue(Perks.get(d, Perk.SENSOR) > 0f, "and chakra is felt instead");
        com.noirm.jutsu.JutsuDefinition tsukuyomi = com.noirm.jutsu.JutsuData.get(new ResourceLocation(Noirm.MOD_ID, "mangekyo/tsukuyomi"));
        helper.assertTrue(tsukuyomi != null && tsukuyomi.requires().isPresent(), "Tsukuyomi is an eye technique (the branch the gift blocks)");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_gift_water")
    public static void afraidOfWaterAndCantSwimSinkYou(GameTestHelper helper) {
        FakePlayer p = player(helper, "gift_water");
        ShinobiData d = data(p);
        helper.setBlock(new BlockPos(1, 1, 1), Blocks.WATER);
        helper.setBlock(new BlockPos(1, 2, 1), Blocks.WATER);
        helper.assertTrue(GiftRules.inWater(p) && GiftRules.underWater(p), "standing in deep water");
        d.talents().set(List.of("afraid_of_water"));
        GiftRules.tick(p, d);
        helper.assertTrue(p.hasEffect(MobEffects.WEAKNESS) && p.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "the fear weakens and slows");
        p.removeAllEffects();
        d.talents().set(List.of("cant_swim"));
        p.setAirSupply(p.getMaxAirSupply());
        GiftRules.tick(p, d);
        helper.assertTrue(p.getAirSupply() == p.getMaxAirSupply() - 20, "twice the air lost: " + p.getAirSupply());
        helper.assertTrue(p.getDeltaMovement().y < 0, "sinking");
        helper.setBlock(new BlockPos(1, 1, 1), Blocks.AIR);
        helper.setBlock(new BlockPos(1, 2, 1), Blocks.AIR);
        p.setAirSupply(p.getMaxAirSupply());
        GiftRules.tick(p, d);
        helper.assertTrue(p.getAirSupply() == p.getMaxAirSupply(), "dry land is fine");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_gift")
    public static void hemophobiaFreezesOnAHeavyBlow(GameTestHelper helper) {
        FakePlayer p = player(helper, "gift_blood");
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new Vec3(2.5, 1, 1.5));
        zombie.setNoAi(true);
        GiftRules.forgetHemophobia(p);
        GiftRules.forceHemoRoll = 0f;
        try {
            helper.assertFalse(GiftRules.hemophobia(p, p.damageSources().mobAttack(zombie), 1f), "a scratch is fine");
            helper.assertFalse(GiftRules.hemophobia(p, p.damageSources().magic(), 6f), "no blood without a blow");
            helper.assertTrue(GiftRules.hemophobia(p, p.damageSources().mobAttack(zombie), 5f), "a heavy blow freezes");
            helper.assertTrue(p.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "frozen in place");
            helper.assertFalse(GiftRules.hemophobia(p, p.damageSources().mobAttack(zombie), 5f), "not again right away");
        } finally {
            GiftRules.forceHemoRoll = -1f;
            GiftRules.forgetHemophobia(p);
        }
        zombie.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_gift")
    public static void npcsRollFromTheSamePoolWithoutMarks(GameTestHelper helper) {
        net.minecraft.util.RandomSource r = net.minecraft.util.RandomSource.create(3);
        List<String> seen = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            for (String g : Talents.roll(r, Map.of())) {
                helper.assertFalse(Talents.isHidden(g), "NPC rolls carry no marks: " + g);
                helper.assertTrue(Talents.get(g) != null && Talents.get(g).weight() > 0, "from the pool: " + g);
                if (!seen.contains(g)) {
                    seen.add(g);
                }
            }
        }
        helper.assertTrue(seen.size() > 60, "the whole pool shows up: " + seen.size());
        helper.succeed();
    }
}
