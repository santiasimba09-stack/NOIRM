# Project status

_Last updated: 2026-12-16 · main at 0.49.0 (eyes wave 1: Kamui and two eyes) · protocol 65 (59 held for wave 6; 66 taken by the combat branch) · a short dashboard: history lives in

[`status/history.md`](status/history.md) and [`CHANGELOG.md`](CHANGELOG.md)._

**Progress map:** https://claude.ai/artifact/2vipQQ4goqPot6eTa3xMQp (page source `docs/progress-map/index.html`; its data
lives in the artifact's database). It shows every system by status, the road ahead, the release trail with test counts,
and the owner's questions and notes. Keep it up to date (CLAUDE.md, "Keeping context fresh").

## Where we are

**NOIRM v0.3 (= v0.20.0, 2026-11-25)** is out: the richer creator and the Shoji UI, 52 clan wearables, clan boosts
(Uzumaki pool ~100×, canon clans ~80% of rolls), and the Aburame (merged as a snapshot; the remaining phases are v0.3.1).
Before it: NOIRM v0.2 (= v0.19.0: styles, 26 canon clans, talents, genjutsu scenes, Body Flicker, Flying Raijin, the
Inuzuka hound) on top of NOIRM APX 0.1 (= v0.18.0, the baseline). Details: [`CHANGELOG.md`](CHANGELOG.md).

## In progress

- **Combat redesign, part 1: the flow engine, Untrained and Garou** (2026-12-16, branch `claude/project-thread-c2oyl7`,
  draft PR 49; protocol 66, reserved by the coordinator): built from the owner's answers on the combat redesign doc.
  Styles become **positions and strings** (each move says where it leaves you; the Nth press is the position's
  finisher), weights (jab, break, finisher) with held wind-ups and follow-through, mastery, the style circle, swing
  trails per style. **Untrained** is the new starting style. **Garou** (One Punch Man) is the first of the five new
  styles: Prowl, Mimic, Feral and Remnant; Hunger, Monster Mode (Cross Fang Dragon Slayer Fist) and Awakened; Eat It;
  learning moves from you onto Mimic's buttons (`/noirm flow book`); taught by Garou after a **Hero Hunt**. Reviewed
  by a fresh reviewer each round; the owner's bar is above 7.9 in every area. Design: `COMBAT_DESIGN.md` "Flow
  styles". Next: the other four styles (one more from One Punch Man, three from Naruto). Merging waits on the owner.
- **Eyes wave 1, Kamui and two separate eyes** (2026-12-16, released as v0.49.0, PR 48; protocol 65): strain and
  blindness per eye, covers for an implanted eye, the canon Kamui split (left eye's vortex, right eye's intangibility
  and warp), the Kamui space with stepping stones and a road out. As built: [`WAVE_EYES.md`](WAVE_EYES.md). Waves 2
  to 7 (awakening, Mangekyō and Susanoo, the Hyūga rework, eye trade, Rinnegan, Tenseigan) wait for the owner, who put
  combat first. Wave 6 "Auras and Sage Mode" now takes 0.50.0.
- **The full beast system** (2026-12-15, released as v0.48.0; protocol 60, with 59 left to wave 6; the flame shroud before it
  was merged in PR 45): the beast's own chakra pool (One-Tail 2,000 … Nine-Tails 20,000) opened onto your bar by stage
  and spent first, the cloak lasting as long as that chakra; tails 1.4–1.6× bigger with readable wind-ups (jab, stab,
  sweep, grab, your hit's slam); free tails that guard and swat projectiles for beast chakra; a six-step bond ladder;
  moods, comments, genjutsu breaking and the beast's true name; one power per beast. Design: `POWERS_DESIGN.md` "The
  beast system". Next: summon the beast outside your body; share the cloak with the crew.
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

## Next steps (in order)

1. **Playtest the NOIRM world** (v0.11 + the v0.13 biome pass) in a new world; then world-gen part 2 (WG-2).
2. **Playtest** the world wave (v0.7); then Shukaku; if the owner likes the skills' result, the next beasts the same way (Matatabi, Kurama…).
   **Playtest and release** the Hyūga wave; then the owner's next request ([`WAVE_NEXT.md`](WAVE_NEXT.md)).
   Later idea for the Hyūga (needs new content, so not in this wave): main and branch houses, the caged-bird seal.
3. **On hold:** the remaining Aburame phases (v0.3.1, [`ABURAME.md`](ABURAME.md)), the complex clan work
   ([`clans/README.md`](clans/README.md)), the solid-jutsu wave ([`WAVE_JUTSU_VISUALS.md`](WAVE_JUTSU_VISUALS.md)).
4. Later: the rest of the survival staples, exploration, new paths, endgame ([`SURVIVAL.md`](SURVIVAL.md)).

## Known flaky tests

Root-caused on 2026-12-15 (beast-system branch; fix-flaky skill causes 13-15), off the list after clean CI runs:
`amaterasuBurnsThroughWater`, `aHurtNinjaSwallowsABloodPill`, `catchingAMobChangesWhatItDoes`, `vacuumWaveCutsAllAround`,
`npcAburameKeepsDistanceAndSpheres`, `theWorldRollIsTheSameForTheSameSeed`, `settlementsKeepClearOfHiddenVillages`,
`wardsBuildTheSameVillageAsTheCore`, `deepForestEmergesUnderTheEnemy`, `killingTheScoutCallsTheHuntOff`, `beatenNinjaSinks`.
`dodgeIntoCounterLandsBehind` got steady ninjas and a fuller failure message; watch it.
`tonfaCrushesClawsBleedNodachiShoves` failed once on main right after the 0.48.0 merge (bled 2.0 of 3): steady ninjas
and a fuller message; watch it.

Still not root-caused (1-2 failures each in 123 past CI runs): `woodCloneFanOutTrapAndStandIn` (timeout),
`expandingCubeErasesAndHurts`, `shieldsBlockWhileGuarding`, `anOutpostsChestsHoldSupplies`, `ninjaLandsAndStandsOnWater`
(lost 0.075 health), `woodlockingwallclosesthensplinters`, `outpostisbuilt`, `despawnrules`, `groupmatesjointhefight`,
`wavesRollOverAndCarry`, `ninjasCastFromTheirOwnSet`, `heavyHitsSplatAgainstWalls`, `badlyHurtLeaveATrail`,
`wardsCoverTheHiddenVillage`.

## Where the rest went

| Was in STATUS | Now in |
|---|---|
| Release-by-release state tables (APX 0.1, chakra wave, survival plan, v0.17–v0.19) | [`status/history.md`](status/history.md) |
| Code map | [`CODEMAP.md`](CODEMAP.md) (or `python3 tools/dev/codemap.py` for a generated one) |
| Decisions made | [`DECISIONS.md`](DECISIONS.md) |
| Open questions for the owner | the progress map's `questions` collection; the per-release archive is [`QUESTIONS.md`](QUESTIONS.md) |
