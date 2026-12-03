# Wave: the canon masters (owner, 2026-12-02)

**When:** start as soon as the v0.8 session (crawl and carrying) finishes. It may span two sessions.
Build on the existing master system (`masters/`, masters JSON, Might Guy, Rensai, Tsubaki, the Stone Hermit and
their tests). Keep those masters as they are.

## The owner's request
"Add way more mentors. I want them to guide you through your journey, spar with you so you get better and
stronger, and help you with Sage Mode, natures, nature fusion, jutsu, etc. Do canon ones: Orochimaru, Jiraiya,
Tsunade and Kakashi for now. Add their clothing to the game. Research their abilities. They should be rare to
encounter but very, very rewarding if they take you as their pupil. Add their unique abilities, clothing, bodies,
hair, markings, etc. Let's make masters a great addition."

## The owner's answers
- **Where:** all four exist in **every** world, roaming canon-flavoured places, and they're rare. Rumours from
  villagers point the way.
  - Jiraiya: towns and hot springs.
  - Tsunade: gambling in town inns.
  - Kakashi: Leaf-style villages and a memorial stone.
  - Orochimaru: a hidden snake hideout (a new small structure).
- **Becoming a pupil:** each has a canon-style test.
  - Kakashi: the bell test.
  - Jiraiya: impress him, plus "research" favours.
  - Tsunade: win her bet, prove your resolve.
  - Orochimaru: a dark bargain.

  If you fail, you can try again later.
- **Several masters at once,** limited by rivalry: Orochimaru won't teach a pupil of Jiraiya or Tsunade, and they
  won't teach his.
- **Orochimaru is a dark master with a price.** He teaches forbidden power fast (the Curse Mark, snake techniques,
  body arts). The costs:
  - the Curse Mark's drawbacks;
  - Leaf villages' distrust;
  - more hunter heat;
  - a chance he later tries to take your body (a boss event).
- **What they teach:** all of these:
  - signature jutsu;
  - Sage Mode and natures (Jiraiya teaches Toad Sage Mode; masters speed up nature and fusion training a lot);
  - **summoning contracts**;
  - stats and sparring.
- **Summoning scope:** a contract plus **one solid summon per clan** that fights beside you:
  - a battle toad (Jiraiya);
  - a healing slug (Tsunade);
  - a snake (Orochimaru);
  - a ninken pack (Kakashi).

  Giant summons (Gamabunta, Manda, Katsuyu) come later with the creature pipeline.
- **Fighting:** they spar with you (no deaths) and **sometimes help** in big fights (wars, ambushes) when you're
  their pupil. They can **also be fought for real** as very strong bosses. **If killed, they come back later**,
  maybe holding a grudge.
- **A very long apprenticeship:** 10+ hours of play each, with many lessons that unlock step by step. A late-game
  commitment that feels like a journey.
