package com.noirm.dojutsu;

import java.util.Locale;

/**
 * Which eye. Canon keeps the two eyes apart: Obito's right Kamui and Kakashi's left one work differently
 * (ch. 597), an implanted eye sits on one side (Kakashi's left), and strain can blind one eye before the other.
 */
public enum EyeSide {
    LEFT, RIGHT;

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public EyeSide other() {
        return this == LEFT ? RIGHT : LEFT;
    }

    public static EyeSide byKey(String key) {
        return "right".equals(key) ? RIGHT : LEFT;
    }
}
