package com.noirm.clanlife;

import com.noirm.Noirm;
import com.noirm.entity.SparringNinja;
import com.noirm.gametest.TestWorld;
import com.noirm.heart.Asks;
import com.noirm.heart.Heart;
import com.noirm.heart.HeartData;
import com.noirm.world.village.BuiltVillages;
import com.noirm.bounty.NinjaClass;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Obito, after the night of the masked man failed: at dusk he stands at the edge of the village he came to burn, without
 * the mask. He only talks to somebody with more love in them than hate. Fight him, then stand with him when raiders come
 * for that village, and he may stay.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class WithoutTheMask {
    public static final int STRANGER = 0, SPOKE = 1, FOUGHT = 2, STOOD = 3, TOGETHER = 4;
    public static final int AGAIN = 3, SENT_AWAY = 6, RAIDERS = 5, NEAR = 110;
    public static final float CHANCE = 0.3f;
    private static final String LOOK = "obito_bare:1";

    private enum Phase { WAITS, SPAR, RAID }

    private static final class Dusk {
        final SparringNinja he;
        final List<SparringNinja> raiders = new ArrayList<>();
        Phase phase = Phase.WAITS;
        long since;

        Dusk(SparringNinja he, long now) {
            this.he = he;
            since = now;
        }
    }

    private static final Map<UUID, Dusk> DUSKS = new HashMap<>();

    private WithoutTheMask() {}

    private static CompoundTag of(Player player) {
        CompoundTag deeds = ClanDeeds.of(player);
        if (!deeds.contains("Obito")) {
            deeds.put("Obito", new CompoundTag());
        }
        return deeds.getCompound("Obito");
    }

    public static int stage(Player player) {
        return of(player).getInt("Stage");
    }

    @SubscribeEvent
    public static void withoutTheMaskTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        Dusk dusk = DUSKS.get(player.getUUID());
        if (dusk != null) {
            tick(player, dusk);
            return;
        }
        if (player.tickCount % 100 != 41 || player.tickCount < 600 || player.isSpectator() || TestWorld.isTestServer(player.server) || player.level() != player.server.overworld()) {
            return;
        }
        ServerLevel level = player.serverLevel();
        long t = level.getDayTime() % 24000, day = ClanDeeds.day(player);
        CompoundTag tag = of(player);
        if (t < 11800 || t > 13600 || stage(player) == TOGETHER || day < tag.getLong("Next") || tag.getLong("Rolled") == day || !MaskedMan.of(level).won() || !HouseOrders.calm(player)
                || !Visitors.about(level, Visitors.OBITO) || BuiltVillages.of(level).nearest(player.blockPosition(), NEAR) == null) {
            return;
        }
        tag.putLong("Rolled", day);
        if (stage(player) != STRANGER || player.getRandom().nextFloat() < CHANCE) {
            begin(player);
        }
    }

    /** He stands there now, his back to you. (command and tests) */
    public static boolean begin(ServerPlayer player) {
        end(player);
        Vec3 at = Visitors.place(player, 9, 14, true);
        SparringNinja he = at == null ? null : Visitors.come(player, Visitors.OBITO, at);
        if (he == null) {
            return false;
        }
        he.changeOutfit(LOOK);
        he.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.item.ItemStack.EMPTY);
        Visitors.face(he, he.getEyePosition().add(at.subtract(player.position()).multiply(1, 0, 1)));
        DUSKS.put(player.getUUID(), new Dusk(he, player.level().getGameTime()));
        com.noirm.dojutsu.kamui.KamuiVortex.flash(player.serverLevel(), he);
        player.sendSystemMessage(Component.translatable(stage(player) == STRANGER ? "obito.noirm.scene" : "obito.noirm.back").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        return true;
    }

    private static void end(ServerPlayer player) {
        Dusk dusk = DUSKS.remove(player.getUUID());
        if (dusk != null) {
            if (Spar.sparring(player) && Spar.between(player, dusk.he)) {
                Spar.finish(player, false);
            }
            if (Visitors.here(dusk.he)) {
                com.noirm.dojutsu.kamui.KamuiVortex.flash((ServerLevel) dusk.he.level(), dusk.he);
                dusk.he.discard();
            }
            dusk.raiders.stream().filter(Visitors::here).forEach(SparringNinja::discard);
        }
    }

    private static void leave(ServerPlayer player, Dusk dusk, String line, int days) {
        if (line != null) {
            ClanPeople.say(player, dusk.he, line);
        }
        of(player).putLong("Next", ClanDeeds.day(player) + days);
        end(player);
    }

    private static void tick(ServerPlayer player, Dusk dusk) {
        long now = player.level().getGameTime(), in = now - dusk.since;
        if (!Visitors.here(dusk.he) || dusk.he.level() != player.level() || !player.isAlive() || dusk.he.distanceTo(player) > 80) {
            leave(player, dusk, null, AGAIN);
            return;
        }
        switch (dusk.phase) {
            case WAITS -> {
                if (dusk.he.distanceTo(player) < 6) {
                    Visitors.look(dusk.he, player.getEyePosition());
                }
                if (in > 20 * 180) {
                    leave(player, dusk, null, 1);
                }
            }
            case SPAR -> {}
            case RAID -> raid(player, dusk, in);
        }
    }

    // ================================================================ talking

    private static Component t(String key) {
        return Component.translatable("obito.noirm." + key);
    }

    static void spoken(ServerPlayer player, SparringNinja he, boolean struck) {
        Dusk dusk = DUSKS.get(player.getUUID());
        if (dusk == null || dusk.he != he || dusk.phase != Phase.WAITS || struck) {
            return;
        }
        Visitors.face(he, player.getEyePosition());
        HeartData heart = Heart.of(player);
        if (heart.hate() > heart.love() || heart.isDark()) {
            leave(player, dusk, "obito.noirm.like_me", SENT_AWAY);
            return;
        }
        switch (stage(player)) {
            case STRANGER -> ask(player, dusk, List.of(t("talk.1"), t("talk.2")), List.of(t("talk.why"), t("talk.go")), answer -> {
                if (answer != 0) {
                    leave(player, dusk, "obito.noirm.later", AGAIN);
                    return;
                }
                of(player).putInt("Stage", SPOKE);
                ask(player, dusk, List.of(t("why.1"), t("why.2"), t("why.3")), List.of(t("fight.yes"), t("talk.go")), then -> fight(player, dusk, then));
            });
            case SPOKE -> ask(player, dusk, List.of(t("fight.again")), List.of(t("fight.yes"), t("talk.go")), then -> fight(player, dusk, then));
            case FOUGHT -> ask(player, dusk, List.of(t("raid.1"), t("raid.2")), List.of(t("raid.yes"), t("talk.go")), answer -> {
                if (answer == 0) {
                    startRaid(player);
                } else {
                    leave(player, dusk, "obito.noirm.later", AGAIN);
                }
            });
            default -> ask(player, dusk, List.of(t("join.1"), t("join.2")), List.of(t("join.yes"), t("join.no")), answer -> {
                if (answer != 0) {
                    leave(player, dusk, "obito.noirm.later", AGAIN);
                    return;
                }
                ClanPeople.say(player, dusk.he, "obito.noirm.join.reply");
                if (Visitors.walksWith(player, dusk.he, Visitors.OBITO)) {
                    DUSKS.remove(player.getUUID());
                    of(player).putInt("Stage", TOGETHER);
                    Heart.love(player, 8f, "friend");
                } else {
                    leave(player, dusk, "obito.noirm.join.full", 1);
                }
            });
        }
    }

    private static void ask(ServerPlayer player, Dusk dusk, List<Component> text, List<Component> options, java.util.function.IntConsumer answer) {
        Asks.ask(player, Asks.Mood.UCHIHA, t("title"), text, options, index -> {
            if (DUSKS.get(player.getUUID()) == dusk && dusk.phase == Phase.WAITS && Visitors.here(dusk.he)) {
                answer.accept(index);
            }
        });
    }

    private static void fight(ServerPlayer player, Dusk dusk, int answer) {
        if (answer != 0) {
            leave(player, dusk, "obito.noirm.later", AGAIN);
            return;
        }
        dusk.phase = Phase.SPAR;
        dusk.since = player.level().getGameTime();
        float strength = Mth.clamp(NinjaClass.power(player) * 1.15f, 40f, 235f);
        dusk.he.setCombatStats(strength, strength);
        Visitors.still(dusk.he, false);
        Spar.start(player, dusk.he, won -> {
            if (DUSKS.get(player.getUUID()) != dusk) {
                return;
            }
            boolean stoodUp = won || player.level().getGameTime() - dusk.since > 20 * 40; // he only wants to see whether you stay on your feet
            Visitors.still(dusk.he, true);
            if (stoodUp) {
                of(player).putInt("Stage", FOUGHT);
            }
            leave(player, dusk, won ? "obito.noirm.fight.won" : stoodUp ? "obito.noirm.fight.stood" : "obito.noirm.fight.fell", stoodUp ? 1 : AGAIN);
        });
    }

    // ================================================================ the raid

    /** They come out of the dusk for the village, and this time he stands in front of it. (public for tests) */
    public static void startRaid(ServerPlayer player) {
        Dusk dusk = DUSKS.get(player.getUUID());
        if (dusk == null) {
            return;
        }
        ServerLevel level = player.serverLevel();
        dusk.phase = Phase.RAID;
        dusk.since = level.getGameTime();
        float mine = NinjaClass.power(player);
        dusk.he.setCombatStats(Mth.clamp(mine * 1.2f, 60f, 235f), Mth.clamp(mine * 1.2f, 60f, 235f));
        Visitors.still(dusk.he, false);
        dusk.he.setInvulnerable(true); // he has decided to live
        double a = level.random.nextDouble() * Math.PI * 2;
        for (int i = 0; i < RAIDERS; i++) {
            Vec3 at = null;
            for (int tries = 0; tries < 12 && at == null; tries++) {
                double turn = a + (i - RAIDERS / 2) * 0.16 + (tries / 3) * 0.7, r = 20 + level.random.nextInt(6) - tries;
                at = Visitors.stand(level, player.position().add(Math.cos(turn) * r, 0, Math.sin(turn) * r));
            }
            SparringNinja n = at == null ? null : ClanPeople.make(level, null, BlockPos.containing(at), Mth.clamp(mine * (i == 0 ? 0.95f : 0.65f), 24f, 190f));
            if (n == null) {
                continue;
            }
            n.setCustomName(Component.translatable(i == 0 ? "obito.noirm.raider.leader" : "obito.noirm.raider"));
            n.setPersistenceRequired();
            n.getPersistentData().putBoolean("NoirmRiverHunter", true); // (gone when the world is closed, like the others)
            level.addFreshEntity(n);
            n.setTarget(i % 2 == 0 ? player : dusk.he);
            dusk.raiders.add(n);
        }
        ClanPeople.say(player, dusk.he, "obito.noirm.raid.go");
        level.playSound(null, player.blockPosition(), SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 1f, 0.9f);
    }

    private static void raid(ServerPlayer player, Dusk dusk, long in) {
        dusk.raiders.removeIf(r -> !Visitors.here(r) || r.isYielded());
        if (dusk.raiders.isEmpty()) {
            Visitors.still(dusk.he, true);
            dusk.phase = Phase.WAITS;
            dusk.since = player.level().getGameTime();
            of(player).putInt("Stage", STOOD);
            BuiltVillages.Entry village = BuiltVillages.of(player.serverLevel()).nearest(player.blockPosition(), NEAR);
            if (village != null) {
                com.noirm.heart.Standing.of(player.serverLevel()).add(player, village.centre(), 15, null);
            }
            ClanPeople.say(player, dusk.he, "obito.noirm.raid.over");
            return;
        }
        if (in % 20 == 0) {
            for (SparringNinja r : dusk.raiders) {
                if (r.getTarget() == null) {
                    r.setTarget(player.getRandom().nextBoolean() ? player : dusk.he);
                }
            }
            if (dusk.he.getTarget() == null || !dusk.he.getTarget().isAlive() || dusk.he.getTarget() == player) {
                dusk.he.setTarget(dusk.raiders.get(player.getRandom().nextInt(dusk.raiders.size())));
            }
        }
        if (in > 20 * 60 * 5) {
            leave(player, dusk, null, AGAIN);
        }
    }

    /** For the command: "meet", "fought" (he comes back for the raid), "stood" (and stays) or "forget". */
    public static boolean force(ServerPlayer player, String what) {
        end(player);
        ClanDeeds.of(player).remove("Obito");
        of(player).putInt("Stage", what.equals("fought") ? FOUGHT : what.equals("stood") ? STOOD : STRANGER);
        return what.equals("forget") || begin(player);
    }

    @SubscribeEvent
    public static void withoutTheMaskStopped(ServerStoppedEvent event) {
        DUSKS.clear();
    }
}
