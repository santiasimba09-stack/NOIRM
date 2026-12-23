package com.noirm.clanlife;

import com.noirm.entity.SparringNinja;
import com.noirm.heart.Heart;
import com.noirm.living.news.NewsTier;
import com.noirm.living.news.WorldNews;
import com.noirm.player.ShinobiCapability;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

/**
 * What the Hyūga think of one of their own (or of a guest), -100 to 100. Orders carried out, a child brought home and a
 * well-fought lesson raise it; the sign on a cousin's forehead lowers it, and they don't forget. An heir the clan can't
 * respect any more is no heir: the council sends them to the branch, with the mark that goes with it.
 */
public final class HouseRespect {
    public static final int MAX = 100;
    /** What the sign costs: on someone who did nothing, and on one who was attacking you. */
    public static final int CRUEL = -14, DEFENDED = -4;
    /** Below this an heir is cast out; from this on the head listens, and from this on they are proud. */
    public static final int CAST_OUT = -60, HEARD = 40, PROUD = 80;
    private static final int MAIN_STARTS = 35, BRANCH_STARTS = 10;
    private static final String KEY = "Respect";

    private HouseRespect() {}

    public static int get(ServerPlayer player) {
        CompoundTag deeds = ClanDeeds.of(player);
        if (deeds.contains(KEY)) {
            return deeds.getInt(KEY);
        }
        return !CagedSeal.hyuga(player) ? 0 : CagedSeal.mainHouse(player) ? MAIN_STARTS : BRANCH_STARTS;
    }

    public static void set(ServerPlayer player, int value) {
        ClanDeeds.of(player).putInt(KEY, Mth.clamp(value, -MAX, MAX));
    }

    /** The word for it: what they'd say behind your back. */
    public static Component word(int respect) {
        int step = respect <= CAST_OUT ? 0 : respect <= -20 ? 1 : respect < 20 ? 2 : respect < HEARD ? 3 : respect < PROUD ? 4 : 5;
        return Component.translatable("clan.noirm.respect." + step);
    }

    /** Changes it and says so. */
    public static void add(ServerPlayer player, int amount) {
        int before = get(player), now = Mth.clamp(before + amount, -MAX, MAX);
        set(player, now);
        if (now == before) {
            return;
        }
        player.sendSystemMessage(Component.translatable(amount > 0 ? "clan.noirm.respect.up" : "clan.noirm.respect.down", Math.abs(now - before), word(now))
                .withStyle(amount > 0 ? ChatFormatting.AQUA : ChatFormatting.RED));
        if (now <= CAST_OUT && CagedSeal.mainHouse(player)) {
            castOut(player);
        } else if (before < PROUD && now >= PROUD) {
            WorldNews.tell(player, NewsTier.REGIONAL, "clan.noirm.news.proud", player.getDisplayName());
        }
    }

    /** {@code by}, of the main house, closed {@code target}'s mark. */
    static void signUsed(ServerPlayer by, LivingEntity target, boolean fighting) {
        ClanDeeds.add(by, "SignUsed", 1);
        Heart.hate(by, fighting ? 1f : 4f, "used_sign");
        if (target instanceof SparringNinja n) {
            CompoundTag memory = n.getPersistentData();
            memory.putUUID("NoirmCagedBy", by.getUUID());
            memory.putInt("NoirmCagedTimes", memory.getInt("NoirmCagedTimes") + 1);
            if (n.leaderId() != null && n.leaderId().equals(by.getUUID())) {
                n.setRespect(n.respect() - 35);
            }
            n.stopFighting();
        }
        // whoever saw it
        for (SparringNinja kin : by.level().getEntitiesOfClass(SparringNinja.class, by.getBoundingBox().inflate(16), k -> k != target && k.isAlive() && CagedSeal.hyuga(k) && k.hasLineOfSight(target))) {
            ClanPeople.say(by, kin, "clan.noirm.saw_sign." + by.getRandom().nextInt(4));
            break;
        }
        add(by, fighting ? DEFENDED : CRUEL);
    }

    /** Does {@code ninja} remember {@code player}'s hand on their forehead? */
    static boolean remembers(SparringNinja ninja, ServerPlayer player) {
        return ninja.getPersistentData().hasUUID("NoirmCagedBy") && ninja.getPersistentData().getUUID("NoirmCagedBy").equals(player.getUUID());
    }

    /** No heir any more. */
    public static void castOut(ServerPlayer player) {
        set(player, -40);
        ClanDeeds.set(player, "CastOut", true);
        CagedSeal.give(player, false);
        ShinobiCapability.get(player).ifPresent(d -> d.jutsu().forget(HyugaPeople.SIGN));
        WorldNews.tell(player, NewsTier.REGIONAL, "clan.noirm.news.cast_out", player.getDisplayName());
    }

    static List<Component> lines(String key, int count, Object... args) {
        java.util.ArrayList<Component> out = new java.util.ArrayList<>();
        for (int i = 1; i <= count; i++) {
            out.add(Component.translatable(key + "." + i, args));
        }
        return out;
    }
}
