package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.combat.CombatSystem;
import com.noirm.jutsu.JutsuEffects;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The shadows of one wearer, as a pack ({@link RinneShade}): whom they go for, how they strike, and the blow one of them takes. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RinneShades {
    /** How many there are, and how long they stay (ticks), for eyes that have done little and for eyes that have done all there is. */
    public static final int FEW = 2, MANY = 4, SHORT = 600, LONG = 1500;

    private static final Map<LivingEntity, List<RinneShade>> PACKS = Rinnegan.bodies();

    private RinneShades() {}

    public static List<RinneShade> of(LivingEntity owner) {
        List<RinneShade> pack = PACKS.get(owner);
        if (pack == null) {
            return List.of();
        }
        pack.removeIf(s -> s.isRemoved() || s.level() != owner.level());
        if (pack.isEmpty()) {
            PACKS.remove(owner);
            return List.of();
        }
        return pack;
    }

    public static int count(float grown) {
        return Math.min(MANY, FEW + (int) (grown * 3.4f));
    }

    /** They step out of {@code owner}: (for anyone with these eyes). */
    public static void rise(LivingEntity owner, int count, float power, int lives) {
        List<RinneShade> pack = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            RinneShade shade = RinneShade.rises(owner, i, count, power, lives);
            if (shade != null) {
                pack.add(shade);
            }
        }
        PACKS.put(owner, pack);
        ServerLevel level = (ServerLevel) owner.level();
        Rinnegan.ripple(level, owner.position().add(0, 0.1, 0), 0.3f, 6f, 20, 0.5f, 0.5f, 0xCDBEFF, RinnePackets.Ripple.FLAT);
        RinneArts.sound(level, owner.position(), NoirmSounds.RINNE_SHADES.get(), 1f, 1f);
    }

    static void send(LivingEntity owner, LivingEntity prey) {
        of(owner).forEach(s -> s.at(prey));
    }

    /** All of them stand round {@code place} and keep it; null: they come back to you. */
    static void keep(LivingEntity owner, Vec3 place) {
        of(owner).forEach(s -> s.keep(place));
    }

    public static void home(LivingEntity owner) {
        new ArrayList<>(of(owner)).forEach(s -> s.fades((ServerLevel) owner.level()));
        PACKS.remove(owner);
    }

    /** Whom a shadow goes for by itself: whoever its owner fights, or whoever fights its owner. */
    static LivingEntity worth(RinneShade shade) {
        LivingEntity owner = shade.owner();
        if (shade.post() != null) { // whoever means you harm, or is somebody's enemy like that
            Vec3 post = shade.post();
            return owner.level().getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(post, post).inflate(RinneShade.GUARDS, 8, RinneShade.GUARDS), e -> e.isAlive() && e != owner
                            && JutsuEffects.isTarget(owner, e) && RinneBells.against(owner, e)).stream()
                    .min(java.util.Comparator.comparingDouble(m -> m.distanceToSqr(shade))).orElse(null);
        }
        LivingEntity last = owner instanceof Mob mob ? mob.getTarget() : owner.getLastHurtMob();
        if (last != null && last.isAlive() && last.distanceTo(owner) < 40 && (owner instanceof Mob || owner.tickCount - owner.getLastHurtMobTimestamp() < 200) && JutsuEffects.isTarget(owner, last)) {
            return last;
        }
        LivingEntity by = owner.getLastHurtByMob();
        if (by != null && by.isAlive() && by.distanceTo(owner) < 40 && JutsuEffects.isTarget(owner, by)) {
            return by;
        }
        return owner.level().getEntitiesOfClass(Mob.class, owner.getBoundingBox().inflate(24), m -> m.isAlive() && m.getTarget() == owner && JutsuEffects.isTarget(owner, m)).stream()
                .min(java.util.Comparator.comparingDouble(m -> m.distanceToSqr(shade))).orElse(null);
    }

    /** All sound stops for whoever is about to be struck, and for those beside them. It is the only warning there is. */
    static void hush(LivingEntity prey) {
        for (ServerPlayer player : ((ServerLevel) prey.level()).players()) {
            if (player == prey || player.distanceTo(prey) < 7) {
                com.noirm.network.NoirmNetwork.sendToPlayer(player, new RinnePackets.Omen(RinnePackets.Omen.SILENCE, RinneShade.WINDS + 1, ""));
            }
        }
    }

    static void blow(RinneShade shade, LivingEntity prey, float harm) {
        LivingEntity owner = shade.owner();
        ServerLevel level = (ServerLevel) prey.level();
        Vec3 at = prey.getBoundingBox().getCenter(), way = prey.position().subtract(shade.position()).multiply(1, 0, 1);
        way = way.lengthSqr() < 0.01 ? shade.getLookAngle() : way.normalize();
        int seen = owner.getLastHurtMobTimestamp();
        JutsuEffects.hit(owner, prey, harm, 0.75f, 14f, 0, way);
        if (prey instanceof Mob mob && mob.getTarget() == null && owner.distanceTo(prey) > 24) {
            mob.setLastHurtByMob(null); // nobody there: from far away they never learn whose it was
        }
        CombatSystem.stun(prey, 8);
        Vfx.burst(level, Vfx.spark(0xE6DEFF, 0.12f, 10), at, 10, 0.2, 0.25);
        Rinnegan.ripple(level, at, 0.1f, 1.5f, 8, 0.6f, 0.3f, 0xCDBEFF, 0);
        RinneArts.sound(level, at, NoirmSounds.RINNE_UNSEEN.get(), 1f, 0.9f + level.random.nextFloat() * 0.25f);
    }

    /** One of them steps into the blow that would have been the last. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void shadeTakesIt(LivingDamageEvent event) {
        LivingEntity body = event.getEntity();
        if (PACKS.isEmpty() || event.isCanceled() || !(body.level() instanceof ServerLevel level) || event.getAmount() < body.getHealth() + body.getAbsorptionAmount()
                || event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;
        }
        List<RinneShade> pack = of(body);
        if (pack.isEmpty()) {
            return;
        }
        RinneShade first = pack.get(0);
        first.setPos(body.position().add(event.getSource().getSourcePosition() == null ? body.getLookAngle().multiply(0.7, 0, 0.7)
                : event.getSource().getSourcePosition().subtract(body.position()).multiply(1, 0, 1).normalize().scale(0.7)));
        first.breaks(level);
        event.setCanceled(true);
        body.invulnerableTime = 20;
        if (body instanceof ServerPlayer player) {
            Rinnegan.tell(player, "message.noirm.rinnegan.shade_took");
        }
    }
}
