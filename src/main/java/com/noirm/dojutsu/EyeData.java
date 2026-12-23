package com.noirm.dojutsu;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

import java.util.UUID;

/**
 * A player's dōjutsu (eye techniques): the Sharingan (how many tomoe, 0 = not awakened, and
 * progress) and the Byakugan (Hyūga are born with it). One toggle opens whichever eye you have;
 * a child born with both has them fused: white eyes with the tomoe in them ({@link #isFused}).
 *
 * <p>Eye wave 1 (docs/WAVE_EYES.md) tracks the two eyes apart: each has its own strain and goes blind on its
 * own, an implanted eye sits on one side and can be covered (Kakashi's headband), and a Kamui eye remembers
 * whose dimension it opens ({@link #kamuiOrigin}). The old single-eye calls still work: {@link #strain()} is
 * the worse working eye, {@link #isBlind()} means no eye can see, {@link #setStrain} sets both.
 */
public final class EyeData {
    public static final int MAX_STAGE = 3;

    private int sharinganStage;
    private int sharinganXp;
    private boolean byakugan;
    /** Not saved: the eyes are always closed when you log in. */
    private boolean active;
    /** Sharingan XP that came from drills (the training dummy): capped, see {@link Sharingan#DRILL_XP_CAP}. */
    private int drillXp;
    /** A dormant Uchiha's building "pressure" (0–100): when full, the next intense moment awakens the eyes. */
    private float pressure;

    // Not saved: what the current fight looks like (see SharinganAwakening).
    /** Game time of the last exchange with a real opponent / with the training dummy; -1 = never. */
    private long lastFightTick = -1;
    private long lastDrillTick = -1;
    /** How much stronger than you the toughest opponent of the current fight is (their power / yours). */
    private float foeRatio = 1f;
    /** Game time of the last exchange with a much stronger opponent, and how long that hard fight has lasted. */
    private long lastHardTick = -1;
    private int hardFightTicks;
    /** Game time of the last precognition warning (to reward dodges the eyes foresaw). */
    private long lastWarnedTick = -1;
    /** Game time the eyes last studied someone's jutsu (XP has a cooldown). */
    private long lastStudyTick = -1;
    /** The Sharingan stays open for free this many more ticks (right after awakening or a new tomoe). */
    private int freeTicks;

    // The Mangekyō Sharingan (see Mangekyo). Saved.
    /** Awakened (or transplanted) Mangekyō. */
    private boolean mangekyo;
    /** Eternal Mangekyō: no strain, stronger (another Mangekyō's eyes taken in). */
    private boolean eternal;
    /** A Sharingan eye implanted into someone not born an Uchiha: always open, one eye only. */
    private boolean transplanted;
    /** The eye's own pattern (0..Mangekyo.PATTERNS-1), and the donor's merged into it (Eternal; -1 = none). */
    private int pattern;
    private int donorPattern = -1;
    /** The ability in each eye (null = none: a single implanted eye has only the left). */
    private MangekyoAbility left;
    private MangekyoAbility right;
    /** Susanoo's colour (0xRRGGBB). */
    private int susanooColor = 0x8A3CFF;
    /** Strain on each eye, 0–100: vision blurs, abilities weaken, 100 = that eye is blind. Never heals by itself. */
    private float leftStrain;
    private float rightStrain;
    /** Which side the implanted eye sits on (a non-Uchiha's single Sharingan). */
    private EyeSide implantSide = EyeSide.LEFT;
    /** The implanted eye is under a headband or an eyepatch: closed, no drain, no powers. Saved. */
    private boolean covered;
    /** Whose Kamui dimension these eyes open (the awakener's id; a transplanted eye keeps its donor's). */
    private UUID kamuiOrigin;

    /** The tomoe tree, the moments, the ledger, the timing shock (docs/WAVE_SHARINGAN.md). */
    private final EyeGrowth growth = new EyeGrowth();

    public EyeGrowth growth() {
        return growth;
    }

    /** What the Mangekyō has grown into (docs/WAVE_MANGEKYO.md). */
    private final EyeArts arts = new EyeArts();

