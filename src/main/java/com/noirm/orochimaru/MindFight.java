package com.noirm.orochimaru;

import com.noirm.Noirm;
import com.noirm.entity.SparringNinja;
import com.noirm.genjutsu.GenjutsuMinds;
import com.noirm.master.ApprenticeRecord;
import com.noirm.master.Apprentices;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import com.noirm.training.TrainingSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The three-year rule (chapter 11, docs/WAVE_OROCHIMARU.md): he tries Living Corpse Reincarnation on you, and you fight
 * him inside your own mind. The genjutsu scene {@code orochimaru_mind} draws a pale hall of coils and eyes round you
 * (nothing real is touched); the fight itself is real, where you stand:
 * <ol>
 *   <li><b>Rooms</b>: three waves of echoes made from your interview (your fear, your want, your price): 1, 2, then 3;</li>
 *   <li><b>The Hall</b>: hold three pillars (stand by each, sneaking, {@link #PILLAR_TICKS} ticks) while snakes bite and
 *   his voice comes from many mouths;</li>
 *   <li><b>The Anchor</b>: the White Snake coiled round your Mark: beat it.</li>
 * </ol>
 * Win: Snake Sense for good, +{@link #WIN_XP} XP in every stat, the Kusanagi upgraded. Lose (you'd have gone down; you
 * never die in here): {@link OrochimaruRegistry#MIND_SCAR} for {@link #SCAR_DAYS} days, and he lives in your Mark.
 * {@link #LIMIT_TICKS} without a result: a partial (he keeps a memory of yours).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class MindFight {
    public static final ResourceLocation SCENE = Noirm.id("orochimaru_mind");
    public static final String FLAG = "mind_fight", TAG = "noirm_mind";
    public static final int LIMIT_TICKS = 20 * 300, PILLAR_TICKS = 100, SCAR_DAYS = 4;
    public static final float WIN_XP = 10f, ECHO_POWER = 0.8f, ANCHOR_HEALTH = 160f;
    public static final double PILLAR_RADIUS = 6, PILLAR_REACH = 2.2;

    /** One fight's progress. */
    public static final class Fight {
        public int phase = 1, wave;
        final Vec3 centre;
        final long ends;
        final List<LivingEntity> foes = new ArrayList<>();
        public final int[] pillars = new int[3];
        long nextWhisper;

        Fight(Vec3 centre, long ends) {
            this.centre = centre;
            this.ends = ends;
        }

        public Vec3 pillar(int i) {
            double a = Math.PI * 2 * i / 3;
            return centre.add(Math.cos(a) * PILLAR_RADIUS, 0, Math.sin(a) * PILLAR_RADIUS);
        }

        public List<LivingEntity> foes() {
            return foes;
        }
    }

    private static final Map<UUID, Fight> FIGHTS = new HashMap<>();

    private MindFight() {}

    public static Fight fight(ServerPlayer player) {
        return FIGHTS.get(player.getUUID());
    }

    static void offer(ServerPlayer player, ApprenticeRecord rec) {
        Orochimaru.say(player, "mind_offer");
        Orochimaru.offer(player, "mind_ready");
    }

    /** Starts the fight for {@code player} where they stand. */
    public static boolean start(ServerPlayer player, ApprenticeRecord rec) {
        if (FIGHTS.containsKey(player.getUUID())) {
            return true;
        }
        ServerLevel level = player.serverLevel();
        Fight f = new Fight(player.position(), level.getGameTime() + LIMIT_TICKS);
        FIGHTS.put(player.getUUID(), f);
        GenjutsuMinds.enterScene(null, player, SCENE, LIMIT_TICKS + 200, null);
        Orochimaru.say(player, "mind_start");
        level.playSound(null, player.blockPosition(), SoundEvents.WARDEN_EMERGE, SoundSource.HOSTILE, 0.6f, 1.4f);
        nextWave(player, f, rec);
        return true;
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || FIGHTS.isEmpty()) {
            return;
        }
        for (var entry : new ArrayList<>(FIGHTS.entrySet())) {
            ServerPlayer player = event.getServer().getPlayerList().getPlayer(entry.getKey());
            if (player == null) {
                FIGHTS.remove(entry.getKey()).foes.forEach(LivingEntity::discard);
                continue;
            }
            tick(player, entry.getValue());
        }
    }

    /** One tick of {@code player}'s fight (tests drive it). */
    public static void tick(ServerPlayer player, Fight f) {
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        ApprenticeRecord rec = Orochimaru.rec(player);
        if (rec == null) {
            return;
        }
        if (now >= f.ends) {
            end(player, f, rec, "partial");
            return;
        }
        if (!GenjutsuMinds.inScene(player)) {
            GenjutsuMinds.enterScene(null, player, SCENE, (int) (f.ends - now) + 200, null); // the mind holds you here
        }
        f.foes.removeIf(e -> !e.isAlive());
        for (LivingEntity e : f.foes) {
            if (e instanceof net.minecraft.world.entity.Mob mob && mob.getTarget() != player) {
                mob.setTarget(player);
            }
        }
        if (now >= f.nextWhisper) {
            f.nextWhisper = now + 100;
            Orochimaru.say(player, "line." + (1 + player.getRandom().nextInt(Orochimaru.LINES)));
        }
        switch (f.phase) {
            case 1 -> {
                if (f.foes.isEmpty()) {
                    nextWave(player, f, rec);
                }
            }
            case 2 -> tickPillars(player, f, now);
            default -> {
                if (f.foes.isEmpty()) {
                    end(player, f, rec, "win");
                }
            }
        }
    }

    private static void nextWave(ServerPlayer player, Fight f, ApprenticeRecord rec) {
        if (f.wave >= 3) {
            f.phase = 2;
            Orochimaru.say(player, "mind_hall");
            for (int i = 0; i < 2; i++) {
                f.foes.add(snake(player, f, Snake.Kind.WILD, i));
            }
            return;
        }
        f.wave++;
        String question = DarkBargain.QUESTIONS.get(f.wave - 1);
        String answer = rec.flag("trait_" + question);
        for (int i = 0; i < f.wave; i++) {
            SparringNinja echo = echo(player, f, question, answer, i);
            if (echo != null) {
                f.foes.add(echo);
            }
        }
        Orochimaru.say(player, "mind_room." + f.wave);
    }

    private static SparringNinja echo(ServerPlayer player, Fight f, String question, String answer, int i) {
        ServerLevel level = player.serverLevel();
        SparringNinja echo = NoirmEntities.SPARRING_NINJA.get().create(level);
        if (echo == null) {
            return null;
        }
        double a = Math.PI * 2 * i / 3 + player.getRandom().nextFloat();
        Vec3 at = f.centre.add(Math.cos(a) * 5, 0, Math.sin(a) * 5);
        echo.moveTo(at.x, at.y, at.z, 0f, 0f);
        echo.finalizeSpawn(level, level.getCurrentDifficultyAt(echo.blockPosition()), MobSpawnType.MOB_SUMMONED, null, null);
        echo.changeOutfit("snake_sannin:" + Integer.toHexString(player.getRandom().nextInt()));
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data != null) {
            echo.setStat(TrainingSystem.Stat.SPEED, TrainingSystem.stat(data, TrainingSystem.Stat.SPEED) * ECHO_POWER);
            echo.setStat(TrainingSystem.Stat.TAIJUTSU, TrainingSystem.stat(data, TrainingSystem.Stat.TAIJUTSU) * ECHO_POWER);
            echo.setStat(TrainingSystem.Stat.VITALITY, TrainingSystem.stat(data, TrainingSystem.Stat.VITALITY) * ECHO_POWER);
        }
        echo.setHealth(echo.getMaxHealth());
        echo.setCustomName(Component.translatable("entity.noirm.echo", Component.translatable(answer.isEmpty()
                ? "master.noirm.orochimaru.echo.nameless" : "master.noirm.orochimaru.answer." + question + "." + answer))
                .withStyle(ChatFormatting.WHITE));
        echo.addTag(TAG);
        echo.setTarget(player);
        level.addFreshEntity(echo);
        level.sendParticles(ParticleTypes.WHITE_ASH, at.x, at.y + 1, at.z, 40, 0.3, 0.8, 0.3, 0.02);
        return echo;
    }

    private static Snake snake(ServerPlayer player, Fight f, Snake.Kind kind, int i) {
        ServerLevel level = player.serverLevel();
        Snake s = NoirmEntities.SNAKE.get().create(level);
        if (s == null) {
            return null;
        }
        Vec3 at = f.centre.add(i * 2 - 1, 0, 3);
        s.moveTo(at.x, at.y, at.z, 0f, 0f);
        s.setKind(kind);
        s.bindTo(player, LIMIT_TICKS);
        s.addTag(TAG);
        level.addFreshEntity(s);
        return s;
    }

    private static void tickPillars(ServerPlayer player, Fight f, long now) {
        ServerLevel level = player.serverLevel();
        boolean all = true;
        for (int i = 0; i < 3; i++) {
            Vec3 p = f.pillar(i);
            boolean held = f.pillars[i] >= PILLAR_TICKS;
            if (now % 4 == 0) {
                for (int y = 0; y < 5; y++) {
                    level.sendParticles(held ? ParticleTypes.END_ROD : ParticleTypes.WHITE_ASH, p.x, p.y + y, p.z, 1, 0.1, 0.1, 0.1, 0);
                }
            }
            if (!held && player.isShiftKeyDown() && player.position().distanceTo(p) <= PILLAR_REACH) {
                f.pillars[i]++;
                if (f.pillars[i] >= PILLAR_TICKS) {
                    level.playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1f, 1.4f);
                    Orochimaru.say(player, "mind_pillar");
                }
            }
            all &= f.pillars[i] >= PILLAR_TICKS;
        }
        if (all) {
            holdPillarsDone(player, f);
        } else if (now % 10 == 0) {
            int held = 0;
            for (int v : f.pillars) {
                held += v >= PILLAR_TICKS ? 1 : 0;
            }
            player.displayClientMessage(Component.translatable("message.noirm.orochimaru.pillars", held), true);
        }
    }

    /** All three pillars held: the Anchor (tests call this). */
    public static void holdPillarsDone(ServerPlayer player, Fight f) {
        f.phase = 3;
        f.foes.forEach(LivingEntity::discard);
        f.foes.clear();
        Snake anchor = snake(player, f, Snake.Kind.WHITE, 1);
        if (anchor != null) {
            anchor.getAttribute(Attributes.MAX_HEALTH).setBaseValue(ANCHOR_HEALTH);
            anchor.setHealth(ANCHOR_HEALTH);
            f.foes.add(anchor);
        }
        Orochimaru.say(player, "mind_anchor");
    }

    /** You'd go down in here: you lose instead (you never die in your own mind). */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHurt(LivingHurtEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && FIGHTS.containsKey(player.getUUID())
                && player.getHealth() - event.getAmount() <= 1f) {
            event.setCanceled(true);
            player.setHealth(Math.max(2f, player.getMaxHealth() * 0.1f));
            ApprenticeRecord rec = Orochimaru.rec(player);
            if (rec != null) {
                end(player, FIGHTS.get(player.getUUID()), rec, "lose");
            }
        }
    }

    /** The fight is over: {@code result} win, lose or partial. */
    public static void end(ServerPlayer player, Fight f, ApprenticeRecord rec, String result) {
        FIGHTS.remove(player.getUUID());
        f.foes.forEach(e -> {
            if (e.isAlive()) {
                e.discard();
            }
        });
        GenjutsuMinds.release(player, "win".equals(result));
        rec.setFlag(FLAG, result);
        switch (result) {
            case "win" -> {
                rec.setFlag(CellStudies.SENSE_GIFT, 1);
                rec.setFlag(SnakeArts.KUSANAGI_FLAG, 1);
                for (TrainingSystem.Stat s : TrainingSystem.Stat.values()) {
                    TrainingSystem.grant(player, s, WIN_XP);
                }
                Orochimaru.say(player, "mind_win");
            }
            case "lose" -> {
                CurseMark.linger(player, rec, CurseMark.SCAR_UNTIL, player.level().getGameTime() + SCAR_DAYS * 24000L);
                rec.setFlag(CurseMark.POSSESSED, 1);
                Orochimaru.say(player, "mind_lose");
            }
            default -> {
                rec.setFlag("souvenir", rec.flag(DarkBargain.FEAR).isEmpty() ? "dark" : rec.flag(DarkBargain.FEAR));
                Orochimaru.say(player, "mind_partial");
            }
        }
        Apprentices.progress(player, "mind_fight", 1f);
        Orochimaru.dirty(player);
    }
}
