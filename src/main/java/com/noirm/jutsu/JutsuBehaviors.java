package com.noirm.jutsu;

import com.noirm.clan.Nature;
import com.noirm.combat.CombatSystem;
import com.noirm.combat.Perception;
import com.noirm.registry.NoirmBlocks;
import com.noirm.registry.NoirmEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * The building blocks jutsu are made of. A jutsu JSON names one with {@code "behavior"} and tunes
 * it with {@code "params"}; new jutsu are mostly new JSON.
 */
public final class JutsuBehaviors {
    private static final Map<String, JutsuBehavior> BEHAVIORS = Map.ofEntries(
            Map.entry("projectile", JutsuBehaviors::projectile),
            Map.entry("beast", BeastTechniques::beast),
            Map.entry("burst", JutsuBehaviors::burst),
            Map.entry("wall", JutsuBehaviors::wall),
            Map.entry("dash_strike", JutsuBehaviors::dashStrike),
            Map.entry("ninken_pack", com.noirm.master.NinkenPack::cast),
            Map.entry("lightning_clone", com.noirm.master.NinkenPack::lightningClone),
            // Jiraiya and the summons (docs/WAVE_JIRAIYA.md)
            Map.entry("summoning", com.noirm.summon.Summons::cast),
            Map.entry("reverse_summoning", com.noirm.summon.Summons::reverseCast),
            Map.entry("oil_bullet", com.noirm.jiraiya.JiraiyaTechniques::oilBullet),
            Map.entry("oil_flame_bullet", com.noirm.jiraiya.JiraiyaTechniques::oilFlameBullet),
            Map.entry("lions_mane", com.noirm.jiraiya.JiraiyaTechniques::lionsMane),
            Map.entry("toad_mouth", com.noirm.jiraiya.JiraiyaTechniques::toadMouth),
            Map.entry("swamp", com.noirm.jiraiya.JiraiyaTechniques::swamp),
            Map.entry("barrier_dome", com.noirm.jiraiya.JiraiyaTechniques::barrier),
            Map.entry("five_seal", com.noirm.jiraiya.JiraiyaTechniques::fiveSeal),
            Map.entry("five_unseal", com.noirm.jiraiya.JiraiyaTechniques::fiveUnseal),
            Map.entry("frog_kata", com.noirm.jiraiya.FrogKata::toggle),
            Map.entry("toad_sage_mode", com.noirm.jiraiya.ToadSage::cast),
            // Orochimaru (docs/WAVE_OROCHIMARU.md)
            Map.entry("snake_hands", com.noirm.orochimaru.SnakeArts::snakeHands),
            Map.entry("striking_snakes", com.noirm.orochimaru.SnakeArts::strikingSnakes),
            Map.entry("shed_skin", com.noirm.orochimaru.SnakeArts::shedSkin),
            Map.entry("kusanagi", com.noirm.orochimaru.SnakeArts::kusanagi),
            Map.entry("five_prong", com.noirm.orochimaru.SnakeArts::fiveProng),
            Map.entry("eight_branches", com.noirm.orochimaru.SnakeArts::eightBranches),
            Map.entry("curse_mark", com.noirm.orochimaru.CurseMark::castLevel1),
            Map.entry("curse_mark_2", com.noirm.orochimaru.CurseMark::castLevel2),
            Map.entry("evil_sealing", com.noirm.orochimaru.CurseMark::castSeal),
            Map.entry("edo_tensei", com.noirm.orochimaru.EdoTensei::cast),
            Map.entry("substitution", JutsuBehaviors::substitution),
            Map.entry("flicker", BodyFlicker::cast),
            Map.entry("hiraishin", com.noirm.hiraishin.HiraishinJump::cast),
            Map.entry("formula_mark", com.noirm.hiraishin.HiraishinMarking::cast),
            Map.entry("genjutsu", JutsuBehaviors::genjutsu),
            Map.entry("stream", new Stream()),
            Map.entry("rotation", HyugaTechniques::rotation),
            Map.entry("palms", HyugaTechniques::palms),
            Map.entry("air_palm", HyugaTechniques::airPalm),
            Map.entry("clone_swap", CanonTechniques::cloneSwap),
            Map.entry("lion_fists", HyugaTechniques::lionFists),
            Map.entry("protective_palms", HyugaTechniques::protectivePalms),
            Map.entry("gentle_gates", GentleGates::cast),
            Map.entry("high_sun", com.noirm.dojutsu.SunsEye::cast),
            Map.entry("caged_bird", com.noirm.clanlife.CagedSeal::cast),
            Map.entry("bind", ElementalBehaviors::bind),
            Map.entry("chains", SealArts::chains),
            Map.entry("chain_lances", SealArts::chainLances),
            Map.entry("chain_cage", SealArts::chainCage),
            Map.entry("great_barrier", SealArts::barrier),
            Map.entry("truth_orbs", TruthOrbs::cast),
            Map.entry("pillar", ElementalBehaviors::pillar),
            Map.entry("cloud", ElementalBehaviors::cloud),
            Map.entry("rain", ElementalBehaviors::rain),
            Map.entry("beam", ElementalBehaviors::beam),
            Map.entry("buff", ElementalBehaviors::buff),
            Map.entry("mode", ModeSystem::toggle),
            Map.entry("cover", Cover::cast),
            Map.entry("dome", CanonTechniques::dome),
            Map.entry("heal", CanonTechniques.HEAL),
            Map.entry("rasengan", CanonTechniques::rasengan),
            Map.entry("shadow_bind", CanonTechniques.SHADOW_BIND),
            Map.entry("shadow_clone", CanonTechniques::shadowClone),
            Map.entry("strike", GreatTechniques::strike),
            Map.entry("wave", GreatTechniques::wave),
            Map.entry("nova", GreatTechniques::nova),
            Map.entry("ash_cloud", FireLightningTechniques::ashCloud),
            Map.entry("chain", FireLightningTechniques::chain),
            // The chakra wave, share A: Ice, Lava, Boil, Storm, Explosion (KekkeiTechniquesA*)
            Map.entry("frost_field", KekkeiTechniquesA::frostField),
            Map.entry("ice_mirrors", KekkeiTechniquesA::iceMirrors),
            Map.entry("quicklime", KekkeiTechniquesALavaBoil::quicklime),
            Map.entry("volcano", KekkeiTechniquesALavaBoil::volcano),
            Map.entry("acid_breath", KekkeiTechniquesALavaBoil::acidBreath),
            Map.entry("geyser", KekkeiTechniquesALavaBoil::geyser),
            Map.entry("steam_charge", KekkeiTechniquesALavaBoil::steamCharge),
            Map.entry("pressure_dome", KekkeiTechniquesALavaBoil::pressureDome),
            Map.entry("storm_cloud", KekkeiTechniquesAStormBlast::stormCloud),
            Map.entry("laser", KekkeiTechniquesAStormBlast::laser),
            Map.entry("storm_tide", KekkeiTechniquesAStormBlast::stormTide),
            Map.entry("bending_laser", KekkeiTechniquesAStormBlast::bendingLaser),
            Map.entry("blast_fist", KekkeiTechniquesAStormBlast::blastFist),
            Map.entry("clay_bomb", KekkeiTechniquesAStormBlast::clayBomb),
            Map.entry("mega_blast", KekkeiTechniquesAStormBlast::megaBlast),
            // Wood Release (WoodTechniques)
            Map.entry("wood_roots", WoodArts::snare),
            Map.entry("wood_clone", WoodTechniques::clones),
            Map.entry("wood_dome", WoodArts::house),
            Map.entry("wood_dragon", WoodTechniques::dragon),
            Map.entry("deep_forest", WoodArts::forest),
            Map.entry("wood_colossus", WoodTechniques::colossus),
            // Water Release's own S-rank (WaterTechniques): the Leviathan Maelstrom
            Map.entry("maelstrom", WaterTechniques::maelstrom),
            // The Mangekyō Sharingan (dojutsu/MangekyoAbilities, dojutsu/Susanoo)
            Map.entry("amaterasu", com.noirm.dojutsu.MangekyoAbilities::amaterasu),
            Map.entry("tsukuyomi", com.noirm.dojutsu.MangekyoAbilities::tsukuyomi),
            Map.entry("kamui", com.noirm.dojutsu.kamui.Kamui::leftEye),
            Map.entry("kamui_phase", com.noirm.dojutsu.kamui.Kamui::phase),
            Map.entry("kamui_warp", com.noirm.dojutsu.kamui.Kamui::warp),
            Map.entry("kamui_release", com.noirm.dojutsu.kamui.Kamui::release),
            Map.entry("kotoamatsukami", com.noirm.dojutsu.MangekyoAbilities::kotoamatsukami),
            Map.entry("izanagi", com.noirm.dojutsu.Izanagi::cast),
            Map.entry("izanami", com.noirm.dojutsu.Izanami::cast),
            Map.entry("susanoo", com.noirm.dojutsu.Susanoo::cast),
            Map.entry("telekinesis", com.noirm.dojutsu.MangekyoArts::telekinesis),
            Map.entry("ohirume", com.noirm.dojutsu.MangekyoArts::ohirume),
            Map.entry("yatagarasu", com.noirm.dojutsu.MangekyoArts::yatagarasu),
            Map.entry("tokoyo", com.noirm.dojutsu.MangekyoArts::tokoyo),
            Map.entry("yasakani", com.noirm.dojutsu.MangekyoArts::yasakani),
            // Senjutsu (senjutsu/SageMode): the Stone Hermit's lessons
            Map.entry("sage_mode", com.noirm.senjutsu.SageMode::cast),
            Map.entry("nature_gathering", com.noirm.senjutsu.SageMode.GATHERING),
            Map.entry("nature_purge", com.noirm.senjutsu.SageMode::purge),
            Map.entry("lotus", TaijutsuTechniques::lotus),
            // Medical ninjutsu (medical/ChakraScalpel): the medical ninja's lessons
            Map.entry("scalpel", com.noirm.medical.ChakraScalpel::cast),
            // Yin, Yang, Yin-Yang (SpiritTechniques) and medical ninjutsu (MedicalTechniques): chakra wave
            Map.entry("genjutsu_release", SpiritTechniques::release),
            Map.entry("mirage", SpiritTechniques::mirage),
            Map.entry("tree_bind", SpiritTechniques::treeBind),
            Map.entry("shadow_neck_bind", SpiritTechniques.NECK_BIND),
            Map.entry("shadow_stitch", SpiritTechniques::stitch),
            Map.entry("regen_burst", SpiritTechniques::regenBurst),
            Map.entry("giant_fist", SpiritTechniques::giantFist),
            Map.entry("life_conversion", SpiritTechniques::lifeConversion),
            Map.entry("reincarnation", SpiritTechniques::reincarnation),
            Map.entry("renewal", SpiritTechniques::renewal),
            Map.entry("attraction", SpiritTechniques::attraction),
            Map.entry("repulsion", SpiritTechniques::repulsion),
            Map.entry("hawks", SpiritTechniques::hawks),
            Map.entry("equilibrium", SpiritTechniques::equilibrium),
            Map.entry("medic_palm", MedicalTechniques.MEDIC_PALM),
            Map.entry("scalpel_strike", MedicalTechniques::scalpelStrike),
            Map.entry("poison_mist", MedicalTechniques::poisonMist),
            Map.entry("extraction", MedicalTechniques::extraction),
            Map.entry("healing_field", MedicalTechniques::healingField),
            Map.entry("derangement", MedicalTechniques::derangement),
            Map.entry("hundred_healings", MedicalTechniques::hundredHealings),
                        Map.entry("flurry", TaijutsuTechniques::flurry),
            // Chakra wave: Scorch, Dust, Magnet (KekkeiTechniquesB) and Wind, Earth (BasicNatureTechniques)
            Map.entry("heat_orbs", KekkeiTechniquesB::heatOrbs),
            Map.entry("steam_mummify", KekkeiTechniquesB::steamMummify),
            Map.entry("ward_shell", KekkeiTechniquesB::wardShell),
            Map.entry("detach_cube", KekkeiTechniquesB::detachCube),
            Map.entry("detach_cone", KekkeiTechniquesB::detachCone),
            Map.entry("magnet_pull", KekkeiTechniquesB::magnetPull),
            Map.entry("sand_arm", KekkeiTechniquesB::sandArm),
            Map.entry("needle_rain", KekkeiTechniquesB::needleRain),
            Map.entry("sand_tide", KekkeiTechniquesB::sandTide),
            Map.entry("wind_crescent", BasicNatureTechniques::windCrescent),
            Map.entry("tornado", BasicNatureTechniques::tornado),
            Map.entry("headhunter", BasicNatureTechniques::headhunter),
            Map.entry("rock_hounds", BasicNatureTechniques::rockHounds),
            Map.entry("rampart", BasicNatureTechniques::rampart),
            Map.entry("weight_rock", BasicNatureTechniques::weightRock),
            Map.entry("falling_mountain", BasicNatureTechniques::fallingMountain),
            // The Inuzuka and their ninja hounds (hound/HoundTechniques, docs/INUZUKA.md)
            Map.entry("fang_over_fang", com.noirm.hound.HoundTechniques::fangOverFang),
            Map.entry("dynamic_marking", com.noirm.hound.HoundTechniques::dynamicMarking),
            Map.entry("man_beast_clone", com.noirm.hound.HoundTechniques::manBeastClone),
            Map.entry("two_headed_wolf", com.noirm.hound.HoundTechniques::twoHeadedWolf));

