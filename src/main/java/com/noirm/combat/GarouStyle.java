package com.noirm.combat;

import com.noirm.Noirm;
import com.noirm.impact.PowerMoments;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.vfx.Vfx;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Garou's Monster Style (docs/COMBAT_DESIGN.md "Garou"), the first of the five flow styles. The fighter who learns
 * every move used on him:
 * <ul>
 *   <li><b>Hunger</b>: +5 per hit landed, +10 per hit taken, +20 when knocked down, +15 per Eat It; it never drains
 *       during a fight. At 100: <b>Monster Mode</b> (+25% damage and posture, +20% speed, 15% less damage taken,
 *       bigger moves). Hunger then drains over 15 s; hits, landed or taken, feed back only 2 each, at most 40 in all, so the
 *       mode lasts 15 to about 22 s however hard the trade. Once per fight, under 35% health, he <b>Awakens</b>: a heal, the sky darkens, torn clothes, +45% damage. When it
 *       burns out: exhausted for 5 s, and no Hunger for 20 s.</li>
 *   <li><b>Eat It</b> (guard + sneak as a hit lands): half the damage on purpose, a little of it back as health,
 *       +15 Hunger, and the same move thrown straight back.</li>
 *   <li><b>Learning</b>: a move that hits him twice is learned (3 per fight, kept after it, GA6): a 20% chance to guard
 *       it by himself when he isn't swinging; he keeps at most 12 (FlowBook.MAX_LEARNED), and it goes in his Mimic slots. Landing it 20 times turns it dark red (+10% damage, GA25).
 *       One move from each of the other four styles is kept as a <b>fragment</b> (GA27); one can be equipped.</li>
 *   <li><b>Exchanges</b>: 10% less damage in the first two, then +2% per exchange survived, up to +10%.</li>
 * </ul>
 */
public final class GarouStyle {
    public static final ResourceLocation STYLE = Noirm.id("garou");
    /** Dark red to black: Hunger, the trail, the mode's moment. */
    public static final Vfx.Palette PALETTE = new Vfx.Palette(0xFFD8C8, 0x9A0A0A, 0x140202, 0xFF3020);
    public static final String MIMIC = "mimic";

    public static final float HUNGER_MAX = 100f;
    public static final float HUNGER_HIT_LANDED = 5f, HUNGER_HIT_TAKEN = 10f, HUNGER_KNOCKDOWN = 20f, HUNGER_EAT_IT = 15f;
    /** Monster Mode: ticks for a full bar to drain, and what each hit landed feeds back. */
    public static final int MONSTER_TICKS = 300;
    /** In the mode every gain (a hit landed or taken, Eat It) feeds at most this, and at most MONSTER_FEED_MAX in all. */
    public static final float MONSTER_FEED = 2f, MONSTER_FEED_MAX = 40f;
    public static final float MONSTER_DAMAGE = 1.25f, MONSTER_POSTURE = 1.25f, MONSTER_SPEED = 0.20f, MONSTER_TAKEN = 0.85f;
    public static final float AWAKENED_DAMAGE = 1.45f, AWAKENED_POSTURE = 1.5f, AWAKENED_SPEED = 0.30f, AWAKENED_TAKEN = 0.7f;
    /** The Awakening: under this share of health; heals this share of max health. */
    public static final float AWAKENED_HEALTH = 0.35f, AWAKENED_HEAL = 0.2f;
    public static final int EXHAUST_TICKS = 100, HUNGER_FROZEN_TICKS = 400;
    public static final float EAT_IT_STAMINA = 15f, EAT_IT_TAKEN = 0.5f, EAT_IT_HEAL = 0.4f;
    public static final int EAT_IT_COOLDOWN = 40;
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
    private static final UUID SPEED_ID = UUID.fromString("6b1f3c2e-8a51-4d0e-9a7c-3f2b9e6d4a10");

    private GarouStyle() {}

    /** Garou's hooks into the flow engine ({@link FlowSystem#HOOKS}). */
    public static final FlowHooks HOOKS = new FlowHooks() {
        @Override
        public float damageMultiplier(LivingEntity attacker, CombatState state, ResourceLocation moveId) {
            return GarouStyle.damageMultiplier(attacker, state, moveId);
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
            return mimicSlot(entity, state, position, slot);
        }

        @Override
        public ResourceLocation stanceOverride(LivingEntity entity, CombatState state, FlowStyle.Position position) {
            return MIMIC.equals(position.id()) ? mimicStance(entity, state) : null;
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
                endMonster(entity, state, g, entity.level().getGameTime(), true);
            }
        }

