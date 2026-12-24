package com.noirm.client.rinnegan;

import com.mojang.blaze3d.vertex.VertexBuffer;
import com.noirm.Noirm;
import com.noirm.client.giant.GiantMesh;
import com.noirm.client.giant.GiantPass;
import com.noirm.client.giant.Rig;
import com.noirm.rinnegan.RinneBreath;
import com.noirm.rinnegan.RinneHusk;
import com.noirm.rinnegan.RinnePath;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws Utsuro, the Hollow ({@link RinneHusk}), and what it breathes out. It climbs out of the ground on its two hands (arms and legs
 * reach for where they stand, whatever the body does), folds itself to sit, and once its caller knows the Outer path it stands up and
 * walks: each foot is planted while the body passes over it. Its head finds whoever it is after, the lids go up one by one, and its
 * chains hang, or hold.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class HuskView {
    private static final float P = RinneHusk.PIXEL;
    /** How far under the ground it starts, in the model's pixels: all of it, folded. */
    private static final float DEEP = 396;
    private static final Vector3f[] SHOULDER = pair(60, 268, 0), ELBOW = pair(83, 188, 9), WRIST = pair(78, 106, -10), IRON = pair(79, 113, -8),
            HIP = pair(23, 164, 4), KNEE = pair(31, 90, -10), ANKLE = pair(30, 15, 6);
    /** Where hands and feet are while it sits: before it on the land, its knees up beside its chest. */
    private static final Vector3f[] PALM = pair(82, 15, -92), SOLE = pair(47, 14, -66);
    private static final String[] SIDE = {"r", "l"};

    /** One of them from picture to picture. */
    private static final class Seen {
        final GiantMesh mesh;
        final Rig rig;
        final float[] lids = new float[RinneHusk.EYES];
        float yaw, pitch, lean, turn, last, face = Float.NaN, going;

        Seen(GiantMesh mesh) {
            this.mesh = mesh;
            rig = new Rig(mesh);
        }
    }

    private HuskView() {}

    private static Vector3f[] pair(float x, float y, float z) {
        return new Vector3f[] {new Vector3f(x, y, z), new Vector3f(-x, y, z)};
    }

    @SubscribeEvent
    public static void husksInWorld(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        GiantMesh mesh = GiantMesh.husk();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || mc.level == null || mesh == null || !GiantPass.ready()) {
            return;
        }
        List<GiantPass.Figure> wood = new ArrayList<>(), wind = new ArrayList<>();
        float partial = event.getPartialTick();
        Vec3 eye = event.getCamera().getPosition();
        Matrix4f view = event.getPoseStack().last().pose();
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity instanceof RinneHusk husk) {
                Vec3 at = husk.getPosition(partial);
                if (event.getFrustum().isVisible(new AABB(at.x - 34, at.y - 2, at.z - 34, at.x + 34, at.y + 62, at.z + 34)) || husk.holds() >= 0) {
                    wood.add(husk(mesh, husk, view, eye, partial));
                }
            } else if (entity instanceof RinneBreath breath && breath.way.size() > 1) {
                wind.add(breath(mesh, breath, view, eye, partial));
            }
        }
        float seconds = (mc.level.getGameTime() % 72000 + partial) / 20f;
        GiantPass.draw(wood, event.getProjectionMatrix(), seconds);
        GiantPass.draw(wind, event.getProjectionMatrix(), seconds);
    }

    /** How light it is there, 0-1, whatever the moon says. */
    private static float day(Vec3 at) {
        Minecraft mc = Minecraft.getInstance();
        BlockPos p = BlockPos.containing(at);
        float sky = mc.level.getBrightness(LightLayer.SKY, p) / 15f * Mth.clamp((mc.level.getSkyDarken(1f) - 0.2f) / 0.8f, 0f, 1f);
        return Math.max(sky, mc.level.getBrightness(LightLayer.BLOCK, p) / 15f * 0.8f);
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static float ease(float from, float to, float t) {
        return smooth((t - from) / (to - from));
    }

    // ---------------------------------------------------------------- the husk

    private static GiantPass.Figure husk(GiantMesh mesh, RinneHusk husk, Matrix4f view, Vec3 eye, float partial) {
        Seen s = husk.seen instanceof Seen one && one.mesh == mesh ? one : new Seen(mesh);
        husk.seen = s;
        float time = husk.level().getGameTime() % 72000 + partial, age = husk.age(partial), gone = husk.leaving(partial), into = husk.into(partial);
        float dt = s.last == 0 ? 1 : Mth.clamp(time - s.last, 0, 5);
        s.last = time;
        int act = husk.act();
        boolean wakes = age > RinneHusk.WAKES;

        Vec3 stands = husk.getPosition(partial);
        s.face = Float.isNaN(s.face) ? husk.face() : Mth.rotLerp(1 - (float) Math.pow(0.72, dt), s.face, husk.face());
        float up = husk.up(partial);
        s.going += ((husk.goes() ? 1 : 0) - s.going) * (1 - (float) Math.pow(0.90, dt));
        float step = husk.walked(partial);

        // out of the ground in two heaves, back into it all at once
        float low = -RinneHusk.FOLDS * (1 - up) - 12 * up; // where the body's root is, over the ground
        low -= (DEEP - RinneHusk.FOLDS) * (1 - 0.42f * ease(RinneHusk.OTHER + 6, RinneHusk.OTHER + 32, age) - 0.58f * ease(RinneHusk.OTHER + 34, RinneHusk.HEAD, age));
        if (gone >= 0) {
            low = Mth.lerp((float) Math.pow(Mth.clamp((gone - 8) / (RinneHusk.SINKS - 14f), 0, 1), 1.7), low, -DEEP - 40);
        }
        float heaves = age < RinneHusk.HEAD ? 0.5f - 0.5f * Mth.cos(Mth.clamp((age - RinneHusk.OTHER) / (RinneHusk.HEAD - RinneHusk.OTHER), 0, 1) * Mth.TWO_PI * 2) : 0;
        float buried = 1 - ease(RinneHusk.OTHER + 20, RinneHusk.HEAD, age), pushes = 4 * up * (1 - up);

        // whom it looks at
        Vec3 face = Vec3.directionFromRotation(0, s.face), head = husk.at(0, 318 + low, 46);
        Entity prey = husk.looksAt() < 0 ? null : husk.level().getEntity(husk.looksAt());
        float yaw = 0, pitch = 0, k = 1 - (float) Math.pow(act == RinneHusk.STILL ? 0.93 : 0.86, dt);
        if (wakes && gone < 0) {
            if (prey != null) {
                Vec3 off = prey.getPosition(partial).add(0, prey.getBbHeight() * 0.6, 0).subtract(head);
                double ahead = off.dot(face), right = off.dot(face.yRot(-Mth.HALF_PI));
                yaw = (float) Mth.clamp(Math.atan2(right, ahead), -1.15, 1.15);
                pitch = (float) Mth.clamp(Math.atan2(off.y, Math.sqrt(ahead * ahead + right * right)), -0.85, 0.5);
            } else {
                yaw = 0.34f * Mth.sin(time * 0.013f) + 0.10f * Mth.sin(time * 0.047f);
                pitch = -0.10f - 0.42f * up + 0.06f * Mth.sin(time * 0.021f);
            }
        } else if (age < RinneHusk.HEAD + 4) {
            pitch = -0.95f + 1.05f * ease(RinneHusk.HEAD - 34, RinneHusk.HEAD, age); // bowed until it is out; then it looks at the horizon
        }
        s.yaw += (yaw - s.yaw) * k;
        s.pitch += (pitch - s.pitch) * (age < RinneHusk.WAKES ? 1 : k);

        // the blow of a palm
        int striking = act == RinneHusk.SLAMS_RIGHT ? 0 : act == RinneHusk.SLAMS_LEFT ? 1 : -1;
        float lean = 0, turn = 0;
        Vector3f spot = null;
        if (striking >= 0) {
            Vec3 off = husk.spot().subtract(stands);
            spot = new Vector3f((float) off.dot(face.yRot(-Mth.HALF_PI)) / P, (float) off.y / P, (float) -off.dot(face) / P);
            float reach = Mth.clamp((-spot.z - 92) / 100f, 0, 1), blow = strike(into);
            lean = (0.14f + 0.42f * reach + 0.34f * up) * Math.max(0, blow) - 0.12f * Math.max(0, -blow);
            low -= 84 * up * Math.max(0, blow);
            turn = (striking == 0 ? 1 : -1) * 0.14f * blow;
        } else if (act == RinneHusk.BREATHES) {
            lean = -0.09f * ease(0, RinneHusk.OUT - 3, into) + 0.24f * ease(RinneHusk.OUT - 3, RinneHusk.OUT + 3, into) * (1 - ease(30, 52, into));
        } else if (act == RinneHusk.LETS_GO) {
            lean = -0.16f * ease(0, 26, into) + 0.30f * ease(26, 32, into) * (1 - ease(70, 110, into));
        } else if (act == RinneHusk.CHAINS) {
            lean = -0.10f * ease(8, 14, into) * (1 - ease(22, 36, into));
        }
        s.lean += (lean - s.lean) * (1 - (float) Math.pow(0.35, dt));
        s.turn += (turn - s.turn) * (1 - (float) Math.pow(0.35, dt));

        // each foot: planted while the body passes over it, then lifted and carried on
        float[] carried = new float[2], lifted = new float[2];
        for (int side = 0; side < 2; side++) {
            float c = Mth.frac(step / 2 + side * 0.5f), swing = RinneHusk.SWING, far = RinneHusk.STRIDE / P * (1 - swing) * s.going;
            float t = c < swing ? smooth(c / swing) : 1 - (c - swing) / (1 - swing);
            carried[side] = (t * 2 - 1) * far;
            lifted[side] = c < swing ? Mth.sin(c / swing * Mth.PI) * s.going : 0;
        }
        float beat = step * Mth.PI, sway = Mth.sin(beat) * s.going;
        low -= s.going * (10 + 7 * Mth.cos(beat * 2));

        Rig rig = s.rig;
        rig.rest();
        int root = rig.bone("root"), hips = rig.bone("hips"), trunk = rig.bone("trunk");
        rig.move(root, sway * 7 / 16f, low / 16f, 0);
        rig.turn(hips, 0, -0.10f * (carried[0] - carried[1]) / 60f, -0.045f * sway);
        float breathes = Mth.sin(time * 0.045f);
        rig.turn(trunk, -s.lean - 0.52f * buried - 0.05f * heaves - 0.24f * (1 - up) - 0.46f * pushes - 0.10f * s.going + 0.012f * breathes, -s.turn + 0.20f * (carried[0] - carried[1]) / 60f,
                0.006f * Mth.sin(time * 0.031f) + 0.05f * sway);
        rig.turn(rig.bone("neck"), s.pitch * 0.35f + 0.10f * (1 - up) + 0.2f * pushes, -s.yaw * 0.4f, 0);
        rig.turn(rig.bone("head"), s.pitch * 0.65f + s.lean * 0.6f + 0.14f * (1 - up) + 0.2f * pushes + 0.03f * Mth.cos(beat * 2) * s.going, -s.yaw * 0.6f, 0.05f * Mth.sin(time * 0.017f) + 0.10f * s.yaw);
        float opens = act == RinneHusk.BREATHES ? ease(3, RinneHusk.OUT - 2, into) * (1 - ease(30, 46, into)) : act == RinneHusk.LETS_GO ? ease(14, 30, into) * (1 - ease(70, 100, into)) : 0;
        rig.turn(rig.bone("jaw"), -0.03f - 0.02f * breathes - 0.88f * opens, 0, 0);
        float runs = act == RinneHusk.LETS_GO ? 5 : opens * 2.5f + 1;
        for (int i = 0; i < 3; i++) { // the wheel in the hollow: every ring its own way
            rig.turn(rig.bone("wheel_" + i), 0, 0, (i % 2 == 0 ? 1 : -1) * (time * (0.020f - 0.004f * i) + (runs - 1) * 0.05f * Mth.sin(time * 0.09f + i)));
        }
        int open = husk.open();
        for (int i = 0; i < RinneHusk.EYES; i++) {
            float want = i < open ? 1 : 0;
            s.lids[i] += (want - s.lids[i]) * (1 - (float) Math.pow(i == 0 ? 0.90 : 0.82, dt));
            float blink = i > 0 && Mth.sin(time * 0.05f + i * 1.9f) > 0.992f ? 0.15f : 1, wide = s.lids[i] * blink;
            rig.turn(rig.bone("lid_" + i + "_up"), 1.12f * wide, 0, 0);
            rig.turn(rig.bone("lid_" + i + "_low"), -0.95f * wide, 0, 0);
            if (act == RinneHusk.STILL && i > 0) { // each looks at something else, until there is somebody to look at
                rig.turn(rig.bone("eye_" + i), 0.22f * Mth.sin(time * 0.02f + i * 2.3f), 0.30f * Mth.sin(time * 0.014f + i * 1.7f), 0);
            }
        }

        Vec3 off = stands.subtract(eye);
        Matrix4f place = new Matrix4f(view).translate((float) off.x, (float) off.y, (float) off.z).rotateY((180f - s.face) * Mth.DEG_TO_RAD).scale(RinneHusk.SCALE);
        rig.settle(place);
        Matrix4f fromTrunk = new Matrix4f(rig.place(trunk)).invert().mul(place), fromHips = new Matrix4f(rig.place(hips)).invert().mul(place); // from where the ground is to how each lies at rest
        Matrix4f hangs = new Matrix4f(fromTrunk).invert();
        for (int side = 0; side < 2; side++) {
            Vector3f free = hangs.transformPosition(new Vector3f(WRIST[side]).div(16)).mul(16); // an arm that only hangs
            free.add((side == 0 ? 4 : -4), 9 + 3 * Mth.sin(time * 0.04f + side), -carried[1 - side] * 0.55f + 3 * Mth.sin(time * 0.033f + side * 2));
            float lets = ease(0.42f + 0.10f * side, 0.86f + 0.08f * side, up);
            Vector3f to = hand(side, age, gone, striking == side ? into : -1, spot, lets > 0 ? free : null, lets);
            boolean blow = striking == side && into < RinneHusk.LANDS + 32;
            arm(rig, side, fromTrunk, to, blow ? 1 : 1 - lets);
            leg(rig, side, fromHips, foot(side, age, low, up, carried[side], lifted[side]), lifted[side], carried[side]);
        }
        rig.settle(place);

        GiantPass.Figure f = new GiantPass.Figure();
        f.wood = true;
        f.color = RinnePath.OUTER.color();
        f.size = RinneHusk.SCALE;
        f.wide = 34;
        f.tall = 46 + 16 * up;
        f.flames = 0;
        f.cracks = husk.hurtShare() < 0.05f ? 0 : husk.hurtShare();
        f.fall = gone < 0 ? 0 : 0.85f * ease(30, RinneHusk.SINKS, gone);
        f.day = day(stands.add(face.scale(16)).add(0, 14 + 12 * up, 0));
        view.transformPosition((float) off.x, (float) off.y, (float) off.z, f.feet);
        view.transformDirection(0, 1, 0, f.up);
        for (int bone = 0; bone < mesh.names.length; bone++) {
            VertexBuffer part = mesh.part(1, bone);
            if (part != null) {
                f.add(part, rig.place(bone), 1f);
            }
        }
        chains(f, mesh, rig, husk, view, eye, time, partial, gone);
        return f;
    }

    /** -1..1 of a palm's blow: drawn back, then down. */
    private static float strike(float into) {
        float hit = RinneHusk.LANDS;
        return into < hit - 5 ? -smooth(into / (hit - 6f)) : into < hit ? Mth.lerp((into - hit + 5) / 5f, -1f, 1f) : 1 - ease(hit + 10, hit + 30, into);
    }

    /** Where a wrist is, in the model's pixels over the ground; null: under it, with the rest. {@code free}: where it would only hang, and how much it does. */
    private static Vector3f hand(int side, float age, float gone, float into, Vector3f spot, Vector3f free, float lets) {
        Vector3f rest = new Vector3f(PALM[side]);
        float begins = side == 0 ? RinneHusk.HAND : RinneHusk.OTHER;
        if (gone >= 0) { // the hands are the last of it to go: they hold on to the land, and slip
            float t = ease(RinneHusk.SINKS * 0.55f, RinneHusk.SINKS, gone);
            if (free != null) {
                rest = new Vector3f(free).lerp(rest, ease(8, 30, gone));
            }
            return rest.add(0, -110 * t, 26 * t);
        }
        if (age < begins - 8) {
            return null;
        }
        if (age < begins + 12) { // up out of the earth, over, and down
            float up = ease(begins - 8, begins + 4, age), down = Mth.clamp((age - begins - 5) / 7f, 0, 1);
            down *= down;
            return new Vector3f(rest.x * (0.80f + 0.20f * up), Mth.lerp(down, Mth.lerp(up, -70, 104), rest.y), Mth.lerp(down, Mth.lerp(up, -30, -46), rest.z));
        }
        if (free != null) { // off the ground, over the knees, and it hangs
            rest.lerp(free, lets).add(0, 14 * Mth.sin(lets * Mth.PI), -10 * Mth.sin(lets * Mth.PI));
        }
        if (into >= 0 && spot != null) {
            float up = smooth(into / (RinneHusk.LANDS - 6f)), down = Mth.clamp((into - RinneHusk.LANDS + 5) / 5f, 0, 1), back = ease(RinneHusk.LANDS + 12, RinneHusk.LANDS + 32, into);
            Vector3f high = new Vector3f(Mth.lerp(0.5f, rest.x, spot.x) * 1.15f, 214 + rest.y * 0.9f, -58), to = new Vector3f(spot.x, spot.y + 13, spot.z + 40);
            Vector3f at = new Vector3f(rest).lerp(high, up).lerp(to, down * down);
            return at.lerp(rest, back).add(0, 26 * Mth.sin(back * Mth.PI), 0);
        }
        return rest;
    }

    /** Where an ankle is. While the body is in the ground the legs hang under it; then one foot after the other comes up and out. */
    private static Vector3f foot(int side, float age, float low, float up, float carried, float lifted) {
        Vector3f under = new Vector3f(ANKLE[side]).add(0, low + 8, 10), sits = new Vector3f(SOLE[side]), stands = new Vector3f(ANKLE[side]);
        float begins = RinneHusk.HEAD - 40 + 16 * side, out = ease(begins, begins + 30, age);
        Vector3f at = under.lerp(sits, out).add(0, 70 * Mth.sin(out * Mth.PI), 0);
        float first = ease(0.10f + 0.18f * side, 0.38f + 0.18f * side, up); // to stand it draws its feet in, one, then the other
        at.lerp(stands, first).add(0, 16 * Mth.sin(first * Mth.PI), 0);
        return at.add((side == 0 ? 3 : -3) * up, 34 * lifted, -carried);
    }

    /** Two bones so that their end is at {@code to} (over the ground); {@code pole}: where the joint between them points. Returns how the lower one lies in the end. */
    private static Quaternionf reach(Rig rig, String upperName, String lowerName, Vector3f from, Vector3f joint, Vector3f end, Vector3f want, Vector3f pole) {
        Vector3f upper = new Vector3f(joint).sub(from), lower = new Vector3f(end).sub(joint), way = new Vector3f(want).sub(from);
        float a = upper.length(), b = lower.length(), d = Mth.clamp(way.length(), Math.abs(a - b) + 4, a + b - 0.6f);
        way.normalize();
        float along = (a * a - b * b + d * d) / (2 * d), high = Mth.sqrt(Math.max(0, a * a - along * along));
        pole.sub(new Vector3f(way).mul(pole.dot(way))).normalize();
        Vector3f middle = new Vector3f(way).mul(along).add(new Vector3f(pole).mul(high)), far = new Vector3f(way).mul(d);
        Quaternionf first = new Quaternionf().rotationTo(upper, middle);
        Quaternionf both = new Quaternionf().rotationTo(first.transform(new Vector3f(lower)), new Vector3f(far).sub(middle)).mul(first);
        rig.aim(rig.bone(upperName), first);
        rig.aim(rig.bone(lowerName), new Quaternionf(first).conjugate().mul(both));
        return both;
    }

    /** The elbow out and back; the hand flat on the land ({@code flat} 1), or hanging as the arm does (0). */
    private static void arm(Rig rig, int side, Matrix4f out, Vector3f to, float flat) {
        if (to == null) {
            to = new Vector3f(PALM[side]).add(0, -DEEP, 40);
        }
        Vector3f want = out.transformPosition(new Vector3f(to).div(16)).mul(16);
        Quaternionf both = reach(rig, "arm_" + SIDE[side], "fore_" + SIDE[side], SHOULDER[side], ELBOW[side], WRIST[side], want, new Vector3f(side == 0 ? 1 : -1, 0.15f, 0.75f));
        float up = Mth.clamp((to.y - PALM[side].y) / 90f, 0, 1);
        Quaternionf lies = out.getNormalizedRotation(new Quaternionf()).rotateY((side == 0 ? -1 : 1) * 0.12f).rotateX(Mth.HALF_PI - 0.75f * up); // as the ground lies; hanging from the wrist while it is up
        Quaternionf hand = new Quaternionf(both).slerp(lies, flat);
        rig.aim(rig.bone("hand_" + SIDE[side]), new Quaternionf(both).conjugate().mul(hand));
        float curl = Mth.lerp(flat, 0.26f, 0.10f + 0.30f * up);
        for (int f = 0; f < 4; f++) {
            rig.turn(rig.bone("finger_" + SIDE[side] + f), -curl * (1 + 0.12f * f) + 0.16f * flat * (1 - up), 0, (side == 0 ? 1 : -1) * (f - 1.5f) * 0.09f * flat);
            rig.turn(rig.bone("tip_" + SIDE[side] + f), -curl * 1.3f - 0.14f * flat * (1 - up), 0, 0);
        }
    }

    /** The knee forward and out, up beside the chest when it sits; the foot lies on the land, and its heel leaves first. */
    private static void leg(Rig rig, int side, Matrix4f out, Vector3f to, float lifted, float carried) {
        Vector3f want = out.transformPosition(new Vector3f(to).div(16)).mul(16);
        Quaternionf both = reach(rig, "leg_" + SIDE[side], "shin_" + SIDE[side], HIP[side], KNEE[side], ANKLE[side], want, new Vector3f(side == 0 ? 0.30f : -0.30f, 0.55f, -1));
        Quaternionf lies = out.getNormalizedRotation(new Quaternionf()).rotateY((side == 0 ? -1 : 1) * 0.14f).rotateX(-0.50f * lifted * Mth.clamp(0.4f - carried / 50f, 0, 1));
        rig.aim(rig.bone("foot_" + SIDE[side]), new Quaternionf(both).conjugate().mul(lies));
    }

    // ---------------------------------------------------------------- its chains

    private static void chains(GiantPass.Figure f, GiantMesh mesh, Rig rig, RinneHusk husk, Matrix4f view, Vec3 eye, float time, float partial, float gone) {
        VertexBuffer link = mesh.part(2, mesh.bone("link"));
        if (link == null) {
            return;
        }
        Matrix4f back = new Matrix4f(view).invert();
        Entity held = husk.holds() < 0 || gone >= 0 ? null : husk.level().getEntity(husk.holds());
        if (held != null) { // as far as the chains go, it is seen
            f.wide = Math.max(f.wide, held.distanceTo(husk) + held.getBbWidth() + 6);
        }
        float bites = held == null ? 0 : Mth.clamp((husk.holdsFor(partial) - 2) / (RinneHusk.BITE - 2f), 0, 1);
        for (int side = 0; side < 2; side++) {
            Vector3f iron = back.transformPosition(rig.point(rig.bone("fore_" + SIDE[side]), IRON[side].x, IRON[side].y, IRON[side].z)); // from the camera
            List<Vector3f> path = new ArrayList<>();
            path.add(iron);
            if (held == null) { // broken off: it lies where it fell
                float swing = 0.10f * Mth.sin(time * 0.05f + side * 2);
                for (int i = 1; i <= 7; i++) {
                    path.add(new Vector3f(iron).add((side == 0 ? 1 : -1) * swing * i * 0.35f, -1.9f * i, swing * i * 0.5f));
                }
            } else {
                Vec3 middle = held.getPosition(partial).add(0, held.getBbHeight() * 0.5, 0).subtract(eye);
                Vector3f to = new Vector3f(iron).lerp(middle.toVector3f(), bites);
                float far = iron.distance(to), sag = far * 0.10f * (1 - 0.7f * ease(10, 16, husk.holdsFor(partial)));
                int n = Math.max(2, (int) (far / 1.9f));
                for (int i = 1; i <= n; i++) {
                    float u = i / (float) n;
                    path.add(new Vector3f(iron).lerp(to, u).add(0, -sag * 4 * u * (1 - u) + 0.8f * (1 - bites) * Mth.sin(u * 14 + time), 0));
                }
                if (bites >= 1) { // and round and round
                    float wide = held.getBbWidth() * 0.62f + 0.5f, tall = held.getBbHeight();
                    int round = Math.max(24, Math.round(wide * 12));
                    float on = ease(RinneHusk.BITE, RinneHusk.BITE + 8, husk.holdsFor(partial));
                    Vector3f first = path.get(path.size() - 1);
                    float from = (float) Math.atan2(iron.z - middle.z, iron.x - middle.x);
                    path.remove(path.size() - 1);
                    links(f, link, view, path, 1.9f, 1f);
                    path.clear();
                    for (int i = 0; i <= round * on; i++) {
                        float u = i / (float) round, q = from + (side == 0 ? 1 : -1) * u * Mth.TWO_PI * 1.6f;
                        path.add(new Vector3f((float) middle.x + Mth.cos(q) * wide, (float) middle.y + tall * (0.32f - 0.6f * u) * (side == 0 ? 1 : -1), (float) middle.z + Mth.sin(q) * wide));
                    }
                }
            }
            float small = held != null && bites >= 1 ? Mth.clamp(held.getBbWidth() * 0.36f, 0.4f, 1f) : 1;
            links(f, link, view, path, (held == null ? 1.7f : 1.9f) * small, small);
        }
    }

    /** Links along {@code path} (from the camera, the world's own directions), each a quarter turn from the last. */
    private static void links(GiantPass.Figure f, VertexBuffer link, Matrix4f view, List<Vector3f> path, float step, float big) {
        float left = 0;
        int n = 0;
        for (int i = 1; i < path.size(); i++) {
            Vector3f a = path.get(i - 1), way = new Vector3f(path.get(i)).sub(a);
            float long_ = way.length();
            if (long_ < 1e-3f) {
                continue;
            }
            way.div(long_);
            for (float d = left; d < long_; d += step) {
                Vector3f at = new Vector3f(way).mul(d).add(a);
                if (n < 160) {
                    f.add(link, new Matrix4f(view).translate(at).rotate(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), way)).rotateY(n++ % 2 * Mth.HALF_PI + 0.3f).scale(RinneHusk.SCALE * 0.92f * big), 1f);
                }
            }
            left = (left - long_) % step;
            left = left < 0 ? left + step : left;
        }
    }

    // ---------------------------------------------------------------- its breath

    private static GiantPass.Figure breath(GiantMesh mesh, RinneBreath breath, Matrix4f view, Vec3 eye, float partial) {
        List<Vec3> way = new ArrayList<>(breath.way);
        Vec3 head = breath.getPosition(partial);
        way.add(0, head);
        float time = breath.tickCount + partial, big = 1.9f * Mth.clamp(time / 8f, 0.25f, 1f);
        GiantPass.Figure f = new GiantPass.Figure();
        f.wood = true;
        f.breath = 1;
        f.color = 0xC8D4FF;
        f.size = 1.6f;
        f.flames = 0.55f;
        f.ink = 0.55f;
        f.solid = 0.92f;
        f.wide = 40;
        f.tall = 40;
        f.day = Math.max(0.45f, day(head));
        Vec3 off = head.subtract(eye);
        view.transformPosition((float) off.x, (float) off.y - 8, (float) off.z, f.feet);
        view.transformDirection(0, 1, 0, f.up);
        Vec3 dir = way.get(0).subtract(way.get(Math.min(3, way.size() - 1)));
        dir = dir.lengthSqr() < 1e-4 ? breath.getDeltaMovement() : dir;
        dir = dir.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : dir.normalize();
        Matrix4f place = along(view, off, dir, big);
        view.transformDirection((float) -dir.x * 1.2f, (float) -dir.y * 1.2f, (float) -dir.z * 1.2f, f.wind);
        f.add(mesh.part(2, mesh.bone("wind_head")), place, 1f);
        int jaw = mesh.bone("wind_jaw");
        Matrix4f opens = new Matrix4f(place).translate(mesh.pivotOf(jaw, 0), mesh.pivotOf(jaw, 1), mesh.pivotOf(jaw, 2)).rotateX(-0.30f - 0.22f * Mth.sin(time * 0.5f))
                .translate(-mesh.pivotOf(jaw, 0), -mesh.pivotOf(jaw, 1), -mesh.pivotOf(jaw, 2));
        f.add(mesh.part(2, jaw), opens, 1f);
        VertexBuffer coil = mesh.part(2, mesh.bone("wind_coil"));
        float step = 0.98f * big, need = 1.5f * big, gone = 0;
        int n = 0;
        for (int i = 1; i < way.size() && n < 34; i++) {
            Vec3 a = way.get(i - 1), b = way.get(i);
            float long_ = (float) a.distanceTo(b);
            while (need <= gone + long_ && long_ > 1e-4 && n < 34) {
                Vec3 at = a.lerp(b, (need - gone) / long_), to = a.subtract(b).normalize();
                Vec3 ahead = i > 1 ? way.get(i - 2).subtract(b).normalize() : to;
                float thin = 1 - n / 34f, wide = big * (0.22f + 0.82f * (float) Math.sqrt(thin)) * (1 + 0.07f * Mth.sin(time * 0.6f - n * 0.9f));
                f.add(coil, along(view, at.subtract(eye), ahead, wide), 1f);
                need += step * (0.4f + 0.6f * thin);
                n++;
            }
            gone += long_;
        }
        return f;
    }

    /** The model's front (−z) along {@code dir}, its back up. */
    private static Matrix4f along(Matrix4f view, Vec3 off, Vec3 dir, float big) {
        return new Matrix4f(view).translate((float) off.x, (float) off.y, (float) off.z)
                .rotateY((float) Math.atan2(-dir.x, -dir.z)).rotateX((float) Math.asin(Mth.clamp(dir.y, -1, 1))).scale(big);
    }
}