    private JutsuBehaviors() {}

    /** The Aburame's insect techniques (aburame.AburameBehaviors). */
    private static final Map<String, JutsuBehavior> ABURAME = com.noirm.aburame.AburameBehaviors.all();

    /** The five natures' own ways (the chakra wave): FireArts, LightningArts, WaterArts, WindArts, EarthArts. */
    private static final Map<String, JutsuBehavior> ARTS = Map.ofEntries(
            Map.entry("phoenix", FireArts::phoenix),
            Map.entry("net", FireArts::net),
            Map.entry("running_fire", FireArts::running),
            Map.entry("encampment", FireArts::encampment),
            Map.entry("spiral", FireArts::spiral),
            Map.entry("rolling_blast", FireArts::rolling),
            Map.entry("water_prison", WaterArts::prison),
            Map.entry("water_whip", WaterArts::whip),
            Map.entry("water_clone", WaterArts::clones),
            Map.entry("hidden_mist", WaterArts::mist),
            Map.entry("wave_ride", WaterArts::ride),
            Map.entry("pressure", WindArts::pressure),
            Map.entry("dust_cloud", WindArts::dust),
            Map.entry("air_drill", WindArts::drill),
            Map.entry("sickle_weasel", WindArts::weasel),
            Map.entry("rasenshuriken", WindArts::rasenshuriken),
            Map.entry("murder", LightningArts::murder),
            Map.entry("four_pillars", LightningArts::pillars),
            Map.entry("lightning_beast", LightningArts::beast),
            Map.entry("kirin", LightningArts::kirin),
            Map.entry("false_darkness", LightningArts::darkness),
            Map.entry("earth_fist", EarthArts::fist),
            Map.entry("mud_swamp", EarthArts::swamp),
            Map.entry("prison_dome", EarthArts::dome),
            Map.entry("opening_earth", EarthArts::open),
            Map.entry("sandwich", EarthArts::sandwich),
            Map.entry("light_rock", LightRock::cast),
            // Wood
            Map.entry("wood_binding", WoodArts::binding),
            Map.entry("wood_spears", WoodArts::spears),
            Map.entry("great_forest", WoodArts::arm),
            Map.entry("wooden_hands", WoodArts::hands),
            Map.entry("pillar_prison", WoodArts::prison),
            Map.entry("flowering_trees", WoodArts::flowers),
            // Ice, lava, storm, explosion, scorch, dust, iron sand
            Map.entry("ice_lance", KekkeiArts::iceLance),
            Map.entry("ice_prison", KekkeiArts::icePrison),
            Map.entry("ice_wall", KekkeiArts::iceWall),
            Map.entry("ice_whale", KekkeiArts::whale),
            Map.entry("magma_wall", KekkeiArts::magmaWall),
            Map.entry("molten_fists", KekkeiArts::moltenFists),
            Map.entry("laser_circus", KekkeiTechniquesAStormBlast::laserCircus),
            Map.entry("storm_hounds", KekkeiArts::stormHounds),
            Map.entry("landmine", KekkeiArts::landmine),
            Map.entry("clay_spiders", KekkeiArts::spiders),
            Map.entry("great_sun", KekkeiArts::greatSun),
            Map.entry("dust_cube", KekkeiArts::dustCube),
            Map.entry("dust_ray", KekkeiArts::dustRay),
            Map.entry("dust_grains", KekkeiArts::dustGrains),
            Map.entry("sand_bind", KekkeiArts::sandBind),
            Map.entry("iron_gathering", KekkeiArts::gathering));