        @Override
        public float npcSneakGuardChance() {
            return NPC_EAT_IT_CHANCE;
        }

        @Override
        public MoveFlow borrowedFlow(LivingEntity entity, CombatState state, ResourceLocation moveId) {
            return GarouStyle.borrowedFlow(entity, state, moveId);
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
        public boolean autoGuard(LivingEntity target, CombatState state, ResourceLocation moveId) {
            return GarouStyle.autoGuard(target, state, moveId);
        }

        @Override
        public boolean canEatIt(LivingEntity target, CombatState state) {
            return GarouStyle.canEatIt(target, state);
        }

        @Override
        public float eatItShare() {
            return EAT_IT_TAKEN;
        }

        @Override
        public void ateIt(LivingEntity target, CombatState state, float damageTaken) {
            GarouStyle.ateIt(target, state, damageTaken);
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

    private static FlowBook book(LivingEntity entity) {
        if (entity instanceof Player player) {
            ShinobiData data = ShinobiCapability.get(player).orElse(null);
            return data == null ? null : data.flow();
        }
        return null;
    }

    // ---------------------------------------------------------------- numbers

    public static float damageMultiplier(LivingEntity attacker, CombatState state, ResourceLocation moveId) {
        if (!isGarou(attacker)) {
            return 1f;
        }
        FlowFight fight = state.fight;
        int exchanges = fight == null ? 0 : fight.exchanges;
        float m = exchanges < EARLY_EXCHANGES ? EARLY_DAMAGE : 1f + Math.min(EXCHANGE_BONUS_MAX, EXCHANGE_BONUS * exchanges);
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

    // ---------------------------------------------------------------- Hunger

    /**
     * Adds Hunger (none while it's frozen after Monster Mode). In the mode a gain is cut to {@link #MONSTER_FEED} and the
     * mode's feeding stops at {@link #MONSTER_FEED_MAX}: trading blows slows the drain, it can't hold the mode up forever.
     */
    static void addHunger(CombatState state, float amount, long now) {
        GarouFight fight = garou(state);
        if (fight.monsterStage == 0 && now < fight.hungerFrozenUntil) {
            return;
        }
        if (fight.monsterStage > 0) {
            amount = Math.max(0f, Math.min(Math.min(amount, MONSTER_FEED), MONSTER_FEED_MAX - fight.monsterFed));
            fight.monsterFed += amount;
        }
        fight.hunger = Math.min(HUNGER_MAX, fight.hunger + amount);
    }

    /** Feeds Hunger as a hit would, with every rule of {@link #addHunger} (tests, other systems). */
    public static void feed(LivingEntity entity, float amount) {
        addHunger(CombatStates.get(entity), amount, entity.level().getGameTime());
    }

    /** Sets Hunger (commands, tests). */
    public static void setHunger(LivingEntity entity, float value) {
        CombatState state = CombatStates.get(entity);
        GarouFight fight = garou(state);
        fight.hunger = Math.max(0f, Math.min(HUNGER_MAX, value));
        fight.hungerFrozenUntil = 0;
        state.fight().touched = entity.level().getGameTime();
    }

    static void onHitLanded(LivingEntity attacker, CombatState state, LivingEntity target, ResourceLocation moveId, boolean guarded) {
        if (!isGarou(attacker) || !FlowSystem.worthMastering(target)) {
            return; // a cow or a training dummy feeds no Hunger and trains no copied move
        }
        long now = attacker.level().getGameTime();
        addHunger(state, garou(state).monsterStage > 0 ? MONSTER_FEED : HUNGER_HIT_LANDED, now);
        FlowBook book = book(attacker);
        if (!guarded && book != null && moveId != null && book.hasLearned(moveId.toString())) {
            int before = book.practice(moveId.toString());
            book.practise(moveId.toString());
            if (before + 1 == PRACTICE_MASTERED && attacker instanceof Player player) {
                player.displayClientMessage(Component.translatable("message.noirm.garou.mastered", moveName(moveId))
                        .withStyle(ChatFormatting.DARK_RED), true);
            }
        }
    }

    static void onHitTaken(LivingEntity target, CombatState state, LivingEntity attacker, CombatState attackerState,
                           ResourceLocation moveId, CombatMove move, boolean guarded) {
        if (!isGarou(target)) {
            return;
        }
        long now = target.level().getGameTime();
        GarouFight fight = garou(state);
        boolean ate = fight.eating; // an Eat It: already fed (ateIt), and it teaches like a clean hit
        fight.eating = false;
        if (!ate) {
            boolean floored = !guarded && (move.hit().knockdown() || move.hit().ender() == CombatMove.Hit.Ender.KNOCKDOWN);
            addHunger(state, HUNGER_HIT_TAKEN + (floored ? HUNGER_KNOCKDOWN : 0f), now);
        }
        if (guarded && !ate || !teaches(attacker, attackerState, moveId, move)) {
            return; // only clean, bare-handed hits teach, and a Garou has nothing to learn from another
        }
        int seen = fight.seen.merge(moveId, 1, Integer::sum);
        if (seen >= LEARN_HITS && !knows(target, state, moveId) && fight.learnedHere.size() < LEARN_PER_FIGHT) {
            learn(target, state, moveId);
        }
        ResourceLocation attackerStyle = CombatSystem.styleFor(attacker);
        String style = attackerStyle.toString();
        FlowBook book = book(target);
        if (book != null && fragmentStyle(attackerStyle) && book.keepFragment(style, moveId.toString())
                && target instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.noirm.garou.fragment", moveName(moveId),
                    Component.translatable("style.noirm." + new ResourceLocation(style).getPath())).withStyle(ChatFormatting.RED), false);
        }
    }

    /**
     * Whether a hit with {@code moveId} can teach Garou: a plain strike (not a grab, not a counter) thrown bare-handed by
     * someone who isn't Garou. A sword cut can't be learned by a man with no sword.
     */
    static boolean teaches(LivingEntity attacker, CombatState attackerState, ResourceLocation moveId, CombatMove move) {
        if (moveId == null || move == null || move.hit().clinch() != CombatMove.Hit.Clinch.NONE || isGarou(attacker)
                || attackerState != null && attackerState.hasCounter() || !FlowSystem.bareHanded(attacker)) {
            return false;
        }
        // a counter is a counter whatever style throws it: the style's own, or the shared one styles without fall back on
        // (the hit clears the counter flag before the hooks run, so the move itself is what tells)
        CombatStyle style = CombatData.style(CombatSystem.styleFor(attacker));
        return !moveId.equals(CombatStyle.DEFAULT_COUNTER) && (style == null || !moveId.equals(style.counterMove()));
    }

    /**
     * The flow a learned move plays with while it sits on one of Mimic's buttons: Mimic to Mimic, a jab, so a string
     * of copied moves chains like any other. A learned move that isn't on a button has no flow (it doesn't chain).
     */
    static MoveFlow borrowedFlow(LivingEntity entity, CombatState state, ResourceLocation moveId) {
        if (!isGarou(entity) || !MIMIC.equals(state.flowPosition) || !mimicMoves(entity, state).contains(moveId)) {
            return null;
        }
        return new MoveFlow(MIMIC, MIMIC, MoveFlow.Weight.JAB);
    }

    /** "I've seen this one": the move is learned (kept by a player), the eyes flash, time slows for a beat. */
    public static void learn(LivingEntity entity, CombatState state, ResourceLocation moveId) {
        garou(state).learnedHere.add(moveId);
        FlowBook book = book(entity);
        if (book != null) {
            book.learn(moveId.toString());
        }
        state.timeScale = 0.6f;
        state.timeScaleTicks = 6;
        if (entity.level() instanceof ServerLevel level) {
            Vec3 eyes = entity.getEyePosition();
            Vfx.burst(level, Vfx.spark(PALETTE.accent(), 0.12f, 8), eyes, 6, 0.15, 0.02);
            level.playSound(null, eyes.x, eyes.y, eyes.z, SoundEvents.ENDER_EYE_DEATH, SoundSource.PLAYERS, 0.6f, 1.6f);
        }
        if (entity instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.noirm.garou.learned", moveName(moveId))
                    .withStyle(ChatFormatting.RED, ChatFormatting.ITALIC), true);
        }
    }

