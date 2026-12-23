package com.noirm.dojutsu;

import com.noirm.Noirm;
import com.noirm.combat.CombatEffects;
import com.noirm.combat.Director;
import com.noirm.data.BodyMaps;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.sound.NoirmSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;

/**
 * What the Sharingan's skills do in a fight (docs/WAVE_BOTH_EYES.md): the opening found by watching one fighter, a jutsu
 * answered with the same seals, the red image a perfect dodge leaves, and stepping out of a blow already seen.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class EyeFight {
    /** Already gone: only for a blow worth this share of your whole health, this often, for this much chakra. */
    public static final float GONE_SHARE = 0.30f, GONE_CHAKRA = 12f;
    public static final int GONE_EVERY = 500;
    static final int RED = 0xE01018;

    private record Study(int target, int ticks) {}

    private record Read(ResourceLocation id, long until) {}

    private record Used(ResourceLocation id, long until) {}

    private static final Map<LivingEntity, Study> STUDY = BodyMaps.weak();
    private static final Map<LivingEntity, Read> SEALS = BodyMaps.weak();
    private static final Map<LivingEntity, Long> GONE_AT = BodyMaps.weak();
    private static final Map<LivingEntity, Used> TWIN = BodyMaps.weak();

    private EyeFight() {}

    // ---------------------------------------------------------------- the opening

    /** Every half second: how long {@code player}'s eyes have been on the same fighter. */
    static void study(ServerPlayer player) {
        if (!TomoeTree.has(player, EyeSkill.OPENING)) {
            STUDY.remove(player);
            return;
        }
        LivingEntity watched = player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(Sharingan.COPY_RANGE),
                        e -> e != player && e.isAlive() && !com.noirm.ally.Crew.sameSide(player, e) && Sharingan.isWatching(player, e)
                                && (e instanceof Player || e instanceof net.minecraft.world.entity.Mob m && m.getTarget() != null))
                .stream().min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(player))).orElse(null);
        if (watched == null) {
            return; // looking away for a moment loses nothing
        }
        Study before = STUDY.get(player);
        int ticks = before != null && before.target() == watched.getId() ? before.ticks() + 10 : 10;
        STUDY.put(player, new Study(watched.getId(), ticks));
        if (ticks >= TomoeTree.OPENING_TICKS && ticks - 10 < TomoeTree.OPENING_TICKS) {
            player.displayClientMessage(Component.translatable("message.noirm.eyes.opening", watched.getDisplayName()).withStyle(ChatFormatting.RED), true);
            player.playNotifySound(NoirmSounds.SHARINGAN.get(), SoundSource.PLAYERS, 0.5f, 1.9f);
        }
    }

    /** Has {@code watcher} found {@code body}'s opening? */
    public static boolean opening(LivingEntity watcher, LivingEntity body) {
        Study study = STUDY.get(watcher);
        return study != null && study.target() == body.getId() && study.ticks() >= TomoeTree.OPENING_TICKS && TomoeTree.has(watcher, EyeSkill.OPENING);
    }

    /** A blow of {@code attacker}'s is landing: true if it goes into the opening (which closes). */
    public static boolean takeOpening(LivingEntity attacker, LivingEntity target) {
        if (!opening(attacker, target)) {
            return false;
        }
        STUDY.remove(attacker);
        Director.afterimages(attacker, RED);
        attacker.level().playSound(null, target.getX(), target.getY(), target.getZ(), NoirmSounds.SHARINGAN.get(), SoundSource.PLAYERS, 0.8f, 1.6f);
        return true;
    }

    // ---------------------------------------------------------------- the same seals

    /** {@code reader} just read {@code id} in someone's hands. */
    static void readSeals(ServerPlayer reader, ResourceLocation id) {
        if (TomoeTree.has(reader, EyeSkill.SAME_SEALS) && ShinobiCapability.get(reader).map(d -> d.jutsu().knows(id)).orElse(false)) {
            SEALS.put(reader, new Read(id, reader.level().getGameTime() + TomoeTree.SAME_SEALS_TICKS));
            reader.displayClientMessage(Component.translatable("message.noirm.eyes.same_seals", Sharingan.jutsuName(id)).withStyle(ChatFormatting.RED), true);
        }
    }

    /** Can {@code caster} throw {@code id} at once, its seals already formed with the enemy's? Uses it up. */
    public static boolean sameSeals(LivingEntity caster, ResourceLocation id) {
        Read read = SEALS.get(caster);
        if (read == null || !read.id().equals(id)) {
            return false;
        }
        SEALS.remove(caster);
        return caster.level().getGameTime() <= read.until();
    }

    // ---------------------------------------------------------------- dodges

    /** {@code entity} slipped or turned {@code attacker}'s blow perfectly. */
    public static void perfect(LivingEntity entity, net.minecraft.world.entity.Entity attacker, boolean dodge) {
        if (!(entity instanceof Player player)) {
            return;
        }
        if (TomoeTree.has(player, EyeSkill.SPARE_BREATH)) {
            ShinobiCapability.get(player).ifPresent(d -> d.setChakra(Math.min(d.getMaxChakra(), d.getChakra() + TomoeTree.BREATH)));
        }
        if (dodge && attacker instanceof net.minecraft.world.entity.Mob mob && TomoeTree.has(player, EyeSkill.RED_TRAIL)) {
            com.noirm.combat.CombatSystem.stun(mob, TomoeTree.TRAIL_TICKS); // it is still fighting the image
            Director.decoy(player, player.position(), RED);
        }
    }

    /** Already gone: a blow that would have hurt badly was seen in time, and the body isn't there any more. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void alreadyGone(LivingAttackEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getAmount() < player.getMaxHealth() * GONE_SHARE
                || !(event.getSource().getEntity() instanceof LivingEntity attacker) || attacker == player
                || event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;
        }
        long now = player.level().getGameTime();
        if (Sharingan.activeStage(player) < Sharingan.COPY_STAGE || !TomoeTree.has(player, EyeSkill.ALREADY_GONE)
                || GONE_AT.getOrDefault(player, 0L) > now || !com.noirm.combat.CombatSystem.canAct(player)) {
            return;
        }
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null || !player.getAbilities().instabuild && !data.tryConsumeChakra(GONE_CHAKRA)) {
            return;
        }
        GONE_AT.put(player, now + GONE_EVERY);
        event.setCanceled(true);
        step(player, attacker);
    }

    /** One step to the side the blow doesn't cover, with the image left where the body was. */
    private static void step(ServerPlayer player, LivingEntity attacker) {
        Vec3 from = player.position(), line = from.subtract(attacker.position()).multiply(1, 0, 1);
        line = line.lengthSqr() < 1e-4 ? player.getLookAngle().scale(-1).multiply(1, 0, 1) : line;
        line = line.normalize();
        for (float turn : new float[] {90, -90, 45, -45, 0}) {
            Vec3 to = from.add(line.yRot(turn * (float) Math.PI / 180f).scale(2.2));
            if (player.level().noCollision(player, player.getBoundingBox().move(to.subtract(from)))) {
                player.teleportTo(to.x, to.y, to.z);
                break;
            }
        }
        player.invulnerableTime = Math.max(player.invulnerableTime, 10);
        CombatEffects.perfectDodge(player);
        Director.decoy(player, from, RED);
        player.displayClientMessage(Component.translatable("message.noirm.eyes.already_gone").withStyle(ChatFormatting.RED), true);
    }

    // ---------------------------------------------------------------- twin gaze

    /** What {@code id} costs right after a different power of the same eyes (Twin gaze). */
    public static float twinCost(LivingEntity caster, ResourceLocation id) {
        Used used = TWIN.get(caster);
        return used != null && !used.id().equals(id) && caster.level().getGameTime() <= used.until() && Mangekyo.isMangekyoJutsu(id)
                && TomoeTree.has(caster, EyeSkill.TWIN_GAZE) ? TomoeTree.TWIN_COST : 1f;
    }

    public static void eyeJutsuUsed(LivingEntity caster, ResourceLocation id) {
        if (caster instanceof Player && Mangekyo.isMangekyoJutsu(id)) {
            TWIN.put(caster, new Used(id, caster.level().getGameTime() + TomoeTree.TWIN_TICKS));
        }
    }
}