    public static JutsuBehavior get(String name) {
        JutsuBehavior b = BEHAVIORS.get(name);
        return b != null ? b : ARTS.getOrDefault(name, ABURAME.get(name));
    }

    public static boolean exists(String name) {
        return BEHAVIORS.containsKey(name) || ARTS.containsKey(name) || ABURAME.containsKey(name);
    }

    // ------------------------------------------------------------ projectile: fireball, water bullet…

    /** {@code radius} = blast radius (0 = single target), {@code speed} = blocks per tick. */
    private static void projectile(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        JutsuProjectile projectile = NoirmEntities.JUTSU_PROJECTILE.get().create(ctx.level());
        if (projectile == null) {
            return;
        }
        float charge = ctx.charge();
        // More chakra and mastery: a bigger ball and a bigger blast (√power, so it grows without exploding).
        float grow = (float) Math.sqrt(Math.max(0.3f, ctx.power()));
        float blast = p.radius() * (0.6f + 0.4f * charge) * grow;
        float size = (0.35f + 0.3f * blast) * ("fireball".equals(p.look()) ? 2.1f : p.radius() >= 3f ? 1.4f : switch (nature(ctx) == null ? Nature.YIN : nature(ctx)) {
            case WATER -> "needle".equals(p.look()) ? 1.5f : 2.3f;
            case WIND -> "needle".equals(p.look()) ? 2f : 1.8f;
            case LIGHTNING -> "needle".equals(p.look()) ? 1.5f : 1.7f;
            case LAVA, SCORCH -> 1.8f;
            case BOIL, ICE, MAGNET -> 1.3f;
            default -> 1f;
        });
        float damage = (p.damage() + p.chargeDamage() * charge) * ctx.power();
        int count = Math.max(1, p.count());
        for (int i = 0; i < count; i++) {
            JutsuProjectile shot = i == 0 ? projectile : NoirmEntities.JUTSU_PROJECTILE.get().create(ctx.level());
            if (shot == null) {
                continue;
            }
            // Several shots fan out across `spread` degrees.
            float offset = count == 1 ? 0f : p.spread() * (i / (float) (count - 1) - 0.5f);
            Vec3 look = ctx.look().yRot(-offset * Mth.DEG_TO_RAD);
            if (count > 2 && "bullet".equals(p.look())) {
                // Phoenix Flower: a scatter of bullets, not a flat fan.
                look = look.add(0, (caster.getRandom().nextFloat() - 0.5f) * 0.3f, 0).normalize();
            }
            Vec3 start = caster.getEyePosition().add(look.scale(0.9)).add(0, -0.25, 0);
            shot.setOwner(caster);
            shot.moveTo(start.x, start.y, start.z, caster.getYRot(), caster.getXRot());
            shot.configure(nature(ctx), size, damage, p.knockback(), p.posture() * ctx.power(), blast, p.fireSeconds());
            shot.setOnHitEffect(p.effect(), p.effectTicks());
            JutsuProjectile.Look style = JutsuProjectile.Look.of(p.look());
            shot.setLook(style);
            if (style == JutsuProjectile.Look.OIL) {
                shot.setLingering(Math.max(1.5f, blast * 0.8f), p.duration(), p.damage() * 0.4f * ctx.power());
            }
            if (p.homing() > 0) {
                shot.setHoming(p.homing(), lookTarget(caster, 40, 25));
            }
            if (ctx.def().requires().filter(r -> "cloak".equals(r.dojutsu())).isPresent()) {
                shot.setBeastChakra(); // the Tailed Beast Ball
            }
            shot.setDeltaMovement(look.scale(p.speed()));
            ctx.level().addFreshEntity(shot);
        }
        sound(caster, castSound(nature(ctx)), 1f, 1f);
    }