    /** A move's name: {@code move.noirm.<style>.<move>} where the lang has it, else its id made readable. */
    public static Component moveName(ResourceLocation moveId) {
        String path = moveId.getPath();
        String last = path.substring(path.lastIndexOf('/') + 1).replace('_', ' ');
        String pretty = last.isEmpty() ? path : Character.toUpperCase(last.charAt(0)) + last.substring(1);
        return Component.translatableWithFallback("move.noirm." + path.replace('/', '.'), pretty);
    }

    /** Whether {@code entity} knows {@code moveId} (learned in this fight, or kept from an earlier one). */
    public static boolean knows(LivingEntity entity, CombatState state, ResourceLocation moveId) {
        GarouFight g = garouIfPresent(state);
        if (g != null && g.learnedHere.contains(moveId)) {
            return true;
        }
        FlowBook book = book(entity);
        return book != null && book.hasLearned(moveId.toString());
    }

    /**
     * A learned move coming at a Garou fighter who isn't swinging: 20% of the time ({@link #AUTO_GUARD}) he guards it by himself. Rolled on
     * the fight's own seeded generator, so a test is repeatable.
     */
    public static boolean autoGuard(LivingEntity target, CombatState state, ResourceLocation moveId) {
        if (moveId == null || !isGarou(target) || !knows(target, state, moveId)) {
            return false;
        }
        if (state.phase != CombatPhase.IDLE && state.phase != CombatPhase.RECOVERY) {
            return false;
        }
        return garou(state).rolls.nextFloat() < AUTO_GUARD;
    }

