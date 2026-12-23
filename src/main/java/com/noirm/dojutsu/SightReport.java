package com.noirm.dojutsu;

import com.noirm.biju.BijuData;
import com.noirm.client.eyes.WhiteSight;
import com.noirm.entity.ShadowClone;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.TailedBeast;
import com.noirm.genjutsu.GenjutsuMinds;
import com.noirm.genjutsu.MindControl;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;

/**
 * What an open Byakugan reads in the bodies around it (docs/WAVE_BOTH_EYES.md "Byakugan sight"; the owner: "wounds, poison,
 * illness and which jutsu they are about to use", and in a Susanoo "the person inside and how much strength it has left").
 * Only the one whose eye is open is told, a couple of times a second, about the nearest {@link #MOST} bodies.
 */
public final class SightReport {
    /** How often the eye reads (ticks), how far, and how many bodies. */
    public static final int EVERY = 8;
    public static final double RANGE = 128;
    public static final int MOST = 48;
    /** Below this share of its health a body is wounded. */
    public static final float WOUNDED = 0.7f;

    public static final int POISON = 1, ILL = 2, GENJUTSU = 4, CLONE = 8, CLOAKED = 16, HELD = 32, EYES = 64;

    private SightReport() {}

    /**
     * One body.
     *
     * @param health    share of its health left, 0-1
     * @param chakra    share of its chakra left, 0-1 (below 0: nothing that shapes chakra)
     * @param flags     {@link #POISON} ...
     * @param tails     the beast sealed in it (or that it is), 0 none
     * @param casting   the jutsu its hands are shaping, or null
     * @param giant     the stage of the Susanoo round it, 0 none
     * @param strength  how much of that Susanoo's strength is left, 0-1
     */
    public record Body(int id, float health, float chakra, int flags, int tails, ResourceLocation casting, int giant, float strength) {
        public boolean is(int flag) {
            return (flags & flag) != 0;
        }

        public boolean wounded() {
            return health < WOUNDED;
        }
    }

    public record Seen(List<Body> bodies) {
        public void encode(FriendlyByteBuf buf) {
            buf.writeCollection(bodies, (b, body) -> {
                b.writeVarInt(body.id);
                b.writeByte(Math.round(body.health * 100));
                b.writeByte(body.chakra < 0 ? -1 : Math.round(body.chakra * 100));
                b.writeByte(body.flags);
                b.writeByte(body.tails | body.giant << 4);
                b.writeByte(Math.round(body.strength * 100));
                b.writeNullable(body.casting, FriendlyByteBuf::writeResourceLocation);
            });
        }

        public static Seen decode(FriendlyByteBuf buf) {
            return new Seen(buf.readList(b -> {
                int id = b.readVarInt();
                float health = b.readByte() / 100f, chakra = b.readByte() / 100f;
                int flags = b.readUnsignedByte(), both = b.readUnsignedByte();
                float strength = b.readByte() / 100f;
                return new Body(id, health, chakra, flags, both & 15, b.readNullable(FriendlyByteBuf::readResourceLocation), both >> 4, strength);
            }));
        }

        public void handle(Supplier<NetworkEvent.Context> context) {
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> WhiteSight.seen(this));
            context.get().setPacketHandled(true);
        }
    }

    /** Every server tick for a player whose Byakugan is open. */
    static void tick(ServerPlayer player, ShinobiData data) {
        if (player.tickCount % EVERY != 0) {
            return;
        }
        double range = Math.min(RANGE, ByakuganSight.range(data.getControl(), data.eyes().white().level(), data.eyes().white().sun()));
        List<LivingEntity> near = new ArrayList<>(player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(range),
                e -> e != player && e.isAlive() && e.distanceToSqr(player) <= range * range));
        near.sort(Comparator.comparingDouble(e -> e.distanceToSqr(player)));
        List<Body> bodies = new ArrayList<>();
        for (LivingEntity entity : near.subList(0, Math.min(MOST, near.size()))) {
            bodies.add(read(entity));
        }
        NoirmNetwork.sendToPlayer(player, new Seen(bodies));
    }

    /** What the eye reads in {@code entity}. */
    public static Body read(LivingEntity entity) {
        float chakra = -1f;
        int tails = 0, flags = 0;
        if (entity instanceof Player player) {
            ShinobiData data = ShinobiCapability.get(player).orElse(null);
            if (data != null) {
                chakra = data.getChakra() / Math.max(1f, data.getMaxChakra());
                tails = data.biju().tails();
                flags |= data.biju().cloakStage() > 0 ? CLOAKED : 0;
            }
        } else if (entity instanceof SparringNinja ninja) {
            chakra = ninja.chakra() / Math.max(1f, ninja.maxChakra());
            tails = ninja.tails();
            flags |= ninja.isCloaked() ? CLOAKED : 0;
        } else if (entity instanceof TailedBeast beast) {
            chakra = 1f;
            tails = beast.tails();
            flags |= CLOAKED;
        }
        for (MobEffectInstance effect : entity.getActiveEffects()) {
            flags |= sickness(effect.getEffect());
        }
        if (GenjutsuMinds.inScene(entity)) {
            flags |= GENJUTSU;
        }
        if (MindControl.isHeld(entity)) {
            flags |= HELD;
        }
        if (entity instanceof ShadowClone) {
            flags |= CLONE;
        }
        if (Sharingan.activeStage(entity) > 0 || Byakugan.isActive(entity)) {
            flags |= EYES;
        }
        JutsuCaster.Casting casting = JutsuCaster.casting(entity);
        int giant = Susanoo.stage(entity);
        return new Body(entity.getId(), Mth.clamp(entity.getHealth() / Math.max(1f, entity.getMaxHealth()), 0f, 1f), Mth.clamp(chakra, -0.01f, 1f), flags,
                Mth.clamp(tails, 0, BijuData.MAX_TAILS), casting == null ? null : casting.id(), Mth.clamp(giant, 0, 15),
                giant <= 0 ? 0f : Mth.clamp(Susanoo.strength(entity) / Susanoo.STRENGTH[giant], 0f, 1f));
    }

    /** Poison and rot, or any other thing that is wrong with a body from the inside. */
    private static int sickness(MobEffect effect) {
        if (effect == MobEffects.POISON || effect == MobEffects.WITHER) {
            return POISON;
        }
        // (a slowed, blinded or lit up body isn't ill)
        return effect.getCategory() != MobEffectCategory.HARMFUL || effect == MobEffects.MOVEMENT_SLOWDOWN || effect == MobEffects.DIG_SLOWDOWN
                || effect == MobEffects.BLINDNESS || effect == MobEffects.DARKNESS || effect == MobEffects.LEVITATION || effect == MobEffects.BAD_OMEN
                || effect == MobEffects.UNLUCK || effect == MobEffects.HARM ? 0 : ILL;
    }
}
