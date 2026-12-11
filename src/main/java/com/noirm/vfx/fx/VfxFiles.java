package com.noirm.vfx.fx;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.noirm.Noirm;
import net.minecraftforge.fml.ModList;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * Where the effect files live ({@code assets/noirm/vfx/effects/} and {@code assets/noirm/vfx/cloak/}) and a reader of the
 * copies inside the mod itself, for game tests (the client loads them through the resource manager, so a resource pack
 * can override them).
 */
public final class VfxFiles {
    public static final String EFFECTS = "vfx/effects";
    public static final String CLOAKS = "vfx/cloak";

    private VfxFiles() {}

    /** Every file under {@code assets/noirm/<folder>} in the mod, parsed with {@code codec}; problems go to {@code errors}. */
    public static <T> Map<String, T> readBundled(String folder, Codec<T> codec, List<String> errors) {
        Map<String, T> out = new TreeMap<>();
        Path root = ModList.get().getModFileById(Noirm.MOD_ID).getFile().findResource("assets", Noirm.MOD_ID, folder);
        if (!Files.isDirectory(root)) {
            errors.add("no folder assets/noirm/" + folder);
            return out;
        }
        List<Path> files = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(root)) {
            walk.filter(p -> p.toString().endsWith(".json")).forEach(files::add);
        } catch (IOException e) {
            errors.add(folder + ": " + e.getMessage());
            return out;
        }
        for (Path file : files) {
            String id = root.relativize(file).toString().replace('\\', '/');
            id = id.substring(0, id.length() - ".json".length());
            try (Reader reader = Files.newBufferedReader(file)) {
                JsonElement json = JsonParser.parseReader(reader);
                String name = id;
                codec.parse(JsonOps.INSTANCE, json).resultOrPartial(e -> errors.add(folder + "/" + name + ": " + e))
                        .ifPresent(v -> out.put(name, v));
            } catch (Exception e) {
                errors.add(folder + "/" + id + ": " + e.getMessage());
            }
        }
        return out;
    }
}
