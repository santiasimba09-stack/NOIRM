package com.noirm.client.creator;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.noirm.Noirm;
import com.noirm.client.LookPictures;
import com.noirm.client.anim.HumanoidAnimator;
import com.noirm.creator.PlayerLook;
import com.noirm.player.ShinobiCapability;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.Map;
import java.util.UUID;

/**
 * Somebody who sits for their portrait: a body that is in no world, with their look, their clothes and a pose it holds at its best
 * moment. Drawn by the game's own renderer, so hair, cloth and light are the same as out there.
 */
final class StandIn {
    private static int ids = -700_000;

    private final AbstractClientPlayer body;
    private final String move;
    /** How long the move takes, and when it is at its best. */
    private final int lasts;
    private final float best;
    private float time = 100f;
    private float since;
    private boolean begun;
    private boolean runs;

    /** Somebody shown standing or running in one way: {@code shown} as {@link HumanoidAnimator#show} takes it. */
    static StandIn moving(PlayerLook look, String shown) {
        StandIn out = new StandIn(look, Map.of(), "");
        out.runs = shown.startsWith("run");
        HumanoidAnimator.show(out.body.getId(), shown);
        return out;
    }

    void wear(PlayerLook look, Map<EquipmentSlot, ItemStack> clothes) {
        ShinobiCapability.get(body).ifPresent(d -> d.creator().setLook(look));
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.isArmor()) {
                body.setItemSlot(slot, clothes.getOrDefault(slot, ItemStack.EMPTY));
            }
        }
    }

    StandIn(PlayerLook look, Map<EquipmentSlot, ItemStack> clothes, String pose) {
        Minecraft mc = Minecraft.getInstance();
        body = new RemotePlayer(mc.level, look == null && mc.player != null ? mc.player.getGameProfile() : new com.mojang.authlib.GameProfile(UUID.randomUUID(), "card")) {
            @Override
            public boolean isVehicle() {
                return true; // the game writes no name over those who carry somebody
            }
        };
        body.setId(ids--);
        ShinobiCapability.get(body).ifPresent(d -> d.creator().setLook(look));
        clothes.forEach(body::setItemSlot);
        body.setOnGround(true);
        if (look == null && mc.player != null && mc.player.getEntityData().getNonDefaultValues() != null) {
            body.getEntityData().assignValues(mc.player.getEntityData().getNonDefaultValues()); // both layers of the account's own skin
        }
        move = switch (pose) {
            case "fist" -> "counter_strike";
            case "seals" -> "cast_seals";
            case "jutsu" -> "cast_release";
            default -> null;
        };
        lasts = "seals".equals(pose) ? 40 : 24;
        best = "fist".equals(pose) ? 11f : "seals".equals(pose) ? 17f : 12f;
        if ("run".equals(pose)) {
            for (int i = 0; i < 12; i++) {
                body.walkAnimation.update(1f, 1f);
            }
        }
    }

    /** Lets {@code ticks} go by. */
    void live(float ticks) {
        if (move == null) {
            int before = Mth.floor(time);
            time += ticks;
            for (int i = Mth.floor(time) - before; runs && i > 0; i--) {
                body.walkAnimation.update(1f, 1f);
            }
        } else if (since < best) {
            since = Math.min(best, since + ticks);
        }
    }

    /**
     * Draws them with their soles at (x, y) of a flat picture.
     *
     * @param scale how many of its pixels to a block
     * @param yaw   turned by, in degrees; 0 looks at us
     */
    void draw(PoseStack pose, MultiBufferSource.BufferSource out, float x, float y, float scale, float yaw, float head, float up) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            body.setPos(mc.player.position());
            body.setOldPosAndRot();
        }
        if (move != null && !begun) {
            begun = true;
            now(time);
            render(pose, out, 0, 0, 0f, yaw, head, up, true); // seen once at rest, so the move is new
            HumanoidAnimator.playOnPlayer(body.getId(), Noirm.id(move), lasts, body.level().getGameTime());
            for (float t = 0; t < 1f; t += 0.5f) {
                now(time + t);
                render(pose, out, 0, 0, 0f, yaw, head, up, true);
            }
            time += 0.5f;
        }
        now(time + (move == null ? 0f : since));
        render(pose, out, x, y, scale, yaw, head, up, false);
    }

    private float part;

    private void now(float t) {
        body.tickCount = Mth.floor(t);
        part = t - body.tickCount;
    }

    private void render(PoseStack pose, MultiBufferSource.BufferSource out, float x, float y, float scale, float yaw, float head, float up, boolean unseen) {
        float facing = 180f + yaw;
        body.yBodyRot = body.yBodyRotO = facing;
        body.setYRot(facing + head);
        body.yRotO = facing + head;
        body.yHeadRot = body.yHeadRotO = facing + head;
        body.setXRot(up);
        body.xRotO = up;
        Quaternionf stand = new Quaternionf().rotateZ((float) Math.PI);
        Quaternionf camera = new Quaternionf().rotateX(-4f * Mth.DEG_TO_RAD);
        stand.mul(camera);
        pose.pushPose();
        pose.translate(x, y, 0);
        float k = unseen ? 0.001f : scale;
        pose.mulPoseMatrix(new Matrix4f().scaling(k, k, -k));
        pose.mulPose(stand);
        LookPictures.light();
        EntityRenderDispatcher painter = Minecraft.getInstance().getEntityRenderDispatcher();
        painter.overrideCameraOrientation(camera.conjugate(new Quaternionf()));
        painter.setRenderShadow(false);
        RenderSystem.runAsFancy(() -> painter.render(body, 0, 0, 0, 0f, part, pose, out, LightTexture.FULL_BRIGHT));
        out.endBatch();
        painter.setRenderShadow(true);
        pose.popPose();
        Lighting.setupFor3DItems();
    }

    /** Gives back what the animator remembers of them. */
    void leave() {
        HumanoidAnimator.forgetPlayer(body.getId());
    }
}
