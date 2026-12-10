package com.noirm.dna;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * A player's foreign blood (docs/WAVE_DNA.md): the clans implanted ({@link Implant}, each with its own
 * expression), a running rejection, a load glitch, and Hashirama cells (the takeover and the limiter seal).
 * Saved in {@code ShinobiData} under {@code "Dna"}; kept through death. The server owns it; the client only
 * sees the wood grain ({@link DnaPackets}).
 */
public final class DnaData {
    /**
     * One implanted clan. {@code expression} is 0.2–1, refreshed by {@link Genome#tick}. A <b>clean</b> implant (done
     * well: low rejection odds, {@link Genome#cleanChance}) is at full strength from the start and carries none of the
     * clan's weaknesses and no genetic load; a rough one brings them and grows over days.
     */
    public static final class Implant {
        private final String clan;
        private final float purity;
        private final long at;
        private final boolean clean;
        private float expression;
        private boolean jutsuGiven;

        public Implant(String clan, float purity, long at, float expression) {
            this(clan, purity, at, expression, false);
        }

        public Implant(String clan, float purity, long at, float expression, boolean clean) {
            this.clan = clan;
            this.purity = Mth.clamp(purity, 0f, 1f);
            this.at = at;
            this.clean = clean;
            this.expression = clean ? 1f : expression;
        }

        /** Done well: full strength, no weaknesses, no load. */
        public boolean clean() {
            return clean;
        }

        public String clan() {
            return clan;
        }

        public float purity() {
            return purity;
        }

        /** Game time of the implant. */
        public long at() {
            return at;
        }

        public float expression() {
            return expression;
        }

        void setExpression(float expression) {
            this.expression = expression;
        }

        public boolean jutsuGiven() {
            return jutsuGiven;
        }

        void setJutsuGiven(boolean given) {
            this.jutsuGiven = given;
        }

        CompoundTag save() {
            CompoundTag t = new CompoundTag();
            t.putString("Clan", clan);
            t.putFloat("Purity", purity);
            t.putLong("At", at);
            t.putFloat("Expression", expression);
            t.putBoolean("Jutsu", jutsuGiven);
            t.putBoolean("Clean", clean);
            return t;
        }

        static Implant load(CompoundTag t) {
            // implants made before v0.39.0 have no flag: they count as clean (the owner's call: done right, no side effects)
            Implant i = new Implant(t.getString("Clan"), t.getFloat("Purity"), t.getLong("At"),
                    t.contains("Expression") ? t.getFloat("Expression") : Genome.START_EXPRESSION, !t.contains("Clean") || t.getBoolean("Clean"));
            i.jutsuGiven = t.getBoolean("Jutsu");
            return i;
        }
    }

    private final List<Implant> implants = new ArrayList<>();
    private long rejectedUntil;
    private boolean cells;
    private long cellsAt;
    private float takeover;
    private long limiterUntil;
    /** A load glitch: one perk turned against you until {@code flickerUntil}. */
    private String flickerPerk = "";
    private float flickerAmount;
    private long flickerUntil;
    /** What this body was born as (docs/WAVE_GENETICS.md G1, {@link Births}): "" = an ordinary village birth. */
    private String birth = "";
    /** How well a lab body turned out, 0.5–1 (the perfect clone's quality); rolled for every birth. */
    private float birthQuality = 1f;
    /** A natural mutation picked at birth (a key in the birth's {@code mutations}), "" none. */
    private String mutation = "";
    /** A secret birth: shown as a village birth until {@code revealAt} (game time), a crisis or an implant. */
    private boolean birthSecret;
    private long revealAt;
    /** The maker's kill switch (lab births): armed, and whether it was used (once in a life). */
    private boolean killSwitch;
    private boolean killSwitchUsed;
    /** The engineered body: the dial (share of the body in attack, 0–1), its heat (0–100) and a shutdown's end. */
    private float dial = Engineered.DEFAULT_ATTACK;
    private float overheat;
    private long shutdownUntil;
    /** When the last stand was used (never: far in the past, so a young world allows it too). Not saved. */
    private long lastStandAt = Long.MIN_VALUE / 2;
    /** Kāma: how far the god's mark has spread (0–100). */
    private float kama;
    /** A body kind given by surgery ({@code "engineered"} from Amado, G2), on top of the birth; "" if none. */
    private String surgery = "";
    /** Who holds the kill switch when it isn't the birth's maker (Amado plants one in every body he rebuilds). */
    private String maker = "";
    /** Lost arms and prosthetics (G2 part 2, {@link com.noirm.prosthetic.Prosthetics}). */
    private final com.noirm.prosthetic.ProstheticData prosthetics = new com.noirm.prosthetic.ProstheticData();
    /** Bumped on every change that alters perks: cached perk totals are rebuilt. Not saved. */
    private int changes;

