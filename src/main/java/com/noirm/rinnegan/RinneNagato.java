package com.noirm.rinnegan;

import com.noirm.bounty.BingoBook;
import com.noirm.bounty.BingoEntry;
import com.noirm.entity.SparringNinja;
import com.noirm.heart.Asks;
import com.noirm.heart.Standing;
import com.noirm.living.news.NewsTier;
import com.noirm.living.news.WorldNews;
import com.noirm.player.ShinobiCapability;
import com.noirm.sound.NoirmSounds;
import com.noirm.world.village.BuiltVillages;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.entity.EntityTypeTest;

import java.util.List;

/**
 * Nagato talks first (docs/WAVE_RINNEGAN_2.md, answers 80 and 81). He wants to know what somebody who came all this way knows about pain. What you say, and what
 * you have done, decides how it ends: his six get up; or you stay with him for five days; or he does one good thing with those eyes, and it is the last one.
 */
@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid = com.noirm.Noirm.MOD_ID)
public final class RinneNagato {
    /** In his own data: how far this has got, with whom, and until which day somebody stays. */
    private static final String STATE = "NoirmNagato", WITH = "NoirmNagatoWith", UNTIL = "NoirmNagatoUntil";
    private static final int WAITS = 0, TALKS = 1, FIGHTS = 2, TEACHES = 3, GIVES = 4;
    /** He speaks to whoever is this near, and lets it go when they are this far; days somebody stays; how much more each of his lessons is worth. */
    private static final double SPEAKS = 9, LETS_GO = 34;
    private static final int STAYS = 5, LESSONS = 3;
    private static final double REACHES = 600;

    private RinneNagato() {}

    private static CompoundTag own(SparringNinja he) {
        return he.getPersistentData();
    }

    /** True: he hasn't made up his mind about {@code near} yet, and nobody gets up. */
    static boolean talks(ServerLevel level, SparringNinja he, Player near) {
        int state = own(he).getInt(STATE);
        if (state >= FIGHTS || he.getHealth() < he.getMaxHealth() - 0.5f || !(near instanceof ServerPlayer player) || player.connection == null) {
            if (state < FIGHTS) {
                own(he).putInt(STATE, FIGHTS);
            }
            return state >= TEACHES;
        }
        double far = he.distanceTo(player);
        if (level.getGameTime() % 4 == 0) {
            RinneTeachers.look(he, player);
        }
        if (state == TALKS && far > LETS_GO) {
            own(he).putInt(STATE, WAITS);
        } else if (state == WAITS && far < SPEAKS && !Asks.waiting(player)) {
            own(he).putInt(STATE, TALKS);
            own(he).putUUID(WITH, player.getUUID());
            RinneArts.sound(level, he.position(), NoirmSounds.RINNE_BOWL.get(), 2f, 0.55f);
            Rinnegan.ripple(level, he.position().add(0, 0.08, 0), 0.4f, 14f, 50, 0.7f, 0.5f, 0xB9A4FF, RinnePackets.Ripple.FLAT);
            RinneClock.later(level, 24, () -> first(level, player, he));
        }
        return true;
    }

    /** Nothing that walks by gets between two people who are talking. */
    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void noInterruption(net.minecraftforge.event.entity.living.LivingAttackEvent event) {
        if (event.getEntity() instanceof SparringNinja he && !he.level().isClientSide && RinneNpcs.has(he) && RinneNpcs.kind(he) == RinneNpcs.Kind.NAGATO && own(he).getInt(STATE) < FIGHTS
                && !(event.getSource().getEntity() instanceof Player) && !event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            event.setCanceled(true);
        }
    }

    private static boolean gone(ServerPlayer player, SparringNinja he) {
        return !he.isAlive() || he.isRemoved() || !player.isAlive() || player.level() != he.level() || own(he).getInt(STATE) >= FIGHTS && own(he).getInt(STATE) != TEACHES;
    }

    private static Component line(String key) {
        return Component.translatable("npc.noirm.rings.nagato.talk." + key);
    }

    private static Component answer(String key) {
        return Component.translatable("answer.noirm.rings.nagato." + key);
    }

    private static void first(ServerLevel level, ServerPlayer player, SparringNinja he) {
        if (gone(player, he)) {
            return;
        }
        Asks.ask(player, Asks.Mood.RINNE, he.getDisplayName(), List.of(line("0"), line("1"), line("2")), List.of(answer("left"), answer("teaches"), answer("give"), answer("unknown")), pick -> {
            int weight = new int[] {2, 1, -2, 1}[pick];
            boolean school = pick == 1;
            if (!gone(player, he)) {
                second(level, player, he, weight, school, pick);
            }
        });
    }

