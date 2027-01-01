package com.noirm.jutsu;

import com.noirm.Noirm;
import com.noirm.data.BodyMaps;
import com.noirm.player.ShinobiCapability;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.SpiritVfx;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;

/**
 * Truth-Seeking Orbs: nine black orbs float behind the back for as long as the chakra lasts, and it doesn't last long. Cast again and one flies
 * at who is looked at and leaves nothing where it opens; cast it crouching and they close into a black shell nothing goes through.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class TruthOrbs {
    public static final int ORBS = 9, SHELL_TICKS = 50, SHELL_COSTS = 3;
    /** Chakra a second while they float. */
    public static final float DRAIN = 7f;
    /** Ticks before the next orb. */
    public static final int BETWEEN = 14;

    private static final class Held {
        int left = ORBS;
        long until, shell;
    }

    private static final Map<LivingEntity, Held> HELD = BodyMaps.weak();

    private TruthOrbs() {}

    /** Orbs still behind this one's back. */
    public static int left(LivingEntity body) {
        Held h = HELD.get(body);
        return h == null ? 0 : h.left;
    }

    public static boolean shelled(LivingEntity body) {
        Held h = HELD.get(body);
        return h != null && h.shell > body.level().getGameTime();
    }

    static void cast(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        Held held = HELD.get(caster);
        if (held == null) {
            raise(ctx);
        } else if (caster.isShiftKeyDown()) {
            shell(ctx, held);
        } else {
            send(ctx, held);
        }
        again(ctx, BETWEEN);
    }

    private static void again(JutsuContext ctx, int ticks) {
        if (ctx.caster() instanceof Player player) {
            GreatTechniques.later(t -> {
                ShinobiCapability.get(player).ifPresent(d -> d.jutsu().setCooldown(ctx.id(), ticks));
                return true;
            });
        }
    }

    private static void raise(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        Held held = new Held();
        held.until = level.getGameTime() + Math.max(100, ctx.params().duration());
        HELD.put(caster, held);
        Arts.show(InkKind.LINES_IN, InkLook.YIN_YANG, Arts.chest(caster)).size(1.8).life(12).send(level);
        Arts.sound(level, caster.position(), SoundEvents.BEACON_POWER_SELECT, 1.2f, 0.5f);
        int cooldown = ctx.def().cooldown();
        Arts.play(caster, t -> {
            if (HELD.get(caster) != held) {
                return true;
            }
            if (caster instanceof Player player && !player.getAbilities().instabuild && t % 5 == 0
                    && !ShinobiCapability.get(player).map(d -> d.tryConsumeChakra(DRAIN / 4)).orElse(false)) {
                held.until = 0;
            }
            if (held.left <= 0 && held.shell <= level.getGameTime() || level.getGameTime() >= held.until) {
                HELD.remove(caster);
                again(ctx, cooldown);
                Arts.sound(level, caster.position(), SoundEvents.BEACON_DEACTIVATE, 0.8f, 0.7f);
                return true;
            }
            boolean closed = held.shell > level.getGameTime();
            if (t % 3 == 1) {
                if (closed) {
                    Arts.show(InkKind.BALL, InkLook.YIN_YANG, new Vec3(0, caster.getBbHeight() * 0.5, 0)).on(caster).size(1.45).life(6).key(caster, 21).send(level);
                } else if (held.left > 0) {
                    Arts.show(InkKind.ORBS, InkLook.YIN_YANG, Vec3.ZERO).on(caster).size(0.78).power(held.left).life(7).key(caster, 20).send(level);
                }
            }
            if (closed) {
                caster.setDeltaMovement(0, Math.min(0, caster.getDeltaMovement().y), 0);
                for (Projectile shot : level.getEntitiesOfClass(Projectile.class, caster.getBoundingBox().inflate(1.4), q -> q.getOwner() != caster)) {
                    Arts.show(InkKind.FLASH, InkLook.YIN_YANG, shot.position()).size(0.6).life(5).send(level);
                    shot.discard();
                }
            }
            return false;
        });
    }

    private static void shell(JutsuContext ctx, Held held) {
        held.shell = ctx.level().getGameTime() + SHELL_TICKS;
        held.left = Math.max(0, held.left - SHELL_COSTS);
        Arts.show(InkKind.LINES_IN, InkLook.YIN_YANG, Arts.chest(ctx.caster())).size(2).life(10).send(ctx.level());
        Arts.sound(ctx.level(), ctx.caster().position(), NoirmSounds.WIND_GUST.get(), 1f, 0.5f);
    }

    private static void send(JutsuContext ctx, Held held) {
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        JutsuDefinition.Params p = ctx.params();
        held.left--;
        held.shell = 0;
        LivingEntity prey = JutsuBehaviors.lookTarget(caster, p.range(), 20);
        Vec3 look = caster.getViewVector(1f);
        Vec3[] at = {caster.position().add(0, caster.getBbHeight() * 0.85, 0).subtract(look.multiply(1, 0, 1).scale(0.6))}, go = {look.scale(p.speed() * 0.5).add(0, 0.28, 0)};
        float radius = p.radius() * Arts.grow(ctx);
        int key = 7000000 + (int) ((caster.getId() * 13L + level.getGameTime()) % 900000);
        Arts.sound(level, at[0], NoirmSounds.WIND_GUST.get(), 0.8f, 1.5f);
        Arts.goesOn(caster, t -> {
            Vec3 want = prey != null && prey.isAlive() ? Arts.chest(prey).subtract(at[0]) : look.scale(10);
            go[0] = go[0].scale(0.62).add(want.normalize().scale(p.speed() * 0.38 * Math.min(1, 0.4 + t * 0.12)));
            Vec3 next = at[0].add(go[0]);
            boolean met = prey != null && prey.isAlive() && Arts.chest(prey).distanceTo(next) < Math.max(0.9, go[0].length() * 0.7) || !Arts.near(caster, next, 0.4).isEmpty();
            if (met || t > 50 || t > 3 && Arts.solid(level, next)) {
                open(ctx, next, radius);
                return true;
            }
            Arts.show(InkKind.BALL, InkLook.YIN_YANG, at[0]).size(0.2 + Math.min(0.12, t * 0.02)).life(4).key(key).send(level);
            Arts.show(InkKind.STREAK, InkLook.WHITE, at[0]).to(next).size(0.28).life(6).send(level);
            at[0] = next;
            return false;
        });
    }

    /** It opens: a black ball that takes everything in it. */
    private static void open(JutsuContext ctx, Vec3 at, float radius) {
        SpiritVfx.explode(ctx.level(), at, radius);
        Arts.sound(ctx.level(), at, NoirmSounds.EXPLOSION_BOOM.get(), 1.2f, 0.6f);
        for (LivingEntity e : Arts.near(ctx.caster(), at, radius)) {
            Arts.hit(ctx, e, 1, Arts.chest(e).subtract(at));
        }
        com.noirm.world.Destruction.crater(ctx.level(), at, radius * 0.7f, ctx.power());
    }

    @SubscribeEvent
    public static void onAttack(LivingAttackEvent event) {
        if (!event.getEntity().level().isClientSide() && shelled(event.getEntity()) && !event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            event.setCanceled(true);
        }
    }
}
