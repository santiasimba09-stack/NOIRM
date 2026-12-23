# Work metrics (for the owner's "did the tooling help?" review)

Usage per helper, as reported by the harness (subagent tokens, tool calls, wall time). The tooling wave landed on
2026-11-26; compare the waves after it with those before.

## Before the tooling wave
| Wave | Tokens | Tool calls | Time | Notes |
|---|---|---|---|---|
| Inuzuka hound (finish) | 687k | 279 | 96 min | plus an earlier stopped attempt |
| Creator + Shoji UI | 594k (last leg) | — | several legs | hit the 5-hour limit 4 times; screenshots as deliverables |
| Clan clothing | 477k (last leg) | — | several legs | hit the limit 3 times |
| Clan boosts + rolls | ~398k | — | several legs | hit the limit 3 times |
| Clan gaps (round 2) | 659k | 77 | 41 min | |
| Clan research (2 passes) | 275k + 305k | 53 + 6 | 19 + 5 min | read-only |
| Aburame research | 276k | 74 | 14 min | read-only |

Habits then: 3–4 helpers in parallel, full suite twice per helper, screenshots as deliverables, big docs read at start.

## The tooling wave itself
| Wave | Tokens | Tool calls | Time |
|---|---|---|---|
| Tooling | 385k | 195 | 38 min |

Startup reading per helper: about 42 KB before → about 20 KB after (a clan task: about 170 KB → 40 KB).
Quick runner: one system's tests in 2–3 min instead of about 4 min × 2 for the full suite. GitHub CI: full build +
610 tests in about 5 min, free.

## After the tooling wave
### The clones-and-training wave (2026-11-26, branch `claude/wave-clones`)
| Who | Tokens | Tool calls | Time | Notes |
|---|---|---|---|---|
| Crew helper (Sharingan + fusion lessons) | 280k | 74 | 29 min | strongest model (design + UI); ran its own full suite twice |
| Coordinator (clones, training, Gates, beasts, Byakugan, merge, docs) | not reported to itself | ~110 | one session | built six of the seven items directly |

- **Helpers:** 1 (the cap was 2). Doing the rest in the coordinator avoided briefing and merge costs; the one helper's
  merge was clean apart from both sides bumping the protocol to 39 (fixed with one more bump, to 40).
