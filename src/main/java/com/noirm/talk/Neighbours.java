package com.noirm.talk;

import com.noirm.clanlife.Spar;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.VillageMerchant;
import com.noirm.jutsu.JutsuBook;
import com.noirm.jutsu.JutsuData;
import com.noirm.jutsu.JutsuDefinition;
import com.noirm.master.Apprentices;
import com.noirm.master.MasterSystem;
import com.noirm.master.MasterTalk;
import com.noirm.master.Pupils;
import com.noirm.master.method.Methods;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.training.TrainingSystem;
import com.noirm.weapon.WeaponMoves;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Everybody who isn't a master (docs/WAVE_MASTERS_PEOPLE.md): guards, students, ninjas of a clan, the people of a village. All of them talk, and every one of them knows one
 * thing worth knowing. A ninja will have a friendly fight with you, and whoever you beat may show you a jutsu of theirs. And now and then somebody who carries water or folds
 * laundry is more than that ({@link #HIDDEN}): three errands, a day apart, and they tell you what you have been practising.
 */
public final class Neighbours {
    /** The masters nobody knows are masters. */
    public static final List<String> HIDDEN = List.of("hidden_ferryman", "hidden_cook", "hidden_gravekeeper", "hidden_bellringer", "hidden_washerwoman", "hidden_roofer");
    /** One of so many grown villagers is one of them. */
    public static final int RARE = 14;
    /** Put on a villager to make them one ({@code /noirm talk hidden}, tests). */
    public static final String TAG = "NoirmHidden";
    /** Days before the same person has something new to teach, and how much they have in all. */
    public static final int REST = 2, KNOW = 3;
    public static final float LESSON_XP = 45f, SPAR_XP = 25f;
    /** So many different people taught you something: what the street gives (gift of {@code street_1} to {@code street_3}). */
    public static final int[] STREET = {5, 15, 30};
    private static final String CROWD = "everybody";

    private Neighbours() {}

    // ------------------------------------------------------------ who

    /** Which hidden master a villager is, or "". */
    public static String hidden(LivingEntity who) {
        String told = who.getPersistentData().getString(TAG);
        if (!told.isEmpty()) {
            return HIDDEN.contains(told) ? told : "";
        }
        if (!(who instanceof VillageMerchant v) || v.role() != VillageMerchant.Role.CIVILIAN) {
            return "";
        }
        int roll = Math.floorMod((int) (who.getUUID().getMostSignificantBits() ^ who.getUUID().getLeastSignificantBits() >>> 20), RARE * HIDDEN.size());
        return roll < HIDDEN.size() ? HIDDEN.get(roll) : "";
    }

    /** How somebody talks. */
    public static People.Person person(LivingEntity who) {
        if (who instanceof SparringNinja n) {
            return Pupils.is(n) ? Pupils.person(n) : People.get(switch (n.villageRole()) {
                case "GUARD", "PATROL" -> "guard";
                case "TRAINEE", "CHILD" -> "trainee";
                default -> n.isBaby() ? "trainee" : "shinobi";
            });
        }
        String hidden = hidden(who);
        return People.get(!hidden.isEmpty() ? hidden : who.isBaby() ? "trainee" : "villager");
    }

    /** Would they stop to talk? Not in a fight, not to somebody with a tool in their hand that is meant for them. */
    public static boolean listens(ServerPlayer player, SparringNinja ninja) {
        ItemStack held = player.getMainHandItem();
        return !player.isShiftKeyDown() && ninja.getTarget() == null && !ninja.isFighting() && !ninja.isYielded() && !ninja.inCrew() && !Spar.sparring(ninja)
                && !ninja.wouldChallenge(player) && (held.isEmpty() || WeaponMoves.movesetOf(player) != null);
    }

    // ------------------------------------------------------------ talking

    /** Something a villager lets drop as you turn to them: on their own paper, and part of the talk if one begins. */
    public static void aside(ServerPlayer player, net.minecraft.world.entity.Entity who, Component line) {
        if (who instanceof LivingEntity one) {
            Talk.tell(player, one, person(one), line, false);
        }
    }

    public static Talk.Conversation open(ServerPlayer player, LivingEntity who) {
        People.Person person = person(who);
        Talk.Conversation now = Talk.of(player);
        if (now != null && now.who == who) {
            return now;
        }
        com.noirm.combat.CombatSystem.setCombatMode(player, false);
        Talk.Conversation c = Talk.open(player, who, person);
        if (c == null) {
            return null;
        }
        TalkData.Memory m = memory(c);
        boolean own = person.id().startsWith("hidden_");
        if (own && !who.hasCustomName()) {
            who.setCustomName(Component.translatable("talk.noirm.who." + person.id())); // now you know their name
        }
        if (c.facts.contains("first")) {
            c.say("meet");
        } else if (own && Methods.number(m, "chore") >= 3) {
            c.say("after");
        } else if (who instanceof VillageMerchant v && !own && c.random().nextInt(2) == 0) {
            c.say(v.line());
        } else {
            c.say("hello");
        }
        menu(c);
        return c;
    }

    private static TalkData.Memory memory(Talk.Conversation c) {
        return c.data.talk().of(TalkFacts.memoryOf(c.who, c.person));
    }

    private static void menu(Talk.Conversation c) {
        List<Talk.Option> o = new ArrayList<>();
        if (c.person.id().startsWith("hidden_")) {
            chores(c, o);
        } else {
            o.add(new Talk.Option(Plans.you("learn"), Neighbours::learn));
        }
        if (c.who instanceof SparringNinja n) {
            o.add(new Talk.Option(Plans.you("spar"), x -> spar(x, n)));
            ResourceLocation jutsu = Methods.number(memory(c), "beat") > 0 ? lesson(c.data, n) : null;
            if (jutsu != null) {
                o.add(new Talk.Option(Plans.you("jutsu", Component.translatable("jutsu." + jutsu.getNamespace() + "." + jutsu.getPath().replace('/', '.'))), x -> show(x, jutsu)));
            }
        }
        o.add(new Talk.Option(Plans.you("how"), x -> {
            x.say("how");
            menu(x);
        }));
        o.add(new Talk.Option(Plans.you("news"), x -> {
            Component rumour = x.random().nextInt(3) == 0 ? com.noirm.master.MasterRoaming.rumour(x.player) : null;
            if (rumour == null) {
                x.say("news");
            } else {
                x.say(rumour);
            }
            menu(x);
        }));
        o.add(new Talk.Option(Plans.you("bye"), x -> {
            x.say("bye");
            x.end();
        }));
        c.ask(o);
    }

    // ------------------------------------------------------------ the one thing everybody knows

    /** What somebody is good for: always the same. */
    static TrainingSystem.Stat subject(LivingEntity who) {
        TrainingSystem.Stat[] all = TrainingSystem.Stat.values();
        return switch (person(who).id()) {
            case "guard" -> TrainingSystem.Stat.DURABILITY;
            case "trainee" -> TrainingSystem.Stat.RESERVES;
            default -> all[Math.floorMod(who.getUUID().hashCode(), all.length)];
        };
    }

    private static void learn(Talk.Conversation c) {
        TalkData.Memory m = memory(c);
        int today = (int) Apprentices.day(c.player.level()), times = Methods.number(m, "taught");
        if (times >= KNOW) {
            c.say("learn.done");
            menu(c);
            return;
        }
        if (times > 0 && today < Methods.number(m, "taughtday") + REST) {
            c.say("learn.tomorrow");
            menu(c);
            return;
        }
        c.say("learn.ask");
        m.flags.put("taught", String.valueOf(times + 1));
        m.flags.put("taughtday", String.valueOf(today));
        m.liking += 2;
        TrainingSystem.Stat stat = subject(c.who);
        TrainingSystem.grant(c.player, stat, LESSON_XP * (1f + 0.35f * times));
        if (times == 0) {
            crowd(c);
        }
        c.data.markDirty();
        menu(c);
    }

    /** Somebody new taught you something: the whole street is your teacher. */
    private static void crowd(Talk.Conversation c) {
        TalkData.Memory all = c.data.talk().of(CROWD);
        int n = Methods.number(all, "teachers") + 1;
        all.flags.put("teachers", String.valueOf(n));
        for (int i = 0; i < STREET.length; i++) {
            if (n >= STREET[i] && Boosts.give(c.player, c.data, People.get("street_" + (i + 1)))) {
                c.say(Component.translatable("talk.noirm.street.gift", n));
                return;
            }
        }
        c.player.displayClientMessage(Component.translatable("talk.noirm.street.count", n).withStyle(ChatFormatting.GOLD), true);
    }

    public static int teachers(ShinobiData data) {
        return Methods.number(data.talk().ifKnown(CROWD), "teachers");
    }

    // ------------------------------------------------------------ a friendly fight, and a jutsu for who wins it

    private static void spar(Talk.Conversation c, SparringNinja n) {
        if (c.player.getHealth() < c.player.getMaxHealth() * MasterSystem.SPAR_MIN_HEALTH) {
            c.say("spar.hurt");
            menu(c);
            return;
        }
        ServerPlayer player = c.player;
        People.Person person = c.person;
        Component yes = null;
        People.Line line = c.pick("spar");
        if (line != null) {
            yes = line.text(player.getName());
        }
        c.close();
        if (!Spar.start(player, n, won -> sparred(player, n, won))) {
            return;
        }
        if (yes != null) {
            Talk.gesture(n, line.gesture());
            Talk.tell(player, n, person, yes, false);
        }
    }

    /** It is over, and nobody is cross. */
    static void sparred(ServerPlayer player, SparringNinja n, boolean won) {
        com.noirm.combat.CombatSystem.setCombatMode(player, false);
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return;
        }
        People.Person person = person(n);
        TalkData.Memory m = data.talk().of(TalkFacts.memoryOf(n, person));
        int today = (int) Apprentices.day(player.level());
        if (won) {
            m.flags.put("beat", "1");
        }
        if (Methods.number(m, "sparday") != today + 1) {
            m.flags.put("sparday", String.valueOf(today + 1));
            m.liking += won ? 2 : 1;
            TrainingSystem.grant(player, TrainingSystem.Stat.TAIJUTSU, SPAR_XP * (won ? 1.5f : 1f));
        }
        MasterTalk.later(player, 30, () -> {
            if (n.isAlive() && player.distanceTo(n) < 24) {
                Talk.face(n, player);
                Talk.remark(player, n, person, won ? "spar.won" : "spar.lost", false);
            }
        });
    }

    /** A jutsu of theirs you could learn: small ones, in a nature you have. Null when there is none. */
    public static ResourceLocation lesson(ShinobiData data, SparringNinja n) {
        for (ResourceLocation id : n.knownJutsu()) {
            JutsuDefinition def = JutsuData.get(id);
            if (def != null && ("C".equals(def.rank()) || "D".equals(def.rank()) || "E".equals(def.rank())) && def.requires().isEmpty() && def.mode().isEmpty() && def.nature().isPresent()
                    && data.identity().affinity(def.nature().get()) > 0f && !JutsuBook.DODGES.contains(id) && !data.jutsu().knows(id)) {
                return id;
            }
        }
        return null;
    }

    private static void show(Talk.Conversation c, ResourceLocation jutsu) {
        TalkData.Memory all = c.data.talk().of(CROWD);
        int today = (int) Apprentices.day(c.player.level());
        if (today < Methods.number(all, "jutsuday") + REST && all.flags.containsKey("jutsuday")) {
            c.say("learn.tomorrow"); // one at a time: a jutsu wants practice
            menu(c);
            return;
        }
        if (c.data.jutsu().learn(jutsu, false)) {
            c.data.jutsu().equipIfRoom(jutsu);
            all.flags.put("jutsuday", String.valueOf(today));
            c.say("jutsu.shown");
            Talk.gesture(c.who, "point");
            c.player.sendSystemMessage(Component.translatable("talk.noirm.jutsu.got", Component.translatable("jutsu." + jutsu.getNamespace() + "." + jutsu.getPath().replace('/', '.')),
                    c.who.getDisplayName()).withStyle(ChatFormatting.GOLD));
            com.noirm.workout.Workouts.golden(c.player.serverLevel(), c.player, 24);
            c.data.markPowersDirty();
        }
        menu(c);
    }

    // ------------------------------------------------------------ errands that aren't errands

    private record Chore(Item item, int count) {}

    private static Chore chore(People.Person person, int n) {
        var all = person.method().getAsJsonArray("chores");
        if (all == null || n >= all.size()) {
            return null;
        }
        var one = all.get(n).getAsJsonArray();
        Item item = ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(one.get(0).getAsString()));
        return item == null ? null : new Chore(item, one.get(1).getAsInt());
    }

    private static void chores(Talk.Conversation c, List<Talk.Option> o) {
        TalkData.Memory m = memory(c);
        int done = Methods.number(m, "chore");
        Chore chore = chore(c.person, done);
        if (chore == null) {
            return;
        }
        if (Methods.number(m, "choreon") != done + 1) {
            o.add(new Talk.Option(Plans.you("chore"), x -> {
                if (Methods.number(m, "choreday") == (int) Apprentices.day(x.player.level()) + 1) {
                    x.say("learn.tomorrow");
                } else {
                    x.say("chore." + (done + 1));
                    m.flags.put("choreon", String.valueOf(done + 1));
                    x.data.markDirty();
                }
                menu(x);
            }));
        } else if (c.player.getInventory().countItem(chore.item) >= chore.count || c.player.getAbilities().instabuild) {
            o.add(new Talk.Option(Plans.you("chore.give", chore.item.getDescription(), chore.count), x -> give(x, chore, done)));
        } else {
            o.add(new Talk.Option(Plans.you("chore.what"), x -> {
                x.say("chore." + (done + 1));
                menu(x);
            }));
        }
    }

    private static void give(Talk.Conversation c, Chore chore, int done) {
        if (!c.player.getAbilities().instabuild) {
            c.player.getInventory().clearOrCountMatchingItems(s -> s.is(chore.item), chore.count, c.player.inventoryMenu.getCraftSlots());
        }
        TalkData.Memory m = memory(c);
        m.flags.put("chore", String.valueOf(done + 1));
        m.flags.put("choreday", String.valueOf((int) Apprentices.day(c.player.level()) + 1));
        m.liking += 4;
        TrainingSystem.grant(c.player, subject(c.who), LESSON_XP * 1.5f);
        if (chore(c.person, done + 1) == null) {
            c.say("gift"); // what it was all for
            Talk.gesture(c.who, "bow");
            Boosts.give(c.player, c.data, c.person);
            crowd(c);
        } else {
            c.say("chore.thanks");
        }
        c.data.markDirty();
        menu(c);
    }

    /** Is there one of them near? People whisper about it. */
    static boolean oneNear(Entity who) {
        return !who.level().getEntitiesOfClass(VillageMerchant.class, who.getBoundingBox().inflate(64, 24, 64), v -> v != who && !hidden(v).isEmpty()).isEmpty();
    }
}