    // ------------------------------------------------------------ burst: a cone of force (Air Palm)

    /** Hits everything in a 70° cone up to {@code range}, and turns enemy projectiles around. */
    private static void burst(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        Vec3 look = ctx.flatLook();
        for (LivingEntity target : inCone(caster, p.range(), 35)) {
            Vec3 direction = target.position().subtract(caster.position());
            JutsuEffects.hit(caster, target, p.damage() * ctx.power(), p.knockback(), p.posture() * ctx.power(), p.fireSeconds(), direction);
        }
        AABB area = caster.getBoundingBox().inflate(p.range());
        for (Projectile projectile : ctx.level().getEntitiesOfClass(Projectile.class, area,
                e -> e.getOwner() != caster && inCone(caster, e.position(), p.range(), 45))) {
            projectile.setDeltaMovement(projectile.getDeltaMovement().scale(-1.2));
            projectile.setOwner(caster);
        }
        Vec3 eye = caster.getEyePosition().add(0, -0.3, 0), from = eye.add(look.scale(0.5));
        com.noirm.vfx.ink.InkLook what = com.noirm.vfx.ink.InkLook.of(nature(ctx));
        float grow = Arts.grow(ctx), wide = (0.7f + p.range() * 0.2f) * grow;
        double far = Arts.free(caster, from, ctx.look(), p.range());
        boolean great = p.range() > 8;
        Arts.show(com.noirm.vfx.ink.InkKind.JET, what, from).to(from.add(ctx.look().scale(far))).size(wide).life(great ? 18 : 8).send(ctx.level());
        for (int i = 0; i < (great ? 4 : 2); i++) { // rings of pressure standing in its way, one after the other
            int late = i * 3;
            double k = far * (0.25 + 0.22 * i);
            float r = wide * (0.7f + 0.35f * i);
            Arts.goesOn(caster, t -> {
                if (t > late) {
                    Arts.show(com.noirm.vfx.ink.InkKind.RINGS, what, from.add(ctx.look().scale(k))).along(ctx.look()).size(r * 1.5).wide(r * 0.5).life(9).send(ctx.level());
                    Arts.show(com.noirm.vfx.ink.InkKind.SKIRT, com.noirm.vfx.ink.InkLook.SMOKE, Arts.ground(ctx.level(), from.add(look.scale(k)))).size(r).wide(0.8).life(18).send(ctx.level());
                }
                return t > late;
            });
        }
        Arts.show(com.noirm.vfx.ink.InkKind.FLASH, what, from).size(great ? 1.4 : 0.8).life(6).send(ctx.level());
        com.noirm.vfx.Vfx.quake(ctx.level(), caster.position(), great ? 0.7f : 0.35f, p.range() + 4);
        for (double d = 1; d <= p.range(); d += 0.75) {
            Vec3 at = eye.add(look.scale(d));
            // The blast tears up what's in its way: leaves, glass, plants (and fire scorches).
            if (nature(ctx) == Nature.FIRE || nature(ctx) == Nature.SCORCH) {
                com.noirm.world.Destruction.scorch(ctx.level(), at, (float) (0.8 + d * 0.15));
            } else {
                com.noirm.world.Destruction.shatterFragile(ctx.level(), BlockPos.containing(at), great ? 2 : 1);
            }
        }
        sound(caster, com.noirm.sound.NoirmSounds.WIND_GUST.get(), 1f, 1.22f);
    }