- **Full-suite runs:** 2 by the coordinator at the end (plus the helper's 2). No mid-wave full runs.
- **Quick runner:** 7 runs (gates/eggs, Hyuga ×4, clones, plus fixes), 1–25 tests each, about 2–3 min each.
- **Rework:** three red quick runs, each found in one look at the 3-line summary: the JSON `count` default (1)
  shrinking 64 Palms to one wave; the clone/gate tests needing NPC stats pinned; the internal damage being parried and
  shoving the target (fixed with a new `CombatSystem.unblockable`).
- **What helped:** `test.sh <words>` + `gtsummary.py` (the biggest win), `lang.py add` (59 keys, no hand JSON),
  `protocol.py`, the codemap, docsec.py, the skills' checklists (add-jutsu: behaviour labels, seals; add-entity
  wasn't needed).
- **What got in the way:** the protocol "bump once per branch" rule doesn't cover two branches bumping in parallel
  (both picked 39, the merge was textually clean, so nothing flagged it). Suggestion: `protocol.py check` against the
  base branch in the merge skill. The helper also notes: squash onto the base commit hash, not the branch name
  (the branch moved under it).

### The Hyūga wave (2026-11-26, branch `claude/wave-hyuga`)
| Who | Tokens | Tool calls | Time | Notes |
|---|---|---|---|---|
| One session, no helpers | not visible to itself | ~110 | ~2.5 h | numbers/data wave + two mid-wave additions (Gentle Fist arts, Byakugan lag) |

- **Quick runner:** 3 targeted runs (37, 26 and 6 tests), all green.
- **Full suite:** 3 complete runs plus one first half (4 suite passes in all): 627/629, 632/635, 633/635 on a fresh world; every failure passed on
  a targeted rerun (flamebombsticksandburns failed only on the reused `run/world`, fixed by a fresh world). A
  4th pass was stopped at the owner's request ("deliver the new version") — the "twice green in a row" bar was **not** met.
- **Rework:** one compile error (a variable name clash); no red quick runs.
- **Helped:** `test.sh <words>`, `lang.py add` (9 keys), `protocol.py`, docsec.py, the add-clan-perk skill; a game test
  that times the x-ray scan gave a real before/after number without a GPU.
- **Got in the way:** the full suite is flaky on a reused test world (different tests each run); comparing with
  `main` needed a separate worktree run. Suggestion: `test.sh --fresh` that moves `run/world` aside. The wiki page
  for the canon quote refused automated fetches.

### Shukaku, the One-Tail (2026-11-26, branch `claude/wave-shukaku`)
| Who | Tokens | Tool calls | Time | Notes |
|---|---|---|---|---|
| One session, no helpers | not visible to itself | ~150 | ~2.5 h | first test of the three creature skills |

- **Quick runner:** 4 targeted runs (24, 4, 21 and 21 tests); one red (an idle-habit test: vanilla ticks goals every
  other tick, fixed by timing by game time), the rest green.
- **Full suite:** three passes on the final code: 639/639, 638/639 (`aHurtNinjaSwallowsABloodPill`), 638/639
  (`amaterasuBurnsThroughWater`); each failure passed when rerun alone and neither touches beasts, so the strict
  "twice green in a row" bar was **not** met (one earlier run was stopped when the design changed).
- **Client smoke:** twice (biped and quadruped); no renderer errors; the AI Shukaku fought and killed the test player.
- **Rework:** one jaw-sign bug (caught in the offline preview) and one **design rework**: the owner's reference notes
  arrived mid-task (hunched quadruped, plated tail, swirls), so the model, gait, idles and AI were rebuilt once.
- **Helped:** `preview.py --anim` (caught the jaw sign and checked the rear-up in seconds), `bbmodel.py`, the
  quick runner, the design skill's brief template. **Got in the way:** the skills had no rule for autonomous runs
  ("wait for the owner") and didn't ask about the gait up front; both now fixed in the skills.

### The world wave (2026-12-02, branch `claude/wave-squads-wars`, NOIRM v0.7)
| Who | Tokens | Tool calls | Time | Notes |
|---|---|---|---|---|
| One session, no helpers | not shown by the harness | ~110 | ~3.5 h (one worker restart) | Part B, then Part A and the skills pass at the owner's request |

- Test runs: the quick runner 6 times (hunt/event/wild/village/downed/command), the full suite twice at the end.
- Rework: one hunt test (the test player isn't in the player list: the hunt now keeps a reference); the downed tests
  (test players have spawn protection: events are posted directly); two worldgen/config failures from a stale
  `run/world` and `run/config` (moved aside; now noted in the `game-tests`, `village-worldgen` and `add-config-option`
  skills).
- Cheaper next time: the new `start-wave`, `add-encounter`, `add-player-data` and `wrap-up` skills cover what this wave
  had to look up by hand.

### The downed polish (2026-12-02, branch `claude/wave-downed-polish`, NOIRM v0.8)
| Who | Tokens | Tool calls | Time | Notes |
|---|---|---|---|---|
| One session, no helpers | not shown by the harness | ~75 | ~1.5 h | crawl pose, carrying, war ×5, fame heat |

- Test runs: the quick runner once (36/36 on the first try), the full suite twice at the end (656/656 both).
- Client smoke: once. The carried, carrying and prone poses rendered with no errors; three self-check screenshots, none committed.
- Rework: `Carry` first looked bodies up by UUID, which fails for test players that aren't in the world, so it now holds the entities directly. The smoke setup's `/damage` was blocked by spawn protection, so it was re-sent through chat.
- Helped: the posture layer fit cleanly into `HumanoidAnimator` (blend weights, as guard and stagger do), Forge's `setForcedPose` gave the crawl hitbox for free, and vanilla riding did the carrying sync.

### The combat evasion wave (2026-12-02, branch `claude/wave-combat-evasion`, NOIRM v0.9)
| Who | Tokens | Tool calls | Time | Notes |
|---|---|---|---|---|
| One session, no helpers | not shown by the harness | ~120 | ~4 h (one worker restart, one usage-limit pause) | evasions, struggles, tells, pattern memory |

- Test runs: the quick runner 5 times (combat/dodge/style 61/61 before the new tests; the wave's 14 → 15 after one fix;
  a broad 142-test set), the full suite twice at the end (670/670 both, after moving a stale `run/world` aside: it ran the
  server out of memory at startup once the first OOM run was killed mid-save).
- Client smoke: once, no errors (14 evasions and the struggle rules loaded, the overlay registered).
- Rework: one test assumed ninjas don't know the Substitution (they start with it); tells were first written into 27
  generated move files, then moved into code (`CombatTells`) because `tools/animgen` and `tools/weapongen` rewrite
  those files; a stale `run/config` (war XP 2 instead of v0.8's 5) failed two v0.8 tests after merging main (moved aside).
- Helped: `CodecJsonLoader` (a new data folder in one line), the existing dodge-counter/slip-around code, `TestKit`.

### The canon masters, part 1 (2026-12-02, branch `claude/wave-masters-1`, NOIRM v0.9)
| Who | Tokens | Tool calls | Time | Notes |
|---|---|---|---|---|
| Coordinator | not shown by the harness | ~110 | ~4 h (plus a usage-limit pause) | framework, Kakashi, tests, docs |
| Art helper (cheaper model) | not shown | not shown | stopped at the usage limit | outfit, sabre, icons, Kakashi's look; committed everything before stopping, only its test run was left |

- Test runs: the quick runner twice (77 tests, then 133); full suite 670/670 on the old test world; after a fresh world, 668 and 669 of 670 (the misses: the known-flaky Amaterasu test and a seed-dependent village-wards check).
- Out-of-memory on the second run: the saved list of force-loaded test chunks (3,601 after a full run). `tools/dev/test.sh` now clears it before each run; the quiet apprentice tests share one batch.
- Client smoke: once (Kakashi spawns, named, rendered in his outfit with no errors). No screenshots.
- Rework: four existing tests assumed every blade and gear piece is craftable and carried by wanderers; master gifts
  are now marked (`isMasterGift`) and skipped. A grudge check ran after the arc check (fixed: grudge first).
- Helped: the existing spar code (the no-death floor) carried the bell test; the hound tech made the ninken pack a
  small class; the training ground already had a memorial stone and the bell-test posts.

### The NOIRM world, part 1 (2026-12-02/03, branch `claude/wave-worldgen-1`, NOIRM v0.11)
| Who | Tokens | Tool calls | Time | Notes |
|---|---|---|---|---|
| One session, no helpers | not shown by the harness | ~150 | ~5 h (one worker restart) | land map, planner, roads, 9 biomes, Myōboku, tests |

- Test runs: the land tests three times (26/28, then 62/64 with village + worldgen, then 28/28); the full suite: 667/668 (the hunt test `killingTheScoutCallsTheHuntOff`, which passed alone twice and isn't touched by this wave), then 668/668 twice; after merging the combat wave 682/682 twice; after merging the masters wave 696/696 twice (two full runs in between each had one `amaterasuBurnsThroughWater` failure, a known flaky test that passed alone twice).
- A standalone harness (the land map's pure-Java classes compiled against the Minecraft jar) drew top-down maps of the
  lands, plans and Myōboku in under a second each: lands, warp, water and lake tuning were done there, not in game.
- Dedicated server runs: two fresh NOIRM worlds (spawn area 23.4 s, 22.5 s) and one vanilla (15.7 s); no world-gen errors.
- Client smoke: once (toad renderer, the two new blocks): no errors.
- Rework: the first plan had far fewer towns and outposts than the old system really managed (58 vs 184 in a 6,000-block
  square); raised to 385. Checkpoints were sometimes dropped next to dense outposts, which cut border roads; they're now
  planned first. Levelled sites wobbled ±5 blocks; site smoothness raised (factor 18).
- Orchestrator follow-up: root-caused `wardsCoverTheHiddenVillage` with a throwaway 3,000-seed sweep of the old checks
  (407 failures, all the past-the-edge check with a neighbouring village reaching there); the test now sweeps 25 seeds.
- Helped: dumping vanilla's built-in worldgen data from a game test (exact noise router and biome lists to build on),
  and decompiling only the dozen vanilla classes involved.

## Biome beauty pass (v0.31.0, branch `claude/wave-biomes`, 2026-12-03)
| Setup | Usage | Tool calls | Wall time | Built |
|---|---|---|---|---|
| One session, no helpers | not shown by the harness | ~130 | ~2.5 h | 6 new features + 2 placement rules, tree/spire rework, Fire river biome, sandstorm, 6 tests |

- Test runs: quick runs of the biome and land tests ~10 times (one red: a feature reaching out of its chunk area, fixed;
  one red: no mangroves because the shallows are the Mist sea biome, fixed); the pre-wave code once in a throwaway
  worktree for same-spot "before" numbers; the full suite once on a fresh world: 702/702.
- Helped: `LandSandbox` (real chunk patches generated in a game test without touching the test world) gave open-ground
  shares, timings and top-down PNG maps in about a minute; tuning was done from those maps.
- Rework: mangroves first grew on dry grass (their sapling survives there), the map drawing first hid tree crowns
  (read from the pre-decoration height), a placement codec wrapped with `xmap` couldn't be read inline by the registry.

### Feel wave (v0.12, 2026-12-03, `claude/wave-feel`)
| Measure | Value |
|---|---|
| Tool calls | ~150 |
| Test runs | 6 quick, 2 full fresh (694/701, then 701/701) |
| Rework | world-damage scaling first caught every no-attacker source (broke DUR tests): narrowed to falls/fire/drowning/etc.; old tests hard-coded 40 ninja health |

### Jiraiya wave (v0.16, 2026-12-03, `claude/wave-jiraiya`)
| Measure | Value |
|---|---|
| Tool calls | ~230 (one session, interrupted once by a usage limit and a worker restart) |
| Test runs | 2 quick (51/52, then the fix), 1 full fresh (see the PR) |
| Rework | Maven Central rate-limited the first compiles (retried); the test player isn't on the server's list, so the toad remembers its summoner and act 2 / zones got test-driven ticks; a fresh test world's game time is small, so the feed cooldown started negative; an eye panel sat off its bump in the first toad model |
### DNA wave (v0.15, 2026-12-03, `claude/wave-dna`)
| Measure | Value |
|---|---|
| Tool calls | ~110 (the session restarted once: "try again") |
| Test runs | 3 quick DNA runs (21/23, then 23/23), 1 quick cross-check (35/35), 1 full fresh (716/717: the known Amaterasu flake, passed alone) |
| Client smoke | once: the gene lab, items and the wood-grain layer load and render, no errors |
| Rework | two tests expected more from medical skill 50 than the design gives (fixed the tests, not the numbers); added `/noirm dna cells take` to reach the skin layer in the smoke test |
| Helped | the sage path (petrification packet, layer and generator) was the template for the takeover and wood grain |

## NOIRM v0.17 (Orochimaru), 2026-12-03 → 12-09, branch `claude/wave-orochimaru`

| | |
|---|---|
| Tool calls | ~250 (two worker restarts and a usage-limit pause; nothing lost: work was committed and pushed) |
| Test runs | quick: 42 (39/42, then the 3 fixed), 1, 1, 23/23; 1 full fresh: 763/765 (two real Kusanagi gaps, fixed) |
| Client smoke | once: snakes (4 kinds), Kabuto, the Curse Mark layer and tint render with no errors |
| Rework | the snake didn't remember a summoner the level doesn't list (test player); the test player's spawn protection swallowed `hurt`; the Kusanagi needed the flow glow every blade has; dialogue checked against the owner's research brief |
| Helped | Jiraiya's wave (listeners, choice steps, flags, the toad renderer and beastkit), the sanctuary structure, the DNA wave's hooks |

## NOIRM v0.18 part A (Bloodlines), 2026-12-09, branch `claude/wave-bloodlines`

| | |
|---|---|
| Tool calls | ~120 (one worker restart; nothing lost) |
| Test runs | quick: 45 (43/45: one old creator test read the full clan perks, one share check measured wrongly; tests fixed), 25/25, 43/43; 1 full fresh: 774/774 |
| Client smoke | twice: the creator's clan tab shows both clans, F/M tags, the not-inherited line and the chakra swatch; no errors. A long perk ran into the next column's tag (fixed) |
| Rework | protocol bumped to 48 by the tool, set to the reserved 49 by hand |
| Helped | the existing awakening, fusion trial and perk-resolution code; GeneticRoll and RollView already carried everything per roll |

## NOIRM v0.18 clan revision (= v0.36.1), 2026-12-09, branch `claude/wave-clan-revision`

| | |
|---|---|
| Tool calls | ~190 |
| Test runs | quick: 77 (74, 3 fixed), 131, 25, 83, 99, 108, 108; full fresh: 774/775 (a too-strict DNA test, fixed), then one after the Bloodlines merge |
| Rework | renumbered mid-wave (Bloodlines landed first): two main merges, then the power types wired into Bloodlines; Hōzuki moved from hiden to bloodline (Bloodlines' dormant hydrification); a forced-dominant rule briefly changed ordinary pairs (caught by its test); a docs helper truncated three files (restored and re-merged) |
| Helped | the perk system and mode behaviour took the canon mechanics as data; the Bloodlines author's exact rules |

### The living world (v0.18 part B = 0.37.0, 2026-12-09, branch `claude/wave-living-world`)
| Who | Tool calls | Time | Notes |
|---|---|---|---|
| Wave session (no helpers) | ~170 | one long session (with a worker restart) | 4 quick-runner runs of the 12 living tests, 1 full fresh run, 1 client smoke test |

Rework: the build was blocked for a while by the package mirror rate-limiting (HTTP 429) after a fresh Gradle cache,
fixed by `--refresh-dependencies`; a stray brace from a scripted edit; three test fixes (the blast's first-use
cooldown was a real bug, the rival appeared on the surface when its spot was underground, NBT-sensitive inventory
check); the popups first overlapped the HUD bars (seen in the smoke test).

## Unique runs wave 2 "Hits that land" (= v0.44.0), 2026-12-10, branch `claude/project-thread-88nn9f`

| | |
|---|---|
| Tool calls | ~120 |
| Test runs | quick: 17, 31, 14, 2 (all green); full fresh: 891/892 (heavy hits sank the training dummy into a crater: a real bug, fixed, plus a test) |
| Client smoke | one run: the impact frame shader, the title card, the red sky, cracks and the crater all rendered, no errors; speed lines too faint on a bright sky (darker lines added) |
| Rework | the frame overlay's inverted fill first used `GuiGraphics.fill` (its render type overrides the blend, so raw buffers instead); `PostChain` has no pass accessor, so the passes are added in code to set uniforms |
| Helped | Forge 47 patches `EffectInstance` for namespaced shader programs (checked with javap before writing the shader) |

## Unique runs wave 3 "Gifts and flaws" (= v0.45.0), 2026-12-10, branch `claude/project-thread-88nn9f`

| | |
|---|---|
| Tool calls | ~170 |
| Test runs | quick: gift 19 → 21 (2 fixed), neighbours 160 (159 → 160 after the clan talent-count bound); full fresh: 911/911 |
| Client smoke | one run: `/noirm gift` lists hidden gifts as "??? (Chakra)", the creator's Clan tab shows "??? (Mind)" and a sleeping gift, no new errors |
| Rework | a negative born day on a young world read as "unset" (UNBORN = Long.MIN_VALUE sentinel); the crisis test needed its other gifts re-hidden first |
| Helped | a generator (tools/traitgen/gen_gifts.py) for 121 new gifts and 249 lang keys instead of hand-written JSON |

## Unique runs wave 4 "The VFX base and the beast cloak" (= v0.46.0), 2026-12-11, branch `claude/project-thread-88nn9f`

| | |
|---|---|
| Tool calls | ~230 (across a context compaction and an API-error restart) |
| Test runs | quick: 35 (34: every effect file failed to parse, a class-loading order bug), cloak 9/9, bounty 10/10; full fresh: 916/918 (`amaterasuBurnsThroughWater`, known flaky; `bountyIsPaidOnceAndToTheLeader`, a pre-existing crater flake, fixed and 3/3 alone) |
| Client smoke | one run: cloaks on nine ninjas in V1, V2 (skeleton) and full mode, Kurama's tails from the side, no errors; the world copy opened on the "experimental settings" screen and the facing anchor aimed over targets (both noted in the client-shot skill) |
| Rework | `Codec.STRING.validate` doesn't exist in this DFU (comapFlatMap instead); a name clash with the older `network/VfxPackets`; the effect codec read its type lists before they were set |
| Helped | checking render facts with javap before writing the shader (poseStack in view space, blend modes, `ModelPart.visit`) |


## Unique runs wave 5 "Trait tiers and chakra identity" (= v0.47.0), 2026-12-11, branch `claude/project-thread-88nn9f`

| | |
|---|---|
| Tool calls | ~200 (across a context compaction) |
| Test runs | quick: growth/chakra/commands 94 (93: crew totals are halved for NPCs), neighbours 179 (177: two old tests counted every gift and lesson); full fresh: 938/941 (two master tests met the new lesson; `datasurvivessaveandload` caught a real bug), then the 23 affected 23/23 |
| Client smoke | not run: no new client classes, entities or packets (the HUD colour rides the existing field) |
| Rework | the chakra identity was saved under `Chakra`, the key of the chakra amount (a reload zeroed your chakra): now `ChakraIdentity`; `MasterDefinition` has no id, so the service calls gained a master id |
| Helped | a generator with a `--check` mode (every recipe part real, no exclusive pairs, every flaw flips) before writing 83 files |

## The owner's cloak and gore pass (= v0.47.1), 2026-12-11, branch `claude/project-thread-88nn9f`

| | |
|---|---|
| Tool calls | ~90 |
| Test runs | quick: gore and neighbours 44 (43: the gore-off test counted the limb test's limb next door, fixed by counting before and after), gore 8/8, cloak/gore/commands/vfx/biju 37 (36: the look test still expected the seal), then 1/1; full fresh: 940/940 |
| Client smoke | one run: V1, V2 and full-mode coats on three ninjas with flames and the aura, no errors (the world copy opened on the experimental settings screen again, and the run card had to be closed) |
| Rework | none beyond the two tests |
| Helped | flags (`BLOOD_SHOWN`, `CUTS_SHOWN`, `HEADS_SEVER`, `SEAL_SHOWN`, `SCARS_SHOWN`) instead of deleting code, so any of it can come back with one line |

## Both eyes (= v0.56.0), 2026-12-23, branch `claude/project-thread-5to2jb`

| | |
|---|---|
| Test runs | quick runs per system; full suites on CI (1194 tests). One rare miss, `aRaisedLockedGuardSwaysOutOfTheBlow`, then 160 of 160 locally |
| Client smoke | many: every new scene, screen and power was looked at in a running client |
| Rework | the Naka stone read data the client doesn't have; a collapse came before Izanagi; lions covered the first-person view; giants' eyes were out of reach |
| Helped | `tools/dev/Swap.java`: changed classes swapped into the running client in seconds instead of a restart of minutes |
