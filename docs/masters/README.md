# The canon masters: index, cross-master stories, top features

Design research for the owner's masters wave ([`../WAVE_MASTERS.md`](../WAVE_MASTERS.md)). No code. Each master file
has a tagged research section (Part 1) and a full game design (Part 2), written so a builder can read one section at
a time.

| File | Master | One-line identity | Core mechanics unique to them |
|---|---|---|---|
| [`jiraiya.md`](jiraiya.md) | Jiraiya, the Toad Sage | storyteller and spymaster | intel letters, co-writing the novel, Frog Kata reach combo, petrification-risk Sage Mode, oil combos |
| [`tsunade.md`](tsunade.md) | Tsunade, the Slug Princess | nerve, cost, medicine | bets and world luck, bad-omen rule, strength timing meter, triage, blood-fear arc, Hundred Seal bank |
| [`kakashi.md`](kakashi_design.md) | Kakashi, the Copy Ninja | habits, observation, teamwork | lateness and excuses, bell-test variants, Chidori tunnel vision, copy mechanics, ninken network, philosophy flag |
| [`orochimaru.md`](orochimaru.md) | Orochimaru, the Snake Sannin | the forbidden path | creepy interview and Traits, staged Curse Mark and takeover, cell studies, Kabuto, Edo Tensei, mind-fight boss |

## Shared framework (all four use it)

- **Bond tiers:** stranger, acquaintance, student, disciple, successor. Orochimaru's "bond" is *Interest*.
- **Chapter chains of 12** with step types `drill`, `field`, `spar`, `story`, `errand`, `wait`, branching choices
  that move bond and set flags.
- **Rivalry rule:** Orochimaru excludes Jiraiya and Tsunade pupils (and the reverse). Kakashi is open to anyone.
- **Master's eye:** after each spar the master reads your habits (pattern memory) and sets homework.
- **Clones:** speed up drills at a fatigue cost; each master comments, and some chapters ban clones on purpose.
- **Graduation:** title, outfit, signature item, one summon. Boss version for each; if killed they come back,
  holding a grudge (a few days with no lessons).
- **Open questions** for the owner are at the end of each master file.

## Cross-master stories

