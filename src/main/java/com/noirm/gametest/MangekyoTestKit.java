package com.noirm.gametest;

import static com.noirm.gametest.TestKit.floor;

import com.noirm.clan.ClanSystem;
import com.noirm.dojutsu.Mangekyo;
import com.noirm.dojutsu.MangekyoAbility;
import com.noirm.dojutsu.MangekyoPattern;
import com.noirm.dojutsu.Sharingan;
import com.noirm.dojutsu.Susanoo;
import com.noirm.jutsu.JutsuBehaviors;
import com.noirm.jutsu.JutsuContext;
import com.noirm.jutsu.JutsuData;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Players with an open Mangekyō, for the tests of what it does. */
final class MangekyoTestKit {
    private MangekyoTestKit() {}

    /** An Uchiha at the west edge of the floor with {@code pattern}'s eyes open and chakra to spare. */
    static Player user(GameTestHelper helper, MangekyoPattern pattern) {
        floor(helper);
        return open(helper, helper.makeMockPlayer(), pattern);
    }

    /** {@code player} at the west edge of the floor, their Mangekyō open. */
    static <P extends Player> P open(GameTestHelper helper, P player, MangekyoPattern pattern) {
        Vec3 pos = helper.absoluteVec(new Vec3(0.5, 1, 1.5));
        player.moveTo(pos.x, pos.y, pos.z, 0, 0);
        ShinobiData data = data(player);
        ClanSystem.assign(player, data, TestClans.SHARINGAN);
        for (int i = 0; i < 3; i++) {
            Sharingan.advance(player, data, "x");
        }
        Mangekyo.awaken(player, data, Mangekyo.Route.COMMAND);
        data.eyes().setPattern(pattern.ordinal());
        data.eyes().setActive(true);
        fill(data);
        return player;
    }

    static Player user(GameTestHelper helper, MangekyoAbility left, MangekyoAbility right) {
        Player player = user(helper, MangekyoPattern.LATTICE);
        data(player).eyes().setAbilities(left, right);
        Mangekyo.syncJutsu(data(player));
        return player;
    }

    static void fill(ShinobiData data) {
        data.setChakra(data.getMaxChakra());
    }

    /** Raises Susanoo and lets it grow as far as it was trained. */
    static void raise(Player player) {
        fill(data(player));
        Susanoo.summon(player, 1f);
        for (int i = 0; i < Susanoo.GROW_TICKS * 3 + 5; i++) {
            fill(data(player));
            Susanoo.tick(player);
        }
    }

    static void cast(Player player, MangekyoAbility ability, float charge) {
        ResourceLocation id = ability.jutsu();
        JutsuBehaviors.get(JutsuData.get(id).behavior()).cast(new JutsuContext(player, id, JutsuData.get(id), 1f, charge));
    }

    static ShinobiData data(Player player) {
        return ShinobiCapability.get(player).orElseThrow(() -> new IllegalStateException("no shinobi data"));
    }
}
