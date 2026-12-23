package com.noirm.dojutsu;

import com.noirm.data.BodyMaps;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.jutsu.JutsuData;
import com.noirm.jutsu.JutsuDefinition;
import com.noirm.jutsu.JutsuEffects;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.Map;

/**
 * The first time a Mangekyō opens (docs/WAVE_BOTH_EYES.md): everything stops while the client shows the pattern forming
 * ({@code client/eyes/AwakeningScene}), then one of its powers fires by itself, for nothing, at whoever is nearest. Playing
 * alone the whole world stops ({@link com.noirm.time.TimeFlow}); in company only what is round the player stands still.
 */
public final class FirstLight {
    /** What stands still in company, for how long, and how long the power waits for its scene before it is forgotten. */
    static final double STILL_REACH = 24;
    static final int STILL_TICKS = 86;
    private static final int WAITS = 600;
    static final double SEES = 24;

    private static final Map<LivingEntity, Long> WAITING = BodyMaps.weak();

    private FirstLight() {}

    static void begin(Player player, ShinobiData data, Mangekyo.Route route) {
        WAITING.put(player, player.level().getGameTime() + WAITS);
        if (!(player instanceof ServerPlayer one) || !one.server.getPlayerList().getPlayers().contains(one)) {
            return;
        }
        NoirmNetwork.sendToPlayer(one, new EyePackets.Opened(3, "subtitle.noirm.mangekyo." + route.key(), data.eyes().pattern()));
        if (one.server.isDedicatedServer() || one.server.isPublished() || one.server.getPlayerCount() > 1) {
            for (Entity near : one.level().getEntities(one, one.getBoundingBox().inflate(STILL_REACH),
                    e -> e instanceof LivingEntity living && living.isAlive() && !(e instanceof Player) || e instanceof Projectile)) {
                MangekyoArts.hold(near, STILL_TICKS);
            }
        }
    }

    /** The scene is over: a power fires. Returns which, or null (public for tests). */
    public static ResourceLocation fire(ServerPlayer player, ShinobiData data) {
        Long until = WAITING.remove(player);
        EyeData eyes = data.eyes();
        if (until == null || until < player.level().getGameTime() || !player.isAlive() || !eyes.isMangekyoActive()) {
            return null;
        }
        LivingEntity foe = nearest(player);
        ResourceLocation id = choose(eyes, foe != null);
        JutsuDefinition def = JutsuData.get(id);
        if (def == null) {
            return null;
        }
        if (foe != null) {
            Vec3 look = foe.getEyePosition().subtract(player.getEyePosition());
            float yaw = (float) (Mth.atan2(look.z, look.x) * Mth.RAD_TO_DEG) - 90f, pitch = (float) -(Mth.atan2(look.y, look.horizontalDistance()) * Mth.RAD_TO_DEG);
            if (player.connection != null) {
                player.connection.teleport(player.getX(), player.getY(), player.getZ(), yaw, pitch);
            }
            player.setYRot(yaw);
            player.setYHeadRot(yaw);
            player.setXRot(pitch);
        }
        float left = eyes.strain(EyeSide.LEFT), right = eyes.strain(EyeSide.RIGHT);
        JutsuCaster.executeNow(player, id, def, false);
        eyes.setStrain(EyeSide.LEFT, left); // the first one costs nothing
        eyes.setStrain(EyeSide.RIGHT, right);
        data.markPowersDirty();
        player.displayClientMessage(Component.translatable("message.noirm.mangekyo.first_power", Sharingan.jutsuName(id)).withStyle(ChatFormatting.DARK_RED), true);
        return id;
    }

    /** Whatever these eyes can do right now; with nobody to look at, what needs nobody; else the chakra giant's first bones. */
    private static ResourceLocation choose(EyeData eyes, boolean foe) {
        ResourceLocation best = Mangekyo.SUSANOO;
        int most = 0;
        for (EyeSide side : EyeSide.values()) {
            MangekyoAbility ability = eyes.ability(side);
            int fits = ability == null ? 0 : switch (ability) {
                case AMATERASU, OHIRUME -> foe ? 5 : 3;
                case TSUKUYOMI -> foe ? 5 : 0;
                case TOKOYO -> foe ? 4 : 2;
                case YATAGARASU -> 2;
                case KAMUI -> foe && side == EyeSide.LEFT ? 4 : 0;
                case YASAKANI -> foe ? 3 : 0;
                case KOTOAMATSUKAMI, TELEKINESIS -> foe ? 1 : 0;
                case KAGUTSUCHI, IZANAGI -> 0;
            };
            if (fits > most) {
                most = fits;
                best = ability.jutsu(side).get(0);
            }
        }
        return best;
    }

    private static LivingEntity nearest(ServerPlayer player) {
        return player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(SEES), e -> e.isAlive() && JutsuEffects.isTarget(player, e)
                        && (e instanceof Mob mob && (mob.getTarget() == player || mob instanceof Enemy) || e == player.getLastHurtByMob()) && player.hasLineOfSight(e))
                .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(player) - (e == player.getLastHurtByMob() ? 200 : 0))).orElse(null);
    }
}
