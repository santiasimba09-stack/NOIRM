package com.noirm.combat;

import com.noirm.Noirm;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.vfx.Vfx;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * Garou's Monster Style (docs/COMBAT_DESIGN.md "Garou"), the first of the five flow styles. The fighter who learns
 * every move used on him:
 * <ul>
 *   <li><b>Hunger</b>: +5 per hit landed, +10 per hit taken, +20 when knocked down, +15 per Eat It; it never drains
 *       during a fight. At 100: <b>Monster Mode</b> (+25% damage and posture, +20% speed, 15% less damage taken,
 *       bigger moves). Hunger then drains over 15 s; hits, landed or taken, feed back only 2 each, at most 40 in all, so the
 *       mode lasts 15 to about 22 s however hard the trade. Once per fight, under 35% health, he <b>Awakens</b>: a heal, the sky darkens, torn clothes, a new stance, +45% damage. When it
 *       burns out: exhausted for 5 s (slower, blows 20% softer), and no Hunger for 20 s. In the mode the mode's own moves
 *       are thrown, whatever Mimic holds. ({@link GarouMonster})</li>
 *   <li><b>Eat It</b> (guard + sneak as a guarded hit lands; a perfect parry stays a parry): half the damage on purpose,
 *       a quarter of that back as health, 1.5x the balance a guard would cost, no reflex guard for 3 s, +15 Hunger, and
 *       the same move thrown straight back. ({@link GarouMimic})</li>
 *   <li><b>Learning</b>: a move that hits him twice is learned (3 per fight, kept after it, GA6): a 20% chance to guard
 *       it by himself when he stands ready and faces it; he keeps at most 12 (FlowBook.MAX_LEARNED), and it goes in his Mimic slots. Landing it 20 times turns it dark red (+10% damage, GA25). ({@link GarouMimic})
 *       One move from each of the other four styles is kept as a <b>fragment</b> (GA27); one can be equipped.</li>
 *   <li><b>Exchanges</b>: 10% less damage in the first two, then +2% per exchange survived, up to +10%.</li>
 * </ul>
 */
public final class GarouStyle {
    public static final ResourceLocation STYLE = Noirm.id("garou");
    /** Dark red to black: Hunger, the trail, the mode's moment. */
    public static final Vfx.Palette PALETTE = new Vfx.Palette(0xFFD8C8, 0x9A0A0A, 0x140202, 0xFF3020);
    public static final String MIMIC = "mimic";
    /**
     * Ticks a move he copied from another style fades in over when he throws it from Mimic (its first frame was made
     * for another stance). His own Mimic moves carry the same blend in their animations (gen_flow_styles MIMIC_BLEND_IN).
     */
    public static final int COPIED_BLEND_TICKS = 3;

