package com.noirm.clanlife;

import com.noirm.Noirm;
import com.noirm.entity.SparringNinja;
import com.noirm.heart.Asks;
import com.noirm.heart.Heart;
import com.noirm.player.ShinobiCapability;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * Talking to the Hyūga who have a part to play: the head in the great house, the keeper of the dojo, the teacher from the
 * branch, the child, and the old gardener by the pond. What each of them offers depends on whose blood you have, which
 * house you were born in and what they think of you ({@link HouseRespect}).
 */
public final class HyugaPeople {
    /** The sign that closes a mark, as a technique ({@code data/noirm/jutsu/byakugan/caged_bird.json}); only the main house is shown it. */
    public static final ResourceLocation SIGN = Noirm.id("byakugan/caged_bird");

    private HyugaPeople() {}

    /** A question whose answers do something; the last answer is always leaving. */
    static final class Menu {
        private final List<Component> options = new ArrayList<>();
        private final List<Runnable> does = new ArrayList<>();

        Menu add(String key, Runnable what, Object... args) {
            options.add(Component.translatable(key, args));
            does.add(what);
            return this;
        }

        void ask(ServerPlayer player, SparringNinja who, Asks.Mood mood, List<Component> text) {
            options.add(Component.translatable("clan.noirm.hyuga.leave"));
            Asks.ask(player, mood, who.getDisplayName(), text, options, answer -> {
                if (answer < does.size() && who.isAlive() && who.distanceTo(player) < 12) {
                    does.get(answer).run();
                }
            });
        }
    }

    static Component text(String key, Object... args) {
        return Component.translatable(key, args);
    }

    /** What a teacher can do for you today, as answers. */
    private static void lessons(Menu menu, ServerPlayer player, SparringNinja who, ClanPeople.Part part) {
        if (HouseLessons.today(player, part)) {
            return;
        }
        for (HouseLessons.Lesson lesson : HouseLessons.from(player, part)) {
            if (allowed(player, lesson)) {
                menu.add("clan.noirm.lesson.ask." + lesson.key(), () -> lesson(player, who, lesson), lesson.times - HouseLessons.done(player, lesson));
            }
        }
    }

    /** The head's two arts are the main house's, until someone changes that. */
    static boolean allowed(ServerPlayer player, HouseLessons.Lesson lesson) {
        ClanGrounds.Grounds g = ClanGrounds.of(player.serverLevel()).nearest(ClanGrounds.HYUGA, player.blockPosition(), 200);
        boolean opened = g != null && g.has(CagedBird.OPENED);
        return switch (lesson) {
            case PALMS_64, ROTATION -> CagedSeal.hyuga(player) && (opened || !CagedSeal.sealed(player));
            case FIND_ROTATION -> CagedSeal.hyuga(player) && CagedSeal.sealed(player) && !opened;
            default -> true;
        };
    }

    private static void lesson(ServerPlayer player, SparringNinja who, HouseLessons.Lesson lesson) {
        Asks.ask(player, Asks.Mood.HYUGA, who.getDisplayName(), HouseRespect.lines("clan.noirm.lesson.says." + lesson.key(), 2),
                List.of(text("clan.noirm.lesson.begin"), text("clan.noirm.not_now")), answer -> {
                    if (answer == 0 && who.isAlive()) {
                        HouseLessons.begin(player, who, lesson);
                    }
                });
    }

    private static boolean white(ServerPlayer player) {
        return ShinobiCapability.get(player).map(d -> d.eyes().hasByakugan()).orElse(false);
    }

    // ================================================================ the head of the main house

    public static void head(ServerPlayer player, SparringNinja who, ClanGrounds.Grounds g) {
        if (StolenNight.headSpeaks(player, who, g)) {
            return;
        }
        boolean kin = CagedSeal.hyuga(player), main = CagedSeal.mainHouse(player);
        int respect = HouseRespect.get(player);
        if (!kin && respect < 20) {
            ClanPeople.say(player, who, "clan.noirm.talk.head_hyuga." + player.getRandom().nextInt(3));
            return;
        }
        Menu menu = new Menu();
        if (kin) {
            HouseOrders.offer(menu, player, who, g);
        }
        if (kin && CagedSeal.sealed(player) && !g.has(CagedBird.OPENED)) {
            menu.add("clan.noirm.hyuga.teach_me", () -> ClanPeople.say(player, who, "clan.noirm.head_hyuga.not_for_you"));
        }
        lessons(menu, player, who, ClanPeople.Part.HEAD_HYUGA);
        ShinobiCapability.get(player).ifPresent(d -> {
            if (main && !d.jutsu().knows(SIGN)) {
                menu.add("clan.noirm.hyuga.show_sign", () -> sign(player, who));
            }
        });
        CagedBird.headOffers(menu, player, who, g);
        String hello = main ? "clan.noirm.head_hyuga.main" : kin ? CagedSeal.freed(player) ? "clan.noirm.head_hyuga.freed" : "clan.noirm.head_hyuga.branch" : "clan.noirm.head_hyuga.guest";
        menu.ask(player, who, Asks.Mood.HYUGA, List.of(text(hello + "." + (respect <= -20 ? "cold" : respect >= HouseRespect.HEARD ? "warm" : "even")),
                text("clan.noirm.respect.now", HouseRespect.word(respect))));
    }