    public EyeArts arts() {
        return arts;
    }

    /** What the heart behind them carries: love and hatred (docs/WAVE_BOTH_EYES.md). */
    private final com.noirm.heart.HeartData heart = new com.noirm.heart.HeartData();

    public com.noirm.heart.HeartData heart() {
        return heart;
    }

    /** What the Byakugan has grown into: its training, the Sun's Eye. */
    private final WhiteEye white = new WhiteEye();

    public WhiteEye white() {
        return white;
    }

    /** The Rinnegan: how far its waking has come, one eye or two, its paths (docs/WAVE_RINNEGAN.md). */
    private final com.noirm.rinnegan.RinneData rinne = new com.noirm.rinnegan.RinneData();

    public com.noirm.rinnegan.RinneData rinne() {
        return rinne;
    }

    /** The rings are open right now (held back, the eyes show what they were before). */
    public boolean isRinneOpen() {
        return isActive() && rinne.has() && !arts.isShut();
    }

    private boolean bothRings() {
        return rinne.eyes() == com.noirm.rinnegan.RinneData.Eyes.BOTH;
    }

    /** Eyes closed for good (the price of Izanagi and Izanami): no strain heals them, only a new eye. */
    private boolean leftGone, rightGone;

    public boolean isGone(EyeSide side) {
        return side == EyeSide.LEFT ? leftGone : rightGone;
    }

    public void setGone(EyeSide side, boolean gone) {
        if (side == EyeSide.LEFT) {
            leftGone = gone;
        } else {
            rightGone = gone;
        }
        if (isBlind()) {
            active = false;
        }
    }

    public int sharinganStage() {
        return sharinganStage;
    }

    public void setSharinganStage(int stage) {
        sharinganStage = Mth.clamp(stage, 0, MAX_STAGE);
        if (sharinganStage == 0) {
            if (rinne.eyes() != com.noirm.rinnegan.RinneData.Eyes.BORROWED) {
                rinne.setEyes(com.noirm.rinnegan.RinneData.Eyes.NONE);
            }
            setMangekyo(false); // no Sharingan, no Mangekyō (and no implanted eye)
            transplanted = false;
            leftGone = false;
            rightGone = false;
        }
        if (!hasEyes()) {
            active = false;
        }
    }

    public int sharinganXp() {
        return sharinganXp;
    }

    public void setSharinganXp(int xp) {
        sharinganXp = Math.max(0, xp);
    }

    public boolean hasByakugan() {
        return byakugan;
    }

    public void setByakugan(boolean byakugan) {
        this.byakugan = byakugan;
        if (!hasEyes()) {
            active = false;
        }
    }

    /** Has any dōjutsu at all. */
    public boolean hasEyes() {
        return sharinganStage > 0 || byakugan || rinne.has();
    }

    public boolean isActive() {
        return active && hasEyes();
    }

    public void setActive(boolean active) {
        this.active = active && hasEyes() && !isBlind() && !isCovered();
    }

    /** Sharingan tomoe while active, else 0. */
    public int activeStage() {
        return isActive() ? sharinganStage : 0;
    }

    /** Born with both eyes (a child of the Uchiha and the Hyūga): white eyes with the tomoe turning in them. Both open at once. */
    public boolean isFused() {
        return byakugan && sharinganStage > 0 && !transplanted;
    }

    /** The Byakugan is open (an implanted Sharingan takes its place). */
    public boolean isByakuganActive() {
        return isActive() && byakugan && (sharinganStage == 0 || isFused());
    }

    public int drillXp() {
        return drillXp;
    }

    public void setDrillXp(int xp) {
        drillXp = Math.max(0, xp);
    }

    public float pressure() {
        return pressure;
    }

    public void setPressure(float value) {
        pressure = Mth.clamp(value, 0f, 100f);
    }

    public long lastFightTick() {
        return lastFightTick;
    }

    public void setLastFightTick(long gameTime) {
        lastFightTick = gameTime;
    }

    public long lastDrillTick() {
        return lastDrillTick;
    }

    public void setLastDrillTick(long gameTime) {
        lastDrillTick = gameTime;
    }

