package com.noirm.jiraiya;

import com.noirm.master.ApprenticeRecord;
import com.noirm.player.ShinobiData;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Writing his novel with him (wave "Jiraiya", design B). Four chapters ask how the hero of his book behaves (the
 * {@code novel_2/6/9/12} choice steps: gallant, comic or tragic). After the chapters "hair", "stillness" and
 * "title_page" he gives you the book so far: a written book with your choices and your real deeds. Carried, its main
 * tone helps a little: gallant {@link #GALLANT_KNOCKBACK} knockback resistance, comic {@link #COMIC_LUCK} luck, tragic
 * {@link #TRAGIC_DAMAGE}× damage under {@link #TRAGIC_HEALTH} of your health. Kakashi loves it as a gift.
 */
@Mod.EventBusSubscriber(modid = com.noirm.Noirm.MOD_ID)
public final class JiraiyaNovel {
    public static final String TAG = "NoirmNovel";
    public static final List<String> CHAPTERS = List.of("novel_2", "novel_6", "novel_9", "novel_12");
    public static final List<String> TONES = List.of("gallant", "comic", "tragic");
    public static final float GALLANT_KNOCKBACK = 0.1f, COMIC_LUCK = 1f, TRAGIC_DAMAGE = 1.1f, TRAGIC_HEALTH = 0.3f;
    private static final UUID GALLANT_ID = UUID.fromString("3b7a2e9c-4c1d-4f0a-9e55-0a1b2c3d4e51");
    private static final UUID COMIC_ID = UUID.fromString("3b7a2e9c-4c1d-4f0a-9e55-0a1b2c3d4e52");

    private JiraiyaNovel() {}

    /** The tone you chose most (ties: the latest chapter's), or "" if none yet. */
    public static String mainTone(ApprenticeRecord rec) {
        int[] count = new int[TONES.size()];
        String last = "";
        for (String chapter : CHAPTERS) {
            int i = TONES.indexOf(rec.flag(chapter));
            if (i >= 0) {
                count[i]++;
                last = TONES.get(i);
            }
        }
        String best = last;
        int bestCount = last.isEmpty() ? 0 : count[TONES.indexOf(last)];
        for (int i = 0; i < TONES.size(); i++) {
            if (count[i] > bestCount) {
                best = TONES.get(i);
                bestCount = count[i];
            }
        }
        return best;
    }

    static void onArcFinished(ServerPlayer player, ShinobiData data, ApprenticeRecord rec, String arc) {
        if (!List.of("hair", "stillness", "title_page").contains(arc)) {
            return;
        }
        ItemStack book = book(player, rec, "title_page".equals(arc));
        Jiraiya.give(player, book);
        Jiraiya.say(player, "novel_given." + arc);
    }

    /** The novel so far: a page per chapter you've told him about, a page of your deeds, his last word. */
    public static ItemStack book(ServerPlayer player, ApprenticeRecord rec, boolean finished) {
        List<Component> pages = new ArrayList<>();
        String name = com.noirm.creator.NinjaNames.of(player);
        pages.add(Component.translatable("novel.noirm.jiraiya.opening", name));
        for (String chapter : CHAPTERS) {
            String tone = rec.flag(chapter);
            if (TONES.contains(tone)) {
                pages.add(Component.translatable("novel.noirm.jiraiya." + chapter + "." + tone, name));
            }
        }
        int kills = player.getStats().getValue(Stats.CUSTOM.get(Stats.MOB_KILLS));
        int deaths = player.getStats().getValue(Stats.CUSTOM.get(Stats.DEATHS));
        long days = com.noirm.master.Apprentices.day(player.level());
        pages.add(Component.translatable("novel.noirm.jiraiya.deeds", name, kills, deaths, days));
        pages.add(Component.translatable(finished ? "novel.noirm.jiraiya.ending" : "novel.noirm.jiraiya.to_be_continued", name));
        String title = (finished ? "The Tale of " : "Draft: ") + name;
        ItemStack book = ToadLetters.book(title, pages);
        book.getOrCreateTag().putString(TAG, mainTone(rec));
        book.getOrCreateTag().putBoolean(TAG + "Done", finished);
        return book;
    }

    public static boolean isNovel(ItemStack stack) {
        return stack.is(Items.WRITTEN_BOOK) && stack.hasTag() && stack.getTag().contains(TAG);
    }

    public static String toneOf(ItemStack stack) {
        return isNovel(stack) ? stack.getTag().getString(TAG) : "";
    }

    /** The tone of a novel this player carries ("" if none). */
    public static String carried(Player player) {
        for (ItemStack s : player.getInventory().items) {
            String tone = toneOf(s);
            if (!tone.isEmpty()) {
                return tone;
            }
        }
        return toneOf(player.getOffhandItem());
    }

    /** Kakashi loves a Jiraiya novel (the framework's taste override). */
    public static Integer taste(ResourceLocation master, ItemStack stack) {
        return isNovel(stack) && "kakashi".equals(master.getPath()) ? 2 : null;
    }

    /** Every few seconds: the carried novel's passive (attribute modifiers, kept in step). */
    public static void tick(ServerPlayer player) {
        String tone = carried(player);
        set(player.getAttribute(Attributes.KNOCKBACK_RESISTANCE), GALLANT_ID, "gallant".equals(tone) ? GALLANT_KNOCKBACK : 0f);
        set(player.getAttribute(Attributes.LUCK), COMIC_ID, "comic".equals(tone) ? COMIC_LUCK : 0f);
    }

    private static void set(AttributeInstance attribute, UUID id, float amount) {
        if (attribute == null) {
            return;
        }
        AttributeModifier current = attribute.getModifier(id);
        if (current != null && current.getAmount() == amount) {
            return;
        }
        attribute.removeModifier(id);
        if (amount != 0f) {
            attribute.addTransientModifier(new AttributeModifier(id, "noirm_novel", amount, AttributeModifier.Operation.ADDITION));
        }
    }

    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        if (event.getSource().getEntity() instanceof Player attacker && !attacker.level().isClientSide()
                && attacker.getHealth() < attacker.getMaxHealth() * TRAGIC_HEALTH && "tragic".equals(carried(attacker))) {
            event.setAmount(event.getAmount() * TRAGIC_DAMAGE);
        }
    }
}