    private static void second(ServerLevel level, ServerPlayer player, SparringNinja he, int weight, boolean school, int said) {
        boolean has = ShinobiCapability.get(player).map(d -> d.eyes().rinne().has()).orElse(false);
        Asks.ask(player, Asks.Mood.RINNE, he.getDisplayName(), List.of(line("said." + said), line(has ? "yours" : "these")), List.of(answer("back"), answer("nobody"), answer("same"), answer("want")), pick -> {
            if (gone(player, he)) {
                return;
            }
            int all = weight + new int[] {2, 1, 0, -3}[pick] + deeds(player);
            ends(level, player, he, all, school || pick == 2);
        });
    }

    /** What he can see on somebody without asking. */
    static int deeds(ServerPlayer player) {
        RinneData rinne = Rinnegan.data(player);
        if (rinne == null) {
            return 0;
        }
        int woken = rinne.deed(RinneDeed.WOKEN);
        return (woken >= 20 ? 2 : woken >= 3 ? 1 : 0) - Math.min(3, rinne.deed(RinneDeed.VILLAGES) * 2);
    }

    private static void ends(ServerLevel level, ServerPlayer player, SparringNinja he, int all, boolean school) {
        if (all >= 3) {
            Asks.ask(player, Asks.Mood.RINNE, he.getDisplayName(), List.of(line("tired.0"), line("tired.1"), line("tired.2")), List.of(answer("let"), answer("stay"), answer("fight")), pick -> {
                if (gone(player, he)) {
                    return;
                }
                switch (pick) {
                    case 0 -> gives(level, he, player);
                    case 1 -> stays(level, player, he);
                    default -> fights(level, player, he, "fight");
                }
            });
        } else if (all >= 0 || school) {
            Asks.ask(player, Asks.Mood.RINNE, he.getDisplayName(), List.of(line("like_me.0"), line("like_me.1")), List.of(answer("stay"), answer("fight")), pick -> {
                if (gone(player, he)) {
                    return;
                }
                if (pick == 0) {
                    stays(level, player, he);
                } else {
                    fights(level, player, he, "fight");
                }
            });
        } else {
            fights(level, player, he, "nothing_left");
        }
    }

    private static void fights(ServerLevel level, ServerPlayer player, SparringNinja he, String says) {
        RinneTeachers.answer(player, he, line(says));
        own(he).putInt(STATE, FIGHTS);
        he.setTarget(player);
    }

    /** Five days: whatever he knows, three times as much of it as anybody else can show. The rest of the world hears where you are. */
    private static void stays(ServerLevel level, ServerPlayer player, SparringNinja he) {
        own(he).putInt(STATE, TEACHES);
        own(he).putUUID(WITH, player.getUUID());
        own(he).putLong(UNTIL, Rinnegan.day(level) + STAYS);
        own(he).putInt(RinneVisits.TWICE, LESSONS);
        RinneNpcs.make(he, RinneNpcs.Kind.TEACHER, RinnePath.OUTER, 2, true);
        RinneTeachers.answer(player, he, line("stay"));
        player.sendSystemMessage(Component.translatable("message.noirm.rinnegan.nagato.stay", STAYS).withStyle(ChatFormatting.GRAY));
        WorldNews.post(player.server, NewsTier.WORLD, "news.noirm.rinnegan.nagato_with", player.getDisplayName());
        Standing standing = Standing.of(level);
        for (BuiltVillages.Entry one : BuiltVillages.of(level).all()) {
            standing.set(player.getUUID(), one, Math.max(Standing.SHUT + 1, standing.get(player.getUUID(), one) - 8));
        }
    }

    /** Before a lesson: the days are over, and he asks what now. True: that was all for today. */
    static boolean asks(ServerPlayer player, SparringNinja he) {
        if (own(he).getInt(STATE) != TEACHES || Rinnegan.day(player.level()) < own(he).getLong(UNTIL) || !he.isAlive()) {
            return false;
        }
        ServerLevel level = player.serverLevel();
        Asks.ask(player, Asks.Mood.RINNE, he.getDisplayName(), List.of(line("after.0"), line("after.1")), List.of(answer("let"), answer("fight"), answer("leave")), pick -> {
            if (gone(player, he)) {
                return;
            }
            switch (pick) {
                case 0 -> gives(level, he, player);
                case 1 -> {
                    RinneNpcs.make(he, RinneNpcs.Kind.NAGATO, RinnePath.DEVA, 2, true);
                    fights(level, player, he, "fight");
                }
                default -> { // he stays where he is, and it is worth what anybody's lesson is worth
                    own(he).putLong(UNTIL, Long.MAX_VALUE);
                    own(he).putInt(RinneVisits.TWICE, 1);
                    RinneTeachers.answer(player, he, line("leave"));
                }
            }
        });
        return true;
    }