    // ---------------------------------------------------------------- Mimic

    /**
     * The Mimic position's three slots (light, heavy, third; null = the position's own move): moves pinned in the style
     * book stay where they were put, the other slots take the newest learned moves (oldest of them first), and an
     * equipped fragment always takes the last slot.
     */
    public static List<ResourceLocation> mimicMoves(LivingEntity entity, CombatState state) {
        List<ResourceLocation> all = new ArrayList<>();
        FlowBook book = book(entity);
        if (book != null) {
            for (String m : book.learnedMoves()) {
                ResourceLocation id = ResourceLocation.tryParse(m);
                if (id != null && CombatData.move(id) != null) {
                    all.add(id);
                }
            }
        }
        GarouFight here = garouIfPresent(state);
        if (here != null) {
            for (ResourceLocation id : here.learnedHere) {
                if (!all.contains(id) && CombatData.move(id) != null) {
                    all.add(id);
                }
            }
        }
        ResourceLocation[] slots = new ResourceLocation[MIMIC_SLOTS];
        if (book != null) {
            for (int i = 0; i < MIMIC_SLOTS; i++) {
                ResourceLocation pin = ResourceLocation.tryParse(book.mimicPin(i));
                if (pin != null && all.contains(pin)) {
                    slots[i] = pin;
                }
            }
        }
        List<ResourceLocation> free = new ArrayList<>(all);
        for (ResourceLocation pinned : slots) {
            free.remove(pinned);
        }
        String fragment = book == null || book.equippedFragment().isEmpty() ? "" : book.fragment(book.equippedFragment());
        ResourceLocation frag = fragment.isEmpty() ? null : ResourceLocation.tryParse(fragment);
        if (frag != null && CombatData.move(frag) == null) {
            frag = null;
        }
        if (frag != null) {
            free.remove(frag);
            for (int i = 0; i < MIMIC_SLOTS; i++) {
                if (frag.equals(slots[i])) {
                    slots[i] = null;
                }
            }
            slots[MIMIC_SLOTS - 1] = frag;
        }
        int empty = 0;
        for (ResourceLocation s : slots) {
            empty += s == null ? 1 : 0;
        }
        List<ResourceLocation> newest = free.subList(Math.max(0, free.size() - empty), free.size());
        int next = 0;
        for (int i = 0; i < MIMIC_SLOTS && next < newest.size(); i++) {
            if (slots[i] == null) {
                slots[i] = newest.get(next++);
            }
        }
        return java.util.Arrays.asList(slots);
    }

