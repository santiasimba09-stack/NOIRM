package com.noirm.run;

import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.noirm.Noirm;
import com.noirm.data.CodecJsonLoader;
import com.noirm.run.RunSettings.Tier;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;

/**
 * Where each rarity tier starts: {@code data/noirm/run/tiers.json} maps civilian, genin, chunin, jonin and kage to the
 * smallest base share (0–1) an item needs to sit in that tier; anything rarer than Kage is Sage. {@code /reload} applies
 * changes (docs/TUNING.md).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RunTiers {
    private static final Codec<Map<String, Float>> CODEC = Codec.unboundedMap(Codec.STRING, Codec.FLOAT);

    private RunTiers() {}

    @SubscribeEvent
    public static void addReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new CodecJsonLoader<>("run", CODEC, loaded -> {
            Map<String, Float> tiers = loaded.get(Noirm.id("tiers"));
            RunOdds.setThresholds(tiers == null ? RunOdds.DEFAULT_THRESHOLDS : read(tiers::get));
        }));
    }

    /** From the jar's copy (the title screen). */
    static void apply(JsonObject json) {
        RunOdds.setThresholds(read(key -> json.has(key) ? json.get(key).getAsFloat() : null));
    }

    private static float[] read(java.util.function.Function<String, Float> get) {
        float[] out = RunOdds.DEFAULT_THRESHOLDS.clone();
        for (int i = 0; i < out.length; i++) {
            Float v = get.apply(Tier.values()[i].key());
            if (v != null && v >= 0f) {
                out[i] = v;
            }
        }
        return out;
    }
}
