package com.noirm.dojutsu;

import com.noirm.combat.CombatSystem;
import com.noirm.data.BodyMaps;
import com.noirm.dojutsu.HyugaPackets.Kind;
import com.noirm.jutsu.JutsuEffects;
import com.noirm.living.Lineage;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.sound.NoirmSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;

/**
 * The Sun's Eye (docs/WAVE_BOTH_EYES.md): a Byakugan in a child of the Uzumaki and the Hyūga. The Uzumaki's vast warm life
 * runs through the white eye, and it wakes far too early and far too strong. NOIRM's own eye, in honour of children whose
 * power came young.
 * <ul>
 *   <li><b>First Light</b> wakes by itself: when they are about to fall, or someone they love is hurt beside them. A burst
 *       of gold throws every enemy back and closes their points at a touch, and the child is whole again. From then on the
 *       eye costs nothing and shows a <b>sunspot</b> on whoever it looks at: the gate where the next palm counts double.</li>
 *   <li><b>Morning</b>: no blind spot left at all, and looking far is free. A palm laid on a friend (sneak and strike)
 *       heals them and opens their points.</li>
 *   <li><b>Noon</b>: the view leaves the body whatever its training. Illusions, disguises and dark hearts show as what they
 *       are: genjutsu can't hold these eyes.</li>
 *   <li><b>High Sun</b>, the technique ({@code byakugan/high_sun}): for half a minute the lines of their chakra burn gold,
 *       every palm carries a small sun, their wounds close, and nobody they stand beside can be put to sleep.</li>
 * </ul>
 * It grows with what it is for: palms landed, and people protected and healed ({@link #grow}).
 */
public final class SunsEye {
    public static final int STAGES = 4;
    /** Growth that carries each stage to the next (index = the stage you are at). */
    public static final float[] GROWTH = {0f, 260f, 900f, 2400f};
    /** Below this share of health the sleeping eye wakes; or a loved one hurt this near. */
    public static final float WAKES_AT = 0.35f;
    public static final double LOVED_NEAR = 24;
    /** The awakening's burst: how far, how hard, and how many points it closes. */
    public static final double BURST = 9;
    public static final float BURST_DAMAGE = 6f, BURST_POINTS = 9f;
    /** A palm on the sunspot closes this many times the points. */
    public static final float SPOT_POINTS = 2f;
    /** Ticks a sunspot stays before it moves on. */
    public static final int SPOT_TICKS = 100;
    /** Growth: a palm, a palm on the sunspot, a friend's health healed (per point). */
    public static final float GROW_PALM = 0.6f, GROW_SPOT = 1.5f, GROW_HEAL = 1f;
    /** What a healing palm gives, how many points it opens, and its rest. */
    public static final float HEAL = 5f, HEAL_POINTS = 6f;
    public static final int HEAL_REST = 30;
    /** High Sun: health a second, points and damage. */
    public static final float HIGH_HEAL = 1f, HIGH_POINTS = 1.5f, HIGH_DAMAGE = 1.25f;
    public static final int GOLD = 0xFFD97A;

    private static final Map<LivingEntity, Long> HIGH = BodyMaps.weak(), HEALED = BodyMaps.weak();

    private SunsEye() {}

    // ---------------------------------------------------------------- whose it is

    /** Does this player carry both bloods? */
    public static boolean inBlood(Player player) {
        List<String> clans = Lineage.clans(player);
        return has(clans, "uzumaki") && has(clans, "hyuga");
    }

    private static boolean has(List<String> clans, String name) {
        return clans.stream().anyMatch(c -> c.equals(name) || c.endsWith(":" + name));
    }

    /** The stage of {@code entity}'s Sun's Eye (0: none, or asleep). */
    public static int stage(LivingEntity entity) {
        return entity instanceof Player player ? ShinobiCapability.get(player).map(d -> d.eyes().hasByakugan() ? d.eyes().white().sun() : 0).orElse(0) : 0;
    }

    /** What the stage makes of the eye's range. */
    public static double range(int stage) {
        return stage <= 0 ? 1.0 : 1.25 + 0.25 * stage;
    }

    /** The gate a sunspot marks on {@code target} at {@code gameTime}: the same for everyone who can see it. */
    public static Tenketsu.Gate spot(LivingEntity target, long gameTime) {
        long turn = gameTime / SPOT_TICKS;
        return Tenketsu.Gate.values()[(int) Math.floorMod(target.getId() * 31L + turn * 7L, Tenketsu.Gate.values().length)];
    }

    /** How much more a palm on {@code gate} closes for this attacker. */
    static float spotFactor(LivingEntity attacker, LivingEntity target, Tenketsu.Gate gate) {
        float f = highSun(attacker) ? HIGH_POINTS : 1f;
        return stage(attacker) > 0 && Byakugan.isActive(attacker) && spot(target, target.level().getGameTime()) == gate ? f * SPOT_POINTS : f;
    }

