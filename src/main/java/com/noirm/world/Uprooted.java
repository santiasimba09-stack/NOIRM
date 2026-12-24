package com.noirm.world;

import com.noirm.Noirm;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

/**
 * Chests, ovens and signs that a great art tore out of the ground, with everything that was in them. They are saved with the world,
 * so a crash before the ground heals loses nobody's things: they stand in their place again when the world opens.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Uprooted extends SavedData {
    private static final String NAME = "noirm_uprooted";

    private record One(BlockState state, CompoundTag inside) {
    }

    private final Map<BlockPos, One> kept = new HashMap<>();

    static Uprooted of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(tag -> load(level, tag), Uprooted::new, NAME);
    }

    void keep(BlockPos pos, BlockState state, CompoundTag inside) {
        kept.put(pos, new One(state, inside));
        setDirty();
    }

    /** The block stands again ({@code there}) and gets its things back; if something else was built there, they are laid down beside it. */
    void back(ServerLevel level, BlockPos pos, boolean there) {
        One one = kept.remove(pos);
        if (one == null) {
            return;
        }
        setDirty();
        BlockEntity body = level.getBlockEntity(pos);
        if (there && body != null) {
            body.load(one.inside());
            body.setChanged();
            level.sendBlockUpdated(pos, one.state(), one.state(), Block.UPDATE_ALL);
        } else if (BlockEntity.loadStatic(pos, one.state(), one.inside().copy()) instanceof Container things) {
            Containers.dropContents(level, pos.above(), things);
        }
    }

    /** What a crash left out of the ground goes back when the world opens. */
    @SubscribeEvent
    public static void worldOpens(LevelEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level) {
            Uprooted data = level.getDataStorage().get(tag -> load(level, tag), NAME);
            if (data != null && !data.kept.isEmpty()) {
                level.getServer().tell(new net.minecraft.server.TickTask(level.getServer().getTickCount() + 20, () -> data.allBack(level)));
            }
        }
    }

    private void allBack(ServerLevel level) {
        for (BlockPos pos : java.util.List.copyOf(kept.keySet())) {
            BlockState now = level.getBlockState(pos);
            boolean free = now.isAir() || now.canBeReplaced();
            if (free) {
                level.setBlock(pos, kept.get(pos).state(), Block.UPDATE_ALL);
            }
            if (free || !now.is(kept.get(pos).state().getBlock())) {
                back(level, pos, free);
            } else {
                kept.remove(pos); // the world was saved before it was torn out: it is still there
                setDirty();
            }
        }
    }

    private static Uprooted load(ServerLevel level, CompoundTag tag) {
        Uprooted data = new Uprooted();
        for (Tag each : tag.getList("Kept", Tag.TAG_COMPOUND)) {
            CompoundTag one = (CompoundTag) each;
            data.kept.put(NbtUtils.readBlockPos(one.getCompound("At")),
                    new One(NbtUtils.readBlockState(level.holderLookup(Registries.BLOCK), one.getCompound("Block")), one.getCompound("Inside")));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        kept.forEach((pos, one) -> {
            CompoundTag t = new CompoundTag();
            t.put("At", NbtUtils.writeBlockPos(pos));
            t.put("Block", NbtUtils.writeBlockState(one.state()));
            t.put("Inside", one.inside());
            list.add(t);
        });
        tag.put("Kept", list);
        return tag;
    }
}
