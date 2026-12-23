package com.noirm.clan;

import com.noirm.dojutsu.Byakugan;
import com.noirm.jutsu.JutsuData;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Joining a clan: stats, natures, starting jutsu. */
public final class ClanSystem {
    private ClanSystem() {}

    /**
     * Makes the player a member of {@code clan}: resets their stats to the clan's, gives its
     * natures and the starter jutsu for them, and fills the loadout. Previous jutsu and Sharingan
     * progress are cleared (this is for new characters and the test command).
     */
    public static void assign(Player player, ShinobiData data, Clan clan) {
        assign(player, data, clan, null, null);
    }

    /**
     * Makes the player a child of a rolled bloodline (docs/WAVE_UNIQUE.md Part A): as {@link #assign(Player,
     * ShinobiData, Clan)} with the dominant clan, but the natures, traits and perks are the bloodline's.
     * {@code blood} null (or {@code second} null with a pure blood) is a single clan exactly as its file says.
     */
    public static void assign(Player player, ShinobiData data, Clan clan, Bloodline blood, Clan second) {
        ClanIdentity identity = data.identity();
        if (blood == null) {
            identity.setFrom(clan);
        } else {
            identity.setFrom(blood, clan, second);
        }
        java.util.Map<String, Float> bloodPerks = identity.perks();
        data.setMaxChakra(ShinobiData.DEFAULT_MAX_CHAKRA + (identity.has(ClanTrait.DEEP_RESERVES) ? 30 : 0));
        data.training().setAppliedChakraBonus(0f); // the Reserves bonus is re-added next tick
        data.setVitality(ShinobiData.DEFAULT_STAT);
        data.setReserves(ShinobiData.DEFAULT_STAT);
        data.setMaxStamina(ShinobiData.DEFAULT_MAX_STAMINA + (identity.has(ClanTrait.ENDURANCE) ? 30 : 0));
        data.talents().setAppliedStamina(0f); // the blood's stamina bonus is re-added next tick
        data.setSpeed(ShinobiData.DEFAULT_STAT + clan.speedBonus() + (identity.has(ClanTrait.SWIFT) ? 3 : 0));
        data.setTaijutsu(ShinobiData.DEFAULT_STAT + clan.taijutsuBonus() + (identity.has(ClanTrait.FIERCE) ? 3 : 0));
        data.setControl(ShinobiData.DEFAULT_STAT);
        data.setWillpower(ShinobiData.DEFAULT_STAT);
        data.setDurability(ShinobiData.DEFAULT_STAT);
        com.noirm.traits.PerkEvents.addStartStats(data, bloodPerks, java.util.List.of()); // the blood's starting stats
        data.talents().setVersion(com.noirm.traits.TalentData.CURRENT); // talents are rolled by the creator, not here
        data.refill();
        data.eyes().setSharinganStage(0);
        data.eyes().setSharinganXp(0);
        data.eyes().setByakugan(identity.hasByakugan());
        data.eyes().setActive(false);

        data.jutsu().clear();
        List<ResourceLocation> starters = new ArrayList<>();
        identity.natures().entrySet().stream()
                .sorted(Map.Entry.<Nature, Float>comparingByValue(Comparator.reverseOrder()))
                .forEach(e -> starters.addAll(JutsuData.startersFor(e.getKey())));
        starters.addAll(JutsuData.startersFor(null));
        if (identity.hasByakugan()) {
            starters.addAll(Byakugan.BORN_WITH);
        }
        starters.addAll(identity.clanJutsu()); // the clan's secret techniques (a second clan's too, docs/WAVE_UNIQUE.md)
        // The clan's own fighting style (Hyuga: Gentle Fist, Akimichi: Sumo, Might: Leaf Hurricane).
        clan.style().ifPresent(style -> com.noirm.combat.StyleSystem.grant(player,
                style.contains(":") ? new ResourceLocation(style) : com.noirm.Noirm.id(style)));
        for (ResourceLocation id : starters) {
            data.jutsu().learn(id, false);
            data.jutsu().equipIfRoom(id);
        }
        data.markDirty();
        data.markPowersDirty();
    }

    /** "You were born into the … clan" plus natures and traits, for chat. */
    public static Component describe(ClanIdentity identity) {
        MutableComponent text = Component.translatable("message.noirm.clan.member",
                Component.literal(identity.clanName()).withStyle(identity.isCanon() ? ChatFormatting.RED : ChatFormatting.GOLD));
        if (!identity.isPure()) { // two clans: which parent is which, the sleeping blood, a special (docs/WAVE_UNIQUE.md)
            text.append("\n").append(Component.translatable("message.noirm.bloodline.mixed",
                    Component.literal(identity.secondClanName()).withStyle(identity.isSecondCanon() ? ChatFormatting.RED : ChatFormatting.GOLD),
                    Component.translatable(identity.lineage().fatherDominant() ? "bloodline.noirm.father" : "bloodline.noirm.mother")));
            if (identity.hasDormant()) {
                text.append("\n").append(Component.translatable("message.noirm.bloodline.dormant",
                        Bloodlines.kekkeiName(identity.lineage().dormantKekkei())).withStyle(ChatFormatting.DARK_PURPLE));
            }
            if (!identity.lineage().special().isEmpty()) {
                text.append("\n").append(Component.translatable("message.noirm.bloodline.special",
                        Component.translatable("bloodline.noirm.special." + identity.lineage().special())).withStyle(ChatFormatting.GOLD));
            }
            if (identity.lineage().rarePair()) {
                text.append("\n").append(Component.translatable("message.noirm.bloodline.rare").withStyle(ChatFormatting.DARK_RED));
            }
        }
        text.append("\n").append(Component.translatable("message.noirm.clan.natures", natures(identity)));
        MutableComponent traits = Component.empty();
        boolean first = true;
        for (ClanTrait trait : identity.traits()) {
            if (!first) {
                traits.append(", ");
            }
            traits.append(Component.translatable(trait.translationKey()).withStyle(ChatFormatting.AQUA));
            first = false;
        }
        text.append("\n").append(Component.translatable("message.noirm.clan.traits", traits));
        if (!identity.perks().isEmpty()) {
            text.append("\n").append(Component.translatable("message.noirm.clan.blood", com.noirm.traits.Perks.inline(identity.perks())));
        }
        if (!identity.clanJutsu().isEmpty()) {
            text.append("\n").append(Component.translatable("message.noirm.clan.clan_jutsu", com.noirm.traits.Perks.jutsuNames(identity.clanJutsu())));
        }
        if (identity.hasSharingan()) {
            text.append("\n").append(Component.translatable("message.noirm.clan.sharingan_blood").withStyle(ChatFormatting.DARK_RED));
        }
        if (identity.hasByakugan()) {
            text.append("\n").append(Component.translatable("message.noirm.clan.byakugan_blood").withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        return text;
    }

    public static Component natures(ClanIdentity identity) {
        MutableComponent text = Component.empty();
        boolean first = true;
        for (Map.Entry<Nature, Float> entry : identity.natures().entrySet()) {
            if (!first) {
                text.append(", ");
            }
            String strength = entry.getValue() >= Clan.PRIMARY_AFFINITY ? "nature.noirm.strength.primary"
                    : entry.getValue() >= Clan.SECONDARY_AFFINITY ? "nature.noirm.strength.secondary" : "nature.noirm.strength.trained";
            text.append(Component.translatable(entry.getKey().translationKey()).withStyle(s -> s.withColor(entry.getKey().color())))
                    .append(" (").append(Component.translatable(strength)).append(")");
            first = false;
        }
        return text;
    }
}
