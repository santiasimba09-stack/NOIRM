package com.noirm.biju;

import com.noirm.player.ShinobiData;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;

/**
 * The beast's own chakra (docs/POWERS_DESIGN.md "The beast system"; the owner, 2026-12-15: "make it so the bijus
 * chakra is inmense so when you activate the chakra cloak it makes your chakra bar go up by the amount of the bijus
 * chakra you have access to in that specific phase").
 *
 * <p>Each beast holds a pool ({@link #pool}: One-Tail 2,000 … Nine-Tails 20,000; a trained ninja has about 100, an
 * Uzumaki up to about 10,000). Opening the cloak lends you the share that stage allows ({@link #share}): version 1 up
 * to a quarter, version 2 up to 60 %, full mode all of it, the beast in control 60 %. It sits on top of your bar in
 * the beast's colour and is spent before your own chakra ({@link ShinobiData#tryConsumeChakra}). The cloak burns
 * through it while it's on ({@link #upkeep}); when it runs dry the cloak fades and leaves you tired. Whatever you don't
 * spend goes back to the beast, and the pool refills while the cloak is off, faster the closer you are.
 *
 * <p>{@link #limiter} is the one place a later chakra limiter (or anything else) changes how much you may draw.
 */
public final class BeastChakra {
    /** Each beast's whole pool, by tails (index 1 … 9). Canon gives no numbers: these are ours. */
    private static final float[] POOL = {0f, 2000f, 4000f, 6000f, 8000f, 10000f, 12000f, 14000f, 16000f, 20000f};
    /** Version 1 (up to three tails) opens up to this share. */
    public static final float V1_SHARE = 0.25f;
    /** Version 2 (four tails and up) opens up to this share, with every tail drawn. */
    public static final float V2_SHARE = 0.6f;
    /** The beast in control (the awakening) lends this much. */
    public static final float TAKEOVER_SHARE = 0.6f;
    /** Seconds a fully opened cloak lasts on its own chakra (you spending some makes it shorter). */
    public static final float CLOAK_SECONDS = 24f, CLOAK_SECONDS_PER_TAIL = 2f, FULL_MODE_SECONDS = 150f;
    /** Share of the whole pool refilled each second while the cloak is off (×{@link BondStep#refill}). */
    public static final float REFILL_PER_SECOND = 0.0025f;
    /** Ticks you're tired for after the beast's chakra runs dry. */
    public static final int TIRED_TICKS = 160;

    /** What changes how much a host may draw: a chakra limiter later, a seal, a drug. Returns a factor (1 = as is). */
    @FunctionalInterface
    public interface Limiter {
        float factor(Player host, BijuData biju);
    }

    /** The hook: nothing limits you yet. */
    public static Limiter limiter = (host, biju) -> 1f;

    private BeastChakra() {}

    public static float pool(int tails) {
        return tails <= 0 ? 0f : POOL[Math.min(tails, BijuData.MAX_TAILS)];
    }

    /** The share of the pool the cloak opens as it stands (0 with the cloak off). */
    public static float share(BijuData biju) {
        int stage = biju.cloakStage();
        if (stage == 0 || !biju.isJinchuriki()) {
            return 0f;
        }
        if (stage == 2) {
            return TAKEOVER_SHARE;
        }
        if (BeastBond.fullMode(biju)) {
            return 1f;
        }
        int drawn = Math.max(1, biju.cloakTails());
        int beast = biju.tails();
        if (drawn <= 3 || beast <= 3) {
            return V1_SHARE * Math.min(drawn, Math.min(3, beast)) / Math.min(3, beast);
        }
        return V1_SHARE + (V2_SHARE - V1_SHARE) * (drawn - 3) / (float) Math.max(1, beast - 3);
    }

    /** The beast chakra the cloak opens now: the share, its mood and the limiter. */
    public static float opened(Player host, BijuData biju) {
        return pool(biju.tails()) * share(biju) * biju.mood().share * Math.max(0f, limiter.factor(host, biju));
    }

    /**
     * The cloak opened or drew a tail: top your bar up to what's open now, taken from the beast. A cloak that grows
     * lends the difference; the beast only gives what it still has.
     */
    public static void open(Player host, ShinobiData data) {
        BijuData biju = data.biju();
        float target = opened(host, biju);
        float more = Math.max(0f, target - biju.lentMax());
        float given = Math.min(more, biju.beastChakra());
        biju.setBeastChakra(biju.beastChakra() - given);
        biju.setLent(biju.lent() + given, Math.max(biju.lentMax(), biju.lent() + given));
        data.markDirty();
    }

    /** How long the open cloak lasts on its own, in seconds. */
    public static float lasts(BijuData biju) {
        if (BeastBond.fullMode(biju)) {
            return FULL_MODE_SECONDS;
        }
        return CLOAK_SECONDS + CLOAK_SECONDS_PER_TAIL * biju.tails();
    }

    /** Beast chakra the cloak burns each second just by being on. */
    public static float upkeep(BijuData biju) {
        return biju.lentMax() / lasts(biju);
    }

    /**
     * Once a second. Cloak on: it burns its upkeep, and a dry bar ends it (you're tired). Cloak off: the pool refills.
     * Returns true when the cloak ran dry this second.
     */
    public static boolean tickSecond(Player host, ShinobiData data) {
        BijuData biju = data.biju();
        if (!biju.isJinchuriki()) {
            return false;
        }
        if (biju.cloakStage() == 0) {
            refill(biju, 1f);
            return false;
        }
        if (biju.lentMax() <= 0f) {
            return false; // a cloak opened without its chakra (tests, old saves): the timer ends it
        }
        biju.setLent(biju.lent() - upkeep(biju), biju.lentMax());
        data.markDirty();
        if (biju.lent() <= 0f) {
            runDry(host, data);
            return true;
        }
        return false;
    }

    /** {@code seconds} of the pool refilling at your bond's pace. */
    public static void refill(BijuData biju, float seconds) {
        float rate = REFILL_PER_SECOND * BondStep.of(biju.bond()).refill * biju.mood().refill * BeastPowers.refill(biju.tails());
        biju.setBeastChakra(biju.beastChakra() + pool(biju.tails()) * rate * seconds);
    }

    /** The beast's chakra ran out: the cloak fades and leaves you tired. */
    public static void runDry(Player host, ShinobiData data) {
        host.displayClientMessage(Component.translatable("message.noirm.beast.ran_dry"), true);
        BijuSystem.endCloak(host, data);
        host.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, TIRED_TICKS, 1, false, false, true));
        host.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, TIRED_TICKS, 0, false, false, true));
    }

    /**
     * Spend {@code amount} of chakra, the beast's first, then your own. Returns the part that came from your own bar
     * (so training counts only that), or -1 if both together aren't enough (then nothing is spent).
     */
    public static float spend(BijuData biju, float own, float amount) {
        float lent = biju.lent();
        if (own + lent < amount) {
            return -1f;
        }
        float fromBeast = Math.min(amount, lent);
        biju.setLent(lent - fromBeast, biju.lentMax());
        return amount - fromBeast;
    }
}
