package com.noirm.clanlife;

import com.noirm.Noirm;
import com.noirm.entity.SparringNinja;
import com.noirm.heart.Asks;
import com.noirm.heart.Heart;
import com.noirm.living.Lineage;
import com.noirm.living.news.NewsTier;
import com.noirm.living.news.WorldNews;
import com.noirm.player.ShinobiCapability;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The branch teacher's story. After a few lessons he takes the band off and shows what is under it. There are three ways to
 * end it: a head who has reason to listen, the scroll under the head's own seat, or a hand that knows seals. With the mark
 * gone he does what nobody did before him: he teaches the branch what the main house kept for itself. The mark is never
 * given in that village again, and a player who carried it is free with him.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class CagedBird {
    /** On the clan's ground: nobody is marked here any more, and the main house's arts are everyone's. */
    public static final String OPENED = "opened";
    /** Lessons with him before he shows it; the respect the head listens to; orders carried out that count as a reason. */
    public static final int TRUSTS = 2, PARDON = 60, REASONS = 4;
    /** Ticks on your knees under the head's seat, and how far he sees you. */
    public static final int SEARCH = 120;
    static final double SEES = 13;
    /** Chance that a hand which knows seals gets it open at the first try, and more for every try after it. */
    static final float CRAFT = 0.3f, CRAFT_MORE = 0.2f;
    private static final String STAGE = "Bird", WAY = "BirdWay";

    private CagedBird() {}

    /** 0 he says nothing · 1 he showed you · 2 you know the ways · 3 you can do it · 4 it is done. */
    public static int stage(ServerPlayer player) {
        return ClanDeeds.of(player).getInt(STAGE);
    }

    public static void setStage(ServerPlayer player, int stage) {
        ClanDeeds.of(player).putInt(STAGE, stage);
    }

    /** What he says before anything else, now and then. */
    static boolean speaks(ServerPlayer player, SparringNinja who, ClanGrounds.Grounds g) {
        if (stage(player) == 0 && ClanDeeds.count(player, "Lessons:branch") >= TRUSTS && !g.has(OPENED)) {
            Asks.ask(player, Asks.Mood.DARK, who.getDisplayName(), HouseRespect.lines(CagedSeal.sealed(player) ? "clan.noirm.bird.shows_kin" : "clan.noirm.bird.shows", 5),
                    List.of(HyugaPeople.text("clan.noirm.bird.a_way"), HyugaPeople.text("clan.noirm.bird.silence")), answer -> {
                        setStage(player, answer == 0 ? 2 : 1);
                        ClanPeople.say(player, who, answer == 0 ? "clan.noirm.bird.ways" : "clan.noirm.bird.enough");
                    });
            return true;
        }
        return false;
    }

    static void branchOffers(HyugaPeople.Menu menu, ServerPlayer player, SparringNinja who, ClanGrounds.Grounds g) {
        if (g.has(OPENED)) {
            return;
        }
        switch (stage(player)) {
            case 1, 2 -> {
                menu.add("clan.noirm.bird.ask_ways", () -> {
                    setStage(player, 2);
                    ClanPeople.say(player, who, "clan.noirm.bird.ways");
                });
                if (knowsSeals(player)) {
                    menu.add("clan.noirm.bird.by_hand", () -> byHand(player, who, g));
                }
            }
            case 3 -> menu.add("clan.noirm.bird.kneel", () -> open(player, who, g));
            default -> {}
        }
    }

    // ================================================================ the first way: a head with reasons

    static void headOffers(HyugaPeople.Menu menu, ServerPlayer player, SparringNinja who, ClanGrounds.Grounds g) {
        if (stage(player) != 2 || g.has(OPENED)) {
            return;
        }
        menu.add("clan.noirm.bird.petition", () -> {
            boolean reasons = ClanDeeds.has(player, "HeirSaved") || ClanDeeds.count(player, "OrdersDone") >= REASONS;
            if (HouseRespect.get(player) < PARDON || !reasons) {
                ClanPeople.say(player, who, reasons ? "clan.noirm.bird.head.not_trusted" : "clan.noirm.bird.head.no_reason");
                return;
            }
            Asks.ask(player, Asks.Mood.HYUGA, who.getDisplayName(), HouseRespect.lines("clan.noirm.bird.head.yes", 4), List.of(HyugaPeople.text("clan.noirm.bird.head.bow")), answer -> {
                setStage(player, 3);
                ClanDeeds.of(player).putString(WAY, "pardon");
                player.sendSystemMessage(HyugaPeople.text("clan.noirm.bird.can").copy().withStyle(ChatFormatting.AQUA));
            });
        });
    }

    // ================================================================ the second: the scroll under his seat

    static void elderOffers(HyugaPeople.Menu menu, ServerPlayer player, SparringNinja who, ClanGrounds.Grounds g) {
        if (stage(player) == 2 && !g.has(OPENED)) {
            menu.add("clan.noirm.bird.ask_scroll", () -> ClanPeople.say(player, who, "clan.noirm.bird.elder"));
        }
    }

    @SubscribeEvent
    public static void searchTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player.tickCount % 10 != 3 || !player.isCrouching() || stage(player) != 2) {
            return;
        }
        ServerLevel level = player.serverLevel();
        ClanGrounds.Grounds g = ClanGrounds.of(level).nearest(ClanGrounds.HYUGA, player.blockPosition(), 60);
        BlockPos seat = g == null || g.gone() || g.has(OPENED) ? null : g.spot("head");
        if (seat == null || seat.distSqr(player.blockPosition()) > 9 || !level.isNight()) {
            return;
        }
        search(player, g, ClanPeople.body(g, ClanPeople.Part.HEAD_HYUGA));
    }

    /** Ten more ticks with your hands under the mat. */
    public static void search(ServerPlayer player, ClanGrounds.Grounds g, SparringNinja head) {
        CompoundTag deeds = ClanDeeds.of(player);
        if (head != null && sees(head, player)) {
            deeds.remove("Search");
            ClanPeople.say(player, head, "clan.noirm.bird.caught");
            HouseRespect.add(player, -25);
            if (CagedSeal.sealed(player)) {
                CagedSeal.close(head, player, true, 1f, HyugaPeople.text("clan.noirm.seal.caught.1"), HyugaPeople.text("clan.noirm.seal.caught.2"));
            } else {
                head.setTarget(player);
            }
            return;
        }
        int done = deeds.getInt("Search") + 10;
        deeds.putInt("Search", done);
        if (done % 20 == 0) {
            player.level().playSound(null, player.blockPosition(), SoundEvents.WOOL_HIT, SoundSource.PLAYERS, 0.25f, 0.7f);
        }
        player.displayClientMessage(HyugaPeople.text("clan.noirm.bird.searching", Math.min(100, done * 100 / SEARCH)).copy().withStyle(ChatFormatting.DARK_AQUA), true);
        if (done >= SEARCH) {
            deeds.remove("Search");
            deeds.putString(WAY, "scroll");
            setStage(player, 3);
            player.level().playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1f, 0.7f);
            player.sendSystemMessage(HyugaPeople.text("clan.noirm.bird.found").copy().withStyle(ChatFormatting.AQUA));
        }
    }

    /** Does {@code head} look your way? White eyes see a good deal, but he isn't using them at home. */
    static boolean sees(SparringNinja head, ServerPlayer player) {
        Vec3 to = player.getEyePosition().subtract(head.getEyePosition());
        return !player.isInvisible() && to.length() < SEES && to.normalize().dot(Vec3.directionFromRotation(0, head.getYHeadRot())) > 0.1 && head.hasLineOfSight(player);
    }

    // ================================================================ the third: a hand that knows seals

    static boolean knowsSeals(ServerPlayer player) {
        return Lineage.clans(player).contains("uzumaki")
                || ShinobiCapability.get(player).map(d -> d.jutsu().knows(Noirm.id("fuinjutsu/five_elements_unseal")) || d.getControl() >= 75f).orElse(false);
    }

    private static void byHand(ServerPlayer player, SparringNinja who, ClanGrounds.Grounds g) {
        CompoundTag deeds = ClanDeeds.of(player);
        if (deeds.contains("TryDay") && deeds.getLong("TryDay") == ClanDeeds.day(player)) {
            ClanPeople.say(player, who, "clan.noirm.bird.rest");
            return;
        }
        deeds.putLong("TryDay", ClanDeeds.day(player));
        ShinobiCapability.get(player).ifPresent(d -> d.setChakra(0));
        int tries = ClanDeeds.add(player, "Tries", 1);
        if (player.getRandom().nextFloat() < CRAFT + CRAFT_MORE * (tries - 1)) {
            deeds.putString(WAY, "craft");
            open(player, who, g);
        } else {
            CagedSeal.close(null, who, true, 0.6f);
            ClanPeople.say(player, who, "clan.noirm.bird.failed." + player.getRandom().nextInt(2));
        }
    }

    // ================================================================ the end of it

    /** The mark comes off: his, yours if you had one, and everyone's here. */
    public static void open(ServerPlayer player, SparringNinja who, ClanGrounds.Grounds g) {
        ServerLevel level = player.serverLevel();
        String way = ClanDeeds.of(player).getString(WAY);
        setStage(player, 4);
        ClanGrounds.of(level).mark(g, OPENED);
        CagedSeal.free(who);
        who.setCustomName(Component.translatable("clan.noirm.name.freed", ClanPeople.nameOf(g, ClanPeople.Part.BRANCH)));
        for (SparringNinja kin : level.getEntitiesOfClass(SparringNinja.class, new AABB(g.centre).inflate(60, 30, 60), k -> k != who && k.isAlive() && CagedSeal.sealed(k))) {
            CagedSeal.free(kin);
        }
        for (ServerPlayer one : level.players()) {
            if (g.near(one.blockPosition(), 80) && CagedSeal.sealed(one)) {
                CagedSeal.free(one);
            }
        }
        ClanPeople.say(player, who, "clan.noirm.bird.free.1");
        ClanPeople.say(player, who, "clan.noirm.bird.free.2");
        Heart.love(player, 12f, "opened_cage");
        HouseRespect.add(player, way.equals("pardon") ? 30 : way.equals("scroll") ? -15 : 10);
        WorldNews.post(level.getServer(), NewsTier.WORLD, "clan.noirm.news.opened." + (way.isEmpty() ? "pardon" : way), player.getDisplayName());
    }
}
