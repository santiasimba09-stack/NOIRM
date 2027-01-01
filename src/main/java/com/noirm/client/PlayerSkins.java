package com.noirm.client;

import com.noirm.Noirm;
import com.noirm.creator.LookLayers;
import com.noirm.creator.PlayerLook;
import com.noirm.player.ShinobiCapability;
import com.noirm.wear.Worn;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Player skins painted from a {@link PlayerLook} ({@link LookLayers}, {@link com.noirm.creator.SkinPaint}), the same way
 * {@link NinjaSkins} paints NPC ninjas. A look is the body in underwear plus face and hair: clothes are gear worn on top. Every
 * distinct look becomes one {@link LiveSkin}, cached; the oldest are released once more than {@link #MAX_CACHED} exist (the
 * creation screen makes a new one for each change you try).
 *
 * <p>A mixin on {@code AbstractClientPlayer.getSkinTextureLocation} asks {@link #override} first,
 * so the look shows everywhere the skin does: the body, first-person arms and hands.
 */
public final class PlayerSkins {
    private static final int MAX_CACHED = 24;

    private static final Map<String, Optional<LiveSkin>> SKINS = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Optional<LiveSkin>> eldest) {
            if (size() > MAX_CACHED) {
                eldest.getValue().ifPresent(LiveSkin::release);
                return true;
            }
            return false;
        }
    };
    private static int counter;

    private PlayerSkins() {}

    /** The look this player is drawn with: the creation screen's draft for yourself while it's open. */
    public static PlayerLook lookFor(Player player) {
        Minecraft mc = Minecraft.getInstance();
        if (player == mc.player) {
            PlayerLook own = ClientCreator.worn();
            if (own != null) {
                return own;
            }
        }
        return ShinobiCapability.get(player).map(d -> d.creator().look()).orElse(null);
    }

    /** The skin to draw instead of the account skin, or null to keep the account skin. */
    public static ResourceLocation override(AbstractClientPlayer player) {
        PlayerLook look = lookFor(player);
        return look == null ? null : texture(look, com.noirm.client.wear.WornBy.of(player));
    }

    /** How tall to draw this player (the draft's height on the creation screen). */
    public static float renderHeight(Player player) {
        PlayerLook look = lookFor(player);
        return look == null ? 1f : look.height();
    }

    public static ResourceLocation texture(PlayerLook look) {
        return texture(look, List.of());
    }

    public static ResourceLocation texture(PlayerLook look, List<Worn> clothes) {
        LiveSkin skin = skin(look, clothes);
        return skin == null ? NinjaSkins.FALLBACK : skin.texture;
    }

    static LiveSkin skin(PlayerLook look) {
        return skin(look, List.of());
    }

    /** The painted skin of a look with clothes on, or null if it can't be painted. */
    static LiveSkin skin(PlayerLook look, List<Worn> clothes) {
        StringBuilder all = new StringBuilder(look.key());
        for (Worn worn : clothes) {
            if (!worn.garment().skin().isEmpty()) {
                all.append('|').append(worn.key()).append('@').append(Math.round(worn.length() * 100));
            }
        }
        String key = all.toString();
        Optional<LiveSkin> found = SKINS.get(key);
        if (found == null) {
            try {
                found = Optional.of(new LiveSkin(Noirm.id("dynamic/player_look_" + counter++), SkinComposer.paint(LookLayers.portrait(look).dress(clothes, com.noirm.client.wear.WearTextures::crestOnSkin))));
            } catch (Exception e) {
                Noirm.LOGGER.warn("Could not paint the player skin {}", key, e);
                found = Optional.empty();
            }
            SKINS.put(key, found);
        }
        return found.orElse(null);
    }

    /** Forgets every painted skin (resource reload). */
    static void clear() {
        SKINS.values().forEach(s -> s.ifPresent(LiveSkin::release));
        SKINS.clear();
    }
}