    // ------------------------------------------------------------ wall: Earth Wall

    /** Raises a wall ({@code radius}·2+1 wide, 3 tall) two blocks ahead, for {@code duration} ticks. */
    private static void wall(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        Direction facing = Direction.fromYRot(caster.getYRot());
        Direction side = facing.getClockWise();
        BlockPos center = caster.blockPosition().relative(facing, 2);
        int half = Math.max(0, Math.round(p.radius()));
        BlockState wall = NoirmBlocks.EARTH_WALL.get().defaultBlockState();
        java.util.List<BlockPos> stands = new java.util.ArrayList<>();
        for (int w = -half; w <= half; w++) {
            for (int h = 0; h < Math.max(3, p.count()); h++) {
                BlockPos pos = center.relative(side, w).above(h);
                if (level.getBlockState(pos).canBeReplaced() && level.getEntities(null, new AABB(pos)).isEmpty()) {
                    level.setBlock(pos, wall, 3);
                    level.scheduleTick(pos, wall.getBlock(), p.duration() + level.random.nextInt(10));
                    stands.add(pos);
                }
            }
        }
        EarthArts.slabs(caster, Vec3.atBottomCenterOf(center), Vec3.atLowerCornerOf(facing.getNormal()), half * 2 + 1.6f, Math.max(3, p.count()) + 0.7f, stands, p.duration());
        Arts.show(com.noirm.vfx.ink.InkKind.STONES, com.noirm.vfx.ink.InkLook.EARTH, Vec3.atBottomCenterOf(center)).size(half * 0.8 + 1).life(26).send(level);
        com.noirm.vfx.Vfx.quake(level, caster.position(), 0.4f, 12);
        sound(caster, com.noirm.sound.NoirmSounds.EARTH_CRACK.get(), 1.2f, 0.71f);
    }

    // ------------------------------------------------------------ dash_strike: Chidori

    /**
     * Charges forward up to {@code range} (scaled by charge) and strikes the first enemy in the
     * way: damage, {@code stun} ticks, posture damage. Stops at walls.
     */
    /** Something that plays out tick by tick until {@code step} (it gets the game time) says it is done. */
    public static void goOn(java.util.function.LongPredicate step) {
        GreatTechniques.later(step);
    }

