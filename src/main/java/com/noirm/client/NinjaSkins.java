package com.noirm.client;

import com.noirm.Noirm;
import com.noirm.creator.LookLayers;
import com.noirm.creator.SkinPaint;
import com.noirm.entity.NinjaLook;
import com.noirm.client.speed.Early;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.VillageMerchant;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * Paints ninja skins at runtime. A ninja's look key ({@link NinjaLook}) is decoded into features and painted like a player's look
 * ({@link LookLayers}, {@link SkinPaint}), in the background so a crowd coming into view doesn't stop the game. Each distinct key
 * becomes one {@link LiveSkin}, shared by every ninja with that look, cached (and released once more than {@link #MAX_CACHED} exist).
 */
public final class NinjaSkins {
    private static final int MAX_CACHED = 96; // a megabyte of video memory each
    /** Whatever the player model shows when a look can't be painted. */
    public static final ResourceLocation FALLBACK = Noirm.vanillaId("textures/entity/player/wide/steve.png");

    /** A look being painted, or done, or not possible (both null). */
    private static final class Entry {
        CompletableFuture<SkinPaint.Skin> painting;
        LiveSkin skin;
    }

    private static final Map<String, Entry> SKINS = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Entry> eldest) {
            if (size() <= MAX_CACHED) {
                return false;
            }
            LiveSkin skin = eldest.getValue().skin;
            if (skin != null) {
                skin.release();
                if (skin == newest) {
                    newest = null;
                }
            }
            return true;
        }
    };
    private static int counter;
    /** The newest skin painted: shown for a moment while a new one is on its way. */
    private static LiveSkin newest;

    private NinjaSkins() {}

    /** The skin texture for a look key. */
    public static ResourceLocation texture(String key) {
        if (key.isEmpty()) {
            return FALLBACK;
        }
        LiveSkin skin = skin(key);
        if (skin != null) {
            return skin.texture;
        }
        Entry entry = SKINS.get(key);
        return entry != null && entry.painting != null && newest != null ? newest.texture : FALLBACK;
    }

    /** The painted skin of a look key, or null while it is being painted (or if it can't be). */
    static LiveSkin skin(String key) {
        if (key.isEmpty()) {
            return null;
        }
        Entry entry = SKINS.get(key);
        if (entry == null) {
            entry = new Entry();
            entry.painting = CompletableFuture.supplyAsync(() -> SkinComposer.paint(LookLayers.portrait(NinjaLook.decode(key))), Early.HANDS);
            SKINS.put(key, entry);
        }
        if (entry.painting != null && entry.painting.isDone()) {
            try {
                entry.skin = new LiveSkin(Noirm.id("dynamic/ninja_" + counter++ + "_" + key.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_")), entry.painting.join());
                newest = entry.skin;
            } catch (Exception e) {
                Noirm.LOGGER.warn("Could not paint the ninja skin {}", key, e);
            }
            entry.painting = null;
        }
        return entry.skin;
    }

    /** Starts painting somebody's skin before they are drawn ({@link com.noirm.client.speed.Tailor}). */
    public static void prepare(LivingEntity who, List<CompletableFuture<?>> work) {
        String key = who instanceof SparringNinja ninja ? NinjaLook.drawn(ninja) : who instanceof VillageMerchant merchant ? VillageMerchantRenderer.lookKey(merchant) : "";
        if (!key.isEmpty() && skin(key) == null && SKINS.get(key).painting != null) {
            work.add(SKINS.get(key).painting.exceptionally(e -> null));
        }
    }

    /** Forgets every painted skin (resource reload). */
    static void clear() {
        SKINS.values().forEach(e -> {
            if (e.skin != null) {
                e.skin.release();
            }
        });
        SKINS.clear();
        newest = null;
    }
}
