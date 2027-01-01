package com.noirm.orochimaru;

import com.noirm.Noirm;
import com.noirm.ally.AllyMind;
import com.noirm.clan.ClanData;
import com.noirm.dna.Desecration;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.JutsuContext;
import com.noirm.master.ApprenticeRecord;
import com.noirm.master.Apprentices;
import com.noirm.registry.NoirmEntities;
import com.noirm.training.TrainingSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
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
 * Edo Tensei, the Impure World Reincarnation (docs/WAVE_OROCHIMARU.md; owner: yes, and each use costs max health). It
 * remembers the last {@link #REMEMBERED} ninjas you defeated and your fallen crew mates (flag {@link #LIST}); casting
 * it raises the newest as a grey, ash-flaking ally for {@link #SECONDS} s at {@link #POWER} of their strength. Their
 * body reforms once every {@link #REFORM_TICKS} when badly hurt. One at a time, one every {@link #COOLDOWN_DAYS} days.
 * The price: {@link #HEALTH_COST} of your max health for good, every use (down to −{@link #HEALTH_COST_CAP}); the Leaf
 * hears (villages hostile for a day), heat +{@link #HEAT} fading over {@link #HEAT_DAYS} days, crew mates lose respect.
 * A raised crew mate you were close to may break the tag ({@link #BREAK_CHANCE}) and say goodbye.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class EdoTensei {
    public static final String LIST = "edo_list", USES = "edo_uses", LAST = "edo_at", RAISED = "edo_raised";
    public static final String TAG = "noirm_edo";
    public static final int REMEMBERED = 5, SECONDS = 600, COOLDOWN_DAYS = 7, REFORM_TICKS = 400;
    public static final float POWER = 0.7f, HEALTH_COST = 0.06f, HEALTH_COST_CAP = 0.48f;
    public static final float HEAT = 15f, CREW_RESPECT = -10f, BREAK_CHANCE = 0.2f;
    public static final int HEAT_DAYS = 3;
    private static final UUID COST_ID = UUID.fromString("6e1f0a10-0b1c-4d2e-9f3a-4b5c6d7e8f31");

    /** A raised one: who owns it, when it goes back, when it last reformed, whether it'll break the tag. */
    private record Raised(UUID owner, long until, boolean breaks, long breakAt) {}

    private static final Map<UUID, Raised> RAISED_NOW = new HashMap<>();
    private static final Map<UUID, Long> REFORMED = new HashMap<>();

    private EdoTensei() {}

    // ================================================================ remembering the dead

    /** One remembered body: name, look, clan, speed, taijutsu, and whether they were your crew. */
    public record Fallen(String name, String outfit, String clan, float speed, float taijutsu, boolean crew) {
        String encode() {
            return String.join(";", name.replace(";", " ").replace("|", " "), outfit, clan, String.valueOf(speed),
                    String.valueOf(taijutsu), crew ? "1" : "0");
        }

        static Fallen decode(String s) {
            String[] p = s.split(";", -1);
            if (p.length < 6) {
                return null;
            }
            try {
                return new Fallen(p[0], p[1], p[2], Float.parseFloat(p[3]), Float.parseFloat(p[4]), "1".equals(p[5]));
            } catch (NumberFormatException e) {
                return null;
            }
        }
    }

    public static List<Fallen> remembered(ApprenticeRecord rec) {
        List<Fallen> out = new ArrayList<>();
        if (rec == null || rec.flag(LIST).isEmpty()) {
            return out;
        }
        for (String s : rec.flag(LIST).split("\\|")) {
            Fallen f = Fallen.decode(s);
            if (f != null) {
                out.add(f);
            }
        }
        return out;
    }

    public static void remember(Player player, SparringNinja ninja, boolean crew) {
        ApprenticeRecord rec = Orochimaru.rec(player);
        if (rec == null) {
            return;
        }
        List<Fallen> list = remembered(rec);
        list.add(0, new Fallen(ninja.getName().getString(), ninja.outfit(), ninja.clanId() == null ? "" : ninja.clanId(),
                ninja.stat(TrainingSystem.Stat.SPEED), ninja.stat(TrainingSystem.Stat.TAIJUTSU), crew));
        while (list.size() > REMEMBERED) {
            list.remove(list.size() - 1);
        }
        rec.setFlag(LIST, String.join("|", list.stream().map(Fallen::encode).toList()));
        Orochimaru.dirty(player);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof SparringNinja ninja) || ninja.getTags().contains(TAG) || ninja.level().isClientSide()
                || ninja instanceof com.noirm.entity.MasterNinja) {
            return;
        }
        ServerLevel level = (ServerLevel) ninja.level();
        if (ninja.leaderId() != null) {
            Player leader = level.getPlayerByUUID(ninja.leaderId());
            if (leader != null && Orochimaru.recIfAny(leader) != null) {
                remember(leader, ninja, true);
            }
        } else if (event.getSource().getEntity() instanceof ServerPlayer killer && Orochimaru.recIfAny(killer) != null) {
            remember(killer, ninja, false);
        }
    }

    // ================================================================ the ritual

    public static void cast(JutsuContext ctx) {
        if (ctx.caster() instanceof ServerPlayer player) {
            raise(player);
        }
    }

    /** Raises the newest remembered dead for {@code player}. Returns the body, or null (they're told why). */
    public static SparringNinja raise(ServerPlayer player) {
        ApprenticeRecord rec = Orochimaru.rec(player);
        ServerLevel level = player.serverLevel();
        if (rec == null) {
            return null;
        }
        long today = Apprentices.day(level);
        if (rec.flags.containsKey(LAST) && today - Long.parseLong(rec.flag(LAST)) / 24000L < COOLDOWN_DAYS && !player.isCreative()) {
            long left = COOLDOWN_DAYS - (today - Long.parseLong(rec.flag(LAST)) / 24000L);
            player.displayClientMessage(Component.translatable("message.noirm.edo.cooldown", left).withStyle(ChatFormatting.GRAY), true);
            return null;
        }
        if (RAISED_NOW.values().stream().anyMatch(r -> r.owner.equals(player.getUUID()))) {
            player.displayClientMessage(Component.translatable("message.noirm.edo.one").withStyle(ChatFormatting.GRAY), true);
            return null;
        }
        List<Fallen> dead = remembered(rec);
        if (dead.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.noirm.edo.nobody").withStyle(ChatFormatting.GRAY), true);
            return null;
        }
        Fallen f = dead.remove(0);
        rec.setFlag(LIST, String.join("|", dead.stream().map(Fallen::encode).toList()));
        SparringNinja body = NoirmEntities.SPARRING_NINJA.get().create(level);
        if (body == null) {
            return null;
        }
        Vec3 at = player.position().add(player.getLookAngle().multiply(1, 0, 1).normalize().scale(2.5));
        body.moveTo(at.x, player.getY(), at.z, player.getYRot() + 180f, 0f);
        body.finalizeSpawn(level, level.getCurrentDifficultyAt(body.blockPosition()), MobSpawnType.MOB_SUMMONED, null, null);
        if (!f.clan().isEmpty()) {
            ClanData.canon(f.clan()).ifPresent(body::joinClan);
        }
        if (!f.outfit().isEmpty()) {
            body.changeOutfit(f.outfit());
        }
        body.setStat(TrainingSystem.Stat.SPEED, f.speed() * POWER);
        body.setStat(TrainingSystem.Stat.TAIJUTSU, f.taijutsu() * POWER);
        body.setCustomName(Component.translatable("entity.noirm.edo", f.name()).withStyle(ChatFormatting.GRAY));
        body.setCustomNameVisible(true);
        body.addTag(TAG);
        body.setPersistenceRequired();
        body.joinCrew(player.getUUID());
        body.setHealth(body.getMaxHealth());
        level.addFreshEntity(body);
        long now = level.getGameTime();
        boolean breaks = f.crew() && player.getRandom().nextFloat() < BREAK_CHANCE;
        RAISED_NOW.put(body.getUUID(), new Raised(player.getUUID(), now + SECONDS * 20L, breaks, now + 200));
        // the coffin rises from the ground: dust, ash, a hollow knock
        Vec3 foot = new Vec3(at.x, player.getY(), at.z);
        com.noirm.vfx.ink.Ink.of(com.noirm.vfx.ink.InkKind.COFFIN, com.noirm.vfx.ink.InkLook.WOOD).at(foot).to(player.position()).size(2.7).life(80).send(level);
        com.noirm.vfx.ink.Ink.of(com.noirm.vfx.ink.InkKind.SCRIPT, com.noirm.vfx.ink.InkLook.WRITING).at(foot).along(new Vec3(3.4, 0, 0)).size(0.34).wide(-1).power(8).life(60).send(level);
        com.noirm.combat.CombatSystem.stun(body, 26); // it opens its eyes when the lid has slid off
        level.playSound(null, body.blockPosition(), SoundEvents.WOODEN_DOOR_CLOSE, SoundSource.HOSTILE, 1.5f, 0.4f);
        level.playSound(null, body.blockPosition(), SoundEvents.SOUL_ESCAPE, SoundSource.HOSTILE, 1.5f, 0.6f);
        pay(player, rec);
        rec.setFlag(LAST, now);
        rec.setFlag(RAISED, rec.flagInt(RAISED) + 1);
        Apprentices.progress(player, "edo_tensei", 1f);
        player.sendSystemMessage(Component.translatable("message.noirm.edo.raised", f.name(), SECONDS / 60).withStyle(ChatFormatting.DARK_GRAY));
        Orochimaru.dirty(player);
        return body;
    }

    /** The price: max health for good, the Leaf's anger, heat, and your crew's unease. */
    static void pay(ServerPlayer player, ApprenticeRecord rec) {
        rec.setFlag(USES, rec.flagInt(USES) + 1);
        applyCost(player, rec);
        Desecration.mark(player);
        for (SparringNinja mate : player.level().getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(32),
                n -> n.isAlive() && player.getUUID().equals(n.leaderId()) && !n.getTags().contains(TAG))) {
            AllyMind.respect(mate, CREW_RESPECT, "message.noirm.edo.crew_disgust");
        }
        player.sendSystemMessage(Component.translatable("message.noirm.edo.cost", Math.round(costShare(rec) * 100))
                .withStyle(ChatFormatting.DARK_RED));
    }

    /** The share of max health Edo Tensei has taken from you so far. */
    public static float costShare(ApprenticeRecord rec) {
        return rec == null ? 0f : Math.min(HEALTH_COST_CAP, HEALTH_COST * rec.flagInt(USES));
    }

    /** Puts the permanent cost on {@code player}'s max health (every few seconds; it survives death). */
    public static void applyCost(Player player, ApprenticeRecord rec) {
        AttributeInstance health = player.getAttribute(Attributes.MAX_HEALTH);
        if (health == null) {
            return;
        }
        float share = costShare(rec);
        AttributeModifier have = health.getModifier(COST_ID);
        if (have != null && Math.abs(have.getAmount() + share) < 1e-4) {
            return;
        }
        health.removeModifier(COST_ID);
        if (share > 0f) {
            health.addTransientModifier(new AttributeModifier(COST_ID, "noirm edo tensei", -share, AttributeModifier.Operation.MULTIPLY_TOTAL));
            if (player.getHealth() > player.getMaxHealth()) {
                player.setHealth(player.getMaxHealth());
            }
        }
    }

    /** Heat from raising the dead, fading over {@link #HEAT_DAYS} days. */
    static float heat(Player player, ApprenticeRecord rec) {
        if (!rec.flags.containsKey(LAST)) {
            return 0f;
        }
        long since = player.level().getGameTime() - Long.parseLong(rec.flag(LAST));
        return Math.max(0f, HEAT * (1f - since / (HEAT_DAYS * 24000f)));
    }

    public static boolean isRaised(SparringNinja ninja) {
        return RAISED_NOW.containsKey(ninja.getUUID());
    }

    // ================================================================ the raised ones

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || RAISED_NOW.isEmpty() || event.getServer().overworld().getGameTime() % 10 != 0) {
            return;
        }
        for (var entry : new ArrayList<>(RAISED_NOW.entrySet())) {
            SparringNinja body = null;
            for (ServerLevel level : event.getServer().getAllLevels()) {
                if (level.getEntity(entry.getKey()) instanceof SparringNinja n) {
                    body = n;
                    break;
                }
            }
            tickRaised(body, entry.getKey(), entry.getValue());
        }
    }

    private static void tickRaised(SparringNinja body, UUID id, Raised r) {
        if (body == null || !body.isAlive()) {
            RAISED_NOW.remove(id);
            return;
        }
        ServerLevel level = (ServerLevel) body.level();
        long now = level.getGameTime();
        level.sendParticles(ParticleTypes.ASH, body.getX(), body.getY() + 1, body.getZ(), 3, 0.3, 0.6, 0.3, 0.01);
        if (r.breaks && now >= r.breakAt) {
            Player owner = level.getPlayerByUUID(r.owner);
            if (owner != null) {
                owner.sendSystemMessage(Component.translatable("message.noirm.edo.goodbye", body.getName()).withStyle(ChatFormatting.AQUA,
                        ChatFormatting.ITALIC));
            }
            crumble(body);
            RAISED_NOW.remove(id);
            return;
        }
        if (now >= r.until) {
            crumble(body);
            RAISED_NOW.remove(id);
        }
    }

    /** Back to dust. */
    public static void crumble(SparringNinja body) {
        ServerLevel level = (ServerLevel) body.level();
        com.noirm.vfx.ink.Ink.of(com.noirm.vfx.ink.InkKind.SLIVERS, com.noirm.vfx.ink.InkLook.CLAY).at(body.position().add(0, 1, 0)).size(1).life(34).send(level);
        com.noirm.vfx.ink.Ink.of(com.noirm.vfx.ink.InkKind.STONES, com.noirm.vfx.ink.InkLook.CLAY).at(body.position()).size(0.8).life(26).send(level);
        com.noirm.vfx.ink.Ink.of(com.noirm.vfx.ink.InkKind.SKIRT, com.noirm.vfx.ink.InkLook.STEAM).at(body.position()).size(1).wide(0.8).life(24).send(level);
        level.playSound(null, body.blockPosition(), SoundEvents.SAND_BREAK, SoundSource.HOSTILE, 1.2f, 0.6f);
        body.discard();
    }

    /** Their body reforms when badly hurt (once every {@link #REFORM_TICKS}). */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof SparringNinja body) || !RAISED_NOW.containsKey(body.getUUID())) {
            return;
        }
        long now = body.level().getGameTime();
        Long last = REFORMED.get(body.getUUID());
        if (body.getHealth() - event.getAmount() < body.getMaxHealth() * 0.3f && (last == null || now - last >= REFORM_TICKS)) {
            REFORMED.put(body.getUUID(), now);
            event.setAmount(0f);
            body.setHealth(body.getMaxHealth());
            ((ServerLevel) body.level()).sendParticles(ParticleTypes.ASH, body.getX(), body.getY() + 1, body.getZ(), 80, 0.4, 0.9, 0.4, 0.05);
            body.level().playSound(null, body.blockPosition(), SoundEvents.SAND_PLACE, SoundSource.HOSTILE, 1f, 0.5f);
        }
    }

    /** Forgets every raised body (tests). */
    public static void clearAll() {
        RAISED_NOW.clear();
        REFORMED.clear();
    }
}
