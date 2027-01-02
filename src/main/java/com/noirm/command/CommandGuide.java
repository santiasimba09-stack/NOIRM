package com.noirm.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.noirm.Noirm;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The map of every {@code /noirm} command, by section, and the clickable {@code /noirm help}.
 *
 * <p>Each entry has the syntax shown to the player, a concrete example (a game test parses every
 * example, so this list can't drift from the real commands) and a description in the lang files
 * ({@code help.noirm.<section>.<key>}). Add a command here when you add one to a command class.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class CommandGuide {
    /** One documented command. */
    public record Entry(String section, String key, String syntax, String example, boolean cheats) {
        public String descriptionKey() {
            return "help.noirm." + section + "." + key;
        }
    }

    private static final Map<String, List<Entry>> SECTIONS = new LinkedHashMap<>();

    static {
        section("me")
                .add("profile", "/noirm me", "/noirm me", false)
                .add("heal", "/noirm me heal", "/noirm me heal", true)
                .add("max", "/noirm me max", "/noirm me max", true)
                .add("meditate", "/noirm meditate", "/noirm meditate", false)
                .add("nature", "/noirm me nature <0-100>", "/noirm me nature 50", true)
                .add("stats", "/noirm me stats <speed> <taijutsu> <vitality> <reserves> [<ctl> <wil>]", "/noirm me stats 30 40 25 20 15 15", true)
                .add("stat", "/noirm stat <speed|taijutsu|vitality|reserves|ctl|wil> <1-100>", "/noirm stat ctl 50", true)
                .add("skill", "/noirm stat skill <kenjutsu|strength|seals|...> <1-100>", "/noirm stat skill kenjutsu 50", true)
                .add("stat_dur", "/noirm stat dur <1-10000>", "/noirm stat dur 60", true)
                .add("bars", "/noirm stats", "/noirm stats", false)
                .add("set", "/noirm set <chakra|stamina> <value>", "/noirm set chakra 80", true)
                .add("max_bar", "/noirm max <chakra|stamina> <value>", "/noirm max chakra 300", true)
                .add("refill", "/noirm refill", "/noirm refill", true)
                .add("resolve", "/noirm resolve <0-100>", "/noirm resolve 100", true)
                .add("awaken", "/noirm awaken", "/noirm awaken", true)
                .add("creator", "/noirm creator", "/noirm creator", false)
                .add("creator_height", "/noirm creator height <0.85-1.15>", "/noirm creator height 1.1", false)
                .add("creator_reroll", "/noirm creator reroll", "/noirm creator reroll", true)
                .add("creator_skip", "/noirm creator skip", "/noirm creator skip", true)
                .add("creator_set", "/noirm creator set <part> <option>", "/noirm creator set hair drill_spikes", true)
                .add("creator_colour", "/noirm creator colour <colour> <rrggbb>", "/noirm creator colour hair2 38D0C0", true);
        section("combat")
                .add("mode", "/noirm combat <on|off>", "/noirm combat on", false)
                .add("style", "/noirm style", "/noirm style", false)
                .add("style_set", "/noirm style set <style>", "/noirm style set strong_fist", true)
                .add("style_learn", "/noirm style learn <style|all>", "/noirm style learn water_stream", true)
                .add("moves", "/noirm style moves [style]", "/noirm style moves garou", false)
                .add("anim", "/noirm anim <animation> [ticks] [targets]", "/noirm anim noirm:quick_jab 30", true)
                .add("flow", "/noirm flow", "/noirm flow", false)
                .add("flow_deck", "/noirm flow deck <position> <light|heavy|third> <move>", "/noirm flow deck prowl third garou/throat_feint", false)
                .add("flow_hunger", "/noirm flow hunger <0-100>", "/noirm flow hunger 100", true)
                .add("flow_water", "/noirm flow water <0-100>", "/noirm flow water 100", true)
                .add("flow_mastery", "/noirm flow mastery <hits> <move>", "/noirm flow mastery 60 garou/fang_rake", true)
                .add("flow_learn", "/noirm flow learn <move>", "/noirm flow learn strong_fist/back_kick", true)
                .add("flow_hunt", "/noirm flow hunt [stop]", "/noirm flow hunt", false)
                .add("flow_hunt_skip", "/noirm flow hunt skip", "/noirm flow hunt skip", true)
                .add("flow_book", "/noirm flow book", "/noirm flow book", false)
                .add("flow_mimic", "/noirm flow mimic <light|heavy|third> <move|auto>", "/noirm flow mimic heavy basic/jab", false)
                .add("flow_fragment", "/noirm flow fragment <style|none>", "/noirm flow fragment none", false);
        section("clan")
                .add("show", "/noirm clan", "/noirm clan", false)
                .add("list", "/noirm clan list", "/noirm clan list", false)
                .add("set", "/noirm clan set <clan>", "/noirm clan set uchiha", true)
                .add("reroll", "/noirm clan reroll", "/noirm clan reroll", true)
                .add("new", "/noirm clan new", "/noirm clan new", true)
                .add("perks", "/noirm clan perks [clan]", "/noirm clan perks uzumaki", false)
                .add("natures", "/noirm nature list", "/noirm nature list", true)
                .add("nature_add", "/noirm nature add <nature>", "/noirm nature add water", true)
                .add("nature_remove", "/noirm nature remove <nature>", "/noirm nature remove water", true)
                .add("nature_all", "/noirm nature all", "/noirm nature all", true)
                .add("drills", "/noirm drills", "/noirm drills", false)
                .add("nature_train", "/noirm nature train <nature> <0-100>", "/noirm nature train wind 90", true)
                .add("nature_hidden", "/noirm nature hidden <nature>", "/noirm nature hidden earth", true);
        section("bloodline")
                .add("show", "/noirm bloodline", "/noirm bloodline", false)
                .add("second", "/noirm bloodline second <clan>", "/noirm bloodline second hozuki", true)
                .add("teach", "/noirm bloodline teach <clan>", "/noirm bloodline teach nara", true)
                .add("pure", "/noirm bloodline pure", "/noirm bloodline pure", true)
                .add("awaken", "/noirm bloodline awaken", "/noirm bloodline awaken", true)
                .add("release", "/noirm bloodline release [nature]", "/noirm bloodline release lava", true)
                .add("chakra", "/noirm bloodline chakra", "/noirm bloodline chakra", true)
                .add("roll", "/noirm bloodline roll", "/noirm bloodline roll", true);
        section("trait")
                .add("list", "/noirm trait list", "/noirm trait list", false)
                .add("list_all", "/noirm trait list all", "/noirm trait list all", false)
                .add("give", "/noirm trait give <talent>", "/noirm trait give natural_sealer", true)
                .add("take", "/noirm trait take <talent>", "/noirm trait take natural_sealer", true)
                .add("reroll", "/noirm trait reroll", "/noirm trait reroll", true);
        section("jutsu")
                .add("list", "/noirm jutsu list", "/noirm jutsu list", false)
                .add("loadout", "/noirm jutsu loadout", "/noirm jutsu loadout", false)
                .add("learn", "/noirm jutsu learn <jutsu|all>", "/noirm jutsu learn noirm:katon/great_fireball", true)
                .add("learn_nature", "/noirm jutsu learn nature <nature>", "/noirm jutsu learn nature fire", true)
                .add("forget", "/noirm jutsu forget <jutsu|all>", "/noirm jutsu forget noirm:katon/great_fireball", true)
                .add("equip", "/noirm jutsu equip <slot> <jutsu>", "/noirm jutsu equip 1 noirm:katon/great_fireball", true)
                .add("unequip", "/noirm jutsu unequip <slot|all>", "/noirm jutsu unequip 1", true)
                .add("mastery", "/noirm jutsu mastery <jutsu> <0-5>", "/noirm jutsu mastery noirm:katon/great_fireball 3", true)
                .add("mastery_all", "/noirm jutsu mastery all <0-5>", "/noirm jutsu mastery all 5", true)
                .add("ready", "/noirm jutsu ready", "/noirm jutsu ready", true)
                .add("show", "/noirm jutsu show <jutsu>", "/noirm jutsu show noirm:byakugan/twin_lion_fists", true);
        section("arts")
                .add("training", "/noirm training", "/noirm training", false)
                .add("training_open", "/noirm training open", "/noirm training open", false)
                .add("shape", "/noirm shape", "/noirm shape", false)
                .add("shape_train", "/noirm shape train <shape>", "/noirm shape train ball", false)
                .add("shape_set", "/noirm shape set <shape> <0-3>", "/noirm shape set ball 3", true)
                .add("shape_progress", "/noirm shape progress <shape> <0-100>", "/noirm shape progress blade 90", true)
                .add("shape_fuse", "/noirm shape fuse <shape> <nature>", "/noirm shape fuse ball wind", true)
                .add("fusion", "/noirm fusion", "/noirm fusion", false)
                .add("fusion_start", "/noirm fusion start <nature>", "/noirm fusion start wood", false)
                .add("fusion_force", "/noirm fusion force <nature>", "/noirm fusion force wood", true)
                .add("fusion_progress", "/noirm fusion progress <0-100>", "/noirm fusion progress 100", true)
                .add("fusion_fail", "/noirm fusion fail", "/noirm fusion fail", true)
                .add("fusion_abandon", "/noirm fusion abandon", "/noirm fusion abandon", false);
        section("eyes")
                .add("show", "/noirm eyes", "/noirm eyes", false)
                .add("tree", "/noirm eyes tree [skill]", "/noirm eyes tree far_hands", false)
                .add("ledger", "/noirm eyes ledger", "/noirm eyes ledger", false)
                .add("clear", "/noirm eyes clear", "/noirm eyes clear", true)
                .add("tree_all", "/noirm eyes tree all", "/noirm eyes tree all", true)
                .add("tree_reset", "/noirm eyes tree reset", "/noirm eyes tree reset", true)
                .add("awaken", "/noirm eyes awaken", "/noirm eyes awaken", true)
                .add("moment", "/noirm eyes moment <loss|payback|last_stand|untouched|shield|eye_to_eye>", "/noirm eyes moment last_stand", true)
                .add("heart", "/noirm eyes heart <hate|love <0-100>|open|dark|back|returned>", "/noirm eyes heart love 40", true)
                .add("shock", "/noirm eyes shock <seconds>", "/noirm eyes shock 0", true)
                .add("thought", "/noirm eyes thought <mercy|kinship|forget|longing|companion|lift>", "/noirm eyes thought longing", true)
                .add("crow", "/noirm eyes crow <sharingan|ability>", "/noirm eyes crow sharingan", true)
                .add("duel", "/noirm eyes duel", "/noirm eyes duel", true)
                .add("clanlife", "/noirm clanlife", "/noirm clanlife", false)
                .add("clanlife_visit", "/noirm clanlife visit <uchiha|hyuga|shrine> [spot]", "/noirm clanlife visit uchiha shrine", true)
                .add("clanlife_build", "/noirm clanlife build <uchiha|hyuga|shrine>", "/noirm clanlife build shrine", true)
                .add("clanlife_fan", "/noirm clanlife fan <0-4>", "/noirm clanlife fan 4", true)
                .add("clanlife_jail", "/noirm clanlife jail", "/noirm clanlife jail", true)
                .add("clanlife_massacre", "/noirm clanlife massacre <signs|tonight|over|undo>", "/noirm clanlife massacre signs", true)
                .add("clanlife_talk", "/noirm clanlife talk <head_uchiha|captain|head_hyuga|heir|dojo|branch|elder>", "/noirm clanlife talk dojo", true)
                .add("clanlife_house", "/noirm clanlife house <main|branch>", "/noirm clanlife house branch", true)
                .add("clanlife_respect", "/noirm clanlife respect <-100..100>", "/noirm clanlife respect 60", true)
                .add("clanlife_seal", "/noirm clanlife seal <use|brand|free>", "/noirm clanlife seal brand", true)
                .add("clanlife_order", "/noirm clanlife order", "/noirm clanlife order", true)
                .add("clanlife_bird", "/noirm clanlife bird <0-3>", "/noirm clanlife bird 2", true)
                .add("clanlife_stolen", "/noirm clanlife stolen <tonight|letter|dawn|undo>", "/noirm clanlife stolen undo", true)
                .add("clanlife_hunters", "/noirm clanlife hunters <cloud|mist|hyuga>", "/noirm clanlife hunters cloud", true)
                .add("clanlife_itachi", "/noirm clanlife itachi <comes|pupil|ill|forget>", "/noirm clanlife itachi forget", true)
                .add("clanlife_shisui", "/noirm clanlife shisui <meet|saved|caught|forget>", "/noirm clanlife shisui forget", true)
                .add("clanlife_obito", "/noirm clanlife obito <meet|fought|stood|forget>", "/noirm clanlife obito forget", true)
                .add("clanlife_rivals", "/noirm clanlife rivals", "/noirm clanlife rivals", true)
                .add("rinnegan", "/noirm rinnegan", "/noirm rinnegan", false)
                .add("rinnegan_give", "/noirm rinnegan give <none|one|both|borrowed>", "/noirm rinnegan give both", true)
                .add("rinnegan_path", "/noirm rinnegan path <deva|asura|animal|preta|human|naraka|outer>", "/noirm rinnegan path deva", true)
                .add("rinnegan_master", "/noirm rinnegan master <0-100> [path]", "/noirm rinnegan master 60", true)
                .add("rinnegan_centre", "/noirm rinnegan centre", "/noirm rinnegan centre", true)
                .add("rinnegan_stir", "/noirm rinnegan stir", "/noirm rinnegan stir", true)
                .add("rinnegan_dream", "/noirm rinnegan dream <1-5>", "/noirm rinnegan dream 1", true)
                .add("rinnegan_open", "/noirm rinnegan open [fight]", "/noirm rinnegan open fight", true)
                .add("rinnegan_sage", "/noirm rinnegan sage", "/noirm rinnegan sage", true)
                .add("rinnegan_rested", "/noirm rinnegan rested", "/noirm rinnegan rested", true)
                .add("rinnegan_push", "/noirm rinnegan push <0.0-2.0>", "/noirm rinnegan push 0.5", true)
                .add("rinnegan_use", "/noirm rinnegan use <first|second|eye_first|eye_second> [ticks]", "/noirm rinnegan use second 60", true)
                .add("rinnegan_beast", "/noirm rinnegan beast <chameleon|dog|bird|rhino|ox|centipede|lobster|panda>", "/noirm rinnegan beast ox", true)
                .add("rinnegan_meet", "/noirm rinnegan meet <ninja|madara|nagato|stranger>", "/noirm rinnegan meet stranger", true)
                .add("rinnegan_comes", "/noirm rinnegan comes <%s>".formatted(String.join("|", com.noirm.rinnegan.RinneCalls.WHO)), "/noirm rinnegan comes challenger", true)
                .add("rinnegan_moon", "/noirm rinnegan moon [massive | x y z]", "/noirm rinnegan moon massive", true)
                .add("rinnegan_moon_rise", "/noirm rinnegan moon <rise|go>", "/noirm rinnegan moon rise", true)
                .add("rinnegan_moon_gone", "/noirm rinnegan moon gone", "/noirm rinnegan moon gone", false)
                .add("rinnegan_trade", "/noirm rinnegan trade", "/noirm rinnegan trade", true)
                .add("rinnegan_feed", "/noirm rinnegan feed <chakra> [nature]", "/noirm rinnegan feed 40 fire", true)
                .add("rinnegan_door", "/noirm rinnegan door <world|end|home|1|2|3>", "/noirm rinnegan door home", true)
                .add("rinnegan_keep", "/noirm rinnegan keep <1-3>", "/noirm rinnegan keep 1", true)
                .add("sharingan", "/noirm sharingan <0-3>", "/noirm sharingan 3", true)
                .add("sharingan_xp", "/noirm sharingan xp <amount>", "/noirm sharingan xp 300", true)
                .add("pressure", "/noirm sharingan pressure <0-100>", "/noirm sharingan pressure 50", true)
                .add("byakugan", "/noirm byakugan [remove]", "/noirm byakugan", true)
                .add("byakugan_level", "/noirm byakugan level <0-5>", "/noirm byakugan level 3", true)
                .add("byakugan_sun", "/noirm byakugan sun <0-4>", "/noirm byakugan sun 1", true)
                .add("mangekyo", "/noirm mangekyo <info|awaken|clear|eternal>", "/noirm mangekyo info", true)
                .add("mangekyo_strain", "/noirm mangekyo strain <0-100>", "/noirm mangekyo strain 0", true)
                .add("mangekyo_pattern", "/noirm mangekyo pattern <0-23>", "/noirm mangekyo pattern 2", true)
                .add("mangekyo_ability", "/noirm mangekyo ability <left|right> <ability>", "/noirm mangekyo ability left amaterasu", true)
                .add("mangekyo_items", "/noirm mangekyo <eye <1-3>|eyes>", "/noirm mangekyo eyes", true)
                .add("mangekyo_susanoo", "/noirm mangekyo susanoo <raise|xp|color>", "/noirm mangekyo susanoo 600", true)
                .add("mangekyo_npc", "/noirm mangekyo npc [who]", "/noirm mangekyo npc itachi", true);
        section("spacetime")
                .add("hiraishin", "/noirm hiraishin", "/noirm hiraishin", false)
                .add("marks", "/noirm hiraishin marks", "/noirm hiraishin marks", false)
                .add("clear", "/noirm hiraishin clear", "/noirm hiraishin clear", false)
                .add("give", "/noirm hiraishin give", "/noirm hiraishin give", true)
                .add("legend", "/noirm hiraishin legend", "/noirm hiraishin legend", true)
                .add("genjutsu_list", "/noirm genjutsu list", "/noirm genjutsu list", false)
                .add("genjutsu_test", "/noirm genjutsu test <scene> [targets]", "/noirm genjutsu test noirm:tsukuyomi", true);
        section("beast")
                .add("show", "/noirm beast", "/noirm beast", false)
                .add("seal", "/noirm biju seal <1-9>", "/noirm biju seal 9", true)
                .add("release", "/noirm biju release", "/noirm biju release", true)
                .add("bond", "/noirm beast bond <-100-100>", "/noirm beast bond 100", true)
                .add("tails", "/noirm beast tails <1-9>", "/noirm beast tails 4", true)
                .add("spawn", "/noirm beast spawn <1-9>", "/noirm beast spawn 1", true);
        section("crew")
                .add("list", "/noirm crew", "/noirm crew", false)
                .add("recruit", "/noirm crew recruit", "/noirm crew recruit", true)
                .add("order", "/noirm crew order <follow|wait|guard|patrol|train|meditate>", "/noirm crew order guard", false)
                .add("clones", "/noirm clones", "/noirm clones", false)
                .add("clone_job", "/noirm clones job <job> [jutsu|nature]", "/noirm clones job taijutsu", false)
                .add("clones_back", "/noirm clones back", "/noirm clones back", false)
                .add("come", "/noirm crew <come|fallback>", "/noirm crew come", false)
                .add("attack", "/noirm crew attack", "/noirm crew attack", false)
                .add("role", "/noirm crew role <none|bodyguard|vanguard|scout|medic|gatherer>", "/noirm crew role medic", false)
                .add("behaviour", "/noirm crew behaviour <aggressive|defensive|passive>", "/noirm crew behaviour aggressive", false)
                .add("lesson", "/noirm crew lesson <nature>", "/noirm crew lesson fire", false)
                .add("teachjutsu", "/noirm crew teachjutsu <jutsu|all>", "/noirm crew teachjutsu all", false)
                .add("fuse", "/noirm crew fuse <nature>", "/noirm crew fuse wood", false)
                .add("eye", "/noirm crew eye", "/noirm crew eye", false)
                .add("sharingan", "/noirm crew sharingan <0-3>", "/noirm crew sharingan 1", true)
                .add("range", "/noirm crew range <close|mid|far>", "/noirm crew range mid", false)
                .add("jutsu", "/noirm crew jutsu <free|conserve|none>", "/noirm crew jutsu conserve", false)
                .add("summon", "/noirm crew summon", "/noirm crew summon", true)
                .add("heal", "/noirm crew heal", "/noirm crew heal", true)
                .add("respect", "/noirm crew respect <0-100>", "/noirm crew respect 80", true)
                .add("teach", "/noirm crew teach <nature>", "/noirm crew teach water", true)
                .add("dismiss", "/noirm crew dismiss", "/noirm crew dismiss", true);
        section("hound")
                .add("status", "/noirm hound", "/noirm hound", false)
                .add("order", "/noirm hound order <follow|sit|guard|come|attack|track|carry|jacket|ride|pet|howl|recall>", "/noirm hound order carry", false)
                .add("give", "/noirm hound give [wolf|stocky|sighthound|spitz|mastiff]", "/noirm hound give spitz", true)
                .add("stage", "/noirm hound stage <puppy|young|grown|great|giant>", "/noirm hound stage great", true)
                .add("level", "/noirm hound level <1-999>", "/noirm hound level 25", true)
                .add("reroll", "/noirm hound reroll", "/noirm hound reroll", true)
                .add("bond", "/noirm hound bond <0-100>", "/noirm hound bond 80", true)
                .add("xp", "/noirm hound xp <amount>", "/noirm hound xp 200", true)
                .add("remove", "/noirm hound remove", "/noirm hound remove", true);
        section("aburame")
                .add("status", "/noirm aburame", "/noirm aburame", false)
                .add("recall", "/noirm aburame recall", "/noirm aburame recall", false)
                .add("off", "/noirm aburame off", "/noirm aburame off", false)
                .add("on", "/noirm aburame on", "/noirm aburame on", false)
                .add("grant", "/noirm aburame grant [rinkaichu]", "/noirm aburame grant", true)
                .add("set", "/noirm aburame set <count> [species]", "/noirm aburame set 20000 kikaichu", true)
                .add("rank", "/noirm aburame rank <nestling|genin|chunin|jonin|clan_master|living_hive>", "/noirm aburame rank chunin", true)
                .add("vigour", "/noirm aburame vigour <0-100>", "/noirm aburame vigour 90", true)
                .add("adapt", "/noirm aburame adapt <fire|explosion|lightning|cold|poison|wind> <0-40>", "/noirm aburame adapt fire 20", true)
                .add("species", "/noirm aburame species <kikaichu|kidaichu|shokaichu|rinkaichu|kochu>", "/noirm aburame species kidaichu", true)
                .add("bug", "/noirm aburame bug <kind>", "/noirm aburame bug firefly", true)
                .add("strain", "/noirm aburame strain <kind>", "/noirm aburame strain scarab", true)
                .add("incoming", "/noirm aburame incoming <water|fire|lightning|wind>", "/noirm aburame incoming water", true)
                .add("generation", "/noirm aburame generation [count]", "/noirm aburame generation 5", true);
        section("spawn")
                .add("ninja", "/noirm spawn ninja <clan> [tails] [strength]", "/noirm spawn ninja uchiha 0 40", true)
                .add("rogue", "/noirm spawn rogue [strength]", "/noirm spawn rogue 30", true)
                .add("ally", "/noirm spawn ally <clan>", "/noirm spawn ally hyuga", true)
                .add("encounter", "/noirm spawn encounter <type> [strength]", "/noirm spawn encounter squad 30", true)
                .add("dummy", "/noirm spawn dummy", "/noirm spawn dummy", true)
                .add("beast", "/noirm spawn beast <1-9>", "/noirm spawn beast 2", true)
                .add("master", "/noirm spawn master <master>", "/noirm spawn master might_guy", true);
        section("kit")
                .add("list", "/noirm kit list", "/noirm kit list", false)
                .add("give", "/noirm kit <kit>", "/noirm kit tools", true);
        section("world")
                .add("village", "/noirm village <capital|town|outpost> [look]", "/noirm village outpost leaf", true)
                .add("destruction", "/noirm world destruction <on|off>", "/noirm world destruction off", true)
                .add("regen", "/noirm world regen <seconds>", "/noirm world regen 60", true)
                .add("gore", "/noirm world gore <on|off>", "/noirm world gore on", true)
                .add("cleanup", "/noirm world cleanup [radius]", "/noirm world cleanup 32", true)
                .add("config", "/noirm config", "/noirm config", true)
                .add("tech", "/noirm world tech [classic|modern]", "/noirm world tech modern", true);
        section("science")
                .add("gauge", "/noirm gauge", "/noirm gauge", false)
                .add("gauge_other", "/noirm gauge <player|look>", "/noirm gauge look", true)
                .add("scan", "/noirm scan [player]", "/noirm scan", true)
                .add("sim", "/noirm dream [records]", "/noirm dream records", false)
                .add("sim_record", "/noirm dream record", "/noirm dream record", true)
                .add("sim_start", "/noirm dream start <n> [arena] [copies] [level %] [crew]", "/noirm dream start 1 forest 2 125 true", true)
                .add("sim_leave", "/noirm dream leave", "/noirm dream leave", false)
                .add("sim_pin", "/noirm dream <pin|unpin|forget> <n>", "/noirm dream pin 1", false)
                .add("sim_win", "/noirm dream win", "/noirm dream win", true)
                .add("sim_clear", "/noirm dream clear", "/noirm dream clear", true)
                .add("gear", "/noirm gear", "/noirm gear", false)
                .add("gear_weights", "/noirm gear weights <0-5>", "/noirm gear weights 3", true)
                .add("gear_drain", "/noirm gear drain <on|off>", "/noirm gear drain on", true)
                .add("gear_blindfold", "/noirm gear blindfold", "/noirm gear blindfold", true)
                .add("gear_drop", "/noirm gear drop", "/noirm gear drop", true)
                .add("tech", "/noirm tech", "/noirm tech", false)
                .add("tech_use", "/noirm tech <use <what>|clear>", "/noirm tech use scan", true)
                .add("drugs", "/noirm pill give <drug> [grade] [count]", "/noirm pill give neural_accelerator refined 2", true);
        section("run")
                .add("show", "/noirm run", "/noirm run", false)
                .add("card", "/noirm run card", "/noirm run card", false)
                .add("code", "/noirm run code", "/noirm run code", false)
                .add("odds", "/noirm run odds <clans|births|origins|gifts>", "/noirm run odds clans", false)
                .add("preset", "/noirm run preset <preset>", "/noirm run preset chaos", true)
                .add("rolls", "/noirm run rolls <clan|gifts|origin|birth> <0-20>", "/noirm run rolls clan 8", true)
                .add("shared", "/noirm run shared <0-20>", "/noirm run shared 5", true)
                .add("tier", "/noirm run tier <category> <tier> <multiplier>", "/noirm run tier clans kage 4", true)
                .add("item", "/noirm run item <category> <id> <multiplier>", "/noirm run item clans uchiha 0", true)
                .add("canonshare", "/noirm run canonshare <0-100|data>", "/noirm run canonshare 60", true)
                .add("jinchuriki", "/noirm run jinchuriki <percent>", "/noirm run jinchuriki 25", true)
                .add("kekkei", "/noirm run kekkei <multiplier>", "/noirm run kekkei 2", true)
                .add("eyes", "/noirm run eyes <multiplier>", "/noirm run eyes 3", true)
                .add("rule", "/noirm run rule <rule> <true|false>", "/noirm run rule scarce_chakra true", true)
                .add("quirk", "/noirm run quirk <percent>", "/noirm run quirk 100", true)
                .add("gifts", "/noirm run gifts <1-5>", "/noirm run gifts 3", true)
                .add("flaws", "/noirm run flaws <0-3>", "/noirm run flaws 2", true)
                .add("hidden", "/noirm run hidden <percent>", "/noirm run hidden 25", true)
                .add("pity", "/noirm run pity <true|false>", "/noirm run pity true", true)
                .add("canon", "/noirm run canon <canon|mixed|original>", "/noirm run canon original", true)
                .add("era", "/noirm run era <era>", "/noirm run era boruto", true)
                .add("storyteller", "/noirm run storyteller <storyteller>", "/noirm run storyteller war_god", true)
                .add("load", "/noirm run load <code>", "/noirm run load NR2-AAAA", true);
        section("gift")
                .add("list", "/noirm gift", "/noirm gift", false)
                .add("info", "/noirm gift info <gift>", "/noirm gift info lightning_rod", false)
                .add("families", "/noirm gift families", "/noirm gift families", false)
                .add("start", "/noirm gift start", "/noirm gift start", false)
                .add("inspect", "/noirm gift inspect", "/noirm gift inspect", false)
                .add("give", "/noirm gift give <gift> [known|hidden|sleeping]", "/noirm gift give night_born hidden", true)
                .add("take", "/noirm gift take <gift>", "/noirm gift take night_born", true)
                .add("reveal", "/noirm gift reveal [gift]", "/noirm gift reveal", true)
                .add("wake", "/noirm gift wake [gift]", "/noirm gift wake", true)
                .add("days", "/noirm gift days <days>", "/noirm gift days 20", true)
                .add("dream", "/noirm gift dream", "/noirm gift dream", true)
                .add("cure", "/noirm gift cure <flaw> <points>", "/noirm gift cure bad_knees 5", true)
                .add("try", "/noirm gift try <rod|beast|time|memory|blind|water|blood>", "/noirm gift try beast", true)
                .add("synergy", "/noirm gift synergy", "/noirm gift synergy", false)
                .add("combos", "/noirm gift combos [all]", "/noirm gift combos", false)
                .add("tier", "/noirm gift tier <gift> <1-5>", "/noirm gift tier keen_eyes 3", true)
                .add("grow", "/noirm gift grow <gift> <points>", "/noirm gift grow keen_eyes 40", true)
                .add("combo", "/noirm gift combo <combination>", "/noirm gift combo true_sight", true)
                .add("flip", "/noirm gift flip <flaw>", "/noirm gift flip bad_knees", true)
                .add("lesson", "/noirm gift lesson <master>", "/noirm gift lesson might_guy", true)
                .add("lose", "/noirm gift lose", "/noirm gift lose", true);
        section("chakra")
                .add("show", "/noirm chakra", "/noirm chakra", false)
                .add("list", "/noirm chakra list", "/noirm chakra list", false)
                .add("inspect", "/noirm chakra inspect", "/noirm chakra inspect", false)
                .add("texture", "/noirm chakra texture <texture>", "/noirm chakra texture electric", true)
                .add("quality", "/noirm chakra quality <quality>", "/noirm chakra quality dense", true)
                .add("colour", "/noirm chakra colour <name|RRGGBB>", "/noirm chakra colour gold", true)
                .add("shade", "/noirm chakra shade <-100..100>", "/noirm chakra shade -70", true)
                .add("strength", "/noirm chakra strength <nature> <weak|normal|strong>", "/noirm chakra strength fire strong", true)
                .add("reroll", "/noirm chakra reroll", "/noirm chakra reroll", true)
                .add("meet", "/noirm chakra meet", "/noirm chakra meet", true)
                .add("sense", "/noirm chakra sense", "/noirm chakra sense", true);
        section("duel")
                .add("show", "/noirm duel", "/noirm duel", false)
                .add("mercy", "/noirm duel mercy [true|false]", "/noirm duel mercy true", false)
                .add("heat", "/noirm duel heat <0-5>", "/noirm duel heat 5", true)
                .add("pips", "/noirm duel pips <0-3>", "/noirm duel pips 3", true)
                .add("break", "/noirm duel break", "/noirm duel break", true)
                .add("shadow", "/noirm duel shadow <0-100>", "/noirm duel shadow 100", true)
                .add("try", "/noirm duel try <clash|vanish|slide|chase|extension|glint|decoy|mist|ultimate>", "/noirm duel try clash", true);
        section("speed")
                .add("show", "/noirm speed", "/noirm speed", false)
                .add("test", "/noirm speed test", "/noirm speed test", false)
                .add("level", "/noirm speed level <low|medium|high|insane>", "/noirm speed level high", false)
                .add("later", "/noirm speed later", "/noirm speed later", false);
        section("body")
                .add("show", "/noirm body", "/noirm body", false)
                .add("set", "/noirm body set <arms|legs|core|lungs|all> <level>", "/noirm body set all 60", true)
                .add("hands", "/noirm body set hands <0-200>", "/noirm body set hands 120", true)
                .add("rest", "/noirm body rest", "/noirm body rest", true)
                .add("place", "/noirm body place <fall|boulders|crater|old_ground>", "/noirm body place fall", true)
                .add("weights", "/noirm body weights <kilos>", "/noirm body weights 60", true)
                .add("lift", "/noirm body lift <kind> <kilos>", "/noirm body lift stone 100", true);
        section("feel")
                .add("show", "/noirm feel", "/noirm feel", false)
                .add("shake", "/noirm feel shake <0-100>", "/noirm feel shake 50", false)
                .add("flash", "/noirm feel flash <true|false>", "/noirm feel flash false", false)
                .add("frames", "/noirm feel frames <true|false>", "/noirm feel frames true", false)
                .add("moments", "/noirm feel moments <full|short|off>", "/noirm feel moments short", false)
                .add("lines", "/noirm feel lines [true|false]", "/noirm feel lines false", false)
                .add("director", "/noirm feel director <off|light|full|cinematic>", "/noirm feel director cinematic", false)
                .add("drum", "/noirm feel drum <0-100>", "/noirm feel drum 35", false)
                .add("camera", "/noirm feel camera <true|false>", "/noirm feel camera false", false)
                .add("forget", "/noirm feel forget", "/noirm feel forget", false)
                .add("impact", "/noirm feel impact <0-1>", "/noirm feel impact 0.9", true)
                .add("moment", "/noirm feel moment <form> [stage]", "/noirm feel moment cloak 2", true)
                .add("exhale", "/noirm feel exhale <form>", "/noirm feel exhale sage", true)
                .add("frame", "/noirm feel frame", "/noirm feel frame", true)
                .add("clash", "/noirm feel clash", "/noirm feel clash", true);
        section("vfx")
                .add("show", "/noirm vfx", "/noirm vfx", false)
                .add("list", "/noirm vfx list", "/noirm vfx list", false)
                .add("intensity", "/noirm vfx intensity <low|high|insane>", "/noirm vfx intensity insane", false)
                .add("distance", "/noirm vfx distance <8-256>", "/noirm vfx distance 64", false)
                .add("eyes", "/noirm vfx eyes <true|false>", "/noirm vfx eyes false", false)
                .add("jutsu_glow", "/noirm vfx jutsu_glow <0-200>", "/noirm vfx jutsu_glow 80", false)
                .add("power_music", "/noirm vfx power_music <0-100>", "/noirm vfx power_music 60", false)
                .add("great_outside", "/noirm vfx great_outside <true|false>", "/noirm vfx great_outside true", false)
                .add("eye_volume", "/noirm vfx eye_volume <0-100>", "/noirm vfx eye_volume 50", false)
                .add("dark_view", "/noirm vfx dark_view <0-100>", "/noirm vfx dark_view 70", false)
                .add("play", "/noirm vfx play <effect> [target]", "/noirm vfx play cloak_burst", true);
        section("cloak")
                .add("preview", "/noirm cloak preview <beast 1-9> <v1|v2|full> [tails]", "/noirm cloak preview 9 v2 4", true)
                .add("preview_off", "/noirm cloak preview off", "/noirm cloak preview off", true)
                .add("burst", "/noirm cloak burst", "/noirm cloak burst", true)
                .add("lash", "/noirm cloak lash", "/noirm cloak lash", true);
        section("mind")
                .add("status", "/noirm mind", "/noirm mind", false)
                .add("leave", "/noirm mind leave", "/noirm mind leave", false)
                .add("rumour", "/noirm mind rumour", "/noirm mind rumour", false)
                .add("enter", "/noirm mind enter [trial]", "/noirm mind enter dark_self", true)
                .add("win", "/noirm mind <win|fail>", "/noirm mind win", true)
                .add("reset", "/noirm mind reset", "/noirm mind reset", true)
                .add("endure", "/noirm mind endure <seconds>", "/noirm mind endure 1200", true)
                .add("flag", "/noirm mind flag <flag> <true|false>", "/noirm mind flag seal true", true)
                .add("won", "/noirm mind won <trial> <true|false>", "/noirm mind won hall true", true)
                .add("falls", "/noirm mind falls", "/noirm mind falls", true);
        section("master")
                .add("list", "/noirm master list", "/noirm master list", false)
                .add("spawn", "/noirm master spawn <master>", "/noirm master spawn might_guy", true)
                .add("pass", "/noirm master pass <master>", "/noirm master pass might_guy", true)
                .add("learnall", "/noirm master learnall <master>", "/noirm master learnall might_guy", true)
                .add("reset", "/noirm master reset", "/noirm master reset", true)
                .add("journal", "/noirm master journal", "/noirm master journal", false)
                .add("bond", "/noirm master bond <master> <amount>", "/noirm master bond kakashi 30", true)
                .add("arc", "/noirm master arc <master> <arc>", "/noirm master arc kakashi chidori", true)
                .add("step", "/noirm master step <master>", "/noirm master step kakashi", true)
                .add("memorial", "/noirm master memorial", "/noirm master memorial", true)
                .add("hotspring", "/noirm master hotspring", "/noirm master hotspring", true)
                .add("camp", "/noirm master camp", "/noirm master camp", true)
                .add("camp_of", "/noirm master camp <master>", "/noirm master camp tsunade", true)
                .add("day", "/noirm master day <train|teach|walk|sit|read|write|sleep|stand|clock>", "/noirm master day read", true)
                .add("choose", "/noirm master choose <master> <answer>", "/noirm master choose noirm:jiraiya impress_frog_king", false);
        section("talk")
                .add("flaws", "/noirm talk flaws", "/noirm talk flaws", false)
                .add("plan", "/noirm talk plan <weakness> [master]", "/noirm talk plan left might_guy", true)
                .add("done", "/noirm talk done", "/noirm talk done", true)
                .add("hidden", "/noirm talk hidden [who]", "/noirm talk hidden hidden_cook", true)
                .add("method", "/noirm talk method <master> <0-5>", "/noirm talk method might_guy 2", true)
                .add("forget", "/noirm talk forget", "/noirm talk forget", true);
        section("summon")
                .add("contract", "/noirm summon contract [contract]", "/noirm summon contract noirm:toads", true)
                .add("sign", "/noirm summon sign [contract]", "/noirm summon sign noirm:toads", true)
                .add("call", "/noirm summon call <small|medium|large|giant>", "/noirm summon call medium", true)
                .add("dismiss", "/noirm summon dismiss", "/noirm summon dismiss", false)
                .add("partner", "/noirm summon partner <level> [mood]", "/noirm summon partner 5 80", true)
                .add("home", "/noirm summon home", "/noirm summon home", true)
                .add("elders", "/noirm summon elders", "/noirm summon elders", true);
        section("jiraiya")
                .add("letter", "/noirm jiraiya letter", "/noirm jiraiya letter", true)
                .add("novel", "/noirm jiraiya novel", "/noirm jiraiya novel", true)
                .add("impress", "/noirm jiraiya impress <1-3>", "/noirm jiraiya impress 2", true)
                .add("return", "/noirm jiraiya return", "/noirm jiraiya return", true)
                .add("peep", "/noirm jiraiya peep", "/noirm jiraiya peep", true);
        section("orochimaru")
                .add("mark", "/noirm orochimaru mark <heaven|earth> <1-2>", "/noirm orochimaru mark heaven 1", true)
                .add("unmark", "/noirm orochimaru unmark", "/noirm orochimaru unmark", true)
                .add("takeover", "/noirm orochimaru takeover", "/noirm orochimaru takeover", true)
                .add("seal", "/noirm orochimaru seal", "/noirm orochimaru seal", true)
                .add("fever", "/noirm orochimaru fever", "/noirm orochimaru fever", true)
                .add("hideout", "/noirm orochimaru hideout", "/noirm orochimaru hideout", true)
                .add("mindfight", "/noirm orochimaru mindfight", "/noirm orochimaru mindfight", true)
                .add("edo", "/noirm orochimaru edo", "/noirm orochimaru edo", true)
                .add("kabuto", "/noirm orochimaru kabuto", "/noirm orochimaru kabuto", true)
                .add("soundfour", "/noirm orochimaru soundfour", "/noirm orochimaru soundfour", true);
        section("career")
                .add("ryo", "/noirm ryo", "/noirm ryo", false)
                .add("ryo_withdraw", "/noirm ryo withdraw <amount>", "/noirm ryo withdraw 100", false)
                .add("ryo_pay", "/noirm ryo pay <player> <amount>", "/noirm ryo pay @p 50", false)
                .add("ryo_change", "/noirm ryo <give|take|set> <amount>", "/noirm ryo give 500", true)
                .add("mission", "/noirm mission", "/noirm mission", false)
                .add("mission_list", "/noirm mission list", "/noirm mission list", false)
                .add("mission_abandon", "/noirm mission abandon", "/noirm mission abandon", false)
                .add("mission_start", "/noirm mission start <mission>", "/noirm mission start d_bandit_hunt", true)
                .add("rank", "/noirm rank", "/noirm rank", false)
                .add("rank_set", "/noirm rank set <rank>", "/noirm rank set chunin", true)
                .add("rank_points", "/noirm rank points <points>", "/noirm rank points 150", true)
                .add("rank_exam", "/noirm rank exam", "/noirm rank exam", true);
        section("sage")
                .add("status", "/noirm sage", "/noirm sage", false)
                .add("on", "/noirm sage <on|off>", "/noirm sage on", false)
                .add("rumour", "/noirm sage rumour", "/noirm sage rumour", false)
                .add("learn", "/noirm sage learn", "/noirm sage learn", true)
                .add("energy", "/noirm sage energy <0-100>", "/noirm sage energy 60", true)
                .add("petrify", "/noirm sage petrify <0-99>", "/noirm sage petrify 60", true)
                .add("sanctuary", "/noirm sage sanctuary", "/noirm sage sanctuary", true);
        section("bingo")
                .add("class", "/noirm class [<target>]", "/noirm class @s", false)
                .add("list", "/noirm bingo [list]", "/noirm bingo list", false)
                .add("refresh", "/noirm bingo refresh", "/noirm bingo refresh", true)
                .add("spawn", "/noirm bingo spawn <entry>", "/noirm bingo spawn 1", true)
                .add("give", "/noirm bingo give", "/noirm bingo give", true);
        section("guide")
                .add("book", "/noirm guide", "/noirm guide", false)
                .add("tips", "/noirm guide tips <on|off>", "/noirm guide tips off", false)
                .add("reset", "/noirm guide reset", "/noirm guide reset", true);
        section("medicine")
                .add("status", "/noirm pill", "/noirm pill", false)
                .add("recipes", "/noirm pill recipes", "/noirm pill recipes", false)
                .add("give", "/noirm pill give <pill> [grade] [count]", "/noirm pill give soldier_pill perfect 3", true)
                .add("take", "/noirm pill take <pill> [grade]", "/noirm pill take three_seal_pill refined", true)
                .add("pharmacology", "/noirm pill pharmacology <1-100>", "/noirm pill pharmacology 30", true)
                .add("learn", "/noirm pill learn <recipe|all>", "/noirm pill learn focus_pill", true)
                .add("clear", "/noirm pill clear", "/noirm pill clear", true);
        section("dna")
                .add("status", "/noirm dna", "/noirm dna", false)
                .add("odds", "/noirm dna odds", "/noirm dna odds", false)
                .add("sample", "/noirm dna sample <clan> [purity]", "/noirm dna sample uchiha 0.8", true)
                .add("cells", "/noirm dna cells", "/noirm dna cells", true)
                .add("cells_take", "/noirm dna cells take", "/noirm dna cells take", true)
                .add("implant", "/noirm dna implant <clan> [purity] [clean|rough]", "/noirm dna implant senju 0.9 clean", true)
                .add("takeover", "/noirm dna takeover <0-99>", "/noirm dna takeover 60", true)
                .add("days", "/noirm dna days <days>", "/noirm dna days 5", true)
                .add("dealer", "/noirm dna dealer", "/noirm dna dealer", true)
                .add("clear", "/noirm dna clear", "/noirm dna clear", true);
        section("amado")
                .add("status", "/noirm amado", "/noirm amado", false)
                .add("rooms", "/noirm amado rooms", "/noirm amado rooms", false)
                .add("lab", "/noirm amado lab", "/noirm amado lab", true)
                .add("tp", "/noirm amado tp", "/noirm amado tp", true)
                .add("room", "/noirm amado room <room>", "/noirm amado room cryo", true)
                .add("summon", "/noirm amado summon", "/noirm amado summon", true)
                .add("trust", "/noirm amado trust <bond 0-200>", "/noirm amado trust 15", true)
                .add("deal", "/noirm amado deal", "/noirm amado deal", true)
                .add("surgery", "/noirm amado surgery", "/noirm amado surgery", true)
                .add("notes", "/noirm amado notes [count]", "/noirm amado notes 4", true);
        section("prosthetic")
                .add("status", "/noirm prosthetic", "/noirm prosthetic", false)
                .add("lose", "/noirm prosthetic lose <right|left>", "/noirm prosthetic lose left", true)
                .add("regrow", "/noirm prosthetic regrow <right|left>", "/noirm prosthetic regrow left", true)
                .add("fit", "/noirm prosthetic fit <veteran|combat|scientific> [right|left]", "/noirm prosthetic fit combat right", true)
                .add("module", "/noirm prosthetic module <add|remove> <module>", "/noirm prosthetic module add cannon", true)
                .add("integrity", "/noirm prosthetic integrity <0-100>", "/noirm prosthetic integrity 0", true)
                .add("repair", "/noirm prosthetic repair", "/noirm prosthetic repair", true)
                .add("parts", "/noirm prosthetic parts [count]", "/noirm prosthetic parts 16", true)
                .add("give", "/noirm prosthetic give <module>", "/noirm prosthetic give absorb", true);
        section("kote")
                .add("status", "/noirm kote", "/noirm kote", false)
                .add("give", "/noirm kote give", "/noirm kote give", true)
                .add("scroll", "/noirm kote scroll <jutsu> <crude|standard|fine|masterwork>", "/noirm kote scroll noirm:katon/great_fireball fine", true)
                .add("load", "/noirm kote load <jutsu> <tier>", "/noirm kote load noirm:futon/vacuum_wave masterwork", true)
                .add("fire", "/noirm kote fire", "/noirm kote fire", true)
                .add("kara", "/noirm kote kara", "/noirm kote kara", true);
        section("bench")
                .add("menu", "/noirm bench", "/noirm bench", false)
                .add("kote", "/noirm bench kote", "/noirm bench kote", false)
                .add("module", "/noirm bench module <module>", "/noirm bench module grapple", false)
                .add("make", "/noirm bench make <what>", "/noirm bench make chakra_gauge", false)
                .add("record", "/noirm bench record [jutsu]", "/noirm bench record noirm:raiton/chidori_senbon", false);
        section("birth")
                .add("status", "/noirm birth", "/noirm birth", false)
                .add("list", "/noirm birth list", "/noirm birth list", false)
                .add("odds", "/noirm birth odds [count]", "/noirm birth odds 1000", false)
                .add("set", "/noirm birth set <birth> [quality 0.5-1]", "/noirm birth set perfect_clone 0.9", true)
                .add("secret", "/noirm birth secret <birth> [quality 0.5-1]", "/noirm birth secret kama_born", true)
                .add("reveal", "/noirm birth reveal", "/noirm birth reveal", true)
                .add("hide", "/noirm birth hide [days]", "/noirm birth hide 2", true)
                .add("quality", "/noirm birth quality <0.5-1>", "/noirm birth quality 0.75", true)
                .add("mutation", "/noirm birth mutation <mutation>", "/noirm birth mutation night_eyes", true)
                .add("killswitch", "/noirm birth killswitch <fire|arm|remove>", "/noirm birth killswitch fire", true)
                .add("dial", "/noirm birth dial <attack 0-100>", "/noirm birth dial 85", false)
                .add("heat", "/noirm birth heat <0-100>", "/noirm birth heat 90", true)
                .add("shutdown", "/noirm birth shutdown", "/noirm birth shutdown", true)
                .add("kama", "/noirm birth kama <0-100|wake>", "/noirm birth kama 60", true);
        section("events")
                .add("status", "/noirm event status", "/noirm event status", false)
                .add("join", "/noirm event join <side|neutral>", "/noirm event join neutral", false)
                .add("start", "/noirm event start <war|skirmish|uprising|rampage>", "/noirm event start skirmish", true)
                .add("masked", "/noirm event masked <now|signs|undo>", "/noirm event masked undo", true)
                .add("regent", "/noirm event regent <letter|go|here|fight|guardian|sky|colossus|last|undo>", "/noirm event regent undo", true)
                .add("stop", "/noirm event stop", "/noirm event stop", true)
                .add("hunt", "/noirm hunt", "/noirm hunt", false)
                .add("hunt_start", "/noirm hunt <start|next|stop>", "/noirm hunt next", true);
        section("living")
                .add("history", "/noirm history", "/noirm history", false)
                .add("reroll", "/noirm history reroll [seed]", "/noirm history reroll 42", true)
                .add("day", "/noirm history day", "/noirm history day", true)
                .add("event", "/noirm history event <raid|feud|beast|duel|deed|kage>", "/noirm history event feud", true)
                .add("purge", "/noirm history purge <start|end>", "/noirm history purge start", true)
                .add("news", "/noirm news <local|regional|world>", "/noirm news world", true)
                .add("swordsmen", "/noirm swordsman list", "/noirm swordsman list", false)
                .add("swordsman", "/noirm swordsman spawn <id>", "/noirm swordsman spawn kisame", true)
                .add("rival", "/noirm rival", "/noirm rival", false)
                .add("rival_spawn", "/noirm rival spawn", "/noirm rival spawn", true)
                .add("rival_advance", "/noirm rival advance <days>", "/noirm rival advance 5", true)
                .add("rival_act", "/noirm rival act <show_up|challenge|master|item|bounty>", "/noirm rival act challenge", true)
                .add("origin", "/noirm origin", "/noirm origin", false)
                .add("origin_set", "/noirm origin set <id>", "/noirm origin set orphan", true)
                .add("parents", "/noirm parents", "/noirm parents", false)
                .add("home", "/noirm home", "/noirm home", false)
                .add("home_build", "/noirm home build", "/noirm home build", true)
                .add("friend", "/noirm friend <meet|leave|enough|home>", "/noirm friend meet", true);
    }

    private CommandGuide() {}

    public static Map<String, List<Entry>> sections() {
        return SECTIONS;
    }

    public static List<Entry> all() {
        List<Entry> all = new ArrayList<>();
        SECTIONS.values().forEach(all::addAll);
        return all;
    }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("noirm")
                .executes(ctx -> overview(ctx.getSource()))
                .then(Commands.literal("help")
                        .executes(ctx -> overview(ctx.getSource()))
                        .then(Commands.argument("section", StringArgumentType.word())
                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(SECTIONS.keySet(), builder))
                                .executes(ctx -> section(ctx.getSource(), StringArgumentType.getString(ctx, "section"))))));
    }

    /** {@code /noirm help}: the sections, each clickable. */
    static int overview(CommandSourceStack source) {
        MutableComponent text = Component.translatable("help.noirm.title").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        for (Map.Entry<String, List<Entry>> section : SECTIONS.entrySet()) {
            String run = "/noirm help " + section.getKey();
            text.append("\n ").append(Component.literal("▸ " + section.getKey()).withStyle(style -> style.withColor(ChatFormatting.AQUA)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, run))
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(run)))))
                    .append(Component.literal(" (" + section.getValue().size() + ") ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(Component.translatable("help.noirm.section." + section.getKey()).withStyle(ChatFormatting.GRAY));
        }
        text.append("\n").append(Component.translatable("help.noirm.footer").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        source.sendSuccess(() -> text, false);
        return SECTIONS.size();
    }

    /** {@code /noirm help <section>}: its commands; clicking one puts it in the chat box. */
    static int section(CommandSourceStack source, String name) {
        List<Entry> entries = SECTIONS.get(name);
        if (entries == null) {
            return Cmd.fail(source, "help.noirm.unknown", name);
        }
        MutableComponent text = Component.translatable("help.noirm.section_title", Component.translatable("help.noirm.section." + name))
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        for (Entry entry : entries) {
            String typed = prefill(entry.syntax());
            text.append("\n ").append(Component.literal(entry.syntax()).withStyle(style -> style.withColor(ChatFormatting.AQUA)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, typed))
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                    Component.translatable("help.noirm.example", entry.example())))))
                    .append(Component.literal(" — ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(Component.translatable(entry.descriptionKey()).withStyle(ChatFormatting.GRAY));
            if (entry.cheats()) {
                text.append(" ").append(Component.translatable("help.noirm.cheats").withStyle(ChatFormatting.DARK_RED));
            }
        }
        source.sendSuccess(() -> text, false);
        return entries.size();
    }

    /** What clicking a command types: the syntax up to its first argument. */
    static String prefill(String syntax) {
        int cut = syntax.length();
        for (char c : new char[] {'<', '['}) {
            int at = syntax.indexOf(c);
            if (at >= 0) {
                cut = Math.min(cut, at);
            }
        }
        return syntax.substring(0, cut);
    }

    private static Builder section(String name) {
        return new Builder(SECTIONS.computeIfAbsent(name, k -> new ArrayList<>()), name);
    }

    private record Builder(List<Entry> list, String section) {
        Builder add(String key, String syntax, String example, boolean cheats) {
            list.add(new Entry(section, key, syntax, example, cheats));
            return this;
        }
    }
}
