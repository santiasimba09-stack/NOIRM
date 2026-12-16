# Status history

_Release-by-release state tables moved out of `STATUS.md` (2026-11-26) so the dashboard stays short. Newest last. The full story is in [`CHANGELOG.md`](CHANGELOG.md) and [`changelog/archive.md`](changelog/archive.md)._

## APX 0.1 and before (was "Where we are")

**Progress map:** https://claude.ai/artifact/2vipQQ4goqPot6eTa3xMQp (page source `docs/progress-map/index.html`;
its data lives in the artifact's database). It shows every system by status, the road ahead, the release trail
with test counts, and the owner's questions and notes. Keep it up to date (CLAUDE.md, "Keeping context fresh").


**NOIRM APX 0.1 (v0.14.0) is out: the game is playable from a fresh character to a legend. 365/365
game tests are green twice in a row; every piece was checked in the real client.** The owner's
decisions are in `docs/APX.md`; the history is in `CHANGELOG.md`.

| APX 0.1 | State |
|---|---|
| **Stats:** gentler speed curve (cap at 50, perception past 35), Durability (up to 60% negation), speed trained in combat, kill XP to the stats you used | ✅ tested |
| **Natures:** chakra paper (hidden natures), drills, crew and master teachers, nature and jutsu scrolls | ✅ tested; checked in client |
| **Sage path:** Iwao the Stone Hermit, sanctuary, petrification, Sage Mode | ✅ tested; checked in client |
| **Ryo, shops, missions board (17 missions D–S), rank Academy → Kage candidate with exams** | ✅ tested; checked in client |
| **Classes D–S and the bingo book:** bounties, legendary ninjas with auras, entrances and boss bars | ✅ tested; checked in client |
| **Masters:** Might Guy, Rensai the Scholar, Tsubaki the medic; the Shinobi Handbook | ✅ tested; checked in client |
| **Follow-ups:** fewer wild ninjas, squads defend you, long held weapons, four new chakra flows | ✅ tested; checked in client |
| **UI redesign:** one UI kit (`client/ui`, rules in `docs/UI.md`), quiet HUD, every screen flat and animated in the same palette | ✅ checked in client at GUI scale auto and 2 (`ui-before-*` / `ui-after-*`) |

Before APX: v0.13.0 (personal jutsu sets, wild ninjas, blades, armor), v0.12 (our own HD art, gore v2,
fire and lightning), v0.11 (character creation, movement feel), v0.10 (crew overhaul, blueprint
Phase 1), round 6 and earlier: see `CHANGELOG.md`.


## The chakra wave (was "In progress" until v0.16.0)

**The chakra wave** (owner's plan in `docs/CHAKRA_WAVE.md`; three parts in the owner's order):

| Part | State |
|---|---|
| **1. The jutsu wave (v0.15.0):** 71 new jutsu: epic Wood Release (6), Ice/Lava/Boil/Storm/Explosion (20), Scorch/Dust/Magnet/Wind/Earth (23), Yin/Yang/Yin-Yang/Medical (22) | ✅ 436 game tests green twice; each share checked in client (`cw-*` screenshots) |
| **2. Solo transformations + the jutsu workshop (v0.16.0):** nature fusion trial, 8 chakra shapes and shape + nature fusion, Yin/Yang/Yin-Yang alone, a Training tab, the Workshop tab (your own jutsu: cost, backlash, stat budget, misfires), teaching crew, writing scrolls | ✅ tested; checked in client (`cw2-*`) |
| **3. Solid-flame chakra:** solid shell + rising flame edge for beast cloaks, tails, every Susanoo stage (semi-opaque bone), Sage, the Gates and fitting jutsu; per-user Susanoo colours; Low/Medium/High setting | after part 2 |


## Survival plan (`docs/SURVIVAL.md`)

