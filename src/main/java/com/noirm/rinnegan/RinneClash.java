package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.player.ShinobiCapability;
import com.noirm.combat.CombatSystem;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * Two great pushes that meet: neither passes. For three seconds they lean against each other and the ground between them breaks, and then whoever has put
 * more into it is the one it was for; the other takes all of it.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
final class RinneClash {
    private static final int LASTS = 58;
    /** They have to be this near each other (blocks), beside what the two pushes reach. */
    private static final double MOST = 72;

    private record Side(LivingEntity body, float great, float power, float grown) {
        double weight() {
            double chakra = body instanceof net.minecraft.world.entity.player.Player player ? ShinobiCapability.get(player).map(data -> data.getChakra() / Math.max(1f, data.getMaxChakra())).orElse(0.5f) : 0.55f;
            return (0.35 + great) * power * (1 + 0.8 * grown) * (0.7 + 0.6 * chakra);
        }
    }

    private static final List<RinneClash> RUNNING = new ArrayList<>();

    private final ServerLevel level;
    private final Side a, b;
    private int age;

    private RinneClash(ServerLevel level, Side a, Side b) {
        this.level = level;
        this.a = a;
        this.b = b;
    }

    /** {@code caster} lets a great push go: does somebody else hold one against it? Then nothing else happens here for now. */
    static boolean meets(ServerLevel level, LivingEntity caster, float great, float power, float grown) {
        double reach = Math.min(MOST, GroundWave.reach(great, power, grown));
        LivingEntity other = level.getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(reach), e -> e != caster && e.isAlive() && RinneArts.gathering(e) && e.distanceTo(caster) < reach && !Kin.with(caster, e))
                .stream().min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(caster))).orElse(null);
        if (other == null || in(caster) || in(other)) {
            return false;
        }
        float theirs = RinneArts.gave(other);
        RinneClash clash = new RinneClash(level, new Side(caster, great, power, grown), new Side(other, theirs, Rinnegan.power(other), RinneArts.grown(other)));
        RUNNING.add(clash);
        RinneArts.pose(other, "great", LASTS + 10);
        RinneArts.pose(caster, "great", LASTS + 10);
        RinneArts.sound(level, caster.position(), NoirmSounds.RINNE_GREAT_PUSH.get(), 4f, 1.25f);
        return true;
    }

    static boolean in(LivingEntity body) {
        return RUNNING.stream().anyMatch(c -> c.a.body == body || c.b.body == body);
    }

    private Vec3 middle(double share) {
        return a.body.position().add(0, 1.1, 0).lerp(b.body.position().add(0, 1.1, 0), share);
    }

    private boolean tick() {
        if (!a.body.isAlive() || !b.body.isAlive() || a.body.level() != level || b.body.level() != level) {
            Side left = a.body.isAlive() && a.body.level() == level ? a : b.body.isAlive() && b.body.level() == level ? b : null;
            if (left != null) {
                RinneArts.burst(left.body, left.great, left.power, left.grown);
            }
            return true;
        }
        age++;
        double wa = a.weight(), wb = b.weight();
        double lean = Mth.clamp(0.5 + 0.42 * (wa - wb) / Math.max(0.01, wa + wb) * 2, 0.12, 0.88); // where they stand against each other now
        double share = Mth.lerp(Math.pow(age / (double) LASTS, 2), 0.5, lean) + 0.03 * Mth.sin(age * 0.7f);
        Vec3 mid = middle(share), way = b.body.position().subtract(a.body.position()).multiply(1, 0, 1).normalize();
        float d = (float) a.body.distanceTo(b.body);
        for (Side side : List.of(a, b)) {
            side.body.setDeltaMovement(0, Math.max(-0.04, side.body.getDeltaMovement().y * 0.5), 0);
            side.body.hurtMarked = true;
            side.body.fallDistance = 0;
            if (age % 7 == (side == a ? 1 : 4)) { // one shell after another runs up to the wall between them
                float far = (float) (side == a ? d * share : d * (1 - share));
                Rinnegan.ripple(level, side.body.position().add(0, 1.1, 0), 0.6f, Math.max(2f, far), 9, 1.1f, 1.8f, RinnePath.DEVA.color(), 0);
            }
        }
        if (age % 5 == 0) {
            Rinnegan.ripple(level, mid, 0.5f, 7f + 10f * age / LASTS, 8, 1.3f, 1.1f, 0xFFFFFF, 0);
            Vfx.quake(level, mid, 0.25f + 0.7f * age / LASTS, 90);
        }
        if (age % 3 == 0) { // and the ground there has nowhere to go
            Vec3 side = new Vec3(-way.z, 0, way.x).scale((level.random.nextDouble() - 0.5) * Math.min(46, d));
            Vec3 at = mid.add(side);
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(at.x), Mth.floor(at.z));
            if (Math.abs(y - mid.y) < 30) {
                GroundWave.crack(level, new Vec3(at.x, y, at.z), 2.6f + 3.4f * age / LASTS);
            }
        }
        if (age % 14 == 2) {
            RinneArts.sound(level, mid, NoirmSounds.RINNE_PUSH.get(), 4f, 0.6f + 0.4f * age / LASTS);
        }
        if (age < LASTS) {
            return false;
        }
        Side won = wa >= wb ? a : b, lost = won == a ? b : a;
        RinneArts.spent(lost.body);
        lost.body.setDeltaMovement(lost.body.position().subtract(won.body.position()).multiply(1, 0, 1).normalize().scale(1.8).add(0, 0.7, 0));
        lost.body.hurtMarked = true;
        CombatSystem.stun(lost.body, 40);
        RinneArts.burst(won.body, Math.max(0.4f, won.great), won.power, won.grown);
        return true;
    }

    @SubscribeEvent
    public static void clashTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !RUNNING.isEmpty()) {
            for (RinneClash clash : List.copyOf(RUNNING)) {
                if (clash.tick()) {
                    RUNNING.remove(clash);
                }
            }
        }
    }

    @SubscribeEvent
    public static void clashStopped(ServerStoppedEvent event) {
        RUNNING.clear();
    }
}
