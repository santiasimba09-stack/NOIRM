package com.noirm.star;

import com.noirm.Noirm;
import com.noirm.combat.CombatSystem;
import com.noirm.data.BodyMaps;
import com.noirm.gear.GearPerk;
import com.noirm.gear.GearPerks;
import com.noirm.jutsu.JutsuEffects;
import com.noirm.regent.FallingStar;
import com.noirm.rinnegan.RinneShocks;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import com.noirm.weapon.BladeStats;
import com.noirm.weapon.NinjaBladeItem;
import com.noirm.world.Destruction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;

/**
 * What star metal does to a fight. The armour: every piece takes a quarter off a fall and lets a push move you less; in all four you fall like a star: crouch in the
 * air, and whoever stands where you come down wishes they didn't. The swords: whoever they catch in the air goes down with the blow, and every seventh blow calls a
 * small one from the sky.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class StarWear {
    /** A push moves you this much less for each piece worn. */
    public static final float HOLDS = 0.15f;
    /** How far one must have fallen for it to be a landing (blocks), how wide it strikes and how hard at the most. */
    public static final float LANDS = 5f, WIDE = 9f, HARM = 18f;
    /** Every so many blows of a star sword; the blow that throws somebody down is that much harder. */
    public static final int SEVENTH = 7;
    public static final float THROWS = 1.35f;
    private static final int FORGETS = 160;
    private static final Vfx.Palette FIRE = new Vfx.Palette(0xFFF4D0, 0xFF9A3C, 0x2A1810);

    private record Blows(int many, long last) {}

    private static final Map<LivingEntity, Blows> BLOWS = BodyMaps.weak();
    private static final Map<LivingEntity, Long> PLUNGE = BodyMaps.weak();

    private StarWear() {}

    public static int pieces(LivingEntity body) {
        return GearPerks.count(body, GearPerk.STAR);
    }

    /** How much of a push reaches somebody (1 = all of it). */
    public static float moved(LivingEntity body) {
        return 1f - HOLDS * pieces(body);
    }

    // ---------------------------------------------------------------- falling

    @SubscribeEvent
    public static void starFalls(TickEvent.PlayerTickEvent event) {
        Player player = event.player;
        if (event.phase != TickEvent.Phase.END || !(player.level() instanceof ServerLevel level)) {
            return;
        }
        Long since = PLUNGE.get(player);
        if (since != null) {
            if (player.onGround() || player.isInWater() || level.getGameTime() - since > 200) {
                PLUNGE.remove(player);
                return;
            }
            Vec3 at = player.position().add(0, player.getBbHeight() * 0.5, 0);
            Vfx.one(level, Vfx.glow(0xFFF0C0, 0xE0501A, 1.0f, 0.1f, 14), at, new Vec3(0, 0.2, 0));
            Vfx.burst(level, Vfx.spark(0xFFC060, 0.3f, 16), at, 3, 0.3, 0.08);
            Vfx.one(level, Vfx.smoke(0x3A3030, 0.7f, 22), at.add(0, 1, 0), new Vec3(0, 0.05, 0));
            return;
        }
        if (player.isShiftKeyDown() && !player.onGround() && player.fallDistance > 1.2f && player.getDeltaMovement().y < -0.2 && !player.getAbilities().flying && !player.isFallFlying()
                && !player.isInWater() && !player.onClimbable() && pieces(player) >= 4 && !com.noirm.rinnegan.RinneArms.out(player)) {
            PLUNGE.put(player, level.getGameTime());
            Vec3 look = player.getLookAngle().multiply(1, 0, 1);
            player.setDeltaMovement(look.x * 0.5, -2.6, look.z * 0.5);
            player.hurtMarked = true;
            Vfx.shockwave(level, player.position(), FIRE, 2.2f);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 1.2f, 0.55f);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void starLands(LivingFallEvent event) {
        LivingEntity body = event.getEntity();
        int worn = pieces(body);
        if (worn == 0) {
            return;
        }
        event.setDamageMultiplier(event.getDamageMultiplier() * (1f - 0.25f * Math.min(4, worn)));
        boolean plunged = PLUNGE.remove(body) != null;
        if (worn >= 4 && body.level() instanceof ServerLevel level && (event.getDistance() >= LANDS || plunged && event.getDistance() > 2.5f)) {
            comesDown(level, body, Math.max(event.getDistance(), plunged ? 6f : 0f) * (plunged ? 1.25f : 0.8f));
        }
    }

    /** Somebody in all of it strikes the ground. */
    private static void comesDown(ServerLevel level, LivingEntity body, float fell) {
        Vec3 at = body.position();
        float wide = Mth.clamp(2.6f + fell * 0.24f, 3f, WIDE), harm = Math.min(HARM, 3f + fell * 0.6f);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(wide, 3, wide), e -> e != body && e.isAlive() && JutsuEffects.isTarget(body, e))) {
            float close = 1f - 0.65f * (float) Math.min(1, e.position().distanceTo(at) / wide);
            Vec3 away = e.position().subtract(at).multiply(1, 0, 1);
            away = away.lengthSqr() < 0.01 ? body.getLookAngle().multiply(1, 0, 1) : away.normalize();
            JutsuEffects.hit(body, e, harm * close, 0f, 24f * close, 0, away);
            e.setDeltaMovement(away.x * 0.5 * close, 0.35 + 0.45 * close, away.z * 0.5 * close);
            e.hurtMarked = true;
            e.setSecondsOnFire(2);
        }
        if (fell > 9 && body instanceof Player && Destruction.enabled(level)) {
            com.noirm.world.ground.Craters.dig(level, at, Math.min(3.4f, 1f + fell * 0.07f), 30f, com.noirm.world.ground.Craters.Kind.SLAM);
        }
        RinneShocks.ring(level, at.add(0, 0.12, 0), wide, 0xFFC878);
        Vfx.explosion(level, at.add(0, 0.3, 0), FIRE, wide * 0.3f);
        Vfx.radial(level, Vfx.shard(0x30355A, 0.3f, 28), at.add(0, 0.3, 0), 14, 0.4);
        Vfx.radial(level, Vfx.smoke(0x5A4E48, 1f, 34), at.add(0, 0.3, 0), 16, 0.3);
        Vfx.quake(level, at, Math.min(1.1f, 0.3f + fell * 0.03f), wide * 3);
        level.playSound(null, at.x, at.y, at.z, NoirmSounds.RINNE_STAR_BLAST.get(), SoundSource.PLAYERS, 0.9f, 1.5f);
    }

    /** The heavier it is, the less it is moved. */
    @SubscribeEvent
    public static void starStands(LivingKnockBackEvent event) {
        int worn = pieces(event.getEntity());
        if (worn > 0) {
            event.setStrength(event.getStrength() * (1f - HOLDS * worn));
        }
    }

    // ---------------------------------------------------------------- the swords

    @SubscribeEvent
    public static void starCuts(LivingHurtEvent event) {
        if (!(event.getSource().getEntity() instanceof LivingEntity by) || event.getSource().getDirectEntity() != by || !(by.level() instanceof ServerLevel level)
                || !(by.getMainHandItem().getItem() instanceof NinjaBladeItem blade) || blade.stats().trait() != BladeStats.Trait.STAR) {
            return;
        }
        LivingEntity target = event.getEntity();
        Vec3 chest = target.position().add(0, target.getBbHeight() * 0.6, 0);
        if (!target.onGround() && !target.isInWater()) { // down
            event.setAmount(event.getAmount() * THROWS);
            target.setDeltaMovement(target.getDeltaMovement().x * 0.3, -1.5, target.getDeltaMovement().z * 0.3);
            target.hurtMarked = true;
            Vfx.streak(level, chest.add(0, 1.6, 0), chest.add(0, -1.2, 0), FIRE);
            level.playSound(null, chest.x, chest.y, chest.z, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.5f, 0.6f);
        }
        long now = level.getGameTime();
        Blows before = BLOWS.get(by);
        int many = before == null || now - before.last > FORGETS ? 1 : before.many + 1;
        if (many >= SEVENTH) {
            many = 0;
            CombatSystem.stun(target, 16);
            FallingStar.call(level, by, target.position(), false, 18);
            RinneShocks.ring(level, target.position().add(0, 0.12, 0), 2.6f, 0xFFC878);
            level.playSound(null, chest.x, chest.y, chest.z, NoirmSounds.RINNE_STAR_TONE.get(), SoundSource.PLAYERS, 0.5f, 1.6f);
        } else {
            for (int i = 0; i < many; i++) { // one more light for every blow
                double a = i * Math.PI * 2 / SEVENTH + now * 0.1;
                Vfx.one(level, Vfx.glow(0xFFF0C0, 0xFF9A3C, 0.13f, 0.02f, 12), by.position().add(Math.cos(a) * 0.8, by.getBbHeight() + 0.35, Math.sin(a) * 0.8), Vec3.ZERO);
            }
        }
        BLOWS.put(by, new Blows(many, now));
    }
}
