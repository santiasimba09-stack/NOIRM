package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.living.news.LetterHawk;
import com.noirm.living.news.LetterItem;
import com.noirm.living.news.LetterPost;
import com.noirm.master.MasterItems;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** News by messenger hawk: a real bird with a real letter. */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LetterGameTests {
    private LetterGameTests() {}

    @GameTest(template = "empty", batch = "noirm_letters")
    public static void aLetterKeepsWhatItSays(GameTestHelper helper) {
        ItemStack letter = LetterItem.write(Component.literal("War"), Component.translatable("living.news.uchiha_seen", "Saki"), 12);
        helper.assertTrue(LetterItem.title(letter).getString().equals("War"), "its title");
        helper.assertTrue(LetterItem.text(letter).getString().contains("Saki"), "its words: " + LetterItem.text(letter).getString());
        helper.assertTrue(LetterItem.day(letter) == 12 && !LetterItem.read(letter), "its day, and nobody read it");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_letter_hawk", timeoutTicks = 400)
    public static void theHawkLandsAndHandsOverItsLetter(GameTestHelper helper) {
        ServerPlayer player = ProgressGameTests.player(helper);
        Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new net.minecraft.core.BlockPos(1, 2, 1)));
        player.moveTo(at.x, at.y, at.z, 0, 0);
        LetterHawk hawk = LetterPost.fly(player, new ArrayList<>(List.of(LetterItem.write(Component.literal("War"), Component.literal("It is over."), 3))));
        helper.assertTrue(hawk != null && hawk.distanceTo(player) > 30, "it starts far off");
        hawk.hurt(helper.getLevel().damageSources().magic(), 100);
        helper.assertTrue(hawk.isAlive(), "nobody kills the messenger");
        helper.succeedWhen(() -> {
            hawk.aiStep(); // far from the test's own ground nothing ticks it
            helper.assertTrue(!hawk.isAirborne(), "it is still in the air, " + hawk.distanceTo(player) + " away");
            helper.assertTrue(hawk.distanceTo(player) < 6, "it sits near");
            hawk.interact(player, InteractionHand.MAIN_HAND);
            helper.assertTrue(player.getMainHandItem().is(MasterItems.LETTER.get()), "the letter is in the hand: " + player.getMainHandItem());
            helper.assertTrue(hawk.isLeaving() && hawk.letters() == 0, "and it leaves");
            hawk.discard();
        });
    }
}
