package com.noirm.run;

import com.noirm.Noirm;
import com.noirm.run.RunSettings.Rule;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

/**
 * The world rules' effects (docs/WAVE_UNIQUE_RUNS.md). Scarce chakra: every pool ×{@link #SCARCE_CHAKRA}, regen
 * ×{@link #SCARCE_REGEN}, bodies stronger (melee ×{@link #SCARCE_MELEE}, health +{@link #SCARCE_HEALTH}); no hand seals
 * ({@link #blocksSeals}); free beasts, everyone-KG and long days are read where they apply ({@code HistoryRoll},
 * {@code WorldClans}, {@link RunEvents}).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RunRules {
    public static final float SCARCE_CHAKRA = 0.5f;
    public static final float SCARCE_REGEN = 0.5f;
    public static final float SCARCE_MELEE = 1.2f;
    /** Max health +20% (an attribute modifier, multiply total). */
    public static final float SCARCE_HEALTH = 0.2f;
    private static final UUID BODY_ID = UUID.fromString("5d1f7a2e-43b8-4c6e-9a11-0c3e7b9d2f41");
    private static final String BODY_NAME = "noirm_scarce_body";

    private RunRules() {}

    public static boolean has(Rule rule) {
        return RunSettings.current().has(rule);
    }

    /** Max chakra multiplier (players and NPCs). */
    public static float chakraScale() {
        return has(Rule.SCARCE_CHAKRA) ? SCARCE_CHAKRA : 1f;
    }

    /** Chakra regen multiplier. */
    public static float regenScale() {
        return has(Rule.SCARCE_CHAKRA) ? SCARCE_REGEN : 1f;
    }

    /** Born jinchūriki chance under these settings (0 while the beasts were never sealed). */
    public static float bornJinchurikiChance() {
        RunSettings s = RunSettings.current();
        return s.has(Rule.FREE_BEASTS) ? 0f : s.jinchuriki();
    }

    /** Owns the Sealless gift: weaves no hand seals at all. */
    public static boolean sealless(LivingEntity caster) {
        return com.noirm.traits.Perks.has(caster, com.noirm.traits.Perk.SEALLESS);
    }

    /** In a no-hand-seals world, a jutsu that needs seals can't be cast (unless the caster is Sealless). */
    public static boolean blocksSeals(LivingEntity caster, ResourceLocation id, com.noirm.jutsu.JutsuDefinition def) {
        return has(Rule.NO_SEALS) && com.noirm.jutsu.JutsuCaster.sealPhaseTicks(id, def) > 0 && !sealless(caster);
    }

    // ---------------------------------------------------------------- stronger bodies

    private static boolean ninja(Entity e) {
        return e instanceof Player || e instanceof com.noirm.entity.SparringNinja;
    }

    @SubscribeEvent
    public static void hurt(LivingHurtEvent event) {
        if (!has(Rule.SCARCE_CHAKRA)) {
            return;
        }
        DamageSource source = event.getSource();
        Entity attacker = source.getEntity();
        if (attacker != null && attacker == source.getDirectEntity() && ninja(attacker)
                && (source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK))) {
            event.setAmount(event.getAmount() * SCARCE_MELEE);
        }
    }

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !event.player.level().isClientSide && event.player.tickCount % 40 == 13) {
            body(event.player);
        }
    }

    @SubscribeEvent
    public static void join(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide && event.getEntity() instanceof com.noirm.entity.SparringNinja ninja) {
            body(ninja);
        }
    }

    /** Adds or removes the stronger-body health bonus to match the rule, keeping the health fraction. */
    public static void body(LivingEntity entity) {
        AttributeInstance health = entity.getAttribute(Attributes.MAX_HEALTH);
        if (health == null) {
            return;
        }
        boolean want = has(Rule.SCARCE_CHAKRA);
        boolean have = health.getModifier(BODY_ID) != null;
        if (want == have) {
            return;
        }
        float fraction = entity.getMaxHealth() <= 0f ? 1f : entity.getHealth() / entity.getMaxHealth();
        if (want) {
            health.addPermanentModifier(new AttributeModifier(BODY_ID, BODY_NAME, SCARCE_HEALTH, AttributeModifier.Operation.MULTIPLY_TOTAL));
        } else {
            health.removeModifier(BODY_ID);
        }
        if (entity.isAlive()) {
            entity.setHealth(Math.max(1f, Math.min(entity.getMaxHealth(), fraction * entity.getMaxHealth())));
        }
    }
}
