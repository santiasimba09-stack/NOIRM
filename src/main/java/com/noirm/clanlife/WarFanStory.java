package com.noirm.clanlife;

import com.noirm.bounty.NinjaClass;
import com.noirm.entity.SparringNinja;
import com.noirm.heart.Asks;
import com.noirm.heart.Heart;
import com.noirm.living.Lineage;
import com.noirm.living.news.NewsTier;
import com.noirm.living.news.WorldNews;
import com.noirm.vfx.Vfx;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * How the clan's war fan becomes yours: the head of the Uchiha wants to see your strength with their own eyes, then sends
 * you after a scroll that was stolen from the clan; bring it back and the fan is a gift. It is never sold.
 */
@Mod.EventBusSubscriber(modid = com.noirm.Noirm.MOD_ID)
public final class WarFanStory {
    /** 0 nothing, 1 beat the head in a spar, 2 after the scroll, 3 has it, 4 the fan was given. */
    private static final String STAGE = "FanStage", SCROLL = "FanScroll", THIEF = "NoirmScrollThief";
    private static final int REST_DAYS = 1, AGAIN_DAYS = 7;

    private WarFanStory() {}

    public static int stage(ServerPlayer player) {
        return ClanDeeds.of(player).getInt(STAGE);
    }

    /** Puts the story at {@code stage} (command and tests); at 4 the fan is in your hands. */
    public static void setStage(ServerPlayer player, int stage) {
        CompoundTag deeds = ClanDeeds.of(player);
        deeds.putInt(STAGE, stage);
        deeds.remove(SCROLL);
        deeds.remove("FanRest");
        if (stage == 2) {
            CompoundTag scroll = new CompoundTag();
            scroll.putInt("X", player.getBlockX() + 60);
            scroll.putInt("Z", player.getBlockZ());
            deeds.put(SCROLL, scroll);
        } else if (stage == 4) {
            hand(player);
        }
    }

    static void head(ServerPlayer player, SparringNinja head, ClanGrounds.Grounds grounds) {
        CompoundTag deeds = ClanDeeds.of(player);
        long day = ClanDeeds.day(player);
        if (!Lineage.clans(player).contains(ClanGrounds.UCHIHA)) {
            ClanPeople.say(player, head, "clan.noirm.head_uchiha.stranger." + player.getRandom().nextInt(2));
            return;
        }
        switch (stage(player)) {
            case 0 -> {
                if (day < deeds.getLong("FanRest")) {
                    ClanPeople.say(player, head, "clan.noirm.head_uchiha.tomorrow");
                    return;
                }
                Asks.ask(player, Asks.Mood.UCHIHA, head.getDisplayName(), List.of(Component.translatable("clan.noirm.head_uchiha.1"), Component.translatable("clan.noirm.head_uchiha.2"), Component.translatable("clan.noirm.head_uchiha.3")),
                        List.of(Component.translatable("clan.noirm.head_uchiha.fight"), Component.translatable("clan.noirm.not_now")), answer -> {
                            if (answer == 0) {
                                Spar.start(player, head, won -> {
                                    if (won) {
                                        deeds.putInt(STAGE, 1);
                                        ClanPeople.say(player, head, "clan.noirm.head_uchiha.beaten");
                                    } else {
                                        deeds.putLong("FanRest", day + REST_DAYS);
                                        ClanPeople.say(player, head, "clan.noirm.head_uchiha.not_yet");
                                    }
                                });
                            }
                        });
            }
            case 1 -> Asks.ask(player, Asks.Mood.UCHIHA, head.getDisplayName(), List.of(Component.translatable("clan.noirm.head_uchiha.scroll.1"), Component.translatable("clan.noirm.head_uchiha.scroll.2")),
                    List.of(Component.translatable("clan.noirm.head_uchiha.go"), Component.translatable("clan.noirm.not_now")), answer -> {
                        if (answer == 0) {
                            double a = player.getRandom().nextDouble() * Math.PI * 2, far = 130 + player.getRandom().nextInt(90);
                            CompoundTag scroll = new CompoundTag();
                            scroll.putInt("X", grounds.centre.getX() + (int) (Math.cos(a) * far));
                            scroll.putInt("Z", grounds.centre.getZ() + (int) (Math.sin(a) * far));
                            deeds.put(SCROLL, scroll);
                            deeds.putInt(STAGE, 2);
                            ClanPeople.say(player, head, "clan.noirm.head_uchiha.trail", scroll.getInt("X"), scroll.getInt("Z"));
                        }
                    });
            case 2 -> {
                CompoundTag scroll = deeds.getCompound(SCROLL);
                if (scroll.getBoolean("Out") && day > scroll.getLong("Day") + 2) { // the trail went cold: another one
                    deeds.putInt(STAGE, 1);
                    head(player, head, grounds);
                    return;
                }
                ClanPeople.say(player, head, "clan.noirm.head_uchiha.trail", scroll.getInt("X"), scroll.getInt("Z"));
            }
            case 3 -> give(player, head);
            default -> {
                boolean has = player.getInventory().contains(new ItemStack(ClanRegistry.WAR_FAN.get()));
                if (!has && day >= deeds.getLong("FanAgain")) {
                    ClanPeople.say(player, head, "clan.noirm.head_uchiha.lost_it");
                    hand(player);
                    deeds.putLong("FanAgain", day + AGAIN_DAYS);
                } else {
                    ClanPeople.say(player, head, "clan.noirm.head_uchiha.proud." + player.getRandom().nextInt(3));
                }
            }
        }
    }

