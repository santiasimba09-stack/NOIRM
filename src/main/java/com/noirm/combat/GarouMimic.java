package com.noirm.combat;

import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.vfx.Vfx;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import static com.noirm.combat.GarouStyle.*;

/**
 * Garou the copycat (docs/COMBAT_DESIGN.md "Garou", GA6, GA27, GA29): a move that hits him cleanly twice is learned,
 * a learned move is sometimes guarded by itself, the Mimic position throws the learned moves, and Eat It takes a blow on
 * purpose to throw the very same move back. The numbers are {@link GarouStyle}'s; the fight's part is {@link GarouFight},
 * what lasts is the player's {@link FlowBook}.
 */
public final class GarouMimic {
    private GarouMimic() {}

    // ---------------------------------------------------------------- learning

    /** A learned move he landed cleanly: practice, until it is mastered (dark red, +10%). */
    static void practise(LivingEntity attacker, ResourceLocation moveId, boolean guarded) {
        FlowBook book = book(attacker);
        if (guarded || book == null || moveId == null || !book.hasLearned(moveId.toString())) {
            return;
        }
        int before = book.practice(moveId.toString());
        book.practise(moveId.toString());
        if (before + 1 == PRACTICE_MASTERED && attacker instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.noirm.garou.mastered", moveName(moveId))
                    .withStyle(ChatFormatting.DARK_RED), true);
        }
    }

    /**
     * A blow that hit him: a clean, bare-handed one (or an eaten one) counts towards learning it, and a move from one of
     * the other new styles is kept as a fragment.
     */
    static void watch(LivingEntity target, CombatState state, LivingEntity attacker, CombatState attackerState,
                      ResourceLocation moveId, CombatMove move, boolean clean) {
        if (!clean || !teaches(attacker, attackerState, moveId, move)) {
            return; // only clean, bare-handed hits teach, and a Garou has nothing to learn from another
        }
        GarouFight fight = garou(state);
        int seen = fight.seen.merge(moveId, 1, Integer::sum);
        if (seen >= (com.noirm.dojutsu.Sharingan.activeStage(target) > 0 ? 1 : LEARN_HITS) && !knows(target, state, moveId) && fight.learnedHere.size() < LEARN_PER_FIGHT) {
            learn(target, state, moveId);
        }
        ResourceLocation attackerStyle = CombatSystem.styleFor(attacker);
        String style = attackerStyle.toString();
        FlowBook book = book(target);
        if (book != null && fragmentStyle(attackerStyle) && book.keepFragment(style, moveId.toString())
                && target instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.noirm.garou.fragment", moveName(moveId),
                    Component.translatable("style.noirm." + attackerStyle.getPath())).withStyle(ChatFormatting.RED), false);
        }
    }

    /**
     * Whether a hit with {@code moveId} can teach Garou: a plain strike (not a grab, not a counter, not a move only a
     * style's own resource pays for) thrown bare-handed by someone who isn't Garou. A sword cut can't be learned by a man
     * with no sword.
     */
    static boolean teaches(LivingEntity attacker, CombatState attackerState, ResourceLocation moveId, CombatMove move) {
        if (moveId == null || move == null || move.hit().clinch() != CombatMove.Hit.Clinch.NONE || isGarou(attacker)
                || attackerState != null && attackerState.hasCounter() || !FlowSystem.bareHanded(attacker)
                || !FlowSystem.copyable(attacker, moveId)) { // a flood paid for with Flow: nothing a Mimic button can throw
            return false;
        }
        // a counter is a counter whatever style throws it: the style's own, or the shared one styles without fall back on
        // (the hit clears the counter flag before the hooks run, so the move itself is what tells)
        CombatStyle style = CombatData.style(CombatSystem.styleFor(attacker));
        return !moveId.equals(CombatStyle.DEFAULT_COUNTER) && (style == null || !moveId.equals(style.counterMove()));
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
     * A learned move coming at a Garou fighter who stands ready (not swinging, not recovering) and faces it: 20% of the
     * time ({@link GarouStyle#AUTO_GUARD}) he guards it by himself. Not right after an Eat It, while he is still swallowing
     * that blow. Rolled on the fight's own seeded generator, so a test is repeatable. {@code attacker} may be null (tests):
     * then facing isn't checked.
     */
    public static boolean autoGuard(LivingEntity target, CombatState state, LivingEntity attacker, ResourceLocation moveId) {
        if (moveId == null || !isGarou(target) || !knows(target, state, moveId) || state.phase != CombatPhase.IDLE
                || attacker != null && !CombatSystem.isFacing(target, attacker)) {
            return false;
        }
        GarouFight g = garou(state);
        if (target.level().getGameTime() < g.autoGuardOffUntil) {
            return false;
        }
        return g.rolls.nextFloat() < AUTO_GUARD;
    }

    // ---------------------------------------------------------------- the Mimic position

    /**
     * The Mimic position's three slots (light, heavy, third; null = the position's own move): moves pinned in the style
     * book stay where they were put, the other slots take the newest learned moves (oldest of them first), and an
     * equipped fragment always takes the last slot.
     */
    public static List<ResourceLocation> mimicMoves(LivingEntity entity, CombatState state) {
        FlowBook book = book(entity);
        GarouFight here = garouIfPresent(state);
        if (here == null) {
            return workOutMimic(book, null);
        }
        long now = entity.level().getGameTime();
        // a value key (copies of every input, compared with equals): a hash can collide and serve a stale list
        List<Object> key = book == null ? Arrays.asList(new ArrayList<>(here.learnedHere))
                : Arrays.asList(new ArrayList<>(book.learnedMoves()), book.mimicPin(0), book.mimicPin(1),
                book.mimicPin(2), book.equippedFragment(), new ArrayList<>(here.learnedHere));
        if (here.mimicAt != now || !Objects.equals(here.mimicKey, key) || here.mimicCache == null) {
            here.mimicCache = workOutMimic(book, here);
            here.mimicAt = now;
            here.mimicKey = key;
        }
        return here.mimicCache;
    }

    /** The slots, worked out from scratch (see {@link #mimicMoves}). */
    private static List<ResourceLocation> workOutMimic(FlowBook book, GarouFight here) {
        List<ResourceLocation> all = new ArrayList<>();
        if (book != null) {
            for (String m : book.learnedMoves()) {
                ResourceLocation id = ResourceLocation.tryParse(m);
                if (id != null && CombatData.move(id) != null) {
                    all.add(id);
                }
            }
        }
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
        return Collections.unmodifiableList(Arrays.asList(slots));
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
    public static ResourceLocation mimicStance(LivingEntity entity, CombatState state) {
        LivingEntity partner = FlowSystem.partner(entity, state);
        if (partner == null || !FlowSystem.bareHanded(partner)) {
            return null; // a sword stance on empty hands reads wrong: he only mirrors a fist fighter's stance
        }
        CombatState theirs = CombatStates.getIfPresent(partner);
        return theirs == null ? null : theirs.stanceAnimation;
    }

    /**
     * Ticks a copied move fades in over when he throws it from Mimic: it was made for another style's stance, and
     * Mimic's stance is whatever he copied, so its first frame never matches (0 for anything else, his own Mimic moves
     * included: their animations carry their own blend).
     */
    public static int copiedBlend(LivingEntity entity, CombatState state, ResourceLocation moveId) {
        return copiedBlend(entity, state, moveId, false);
    }

    /** As above; {@code thrownBack}: Eat It's answer, their own move thrown straight back (from any position). */
    public static int copiedBlend(LivingEntity entity, CombatState state, ResourceLocation moveId, boolean thrownBack) {
        if (moveId == null || ownMove(moveId) || !isGarou(entity)) {
            return 0;
        }
        return thrownBack || borrowedFlow(entity, state, moveId) != null ? COPIED_BLEND_TICKS : 0;
    }

    /** One of Garou's own moves ({@code noirm:garou/...}), not a copy. */
    static boolean ownMove(ResourceLocation moveId) {
        return moveId.getNamespace().equals(STYLE.getNamespace()) && moveId.getPath().startsWith(STYLE.getPath() + "/");
    }

    /**
     * The flow a learned move plays with while it sits on one of Mimic's buttons: Mimic to Mimic, a jab, so a string
     * of copied moves chains like any other (a copied finisher too: it's his jab now). A learned move that isn't on a
     * button has no flow (it doesn't chain).
     */
    static MoveFlow borrowedFlow(LivingEntity entity, CombatState state, ResourceLocation moveId) {
        if (!isGarou(entity) || !MIMIC.equals(state.flowPosition) || !mimicMoves(entity, state).contains(moveId)) {
            return null;
        }
        return new MoveFlow(MIMIC, MIMIC, MoveFlow.Weight.JAB);
    }

    // ---------------------------------------------------------------- Eat It

    /** Guard + sneak as a hit lands, ready and paid for. */
    public static boolean canEatIt(LivingEntity target, CombatState state) {
        if (!isGarou(target) || !state.guarding || !target.isShiftKeyDown() && !target.isCrouching()) {
            return false;
        }
        // a player presses sneak after raising the guard: sneak still held from a third-slot move isn't an Eat It
        if (target instanceof Player && state.sneakPressedAt < state.guardStartTick) {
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

    /**
     * Pays for an Eat It (stamina, the cooldown, no auto-guard for a moment) and feeds Hunger; the damage, the posture
     * and the riposte are CombatSystem's.
     */
    static void ateIt(LivingEntity target, CombatState state, float damageTaken, boolean broke) {
        long now = target.level().getGameTime();
        GarouFight g = garou(state);
        g.eatItReadyAt = now + EAT_IT_COOLDOWN;
        g.autoGuardOffUntil = now + EAT_IT_AUTO_GUARD_OFF;
        g.eating = true; // the hit's own onHitTaken comes next: no second Hunger, and it may teach
        g.eatBroke = broke; // ...unless it broke him
        if (target instanceof Player player && !player.getAbilities().instabuild) {
            ShinobiCapability.get(player).ifPresent(d -> d.tryConsumeStamina(EAT_IT_STAMINA));
        }
        if (!broke) { // a blow that broke him pays nothing back: the cost and the cooldown stand, the reward doesn't
            GarouMonster.addHunger(state, HUNGER_EAT_IT, now);
            target.heal(damageTaken * EAT_IT_HEAL);
        }
        if (target.level() instanceof ServerLevel level) {
            Vec3 chest = target.position().add(0, target.getBbHeight() * 0.6, 0);
            Vfx.burst(level, Vfx.spark(PALETTE.mid(), 0.18f, 10), chest, 10, 0.3, 0.05);
            level.playSound(null, chest.x, chest.y, chest.z, SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 0.9f, 0.6f);
        }
        if (target instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.noirm.garou.eat_it").withStyle(ChatFormatting.DARK_RED), true);
        }
    }
}
