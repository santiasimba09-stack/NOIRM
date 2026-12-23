package com.noirm.clanlife;

import com.noirm.Noirm;
import com.noirm.dojutsu.EyeData;
import com.noirm.dojutsu.Sharingan;
import com.noirm.heart.Asks;
import com.noirm.jutsu.JutsuData;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmBlocks;
import com.noirm.sound.NoirmSounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;

/**
 * What stands on the stone under the Naka shrine, and what it gives to whoever can read it: the clan's story (one tomoe),
 * its fire (two), the two techniques that cost an eye (three), what the guardian is (a Mangekyō) and a hint of what lies
 * past the clan's own eyes (an Eternal one).
 */
public final class NakaLore {
    public static final int STORY = 0, FIRE = 1, FORBIDDEN = 2, GUARDIAN = 3, RIPPLES = 4, CHAPTERS = 5;
    /** Reading the guardian's chapter: a Susanoo grows this much faster from then on. */
    public static final float GUARDIAN_GROWTH = 1.5f;
    /** The stone shows another fire once this many days have passed. */
    public static final int FIRE_DAYS = 3;
    private static final double REACH = 8;
    private static final List<ResourceLocation> FIRES = List.of(Noirm.id("katon/great_fireball"), Noirm.id("katon/phoenix_flower"), Noirm.id("katon/fire_stream"),
            Noirm.id("katon/fire_dragon"), Noirm.id("katon/dragon_flame_caterwaul"), Noirm.id("katon/majestic_destroyer_flame"));

    private NakaLore() {}

    /** The highest chapter {@code eyes} can read, or -1 (1-3 tomoe, a Mangekyō, an Eternal one). */
    public static int deepest(EyeData eyes) {
        return deepest(eyes.sharinganStage(), eyes.hasMangekyo(), eyes.isEternal());
    }

    public static int deepest(int tomoe, boolean mangekyo, boolean eternal) {
        return eternal ? RIPPLES : mangekyo ? GUARDIAN : Math.min(tomoe, 3) - 1;
    }

    /** {@code player} followed the lines of {@code chapter}; true if the stone gave it to them. */
    public static boolean read(ServerPlayer player, BlockPos stone, int chapter) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null || chapter < 0 || chapter > deepest(data.eyes()) || Sharingan.activeStage(player) <= 0
                || !player.level().getBlockState(stone).is(NoirmBlocks.NAKA_TABLET.get()) || stone.distSqr(player.blockPosition()) > REACH * REACH) {
            return false;
        }
        boolean first = !data.eyes().growth().hasRead(chapter);
        data.eyes().growth().read(chapter);
        List<Component> text = new ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            text.add(Component.translatable("clan.noirm.tablet." + chapter + "." + i));
        }
        if (chapter == FIRE) {
            text.add(fire(player, data));
        } else if (chapter == FORBIDDEN) {
            boolean one = data.jutsu().learn(com.noirm.dojutsu.Izanagi.JUTSU, false), two = data.jutsu().learn(com.noirm.dojutsu.Izanami.JUTSU, false);
            text.add(Component.translatable(one || two ? "clan.noirm.tablet.forbidden" : "clan.noirm.tablet.known").withStyle(s -> s.withColor(0xE2604F)));
        } else if (chapter == GUARDIAN) {
            text.add(Component.translatable("clan.noirm.tablet.guardian").withStyle(s -> s.withColor(0xE2604F)));
        }
        if (first) {
            Sharingan.addXp(player, data, 60 + 60 * chapter);
        }
        data.markPowersDirty();
        player.level().playSound(null, stone, NoirmSounds.SHARINGAN.get(), SoundSource.BLOCKS, 0.7f, 0.55f);
        Asks.ask(player, Asks.Mood.UCHIHA, Component.translatable("clan.noirm.tablet." + chapter), text,
                List.of(Component.translatable("clan.noirm.tablet.look_away")), answer -> {});
        return true;
    }

    private static Component fire(ServerPlayer player, ShinobiData data) {
        long day = player.level().getDayTime() / 24000L;
        if (day - data.eyes().growth().fireDay() < FIRE_DAYS) {
            return Component.translatable("clan.noirm.tablet.fire_later").withStyle(ChatFormatting.DARK_GRAY);
        }
        for (ResourceLocation id : FIRES) {
            if (JutsuData.get(id) != null && data.jutsu().learn(id, false)) {
                data.eyes().growth().setFireDay(day);
                return Component.translatable("clan.noirm.tablet.fire", Sharingan.jutsuName(id)).withStyle(s -> s.withColor(0xE2604F));
            }
        }
        return Component.translatable("clan.noirm.tablet.known").withStyle(ChatFormatting.DARK_GRAY);
    }
}
