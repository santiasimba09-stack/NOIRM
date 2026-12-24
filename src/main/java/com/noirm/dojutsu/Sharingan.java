package com.noirm.dojutsu;

import com.noirm.jutsu.JutsuData;
import com.noirm.jutsu.JutsuUser;
import com.noirm.network.NoirmNetwork;
import com.noirm.network.PowerPackets;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.PowerVisuals;
import com.noirm.player.ShinobiData;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * The Sharingan. Uchiha are born with it dormant; it awakens in one of several ways (see
 * {@link SharinganAwakening}), then grows from 1 to 3 tomoe through use in real fights and
 * further awakenings. While active (it drains chakra):
 * <ul>
 *   <li>1+ tomoe: perception +25% per tomoe — enemy wind-ups look slower</li>
 *   <li>2+ tomoe: precognition — attackers glow and you're warned before their hit lands; the
 *       Sharingan genjutsu can be cast</li>
 *   <li>3 tomoe: copy — watching someone cast a jutsu teaches it to you</li>
 * </ul>
 */
public final class Sharingan {
    public static final ResourceLocation GENJUTSU = com.noirm.Noirm.id("sharingan/genjutsu");
    /** Chakra drained per tick per tomoe: 0.8/s at 1 tomoe, 2.4/s at 3 (regen is 1/s). */
    public static final float DRAIN_PER_TICK_PER_STAGE = 0.04f;
    /** A child of both clans opens both eyes at once, and pays for both. */
    public static final float FUSED_DRAIN = 2f;
    /** Mastery XP to reach 2 and 3 tomoe through use (awakenings also advance it). */
    public static final int[] STAGE_XP = {0, 0, 300, 1200};
    // How the eyes grow (only while open, and only in real fights; see the javadoc of addXp):
    /** Each second in a real fight: this × how much stronger the opponent is (0.5–3×). */
    public static final float FIGHT_XP_PER_SECOND = 1f;
    /** Each hit you land on a real opponent: this × their strength ratio. */
    public static final float HIT_XP = 2f;
    /** A perfect dodge or parry, and the extra when the eyes warned you of that very attack. */
    public static final int CLUTCH_XP = 10;
    public static final int FORESEEN_XP = 15;
    /** How recent a precognition warning must be for the dodge to count as foreseen. */
    public static final int FORESEEN_TICKS = 40;
    /** Reading an opponent's jutsu with 1–2 tomoe (3 tomoe copy it instead); once per cooldown. */
    public static final int STUDY_XP = 15;
    public static final int STUDY_COOLDOWN_TICKS = 100;
    /** Seeing a comrade fall with the eyes already awakened deepens them. */
    public static final int ALLY_LOSS_XP = 150;
    /** The training dummy (drills) can teach the eyes at most this much in total. */
    public static final int DRILL_XP_CAP = 100;
    /** A fight is "on" for this long after the last blow traded with a real opponent. */
    public static final int FIGHT_MEMORY_TICKS = 100;
    /** Strength ratio limits for the XP multiplier. */
    public static final float MIN_FOE_RATIO = 0.5f;
    public static final float MAX_FOE_RATIO = 3f;
    /** After awakening or gaining a tomoe, the eyes stay open this long without draining chakra. */
    public static final int FREE_TICKS_AFTER_GROWTH = 200;
    public static final int PRECOGNITION_STAGE = 2;
    public static final int COPY_STAGE = 3;
    public static final double COPY_RANGE = 16;
    /** An implanted eye (not born an Uchiha): 0.5 chakra a second, always (regen is 1/s). */
    public static final float TRANSPLANT_DRAIN_PER_TICK = 0.025f;

    private Sharingan() {}

    /** Active tomoe for anyone (players and NPCs); 0 if not active. */
    public static int activeStage(LivingEntity entity) {
        if (entity instanceof Player player) {
            return ShinobiCapability.get(player).map(d -> d.eyes().activeStage()).orElse(0);
        }
        return entity instanceof JutsuUser user ? user.activeSharinganStage() : 0;
    }

