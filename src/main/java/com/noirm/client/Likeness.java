package com.noirm.client;

import com.noirm.creator.PlayerLook;
import com.noirm.data.BodyMaps;
import com.noirm.entity.ShadowClone;
import com.noirm.entity.WoodClone;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.Map;

/**
 * Whose body a shadow clone is a copy of (0.69.0). A clone is its owner as they stood when it was made: the same face, hair, build,
 * height, clothes and stance, for as long as it lasts, whatever the owner puts on afterwards. Everything that draws a player's look asks
 * here for a clone's. A clone of wood is carved, not copied: only its face is asked for ({@link #skin}).
 */
public final class Likeness {
    private static final Map<LivingEntity, Copy> COPIES = BodyMaps.weak();

    /** {@code look} null: they wear their account's own skin, {@code account}. */
    public record Copy(AbstractClientPlayer owner, PlayerLook look, ResourceLocation account, boolean slim) {
        public float height() {
            return look == null ? 1f : look.height();
        }
    }

    private Likeness() {}

    /** The player this clone copies, or null (not a clone, a ninja's clone, or its owner was never in sight). */
    public static Copy of(LivingEntity entity) {
        return entity instanceof ShadowClone clone && !(clone instanceof WoodClone) ? copy(clone) : null;
    }

    private static Copy copy(ShadowClone clone) {
        Copy copy = COPIES.get(clone);
        if (copy == null && Minecraft.getInstance().level != null && clone.ownerId().isPresent()
                && Minecraft.getInstance().level.getPlayerByUUID(clone.ownerId().get()) instanceof AbstractClientPlayer owner) {
            PlayerLook look = PlayerSkins.lookFor(owner);
            copy = new Copy(owner, look == null ? null : look.copy(), owner.getSkinTextureLocation(), "slim".equals(owner.getModelName()));
            COPIES.put(clone, copy);
        }
        return copy;
    }

    /** The look this player, or this copy of a player, is drawn with; null if none of them has one. */
    public static PlayerLook look(LivingEntity entity) {
        if (entity instanceof Player player) {
            return PlayerSkins.lookFor(player);
        }
        Copy copy = of(entity);
        return copy == null ? null : copy.look;
    }

    /** Drawn as a player is: it is one, or the copy of one. */
    public static boolean player(LivingEntity entity) {
        return entity instanceof Player || of(entity) != null;
    }

    /** Whose lasting marks (sage eyes, prosthetic arms, wood grain) are drawn on {@code entity}: a copy has its owner's. */
    public static int marks(LivingEntity entity) {
        Copy copy = of(entity);
        return copy == null ? entity.getId() : copy.owner.getId();
    }

    /** The skin of the player {@code clone} copies, or null if they were never in sight. */
    static ResourceLocation skin(ShadowClone clone) {
        Copy copy = copy(clone);
        return copy == null ? null : copy.look == null ? copy.account : PlayerSkins.texture(copy.look, com.noirm.client.wear.WornBy.of(clone));
    }
}
