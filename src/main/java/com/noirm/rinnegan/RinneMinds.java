package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.combat.CombatSystem;
import com.noirm.entity.SparringNinja;
import com.noirm.genjutsu.GazePower;
import com.noirm.jutsu.JutsuData;
import com.noirm.jutsu.JutsuDefinition;
import com.noirm.jutsu.JutsuEffects;
import com.noirm.mission.MissionTemplates;
import com.noirm.mission.Missions;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import com.noirm.world.village.BuiltVillages;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The path of People. A hand on somebody's head reads them like a page: who they are, what they do best, where they come from, and
 * after four seconds something they never told anybody. A hand on their chest pulls: after four seconds what makes them alive is on
 * the outside, and it doesn't go back in. The great ones tear themselves free, but not whole.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RinneMinds implements PathArt {
    /** Four seconds, one line of the page for each. */
    static final int SECOND = 20, WHOLE = 80;
    static final double REACH = 4.6;
    /** From this far somebody is drawn to the hand first, within so many ticks, to this far in front of it. */
    public static final double CALLS = 16;
    private static final int COMES = 22;
    private static final double HAND = 1.7;
    private static final float READ_COST = 15f, SOUL_COST = 40f, HOLD_COST = 3f;
    static final int READ_REST = 60, SOUL_REST = 300;
    /** What a great one loses, and what is left of blows between a reader and whoever they have read. */
    static final float GREAT_LOSS = 1f / 3f, KNOWS = 1.25f, KNOWN = 0.75f;

    /** What is in a head: the lines as they come, a picture out of their past ({@code gen_past.py}), and where something is buried (null: nothing is). */
    record Page(List<Component> lines, int picture, BlockPos hidden) {}

    private static final class Grip {
        final LivingEntity body;
        final int which;
        final Page page;
        int told;

        Grip(LivingEntity body, int which, Page page) {
            this.body = body;
            this.which = which;
            this.page = page;
        }

        RinnePackets.Mind said(boolean over) {
            return new RinnePackets.Mind(body.getId(), List.copyOf(page.lines.subList(0, told)), told == 0 ? -1 : page.picture, over);
        }
    }

    private static final Map<UUID, Grip> GRIPS = new HashMap<>();
    /** Whom somebody has read to the end. */
    private static final Map<LivingEntity, List<UUID>> READ = Rinnegan.bodies();

    // ---------------------------------------------------------------- the keys

    @Override
    public boolean press(ServerPlayer player, ShinobiData data, int which) {
        LivingEntity body = which == 1 && player.isShiftKeyDown() ? null : RinneArts.looked(player, REACH);
        if (which == 1 && (player.isShiftKeyDown() || body == null && RinneArts.looked(player, CALLS) == null) && RinneSouls.wake(player, data)) { // nobody there: one of the lamps is somebody again
            return false;
        }
        if (body == null) { // too far for a hand: they come to it, unless they are as big as a house
            body = RinneArts.looked(player, CALLS);
            body = body != null && body.getBbWidth() * body.getBbHeight() > 6f ? null : body;
        }
        if (body == null) {
            Rinnegan.tell(player, "message.noirm.rinnegan.nobody");
            return false;
        }
        if (!data.tryConsumeChakra(which == 0 ? READ_COST : SOUL_COST)) {
            Rinnegan.tell(player, "message.noirm.jutsu.no_chakra");
            return false;
        }
        GRIPS.put(player.getUUID(), new Grip(body, which, which == 0 ? think(player, body) : new Page(List.of(), -1, null)));
        ServerLevel level = player.serverLevel();
        RinneArts.pose(player, which == 0 ? "read" : "soul", WHOLE + 10);
        CombatSystem.stun(body, WHOLE + 14);
        RinneArts.pose(body, "held", WHOLE + 10); // (after the stun, whose own pose it takes the place of)
        hold(body, player);
        if (body.distanceTo(player) > REACH) {
            Rinnegan.ripple(level, body.getBoundingBox().getCenter(), 3f, 0.3f, 9, 0.9f, 0.7f, RinnePath.HUMAN.color(), 0);
            RinneArts.sound(level, body.position(), NoirmSounds.RINNE_PULL.get(), 1.2f, 1.15f);
        }
        if (which == 0) {
            RinneArts.sound(level, body.position(), NoirmSounds.RINNE_TURN.get(), 0.7f, 1.3f);
            NoirmNetwork.sendToPlayer(player, new RinnePackets.Mind(body.getId(), List.of(), -1, false));
        } else {
            RinneArts.sound(level, body.position(), NoirmSounds.RINNE_SOUL.get(), 1.5f, 1f);
            Rinnegan.near(level, body.position(), 96, new RinnePackets.Soul(body.getId(), player.getId(), RinnePackets.Soul.PULLS));
        }
        return true;
    }

    /** Ticks for each of the four things a mind tells, or each quarter of a soul: half as long with the second ring (minds) and the fourth (souls). */
    private static int second(ServerPlayer player, int which) {
        return RinneMastery.has(player, RinnePath.HUMAN, which == 0 ? 2 : 4) ? SECOND / 2 : SECOND;
    }

    /** Through the air, to the hand. */
    private static void comes(LivingEntity body, LivingEntity by) {
        Vec3 way = by.position().add(by.getLookAngle().multiply(1, 0, 1).normalize().scale(HAND)).subtract(body.position());
        body.setDeltaMovement(way.scale(0.24).add(0, body.onGround() ? 0.22 : 0.05, 0));
        body.fallDistance = 0;
        body.hurtMarked = true;
    }

    /** They can't move, and look at whoever has them. */
    private static void hold(LivingEntity body, LivingEntity by) {
        body.setDeltaMovement(0, Math.min(0, body.getDeltaMovement().y), 0);
        Vec3 to = by.position().subtract(body.position());
        body.setYRot((float) Math.toDegrees(Mth.atan2(-to.x, to.z)));
        body.setYHeadRot(body.getYRot());
    }

    @Override
    public boolean hold(ServerPlayer player, ShinobiData data, int which, int ticks) {
        Grip grip = GRIPS.get(player.getUUID());
        double far = grip == null ? 0 : grip.body.distanceTo(player);
        if (grip == null || !grip.body.isAlive() || grip.body.level() != player.level() || far > (ticks <= COMES ? CALLS + 4 : REACH + 2.5 + grip.body.getBbWidth())
                || ticks % 10 == 0 && !data.tryConsumeChakra(HOLD_COST)) {
            return false;
        }
        ServerLevel level = player.serverLevel();
        int second = second(player, which), whole = second * 4;
        if (ticks <= COMES && far > HAND + 0.6) {
            comes(grip.body, player);
        } else {
            hold(grip.body, player);
        }
        if (!CombatSystem.isStaggered(grip.body)) { // nothing they know gets them out of this hand
            CombatSystem.stun(grip.body, WHOLE + 14 - Math.min(ticks, WHOLE));
            RinneArts.pose(grip.body, "held", WHOLE + 10 - Math.min(ticks, WHOLE));
        }
        if (ticks % 18 == 4) { // two hearts, faster and faster
            RinneArts.sound(level, grip.body.position(), NoirmSounds.RINNE_HEART.get(), 0.9f, 0.85f + 0.5f * ticks / WHOLE);
        }
        if (which == 0) {
            if (grip.told < grip.page.lines.size() && ticks * grip.page.lines.size() >= whole * (grip.told + 1)) { // evenly over the four seconds
                grip.told++;
                RinneArts.sound(level, grip.body.position(), NoirmSounds.RINNE_BRUSH.get(), 1.1f, 0.95f + 0.05f * grip.told);
                NoirmNetwork.sendToPlayer(player, grip.said(false));
            }
        } else if (ticks % 10 == 0) {
            Rinnegan.ripple(level, grip.body.getBoundingBox().getCenter(), 2.6f, 0.2f, 9, 0.35f + 0.5f * ticks / WHOLE, 0.4f, RinnePath.HUMAN.color(), 0);
        }
        return ticks < whole;
    }

    @Override
    public void release(ServerPlayer player, ShinobiData data, int which, int ticks) {
        Grip grip = GRIPS.remove(player.getUUID());
        if (grip == null) {
            return;
        }
        boolean whole = ticks >= second(player, which) * 4 && grip.body.isAlive();
        CombatSystem.clearStun(grip.body);
        if (which == 0) {
            NoirmNetwork.sendToPlayer(player, grip.said(true));
            RinneArts.pose(player, "rest", 8);
            if (whole) {
                if (grip.page.hidden != null && !hasRead(player, grip.body)) {
                    RinneSecrets.bury(player.serverLevel(), grip.page.hidden, player.getRandom());
                }
                read(player, grip.body);
                if (RinneMastery.has(player, RinnePath.HUMAN, 5)) { // the last ring: whoever stands near thinks aloud too
                    RinneArts.foes(player.serverLevel(), player, grip.body.position(), 8).stream().filter(e -> e != grip.body).limit(12).forEach(e -> {
                        read(player, e);
                        Rinnegan.ripple(player.serverLevel(), e.getEyePosition(), 1.6f, 0.2f, 12, 0.7f, 0.3f, RinnePath.HUMAN.color(), 0);
                    });
                }
            }
            RinneArts.pose(grip.body, "rest", 8);
            CombatSystem.stun(grip.body, whole ? 24 : 8);
            RinneArts.spent(player, data, RinnePath.HUMAN, 0, whole ? READ_REST : 20, whole ? 3 : 1);
        } else {
            Rinnegan.near(player.serverLevel(), grip.body.position(), 96, new RinnePackets.Soul(grip.body.getId(), player.getId(), whole && !GazePower.fortress(grip.body) ? RinnePackets.Soul.OUT : RinnePackets.Soul.BACK));
            if (whole) {
                tear(player, grip.body);
            } else {
                RinneArts.pose(player, "rest", 8);
                RinneArts.pose(grip.body, "rest", 8);
                CombatSystem.stun(grip.body, 10 + ticks / 4);
            }
            RinneArts.spent(player, data, RinnePath.HUMAN, 1, whole ? SOUL_REST : 80, whole ? 4 : 1);
        }
    }

    @Override
    public void drop(ServerPlayer player, int which) {
        Grip grip = GRIPS.remove(player.getUUID());
        if (grip == null) {
            return;
        }
        if (which == 0) {
            NoirmNetwork.sendToPlayer(player, grip.said(true));
        } else {
            Rinnegan.near(player.serverLevel(), grip.body.position(), 96, new RinnePackets.Soul(grip.body.getId(), player.getId(), RinnePackets.Soul.BACK));
        }
        CombatSystem.clearStun(grip.body);
        RinneArts.pose(grip.body, "rest", 8);
    }

    @Override
    public boolean firm(int which, int ticks) {
        return true;
    }

    @Override
    public void forget(ServerPlayer player) {
        GRIPS.remove(player.getUUID());
    }

    // ---------------------------------------------------------------- the soul

    /** It is out. Whoever is great enough tears loose, and leaves a third of themselves behind. */
    public static void tear(LivingEntity by, LivingEntity body) {
        ServerLevel level = (ServerLevel) by.level();
        Vec3 heart = body.getBoundingBox().getCenter();
        Rinnegan.ripple(level, heart, 0.3f, 14f, 16, 1.2f, 1f, RinnePath.HUMAN.color(), 0);
        RinneArts.sound(level, heart, NoirmSounds.RINNE_PULL.get(), 1.5f, 0.7f);
        if (GazePower.fortress(body)) {
            JutsuEffects.hit(by, body, body.getMaxHealth() * GREAT_LOSS, 0f, 60f, 0, Vec3.ZERO);
            Vec3 off = by.position().subtract(body.position()).multiply(1, 0, 1).normalize();
            by.setDeltaMovement(off.scale(1.3).add(0, 0.45, 0));
            by.hurtMarked = true;
            CombatSystem.stun(by, 14);
            RinneArts.pose(body, "rest", 8);
            if (by instanceof Player player) {
                Rinnegan.tell(player, "message.noirm.rinnegan.soul_third", body.getDisplayName());
            }
            return;
        }
        float had = RinneBell.drain(body, 1f);
        body.setHealth(Math.min(body.getHealth(), 0.5f)); // nothing is torn: they only stop
        JutsuEffects.hit(by, body, 2f, 0f, 0f, 0, Vec3.ZERO);
        if (body.isAlive()) { // something kept them (a totem, a last stand)
            CombatSystem.stun(body, 60);
            return;
        }
        RinneDeed.did(by, RinneDeed.SOULS, 1);
        if (by instanceof ServerPlayer player) {
            ShinobiCapability.get(player).ifPresent(data -> RinneSouls.keep(player, data, body.position()));
        }
        Vfx.burst(level, Vfx.spark(0xCFE8FF, 0.12f, 24), heart, 24, body.getBbWidth() * 0.5, 0.08);
        by.heal(by.getMaxHealth() * 0.2f);
        if (by instanceof ServerPlayer player) {
            ShinobiCapability.get(player).ifPresent(data -> data.setChakra(data.getChakra() + data.getMaxChakra() * (0.1f + 0.3f * had)));
        }
    }

    // ---------------------------------------------------------------- the page

    /** They have no secrets from {@code by} any more: neither do their blows. */
    public static void read(LivingEntity by, LivingEntity body) {
        List<UUID> readers = READ.computeIfAbsent(body, b -> new ArrayList<>());
        if (!readers.contains(by.getUUID())) {
            readers.add(by.getUUID());
            RinneDeed.did(by, RinneDeed.READ, 1);
        }
    }

    public static boolean hasRead(LivingEntity by, LivingEntity body) {
        List<UUID> readers = READ.isEmpty() ? null : READ.get(body);
        return readers != null && readers.contains(by.getUUID());
    }

    @SubscribeEvent
    public static void nothingNew(LivingHurtEvent event) {
        if (READ.isEmpty() || !(event.getSource().getEntity() instanceof LivingEntity by) || by.level().isClientSide) {
            return;
        }
        if (hasRead(by, event.getEntity())) {
            event.setAmount(event.getAmount() * KNOWS);
        } else if (hasRead(event.getEntity(), by)) {
            event.setAmount(event.getAmount() * KNOWN);
        }
    }

    /** What a hand on {@code body}'s head finds, line by line; the last is a secret, and may be somewhere to go. */
    static Page think(ServerPlayer reader, LivingEntity body) {
        RandomSource same = RandomSource.create(body.getUUID().getLeastSignificantBits()); // the same body has the same secret every time
        List<Component> lines = new ArrayList<>();
        BlockPos hidden = RinneSecrets.person(body) && !hasRead(reader, body) ? RinneSecrets.hides(reader.serverLevel(), body, RandomSource.create(same.nextLong())) : null;
        int picture = body instanceof SparringNinja ? same.nextInt(8) : body instanceof AbstractVillager ? new int[] {2, 6, 7, 8, 9}[same.nextInt(5)] : body instanceof Player ? -1 : 10 + same.nextInt(2);
        if (body instanceof SparringNinja ninja) {
            lines.add(ninja.clanId().isEmpty() ? line("who", ninja.getDisplayName()) : line("who_clan", ninja.getDisplayName(), clan(reader.serverLevel(), ninja.clanId())));
            lines.add(best(ninja.knownJutsu()));
            lines.add(home(reader, ninja, ninja.hasRestriction() ? ninja.getRestrictCenter() : null));
            lines.add(same.nextInt(3) != 0 ? RinneSecrets.loves(reader, body, same) : RinneSecrets.fears(reader, body, same));
            lines.add(RinneSecrets.opinion(reader, body));
            lines.add(hidden != null ? buried(hidden) : secret(reader, ninja, same));
        } else if (body instanceof Player other) {
            ShinobiData data = ShinobiCapability.get(other).orElse(null);
            String clan = data == null || !data.identity().isAssigned() ? "" : data.identity().clanId();
            lines.add(clan.isEmpty() ? line("who", other.getDisplayName()) : line("who_clan", other.getDisplayName(), clan(reader.serverLevel(), clan)));
            lines.add(data == null ? line("no_jutsu") : best(data.jutsu().known()));
            BlockPos bed = other instanceof ServerPlayer there ? there.getRespawnPosition() : null;
            lines.add(bed == null ? line("no_home") : where("sleeps", reader, bed));
            lines.add(line("life", Mth.ceil(other.getHealth()), data == null ? 0 : Math.round(data.getChakra())));
        } else if (body instanceof AbstractVillager villager) {
            lines.add(line("who", villager.getDisplayName()));
            lines.add(villager instanceof Villager one && one.getVillagerData().getLevel() > 2 ? line("trade_good") : line("trade_new"));
            lines.add(home(reader, villager, null));
            lines.add(same.nextInt(3) != 0 ? RinneSecrets.loves(reader, body, same) : RinneSecrets.fears(reader, body, same));
            lines.add(RinneSecrets.opinion(reader, body));
            lines.add(hidden != null ? buried(hidden) : line("villager_" + same.nextInt(5)));
        } else {
            lines.add(line("who", body.getDisplayName()));
            lines.add(line("beast_life", Mth.ceil(body.getHealth()), Mth.ceil(body.getMaxHealth())));
            lines.add(line("beast_" + same.nextInt(5)));
            lines.add(line("beast_last"));
        }
        return new Page(lines, picture, hidden);
    }

    private static Component buried(BlockPos at) {
        return line("buried", at.getX(), at.getZ());
    }

    private static Component line(String key, Object... args) {
        return Component.translatable("mind.noirm." + key, args);
    }

    private static Component clan(ServerLevel level, String id) {
        return com.noirm.clan.Bloodlines.clanName(level.getServer(), id);
    }

    private static Component best(Collection<ResourceLocation> known) {
        ResourceLocation best = null;
        float most = -1;
        for (ResourceLocation id : known) {
            JutsuDefinition def = JutsuData.get(id);
            if (def != null) {
                float worth = "DCBAS".indexOf(def.rank().isEmpty() ? 'D' : def.rank().charAt(0)) * 1000 + def.chakraCost();
                if (worth > most) {
                    most = worth;
                    best = id;
                }
            }
        }
        return best == null ? line("no_jutsu") : line("best", com.noirm.dojutsu.Sharingan.jutsuName(best));
    }

    private static Component home(ServerPlayer reader, LivingEntity body, BlockPos known) {
        BuiltVillages.Entry village = BuiltVillages.of(reader.serverLevel()).nearest(known == null ? body.blockPosition() : known, 1200);
        BlockPos at = known != null ? known : village == null ? null : village.centre();
        return at == null ? line("no_home") : where("home", reader, at);
    }

    private static Component where(String key, ServerPlayer reader, BlockPos at) {
        double x = at.getX() - reader.getX(), z = at.getZ() - reader.getZ();
        int far = (int) Math.round(Math.sqrt(x * x + z * z)), way = Math.floorMod(Math.round((float) Math.toDegrees(Mth.atan2(x, -z)) / 45f), 8);
        return far < 24 ? line(key + "_here") : line(key, far, Component.translatable("mind.noirm.way." + way));
    }

    /** Something they never told anybody. A ninja's may be worth going there. */
    private static Component secret(ServerPlayer reader, SparringNinja ninja, RandomSource same) {
        if (!hasRead(reader, ninja)) {
            String[] at = same.nextBoolean() ? new String[] {"b_ruins_scroll", "c_stolen_scroll"} : new String[] {"b_rogue_band", "c_rogue_hunt"};
            for (String one : at) {
                ResourceLocation id = Noirm.id(one);
                if (MissionTemplates.get(id) != null && Missions.blocker(reader, MissionTemplates.get(id)) == null) {
                    RinneClock.later(reader.serverLevel(), WHOLE, () -> {
                        if (hasRead(reader, ninja)) { // only what was read to the end
                            Missions.accept(reader, id, reader.blockPosition());
                        }
                    });
                    return line(one.endsWith("scroll") ? "secret_scroll" : "secret_band");
                }
            }
        }
        return line("ninja_" + same.nextInt(8));
    }
}
