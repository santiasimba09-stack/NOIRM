package com.noirm.wear;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.noirm.Noirm;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

/** Which weapons hang where on the body ({@code assets/noirm/wear/carry.json}, written by {@code tools/weapongen/gen_3d.py}). */
public final class Carry {
    private static final String FILE = "/assets/" + Noirm.MOD_ID + "/wear/carry.json";
    private static final WearSlot[] HIPS_FIRST = {WearSlot.LEFT_HIP, WearSlot.RIGHT_HIP, WearSlot.BACK}, BACK_FIRST = {WearSlot.BACK, WearSlot.LEFT_HIP, WearSlot.RIGHT_HIP};
    private static Map<String, Way> ways;

    /**
     * How one weapon is carried.
     *
     * @param at     "back", "hip", "both" (either), or "hand": never hung on the body
     * @param tip    how far it reaches from the hand, in blocks
     * @param butt   how far its other end reaches
     * @param sheath the model of its sheath, or ""
     * @param body   the model it has while it hangs there (a folded fan), or "" for its own
     */
    public record Way(String at, float tip, float butt, String sheath, String body) {
        public boolean hangs() {
            return !at.equals("hand");
        }

        public boolean goes(WearSlot slot) {
            return hangs() && (slot == WearSlot.BACK ? !at.equals("hip") : (slot == WearSlot.LEFT_HIP || slot == WearSlot.RIGHT_HIP) && !at.equals("back"));
        }

        /** Two hands or a big arm: swung, drawn and watched differently. */
        public boolean big() {
            return tip + butt > 1.95f;
        }
    }

    private Carry() {}

    /** How this weapon is carried, or null if it isn't one that hangs on the body. */
    public static Way way(ItemStack stack) {
        Way way = shape(stack);
        return way == null || !way.hangs() ? null : way;
    }

    /** The same for every solid weapon, also the ones that stay in the hand or the pouch; null for anything else. */
    public static synchronized Way shape(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id.getNamespace().equals(Noirm.MOD_ID) ? ways().get(id.getPath()) : null;
    }

    public static synchronized Map<String, Way> ways() {
        if (ways == null) {
            ways = load();
        }
        return ways;
    }

    /** Where it goes by itself, or null if it isn't carried on the body. */
    public static WearSlot place(ItemStack stack) {
        Way way = way(stack);
        return way == null ? null : way.at.equals("back") ? WearSlot.BACK : WearSlot.LEFT_HIP;
    }

    public static boolean fits(ItemStack stack, WearSlot slot) {
        Way way = way(stack);
        return way != null && way.goes(slot);
    }

    /**
     * Where the weapons of somebody's hotbar hang while they aren't in the hand: whatever finds a free place, the first ones first. The one in the hand
     * has its place too (its sheath stays there).
     */
    public static Map<WearSlot, ItemStack> hang(Player player, WardrobeData data) {
        Map<WearSlot, ItemStack> out = new EnumMap<>(WearSlot.class);
        for (int i = 0; i <= 9; i++) {
            ItemStack stack = i < 9 ? player.getInventory().getItem(i) : player.getOffhandItem();
            Way way = way(stack);
            if (way == null) {
                continue;
            }
            for (WearSlot slot : way.tip > 1.25f && way.sheath.isEmpty() ? BACK_FIRST : HIPS_FIRST) {
                if (way.goes(slot) && data.get(slot).isEmpty() && !out.containsKey(slot)) {
                    out.put(slot, stack);
                    break;
                }
            }
        }
        return out;
    }

    private static Map<String, Way> load() {
        Map<String, Way> out = new HashMap<>();
        try (InputStream in = Carry.class.getResourceAsStream(FILE)) {
            for (Map.Entry<String, JsonElement> e : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().entrySet()) {
                JsonObject o = e.getValue().getAsJsonObject();
                out.put(e.getKey(), new Way(o.get("at").getAsString(), o.get("tip").getAsFloat(), o.get("butt").getAsFloat(),
                        o.has("sheath") ? o.get("sheath").getAsString() : "", o.has("body") ? o.get("body").getAsString() : ""));
            }
        } catch (Exception e) {
            throw new IllegalStateException("Could not read " + FILE, e);
        }
        return out;
    }
}
