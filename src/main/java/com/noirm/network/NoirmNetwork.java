package com.noirm.network;

import com.noirm.Noirm;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** NOIRM's network channel: every packet between server and client is registered here. */
public final class NoirmNetwork {
    /** Bump this when packets change, so mismatched client/server versions refuse to connect. */
    private static final String PROTOCOL_VERSION = "83";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            Noirm.id("main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals);

    private NoirmNetwork() {}

    public static void register() {
        int id = 0;
        CHANNEL.messageBuilder(SyncShinobiDataPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SyncShinobiDataPacket::encode)
                .decoder(SyncShinobiDataPacket::decode)
                .consumerMainThread(SyncShinobiDataPacket::handle)
                .add();

        // Combat: client → server
        CHANNEL.messageBuilder(CombatInputPackets.SetCombatMode.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(CombatInputPackets.SetCombatMode::encode).decoder(CombatInputPackets.SetCombatMode::decode)
                .consumerMainThread(CombatInputPackets.SetCombatMode::handle).add();
        CHANNEL.messageBuilder(CombatInputPackets.Attack.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(CombatInputPackets.Attack::encode).decoder(CombatInputPackets.Attack::decode)
                .consumerMainThread(CombatInputPackets.Attack::handle).add();
        CHANNEL.messageBuilder(CombatInputPackets.CycleStyle.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(CombatInputPackets.CycleStyle::encode).decoder(CombatInputPackets.CycleStyle::decode)
                .consumerMainThread(CombatInputPackets.CycleStyle::handle).add();
        CHANNEL.messageBuilder(CombatInputPackets.Dodge.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(CombatInputPackets.Dodge::encode).decoder(CombatInputPackets.Dodge::decode)
                .consumerMainThread(CombatInputPackets.Dodge::handle).add();
        CHANNEL.messageBuilder(CombatInputPackets.Guard.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(CombatInputPackets.Guard::encode).decoder(CombatInputPackets.Guard::decode)
                .consumerMainThread(CombatInputPackets.Guard::handle).add();

        // Combat: server → client
        CHANNEL.messageBuilder(CombatClientPackets.PlayAnimation.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(CombatClientPackets.PlayAnimation::encode).decoder(CombatClientPackets.PlayAnimation::decode)
                .consumerMainThread(CombatClientPackets.PlayAnimation::handle).add();
        CHANNEL.messageBuilder(CombatClientPackets.SyncState.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(CombatClientPackets.SyncState::encode).decoder(CombatClientPackets.SyncState::decode)
                .consumerMainThread(CombatClientPackets.SyncState::handle).add();
        CHANNEL.messageBuilder(CombatClientPackets.Feedback.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(CombatClientPackets.Feedback::encode).decoder(CombatClientPackets.Feedback::decode)
                .consumerMainThread(CombatClientPackets.Feedback::handle).add();
        CHANNEL.messageBuilder(CombatClientPackets.StruggleSync.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(CombatClientPackets.StruggleSync::encode).decoder(CombatClientPackets.StruggleSync::decode)
                .consumerMainThread(CombatClientPackets.StruggleSync::handle).add();

        // Powers: client → server
        CHANNEL.messageBuilder(PowerPackets.JutsuKey.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(PowerPackets.JutsuKey::encode).decoder(PowerPackets.JutsuKey::decode)
                .consumerMainThread(PowerPackets.JutsuKey::handle).add();
        CHANNEL.messageBuilder(PowerPackets.EquipJutsu.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(PowerPackets.EquipJutsu::encode).decoder(PowerPackets.EquipJutsu::decode)
                .consumerMainThread(PowerPackets.EquipJutsu::handle).add();
        CHANNEL.messageBuilder(PowerPackets.TogglePower.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(PowerPackets.TogglePower::encode).decoder(PowerPackets.TogglePower::decode)
                .consumerMainThread(PowerPackets.TogglePower::handle).add();
        CHANNEL.messageBuilder(PowerPackets.UnlockNature.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(PowerPackets.UnlockNature::encode).decoder(PowerPackets.UnlockNature::decode)
                .consumerMainThread(PowerPackets.UnlockNature::handle).add();

        // Powers: server → client
        CHANNEL.messageBuilder(PowerPackets.SyncPowers.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(PowerPackets.SyncPowers::encode).decoder(PowerPackets.SyncPowers::decode)
                .consumerMainThread(PowerPackets.SyncPowers::handle).add();
        CHANNEL.messageBuilder(PowerPackets.Visuals.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(PowerPackets.Visuals::encode).decoder(PowerPackets.Visuals::decode)
                .consumerMainThread(PowerPackets.Visuals::handle).add();
        CHANNEL.messageBuilder(JutsuCatalogPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(JutsuCatalogPacket::encode).decoder(JutsuCatalogPacket::decode)
                .consumerMainThread(JutsuCatalogPacket::handle).add();
        CHANNEL.messageBuilder(PowerPackets.Precognition.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(PowerPackets.Precognition::encode).decoder(PowerPackets.Precognition::decode)
                .consumerMainThread(PowerPackets.Precognition::handle).add();
        CHANNEL.messageBuilder(com.noirm.ally.AllyPackets.Info.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(com.noirm.ally.AllyPackets.Info::encode).decoder(com.noirm.ally.AllyPackets.Info::decode)
                .consumerMainThread(com.noirm.ally.AllyPackets.Info::handle).add();
        CHANNEL.messageBuilder(com.noirm.ally.AllyPackets.Command.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(com.noirm.ally.AllyPackets.Command::encode).decoder(com.noirm.ally.AllyPackets.Command::decode)
                .consumerMainThread(com.noirm.ally.AllyPackets.Command::handle).add();
        CHANNEL.messageBuilder(com.noirm.ally.CrewPackets.Orders.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(com.noirm.ally.CrewPackets.Orders::encode).decoder(com.noirm.ally.CrewPackets.Orders::decode)
                .consumerMainThread(com.noirm.ally.CrewPackets.Orders::handle).add();
        CHANNEL.messageBuilder(VfxPackets.Bolt.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(VfxPackets.Bolt::encode).decoder(VfxPackets.Bolt::decode)
                .consumerMainThread(VfxPackets.Bolt::handle).add();
        // World news popups (docs/WAVE_UNIQUE.md, "World news")
        CHANNEL.messageBuilder(com.noirm.living.news.NewsPacket.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(com.noirm.living.news.NewsPacket::encode).decoder(com.noirm.living.news.NewsPacket::decode)
                .consumerMainThread(com.noirm.living.news.NewsPacket::handle).add();
        CHANNEL.messageBuilder(VillagePackets.Atmosphere.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(VillagePackets.Atmosphere::encode).decoder(VillagePackets.Atmosphere::decode)
                .consumerMainThread(VillagePackets.Atmosphere::handle).add();
        CHANNEL.messageBuilder(MangekyoPackets.Tsukuyomi.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(MangekyoPackets.Tsukuyomi::encode).decoder(MangekyoPackets.Tsukuyomi::decode)
                .consumerMainThread(MangekyoPackets.Tsukuyomi::handle).add();
        CHANNEL.messageBuilder(SpiritPackets.Vision.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(SpiritPackets.Vision::encode).decoder(SpiritPackets.Vision::decode)
                .consumerMainThread(SpiritPackets.Vision::handle).add();
        CHANNEL.messageBuilder(com.noirm.master.MasterPackets.Info.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(com.noirm.master.MasterPackets.Info::encode).decoder(com.noirm.master.MasterPackets.Info::decode)
                .consumerMainThread(com.noirm.master.MasterPackets.Info::handle).add();
        CHANNEL.messageBuilder(com.noirm.master.MasterPackets.Command.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(com.noirm.master.MasterPackets.Command::encode).decoder(com.noirm.master.MasterPackets.Command::decode)
                .consumerMainThread(com.noirm.master.MasterPackets.Command::handle).add();
        CHANNEL.messageBuilder(com.noirm.master.MasterPackets.Journal.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(com.noirm.master.MasterPackets.Journal::encode).decoder(com.noirm.master.MasterPackets.Journal::decode)
                .consumerMainThread(com.noirm.master.MasterPackets.Journal::handle).add();
        CHANNEL.messageBuilder(com.noirm.master.MasterPackets.Close.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(com.noirm.master.MasterPackets.Close::encode).decoder(com.noirm.master.MasterPackets.Close::decode)
                .consumerMainThread(com.noirm.master.MasterPackets.Close::handle).add();
        // Movement feel and the seal lock: server → client
        CHANNEL.messageBuilder(MovementPackets.FeelState.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(MovementPackets.FeelState::encode).decoder(MovementPackets.FeelState::decode)
                .consumerMainThread(MovementPackets.FeelState::handle).add();
        CHANNEL.messageBuilder(MovementPackets.SealState.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(MovementPackets.SealState::encode).decoder(MovementPackets.SealState::decode)
                .consumerMainThread(MovementPackets.SealState::handle).add();
        // Gore: marks and severed parts (blueprint §7).
        CHANNEL.messageBuilder(com.noirm.gore.GorePackets.Sync.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(com.noirm.gore.GorePackets.Sync::encode).decoder(com.noirm.gore.GorePackets.Sync::decode)
                .consumerMainThread(com.noirm.gore.GorePackets.Sync::handle).add();
        id = com.noirm.creator.CreatorPackets.register(CHANNEL, id); // character creation
        id = com.noirm.mission.CareerPackets.register(CHANNEL, id); // ryo, missions, rank, shops
        id = com.noirm.nature.NaturePackets.register(CHANNEL, id); // hidden natures and nature drills
        id = com.noirm.senjutsu.SagePackets.register(CHANNEL, id); // the sage path: marks, stone skin
        id = com.noirm.dna.DnaPackets.register(CHANNEL, id); // Hashirama cells: the wood grain (protocol 46)
        id = com.noirm.bounty.BountyPackets.register(CHANNEL, id); // ninja classes and the bingo book
        id = com.noirm.workshop.WorkshopPackets.register(CHANNEL, id); // the jutsu workshop and the training screen
        id = com.noirm.pills.PillPackets.register(CHANNEL, id); // foods and pills: effects, cooldowns, the apothecary
        id = com.noirm.combat.StylePackets.register(CHANNEL, id); // the style picker (protocol 28)
        id = com.noirm.genjutsu.GenjutsuPackets.register(CHANNEL, id); // genjutsu scenes in the victim's mind
        id = com.noirm.hiraishin.HiraishinPackets.register(CHANNEL, id); // the Flying Raijin, its marks, the Body Flicker
        id = com.noirm.science.SciencePackets.register(CHANNEL, id); // the gauge, the scan, the simulator, lab machines (protocol 53)
        id = com.noirm.mind.MindPackets.register(CHANNEL, id); // the mindscape's HUD (protocol 54)
        id = com.noirm.run.RunPackets.register(CHANNEL, id); // run settings and the run card (protocol 55)
        id = com.noirm.impact.ImpactPackets.register(CHANNEL, id); // hits that land and power moments (protocol 56)
        id = com.noirm.vfx.EffectPackets.register(CHANNEL, id); // the VFX base and the beast cloak (protocol 58)
        id = com.noirm.chakra.ChakraPackets.register(CHANNEL, id); // gathering chakra (protocol 81)
        // Drawn jutsu (protocol 81)
        CHANNEL.messageBuilder(com.noirm.vfx.ink.Ink.class, id++, NetworkDirection.PLAY_TO_CLIENT).encoder(com.noirm.vfx.ink.Ink::encode)
                .decoder(com.noirm.vfx.ink.Ink::decode).consumerMainThread(com.noirm.vfx.ink.Ink::handle).add();
        id = com.noirm.dojutsu.SusanooPackets.register(CHANNEL, id); // Susanoo (protocol 70)
        id = com.noirm.dojutsu.EyeArtPackets.register(CHANNEL, id); // black flames, spheres, crows (protocol 70)
        id = com.noirm.dojutsu.EyeWheel.register(CHANNEL, id); // the Mangekyō's key and wheel (protocol 70)
        // The ninja hound panel's orders (protocol 32; the panel's view rides on SyncPowers).
        CHANNEL.messageBuilder(com.noirm.hound.HoundPackets.Command.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(com.noirm.hound.HoundPackets.Command::encode).decoder(com.noirm.hound.HoundPackets.Command::decode)
                .consumerMainThread(com.noirm.hound.HoundPackets.Command::handle).add();
        // The Aburame Swarm key and colony screens' orders (protocol 36; the colony's view rides on SyncPowers).
        CHANNEL.messageBuilder(com.noirm.aburame.ColonyPackets.Command.class, id++, NetworkDirection.PLAY_TO_SERVER)
                .encoder(com.noirm.aburame.ColonyPackets.Command::encode).decoder(com.noirm.aburame.ColonyPackets.Command::decode)
                .consumerMainThread(com.noirm.aburame.ColonyPackets.Command::handle).add();
        // Gentle Fist: closed chakra points, for the Byakugan's point sight (wave clones).
        CHANNEL.messageBuilder(PowerPackets.Tenketsu.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(PowerPackets.Tenketsu::encode).decoder(PowerPackets.Tenketsu::decode)
                .consumerMainThread(PowerPackets.Tenketsu::handle).add();

        // Downed: who lies prone (docs/WAVE_DOWNED_POLISH.md)
        CHANNEL.messageBuilder(com.noirm.downed.DownedPackets.Sync.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(com.noirm.downed.DownedPackets.Sync::encode).decoder(com.noirm.downed.DownedPackets.Sync::decode)
                .consumerMainThread(com.noirm.downed.DownedPackets.Sync::handle).add();

        // Each eye's state for the eye HUD, and the Kamui (docs/WAVE_EYES.md)
        CHANNEL.messageBuilder(com.noirm.dojutsu.EyeSync.EyeState.class, id++, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(com.noirm.dojutsu.EyeSync.EyeState::encode).decoder(com.noirm.dojutsu.EyeSync.EyeState::decode)
                .consumerMainThread(com.noirm.dojutsu.EyeSync.EyeState::handle).add();

        // The combat redesign: the flow HUD and the style trails (protocol 66)
        id = FlowPackets.register(CHANNEL, id);
        id = DuelPackets.register(CHANNEL, id); // the shared fight core (protocol 67)
        id = MistPackets.register(CHANNEL, id); // Silent Killing: the Hidden Mist, its ripples, spoken lines (protocol 68)
        id = com.noirm.dojutsu.EyePackets.register(CHANNEL, id); // the Sharingan wave (protocol 69)
        id = com.noirm.dojutsu.HyugaPackets.register(CHANNEL, id); // palms, domes, lions, the rhythm of the 64 Palms (protocol 71)
        id = com.noirm.genjutsu.GazePackets.register(CHANNEL, id); // the gaze wheel, held minds, duels, looking ahead (protocol 71)
        id = com.noirm.heart.HeartPackets.register(CHANNEL, id); // questions, and the candle of a heart (protocol 71)
        id = com.noirm.dojutsu.ForbiddenPackets.register(CHANNEL, id); // Izanagi and Izanami (protocol 71)
        id = com.noirm.clanlife.ClanPackets.register(CHANNEL, id); // the Naka tablet, the great clans' life (protocol 71)
        id = com.noirm.rinnegan.RinnePackets.register(CHANNEL, id); // the Rinnegan (protocol 72)
        id = com.noirm.wear.WearPackets.register(CHANNEL, id); // clothes (protocol 79)
        id = com.noirm.weapon.WeaponPackets.register(CHANNEL, id); // the weapon keys and the forge (protocol 79)
        id = com.noirm.training.SkillPackets.register(CHANNEL, id); // the skills beside the stats (protocol 79)
        id = com.noirm.workout.GymPackets.register(CHANNEL, id); // training (protocol 80)
        id = com.noirm.clone.ClonePackets.register(CHANNEL, id); // what your shadow clones do (protocol 82)
        id = com.noirm.talk.TalkPackets.register(CHANNEL, id); // talking (protocol 83)
        id = com.noirm.rinnegan.RinneScreens.register(CHANNEL, id); // the Rinnegan (protocol 72)
    }

    /** Sends to every player within {@code radius} blocks of {@code at}. */
    public static void sendNear(net.minecraft.server.level.ServerLevel level, net.minecraft.world.phys.Vec3 at, double radius, Object packet) {
        CHANNEL.send(PacketDistributor.NEAR.with(PacketDistributor.TargetPoint.p(at.x, at.y, at.z, radius, level.dimension())), packet);
    }

    public static void sendToPlayer(ServerPlayer player, Object packet) {
        if (isConnected(player)) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }
    }

    /** Sends to everyone who can see {@code entity}, and to the entity itself if it's a player. */
    public static void sendToTrackingAndSelf(Entity entity, Object packet) {
        if (entity instanceof ServerPlayer player && !isConnected(player)) {
            CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> entity), packet);
            return;
        }
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> entity), packet);
    }

    /** Fake players (game tests, other mods' machines) have no network connection to send to. */
    private static boolean isConnected(ServerPlayer player) {
        return player.connection != null && player.connection.connection.channel() != null;
    }

    /** Everybody who sees {@code entity} but themselves (they know already). */
    public static void sendToTracking(Entity entity, Object packet) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> entity), packet);
    }

    public static void sendToServer(Object packet) {
        CHANNEL.sendToServer(packet);
    }
}
