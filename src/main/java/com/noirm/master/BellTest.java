package com.noirm.master;

import com.noirm.ally.Crew;
import com.noirm.combat.CombatSystem;
import com.noirm.entity.MasterNinja;
import com.noirm.entity.ShadowClone;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Kakashi's bell test ({@code "trial": "bell"}; docs/WAVE_MASTERS.md, section B). He fights lightly (the spar rules:
 * nobody gets hurt) for {@code test.seconds}; the first clean hit on him takes a bell.
 * <ul>
 *   <li><b>Teamwork:</b> a bell taken by a teammate (your shadow clone, a crew mate or your hound), or after a
 *       teammate's hit set it up: you pass.</li>
 *   <li><b>Solo:</b> you take a bell, but there are two bells and you came alone. Give it to a teammate
 *       (use the bell on them): you put a teammate first, and pass. Keep it until time runs out: you fail.</li>
 *   <li>Alone, with nobody to share with, it fails by design; each failure, his hints get plainer.</li>
 * </ul>
 */
public final class BellTest {
    public static final String TRIAL = "bell";
    /** Hints get plainer after this many failures. */
    public static final int MAX_HINT = 3;

    private static final Map<MasterNinja, Trial> TRIALS = new WeakHashMap<>();

    /** One bell test in progress. */
    public static final class Trial {
        final UUID student;
        boolean teammateHit;
        boolean studentHasBell;

        Trial(UUID student) {
            this.student = student;
        }

        public boolean teammateHit() {
            return teammateHit;
        }

        public boolean studentHasBell() {
            return studentHasBell;
        }
    }

    private BellTest() {}

    public static Trial trial(MasterNinja master) {
        return TRIALS.get(master);
    }

    public static boolean active(MasterNinja master) {
        return TRIALS.containsKey(master) && master.isSparring();
    }

    /** Whether talking-to-spar with this master means the bell test: their trial is "bell" and it's due (the test, or a bell step). */
    public static boolean wants(Player player, MasterNinja master) {
        MasterDefinition def = master.definition();
        if (def == null || !TRIAL.equals(def.trial())) {
            return false;
        }
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return false;
        }
        if (!data.masters().passed(master.masterId().toString())) {
            return true;
        }
        ApprenticeRecord rec = data.masters().apprenticeIfAny(master.masterId().toString());
        Apprenticeship.Step step = rec == null ? null : Apprentices.currentStep(def, rec);
        return step != null && Apprenticeship.Step.BELL.equals(step.type());
    }

    public static boolean start(Player player, MasterNinja master) {
        MasterDefinition def = master.definition();
        CombatSystem.setCombatMode(player, true);
        master.beginSpar(player);
        TRIALS.put(master, new Trial(player.getUUID()));
        ResourceLocation id = master.masterId();
        Apprentices.say(player, id, Component.translatable("master.noirm." + id.getPath() + ".bell_start", def.test().seconds()));
        player.sendSystemMessage(Component.translatable("message.noirm.bell.rules").withStyle(ChatFormatting.GOLD));
        player.level().playSound(null, master.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.NEUTRAL, 0.8f, 1.6f);
        return true;
    }

    /** Whether {@code entity} fights on {@code student}'s side: their shadow clone, crew mate or hound. */
    public static boolean teammate(Player student, Entity entity) {
        if (student == null || entity == null || entity == student) {
            return false;
        }
        if (entity instanceof ShadowClone clone) {
            return clone.isOwnedBy(student);
        }
        if (entity instanceof com.noirm.hound.NinjaHound hound) {
            return student.getUUID().equals(hound.getOwnerUUID());
        }
        return entity instanceof LivingEntity living && student.getUUID().equals(Crew.sideOf(living));
    }

    /** A clean hit on the master during the test (from the student or a teammate): a bell is taken. */
    public static void onHit(MasterNinja master, Entity attacker) {
        Trial trial = TRIALS.get(master);
        Player student = master.sparPartner();
        if (trial == null || student == null || trial.studentHasBell) {
            return;
        }
        if (teammate(student, attacker)) {
            trial.teammateHit = true;
            master.endSpar(true, "message.noirm.bell.passed_team");
            return;
        }
        if (attacker == student) {
            trial.studentHasBell = true;
            ItemStack bell = new ItemStack(MasterItems.TRAINING_BELL.get());
            if (!student.getInventory().add(bell)) {
                student.drop(bell, false);
            }
            student.level().playSound(null, master.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.NEUTRAL, 1f, 2f);
            Apprentices.say(student, master.masterId(), Component.translatable("master.noirm." + master.masterId().getPath() + ".bell_taken"));
        }
    }

    /** The student gives their bell to {@code mate}. Returns whether that passed the test. */
    public static boolean giveBell(Player student, LivingEntity mate) {
        if (!teammate(student, mate)) {
            return false;
        }
        for (var entry : TRIALS.entrySet()) {
            MasterNinja master = entry.getKey();
            Trial trial = entry.getValue();
            if (master.sparPartner() == student && trial.studentHasBell) {
                master.endSpar(true, "message.noirm.bell.passed_gift");
                return true;
            }
        }
        return false;
    }

    /** The test ended (passed or not): the bells go back; a failure counts and earns a plainer hint. */
    public static boolean ended(Player student, MasterNinja master, boolean passed) {
        Trial trial = TRIALS.remove(master);
        if (trial == null) {
            return false;
        }
        student.getInventory().clearOrCountMatchingItems(s -> s.is(MasterItems.TRAINING_BELL.get()), -1, student.inventoryMenu.getCraftSlots());
        ShinobiData data = ShinobiCapability.get(student).orElse(null);
        ResourceLocation id = master.masterId();
        if (passed || data == null || id == null) {
            return true;
        }
        ApprenticeRecord rec = Apprentices.record(data, id);
        rec.bellFails++;
        data.markDirty();
        int hint = Math.min(MAX_HINT, rec.bellFails);
        Apprentices.say(student, id, Component.translatable("master.noirm." + id.getPath() + ".bell_fail." + hint));
        return true;
    }
}
