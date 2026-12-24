package com.noirm.creator;

import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;

/** The name you go by in the world: your clan's, then your own ("Nara Haruto"). Without one it is your account's. */
public final class NinjaNames {
    public static final int LONGEST = 16;
    private static final String[] MEN = {"Akihiro", "Arata", "Daichi", "Daisuke", "Eiji", "Fumio", "Genta", "Hajime", "Haru", "Haruki", "Hayato", "Hiroki", "Hisoka", "Isamu",
            "Jiro", "Juro", "Kaito", "Katsu", "Kazuo", "Keiji", "Kenji", "Kenshin", "Kiyoshi", "Kohaku", "Koji", "Makoto", "Masaru", "Minoru", "Naoki", "Noboru", "Osamu", "Raiden",
            "Renji", "Riku", "Ryota", "Ryu", "Satoru", "Seiji", "Shigeru", "Shiro", "Sota", "Susumu", "Tadashi", "Taiki", "Takeshi", "Takumi", "Tetsuo", "Tomo", "Toru", "Tsubasa",
            "Yamato", "Yasuo", "Yori", "Yoshiro", "Yuma", "Yuto", "Zen"};
    private static final String[] WOMEN = {"Aiko", "Akane", "Akemi", "Asuka", "Aya", "Ayame", "Chiaki", "Chihiro", "Chinatsu", "Emi", "Etsuko", "Fumiko", "Hana", "Hanae", "Haruka",
            "Hikari", "Hotaru", "Izumi", "Kaede", "Kaho", "Kana", "Kanade", "Kasumi", "Kazumi", "Kiku", "Kohana", "Kotone", "Mai", "Mana", "Mayu", "Michiko", "Midori", "Mio",
            "Misaki", "Miyu", "Nanami", "Nao", "Natsuki", "Noriko", "Rei", "Reina", "Riko", "Saki", "Sayuri", "Setsuna", "Shiori", "Shizuka", "Sumire", "Suzu", "Tamaki", "Tomoe",
            "Tsubaki", "Umeko", "Yoko", "Yui", "Yukari", "Yumi", "Yuna"};

    private NinjaNames() {}

    public static String random(RandomSource random, boolean woman) {
        String[] from = woman ? WOMEN : MEN;
        return from[random.nextInt(from.length)];
    }

    /** Letters, spaces, hyphens and apostrophes; no longer than {@link #LONGEST}; "" when nothing is left. */
    public static String clean(String name) {
        StringBuilder out = new StringBuilder();
        name.codePoints().filter(c -> Character.isLetter(c) || c == ' ' || c == '-' || c == '\'').limit(LONGEST).forEach(out::appendCodePoint);
        return out.toString().strip().replaceAll(" {2,}", " ");
    }

    /** "Nara Haruto", or "" for someone who never chose a name. */
    public static String full(ShinobiData data) {
        String own = data.creator().name();
        if (own.isEmpty()) {
            return "";
        }
        String clan = data.identity().clanName();
        return clan == null || clan.isEmpty() ? own : clan + " " + own;
    }

    /** What friends call them: the name without the clan's. */
    public static String first(Player player) {
        String own = ShinobiCapability.get(player).map(d -> d.creator().name()).orElse("");
        return own.isEmpty() ? player.getGameProfile().getName() : own;
    }

    /** What to call a player: their ninja name, or their account's. */
    public static String of(Player player) {
        String full = ShinobiCapability.get(player).map(d -> player.level().isClientSide() && !d.creator().shown().isEmpty() ? d.creator().shown() : full(d)).orElse("");
        return full.isEmpty() ? player.getGameProfile().getName() : full;
    }
}
