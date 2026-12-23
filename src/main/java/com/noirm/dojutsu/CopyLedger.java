package com.noirm.dojutsu;

import com.noirm.clan.Nature;
import com.noirm.combat.CombatData;
import com.noirm.config.NoirmConfig;
import com.noirm.dojutsu.EyeGrowth.Seen;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.JutsuBook;
import com.noirm.jutsu.JutsuData;
import com.noirm.jutsu.JutsuDefinition;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.traits.ClanJutsu;
import com.noirm.traits.Perk;
import com.noirm.traits.Perks;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * Copying with the Sharingan, and the ledger of everything it has seen (docs/WAVE_SHARINGAN.md). An ordinary jutsu is
 * copied at first sight (★1; three watches make it ★2), a clan's secret takes longer, a kekkei genkai much longer. What
 * your chakra can't mould (a nature you lack) is only <em>seen</em>: it becomes yours the moment you gain the nature.
 * Moves of taijutsu are written down too, from the first tomoe.
 */
public final class CopyLedger {
    /** Watches before a jutsu is yours. */
    public static final int WATCHES = 1, WATCHES_SECRET = 5, WATCHES_KEKKEI = 12;
    /** Watches (counted from the first) that make a copy ★2. */
    public static final int WATCHES_FOR_TWO_STARS = 3;
    /** With the eyes open, watching a style is this much likelier to teach it. */
    public static final float STYLE_FACTOR = 5f;
    /** Copies for each title in the ledger. */
    public static final int[] TITLES = {10, 25, 50, 100};
    /** How far a clan's ninjas notice their secret being taken. */
    public static final double SECRET_ANGER_RANGE = 24;

    public enum Kind { ORDINARY, SECRET, KEKKEI, NEVER }

    private CopyLedger() {}

    /** What it takes to copy {@code id}. */
    public static Kind kind(ResourceLocation id, JutsuDefinition def) {
        if (def == null || Mangekyo.isMangekyoJutsu(id) || com.noirm.workshop.JutsuDesign.isCreation(id) || def.isAburame()
                || def.requires().map(r -> !"sharingan".equals(r.dojutsu()) && !"gate".equals(r.dojutsu())).orElse(false)) {
            return Kind.NEVER; // another eye's, a beast's, a hound's: nothing hands and chakra alone can repeat
        }
        if (def.nature().map(n -> !n.isBasic()).orElse(false)) {
            return Kind.KEKKEI;
        }
        return ClanJutsu.isClanJutsu(id) ? Kind.SECRET : Kind.ORDINARY;
    }

    /** Watches {@code player} needs to copy {@code id}. */
    public static int needed(Player player, Kind kind) {
        return switch (kind) {
            case ORDINARY -> WATCHES;
            case SECRET -> WATCHES_SECRET;
            case KEKKEI -> TomoeTree.rank(player, EyeGrowth.Branch.INSIGHT) >= 4 ? WATCHES_KEKKEI / 2 : WATCHES_KEKKEI;
            case NEVER -> Integer.MAX_VALUE;
        };
    }

    /** Can this body mould it? Its nature, or every nature a kekkei genkai is made of. */
    public static boolean canMould(ShinobiData data, JutsuDefinition def) {
        Nature nature = def.nature().orElse(null);
        if (nature == null || data.identity().affinity(nature) > 0) {
            return true;
        }
        if (nature.isBasic()) {
            return false;
        }
        for (Nature part : nature.components()) {
            if (data.identity().affinity(part) <= 0) {
                return false;
            }
        }
        return true;
    }

    /** The tomoe it takes: 1 for a taijutsu technique, 3 for anything else (2 with Kakashi's lesson). */
    public static int tomoeFor(Player watcher, ResourceLocation id) {
        if (com.noirm.jutsu.JutsuCaster.isTaijutsu(id)) {
            return 1;
        }
        return com.noirm.master.MasterPerks.has(watcher, com.noirm.master.MasterPerks.COPY_MASTERY) ? Sharingan.COPY_STAGE - 1 : Sharingan.COPY_STAGE;
    }

