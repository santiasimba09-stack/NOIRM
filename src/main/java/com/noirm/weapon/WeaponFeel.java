package com.noirm.weapon;

import com.noirm.Noirm;
import com.noirm.combat.CombatData;
import com.noirm.combat.CombatMove;
import com.noirm.data.BodyMaps;
import com.noirm.sound.NoirmSounds;
import com.noirm.training.Skills;
import com.noirm.vfx.Vfx;
import com.noirm.weapon.Moveset.Heft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;

/**
 * What makes a weapon feel like that weapon (docs/WAVE_WARDROBE.md, part 3): how long it takes to get moving and who can
 * hurry it, how hard it lands, what it sounds like, and the cut thrown straight out of the sheath.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class WeaponFeel {
    private WeaponFeel() {}

    /** Wind-up of a heavy weapon in untrained hands, and in a master's; and the same for everything lighter. */
    public static final float GREAT_RAW = 1.25f, GREAT_MASTER = 0.80f, RAW = 1.10f, MASTER = 0.85f;
    /** The skill (mixed from four, {@link #trained}) that counts as a master's. */
    public static final float MASTER_AT = 120f;
    /** Attack within this many ticks of drawing and the draw itself is the cut. */
    public static final int DRAW_CUT_TICKS = 12;
    /** A great weapon holds the world this many ticks longer when it lands, and throws the target this much farther. */
    public static final int GREAT_HITSTOP = 2;
    public static final float GREAT_KNOCKBACK = 1.3f, GREAT_SHAKE = 1.5f;
    /** Kenjutsu from which a swordsman fights with the empty sheath too (back + light: {@link #SHEATH_BASH}). */
    public static final float SHEATH_KENJUTSU = 60f;
    /** What the second weapon adds to a blow: this share of its own bonus. */
    public static final float SECOND_BLADE = 0.35f;

    /**
     * Steel goes through skin (the owner: four to six clean hits with a good sword beat a ninja of your level): an unguarded blow with a
     * katana takes about this share of an equal's health, a heavier one more, a kunai half. {@link #EDGE_KATANA} is a katana's own numbers. Counted up to {@link #EDGE_HEALTH} health,
     * so giants and legends still stand longer. Armour and guards take their part off it afterwards.
     */
    public static final float EDGE = 0.21f, EDGE_KATANA = 7f, EDGE_HEALTH = 800f, EDGE_LEGEND = 0.55f;

    private static final ResourceLocation SHEATH_BASH = Noirm.id("sheath/bash");
    private static final Map<LivingEntity, Long> DRAWN = BodyMaps.weak();

    @SubscribeEvent
    public static void drawn(LivingEquipmentChangeEvent event) {
        if (event.getSlot() == EquipmentSlot.MAINHAND && !event.getTo().is(event.getFrom().getItem()) && WeaponMoves.movesetFor(event.getTo()) != null) {
            DRAWN.put(event.getEntity(), event.getEntity().level().getGameTime());
        }
    }

    /** True while the weapon has only just left its sheath. */
    public static boolean fresh(LivingEntity entity) {
        Long at = DRAWN.get(entity);
        return at != null && entity.level().getGameTime() - at <= DRAW_CUT_TICKS;
    }

    public static Heft heft(LivingEntity entity) {
        Moveset moveset = WeaponMoves.movesetOf(entity);
        return moveset == null ? null : moveset.heft();
    }

    public static boolean great(LivingEntity entity) {
        return heft(entity) == Heft.GREAT;
    }

    /**
     * The move a weapon throws instead of {@code id}: the drawing cut when the blade has only just been drawn, or the
     * sheath's own string for a swordsman good enough.
     */
    public static ResourceLocation instead(LivingEntity entity, ResourceLocation id, boolean fromString, boolean backLight) {
        Moveset moveset = WeaponMoves.movesetOf(entity);
        if (moveset == null || fromString || id == null || !id.getNamespace().equals(Noirm.MOD_ID) || !id.getPath().startsWith(moveset.key() + "/")) {
            return id;
        }
        if (fresh(entity)) {
            ResourceLocation draw = Noirm.id(moveset.key() + "/draw");
            if (CombatData.move(draw) != null) {
                DRAWN.remove(entity);
                return draw;
            }
        }
        boolean blade = moveset == Moveset.KATANA || moveset == Moveset.SWORD;
        if (backLight && blade && entity.getOffhandItem().isEmpty() && Skills.of(entity, Skills.Skill.KENJUTSU) >= SHEATH_KENJUTSU) {
            return SHEATH_BASH;
        }
        return id;
    }

    /** How at home someone is with a heavy weapon: kenjutsu above all, then strength, speed and taijutsu. */
    public static float trained(LivingEntity entity) {
        return 0.4f * Skills.of(entity, Skills.Skill.KENJUTSU) + 0.3f * Skills.of(entity, Skills.Skill.STRENGTH)
                + 0.15f * Skills.speed(entity) + 0.15f * Skills.taijutsu(entity);
    }

    /** × the wind-up of every blow with the weapon in hand (1 with bare hands). */
    public static float windup(LivingEntity entity) {
        Heft heft = heft(entity);
        if (heft == null) {
            return 1f;
        }
        float k = Mth.clamp((trained(entity) - 10f) / (MASTER_AT - 10f), 0f, 1f);
        return heft == Heft.GREAT ? Mth.lerp(k, GREAT_RAW, GREAT_MASTER) : heft == Heft.LIGHT ? Mth.lerp(k, 1f, MASTER) : Mth.lerp(k, RAW, MASTER);
    }

    /** What a fist in chakra gloves bites, of a katana's edge, and the share of all chakra each blow takes. */
    private static final float EDGE_GLOVES = 0.5f, GLOVES_COST = 0.004f;

    /** The least a clean blow of {@code moveDamage} with the weapon in hand does to another ninja, before what their body shrugs off. */
    public static float edge(LivingEntity attacker, LivingEntity target, float moveDamage) {
        Moveset moveset = WeaponMoves.movesetOf(attacker);
        if (!(target instanceof Player) && !(target instanceof com.noirm.entity.SparringNinja)) {
            return 0f;
        }
        if (moveset == null) {
            float fist = com.noirm.workout.Posts.fist(attacker); // hands hardened on wood and stone
            return Math.max(gloves(attacker) ? least(attacker, target, moveDamage, Math.max(EDGE_GLOVES, fist + 0.1f)) : 0f, fist > 0f ? least(attacker, target, moveDamage, fist) : 0f);
        }
        var attack = attacker.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        float bonus = attack == null ? 0f : (float) Math.max(0, attack.getValue() - attack.getBaseValue());
        if (bonus <= 0.5f) {
            return 0f;
        }
        return least(attacker, target, moveDamage, (float) Math.pow(Mth.clamp(bonus / EDGE_KATANA, 0.2f, 2f), 0.35) * (moveset.cuts() ? 1f : 0.75f));
    }

    /** Bare hands in chakra gloves, with chakra to spare: a little of it goes into every blow. */
    private static boolean gloves(LivingEntity attacker) {
        if (!attacker.getMainHandItem().isEmpty() || !(attacker instanceof Player player)) {
            return false;
        }
        var wear = com.noirm.wear.Wearables.of(player);
        if (wear == null || !wear.get(com.noirm.wear.WearSlot.HANDS).is(com.noirm.wear.WearItems.get("chakra_gloves"))) {
            return false;
        }
        return com.noirm.player.ShinobiCapability.get(player).map(d -> d.getChakra() > d.getMaxChakra() * 0.05f && d.tryConsumeChakra(d.getMaxChakra() * GLOVES_COST)).orElse(false);
    }

    private static float least(LivingEntity attacker, LivingEntity target, float moveDamage, float sharp) {
        float weight = (float) Math.pow(Mth.clamp(moveDamage / EDGE_KATANA, 0.2f, 2.2f), 0.6);
        float level = Mth.clamp((com.noirm.combat.Perception.fighting(attacker) + 10f) / (com.noirm.combat.Perception.basePower(target) + 10f), 0.25f, 1.6f);
        float legend = com.noirm.bounty.Legendary.isLegendary(target) ? EDGE_LEGEND : 1f;
        float wanted = EDGE * sharp * weight * level * legend * Math.min(EDGE_HEALTH, target.getMaxHealth());
        float shrugged = com.noirm.combat.ChakraReinforcement.combined(com.noirm.training.Durability.negation(com.noirm.training.Durability.of(target)),
                com.noirm.combat.ChakraReinforcement.reduction(com.noirm.combat.ChakraReinforcement.chakraStat(target)));
        float enchanted = net.minecraft.world.item.enchantment.EnchantmentHelper.getDamageBonus(attacker.getMainHandItem(), target.getMobType());
        return wanted * com.noirm.combat.Perception.durability(target) / Math.max(0.2f, 1f - shrugged) + enchanted; // Sharpness still counts
    }

    // ---------------------------------------------------------------- sound and dust

    /** The weapon through the air. Returns false with bare hands (the fist's own sound plays). */
    public static boolean swing(LivingEntity entity, CombatMove move) {
        Heft heft = heft(entity);
        if (heft == null) {
            return false;
        }
        boolean heavy = move.hit().isHeavy();
        switch (heft) {
            case LIGHT -> sound(entity, NoirmSounds.WEAPON_SWING_BLADE.get(), 0.5f, heavy ? 1.25f : 1.45f);
            case BLADE -> sound(entity, NoirmSounds.WEAPON_SWING_BLADE.get(), 0.75f, heavy ? 0.85f : 1.05f);
            case GREAT -> sound(entity, NoirmSounds.WEAPON_SWING_BIG.get(), 1.1f, heavy ? 0.8f : 1f);
            case POLE -> sound(entity, NoirmSounds.WEAPON_SWING_POLE.get(), 0.8f, heavy ? 0.85f : 1f);
            case CHAIN -> sound(entity, NoirmSounds.WEAPON_SWING_CHAIN.get(), 0.8f, heavy ? 0.85f : 1.05f);
            case FAN -> sound(entity, WeaponMoves.movesetOf(entity) == Moveset.GREATFAN ? NoirmSounds.WEAPON_FAN_GUST.get() : NoirmSounds.WEAPON_SWING_BLADE.get(),
                    0.8f, heavy ? 0.85f : 1.1f);
            case BLUNT -> sound(entity, NoirmSounds.WEAPON_SWING_POLE.get(), 0.6f, heavy ? 1.1f : 1.4f);
        }
        return true;
    }

    /** The end of a great blow: it goes into the ground where it was going, and everybody near feels it. */
    public static void followThrough(LivingEntity entity, CombatMove move) {
        if (!(entity.level() instanceof ServerLevel level) || move.hit().ender() != CombatMove.Hit.Ender.KNOCKDOWN && !move.hit().knockdown()
                || !entity.onGround()) {
            return;
        }
        Heft heft = heft(entity);
        if (heft != Heft.GREAT && heft != Heft.CHAIN && WeaponMoves.movesetOf(entity) != Moveset.GREATFAN) {
            return;
        }
        Vec3 at = entity.position().add(Vec3.directionFromRotation(0, entity.getYHeadRot()).scale(Math.min(3.2, move.hit().range() * 0.75)));
        BlockPos below = BlockPos.containing(at.x, entity.getY() - 0.2, at.z);
        BlockState ground = level.getBlockState(below);
        if (ground.isAir() || ground.getRenderShape() == RenderShape.INVISIBLE) {
            return;
        }
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), at.x, entity.getY() + 0.1, at.z, 34, 0.45, 0.08, 0.45, 0.22);
        Vfx.burst(level, Vfx.smoke(0xB8AE9C, 0.8f, 18), new Vec3(at.x, entity.getY() + 0.15, at.z), 9, 0.4, 0.06);
        level.playSound(null, at.x, entity.getY(), at.z, NoirmSounds.WEAPON_HIT_BIG.get(), entity.getSoundSource(), 0.8f, 0.75f);
        Vfx.quake(level, at, heft == Heft.GREAT ? 0.55f : 0.35f, 9);
    }

    /** What the blow sounds and looks like on whoever it hits. Returns false with bare hands. */
    public static boolean landed(LivingEntity attacker, LivingEntity target, CombatMove move, Vec3 chest) {
        Moveset moveset = WeaponMoves.movesetOf(attacker);
        if (moveset == null) {
            return false;
        }
        boolean heavy = move.hit().isHeavy() || move.hit().ender() != CombatMove.Hit.Ender.NONE;
        boolean stab = move.hit().arc() <= 60 && moveset.cuts();
        Heft heft = moveset.heft();
        if (heft == Heft.GREAT) {
            sound(target, NoirmSounds.WEAPON_HIT_BIG.get(), 1.1f, heavy ? 0.85f : 1f);
        }
        if (moveset.cuts()) {
            sound(target, stab ? NoirmSounds.WEAPON_STAB.get() : heavy ? NoirmSounds.WEAPON_CUT_DEEP.get() : NoirmSounds.WEAPON_CUT.get(), 1f,
                    heft == Heft.GREAT ? 0.8f : heft == Heft.LIGHT ? 1.2f : 1f);
            cutMark(attacker, target, chest, stab, heavy);
        } else if (heft != Heft.GREAT) {
            sound(target, NoirmSounds.WEAPON_HIT_WOOD.get(), 1f, heavy ? 0.8f : 1f);
        }
        if (heavy && !stab) {
            Vfx.burst(target.level(), Vfx.smoke(0xC8C0B0, 0.45f, 9), chest, 4, 0.2, 0.05);
        }
        return true;
    }

    /** One thin line across the body where the edge went through, gone in a blink. */
    private static void cutMark(LivingEntity attacker, LivingEntity target, Vec3 chest, boolean stab, boolean heavy) {
        Vec3 ahead = target.position().subtract(attacker.position()).multiply(1, 0, 1).normalize();
        Vec3 side = new Vec3(-ahead.z, 0, ahead.x);
        double size = target.getBbWidth() * (heavy ? 1.1 : 0.8);
        double tilt = (attacker.getRandom().nextDouble() - 0.5) * 1.1;
        Vec3 at = chest.subtract(ahead.scale(target.getBbWidth() * 0.45));
        int n = stab ? 1 : heavy ? 7 : 5;
        for (int i = 0; i < n; i++) {
            double k = n == 1 ? 0 : i / (n - 1.0) * 2 - 1;
            Vec3 p = at.add(side.scale(k * size)).add(0, k * size * tilt, 0);
            Vfx.one(target.level(), Vfx.spark(0xFFF6EC, (heavy ? 0.17f : 0.12f) * (float) (1.1 - Math.abs(k) * 0.6), 4), p, side.scale(0.05));
        }
    }

    /** Steel on steel: a shower of sparks where they meet. */
    public static void sparks(LivingEntity a, LivingEntity b, boolean strong) {
        if (!(a.level() instanceof ServerLevel level) || !metal(a) || !metal(b)) {
            return;
        }
        Vec3 mid = a.position().add(b.position()).scale(0.5).add(0, b.getBbHeight() * 0.7, 0);
        for (int i = 0; i < (strong ? 14 : 7); i++) {
            Vec3 way = new Vec3(a.getRandom().nextGaussian(), a.getRandom().nextGaussian() + 0.4, a.getRandom().nextGaussian()).scale(strong ? 0.16 : 0.11);
            Vfx.one(level, Vfx.spark(i % 3 == 0 ? 0xFFFFFF : 0xFFC868, 0.09f, 7 + a.getRandom().nextInt(5)), mid, way);
        }
        level.playSound(null, mid.x, mid.y, mid.z, NoirmSounds.WEAPON_IMPACT.get(), a.getSoundSource(), strong ? 1f : 0.7f, 0.9f + a.getRandom().nextFloat() * 0.25f);
    }

    /** True with iron in hand. */
    private static boolean metal(LivingEntity entity) {
        Moveset moveset = WeaponMoves.movesetOf(entity);
        return moveset != null && moveset != Moveset.STAFF;
    }

    private static void sound(LivingEntity entity, SoundEvent sound, float volume, float pitch) {
        entity.level().playSound(null, entity.getX(), entity.getY(), entity.getZ(), sound,
                entity instanceof Player ? net.minecraft.sounds.SoundSource.PLAYERS : net.minecraft.sounds.SoundSource.HOSTILE, volume,
                pitch * (1f + (entity.getRandom().nextFloat() - 0.5f) * 0.08f));
    }
}