    private static void dashStrike(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        Vec3 direction = ctx.flatLook();
        float reach = p.range() * (0.4f + 0.6f * ctx.charge());
        Vec3 start = caster.position();
        Vec3 end = start;
        LivingEntity victim = null;
        for (double d = 0.5; d <= reach; d += 0.5) {
            Vec3 next = start.add(direction.scale(d));
            AABB box = caster.getBoundingBox().move(next.subtract(start));
            if (!level.noCollision(caster, box)) {
                break;
            }
            end = next;
            List<LivingEntity> hits = level.getEntitiesOfClass(LivingEntity.class, box.inflate(0.4), e -> JutsuEffects.isTarget(caster, e) && e.isAlive() && !e.isSpectator());
            if (!hits.isEmpty()) {
                victim = hits.get(0);
                break;
            }
        }
        caster.teleportTo(end.x, end.y, end.z);
        // Nothing but the strokes of the run, and the furrow the hand drags behind it.
        Arts.show(com.noirm.vfx.ink.InkKind.STREAK, com.noirm.vfx.ink.InkLook.LIGHTNING, start.add(0, 0.9, 0)).to(end.add(0, 0.9, 0)).size(0.95).life(12).send(level);
        if (start.distanceTo(end) > 2) {
            Arts.show(com.noirm.vfx.ink.InkKind.CRACK, com.noirm.vfx.ink.InkLook.EARTH, start).to(end).wide(0.42).size(0.4).life(30).send(level);
        }
        for (double d = 0; d <= start.distanceTo(end); d += 1) {
            com.noirm.world.Destruction.shatterFragile(level, BlockPos.containing(start.add(direction.scale(d))), 1);
        }
        // Chidori's weakness (canon): tunnel vision during the charge. The Sharingan sees past it.
        if (com.noirm.dojutsu.Sharingan.activeStage(caster) == 0) {
            caster.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 30, 0, false, false));
            com.noirm.combat.CombatSystem.stun(caster, 6);
        }
        if (victim != null && com.noirm.dojutsu.Sharingan.activeStage(caster) == 0 && countersTunnelVision(victim, caster)) {
            // Tunnel vision (canon): the charge runs straight, so a raised guard or a dodge meets it. Countered: the
            // thrust glances off and the caster is left open. The Sharingan reads the counter and avoids this.
            com.noirm.combat.CombatSystem.stun(caster, TUNNEL_VISION_COUNTER_STUN);
            JutsuEffects.particles(victim, ParticleTypes.CRIT, 12, 0.4, 0.2);
            if (caster instanceof net.minecraft.world.entity.player.Player player) {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.noirm.chidori.countered"), true);
            }
            victim = null;
        }
        if (victim != null) {
            JutsuEffects.hit(caster, victim, (p.damage() + p.chargeDamage() * ctx.charge()) * ctx.power(), p.knockback(),
                    p.posture() * ctx.power(), p.fireSeconds(), direction);
            CombatSystem.stun(victim, p.stun());
            Vec3 contact = victim.position().add(0, victim.getBbHeight() * 0.6, 0);
            if (!victim.isAlive()) { // through the chest and out of the back
                Arts.show(com.noirm.vfx.ink.InkKind.DRILL, com.noirm.vfx.ink.InkLook.LIGHTNING, contact).along(direction).size(1.1).life(20).send(level);
                Arts.show(com.noirm.vfx.ink.InkKind.SPLASH, com.noirm.vfx.ink.InkLook.BLOOD, contact.add(direction.scale(0.6))).size(0.7).life(16).send(level);
            }
            com.noirm.vfx.LightningVfx.contact(level, contact, 1.4f);
            com.noirm.vfx.Vfx.discharge(level, contact, 3.5f, 4, com.noirm.vfx.Vfx.LIGHTNING);
            com.noirm.vfx.LightningVfx.groundForks(level, victim.position(), 3.5f, 5);
        }
        sound(caster, com.noirm.sound.NoirmSounds.LIGHTNING_SNAP.get(), 0.7f, 1.26f);
    }

    /** Stun (ticks) on a lightning charge whose tunnel vision was countered. */
    public static final int TUNNEL_VISION_COUNTER_STUN = 30;

    /** Whether {@code victim} is guarding or dodging the charge right now (only Chidori and Raikiri: the lightning thrusts). */
    static boolean countersTunnelVision(LivingEntity victim, LivingEntity caster) {
        com.noirm.combat.CombatState state = com.noirm.combat.CombatStates.getIfPresent(victim);
        return state != null && com.noirm.combat.CombatSystem.classify(victim, state, caster) != com.noirm.combat.CombatSystem.Outcome.HIT;
    }

    // ------------------------------------------------------------ substitution / flicker

    private static void substitution(JutsuContext ctx) {
        Substitution.arm(ctx.caster(), ctx.params().duration());
        sound(ctx.caster(), SoundEvents.ARMOR_EQUIP_LEATHER, 1f, 1.6f);
    }

    // ------------------------------------------------------------ genjutsu (Sharingan)

    /**
     * Catch an enemy's gaze (the one you look at, within {@code range}) in a genjutsu: stunned for
     * {@code stun} ticks and dazed for {@code duration}. Stronger minds may resist: the chance
     * falls as their perception rises above yours.
     */
    private static void genjutsu(JutsuContext ctx) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        boolean eyes = com.noirm.dojutsu.Sharingan.GENJUTSU.equals(ctx.id());
        LivingEntity target = lookTarget(caster, p.range() + (eyes && tomoe(caster, com.noirm.dojutsu.EyeSkill.LONG_GAZE) ? com.noirm.dojutsu.TomoeTree.GENJUTSU_RANGE : 0f), 12);
        if (target == null) {
            message(caster, Component.translatable("message.noirm.genjutsu.no_target"));
            return;
        }
        if (eyes) { // the Sharingan's own needs their eyes on yours; two open ones lock (docs/WAVE_BOTH_EYES.md)
            com.noirm.genjutsu.GazePower.Contact contact = com.noirm.genjutsu.GazePower.contact(caster, target);
            if (com.noirm.clanlife.NightVisits.pointedAtHim(caster, target)) {
                return; // his lesson
            }
            if (contact != com.noirm.genjutsu.GazePower.Contact.MET && contact != com.noirm.genjutsu.GazePower.Contact.BLIND
                    && com.noirm.clanlife.NightVisits.pointed(caster, target, ctx.def().chakraCost())) {
                contact = com.noirm.genjutsu.GazePower.Contact.MET; // a finger is enough
            }
            if (contact != com.noirm.genjutsu.GazePower.Contact.MET) {
                message(caster, com.noirm.genjutsu.GazePower.told(contact, target));
                return;
            }
            if (com.noirm.genjutsu.EyeDuel.would(caster, target)) {
                com.noirm.genjutsu.EyeDuel.begin(caster, target, ctx.id());
                return;
            }
        }
        catchGaze(ctx, target, eyes);
        if (eyes && tomoe(caster, com.noirm.dojutsu.EyeSkill.SECOND_MIND)) { // a second mind beside the first
            caster.level().getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(com.noirm.dojutsu.TomoeTree.SECOND_MIND),
                            e -> e != target && e != caster && e.isAlive() && !com.noirm.ally.Crew.sameSide(caster, e)
                                    && (e instanceof net.minecraft.world.entity.monster.Enemy || e instanceof Player || e instanceof Mob m && m.getTarget() == caster)
                                    && caster.hasLineOfSight(e) && com.noirm.genjutsu.GazePower.contact(caster, e) == com.noirm.genjutsu.GazePower.Contact.MET)
                    .stream().min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(target))).ifPresent(second -> catchGaze(ctx, second, true));
        }
    }

    private static boolean tomoe(LivingEntity caster, com.noirm.dojutsu.EyeSkill skill) {
        return com.noirm.dojutsu.TomoeTree.has(caster, skill);
    }

    /** One mind caught, or not ({@code eyes}: by the Sharingan's own genjutsu, which its skill tree sharpens). */
    private static void catchGaze(JutsuContext ctx, LivingEntity target, boolean eyes) {
        JutsuDefinition.Params p = ctx.params();
        LivingEntity caster = ctx.caster();
        boolean master = eyes && com.noirm.genjutsu.EyeDuel.elite(caster); // an elite ninja has practised far longer than you
        float longer = eyes && tomoe(caster, com.noirm.dojutsu.EyeSkill.DEEP_GAZE) || master ? com.noirm.dojutsu.TomoeTree.GENJUTSU_TIME : 1f;
        int duration = Math.round(p.duration() * longer), stun = Math.round(p.stun() * longer);
        // A strong mind (perception, and willpower for players) may resist; an open Sharingan sees through
        // (except the Sharingan's own genjutsu: eye against eye, it comes down to the mind).
        boolean eyeGenjutsu = ctx.def().requires().isPresent();
        if (eyeGenjutsu && com.noirm.gifts.GiftRules.blindTo(target)) { // Blind: eyes can't meet eyes that don't see (wave 3)
            message(caster, com.noirm.gifts.GiftRules.blindMessage(target));
            return;
        }
        if (!eyeGenjutsu && SpiritTechniques.seesThrough(target)) {
            com.noirm.vfx.SpiritVfx.shatter(ctx.level(), target.position().add(0, target.getBbHeight() * 0.85, 0));
            message(caster, Component.translatable("message.noirm.genjutsu.seen_through", target.getDisplayName()));
            return;
        }
        float chance = eyes && tomoe(caster, com.noirm.dojutsu.EyeSkill.NO_ESCAPE) && SpiritTechniques.mind(target) < SpiritTechniques.mind(caster) ? 1f
                : SpiritTechniques.genjutsuChance(caster, target, ctx.power());
        chance = master ? Math.max(chance, 0.65f) : chance;
        if (caster.getRandom().nextFloat() >= chance) {
            com.noirm.vfx.SpiritVfx.shatter(ctx.level(), target.position().add(0, target.getBbHeight() * 0.85, 0));
            message(caster, Component.translatable("message.noirm.genjutsu.resisted", target.getDisplayName()));
            return;
        }
        // The scene in the victim's mind (data/noirm/genjutsu): the world changes around them.
        boolean scene = com.noirm.genjutsu.GenjutsuMinds.enter(caster, target, ctx.id(), duration, null);
        boolean mob = target instanceof Mob;
        CombatSystem.stun(target, scene && mob ? com.noirm.genjutsu.GenjutsuMinds.MOB_STUN_TICKS : stun);
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duration, 3, false, false));
        if (target instanceof Mob m && !scene) {
            m.setTarget(null);
        }
        if (target instanceof Player && !scene) {
            target.addEffect(new MobEffectInstance(MobEffects.CONFUSION, duration, 0, false, false));
            target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, stun, 0, false, false));
        }
        // The illusion takes hold: crimson and black spirals closing in on the mind.
        com.noirm.vfx.Vfx.Palette illusion = nature(ctx) == Nature.YIN ? com.noirm.vfx.Vfx.palette(Nature.YIN)
                : new com.noirm.vfx.Vfx.Palette(0xFFE0E0, 0xE00010, 0x080000, 0x200000);
        com.noirm.vfx.Vfx.spiral(ctx.level(), target.position(), illusion, target.getBbWidth() + 0.4f, target.getBbHeight() + 0.4f, 3f);
        Arts.show(com.noirm.vfx.ink.InkKind.SLIVERS, eyes ? com.noirm.vfx.ink.InkLook.BLOOD : com.noirm.vfx.ink.InkLook.LEAVES, target.position().add(0, target.getBbHeight() * 0.8, 0)).size(0.7).life(24).send(ctx.level());
        sound(target, com.noirm.sound.NoirmSounds.GENJUTSU.get(), 1f, 0.89f);
        message(caster, Component.translatable("message.noirm.genjutsu.caught", target.getDisplayName()));
    }

    // ------------------------------------------------------------ stream (channel): Fire Stream

    /** Held: a 60° cone of {@code range}, hitting every 4 ticks for {@code damage}. */
    private static final class Stream implements JutsuBehavior {
        @Override
        public void cast(JutsuContext ctx) {
            sound(ctx.caster(), castSound(nature(ctx)), 1f, 0.8f);
        }

        @Override
        public void channel(JutsuContext ctx, int tick) {
            JutsuDefinition.Params p = ctx.params();
            LivingEntity caster = ctx.caster();
            Vec3 look = ctx.look();
            Vec3 eye = caster.getEyePosition().add(0, -0.25, 0);
            ParticleOptions particle = JutsuProjectile.particle(nature(ctx));
            double far = Arts.free(caster, eye, look, p.range());
            if (far < p.range() - 1.5 && tick % 7 == 3) {
                Arts.parts(ctx.level(), eye.add(look.scale(far)), look, com.noirm.vfx.ink.InkLook.of(nature(ctx)), 0.6);
            }
            if (nature(ctx) == Nature.FIRE) {
                com.noirm.vfx.FireVfx.stream(ctx.level(), eye, look, (float) far);
            } else {
                com.noirm.vfx.Vfx.cone(ctx.level(), eye, look, (float) far, com.noirm.vfx.Vfx.palette(nature(ctx)), 0.7f);
                for (double d = 0.8; d <= far; d += 1.2) {
                    JutsuEffects.particlesAt(ctx.level(), eye.add(look.scale(d)), particle, 2, d * 0.12, 0.02);
                }
            }
            if (tick % 10 == 0 && (nature(ctx) == Nature.FIRE || nature(ctx) == Nature.LAVA)) {
                com.noirm.world.Destruction.scorch(ctx.level(), eye.add(look.scale(p.range() * 0.8)), 1.5f);
            }
            if (tick % 4 == 0) {
                for (LivingEntity target : inCone(caster, p.range(), 30)) {
                    if (!target.hasLineOfSight(caster)) {
                        continue; // behind something it cannot go through
                    }
                    JutsuEffects.hit(caster, target, p.damage() * ctx.power(), p.knockback(), p.posture() * ctx.power(),
                            p.fireSeconds(), target.position().subtract(caster.position()));
                }
            }
            if (tick % 8 == 1) {
                sound(caster, nature(ctx) == Nature.FIRE ? com.noirm.sound.NoirmSounds.FIRE_BURST.get() : com.noirm.sound.NoirmSounds.WATER_SPLASH.get(), 0.5f, 1.0f);
            }
        }
    }

    // ------------------------------------------------------------ helpers

    static Nature nature(JutsuContext ctx) {
        return ctx.def().nature().orElse(null);
    }

    /** The sound of casting a jutsu of this nature: our own, picked in one place ({@link com.noirm.sound.NoirmSounds#forNature}). */
    static SoundEvent castSound(Nature nature) {
        return com.noirm.sound.NoirmSounds.forNature(nature, com.noirm.sound.NoirmSounds.Kind.CAST);
    }

    /** The sound of a jutsu of this nature landing. */
    static SoundEvent impactSound(Nature nature) {
        return com.noirm.sound.NoirmSounds.forNature(nature, com.noirm.sound.NoirmSounds.Kind.IMPACT);
    }

    /** Living things within {@code range} and {@code halfAngle}° of where the caster looks (horizontally). */
    static List<LivingEntity> inCone(LivingEntity caster, double range, double halfAngle) {
        AABB area = caster.getBoundingBox().inflate(range);
        return caster.level().getEntitiesOfClass(LivingEntity.class, area,
                e -> JutsuEffects.isTarget(caster, e) && e.isAlive() && !e.isSpectator() && inCone(caster, e.position().add(0, e.getBbHeight() / 2, 0), range, halfAngle));
    }

    private static boolean inCone(LivingEntity caster, Vec3 point, double range, double halfAngle) {
        Vec3 offset = point.subtract(caster.getEyePosition());
        double distance = offset.length();
        if (distance > range + 0.5) {
            return false;
        }
        if (distance < 1) {
            return true;
        }
        Vec3 look = caster.getViewVector(1f);
        return look.dot(offset.normalize()) >= Math.cos(Math.toRadians(halfAngle));
    }

    /** The living thing closest to the caster's line of sight, within {@code maxAngle}°. */
    public static LivingEntity lookTarget(LivingEntity caster, double range, double maxAngle) {
        Vec3 eye = caster.getEyePosition();
        Vec3 look = caster.getViewVector(1f);
        return caster.level().getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(range),
                        e -> JutsuEffects.isTarget(caster, e) && e.isAlive() && !e.isSpectator() && caster.hasLineOfSight(e))
                .stream()
                .filter(e -> angle(eye, look, e) <= maxAngle + apparentRadius(eye, e) && e.distanceTo(caster) <= range)
                .min(Comparator.comparingDouble(e -> angle(eye, look, e)))
                .orElse(null);
    }

    private static double angle(Vec3 eye, Vec3 look, LivingEntity entity) {
        Vec3 to = entity.position().add(0, entity.getBbHeight() * 0.5, 0).subtract(eye).normalize();
        return Math.toDegrees(Math.acos(Mth.clamp(look.dot(to), -1, 1)));
    }

    /** How big the entity looks from {@code eye}, in degrees (half its height): close targets are easy to look at. */
    private static double apparentRadius(Vec3 eye, LivingEntity entity) {
        double distance = Math.max(0.5, eye.distanceTo(entity.position().add(0, entity.getBbHeight() * 0.5, 0)));
        return Math.toDegrees(Math.atan2(entity.getBbHeight() * 0.5, distance));
    }

    public static void sound(LivingEntity at, SoundEvent sound, float volume, float pitch) {
        at.level().playSound(null, at.getX(), at.getY(), at.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
    }

    public static void message(LivingEntity to, Component text) {
        if (to instanceof Player player) {
            player.displayClientMessage(text, true);
        }
    }
}
