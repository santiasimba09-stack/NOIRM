package com.noirm.client.wear;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.Noirm;
import com.noirm.weapon.BladeStats;
import com.noirm.weapon.GiantFanItem;
import com.noirm.weapon.NinjaBladeItem;
import com.noirm.weapon.Smithing;
import com.noirm.weapon.WardrobeArms;
import com.noirm.weapon.WeaponCare;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

/** How a weapon shows what is on it: the smith's colours, the light of poured or flowing chakra, the sheen of a coating or of the higher upgrades. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class WeaponGlow {
    /** The faint light of the third, fourth and fifth upgrade. */
    private static final int[] WORK = {0, 0, 0, 0x101820, 0x18283A, 0x3A2C10};
    private static final RandomSource RANDOM = RandomSource.create(42);

    private WeaponGlow() {}

    private static List<Item> weapons() {
        return ForgeRegistries.ITEMS.getEntries().stream().filter(e -> e.getKey().location().getNamespace().equals(Noirm.MOD_ID)).map(java.util.Map.Entry::getValue)
                .filter(Smithing::workable).toList();
    }

    @SubscribeEvent
    public static void weaponLooks(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            for (Item item : weapons()) {
                ItemProperties.register(item, Noirm.id("dyed"), (stack, level, entity, seed) -> dyed(stack) ? 1f : 0f);
            }
            ItemProperties.register(WardrobeArms.GUN.get(), Noirm.id("aimed"), (stack, level, entity, seed) -> entity != null && !entity.isUsingItem()
                    && com.noirm.weapon.GunItem.loaded(stack) && entity.getMainHandItem() == stack ? 1f : 0f);
            ItemProperties.register(WardrobeArms.GIANT_FAN.get(), Noirm.id("closed"), (stack, level, entity, seed) -> new float[] {1f, 0.5f, 0.25f, 0f}[GiantFanItem.moons(stack)]);
        });
    }

    @SubscribeEvent
    public static void weaponColours(RegisterColorHandlersEvent.Item event) {
        event.register((stack, part) -> part < 1 || part > 3 ? -1 : colour(stack, part), weapons().toArray(new Item[0]));
    }

    public static boolean dyed(ItemStack stack) {
        return Smithing.colour(stack, 1) >= 0 || Smithing.colour(stack, 2) >= 0 || Smithing.colour(stack, 3) >= 0;
    }

    private static final int[] PLAIN = {0xFFFFFF, 0x34498A, 0xA87A2C, 0xC03A2E};

    private static int colour(ItemStack stack, int part) {
        int c = Smithing.colour(stack, part);
        return c >= 0 ? c : PLAIN[part];
    }

    private static int light(ItemStack stack) {
        int out = WORK[Smithing.step(stack)];
        WeaponCare.Coat coat = WeaponCare.coat(stack);
        if (coat != null) {
            out = add(out, coat.colour, 0.22f);
        }
        float poured = WeaponCare.poured(stack);
        double beat = 0.85 + 0.15 * Math.sin(net.minecraft.Util.getMillis() / 180.0);
        if (poured > 0) {
            int colour = stack.getTag().contains("NoirmPourColour") ? stack.getTag().getInt("NoirmPourColour") : 0x7FD0FF;
            out = add(out, colour, (float) (poured * (WeaponCare.pouredNature(stack) == null ? 0.25 : 0.4) * beat));
        } else if (NinjaBladeItem.isFlowing(stack) && stack.getItem() instanceof NinjaBladeItem blade) {
            BladeStats.Flow flow = blade.stats().flow();
            out = add(out, flow == null ? 0x7FD0FF : WeaponCare.colour(flow.nature()), (float) (0.25 * beat));
        }
        return out;
    }

    private static int add(int base, int more, float k) {
        int out = 0;
        for (int s = 0; s <= 16; s += 8) {
            out |= Math.min(255, (base >> s & 255) + Math.round((more >> s & 255) * k)) << s;
        }
        return out;
    }

    /** Over the finished weapon, in the same place: the same faces once more, only as light. */
    public static void draw(ItemStack stack, ItemDisplayContext how, PoseStack pose, MultiBufferSource buffers, BakedModel model) {
        if (stack.getTag() == null || how == ItemDisplayContext.GUI || !WeaponCare.isWeapon(stack) || model.isCustomRenderer()) {
            return;
        }
        float poured = WeaponCare.poured(stack);
        com.noirm.clan.Nature nature = poured > 0 ? WeaponCare.pouredNature(stack) : null;
        if (nature == null && NinjaBladeItem.isFlowing(stack) && stack.getItem() instanceof NinjaBladeItem blade && blade.stats().flow() != null) {
            nature = blade.stats().flow().nature();
            poured = 0.3f;
        }
        if (nature != null) {
            com.noirm.client.ink.InkBlades.hold(stack, how, pose, model, nature, poured);
        }
        int light = light(stack);
        if (light == 0) {
            return;
        }
        VertexConsumer out = buffers.getBuffer(RenderType.eyes(TextureAtlas.LOCATION_BLOCKS));
        float r = Mth.clamp((light >> 16 & 255) / 255f, 0, 1), g = (light >> 8 & 255) / 255f, b = (light & 255) / 255f;
        for (BakedModel pass : model.getRenderPasses(stack, false)) {
            for (int side = -1; side < 6; side++) {
                RANDOM.setSeed(42L);
                for (BakedQuad quad : pass.getQuads(null, side < 0 ? null : Direction.from3DDataValue(side), RANDOM, net.minecraftforge.client.model.data.ModelData.EMPTY, null)) {
                    if (quad.getTintIndex() < 1) { // the steel, not the wrap
                        out.putBulkData(pose.last(), quad, r, g, b, 1f, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, false);
                    }
                }
            }
        }
    }
}