    /** Perception multiplier from the active Sharingan. */
    public static float perceptionMultiplier(LivingEntity entity) {
        return 1f + (0.25f * activeStage(entity)) * eyeShare(entity) + Mangekyo.perceptionBonus(entity)
                + (TomoeTree.has(entity, EyeSkill.SLOW_WORLD) ? TomoeTree.PERCEPTION : 0f);
    }

    /** The eye toggle key (G): opens or closes whichever dōjutsu the player has. */
    public static void toggle(ServerPlayer player) {
        ShinobiCapability.get(player).ifPresent(data -> {
            EyeData eyes = data.eyes();
            if (!eyes.hasEyes()) {
                player.displayClientMessage(Component.translatable("message.noirm.sharingan.none"), true);
                return;
            }
            if (eyes.isBlind()) {
                player.displayClientMessage(Component.translatable("message.noirm.mangekyo.blind"), true);
                return;
            }
            if (eyes.isTransplanted()) {
                // An implanted eye can't be closed, only covered: Kakashi kept his under the slanted forehead
                // protector and lifted it to fight. With a cover on, the key pulls it down or lifts it.
                if (!coverWorn(player) && !obeys(data)) {
                    player.displayClientMessage(Component.translatable(eyes.isCovered() ? "message.noirm.eyes.cover_gone"
                            : "message.noirm.transplant.cant_close"), true);
                    return;
                }
                cover(player, data, !eyes.isCovered());
                return;
            }
            eyes.growth().setKnowsKey(true); // found it: the card is put away
            setActive(player, data, !eyes.isActive());
        });
    }

    /** Item tag of what can cover an implanted eye in the head slot (the slanted headband, the eyepatch). */
    public static final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> EYE_COVERS =
            net.minecraft.tags.ItemTags.create(com.noirm.Noirm.id("eye_covers"));

    /** An eye that isn't yours does as it's told: it shuts under its own lid and drinks half (Kakashi's lesson for a borrowed eye). */
    public static boolean obeys(ShinobiData data) {
        return data.eyes().isTransplanted() && com.noirm.master.MasterPerks.has(data, com.noirm.master.MasterPerks.BORROWED_LIGHT);
    }

    /** Is something that can cover an eye worn on the head? */
    public static boolean coverWorn(LivingEntity entity) {
        return entity.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(EYE_COVERS);
    }

