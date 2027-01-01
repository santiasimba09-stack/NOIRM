package com.senrigan.horizon;

import com.noirm.jutsu.JutsuData;
import com.noirm.world.GreatPower;
import com.senrigan.Senrigan;
import com.senrigan.world.AtlasMap;
import com.senrigan.world.Spot;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.RandomSource;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** What stands on the horizon: battles, pillars of chakra, signal fires. */
@GameTestHolder(Senrigan.ID)
@PrefixGameTestTemplate(false)
public final class HorizonGameTests {
    private static final long SEED = 20261230L;

    private HorizonGameTests() {}

    /** Every jutsu that shows on the horizon is one the game knows. */
    @GameTest(templateNamespace = "noirm", template = "empty", batch = "senrigan_horizon")
    public static void greatJutsuExist(GameTestHelper helper) {
        for (String path : GreatPower.arts()) {
            helper.assertTrue(JutsuData.get(new net.minecraft.resources.ResourceLocation("noirm", path)) != null, "no such jutsu: " + path);
        }
        helper.succeed();
    }

    /** A far battle is fought on dry open ground away from every village. */
    @GameTest(templateNamespace = "noirm", template = "empty", batch = "senrigan_horizon", timeoutTicks = 1200)
    public static void battlesAreFoughtInTheOpen(GameTestHelper helper) {
        AtlasMap map = AtlasMap.of(SEED, 2);
        RandomSource r = RandomSource.create(5);
        int found = 0;
        for (int i = 0; i < 12; i++) {
            BlockPos from = new BlockPos(i * 900 - 5000, 80, i * 700 - 4000), at = Horizon.field(map, from, r, 1300, 4800);
            if (at == null) {
                continue;
            }
            found++;
            Spot s = map.column(at.getX(), at.getZ());
            double d = Math.hypot(at.getX() - from.getX(), at.getZ() - from.getZ());
            helper.assertTrue(!s.wet() && d > 1290 && d < 4810 && map.settlementsNear(at.getX(), at.getZ(), 260).isEmpty(), "a bad field at " + at.toShortString());
        }
        helper.assertTrue(found >= 8, "only " + found + " fields found");
        helper.succeed();
    }

    /** A sight arrives as it was sent. */
    @GameTest(templateNamespace = "noirm", template = "empty", batch = "senrigan_horizon")
    public static void aSightArrivesAsItWasSent(GameTestHelper helper) {
        for (Sight.Kind kind : Sight.Kind.values()) {
            Sight a = new Sight(kind, 77, -5000.5, 91, 12000.5, 0xFF8A30, 1.4f, 900);
            FriendlyByteBuf buf = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
            a.write(buf);
            helper.assertTrue(a.equals(Sight.read(buf)) && !buf.isReadable(), kind + " changed on its way");
            buf.release();
        }
        helper.succeed();
    }
}
