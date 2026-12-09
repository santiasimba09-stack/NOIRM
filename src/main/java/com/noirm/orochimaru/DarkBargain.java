package com.noirm.orochimaru;

import com.noirm.combat.CombatSystem;
import com.noirm.entity.MasterNinja;
import com.noirm.entity.SparringNinja;
import com.noirm.master.ApprenticeRecord;
import com.noirm.master.Apprentices;
import com.noirm.master.MasterSystem;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import com.noirm.summon.ContractScrollItem;
import com.noirm.summon.SummonContracts;
import com.noirm.training.TrainingSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * His pupil test, the Dark Bargain ({@code "trial": "dark_bargain"}; docs/WAVE_OROCHIMARU.md). First the interview: three
 * questions whose answers he keeps (and uses later). Then two doors:
 * <ol>
 *   <li><b>The Mark</b>: pick Heaven or Earth, then a {@link #FEVER_SECONDS}-second fever lying in the downed pose; breathe
 *   with the pulse (sneak inside the window). Enough good breaths (fewer with Vitality and Resolve) and you carry his Mark;
 *   {@link #MISS_STREAK} misses in a row lose the thread. Failure costs {@link OrochimaruRegistry#SNAKE_WEAKNESS} for
 *   {@link #FAIL_DAYS} days, never your life.</li>
 *   <li><b>The snake trial</b>: survive {@link #RING_SECONDS} s in a ring of his snakes (fail below {@link #RING_FLOOR}),
 *   then carry his sealed scroll a day. Opened or not, you pass; he enjoys either answer differently.</li>
 * </ol>
 */
@Mod.EventBusSubscriber(modid = com.noirm.Noirm.MOD_ID)
public final class DarkBargain {
    public static final String TRIAL = "dark_bargain";
    public static final String QUESTION = "q", FEAR = "trait_fear", WANT = "trait_want", PRICE = "trait_price", FRIEND = "trait_friend";
    public static final String DOOR = "door", FAIL_UNTIL = "fail_until", FOREST = "forest_stage", SCROLL_DAY = "scroll_day";
    public static final List<String> QUESTIONS = List.of("fear", "want", "price");
    public static final Map<String, List<String>> ANSWERS = Map.of(
            "fear", List.of("losing_friend", "weak", "forgotten", "dark"),
            "want", List.of("power", "knowledge", "revenge", "protect"),
            "price", List.of("name", "home", "friends", "nothing"));
    public static final int FEVER_SECONDS = 40, PULSE_TICKS = 30, WINDOW_FROM = 19, WINDOW_TO = 28;
    public static final int BREATHS = 10, MIN_BREATHS = 5, MISS_STREAK = 4;
    public static final float STAT_PER_BREATH = 40f;
    public static final int FAIL_DAYS = 3;
    public static final int RING_SECONDS = 90, RING_SNAKES = 5, RING_WAVE_TICKS = 400;
    public static final float RING_FLOOR = 0.25f;
    public static final float OPENED_BOND = 2f, SEALED_BOND = 4f;

    /** A fever in progress. */
    public static final class Fever {
        final UUID master;
        final long ends;
        final int need;
        int good, missStreak, misses;
        long pulseStart;
        boolean pressedThisPulse, wasSneaking;

        Fever(UUID master, long start, int need) {
            this.master = master;
            this.ends = start + FEVER_SECONDS * 20L;
            this.need = need;
            this.pulseStart = start;
        }

        public int good() {
            return good;
        }

        public int need() {
            return need;
        }
    }

    /** The snake ring in progress. */
    public static final class Ring {
        final long ends;
        long nextWave;
        final List<Snake> snakes = new ArrayList<>();

        Ring(long ends, long nextWave) {
            this.ends = ends;
            this.nextWave = nextWave;
        }
    }

    private static final Map<UUID, Fever> FEVERS = new HashMap<>();
    private static final Map<UUID, Ring> RINGS = new HashMap<>();

    private DarkBargain() {}

    public static Fever fever(Player player) {
        return FEVERS.get(player.getUUID());
    }

    public static Ring ring(Player player) {
        return RINGS.get(player.getUUID());
    }

    /** Whether he's busy with someone's trial (no spar now). */
    public static boolean busy(MasterNinja master) {
        return FEVERS.values().stream().anyMatch(f -> f.master.equals(master.getUUID())) || !RINGS.isEmpty() && Orochimaru.is(master);
    }

    /** The test button with him: the bargain, through talk (nothing starts by itself). */
    public static boolean wants(Player player, MasterNinja master) {
        return Orochimaru.is(master) && !Orochimaru.pupil(player);
    }

    public static boolean start(Player player, MasterNinja master) {
        if (player instanceof ServerPlayer sp) {
            ShinobiData data = ShinobiCapability.get(sp).orElse(null);
            if (data != null) {
                talk(sp, master, data, Apprentices.record(data, Orochimaru.ID));
            }
        }
        return false;
    }

    // ================================================================ talking

    static void talk(ServerPlayer player, MasterNinja master, ShinobiData data, ApprenticeRecord rec) {
        long now = player.level().getGameTime();
        if (FEVERS.containsKey(player.getUUID()) || RINGS.containsKey(player.getUUID())) {
            return;
        }
        if (rec.flags.containsKey(FAIL_UNTIL) && Long.parseLong(rec.flag(FAIL_UNTIL)) > now) {
            long days = Math.max(1, (Long.parseLong(rec.flag(FAIL_UNTIL)) - now + 23999) / 24000);
            Orochimaru.say(player, "not_yet", days);
            return;
        }
        int q = rec.flagInt(QUESTION);
        if (q < QUESTIONS.size()) {
            if (q == 0) {
                Orochimaru.say(player, "interview.open");
                String friend = nearestFriend(player);
                if (friend != null) {
                    rec.setFlag(FRIEND, friend);
                }
            }
            ask(player, q);
            return;
        }
        String door = rec.flag(DOOR);
        if (door.isEmpty()) {
            Orochimaru.say(player, "doors");
            Orochimaru.offer(player, "door_mark");
            Orochimaru.offer(player, "door_forest");
            return;
        }
        if ("mark".equals(door)) {
            if (rec.flag(CurseMark.VARIANT).isEmpty()) {
                Orochimaru.say(player, "variants");
                Orochimaru.offer(player, "variant_heaven");
                Orochimaru.offer(player, "variant_earth");
            } else {
                Orochimaru.say(player, "lie_down");
                Orochimaru.offer(player, "mark_begin");
            }
            return;
        }
        int stage = rec.flagInt(FOREST);
        if (stage == 0) {
            Orochimaru.say(player, "forest");
            Orochimaru.offer(player, "forest_begin");
            return;
        }
        ItemStack scroll = findScroll(player);
        long today = Apprentices.day(player.level());
        if (scroll.isEmpty()) {
            Orochimaru.say(player, "scroll_lost");
            Orochimaru.give(player, new ItemStack(OrochimaruRegistry.SEALED_SCROLL.get()));
            rec.setFlag(SCROLL_DAY, today);
            return;
        }
        if (today < rec.flagInt(SCROLL_DAY) + 1) {
            Orochimaru.say(player, "scroll_wait");
            return;
        }
        boolean opened = OrochimaruRegistry.SealedScrollItem.opened(scroll);
        scroll.shrink(1);
        Orochimaru.say(player, opened ? "scroll_opened" : "scroll_sealed");
        rec.setFlag("scroll", opened ? "opened" : "sealed");
        pass(player, data, rec, false);
        Apprentices.addBond(player, data, Orochimaru.ID, opened ? OPENED_BOND : SEALED_BOND);
    }

    private static void ask(ServerPlayer player, int q) {
        String question = QUESTIONS.get(q);
        Orochimaru.say(player, "interview." + question);
        for (String answer : ANSWERS.get(question)) {
            Orochimaru.offer(player, Orochimaru.ID, "q_" + question + "_" + answer,
                    Component.translatable("master.noirm.orochimaru.answer." + question + "." + answer));
        }
    }

    /** The name of your nearest crew mate (he notes it for later), or null. */
    static String nearestFriend(ServerPlayer player) {
        SparringNinja best = null;
        for (SparringNinja n : player.level().getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(32),
                n -> n.isAlive() && player.getUUID().equals(n.leaderId()))) {
            if (best == null || n.distanceTo(player) < best.distanceTo(player)) {
                best = n;
            }
        }
        return best == null ? null : best.getName().getString();
    }

    private static ItemStack findScroll(Player player) {
        for (ItemStack s : player.getInventory().items) {
            if (s.is(OrochimaruRegistry.SEALED_SCROLL.get())) {
                return s;
            }
        }
        return ItemStack.EMPTY;
    }

    static boolean choose(ServerPlayer player, ShinobiData data, ApprenticeRecord rec, String option) {
        if (option.startsWith("q_")) {
            int q = rec.flagInt(QUESTION);
            if (q >= QUESTIONS.size() || data.masters().passed(Orochimaru.ID.toString())) {
                return true;
            }
            String question = QUESTIONS.get(q);
            String prefix = "q_" + question + "_";
            if (!option.startsWith(prefix) || !ANSWERS.get(question).contains(option.substring(prefix.length()))) {
                return true;
            }
            String answer = option.substring(prefix.length());
            rec.setFlag("trait_" + question, answer);
            rec.setFlag(QUESTION, q + 1);
            Orochimaru.say(player, "answer." + question + "." + answer + ".reply");
            Apprentices.addBond(player, data, Orochimaru.ID, 3.5f);
            if (q + 1 < QUESTIONS.size()) {
                ask(player, q + 1);
            } else {
                Orochimaru.say(player, "interview.done");
                talk(player, null, data, rec);
            }
            data.markDirty();
            return true;
        }
        switch (option) {
            case "door_mark", "door_forest" -> {
                if (rec.flagInt(QUESTION) >= QUESTIONS.size() && rec.flag(DOOR).isEmpty() && !data.masters().passed(Orochimaru.ID.toString())) {
                    rec.setFlag(DOOR, option.equals("door_mark") ? "mark" : "forest");
                    talk(player, null, data, rec);
                }
                return true;
            }
            case "variant_heaven", "variant_earth" -> {
                if (rec.flag(CurseMark.VARIANT).isEmpty() && ("mark".equals(rec.flag(DOOR)) || data.masters().passed(Orochimaru.ID.toString()))) {
                    rec.setFlag(CurseMark.VARIANT, option.substring("variant_".length()));
                    rec.setFlag(CurseMark.LEVEL, 0);
                    Orochimaru.say(player, option + ".reply");
                    Orochimaru.say(player, "lie_down");
                    Orochimaru.offer(player, "mark_begin");
                }
                return true;
            }
            case "mark_begin" -> {
                if (!rec.flag(CurseMark.VARIANT).isEmpty() && rec.flagInt(CurseMark.LEVEL) == 0) {
                    MasterNinja master = com.noirm.master.MasterRoaming.body(player.serverLevel(), Orochimaru.ID);
                    startFever(player, master);
                }
                return true;
            }
            case "mark_later" -> {
                if (rec.flag(CurseMark.VARIANT).isEmpty()) {
                    Orochimaru.say(player, "variants");
                    Orochimaru.offer(player, "variant_heaven");
                    Orochimaru.offer(player, "variant_earth");
                }
                return true;
            }
            case "forest_begin" -> {
                if ("forest".equals(rec.flag(DOOR)) && rec.flagInt(FOREST) == 0) {
                    startRing(player);
                }
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    // ================================================================ door A: the fever

    /** How many good breaths the fever needs: {@link #BREATHS}, one fewer per 40 Vitality and per 40 Resolve. */
    public static int breathsNeeded(Player player) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return BREATHS;
        }
        float vit = TrainingSystem.stat(data, TrainingSystem.Stat.VITALITY);
        float res = data.getWillpower();
        return Math.max(MIN_BREATHS, BREATHS - (int) (vit / STAT_PER_BREATH) - (int) (res / STAT_PER_BREATH));
    }

    public static void startFever(ServerPlayer player, MasterNinja master) {
        long now = player.level().getGameTime();
        Fever f = new Fever(master == null ? new UUID(0, 0) : master.getUUID(), now, breathsNeeded(player));
        FEVERS.put(player.getUUID(), f);
        Orochimaru.say(player, "fever_start", f.need);
        player.addEffect(new MobEffectInstance(OrochimaruRegistry.MARK_FEVER.get(), FEVER_SECONDS * 20 + 40, 0, false, false));
        setProne(player, true);
        player.level().playSound(null, player.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.5f, 0.7f);
    }

    static void setProne(ServerPlayer player, boolean prone) {
        player.setForcedPose(prone ? Pose.SWIMMING : null);
        player.setPose(prone ? Pose.SWIMMING : Pose.STANDING);
        NoirmNetwork.sendToTrackingAndSelf(player, new com.noirm.downed.DownedPackets.Sync(player.getId(), prone));
    }

    /** Every tick: the fever's pulse and your breathing (sneak presses), and the ring. */
    static void playerTick(ServerPlayer player) {
        Fever f = FEVERS.get(player.getUUID());
        if (f != null) {
            tickFever(player, f, player.isShiftKeyDown());
        }
        Ring r = RINGS.get(player.getUUID());
        if (r != null) {
            tickRing(player, r);
        }
    }

    /** One tick of the fever with {@code sneaking} as the input (tests drive it). */
    public static void tickFever(ServerPlayer player, Fever f, boolean sneaking) {
        long now = player.level().getGameTime();
        if (!player.isAlive()) {
            endFever(player, f, false);
            return;
        }
        player.setDeltaMovement(0, Math.min(0, player.getDeltaMovement().y), 0);
        int phase = (int) (now - f.pulseStart);
        if (phase >= PULSE_TICKS) {
            if (!f.pressedThisPulse) {
                miss(player, f);
            }
            f.pulseStart = now;
            f.pressedThisPulse = false;
            phase = 0;
            player.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 0.9f, 0.8f);
            if (player.getRandom().nextFloat() < 0.3f) {
                player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 30, 0, false, false));
            }
        }
        if (sneaking && !f.wasSneaking && !f.pressedThisPulse) {
            f.pressedThisPulse = true;
            if (phase >= WINDOW_FROM && phase <= WINDOW_TO) {
                f.good++;
                f.missStreak = 0;
                player.playNotifySound(SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, 0.6f + 0.05f * f.good);
            } else {
                miss(player, f);
            }
        }
        f.wasSneaking = sneaking;
        if (f.missStreak >= MISS_STREAK) {
            endFever(player, f, false);
            return;
        }
        if (f.good >= f.need) {
            endFever(player, f, true);
            return;
        }
        if (now >= f.ends) {
            endFever(player, f, false);
            return;
        }
        if (now % 2 == 0) {
            player.displayClientMessage(meter(phase, f), true);
        }
    }

    /** One breath now, good or missed, then the fever's checks (tests). */
    public static void breathe(ServerPlayer player, boolean good) {
        Fever f = FEVERS.get(player.getUUID());
        if (f == null) {
            return;
        }
        if (good) {
            f.good++;
            f.missStreak = 0;
        } else {
            miss(player, f);
        }
        if (f.missStreak >= MISS_STREAK) {
            endFever(player, f, false);
        } else if (f.good >= f.need) {
            endFever(player, f, true);
        }
    }

    private static void miss(ServerPlayer player, Fever f) {
        f.missStreak++;
        f.misses++;
        player.playNotifySound(SoundEvents.PLAYER_HURT, SoundSource.PLAYERS, 0.5f, 0.6f);
    }

    /** The action-bar meter: the pulse runs left to right; breathe out (sneak) inside the bright window. */
    private static Component meter(int phase, Fever f) {
        MutableComponent bar = Component.literal("♥ ").withStyle(ChatFormatting.DARK_RED);
        for (int i = 0; i < PULSE_TICKS; i += 1) {
            boolean window = i >= WINDOW_FROM && i <= WINDOW_TO;
            String ch = i == phase ? "◆" : window ? "█" : "░";
            bar.append(Component.literal(ch).withStyle(i == phase ? ChatFormatting.WHITE : window ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.DARK_GRAY));
        }
        return bar.append(Component.translatable("message.noirm.orochimaru.breaths", f.good, f.need, MISS_STREAK - f.missStreak)
                .withStyle(ChatFormatting.GRAY));
    }

    public static void endFever(ServerPlayer player, Fever f, boolean passed) {
        FEVERS.remove(player.getUUID());
        setProne(player, false);
        player.removeEffect(OrochimaruRegistry.MARK_FEVER.get());
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return;
        }
        ApprenticeRecord rec = Apprentices.record(data, Orochimaru.ID);
        if (passed) {
            rec.setFlag(CurseMark.LEVEL, 1);
            CurseMark.onMarked(player, data, rec);
            Orochimaru.say(player, "fever_passed");
            if (!data.masters().passed(Orochimaru.ID.toString())) {
                pass(player, data, rec, true);
            }
        } else {
            fail(player, rec, "fever_failed");
        }
        data.markDirty();
    }

    // ================================================================ door B: the snake ring

    public static void startRing(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        Ring ring = new Ring(now + RING_SECONDS * 20L, now + RING_WAVE_TICKS);
        RINGS.put(player.getUUID(), ring);
        CombatSystem.setCombatMode(player, true);
        spawnWave(player, ring, RING_SNAKES);
        Orochimaru.say(player, "forest_start", RING_SECONDS);
    }

    private static void spawnWave(ServerPlayer player, Ring ring, int n) {
        ServerLevel level = player.serverLevel();
        for (int i = 0; i < n; i++) {
            Snake snake = NoirmEntities.SNAKE.get().create(level);
            if (snake == null) {
                continue;
            }
            double angle = Math.PI * 2 * i / n + player.getRandom().nextFloat();
            Vec3 at = player.position().add(Math.cos(angle) * 5, 0.2, Math.sin(angle) * 5);
            snake.moveTo(at.x, at.y, at.z, 0f, 0f);
            snake.setKind(Snake.Kind.WILD);
            snake.bindTo(player, RING_SECONDS * 20 + 40);
            level.addFreshEntity(snake);
            com.noirm.summon.Summons.smoke(level, snake);
            ring.snakes.add(snake);
        }
    }

    public static void tickRing(ServerPlayer player, Ring ring) {
        long now = player.level().getGameTime();
        if (!player.isAlive() || player.getHealth() < player.getMaxHealth() * RING_FLOOR) {
            endRing(player, ring, false);
            return;
        }
        if (now >= ring.ends) {
            endRing(player, ring, true);
            return;
        }
        if (now >= ring.nextWave) {
            ring.nextWave = now + RING_WAVE_TICKS;
            spawnWave(player, ring, 2);
        }
        for (Snake s : ring.snakes) {
            if (s.isAlive() && s.getTarget() != player) {
                s.setTarget(player);
            }
        }
        if (now % 10 == 0) {
            player.displayClientMessage(Component.translatable("message.noirm.orochimaru.ring", (ring.ends - now) / 20)
                    .withStyle(ChatFormatting.DARK_PURPLE), true);
        }
    }

    /** The ring is over now (tests). */
    public static void endRingNow(ServerPlayer player, boolean passed) {
        Ring ring = RINGS.get(player.getUUID());
        if (ring != null) {
            endRing(player, ring, passed);
        }
    }

    static void endRing(ServerPlayer player, Ring ring, boolean passed) {
        RINGS.remove(player.getUUID());
        for (Snake s : ring.snakes) {
            if (s.isAlive()) {
                s.poof();
            }
        }
        ApprenticeRecord rec = Orochimaru.rec(player);
        if (rec == null) {
            return;
        }
        if (passed) {
            rec.setFlag(FOREST, 1);
            rec.setFlag(SCROLL_DAY, Apprentices.day(player.level()));
            Orochimaru.say(player, "forest_passed");
            Orochimaru.give(player, new ItemStack(OrochimaruRegistry.SEALED_SCROLL.get()));
        } else {
            fail(player, rec, "forest_failed");
        }
        Orochimaru.dirty(player);
    }

    // ================================================================ passing and failing

    static void pass(ServerPlayer player, ShinobiData data, ApprenticeRecord rec, boolean marked) {
        Orochimaru.say(player, "passed");
        MasterSystem.passTest(player, Orochimaru.ID);
        if (!marked) {
            Orochimaru.give(player, ContractScrollItem.of(SummonContracts.SNAKES));
            Orochimaru.say(player, "forest_gift");
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.EVOKER_PREPARE_SUMMON, SoundSource.HOSTILE, 0.6f, 0.6f);
        data.markDirty();
    }

    /** A failed trial: three days weaker (never death), and "not yet". */
    static void fail(ServerPlayer player, ApprenticeRecord rec, String key) {
        long until = player.level().getGameTime() + FAIL_DAYS * 24000L;
        rec.setFlag(FAIL_UNTIL, until);
        CurseMark.linger(player, rec, CurseMark.WEAK_UNTIL, until);
        Orochimaru.say(player, key);
        Orochimaru.dirty(player);
    }

    /** Nothing hurts you in the fever: he's watching, and he won't let anyone spoil his result. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onAttacked(LivingAttackEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && FEVERS.containsKey(player.getUUID())) {
            event.setCanceled(true);
        }
    }

    /** Forgets every trial (server stop, tests). */
    public static void clear(ServerPlayer player) {
        Fever f = FEVERS.remove(player.getUUID());
        if (f != null) {
            setProne(player, false);
        }
        Ring r = RINGS.remove(player.getUUID());
        if (r != null) {
            r.snakes.forEach(s -> {
                if (s.isAlive()) {
                    s.discard();
                }
            });
        }
    }

}