    // ---------------------------------------------------------------- waking

    /** A player of both bloods was hurt ({@code left}: the health that will be left). Wakes the eye if this was close. */
    public static void onHurt(ServerPlayer player, float left) {
        if (left > 0f && left <= player.getMaxHealth() * WAKES_AT) {
            wake(player, "self");
        }
        // a friend who fights at their side is hurt beside them
        if (left <= player.getMaxHealth() * WAKES_AT) {
            for (Player other : player.level().players()) {
                if (other != player && other instanceof ServerPlayer child && child.distanceToSqr(player) < LOVED_NEAR * LOVED_NEAR
                        && !JutsuEffects.isTarget(child, player)) {
                    wake(child, "loved");
                }
            }
        }
    }

    /** One of a player's own people (a wife, a child, a friend of the crew) was struck down or nearly so. */
    public static void lovedHurt(ServerPlayer player) {
        wake(player, "loved");
    }

    /** First Light. False if this player hasn't the blood, or it is awake already. */
    public static boolean wake(ServerPlayer player, String why) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null || !data.eyes().hasByakugan() || data.eyes().white().sun() > 0 || !inBlood(player) || !player.isAlive()) {
            return false;
        }
        data.eyes().white().setSun(1);
        data.eyes().white().setSunGrowth(0f);
        Sharingan.setActive(player, data, true);
        player.setHealth(player.getMaxHealth());
        data.setChakra(data.getMaxChakra());
        Tenketsu.clear(player);
        data.jutsu().learn(HIGH_SUN, false);
        burst(player);
        title(player, 1);
        player.displayClientMessage(Component.translatable("message.noirm.suns_eye.wake." + why).withStyle(ChatFormatting.GOLD), false);
        HyugaPackets.show(player, Kind.SUN, 90, (float) BURST, 1);
        data.markDirty();
        data.markPowersDirty();
        return true;
    }

    public static final net.minecraft.resources.ResourceLocation HIGH_SUN = com.noirm.Noirm.id("byakugan/high_sun");

    private static void title(ServerPlayer player, int stage) {
        if (player.connection == null) {
            return;
        }
        player.connection.send(new ClientboundSetTitlesAnimationPacket(12, 50, 24));
        player.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("title.noirm.suns_eye").withStyle(ChatFormatting.GOLD)));
        player.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("title.noirm.suns_eye." + stage).withStyle(ChatFormatting.YELLOW)));
    }

    /** Gold goes out from the child: enemies thrown back, their points closed as if a palm had touched every one. */
    private static void burst(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        level.playSound(null, player.getX(), player.getY(), player.getZ(), NoirmSounds.SUN_WAKES.get(), SoundSource.PLAYERS, 1.6f, 1f);
        for (LivingEntity other : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(BURST),
                e -> JutsuEffects.isTarget(player, e) && e.isAlive() && e.distanceTo(player) <= BURST)) {
            Vec3 away = other.position().subtract(player.position());
            JutsuEffects.hit(player, other, BURST_DAMAGE, 2.2f, 60f, 0, away);
            Tenketsu.closeAll(player, other, BURST_POINTS * Math.max(0.5f, Tenketsu.resistance(player, other)));
            CombatSystem.stun(other, 30);
        }
    }

    // ---------------------------------------------------------------- growing

    /** The eye grows by what it is for. */
    public static void grow(LivingEntity entity, float amount) {
        if (!(entity instanceof ServerPlayer player)) {
            return;
        }
        ShinobiCapability.get(player).ifPresent(data -> {
            WhiteEye eye = data.eyes().white();
            int stage = eye.sun();
            if (stage <= 0 || stage >= STAGES) {
                return;
            }
            boolean guided = player.level().getGameTime() < eye.guidedUntil();
            eye.setSunGrowth(eye.sunGrowth() + amount * (guided ? ByakuganSight.GUIDED : 1));
            if (eye.sunGrowth() >= GROWTH[stage]) {
                raise(player, data, stage + 1);
            }
        });
    }

    /** Sets the stage (growing, {@code /noirm byakugan sun}). */
    public static void raise(ServerPlayer player, ShinobiData data, int stage) {
        WhiteEye eye = data.eyes().white();
        eye.setSun(stage);
        eye.setSunGrowth(0f);
        if (stage > 0) {
            data.jutsu().learn(HIGH_SUN, false);
            title(player, stage);
            player.displayClientMessage(Component.translatable("message.noirm.suns_eye.stage." + stage).withStyle(ChatFormatting.GOLD), false);
            HyugaPackets.show(player, Kind.SUN, 70, 4f, stage);
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), NoirmSounds.SUN_WAKES.get(), SoundSource.PLAYERS, 0.9f, 1.15f);
        }
        data.markPowersDirty();
    }

    /** A Gentle Fist palm landed. */
    static void palm(LivingEntity attacker, LivingEntity target, Tenketsu.Gate gate) {
        if (stage(attacker) <= 0) {
            return;
        }
        boolean onSpot = spot(target, target.level().getGameTime()) == gate;
        grow(attacker, onSpot ? GROW_SPOT : GROW_PALM);
        if (highSun(attacker)) {
            Byakugan.internalDamage(attacker, target, 1.5f);
        }
    }

    // ---------------------------------------------------------------- the healing palm

    /**
     * A palm laid on {@code friend}: their wounds close, their points open. From Morning on. Returns true if it was one (the
     * blow must not land).
     */
    public static boolean healingPalm(LivingEntity healer, LivingEntity friend) {
        long now = healer.level().getGameTime();
        if (stage(healer) < 2 || !Byakugan.isActive(healer) || !healer.isShiftKeyDown() || now - HEALED.getOrDefault(healer, Long.MIN_VALUE / 2) < HEAL_REST) {
            return false;
        }
        HEALED.put(healer, now);
        float before = friend.getHealth();
        friend.heal(HEAL * (highSun(healer) ? 2f : 1f));
        Tenketsu.reopen(friend, HEAL_POINTS);
        if (friend instanceof Player player) {
            com.noirm.player.ShinobiCapability.get(player).ifPresent(d -> d.setChakra(d.getChakra() + 10f));
        }
        com.noirm.network.NoirmNetwork.sendToTrackingAndSelf(friend, new HyugaPackets.Palm(healer.getId(), friend.getId(), 0.68f, 0.6f, GOLD));
        healer.level().playSound(null, friend.getX(), friend.getY(), friend.getZ(), NoirmSounds.PALM.get(), SoundSource.PLAYERS, 0.8f, 1.35f);
        grow(healer, (friend.getHealth() - before) * GROW_HEAL);
        return true;
    }

    /** An attack thrown while sneaking at a friend within reach: the palm heals instead. */
    public static boolean layHand(LivingEntity healer) {
        if (!(healer instanceof Player) || !healer.isShiftKeyDown() || stage(healer) < 2 || !Byakugan.isActive(healer)) {
            return false;
        }
        Vec3 eye = healer.getEyePosition(), look = healer.getLookAngle();
        LivingEntity friend = null;
        double best = 0.85;
        for (LivingEntity other : healer.level().getEntitiesOfClass(LivingEntity.class, healer.getBoundingBox().inflate(3.2),
                e -> e != healer && e.isAlive() && !JutsuEffects.isTarget(healer, e) && !(e instanceof net.minecraft.world.entity.decoration.ArmorStand))) {
            double on = other.getBoundingBox().getCenter().subtract(eye).normalize().dot(look);
            if (on > best) {
                best = on;
                friend = other;
            }
        }
        if (friend == null || !healingPalm(healer, friend)) {
            return false;
        }
        com.noirm.jutsu.JutsuCaster.castAnimation(healer, "gentle_fist_first_palm", 10);
        return true;
    }

    // ---------------------------------------------------------------- High Sun

    /** The technique. */
    public static void cast(com.noirm.jutsu.JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        if (stage(caster) < STAGES) {
            if (caster instanceof Player player) {
                player.displayClientMessage(Component.translatable("message.noirm.suns_eye.not_yet"), true);
            }
            return;
        }
        HIGH.put(caster, caster.level().getGameTime() + ctx.params().duration());
        HyugaPackets.show(caster, Kind.SUN, ctx.params().duration(), 6f, 5);
        caster.level().playSound(null, caster.getX(), caster.getY(), caster.getZ(), NoirmSounds.SUN_WAKES.get(), SoundSource.PLAYERS, 1.4f, 0.85f);
    }

    public static boolean highSun(LivingEntity entity) {
        Long until = HIGH.get(entity);
        return until != null && entity.level().getGameTime() <= until;
    }

    /** Damage dealt by a High Sun. */
    public static float damage(LivingEntity entity) {
        return HIGH.isEmpty() || !highSun(entity) ? 1f : HIGH_DAMAGE;
    }

    /** Can nobody put {@code entity} into an illusion: a Sun's Eye at noon, or someone standing beside a High Sun? */
    public static boolean clearSighted(LivingEntity entity) {
        if (stage(entity) >= 3 && Byakugan.isActive(entity)) {
            return true;
        }
        for (Map.Entry<LivingEntity, Long> sun : HIGH.entrySet()) {
            LivingEntity by = sun.getKey();
            if (by.level() == entity.level() && highSun(by) && by.distanceTo(entity) < 8 && !JutsuEffects.isTarget(by, entity)) {
                return true;
            }
        }
        return false;
    }

    /** Every tick for a player with the blood, from {@link Byakugan#tick}. */
    static void tick(ServerPlayer player) {
        if (HIGH.containsKey(player)) {
            if (!highSun(player)) {
                HIGH.remove(player);
            } else if (player.tickCount % 20 == 0) {
                player.heal(HIGH_HEAL);
            }
        }
    }
}