    public static final float HUNGER_MAX = 100f;
    public static final float HUNGER_HIT_LANDED = 5f, HUNGER_HIT_TAKEN = 10f, HUNGER_KNOCKDOWN = 20f, HUNGER_EAT_IT = 15f;
    /**
     * Hunger from blocked blows: one he lands into a guard, one he blocks. Far less than a clean trade, so turtling
     * doesn't fill the bar: Hunger is for trading blows (and Eat It is the way to feed on a guard).
     */
    public static final float HUNGER_GUARDED_LANDED = 1f, HUNGER_GUARDED_TAKEN = 2f;
    /** Monster Mode: ticks for a full bar to drain, and what each hit landed feeds back. */
    public static final int MONSTER_TICKS = 300;
    /** In the mode every gain (a hit landed or taken, Eat It) feeds at most this, and at most MONSTER_FEED_MAX in all. */
    public static final float MONSTER_FEED = 2f, MONSTER_FEED_MAX = 40f;
    public static final float MONSTER_DAMAGE = 1.25f, MONSTER_POSTURE = 1.25f, MONSTER_SPEED = 0.20f, MONSTER_TAKEN = 0.85f;
    public static final float AWAKENED_DAMAGE = 1.45f, AWAKENED_POSTURE = 1.5f, AWAKENED_SPEED = 0.30f, AWAKENED_TAKEN = 0.7f;
    /** The Awakening: under this share of health; heals this share of max health. */
    public static final float AWAKENED_HEALTH = 0.35f, AWAKENED_HEAL = 0.2f;
    /** The Awakened haze (near black, a violet cast) and its specks of starlight. */
    public static final int AWAKENED_SMOKE = 0x0A0412, AWAKENED_STAR = 0xC8B8FF;
    public static final int EXHAUST_TICKS = 100, HUNGER_FROZEN_TICKS = 400;
    /** Exhausted after the mode burns out: his blows do this much. */
    public static final float EXHAUSTED_DAMAGE = 0.8f;
    /**
     * Eat It: costs this much stamina, lets this share of the blow through, gives this share of what got through back as
     * health, and rocks his balance this many times what a guard would. Net it costs more health and more balance than a
     * plain guard (which keeps about 30%): the reward is the riposte, the Hunger and the learning, not a better block.
     */
    public static final float EAT_IT_STAMINA = 15f, EAT_IT_TAKEN = 0.5f, EAT_IT_HEAL = 0.25f, EAT_IT_POSTURE = 1.5f;
    /** Eat It is ready again after this; no reflex guard for this long after one (he is still swallowing the blow). */
    public static final int EAT_IT_COOLDOWN = 40, EAT_IT_AUTO_GUARD_OFF = 60;
    /** A Garou NPC turns this share of its guards into Eat It. */
    public static final float NPC_EAT_IT_CHANCE = 0.4f;
    /** After a once-a-fight limit is used, the fight lasts at least this long after the last blow: 1 minute. */
    public static final long FIGHT_MEMORY_TICKS = 1200L;
    public static final int LEARN_HITS = 2, LEARN_PER_FIGHT = 3, MIMIC_SLOTS = 3;
    public static final float AUTO_GUARD = 0.2f;
    public static final int EARLY_EXCHANGES = 2;
    public static final float EARLY_DAMAGE = 0.9f, EXCHANGE_BONUS = 0.02f, EXCHANGE_BONUS_MAX = 0.10f;
    public static final int PRACTICE_MASTERED = 20;
    public static final float MASTERED_DAMAGE = 1.10f;
    /**
     * Remnant (fights better hurt): the first time a Garou falls under this share of health in a fight he drops into
     * Remnant when not mid-move, and Remnant's moves hit this much harder while he stays under it.
     */
    public static final float REMNANT_HEALTH = 0.5f, REMNANT_DAMAGE = 1.15f;
    public static final String REMNANT = "remnant";
    /** A stolen move that turned dark red. */
    public static final int MASTERED_COLOUR = 0x7A0A14;

    private GarouStyle() {}