    /** A Mimic slot's move, or null (not Garou, not the Mimic position, an empty slot: the position's own deck). */
    static ResourceLocation mimicSlot(LivingEntity entity, CombatState state, FlowStyle.Position position, String slot) {
        if (!MIMIC.equals(position.id()) || !isGarou(entity)) {
            return null;
        }
        int index = switch (slot) {
            case "light" -> 0;
            case "heavy" -> 1;
            default -> 2;
        };
        List<ResourceLocation> slots = mimicMoves(entity, state);
        return index < slots.size() ? slots.get(index) : null;
    }

    /** The stance the Mimic position copies: the opponent's own, or null (the position's). */
    static ResourceLocation mimicStance(LivingEntity entity, CombatState state) {
        LivingEntity partner = FlowSystem.partner(entity, state);
        CombatState theirs = partner == null ? null : CombatStates.getIfPresent(partner);
        return theirs == null ? null : theirs.stanceAnimation;
    }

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

    // ---------------------------------------------------------------- Eat It

    /** Guard + sneak as a hit lands, ready and paid for. */
    public static boolean canEatIt(LivingEntity target, CombatState state) {
        if (!isGarou(target) || !state.guarding || !target.isShiftKeyDown() && !target.isCrouching()) {
            return false;
        }
        long now = target.level().getGameTime();
        if (now < garou(state).eatItReadyAt) {
            return false;
        }
        if (target instanceof Player player && !player.getAbilities().instabuild) {
            ShinobiData data = ShinobiCapability.get(player).orElse(null);
            return data != null && data.getStamina() >= EAT_IT_STAMINA;
        }
        return true;
    }

    /** Pays for an Eat It (stamina, the cooldown) and feeds Hunger; the damage and the riposte are CombatSystem's. */
    static void ateIt(LivingEntity target, CombatState state, float damageTaken) {
        long now = target.level().getGameTime();
        GarouFight g = garou(state);
        g.eatItReadyAt = now + EAT_IT_COOLDOWN;
        g.eating = true; // the hit's own onHitTaken comes next: no second Hunger, and it may teach
        if (target instanceof Player player && !player.getAbilities().instabuild) {
            ShinobiCapability.get(player).ifPresent(d -> d.tryConsumeStamina(EAT_IT_STAMINA));
        }
        addHunger(state, HUNGER_EAT_IT, now);
        target.heal(damageTaken * EAT_IT_HEAL);
        if (target.level() instanceof ServerLevel level) {
            Vec3 chest = target.position().add(0, target.getBbHeight() * 0.6, 0);
            Vfx.burst(level, Vfx.spark(PALETTE.mid(), 0.18f, 10), chest, 10, 0.3, 0.05);
            level.playSound(null, chest.x, chest.y, chest.z, SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 0.9f, 0.6f);
        }
        if (target instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.noirm.garou.eat_it").withStyle(ChatFormatting.DARK_RED), true);
        }
    }

    // ---------------------------------------------------------------- Monster Mode