    /** Everything he has left goes out into the ground, and whoever lies in it gets up. */
    static void gives(ServerLevel level, SparringNinja he, ServerPlayer player) {
        own(he).putInt(STATE, GIVES);
        RinneNpcs.make(he, RinneNpcs.Kind.TEACHER, RinnePath.OUTER, 2, true);
        he.setInvulnerable(true);
        RinneTeachers.answer(player, he, line("gives.0"));
        RinneArts.pose(he, "hold", 110);
        for (int i = 0; i < 5; i++) { // six rings come home to him
            RinnePath path = RinnePath.byId(i);
            RinneClock.later(level, 20 + i * 16, () -> {
                Rinnegan.ripple(level, he.position().add(0, 0.1, 0), 30f, 0.4f, 26, 0.9f, 0.6f, path.color(), RinnePackets.Ripple.FLAT);
                RinneArts.sound(level, he.position(), NoirmSounds.RINNE_BOWL.get(), 2.6f, path.tone() + 0.2f);
            });
        }
        RinneClock.later(level, 116, () -> {
            if (!he.isAlive() || he.isRemoved()) {
                return;
            }
            RinneTeachers.answer(player, he, line("gives.1"));
            List<WheelDead.Dead> round = WheelDead.of(level.getServer()).near(level, he.position(), REACHES);
            RinneReturn.everybody(he, round);
        });
        RinneClock.later(level, 230, () -> {
            Component where = RinneReckoning.raised(player);
            Component land = RinneScars.of(level.getServer()).livesAgain(level, player.getUUID());
            Component place = where != null ? where : land;
            RinneTeachers.answer(player, he, line("gives.2"));
            WorldNews.post(level.getServer(), NewsTier.WORLD, place == null ? "news.noirm.rinnegan.nagato_gave" : "news.noirm.rinnegan.nagato_gave.place", player.getDisplayName(), place == null ? "" : place);
            RinneCompany.sees(player, "woken");
        });
        RinneClock.later(level, 330, () -> ends(level, he, player));
    }

    private static void ends(ServerLevel level, SparringNinja he, ServerPlayer player) {
        if (!he.isAlive() || he.isRemoved()) {
            return;
        }
        Rinnegan.ripple(level, he.position().add(0, 0.1, 0), 0.4f, 40f, 70, 0.8f, 0.8f, RinneReturn.COLOR, RinnePackets.Ripple.FLAT);
        level.sendParticles(ParticleTypes.CHERRY_LEAVES, he.getX(), he.getY() + 1.4, he.getZ(), 90, 1.2, 1.2, 1.2, 0.02);
        level.sendParticles(ParticleTypes.WHITE_ASH, he.getX(), he.getY() + 0.8, he.getZ(), 160, 0.4, 0.6, 0.4, 0.01);
        RinneArts.sound(level, he.position(), NoirmSounds.RINNE_BOWL.get(), 3f, 0.45f);
        level.addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(level, he.getX(), he.getY() + 0.5, he.getZ(), RinneEyesItem.of(he.getName().getString())));
        ShinobiCapability.get(player).filter(d -> d.eyes().rinne().has()).ifPresent(data -> {
            for (RinnePath path : RinnePath.values()) {
                RinneMastery.learn(player, data.eyes().rinne(), path, RinneTeachers.LESSON);
            }
            Rinnegan.changed(player, data);
        });
        com.noirm.heart.Heart.spared(player);
        BingoBook book = BingoBook.get(level.getServer());
        for (BingoEntry page : List.copyOf(book.entries())) {
            if (RinneLegends.ROLE.equals(page.role) && "nagato".equals(page.roleData) && page.active()) {
                page.status = BingoEntry.Status.CLAIMED; // nobody is paid for this
                page.claimedAt = level.getGameTime();
                book.setDirty();
            }
        }
        he.stopRiding();
        he.discard();
    }

    /** For the command: the nearest of him (null: he isn't here). */
    static SparringNinja near(ServerPlayer player) {
        return player.serverLevel().getEntities(EntityTypeTest.forClass(SparringNinja.class), player.getBoundingBox().inflate(80), n -> n.isAlive() && own(n).contains(STATE)).stream().findFirst().orElse(null);
    }

    static boolean quiet(LivingEntity he) {
        return he.getPersistentData().getInt(STATE) == GIVES;
    }
}
