package com.noirm.science;

import com.noirm.Noirm;
import com.noirm.pills.Grade;
import com.noirm.pills.PillItems;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.RegistryObject;

import java.util.List;

/**
 * What Kara's inner cell members carry (docs/WAVE_SCIENCE.md): lab reagents, training drugs, now and then drug notes,
 * and sometimes the overdrive formula, which no other foe carries. Marked when they spawn ({@link #KARA_TAG}).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class ScienceLoot {
    public static final String KARA_TAG = "noirm_kara";
    public static final float REAGENT_CHANCE = 0.6f, DRUG_CHANCE = 0.4f, NOTES_CHANCE = 0.12f, FORMULA_CHANCE = 0.2f;

    private ScienceLoot() {}

    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || !entity.getPersistentData().getBoolean(KARA_TAG) || Simulator.isCopy(entity)) {
            return;
        }
        for (ItemStack stack : karaDrops(entity.getRandom())) {
            event.getDrops().add(new ItemEntity(entity.level(), entity.getX(), entity.getY() + 0.5, entity.getZ(), stack));
        }
    }

    /** One Kara member's science drops (public for tests). */
    public static List<ItemStack> karaDrops(RandomSource random) {
        List<ItemStack> out = new java.util.ArrayList<>();
        if (random.nextFloat() < REAGENT_CHANCE) {
            out.add(new ItemStack(Science.LAB_REAGENT.get(), 1 + random.nextInt(3)));
        }
        if (random.nextFloat() < DRUG_CHANCE) {
            List<RegistryObject<Item>> drugs = PillItems.drugs();
            ItemStack drug = new ItemStack(drugs.get(random.nextInt(drugs.size())).get());
            (random.nextFloat() < 0.3f ? Grade.REFINED : Grade.STANDARD).apply(drug);
            out.add(drug);
        }
        if (random.nextFloat() < NOTES_CHANCE) {
            out.add(new ItemStack(Science.DRUG_NOTES.get()));
        }
        if (random.nextFloat() < FORMULA_CHANCE) {
            out.add(new ItemStack(Science.OVERDRIVE_FORMULA.get()));
        }
        return out;
    }
}
