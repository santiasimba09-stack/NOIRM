package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.player.ShinobiData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The Judged: the great bell. The first key judges whoever is looked at (held, a ring on the ground shows where it will stand), and
 * with practice two more beside them; the second mends the caller and all of the crew who are near.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
final class RinneBells implements PathArt {
    /** Shares of all the chakra one can hold, ticks of rest, and how far they reach. */
    static final float JUDGE_SHARE = 0.25f, MEND_SHARE = 0.5f;
    static final int JUDGE_REST = 360, MEND_REST = 4800;
    static final double REACH = 48, CREW = 40;

    @Override
    public boolean press(ServerPlayer player, ShinobiData data, int which) {
        RinneBell waits = RinneBell.waiting(player);
        if (waits != null) { // "guilty?"
            waits.word(which == 0);
            return false;
        }
        return true;
    }

    /** A bell that waits is answered with the same two keys; and one can be hung up at home while the mending rests. */
    @Override
    public boolean answers(ServerPlayer player, int which) {
        return which == 1 || RinneBell.waiting(player) != null;
    }

    private static void mends(ServerPlayer player, ShinobiData data) {
        int rest = data.eyes().rinne().rest(RinnePath.NARAKA, 1, player.level().getGameTime());
        if (rest > 0 && !player.getAbilities().instabuild) {
            Rinnegan.tell(player, "message.noirm.rinnegan.rests", net.minecraft.util.Mth.ceil(rest / 20f));
        } else if (!data.tryConsumeChakra(data.getMaxChakra() * MEND_SHARE)) {
            Rinnegan.tell(player, "message.noirm.jutsu.no_chakra");
        } else {
            mend(player, Rinnegan.power(player));
            RinneArts.spent(player, data, RinnePath.NARAKA, 1, RinneMastery.has(player, RinnePath.NARAKA, 2) ? MEND_REST / 2 : MEND_REST, 5);
        }
    }

    /** Where the bell at home would hang. */
    private static Vec3 home(ServerPlayer player) {
        return floor(player.serverLevel(), RinneArts.aim(player, HomeBells.REACH));
    }

    @Override
    public boolean hold(ServerPlayer player, ShinobiData data, int which, int ticks) {
        if (which == 1) {
            if (ticks >= HomeBells.HANGS - 6 && ticks % 6 == 0) {
                Vec3 at = home(player);
                boolean fits = HomeBells.room(player.serverLevel(), at);
                Rinnegan.ripple(player.serverLevel(), at.add(0, 0.1, 0), 1.6f, 0.9f, 9, 0.7f, 0.25f, fits ? 0xFFE3A0 : 0x8A3A44, RinnePackets.Ripple.FLAT);
            }
            return ticks < 200;
        }
        if (ticks > RinneArts.TAP && ticks % 6 == 0) {
            LivingEntity prey = RinneArms.aimed(player, REACH);
            Vec3 at = prey == null ? floor(player.serverLevel(), RinneArts.aim(player, REACH)) : prey.position();
            Rinnegan.ripple(player.serverLevel(), at.add(0, 0.1, 0), 3.4f, 2.5f, 9, 0.6f, 0.3f, RinnePath.NARAKA.color(), RinnePackets.Ripple.FLAT);
        }
        return ticks < 200;
    }

    @Override
    public void release(ServerPlayer player, ShinobiData data, int which, int ticks) {
        if (which == 1) {
            if (ticks < HomeBells.HANGS) {
                mends(player, data);
            } else {
                HomeBells.hang(player, home(player));
            }
            return;
        }
        LivingEntity prey = RinneArms.aimed(player, REACH);
        if (!data.tryConsumeChakra(data.getMaxChakra() * JUDGE_SHARE)) {
            Rinnegan.tell(player, "message.noirm.jutsu.no_chakra");
            return;
        }
        judge(player, prey, RinneArts.aim(player, REACH), Rinnegan.power(player), Rinnegan.grown(data.eyes().rinne(), RinnePath.NARAKA));
        RinneArts.spent(player, data, RinnePath.NARAKA, 0, JUDGE_REST, prey == null ? 1 : 2);
    }

    /** For anyone with these eyes, player or not: one bell, and with practice up to six. */
    static List<RinneBell> judge(LivingEntity caller, LivingEntity prey, Vec3 at, float power, float grown) {
        ServerLevel level = (ServerLevel) caller.level();
        RinneArts.pose(caller, "bow", 34);
        List<RinneBell> bells = new ArrayList<>();
        bells.add(RinneBell.judge(caller, prey, floor(level, at), power));
        int rings = RinneMastery.rings(grown), more = rings >= 5 ? 5 : rings >= 3 ? 2 : rings >= 1 ? 1 : 0;
        if (prey != null && more > 0) {
            level.getEntitiesOfClass(LivingEntity.class, new AABB(prey.position(), prey.position()).inflate(18), e -> e != prey && e != caller && e.isAlive()
                            && e.distanceTo(prey) > 3 && against(caller, e))
                    .stream().sorted(Comparator.comparingDouble(e -> e.distanceToSqr(prey))).limit(more).forEach(e -> bells.add(RinneBell.judge(caller, e, e.position(), power)));
        }
        return bells;
    }

    /** Is {@code body} in this fight on the other side? */
    static boolean against(LivingEntity caller, LivingEntity body) {
        return !Kin.with(caller, body) && !(body instanceof Player p && (p.isCreative() || p.isSpectator())) && (body instanceof net.minecraft.world.entity.monster.Enemy
                || body instanceof net.minecraft.world.entity.Mob mob && mob.getTarget() != null && Kin.with(caller, mob.getTarget()) || caller instanceof net.minecraft.world.entity.Mob me && me.getTarget() == body);
    }

    /** One over the caller, and one over each of the crew who stands too far off to be under it. */
    static List<RinneBell> mend(LivingEntity caller, float power) {
        ServerLevel level = (ServerLevel) caller.level();
        RinneArts.pose(caller, "mend", 90);
        List<RinneBell> bells = new ArrayList<>(List.of(RinneBell.mend(caller, caller, power)));
        for (LivingEntity body : level.getEntitiesOfClass(LivingEntity.class, new AABB(caller.position(), caller.position()).inflate(CREW),
                e -> e != caller && e.isAlive() && Kin.with(caller, e) && !(e instanceof Kin.Called))) {
            if (bells.size() < 12 && bells.stream().noneMatch(b -> b.position().distanceTo(body.position()) < b.size() * 0.8)) {
                bells.add(RinneBell.mend(caller, body, power));
            }
        }
        return bells;
    }

    /** The ground under {@code at}. */
    static Vec3 floor(ServerLevel level, Vec3 at) {
        for (int down = -1; down < 40; down++) {
            BlockPos p = BlockPos.containing(at.x, at.y - down, at.z);
            if (level.getBlockState(p).blocksMotion()) {
                return new Vec3(at.x, p.getY() + 1, at.z);
            }
        }
        return at;
    }

    /** What is struck through bronze is the bronze. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void through(LivingAttackEvent event) {
        LivingEntity body = event.getEntity();
        if (body.level().isClientSide || !(event.getSource().getEntity() instanceof LivingEntity by)) {
            return;
        }
        RinneBell bell = RinneBell.between(body, by);
        if (bell != null) {
            event.setCanceled(true);
            bell.struck(by, by.position(), event.getAmount());
        }
    }

    @SubscribeEvent
    public static void stoppedRinging(ServerStoppedEvent event) {
        RinneBell.forgetAll();
    }
}
