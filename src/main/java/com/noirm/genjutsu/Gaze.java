package com.noirm.genjutsu;

import com.noirm.dojutsu.EyeSkill;
import com.noirm.dojutsu.Glimpse;
import com.noirm.dojutsu.Sharingan;
import com.noirm.dojutsu.TomoeTree;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.JutsuEffects;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

import java.util.ArrayList;
import java.util.List;

/**
 * What a Sharingan can do to the one it looks at, all on the gaze wheel (hold the eye key): whisper a suggestion, take
 * the mind, give a held one its orders or walk in its body; and, looking at nobody, command everyone you hold or look
 * ahead (docs/WAVE_BOTH_EYES.md).
 */
public final class Gaze {
    /** How far a whisper reaches, how far a mind can be taken; Long gaze adds to both. */
    public static final double REACH = 12;
    public static final float WHISPER_CHAKRA = 8f, TAKE_CHAKRA = 25f;
    /** After a try, the same eyes need a moment. */
    static final int REST = 30;
    /** With this much more eye than mind, you can step into the body yourself. */
    public static final float BORROWS = 1.8f;

    /** One slice of the wheel. {@code chance}: 0-100, or -1 when it simply happens; {@code why}: a language key, empty when it can be done. */
    public record Choice(String key, int chance, String why) {}

    private static final java.util.Map<LivingEntity, Long> READY = com.noirm.data.BodyMaps.weak();

    private Gaze() {}

    /** Everything {@code player} can do now, looking at {@code target} (null: at nobody). */
    public static List<Choice> choices(ServerPlayer player, Mob target) {
        List<Choice> out = new ArrayList<>();
        int stage = Sharingan.activeStage(player);
        if (stage <= 0) {
            return out;
        }
        if (target == null) {
            if (!MindControl.heldBy(player).isEmpty()) {
                for (MindControl.Order order : MindControl.Order.values()) {
                    out.add(new Choice("all_" + order.key(), -1, ""));
                }
                out.add(new Choice("all_free", -1, ""));
            }
            out.add(new Choice("glimpse", -1, Glimpse.why(player)));
            return out;
        }
        if (player.getUUID().equals(MindControl.holder(target))) {
            for (MindControl.Order order : MindControl.Order.values()) {
                out.add(new Choice(order.key(), -1, MindControl.order(target) == order ? "gaze.noirm.why.now" : ""));
            }
            if (target instanceof com.noirm.entity.TailedBeast beast) {
                out.add(new Choice("ride", -1, beast.isSubdued() || !beast.getPassengers().isEmpty() ? "gaze.noirm.why.no_ride" : ""));
            }
            out.add(new Choice("borrow", -1, GazePower.ratio(player, target) >= BORROWS ? "" : "gaze.noirm.why.weak"));
            out.add(new Choice("free", -1, ""));
            return out;
        }
        String why = why(player, target);
        if (target instanceof com.noirm.entity.TailedBeast) {
            out.add(new Choice("take", Math.round(100 * GazePower.holdChance(player, target)), why));
            return out;
        }
        for (Suggestion suggestion : Suggestion.values()) {
            if (suggestion.fits(target)) {
                out.add(new Choice(suggestion.key(), Math.round(100 * GazePower.suggestChance(player, target)),
                        stage < suggestion.tomoe() ? "gaze.noirm.why.tomoe_" + suggestion.tomoe() : why));
            }
        }
        out.add(new Choice("take", Math.round(100 * GazePower.holdChance(player, target)), stage < Sharingan.COPY_STAGE ? "gaze.noirm.why.tomoe_3" : why));
        return out;
    }

    private static String why(ServerPlayer player, Mob target) {
        if (GazePower.fortress(target) && !GazePower.beastWhy(player, target).isEmpty()) {
            return GazePower.beastWhy(player, target);
        }
        if (JutsuEffects.isFriendly(player, target)) {
            return "gaze.noirm.why.friend";
        }
        return player.getAbilities().instabuild || ShinobiCapability.get(player).map(d -> d.getChakra() >= WHISPER_CHAKRA).orElse(false) ? "" : "gaze.noirm.why.chakra";
    }

    public static double reach(ServerPlayer player) {
        return REACH + (TomoeTree.has(player, EyeSkill.LONG_GAZE) ? TomoeTree.GENJUTSU_RANGE : 0);
    }