    static void tick(LivingEntity entity, CombatState state, GarouFight fight, long now) {
        tearClothes(entity, fight);
        dropIntoRemnant(entity, state, fight);
        if (fight.monsterStage == 0) {
            if (fight.hunger >= HUNGER_MAX) {
                enterMonster(entity, fight);
            }
            return;
        }
        fight.monsterTicks++;
        fight.hunger = Math.max(0f, fight.hunger - HUNGER_MAX / MONSTER_TICKS);
        if (!fight.awakenedUsed && entity.getHealth() < entity.getMaxHealth() * AWAKENED_HEALTH) {
            awaken(entity, fight);
        }
        if (fight.monsterStage >= 2 && fight.monsterTicks % 40 == 0) {
            entity.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 45, 0, false, false, true));
        }
        if (fight.monsterTicks % 4 == 0 && entity.level() instanceof ServerLevel level) {
            Vec3 c = entity.position().add(0, entity.getBbHeight() * 0.55, 0);
            Vfx.burst(level, Vfx.smoke(fight.monsterStage >= 2 ? 0x050008 : PALETTE.edge(), 0.6f, 16), c, 2, 0.35, 0.01);
        }
        if (fight.hunger <= 0f) {
            endMonster(entity, state, fight, now, true);
        }
    }

    /** Hunger hit 100: Monster Mode. */
    public static void enterMonster(LivingEntity entity, GarouFight fight) {
        fight.monsterStage = 1;
        fight.monsterTicks = 0;
        fight.monsterFed = 0f;
        fight.hunger = HUNGER_MAX;
        speed(entity, MONSTER_SPEED);
        PowerMoments.play(entity, PowerMoments.Form.MONSTER, 1, PALETTE);
        if (entity instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.noirm.garou.monster").withStyle(ChatFormatting.DARK_RED,
                    ChatFormatting.BOLD), true);
        }
    }

    /** The Awakening: once per fight. A heal, the sky darkens, the clothes shred, and a hint of something far bigger. */
    public static void awaken(LivingEntity entity, GarouFight fight) {
        fight.monsterStage = 2;
        fight.awakenedUsed = true;
        fight.monsterFed = 0f; // a second wind: a fresh bar and a fresh feeding budget
        fight.hunger = HUNGER_MAX;
        entity.heal(entity.getMaxHealth() * AWAKENED_HEAL);
        speed(entity, AWAKENED_SPEED);
        PowerMoments.play(entity, PowerMoments.Form.MONSTER, 2, PALETTE);
        shred(entity, 40);
        if (entity instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.noirm.garou.awakened").withStyle(ChatFormatting.DARK_RED,
                    ChatFormatting.BOLD), true);
            player.sendSystemMessage(Component.translatable("message.noirm.garou.cosmic").withStyle(ChatFormatting.DARK_PURPLE,
                    ChatFormatting.ITALIC));
        }
    }

    /** The mode burns out: exhausted for a moment, Hunger empty and frozen for a while. */
    static void endMonster(LivingEntity entity, CombatState state, GarouFight fight, long now, boolean exhausted) {
        fight.monsterStage = 0;
        fight.monsterTicks = 0;
        fight.hunger = 0f;
        fight.hungerFrozenUntil = now + HUNGER_FROZEN_TICKS;
        fight.tearShown = 0;
        speed(entity, 0f);
        if (exhausted && entity.isAlive()) {
            entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, EXHAUST_TICKS, 1, false, true, true));
            entity.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, EXHAUST_TICKS, 0, false, true, true));
            PowerMoments.exhausted(entity, PowerMoments.Form.MONSTER, PALETTE);
        }
        state.markDirty();
    }

    /** Ends Monster Mode at once with no exhaustion (the flow commands and game tests). */
    public static void calm(LivingEntity entity) {
        CombatState state = CombatStates.getIfPresent(entity);
        GarouFight g = garouIfPresent(state);
        if (g != null && g.monsterStage > 0) {
            endMonster(entity, state, g, entity.level().getGameTime(), false);
            g.hungerFrozenUntil = 0;
        }
    }

    private static void speed(LivingEntity entity, float amount) {
        AttributeInstance attr = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (attr == null) {
            return;
        }
        attr.removeModifier(SPEED_ID);
        if (amount > 0f) {
            attr.addTransientModifier(new AttributeModifier(SPEED_ID, "noirm garou monster", amount, AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
    }

    /** GA19: the clothes tear as Hunger rises (at 50, 75 and 100), until there's art: shreds of cloth fly off. */
    private static void tearClothes(LivingEntity entity, GarouFight fight) {
        int step = fight.hunger >= 100f ? 3 : fight.hunger >= 75f ? 2 : fight.hunger >= 50f ? 1 : 0;
        if (step > fight.tearShown) {
            fight.tearShown = step;
            shred(entity, 8 + 6 * step);
        } else if (step < fight.tearShown && fight.monsterStage == 0) {
            fight.tearShown = step;
        }
    }

    private static void shred(LivingEntity entity, int count) {
        if (entity.level() instanceof ServerLevel level) {
            Vec3 c = entity.position().add(0, entity.getBbHeight() * 0.6, 0);
            level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.BLACK_WOOL)), c.x, c.y, c.z, count,
                    0.3, 0.4, 0.3, 0.12);
            level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.RED_WOOL)), c.x, c.y, c.z, count / 2,
                    0.3, 0.4, 0.3, 0.1);
            level.playSound(null, c.x, c.y, c.z, SoundEvents.WOOL_BREAK, SoundSource.PLAYERS, 0.8f, 0.7f);
        }
    }
}
