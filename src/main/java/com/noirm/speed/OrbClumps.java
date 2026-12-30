package com.noirm.speed;

import com.noirm.Noirm;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/** Experience falls in one clump instead of dozens of drops: a new drop joins one lying close by, with every point kept. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class OrbClumps {
    private static final double REACH = 1.5;
    /** A drop's worth is saved as a short: a clump never grows past it. */
    private static final int MOST = 30_000;

    private OrbClumps() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onOrbJoins(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || event.loadedFromDisk() || !(event.getEntity() instanceof ExperienceOrb orb)
                || OtherMods.does(OtherMods.Job.ORBS)) {
            return;
        }
        List<ExperienceOrb> near = event.getLevel().getEntitiesOfClass(ExperienceOrb.class, orb.getBoundingBox().inflate(REACH),
                other -> other != orb && other.isAlive() && other.value + orb.value <= MOST && single(other));
        if (!near.isEmpty()) {
            near.get(0).value += orb.value;
            event.setCanceled(true);
        }
    }

    /** The plain game stacks equal drops under a count that multiplies their worth; adding to such a one would add too much. */
    private static boolean single(ExperienceOrb orb) {
        CompoundTag tag = new CompoundTag();
        orb.addAdditionalSaveData(tag);
        return tag.getInt("Count") <= 1;
    }
}
