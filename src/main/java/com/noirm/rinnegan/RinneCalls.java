package com.noirm.rinnegan;

import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/** Everybody the world sends to somebody with these eyes, by name, for {@code /noirm rinnegan comes}: so nobody has to wait ten days to see it. */
public final class RinneCalls {
    public enum Answer { COMES, NO_VILLAGE, NO_REASON }

    public static final List<String> WHO = List.of("challenger", "grudge", "thief", "madara", "sage", "hunters", "leader", "tribute", "shrine", "tales", "children", "lake");

    private RinneCalls() {}

    public static Answer call(ServerPlayer player, String who) {
        VillageAwe.Village village = VillageAwe.at(player.serverLevel(), player.blockPosition());
        boolean here = switch (who) {
            case "hunters", "leader", "tribute", "shrine", "tales", "children" -> true;
            default -> false;
        };
        if (here && village == null && !(who.equals("hunters") && RinneReckoning.of(player.server).hunted(player.getUUID()) != null)) {
            return Answer.NO_VILLAGE;
        }
        boolean comes = switch (who) {
            case "challenger" -> RinneFate.now(player, RinneFate.Guest.CHALLENGER);
            case "grudge" -> RinneFate.now(player, RinneFate.Guest.GRUDGE) || RinneGrudge.now(player);
            case "thief" -> RinneFate.now(player, RinneFate.Guest.THIEF);
            case "madara" -> RinneFate.now(player, RinneFate.Guest.MADARA);
            case "sage" -> RinneFate.now(player, RinneFate.Guest.SAGE);
            case "hunters" -> (RinneReckoning.of(player.server).hunted(player.getUUID()) != null || RinneReckoning.wrong(player) != null) && RinneFate.now(player, RinneFate.Guest.HUNTERS);
            case "leader" -> RinneReckoning.meetNow(player);
            case "tribute" -> RinneReckoning.fearNow(player) && RinneFate.now(player, RinneFate.Guest.TRIBUTE);
            case "lake" -> RinneSigns.lake(player);
            case "shrine" -> RinneShrine.now(player);
            case "tales" -> RinneGossip.overhears(player);
            case "children" -> RinneGossip.play(player, village);
            default -> false;
        };
        return comes ? Answer.COMES : Answer.NO_REASON;
    }
}
