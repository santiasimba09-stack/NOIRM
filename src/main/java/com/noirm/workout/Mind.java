package com.noirm.workout;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

/**
 * Training for the hands and the head (docs/WAVE_TRAINING.md): hand seals faster and faster, listening with the eyes covered, catching leaves, seeing which thing moved, small shogi.
 * The games run on the player's screen (client/workout/mind); here it is said when one began, and the score is turned into experience, never more than the time it took allows.
 */
public final class Mind {
    /** What a game teaches; {@code full}: a very good score; {@code pace}: the most points a second anybody can make. */
    public record Game(String id, Map<String, Float> train, int full, float pace, String pose) {}

    public static final List<Game> GAMES = List.of(
            new Game("seals", Map.of("seals", 1f, "control", 0.6f), 60, 4f, "seals"),
            new Game("listen", Map.of("perception", 1f, "willpower", 0.3f), 20, 1f, "listen"),
            new Game("leaves", Map.of("perception", 0.6f, "speed", 0.5f, "taijutsu", 0.15f), 60, 4f, "leaves"),
            new Game("mat", Map.of("perception", 1.1f), 12, 0.4f, "sit"),
            new Game("shogi", Map.of("perception", 0.8f, "willpower", 0.5f, "control", 0.5f), 10, 1f, "sit"));
    /** Experience for a full score. */
    private static final float WORTH = 60f;

    private record Began(String game, long at) {}

    private static final Map<UUID, Began> AT = new java.util.HashMap<>();

    private Mind() {}

    public static Game game(String id) {
        for (Game g : GAMES) {
            if (g.id.equals(id)) {
                return g;
            }
        }
        return null;
    }

    public static void begin(ServerPlayer player, String id) {
        Game g = game(id);
        if (g == null || Workouts.of(player) != null) {
            return;
        }
        AT.put(player.getUUID(), new Began(id, player.level().getGameTime()));
        show(player, g);
    }

    /** The others see them at it (told again by the client's own calls every few seconds). */
    static void show(ServerPlayer player, Game g) {
        GymPackets.showNear(player, new GymPackets.Show(player.getId(), g.pose, "", 0f, player.getYRot(), g.id.equals("seals") ? 1f / 48f : 1f / 80f));
    }

    static void goesOn(ServerPlayer player) {
        Began b = AT.get(player.getUUID());
        if (b != null) {
            show(player, game(b.game));
        }
    }

    /** It is over with {@code score} points; below 0: given up, nothing. Public for tests. */
    public static float finish(ServerPlayer player, int score) {
        Began b = AT.remove(player.getUUID());
        if (b == null) {
            return 0f;
        }
        GymPackets.showNear(player, new GymPackets.Show(player.getId(), "", "", 0f));
        Game g = game(b.game);
        Body body = Body.of(player);
        float seconds = (player.level().getGameTime() - b.at) / 20f;
        int most = (int) (seconds * g.pace) + 1;
        if (body == null || score <= 0 || g.id.equals("shogi") && seconds < 20) {
            return 0f;
        }
        score = Math.min(score, most);
        float part = Mth.clamp(score / (float) g.full, 0f, 1.6f);
        float worth = WORTH * part * (Books.read(body, "eyes") && g.train.containsKey("perception") ? 1.2f : 1f) * (1f + Multipliers.company(player));
        g.train.forEach((what, share) -> Gains.work(player, what, worth * share));
        String key = "mind_" + g.id;
        if (g.id.equals("shogi")) {
            body.add("shogi_level", body.count("shogi_level") == 0 ? 2 : body.count("shogi_level") < 10 && score >= body.count("shogi_level") ? 1 : 0);
        } else if (body.best(key, score) && score > g.full / 4) {
            Journal.record(player, key, score);
        }
        if (score >= g.full / 3) {
            Programme.did(player, body, key, 1);
        }
        Journal.came(player, body);
        return worth;
    }

    public static void gone(Player player) {
        AT.remove(player.getUUID());
    }

    static Component name(String id) {
        return Component.translatable("mind.noirm." + id);
    }
}