    /** Garou's hooks into the flow engine ({@link FlowSystem#HOOKS}). */
    public static final FlowHooks HOOKS = new FlowHooks() {
        @Override
        public float damageMultiplier(LivingEntity attacker, CombatState state, ResourceLocation moveId) {
            return GarouStyle.damageMultiplier(attacker, state, moveId, null);
        }

        @Override
        public float damageMultiplier(LivingEntity attacker, CombatState state, ResourceLocation moveId, LivingEntity target) {
            return GarouStyle.damageMultiplier(attacker, state, moveId, target);
        }

        @Override
        public float postureMultiplier(CombatState state) {
            return GarouStyle.postureMultiplier(state);
        }

        @Override
        public float damageTaken(CombatState state) {
            return GarouStyle.damageTaken(state);
        }

        @Override
        public ResourceLocation deckOverride(LivingEntity entity, CombatState state, FlowStyle.Position position, String slot) {
            return GarouMimic.mimicSlot(entity, state, position, slot);
        }

        @Override
        public ResourceLocation stanceOverride(LivingEntity entity, CombatState state, FlowStyle.Position position) {
            int stage = stage(state);
            if (stage > 0) {
                return GarouMonster.stance(state); // the mode's stance (Awakened's own), never Mimic's copy
            }
            return MIMIC.equals(position.id()) ? GarouMimic.mimicStance(entity, state) : null;
        }

        @Override
        public int trailColour(LivingEntity entity, CombatState state, ResourceLocation moveId, int base) {
            return mastered(entity, moveId) ? MASTERED_COLOUR : stage(state) > 0 ? PALETTE.accent() : base;
        }

        @Override
        public void tick(LivingEntity entity, CombatState state, FlowFight fight, long now) {
            GarouStyle.tick(entity, state, garou(state), now);
        }

        @Override
        public boolean modeOn(CombatState state) {
            return stage(state) > 0;
        }

        @Override
        public int modeStage(CombatState state) {
            return stage(state);
        }

        @Override
        public float resource(CombatState state) {
            GarouFight g = garouIfPresent(state);
            return g == null ? 0f : g.hunger;
        }

        @Override
        public boolean keepFightAlive(CombatState state, long quiet, long now) {
            GarouFight g = garouIfPresent(state);
            if (g == null) {
                return false;
            }
            // the mode runs its course even if nobody is hitting; the burn-out freeze lasts its time; and the
            // once-a-fight limits (three moves learned, one Awakening, one drop into Remnant) outlast a short pause
            boolean usedOnce = g.awakenedUsed || g.remnantDropped || !g.learnedHere.isEmpty();
            return g.monsterStage > 0 || now < g.hungerFrozenUntil || usedOnce && quiet <= FIGHT_MEMORY_TICKS;
        }

        @Override
        public void onStyleLeft(LivingEntity entity, CombatState state, FlowFight fight) {
            GarouFight g = fight.styleStateIfPresent(GarouFight.class);
            if (g != null && g.monsterStage > 0) {
                // drawing a weapon mid-mode ends the mode the hard way: exhausted, Hunger frozen
                GarouMonster.endMonster(entity, state, g, entity.level().getGameTime(), true);
            }
        }

        @Override
        public float npcSneakGuardChance() {
            return NPC_EAT_IT_CHANCE;
        }

        @Override
        public MoveFlow borrowedFlow(LivingEntity entity, CombatState state, ResourceLocation moveId) {
            return GarouMimic.borrowedFlow(entity, state, moveId);
        }

        @Override
        public String positionAfterHit(LivingEntity entity, CombatState state) {
            return hurt(entity) && REMNANT.equals(state.flowPosition) ? REMNANT : null;
        }

        @Override
        public void onHitLanded(LivingEntity attacker, CombatState state, LivingEntity target, ResourceLocation moveId, boolean guarded) {
            GarouStyle.onHitLanded(attacker, state, target, moveId, guarded);
        }

        @Override
        public void onHitTaken(LivingEntity target, CombatState state, LivingEntity attacker, CombatState attackerState,
                               ResourceLocation moveId, CombatMove move, boolean guarded) {
            GarouStyle.onHitTaken(target, state, attacker, attackerState, moveId, move, guarded);
        }

        @Override
        public boolean autoGuard(LivingEntity target, CombatState state, LivingEntity attacker, ResourceLocation moveId) {
            return GarouMimic.autoGuard(target, state, attacker, moveId);
        }

        @Override
        public boolean canEatIt(LivingEntity target, CombatState state) {
            return GarouMimic.canEatIt(target, state);
        }

        @Override
        public float eatItShare() {
            return EAT_IT_TAKEN;
        }

        @Override
        public float eatItPosture() {
            return EAT_IT_POSTURE;
        }

        @Override
        public void ateIt(LivingEntity target, CombatState state, float damageTaken) {
            GarouMimic.ateIt(target, state, damageTaken, false);
        }

        @Override
        public void ateIt(LivingEntity target, CombatState state, float damageTaken, boolean broke) {
            GarouMimic.ateIt(target, state, damageTaken, broke);
        }
    };