    public float foeRatio() {
        return foeRatio;
    }

    public void setFoeRatio(float ratio) {
        foeRatio = ratio;
    }

    public long lastHardTick() {
        return lastHardTick;
    }

    public void setLastHardTick(long gameTime) {
        lastHardTick = gameTime;
    }

    public int hardFightTicks() {
        return hardFightTicks;
    }

    public void setHardFightTicks(int ticks) {
        hardFightTicks = Math.max(0, ticks);
    }

    public long lastWarnedTick() {
        return lastWarnedTick;
    }

    public void setLastWarnedTick(long gameTime) {
        lastWarnedTick = gameTime;
    }

    public long lastStudyTick() {
        return lastStudyTick;
    }

    public void setLastStudyTick(long gameTime) {
        lastStudyTick = gameTime;
    }

    public int freeTicks() {
        return freeTicks;
    }

    public void setFreeTicks(int ticks) {
        freeTicks = Math.max(0, ticks);
    }

    // ---------------------------------------------------------------- Mangekyō

    public boolean hasMangekyo() {
        return mangekyo && sharinganStage > 0;
    }

    public void setMangekyo(boolean mangekyo) {
        this.mangekyo = mangekyo;
        if (!mangekyo) {
            eternal = false;
            donorPattern = -1;
            left = null;
            right = null;
            leftStrain = 0f;
            rightStrain = 0f;
            kamuiOrigin = null;
            arts.setDonor(null, null);
        }
    }

    /** The Mangekyō is open right now. */
    public boolean isMangekyoActive() {
        return isActive() && hasMangekyo() && !arts.isShut();
    }

    public boolean isEternal() {
        return eternal && hasMangekyo();
    }

    public void setEternal(boolean eternal) {
        this.eternal = eternal;
        if (eternal) {
            leftStrain = 0f;
            rightStrain = 0f;
        }
    }

    public boolean isTransplanted() {
        return transplanted && sharinganStage > 0;
    }

    public void setTransplanted(boolean transplanted) {
        this.transplanted = transplanted;
    }

    public int pattern() {
        return pattern;
    }

    public void setPattern(int pattern) {
        this.pattern = Math.floorMod(pattern, Mangekyo.PATTERNS);
    }

    public int donorPattern() {
        return donorPattern;
    }

    public void setDonorPattern(int pattern) {
        donorPattern = pattern < 0 ? -1 : Math.floorMod(pattern, Mangekyo.PATTERNS);
    }

    public MangekyoAbility left() {
        return left;
    }

    public MangekyoAbility right() {
        return right;
    }

    public void setAbilities(MangekyoAbility left, MangekyoAbility right) {
        this.left = left;
        this.right = right;
    }

    /** Either eye carries {@code ability} and can still see. */
    public boolean hasAbility(MangekyoAbility ability) {
        return hasAbility(ability, EyeSide.LEFT) || hasAbility(ability, EyeSide.RIGHT);
    }

    public int susanooColor() {
        return susanooColor;
    }

    public void setSusanooColor(int color) {
        susanooColor = color & 0xFFFFFF;
    }

    // ---------------------------------------------------------------- each eye

    /** Does this side carry a Sharingan (both for an Uchiha; only the implant's side for an implanted eye)? */
    public boolean hasEye(EyeSide side) {
        if (sharinganStage <= 0) {
            return false;
        }
        return !isTransplanted() || side == implantSide;
    }

    /** The ability in one eye (null when that eye carries none). */
    public MangekyoAbility ability(EyeSide side) {
        return side == EyeSide.LEFT ? left : right;
    }

    /** The eye that carries {@code ability}, the left first (null if neither does). */
    public EyeSide sideOf(MangekyoAbility ability) {
        if (ability == null || !hasMangekyo()) {
            return null;
        }
        for (EyeSide side : EyeSide.values()) {
            if (carries(ability, side)) {
                return side;
            }
        }
        return null;
    }

    public boolean hasAbility(MangekyoAbility ability, EyeSide side) {
        return carries(ability, side) && !isBlind(side);
    }

