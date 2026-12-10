package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.amado.Amado;
import com.noirm.amado.AmadoLabs;
import com.noirm.amado.AmadoRegistry;
import com.noirm.clan.ClanData;
import com.noirm.clan.ClanSystem;
import com.noirm.dna.Births;
import com.noirm.dna.Engineered;
import com.noirm.master.ApprenticeRecord;
import com.noirm.master.Apprentices;
import com.noirm.master.MasterData;
import com.noirm.master.MasterDefinition;
import com.noirm.master.MasterPerks;
import com.noirm.player.ShinobiData;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.noirm.gametest.TestKit.floor;

/** Amado (docs/WAVE_GENETICS.md G2): his labs, his trust (a deal, not a spar), his surgery and the kill switch. */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AmadoGameTests {
    private static final String BATCH = "noirm_amado";

    private AmadoGameTests() {}

    private static ServerPlayer player(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        player.setGameMode(GameType.SURVIVAL);
        ShinobiData data = ProgressGameTests.data(player);
        ClanSystem.assign(player, data, ClanData.canon("nara").orElseThrow());
        data.dna().clear();
        data.talents().set(List.of());
        return player;
    }

    /** His master file: a deal for a trial, his labs for a home, procedures for lessons (plus the drug lore since 0.41.0). */
    @GameTest(template = "empty", batch = BATCH)
    public static void heLoadsAsAMasterWithProcedures(GameTestHelper helper) {
        MasterDefinition def = MasterData.get(Amado.ID);
        helper.assertTrue(def != null, "amado.json loads");
        helper.assertTrue(Amado.TRIAL.equals(def.trial()), "his trial is the deal: " + def.trial());
        helper.assertTrue(AmadoLabs.HOME.equals(def.apprentice().home()), "he lives in his labs");
        Set<String> services = new HashSet<>();
        for (MasterDefinition.Lesson l : def.lessons()) {
            helper.assertTrue(MasterPerks.known(l), "a known procedure or perk: " + l.id());
            helper.assertTrue(l.isService() || MasterPerks.DRUG_LORE.equals(l.perk()), "procedures, and the drug lore: " + l.id());
            if (l.isService()) {
                services.add(l.service());
            }
        }
        helper.assertTrue(services.containsAll(List.of(MasterPerks.ENGINEERED_SURGERY, MasterPerks.REMOVE_KILL_SWITCH)), "both procedures");
        helper.succeed();
    }

    /** The lab's rooms are laid out on two floors inside its box, and the named ones all have names. */
    @GameTest(template = "empty", batch = BATCH)
    public static void theLabHasTwoFloorsOfRooms(GameTestHelper helper) {
        BlockPos origin = new BlockPos(1000, 100, 1000);
        BoundingBox box = AmadoLabs.box(origin);
        int named = 0;
        Set<Integer> floors = new HashSet<>();
        for (AmadoLabs.Room r : AmadoLabs.ROOMS) {
            BlockPos spot = AmadoLabs.spot(origin, r);
            helper.assertTrue(box.isInside(spot), "room " + r.id() + " inside the box");
            helper.assertTrue(AmadoLabs.room(r.id()) == r, "found by id: " + r.id());
            floors.add(r.level());
            named += r.named() ? 1 : 0;
        }
        helper.assertTrue(floors.size() == 2 && named >= 12, "two floors, " + named + " named rooms");
        helper.assertTrue(box.getXSpan() > 60 && box.getZSpan() > 60, "large: " + box.getXSpan() + "x" + box.getZSpan());
        helper.assertTrue(AmadoLabs.lowerFloor(origin) < AmadoLabs.upperFloor(origin) && AmadoLabs.upperFloor(origin) < origin.getY(),
                "both floors underground, the lower one deeper");
        helper.assertTrue(box.isInside(AmadoLabs.desk(origin)), "his desk is inside");
        helper.succeed();
    }

    /** Built (clipped to the test area): the lower hub's intel chest holds his notes and Kara's file. */
    @GameTest(template = "empty", batch = "noirm_amado_build")
    public static void theLabsHubHoldsHisNotes(GameTestHelper helper) {
        // origin chosen so the hub's chest (-4, lower floor, -4) lands at (1, 1, 1) of the test area
        BlockPos origin = helper.absolutePos(new BlockPos(5, 1 + AmadoLabs.DEPTH + AmadoLabs.LOWER, 5));
        BlockPos a = helper.absolutePos(new BlockPos(0, 0, 0)), b = helper.absolutePos(new BlockPos(2, 3, 2));
        AmadoLabs.build(helper.getLevel(), BoundingBox.fromCorners(a, b), origin, 42L);
        helper.assertBlockPresent(Blocks.CHEST, new BlockPos(1, 1, 1));
        helper.assertBlockPresent(Blocks.SMOOTH_QUARTZ, new BlockPos(1, 0, 1));
        if (helper.getLevel().getBlockEntity(helper.absolutePos(new BlockPos(1, 1, 1))) instanceof Container chest) {
            helper.assertTrue(chest.getItem(0).is(AmadoRegistry.LAB_NOTES.get()), "his notes: " + chest.getItem(0));
            helper.assertTrue(chest.getItem(4).is(Items.WRITTEN_BOOK), "Kara's file");
            chest.clearContent();
        } else {
            helper.fail("no chest entity");
        }
        helper.assertTrue(AmadoLabs.box(origin).isInside(helper.absolutePos(new BlockPos(1, 1, 1))), "inside the lab's box");
        helper.succeed();
    }

    /** Built (clipped): his journal sits on a lectern behind the office desk. */
    @GameTest(template = "empty", batch = "noirm_amado_build2")
    public static void hisJournalIsInTheOffice(GameTestHelper helper) {
        // the journal lectern is at (0, upper floor, 21)
        BlockPos origin = helper.absolutePos(new BlockPos(1, 1 + AmadoLabs.DEPTH, 1 - 21));
        BlockPos a = helper.absolutePos(new BlockPos(0, 0, 0)), b = helper.absolutePos(new BlockPos(2, 3, 2));
        AmadoLabs.build(helper.getLevel(), BoundingBox.fromCorners(a, b), origin, 7L);
        helper.assertBlockPresent(Blocks.LECTERN, new BlockPos(1, 1, 1));
        if (helper.getLevel().getBlockEntity(helper.absolutePos(new BlockPos(1, 1, 1))) instanceof LecternBlockEntity lectern) {
            helper.assertTrue(lectern.getBook().is(Items.WRITTEN_BOOK), "a book on it");
            lectern.clearContent();
        } else {
            helper.fail("no lectern entity");
        }
        helper.succeed();
    }

    /** His trust: below the bond he won't deal; at it, the deal makes you his client (he's passed). */
    @GameTest(template = "empty", batch = BATCH)
    public static void hisTrustIsADeal(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ShinobiData data = ProgressGameTests.data(player);
        ApprenticeRecord rec = Apprentices.record(data, Amado.ID);
        rec.bond = Amado.TRUST_BOND - 1;
        helper.assertTrue(!Amado.trusts(data), "a stranger");
        helper.assertTrue(!Amado.grantTrustIfReady(player, data), "not enough bond yet");
        rec.bond = Amado.TRUST_BOND;
        helper.assertTrue(Amado.grantTrustIfReady(player, data) && Amado.trusts(data), "the deal is made");
        helper.assertTrue(!Amado.grantTrust(player, data), "only once");
        helper.succeed();
    }

    /** The surgery: an engineered body, his limbs, and his kill switch; then his other procedure takes it out. */
    @GameTest(template = "empty", batch = BATCH)
    public static void hisSurgeryAndTheKillSwitch(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ShinobiData data = ProgressGameTests.data(player);
        MasterDefinition def = MasterData.get(Amado.ID);
        MasterDefinition.Lesson surgery = def.lessons().stream().filter(l -> MasterPerks.ENGINEERED_SURGERY.equals(l.service())).findFirst().orElseThrow();
        MasterDefinition.Lesson removal = def.lessons().stream().filter(l -> MasterPerks.REMOVE_KILL_SWITCH.equals(l.service())).findFirst().orElseThrow();
        helper.assertTrue(MasterPerks.serviceBlocker(player, data, removal) != null, "no switch to remove yet");
        helper.assertTrue(MasterPerks.serviceBlocker(player, data, surgery) == null, "the surgery is open");
        helper.assertTrue(MasterPerks.perform(player, data, def, surgery), "he operates");
        helper.assertTrue(Births.body(data, Engineered.KIND), "an engineered body");
        helper.assertTrue(data.dna().killSwitch() && "amado".equals(Births.maker(data.dna())), "his switch, his name on it");
        helper.assertTrue(Engineered.LIMBS.stream().allMatch(id -> data.jutsu().knows(id)), "the limbs");
        helper.assertTrue(MasterPerks.serviceBlocker(player, data, surgery) != null, "not twice");
        helper.assertTrue(MasterPerks.perform(player, data, def, removal) && !data.dna().killSwitch(), "the switch comes out");
        helper.assertTrue(Births.body(data, Engineered.KIND), "the body stays");
        helper.succeed();
    }
}