    /**
     * Whether a hit from {@code style} can leave Garou a fragment (GA27): any of the other flow styles with something to
     * master (not Untrained, not the old styles, not Garou's own).
     */
    public static boolean fragmentStyle(ResourceLocation style) {
        CombatStyle s = CombatData.style(style);
        return s != null && !STYLE.equals(style) && s.flow().map(f -> !f.untrained()).orElse(false);
    }

    public static boolean isGarou(LivingEntity entity) {
        return STYLE.equals(CombatSystem.styleFor(entity));
    }

    /** Garou's part of this fight, made on first use. */
    public static GarouFight garou(CombatState state) {
        return state.fight().styleState(GarouFight.class, GarouFight::new);
    }

    /** Garou's part of this fight, or null (no fight, or nothing Garou happened in it yet). */
    public static GarouFight garouIfPresent(CombatState state) {
        return state == null || state.fight == null ? null : state.fight.styleStateIfPresent(GarouFight.class);
    }

    /** The mode's stage: 0 off, 1 Monster Mode, 2 Awakened. */
    static int stage(CombatState state) {
        GarouFight g = garouIfPresent(state);
        return g == null ? 0 : g.monsterStage;
    }

    /** A player's style book (what Garou keeps between fights), or null for an NPC. */
    static FlowBook book(LivingEntity entity) {
        if (entity instanceof Player player) {
            ShinobiData data = ShinobiCapability.get(player).orElse(null);
            return data == null ? null : data.flow();
        }
        return null;
    }

    /** A move's name: {@code move.noirm.<style>.<move>} where the lang has it, else its id made readable. */
    public static Component moveName(ResourceLocation moveId) {
        String path = moveId.getPath();
        String last = path.substring(path.lastIndexOf('/') + 1).replace('_', ' ');
        String pretty = last.isEmpty() ? path : Character.toUpperCase(last.charAt(0)) + last.substring(1);
        return Component.translatableWithFallback("move.noirm." + path.replace('/', '.'), pretty);
    }

    // ---------------------------------------------------------------- numbers

    /**
     * A fighter who trades exchanges (a player or a ninja), not a mob or a tailed beast (which listens for blows too, but
     * doesn't duel): only a duel has Garou's slow start.
     */
    public static boolean isDuelist(LivingEntity foe) {
        return foe instanceof Player || foe instanceof com.noirm.entity.SparringNinja;
    }

    public static float damageMultiplier(LivingEntity attacker, CombatState state, ResourceLocation moveId) {
        return damageMultiplier(attacker, state, moveId, null);
    }

    /** As above, against {@code target} (null: the fight's partner), which decides the duel's slow start. */
    public static float damageMultiplier(LivingEntity attacker, CombatState state, ResourceLocation moveId, LivingEntity target) {
        if (!isGarou(attacker)) {
            return 1f;
        }
        FlowFight fight = state.fight;
        int exchanges = fight == null ? 0 : fight.exchanges;
        // he starts a duel holding back and grows into it; a mob doesn't trade exchanges, so it gets no slow start
        LivingEntity foe = target != null ? target : FlowSystem.partner(attacker, state);
        boolean duel = isDuelist(foe);
        float m = exchanges < EARLY_EXCHANGES ? (duel ? EARLY_DAMAGE : 1f) : 1f + Math.min(EXCHANGE_BONUS_MAX, EXCHANGE_BONUS * exchanges);
        int stage = stage(state);
        m *= stage >= 2 ? AWAKENED_DAMAGE : stage == 1 ? MONSTER_DAMAGE : 1f;
        if (mastered(attacker, moveId)) {
            m *= MASTERED_DAMAGE;
        }
        if (hurt(attacker) && fromRemnant(attacker, state, moveId)) {
            m *= REMNANT_DAMAGE;
        }
        return m;
    }