- **Graduation:** a "Disciple of ___" title, their signature outfit to wear, and a final gift (e.g. Jiraiya's
  scroll, Tsunade's necklace).
- **Personality:** keep their canon quirks, light and PG.
  - Kakashi arrives late and reads his book.
  - Jiraiya gets distracted and does "research".
  - Tsunade bets and loses her temper.
  - Orochimaru is creepy.

## Looks (from the owner's reference images, described; mood only, draw our own)
- **Jiraiya:** a big, broad build.
  - Hair: a very long, wild, spiky white mane down his back.
  - Head: a horned metal forehead protector with the kanji 油 ("oil"); red lines running down from his eyes.
  - Clothes: an olive/khaki short kimono and trousers with mesh armour at the wrists and neck; a **red sleeveless
    haori** with a yellow circle on each side.
  - Gear: a large scroll on his back; wooden geta sandals.
- **Orochimaru:** tall and slim.
  - Hair and face: long straight black hair, very pale skin, purple markings around yellow snake-like eyes.
  - Clothes: a long beige or cream tunic, dark grey trousers, a **thick purple rope tied in a big bow around the
    waist**, black arm warmers or sleeves.
  - Feet: bandaged shins and black sandals.
- **Tsunade:**
  - Hair and face: long pale-blonde hair in two low tails; a **purple diamond mark on her forehead**; brown eyes.
  - Clothes: a grey/white kimono-style top with a dark blue obi sash, a **long green haori coat** (with the 賭
    "gamble" kanji on the back in canon), dark blue capri trousers, black heeled sandals.
  - Accessory: a crystal necklace.
- **Kakashi:**
  - Hair and face: spiky silver hair swept to one side; the forehead protector **slanted over his left eye**; a
    **black mask over his lower face**; a vertical scar over the left eye, which holds a Sharingan.
  - Clothes: the green jōnin flak vest with scroll pouches; a dark long-sleeve shirt with a **red spiral on the
    shoulder**; dark navy trousers with a bandage wrap and kunai holster on the thigh.
  - Gloves: fingerless, with metal plates.

Use the skills `noirm-ref-gear` (clothing) and the creator and skin tools (hair, markings). The outfits become
wearable items too.

## Research
Research each one's canon abilities (manga first), signature jutsu, stats and teaching moments in canon. For
example:
- Kakashi's bell test and Chidori lesson;
- Jiraiya teaching Rasengan in stages, and his toad training;
- Tsunade's chakra-control super strength and medical training;
- Orochimaru's Curse Mark trials.

Turn these into lesson chains. Write the research to `docs/masters/<name>.md`.

## Expanded design (orchestrator's research pass, 2026-12-02; pending the owner's picks)
Canon notes found: Rasengan is taught in three stages (water balloon = rotation, rubber ball = power, holding it
without a container = shape), and shadow clones speed it up. Toad Sage training: learn stillness, toad oil as a
crutch, reverse summoning, clones to speed it up. The bell test is really about teamwork, a lesson that traces back
to Obito. Kakashi taught Sasuke the Chidori; Naruto's wind training used thousands of clones. Tsunade is the
"Legendary Sucker" at gambling; her hemophobia comes from losing Dan and Nawaki; she wrote rules that put a medic in
every squad; the Strength of a Hundred seal stores chakra for years. Orochimaru trained Sasuke for three years
because he can only switch bodies once every three years; four curse-seal designs exist (Heaven: Sasuke, Anko; Earth:
Kimimaro), and only Anko survived of ten test subjects. Jiraiya ran a spy network, wrote Icha Icha (which Kakashi
reads), and earned the Sannin title with the others by surviving Hanzō.

### A. The apprenticeship framework (extends `masters/`)
- **Bond:** five tiers (stranger → acquaintance → student → disciple → successor). It rises with lessons, gifts,
  fighting well beside them, and canon-flavoured favours; it falls when you neglect them or betray their values.
- **Arcs instead of a flat list:** each lesson is a chain of steps:
  - `drill` (a minigame on our existing controls);
  - `field` (do something in the world);
  - `spar` (adaptive);
  - `story` (dialogue);
  - `errand`;
  - `wait` (in-game days).

  Data-driven, extending the lesson JSON. Steps wait for your progress, so a 10+ hour journey runs alongside normal
  play.
- **Clones speed it up, as in canon:** clone training multiplies lesson progress at a fatigue cost, and masters
  remark on it.
- **The master's eye:** after each spar, the master reads your habits (from the new pattern memory), names them,
  and sets homework ("land 5 slips") for a bonus.
- **Routines and rumours:** each master keeps a daily routine and has canon places; villagers drop rumours that
  lead to them.

### B. Per master
**Jiraiya: the Toad Sage, spymaster, author**
- **Where:** hot springs and bathhouses in towns (a small new structure), at night writing in inns.
- **Test:** "impress me", plus "research" errands. PG version: gather stories from 5 towns for his book.
- **Perk, his spy network:** toad messengers bring intel letters: incoming hunter squads (they warn you before an
  ambush), war fronts, legends' and other masters' locations (where Tsunade is gambling tonight).
- **Lessons:**
  - Rasengan in 3 stages, each a minigame;
  - Toad Oil Flame Bullet as a combo with a fire user or your summon;
  - Wild Lion's Mane hair needles as a guard-evasion;
  - Toad Mouth Trap;
  - basic sealing, including the Five-Elements Seal and Unseal, which helps a jinchūriki control the beast.
- **Toad Sage Mode:** you're reverse-summoned to a far toad mountain (a remote structure or dimension) with two elder
  toads.
  - Stillness training uses the existing meditation; toad oil is a crutch.
  - **Risk:** take in too much nature energy and you start turning to stone, and an elder whacks you free.
  - Imperfect Sage Mode (toad features, needs the elders on your shoulders) comes before Perfect.
  - Frog Kata: taijutsu that hits beyond your fists.
- **Summon:** a battle toad that swallows and spits enemies and combos oil with your fire.
- **Graduation:** title, his headband and haori, and his first novel (a book item, also a gift Kakashi loves).
- **Optional late arc:** Jiraiya leaves to scout a Rain-like village. Go with him, or he may not come back.
  Bittersweet; the owner decides.

**Tsunade: the Slug Princess, medic, Hashirama's granddaughter**
- **Where:** gambling dens in towns, with an assistant and a pet pig. Debt collectors chase her (a small event).
- **Test, a canon-style bet:** she bets you can't master a jutsu or reach a goal within N days. Win, and she takes
  you on and gives a token (later her necklace).
- **Gambling minigame:** chō-han dice for ryo. She almost always loses; when she wins, a bad omen fires (a hunt or a
  war starts).
- **Lessons:**
  - perfect chakra control (CTL);
  - **super strength**: release chakra at the moment of impact, a timing meter, cratering terrain under the existing
    destruction rules;
  - Cherry Blossom Impact and a heel drop;
  - **medical ninjutsu**: Mystical Palm heals allies and revives downed allies faster, tied into the downed system.
    The fish-revival drill is the first exercise. Poison extraction counters Orochimaru's and Aburame poisons;
  - **Strength of a Hundred**: a passive chakra bank that fills over days; release it for rapid regeneration;
  - Creation Rebirth at the end.
- **Her medic rules as a playstyle:** a medic in your crew or squad gives team bonuses.
- **Summon:** a small Katsuyu-like slug that splits into slivers, clings to allies and heals over time.
- **Graduation:** her necklace (health and regeneration), a title, and her recommendation toward Kage candidacy.
- **Personality:** sake, temper (she punches you through a wall if annoyed), freezes at blood early on until her
  arc resolves.

**Kakashi: the Copy Ninja**
- **Where:** the memorial stone in Leaf-style villages at dawn. He arrives late to every lesson, with an excuse
  ("a black cat crossed my path").
- **Test:** the bell test. Take a bell within the time limit; a solo attempt fails by design. You pass through
  teamwork (crew or clones) or by putting a teammate first (the real lesson).
- **Lessons:**
  - tree climbing and water walking (existing drills);
  - **Chidori**: speed training, then the run-up thrust. Canon weakness: tunnel vision makes it counterable.
    Raikiri comes later;
  - Lightning Clone and Earth tricks;
  - crew teamwork combos;
  - nature training "his way", with clones (the Rasenshuriken method);
  - with a Sharingan: copying mastery, and Kamui at the Mangekyō stage.
- **Summon:** the ninken pack. It reuses the existing ninken contract and hound tech: tracking, plus a pin-down
  ambush where the dogs hold a target.
- **Graduation:** a title, his flak-vest outfit, and his father's white chakra sabre (a tantō that channels
  lightning). Make-Out Tactics is a joke gift.
