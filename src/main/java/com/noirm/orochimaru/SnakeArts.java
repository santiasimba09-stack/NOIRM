package com.noirm.orochimaru;

import com.noirm.Noirm;
import com.noirm.entity.SparringNinja;
import com.noirm.jiraiya.JiraiyaTechniques;
import com.noirm.jutsu.JutsuContext;
import com.noirm.jutsu.JutsuEffects;
import com.noirm.master.ApprenticeRecord;
import com.noirm.master.Apprentices;
import com.noirm.player.ShinobiCapability;
import com.noirm.traits.PerkEffects;
import com.noirm.weapon.NinjaBlades;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * His techniques (behaviours named in {@code data/noirm/jutsu/snake/*.json}; docs/WAVE_OROCHIMARU.md):
 * <ul>
 *   <li>{@code snake_hands}: Hidden Shadow Snake Hands: snakes shoot from your sleeve along your aim, bite the first
 *       thing they reach, bind it and drag it {@link #PULL} blocks toward you;</li>
 *   <li>{@code striking_snakes}: Striking Shadow Snakes: a fan of {@link #FAN} snakes, each biting (poison);</li>
 *   <li>{@code shed_skin}: the evasion: you leave your old skin where the blow lands and slip {@link #SHED_DISTANCE}
 *       blocks away;</li>
 *   <li>{@code kusanagi}: draws the Kusanagi from its seal into your hand, or, already drawn, thrusts it out
 *       {@code range} blocks (a stretching lunge);</li>
 *   <li>{@code five_prong}: the Five-Pronged Seal on whoever you touch: their chakra halves and no jutsu for a while;</li>
 *   <li>{@code eight_branches}: eight great snake heads strike out round you.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class SnakeArts {
    public static final double PULL = 3.0;
    public static final int FAN = 4;
    public static final double SHED_DISTANCE = 3.0;
    public static final int SEAL_TICKS = 160;
    public static final float KUSANAGI_UPGRADE = 3f;
    public static final String KUSANAGI_FLAG = "kusanagi_upgrade";
    private static final DustParticleOptions SCALE = new DustParticleOptions(new Vector3f(0.28f, 0.36f, 0.22f), 1.1f);
    private static final DustParticleOptions VIOLET = new DustParticleOptions(new Vector3f(0.55f, 0.25f, 0.75f), 1.3f);

    private SnakeArts() {}

    /** Where {@code caster} aims (an NPC at its target). */
    static Vec3 aimDir(LivingEntity caster) {
        if (caster instanceof Mob mob && mob.getTarget() != null) {
            return mob.getTarget().getEyePosition().subtract(caster.getEyePosition()).normalize();
        }
        return caster.getViewVector(1f);
    }

    /** The first living thing along a line from {@code caster} (not friends), or null. Draws the snake as it goes. */
    static LivingEntity snakeLine(LivingEntity caster, Vec3 dir, double range, boolean draw) {
        ServerLevel level = (ServerLevel) caster.level();
        Vec3 from = caster.getEyePosition().add(0, -0.3, 0);
        for (double d = 0.5; d <= range; d += 0.5) {
            Vec3 at = from.add(dir.scale(d));
            if (!level.getBlockState(net.minecraft.core.BlockPos.containing(at)).getCollisionShape(level, net.minecraft.core.BlockPos.containing(at)).isEmpty()) {
                return null;
            }
            if (draw) {
                double wob = Math.sin(d * 2.2) * 0.15;
                level.sendParticles(SCALE, at.x + wob, at.y, at.z - wob, 1, 0.02, 0.02, 0.02, 0);
            }
            AABB box = new AABB(at, at).inflate(0.45);
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box,
                    e -> e != caster && e.isAlive() && !JutsuEffects.isFriendly(caster, e) && !(e instanceof Snake s && s.isOwnedBy(caster)))) {
                return e;
            }
        }
        return null;
    }

    // ================================================================ snake hands and striking snakes

    public static void snakeHands(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        double range = ctx.params().range();
        LivingEntity hit = snakeLine(caster, aimDir(caster), range, true);
        caster.level().playSound(null, caster.blockPosition(), SoundEvents.CAT_HISS, SoundSource.PLAYERS, 1f, 0.5f);
        if (hit == null) {
            return;
        }
        hit.hurt(caster.damageSources().indirectMagic(caster, caster), ctx.params().damage() * ctx.power());
        hit.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ctx.params().duration(), 4, false, true));
        Vec3 pull = caster.position().subtract(hit.position());
        double len = pull.length();
        if (len > 1.8) {
            Vec3 step = pull.normalize().scale(Math.min(PULL, len - 1.5));
            hit.setDeltaMovement(step.x * 0.45, 0.2, step.z * 0.45);
            hit.hurtMarked = true;
        }
    }

    public static void strikingSnakes(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        Vec3 dir = aimDir(caster);
        double range = ctx.params().range();
        caster.level().playSound(null, caster.blockPosition(), SoundEvents.CAT_HISS, SoundSource.PLAYERS, 1.4f, 0.4f);
        List<LivingEntity> bitten = new ArrayList<>();
        for (int i = 0; i < FAN; i++) {
            double yaw = Math.toRadians((i - (FAN - 1) / 2.0) * 9);
            Vec3 d = new Vec3(dir.x * Math.cos(yaw) - dir.z * Math.sin(yaw), dir.y, dir.x * Math.sin(yaw) + dir.z * Math.cos(yaw)).normalize();
            LivingEntity hit = snakeLine(caster, d, range, true);
            if (hit != null) {
                hit.invulnerableTime = 0;
                hit.hurt(caster.damageSources().indirectMagic(caster, caster), ctx.params().damage() * ctx.power());
                if (!bitten.contains(hit)) {
                    hit.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 0));
                    bitten.add(hit);
                }
            }
        }
    }

    // ================================================================ shed skin

    /** The evasion: your old skin stays where the blow lands; you're {@link #SHED_DISTANCE} blocks away from your attacker. */
    public static void shedSkin(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        shed(caster, caster.getLastHurtByMob() != null ? caster.getLastHurtByMob() : caster instanceof Mob m ? m.getTarget() : null);
        if (caster instanceof Player player) {
            Apprentices.progress(player, "shed_skin", 1f);
        }
    }

    /** Sheds {@code who}'s skin and slips away from {@code from} (the boss uses it too). */
    public static void shed(LivingEntity who, LivingEntity from) {
        ServerLevel level = (ServerLevel) who.level();
        Vec3 was = who.position();
        Vec3 away = from != null ? was.subtract(from.position()).multiply(1, 0, 1) : who.getLookAngle().multiply(-1, 0, -1);
        if (away.lengthSqr() < 1e-4) {
            away = who.getLookAngle().multiply(-1, 0, -1);
        }
        Vec3 to = was.add(away.normalize().scale(SHED_DISTANCE));
        level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(OrochimaruRegistry.SHED_SKIN_ITEM.get())),
                was.x, was.y + 1, was.z, 40, 0.3, 0.6, 0.3, 0.05);
        level.sendParticles(ParticleTypes.WHITE_ASH, was.x, was.y + 1, was.z, 30, 0.3, 0.7, 0.3, 0.01);
        if (level.noCollision(who, who.getBoundingBox().move(to.subtract(was)))) {
            who.teleportTo(to.x, to.y, to.z);
        }
        who.invulnerableTime = 12;
        level.playSound(null, was.x, was.y, was.z, SoundEvents.ARMOR_EQUIP_LEATHER, SoundSource.PLAYERS, 1f, 0.6f);
        level.playSound(null, was.x, was.y, was.z, SoundEvents.SLIME_SQUISH_SMALL, SoundSource.PLAYERS, 1f, 0.5f);
    }

    // ================================================================ the Kusanagi

    public static void kusanagi(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        ItemStack held = caster.getMainHandItem();
        if (!held.is(NinjaBlades.KUSANAGI.get()) && caster instanceof ServerPlayer player) {
            draw(player);
            return;
        }
        // the thrust: the blade stretches out along your aim
        ServerLevel level = (ServerLevel) caster.level();
        Vec3 dir = aimDir(caster);
        Vec3 from = caster.getEyePosition().add(0, -0.2, 0);
        double range = ctx.params().range();
        List<LivingEntity> hit = new ArrayList<>();
        for (double d = 0.8; d <= range; d += 0.4) {
            Vec3 at = from.add(dir.scale(d));
            level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 1, 0, 0, 0, 0);
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(0.5),
                    e -> e != caster && e.isAlive() && !JutsuEffects.isFriendly(caster, e))) {
                if (!hit.contains(e)) {
                    hit.add(e);
                    e.invulnerableTime = 0;
                    com.noirm.combat.CombatSystem.techniqueHurt(e, caster instanceof Player p ? caster.damageSources().playerAttack(p) : caster.damageSources().mobAttack(caster),
                            ctx.params().damage() * ctx.power());
                }
            }
        }
        level.playSound(null, caster.blockPosition(), SoundEvents.TRIDENT_THROW, SoundSource.PLAYERS, 1f, 1.4f);
    }

    /** The blade comes out of its seal into your hand (a new one if you've none). */
    static void draw(ServerPlayer player) {
        ItemStack blade = ItemStack.EMPTY;
        int slot = -1;
        for (int i = 0; i < player.getInventory().items.size(); i++) {
            if (player.getInventory().items.get(i).is(NinjaBlades.KUSANAGI.get())) {
                slot = i;
                break;
            }
        }
        if (slot >= 0) {
            blade = player.getInventory().items.get(slot);
            player.getInventory().items.set(slot, player.getMainHandItem().copy());
        } else {
            blade = new ItemStack(NinjaBlades.KUSANAGI.get());
            if (!player.getMainHandItem().isEmpty()) {
                Orochimaru.give(player, player.getMainHandItem().copy());
            }
        }
        player.setItemInHand(InteractionHand.MAIN_HAND, blade);
        ServerLevel level = player.serverLevel();
        level.sendParticles(VIOLET, player.getX(), player.getY() + 1.4, player.getZ(), 20, 0.2, 0.2, 0.2, 0.02);
        level.playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_IRON, SoundSource.PLAYERS, 1f, 0.6f);
    }

    /** The upgraded Kusanagi (a won mind fight) bites harder; its kills count for his chapter. */
    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer player && player.getMainHandItem().is(NinjaBlades.KUSANAGI.get())) {
            ApprenticeRecord rec = Orochimaru.recIfAny(player);
            if (rec != null && "1".equals(rec.flag(KUSANAGI_FLAG))) {
                event.setAmount(event.getAmount() + KUSANAGI_UPGRADE);
            }
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer player && player.getMainHandItem().is(NinjaBlades.KUSANAGI.get())
                && !(event.getEntity() instanceof Snake)) {
            Apprentices.progress(player, "kusanagi_kill", 1f);
        }
    }

    // ================================================================ the Five-Pronged Seal

    public static void fiveProng(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        LivingEntity target = JiraiyaTechniques.touched(caster, ctx.params().range());
        ServerLevel level = (ServerLevel) caster.level();
        if (target == null) {
            return;
        }
        seal(caster, target, ctx.params().duration() > 0 ? ctx.params().duration() : SEAL_TICKS);
        boolean chakraUser = target instanceof Player || target instanceof SparringNinja;
        if (chakraUser && caster instanceof Player player) {
            Apprentices.progress(player, "five_prong", 1f);
        }
        level.playSound(null, target.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1f, 0.5f);
    }

    /** The seal itself: five glowing fingertips, half the chakra gone, no jutsu for {@code ticks}. */
    public static void seal(LivingEntity caster, LivingEntity target, int ticks) {
        ServerLevel level = (ServerLevel) target.level();
        Vec3 c = target.position().add(0, target.getBbHeight() * 0.55, 0);
        for (int i = 0; i < 5; i++) {
            double a = Math.PI * 2 * i / 5;
            level.sendParticles(VIOLET, c.x + Math.cos(a) * 0.35, c.y + Math.sin(a) * 0.35, c.z, 6, 0.02, 0.02, 0.02, 0);
        }
        target.addEffect(new MobEffectInstance(PerkEffects.CHAKRA_SEAL.get(), ticks, 0, false, true));
        if (target instanceof Player p) {
            ShinobiCapability.get(p).ifPresent(d -> d.setChakra(d.getChakra() * 0.5f));
        } else if (target instanceof SparringNinja n) {
            n.setChakra(n.chakra() * 0.5f);
        }
    }

    // ================================================================ the Eight Branches

    public static void eightBranches(JutsuContext ctx) {
        eightStrike(ctx.caster(), ctx.params().range(), ctx.params().damage() * ctx.power(), ctx.params().knockback());
    }

    /** Eight great heads strike out along the eight directions (also the boss's, after its tell). */
    public static void eightStrike(LivingEntity caster, double range, float damage, float knockback) {
        ServerLevel level = (ServerLevel) caster.level();
        List<LivingEntity> hit = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * 2 * i / 8 + Math.toRadians(caster.getYRot());
            Vec3 dir = new Vec3(Math.cos(a), 0, Math.sin(a));
            for (double d = 1; d <= range; d += 0.5) {
                Vec3 at = caster.position().add(dir.scale(d)).add(0, 1, 0);
                level.sendParticles(SCALE, at.x, at.y + Math.sin(d) * 0.4, at.z, 2, 0.25, 0.25, 0.25, 0);
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(0.9),
                        e -> e != caster && e.isAlive() && !JutsuEffects.isFriendly(caster, e) && !(e instanceof Snake s && s.isAlly(caster)))) {
                    if (!hit.contains(e)) {
                        hit.add(e);
                        e.invulnerableTime = 0;
                        e.hurt(caster.damageSources().indirectMagic(caster, caster), damage);
                        e.push(dir.x * knockback, 0.45, dir.z * knockback);
                        e.hurtMarked = true;
                    }
                }
            }
        }
        level.playSound(null, caster.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 1.2f, 0.6f);
        level.playSound(null, caster.blockPosition(), SoundEvents.CAT_HISS, SoundSource.PLAYERS, 2f, 0.3f);
    }
}
