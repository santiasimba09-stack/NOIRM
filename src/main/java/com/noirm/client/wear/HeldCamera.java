package com.noirm.client.wear;

import com.noirm.vfx.VfxSettings;
import com.noirm.wear.Carry;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** With a great weapon in the hand the third-person camera steps back, up and off to the free side, so the blade stands beside the view and not in it. */
public final class HeldCamera {
    private static double at;
    private static long frame;

    private HeldCamera() {}

    /** 0 for bare hands and anything up to a katana, 1 for the greatest of them; eased, asked for once a frame. */
    public static double weight() {
        Entity seen = Minecraft.getInstance().getCameraEntity();
        double want = 0;
        if (seen instanceof LivingEntity living && VfxSettings.weaponCamera()) {
            Carry.Way way = Carry.shape(Drawing.shown(living, living.getMainHandItem()));
            want = way == null ? 0 : Math.max(0, Math.min(1, (way.tip() - 0.95) / 0.9));
        }
        long now = Util.getMillis();
        double dt = Math.min(200, now - frame) / 1000.0;
        frame = now;
        at += (want - at) * (1 - Math.exp(-dt * 4));
        if (Math.abs(want - at) < 0.004) {
            at = want;
        }
        return at;
    }

    /** Blocks further back. */
    public static double back() {
        return 1.5 * weight();
    }

    /** Blocks up, for a camera {@code away} blocks behind: less when a wall holds it close. */
    public static double up(Camera camera, double away) {
        return 0.42 * at * Math.min(1, away / 4) * room(camera, away);
    }

    /** Blocks to the left (the weapon is in the right hand). */
    public static double side(Camera camera, double away) {
        boolean lefty = Minecraft.getInstance().options.mainHand().get() == HumanoidArm.LEFT, front = Minecraft.getInstance().options.getCameraType().isMirrored();
        return 0.45 * at * Math.min(1, away / 4) * room(camera, away) * (lefty != front ? -1 : 1);
    }

    /** 1 with free air where the camera would go, 0 with a wall there. */
    private static double room(Camera camera, double away) {
        Entity seen = camera.getEntity();
        if (at <= 0 || seen == null) {
            return 0;
        }
        boolean lefty = Minecraft.getInstance().options.mainHand().get() == HumanoidArm.LEFT, front = Minecraft.getInstance().options.getCameraType().isMirrored();
        Vec3 from = camera.getPosition();
        Vec3 to = from.add(new Vec3(camera.getLookVector()).scale(-away)).add(new Vec3(camera.getUpVector()).scale(0.62)).add(new Vec3(camera.getLeftVector()).scale(lefty != front ? -0.95 : 0.95));
        return seen.level().clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, seen)).getType() == HitResult.Type.MISS ? 1 : 0;
    }
}
