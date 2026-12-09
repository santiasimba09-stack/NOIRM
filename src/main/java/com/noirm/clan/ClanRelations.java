package com.noirm.clan;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noirm.Noirm;
import com.noirm.entity.SparringNinja;
import com.noirm.player.ShinobiCapability;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.StringRepresentable;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.Reader;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * How clans stand with each other: {@code data/noirm/clan_relations.json} (format in docs/CLANS.md "Clan relations").
 * Rivals hit each other a little harder, a grudge hits harder one way (Chinoike → Uchiha), kin are recorded for the
 * Bloodlines wave (rare pairs, half-blood specials), and a partnership fights better side by side (Ino–Shika–Chō).
 * Read by {@code traits.PerkEvents} on every hit; {@code /reload} applies changes.
 */
public final class ClanRelations {
    public static final ResourceLocation FILE = Noirm.id("clan_relations.json");

    public enum Kind implements StringRepresentable {
        /** Both ways: {@code damage_bonus} against each other. */
        RIVALS("rivals"),
        /** Shared blood or a long alliance; no combat effect (the Bloodlines wave reads it). */
        KIN("kin"),
        /** One way: the first clan deals {@code damage_bonus} more to the others. */
        GRUDGE("grudge"),
        /** Side by side within {@code range}: each partner clan present adds {@code partner_damage} and {@code partner_guard}. */
        PARTNERSHIP("partnership");

        public static final Codec<Kind> CODEC = StringRepresentable.fromEnum(Kind::values);
        private final String name;

        Kind(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }

    /**
     * One relation.
     *
     * @param kind          what kind
     * @param clans         the clans in it (a grudge: the first holds it against the rest)
     * @param damageBonus   rivals and grudges: damage dealt to the other side (0.05 = +5%)
     * @param range         partnerships: how close a partner must stand (blocks)
     * @param partnerDamage partnerships: damage dealt per partner clan present
     * @param partnerGuard  partnerships: damage taken removed per partner clan present
     * @param note          the canon behind it (docs only)
     * @param rareKeep      rivals and grudges: a rare pair for the Bloodlines wave, kept this share of the times it is
     *                      rolled (BloodlineRules.rarePair)
     */
    public record Relation(Kind kind, List<String> clans, float damageBonus, float range, float partnerDamage, float partnerGuard,
                           String note, float rareKeep) {
        public static final Codec<Relation> CODEC = RecordCodecBuilder.create(i -> i.group(
                Kind.CODEC.fieldOf("kind").forGetter(Relation::kind),
                Codec.STRING.listOf().fieldOf("clans").forGetter(Relation::clans),
                Codec.FLOAT.optionalFieldOf("damage_bonus", 0f).forGetter(Relation::damageBonus),
                Codec.FLOAT.optionalFieldOf("range", 16f).forGetter(Relation::range),
                Codec.FLOAT.optionalFieldOf("partner_damage", 0f).forGetter(Relation::partnerDamage),
                Codec.FLOAT.optionalFieldOf("partner_guard", 0f).forGetter(Relation::partnerGuard),
                Codec.STRING.optionalFieldOf("note", "").forGetter(Relation::note),
                Codec.floatRange(0, 1).optionalFieldOf("rare_keep", 0.05f).forGetter(Relation::rareKeep)
        ).apply(i, Relation::new));

        public boolean has(String clan) {
            return clans.contains(clan);
        }
    }

    public record Table(List<Relation> relations) {
        public static final Table EMPTY = new Table(List.of());
        public static final Codec<Table> CODEC = RecordCodecBuilder.create(i -> i.group(
                Relation.CODEC.listOf().fieldOf("relations").forGetter(Table::relations)
        ).apply(i, Table::new));
    }

    /** A partnership's bonus for one fighter right now. */
    public record Formation(int partners, float damage, float guard) {
        public static final Formation NONE = new Formation(0, 0f, 0f);
    }

    private static Table current = Table.EMPTY;

    private ClanRelations() {}

    public static List<Relation> all() {
        return current.relations();
    }

