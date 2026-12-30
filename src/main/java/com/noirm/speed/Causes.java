package com.noirm.speed;

import net.minecraftforge.fml.ModList;

import java.util.HashMap;
import java.util.Map;

/**
 * Turns what a thread was doing into a cause a player understands: a system of ours, a part of the game, or another mod. The key
 * is a lang key's end ({@code speed.noirm.cause.<key>}), or {@code mod:<name>} for somebody else's mod.
 */
public final class Causes {
    /** Our packages: the longest match wins. */
    private static final String[][] OURS = {
            {"com.noirm.world.lands", "land"}, {"com.noirm.world.village", "villages"}, {"com.noirm.world.hidden", "villages"},
            {"com.noirm.world.ground", "ground"}, {"com.noirm.world.Destruction", "ground"}, {"com.noirm.world", "world_life"},
            {"com.noirm.run", "world_life"}, {"com.noirm.living", "world_life"}, {"com.noirm.clanlife", "clans"}, {"com.noirm.clan", "clans"},
            {"com.noirm.entity", "ninjas"}, {"com.noirm.ally", "ninjas"}, {"com.noirm.combat", "fight"}, {"com.noirm.jutsu", "jutsu"},
            {"com.noirm.vfx", "jutsu"}, {"com.noirm.dojutsu", "eyes"}, {"com.noirm.rinnegan", "eyes"}, {"com.noirm.creator", "creator"},
            {"com.noirm.client.creator", "creator"}, {"com.noirm.client.anim", "ninja_draw"}, {"com.noirm.client.HairLayer", "ninja_draw"},
            {"com.noirm.client.DrapeLayer", "ninja_draw"}, {"com.noirm.client.LiveSkin", "skins"}, {"com.noirm.client.NinjaSkins", "skins"},
            {"com.noirm.client.PlayerSkins", "skins"}, {"com.noirm.client.SkinComposer", "skins"}, {"com.noirm.client.vfx", "jutsu_draw"},
            {"com.noirm.client", "hud"}, {"com.noirm", "noirm"}};
    /** Marks of the game itself, looked for from the innermost call outward; both official and in-game method names. */
    private static final String[][] GAME = {
            {"net.minecraft.world.level.chunk.storage", "saving"}, {"net.minecraft.world.level.levelgen", "land"},
            {"net.minecraft.world.level.pathfinder", "paths"}, {"net.minecraft.world.level.lighting", "light"},
            {"net.minecraft.server.level.ServerChunkCache", "waiting_land"}, {"net.minecraft.server.packs", "loading"},
            {"net.minecraft.client.renderer.chunk", "land_draw"}, {"me.jellysquid", "land_draw"}, {"org.embeddedt", "land_draw"},
            {"org.lwjgl.glfw", "graphics"}, {"net.irisshaders", "shaders"}, {"net.coderbot", "shaders"}, {"net.minecraft.client.particle", "particles"},
            {"net.minecraft.client.renderer.entity", "mob_draw"}, {"net.minecraft.client.renderer.blockentity", "mob_draw"},
            {"net.minecraft.client.renderer.texture", "textures"}, {"net.minecraft.client.gui", "hud"},
            {"net.minecraft.world.entity", "mobs"}, {"net.minecraft.world.level.block.entity", "machines"}};
    private static final Map<String, String> MODS = new HashMap<>();

    private Causes() {}

    /** {key, where}: {@code where} is the innermost call that says it, for the log. */
    public static String[] of(StackTraceElement[] stack) {
        String game = null, gameWhere = "";
        for (StackTraceElement frame : stack) {
            String name = frame.getClassName();
            if (name.startsWith("com.noirm.")) {
                if (name.startsWith("com.noirm.mixin") || name.startsWith("com.noirm.speed")) {
                    continue;
                }
                // waiting for land that somebody of ours asked for is still ours: that is what has to change
                String key = match(OURS, name);
                return new String[] {key, short_(frame) + (game == null ? "" : " > " + game)};
            }
            if (game == null) {
                String key = match(GAME, name);
                if (key == null && !name.startsWith("net.minecraft") && !name.startsWith("java") && !name.startsWith("jdk") && !name.startsWith("sun")
                        && !name.startsWith("com.mojang") && !name.startsWith("it.unimi") && !name.startsWith("org.lwjgl") && !name.startsWith("net.minecraftforge")
                        && !name.startsWith("org.") && !name.startsWith("com.google")) {
                    String mod = mod(name);
                    key = mod == null ? null : "mod:" + mod;
                }
                if (key != null) {
                    game = key;
                    gameWhere = short_(frame);
                }
            }
        }
        if (game != null) {
            return new String[] {game, gameWhere};
        }
        return new String[] {"game", stack.length == 0 ? "" : short_(stack[Math.min(stack.length - 1, 3)])};
    }

    private static String match(String[][] table, String name) {
        String best = null;
        int length = 0;
        for (String[] row : table) {
            if (row[0].length() > length && name.startsWith(row[0])) {
                best = row[1];
                length = row[0].length();
            }
        }
        return best;
    }

    private static String short_(StackTraceElement frame) {
        String name = frame.getClassName();
        return name.substring(name.lastIndexOf('.') + 1) + "." + frame.getMethodName() + ":" + frame.getLineNumber();
    }

    /** The mod a class comes from, by name, or null. */
    private static String mod(String className) {
        return MODS.computeIfAbsent(className, name -> {
            try {
                Class<?> type = Class.forName(name, false, Causes.class.getClassLoader());
                String module = type.getModule().getName();
                if (module != null) {
                    return ModList.get().getModContainerById(module).map(c -> c.getModInfo().getDisplayName()).orElse("");
                }
            } catch (ClassNotFoundException | LinkageError e) {
                // a class from somewhere else: no name for it
            }
            return "";
        }).isEmpty() ? null : MODS.get(className);
    }
}
