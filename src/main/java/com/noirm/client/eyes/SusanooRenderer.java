package com.noirm.client.eyes;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.client.model.BakedBbModel;
import com.noirm.client.model.BbModels;
import com.noirm.dojutsu.Susanoo;
import com.noirm.dojutsu.SusanooArms;
import com.noirm.dojutsu.SusanooMove;
import com.noirm.dojutsu.SusanooRoom;
import com.noirm.dojutsu.SusanooPackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.IOException;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * Draws every Susanoo in sight round its user, in the world rather than on the body, so you stand inside your own in first
 * person too. One model ({@code susanoo.bbmodel}, {@code tools/susanoogen}) holds all stages; what shows and how far it has
 * formed is decided here. Each body of parts is drawn twice: once for depth only, then in colour, so the chakra reads as
 * one see-through giant and not as a pile of see-through boxes.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class SusanooRenderer {
    private static final ResourceLocation MODEL = Noirm.id("susanoo");
    private static final ResourceLocation SHEET = Noirm.id("textures/entity/susanoo/susanoo.png");
    /** How big the model is drawn at each stage (the warrior's helmet tops 7.5 blocks), and worn close. */
    private static final float[] SCALE = {0.5f, 0.6f, 0.8f, 1f};
    private static final float WORN_SCALE = 0.3f;
    /** Not drawn further off than this; from this far without its outline (it would only shimmer). */
    private static final double MAX_DISTANCE = 176, DETAIL_DISTANCE = 56;
    private static boolean distant;
    /** Ticks a stage takes to form, and to come apart. */
    private static final float FORM = 26f, FADE = 14f;
    /** In your own first person: what's round your eyes is faint, and what would sit on them isn't drawn. */
    private static final float OWN_ALPHA = 0.45f;
    private static final String[] FLESH = {"flesh_arm_l", "flesh_arm_r", "flesh_fore_l", "flesh_fore_r", "flesh_hand_l", "flesh_hand_r",
            "flesh_chest", "flesh_neck", "flesh_head"};
    private static final String[] ARMOUR = {"armour_chest", "armour_collar", "armour_head", "armour_jaw", "armour_shoulder_l",
            "armour_shoulder_r", "armour_fore_l", "armour_fore_r", "armour_hand_l", "armour_hand_r", "armour_skirt", "robe"};
    private static final String[] SKELETON = {"neck", "collar_l", "collar_r", "skull", "arm_l", "arm_r"};
    private static final String[] WEAPONS = {"w_totsuka", "w_yata", "w_sword", "w_blade_r", "w_blade_l", "w_spear", "w_bow", "w_arrow",
            "w_shuriken", "w_floating", "w_magatama"};
    /** What crowns the helmet, one of these shows ({@link #crest}). */
    private static final String[] CRESTS = {"crest_horns", "crest_blades", "crest_moon", "crest_flame"};
    private static final int SPINES = 12, RIBS = 7;
    private static final int WHOLE = 255;

    private static ShaderInstance shader;
    private static final float[] POSE = new float[SusanooPose.N];

    private SusanooRenderer() {}

    @SubscribeEvent
    public static void renderSusanoo(RenderLevelStageEvent event) {
        ClientSusanoo.checkWorld();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || ClientSusanoo.STATES.isEmpty() && ClientSusanoo.SHOTS.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        BakedBbModel model = BbModels.get(MODEL);
        if (mc.level == null || model == null || shader == null) {
            return;
        }
        float partial = event.getPartialTick();
        Vec3 eye = event.getCamera().getPosition();
        PoseStack stack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        long now = ClientSusanoo.now();
        for (Iterator<Map.Entry<Integer, ClientSusanoo.State>> it = ClientSusanoo.STATES.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Integer, ClientSusanoo.State> entry = it.next();
            ClientSusanoo.State state = entry.getValue();
            if (state.gone >= 0 && now - state.gone > FADE) {
                it.remove();
                continue;
            }
            Entity entity = mc.level.getEntity(entry.getKey());
            if (entity instanceof LivingEntity living) {
                Vec3 at = entity.getPosition(partial);
                double far = at.distanceToSqr(eye);
                if (far > MAX_DISTANCE * MAX_DISTANCE || !event.getFrustum().isVisible(new net.minecraft.world.phys.AABB(
                        at.x - 5, at.y - 0.5, at.z - 5, at.x + 5, at.y + 9, at.z + 5))) {
                    continue; // out of sight: nothing to draw
                }
                distant = far > DETAIL_DISTANCE * DETAIL_DISTANCE;
                boolean own = entity == mc.getCameraEntity() && !event.getCamera().isDetached();
                giant(model, stack, buffers, living, state, eye, partial, own);
            } else if (state.gone >= 0) {
                it.remove();
            }
        }
        ClientSusanoo.SHOTS.removeIf(f -> now - f.since() > f.shot().life());
        for (ClientSusanoo.Flying flying : ClientSusanoo.SHOTS) {
            shot(model, stack, buffers, flying, eye, partial);
        }
    }

    private static void giant(BakedBbModel model, PoseStack stack, MultiBufferSource.BufferSource buffers, LivingEntity entity,
                              ClientSusanoo.State s, Vec3 eye, float partial, boolean own) {
        long now = ClientSusanoo.now();
        float time = now + partial;
        float[] formed = new float[4];
        for (int i = 1; i <= 3; i++) {
            formed[i] = s.stage >= i ? Mth.clamp((time - s.since[i]) / FORM, 0f, 1f) : 0f;
        }
        float going = s.gone < 0 ? 0f : Mth.clamp((time - s.gone) / FADE, 0f, 1f);
        ease(s, entity, partial);

        Vec3 at = entity.getPosition(partial);
        float scale = SCALE[Math.min(3, s.stage - 1)];
        scale = Mth.lerp(smooth(formed[s.stage]), scale, SCALE[s.stage]);
        scale = Mth.lerp(smooth(s.wornAmount), scale, WORN_SCALE);
        float body = entity.getDimensions(net.minecraft.world.entity.Pose.STANDING).height / 1.8f; // crouching doesn't shrink it
        scale *= body;
        if (s.stage > 0 && s.wornAmount < 0.5f) {
            if (time - s.roomAt > 4) { // a low roof: it stands smaller
                s.roomAt = now;
                float want = SusanooRoom.HEIGHT[s.stage];
                s.room = Mth.clamp(SusanooRoom.above(entity, want) / want, 0.45f, 1f);
            }
            scale *= s.roomShown;
        }

        model.resetPose();
        show(model, formed, s, own);
        float tick = time - s.moveSince;
        boolean armed = s.stage >= 3 && formed[3] > 0.6f;
        SusanooPose.at(POSE, s.move, tick, s.guardAmount, armed, s.holding && s.move != SusanooMove.HURL && tick < Susanoo.HOLD_TICKS + s.move.ticks, s.arms, time / 20f);
        SusanooPose.apply(model, POSE, s.wornAmount > 0.5f ? 0f : entity.getViewXRot(partial) * Mth.DEG_TO_RAD);
        weapons(model, s, armed, tick, time, formed[3]);
        robe(model, time);

        stack.pushPose();
        stack.translate(at.x - eye.x, at.y - eye.y - 0.1 * going, at.z - eye.z);
        stack.mulPose(Axis.YP.rotationDegrees(180f - s.yaw));
        stack.scale(scale, scale, scale);
        float alpha = (own ? OWN_ALPHA : 1f) * (1f - going * going);
        int cracks = s.broken && going > 0 ? 63 : Mth.clamp(Math.round((100 - s.health) * 0.63f - 8), 0, 63);
        float tall = 9.6f * scale;
        // first the bones, then what covers them, so they show through it
        setAll(model, FLESH, false);
        setAll(model, ARMOUR, false);
        setAll(model, WEAPONS, false);
        if (s.wornAmount <= 0.5f) {
            draw(model, stack, buffers, s.color, alpha, cracks, WHOLE, at.subtract(eye), !own && !distant);
        }
        if (s.stage >= 2 && s.wornAmount < 0.5f) {
            bare = true;
            setAll(model, FLESH, true);
            hideOwn(model, own);
            draw(model, stack, buffers, s.color, alpha, cracks, grown(formed[2], tall), at.subtract(eye), false);
            setAll(model, FLESH, false);
        }
        if (s.stage >= 3) {
            bare = true;
            setAll(model, ARMOUR, true);
            setAll(model, CRESTS, false);
            model.part(crest(s.arms)).visible = true;
            weaponsShown(model, s, armed, tick);
            hideOwn(model, own);
            if (s.wornAmount > 0.5f) { // on the user's own body: no arms of its own, no mask over the face
                for (String part : new String[] {"armour_head", "armour_jaw", "armour_fore_l", "armour_fore_r", "armour_hand_l", "armour_hand_r"}) {
                    model.part(part).visible = false;
                }
                setAll(model, WEAPONS, false);
            }
            draw(model, stack, buffers, s.color, alpha, cracks, grown(formed[3], tall), at.subtract(eye), !own && !distant);
        }
        stack.popPose();
        model.resetPose();
    }

    private static void ease(ClientSusanoo.State s, LivingEntity entity, float partial) {
        long millis = net.minecraft.Util.getMillis();
        float dt = s.lastFrame == 0 ? 1f : Math.min(5f, (millis - s.lastFrame) / 50f); // in ticks
        s.lastFrame = millis;
        s.guardAmount = Mth.clamp(s.guardAmount + (s.guard ? 0.28f : -0.2f) * dt, 0f, 1f);
        s.wornAmount = Mth.clamp(s.wornAmount + (s.worn ? 0.12f : -0.12f) * dt, 0f, 1f);
        s.roomShown += (s.room - s.roomShown) * (1f - (float) Math.pow(0.86, dt));
        float want = s.worn ? Mth.rotLerp(partial, entity.yBodyRotO, entity.yBodyRot) : entity.getViewYRot(partial);
        // so large a body turns a moment after the eyes do
        s.yaw = Float.isNaN(s.yaw) || s.worn ? want : s.yaw + Mth.wrapDegrees(want - s.yaw) * (1f - (float) Math.pow(0.55, dt));
    }

    /** What of the bones is there: the spine and ribs grow one after another, then the skull and the arms. */
    private static void show(BakedBbModel model, float[] formed, ClientSusanoo.State s, boolean own) {
        for (int i = 0; i < SPINES; i++) {
            scale(model.part("spine" + i), pop(formed[1] * 2.6f - i * 0.12f));
        }
        for (int i = 0; i < RIBS; i++) {
            float grow = pop(formed[1] * 2.2f - 0.45f - i * 0.12f);
            scale(model.part("rib_l" + i), grow);
            scale(model.part("rib_r" + i), grow);
        }
        scale(model.part("sternum"), pop(formed[1] * 2.2f - 1.1f));
        boolean skeleton = s.stage >= 2;
        setAll(model, SKELETON, skeleton);
        if (skeleton) {
            float f = formed[2];
            scale(model.part("neck"), pop(f * 3f));
            scale(model.part("collar_l"), pop(f * 3f));
            scale(model.part("collar_r"), pop(f * 3f));
            scale(model.part("skull"), pop(f * 2.4f - 0.5f));
            for (String side : new String[] {"l", "r"}) {
                scale(model.part("arm_" + side), pop(f * 2.6f - 0.4f));
                scale(model.part("fore_" + side), pop(f * 2.6f - 0.9f));
                scale(model.part("hand_" + side), pop(f * 2.6f - 1.3f));
            }
        }
        if (s.wornAmount > 0.5f) { // worn close only the armour stays
            setAll(model, SKELETON, true);
            for (String bone : new String[] {"neck", "collar_l", "collar_r", "sternum"}) {
                model.part(bone).visible = false;
            }
            for (int i = 0; i < SPINES; i++) {
                model.part("spine" + i).visible = false;
            }
            for (int i = 0; i < RIBS; i++) {
                model.part("rib_l" + i).visible = false;
                model.part("rib_r" + i).visible = false;
            }
        }
        hideOwn(model, own);
    }

    /** From inside, the head and the chest would only be walls round your eyes. */
    private static void hideOwn(BakedBbModel model, boolean own) {
        if (own) {
            for (String part : new String[] {"skull", "neck", "flesh_chest", "flesh_neck", "armour_chest", "armour_collar", "armour_skirt", "robe", "sternum",
                    "w_magatama"}) {
                model.part(part).visible = false;
            }
        }
    }

    /** Set while drawing what covers the bones: the bones' own boxes are skipped, their children are not. */
    private static boolean bare;

    private static void weapons(BakedBbModel model, ClientSusanoo.State s, boolean armed, float tick, float time, float formed) {
        for (String name : WEAPONS) {
            scale(model.part(name), pop(formed * 2.2f - 1.2f));
        }
        model.part("w_shuriken").zRot += time * (s.move == SusanooMove.THROW ? 1.2f : 0.25f);
        for (int i = 0; i < 5; i++) {
            BakedBbModel.Part blade = model.part("w_float" + i);
            float out = s.move == SusanooMove.VOLLEY && tick > s.move.hit && tick < s.move.ticks + 12 ? 0f : 1f;
            blade.y += Mth.sin(time * 0.09f + i * 1.3f) * 2.4f;
            scale(blade, out);
        }
    }

    private static void weaponsShown(BakedBbModel model, ClientSusanoo.State s, boolean armed, float tick) {
        setAll(model, WEAPONS, false);
        if (!armed) {
            return;
        }
        for (String name : s.arms.bones()) {
            model.part(name).visible = true;
        }
        if (s.arms == SusanooArms.BOW) { // the arrow is only there between drawing and letting go
            model.part("w_arrow").visible = s.move == SusanooMove.SHOOT && tick < s.move.hit;
        }
        if (s.arms == SusanooArms.KAMUI_SHURIKEN && s.move == SusanooMove.THROW) {
            model.part("w_shuriken").visible = tick < s.move.hit || tick > s.move.ticks + 14;
        }
        if (s.arms == SusanooArms.TWIN_BLADES) {
            model.part("w_magatama").visible = s.move != SusanooMove.THROW || tick < s.move.hit || tick > s.move.ticks + 20;
        }
    }

    /** The weapon and the helmet go together, so a warrior is known from afar. */
    private static String crest(SusanooArms arms) {
        return switch (arms) {
            case TOTSUKA, SWORD -> "crest_horns";
            case BOW, FLOATING -> "crest_blades";
            case TWIN_BLADES -> "crest_moon";
            case KAMUI_SHURIKEN, SPEAR -> "crest_flame";
        };
    }

    private static void robe(BakedBbModel model, float time) {
        BakedBbModel.Part robe = model.part("robe");
        robe.scaleX *= 1f + 0.03f * Mth.sin(time * 0.11f);
        robe.scaleZ *= 1f + 0.03f * Mth.cos(time * 0.13f);
        robe.yRot += Mth.sin(time * 0.05f) * 0.05f;
    }

    // ---------------------------------------------------------------- what flies

    private static void shot(BakedBbModel model, PoseStack stack, MultiBufferSource.BufferSource buffers, ClientSusanoo.Flying flying, Vec3 eye, float partial) {
        SusanooPackets.Shot shot = flying.shot();
        Susanoo.ShotKind kind = Susanoo.ShotKind.values()[Math.floorMod(shot.kind(), Susanoo.ShotKind.values().length)];
        Vec3 at = ClientSusanoo.at(flying, partial);
        float age = ClientSusanoo.now() - flying.since() + partial;
        Vec3 dir = shot.step().normalize();
        float yaw = (float) Math.atan2(-dir.x, -dir.z), pitch = (float) Math.asin(dir.y);
        model.resetPose();
        String bone = switch (kind) {
            case ARROW -> "w_arrow";
            case SHURIKEN -> "w_shuriken";
            case BEADS -> "w_magatama";
            case WAVE -> "w_blade_r";
            case BLADE -> "w_float2";
        };
        BakedBbModel.Part part = model.part(bone);
        part.visible = true;
        part.x = part.y = part.z = 0; // drawn about its own pivot
        stack.pushPose();
        stack.translate(at.x - eye.x, at.y - eye.y, at.z - eye.z);
        stack.mulPose(Axis.YP.rotation(yaw));
        stack.mulPose(Axis.XP.rotation(pitch));
        float scale = 1f;
        switch (kind) {
            case ARROW -> {
                stack.mulPose(Axis.ZP.rotation(age * 0.7f));
                scale = 1.05f;
            }
            case SHURIKEN -> {
                stack.mulPose(Axis.XP.rotationDegrees(78));
                part.zRot += age * 1.1f;
                scale = 0.8f + Math.min(0.5f, age * 0.03f);
            }
            case BEADS -> {
                stack.mulPose(Axis.ZP.rotation(age * 0.5f));
                scale = 1.4f;
            }
            case WAVE -> {
                stack.mulPose(Axis.ZP.rotationDegrees(90));
                stack.mulPose(Axis.YP.rotationDegrees(90));
                stack.translate(0, 0, 3);
                scale = 1.1f;
            }
            case BLADE -> {
                stack.mulPose(Axis.XP.rotationDegrees(-90));
                scale = 0.8f;
            }
        }
        stack.scale(scale, scale, scale);
        bare = false;
        float r = (shot.color() >> 16 & 0xFF) / 255f, g = (shot.color() >> 8 & 0xFF) / 255f, b = (shot.color() & 0xFF) / 255f;
        Vec3 off = at.subtract(eye);
        int overlay = WHOLE << 8 | place(off.x) << 16;
        int light = place(off.y) | place(off.z) << 16;
        for (RenderType type : new RenderType[] {DEPTH, COLOR}) {
            part.render(stack, buffers.getBuffer(type), light, overlay, r, g, b, 1f);
            buffers.endBatch(type);
        }
        stack.popPose();
        model.resetPose();
    }

    // ---------------------------------------------------------------- drawing

    private static void draw(BakedBbModel model, PoseStack stack, MultiBufferSource.BufferSource buffers, int color, float alpha, int cracks,
                             int grown, Vec3 off, boolean ink) {
        float r = (color >> 16 & 0xFF) / 255f, g = (color >> 8 & 0xFF) / 255f, b = (color & 0xFF) / 255f;
        int flags = cracks << 2 | grown << 8;
        int light = place(off.y) | place(off.z) << 16;
        int overlay = flags | place(off.x) << 16;
        VertexConsumer depth = buffers.getBuffer(DEPTH);
        render(model, stack, depth, light, overlay, r, g, b, alpha);
        buffers.endBatch(DEPTH);
        render(model, stack, buffers.getBuffer(COLOR), light, overlay, r, g, b, alpha);
        buffers.endBatch(COLOR);
        if (ink) {
            for (BakedBbModel.Part part : model.roots) {
                part.renderShell(stack, buffers.getBuffer(LINE), light, overlay | 2, 2.6f, r, g, b, alpha, bare ? SusanooRenderer::covers : null);
            }
            buffers.endBatch(LINE);
            for (BakedBbModel.Part part : model.roots) {
                part.renderShell(stack, buffers.getBuffer(LINE), light, overlay | 1, 0.7f, r, g, b, alpha, bare ? SusanooRenderer::covers : null);
            }
            buffers.endBatch(LINE);
        }
        bare = false;
    }

    private static void render(BakedBbModel model, PoseStack stack, VertexConsumer out, int light, int overlay, float r, float g, float b, float a) {
        for (BakedBbModel.Part part : model.roots) {
            part.renderSome(stack, out, light, overlay, r, g, b, a, bare ? SusanooRenderer::covers : null);
        }
    }

    /** Is this one of the parts that cover the bones, or a weapon? */
    private static boolean covers(BakedBbModel.Part part) {
        return part.name.startsWith("flesh_") || part.name.startsWith("armour_") || part.name.startsWith("crest_") || part.name.startsWith("w_") || part.name.equals("robe");
    }

    /** A distance from the camera as the shader reads it: signed, 1/128 block. */
    private static int place(double blocks) {
        return (int) Math.round(Mth.clamp(blocks, -255, 255) * 128) & 0xFFFF;
    }

    /** How high it has formed, for the shader (1/20 block; all of it once done). */
    private static int grown(float formed, float tall) {
        return formed >= 1f ? WHOLE : Mth.clamp(Math.round(formed * (tall + 1.5f) * 20f), 0, WHOLE - 1);
    }

    private static float smooth(float t) {
        return t * t * (3f - 2f * t);
    }

    /** 0 to 1 with a small overshoot, so bones snap into place. */
    private static float pop(float t) {
        t = Mth.clamp(t, 0f, 1f);
        return t <= 0f ? 0f : 1f + 1.7f * (t - 1) * (t - 1) * (t - 1) + 0.7f * (t - 1) * (t - 1);
    }

    private static void scale(BakedBbModel.Part part, float by) {
        if (by <= 0.01f) {
            part.visible = false;
        } else {
            part.scaleX *= by;
            part.scaleY *= by;
            part.scaleZ *= by;
        }
    }

    private static void setAll(BakedBbModel model, String[] parts, boolean visible) {
        for (String part : parts) {
            model.part(part).visible = visible;
        }
    }

    /** Names the renderer looks up; a test checks the model still has them. */
    public static Set<String> partsUsed() {
        Set<String> all = new java.util.LinkedHashSet<>();
        for (String[] group : new String[][] {FLESH, ARMOUR, SKELETON, WEAPONS, CRESTS}) {
            all.addAll(java.util.Arrays.asList(group));
        }
        return all;
    }

    static final RenderType DEPTH = Types.make("noirm_susanoo_depth", true, false);
    static final RenderType COLOR = Types.make("noirm_susanoo", false, false);
    static final RenderType LINE = Types.make("noirm_susanoo_line", false, true);

    private static final class Types extends RenderType {
        static RenderType make(String name, boolean depthOnly, boolean line) {
            return create(name, DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 65536, false, false,
                    CompositeState.builder()
                            .setShaderState(new RenderStateShard.ShaderStateShard(() -> shader))
                            .setTextureState(new TextureStateShard(SHEET, false, false))
                            .setTransparencyState(depthOnly ? NO_TRANSPARENCY : TRANSLUCENT_TRANSPARENCY)
                            .setCullState(CULL)
                            .setWriteMaskState(depthOnly ? DEPTH_WRITE : COLOR_WRITE)
                            .createCompositeState(false));
        }

        private Types(String name, VertexFormat format, VertexFormat.Mode mode, int size, boolean crumbling, boolean sort, Runnable setup, Runnable clear) {
            super(name, format, mode, size, crumbling, sort, setup, clear);
        }
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class SusanooShaderRegistration {
        private SusanooShaderRegistration() {}

        @SubscribeEvent
        public static void registerSusanooShader(RegisterShadersEvent event) throws IOException {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), Noirm.id("rendertype_noirm_susanoo"),
                    DefaultVertexFormat.NEW_ENTITY), loaded -> shader = loaded);
        }
    }
}
