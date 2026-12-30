package com.noirm.mind;

import com.noirm.entity.SparringNinja;
import com.noirm.entity.TailedBeast;
import com.noirm.living.Lineage;
import com.noirm.living.origin.LifeStory;
import com.noirm.living.rival.Rival;
import com.noirm.living.rival.Rivals;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import com.noirm.science.SimRecords;
import com.noirm.traits.Talent;
import com.noirm.training.TrainingSystem;
import com.noirm.vfx.Vfx;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import java.util.List;

/**
 * What each mindscape trial asks (docs/WAVE_SCIENCE.md, S2), run by {@link Mindscape}:
 * <ul>
 *   <li><b>The flooded hall</b>: endure the illusion for {@link #HALL_SECONDS}. Its grip rises by itself and with every
 *       shade that touches you; sneak still to calm it, strike shades to push it back. 100 and it swallows you.</li>
 *   <li><b>Your past</b>: your parents speak (from your origin), then the memory that shaped you fights you.</li>
 *   <li><b>Your fear</b>: your weakness given a body. Beat it (a chance to lose the weakness).</li>
 *   <li><b>The rival's shadow</b>: your rival, or the strongest ninja you've met, or the ninja you could be.</li>
 *   <li><b>Your dark self</b>: it can't be beaten (each blow heals it). Stay near it, sneaking, without striking, until it
 *       is accepted ({@link #ACCEPT_PER_TICK}); its blows only bruise you.</li>
 *   <li><b>The beast</b>: a tug-of-war for its chakra (start 50, win at 100, lose at 0): it pulls, harder with more
 *       tails; you pull back by sneaking (more with Willpower) and by breaking its claws; it roars now and then.</li>
 *   <li><b>Kāma</b>: the vessel pulls you in pulses for {@link #KAMA_SECONDS}; touch it and it takes you.</li>
 *   <li><b>The Curse Mark</b>: Orochimaru's shard, with snakes. Beat the shard.</li>
 *   <li><b>Hashirama cells</b>: the takeover rises; wood clones push it up when they hit you, and down when broken.
 *       Hold it under 100 for {@link #CELLS_SECONDS}.</li>
 * </ul>
 */
public final class TrialLogic {
    public static final int HALL_SECONDS = 40, DARK_SECONDS = 120, BEAST_SECONDS = 90, KAMA_SECONDS = 35, CELLS_SECONDS = 45;
    /** A fight trial (past, fear, rival, curse) gives up after this long. */
    public static final int FIGHT_SECONDS = 180;
    public static final float HALL_GRIP_PER_SECOND = 1.5f, HALL_CALM_PER_SECOND = 3.5f, HALL_GRIP_PER_TOUCH = 12f, HALL_GRIP_PER_SHADE = 8f;
    public static final int HALL_SHADE_EVERY = 60, HALL_SHADES = 4;
    public static final float ACCEPT_PER_TICK = 0.5f, ACCEPT_DECAY = 0.1f, ACCEPT_HIT_LOSS = 40f, ACCEPT_REACH = 6f;
    public static final int ACCEPT_STILL_TICKS = 40;
    public static final float DARK_DAMAGE = 0.35f;
    public static final float TUG_START = 50f, TUG_BEAST = 0.10f, TUG_PER_TAIL = 0.02f, TUG_PLAYER = 0.16f, TUG_PER_WIL = 1f / 500f;
    public static final float TUG_CLAW = 10f, TUG_TOUCH = 4f, TUG_ROAR = 5f;
    public static final int TUG_ROAR_EVERY = 120, TUG_CLAW_EVERY = 100, TUG_CLAWS = 2;
    public static final float KAMA_PULL = 0.045f, KAMA_PULL_GROWTH = 0.06f, KAMA_TOUCH = 1.6f;
    public static final int KAMA_CYCLE = 60, KAMA_ON = 40;
    public static final float CELLS_PER_SECOND = 1.2f, CELLS_PER_TOUCH = 6f, CELLS_PER_CLONE = 15f;
    public static final int CELLS_CLONE_EVERY = 100, CELLS_CLONES = 3, CURSE_SNAKE_EVERY = 160, CURSE_SNAKES = 3;
    public static final int PAST_LINE_EVERY = 60, PAST_LINES = 3;
    private static final String MAIN = "noirm_mind_main";