| Step | State |
|---|---|
| **Path of the Shinobi:** 49 advancements in 9 branches, each saying how to do it; 14 triggers in `progress/` | ✅ v0.16.0, tested; checked in client (`sv-advancements-*`) |
| **Config file** `config/noirm-common.toml` (`config/NoirmConfig`): difficulty, wild ninjas, legends, terrain, gore, progression speeds; `/noirm config` | ✅ v0.16.0, tested |
| **Sound:** 54 synthesised sounds (152 variants) for seals, chakra, hits, weapons, every nature, big moments, UI, ambience (`docs/SOUND.md`, `tools/soundgen/`) | ✅ v0.16.0, tested; subtitles checked in client (`sv-sound-*`) |
| Full survival playthrough + balance pass (`docs/PLAYTHROUGH.md`, `tools/balance/simulate.py`): 14 fixes (free-mission bug, shop money loop, exam walls, wild danger, S jutsu too early, village hint) | ✅ v0.17.0, tested; start played in client (`pt-*`) |
| Survival staples, exploration, new paths, endgame | planned |


## v0.17.0 (2026-11-12)

| Piece | State |
|---|---|
| **Combat animation rebuild** (`COMBAT_DESIGN.md`, last sections), built on the round-5 engine: snap key poses, automatic sub-stances per style, 5-hit strings with enders, dodge into counter, dash strike, guard breaks, faster pace, NPCs use them | ✅ tested; a string and the stance label checked in client (`ca-string-third-person.jpg`). Side-view frame strips per style not captured yet |
| **Hair, eyes, bodies** (`ART_STYLE.md`, last sections): 23 3D hair styles as data, 40 colours, clan hair, headgear rules; 5 eye shapes, redrawn dōjutsu; build and frame (masculine/feminine) in the creator | ✅ tested; checked in client (`hb-after-*`) |
| **Survival playthrough + balance pass** | ✅ (see the survival table above) |

**Known flaky tests** (each failed once in five full runs, not root-caused): `woodlockingwallclosesthensplinters`,
`outpostisbuilt`, `vacuumwavecutsallaround`, `despawnrules` (all four in the first run on a freshly
generated test world) and `groupmatesjointhefight`.


## v0.18.0 = NOIRM APX 0.1 (2026-11-13; named the baseline by the owner on 2026-11-14)

The owner: "name it noirm apx 0.1 now, and we shall continue from this point forward". The jar is
`noirm-apx-0.1.jar` (the same build as `noirm-0.18.0.jar`). Everything after this builds on it.

| Piece | State |
|---|---|
| **Pills and foods** (`PILLS.md`): 8 pills with toxicity and crashes, 5 herbs, apothecary, pharmacology skill, 12 foods, NPCs use pills | ✅ tested; checked in client (`pills-*`) |
| **Chakra reinforcement** (`COMBAT_DESIGN.md`): armour mostly ignored by ninja attacks, reinforcement from Reserves + CTL, chakra durability on armour, fire capped for beginners | ✅ tested; checked in client (`cr-*`) |
| **Leviathan Maelstrom** (Water S-rank) | ✅ tested; checked in client (`cr-water-*`) |
| **Eyes, fourth pass** | ✅ checked in client (`eyes-v2-*`) |


## v0.19.0 (2026-11-19)

The owner's wave (`docs/WAVE_STYLES_CLANS.md`), built by parallel helpers.

| Piece | State |
|---|---|
| **14 new fighting styles** (`COMBAT_DESIGN.md`, "Fighting styles"): own stance, guard, dodge, mechanics; learned from masters, scrolls, watching; **I** opens the picker | ✅ tested; checked in client (`st-*`) |
| **26 canon clans** (`CLANS.md`): perks, 12 clan jutsu, clan styles; **much bigger gaps with drawbacks** (Uzumaki ×10 chakra, ×20 as jinchūriki; Might line ×4 taijutsu training) | ✅ tested; simulator: every clan reaches every rank; checked in client (`cl-*`, `cl-gaps-*`) |
| **29 personal talents** (`TRAITS.md`): 2–4 per character, clan-biased, at most one weakness | ✅ tested; checked in client |
| **Genjutsu scenes** (`GENJUTSU.md`): the victim sees a scene; breaking out shatters it | ✅ tested; checked in client (`gr-*`) |
| **Body Flicker, rebuilt** (`GENJUTSU.md`): instant, blur, afterimage, no wall clipping, flicker-strike | ✅ tested; checked in client |
| **The Flying Raijin** (`FLYING_RAIJIN.md`): marked kunai, marks by throw/touch/surface (**Y** mark, **X** jump, **U** cycle), Thunder God Slash, allies, sending jutsu away | ✅ tested; checked in client |
| **The Inuzuka hound** (`INUZUKA.md`): a puppy that grows level by level (no fixed stages), 12 traits, 5 breeds × patterns × 16 colours, Fang Over Fang together, smell tracking, Man Beast Clone, Two-Headed Wolf, riding; knocked out, never dead; panel on **O** | ✅ tested (13 tests); checked in client (`hound-*`) |