    public com.noirm.prosthetic.ProstheticData prosthetics() {
        return prosthetics;
    }

    // ---------------------------------------------------------------- implants

    public List<Implant> implants() {
        return Collections.unmodifiableList(implants);
    }

    public boolean carries(String clan) {
        return implants.stream().anyMatch(i -> i.clan.equals(clan));
    }

    void addImplant(Implant implant) {
        implants.add(implant);
        changed();
    }

    /** Moves every implant's clock back by {@code ticks} (tests, {@code /noirm dna days}): expression grows as if time passed. */
    public void age(long ticks) {
        List<Implant> old = new ArrayList<>(implants);
        implants.clear();
        for (Implant i : old) {
            Implant aged = new Implant(i.clan, i.purity, i.at - ticks, i.expression, i.clean);
            aged.jutsuGiven = i.jutsuGiven;
            implants.add(aged);
        }
        changed();
    }

    /** Clears everything (tests, {@code /noirm dna clear}). */
    public void clear() {
        implants.clear();
        rejectedUntil = 0L;
        cells = false;
        cellsAt = 0L;
        takeover = 0f;
        limiterUntil = 0L;
        flickerPerk = "";
        flickerUntil = 0L;
        changed();
    }

    // ---------------------------------------------------------------- rejection and glitches

    public long rejectedUntil() {
        return rejectedUntil;
    }

    public boolean rejected(long now) {
        return now < rejectedUntil;
    }

    void setRejectedUntil(long until) {
        if (until != rejectedUntil) {
            rejectedUntil = until;
            changed();
        }
    }

    public String flickerPerk() {
        return flickerPerk;
    }

    public float flickerAmount() {
        return flickerAmount;
    }

    public long flickerUntil() {
        return flickerUntil;
    }

    void setFlicker(String perk, float amount, long until) {
        flickerPerk = perk;
        flickerAmount = amount;
        flickerUntil = until;
        changed();
    }

    // ---------------------------------------------------------------- Hashirama cells

    public boolean hasCells() {
        return cells;
    }

    public long cellsAt() {
        return cellsAt;
    }

    void setCells(boolean cells, long at) {
        this.cells = cells;
        this.cellsAt = at;
        changed();
    }

    /** How far the cells have taken over, 0–100 (100 = a tree). */
    public float takeover() {
        return takeover;
    }

    public void setTakeover(float takeover) {
        this.takeover = Mth.clamp(takeover, 0f, HashiramaCells.TREE);
    }

    public long limiterUntil() {
        return limiterUntil;
    }

    public boolean limited(long now) {
        return now < limiterUntil;
    }

    public void setLimiterUntil(long until) {
        limiterUntil = until;
    }

    // ---------------------------------------------------------------- the future (docs/WAVE_DNA.md, "Future room")

    /**
     * Every blood this body carries besides the one it was born with: implanted clans and {@code "hashirama"}.
     * The born clan is added by {@link Genome#lineages}.
     */
    public Set<String> foreignLineages() {
        Set<String> out = new LinkedHashSet<>();
        implants.forEach(i -> out.add(i.clan));
        if (cells) {
            out.add(HashiramaCells.LINEAGE);
        }
        return out;
    }

    // ---------------------------------------------------------------- the birth (docs/WAVE_GENETICS.md G1)

    public String birth() {
        return birth;
    }

    public float birthQuality() {
        return birthQuality;
    }

    public void setBirth(String birth, float quality) {
        this.birth = birth == null ? "" : birth;
        this.birthQuality = Mth.clamp(quality, 0f, 1f);
        changed();
    }

    public String mutation() {
        return mutation;
    }

    public void setMutation(String mutation) {
        this.mutation = mutation == null ? "" : mutation;
        changed();
    }

    public boolean birthSecret() {
        return birthSecret;
    }

    public long revealAt() {
        return revealAt;
    }

