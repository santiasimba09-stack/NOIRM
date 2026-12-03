package com.noirm.jiraiya;

import com.noirm.entity.MasterNinja;
import com.noirm.master.ApprenticeRecord;
import com.noirm.master.Apprentices;
import com.noirm.master.MasterData;
import com.noirm.master.MasterRoaming;
import com.noirm.master.MasterWorld;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import com.noirm.summon.Summons;
import com.noirm.summon.Toad;
import com.noirm.world.event.WorldEvents;
import com.noirm.world.hunt.HunterSquads;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The spy network's toad letters (wave "Jiraiya", design A): a little messenger toad hops up and leaves you a letter
 * (a written book you can keep) with what Jiraiya's informants saw in the real world:
 * <ul>
 *   <li>hunters on your trail (sent the moment a hunter squad's scout reports, before the ambush);</li>
 *   <li>the war front, if there's a war on: how far, which way;</li>
 *   <li>where the other canon masters are (once the spy-network chapter is done);</li>
 *   <li>otherwise a bit of gossip.</li>
 * </ul>
 * How often: once his pupil, a hint every {@link #HINT_DAYS} days; at the disciple tier every {@link #DISCIPLE_DAYS};
 * after the spy-network chapter, every day.
 */
public final class ToadLetters {
    public static final int HINT_DAYS = 3, DISCIPLE_DAYS = 2, NETWORK_DAYS = 1;
    public static final int GOSSIP = 6;

    private ToadLetters() {}

    /** Days between letters for this pupil (0 = none: not his pupil). */
    public static int interval(ShinobiData data, ApprenticeRecord rec) {
        if (!data.masters().passed(Jiraiya.ID.toString())) {
            return 0;
        }
        if (rec.arcsDone.contains("spy_network")) {
            return NETWORK_DAYS;
        }
        return Apprentices.tier(rec.bond) >= Apprentices.DISCIPLE ? DISCIPLE_DAYS : HINT_DAYS;
    }

    static void tick(ServerPlayer player, ShinobiData data, ApprenticeRecord rec) {
        int every = interval(data, rec);
        if (every <= 0) {
            return;
        }
        long today = Apprentices.day(player.level());
        if (!rec.flags.containsKey("letter_day")) {
            rec.setFlag("letter_day", today); // the first one comes after a full interval
            return;
        }
        if (today - rec.flagInt("letter_day") >= every) {
            rec.setFlag("letter_day", today);
            send(player, compose(player, rec, rec.arcsDone.contains("spy_network")));
            data.markDirty();
        }
    }

    /** What the informants say right now. */
    public static List<Component> compose(ServerPlayer player, ApprenticeRecord rec, boolean network) {
        List<Component> lines = new ArrayList<>();
        BlockPos here = player.blockPosition();
        HunterSquads.Hunt hunt = HunterSquads.hunt(player);
        if (hunt != null) {
            lines.add(Component.translatable("letter.noirm.jiraiya.hunted"));
        }
        if (WorldEvents.current() != WorldEvents.Kind.NONE) {
            BlockPos front = WorldEvents.get(player.getServer()).front();
            lines.add(Component.translatable("letter.noirm.jiraiya.war", (int) Math.sqrt(front.distSqr(here)), MasterRoaming.compass(here, front)));
        }
        if (network) {
            MasterWorld world = MasterWorld.of(player.getServer());
            for (ResourceLocation id : MasterData.all().keySet()) {
                if (id.equals(Jiraiya.ID) || !Apprentices.isCanon(MasterData.get(id))) {
                    continue;
                }
                MasterNinja body = MasterRoaming.body(player.serverLevel(), id);
                Component name = Component.translatable(MasterData.get(id).name());
                if (body != null) {
                    lines.add(Component.translatable("letter.noirm.jiraiya.master_seen", name, (int) body.distanceTo(player),
                            MasterRoaming.compass(here, body.blockPosition())));
                } else if (world.isDead(id, Apprentices.day(player.level()))) {
                    lines.add(Component.translatable("letter.noirm.jiraiya.master_gone", name));
                } else {
                    BlockPos stone = world.nearestStone(here, 3000);
                    if (stone != null) {
                        lines.add(Component.translatable("letter.noirm.jiraiya.master_haunt", name, (int) Math.sqrt(stone.distSqr(here)),
                                MasterRoaming.compass(here, stone)));
                    }
                }
            }
        }
        if (lines.isEmpty() || lines.size() < 2 && player.getRandom().nextBoolean()) {
            lines.add(Component.translatable("letter.noirm.jiraiya.gossip." + (1 + player.getRandom().nextInt(GOSSIP))));
        }
        return lines;
    }

    /** A hunter squad's scout reported on {@code player}: a warning before they strike (Jiraiya's pupils only). */
    public static void warnAmbush(ServerPlayer player) {
        boolean pupil = com.noirm.player.ShinobiCapability.get(player).map(d -> d.masters().passed(Jiraiya.ID.toString())).orElse(false);
        if (!pupil) {
            return;
        }
        player.sendSystemMessage(Component.translatable("message.noirm.letter.ambush").withStyle(ChatFormatting.GOLD));
        send(player, List.of(Component.translatable("letter.noirm.jiraiya.ambush")));
    }

    /** A messenger toad hops up and leaves the letter. */
    public static ItemStack send(ServerPlayer player, List<Component> lines) {
        ItemStack book = book("Toad Letter", lines);
        Jiraiya.give(player, book);
        Toad toad = NoirmEntities.MYOBOKU_TOAD.get().create(player.serverLevel());
        if (toad != null) {
            Vec3 at = Summons.besideOwner(player, 2);
            toad.moveTo(at.x, at.y, at.z, player.getYRot() + 180f, 0f);
            toad.setupSummon(player, Toad.Kind.MESSENGER.id(), 100);
            player.serverLevel().addFreshEntity(toad);
            Summons.smoke(player.serverLevel(), toad);
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.FROG_AMBIENT, SoundSource.NEUTRAL, 1f, 1.4f);
        player.sendSystemMessage(Component.translatable("message.noirm.letter.arrived").withStyle(ChatFormatting.GREEN));
        return book;
    }

    /** A written book signed by Jiraiya: the lines, a few per page. */
    public static ItemStack book(String title, List<Component> lines) {
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag tag = book.getOrCreateTag();
        tag.putString("title", title.length() > 32 ? title.substring(0, 32) : title);
        tag.putString("author", "Jiraiya");
        tag.putBoolean("resolved", true);
        ListTag pages = new ListTag();
        MutableComponent page = Component.empty();
        int onPage = 0;
        for (Component line : lines) {
            if (onPage == 2) {
                pages.add(StringTag.valueOf(Component.Serializer.toJson(page)));
                page = Component.empty();
                onPage = 0;
            }
            if (onPage > 0) {
                page.append("\n\n");
            }
            page.append(line);
            onPage++;
        }
        pages.add(StringTag.valueOf(Component.Serializer.toJson(page)));
        tag.put("pages", pages);
        return book;
    }
}
