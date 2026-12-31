package com.noirm.weapon;

import com.noirm.combat.CombatSystem;
import com.noirm.data.BodyMaps;
import com.noirm.sound.NoirmSounds;
import com.noirm.wear.WardrobeData;
import com.noirm.wear.WearSlot;
import com.noirm.wear.Wearables;
import net.minecraft.ChatFormatting;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Map;
import java.util.function.Supplier;

/** What the weapon keys and the forge send to the server (protocol 79). */
@Mod.EventBusSubscriber(modid = com.noirm.Noirm.MOD_ID)
public final class WeaponPackets {
    /** One key each. POUR is held; tapped, a famous weapon does its great move. */
    public enum Key { POUR, POUR_OFF, GREAT, HOOD, CLOAK, POUCH, GATHER }

    public static final double GATHER_REACH = 12;
    private static final Map<LivingEntity, Boolean> POURING = BodyMaps.weak();

    private WeaponPackets() {}

    public static int register(SimpleChannel channel, int id) {
        channel.messageBuilder(Press.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Press::encode).decoder(Press::decode).consumerMainThread(Press::handle).add();
        channel.messageBuilder(Work.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Work::encode).decoder(Work::decode).consumerMainThread(Work::handle).add();
        channel.messageBuilder(Dress.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Dress::encode).decoder(Dress::decode).consumerMainThread(Dress::handle).add();
        return id;
    }

    public record Press(Key key) {
        void encode(FriendlyByteBuf buf) {
            buf.writeEnum(key);
        }

        static Press decode(FriendlyByteBuf buf) {
            return new Press(buf.readEnum(Key.class));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            if (player != null && player.isAlive() && !player.isSpectator()) {
                press(player, key);
            }
            context.get().setPacketHandled(true);
        }
    }

    public record Work(int slot, float heat, float hammer, float cool) {
        void encode(FriendlyByteBuf buf) {
            buf.writeByte(slot);
            buf.writeFloat(heat);
            buf.writeFloat(hammer);
            buf.writeFloat(cool);
        }

        static Work decode(FriendlyByteBuf buf) {
            return new Work(buf.readByte(), buf.readFloat(), buf.readFloat(), buf.readFloat());
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            if (player != null && !Float.isNaN(heat + hammer + cool)) {
                Smithing.forge(player, slot, heat, hammer, cool);
            }
            context.get().setPacketHandled(true);
        }
    }

    public record Dress(int slot, int wrap, int guard, int cord, String engraving) {
        void encode(FriendlyByteBuf buf) {
            buf.writeByte(slot);
            buf.writeInt(wrap);
            buf.writeInt(guard);
            buf.writeInt(cord);
            buf.writeUtf(engraving, 64);
        }

        static Dress decode(FriendlyByteBuf buf) {
            return new Dress(buf.readByte(), buf.readInt(), buf.readInt(), buf.readInt(), buf.readUtf(64));
        }

        void handle(Supplier<NetworkEvent.Context> context) {
            ServerPlayer player = context.get().getSender();
            if (player != null) {
                Smithing.dress(player, slot, new int[] {wrap, guard, cord}, engraving);
            }
            context.get().setPacketHandled(true);
        }
    }

    // ------------------------------------------------------------------ what the keys do

    public static void press(ServerPlayer player, Key key) {
        switch (key) {
            case POUR -> POURING.put(player, true);
            case POUR_OFF -> POURING.remove(player);
            case GREAT -> FamousMoves.great(player, player.getMainHandItem());
            case HOOD -> {
                for (WearSlot slot : new WearSlot[] {WearSlot.CLOAK, WearSlot.TOP, WearSlot.NECK}) {
                    if (Wearables.turns(Wearables.worn(player, slot))) {
                        Wearables.adjust(player, slot, -1f);
                        return;
                    }
                }
                say(player, "message.noirm.key.no_hood");
            }
            case CLOAK -> throwOff(player);
            case POUCH -> pouch(player);
            case GATHER -> gather(player);
        }
    }

    private static void say(ServerPlayer player, String key) {
        player.displayClientMessage(Component.translatable(key).withStyle(ChatFormatting.GRAY), true);
    }

    /** The cloak flies off behind you: it lies there until you fetch it. */
    static void throwOff(ServerPlayer player) {
        WardrobeData data = Wearables.of(player);
        ItemStack cloak = data == null ? ItemStack.EMPTY : data.get(WearSlot.CLOAK);
        if (cloak.isEmpty()) {
            say(player, "message.noirm.key.no_cloak");
            return;
        }
        data.set(WearSlot.CLOAK, ItemStack.EMPTY);
        Vec3 back = Vec3.directionFromRotation(0, player.getYRot()).scale(-0.35);
        ItemEntity thrown = new ItemEntity(player.level(), player.getX(), player.getY() + 1.4, player.getZ(), cloak.copy(), back.x, 0.32, back.z);
        thrown.setPickUpDelay(40);
        thrown.setExtendedLifetime();
        player.level().addFreshEntity(thrown);
        player.level().playSound(null, player.blockPosition(), NoirmSounds.WEAPON_FAN_GUST.get(), player.getSoundSource(), 0.7f, 1.6f);
    }

    /** A throw out of the pouch, whatever is in the hands: the first throwing weapon you carry (a scroll of them counts). */
    static void pouch(ServerPlayer player) {
        for (ItemStack stack : player.getInventory().items) {
            if (stack.getItem() instanceof ThrowingWeaponItem item && !player.getCooldowns().isOnCooldown(item)) {
                Throwing.playerThrow(player, InteractionHand.OFF_HAND, stack, item, player.isShiftKeyDown() && item.stats().flat() && item.stats().pierce() == 0 && item.stats().burst() == ThrowStats.Burst.NONE);
                return;
            }
        }
        say(player, "message.noirm.key.no_throw");
    }

    /** Your own thrown weapons lying around come back into your pockets. */
    static int gather(ServerPlayer player) {
        int n = 0;
        for (ThrownWeapon w : player.level().getEntitiesOfClass(ThrownWeapon.class, player.getBoundingBox().inflate(GATHER_REACH), w -> w.isStuck() && w.getOwner() == player)) {
            if (w.gather(player)) {
                n++;
            }
        }
        player.displayClientMessage(n == 0 ? Component.translatable("message.noirm.key.none_out").withStyle(ChatFormatting.GRAY)
                : Component.translatable("message.noirm.key.gathered", n).withStyle(ChatFormatting.GOLD), true);
        return n;
    }

    @SubscribeEvent
    public static void pouring(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player && POURING.containsKey(player)) {
            WeaponCare.pouring(player, CombatSystem.canAct(player));
        }
    }

    public static boolean isPouring(LivingEntity entity) {
        return POURING.containsKey(entity);
    }
}
