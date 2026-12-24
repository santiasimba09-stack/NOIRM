package com.noirm.creator;

import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * What you want from your life. It gives you a name people know you by, on your card and in talk; the long road to it is for a later
 * wave. New ones go at the end. Words: {@code dream.noirm.<id>}, {@code .title} and {@code .words}.
 */
public final class Dreams {
    public static final List<String> ALL = List.of("kage", "strongest", "revenge", "peace", "knowledge", "family", "freedom", "riches", "shield");

    private Dreams() {}

    public static boolean known(String id) {
        return ALL.contains(id);
    }

    public static Component title(String id) {
        return Component.translatable("dream.noirm." + id + ".title");
    }
}
