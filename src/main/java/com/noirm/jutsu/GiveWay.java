package com.noirm.jutsu;

import com.noirm.bounty.NinjaClass;
import com.noirm.combat.CombatSystem;
import com.noirm.entity.SparringNinja;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Set;

/**
 * Ninjas get out of the way of a great jutsu: everyone near where it goes springs aside as it is let go (villagers just stand there; the
 * owner: "only ninja"). The one it is meant for does so less often: they have answers of their own. The strong stand their ground.
 */
public final class GiveWay {
    /** Chance to spring aside: a bystander's, the target's. What each point of their power takes off it. */
    private static final float BYSTANDER = 0.95f, TARGET = 0.4f, PRIDE = 0.0035f;
    /** Nothing goes off round these. */
    private static final Set<String> QUIET = Set.of("mode", "summon", "clone", "hiraishin", "flicker", "substitution", "cover", "heal", "genjutsu");

    private GiveWay() {}

    public static void before(JutsuContext ctx) {
        JutsuDefinition def = ctx.def();
        if (!Mastery.great(def) || "B".equals(def.rank()) && def.chakraCost() < 35 || QUIET.contains(def.behavior()) || ctx.params().damage() <= 0) {
            return;
        }
        LivingEntity caster = ctx.caster();
        Vec3 from = caster.position(), way = caster.getViewVector(1f);
        double reach = Math.min(28, ctx.params().range()), near = Mth.clamp(ctx.params().radius() * 1.25 * ctx.grown(), 3, 12);
        Vec3 to = from.add(way.scale(reach));
        LivingEntity aimed = caster instanceof net.minecraft.world.entity.Mob mob ? mob.getTarget() : JutsuBehaviors.lookTarget(caster, Math.max(6, reach), 12);
        for (SparringNinja ninja : ctx.level().getEntitiesOfClass(SparringNinja.class, new AABB(from, to).inflate(near), n -> n != caster && n.isAlive() && !n.isNoAi() && n.onGround())) {
            if (!CombatSystem.canAct(ninja) || JutsuCaster.casting(ninja) != null || ninja.isPassenger()) {
                continue;
            }
            Vec3 at = ninja.position(), along = to.subtract(from);
            double t = along.lengthSqr() < 1e-3 ? 0 : Mth.clamp(at.subtract(from).dot(along) / along.lengthSqr(), 0, 1);
            Vec3 off = at.subtract(from.add(along.scale(t))).multiply(1, 0, 1);
            if (off.length() > near || ninja.getRandom().nextFloat() > (ninja == aimed ? TARGET : BYSTANDER) - NinjaClass.power(ninja) * PRIDE) {
                continue;
            }
            Vec3 side = off.length() > 0.4 ? off.normalize() : new Vec3(-way.z, 0, way.x).normalize().scale(ninja.getRandom().nextBoolean() ? 1 : -1);
            Vec3 back = at.subtract(from).multiply(1, 0, 1);
            Vec3 leap = side.add(back.lengthSqr() < 1e-3 ? Vec3.ZERO : back.normalize().scale(0.45)).normalize();
            double hard = 0.55 + 0.05 * Math.min(near, 9);
            ninja.lookAt(EntityAnchorArgument.Anchor.EYES, caster.getEyePosition());
            ninja.setDeltaMovement(leap.x * hard, 0.44, leap.z * hard);
            ninja.hurtMarked = true;
            Vec3 on = at.add(leap.scale(near));
            ninja.getNavigation().moveTo(on.x, on.y, on.z, 1.35);
            Arts.show(InkKind.SKIRT, InkLook.EARTH, at).size(0.7).wide(0.5).life(12).send(ctx.level());
        }
    }
}