    /** {@code watcher}'s open eyes followed {@code caster} using {@code id}. True if it became theirs just now. */
    public static boolean watch(Player watcher, LivingEntity caster, ResourceLocation id) {
        JutsuDefinition def = JutsuData.get(id);
        Kind kind = kind(id, def);
        ShinobiData data = ShinobiCapability.get(watcher).orElse(null);
        if (data == null || kind == Kind.NEVER || Sharingan.activeStage(watcher) < tomoeFor(watcher, id)
                || caster instanceof Player && !NoirmConfig.EYES_COPY_PLAYERS.get() || !Sharingan.isWatching(watcher, caster)) {
            return false;
        }
        JutsuBook book = data.jutsu();
        if (book.knows(id) && !book.isCopied(id)) {
            return false; // learned the honest way already
        }
        Seen line = data.eyes().growth().note(id.toString(), false, caster.getName().getString(), watcher.level().getDayTime() / 24000L);
        if (line == null) {
            return false;
        }
        boolean first = line.watches == 0;
        line.watches += TomoeTree.rank(watcher, EyeGrowth.Branch.INSIGHT) >= 3 ? 2 : 1;
        data.markDirty();
        if (first) {
            com.noirm.master.Apprentices.progress(watcher, "copy", 1f); // Kakashi's copying lessons: seeing through it counts
        }
        if (book.knows(id)) {
            secondStar(watcher, data, id, line);
            return false;
        }
        int needed = needed(watcher, kind);
        if (line.watches < needed) {
            watcher.displayClientMessage(Component.translatable("message.noirm.sharingan.studying", Sharingan.jutsuName(id), line.watches, needed)
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (!canMould(data, def)) {
            if (first || line.watches == needed) {
                watcher.displayClientMessage(Component.translatable("message.noirm.sharingan.seen", Sharingan.jutsuName(id),
                        natureNames(def.nature().orElseThrow())).withStyle(ChatFormatting.DARK_RED), false);
            }
            return false;
        }
        boolean copied = copy(watcher, data, id, line);
        if (copied && kind == Kind.SECRET) {
            anger(watcher, id);
        }
        return copied;
    }

    private static boolean copy(Player player, ShinobiData data, ResourceLocation id, Seen line) {
        if (!data.jutsu().learn(id, true)) {
            return false;
        }
        line.copied = true;
        data.jutsu().addXp(id, JutsuBook.xpForLevel(1));
        secondStar(player, data, id, line);
        data.jutsu().equipIfRoom(id);
        data.markPowersDirty();
        player.displayClientMessage(Component.translatable("message.noirm.sharingan.copied", Sharingan.jutsuName(id)), false);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1f, 1.4f);
        title(player, data);
        return true;
    }

    private static void secondStar(Player player, ShinobiData data, ResourceLocation id, Seen line) {
        int two = JutsuBook.xpForLevel(2);
        if (data.jutsu().xp(id) < two && (line.watches >= WATCHES_FOR_TWO_STARS || Perks.has(player, Perk.PHOTOGRAPHIC_MEMORY))) {
            data.jutsu().addXp(id, two - data.jutsu().xp(id));
            data.markPowersDirty();
            player.displayClientMessage(Component.translatable("message.noirm.sharingan.two_stars", Sharingan.jutsuName(id)).withStyle(ChatFormatting.RED), true);
        }
    }

    /** A new title for the count of copies, on the very copy that reaches it. */
    private static void title(Player player, ShinobiData data) {
        int copies = data.eyes().growth().copies();
        for (int i = 0; i < TITLES.length; i++) {
            if (copies == TITLES[i]) {
                player.displayClientMessage(Component.translatable("message.noirm.sharingan.title", Component.translatable("title.noirm.copy." + i), copies)
                        .withStyle(ChatFormatting.GOLD), false);
            }
        }
    }

    /** The title for {@code copies} copies, or -1. */
    public static int titleFor(int copies) {
        int title = -1;
        for (int i = 0; i < TITLES.length; i++) {
            if (copies >= TITLES[i]) {
                title = i;
            }
        }
        return title;
    }

    /** Ninjas of the clan whose secret was taken in front of them turn on the thief. */
    private static void anger(Player thief, ResourceLocation id) {
        boolean seen = false;
        for (SparringNinja ninja : thief.level().getEntitiesOfClass(SparringNinja.class, thief.getBoundingBox().inflate(SECRET_ANGER_RANGE),
                n -> n.isAlive() && !thief.getUUID().equals(n.leaderId()) && ClanJutsu.of(n.clanId()).contains(id) && n.hasLineOfSight(thief))) {
            ninja.setTarget(thief);
            seen = true;
        }
        if (seen) {
            thief.displayClientMessage(Component.translatable("message.noirm.sharingan.secret_taken").withStyle(ChatFormatting.DARK_RED), false);
        }
    }

    /** What was only seen, and can now be moulded, becomes yours. */
    public static void unlockSeen(Player player, ShinobiData data) {
        for (Seen line : data.eyes().growth().ledger()) {
            if (line.move || line.copied) {
                continue;
            }
            ResourceLocation id = ResourceLocation.tryParse(line.id);
            JutsuDefinition def = id == null ? null : JutsuData.get(id);
            Kind kind = kind(id, def);
            if (kind == Kind.NEVER || data.jutsu().knows(id) || line.watches < needed(player, kind) || !canMould(data, def)) {
                continue;
            }
            copy(player, data, id, line);
            return; // one at a time: each gets its message
        }
    }

    /** {@code watcher}'s open eyes followed a move of taijutsu land. */
    public static void watchMove(Player watcher, LivingEntity fighter, ResourceLocation move) {
        ShinobiData data = ShinobiCapability.get(watcher).orElse(null);
        if (data == null || move == null || CombatData.move(move) == null || Sharingan.activeStage(watcher) < 1
                || !Sharingan.isWatching(watcher, fighter)) {
            return;
        }
        Seen line = data.eyes().growth().note(move.toString(), true, fighter.getName().getString(), watcher.level().getDayTime() / 24000L);
        if (line != null) {
            line.watches++;
            if (!line.copied) {
                line.copied = true;
                data.markDirty();
                title(watcher, data);
            }
        }
    }

    private static Component natureNames(Nature nature) {
        if (nature.isBasic()) {
            return Component.translatable(nature.translationKey());
        }
        var text = Component.empty();
        boolean more = false;
        for (Nature part : Nature.values()) { // in the order of the tree
            if (nature.components().contains(part)) {
                text.append(more ? " + " : "").append(Component.translatable(part.translationKey()));
                more = true;
            }
        }
        return text;
    }
}