    /** A slice was picked. Returns whether it happened (public for tests). */
    public static boolean choose(ServerPlayer player, Entity looked, String key) {
        Mob target = looked instanceof Mob mob && mob.isAlive() && mob.distanceTo(player) <= reach(player) + Math.max(mob.getBbWidth(), mob.getBbHeight()) + 1 ? mob : null;
        Choice choice = choices(player, target).stream().filter(c -> c.key().equals(key)).findFirst().orElse(null);
        if (choice == null) {
            return false;
        }
        if (!choice.why().isEmpty()) {
            player.displayClientMessage(Component.translatable(choice.why()), true);
            return false;
        }
        for (MindControl.Order order : MindControl.Order.values()) {
            if (key.equals("all_" + order.key())) {
                MindControl.heldBy(player).forEach(m -> MindControl.order(m, order));
                player.displayClientMessage(Component.translatable("message.noirm.gaze.all." + order.key(), MindControl.heldBy(player).size()), true);
                return true;
            }
            if (key.equals(order.key())) {
                MindControl.order(target, order);
                player.displayClientMessage(Component.translatable("message.noirm.gaze.order." + order.key(), target.getDisplayName()), true);
                return true;
            }
        }
        switch (key) {
            case "all_free" -> MindControl.heldBy(player).forEach(m -> MindControl.free(m, false));
            case "free" -> MindControl.free(target, false);
            case "ride" -> {
                return target instanceof com.noirm.entity.TailedBeast beast && com.noirm.biju.BeastRide.mount(player, beast);
            }
            case "borrow" -> BorrowedBody.enter(player, target);
            case "glimpse" -> Glimpse.look(player);
            default -> {
                return whisper(player, target, key);
            }
        }
        return true;
    }

    private static boolean whisper(ServerPlayer player, Mob target, String key) {
        boolean take = key.equals("take");
        long now = player.level().getGameTime();
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null || READY.getOrDefault(player, 0L) > now) {
            return false;
        }
        GazePower.Contact contact = GazePower.contact(player, target);
        if (contact != GazePower.Contact.MET) {
            player.displayClientMessage(GazePower.told(contact, target), true);
            return false;
        }
        if (!player.getAbilities().instabuild && !data.tryConsumeChakra(take ? TAKE_CHAKRA : WHISPER_CHAKRA)) {
            player.displayClientMessage(Component.translatable("gaze.noirm.why.chakra"), true);
            return false;
        }
        READY.put(player, now + REST);
        flash(player, target);
        float ratio = GazePower.ratio(player, target);
        if (player.getRandom().nextFloat() >= (take ? GazePower.holdChance(player, target) : GazePower.suggestChance(player, target))) {
            Suggestion.noticed(player, target);
            return false;
        }
        if (take) {
            boolean beast = target instanceof com.noirm.entity.TailedBeast;
            long ticks = beast ? GazePower.beastTicks(player) : GazePower.holdTicks(ratio);
            if (target instanceof com.noirm.entity.TailedBeast one) {
                one.standUp();
                ratio = 2f; // it doesn't slip: it waits
            }
            MindControl.take(player, target, ticks, ratio, MindControl.Order.FIGHT);
            player.displayClientMessage(Component.translatable("message.noirm.gaze.taken", target.getDisplayName(), howLong(ticks)), true);
            if (target instanceof SparringNinja) {
                com.noirm.master.Apprentices.progress(player, "genjutsu", 1f);
            }
        } else {
            for (Suggestion suggestion : Suggestion.values()) {
                if (suggestion.key().equals(key)) {
                    suggestion.apply(player, target);
                }
            }
        }
        return true;
    }

    /** "12 seconds", "3 days", "years". */
    public static Component howLong(long ticks) {
        return ticks >= 365L * 24000 ? Component.translatable("time.noirm.years") : ticks >= 24000 ? Component.translatable("time.noirm.days", ticks / 24000)
                : ticks >= 1200 ? Component.translatable("time.noirm.minutes", ticks / 1200) : Component.translatable("time.noirm.seconds", ticks / 20);
    }

    private static void flash(ServerPlayer player, Mob target) {
        player.level().playSound(null, target.getX(), target.getY(), target.getZ(), NoirmSounds.GENJUTSU.get(), SoundSource.PLAYERS, 0.6f, 1.25f);
        Vfx.burst(player.serverLevel(), Vfx.ring(0xE01018, 0.7f, 9), target.getEyePosition(), 1, 0, 0);
    }
}
