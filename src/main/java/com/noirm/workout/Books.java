package com.noirm.workout;

import com.noirm.jutsu.JutsuData;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.RegistryObject;

/**
 * Books that ninjas read between trainings. Hold the use button and read, a page every few seconds; where you stop you go on another day. Whoever reads the last page keeps what it
 * teaches: faster seals, harder hands, better sleep, a jutsu. Icons {@code tools/uigen/gen_mind_ui.py}.
 */
public final class Books {
    /** Pages a book has, and ticks a page takes. */
    public static final int PAGES = 5, PAGE = 240;
    public static final List<String> ALL = List.of("seals", "body", "breath", "eyes", "hands", "sleep", "shogi", "jutsu");
    public static final Map<String, RegistryObject<Item>> ITEMS = new LinkedHashMap<>();

    private Books() {}

    public static void register(java.util.function.BiFunction<String, Supplier<Item>, RegistryObject<Item>> register) {
        for (String id : ALL) {
            ITEMS.put(id, register.apply("book_" + id, () -> new Book(id, new Item.Properties().stacksTo(1))));
        }
    }

    /** Have they read it to the end? */
    public static boolean read(Body body, String id) {
        return body.count("read_" + id) >= PAGES;
    }

    /** A jutsu anybody could learn from a book: of a nature they have, without a clan, not known yet, the simple ones first. */
    static ResourceLocation lesson(ShinobiData data, RandomSource random) {
        List<ResourceLocation> some = new ArrayList<>();
        JutsuData.all().forEach((id, def) -> {
            boolean mine = def.nature().isPresent() && data.identity().affinity(def.nature().get()) > 0f;
            if (mine && def.nature().get().isBasic() && !data.jutsu().knows(id) && !id.getPath().startsWith("clan")) {
                some.add(id);
            }
        });
        some.sort(java.util.Comparator.comparingDouble((ResourceLocation id) -> JutsuData.get(id).chakraCost()).thenComparing(ResourceLocation::toString));
        return some.isEmpty() ? null : some.get(random.nextInt(Math.min(4, some.size())));
    }

    static final class Book extends Item {
        private final String id;

        Book(String id, Properties properties) {
            super(properties);
            this.id = id;
        }

        @Override
        public int getUseDuration(ItemStack stack) {
            return 72000;
        }

        @Override
        public UseAnim getUseAnimation(ItemStack stack) {
            return UseAnim.NONE;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            if (player instanceof ServerPlayer server) {
                Body body = Body.of(player);
                if (body != null && read(body, id)) {
                    server.displayClientMessage(Component.translatable("book.noirm.done"), true);
                    return InteractionResultHolder.pass(player.getItemInHand(hand));
                }
            }
            player.startUsingItem(hand);
            return InteractionResultHolder.consume(player.getItemInHand(hand));
        }

        @Override
        public void onUseTick(Level level, LivingEntity who, ItemStack stack, int left) {
            if (!(who instanceof ServerPlayer player)) {
                return;
            }
            Body body = Body.of(player);
            int t = getUseDuration(stack) - left;
            if (body == null) {
                return;
            }
            if (t % 40 == 0) {
                GymPackets.showNear(player, new GymPackets.Show(player.getId(), "read", "", 0f, Float.NaN, 1f / PAGE));
            }
            int page = body.count("read_" + id);
            if (t % PAGE == 1 && page < PAGES) {
                player.displayClientMessage(Component.translatable("book.noirm." + id + "." + page).withStyle(ChatFormatting.ITALIC), false);
            }
            if (t > 0 && t % PAGE == 0 && page < PAGES) {
                body.add("read_" + id, 1);
                level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.8f, 0.9f + 0.2f * level.random.nextFloat());
                Gains.work(player, "willpower", 2f);
                if (page + 1 >= PAGES) {
                    learned(player, body);
                    player.stopUsingItem();
                }
            }
        }

        @Override
        public void releaseUsing(ItemStack stack, Level level, LivingEntity who, int left) {
            if (who instanceof ServerPlayer) {
                GymPackets.showNear(who, new GymPackets.Show(who.getId(), "", "", 0f));
            }
        }

        private void learned(ServerPlayer player, Body body) {
            GymPackets.showNear(player, new GymPackets.Show(player.getId(), "", "", 0f));
            Workouts.golden(player.serverLevel(), player, 20);
            player.displayClientMessage(Component.translatable("book.noirm.learned", Component.translatable("book.noirm." + id + ".gives")).withStyle(ChatFormatting.GOLD), false);
            if (id.equals("jutsu")) {
                ShinobiCapability.get(player).ifPresent(data -> {
                    ResourceLocation jutsu = lesson(data, player.getRandom());
                    if (jutsu != null) {
                        data.jutsu().learn(jutsu, false);
                        data.jutsu().equipIfRoom(jutsu);
                        data.markDirty();
                        data.markPowersDirty();
                        player.displayClientMessage(Component.translatable("book.noirm.jutsu.taught", Component.translatable("jutsu.noirm." + jutsu.getPath().replace('/', '.'))).withStyle(ChatFormatting.GOLD), false);
                    }
                });
            }
        }

        @Override
        public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("book.noirm." + id + ".gives").withStyle(ChatFormatting.GOLD));
            lines.add(Component.translatable("book.noirm.how").withStyle(ChatFormatting.GRAY));
        }
    }
}