    /** Is {@code ability} in that eye, seeing or not (an Eternal Mangekyō's eyes hold the donor's as well)? */
    public boolean carries(MangekyoAbility ability, EyeSide side) {
        if (bothRings() || rinne.eyes() == com.noirm.rinnegan.RinneData.Eyes.ONE && side == EyeSide.LEFT) {
            return false; // the rings took the pattern's place in that eye
        }
        return hasMangekyo() && ability != null && hasEye(side) && (ability(side) == ability || eternal && arts.donor(side) == ability);
    }

    public EyeSide implantSide() {
        return implantSide;
    }

    public void setImplantSide(EyeSide side) {
        implantSide = side == null ? EyeSide.LEFT : side;
    }

    public boolean isCovered() {
        return covered && isTransplanted();
    }

    public void setCovered(boolean covered) {
        this.covered = covered;
        if (isCovered()) {
            active = false;
        }
    }

    public UUID kamuiOrigin() {
        return kamuiOrigin;
    }

    public void setKamuiOrigin(UUID origin) {
        kamuiOrigin = origin;
    }

    public float strain(EyeSide side) {
        return side == EyeSide.LEFT ? leftStrain : rightStrain;
    }

    public void setStrain(EyeSide side, float value) {
        float v = Mth.clamp(value, 0f, Mangekyo.MAX_STRAIN);
        if (side == EyeSide.LEFT) {
            leftStrain = v;
        } else {
            rightStrain = v;
        }
        if (isBlind()) {
            active = false;
        }
    }

    /** One eye's sight is gone: a Mangekyō's strain (the Eternal Mangekyō cures that), or the price of a forbidden jutsu. */
    public boolean isBlind(EyeSide side) {
        return hasEye(side) && !bothRings() && (isGone(side) || mangekyo && !eternal && strain(side) >= Mangekyo.MAX_STRAIN);
    }

    /** Sharingan eyes that can still see (0–2). */
    public int workingEyes() {
        int n = 0;
        for (EyeSide side : EyeSide.values()) {
            if (hasEye(side) && !isBlind(side)) {
                n++;
            }
        }
        return n;
    }

    /** Strain on the eyes: the worse of the eyes there are (0 with no Sharingan). */
    public float strain() {
        float worst = 0f;
        for (EyeSide side : EyeSide.values()) {
            if (hasEye(side)) {
                worst = Math.max(worst, strain(side));
            }
        }
        return worst;
    }

    /** Sets both eyes' strain (the old single-strain call: commands, transplants, tests). */
    public void setStrain(float value) {
        float v = Mth.clamp(value, 0f, Mangekyo.MAX_STRAIN);
        leftStrain = v;
        rightStrain = v;
        if (isBlind()) {
            active = false;
        }
    }

    /** The Mangekyō's strain has taken the sight completely: no eye with a Sharingan can see. */
    public boolean isBlind() {
        if (!mangekyo || eternal || sharinganStage <= 0) {
            return false;
        }
        return workingEyes() == 0;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("SharinganStage", sharinganStage);
        tag.putInt("SharinganXp", sharinganXp);
        tag.putBoolean("Byakugan", byakugan);
        tag.putInt("SharinganDrillXp", drillXp);
        tag.putFloat("SharinganPressure", pressure);
        tag.putBoolean("Mangekyo", mangekyo);
        tag.putBoolean("Eternal", eternal);
        tag.putBoolean("Transplanted", transplanted);
        tag.putInt("Pattern", pattern);
        tag.putInt("DonorPattern", donorPattern);
        tag.putString("Left", left == null ? "" : left.key());
        tag.putString("Right", right == null ? "" : right.key());
        tag.putInt("SusanooColor", susanooColor);
        tag.putFloat("Strain", strain()); // the old single value, for older builds
        tag.putFloat("StrainLeft", leftStrain);
        tag.putFloat("StrainRight", rightStrain);
        tag.putString("ImplantSide", implantSide.key());
        tag.putBoolean("Covered", covered);
        if (kamuiOrigin != null) {
            tag.putUUID("KamuiOrigin", kamuiOrigin);
        }
        tag.put("Growth", growth.save());
        tag.put("Arts", arts.save());
        tag.put("Heart", heart.save());
        tag.put("White", white.save());
        tag.put("Rinne", com.noirm.rinnegan.RinneData.save(rinne));
        tag.putBoolean("LeftGone", leftGone);
        tag.putBoolean("RightGone", rightGone);
        return tag;
    }