    /** Pulls the cover down over the implanted eye (it closes, the drain stops) or lifts it (it opens). */
    public static void cover(ServerPlayer player, ShinobiData data, boolean covered) {
        EyeData eyes = data.eyes();
        eyes.setCovered(covered);
        if (!covered) {
            setActive(player, data, true);
        } else {
            data.markPowersDirty();
            PowerVisuals.broadcast(player);
        }
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ARMOR_EQUIP_LEATHER, SoundSource.PLAYERS, 0.6f,
                covered ? 0.8f : 1.2f);
        player.displayClientMessage(Component.translatable(covered ? "message.noirm.eyes.covered" : "message.noirm.eyes.uncovered"), true);
        com.noirm.dojutsu.EyeSync.send(player);
    }

    /** Share of the Sharingan's sight left: 1 with every eye seeing, ½ when one of a pair has gone blind. */
    public static float eyeShare(LivingEntity entity) {
        if (!(entity instanceof Player player)) {
            return 1f;
        }
        return ShinobiCapability.get(player).map(d -> {
            EyeData eyes = d.eyes();
            int there = (eyes.hasEye(EyeSide.LEFT) ? 1 : 0) + (eyes.hasEye(EyeSide.RIGHT) ? 1 : 0);
            return there == 0 ? 1f : eyes.workingEyes() / (float) there;
        }).orElse(1f);
    }

    public static void setActive(ServerPlayer player, ShinobiData data, boolean active) {
        if (data.eyes().isActive() == active) {
            return;
        }
        data.eyes().setActive(active);
        data.markPowersDirty();
        if (active && data.eyes().isByakuganActive()) {
            Byakugan.onOpened(player);
        } else if (active) {
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), data.eyes().isMangekyoActive() ? com.noirm.sound.NoirmSounds.EYE_MANGEKYO.get()
                    : com.noirm.sound.NoirmSounds.EYE_OPEN.get(), SoundSource.PLAYERS, 1f, 1f);
            MangekyoAbilities.glint(player);
        } else if (data.eyes().hasEyes()) {
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), com.noirm.sound.NoirmSounds.EYE_CLOSE.get(), SoundSource.PLAYERS, 0.7f, 1f);
        }
        PowerVisuals.broadcast(player);
    }

    /** Every server tick for players: drain chakra, and grow while open in a real fight. */
    public static void tick(ServerPlayer player, ShinobiData data) {
        EyeData eyes = data.eyes();
        if (eyes.freeTicks() > 0) {
            eyes.setFreeTicks(eyes.freeTicks() - 1);
        }
        if (eyes.isCovered() && !coverWorn(player) && !obeys(data)) {
            cover(player, data, false); // the headband came off: the eye is bare again
        }
        if (eyes.isTransplanted() && !eyes.isActive() && !eyes.isBlind() && !eyes.isCovered()) {
            setActive(player, data, true); // an implanted eye is always open unless it's covered
        }
        EyeGrowth growth = eyes.growth();
        if (growth.shockTicks() > 0) { // the timing shock passes twice as fast with the eyes open
            growth.setShockTicks(growth.shockTicks() - (eyes.isActive() ? 2 : 1));
            if (growth.shockTicks() == 0) {
                player.displayClientMessage(Component.translatable("message.noirm.sharingan.shock_over"), true);
            }
        }
        if (eyes.activeStage() == 0) {
            return;
        }
        if (!growth.knowsKey() && eyes.freeTicks() == 0 && !eyes.isTransplanted()) {
            setActive(player, data, false); // you have to notice it: until then it closes on its own
            return;
        }
        boolean free = data.awakening().isLockedIn() || eyes.freeTicks() > 0;
        if (eyes.isTransplanted()) {
            // A constant drain; with no chakra left it feeds on the body instead (it never closes).
            if (!free && !player.getAbilities().instabuild && !data.tryConsumeChakra(TRANSPLANT_DRAIN_PER_TICK * (obeys(data) ? com.noirm.master.MasterPerks.BORROWED_DRAIN : 1f))) {
                player.causeFoodExhaustion(0.05f);
            }
        }
        float drain = DRAIN_PER_TICK_PER_STAGE * eyes.sharinganStage() * (eyes.isEternal() ? 0.5f : 1f) * (eyes.isFused() ? FUSED_DRAIN : 1f)
                * (com.noirm.master.MasterPerks.has(data, com.noirm.master.MasterPerks.STEADY_EYE) ? com.noirm.master.MasterPerks.STEADY_DRAIN : 1f);
        if (!eyes.isTransplanted() && !free && !player.getAbilities().instabuild && !data.tryConsumeChakra(drain)) {
            boolean rings = eyes.isRinneOpen();
            setActive(player, data, false);
            player.displayClientMessage(Component.translatable(rings ? "message.noirm.rinnegan.exhausted" : "message.noirm.sharingan.exhausted"), true);
            return;
        }
        if (player.tickCount % 20 == 0) {
            long now = player.level().getGameTime();
            TomoeMoments.ask(player, eyes);
            if (inFight(eyes, now)) {
                com.noirm.master.Apprentices.progress(player, "eye_open", 1f); // Kakashi's eye lessons
                addXp(player, data, ratioXp(FIGHT_XP_PER_SECOND, eyes.foeRatio()));
            } else if (eyes.lastDrillTick() >= 0 && now - eyes.lastDrillTick() <= FIGHT_MEMORY_TICKS) {
                addDrillXp(player, data, 1);
            }
        }
    }

    /** Still in a fight with a real opponent (a blow traded within the last few seconds). */
    public static boolean inFight(EyeData eyes, long now) {
        return eyes.lastFightTick() >= 0 && now - eyes.lastFightTick() <= FIGHT_MEMORY_TICKS;
    }

    /** {@code base} XP scaled by the opponent's strength ratio; at least 1. */
    static int ratioXp(float base, float ratio) {
        return Math.max(1, Math.round(base * Mth.clamp(ratio, MIN_FOE_RATIO, MAX_FOE_RATIO)));
    }

    /**
     * A hit {@code player} landed on {@code target} (any damage). With the eyes open: XP scaled by
     * the target's strength for a real opponent, a capped trickle for the training dummy.
     */
    public static void onHitLanded(Player player, LivingEntity target) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null || data.eyes().activeStage() == 0) {
            return;
        }
        float ratio = SharinganAwakening.foeRatio(player, target);
        if (ratio < 0) {
            addDrillXp(player, data, 1);
        } else if (ratio > 0) {
            addXp(player, data, ratioXp(HIT_XP, ratio));
        }
    }

    /** A perfect dodge or parry with the eyes open; more if they warned you about that attack. */
    public static void onClutch(Player player, ShinobiData data) {
        EyeData eyes = data.eyes();
        if (eyes.activeStage() == 0) {
            return;
        }
        boolean foreseen = eyes.lastWarnedTick() >= 0 && player.level().getGameTime() - eyes.lastWarnedTick() <= FORESEEN_TICKS;
        addXp(player, data, CLUTCH_XP + (foreseen ? FORESEEN_XP : 0));
    }

    /** Training-dummy XP: only until {@link #DRILL_XP_CAP} in total (then only real fights teach). */
    public static void addDrillXp(Player player, ShinobiData data, int amount) {
        EyeData eyes = data.eyes();
        int room = DRILL_XP_CAP - eyes.drillXp();
        if (room <= 0 || amount <= 0 || eyes.sharinganStage() == 0 || eyes.sharinganStage() >= EyeData.MAX_STAGE) {
            return;
        }
        int gained = Math.min(room, amount);
        eyes.setDrillXp(eyes.drillXp() + gained);
        addXp(player, data, gained);
        if (eyes.drillXp() >= DRILL_XP_CAP) {
            player.displayClientMessage(Component.translatable("message.noirm.sharingan.drill_cap"), true);
        }
    }

    /**
     * Sharingan growth. The eyes grow only while open: each second in a real fight (more against
     * stronger opponents), each hit landed, perfect dodges and parries (more if foreseen), and
     * reading jutsu. The dummy teaches only up to {@link #DRILL_XP_CAP}. The next tomoe also needs a moment
     * ({@link TomoeMoments}); past the third, XP brings points for the tomoe tree ({@link TomoeTree}).
     */
    public static void addXp(Player player, ShinobiData data, int amount) {
        EyeData eyes = data.eyes();
        if (amount <= 0 || eyes.sharinganStage() == 0) {
            return;
        }
        amount = Math.max(1, Math.round(amount * com.noirm.traits.Perks.mult(data, com.noirm.traits.Perk.SHARINGAN_XP))); // Uchiha eyes grow faster
        eyes.setSharinganXp(eyes.sharinganXp() + amount);
        data.markPowersDirty();
        TomoeMoments.ask(player, eyes);
    }

    /** Awakens the Sharingan or adds a tomoe. Returns false if already at 3 tomoe. */
    public static boolean advance(Player player, ShinobiData data, String messageKey) {
        EyeData eyes = data.eyes();
        if (eyes.sharinganStage() >= EyeData.MAX_STAGE) {
            return false;
        }
        eyes.setSharinganStage(eyes.sharinganStage() + 1);
        eyes.setSharinganXp(Math.max(eyes.sharinganXp(), STAGE_XP[eyes.sharinganStage()]));
        eyes.growth().setShockTicks(TomoeMoments.SHOCK_TICKS); // everything moves differently now
        eyes.growth().askedForMoment = false;
        if (eyes.sharinganStage() >= PRECOGNITION_STAGE && JutsuData.get(GENJUTSU) != null && data.jutsu().learn(GENJUTSU, false)) {
            data.jutsu().equipIfRoom(GENJUTSU);
        }
        data.markPowersDirty();
        player.displayClientMessage(Component.translatable(messageKey, eyes.sharinganStage()), false);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), com.noirm.sound.NoirmSounds.SHARINGAN.get(), SoundSource.PLAYERS, 2f, 0.71f);
        if (player instanceof ServerPlayer serverPlayer) {
            PowerVisuals.broadcast(serverPlayer);
        }
        return true;
    }

    /**
     * Precognition: {@code attacker} just started winding up at {@code target}. If the target
     * has 2+ tomoe active, the attacker glows and the target gets a warning before it lands.
     */
    public static void onAttackWindup(LivingEntity attacker, LivingEntity target, int windupTicks) {
        if (activeStage(target) < PRECOGNITION_STAGE || attacker == target) {
            return;
        }
        attacker.addEffect(new MobEffectInstance(MobEffects.GLOWING, Math.max(10, windupTicks + 10), 0, false, false));
        if (target instanceof Player player) {
            // Remembered so a dodge of this very attack counts as foreseen (it lands after the wind-up).
            ShinobiCapability.get(player).ifPresent(d -> d.eyes().setLastWarnedTick(player.level().getGameTime() + windupTicks));
        }
        if (target instanceof ServerPlayer player) {
            NoirmNetwork.sendToPlayer(player, new PowerPackets.Precognition(attacker.getId(), windupTicks));
        }
    }

    /** Copy: anyone with 3 tomoe active, watching the caster nearby, learns the jutsu. */
    public static void onJutsuCast(LivingEntity caster, ResourceLocation id) {
        List<Player> watchers = caster.level().getEntitiesOfClass(Player.class, caster.getBoundingBox().inflate(COPY_RANGE),
                p -> p != caster);
        for (Player watcher : watchers) {
            if (!tryCopy(watcher, caster, id)) {
                study(watcher, caster);
            }
        }
    }

    /** 1–2 tomoe can't copy yet, but reading an opponent's jutsu in a real fight trains the eyes. */
    public static boolean study(Player watcher, LivingEntity caster) {
        int stage = activeStage(watcher);
        ShinobiData data = ShinobiCapability.get(watcher).orElse(null);
        if (data == null || stage == 0 || stage >= COPY_STAGE || !isWatching(watcher, caster)) {
            return false;
        }
        EyeData eyes = data.eyes();
        long now = watcher.level().getGameTime();
        if (!inFight(eyes, now) || (eyes.lastStudyTick() >= 0 && now - eyes.lastStudyTick() < STUDY_COOLDOWN_TICKS)) {
            return false;
        }
        eyes.setLastStudyTick(now);
        addXp(watcher, data, STUDY_XP);
        return true;
    }

    /** {@code watcher} saw {@code caster} use a jutsu: the copying rules are {@link CopyLedger}'s. True if they learned it. */
    public static boolean tryCopy(Player watcher, LivingEntity caster, ResourceLocation id) {
        com.noirm.jutsu.JutsuDefinition seen = com.noirm.jutsu.JutsuData.get(id);
        if (seen != null && seen.isAburame() && activeStage(watcher) >= CopyLedger.tomoeFor(watcher, id) && isWatching(watcher, caster)) {
            // An insect technique has no seals to read: the eye sees the swarm, not a technique (docs/ABURAME.md, 2.4).
            watcher.displayClientMessage(Component.translatable("message.noirm.sharingan.needs_colony"), true);
            return false;
        }
        return CopyLedger.watch(watcher, caster, id);
    }

    /** Within ~40° of where the watcher is looking, in sight. */
    public static boolean isWatching(Player watcher, LivingEntity caster) {
        Vec3 to = caster.getEyePosition().subtract(watcher.getEyePosition()).normalize();
        double dot = watcher.getViewVector(1f).dot(to);
        return dot >= Math.cos(Math.toRadians(40)) && watcher.hasLineOfSight(caster);
    }

    /** A jutsu's name to show: a workshop creation's own name, or the translated name. */
    public static net.minecraft.network.chat.MutableComponent jutsuName(ResourceLocation id) {
        String custom = com.noirm.workshop.WorkshopRegistry.name(id);
        return custom != null ? Component.literal(custom) : Component.translatable(jutsuKey(id));
    }

    public static String jutsuKey(ResourceLocation id) {
        return "jutsu." + id.getNamespace() + "." + id.getPath().replace('/', '.');
    }
}
