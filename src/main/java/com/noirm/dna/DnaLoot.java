package com.noirm.dna;

import com.google.common.base.Suppliers;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noirm.clan.Clan;
import com.noirm.clan.ClanData;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraftforge.common.loot.IGlobalLootModifier;
import net.minecraftforge.common.loot.LootModifier;

import java.util.List;
import java.util.function.Supplier;

/**
 * Rare DNA in chests (docs/WAVE_DNA.md, {@code data/noirm/loot_modifiers/dna_loot.json}): in the listed loot tables a
 * sample of a random canon clan at {@code sample_chance} (purity {@code min_purity}–{@code max_purity}, no clock until
 * someone holds it) and Hashirama cells at {@code cells_chance}. The hook tables {@code noirm:chests/hidden_lab} and
 * {@code noirm:chests/senju_remains} are for Orochimaru's hideouts and the Senju legends (later waves).
 */
public final class DnaLoot extends LootModifier {
    public static final Supplier<Codec<DnaLoot>> CODEC = Suppliers.memoize(() -> RecordCodecBuilder.create(inst -> codecStart(inst).and(inst.group(
            ResourceLocation.CODEC.listOf().fieldOf("tables").forGetter(m -> m.tables),
            Codec.floatRange(0, 1).fieldOf("sample_chance").forGetter(m -> m.sampleChance),
            Codec.floatRange(0, 1).optionalFieldOf("min_purity", 0.5f).forGetter(m -> m.minPurity),
            Codec.floatRange(0, 1).optionalFieldOf("max_purity", 0.9f).forGetter(m -> m.maxPurity),
            Codec.floatRange(0, 1).optionalFieldOf("cells_chance", 0f).forGetter(m -> m.cellsChance)
    )).apply(inst, DnaLoot::new)));

    private final List<ResourceLocation> tables;
    private final float sampleChance, minPurity, maxPurity, cellsChance;

    public DnaLoot(LootItemCondition[] conditions, List<ResourceLocation> tables, float sampleChance, float minPurity, float maxPurity,
                   float cellsChance) {
        super(conditions);
        this.tables = tables;
        this.sampleChance = sampleChance;
        this.minPurity = minPurity;
        this.maxPurity = maxPurity;
        this.cellsChance = cellsChance;
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext context) {
        if (!tables.contains(context.getQueriedLootTableId()) || !com.noirm.config.NoirmConfig.DNA_ENABLED.get()) {
            return loot;
        }
        List<Clan> clans = ClanData.canonClans();
        if (!clans.isEmpty() && context.getRandom().nextFloat() < sampleChance) {
            Clan clan = clans.get(context.getRandom().nextInt(clans.size()));
            float purity = minPurity + context.getRandom().nextFloat() * Math.max(0f, maxPurity - minPurity);
            ItemStack sample = Samples.create(clan.id(), purity, 0L);
            sample.getOrCreateTag().remove("Since"); // the clock starts when someone holds it
            loot.add(sample);
        }
        if (context.getRandom().nextFloat() < cellsChance) {
            loot.add(new ItemStack(DnaRegistry.HASHIRAMA_CELLS.get()));
        }
        return loot;
    }

    @Override
    public Codec<? extends IGlobalLootModifier> codec() {
        return CODEC.get();
    }
}
