package com.noirm.mixin;

import net.minecraftforge.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/** Steps aside where another mod already changes the same line of the game: two changes to one line stop the start. */
public final class MixinChoice implements IMixinConfigPlugin {
    /** Mods that change the same two numbers as {@link QuickStartMixin}. */
    private static final List<String> QUICK_STARTS = List.of("fastload");

    @Override
    public boolean shouldApplyMixin(String target, String mixin) {
        return !mixin.endsWith(".QuickStartMixin") || QUICK_STARTS.stream().noneMatch(MixinChoice::here);
    }

    private static boolean here(String mod) {
        LoadingModList mods = LoadingModList.get();
        return mods != null && mods.getModFileById(mod) != null;
    }

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> mine, Set<String> others) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {
    }

    @Override
    public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {
    }
}
