package com.noirm.gametest;

import com.mojang.authlib.GameProfile;
import com.noirm.Noirm;
import com.noirm.config.NoirmConfig;
import com.noirm.creator.CharacterCreator;
import com.noirm.creator.Childhood;
import com.noirm.creator.ClanMarks;
import com.noirm.creator.CreatorData;
import com.noirm.creator.CreatorPackets;
import com.noirm.creator.HairGrowth;
import com.noirm.creator.HairOrnaments;
import com.noirm.creator.HairShape;
import com.noirm.creator.HairStyles;
import com.noirm.creator.LookCode;
import com.noirm.creator.NinjaCard;
import com.noirm.creator.NinjaCardItem;
import com.noirm.creator.NinjaNames;
import com.noirm.creator.PlayerLook;
import com.noirm.creator.PlayerLook.Dial;
import com.noirm.creator.PlayerLook.Slot;
import com.noirm.creator.Stature;
import com.noirm.entity.NinjaLook;
import com.noirm.gear.StartingClothes;
import com.noirm.living.origin.Places;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.traits.Perk;
import com.noirm.traits.Perks;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The new creator (docs/WAVE_CREATOR_SCREEN.md): childhood, dreams and names, the ninja card, share codes, hair, height, first clothes. */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class NewLifeGameTests {
    private static final String BATCH = "noirm_new_life";

    private NewLifeGameTests() {}

    private static FakePlayer newcomer(GameTestHelper helper) {
        FakePlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "noirm_new_life"));
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        player.moveTo(at.x, at.y, at.z, 0f, 0f);
        return player;
    }

    private static ShinobiData data(FakePlayer player) {
        return ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
    }

    private static FriendlyByteBuf buffer() {
        return new FriendlyByteBuf(Unpooled.buffer());
    }

    /** One moment for each age, three choices each, all of them with something to say in three languages' key file and something to give. */
    @GameTest(template = "empty", batch = BATCH)
    public static void childhoodsAreWhole(GameTestHelper helper) {
        for (int seed = 0; seed < 20; seed++) {
            List<String> moments = Childhood.roll(RandomSource.create(seed), false);
            helper.assertTrue(moments.size() == Childhood.AGES.length, "a moment for every age: " + moments);
            for (int i = 0; i < moments.size(); i++) {
                helper.assertTrue(Childhood.get(moments.get(i)).age() == Childhood.AGES[i], "in order");
            }
        }
        Childhood.all().forEach((id, moment) -> {
            helper.assertTrue(moment.choices().size() == (moment.kind().equals(Childhood.FAMILY) ? com.noirm.living.origin.FamilyTrades.all().size() : 3), id + " has all its choices");
            for (Childhood.Choice choice : moment.choices()) {
                helper.assertTrue(!choice.perks().isEmpty() || choice.ryo() > 0, id + "/" + choice.id() + " leaves something behind");
                choice.perks().keySet().forEach(k -> helper.assertTrue(Perk.byKey(k) != null, id + "/" + choice.id() + ": " + k + " is a perk"));
                for (String key : new String[]{"childhood.noirm." + id, "childhood.noirm." + id + "." + choice.id()}) {
                    helper.assertTrue(net.minecraft.locale.Language.getInstance().has(key), key + " has words");
                }
            }
        });
        helper.succeed();
    }

    /** What the screen sends arrives as it was, is kept through a save, and counts: name, childhood, dream. */
    @GameTest(template = "empty", batch = BATCH)
    public static void aToldLifeIsKept(GameTestHelper helper) {
        FakePlayer player = newcomer(helper);
        ShinobiData data = data(player);
        CharacterCreator.beginFirstJoin(player, data);
        CreatorData creator = data.creator();
        List<String> answers = new ArrayList<>();
        Map<String, Float> gives = null;
        for (String moment : creator.moments()) {
            answers.add(moment + "/" + Childhood.get(moment).choices().get(1).id());
        }
        gives = Childhood.perks(answers);
        List<String> sent = new ArrayList<>(answers);
        sent.add("no_such_moment/first"); // somebody else's memory
        CreatorPackets.Finish told = new CreatorPackets.Finish(PlayerLook.random(RandomSource.create(3)), "  Ryuzo99 <b>", sent, "peace", "fist", "moon", "cold");
        FriendlyByteBuf buf = buffer();
        told.encode(buf);
        CreatorPackets.Finish read = CreatorPackets.Finish.decode(buf);
        helper.assertTrue(buf.readableBytes() == 0 && read.equals(told), "the packet arrives whole");
        helper.assertTrue(CharacterCreator.finish(player, data, read), "finished");
        helper.assertTrue(creator.name().equals("Ryuzo b"), "only letters stay in a name: " + creator.name());
        helper.assertTrue(creator.childhood().equals(answers), "your own answers are kept, no others: " + creator.childhood());
        helper.assertTrue(creator.dream().equals("peace") && creator.pose().equals("fist") && creator.light().equals("moon"), "dream, pose and light");
        helper.assertTrue(NinjaNames.full(data).equals(data.identity().clanName() + " Ryuzo b"), "clan first: " + NinjaNames.full(data));
        CreatorData again = new CreatorData();
        again.load(creator.save());
        helper.assertTrue(again.name().equals(creator.name()) && again.childhood().equals(creator.childhood()) && again.dream().equals(creator.dream()), "saved and loaded");
        creator.setDream("world domination");
        helper.assertTrue(creator.dream().isEmpty(), "an unknown dream is none");
        // the perks of a childhood count for life: the same player with and without it
        String key = gives.keySet().stream().filter(k -> !k.startsWith("start_")).findFirst().orElse(null);
        if (key != null) {
            Perk perk = Perk.byKey(key);
            float with = Perks.get(player, perk);
            creator.setChildhood(List.of());
            float without = Perks.get(player, perk);
            helper.assertTrue(Math.abs(with - without - gives.get(key)) < 0.011f, key + " counts: " + with + " with it, " + without + " without");
        }
        helper.succeed();
    }

    /** The whole state of the screen arrives as it was: rolls, moments, clothes. */
    @GameTest(template = "empty", batch = BATCH)
    public static void theScreensStateArrives(GameTestHelper helper) {
        FakePlayer player = newcomer(helper);
        ShinobiData data = data(player);
        CharacterCreator.beginFirstJoin(player, data);
        CharacterCreator.reroll(player, data);
        CreatorPackets.State state = CreatorPackets.State.of(player, data);
        FriendlyByteBuf buf = buffer();
        state.encode(buf);
        CreatorPackets.State read = CreatorPackets.State.decode(buf);
        helper.assertTrue(buf.readableBytes() == 0, buf.readableBytes() + " bytes left over");
        helper.assertTrue(read.rolls().size() == 2 && read.rolls().get(1).clanId().equals(state.rolls().get(1).clanId()), "both rolls");
        helper.assertTrue(read.moments().equals(state.moments()) && read.moments().size() == 5, "the moments, with what they give");
        helper.assertTrue(read.clothes().equals(state.clothes()) && read.origin().equals(state.origin()) && read.look().equals(state.look()), "clothes, origin and look");
        helper.assertFalse(state.clothes().isEmpty(), "everybody starts dressed: origin " + state.origin());
        helper.succeed();
    }

    /** The card is given once, says who you are, and survives being an item. */
    @GameTest(template = "empty", batch = BATCH)
    public static void theNinjaCardTellsWhoYouAre(GameTestHelper helper) {
        FakePlayer player = newcomer(helper);
        ShinobiData data = data(player);
        CharacterCreator.beginFirstJoin(player, data);
        data.creator().setLook(PlayerLook.random(RandomSource.create(11)));
        CharacterCreator.finish(player, data, new CreatorPackets.Finish(data.creator().look(), "Hana", List.of(), "knowledge", "seals", "dusk", ""));
        long cards = player.getInventory().items.stream().filter(s -> s.is(NinjaCardItem.CARD.get())).count();
        helper.assertTrue(cards == 1, "one card in the bag, not " + cards);
        NinjaCard card = NinjaCard.of(player);
        ItemStack stack = new ItemStack(NinjaCardItem.CARD.get());
        NinjaCardItem.write(stack, card);
        NinjaCard read = NinjaCardItem.read(ItemStack.of(stack.save(new net.minecraft.nbt.CompoundTag())));
        helper.assertTrue(read != null && read.save().equals(card.save()), "written and read again");
        helper.assertTrue(read.name().equals(data.identity().clanName() + " Hana") && read.dream().equals("knowledge") && read.clan().equals(data.identity().clanId()), "whose it is");
        helper.assertTrue(read.look().key().equals(Stature.seen(data).key()) && read.pose().equals("seals"), "the picture");
        for (String gift : read.gifts()) {
            helper.assertFalse(gift.startsWith("?") && gift.length() > 1, "a hidden gift stays hidden: " + gift);
        }
        helper.succeed();
    }

    /** A look goes through a line of text and comes back; nonsense doesn't. */
    @GameTest(template = "empty", batch = BATCH)
    public static void looksTravelAsCodes(GameTestHelper helper) {
        for (int seed = 0; seed < 60; seed++) {
            PlayerLook look = PlayerLook.random(RandomSource.create(seed)).setHeight(0.8f + seed * 0.0075f);
            String code = LookCode.of(look);
            PlayerLook read = LookCode.read("  " + code + "\n");
            helper.assertTrue(read != null && read.equals(look), "look " + seed + " comes back: " + code);
            helper.assertTrue(code.length() < 256, "short enough to paste: " + code.length());
        }
        for (String wrong : new String[]{null, "", "hello", "NL1-", "NL1-!!!!", "NL1-AAAA", LookCode.of(new PlayerLook()).substring(0, 20), "NL1-" + "A".repeat(5000)}) {
            helper.assertTrue(LookCode.read(wrong) == null, "not a look: " + wrong);
        }
        helper.succeed();
    }

    /** Hair grows with the days up to its longest; scissors change only hair and make nothing longer. */
    @GameTest(template = "empty", batch = "noirm_new_life_days")
    public static void hairGrowsAndScissorsCutIt(GameTestHelper helper) {
        FakePlayer player = newcomer(helper);
        ShinobiData data = data(player);
        PlayerLook look = PlayerLook.random(RandomSource.create(5)).setDial(Dial.HAIR_LENGTH, 0);
        look.set(Slot.HAIR, Slot.HAIR.indexOf("spiky"));
        CharacterCreator.setLook(player, data, look);
        long before = helper.getLevel().getDayTime();
        try {
            int every = NoirmConfig.HAIR_GROWTH_DAYS.get();
            helper.assertTrue(every > 0, "hair grows by default");
            HairGrowth.tick(player, data); // from today on
            helper.assertFalse(HairGrowth.tick(player, data), "not twice in a day");
            for (int i = 1; i <= Dial.REACH + 2; i++) {
                helper.getLevel().setDayTime(before + 24000L * every * i);
                HairGrowth.tick(player, data);
                helper.assertTrue(data.creator().look().dial(Dial.HAIR_LENGTH) == Math.min(i, Dial.REACH), "step " + i + ": " + data.creator().look().dial(Dial.HAIR_LENGTH));
            }
        } finally {
            helper.getLevel().setDayTime(before);
        }
        PlayerLook grown = data.creator().look().copy().setDial(Dial.HAIR_LENGTH, 2);
        PlayerLook wish = PlayerLook.random(RandomSource.create(77)).setDial(Dial.HAIR_LENGTH, 6);
        PlayerLook cut = HairGrowth.cut(grown, wish);
        helper.assertTrue(cut.dial(Dial.HAIR_LENGTH) == 2, "scissors make nothing longer");
        helper.assertTrue(cut.get(Slot.HAIR) == wish.get(Slot.HAIR) && cut.get(Slot.ORNAMENT) == wish.get(Slot.ORNAMENT), "the new style");
        helper.assertTrue(cut.get(Slot.EYES) == grown.get(Slot.EYES) && cut.get(Slot.FRAME) == grown.get(Slot.FRAME) && cut.height() == grown.height(), "the same person");
        helper.assertTrue(HairGrowth.cut(grown, wish.copy().setDial(Dial.HAIR_LENGTH, -3)).dial(Dial.HAIR_LENGTH) == -3, "shorter is fine");
        helper.succeed();
    }

    /** Tall arms reach further, short legs are quicker, the middle is as it was; and it can be switched off. */
    @GameTest(template = "empty", batch = "noirm_new_life_height")
    public static void heightMatters(GameTestHelper helper) {
        FakePlayer player = newcomer(helper);
        ShinobiData data = data(player);
        CharacterCreator.setLook(player, data, PlayerLook.random(RandomSource.create(5)).setHeight(1f));
        double middle = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
        helper.assertTrue(Stature.reach(player) == 0f, "the middle changes nothing");
        CharacterCreator.setLook(player, data, data.creator().look().copy().setHeight(PlayerLook.MAX_HEIGHT));
        helper.assertTrue(Math.abs(Stature.reach(player) - Stature.TALL_REACH) < 0.001f && player.getAttributeValue(Attributes.MOVEMENT_SPEED) < middle, "tall: further, slower");
        helper.assertTrue(player.getBbHeight() <= Stature.TALLEST_BOX + 0.001f, "still fits through a door: " + player.getBbHeight());
        CharacterCreator.setLook(player, data, data.creator().look().copy().setHeight(PlayerLook.MIN_HEIGHT));
        helper.assertTrue(Math.abs(Stature.reach(player) - Stature.SHORT_REACH) < 0.001f && player.getAttributeValue(Attributes.MOVEMENT_SPEED) > middle, "short: nearer, quicker");
        NoirmConfig.HEIGHT_MATTERS.override(false);
        try {
            helper.assertTrue(Stature.reach(player) == 0f && Stature.speed(PlayerLook.MIN_HEIGHT) == 0f, "switched off");
        } finally {
            NoirmConfig.HEIGHT_MATTERS.reset();
        }
        helper.succeed();
    }

    /** Training shows on the body, slowly, and never on the look that was chosen. */
    @GameTest(template = "empty", batch = BATCH)
    public static void trainingShows(GameTestHelper helper) {
        FakePlayer player = newcomer(helper);
        ShinobiData data = data(player);
        data.creator().setLook(PlayerLook.random(RandomSource.create(9)).setDial(Dial.MUSCLE, 0));
        int last = -1;
        for (int level : new int[]{10, 22, 40, 60, 90, 150}) {
            data.body().setLevel(com.noirm.workout.Exercise.Part.ARMS, level);
            PlayerLook now = Stature.seen(data);
            helper.assertTrue(now.dial(Dial.ARMS) == last + 1, "arms at " + level + ": " + now.dial(Dial.ARMS));
            helper.assertTrue(now.dial(Dial.LEGS) == 0, "the legs did nothing");
            last = now.dial(Dial.ARMS);
        }
        helper.assertTrue(data.creator().look().dial(Dial.MUSCLE) == 0, "the look you chose stays");
        helper.succeed();
    }

    /** Clans dress their children, the origin fills the rest; nothing worn is lost. */
    @GameTest(template = "empty", batch = BATCH)
    public static void newcomersStartDressed(GameTestHelper helper) {
        FakePlayer player = newcomer(helper);
        Item trousers = com.noirm.gear.NoirmGear.SHINOBI_PANTS.get();
        ItemStack vest = new ItemStack(net.minecraft.world.item.Items.LEATHER_CHESTPLATE);
        player.setItemSlot(EquipmentSlot.CHEST, vest);
        StartingClothes.dress(player, "uchiha", List.of(BuiltInRegistries.ITEM.getKey(trousers).toString(), "noirm:no_such_shirt"));
        List<Item> clan = StartingClothes.ofClan("uchiha");
        helper.assertTrue(clan.size() >= 2, "the Uchiha have a tunic and trousers");
        for (Item item : clan) {
            var place = com.noirm.wear.Wearables.place(new ItemStack(item));
            helper.assertTrue(com.noirm.wear.Wearables.worn(player, place).is(item), item + " is on, in its place: " + place);
        }
        helper.assertTrue(player.getItemBySlot(EquipmentSlot.CHEST).is(net.minecraft.world.item.Items.LEATHER_CHESTPLATE), "what you wore stays on");
        helper.assertTrue(player.getInventory().contains(new ItemStack(trousers)), "the plain trousers are in the bag");
        helper.succeed();
    }

    /** The creator's own sets: every piece exists, everybody ends up in a top, something below it, and shoes; the necklace comes along. */
    @GameTest(template = "empty", batch = BATCH)
    public static void theFirstClothesAreWhole(GameTestHelper helper) {
        Slot outfit = Slot.OUTFIT;
        for (int i = 1; i < outfit.size(); i++) {
            helper.assertTrue(StartingClothes.sets().containsKey(outfit.option(i)), "a set for " + outfit.option(i));
        }
        PlayerLook look = new PlayerLook();
        for (int n = 1; n < Slot.NECKLACE.size(); n++) {
            helper.assertFalse(StartingClothes.read(Slot.NECKLACE.option(n)).isEmpty(), "a necklace: " + Slot.NECKLACE.option(n));
        }
        look.set(Slot.NECKLACE, 1);
        for (int i = 1; i < outfit.size(); i++) {
            look.set(outfit, i);
            List<ItemStack> out = StartingClothes.outfit("uchiha", List.of("minecraft:leather_boots"), look);
            helper.assertTrue(out.size() == StartingClothes.sets().get(outfit.option(i)).size() + 1, outfit.option(i) + " is whole: " + out);
            var places = StartingClothes.worn(out).stream().map(com.noirm.wear.Wearables::place).toList();
            helper.assertTrue(places.contains(com.noirm.wear.WearSlot.TOP) || places.contains(com.noirm.wear.WearSlot.UNDER), outfit.option(i) + " covers the chest: " + places);
            helper.assertTrue(places.contains(com.noirm.wear.WearSlot.BOTTOM), outfit.option(i) + " covers the legs: " + places);
            for (ItemStack one : out) {
                helper.assertTrue(ItemStack.isSameItemSameTags(one, StartingClothes.read(StartingClothes.write(one))), "written and read: " + StartingClothes.write(one));
            }
        }
        helper.succeed();
    }

    /** A cap or a straw hat goes on the head: as a first outfit, and out of the hand. */
    @GameTest(template = "empty", batch = BATCH)
    public static void clothHatsGoOnTheHead(GameTestHelper helper) {
        var head = net.minecraft.world.entity.EquipmentSlot.HEAD;
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        ItemStack straw = StartingClothes.read("noirm:hat_sun");
        ItemStack cap = StartingClothes.read("noirm:cap");
        helper.assertFalse(straw.isEmpty() || cap.isEmpty(), "both hats exist");
        FakePlayer player = newcomer(helper);
        com.noirm.wear.Wearables.wear(player, straw.copy());
        helper.assertTrue(player.getItemBySlot(head).is(straw.getItem()), "the straw hat is on the head");
        helper.assertTrue(player.getMainHandItem().isEmpty(), "and not in the hand");
        player.setItemInHand(hand, cap.copy());
        ItemStack back = com.noirm.wear.Wearables.putOn(player, hand).getObject();
        helper.assertTrue(player.getItemBySlot(head).is(cap.getItem()), "the cap went on");
        helper.assertTrue(back.is(straw.getItem()), "the straw hat came back into the hand");
        player.getInventory().clearContent();
        helper.succeed();
    }

    /** A clan's sign goes on and comes off, and leaves what somebody else painted alone. */
    @GameTest(template = "empty", batch = BATCH)
    public static void clanSignsGoOnAndOff(GameTestHelper helper) {
        ClanMarks.Mark fangs = ClanMarks.of("inuzuka", true);
        PlayerLook look = new PlayerLook();
        ClanMarks.wear(look, fangs);
        helper.assertTrue(look.id(Slot.FACE_PAINT).equals("cheek_fangs"), "the Inuzuka fangs");
        ClanMarks.wash(look, fangs);
        helper.assertTrue(look.get(Slot.FACE_PAINT) == 0, "washed off");
        look.set(Slot.FACE_PAINT, Slot.FACE_PAINT.indexOf("spiral"));
        ClanMarks.wash(look, fangs);
        helper.assertTrue(look.id(Slot.FACE_PAINT).equals("spiral"), "your own paint stays");
        int with = 0;
        for (int i = 0; i < 200; i++) {
            ClanMarks.Mark own = ClanMarks.of("clan_" + i, false);
            if (own != null) {
                with++;
                helper.assertTrue(own.slot().indexOf(own.option()) > 0, own.option() + " exists");
                helper.assertTrue(own.equals(ClanMarks.of("clan_" + i, false)), "always the same");
            }
        }
        helper.assertTrue(with > 40 && with < 130, "some of a world's own clans have a sign: " + with);
        helper.succeed();
    }

    /** Every ornament can be worn on every hairstyle, on either side, and nothing about it is broken or far from the head. */
    @GameTest(template = "empty", batch = "noirm_new_life_hair", timeoutTicks = 400)
    public static void ornamentsSitInEveryHair(GameTestHelper helper) {
        for (int o = 1; o < Slot.ORNAMENT.size(); o++) {
            String id = Slot.ORNAMENT.option(o);
            for (String hair : HairStyles.ids()) {
                HairStyles.Style style = HairStyles.get(hair);
                if (style == null) {
                    continue;
                }
                List<HairStyles.Lock> locks = HairStyles.dressed(style, "own");
                HairShape.Mesh on = HairShape.build(locks, style.cap(), 1f, 1f, HairStyles.Cover.NONE, HairShape.Detail.MID, null);
                HairShape.Mesh mesh = HairOrnaments.build(id, hair, on, locks, false, o % 2 == 0, true);
                helper.assertTrue(mesh.count() > 0, id + " on " + hair + " is there");
                float[] p = mesh.points();
                for (float v : p) {
                    helper.assertTrue(Float.isFinite(v) && Math.abs(v) < 40f, id + " on " + hair + ": a point at " + v);
                }
                int most = Arrays.stream(mesh.faces()).max().orElse(-1);
                helper.assertTrue(most < p.length, id + " on " + hair + ": a face without a point");
            }
        }
        helper.succeed();
    }

    /** Hair that is white from birth doesn't turn grey with age (a Kaguya). */
    @GameTest(template = "empty", batch = BATCH)
    public static void whiteHairStaysWhite(GameTestHelper helper) {
        for (long seed = 0; seed < 400; seed++) {
            String hair = NinjaLook.decode(NinjaLook.key("kaguya", seed)).get("hair_color");
            helper.assertTrue(hair.equals("#f2f0ea") || hair.equals("#d8d4cc"), "a Kaguya's hair is white: " + hair + " (" + seed + ")");
        }
        helper.succeed();
    }

    /** A life starts where a grown body can stand up, never under a branch at chest height (you woke up crawling). */
    @GameTest(template = "empty", batch = BATCH + "_start", timeoutTicks = 200)
    public static void lifeStartsStandingUp(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos at = Places.ground(level, helper.absolutePos(BlockPos.ZERO).offset(1800, 0, 1800)).above(6);
        for (int x = 0; x < 4; x++) { // a ledge of our own: the land there may be sea
            level.setBlock(at.offset(x, -1, 0), Blocks.STONE.defaultBlockState(), 2);
        }
        level.setBlock(at.above(), Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true), 2);
        helper.assertTrue(Places.ground(level, at).equals(at), "leaves aren't ground: " + Places.ground(level, at) + " / " + at);
        BlockPos start = Places.standing(level, at);
        helper.assertTrue(!start.equals(at) && start.closerThan(at, 24), "a step aside: " + start + " from " + at);
        for (int i = 0; i < 3; i++) {
            helper.assertTrue(level.getBlockState(start.above(i)).getCollisionShape(level, start.above(i)).isEmpty(), "free up to " + i);
        }
        helper.succeed();
    }
}
