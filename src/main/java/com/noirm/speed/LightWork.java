package com.noirm.speed;

import com.noirm.Noirm;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/** One round of working out light, that survives memory running out ({@code mixin/LightGoesOnMixin}). */
public final class LightWork {
    private static final Method ROUND = ObfuscationReflectionHelper.findMethod(ThreadedLevelLightEngine.class, "m_9366_");

    private LightWork() {}

    public static void run(ThreadedLevelLightEngine light) {
        try {
            ROUND.invoke(light);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof OutOfMemoryError) {
                Noirm.LOGGER.error("Memory ran out while working out light; trying again");
            } else if (e.getCause() instanceof RuntimeException r) {
                throw r;
            } else if (e.getCause() instanceof Error r) {
                throw r;
            } else {
                throw new IllegalStateException(e.getCause());
            }
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
