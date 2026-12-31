package com.noirm.workout;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.saveddata.SavedData;

/** The records of the land: who holds each one. Named ninjas hold them at first, and some you only beat much later. */
public final class Records extends SavedData {
    private static final String ID = "noirm_training_records";
    /** What is kept, and what a good, a great and a legendary ninja does. */
    private static final Map<String, float[]> KEPT = new LinkedHashMap<>();

    static {
        KEPT.put("kg_press", new float[] {160f, 1200f, 9000f});
        KEPT.put("kg_deadlift", new float[] {350f, 2600f, 20000f});
        KEPT.put("reps_pushup", new float[] {60f, 180f, 500f});
        KEPT.put("reps_pullup", new float[] {20f, 60f, 150f});
        KEPT.put("run_far", new float[] {1500f, 5000f, 20000f});
        KEPT.put("swim_far", new float[] {150f, 600f, 2500f});
        KEPT.put("climb_high", new float[] {25f, 70f, 160f});
        KEPT.put("wooden_man", new float[] {20f, 60f, 140f});
        KEPT.put("thrown", new float[] {60f, 600f, 5000f});
    }

    public record Held(String who, float value, boolean player) {}

    private final Map<String, Held> held = new LinkedHashMap<>();

    public static Records of(ServerLevel level) {
        Records r = level.getServer().overworld().getDataStorage().computeIfAbsent(Records::load, Records::new, ID);
        if (r.held.isEmpty()) {
            RandomSource random = RandomSource.create(level.getServer().overworld().getSeed() ^ 0x57A0L);
            float strongest = random.nextFloat();
            KEPT.forEach((key, at) -> {
                // the bars and the throw go together: one age is stronger than another
                float roll = key.startsWith("kg_") || key.equals("thrown") ? strongest : random.nextFloat();
                float value = roll < 0.45f ? at[0] : roll < 0.85f ? at[1] : at[2];
                r.held.put(key, new Held(com.noirm.creator.NinjaNames.random(random, random.nextInt(3) == 0), Math.round(value * (0.85f + 0.4f * random.nextFloat())), false));
            });
            r.setDirty();
        }
        return r;
    }

    public Map<String, Held> held() {
        return java.util.Collections.unmodifiableMap(held);
    }

    /** Somebody did {@code value}: do they hold it now? */
    static boolean offer(Player player, String key, float value) {
        if (!KEPT.containsKey(key) || !(player.level() instanceof ServerLevel level)) {
            return false;
        }
        Records r = of(level);
        Held now = r.held.get(key);
        if (now != null && value <= now.value()) {
            return false;
        }
        boolean new_ = now == null || !now.player() || !now.who().equals(player.getScoreboardName());
        r.held.put(key, new Held(player.getScoreboardName(), value, true));
        r.setDirty();
        if (new_) {
            level.getServer().getPlayerList().broadcastSystemMessage(net.minecraft.network.chat.Component.translatable("message.noirm.record.land", player.getDisplayName(),
                    net.minecraft.network.chat.Component.translatable("record.noirm." + key), now == null ? "" : now.who()).withStyle(net.minecraft.ChatFormatting.GOLD), false);
            com.noirm.economy.Ryo.give(player, Math.min(5000, 200 + (int) (value * 0.2f)));
        }
        return new_;
    }

    private static Records load(CompoundTag tag) {
        Records r = new Records();
        CompoundTag all = tag.getCompound("Held");
        for (String key : all.getAllKeys()) {
            CompoundTag one = all.getCompound(key);
            r.held.put(key, new Held(one.getString("Who"), one.getFloat("Value"), one.getBoolean("Player")));
        }
        return r;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        CompoundTag all = new CompoundTag();
        held.forEach((key, h) -> {
            CompoundTag one = new CompoundTag();
            one.putString("Who", h.who());
            one.putFloat("Value", h.value());
            one.putBoolean("Player", h.player());
            all.put(key, one);
        });
        tag.put("Held", all);
        return tag;
    }
}