    /** What the HUD's gauge means for a trial. */
    public enum Gauge { NONE, GRIP, TUG, ACCEPT, TAKEOVER, PULL }

    private TrialLogic() {}

    public static Gauge gauge(Trial t) {
        return switch (t) {
            case HALL -> Gauge.GRIP;
            case DARK_SELF -> Gauge.ACCEPT;
            case BEAST -> Gauge.TUG;
            case CELLS -> Gauge.TAKEOVER;
            case KAMA -> Gauge.PULL;
            default -> Gauge.NONE;
        };
    }

    public static int seconds(Trial t) {
        return switch (t) {
            case HALL -> HALL_SECONDS;
            case DARK_SELF -> DARK_SECONDS;
            case BEAST -> BEAST_SECONDS;
            case KAMA -> KAMA_SECONDS;
            case CELLS -> CELLS_SECONDS;
            default -> FIGHT_SECONDS;
        };
    }

    /** The door was walked through: the gauge and the clock. */
    static void begin(Mindscape.Session s, Player player) {
        s.meter = s.trial == Trial.BEAST ? TUG_START : 0f;
        s.trialEnd = s.spawnAt + seconds(s.trial) * 20L;
    }

    // ---------------------------------------------------------------- figures

    static Vec3 centre(Mindscape.Session s) {
        return Vec3.atBottomCenterOf(s.origin);
    }

    /** A spot {@code radius} from the centre, {@code degrees} round from straight ahead (towards the doors). */
    static Vec3 spot(Mindscape.Session s, float degrees, float radius) {
        float a = degrees * Mth.DEG_TO_RAD;
        return centre(s).add(Mth.sin(a) * radius, 0, Mth.cos(a) * radius);
    }

