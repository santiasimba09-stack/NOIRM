package com.noirm.client.rinnegan;

import com.noirm.Noirm;
import com.noirm.client.PlayerSkins;
import com.noirm.client.anim.HumanoidAnimator;
import com.noirm.rinnegan.Kin;
import com.noirm.rinnegan.RinneArms;
import com.noirm.rinnegan.RinnePackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Where everybody's four other arms are, and what each is up to ({@link RinneArms}). Every hand is a weight on a spring that wants to be
 * somewhere; how stiff the spring is and what the hand finds interesting is that arm's character. Drawn by {@link ArmsLayer}.
 *
 * <p>Places are in pixels of the player model as it stands: x to the model's left, y down from the shoulders (the ground is 24), z back.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class ArmsView {
    /** Stiffness and damping of each hand's spring: eager, careful, heavy, curious. */
    private static final float[] STIFF = {0.30f, 0.20f, 0.10f, 0.19f}, DAMP = {0.60f, 0.62f, 0.74f, 0.62f};
    private static final Map<Integer, View> ALL = new HashMap<>();

    private ArmsView() {}

    /** One body's arms. */
    static final class View {
        boolean out;
        /** How far they have come out of the back, 0-1. */
        float open, openO;
        final int[] life = {20, 20, 20, 20};
        final ItemStack[] holds = {ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY};
        final Hand[] hands = {new Hand(), new Hand(), new Hand(), new Hand()};
        /** The plates of the two other faces open when the body is nearly beaten. */
        float face, faceO;
        /** All four point forward: how far (0-1), for how long, and how far the barrels have turned. */
        boolean aiming;
        float aim, aimO, spin, spinO;
        int aimed, land;
        float kick, kickO;
        float yaw;
        Vec3 was;
        BlockPos toy;
        int toyFor;
        boolean climbing;
    }

    static final class Hand {
        final Vector3f p = new Vector3f(0, 5, 3), o = new Vector3f(0, 5, 3), v = new Vector3f(), from = new Vector3f();
        RinneArms.Move act;
        int age, target;
        Vec3 at = Vec3.ZERO;
        /** 0 a fist, 1 an open hand (or a barrel's petals); how far the forearm has come apart. */
        float grip, gripO, split, splitO;
        int gone = -1;
        /** Ticks since it last did something. */
        int rest = 100;

        Vector3f now(float partial) {
            return new Vector3f(o).lerp(p, partial);
        }
    }

    static View of(int id) {
        return ALL.get(id);
    }

    // ---------------------------------------------------------------- what the server says

    public static void accept(RinnePackets.Arms arms) {
        View view = ALL.get(arms.body());
        if (view == null) {
            if (!arms.out()) {
                return;
            }
            ALL.put(arms.body(), view = new View());
        }
        view.out = arms.out();
        for (int i = 0; i < RinneArms.ARMS; i++) {
            view.life[i] = arms.life()[i];
            view.holds[i] = arms.holds().get(i);
            if (view.life[i] > 0) {
                view.hands[i].gone = -1;
            }
        }
        if (arms.out()) {
            RinneArms.CLIENT_OUT.add(arms.body());
        } else {
            RinneArms.CLIENT_OUT.remove(arms.body());
            view.aiming = false;
        }
    }

    public static void move(RinnePackets.ArmMove move) {
        Minecraft mc = Minecraft.getInstance();
        View view = ALL.get(move.body());
        Entity body = mc.level == null ? null : mc.level.getEntity(move.body());
        RinneArms.Move what = RinneArms.Move.values()[move.what()];
        CannonView.move(move, what, body);
        if (view == null) {
            return;
        }
        switch (what) {
            case STRIKE, CATCH -> {
                Hand hand = view.hands[move.arm()];
                hand.act = what;
                hand.age = 0;
                hand.at = move.at();
                hand.target = move.target();
                hand.from.set(hand.p);
            }
            case BREAK -> {
                view.hands[move.arm()].gone = 0;
                if (body != null) {
                    Vec3 at = world(body, view.hands[move.arm()].p);
                    for (int i = 0; i < 26; i++) {
                        Vec3 v = new Vec3(mc.level.random.nextGaussian(), mc.level.random.nextGaussian() + 0.6, mc.level.random.nextGaussian()).scale(0.16);
                        mc.level.addParticle(i % 3 == 0 ? ParticleTypes.ELECTRIC_SPARK : i % 3 == 1 ? ParticleTypes.LAVA : new BlockParticleOption(ParticleTypes.BLOCK, Blocks.IRON_BLOCK.defaultBlockState()),
                                at.x, at.y, at.z, v.x, v.y, v.z);
                    }
                }
            }
            case AIM -> {
                view.aiming = true;
                view.aimed = 0;
            }
            case REST -> view.aiming = false;
            case VOLLEY, SHOT -> {
                view.aiming = false;
                view.kick = what == RinneArms.Move.SHOT ? 1f : 0.45f;
                for (Hand hand : view.hands) {
                    hand.split = 1f;
                }
            }
            case BEAM -> view.kick = 0.6f;
            case LAND -> view.land = 7;
        }
    }

    // ---------------------------------------------------------------- between the world and the model

    /** Pixels of the model to a block. */
    private static float scale(Entity body) {
        return 0.9375f * (body instanceof AbstractClientPlayer player ? PlayerSkins.renderHeight(player) : 1f);
    }

    static Vector3f direction(Vec3 d, float yaw) {
        float a = yaw * Mth.DEG_TO_RAD, sin = Mth.sin(a), cos = Mth.cos(a);
        // the body looks along (-sin, cos); its right hand is along (-cos, -sin)
        float ahead = (float) (-d.x * sin + d.z * cos), right = (float) (-d.x * cos - d.z * sin);
        return new Vector3f(-right, (float) -d.y, -ahead);
    }

    /** A place in the world, as the model sees it. */
    static Vector3f model(Entity body, Vec3 at) {
        float s = 16f / scale(body);
        Vector3f v = direction(at.subtract(body.position()), yaw(body)).mul(s);
        return v.add(0, 24.02f, 0);
    }

    static Vec3 world(Entity body, Vector3f p) {
        float s = scale(body) / 16f, a = yaw(body) * Mth.DEG_TO_RAD, sin = Mth.sin(a), cos = Mth.cos(a);
        float right = -p.x * s, ahead = -p.z * s, up = (24.02f - p.y) * s;
        return body.position().add(-sin * ahead - cos * right, up, cos * ahead - sin * right);
    }

    private static float yaw(Entity body) {
        return body instanceof LivingEntity living ? living.yBodyRot : body.getYRot();
    }

    // ---------------------------------------------------------------- once a tick

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || ALL.isEmpty() || mc.isPaused()) {
            return;
        }
        if (mc.level == null) {
            ALL.clear();
            RinneArms.CLIENT_OUT.clear();
            return;
        }
        for (Iterator<Map.Entry<Integer, View>> it = ALL.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, View> one = it.next();
            View view = one.getValue();
            if (!(mc.level.getEntity(one.getKey()) instanceof LivingEntity body) || !body.isAlive()) {
                it.remove();
                RinneArms.CLIENT_OUT.remove(one.getKey());
                continue;
            }
            step(mc, body, view);
            if (!view.out && view.open <= 0f) {
                it.remove();
            }
        }
        climb(mc);
    }

    private static void step(Minecraft mc, LivingEntity body, View view) {
        view.openO = view.open;
        view.open = Mth.clamp(view.open + (view.out ? 0.06f : -0.085f), 0f, 1f);
        view.faceO = view.face;
        view.face = Mth.clamp(view.face + (body.getHealth() < body.getMaxHealth() / 3f ? 0.12f : -0.04f), 0f, 1f);
        view.aimO = view.aim;
        view.aim = Mth.clamp(view.aim + (view.aiming ? 0.22f : -0.12f), 0f, 1f);
        view.aimed = view.aiming ? view.aimed + (body == mc.player && ClientRinne.rings(com.noirm.rinnegan.RinnePath.ASURA) >= 4 ? 2 : 1) : 0;
        view.spinO = view.spin;
        view.spin += view.aim * (0.10f + 0.9f * Math.min(1f, view.aimed / (float) RinneArms.FULL));
        view.kickO = view.kick;
        view.kick *= 0.72f;
        view.land = Math.max(0, view.land - 1);
        float yaw = yaw(body), turned = Mth.wrapDegrees(yaw - view.yaw);
        Vector3f went = view.was == null ? new Vector3f() : direction(body.position().subtract(view.was), yaw).mul(16f);
        view.yaw = yaw;
        view.was = body.position();
        toy(mc, body, view);
        view.climbing = RinneArms.climbs(body);
        for (int i = 0; i < RinneArms.ARMS; i++) {
            Hand hand = view.hands[i];
            hand.o.set(hand.p);
            hand.gripO = hand.grip;
            hand.splitO = hand.split;
            if (hand.gone >= 0) {
                hand.gone++;
            }
            hand.rest = hand.act != null ? 0 : hand.rest + 1;
            if (hand.act != null && acts(mc, body, view, hand, i)) {
                continue;
            }
            Vector3f want = wants(mc, body, view, hand, i);
            // what the body did under it: the hand stays behind for a moment
            if (went.length() < 24) {
                hand.p.sub(new Vector3f(went).mul(0.30f));
            }
            hand.p.rotateY(-turned * Mth.DEG_TO_RAD * 0.35f);
            float stiff = view.aiming ? 0.5f : STIFF[i], damp = view.aiming ? 0.5f : DAMP[i];
            hand.v.mul(damp).add(new Vector3f(want).sub(hand.p).mul(stiff));
            hand.p.add(hand.v);
            hand.split = Mth.clamp(hand.split + (view.aiming ? 0.16f : -0.10f), 0f, 1f);
        }
    }

    /** A blow or a catch goes straight there. True while it does. */
    private static boolean acts(Minecraft mc, LivingEntity body, View view, Hand hand, int arm) {
        Entity target = mc.level.getEntity(hand.target);
        Vec3 at = hand.act == RinneArms.Move.STRIKE && target != null ? target.getBoundingBox().getCenter().add(0, (arm < 2 ? 0.25 : -0.15), 0) : hand.at;
        Vector3f goal = model(body, at);
        hand.age++;
        if (hand.act == RinneArms.Move.STRIKE) {
            Vector3f to = new Vector3f(goal).sub(0, 3, 0);
            if (to.length() > 5) {
                goal.sub(to.normalize(4f)); // knuckles on the skin, not in the ribs
            }
            float t = Math.min(1f, hand.age / 3f);
            Vector3f back = new Vector3f(hand.from).add(0, 0, 5f * Mth.sin(t * Mth.PI) * (1 - t));
            hand.p.set(back.lerp(goal, t * t * t));
            hand.split = Math.min(1f, hand.split + 0.4f);
            hand.grip = Math.max(0f, hand.grip - 0.5f);
        } else {
            hand.p.set(new Vector3f(hand.from).lerp(goal, Math.min(1f, hand.age / 1.5f)));
            hand.grip = hand.age < 2 ? 1f : Math.max(0.25f, hand.grip - 0.3f);
        }
        if (hand.age >= (hand.act == RinneArms.Move.STRIKE ? 5 : 9)) {
            hand.v.set(new Vector3f(hand.from).sub(hand.p).mul(0.16f));
            hand.act = null;
        }
        return true;
    }

    /** Where a hand would like to be, left to itself. */
    private static Vector3f wants(Minecraft mc, LivingEntity body, View view, Hand hand, int arm) {
        float side = arm == RinneArms.EAGER || arm == RinneArms.HEAVY ? -1 : 1, age = body.tickCount + arm * 31f;
        float speed = Math.min(1f, body.walkAnimation.speed());
        hand.grip = Mth.clamp(hand.grip + (view.aiming ? 0.2f : -0.12f), 0f, 1f);
        if (!view.out) {
            return new Vector3f(side * 1.5f, 5f + (arm < 2 ? -2 : 2), 3f);
        }
        if (view.aiming) {
            Vector3f look = direction(body.getLookAngle(), yaw(body));
            Vector3f right = new Vector3f(look).cross(0, 1, 0).normalize(), up = new Vector3f(right).cross(look);
            float shake = 0.25f * Math.min(1f, view.aimed / 60f);
            float x = side * 7.4f + shake * Mth.sin(age * 2.7f + arm), y = (arm < 2 ? 5.0f : -4.4f) + shake * Mth.cos(age * 3.3f + arm * 2);
            return new Vector3f(0, -4f, 0).add(look.mul(13f - 6f * view.kick)).add(right.mul(-x)).add(up.mul(-y));
        }
        if (view.land > 0) {
            return new Vector3f(side * (arm < 2 ? 13 : 9), 22.5f, arm < 2 ? -9 : 7);
        }
        if (view.climbing) { // hand over hand up the wall
            float phase = age * 0.42f + (arm < 2 ? 0 : 1.6f) + (side > 0 ? Mth.PI : 0);
            return new Vector3f(side * 9f, (arm < 2 ? -9f : 3f) + 6f * Mth.sin(phase), -6.5f - 2f * Math.max(0, Mth.cos(phase)));
        }
        float breath = 0.6f * Mth.sin(age * 0.07f);
        boolean fights = body instanceof Player player && HumanoidAnimator.hasRecentAction(player);
        switch (arm) {
            case RinneArms.EAGER -> { // never quite still: it opens, closes, leans forward
                float itch = Mth.sin(age * 0.31f) * Math.max(0, Mth.sin(age * 0.037f));
                hand.grip = Mth.clamp(hand.grip + (itch > 0.5f ? 0.25f : 0f), 0f, 1f);
                return fights ? new Vector3f(-9.5f, -3f + itch, -9f) : new Vector3f(-13f + itch, -5.5f + breath + 1.6f * itch, -3f - 2f * itch + 3f * speed);
            }
            case RinneArms.CAREFUL -> { // it looks behind you
                LivingEntity foe = behind(mc, body);
                if (foe != null) {
                    Vector3f to = model(body, foe.getEyePosition()).sub(4, 2, 2);
                    hand.grip = Math.min(1f, hand.grip + 0.3f);
                    return to.normalize(14f).add(4, 1, 2);
                }
                float turn = Mth.sin(age * 0.023f);
                return fights ? new Vector3f(11f, -5f, 2f) : new Vector3f(13f, -4.5f + breath, 2f + 4f * turn);
            }
            case RinneArms.HEAVY -> { // it hangs, and its knuckles are on the ground when you walk
                return fights ? new Vector3f(-10.5f, 8f, -7f) : new Vector3f(-11f - speed, Mth.lerp(speed, 18.5f, 22.4f) + breath + 0.8f * Math.abs(Mth.sin(age * 0.9f)) * speed, 3f + 7f * speed);
            }
            default -> { // whatever is there wants to be touched
                if (view.toy != null) {
                    Vector3f to = model(body, Vec3.atCenterOf(view.toy));
                    float tap = Math.max(0, Mth.sin(age * 0.8f)) * 2.4f;
                    Vector3f from = new Vector3f(3, 7, 2), way = new Vector3f(to).sub(from);
                    float far = way.length();
                    hand.grip = Math.min(0.55f, hand.grip + 0.25f);
                    return from.add(way.normalize(Math.min(far - 8.5f + tap, 15f)));
                }
                return fights ? new Vector3f(10f, 7f, -7.5f) : new Vector3f(12f, 11.5f - breath, -1.5f + 2f * Mth.sin(age * 0.05f) + 3f * speed);
            }
        }
    }

    private static LivingEntity behind(Minecraft mc, LivingEntity body) {
        Vec3 ahead = Vec3.directionFromRotation(0, body.getYHeadRot());
        LivingEntity best = null;
        double least = 64;
        for (LivingEntity other : mc.level.getEntitiesOfClass(LivingEntity.class, body.getBoundingBox().inflate(8), o -> o != body && o.isAlive() && !o.isInvisible() && !Kin.with(body, o))) {
            if (other.position().subtract(body.position()).dot(ahead) < 0 && other.distanceToSqr(body) < least) {
                least = other.distanceToSqr(body);
                best = other;
            }
        }
        return best;
    }

    /** Every few seconds the curious one finds something: a chest a little way off, or the wall beside it. */
    private static void toy(Minecraft mc, LivingEntity body, View view) {
        if (view.toy != null && (--view.toyFor <= 0 || Vec3.atCenterOf(view.toy).distanceTo(body.position()) > 5 || view.aiming)) {
            view.toy = null;
            return;
        }
        if (view.toy != null || !view.out || body.tickCount % 50 != 0 || mc.level.random.nextInt(3) != 0) {
            return;
        }
        for (BlockPos pos : BlockPos.betweenClosed(body.blockPosition().offset(-3, -1, -3), body.blockPosition().offset(3, 2, 3))) {
            if (mc.level.getBlockEntity(pos) != null && model(body, Vec3.atCenterOf(pos)).x > 0) {
                view.toy = pos.immutable();
                view.toyFor = 70;
                return;
            }
        }
        Vec3 from = world(body, new Vector3f(5, 6, 0)), to = world(body, new Vector3f(24, 8, -5));
        var hit = mc.level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, body));
        if (hit.getType() == HitResult.Type.BLOCK) {
            view.toy = hit.getBlockPos();
            view.toyFor = 45;
        }
    }

    /** Four hands are quicker than a ladder. */
    private static void climb(Minecraft mc) {
        Player player = mc.player;
        if (player == null || !RinneArms.out(player) || !RinneArms.climbs(player) || player.isShiftKeyDown() || mc.player.input.forwardImpulse <= 0) {
            return;
        }
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(motion.x, Math.max(motion.y, 0.33), motion.z);
    }
}
