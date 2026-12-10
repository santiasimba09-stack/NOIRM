package com.noirm.science;

import com.mojang.serialization.Codec;
import com.noirm.Noirm;
import com.noirm.data.CodecJsonLoader;
import com.noirm.entity.MasterNinja;
import com.noirm.master.ApprenticeRecord;
import com.noirm.master.Apprentices;
import com.noirm.player.ShinobiData;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * What masters think of tech training (docs/WAVE_SCIENCE.md), from {@code data/noirm/science/tech_views.json}
 * ({@code "views": {"might_guy": "scorn", ...}}). Any tech training (a sim fight, a drug, a lab machine, a gauge
 * reading, the suit or the drain band) sets a "last tech" time ({@link ScienceData#usedTech}). Talking to a master within
 * {@link #WINDOW} ticks of it, once a day: one who scorns tech takes {@code 4} bond, one who frowns {@code 2}, one who
 * likes it gives {@code 1}, each with a line. One who shrugs says nothing. The classic masters (no apprenticeship, so no
 * bond: Might Guy, the stone hermit, Tsubaki, Rensai, Shibi) react through {@link #classicTalk}: one who scorns or
 * frowns won't teach you for the rest of the day (a grudge on the lesson list); one who likes it only says so.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class TechViews {
    /** How long tech training is "fresh" (3 days). */
    public static final long WINDOW = 24000L * 3;
    private static final String DAY_FLAG = "tech_day";
    private static final Codec<Map<String, Map<String, String>>> CODEC = Codec.unboundedMap(Codec.STRING, Codec.unboundedMap(Codec.STRING, Codec.STRING));

    /** A master's view, with its bond change. */
    public enum View {
        SCORN(-4f), FROWN(-2f), SHRUG(0f), LIKES(1f);

        public final float bond;

        View(float bond) {
            this.bond = bond;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static View byKey(String key) {
            for (View v : values()) {
                if (v.key().equals(key)) {
                    return v;
                }
            }
            return null;
        }
    }

    private static volatile Map<String, View> views = Map.of();

    private TechViews() {}

    /** Hooks the master talk (called once from {@link Science#register}). */
    public static void init() {
        Apprentices.talkListeners.add(TechViews::onTalk);
    }

    /** A master's view (by master id path: "might_guy"); {@link View#SHRUG} if none is set. */
    public static View view(String master) {
        return views.getOrDefault(master, View.SHRUG);
    }

    public static Map<String, View> all() {
        return views;
    }

    /** A classic master (no apprenticeship) was talked to ({@code MasterNinja}): the canon ones react through the talk hook. */
    public static void classicTalk(ServerPlayer player, MasterNinja master) {
        if (master.masterId() == null || Apprentices.isCanon(master.definition())) {
            return;
        }
        com.noirm.player.ShinobiCapability.get(player).ifPresent(data ->
                react(player, master.masterId(), data, Apprentices.record(data, master.masterId())));
    }

    /** The talk hook: never takes the talk over, only reacts. */
    static boolean onTalk(ServerPlayer player, MasterNinja master, ShinobiData data, ApprenticeRecord rec) {
        react(player, master.masterId(), data, rec);
        return false;
    }

    /** Applies the master's view if tech training is fresh. Returns the bond change (0 if nothing happened). */
    public static float react(ServerPlayer player, ResourceLocation id, ShinobiData data, ApprenticeRecord rec) {
        if (id == null) {
            return 0f;
        }
        View view = view(id.getPath());
        long now = player.level().getGameTime();
        long day = Apprentices.day(player.level());
        if (view == View.SHRUG || now - ScienceData.lastTech(player) > WINDOW || String.valueOf(day).equals(rec.flag(DAY_FLAG))) {
            return 0f;
        }
        rec.setFlag(DAY_FLAG, day);
        if (Apprentices.isCanon(com.noirm.master.MasterData.get(id))) {
            Apprentices.addBond(player, data, id, view.bond);
        } else if (view.bond < 0f) {
            rec.grudgeUntil = Math.max(rec.grudgeUntil, day + 1); // a classic master has no bond: he won't teach you today
            data.markDirty();
        }
        String what = ScienceData.lastTechWhat(player);
        int n = 1 + player.getRandom().nextInt(3);
        Apprentices.say(player, id, Component.translatable("science.noirm.view." + view.key() + "." + n,
                Component.translatable("science.noirm.tech." + (what.isEmpty() ? "gauge" : what))));
        return view.bond;
    }

    private static void accept(Map<ResourceLocation, Map<String, Map<String, String>>> files) {
        Map<String, View> out = new HashMap<>();
        for (Map<String, Map<String, String>> file : files.values()) {
            for (Map.Entry<String, String> e : file.getOrDefault("views", Map.of()).entrySet()) {
                View v = View.byKey(e.getValue());
                if (v != null) {
                    out.put(e.getKey(), v);
                }
            }
        }
        views = Map.copyOf(out);
    }

    @SubscribeEvent
    public static void addReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new CodecJsonLoader<>("science", CODEC, TechViews::accept));
    }
}
