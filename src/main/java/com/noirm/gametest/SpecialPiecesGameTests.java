package com.noirm.gametest;

import static com.noirm.gametest.TestKit.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.noirm.Noirm;
import com.noirm.master.MasterData;
import com.noirm.master.MasterDefinition;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import com.noirm.entity.SparringNinja;
import com.noirm.wear.SpecialPieces;
import com.noirm.wear.Wearables;
import com.noirm.wear.WearSlot;
import com.noirm.weapon.MistBlades;
import com.noirm.weapon.TripWire;
import com.noirm.weapon.WeaponFeel;
import com.noirm.weapon.WildTraps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** The pieces with a story, and what came with them (docs/WAVE_WARDROBE.md). */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SpecialPiecesGameTests {
    private static final String BATCH = "noirm_special_pieces";

    private SpecialPiecesGameTests() {}

    /** Every piece can be worn, tells its story, and can be got somewhere. */
    @GameTest(template = "empty", batch = BATCH)
    public static void everyPieceHasAStoryAndASource(GameTestHelper helper) throws java.io.IOException {
        JsonObject words;
        try (var in = new InputStreamReader(SpecialPieces.class.getResourceAsStream("/assets/noirm/lang/en_us.json"), StandardCharsets.UTF_8)) {
            words = JsonParser.parseReader(in).getAsJsonObject();
        }
        helper.assertTrue(SpecialPieces.all().size() > 25, "there are some: " + SpecialPieces.all().size());
        for (SpecialPieces.Piece piece : SpecialPieces.all().values()) {
            String id = piece.id();
            helper.assertFalse(SpecialPieces.stack(id).isEmpty(), id + " is an item");
            helper.assertTrue(Wearables.look(SpecialPieces.stack(id)) != null && Wearables.place(SpecialPieces.stack(id)) != null, id + " can be worn");
            helper.assertTrue(words.has("item.noirm." + id) && words.has("item.noirm." + id + ".story"), id + " has a name and a story");
            for (ResourceLocation chest : piece.chests()) {
                helper.assertTrue(helper.getLevel().getServer().getLootData().getLootTable(chest) != LootTable.EMPTY, id + ": no such chest " + chest);
            }
            if (!piece.master().isEmpty()) {
                MasterDefinition def = MasterData.get(Noirm.id(piece.master()));
                helper.assertTrue(def != null && def.lessons().stream().anyMatch(l -> !l.isService()), id + ": " + piece.master() + " teaches something");
            }
            if (piece.mob().contains(":")) {
                helper.assertTrue(ForgeRegistries.ENTITY_TYPES.containsKey(new ResourceLocation(piece.mob())), id + ": no such creature " + piece.mob());
            }
            boolean elsewhere = id.equals("warlords_cloak") || id.equals("chakra_gloves") // the Regent leaves it; the smith sells them
                || com.noirm.workout.Programme.all().values().stream().anyMatch(p -> Noirm.id(id).equals(p.gift())); // the end of a master's programme
            helper.assertTrue(elsewhere || !piece.chests().isEmpty() || !piece.master().isEmpty() || !piece.mob().isEmpty(), id + " can be got");
            if (piece.gives() != null) {
                helper.assertTrue(ForgeRegistries.ATTRIBUTES.containsKey(piece.gives().attribute()), id + " gives " + piece.gives().attribute());
            }
        }
        helper.succeed();
    }

    /** The last lesson brings the master's own piece, once. */
    @GameTest(template = "empty", batch = BATCH)
    public static void aMasterGivesWhatTheyWoreOnce(GameTestHelper helper) {
        ServerPlayer player = ProgressGameTests.player(helper);
        ShinobiData data = ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
        ResourceLocation id = MasterData.MIGHT_GUY;
        MasterDefinition def = MasterData.get(id);
        var item = SpecialPieces.stack("springtime_warmers").getItem();
        SpecialPieces.taught(player, data, id, def);
        helper.assertTrue(player.getInventory().countItem(item) == 0, "nothing before the last lesson");
        def.lessons().stream().filter(l -> !l.isService()).forEach(l -> data.masters().learn(id.toString(), l.id()));
        SpecialPieces.taught(player, data, id, def);
        SpecialPieces.taught(player, data, id, def);
        helper.assertTrue(player.getInventory().countItem(item) == 1, "one: " + player.getInventory().countItem(item));
        helper.succeed();
    }

    /** What a piece does counts while it is worn, and not after. */
    @GameTest(template = "empty", batch = BATCH)
    public static void aPieceWorksWhileItIsWorn(GameTestHelper helper) {
        ServerPlayer player = ProgressGameTests.player(helper);
        SpecialPieces.Piece piece = SpecialPieces.all().values().stream().filter(p -> p.gives() != null
                && player.getAttribute(ForgeRegistries.ATTRIBUTES.getValue(p.gives().attribute())) != null).findFirst().orElseThrow();
        Attribute attribute = ForgeRegistries.ATTRIBUTES.getValue(piece.gives().attribute());
        double before = player.getAttributeValue(attribute);
        helper.assertTrue(Wearables.wear(player, SpecialPieces.stack(piece.id())), piece.id() + " goes on");
        tick(player);
        helper.assertTrue(player.getAttributeValue(attribute) > before, piece.id() + ": " + before + " -> " + player.getAttributeValue(attribute));
        Wearables.of(player).set(Wearables.place(SpecialPieces.stack(piece.id())), net.minecraft.world.item.ItemStack.EMPTY);
        tick(player);
        helper.assertTrue(Math.abs(player.getAttributeValue(attribute) - before) < 1e-6, "and off again");
        helper.succeed();
    }

    private static void tick(ServerPlayer player) {
        for (int i = 0; i < 25; i++) {
            player.tickCount++;
            Wearables.wardrobeTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
        }
    }

    /** Bare fists bite little; in chakra gloves they bite more, for a little chakra, and still less than a katana. */
    @GameTest(template = "empty", batch = "noirm_special_gloves")
    public static void chakraGlovesMakeFistsBite(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        SparringNinja target = steady(helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 1.5f, 1f, 2.5f));
        ShinobiData data = ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
        data.setMaxChakra(200);
        data.setChakra(200);
        float bare = WeaponFeel.edge(player, target, 5f);
        Wearables.of(player).set(WearSlot.HANDS, SpecialPieces.stack("chakra_gloves"));
        float gloved = WeaponFeel.edge(player, target, 5f), left = data.getChakra();
        player.getInventory().setItem(player.getInventory().selected, new net.minecraft.world.item.ItemStack(com.noirm.weapon.NinjaBlades.KATANA.get()));
        var hand = player.getMainHandItem().getAttributeModifiers(net.minecraft.world.entity.EquipmentSlot.MAINHAND);
        player.getAttributes().addTransientAttributeModifiers(hand); // (the game does it on the player's next tick)
        float steel = WeaponFeel.edge(player, target, 5f);
        helper.assertTrue(gloved > bare && steel > gloved, "bare " + bare + ", gloved " + gloved + ", steel " + steel);
        helper.assertTrue(left < 200f, "it costs a little: " + left);
        player.getAttributes().removeAttributeModifiers(hand);
        data.setChakra(0);
        player.getInventory().setItem(player.getInventory().selected, net.minecraft.world.item.ItemStack.EMPTY);
        helper.assertTrue(WeaponFeel.edge(player, target, 5f) <= bare, "nothing more without chakra");
        clearAround(helper);
        helper.succeed();
    }

    /** Kiba is two swords. */
    @GameTest(template = "empty", batch = BATCH)
    public static void kibaIsAPair(GameTestHelper helper) {
        ServerPlayer player = ProgressGameTests.player(helper);
        MistBlades.give(player, MistBlades.KIBA.get());
        MistBlades.give(player, MistBlades.SAMEHADA.get());
        helper.assertTrue(player.getInventory().countItem(MistBlades.KIBA.get()) == 2 && player.getInventory().countItem(MistBlades.SAMEHADA.get()) == 1, "two and one");
        helper.succeed();
    }

    /** A rogue's wire hangs between two things that hold it, and nowhere else. */
    @GameTest(template = "empty", batch = "noirm_special_wire")
    public static void roguesStringTheirWires(GameTestHelper helper) {
        floor(helper);
        BlockPos middle = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.assertFalse(WildTraps.across(helper.getLevel(), null, middle, Direction.EAST, TripWire.Kind.BELL), "nothing to hang on");
        helper.setBlock(new BlockPos(1, 1, 0), Blocks.OAK_LOG);
        helper.setBlock(new BlockPos(1, 1, 3), Blocks.OAK_LOG);
        helper.setBlock(new BlockPos(1, 0, 2), Blocks.STONE);
        helper.assertTrue(WildTraps.across(helper.getLevel(), null, middle, Direction.SOUTH, TripWire.Kind.BELL), "from trunk to trunk");
        var wires = helper.getLevel().getEntitiesOfClass(TripWire.class, new AABB(middle).inflate(5));
        helper.assertTrue(wires.size() == 1 && Math.abs(wires.get(0).span().z) > 1.5, "one wire, " + wires);
        wires.forEach(TripWire::discard);
        helper.setBlock(new BlockPos(1, 1, 3), Blocks.AIR);
        helper.succeed();
    }
}