**Flaky tests** (fail now and then while the machine is busy; each passed on the next run):
`dodgeIntoCounterLandsBehind`, `wavesRollOverAndCarry`, `ninjasCastFromTheirOwnSet`, `catchingAMobChangesWhatItDoes`.


## Next steps as of v0.19.0

1. **Owner tries v0.19.0** and answers the new questions on the progress map (Uzumaki size, fighter clans,
   loud chakra, Might Guy, the Flying Raijin, Kotoamatsukami, hounds).
2. **Two waves the owner asked for after v0.19.0** (they can run in parallel):
   - **Solid, full-scale jutsu** (`docs/WAVE_JUTSU_VISUALS.md`): every jutsu built from blocks, bigger and
     to scale; a real Dust cube and a Primitive World cylinder; a bigger statue; a much bigger Deep Forest
     Emergence with leaves and permanent, usable wood.
   - **A richer creator and a ninja-style UI** (`docs/WAVE_CREATOR_UI.md`): many more hair styles, eyes and
     body types; every screen redone with a ninja feel.
3. Rest of the survival staples (smoke bombs, wire, traps), exploration, new paths, endgame (`docs/SURVIVAL.md`).

## Released wave notes (moved out of STATUS "In progress", 2026-12-16)

- **The owner's cloak and gore pass (= v0.47.1)** (2026-12-11, branch `claude/project-thread-88nn9f`): the beast
  cloak loses its outer shell and becomes a coat on the body with more flames and the old glow aura; gore loses all
  blood and gashes, bruises stay faint, lost limbs are rarer and never the head. Notes:
  [`WAVE_UNIQUE_RUNS.md`](WAVE_UNIQUE_RUNS.md). Next: wave 6 "Auras and Sage Mode" (0.49.0: 0.48.0 went to the beast system, which landed first).