    /** Every relation that names both clans. */
    public static List<Relation> between(String a, String b) {
        return all().stream().filter(r -> r.has(a) && r.has(b) && !a.equals(b)).toList();
    }

    /** The clan of a player or NPC ninja ({@code ""}: none). */
    public static String clanOf(LivingEntity entity) {
        if (entity instanceof Player player) {
            return ShinobiCapability.get(player).map(d -> d.identity().clanId()).orElse("");
        }
        return entity instanceof SparringNinja ninja ? ninja.clanId() : "";
    }

    /** Extra damage (0.15 = +15%) a member of {@code attacker} deals to a member of {@code victim}: rivals and grudges. */
    public static float damageBonus(String attacker, String victim) {
        if (attacker.isEmpty() || victim.isEmpty() || attacker.equals(victim)) {
            return 0f;
        }
        float bonus = 0f;
        for (Relation r : all()) {
            if (r.kind() == Kind.RIVALS && r.has(attacker) && r.has(victim)) {
                bonus += r.damageBonus();
            } else if (r.kind() == Kind.GRUDGE && !r.clans().isEmpty() && r.clans().get(0).equals(attacker) && r.has(victim)) {
                bonus += r.damageBonus();
            }
        }
        return bonus;
    }

    /** Every clan whose blood {@code entity} carries (dominant first; two for a mixed blood, Bloodlines). */
    public static List<String> bloodsOf(LivingEntity entity) {
        List<String> clans = Lineage.of(entity).map(Lineage::clans).orElse(List.of());
        if (clans.isEmpty()) {
            String clan = clanOf(entity);
            return clan.isEmpty() ? List.of() : List.of(clan);
        }
        return clans;
    }

    /**
     * The best partnership bonus {@code fighter} has from allies of the partner clans standing near. Either blood
     * counts: a Nara × Akimichi half-blood is both (clan revision with Bloodlines).
     */
    public static Formation formation(LivingEntity fighter) {
        List<String> mine = bloodsOf(fighter);
        if (mine.isEmpty()) {
            return Formation.NONE;
        }
        Formation best = Formation.NONE;
        for (Relation r : all()) {
            if (r.kind() != Kind.PARTNERSHIP || mine.stream().noneMatch(r::has)) {
                continue;
            }
            Set<String> present = new HashSet<>();
            for (LivingEntity other : fighter.level().getEntitiesOfClass(LivingEntity.class, fighter.getBoundingBox().inflate(r.range()),
                    e -> e != fighter && e.isAlive() && com.noirm.ally.Crew.sameSide(fighter, e))) {
                for (String theirs : bloodsOf(other)) {
                    if (!mine.contains(theirs) && r.has(theirs)) {
                        present.add(theirs);
                    }
                }
            }
            if (present.size() > best.partners()) {
                best = new Formation(present.size(), r.partnerDamage() * present.size(), r.partnerGuard() * present.size());
            }
        }
        return best;
    }

    /** Loads the file (it is one file, not a folder, so a small listener of its own). */
    static final class Loader extends SimplePreparableReloadListener<Table> {
        @Override
        protected Table prepare(ResourceManager manager, ProfilerFiller profiler) {
            return manager.getResource(FILE).map(resource -> {
                try (Reader reader = resource.openAsReader()) {
                    JsonElement json = JsonParser.parseReader(reader);
                    return Table.CODEC.parse(JsonOps.INSTANCE, json)
                            .resultOrPartial(error -> Noirm.LOGGER.error("Invalid {}: {}", FILE, error)).orElse(Table.EMPTY);
                } catch (Exception e) {
                    Noirm.LOGGER.error("Could not read {}", FILE, e);
                    return Table.EMPTY;
                }
            }).orElse(Table.EMPTY);
        }

        @Override
        protected void apply(Table table, ResourceManager manager, ProfilerFiller profiler) {
            current = table;
            Noirm.LOGGER.info("Loaded {} clan relations", table.relations().size());
        }
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
    public static final class RelationsLoader {
        private RelationsLoader() {}

        @SubscribeEvent
        public static void addReloadListeners(AddReloadListenerEvent event) {
            event.addListener(new Loader());
        }
    }
}
