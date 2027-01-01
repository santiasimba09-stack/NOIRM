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