- **Personality:** late, reads his book, eye-smile; "those who abandon their friends are worse than scum"
  (paraphrased).

**Orochimaru: the Snake Sannin, the forbidden path**
- **Where:** hidden underground hideouts (a new small structure). An assistant (a Kabuto-like medic-spy) guards the
  way in. Rumours speak of missing ninja.
- **Test, the dark bargain:** accept the Curse Mark (Heaven or Earth).
  - Surviving it is an endurance trial: the downed state plus a Resolve and Vitality check.
  - Failing costs stats for a while, not your life (fair).
  - Or: survive his snake forest and bring back a scroll.
- **The Curse Mark:**
  - level 1: marks spread over the skin, a boost that erodes your chakra;
  - level 2: a transformation (wings or hands), a big boost, a heavy cost;
  - it can take over at low health or high hatred;
  - **sealing:** the Evil Sealing Method from Kakashi, Jiraiya or an Uzumaki seals it (cross-master integration).
- **Lessons:**
  - Hidden Shadow Snake Hands and Striking Shadow Snakes;
  - Kusanagi, drawn from a seal;
  - **skin shedding as an evasion** (it fits the new evasion system);
  - the Five-Pronged Seal (chakra disruption);
  - Edo Tensei: temporarily raise a fallen crew mate. Forbidden: a big chakra ritual, heavy reputation and heat costs.
