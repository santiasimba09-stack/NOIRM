package com.noirm.client.workout.mind;

import net.minecraft.client.Minecraft;

/** Opens the games. */
public final class MindClient {
    private MindClient() {}

    public static void begin(String game) {
        Minecraft mc = Minecraft.getInstance();
        switch (game) {
            case "seals" -> mc.setScreen(new SealsScreen());
            case "leaves" -> mc.setScreen(new LeavesScreen());
            case "mat" -> mc.setScreen(new MatScreen());
            case "listen" -> ListenGame.begin();
            case "shogi" -> ShogiScreen.open();
            default -> {}
        }
    }
}
