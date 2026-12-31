package com.noirm.wear;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.noirm.Noirm;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Which weapons hang where on the body ({@code assets/noirm/wear/carry.json}, written by {@code tools/weapongen/gen_3d.py}). */
public final class Carry {
    private static final String FILE = "/assets/" + Noirm.MOD_ID + "/wear/carry.json";
    private static Map<String, Way> ways;

    /**
     * How one weapon is carried.
     *
     * @param back   it hangs across the back (big things); otherwise on a hip
     * @param both   it may hang in either place
     * @param sheath it has a sheath of its own (a model named after it)
     */
    public record Way(boolean back, boolean both, boolean sheath) {}

    private Carry() {}

    public static synchronized Way way(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        if (ways == null) {
            ways = load();
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id.getNamespace().equals(Noirm.MOD_ID) ? ways.get(id.getPath()) : null;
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
        return way == null ? null : way.back ? WearSlot.BACK : WearSlot.LEFT_HIP;
    }

    public static boolean fits(ItemStack stack, WearSlot slot) {
        Way way = way(stack);
        return way != null && (slot == WearSlot.BACK ? way.back || way.both : (slot == WearSlot.LEFT_HIP || slot == WearSlot.RIGHT_HIP) && (!way.back || way.both));
    }

    private static Map<String, Way> load() {
        Map<String, Way> out = new HashMap<>();
        try (InputStream in = Carry.class.getResourceAsStream(FILE)) {
            for (Map.Entry<String, JsonElement> e : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().entrySet()) {
                JsonObject o = e.getValue().getAsJsonObject();
                String at = o.get("at").getAsString();
                out.put(e.getKey(), new Way(at.equals("back"), at.equals("both"), o.has("sheath") && o.get("sheath").getAsBoolean()));
            }
        } catch (Exception e) {
            throw new IllegalStateException("Could not read " + FILE, e);
        }
        return out;
    }
}