    static float playerStat(Player player, TrainingSystem.Stat stat) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        return data == null ? ShinobiData.DEFAULT_STAT : TrainingSystem.stat(data, stat);
    }

    /** A new figure of {@code form} at {@code at}, {@code power} × the player's fighting stats, coming for the player. */
    static SparringNinja figure(Mindscape.Session s, Player player, MindForm form, Component name, float power, Vec3 at) {
        SparringNinja n = NoirmEntities.SPARRING_NINJA.get().create(s.level);
        if (n == null) {
            return null;
        }
        n.setMindForm(form.ordinal());
        float yaw = (float) (Mth.atan2(player.getZ() - at.z, player.getX() - at.x) * Mth.RAD_TO_DEG) - 90f;
        n.moveTo(at.x, at.y, at.z, yaw, 0f);
        n.setYHeadRot(yaw);
        n.finalizeSpawn(s.level, s.level.getCurrentDifficultyAt(BlockPos.containing(at)), MobSpawnType.EVENT, null, null);
        float speed = Mth.clamp(playerStat(player, TrainingSystem.Stat.SPEED) * power, 5f, ShinobiData.MAX_STAT);
        float tai = Mth.clamp(playerStat(player, TrainingSystem.Stat.TAIJUTSU) * power, 5f, ShinobiData.MAX_STAT);
        n.setCombatStats(speed, tai);
        n.setHealth(n.getMaxHealth());
        n.setCustomName(name);
        n.setCustomNameVisible(true);
        n.setPersistenceRequired();
        return n;
    }

    /** Puts {@code n} in the trial (spawned, owned, after the player). */
    static SparringNinja add(Mindscape.Session s, Player player, SparringNinja n, MindForm form, boolean main) {
        if (n == null) {
            return null;
        }
        if (main) {
            n.getPersistentData().putBoolean(MAIN, true);
        }
        Mindscape.addFigure(s, player, n);
        if (!n.isNoAi()) {
            n.setTarget(player);
        }
        appear(s.level, n, form);
        return n;
    }

    static boolean main(Entity e) {
        return e.getPersistentData().getBoolean(MAIN);
    }

    static SparringNinja mainFigure(Mindscape.Session s) {
        for (SparringNinja n : Mindscape.figures(s)) {
            if (main(n)) {
                return n;
            }
        }
        return null;
    }

    static long count(Mindscape.Session s, MindForm form) {
        return Mindscape.figures(s).stream().filter(n -> n.mindForm() == form.ordinal() && !main(n) && !n.isNoAi()).count();
    }

    public static Vfx.Palette palette(MindForm form) {
        return switch (form) {
            case MEMORY -> new Vfx.Palette(0xF0DDB4, 0xB08A5A, 0x5A4026, 0xFFF0D0);
            case PHANTOM -> new Vfx.Palette(0xFF6AA8, 0x9A2AFF, 0x2A0A3A, 0xFFD0F0);
            case VESSEL -> new Vfx.Palette(0xFFFFFF, 0xE8E2D6, 0x161616, 0xFFFFFF);
            case DARK -> new Vfx.Palette(0x3A0808, 0x120000, 0x000000, 0xFF2A2A);
            case WOOD -> new Vfx.Palette(0x9A7A48, 0x5A3E1E, 0x2A1A0A, 0xB0E890);
            case BEAST -> new Vfx.Palette(0xFFC060, 0xFF5A10, 0x8A1A00, 0xFFF0A0);
            default -> new Vfx.Palette(0x3A2A52, 0x160C24, 0x000000, 0xE8E0FF);
        };
    }

    static void appear(ServerLevel level, LivingEntity n, MindForm form) {
        Vfx.spiral(level, n.position(), palette(form), 0.8f, 2.2f, 2f);
        Vfx.burst(level, Vfx.glow(palette(form).mid(), palette(form).edge(), 0.45f, 0.05f, 22), n.position().add(0, 1, 0), 24, 0.45, 0.04);
        level.playSound(null, n.blockPosition(), SoundEvents.SOUL_ESCAPE, SoundSource.HOSTILE, 1.2f, 0.6f);
    }

    /** A figure comes apart (beaten, or the trial ended). */
    public static void dissolve(ServerLevel level, LivingEntity n) {
        MindForm form = n instanceof SparringNinja s ? MindForm.of(s.mindForm()) : MindForm.SHADE;
        Vec3 c = n.position().add(0, n.getBbHeight() * 0.5, 0);
        Vfx.burst(level, Vfx.glow(palette(form).core(), palette(form).edge(), 0.6f, 0.02f, 30), c, 40, 0.5, 0.08);
        Vfx.shockwave(level, n.position().add(0, 0.1, 0), palette(form), 2.5f);
        level.playSound(null, n.blockPosition(), SoundEvents.SCULK_SHRIEKER_SHRIEK, SoundSource.HOSTILE, 0.35f, 1.6f);
    }

    // ---------------------------------------------------------------- the first figures

    static void spawn(Mindscape.Session s, Player player) {
        switch (s.trial) {
            case HALL -> shade(s, player, 0f);
            case PAST -> parents(s, player);
            case FEAR -> {
                String weak = Mindscape.weakness(player);
                Component name = weak == null ? Component.translatable("mind.noirm.fear.doubt")
                        : Component.translatable("mind.noirm.fear.named", Component.translatable(Talent.translationKey(weak)));
                add(s, player, figure(s, player, MindForm.PHANTOM, name.copy().withStyle(ChatFormatting.LIGHT_PURPLE), 1.1f, spot(s, 0, 6)),
                        MindForm.PHANTOM, true);
            }
            case RIVAL -> add(s, player, rival(s, player), MindForm.SHADE, true);
            case DARK_SELF -> {
                SparringNinja dark = figure(s, player, MindForm.DARK,
                        Component.translatable("mind.noirm.dark.name", com.noirm.creator.NinjaNames.of(player)).withStyle(ChatFormatting.DARK_RED), 1f, spot(s, 0, 5));
                if (dark != null && player.getServer() != null) {
                    ShinobiData data = ShinobiCapability.get(player).orElse(null);
                    if (data != null) {
                        com.noirm.clan.WorldClans.get(player.getServer()).find(data.identity().clanId()).ifPresent(dark::joinClan);
                    }
                }
                add(s, player, dark, MindForm.DARK, true);
            }
            case BEAST -> {
                beast(s, player);
                claw(s, player);
            }
            case KAMA -> {
                SparringNinja vessel = figure(s, player, MindForm.VESSEL, Component.translatable("mind.noirm.kama.vessel")
                        .withStyle(ChatFormatting.WHITE), 1f, centre(s));
                if (vessel != null) {
                    vessel.setNoAi(true);
                    vessel.setInvulnerable(true);
                }
                add(s, player, vessel, MindForm.VESSEL, true);
            }
            case CURSE -> add(s, player, figure(s, player, MindForm.PHANTOM, Component.translatable("mind.noirm.curse.shard")
                    .withStyle(ChatFormatting.DARK_PURPLE), 1.15f, spot(s, 0, 6)), MindForm.PHANTOM, true);
            case CELLS -> clone(s, player, 0f);
            default -> { }
        }
    }

    static void shade(Mindscape.Session s, Player player, float degrees) {
        add(s, player, figure(s, player, MindForm.SHADE, Component.translatable("mind.noirm.hall.shade").withStyle(ChatFormatting.DARK_GRAY),
                0.5f, spot(s, degrees, 8)), MindForm.SHADE, false);
    }

    static void claw(Mindscape.Session s, Player player) {
        add(s, player, figure(s, player, MindForm.BEAST, Component.translatable("mind.noirm.beast.claw").withStyle(ChatFormatting.GOLD),
                0.5f, spot(s, s.level.getRandom().nextFloat() * 120f - 60f, 7)), MindForm.BEAST, false);
    }

    static void clone(Mindscape.Session s, Player player, float degrees) {
        add(s, player, figure(s, player, MindForm.WOOD, Component.translatable("mind.noirm.cells.clone").withStyle(ChatFormatting.GREEN),
                0.6f, spot(s, degrees, 7)), MindForm.WOOD, false);
    }

    static void snake(Mindscape.Session s, Player player) {
        add(s, player, figure(s, player, MindForm.SHADE, Component.translatable("mind.noirm.curse.snake").withStyle(ChatFormatting.DARK_GREEN),
                0.4f, spot(s, s.level.getRandom().nextFloat() * 360f, 6)), MindForm.SHADE, false);
    }

    /** Your parents, standing still to speak (they can't be hurt). */
    static void parents(Mindscape.Session s, Player player) {
        LifeStory story = LifeStory.of(player);
        for (int i = 0; i < 2; i++) {
            Component name = i < story.parents.size() && !story.parents.get(i).name.isEmpty()
                    ? Component.literal(story.parents.get(i).name)
                    : Component.translatable("mind.noirm.past.parent." + i);
            SparringNinja p = figure(s, player, MindForm.MEMORY, name.copy().withStyle(ChatFormatting.YELLOW), 1f, spot(s, i == 0 ? -20f : 20f, 4));
            if (p != null) {
                p.setNoAi(true);
                p.setInvulnerable(true);
                if (i < story.parents.size() && player.getServer() != null) {
                    com.noirm.clan.WorldClans.get(player.getServer()).find(story.parents.get(i).clan).ifPresent(p::joinClan);
                }
            }
            add(s, player, p, MindForm.MEMORY, false);
        }
    }

    static String origin(Player player) {
        String o = LifeStory.of(player).origin;
        return o == null || o.isEmpty() ? "none" : o;
    }

    /** The rival's shadow: your rival, else the strongest ninja on record, else the ninja you could be. */
    static SparringNinja rival(Mindscape.Session s, Player player) {
        Vec3 at = spot(s, 0, 6);
        if (player instanceof ServerPlayer sp && Rivals.enabled()) {
            Rival r = Rivals.of(sp);
            SparringNinja n = figure(s, player, MindForm.SHADE, Component.translatable("mind.noirm.rival.shadow", r.name)
                    .withStyle(ChatFormatting.RED), 1f, at);
            if (n != null) {
                float stat = Mth.clamp(r.level, 5f, ShinobiData.MAX_STAT);
                n.setCombatStats(Math.max(stat, n.combatSpeed()), Math.max(stat, n.combatTaijutsu()));
                n.setHealth(n.getMaxHealth());
                Lineage.joinClans(n, r.clans, RandomSource.create(r.name.hashCode()));
            }
            return n;
        }
        SimRecords.Record best = null;
        for (SimRecords.Record r : SimRecords.list(player)) {
            if (best == null || r.power() > best.power()) {
                best = r;
            }
        }
        if (best != null) {
            SparringNinja n = SimRecords.copy(s.level, best, 1f);
            if (n != null) {
                n.setMindForm(MindForm.SHADE.ordinal());
                n.moveTo(at.x, at.y, at.z, 180f, 0f);
                n.setCustomName(Component.translatable("mind.noirm.rival.shadow", best.name()).withStyle(ChatFormatting.RED));
                n.setCustomNameVisible(true);
            }
            return n;
        }
        return figure(s, player, MindForm.SHADE, Component.translatable("mind.noirm.rival.unknown").withStyle(ChatFormatting.RED), 1.15f, at);
    }

    /** The beast behind its bars (still, unhurt), for the tug-of-war. */
    static void beast(Mindscape.Session s, Player player) {
        int tails = ShinobiCapability.get(player).map(d -> d.biju().tails()).orElse(1);
        TailedBeast beast = NoirmEntities.TAILED_BEAST.get().create(s.level);
        if (beast == null) {
            return;
        }
        Vec3 at = s.teleported ? MindHall.beastSpot(s.origin) : centre(s).add(0, 0, 9);
        beast.setTails(Math.max(1, tails));
        beast.moveTo(at.x, at.y, at.z, 180f, 0f);
        beast.setYHeadRot(180f);
        beast.setNoAi(true);
        beast.setInvulnerable(true);
        beast.setPersistenceRequired();
        beast.setSilent(false);
        s.level.addFreshEntity(beast);
        s.beast = beast.getUUID();
        Vfx.burst(s.level, Vfx.glow(0xFF8A20, 0x8A1A00, 0.9f, 0.1f, 40), at.add(0, 2, 0), 60, 2.0, 0.08);
        s.level.playSound(null, BlockPos.containing(at), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.5f, 0.5f);
    }

    // ---------------------------------------------------------------- every tick

    static void tick(Mindscape.Session s, Player player, long now) {
        Trial t = s.trial;
        boolean second = (now - s.spawnAt) % 20 == 0;
        switch (t) {
            case HALL -> {
                if (second) {
                    s.meter += HALL_GRIP_PER_SECOND;
                    if (still(player)) {
                        s.meter -= HALL_CALM_PER_SECOND;
                    }
                    Mindscape.endure(player, 1);
                }
                if (now - s.lastSpawn >= HALL_SHADE_EVERY && count(s, MindForm.SHADE) < HALL_SHADES) {
                    s.lastSpawn = now;
                    shade(s, player, s.level.getRandom().nextFloat() * 360f);
                }
                if (now % 4 == 0) {
                    ripple(s, player);
                }
            }
            case PAST -> {
                if (s.phase == 0 && now >= s.nextLine) {
                    s.line++;
                    s.nextLine = now + PAST_LINE_EVERY;
                    if (s.line <= PAST_LINES) {
                        speak(s, player, Component.translatable("mind.noirm.past." + origin(player) + "." + s.line, parentName(player, 0),
                                parentName(player, 1)));
                    } else {
                        s.phase = 1;
                        Component foe = Component.translatable("mind.noirm.past." + origin(player) + ".foe");
                        add(s, player, figure(s, player, MindForm.MEMORY, foe.copy().withStyle(ChatFormatting.GOLD), 0.9f, spot(s, 0, 7)),
                                MindForm.MEMORY, true);
                        player.sendSystemMessage(Component.translatable("mind.noirm.past.fight", foe).withStyle(ChatFormatting.GOLD));
                    }
                }
            }
            case CURSE -> {
                if (now - s.lastSpawn >= CURSE_SNAKE_EVERY && count(s, MindForm.SHADE) < CURSE_SNAKES) {
                    s.lastSpawn = now;
                    snake(s, player);
                }
            }
            case DARK_SELF -> {
                SparringNinja dark = mainFigure(s);
                if (dark == null) {
                    break;
                }
                boolean near = dark.distanceTo(player) <= ACCEPT_REACH;
                boolean calm = now - s.lastPlayerHit > ACCEPT_STILL_TICKS;
                if (near && calm && player.isShiftKeyDown()) {
                    s.meter += ACCEPT_PER_TICK;
                } else {
                    s.meter -= ACCEPT_DECAY;
                }
                if (s.meter >= 50f && dark.getTarget() != null) {
                    dark.setTarget(null); // it hesitates
                } else if (s.meter < 30f && dark.getTarget() == null) {
                    dark.setTarget(player);
                }
                if (s.meter >= 100f) {
                    Vfx.line(s.level, dark.position().add(0, 1, 0), player.position().add(0, 1, 0), palette(MindForm.DARK), 0.4f);
                    Mindscape.win(player);
                    return;
                }
            }
            case BEAST -> {
                int tails = ShinobiCapability.get(player).map(d -> d.biju().tails()).orElse(1);
                s.meter -= TUG_BEAST + TUG_PER_TAIL * tails;
                if (player.isShiftKeyDown()) {
                    float wil = ShinobiCapability.get(player).map(ShinobiData::getWillpower).orElse(10f);
                    s.meter += TUG_PLAYER + wil * TUG_PER_WIL;
                }
                if ((now - s.spawnAt) % TUG_ROAR_EVERY == TUG_ROAR_EVERY - 1) {
                    roar(s, player);
                }
                if (now - s.lastSpawn >= TUG_CLAW_EVERY && count(s, MindForm.BEAST) < TUG_CLAWS) {
                    s.lastSpawn = now;
                    claw(s, player);
                }
                if (now % 3 == 0) {
                    Entity beast = s.beast == null ? null : s.level.getEntity(s.beast);
                    Vec3 to = beast != null ? beast.position().add(0, beast.getBbHeight() * 0.6, 0) : centre(s).add(0, 2, 9);
                    Vfx.line(s.level, player.position().add(0, 1.1, 0), to, palette(MindForm.BEAST), 0.12f + s.meter / 400f);
                }
                if (s.meter >= 100f) {
                    Mindscape.win(player);
                    return;
                }
                if (s.meter <= 0f) {
                    Mindscape.fail(player, "taken");
                    return;
                }
            }
            case KAMA -> {
                SparringNinja vessel = mainFigure(s);
                if (vessel == null) {
                    break;
                }
                long age = now - s.spawnAt;
                float total = seconds(t) * 20f;
                boolean on = age % KAMA_CYCLE < KAMA_ON;
                Vec3 to = vessel.position().subtract(player.position());
                double dist = Math.sqrt(to.x * to.x + to.z * to.z);
                s.meter = on ? Mth.clamp((KAMA_PULL + KAMA_PULL_GROWTH * age / total) * 600f, 0f, 100f) : 0f;
                if (on && dist > 0.01) {
                    double pull = KAMA_PULL + KAMA_PULL_GROWTH * age / total;
                    player.push(to.x / dist * pull, 0, to.z / dist * pull);
                    player.hurtMarked = true;
                    if (now % 4 == 0) {
                        Vfx.line(s.level, vessel.position().add(0, 1.2, 0), player.position().add(0, 1.0, 0), palette(MindForm.VESSEL), 0.08f);
                    }
                }
                if (dist < KAMA_TOUCH) {
                    Mindscape.fail(player, "pulled");
                    return;
                }
            }
            case CELLS -> {
                if (second) {
                    s.meter += CELLS_PER_SECOND;
                }
                if (now - s.lastSpawn >= CELLS_CLONE_EVERY && count(s, MindForm.WOOD) < CELLS_CLONES) {
                    s.lastSpawn = now;
                    clone(s, player, s.level.getRandom().nextFloat() * 360f);
                }
                if (now % 10 == 0) {
                    Vfx.burst(s.level, Vfx.glow(0x9A7A48, 0x2A1A0A, 0.3f, 0.05f, 30), player.position().add(0, 0.2, 0), 3 + (int) (s.meter / 20), 0.6, 0.02);
                }
            }
            default -> { }
        }
        s.meter = Mth.clamp(s.meter, 0f, 100f);
        if (t == Trial.HALL && s.meter >= 100f) {
            Mindscape.fail(player, "swallowed");
            return;
        }
        if (t == Trial.CELLS && s.meter >= 100f) {
            Mindscape.fail(player, "taken");
            return;
        }
        if (now >= s.trialEnd) {
            switch (t) {
                case HALL, KAMA, CELLS -> Mindscape.win(player); // held out
                case DARK_SELF -> Mindscape.fail(player, "rejected");
                default -> Mindscape.fail(player, "time");
            }
        }
    }

    /** Sneaking and barely moving. */
    static boolean still(Player player) {
        Vec3 v = player.getDeltaMovement();
        return player.isShiftKeyDown() && v.x * v.x + v.z * v.z < 0.004;
    }

    private static void ripple(Mindscape.Session s, Player player) {
        float grip = s.meter / 100f;
        Vfx.burst(s.level, Vfx.ring(0x5A7AC8, 1.2f + grip * 3f, 18), player.position().add(0, 0.05, 0), 1, 0, 0);
        if (grip > 0.5f) {
            Vfx.burst(s.level, Vfx.glow(0x0A0A1A, 0x000000, 0.5f, 0.2f, 20), player.position().add(0, 1, 0), (int) (grip * 8), 1.2, 0.02);
        }
    }

    private static void roar(Mindscape.Session s, Player player) {
        Entity beast = s.beast == null ? null : s.level.getEntity(s.beast);
        Vec3 from = beast != null ? beast.position() : centre(s).add(0, 0, 9);
        s.level.playSound(null, BlockPos.containing(from), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.6f, 0.45f);
        Vec3 away = player.position().subtract(from);
        double d = Math.max(0.1, Math.sqrt(away.x * away.x + away.z * away.z));
        player.push(away.x / d * 0.9, 0.25, away.z / d * 0.9);
        player.hurtMarked = true;
        s.meter -= TUG_ROAR;
        Vfx.shockwave(s.level, from.add(0, 0.2, 0), palette(MindForm.BEAST), 10f);
        player.sendSystemMessage(Component.translatable("mind.noirm.beast.roar").withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC));
    }

    static Component parentName(Player player, int i) {
        LifeStory story = LifeStory.of(player);
        return i < story.parents.size() && !story.parents.get(i).name.isEmpty() ? Component.literal(story.parents.get(i).name)
                : Component.translatable("mind.noirm.past.parent." + i);
    }

    static void speak(Mindscape.Session s, Player player, Component line) {
        player.sendSystemMessage(line.copy().withStyle(ChatFormatting.YELLOW, ChatFormatting.ITALIC));
        s.level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, 0.7f);
    }

    // ---------------------------------------------------------------- harm

    /** A figure hits the player: some trials turn the blow into their gauge. */
    static void figureHitsPlayer(Mindscape.Session s, Player player, Entity attacker, LivingHurtEvent event) {
        if (s == null || s.trial == null || s.over) {
            return;
        }
        switch (s.trial) {
            case HALL -> {
                event.setCanceled(true);
                s.meter = Math.min(100f, s.meter + HALL_GRIP_PER_TOUCH);
                player.sendSystemMessage(Component.translatable("mind.noirm.hall.touch").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
            }
            case DARK_SELF -> event.setAmount(event.getAmount() * DARK_DAMAGE);
            case BEAST -> {
                event.setAmount(event.getAmount() * 0.5f);
                s.meter -= TUG_TOUCH;
            }
            case CELLS -> {
                event.setAmount(event.getAmount() * 0.6f);
                s.meter = Math.min(100f, s.meter + CELLS_PER_TOUCH);
            }
            default -> { }
        }
    }

    /** The player hits a figure: the dark self heals and grows; the vessel and your parents can't be touched. */
    static void playerHitsFigure(Mindscape.Session s, Player player, SparringNinja figure, LivingHurtEvent event) {
        if (s == null || s.trial == null) {
            return;
        }
        MindForm form = MindForm.of(figure.mindForm());
        if (form == MindForm.VESSEL || figure.isNoAi()) {
            event.setCanceled(true);
            return;
        }
        if (s.trial == Trial.DARK_SELF && main(figure)) {
            event.setCanceled(true);
            figure.setHealth(figure.getMaxHealth());
            s.meter = Math.max(0f, s.meter - ACCEPT_HIT_LOSS);
            s.lastPlayerHit = s.level.getGameTime();
            s.hitsOnDark++;
            figure.setCombatStats(Math.min(ShinobiData.MAX_STAT, figure.combatSpeed() * 1.05f), Math.min(ShinobiData.MAX_STAT, figure.combatTaijutsu() * 1.05f));
            figure.setHealth(figure.getMaxHealth());
            figure.setTarget(player);
            Vfx.burst(s.level, Vfx.glow(0xFF2A2A, 0x200000, 0.4f, 0.05f, 16), figure.position().add(0, 1, 0), 16, 0.4, 0.06);
            if (s.hitsOnDark == 3 || s.hitsOnDark == 8) {
                player.sendSystemMessage(Component.translatable("mind.noirm.dark.hint").withStyle(ChatFormatting.DARK_RED, ChatFormatting.ITALIC));
            }
        }
    }

    /** A figure was beaten. */
    static void figureDown(Mindscape.Session s, Player player, SparringNinja figure) {
        if (s.trial == null) {
            return;
        }
        boolean main = main(figure);
        switch (s.trial) {
            case HALL -> s.meter = Math.max(0f, s.meter - HALL_GRIP_PER_SHADE);
            case PAST, FEAR, RIVAL, CURSE -> {
                if (main) {
                    Mindscape.win(player);
                }
            }
            case BEAST -> s.meter = Math.min(100f, s.meter + TUG_CLAW);
            case CELLS -> s.meter = Math.max(0f, s.meter - CELLS_PER_CLONE);
            default -> { }
        }
    }

    /** Test hook: every figure of the session. */
    public static List<SparringNinja> figures(Mindscape.Session s) {
        return Mindscape.figures(s);
    }
}