    private static void give(ServerPlayer player, SparringNinja head) {
        CompoundTag deeds = ClanDeeds.of(player);
        Asks.ask(player, Asks.Mood.UCHIHA, head.getDisplayName(), List.of(Component.translatable("clan.noirm.head_uchiha.gift.1"), Component.translatable("clan.noirm.head_uchiha.gift.2"), Component.translatable("clan.noirm.head_uchiha.gift.3")),
                List.of(Component.translatable("clan.noirm.head_uchiha.bow")), answer -> {
                    if (stage(player) != 3) {
                        return;
                    }
                    deeds.putInt(STAGE, 4);
                    deeds.putLong("FanAgain", ClanDeeds.day(player) + AGAIN_DAYS);
                    hand(player);
                    Heart.love(player, 5f, "clan_gift");
                    WorldNews.tell(player, NewsTier.REGIONAL, "clan.noirm.news.fan", player.getDisplayName());
                });
    }

    private static void hand(ServerPlayer player) {
        player.getInventory().placeItemBackInInventory(new ItemStack(ClanRegistry.WAR_FAN.get()));
        ServerLevel level = player.serverLevel();
        level.playSound(null, player.blockPosition(), SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 1f, 0.8f);
        Vfx.burst(level, Vfx.glow(0xFFB070, 0xC02020, 0.3f, 0.05f, 30), player.position().add(0, 1.2, 0), 18, 0.6, 0.04);
    }

    // ================================================================ the thief and the two who ride with them

    @SubscribeEvent
    public static void scrollTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player.tickCount % 20 != 9 || stage(player) != 2) {
            return;
        }
        CompoundTag scroll = ClanDeeds.of(player).getCompound(SCROLL);
        ServerLevel level = player.serverLevel();
        BlockPos at = new BlockPos(scroll.getInt("X"), player.getBlockY(), scroll.getInt("Z"));
        if (scroll.getBoolean("Out") || Math.sqrt(at.distSqr(player.blockPosition())) > 48) {
            return;
        }
        BlockPos ground = ClanPeople.surface(level, at);
        if (ground == null) {
            return;
        }
        float strength = Mth.clamp(NinjaClass.power(player) * 0.85f, 25f, 200f);
        for (int i = 0; i < 3; i++) {
            BlockPos spot = ClanPeople.surface(level, ground.offset(i * 2 - 2, 0, i % 2));
            SparringNinja n = ClanPeople.make(level, null, spot, i == 1 ? strength : strength * 0.5f);
            if (n != null) {
                n.setCustomName(Component.translatable(i == 1 ? "clan.noirm.name.scroll_thief" : "clan.noirm.name.scroll_guard"));
                n.setPersistenceRequired();
                if (i == 1) {
                    n.getPersistentData().putUUID(THIEF, player.getUUID());
                }
                level.addFreshEntity(n);
                n.setTarget(player);
            }
        }
        scroll.putBoolean("Out", true);
        scroll.putLong("Day", ClanDeeds.day(player));
    }

    @SubscribeEvent
    public static void thiefFalls(LivingDeathEvent event) {
        if (event.getEntity() instanceof SparringNinja n && !n.level().isClientSide()) {
            thiefBeaten(n);
        }
    }

    /** The one with the scroll is beaten (or gave up): whoever was after it has it. */
    public static void thiefBeaten(SparringNinja n) {
        if (!n.getPersistentData().hasUUID(THIEF) || !(n.level().getPlayerByUUID(n.getPersistentData().getUUID(THIEF)) instanceof ServerPlayer player) || stage(player) != 2) {
            return;
        }
        n.getPersistentData().remove(THIEF);
        ClanDeeds.of(player).putInt(STAGE, 3);
        ClanDeeds.of(player).remove(SCROLL);
        player.level().playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.2f, 0.7f);
        player.sendSystemMessage(Component.translatable("clan.noirm.scroll.found").withStyle(ChatFormatting.GOLD));
    }
}