    /**
     * True if {@code moveId} is thrown from Remnant. Asked of the move, not of where he stands: by the time the blow
     * lands the move has already carried him to its end position.
     */
    static boolean fromRemnant(LivingEntity attacker, CombatState state, ResourceLocation moveId) {
        CombatMove move = moveId == null ? null : CombatData.move(moveId);
        MoveFlow flow = move == null ? null : FlowSystem.flowFor(attacker, state, moveId, move);
        return flow != null && REMNANT.equals(flow.from());
    }

    public static float postureMultiplier(CombatState state) {
        int stage = stage(state);
        return stage >= 2 ? AWAKENED_POSTURE : stage == 1 ? MONSTER_POSTURE : 1f;
    }

    /** What a hit on a fighter in Monster Mode still does (1 outside it). */
    public static float damageTaken(CombatState state) {
        int stage = stage(state);
        return stage >= 2 ? AWAKENED_TAKEN : stage == 1 ? MONSTER_TAKEN : 1f;
    }

    /** A stolen move landed {@link #PRACTICE_MASTERED} times: dark red, +10%. */
    public static boolean mastered(LivingEntity entity, ResourceLocation moveId) {
        FlowBook book = book(entity);
        return moveId != null && book != null && book.hasLearned(moveId.toString()) && book.practice(moveId.toString()) >= PRACTICE_MASTERED;
    }

    // ---------------------------------------------------------------- the fight's events

    static void onHitLanded(LivingEntity attacker, CombatState state, LivingEntity target, ResourceLocation moveId, boolean guarded) {
        if (!isGarou(attacker) || !FlowSystem.worthMastering(target)) {
            return; // a cow or a training dummy feeds no Hunger and trains no copied move
        }
        if (!state.firstContact(target)) {
            return; // a many-palm move is one blow: Hunger and practice count its first contact
        }
        GarouMonster.onHitLanded(state, guarded, attacker.level().getGameTime());
        GarouMimic.practise(attacker, moveId, guarded);
    }

    static void onHitTaken(LivingEntity target, CombatState state, LivingEntity attacker, CombatState attackerState,
                           ResourceLocation moveId, CombatMove move, boolean guarded) {
        if (!isGarou(target)) {
            return;
        }
        GarouFight fight = garou(state);
        boolean ate = fight.eating; // an Eat It: already fed (ateIt), and it teaches like a clean hit...
        boolean broke = fight.eatBroke; // ...unless it broke his posture (he lost the gamble: nothing learned)
        fight.eating = false;
        fight.eatBroke = false;
        // a many-palm move (Water Stream's floods) is one blow: only its first contact feeds Hunger or teaches it
        if (attackerState != null && !attackerState.firstContact(target)) {
            return;
        }
        if (!ate) {
            GarouMonster.onHitTaken(state, move, guarded, target.level().getGameTime());
        }
        GarouMimic.watch(target, state, attacker, attackerState, moveId, move, ate ? !broke : !guarded);
    }

    static void tick(LivingEntity entity, CombatState state, GarouFight fight, long now) {
        GarouMonster.tick(entity, state, fight, now);
        dropIntoRemnant(entity, state, fight);
    }

    // ---------------------------------------------------------------- Remnant

    /** Under {@link #REMNANT_HEALTH} of max health. */
    static boolean hurt(LivingEntity entity) {
        return entity.getHealth() < entity.getMaxHealth() * REMNANT_HEALTH;
    }

    /** The first time he's badly hurt in a fight, between moves: into Remnant, swaying, and hitting harder for it. */
    static void dropIntoRemnant(LivingEntity entity, CombatState state, GarouFight fight) {
        if (fight.remnantDropped || !hurt(entity) || state.phase != CombatPhase.IDLE || REMNANT.equals(state.flowPosition)) {
            return;
        }
        fight.remnantDropped = true;
        state.flowPosition = REMNANT;
        state.flowString = 0;
        if (entity instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.noirm.garou.remnant").withStyle(ChatFormatting.DARK_RED), true);
        }
    }
}
