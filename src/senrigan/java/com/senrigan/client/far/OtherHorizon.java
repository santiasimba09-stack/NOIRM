package com.senrigan.client.far;

import com.senrigan.Senrigan;
import net.minecraftforge.fml.ModList;

/**
 * Distant Horizons draws far land too, and works long on making it. In a world whose far land we draw it rests; every other world stays
 * its own. Asked through its public API by name, so it need not be there. Such a wish is never written into the player's settings.
 */
final class OtherHorizon {
    private static Boolean told;
    private static boolean gone = !ModList.get().isLoaded("distanthorizons");

    private OtherHorizon() {}

    /** Whether Distant Horizons is there. */
    static boolean here() {
        return ModList.get().isLoaded("distanthorizons");
    }

    static void rest(boolean rest) {
        if (gone || told != null && told == rest || told == null && !rest) {
            return;
        }
        try {
            Object configs = Class.forName("com.seibel.distanthorizons.api.DhApi$Delayed").getField("configs").get(null);
            if (configs == null) {
                return; // it is still starting
            }
            tell(ask(ask(configs, "graphics"), "renderingEnabled"), rest);
            tell(ask(ask(configs, "worldGenerator"), "enableDistantWorldGeneration"), rest);
            told = rest;
            Senrigan.LOG.info("Distant Horizons {} in this world", rest ? "rests: Senrigan draws the far land" : "draws again");
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            gone = true;
            Senrigan.LOG.warn("Distant Horizons can't be asked to rest; its far land and ours may both be drawn", e);
        }
    }

    /** Calls a method by the name its public interface gives it (the class behind it may be hidden). */
    private static Object ask(Object of, String name) throws ReflectiveOperationException {
        for (Class<?> c = of.getClass(); c != null; c = c.getSuperclass()) {
            for (Class<?> i : c.getInterfaces()) {
                try {
                    return i.getMethod(name).invoke(of);
                } catch (NoSuchMethodException e) {
                    // the next one, then
                }
            }
        }
        throw new NoSuchMethodException(name);
    }

    private static void tell(Object value, boolean rest) throws ReflectiveOperationException {
        if (rest) {
            Class.forName("com.seibel.distanthorizons.api.interfaces.config.IDhApiConfigValue").getMethod("setValue", Object.class).invoke(value, false);
        } else {
            ask(value, "clearValue");
        }
    }
}
