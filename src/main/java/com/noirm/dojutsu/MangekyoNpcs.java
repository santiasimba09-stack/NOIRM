package com.noirm.dojutsu;

import com.noirm.Noirm;
import com.noirm.ally.Crew;
import com.noirm.clan.Clan;
import com.noirm.clan.WorldClans;
import com.noirm.entity.ShadowClone;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.JutsuData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Mangekyō ninjas and the eyes the fallen leave behind.
 * <ul>
 *   <li>A few 3-tomoe Uchiha ninjas ({@link #NPC_CHANCE}) carry a Mangekyō: a pattern, two eye
 *       abilities and Susanoo, which they use in fights (the jutsu AI picks them like any other).</li>
 *   <li>Eyes: a Mangekyō ninja always leaves its eyes; a fallen crew Uchiha always leaves its
 *       Sharingan; any other Uchiha ninja beaten by a player's side, rarely
 *       ({@link #SHARINGAN_DROP_CHANCE}).</li>
 * </ul>
 * The NPC's Mangekyō is kept in its Forge persistent data ({@value #TAG}), so the ninja's own save
 * code doesn't change.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class MangekyoNpcs {
    /** Share of 3-tomoe Uchiha ninjas (rolled once) with a Mangekyō. */
    public static final float NPC_CHANCE = 0.08f;
    /** Chance an ordinary Uchiha ninja beaten by a player's side leaves an eye. */
    public static final float SHARINGAN_DROP_CHANCE = 0.12f;
    static final String TAG = "NoirmMangekyo";
    private static final String ROLLED = "NoirmMangekyoRolled";

    private MangekyoNpcs() {}

    /** Gives {@code ninja} a Mangekyō (3 tomoe, a pattern, two abilities, Susanoo). */
    public static void makeMangekyo(SparringNinja ninja, RandomSource random) {
        makeMangekyo(ninja, random, MangekyoPattern.roll(random));
    }

    /** As {@link #makeMangekyo(SparringNinja, RandomSource)}, with one pattern's eyes (the named Uchiha). */
    public static void makeMangekyo(SparringNinja ninja, RandomSource random, MangekyoPattern pattern) {
        makeMangekyo(ninja, random, pattern, Mangekyo.Route.COMMAND);
    }

    /** As above, opened by {@code route} (it steers what the eyes can do). */
    public static void makeMangekyo(SparringNinja ninja, RandomSource random, MangekyoPattern pattern, Mangekyo.Route route) {
        MangekyoPattern.Pair pair = pattern.rollAbilities(random, route);
        CompoundTag tag = new CompoundTag();
        tag.putInt("Pattern", pattern.ordinal());
        tag.putString("Left", pair.left().key());
        tag.putString("Right", pair.right().key());
        tag.putInt("Color", pattern.rollColor(random));
        ninja.getPersistentData().put(TAG, tag);
        ninja.getPersistentData().putBoolean(ROLLED, true);
        apply(ninja);
    }

    public static boolean hasMangekyo(SparringNinja ninja) {
        return ninja.getPersistentData().contains(TAG);
    }

    /** Puts {@code eye}'s Mangekyō into {@code ninja}: as their first, or over their own, which makes it Eternal. */
    public static void implant(SparringNinja ninja, MangekyoTransplant.EyeInfo eye) {
        CompoundTag tag = ninja.getPersistentData().getCompound(TAG);
        if (hasMangekyo(ninja)) {
            tag.putInt("Donor", eye.pattern());
            tag.putString("DonorLeft", eye.left() == null ? "" : eye.left().key());
            tag.putString("DonorRight", eye.right() == null ? "" : eye.right().key());
            tag.putFloat("Strain", 0f);
        } else {
            tag.putInt("Pattern", eye.pattern());
            tag.putString("Left", eye.left() == null ? "" : eye.left().key());
            tag.putString("Right", eye.right() == null ? "" : eye.right().key());
            tag.putInt("Color", eye.color());
            tag.putFloat("Strain", eye.strain());
            tag.putBoolean("Implanted", true);
        }
        ninja.getPersistentData().put(TAG, tag);
        ninja.getPersistentData().putBoolean(ROLLED, true);
        apply(ninja);
    }

    public static boolean isEternal(SparringNinja ninja) {
        return ninja.getPersistentData().getCompound(TAG).contains("Donor");
    }

    /** Not born with these eyes (they wear faster, and hold no Susanoo). */
    public static boolean isImplanted(SparringNinja ninja) {
        return ninja.getPersistentData().getCompound(TAG).getBoolean("Implanted");
    }

    public static float strain(SparringNinja ninja) {
        return ninja.getPersistentData().getCompound(TAG).getFloat("Strain");
    }

    public static boolean isBlind(SparringNinja ninja) {
        return hasMangekyo(ninja) && !isEternal(ninja) && strain(ninja) >= Mangekyo.MAX_STRAIN;
    }

    public static void setStrain(SparringNinja ninja, float strain) {
        if (hasMangekyo(ninja)) {
            ninja.getPersistentData().getCompound(TAG).putFloat("Strain", Mangekyo.clampStrain(strain));
            apply(ninja);
        }
    }

    /**
     * Would {@code ninja} use its Mangekyō now? A crew mate's eyes wear out like yours, so with little left of them they
     * keep them for when it's life or death.
     */
    public static boolean spares(SparringNinja ninja) {
        return ninja.eyeStrain() >= 80 && ninja.getHealth() > ninja.getMaxHealth() * 0.35f;
    }

    public static MangekyoAbility[] abilities(SparringNinja ninja) {
        CompoundTag tag = ninja.getPersistentData().getCompound(TAG);
        return new MangekyoAbility[] {MangekyoAbility.now(MangekyoAbility.byKey(tag.getString("Left"))), MangekyoAbility.now(MangekyoAbility.byKey(tag.getString("Right")))};
    }

    /** What colour {@code ninja}'s giant is from now on. */
    public static void setGiant(SparringNinja ninja, int color) {
        ninja.getPersistentData().getCompound(TAG).putInt("Color", color);
        apply(ninja);
    }

    static int susanooColor(SparringNinja ninja) {
        CompoundTag tag = ninja.getPersistentData().getCompound(TAG);
        return tag.contains("Color") ? tag.getInt("Color") : Susanoo.NPC_COLOR;
    }

    /** Makes the ninja match its saved Mangekyō: eyes at 3 tomoe, the look, the jutsu. */
    static void apply(SparringNinja ninja) {
        CompoundTag tag = ninja.getPersistentData().getCompound(TAG);
        boolean blind = isBlind(ninja);
        int stage = blind ? 0 : EyeData.MAX_STAGE;
        if (ninja.activeSharinganStage() != stage) {
            ninja.setSharinganStage(stage);
        }
        int look = blind ? 0 : Mangekyo.look(Math.floorMod(tag.getInt("Pattern"), Mangekyo.PATTERNS), isEternal(ninja) ? tag.getInt("Donor") : -1);
        look |= com.noirm.rinnegan.RinneNpcs.look(ninja); // the rings lie over it
        if (ninja.mangekyoLook() != look && !com.noirm.rinnegan.RinneSix.is(ninja)) { // one of the six looks through its master's eyes
            ninja.setMangekyoLook(look);
        }
        int strain = isEternal(ninja) ? 0 : Math.round(strain(ninja));
        if (ninja.eyeStrain() != strain) {
            ninja.setEyeStrain(strain);
        }
        if (blind) {
            ninja.knownJutsu().removeIf(Mangekyo::isMangekyoJutsu);
            return;
        }
        for (String eye : new String[] {"Left", "Right", "DonorLeft", "DonorRight"}) {
            MangekyoAbility ability = MangekyoAbility.now(MangekyoAbility.byKey(tag.getString(eye)));
            if (ability != null) {
                addJutsu(ninja, ability.jutsu());
            }
        }
        if (!isImplanted(ninja)) {
            addJutsu(ninja, Mangekyo.SUSANOO);
        }
    }

    private static void addJutsu(SparringNinja ninja, ResourceLocation id) {
        if (JutsuData.get(id) != null && !ninja.knownJutsu().contains(id)) {
            ninja.knownJutsu().add(id);
        }
    }

    @SubscribeEvent
    public static void livingTick(LivingEvent.LivingTickEvent event) {
        if (event.getEntity() instanceof SparringNinja ninja && !(ninja instanceof ShadowClone) && !ninja.level().isClientSide()
                && ninja.tickCount % 10 == 5) {
            tick(ninja);
        }
    }

    /** Rolls the Mangekyō once per ninja, and keeps a Mangekyō ninja's eyes and jutsu in place. */
    public static void tick(SparringNinja ninja) {
        if (ninja.clanId().isEmpty() || ninja.level().getServer() == null) {
            return;
        }
        CompoundTag persistent = ninja.getPersistentData();
        if (!persistent.getBoolean(ROLLED)) {
            persistent.putBoolean(ROLLED, true);
            if (ninja.activeSharinganStage() >= EyeData.MAX_STAGE && isUchiha(ninja) && ninja.getRandom().nextFloat() < NPC_CHANCE) {
                makeMangekyo(ninja, ninja.getRandom());
            }
        }
        if (hasMangekyo(ninja)) {
            apply(ninja);
        }
    }

    static boolean isUchiha(SparringNinja ninja) {
        return ninja.level().getServer() != null
                && WorldClans.get(ninja.level().getServer()).find(ninja.clanId()).map(Clan::hasSharingan).orElse(false);
    }

    // ---------------------------------------------------------------- eyes left behind

    /**
     * The eyes {@code ninja} leaves when it falls to {@code source} ({@code roll} 0–1 decides the
     * rare drop), or an empty stack.
     */
    public static ItemStack eyesFor(SparringNinja ninja, DamageSource source, float roll) {
        if (ninja instanceof ShadowClone || ninja.activeSharinganStage() <= 0) {
            return ItemStack.EMPTY;
        }
        String donor = ninja.getName().getString();
        if (hasMangekyo(ninja) && !isBlind(ninja)) {
            CompoundTag tag = ninja.getPersistentData().getCompound(TAG);
            MangekyoAbility[] abilities = abilities(ninja);
            boolean kamui = abilities[0] == MangekyoAbility.KAMUI || abilities[1] == MangekyoAbility.KAMUI;
            return new MangekyoTransplant.EyeInfo(3, true, Math.floorMod(tag.getInt("Pattern"), Mangekyo.PATTERNS),
                    abilities[0], abilities[1], susanooColor(ninja), isEternal(ninja) ? 0f : strain(ninja), donor, kamui ? ninja.getUUID() : null).toStack();
        }
        boolean crew = ninja.leaderId() != null;
        Entity killer = source.getEntity();
        boolean byPlayerSide = killer instanceof Player
                || (killer instanceof LivingEntity living && !Crew.sideOf(living).equals(living.getUUID()));
        if (crew || (byPlayerSide && roll < SHARINGAN_DROP_CHANCE)) {
            return MangekyoTransplant.EyeInfo.sharingan(ninja.activeSharinganStage(), donor).toStack();
        }
        return ItemStack.EMPTY;
    }

    @SubscribeEvent
    public static void drops(LivingDropsEvent event) {
        if (event.getEntity() instanceof SparringNinja ninja && !ninja.level().isClientSide()) {
            ItemStack eyes = eyesFor(ninja, event.getSource(), ninja.getRandom().nextFloat());
            if (!eyes.isEmpty()) {
                event.getDrops().add(new ItemEntity(ninja.level(), ninja.getX(), ninja.getY() + 0.5, ninja.getZ(), eyes));
            }
        }
    }
}
