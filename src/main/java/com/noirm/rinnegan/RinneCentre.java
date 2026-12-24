package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.combat.CombatSystem;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.sound.NoirmSounds;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The Centre: the wheel turns and its hub stands still, and that is where you are. Off the ground, the hands free, every path one key away
 * ({@code client/rinnegan/CentreView}): the belt of nine becomes the wheel, the two mouse buttons its two powers. And you fly: slowly and
 * not far at first, and with the Gods' rings as fast as you like; on the Warriors' path the four arms fold into jets.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RinneCentre {
    /** In a look ({@link Rinnegan#look}): whoever wears it stands in the Centre. */
    public static final int LOOK = 1 << 23;
    /** The speed of flight, new and with all of the Gods' rings, and the jets'. (Vanilla's own is 0.05.) */
    private static final float SLOW = 0.026f, FAST = 0.075f, JETS = 0.062f, JETS_FAST = 0.13f;
    /** So high above the ground until the Gods have two rings. */
    public static final int LOW = 28;
    public static final int FREE_RINGS = 2, JET_RINGS = 1;
    /** Chakra each second in the air. */
    private static final float COST = 2.5f, COST_WHOLE = 0.8f;
    private static final String FLIES = "noirm_centre";

    private RinneCentre() {}

    /** Does {@code body} stand in the Centre? (Server; a client asks {@code CentreView.in}.) */
    public static boolean in(LivingEntity body) {
        return body instanceof Player player && ShinobiCapability.get(player).map(d -> d.eyes().isRinneOpen() && d.eyes().rinne().centred()).orElse(false);
    }

    public static void toggle(ServerPlayer player, ShinobiData data) {
        turn(player, data, !data.eyes().rinne().centred());
    }

    /** Into it, or out of it. */
    static void turn(ServerPlayer player, ShinobiData data, boolean on) {
        RinneData rinne = data.eyes().rinne();
        if (on == rinne.centred() || on && (!rinne.has() || data.eyes().isBlind() || player.isPassenger() || CombatSystem.isStaggered(player))) {
            return;
        }
        if (on && !data.eyes().isRinneOpen()) {
            Rinnegan.turn(player, data, rinne.path());
        }
        rinne.setCentred(on);
        if (on) {
            Rinnegan.ripple(player.serverLevel(), player.position().add(0, 0.1, 0), 0.4f, 7f, 22, 0.8f, 0.6f, rinne.path().color(), RinnePackets.Ripple.FLAT | RinnePackets.Ripple.DUST);
            RinneArts.sound(player.serverLevel(), player.position(), NoirmSounds.RINNE_TURN.get(), 1.1f, 0.8f);
            RinneArts.pose(player, "centre", 22);
        } else {
            RinneArts.sound(player.serverLevel(), player.position(), NoirmSounds.RINNE_TURN.get(), 0.7f, 0.55f);
        }
        wings(player, rinne, on);
        Rinnegan.changed(player, data);
    }

    /** The flying itself is the game's own: smooth, and nobody is pulled back. */
    private static void wings(ServerPlayer player, RinneData rinne, boolean on) {
        Abilities abilities = player.getAbilities();
        boolean own = abilities.instabuild || player.isSpectator();
        if (!on) {
            if (player.getPersistentData().getBoolean(FLIES)) {
                player.getPersistentData().remove(FLIES);
                abilities.setFlyingSpeed(0.05f);
                if (!own) {
                    abilities.mayfly = false;
                    abilities.flying = false;
                    player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 60, 0, false, false, false));
                }
                player.onUpdateAbilities();
            }
            return;
        }
        boolean flies = !CombatSystem.isStaggered(player);
        float speed = speed(rinne, player.isSprinting());
        if (abilities.mayfly == (flies || own) && abilities.flying == flies && Math.abs(abilities.getFlyingSpeed() - speed) < 1e-4f) {
            return;
        }
        player.getPersistentData().putBoolean(FLIES, true);
        abilities.mayfly = flies || own; // (a client whose player may not fly has been knocked out of the air)
        abilities.flying = flies;
        abilities.setFlyingSpeed(speed);
        player.onUpdateAbilities();
    }

    static float speed(RinneData rinne, boolean sprints) {
        float gods = Rinnegan.grown(rinne, RinnePath.DEVA);
        if (jets(rinne) && sprints) {
            return Mth.lerp(Rinnegan.grown(rinne, RinnePath.ASURA), JETS, JETS_FAST);
        }
        return Mth.lerp(gods, SLOW, FAST);
    }

    /** Would the Warriors' jets carry them now? */
    public static boolean jets(RinneData rinne) {
        return rinne.path() == RinnePath.ASURA && RinneMastery.rings(rinne, RinnePath.ASURA) >= JET_RINGS;
    }

    /** Every tick of a wearer. */
    static void tick(ServerPlayer player, ShinobiData data) {
        RinneData rinne = data.eyes().rinne();
        if (!rinne.centred()) {
            return;
        }
        if (!data.eyes().isRinneOpen() || player.isPassenger() || player.isSleeping() || com.noirm.genjutsu.BorrowedBody.bodyOf(player) != null) {
            turn(player, data, false);
            return;
        }
        wings(player, rinne, true);
        player.fallDistance = 0;
        if (player.tickCount % 10 == 0 && !player.getAbilities().instabuild && height(player) > 2.5) {
            boolean fast = player.isSprinting() && jets(rinne);
            if (!data.tryConsumeChakra(Mth.lerp(Rinnegan.grown(rinne, RinnePath.DEVA), COST, COST_WHOLE) * (fast ? 1f : 0.5f))) {
                Rinnegan.tell(player, "message.noirm.jutsu.no_chakra");
                turn(player, data, false);
            }
        }
        if (player.tickCount % 40 == 0 && player.isSprinting() && jets(rinne)) {
            RinneArts.practise(player, rinne, RinnePath.ASURA, 1);
        }
    }

    /** Blocks between somebody's feet and the ground below. */
    public static double height(LivingEntity body) {
        return body.getY() - body.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(body.getX()), Mth.floor(body.getZ()));
    }

    @SubscribeEvent
    public static void centreLands(LivingFallEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && player.getPersistentData().getBoolean(FLIES)) {
            event.setCanceled(true);
        }
    }

    /** Whoever left in the air, or died there, comes back on their feet. */
    @SubscribeEvent
    public static void centreLogin(PlayerEvent.PlayerLoggedInEvent event) {
        ground(event.getEntity());
    }

    @SubscribeEvent
    public static void centreRespawn(PlayerEvent.PlayerRespawnEvent event) {
        ground(event.getEntity());
    }

    private static void ground(Player player) {
        if (player.getPersistentData().getBoolean(FLIES)) {
            player.getPersistentData().remove(FLIES);
            Abilities abilities = player.getAbilities();
            abilities.setFlyingSpeed(0.05f);
            if (!abilities.instabuild && !player.isSpectator()) {
                abilities.mayfly = false;
                abilities.flying = false;
            }
            player.onUpdateAbilities();
        }
    }
}
