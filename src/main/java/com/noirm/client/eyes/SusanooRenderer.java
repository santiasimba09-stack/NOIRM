package com.noirm.client.eyes;

import com.mojang.blaze3d.vertex.VertexBuffer;
import com.noirm.Noirm;
import com.noirm.client.giant.BlowTrail;
import com.noirm.client.giant.GiantMesh;
import com.noirm.client.giant.GiantPass;
import com.noirm.client.giant.GiantPose;
import com.noirm.client.giant.Rig;
import com.noirm.dojutsu.Susanoo;
import com.noirm.dojutsu.SusanooArms;
import com.noirm.dojutsu.SusanooMove;
import com.noirm.dojutsu.SusanooPackets;
import com.noirm.dojutsu.SusanooRoom;
import com.noirm.dojutsu.SusanooShape;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Draws every Susanoo in sight round its user, in the world rather than on the body, so you stand inside your own in first
 * person too. The body is Kagemori, the shadow guardian ({@code client/giant}, {@code tools/giantgen}); what shows, how far
 * each stage has formed and what it does now is decided here. It forms bone by bone, strand by strand, leaf by leaf.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class SusanooRenderer {
    /** Not drawn further off than this, by stage. */
    private static final double[] SIGHT = {0, 120, 150, 180, 260, 400};
    /** Ticks any takes to come apart. */
    private static final float FADE = 22f;
    /** In your own first person: what's round your eyes is faint, and what would sit on them isn't drawn. */
    private static final float OWN_SOLID = 0.5f;
    private static final Set<String> OWN_HIDDEN = Set.of("neck", "head", "jaw", "chest", "waist", "w_magatama", "halo", "hips");
    /** Worn close: only what lies on the trunk and the shoulders. */
    private static final Set<String> WORN = Set.of("chest", "waist", "mantle_r", "mantle_l");
    /** Every weapon's bones by what brings them ({@link SusanooArms#bones}). */
    private static final GiantPose POSE = new GiantPose();

    private SusanooRenderer() {}

    @SubscribeEvent
    public static void renderSusanoo(RenderLevelStageEvent event) {
        ClientSusanoo.checkWorld();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || ClientSusanoo.STATES.isEmpty() && ClientSusanoo.SHOTS.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        GiantMesh mesh = GiantMesh.get();
        if (mc.level == null || mesh == null || !GiantPass.ready()) {
            return;
        }
        float partial = event.getPartialTick();
        Vec3 eye = event.getCamera().getPosition();
        Matrix4f view = event.getPoseStack().last().pose();
        long now = ClientSusanoo.now();
        Map<Integer, List<GiantPass.Figure>> byColour = new LinkedHashMap<>();
        BlowTrail.begin();
        for (Iterator<Map.Entry<Integer, ClientSusanoo.State>> it = ClientSusanoo.STATES.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, ClientSusanoo.State> entry = it.next();
            ClientSusanoo.State state = entry.getValue();
            if (state.gone >= 0 && now - state.gone > FADE) {
                it.remove();
                continue;
            }
            Entity entity = mc.level.getEntity(entry.getKey());
            if (entity instanceof LivingEntity living) {
                Vec3 at = entity.getPosition(partial).add(0, ClientSusanoo.step(entry.getKey(), partial), 0);
                float size = settle(mesh, state, living, at, eye, partial, now);
                double most = SIGHT[state.stage], wide = 6 * size + (state.stage >= 5 ? 14 : 3), tall = SusanooShape.HEIGHT[state.stage] * 1.35 + 2;
                if (at.distanceToSqr(eye) > most * most || !event.getFrustum().isVisible(new AABB(at.x - wide, at.y - 1, at.z - wide, at.x + wide, at.y + tall, at.z + wide))) {
                    continue; // out of sight: nothing to draw
                }
                boolean own = entity == mc.getCameraEntity() && !event.getCamera().isDetached();
                byColour.computeIfAbsent(state.color, c -> new ArrayList<>()).add(giant(mesh, view, living, state, at.subtract(eye), size, partial, own));
            } else if (state.gone >= 0) {
                it.remove();
            }
        }
        ClientSusanoo.SHOTS.removeIf(f -> now - f.since() > f.shot().life());
        for (ClientSusanoo.Flying flying : ClientSusanoo.SHOTS) {
            byColour.computeIfAbsent(flying.shot().color(), c -> new ArrayList<>()).add(shot(mesh, view, flying, eye, partial));
        }
        float seconds = (now % 72000 + partial) / 20f;
        byColour.values().forEach(figures -> GiantPass.draw(figures, event.getProjectionMatrix(), seconds));
    }

    /** Eases what changes from frame to frame; returns how big it is drawn now. */
    private static float settle(GiantMesh mesh, ClientSusanoo.State s, LivingEntity entity, Vec3 at, Vec3 eye, float partial, long now) {
        float time = now + partial;
        s.shown = SusanooShape.build(s.built, s.worn ? Math.min(s.stage, Susanoo.WARRIOR) : s.stage, partial);
        long millis = net.minecraft.Util.getMillis();
        float dt = s.lastFrame == 0 ? 1f : Math.min(5f, (millis - s.lastFrame) / 50f); // in ticks
        s.lastFrame = millis;
        s.guardAmount = Mth.clamp(s.guardAmount + (s.guard ? 0.28f : -0.2f) * dt, 0f, 1f);
        s.wornAmount = Mth.clamp(s.wornAmount + (s.worn ? 0.12f : -0.12f) * dt, 0f, 1f);
        s.roomShown += (s.room - s.roomShown) * (1f - (float) Math.pow(0.86, dt));
        float want = s.worn ? Mth.rotLerp(partial, entity.yBodyRotO, entity.yBodyRot) : entity.getViewYRot(partial);
        // so large a body turns a moment after the eyes do
        s.yaw = Float.isNaN(s.yaw) || s.worn ? want : s.yaw + Mth.wrapDegrees(want - s.yaw) * (1f - (float) Math.pow(s.stage >= 4 ? 0.74 : 0.6, dt));

        float scale = Mth.lerp(smooth(s.shown - Mth.floor(s.shown)), SusanooShape.SCALE[Mth.floor(s.shown)], SusanooShape.SCALE[Math.min(SusanooShape.SCALE.length - 1, Mth.floor(s.shown) + 1)]);
        scale = Mth.lerp(smooth(s.wornAmount), scale, SusanooShape.WORN);
        scale *= entity.getDimensions(Pose.STANDING).height / 1.8f; // crouching doesn't shrink it
        if (s.wornAmount < 0.5f) {
            if (time - s.roomAt > 4) { // a low roof: it stands smaller
                s.roomAt = now;
                float tall = SusanooRoom.HEIGHT[s.stage];
                s.room = Mth.clamp(SusanooRoom.above(entity, tall) / tall, 0.45f, 1f);
            }
            scale *= s.roomShown;
        }
        s.body.step(at, s.yaw, entity.onGround() || !(entity instanceof net.minecraft.world.entity.player.Player) && Math.abs(entity.getDeltaMovement().y) < 0.1, dt / 20f, Math.max(0.5f, scale), s.stage >= 4);
        s.heart = s.worn ? 0f : SusanooShape.heart(s.shown);
        s.heart *= s.gone < 0 ? 1f : 1f - smooth(Mth.clamp((time - s.gone) / 10f, 0f, 1f));
        if (s.rig == null) {
            s.rig = new Rig(mesh);
        }
        return scale;
    }

    private static float formed(ClientSusanoo.State s, int stage) {
        return Mth.clamp(s.shown - (stage - 1), 0f, 1f);
    }

    private static GiantPass.Figure giant(GiantMesh mesh, Matrix4f view, LivingEntity entity, ClientSusanoo.State s, Vec3 off, float scale, float partial, boolean own) {
        float time = ClientSusanoo.now() + partial;
        float going = s.gone < 0 ? 0f : Mth.clamp((time - s.gone) / FADE, 0f, 1f);
        float legs = smooth(formed(s, 4)), tick = time - s.moveSince;
        boolean worn = s.wornAmount > 0.5f;

        GiantPose.Now pose = new GiantPose.Now();
        pose.move = tick < s.move.ticks + 6 ? s.move : SusanooMove.NONE;
        pose.tick = tick;
        pose.seconds = time / 20f;
        pose.guard = s.guardAmount;
        pose.armed = s.stage >= 3 && formed(s, 3) > 0.6f;
        pose.holding = s.holding && s.move != SusanooMove.HURL && tick < Susanoo.HOLD_TICKS + s.move.ticks;
        pose.arms = s.arms;
        pose.headPitch = worn ? 0f : entity.getViewXRot(partial) * Mth.DEG_TO_RAD;
        pose.legs = legs;
        pose.wings = smooth(Mth.clamp(formed(s, 5) * 1.6f - 0.3f, 0f, 1f));
        pose.flying = s.stage >= 5 && s.body.sinceGround() > 0.4f;
        Rig rig = s.rig;
        rig.rest();
        if (!worn) {
            POSE.apply(rig, pose, s.body, entity.getId() * 31);
        }
        weapons(rig, s, tick, time);
        Matrix4f root = new Matrix4f(view)
                .translate((float) off.x, (float) off.y + SusanooShape.LEGS * scale * legs, (float) off.z)
                .rotateY((180f - s.yaw) * Mth.DEG_TO_RAD)
                .scale(scale);
        rig.settle(root);

        GiantPass.Figure f = new GiantPass.Figure();
        f.color = s.color;
        f.size = Math.max(0.5f, scale) * (worn ? 1.3f : 1f);
        f.wide = 6.5f * scale + (s.stage >= 5 ? 14f : 2f);
        f.tall = 11.5f * scale + (s.stage >= 4 ? SusanooShape.LEGS * scale : 0f) + 1.5f;
        f.fall = going;
        f.cracks = s.broken && going > 0 ? 1f : Mth.clamp((88 - s.health) / 88f, 0f, 1f);
        f.solid = (own ? OWN_SOLID : 1f) * (1f - going * going * going);
        f.flames = !own ? 1f : s.stage >= 4 ? 0.3f : 0.45f;
        view.transformDirection(s.body.drag, f.wind);
        view.transformPosition((float) off.x, (float) off.y, (float) off.z, f.feet);
        view.transformDirection(0, 1, 0, f.up);
        view.transformPosition((float) off.x, (float) off.y + s.heart + 0.95f, (float) off.z, f.user);
        f.window = own || worn ? 0f : s.stage >= 5 ? 1.7f : s.stage == 4 ? 1.35f : 1f;

        if (!worn && pose.move != SusanooMove.NONE) {
            BlowTrail.add(f, POSE, pose, s.body, root, entity.getId() * 31);
        }
        Set<String> shown = weaponsShown(s, pose.armed, tick);
        for (int layer = 1; layer <= Math.min(s.stage, GiantMesh.LAYERS); layer++) {
            if (worn && layer != 3) {
                continue;
            }
            float grow = formed(s, layer);
            for (int bone = 0; bone < mesh.names.length; bone++) {
                VertexBuffer part = mesh.part(layer, bone);
                String name = mesh.names[bone];
                if (part == null || worn && !WORN.contains(name) || own && (OWN_HIDDEN.contains(name) || s.stage >= 4 && name.startsWith("rib")) || name.startsWith("w_") && !shown.contains(name)) {
                    continue;
                }
                f.add(part, rig.place(bone), name.startsWith("w_") ? Math.min(grow, Mth.clamp((time - s.armedAt) / 14f, 0f, 1f)) : grow);
            }
        }
        return f;
    }

    private static void weapons(Rig rig, ClientSusanoo.State s, float tick, float time) {
        float grown = 1f + 0.18f * formed(s, 4) + 0.2f * formed(s, 5);
        for (String weapon : s.arms.bones()) {
            if (!weapon.equals("w_floating") && !weapon.equals("w_arrow") && rig.has(weapon)) {
                rig.size(rig.bone(weapon), grown);
            }
        }
        rig.turn(rig.bone("w_shuriken"), -time * (s.move == SusanooMove.THROW && tick < s.move.ticks ? 0.9f : 0.16f), 0, 0);
        for (int i = 0; i < 5; i++) {
            int blade = rig.bone("w_float" + i);
            rig.move(blade, 0, Mth.sin(time * 0.09f + i * 1.3f) * 0.16f, 0);
            rig.turn(blade, 0, 0, Mth.sin(time * 0.05f + i * 2f) * 0.07f);
            if (s.move == SusanooMove.VOLLEY && tick > s.move.hit && tick < s.move.ticks + 14) {
                rig.size(blade, Mth.clamp((tick - s.move.ticks - 4) / 10f, 0.001f, 1f)); // thrown: it grows them again
            }
        }
        // the mirror hangs at its side and comes before it to guard
        int mirror = rig.bone("w_yata");
        float g = smooth(s.guardAmount);
        rig.move(mirror, 38f / 16f * g, (-6f * g + Mth.sin(time * 0.07f) * 1.5f) / 16f, -34f / 16f * g);
        rig.turn(mirror, 0, (1f - g) * 0.75f, Mth.sin(time * 0.03f) * 0.15f);
        rig.size(mirror, 1f + 0.25f * g);
    }

    private static Set<String> weaponsShown(ClientSusanoo.State s, boolean armed, float tick) {
        if (!armed) {
            return Set.of();
        }
        Set<String> shown = new java.util.HashSet<>(List.of(s.arms.bones()));
        if (shown.remove("w_floating")) {
            for (int i = 0; i < 5; i++) {
                shown.add("w_float" + i);
            }
        }
        boolean thrown = s.move == SusanooMove.THROW && tick > s.move.hit;
        if (s.arms == SusanooArms.BOW && !(s.move == SusanooMove.SHOOT && tick < s.move.hit)) { // the arrow is only there between drawing and letting go
            shown.remove("w_arrow");
        }
        if (s.arms == SusanooArms.KAMUI_SHURIKEN && thrown && tick < s.move.ticks + 14) {
            shown.remove("w_shuriken");
        }
        if (s.arms == SusanooArms.TWIN_BLADES && thrown && tick < s.move.ticks + 20) {
            shown.remove("w_magatama");
        }
        return shown;
    }

    // ---------------------------------------------------------------- what flies

    private static GiantPass.Figure shot(GiantMesh mesh, Matrix4f view, ClientSusanoo.Flying flying, Vec3 eye, float partial) {
        SusanooPackets.Shot shot = flying.shot();
        Susanoo.ShotKind kind = Susanoo.ShotKind.values()[Math.floorMod(shot.kind(), Susanoo.ShotKind.values().length)];
        Vec3 off = ClientSusanoo.at(flying, partial).subtract(eye);
        float age = ClientSusanoo.now() - flying.since() + partial;
        Vec3 dir = shot.step().normalize();
        Matrix4f place = new Matrix4f(view).translate((float) off.x, (float) off.y, (float) off.z)
                .rotateY((float) Math.atan2(-dir.x, -dir.z)).rotateX((float) Math.asin(dir.y));
        String name = switch (kind) {
            case ARROW -> "w_arrow";
            case SHURIKEN -> "w_shuriken";
            case BEADS -> "w_magatama";
            case WAVE -> "w_blade_r";
            case BLADE -> "w_float2";
        };
        int bone = mesh.bone(name);
        float big = shot.size() / switch (kind) { // the server gives how wide it strikes
            case ARROW -> 1.3f;
            case SHURIKEN -> 2.2f;
            case BEADS -> 1.4f;
            case WAVE -> 3f;
            case BLADE -> 0.9f;
        };
        switch (kind) {
            case ARROW -> place.rotateZ(age * 0.7f).rotateX(Mth.HALF_PI).scale(1.1f * big); // the model's arrow points down
            case SHURIKEN -> place.rotateZ(Mth.HALF_PI * 0.86f).rotateX(-age * 1.1f).scale((0.8f + Math.min(0.5f, age * 0.03f)) * big);
            case BEADS -> place.rotateZ(age * 0.5f).scale(1.2f * big);
            case WAVE -> place.rotateY(Mth.HALF_PI).translate(0, 0, 2.6f * big).scale(1.5f * big);
            case BLADE -> place.rotateX(-Mth.HALF_PI).scale(0.8f * big); // the third blade points up
        }
        float[] p = {mesh.pivotOf(bone, 0), mesh.pivotOf(bone, 1), mesh.pivotOf(bone, 2)};
        place.translate(-p[0], -p[1], -p[2]);
        GiantPass.Figure f = new GiantPass.Figure();
        f.color = shot.color();
        f.size = Math.max(0.8f, big);
        view.transformPosition((float) off.x, (float) off.y, (float) off.z, f.feet);
        view.transformDirection(0, 1, 0, f.up);
        view.transformDirection((float) -dir.x, (float) -dir.y, (float) -dir.z, f.wind);
        VertexBuffer part = mesh.part(3, bone);
        if (part != null) {
            f.add(part, place, 1f);
        }
        return f;
    }

    // ---------------------------------------------------------------- whoever stands in it

    /** Once it has legs its user hangs in its breast: their body is drawn there. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void liftUser(RenderPlayerEvent.Pre event) {
        float heart = event.isCanceled() ? 0f : ClientSusanoo.heart(event.getEntity().getId());
        if (heart > 0f) {
            event.getPoseStack().pushPose();
            event.getPoseStack().translate(0, heart + ClientSusanoo.step(event.getEntity().getId(), event.getPartialTick()), 0);
            LIFTED.add(event.getEntity().getId());
        }
    }

    @SubscribeEvent
    public static void lowerUser(RenderPlayerEvent.Post event) {
        if (LIFTED.remove((Integer) event.getEntity().getId())) {
            event.getPoseStack().popPose();
        }
    }

    /** The same for a ninja in its own. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void liftNinja(RenderLivingEvent.Pre<?, ?> event) {
        float heart = event.isCanceled() || event.getEntity() instanceof net.minecraft.world.entity.player.Player ? 0f : ClientSusanoo.heart(event.getEntity().getId());
        if (heart > 0f) {
            event.getPoseStack().pushPose();
            event.getPoseStack().translate(0, heart + ClientSusanoo.step(event.getEntity().getId(), event.getPartialTick()), 0);
            LIFTED.add(event.getEntity().getId());
        }
    }

    @SubscribeEvent
    public static void lowerNinja(RenderLivingEvent.Post<?, ?> event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.player.Player) && LIFTED.remove((Integer) event.getEntity().getId())) {
            event.getPoseStack().popPose();
        }
    }

    private static final Set<Integer> LIFTED = new java.util.HashSet<>();

    private static float smooth(float t) {
        return t * t * (3f - 2f * t);
    }
}