    public void load(CompoundTag tag) {
        sharinganStage = Mth.clamp(tag.getInt("SharinganStage"), 0, MAX_STAGE);
        sharinganXp = Math.max(0, tag.getInt("SharinganXp"));
        byakugan = tag.getBoolean("Byakugan");
        drillXp = Math.max(0, tag.getInt("SharinganDrillXp"));
        pressure = Mth.clamp(tag.getFloat("SharinganPressure"), 0f, 100f);
        mangekyo = tag.getBoolean("Mangekyo");
        eternal = tag.getBoolean("Eternal");
        transplanted = tag.getBoolean("Transplanted");
        pattern = Math.floorMod(tag.getInt("Pattern"), Mangekyo.PATTERNS);
        donorPattern = tag.contains("DonorPattern") ? tag.getInt("DonorPattern") : -1;
        left = MangekyoAbility.byKey(tag.getString("Left"));
        right = MangekyoAbility.byKey(tag.getString("Right"));
        susanooColor = tag.contains("SusanooColor") ? tag.getInt("SusanooColor") : 0x8A3CFF;
        float old = Mth.clamp(tag.getFloat("Strain"), 0f, Mangekyo.MAX_STRAIN);
        // Saves from before eye wave 1 had one strain: both eyes start from it.
        leftStrain = tag.contains("StrainLeft") ? Mth.clamp(tag.getFloat("StrainLeft"), 0f, Mangekyo.MAX_STRAIN) : old;
        rightStrain = tag.contains("StrainRight") ? Mth.clamp(tag.getFloat("StrainRight"), 0f, Mangekyo.MAX_STRAIN) : old;
        implantSide = EyeSide.byKey(tag.getString("ImplantSide"));
        covered = tag.getBoolean("Covered");
        kamuiOrigin = tag.hasUUID("KamuiOrigin") ? tag.getUUID("KamuiOrigin") : null;
        if (!tag.contains("StrainLeft") && !transplanted && (left == MangekyoAbility.KAMUI) != (right == MangekyoAbility.KAMUI)) {
            // Saves from before eye wave 1 could roll Kamui in one eye only; Kamui is now both eyes' (each its half).
            left = MangekyoAbility.KAMUI;
            right = MangekyoAbility.KAMUI;
        }
        growth.load(tag.getCompound("Growth"));
        arts.load(tag.getCompound("Arts"));
        white.load(tag.getCompound("White"));
        heart.load(tag.getCompound("Heart"));
        com.noirm.rinnegan.RinneData.load(rinne, tag.getCompound("Rinne"));
        leftGone = tag.getBoolean("LeftGone");
        rightGone = tag.getBoolean("RightGone");
        if (left == MangekyoAbility.KAGUTSUCHI || right == MangekyoAbility.KAGUTSUCHI) {
            // Kagutsuchi is a part of Amaterasu now: its eye takes the fire, or, beside an eye that has it, sees the red moon
            arts.setFire(Math.max(arts.fire(), FlameShape.CALL.needs()));
            boolean both = left == MangekyoAbility.AMATERASU || right == MangekyoAbility.AMATERASU;
            left = left == MangekyoAbility.KAGUTSUCHI ? both ? MangekyoAbility.TSUKUYOMI : MangekyoAbility.AMATERASU : left;
            right = right == MangekyoAbility.KAGUTSUCHI ? both ? MangekyoAbility.TSUKUYOMI : MangekyoAbility.AMATERASU : right;
        }
        if (!tag.contains("Growth") && sharinganStage > 0) {
            growth.setKnowsKey(true); // eyes from before the Sharingan wave: their owner has long known the key
        }
        active = false;
        freeTicks = 0;
    }
}
