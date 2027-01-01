package com.noirm.jutsu;

import com.noirm.Noirm;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import static com.noirm.jutsu.Arts.*;

/**
 * Light Rock (Ōnoki's flight): for {@code duration} ticks its user weighs nothing and flies as in creative, slower. Cast again it ends. Other
 * bodies than players jump high and fall slowly instead. Whoever left, died or changed worlds in the air comes back on their feet.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class LightRock {
    /** The game tick it ends (in the player's own data: it must be undone even after a crash). */
    static final String UNTIL = "noirm_light_rock";
    static final float FLIGHT = 0.045f;

    private LightRock() {}

    static void cast(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        if (caster instanceof Player player && player.getPersistentData().contains(UNTIL)) {
            land(player);
            return;
        }
        int ticks = Math.round(ctx.params().duration() * Math.min(2, ctx.power()));
        show(InkKind.STONES, InkLook.EARTH, caster.position()).size(1.6).life(34).send(level);
        show(InkKind.SKIRT, InkLook.SMOKE, caster.position()).size(2).wide(0.8).life(26).send(level);
        show(InkKind.LINES_UP, InkLook.WIND, caster.position()).size(3).wide(1.3).life(24).send(level);
        sound(level, caster.position(), NoirmSounds.EARTH_CRACK.get(), 1f, 1.4f);
        if (!(caster instanceof Player player)) {
            caster.addEffect(new MobEffectInstance(MobEffects.JUMP, ticks, 3, false, false));
            caster.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, ticks, 0, false, false));
            return;
        }
        player.getPersistentData().putLong(UNTIL, level.getGameTime() + ticks);
        Abilities abilities = player.getAbilities();
        if (!abilities.instabuild && !player.isSpectator()) {
            abilities.mayfly = true;
            abilities.setFlyingSpeed(FLIGHT);
        }
        player.setDeltaMovement(player.getDeltaMovement().add(0, 0.5, 0));
        player.hurtMarked = true;
        abilities.flying = true;
        player.onUpdateAbilities();
        play(caster, t -> {
            if (!player.getPersistentData().contains(UNTIL)) {
                return true;
            }
            if (level.getGameTime() >= player.getPersistentData().getLong(UNTIL)) {
                land(player);
                return true;
            }
            if (player.getAbilities().flying && t % 6 == 0) {
                show(InkKind.STONES, InkLook.EARTH, player.position()).size(0.5).life(16).send(level); // grit falling off them
            }
            return false;
        });
    }

    static void land(Player player) {
        if (!player.getPersistentData().contains(UNTIL)) {
            return;
        }
        player.getPersistentData().remove(UNTIL);
        Abilities abilities = player.getAbilities();
        if (!abilities.instabuild && !player.isSpectator()) {
            abilities.mayfly = false;
            abilities.flying = false;
            abilities.setFlyingSpeed(0.05f);
            player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 80, 0, false, false, false));
        }
        player.onUpdateAbilities();
    }

    @SubscribeEvent
    public static void lightFall(LivingFallEvent event) {
        if (event.getEntity().getPersistentData().contains(UNTIL)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void lightLogin(PlayerEvent.PlayerLoggedInEvent event) {
        land(event.getEntity());
    }

    @SubscribeEvent
    public static void lightRespawn(PlayerEvent.PlayerRespawnEvent event) {
        land(event.getEntity());
    }

    @SubscribeEvent
    public static void lightTravel(PlayerEvent.PlayerChangedDimensionEvent event) {
        land(event.getEntity());
    }
}