    private static void sign(ServerPlayer player, SparringNinja who) {
        Asks.ask(player, Asks.Mood.DARK, who.getDisplayName(), HouseRespect.lines("clan.noirm.head_hyuga.sign", 4), List.of(text("clan.noirm.head_hyuga.sign.learn"), text("clan.noirm.head_hyuga.sign.no")), answer -> {
            if (answer == 0) {
                ShinobiCapability.get(player).ifPresent(d -> {
                    d.jutsu().learn(SIGN, false);
                    d.jutsu().equipIfRoom(SIGN);
                    d.markPowersDirty();
                });
                player.sendSystemMessage(text("clan.noirm.head_hyuga.sign.yours").copy().withStyle(ChatFormatting.DARK_GREEN));
            } else {
                Heart.love(player, 5f, "left_sign");
                ClanPeople.say(player, who, "clan.noirm.head_hyuga.sign.silence");
            }
        });
    }

    // ================================================================ the keeper of the dojo

    public static void dojo(ServerPlayer player, SparringNinja who, ClanGrounds.Grounds g) {
        if (!white(player)) {
            ClanPeople.say(player, who, "clan.noirm.talk.dojo." + player.getRandom().nextInt(3));
            return;
        }
        Menu menu = new Menu();
        lessons(menu, player, who, ClanPeople.Part.DOJO);
        guidance(menu, player, who, ClanPeople.Part.DOJO);
        menu.ask(player, who, Asks.Mood.HYUGA, List.of(text(HouseLessons.today(player, ClanPeople.Part.DOJO) ? "clan.noirm.dojo.tomorrow" : HouseRespect.get(player) <= -20 ? "clan.noirm.dojo.cold" : "clan.noirm.dojo.hello")));
    }

    /** A few quiet words about what the eye is doing wrong: for a while it learns faster, without a fight. */
    private static void guidance(Menu menu, ServerPlayer player, SparringNinja who, ClanPeople.Part part) {
        CompoundTag deeds = ClanDeeds.of(player);
        String key = "Guided:" + part.key();
        if (deeds.contains(key) && deeds.getLong(key) == ClanDeeds.day(player)) {
            return;
        }
        menu.add("clan.noirm.hyuga.watch_me", () -> {
            deeds.putLong(key, ClanDeeds.day(player));
            com.noirm.dojutsu.ByakuganSight.guide(player, 6000);
            ClanPeople.say(player, who, "clan.noirm.guided." + player.getRandom().nextInt(4));
            player.sendSystemMessage(text("clan.noirm.guided.effect").copy().withStyle(ChatFormatting.AQUA));
        });
    }

    // ================================================================ the teacher from the branch

    public static void branch(ServerPlayer player, SparringNinja who, ClanGrounds.Grounds g) {
        if (HouseRespect.remembers(who, player)) {
            ClanPeople.say(player, who, "clan.noirm.branch.remembers." + player.getRandom().nextInt(2));
            return;
        }
        if (CagedBird.speaks(player, who, g)) {
            return;
        }
        if (!white(player)) {
            ClanPeople.say(player, who, "clan.noirm.talk.branch." + player.getRandom().nextInt(3));
            return;
        }
        Menu menu = new Menu();
        lessons(menu, player, who, ClanPeople.Part.BRANCH);
        guidance(menu, player, who, ClanPeople.Part.BRANCH);
        CagedBird.branchOffers(menu, player, who, g);
        String hello = g.has(CagedBird.OPENED) ? "free" : CagedSeal.mainHouse(player) ? "main" : CagedSeal.sealed(player) ? "kin" : "guest";
        menu.ask(player, who, Asks.Mood.HYUGA, List.of(text("clan.noirm.branch.hello." + hello)));
    }

    // ================================================================ the child, and the gardener

    public static void heir(ServerPlayer player, SparringNinja who, ClanGrounds.Grounds g) {
        if (HouseOrders.heir(player, who, g)) {
            return;
        }
        if (g.has(StolenNight.WON)) {
            ClanPeople.say(player, who, ClanDeeds.has(player, "HeirSaved") ? "clan.noirm.heir.saved." + player.getRandom().nextInt(2) : "clan.noirm.heir.after");
        } else {
            ClanPeople.say(player, who, "clan.noirm.talk.heir." + player.getRandom().nextInt(3));
        }
    }

    public static void elder(ServerPlayer player, SparringNinja who, ClanGrounds.Grounds g) {
        Menu menu = new Menu();
        menu.add("clan.noirm.elder.sit", () -> {
            CompoundTag deeds = ClanDeeds.of(player);
            if (deeds.getLong("PondDay") != ClanDeeds.day(player) + 1) {
                deeds.putLong("PondDay", ClanDeeds.day(player) + 1);
                Heart.warm(player, 3f, "pond");
                player.heal(6f);
            }
            ClanPeople.say(player, who, "clan.noirm.elder.quiet." + player.getRandom().nextInt(3));
        });
        menu.add("clan.noirm.elder.ask_mark", () -> ClanPeople.say(player, who, g.has(CagedBird.OPENED) ? "clan.noirm.elder.mark.gone" : "clan.noirm.elder.mark." + player.getRandom().nextInt(3)));
        CagedBird.elderOffers(menu, player, who, g);
        menu.ask(player, who, Asks.Mood.PAPER, List.of(text("clan.noirm.talk.elder." + player.getRandom().nextInt(3))));
    }
}