- **Experiments:** permanent stat changes with side effects. **Hashirama cell implants** give Wood Release to a
  non-Senju, with risk (it ties into the clan and fusion work).
- **The three-year rule:** late in the arc he tries Living Corpse Reincarnation on you. You fight him inside your
  mind, using the genjutsu scene system.
  - Win: you absorb some of his power.
  - Lose: you lose stats for a while, and he lives on inside your Curse Mark (canon nod to Anko).
- **Rivalry:** Leaf villages distrust you (shops refuse, more hunters), and Jiraiya and Tsunade refuse you.
- **Graduation:** Kusanagi, a title, his rope-belt outfit.

### C. Cross-master and world
- **Sannin clashes:** if two Sannin meet near you, they fight with their summons (toad vs snake vs slug). You can
  intervene.
- **War:** masters lead squads, and they may fight beside their disciples. During hunts and when you're downed,
  your master may come to your rescue (bond-based).
- **A rival disciple per master:** a recurring NPC rival who spars and competes with you. Friend or enemy over time
  (the Naruto–Sasuke homage). Rasengan vs Chidori struggles become story moments.
- **Kage path:** Tsunade's or Kakashi's recommendation helps your Kage candidacy.
- **Handbook "Masters" chapter:** progress, likes and gifts, and lore notes unlocked by bond.

### D. Fairness
- Lessons scale with rank.
- As bosses, masters fight at legend tier in phases with their summons. If killed, they come back after some days,
  holding a grudge: no lessons for a while, and they may hunt you.

### E. Suggested build order
1. The framework plus **Kakashi** (he reuses the most existing systems).
2. **Jiraiya and Tsunade**, plus a basic summon system (toad, slug, ninken).
3. **Orochimaru** (Curse Mark, hideout, the mind fight).

## The owner's answers to the expanded design (2026-12-02)
1. **Keep all of it.** The owner likes it as it stands, but wants it expanded later: deeper and more complex.
2. **Jiraiya's late arc: yes.** He leaves on a dangerous mission and may not come back unless you help.
3. **Edo Tensei: yes.** "Too dark, but I love it."
   - **Orochimaru must be creepy as hell**, and not only in looks: in the way he talks, his dialogue, his test,
     everything.
   - The voice: slow, intimate, unsettling; praise that feels like being measured for a coffin; an interest in your
     body and your "potential".
   - The Curse Mark test and the experiments should feel uncomfortable. Keep it PG: no gore beyond the mod's
     existing gore settings.
