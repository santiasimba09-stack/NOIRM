package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.bounty.Legendary;
import com.noirm.bounty.NinjaClass;
import com.noirm.combat.CombatSystem;
import com.noirm.dojutsu.EyeData;
import com.noirm.dojutsu.EyeSide;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.TailedBeast;
import com.noirm.living.news.NewsTier;
import com.noirm.living.news.WorldNews;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.regent.Regent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The one way to a single ringed eye (the owner: "that should be special, given by hagoromo himself, like sasuke did"). Somebody with a
 * Mangekyō falls to something far greater than they are, and doesn't die: they stand at still black water in front of the Sage of Six
 * Paths, who asks one question and lends them one eye. It happens once in a life. The scene is {@code client/rinnegan/SageScene}.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class SageGift {
    /** What the eye was asked for; each answer makes it a little different ({@link RinneData#gift()}). */
    public static final int SAFE = 1, END = 2, SEE = 3;
    /** With the eye that keeps others safe open, its bearer and their crew within {@link #NEAR} blocks take this much of a blow. */
    public static final float SAFE_TAKES = 0.8f;
    private static final double NEAR = 24;
    /** The eye that ends fights trades this many places more; the one that sees opens its doors for this share of the price and the rest. */
    public static final int END_TRADES = 1;
    public static final float SEE_DOORS = 0.5f;
    /** Ticks after which he stops waiting for an answer, and for which nothing hurts who comes back. */
    private static final int WAITS = 3600, SPARED = 60;

    private SageGift() {}

    /** Greater than anything a ninja is expected to beat: a tailed beast, a legend, an S-class ninja, the Ash Regent. */
    public static boolean great(Entity foe) {
        return foe instanceof TailedBeast || Regent.isHe(foe) || foe instanceof LivingEntity body && Legendary.isLegendary(body)
                || foe instanceof SparringNinja ninja && NinjaClass.of(ninja) == NinjaClass.S;
    }

    /** Whether he has something to give them: a Mangekyō, no rings and none on their way, and they have never met. */
    public static boolean worthy(ShinobiData data) {
        RinneData rinne = data.eyes().rinne();
        return data.eyes().hasMangekyo() && !rinne.has() && !rinne.choosing() && rinne.stirred() < 0 && rinne.gift() == 0;
    }

    /** {@code player} is about to die of {@code source}: true if they stand at the water instead (called by {@code downed/Downed}). */
    public static boolean saves(ServerPlayer player, DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !great(source.getEntity())) {
            return false;
        }
        return ShinobiCapability.get(player).filter(data -> data.eyes().rinne().meeting() || worthy(data) && Rinnegan.allowed(player)).map(data -> {
            meet(player, data);
            return true;
        }).orElse(false);
    }

    /** They open their eyes at the water. */
    public static void meet(ServerPlayer player, ShinobiData data) {
        data.eyes().rinne().meets(player.level().getGameTime());
        player.setHealth(1f);
        player.clearFire();
        hold(player, 80);
        call(player);
        data.markPowersDirty();
    }

    private static void call(ServerPlayer player) {
        NoirmNetwork.sendToPlayer(player, new RinnePackets.Omen(RinnePackets.Omen.SAGE, 0, ""));
    }

    /** Whoever was after them stands as if turned to stone. */
    private static void hold(ServerPlayer player, int ticks) {
        for (Mob foe : player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(40), m -> m.getTarget() == player)) {
            CombatSystem.stun(foe, ticks);
        }
    }

    /** They have said what they will do with it ({@link #SAFE}, {@link #END}, {@link #SEE}): the eye is theirs, and they are back. */
    public static boolean answer(ServerPlayer player, ShinobiData data, int answer) {
        RinneData rinne = data.eyes().rinne();
        if (!rinne.meeting()) {
            return false;
        }
        rinne.given(net.minecraft.util.Mth.clamp(answer, SAFE, SEE));
        EyeData eyes = data.eyes();
        eyes.setGone(EyeSide.LEFT, false);
        eyes.setStrain(EyeSide.LEFT, 0f);
        Rinnegan.give(player, data, RinneData.Eyes.ONE);
        player.setHealth(player.getMaxHealth());
        data.setChakra(data.getMaxChakra());
        player.invulnerableTime = SPARED;
        hold(player, SPARED);
        WorldNews.post(player.server, NewsTier.WORLD, "news.noirm.rinnegan_gift", player.getDisplayName());
        player.sendSystemMessage(Component.translatable("rinnegan.noirm.sage.gift." + rinne.gift()).withStyle(s -> s.withColor(0xCDBEFF)));
        return true;
    }

    // ---------------------------------------------------------------- once more

    /** What somebody has done with them, all in all: given back (0), made afraid (1), or neither yet (2). He knows. */
    public static int truth(RinneData rinne) {
        float given = rinne.deed(RinneDeed.WOKEN), taken = rinne.deed(RinneDeed.VILLAGES) * 12 + rinne.deed(RinneDeed.CRATERS) + rinne.deed(RinneDeed.SOULS) * 0.6f + rinne.deed(RinneDeed.GUILTY) * 0.5f
                + rinne.deed(RinneDeed.STARS) * 0.8f;
        return given > 3 && given > taken * 1.25f ? 0 : taken > 3 && taken > given * 1.25f ? 1 : 2;
    }

    /** Every ring of every path is closed, and it is evening: the water again. He gives nothing this time. He asks. */
    static boolean again(ServerPlayer player, ShinobiData data) {
        if (data.eyes().rinne().sages() > 1) {
            return true;
        }
        data.eyes().rinne().note("Water", 1);
        hold(player, 200);
        NoirmNetwork.sendToPlayer(player, new RinnePackets.Omen(RinnePackets.Omen.SAGE, 1, String.valueOf(truth(data.eyes().rinne()))));
        return true;
    }

    /** What came back from the water, whichever meeting it was. */
    static void answered(ServerPlayer player, ShinobiData data, int answer) {
        RinneData rinne = data.eyes().rinne();
        if (rinne.note("Water") == 0) {
            answer(player, data, answer);
            return;
        }
        rinne.note("Water", 0);
        rinne.metAgain(answer - 1 == truth(rinne));
        data.markPowersDirty();
        Rinnegan.changed(player, data);
        Rinnegan.ripple(player.serverLevel(), player.getEyePosition(), 0.4f, 60f, 60, 1f, 2.4f, 0xE8E0FF, RinnePackets.Ripple.COLOUR);
        player.sendSystemMessage(Component.translatable(rinne.honest() ? "rinnegan.noirm.sage.again.honest" : "rinnegan.noirm.sage.again.lied").withStyle(s -> s.withColor(0xCDBEFF)));
    }

    /** Is {@code body} watched over by an eye that was given to keep others safe? */
    private static boolean kept(LivingEntity body) {
        if (body instanceof ServerPlayer player && keeps(player)) {
            return true;
        }
        return body instanceof SparringNinja ninja && ninja.leaderId() != null && ninja.level().getPlayerByUUID(ninja.leaderId()) instanceof ServerPlayer leader
                && leader.distanceToSqr(ninja) < NEAR * NEAR && keeps(leader);
    }

    private static boolean keeps(ServerPlayer player) {
        return ShinobiCapability.get(player).map(d -> d.eyes().rinne().gift() == SAFE && d.eyes().isRinneOpen()).orElse(false);
    }

    @SubscribeEvent
    public static void keptHurt(LivingHurtEvent event) {
        if (!event.getEntity().level().isClientSide() && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY) && kept(event.getEntity())) {
            event.setAmount(event.getAmount() * SAFE_TAKES);
        }
    }

    /** Whoever left in the middle of it finds him still there; whoever never answers has answered. */
    @SubscribeEvent
    public static void meetingTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player.tickCount % 20 != 0) {
            return;
        }
        ShinobiCapability.get(player).filter(data -> data.eyes().rinne().meeting()).ifPresent(data -> {
            long now = player.level().getGameTime(), since = data.eyes().rinne().opening();
            if (since < 0) {
                meet(player, data);
            } else if (now - since > WAITS) {
                answer(player, data, SAFE);
            }
        });
    }
}