    public void setSecret(boolean secret, long revealAt) {
        this.birthSecret = secret;
        this.revealAt = revealAt;
        changed();
    }

    public boolean killSwitch() {
        return killSwitch;
    }

    public boolean killSwitchUsed() {
        return killSwitchUsed;
    }

    public void setKillSwitch(boolean armed, boolean used) {
        this.killSwitch = armed;
        this.killSwitchUsed = used;
    }

    public float dial() {
        return dial;
    }

    public void setDial(float dial) {
        this.dial = Mth.clamp(dial, 0f, 1f);
        changed();
    }

    public float overheat() {
        return overheat;
    }

    public void setOverheat(float overheat) {
        this.overheat = Mth.clamp(overheat, 0f, 100f);
    }

    public long shutdownUntil() {
        return shutdownUntil;
    }

    public void setShutdownUntil(long until) {
        this.shutdownUntil = until;
        changed();
    }

    public long lastStandAt() {
        return lastStandAt;
    }

    public void setLastStandAt(long at) {
        this.lastStandAt = at;
    }

    public float kama() {
        return kama;
    }

    public void setKama(float kama) {
        this.kama = Mth.clamp(kama, 0f, 100f);
        changed();
    }

    public String surgery() {
        return surgery;
    }

    public void setSurgery(String surgery) {
        this.surgery = surgery == null ? "" : surgery;
        changed();
    }

    public String maker() {
        return maker;
    }

    public void setMaker(String maker) {
        this.maker = maker == null ? "" : maker;
    }

    // ---------------------------------------------------------------- bookkeeping

    public int changes() {
        return changes;
    }

    public void changed() {
        changes++;
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        ListTag list = new ListTag();
        implants.forEach(i -> list.add(i.save()));
        t.put("Implants", list);
        t.putLong("RejectedUntil", rejectedUntil);
        t.putBoolean("Cells", cells);
        t.putLong("CellsAt", cellsAt);
        t.putFloat("Takeover", takeover);
        t.putLong("LimiterUntil", limiterUntil);
        t.putString("FlickerPerk", flickerPerk);
        t.putFloat("FlickerAmount", flickerAmount);
        t.putLong("FlickerUntil", flickerUntil);
        t.putString("Birth", birth);
        t.putFloat("BirthQuality", birthQuality);
        t.putString("Mutation", mutation);
        t.putBoolean("BirthSecret", birthSecret);
        t.putLong("RevealAt", revealAt);
        t.putBoolean("KillSwitch", killSwitch);
        t.putBoolean("KillSwitchUsed", killSwitchUsed);
        t.putFloat("Dial", dial);
        t.putFloat("Overheat", overheat);
        t.putLong("ShutdownUntil", shutdownUntil);
        t.putFloat("Kama", kama);
        t.putString("Surgery", surgery);
        t.putString("Maker", maker);
        t.put("Prosthetics", prosthetics.save());
        return t;
    }

    public void load(CompoundTag t) {
        implants.clear();
        t.getList("Implants", Tag.TAG_COMPOUND).forEach(e -> implants.add(Implant.load((CompoundTag) e)));
        rejectedUntil = t.getLong("RejectedUntil");
        cells = t.getBoolean("Cells");
        cellsAt = t.getLong("CellsAt");
        takeover = t.getFloat("Takeover");
        limiterUntil = t.getLong("LimiterUntil");
        flickerPerk = t.getString("FlickerPerk");
        flickerAmount = t.getFloat("FlickerAmount");
        flickerUntil = t.getLong("FlickerUntil");
        birth = t.getString("Birth");
        birthQuality = t.contains("BirthQuality") ? t.getFloat("BirthQuality") : 1f;
        mutation = t.getString("Mutation");
        birthSecret = t.getBoolean("BirthSecret");
        revealAt = t.getLong("RevealAt");
        killSwitch = t.getBoolean("KillSwitch");
        killSwitchUsed = t.getBoolean("KillSwitchUsed");
        dial = t.contains("Dial") ? t.getFloat("Dial") : Engineered.DEFAULT_ATTACK;
        overheat = t.getFloat("Overheat");
        shutdownUntil = t.getLong("ShutdownUntil");
        kama = t.getFloat("Kama");
        surgery = t.getString("Surgery");
        maker = t.getString("Maker");
        prosthetics.load(t.getCompound("Prosthetics"));
        changed();
    }
}
