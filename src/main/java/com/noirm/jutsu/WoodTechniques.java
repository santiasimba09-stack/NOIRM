package com.noirm.jutsu;

import com.noirm.entity.ShadowClone;
import com.noirm.entity.WoodClone;
import com.noirm.registry.NoirmEntities;
import com.noirm.vfx.Vfx;
import com.noirm.vfx.WoodVfx;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * What Wood Release brings to life: clones ({@link WoodClone}), the dragon ({@link WoodDragon}) and
 * the Thousand-Arm Colossus ({@link WoodColossus}). The rest is in {@link WoodArts}.
 */
public final class WoodTechniques {
    private WoodTechniques() {}

    // ---------------------------------------------------------------- Wood Clone

    static void clones(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        int count = Math.max(1, ctx.params().count());
        List<ShadowClone> existing = level.getEntitiesOfClass(ShadowClone.class, caster.getBoundingBox().inflate(64), c -> c.isOwnedBy(caster));
        for (int i = 0; i < existing.size() + count - ShadowClone.MAX_PER_OWNER; i++) {
            existing.get(i).dispel();
        }
        Vec3 back = ctx.flatLook().scale(-1);
        Vec3 side = new Vec3(-back.z, 0, back.x);
        for (int i = 0; i < count; i++) {
            WoodClone clone = NoirmEntities.WOOD_CLONE.get().create(level);
            if (clone == null) {
                continue;
            }
            // A fan behind you: the middle one furthest back.
            double spread = count == 1 ? 0 : (i / (double) (count - 1) - 0.5) * 2;
            Vec3 at = caster.position().add(back.scale(1.8 + 0.8 * (1 - Math.abs(spread)))).add(side.scale(spread * 2.2));
            if (!level.noCollision(clone, clone.getType().getAABB(at.x, at.y, at.z))) {
                at = caster.position();
            }
            clone.moveTo(at.x, at.y, at.z, caster.getYRot(), 0f);
            clone.setOwner(caster);
            clone.setLife(ctx.params().duration());
            level.addFreshEntity(clone);
            WoodVfx.emerge(level, at, 1.4f);
            WoodVfx.crumble(level, at.add(0, 1, 0), 0.7f);
        }
        level.playSound(null, caster.blockPosition(), com.noirm.sound.NoirmSounds.EARTH_RUMBLE.get(), SoundSource.PLAYERS, 1.5f, 0.71f);
        level.playSound(null, caster.blockPosition(), com.noirm.sound.NoirmSounds.WOOD_CREAK.get(), SoundSource.PLAYERS, 1.5f, 0.77f);
    }

    // ---------------------------------------------------------------- Wood Dragon

    static void dragon(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        JutsuDefinition.Params p = ctx.params();
        LivingEntity target = JutsuBehaviors.lookTarget(caster, p.range(), 20);
        WoodDragon dragon = NoirmEntities.WOOD_DRAGON.get().create(level);
        if (dragon == null) {
            return;
        }
        Vec3 toward = target != null ? target.position().subtract(caster.position()).multiply(1, 0, 1) : ctx.flatLook();
        toward = toward.lengthSqr() < 1e-4 ? ctx.flatLook() : toward.normalize();
        // It breaks out of the ground near the target and off to one side, so the caster still sees
        // what it does (bursting out at the caster's feet, its neck hid the target).
        Vec3 side = new Vec3(-toward.z, 0, toward.x).scale(level.random.nextBoolean() ? 1.8 : -1.8);
        Vec3 from = target != null ? target.position().subtract(toward.scale(Math.min(4.5, caster.distanceTo(target) * 0.5))).add(side)
                : caster.position().add(toward.scale(3)).add(side);
        Vec3 at = ElementalBehaviors.ground(level, from.add(0, 1, 0));
        Vec3 end = ElementalBehaviors.ground(level, ElementalBehaviors.aim(caster, p.range()));
        dragon.moveTo(at.x, at.y, at.z, 0, 0);
        dragon.launch(caster, target, end, p.duration(), p.damage() * ctx.power(), p.posture() * ctx.power(), ctx.power());
        level.addFreshEntity(dragon);
        WoodVfx.gather(level, caster.getEyePosition().add(ctx.look().scale(0.6)).add(0, -0.45, 0));
    }

    /** The top of the ground at {@code at} (searching 6 up and 8 down), or null if there is none. */
    private static Vec3 floor(ServerLevel level, Vec3 at) {
        BlockPos.MutableBlockPos pos = BlockPos.containing(at.x, at.y + 6, at.z).mutable();
        for (int i = 0; i < 14; i++) {
            BlockPos below = pos.below();
            if (!level.getBlockState(below).getCollisionShape(level, below).isEmpty() && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
                return new Vec3(at.x, pos.getY(), at.z);
            }
            pos.move(0, -1, 0);
        }
        return null;
    }

    private static Vec3 floorOr(ServerLevel level, Vec3 at) {
        Vec3 found = floor(level, at);
        return found != null ? found : at;
    }

    // ---------------------------------------------------------------- the Thousand-Arm Colossus

    static void colossus(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        JutsuDefinition.Params p = ctx.params();
        WoodColossus colossus = NoirmEntities.WOOD_COLOSSUS.get().create(level);
        if (colossus == null) {
            return;
        }
        LivingEntity target = JutsuBehaviors.lookTarget(caster, p.range(), 20);
        Vec3 focus = target != null && target.onGround() ? target.position()
                : ElementalBehaviors.ground(level, target != null ? target.position() : ElementalBehaviors.aim(caster, p.range()));
        Vec3 behind = floorOr(level, caster.position().subtract(ctx.flatLook().scale(6)));
        colossus.moveTo(behind.x, behind.y, behind.z, caster.getYRot(), 0);
        colossus.setYRot(caster.getYRot());
        colossus.launch(caster, focus, p.count(), p.damage(), p.radius(), p.posture(), p.stun(), ctx.power());
        level.addFreshEntity(colossus);
        WoodVfx.gather(level, caster.getEyePosition().add(ctx.look().scale(0.6)).add(0, -0.45, 0));
        Vfx.quake(level, behind, 1.2f, 48);
    }
}
