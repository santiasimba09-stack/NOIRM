package com.noirm.clanlife;

import com.noirm.combat.CombatPhase;
import com.noirm.combat.CombatState;
import com.noirm.combat.CombatStates;
import com.noirm.combat.CombatSystem;
import com.noirm.data.BodyMaps;
import com.noirm.vfx.Vfx;
import com.noirm.vfx.WindEarthVfx;
import com.noirm.weapon.Moveset;
import com.noirm.weapon.SpecialWeaponEvents;
import com.noirm.weapon.SpecialWeaponItem;
import com.noirm.weapon.WeaponTiers;
import com.noirm.world.Destruction;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The Uchiha's war fan, as tall as whoever carries it. Its blows are slow and wide and throw people back. Raised, it stops
 * whatever flies at it, and every ten seconds it catches a jutsu and sends it back where it came from. Raised long enough,
 * letting go is a storm: everything before it is swept away. In a fight the heavy, the charging and the spinning cut each
 * end in a smaller gust.
 */
@Mod.EventBusSubscriber(modid = com.noirm.Noirm.MOD_ID)
public class WarFanItem extends SpecialWeaponItem {
    /** Ticks raised until letting go is a gust, and until it is the whole storm. */
    public static final int GUST_AT = 14, STORM_AT = 45;
    /** Ticks between two jutsu it turns back. */
    public static final int TURNS_EVERY = 200;
    /** How far a gust and a storm reach, how hard they push, what they hurt. */
    public static final double GUST_REACH = 9, STORM_REACH = 20, GUST_PUSH = 1.5, STORM_PUSH = 3.1, HIT_PUSH = 1.0;
    public static final float GUST_DAMAGE = 4f, STORM_DAMAGE = 11f, RETURNED = 1.25f;
    private static final int RESTS = 30;

    private static final Map<LivingEntity, Long> TURNED = BodyMaps.weak();
    private static final Map<LivingEntity, Long> SWUNG = BodyMaps.weak();
    private static boolean returning;

    public WarFanItem(Properties properties) {
        super(WeaponTiers.LEGENDARY, 6, -3.2f, Moveset.GREATSWORD, 0.8, Power.WAR, properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        for (int i = 1; i <= 3; i++) {
            tooltip.add(Component.translatable("tooltip.noirm.war_fan." + i).withStyle(i == 1 ? ChatFormatting.GOLD : ChatFormatting.GRAY));
        }
    }

    public static boolean holds(LivingEntity one) {
        return one.getMainHandItem().getItem() instanceof WarFanItem || one.getOffhandItem().getItem() instanceof WarFanItem;
    }

    // ================================================================ the blow

    public static void struck(LivingEntity attacker, LivingEntity target) {
        Vec3 away = flat(target.position().subtract(attacker.position()), attacker);
        target.push(away.x * HIT_PUSH, 0.28, away.z * HIT_PUSH);
        target.hurtMarked = true;
        CombatSystem.addPostureDamage(target, 8);
        WindEarthVfx.pressureRing(attacker.level(), target.position().add(0, 1, 0), away, 0.5, 0.18, 8);
    }

    // ================================================================ wind

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int left) {
        int held = getUseDuration(stack) - left;
        if (!level.isClientSide() && held >= GUST_AT) {
            float charge = Mth.clamp((held - GUST_AT) / (float) (STORM_AT - GUST_AT), 0f, 1f);
            blow(user, charge);
            user.swing(user.getUsedItemHand(), true);
            if (user instanceof ServerPlayer player) {
                player.getCooldowns().addCooldown(this, Math.round(RESTS * (0.5f + charge)));
            }
        }
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int left) {
        int held = getUseDuration(stack) - left;
        if (level instanceof ServerLevel server && held >= GUST_AT && held % 3 == 0) { // the air gathers behind it
            float k = Mth.clamp(held / (float) STORM_AT, 0f, 1f);
            double a = held * 0.9, r = 2.6 - 1.4 * k;
            Vec3 at = user.position().add(Math.cos(a) * r, 0.3 + 1.4 * k, Math.sin(a) * r);
            Vfx.burst(server, WindEarthVfx.windSmoke(0.5f + 0.4f * k, 12), at, 2, 0.15, 0.04);
            if (held == STORM_AT) {
                server.playSound(null, user.blockPosition(), SoundEvents.TRIDENT_RIPTIDE_1, SoundSource.PLAYERS, 0.6f, 0.6f);
                WindEarthVfx.dustSkirt(server, user.position(), 1.6f, 14);
            }
        }
    }