4. **Toad Mountain (Myōboku) is a new, rare, huge biome with its own generation.** From the owner's two reference
   images (described here; mood only, build our own):
   - **Giant plants:** enormous broad leaves on tall curved stalks (taller than trees), some drooping over the
     path like umbrellas, and giant red-capped mushrooms in the undergrowth.
   - **Rock:** huge **curved, horn-shaped stone pillars and natural arches** of sandy-orange rock, eroded and
     pitted with small holes, some curling over into arches.
   - **Water:** big lakes, and many **tall thin waterfalls** pouring from the rock spires into the lakes; shafts
     of sunlight.
   - **Palette:** lush green and teal against warm sandy rock; soft pink-and-teal sky tones in the anime version.
   - **Size and life:** the biome is huge but rare. **Toads are very rare there** (a small chance to meet one).
     The elder toads and the Sage training happen here.
   - **Build:** a custom biome plus features: giant leaf plants (new blocks or structure pieces), curved pillar
     and arch features, lakes and waterfalls, giant mushrooms. Make it reachable on foot (it lives in the
     overworld) as well as by reverse summoning.


## Part 1 as built (2026-12-02, branch `claude/wave-masters-1`)
- **Framework** (`com.noirm.master`): an optional `apprenticeship` object in a master's JSON (`Apprenticeship`) turns a
  master into a canon master; the classic ones are untouched. Player state: `ApprenticeRecord` per master inside
  `MasterProgress` (saved with ShinobiData, server-only). Rules: `Apprentices` (bond tiers 0/10/30/70/150, gifts once a
  day, arcs of typed steps `story`/`drill`/`field`/`spar`/`errand`/`wait`/`bell`, clones ×(1 + 0.8 per clone) on drills
  with fatigue, the master's eye and homework, graduation). Lessons can name an `arc` they need.
- **World**: `MasterWorld` (saved data: one body per master, death/return day, memorial stones, aid cooldown),
  `MasterRoaming` (dawn routine at memorial stones in Leaf villages, leaving, villager rumours), `MasterBoss` (hit twice
  → legend-tier fight; killed → gone `return_days`, grudge `grudge_days`; aid when a pupil is downed, ambushed by hunters
  or joins a war).
- **Kakashi**: `data/noirm/masters/kakashi.json` (12 arcs, 9 lessons), the bell test (`BellTest`), new jutsu
  Raikiri, Lightning Clone, Ninken Pack (`NinkenPack`), perks Copy Mastery and Team Tactics, Chidori/Raikiri
  counterable by guard or dodge without a Sharingan. Research and mapping: [`masters/kakashi.md`](masters/kakashi.md).
- **UI**: master screen shows bond, arc step and homework; the Handbook's Masters chapter lists your masters
  (journal packet), also `/noirm master journal`.
- **Not in part 1**: Jiraiya, Tsunade, Orochimaru, Toad Mountain, the summon system for other clans, masters hunting a
  grudge-holder, rival disciples, Sannin clashes. The master's eye reads the pattern memory (combat wave) when it caught you repeating yourself (`PatternMemory.patternsRead`), else the spar's counts.

## The Sannin: the owner's answers (2026-12-03), for masters part 2 onward
- **No rank, stat or mastery gates:** lessons are unlocked by passing progressive tests or missions (built in the
  feel wave for existing masters; the Sannin follow the same rule). Spars adapt to the player (the feel wave).
- **Jiraiya:**
  - his summon is a **permanent toad partner**, like the hound: it has a mood, grows with your bond, fights and
    combos with you. A giant chief toad is a rare late summon;
  - **late arc: you must go with him for the best ending.** Win and he survives. If you don't go, he dies off-screen
    and leaves his last message, scroll and title.
- **Tsunade:**
  - **bad omen = a random bad event** (a hunt, a beast, a storm, a rogue band) when she wins at dice;
  - **gambling dens are open to everyone** in towns;
  - **cheating at dice is allowed** with high perception or a Sharingan; getting caught angers her and the den;
  - **no permanent cost** for Creation Rebirth (not selected).
- **Orochimaru:** "MAKE IT BAD. I want him creepy. He's always been one of the most interesting characters in Naruto
  for me, so make him look good and feel great in actual gameplay." All of these are yes:
  - surprise takeovers while he lives in your Curse Mark;
  - the "hand over a subject" choice (PG);
  - Kabuto can become a long-term ally;
  - **Edo Tensei costs max health.**
