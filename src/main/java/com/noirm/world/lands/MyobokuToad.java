package com.noirm.world.lands;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.level.Level;

/**
 * A toad of Mount Myōboku: very rare, only in the Myōboku biome. For now a big, sturdy frog (vanilla's
 * frog brain and model, drawn half again as big; a placeholder until the masters wave gives the toads
 * their own model, the elders and the Sage training). It hops, swims and minds its own business.
 */
public class MyobokuToad extends Frog {
    public static final float SCALE = 1.6f;

    public MyobokuToad(EntityType<? extends Animal> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Frog.createAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.ARMOR, 2);
    }
}