    /** A gust in front of {@code user}; {@code charge} 1 is the whole storm. */
    public static void blow(LivingEntity user, float charge) {
        ServerLevel level = (ServerLevel) user.level();
        double reach = Mth.lerp(charge, GUST_REACH, STORM_REACH), push = Mth.lerp(charge, GUST_PUSH, STORM_PUSH);
        Vec3 from = user.getEyePosition().add(0, -0.4, 0), dir = user.getLookAngle();
        Vec3 aim = new Vec3(dir.x, Mth.clamp(dir.y, -0.5, 0.6), dir.z).normalize();
        for (Entity e : level.getEntities(user, user.getBoundingBox().inflate(reach), e -> e.isAlive() && !e.isSpectator())) {
            Vec3 to = e.position().add(0, e.getBbHeight() * 0.5, 0).subtract(from);
            double d = to.length();
            if (d > reach || d > 1.5 && to.normalize().dot(aim) < 0.62 || e instanceof LivingEntity l && com.noirm.ally.Crew.sameSide(user, l)) {
                continue;
            }
            double k = 1 - 0.65 * d / reach;
            if (e instanceof Projectile p) {
                if (p.getOwner() != user) {
                    SpecialWeaponEvents.reflect(user, p);
                }
                continue;
            }
            if (e instanceof LivingEntity target) {
                CombatSystem.stun(target, 6 + Math.round(10 * charge));
                CombatSystem.techniqueHurt(target, user instanceof ServerPlayer pl ? level.damageSources().playerAttack(pl) : level.damageSources().mobAttack(user), Mth.lerp(charge, GUST_DAMAGE, STORM_DAMAGE) * (float) k);
            }
            double weight = e instanceof LivingEntity l && l.getBbHeight() > 4 ? 0.35 : 1;
            e.setDeltaMovement(e.getDeltaMovement().scale(0.3).add(aim.x * push * k * weight, (0.35 + 0.35 * charge) * k * weight + Math.max(0, aim.y) * push * k * weight, aim.z * push * k * weight));
            e.hurtMarked = true;
        }
        com.noirm.regent.FallingStar.meet(user, aim, reach, 8f + 34f * charge);
        int waves = 3 + Math.round(5 * charge);
        for (int i = 0; i < waves; i++) {
            Vec3 at = from.add(aim.scale(1.4 + i * 1.3));
            WindEarthVfx.crescent(level, at, aim, 1.6 + i * (0.5 + 0.5 * charge), aim.scale(0.5 + 0.5 * charge));
            if (i % 2 == 0) {
                WindEarthVfx.pressureRing(level, at, aim, 0.8 + i * 0.5, 0.25 + 0.2 * charge, 12);
            }
        }
        for (int i = 1; i <= Math.round(reach / 3); i++) {
            Vec3 at = user.position().add(aim.x * i * 3, 0, aim.z * i * 3);
            WindEarthVfx.dustSkirt(level, at, 1f + i * 0.4f, 6 + Math.round(8 * charge));
            Destruction.shatterFragile(level, BlockPos.containing(at.add(0, 1, 0)), 2);
        }
        level.playSound(null, user.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, 1f + charge, 0.8f - 0.25f * charge);
        level.playSound(null, user.blockPosition(), charge > 0.6f ? SoundEvents.TRIDENT_RIPTIDE_3 : SoundEvents.TRIDENT_RIPTIDE_1, SoundSource.PLAYERS, 0.8f, 0.7f);
        user.push(-aim.x * 0.25 * charge, 0, -aim.z * 0.25 * charge);
        user.hurtMarked = true;
    }

    /** In a fight: the heavy, charging and spinning cuts end in a gust the moment they land in the air. */
    @SubscribeEvent
    public static void fanInTheFight(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player && player.getMainHandItem().getItem() instanceof WarFanItem) {
            cut(player);
        }
    }

    /** Also for a ninja who carries one (called every tick). */
    public static void cut(LivingEntity user) {
        CombatState state = CombatStates.getIfPresent(user);
        if (state == null || state.phase() != CombatPhase.ACTIVE || state.moveId() == null) {
            return;
        }
        String move = state.moveId().getPath();
        long now = user.level().getGameTime();
        if ((move.equals("greatsword/cleave") || move.equals("greatsword/charge") || move.equals("greatsword/spin")) && now - SWUNG.getOrDefault(user, 0L) > 16) {
            SWUNG.put(user, now);
            blow(user, 0.12f);
        }
    }

    // ================================================================ what comes at it goes back

    /** Does {@code defender}'s raised war fan send this jutsu back? (then it rests for ten seconds) */
    public static boolean turnsJutsu(LivingEntity defender) {
        if (!holds(defender) || !guardsWithFan(defender)) {
            return false;
        }
        long now = defender.level().getGameTime();
        Long last = TURNED.get(defender);
        if (last != null && now - last < TURNS_EVERY) {
            return false;
        }
        TURNED.put(defender, now);
        if (defender instanceof ServerPlayer player) {
            player.displayClientMessage(Component.translatable("clan.noirm.fan.turned").withStyle(ChatFormatting.GOLD), true);
        }
        return true;
    }

    /** Jutsu that aren't thrown things (streams, waves, blasts from afar) come back as a cutting wind of the same strength. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void jutsuAgainstTheFan(LivingAttackEvent event) {
        LivingEntity defender = event.getEntity();
        if (returning || defender.level().isClientSide() || !(event.getSource().getEntity() instanceof LivingEntity caster) || caster == defender || !holds(defender) || !guardsWithFan(defender)) {
            return;
        }
        Vec3 to = caster.position().subtract(defender.position());
        boolean far = event.getSource().getDirectEntity() != caster || to.length() > 5;
        if (!far || event.getSource().getDirectEntity() instanceof Projectile || flat(to, defender).dot(Vec3.directionFromRotation(0, defender.getYRot())) < 0.1 || !turnsJutsu(defender)) {
            return;
        }
        event.setCanceled(true);
        ServerLevel level = (ServerLevel) defender.level();
        Vec3 aim = to.normalize();
        for (int i = 1; i < Math.min(12, to.length()); i++) {
            WindEarthVfx.crescent(level, defender.getEyePosition().add(aim.scale(i)), aim, 2, aim.scale(0.8));
        }
        returning = true;
        try {
            CombatSystem.techniqueHurt(caster, defender instanceof ServerPlayer p ? level.damageSources().playerAttack(p) : level.damageSources().mobAttack(defender), event.getAmount() * RETURNED);
        } finally {
            returning = false;
        }
        level.playSound(null, defender.blockPosition(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1.2f, 0.6f);
        Vfx.shockwave(level, defender.position(), new Vfx.Palette(0xFFFFFF, 0xE8D8C0, 0xB04030, 0xFFFFFF), 3f);
    }

    private static Vec3 flat(Vec3 v, LivingEntity from) {
        Vec3 out = new Vec3(v.x, 0, v.z);
        return out.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, from.getYRot()) : out.normalize();
    }
}