### 1. The Sannin triangle
- **Setup:** the three old teammates share one history (the Third's bell test, Hanzō, the orphans, Dan and
  Nawaki, Orochimaru's defection).
- **Play:** once you are a pupil (or acquaintance) of two of them, the world can schedule a **Reunion** or a
  **Clash**:
  - *Reunion at the inn* (Jiraiya + Tsunade): the two trade barbs over drinks; you carry the sake. If both are
    your masters you get the buff **Old Friends** (+5% healing, +5% fire damage for a day) and a small scene
    where they argue about whose lesson mattered. She hits him; he calls it affection.
  - *Clash* (any Sannin meeting Orochimaru near you): they fight with summons (toad vs snake vs slug). You can
    intervene; whom you help sets bond and a **side flag**. Orochimaru is always in a hurry to leave, and he
    leaves you a small gift (a shed skin) as a taunt.
- **Orochimaru's offer to Tsunade, again:** if you are her pupil, he approaches you with the same bargain, using
  your lost friend. Refusing earns her deepest bond line.

### 2. Jiraiya's late arc in detail ("The Tale of Jiraiya the Gallant")
Trigger: you are his successor tier and finish chapter 12. A 6-day in-game timeline.
- **Day 0:** he says he'll scout a rain-soaked village to learn who is behind a civil war and a god-figure; he
  doesn't ask you to come. He gives you the book that doubles as his code key.
- **Days 2 and 4:** coded letters (page-number puzzles). Kakashi may hint he is worried; Tsunade pretends not
  to be.
- **Day 3:** rumours of an Ame-ninja asking after a white-haired man.
- **Day 5:** the last letter. Decoding it reveals the warning: *the visible attackers are not the real
  controller* (the shared-sight gimmick of the fight).
- **Three choices:**
  1. **Go with him (day 0, needs max bond):** a rainy-region boss duel (a pair with shared vision; blind one,
     fight the other; the elders' song splits them). Outcome: **he lives**, loses an arm for 20 days of
     no-Sage-Mode, you gain the title *Gallant's Partner*, intel tier +1, and a **rival** (the real controller's
     agent) who appears later.
  2. **Follow late (day 3):** you arrive for the finale; you can save him at the cost of the fight going badly
     (he is badly hurt but alive; scar; bittersweet).
  3. **Stay home:** he does not return. Fukasaku brings the news; Tsunade's grief scene; Kakashi leaves flowers
     at the stone; you inherit the scroll and haori and finish his last page (the book is titled for you).
     A hunt-heat spike follows because the enemy has noticed him.
- **If lost, the darkest branch:** Orochimaru (if reachable and not your master's rival) may raise him with Edo
  Tensei. He returns cold, courteous and wrong, and will not stay. Tsunade refuses to speak to you for three
  days; Jiraiya's real spirit asks you, quietly, to *let him go*. Choices: release the tag (seals the ritual
  forever) or keep him (a permanent but hollow ally and a heavy bond penalty with all Leaf masters).
- **If saved:** he finishes the book, the Hokage seat is again offered to him, and he refuses with a joke.

### 3. Kakashi and Jiraiya's line
- Kakashi reads the books and shares the same wry shame. Jiraiya taught Kakashi's students' teacher's teacher
  (Minato); Kakashi taught the Chidori while Jiraiya taught Rasengan: the pair is a **mirror**.
- **"Rasengan vs Chidori" duo drill:** both masters train you in alternating chapters, then spar each other with
  your help. Reward: a tiny hybrid passive (lightning-edged spiral strike).
- A scene at the memorial stone where Jiraiya and Kakashi talk about Minato; if Kakashi is a master and Jiraiya
  dies in the late arc, Kakashi brings you the last book.
- Kakashi's lateness and Jiraiya's distraction produce a *both-late* meeting that the player must manage.

### 4. Orochimaru and Kakashi's Sharingan
- Orochimaru's interest in the Sharingan appears whenever a Sharingan holder (Uchiha or Kakashi-copy-eye) enters
  his sight. For a Sharingan pupil, he stages a **"just a look"** offer that is actually a specimen request; saying
  no raises Interest (he respects the resolve) and brings Kakashi's quiet approval.
- Kakashi, as a boy, once met Orochimaru in his flight (anime); a flashback scene tests your nerve against
  Orochimaru's paralysing glare.
- Kakashi helps seal the Curse Mark; Jiraiya's sealing method also works. Only one seal at a time.

### 5. Tsunade and Kakashi
- She treats his Sharingan strain once per in-game week (chakra restore item). He sends hurt students to her.
- Their joint **Kage-path endorsement**: with both as masters (and you not Orochimaru's pupil), you get a
  stronger Kage-candidacy bonus.

### 6. The four rival disciples
One recurring peer per master (a toad apprentice, a young medic, a hungry kid, a mark survivor). Each competes,
spars, and over time becomes a friend or enemy. Their paths can cross (the medic and the survivor share a ward).

### 7. World events with masters
- **War:** masters lead squads, and they may fight beside their disciples. Jiraiya brings barriers and intel,
  Tsunade runs the medics' tent, Kakashi leads clone-and-ninken squads, Orochimaru offers a cold alliance.
- **When you are downed:** the master of highest bond within range and not in a rivalry rescues you (carries you
  away; Tsunade is the strongest carrier, Kakashi the quickest).
- **Hunts and heat:** Jiraiya warns, Kakashi's ninken track, Tsunade's debts add heat, Orochimaru's hideouts hide
  you for a day (and add heat overall).

## Ranked list: the 15 best features overall

Ranked by (how unique) x (how much it makes players come back) x (how well it reuses existing systems).

1. **Kakashi's bell test with variants and the "teammate first" pass** (kakashi.md 2.2). It teaches the whole
   framework, reuses clones, crew and hound, and has a moral punchline that needs no art.
2. **Orochimaru's interview with Traits he uses later** (orochimaru.md 2.2 and 2.5-D). Creepiness comes from
   data, not gore: he remembers what you said and uses it.
3. **The staged Curse Mark with takeover, sealing and the Hatred meter** (orochimaru.md 2.5-A). A living
   risk that changes how you play, and makes the other masters useful.
4. **The mind-fight boss for the body takeover** (orochimaru.md 2.5-F). The owner's genjutsu scenes become the
   climax, with a win/lose/partial result that lingers.
5. **Jiraiya's intel letters (spy network)** (jiraiya.md 2.5-A). Real data from hunts, wars and master locations,
   delivered like a story. Turns him into the world's narrator.
6. **Jiraiya's late arc, with three outcomes** (README story 2 and jiraiya.md 2.9). The emotional peak of the
   wave, with consequences that touch the other masters.
7. **Tsunade's bet system with world luck and the bad-omen rule** (tsunade.md 2.5-A). Gambling that actually
   moves the world: wins bring omens, losses bring luck.
8. **Super-strength timing meter** (tsunade.md 2.5-B). A teachable skill with a visible window and satisfying craters.
9. **Chidori tunnel vision with the spotter fix** (kakashi.md 2.5-C). A canon weakness becomes a teamwork
   mechanic; crew and Sharingan both solve it.
10. **Writing the novel with Jiraiya** (jiraiya.md 2.5-B). Your choices and real events become a book item; a gift
    for Kakashi.
11. **Edo Tensei rules and costs** (orochimaru.md 2.5-E). Dark but bounded, with a heartbreaking "break the tag"
    outcome and ties to the late arc.
12. **Sage Mode petrification risk and the oil crutch** (jiraiya.md 2.5-D). A risk/reward meter that fits the
    existing meditation and Stone Hermit code.
13. **Kakashi's lateness, excuses collection and the on-time-in-emergencies payoff** (kakashi.md 2.5-A). Charm,
    collectibles and a payoff that makes players love him.
14. **Tsunade's blood-fear arc and triage minigame** (tsunade.md 2.5-C and 2.5-D). Ties into the downed system,
    gives medics a real role, and is the wave's most human story.
15. **Copy Eye and Copy Notes (loaned techniques with fidelity)** (kakashi.md 2.5-D). Combines the pattern
    memory with a Sharingan-style fantasy, available to non-Uchiha players too.

Honourable mentions: Hundred Seal chakra bank, Kabuto as a turnable assistant, the Sannin Clash, the ninken
tracking network, Hashirama cell implant, Myōboku reverse summon.

## Build order suggestion (matches the wave doc)

1. Framework plus **Kakashi** (most reuse).
2. **Jiraiya and Tsunade** with the basic summons (toad, slug, ninken).
3. **Orochimaru** (Curse Mark, hideout, interview, mind fight); then **Edo Tensei** and the late arc.
4. Cross-master events once at least two masters exist.

## Research notes and gaps

- Sources: Narutopedia pages for all four (API wikitext). The wiki's databook-based trivia was used for likes,
  dislikes and hobbies. The databook 1-5 stat tables could not be retrieved (templates are not in the wikitext,
  and a web search found none), so **no adult databook numbers are given**; only Kakashi's age-10 stats from the
  Lost Tower film were available.
- Not verified: exact chapter and episode numbers (the wiki text cited few); Tsunade's leaf-and-fish exercise
  details; Heaven/Earth seal assignments; favourite words in the databook; ninken names beyond Pakkun's pack
  (recalled, tagged).
- No canon dialogue was copied; all lines are original paraphrases of the characters' themes.
