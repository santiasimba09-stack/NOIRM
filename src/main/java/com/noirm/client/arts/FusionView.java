package com.noirm.client.arts;

import com.noirm.arts.ArtsSync;
import com.noirm.arts.FusionTrial;
import com.noirm.clan.Nature;
import com.noirm.client.ArtsScreens;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.List;

/** What the screens say about a fusion under way. */
final class FusionView {
    private FusionView() {}

    static void open(Nature nature) {
        Minecraft.getInstance().setScreen(new FusionScreen(nature));
    }

    /** How far the whole fusion is, 0..1. */
    static float done(ArtsSync arts) {
        if (arts.trialNature() < 0) {
            return 0;
        }
        List<FusionTrial.Stage> stages = FusionTrial.stages(Nature.values()[arts.trialNature()]);
        float all = 0, have = 0;
        for (int i = 0; i < stages.size(); i++) {
            all += stages.get(i).needed();
            have += i < arts.trialStage() ? stages.get(i).needed() : i == arts.trialStage() ? Math.min(arts.trialProgress(), stages.get(i).needed()) : 0;
        }
        return have / all;
    }

    /** Ticks until the chakra has settled. */
    static long rest(ArtsSync arts) {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null || arts.trialNature() < 0 ? 0 : Math.max(0, arts.trialRest() - mc.level.getGameTime());
    }

    static Component waiting(ArtsSync arts) {
        long left = rest(arts);
        return left <= 0 ? Component.translatable("screen.noirm.fusion.ready") : Component.translatable("screen.noirm.fusion.resting", time(left));
    }

    static String time(long ticks) {
        return ticks / 1200 + ":" + String.format("%02d", ticks / 20 % 60);
    }

    static MutableComponent name(FusionTrial.Stage stage) {
        MutableComponent name = Component.translatable(FusionTrial.stepKey(stage));
        return stage.part() == null ? name : name.append(" ").append(stage.part().japanese());
    }
}
