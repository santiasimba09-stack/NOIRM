package com.noirm.prosthetic;

import com.noirm.Noirm;
import com.noirm.entity.MasterNinja;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.CastType;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.jutsu.JutsuData;
import com.noirm.jutsu.JutsuDefinition;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The Kote (docs/WAVE_GENETICS.md, G2 part 2): a gauntlet that fires jutsu sealed in scrolls, with no chakra and no
 * hand seals. The owner's answers: made at a tool bench; scrolls both bought and recorded; a power system ("some are
 * stronger and very rare, some are just mediocre versions of the jutsu": {@link Tier}); any non-clan jutsu; using one
 * in an exam or a spar disqualifies you <b>if you're seen</b>; genin and Kara carry them.
 * <ul>
 *   <li>Use the Kote to fire its next scroll (it loads up to {@link #CAPACITY} from your bag when empty; sneak + use
 *   reloads). A shot has the scroll's power, not yours, and the Kote needs {@link #COOLDOWN} ticks between shots.</li>
 *   <li>Recording a jutsu you know at a tool bench ({@link ToolBench}) costs paper, a part and chakra; the scroll's tier
 *   follows your mastery of it ({@link #recordTier}).</li>
 *   <li>Seen ({@link #sees}) by your examiner or sparring master: disqualified.</li>
 * </ul>
 * Commands: {@code /noirm kote}.
 */
public final class Kote {
    /** Scrolls a Kote holds. */
    public static final int CAPACITY = 3;
    /** Ticks between two shots. */
    public static final int COOLDOWN = 30;
    /** An examiner or master within this many blocks who has you in sight and is turned your way sees the Kote. */
    public static final double SEEN_RANGE = 32;
    /** "Turned your way": the cosine of the widest angle off their look (0.2 ≈ 78°). */
    public static final double SEEN_COS = 0.2;
    /** Recording: chakra spent, and a masterwork's chance once the jutsu is fully mastered (more for Amado's lab child). */
    public static final float RECORD_CHAKRA = 30f, MASTERWORK_CHANCE = 0.25f, LAB_CHILD_EDGE = 0.25f;
    /** What a Kote and a recording cost at the tool bench. */
    public static final int KOTE_IRON = 4, KOTE_PARTS = 2, RECORD_PARTS = 1, RECORD_PAPER = 1;
    /** NPCs: chance a ninja uses a Kote shot instead of a ranged jutsu when one is loaded. */
    public static final float NPC_SHOT_CHANCE = 0.5f;
    /** The persistent-data key of an NPC's loaded scrolls. */
    public static final String NPC_KEY = "noirm_kote";

    /** A scroll's quality: its power (× a full-strength cast), and how often a shop has one. */
    public enum Tier {
        CRUDE(0.45f, 50, 120), STANDARD(0.7f, 32, 350), FINE(0.9f, 14, 900), MASTERWORK(1.15f, 4, 2600);

        public final float power;
        public final int weight, price;

        Tier(float power, int weight, int price) {
            this.power = power;
            this.weight = weight;
            this.price = price;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Tier byKey(String key) {
            for (Tier t : values()) {
                if (t.key().equals(key)) {
                    return t;
                }
            }
            return null;
        }

        public ChatFormatting colour() {
            return switch (this) {
                case CRUDE -> ChatFormatting.GRAY;
                case STANDARD -> ChatFormatting.WHITE;
                case FINE -> ChatFormatting.AQUA;
                case MASTERWORK -> ChatFormatting.GOLD;
            };
        }
    }

    /** Jutsu families a scroll can't hold: clan blood, eyes, beasts, sage arts, bodies, gates and other bound powers. */
    static final Set<String> BANNED_FOLDERS = Set.of("clan", "aburame", "biju", "byakugan", "sharingan", "mangekyo", "senjutsu",
            "kama", "engineered", "prosthetic", "hound", "curse", "taijutsu", "space_time", "forbidden", "clone", "snake");
    /** Behaviours that aren't one shot: modes, clones, summons, the eyes' arts. */
    static final Set<String> BANNED_BEHAVIORS = Set.of("mode", "substitution", "summoning", "reverse_summoning", "shadow_clone",
            "wood_clone", "lightning_clone", "susanoo", "tsukuyomi", "kamui", "izanagi", "kotoamatsukami", "sage_mode",
            "toad_sage_mode", "nature_gathering", "edo_tensei", "reincarnation", "curse_mark", "hiraishin", "formula_mark",
            "genjutsu_release", "man_beast_clone", "swarm_clone", "buff", "rotation", "frog_kata", "five_seal", "five_unseal");
    /** The families shops stock scrolls from: the five natures and the open techniques. */
    static final Set<String> SHOP_FOLDERS = Set.of("katon", "suiton", "futon", "raiton", "doton", "universal");

    private Kote() {}

    // ================================================================ scrolls

    /** Whether {@code id} can be sealed in a scroll. */
    public static boolean recordable(ResourceLocation id) {
        JutsuDefinition def = JutsuData.get(id);
        if (def == null || def.cast() == CastType.CHANNEL || BANNED_BEHAVIORS.contains(def.behavior())
                || com.noirm.traits.ClanJutsu.isClanJutsu(id) || com.noirm.jutsu.JutsuBehaviors.get(def.behavior()) == null) {
            return false;
        }
        String path = id.getPath();
        int slash = path.indexOf('/');
        return slash < 0 || !BANNED_FOLDERS.contains(path.substring(0, slash));
    }

    public static ItemStack scroll(ResourceLocation jutsu, Tier tier) {
        ItemStack stack = new ItemStack(BodyTech.KOTE_SCROLL.get());
        CompoundTag tag = stack.getOrCreateTag();
        tag.putString("Jutsu", jutsu.toString());
        tag.putString("Tier", tier.key());
        return stack;
    }

    public static ResourceLocation scrollJutsu(ItemStack stack) {
        return stack.hasTag() ? ResourceLocation.tryParse(stack.getTag().getString("Jutsu")) : null;
    }

    public static Tier scrollTier(ItemStack stack) {
        Tier t = stack.hasTag() ? Tier.byKey(stack.getTag().getString("Tier")) : null;
        return t == null ? Tier.CRUDE : t;
    }

    /** Whether {@code stack} is a scroll with a jutsu sealed in it. */
    public static boolean isScroll(ItemStack stack) {
        return stack.is(BodyTech.KOTE_SCROLL.get()) && scrollJutsu(stack) != null && JutsuData.get(scrollJutsu(stack)) != null;
    }

    /** A recorded scroll's tier: by mastery (a third, two thirds, all of it); fully mastered may come out a masterwork. */
    public static Tier recordTier(ShinobiData data, ResourceLocation id, RandomSource random) {
        int max = Math.max(1, com.noirm.jutsu.JutsuBook.levelFor(Integer.MAX_VALUE, com.noirm.jutsu.JutsuBook.maxMastery(id))); // reachable
        float share = data.jutsu().masteryLevel(id) / (float) max;
        Tier tier = share < 1f / 3f ? Tier.CRUDE : share < 2f / 3f ? Tier.STANDARD : Tier.FINE;
        float edge = "amado_lab_child".equals(data.dna().birth()) ? LAB_CHILD_EDGE : 0f; // raised among his tools
        if (tier == Tier.FINE && random.nextFloat() < MASTERWORK_CHANCE + edge) {
            return Tier.MASTERWORK;
        }
        if (tier != Tier.FINE && random.nextFloat() < edge) {
            return Tier.values()[tier.ordinal() + 1];
        }
        return tier;
    }

    /** A tier by the shops' weights ({@code best}: the highest tier allowed). */
    public static Tier rollTier(RandomSource random, Tier best) {
        int total = 0;
        for (Tier t : Tier.values()) {
            if (t.ordinal() <= best.ordinal()) {
                total += t.weight;
            }
        }
        int pick = random.nextInt(total);
        for (Tier t : Tier.values()) {
            if (t.ordinal() > best.ordinal()) {
                break;
            }
            pick -= t.weight;
            if (pick < 0) {
                return t;
            }
        }
        return Tier.CRUDE;
    }

    /** A jutsu shops seal in scrolls, at random (null if none is loaded). */
    public static ResourceLocation randomShopJutsu(RandomSource random) {
        List<ResourceLocation> pool = new ArrayList<>();
        for (ResourceLocation id : JutsuData.all().keySet()) {
            String path = id.getPath();
            int slash = path.indexOf('/');
            if (slash > 0 && SHOP_FOLDERS.contains(path.substring(0, slash)) && recordable(id)) {
                pool.add(id);
            }
        }
        pool.sort(null); // the same order every time, so a seeded roll is the same
        return pool.isEmpty() ? null : pool.get(random.nextInt(pool.size()));
    }

    // ================================================================ the gauntlet

    /** The scrolls loaded in a Kote, oldest first (each {Jutsu, Tier}). */
    public static ListTag loaded(ItemStack kote) {
        return kote.hasTag() ? kote.getTag().getList("Loaded", Tag.TAG_COMPOUND) : new ListTag();
    }

    /** Loads scrolls from {@code player}'s bag until the Kote is full. Returns how many went in. */
    public static int reload(Player player, ItemStack kote) {
        ListTag list = loaded(kote);
        int n = 0;
        for (ItemStack stack : player.getInventory().items) {
            while (list.size() < CAPACITY && isScroll(stack) && !stack.isEmpty()) {
                CompoundTag shot = new CompoundTag();
                shot.putString("Jutsu", scrollJutsu(stack).toString());
                shot.putString("Tier", scrollTier(stack).key());
                list.add(shot);
                if (!player.getAbilities().instabuild) {
                    stack.shrink(1);
                }
                n++;
                if (player.getAbilities().instabuild) {
                    break; // (creative: one of each stack)
                }
            }
        }
        kote.getOrCreateTag().put("Loaded", list);
        return n;
    }

    /** Puts one scroll straight into a Kote (commands, NPC drops). False if it's full. */
    public static boolean load(ItemStack kote, ResourceLocation jutsu, Tier tier) {
        ListTag list = loaded(kote);
        if (list.size() >= CAPACITY) {
            return false;
        }
        CompoundTag shot = new CompoundTag();
        shot.putString("Jutsu", jutsu.toString());
        shot.putString("Tier", tier.key());
        list.add(shot);
        kote.getOrCreateTag().put("Loaded", list);
        return true;
    }

    /** {@code player} fires the next scroll in {@code kote}. Returns whether something went off. */
    public static boolean fire(Player player, ItemStack kote) {
        ListTag list = loaded(kote);
        if (list.isEmpty()) {
            return false;
        }
        CompoundTag shot = list.getCompound(0);
        ResourceLocation id = ResourceLocation.tryParse(shot.getString("Jutsu"));
        Tier tier = Tier.byKey(shot.getString("Tier"));
        if (id == null || tier == null || JutsuData.get(id) == null) {
            list.remove(0); // a scroll for a jutsu that's gone: it crumbles
            kote.getOrCreateTag().put("Loaded", list);
            return false;
        }
        if (!JutsuCaster.fireStored(player, id, tier.power)) {
            return false;
        }
        list.remove(0);
        kote.getOrCreateTag().put("Loaded", list);
        player.getCooldowns().addCooldown(kote.getItem(), COOLDOWN);
        player.level().playSound(null, player.blockPosition(), SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 0.8f, 0.7f);
        caught(player);
        return true;
    }

    // ================================================================ cheating

    /** Whether {@code observer} sees {@code player}: close, in sight, turned their way. */
    public static boolean sees(LivingEntity observer, Player player) {
        if (observer == null || !observer.isAlive() || observer.level() != player.level() || observer.distanceTo(player) > SEEN_RANGE
                || !observer.hasLineOfSight(player)) {
            return false;
        }
        Vec3 look = observer.getViewVector(1f);
        Vec3 to = player.getEyePosition().subtract(observer.getEyePosition()).normalize();
        return look.dot(to) >= SEEN_COS;
    }

    /**
     * A Kote just went off: an examiner or a sparring master who sees it disqualifies you. Returns whether you were
     * caught.
     */
    public static boolean caught(Player player) {
        if (!(player.level() instanceof ServerLevel level)) {
            return false;
        }
        Entity examiner = com.noirm.mission.Exams.examiner(player);
        if (examiner instanceof LivingEntity watcher && sees(watcher, player)) {
            com.noirm.mission.Exams.fail(player, "exam.noirm.failed.kote");
            return true;
        }
        for (MasterNinja master : level.getEntitiesOfClass(MasterNinja.class, player.getBoundingBox().inflate(SEEN_RANGE),
                m -> m.isSparring() && m.sparPartner() == player)) {
            if (sees(master, player)) {
                master.endSpar(false, "message.noirm.master.kote_caught");
                return true;
            }
        }
        return false;
    }

    // ================================================================ ninjas

    /** Gives a ninja a Kote with 2–3 scrolls (worn on the off hand). Kara get better scrolls. */
    public static void arm(SparringNinja ninja, RandomSource random, boolean kara) {
        ListTag list = new ListTag();
        int n = 2 + random.nextInt(2);
        for (int i = 0; i < n; i++) {
            ResourceLocation id = randomShopJutsu(random);
            if (id == null) {
                break;
            }
            Tier tier = rollTier(random, kara ? Tier.MASTERWORK : Tier.FINE);
            if (kara && tier == Tier.CRUDE) {
                tier = Tier.STANDARD;
            }
            CompoundTag shot = new CompoundTag();
            shot.putString("Jutsu", id.toString());
            shot.putString("Tier", tier.key());
            list.add(shot);
        }
        ninja.getPersistentData().put(NPC_KEY, list);
        ninja.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(BodyTech.KOTE.get()));
        ninja.setDropChance(EquipmentSlot.OFFHAND, 0.25f);
    }

    /** Scrolls a ninja still has loaded. */
    public static int npcShots(LivingEntity ninja) {
        return ninja.getPersistentData().getList(NPC_KEY, Tag.TAG_COMPOUND).size();
    }

    /** A ninja fires its next loaded scroll (it already faces its target). Returns whether something went off. */
    public static boolean npcFire(LivingEntity ninja) {
        ListTag list = ninja.getPersistentData().getList(NPC_KEY, Tag.TAG_COMPOUND);
        if (list.isEmpty()) {
            return false;
        }
        CompoundTag shot = list.getCompound(0);
        ResourceLocation id = ResourceLocation.tryParse(shot.getString("Jutsu"));
        Tier tier = Tier.byKey(shot.getString("Tier"));
        boolean fired = id != null && tier != null && JutsuCaster.fireStored(ninja, id, tier.power);
        if (fired || id == null || tier == null) {
            list.remove(0);
            ninja.getPersistentData().put(NPC_KEY, list);
        }
        if (fired) {
            ninja.level().playSound(null, ninja.blockPosition(), SoundEvents.CROSSBOW_SHOOT, SoundSource.HOSTILE, 0.8f, 0.7f);
        }
        return fired;
    }

    // ================================================================ shops

    /** Kote goods in a shop's rows: parts and cheap scrolls at the weaponsmith, any scroll at the scroll seller, the black market's Kote. */
    public static void addShopRows(com.noirm.entity.VillageMerchant merchant, List<com.noirm.economy.Shop.Row> rows) {
        int shop = merchant.shop();
        long day = merchant.level().getDayTime() / 24000L;
        RandomSource random = RandomSource.create(merchant.getUUID().getMostSignificantBits() ^ day * 31L);
        int scrolls = 0;
        Tier best = Tier.CRUDE;
        if (shop == com.noirm.entity.VillageMerchant.SHOP_WEAPONS) {
            rows.add(new com.noirm.economy.Shop.Row(new ItemStack(BodyTech.SCIENTIFIC_PARTS.get()), PARTS_PRICE, false,
                    com.noirm.mission.PlayerRank.ACADEMY));
            scrolls = 2;
            best = Tier.STANDARD;
        } else if (shop == com.noirm.entity.VillageMerchant.SHOP_SCROLLS) {
            scrolls = 3;
            best = Tier.MASTERWORK;
        } else if (shop == com.noirm.entity.VillageMerchant.SHOP_BLACK_MARKET) {
            rows.add(new com.noirm.economy.Shop.Row(new ItemStack(BodyTech.KOTE.get()), KOTE_PRICE, false, com.noirm.mission.PlayerRank.ACADEMY));
            rows.add(new com.noirm.economy.Shop.Row(new ItemStack(BodyTech.SCIENTIFIC_PARTS.get()), PARTS_PRICE * 2 / 3, false,
                    com.noirm.mission.PlayerRank.ACADEMY));
            scrolls = 2;
            best = Tier.MASTERWORK;
        }
        for (int i = 0; i < scrolls; i++) {
            ResourceLocation id = randomShopJutsu(random);
            if (id != null) {
                Tier tier = rollTier(random, best);
                rows.add(new com.noirm.economy.Shop.Row(scroll(id, tier), tier.price, false, com.noirm.mission.PlayerRank.ACADEMY));
            }
        }
    }

    /** Shop prices: one scientific part, a Kote (only the black market sells one ready-made). */
    public static final int PARTS_PRICE = 60, KOTE_PRICE = 1500;

    static ResourceLocation id(String path) {
        return Noirm.id(path);
    }
}
