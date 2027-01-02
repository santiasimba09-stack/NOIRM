# Masters as real people (0.70.0, protocol 83)

**Owner (2027-01-01):** "i want you to do a wave for masters, make them fill like actual people in the wolrd, anyone can teach you but we already have
the big names ... make them actually have dialog, tell you your weaknesses, how to train, give you boost, spar with you (make it so they become passive
right after sparring), make them be able to have other stundets, their proper arts and jutsu they teach, the dialog should be in a box besides their head,
like a text box in noirm style, **we will include this for every dialog for now on**, make them have their own methods of training". Then, about the
second drawing (the paper scroll): "i love the second look ... ill treat this as a test for you, i want you to give me the best version of this that you
can think of, innovate, go wild but maintain a limit, make them feel real".

199 questions went unanswered on purpose: the defaults in them are the design. This page is the short version and what was built.

## The idea in one line
A person is somebody who was doing something before you came, notices who you are, remembers what you said, and is right about you.

## The limits
- No romance, no generated text: every line is written by hand, in English and Spanish.
- Far people are only numbers. Nobody loads land, nothing in the ground changes (the land keeps its make).
- Canon people by name, role and described look; the words are ours.
- A lesson lasts minutes, not hours. Nothing you have can be lost by talking.
- The old things stay: tests, trials, apprenticeships, gifts, programmes. They now come out of a mouth.

## Parts
1. **The talk box** (`client/talk/TalkBox`, `talk/Talk`, `talk/TalkPackets`): a paper scroll beside the head, its tail to the mouth; letters one by one with
   breaths at commas; up to six answers (keys 1 to 6, wheel, click); the world goes on, walking 8 blocks away or being hit ends it. Passing words (anybody
   who speaks in the mod) get a box without answers; shouts a small dark one; voices with no body a torn one low on the screen. The chat stays empty.
   The last 100 lines are kept in the Handbook's "What was said".
2. **People** (`tools/talk/*.talk` -> `data/noirm/people/*.json` + lang): voice, seal, tone, day, lines by topic with conditions, questions of their own.
   `talk/TalkFacts` is what they can notice. The line that fits best wins; nothing is repeated on the same day while there is something else to say.
3. **The fight eye** (`talk/FightLog`): what really happened in your last fights. A weakness with its numbers, one good thing first, a plan you can finish,
   and the numbers again afterwards.
4. **Spars**: kinds (test, light, don't get hit, one thing only, for real), a bow at the end, 30 seconds of peace, late fists are caught. A real fight starts
   only with words.
5. **Lives** (`master/MasterLife`): a day of their own, things in their hands, moods, remarks, talk among themselves.
6. **Methods** (`master/method`): each master's own lesson of a few minutes.
7. **Boosts** (`talk/Boosts`): words before a fight, faster growth in their field while you follow a plan, one lasting gift.
8. **Pupils** (`master/Pupils`) with names; **anyone teaches** (`talk/Neighbours`); **hidden masters** nobody knows are masters.
9. **Tsunade**, and places for Silver Fang, Suiryu, Garou and Shibi (`master/MasterCamps`).

## As built (0.70.0)

**The box.** One class draws everything (`TalkBox`). `Overheard` takes every line of the chat that is somebody speaking (`%s: "..."`, `.says` keys, the lists
in it) and puts it in the same box, clickable answers included: new dialogue written the old way still lands on paper. Escape leaves a talk; a click
with your back to the speaker does too. Options: `talk.boxSize`, `talk.voices`, `talk.streetTalk`.

**Writing lines.** `tools/talk/<person>.talk`, then `python3 tools/talk/gen_talk.py`. A head (tone, pitch, seal, edge, like, pupil, holds, method, words,
gift), a `[day]`, and `[topics]` with `{gesture} (condition) English :: Spanish`. 38 people, about 990 lines. Conditions come from `TalkFacts`. Sentences of
the box itself: `tools/talk/ui.txt`. Gestures: `tools/animgen/gen_talk.py`.

**The fight eye** is `talk/FightEye` (20 weaknesses, a cure for each in `CURES`). It counts only real fights of five things or more.

**Spars.** `MasterNinja.Round`: TEST, LIGHT (first to 7), UNTOUCHED (45 s), PRACTICE (your plan), SERIOUS. A step back and a bow first, 30 s of peace after
(`PEACE` 600 ticks): late punches are caught. Only your own blows count in your test. **Why they kept attacking before:** two punches after the end of a
spar started the real boss fight; that road is gone, a real fight is asked for.

**Ways of teaching** (`master/method`): race, sitting still, blind listening, stones, hide and seek, tag, sneaking, questions, a price, chores. Five steps,
one a day; the 3rd and 5th leave something for good.

**Lives.** `MasterLife.DOINGS` by the clock in each file. They stop for 8 s when you stand before them and look. Pupils: Renji and Mai (Guy), Hana (Tsubaki),
Sora (Rensai), Charo and Ichika (Silver Fang).

**Anyone teaches** (`talk/Neighbours`): one subject each, three lessons, two days apart; 5, 15 and 30 different teachers leave a gift. A ninja you beat in a
friendly fight shows you a small jutsu of your nature. One villager in 14 is a hidden master: three dull errands, then why. Villagers have names of their
own (`VillageMerchant.givenName`, from who they are, nothing saved).

**Tsunade** plays dice for her lessons (`DiceBet`); her strength is `ChakraStrength`. **Camps** (`MasterCamps`) are pitched at runtime, never by world gen.

**Commands:** `/noirm master camp <who>`, `/noirm master day <what>`, `/noirm talk flaws|plan|done|hidden|method|forget`.

**Left for later:** the other names of the questions' list (new masters), rival masters meeting, dying masters' last lesson, your own students.