- **Unique runs wave 5, "Trait tiers and chakra identity" (= v0.47.0)** (2026-12-11, merged in PR 43 and released): gifts grow in **five tiers** from training (tier V legendary,
  only through a master's new **Raise a gift** lesson); **53 combinations** that awaken when you own their parts;
  all **30 flaws flip** into strengths when overcome; a 2 % chance a death costs a tier; crew mates' gifts grow; the
  sheet shows synergies. **Chakra identity**: a texture, a quality, a strength per nature, rare black/white/gold
  chakra, a shade that darkens with killing and brightens with mercy, your colour and texture on openings and auras,
  ninjas and sensors who recognise your chakra; `/noirm gift ...`, `/noirm chakra`. As built:
  [`WAVE_UNIQUE_RUNS.md`](WAVE_UNIQUE_RUNS.md). 941 game tests.
- **Unique runs wave 4, "The VFX base and the beast cloak" (= v0.46.0)** (2026-12-11, merged in PR 42 and released): our own effect base (data-driven effect files in `assets/noirm/vfx/`, a chakra
  shader with cel bands, rim and ink lines, morphing shells, Low/High/Insane intensity and a distance limit for others'
  effects); the **beast cloak rebuilt**: a bubbling liquid shell with flames (V1), the white skeleton, darker shell and
  burn scars (V2), full mode's glow and seal marks, **tails with physics that hit**, a look for each of the nine
  beasts (ears, horns, spikes, wings, their own particles), the belly seal glowing through clothes, bursts on every
  stage change; `/noirm vfx`, `/noirm cloak` previews on you or a ninja. Also: **loot in every village, outpost,
  Falls and lab chest** (food, ninja tools, weapons, pills, scrolls, ryo by kind of building). As built:
  [`WAVE_UNIQUE_RUNS.md`](WAVE_UNIQUE_RUNS.md). 921 game tests.
- **Unique runs wave 3, "Gifts and flaws" (= v0.45.0)** (2026-12-10, merged in PR 41 and released): talents
  become 158 **gifts and flaws** in seven families (about a third mixed); the run sets how many gifts, the most flaws
  and the hidden share; clans bias harder; **hidden gifts** (they work; you find them on their day, in a crisis or under
  the scan) and **late bloomers' sleeping gifts** (wake after weeks); strong starts draw envy (hunters), weak starts
  get the "prove them wrong" dream; flaws that training wears away; **rule gifts** (five nature rods that catch and
  throw back, Beast Tongue, Chakra Leak, Night/Sun-born, Photographic Memory, Blind, Afraid of Water, Can't Swim,
  Hemophobia); `/noirm gift`. As built: [`WAVE_UNIQUE_RUNS.md`](WAVE_UNIQUE_RUNS.md). 911 game tests.
- **Unique runs wave 2, "Hits that land" (= v0.44.0)** (2026-12-10, merged in PR 40 and released): every
  blow weighed by the share of health it took: a longer hit stop, shake for everyone near, chakra sparks in the
  hitter's colour, echoes, cracks, craters; the manga **impact frame** on finishing blows (a post shader); speed lines;
  jutsu clashes that land; **power moments** for every form (sky tints, flinches, a first-time title card, exhaustion
  when it ends); per-player shake/flash/moment/line settings; `/noirm feel`. As built:
  [`WAVE_UNIQUE_RUNS.md`](WAVE_UNIQUE_RUNS.md). 893 game tests.
- **Unique runs wave 1, "The world table" (= v0.43.0)** (2026-12-10, merged in PR 39 and released): the map on a
  desk before each new world (presets, rerolls, pity, odds in six tiers, world rules, quirks, share codes), the run card,
  `/noirm run`. The first of 17 waves from the owner's 539 answers (plan doc
  https://claude.ai/artifact/3HQnrW6aAcv7TD5XgwKDxf). 882 game tests.
- **S2 "The mindscape" (= v0.42.0)** (2026-12-10, merged in PR 38 and released): a dimension inside your
  mind with a flooded hall and a door per trial, nine trials (the chain of five ending in the dark self you accept, and
  one per inhabitant: beast tug-of-war, Kāma, curse mark, cells), gifts (willpower, control, losing a weakness, genjutsu
  resistance, calmer inhabitants), a mind figures shader and HUD, Taiko of the Falls at the new Falls of Truth, the mind
  seal scroll, `/noirm mind`. Also fixed far-start origins dropping new players into the void. As built:
  [`WAVE_SCIENCE.md`](WAVE_SCIENCE.md). 866 game tests.
- **S1 "Science that trains" (= v0.41.0)** (2026-12-10, merged in PR 37 and released): a tech age per world, the
  chakra gauge, the body scanner, the simulator pod and its dimension, training gear, 8 training drugs, the reflex
  trainer and chakra press, masters who frown on tech. As built: [`WAVE_SCIENCE.md`](WAVE_SCIENCE.md).
- **Genetics G2 part 2, prosthetics and the Kote (= v0.40.0)** (2026-12-10, merged in PR 36 and released):
  arms lost for good in deadly fights (rare), prosthetic arms from scientists (the medic's veteran arm, Amado's combat
  and scientific arms) that beat a real arm, five modules, wear, breaking and repair with scientific parts; the Kote
  with scrolls in four tiers (crude to masterwork), recorded at a new tool bench or bought; seen using one in an exam or
  spar disqualifies you; village genin, rogues and the new Kara cells carry Kotes; the "Amado's lab child" birth;
  `/noirm prosthetic`, `/noirm kote`, `/noirm bench`. As built: [`WAVE_GENETICS.md`](WAVE_GENETICS.md). Next: the
  training science (simulators, training drugs, the mindscape), from the 20-idea answers.
- **Genetics G2 part 1, "Amado and his labs" (= v0.39.0)** (2026-12-10, merged in PR 35 and released, a test
  build): rare two-floor bunkers under weather stations with 14 rooms, lore and loot; Amado as a master whose trust is a
  deal, with the engineered-body surgery and kill-switch removal; `/noirm amado`. Also modes stack (up to 3), downed
  ninjas stop fighting, Jūgo's kin absorb nature energy, and a well-done DNA implant has no side effects. As built: [`WAVE_GENETICS.md`](WAVE_GENETICS.md).
- **Genetics G1, "Born different" (= v0.38.0)** (2026-12-09, merged in PR 34, waiting on the owner's feedback): a **Birth tab** in
  the creator with its own rerolls, 12 births (village 51 % down to the engineered body 1.5 % and the Kāma 0.3 %),
  secret births, makers with kill switches, a simple engineered body and Kāma, `/noirm birth` for every detail, 8
  genetic talents and 7 genetic perks. Also the
  Aburame fix (the colony leaves when the clan changes) and `/noirm aburame off|on`. Brief and the next waves (G2 Amado
  and the engineered body, G3 grown bodies): [`WAVE_GENETICS.md`](WAVE_GENETICS.md); the owner's 157 answers:
  [`research/genetics/answers.md`](research/genetics/answers.md).
- **NOIRM v0.18 part B (= v0.37.0), the living world** (2026-12-09, branch `claude/wave-living-world`, draft PR): each
  world rolls its history (clan power map, the Seven Swordsmen as bosses with seven canon blades, legends, shuffled
  beasts and masters, the Bloodline Purge), each character an origin with parents and a first quest, a rival who
  grows with the world, and world news in three popup sizes with a daily chronicle. Brief and as-built:
  [`WAVE_UNIQUE.md`](WAVE_UNIQUE.md) Part B. Waiting for the owner's playtest (one jar with part A).
- **NOIRM v0.18 clan revision (= v0.36.1)** (2026-12-09, branch `claude/wave-clan-revision`, draft PR): power
  types and homes for every clan, family-level names made notable families, canon fixes with mechanics (Hōzuki vs
  lightning, Iburi vs wind, Kaguya illness, Jūgo surge, Kurama second self, Hyūga houses, Akimichi pills), 7 new
  clans, clan relations and the Ino–Shika–Chō bonus. Brief: [`WAVE_CLAN_REVISION.md`](WAVE_CLAN_REVISION.md).
  Merges before the Bloodlines wave (0.36.0), which reads `power_type` and `clan_relations.json`.
- **NOIRM v0.17.1 (= v0.35.1), fixes** (2026-12-09, branch `claude/wave-fixes-0351`, draft PR): an execution while
  downed no longer maxes VIT/DUR (and inflated saves are repaired once on load); Hōzuki hydrification works anywhere
  with a body-water meter (HUD bar; refilled by water bottles, swimming, rain, time). Protocol 48.
- **NOIRM v0.18 part A (= v0.36.0), Bloodlines** (2026-12-09, branch `claude/wave-bloodlines`, draft PR): one or two
  clans, per-perk genetics with the parent shown in the creator, the dormant kekkei genkai woken in a crisis, rare
  pairs, half-blood specials, chakra colours, clan-biased natures and rare two-nature releases, NPCs with two clans,
  the Lineage API. Brief: [`WAVE_UNIQUE.md`](WAVE_UNIQUE.md). Part B (living world) builds on it next; then the owner tests v0.18.

- **NOIRM v0.17 (= v0.35.0), Orochimaru** (2026-12-09, branch `claude/wave-orochimaru`, draft PR): hidden labs with
  Kabuto and the Sound Four, the Dark Bargain (interview, the Mark's fever or the snake ring), 10 chapters, the Curse
  Mark (two levels, takeovers, sealing, surprise takeovers when he lives in it), Cell Studies, the subject, Edo Tensei
  (costs max health for good), Kabuto as a crew mate, the mind fight, the White Snake boss, snakes, his outfit. Brief:
  [`WAVE_OROCHIMARU.md`](WAVE_OROCHIMARU.md). Waiting for the owner's playtest. Next: Tsunade.
- **NOIRM v0.16 (= v0.34.0), Jiraiya** (2026-12-03, branch `claude/wave-jiraiya`, draft PR): Jiraiya at the hot
  springs, his three-act impress test, 11 chapters (Rasengan minigames, seals, oil, hair, Toad Mouth, Myōboku, Toad
  Sage Mode with the elders, swamp, Frog Kata, barrier, spy network), toad letters, his novel, the disguise, the
  hot-springs twist, the late arc's set-up (go with him or stay, then "to be continued"), his boss phases and
  graduation outfit; a reusable **summon system** and a **permanent toad partner**; a real toad model. Brief:
  [`WAVE_JIRAIYA.md`](WAVE_JIRAIYA.md). Waiting for the owner's playtest. Next: Tsunade (reuses the summon system),
  then Orochimaru; Pain later picks up the `late_arc` flag.
- **NOIRM v0.15 (= v0.33.0), clan DNA and Hashirama cells** (2026-12-03, branch `claude/wave-dna`, draft PR): DNA
  samples (kit, drops, spoiling, jars, chests), implants with full perks and canon drawbacks growing over days,
  rejection odds (bloods, purity, compatibility, medicine, lab, helper), genetic load glitches, Hashirama cells
  (survival, Wood Release, takeover, limiter seal, wood-grain skin, limb regrowth, Sharingan help), desecration,
  heat, a black-market dealer and the gene lab with its timing minigame. Brief: [`WAVE_DNA.md`](WAVE_DNA.md).
  Waiting for the owner's playtest. Hooks for later: Orochimaru's labs, Senju remains, Kabuto/Tsunade as helpers, the Rinnegan path.

- **NOIRM v0.13 (= v0.31.0), the biome beauty pass** (2026-12-03, branch `claude/wave-biomes`, draft PR): every NOIRM
  biome gets Myōboku-level landmarks with open ground between them (ancient trees with runnable limbs, oases, arches,
  hoodoos, stilt ruins and docks, mangroves, storm spires with ledges, fulgurite and crystal veins, huge spires, stone
  bridges, a mossy Fire river biome, sandstorms), and Myōboku is thinned out. Landmark spacing and road/village
  clearance are placement rules; tests run on real chunk patches. Brief: [`WAVE_BIOMES.md`](WAVE_BIOMES.md). Waiting
  for the owner's playtest in a new world.
- **NOIRM v0.12 (= v0.30.0), the feel fixes** (2026-12-03, branch `claude/wave-feel`, draft PR): a health curve for
  everyone (15 hearts at the start, 200+ at the top; ninjas and beasts too; heals and falls keep their share) with a
  NOIRM health bar, spars that adapt to you (never above the master's stats, 12 % per blow at most), and lesson trials
  instead of rank/stat/mastery gates on every master. Brief: [`WAVE_FEEL.md`](WAVE_FEEL.md). Waiting for the owner's
  playtest. Next in the owner's order: the Sannin ([`WAVE_MASTERS.md`](WAVE_MASTERS.md)), then motivation.
- **NOIRM v0.11 (= v0.29.0), the NOIRM world part 1** (2026-12-03, branch `claude/wave-worldgen-1`, draft PR): a NOIRM
  world type (the Create World default): procedural lands (Fire, Wind, Water, Lightning, Earth, neutral), natural
  borders, nine new biomes, planned settlements (a hidden village per land, towns, outposts, checkpoints) linked by
  roads with travellers, and Mount Myōboku (giant leaf plants, sandstone horns, lakes, waterfalls, rare toads, the
  elders' seat hook). Brief: [`WAVE_WORLDGEN.md`](WAVE_WORLDGEN.md). Waiting for the owner's playtest; WG-2 next
  (Forest of Death, Uzushio, Ryūchi, Shikkotsu, Tanzaku, ruins).
- **NOIRM v0.10 (= v0.28.0), the canon masters part 1** (2026-12-02, branch `claude/wave-masters-1`, draft PR, on top
  of v0.9): the apprenticeship framework (bond tiers, gifts, lesson arcs of typed steps, clones speed up drills, the
  master's eye and homework, graduation, roaming with rumours, rivalry list, aid in fights, the real boss fight with a
  grudge) and **Kakashi** in full (memorial stone at dawn, the bell test, 12 arcs, Raikiri, Lightning Clone, the ninken
  pack, Copy Mastery, Team Tactics, his outfit and the white chakra sabre). Brief: [`WAVE_MASTERS.md`](WAVE_MASTERS.md).
  Waiting for the owner's playtest. Next: part 2, Jiraiya and Tsunade plus a basic summon system.
- **NOIRM v0.9 (= v0.27.0), the combat evasion wave** (2026-12-02, branch `claude/wave-combat-evasion`, merged on main, on
  top of v0.8): 14 data-driven evasions picked by context (roll, slip, backflip, circle step, wall kick, air step,
  forward step, four style evasions, Substitution / Body Flicker / Rotation as evasions), struggles when strong attacks
  meet, tells before strong enemies' big blows, and ninjas that read your repeated patterns. Brief:
  [`WAVE_COMBAT_EVASION.md`](WAVE_COMBAT_EVASION.md). Waiting for the owner's playtest. Left for later: struggles for
  held melee jutsu (Rasengan vs Chidori in the hand).
- **NOIRM v0.8 (= v0.26.0), the downed polish** is merged on main (crawl pose, carrying, war XP ×5, fame-and-fear heat).
- **NOIRM v0.7 (= v0.25.0), the world wave** (2026-12-02, branch `claude/wave-squads-wars`, draft PR): hunter squads
  (heat → a hidden scout → a prepared ambush), the Ninja War and small world events, villages much more common, more
  wild ninjas, and the downed system (players and enemy ninjas). Brief: [`WAVE_WORLD.md`](WAVE_WORLD.md). Waiting for
  the owner's playtest. Left for later: real terracing (several floor levels); carrying and the crawl pose came in v0.8.
- **Giant Shukaku** (2026-12-02, branch `claude/wave-shukaku`): the One-Tail as a 60-block boss with its own model rebuilt
  from the owner's references, a living tail, and the "outline only what matters" rule. Rebuilt with the new reference
  skills (part maps, clay blockout, owner check-ins): the body is 60 blocks, with a much bigger tail that carries his
  momentum. Waiting for the owner's look in game; then the other tailed beasts the same way.
- **Shukaku, the One-Tail** (2026-11-26, branch `claude/wave-shukaku`, draft PR, v0.23.0): the first creature from the
  three creature skills: own model, texture, glowing eyes, moods, idle habits, the belly-drum Air Bullet. Beasts 2–9
  still use the zoglin. Brief: [`entities/shukaku.md`](entities/shukaku.md). Waiting for the owner's playtest and
  answers to its open questions (size, marking colour, taunts, sand moves).

- **The Hyūga wave** (2026-11-26, branch `claude/wave-hyuga`, draft PR): the Hyūga as the Leaf's strongest clan, with
  nothing new built. Big clan perk raise (CTL +12, TAI +5, Gentle Fist ×2.5, parry and guard perks), a stronger
  Byakugan (free to keep open, 64-256 block sight) and Gentle Fist, every Hyūga technique **chakra-free** with no
  Reserves gate, and **mastery up to Lv 10** for them (`max_mastery` in jutsu JSON). New Gentle Fist arts (aimed
  tenketsu, organ bleeding, chakra burst, reopening points, palm parry) and the **Byakugan lag fixed**. Brief: [`WAVE_HYUGA.md`](WAVE_HYUGA.md).
  Waiting for the owner's playtest.
- NOIRM v0.4 (the clones-and-training wave) is merged on main ([`CHANGELOG.md`](CHANGELOG.md)).
