---
name: fix-flaky-test
description: Root-cause a flaky NOIRM game test (one that fails now and then, then passes) instead of rerunning it - the checklist of causes already found (batch neighbours, entity ticking, game-time timing, test players, spawn protection, stale worlds, seeds, chance effects) and the current flaky list. Use when a test is red but passes alone, or when asked to hunt flaky tests.
---

# Fix a flaky test

Goal: after the fix a red test is always a real failure. Don't "fix" by adding retries or skipping the test.

## 1. Reproduce
- Alone: `tools/dev/test.sh =<testname>` x3. Passes alone but fails in a full run → neighbours or a stale world.
- Its batch: `tools/dev/test.sh <batchword>`; then the full suite on a **fresh world** (`tools/dev/test.sh --once`, the default).
- Read the failure line only (`python3 tools/dev/gtsummary.py build/gametest-1.log`); `grep -n <testname> build/gametest-1.log` for context.

## 2. Causes found so far (check in this order)
1. **Stale world or config.** An old `run/world`/`run/config` (saved force-loaded chunks, old village spacing, old defaults).
   Full runs now start fresh; if it only fails with `--keep`, that's it.
2. **Batch neighbours.** Tests in one batch run a few blocks apart; swings, knockback, big spawns, eye or focus effects
   hit the next test. Give the test its **own `batch`** (`noirm_<feature>_<what>`) and remove everything it throws out of
   its 3x3 (`TestKit.clearStrays(helper)` before counting).
3. **Entity ticking.** Entities a few blocks away may not tick yet: wait for `level.isPositionEntityTicking(pos)` before
   acting (`helper.succeedWhen` / `runAfterDelay`).
4. **Timing by goal ticks.** Vanilla ticks goals every other tick; time habits and cooldowns by `level.getGameTime()`.
5. **Test players** (`makeMockPlayer`, `ProgressGameTests.player`) aren't in the level's player list (tick the system for
   them, or keep a reference) and have **spawn protection** (`hurt` does nothing: post `ForgeHooks.onLivingDeath` or a
   `LivingAttackEvent`).
6. **Seed-dependent checks** (worldgen, `/locate`, wards): a fixed edge case on some seeds. Sweep several seeds in the test
   (the `wardsCoverTheHiddenVillage` fix: 25 seeds, 3 with a close neighbour) or pin one.
7. **Chance-based effects** (burn, bleed, blood pill, procs): pin the roll (fixed clan `TestClans.*`, config override,
   a seeded RNG) or retry inside the test up to N times with a game-time budget. A share counted over a few tries ("3 of 10
   wear the coat") fails by bad luck alone: count many and ask for far less than the expected share (`aburameNinjasWearCoats`).
8. **Global state** left by another test (config overrides, `testing` switches, world events): set and undo it in
   `try/finally`, in its own batch; `NoirmConfig.resetAll()`.
9. **Other systems' random rolls on the same event.** A dead ninja's `LivingDropsEvent` also gets ryo, pills, nature
   scrolls and eyes by chance: assert on *your* item (`Samples.isSample`), never on an empty list (`aClanNinjasDeathMayDropASample`).
10. **A seeded roll that reads state it changes.** `HistoryRoll.roll(level, 42)` twice gave different beasts: its pages
   picked clans through `WorldClans.rollForNewcomer`, which generates (and keeps) new clans, so the second roll drew a
   different number of random values. Give each part that touches world state its own `RandomSource.create(r.nextLong())`
   (`theWorldRollIsTheSameForTheSameSeed`, v0.39.0).
11. **The test world's seed leaking into a sandbox.** A fresh test world gets a random seed every full run, and a
   `WorldGenRegion` built on it rolls decoration (`getSeed()`) and biome edges (`getBiomeManager()`) from that seed, not
   the test's. `LandSandbox.Region` pins both to the sandbox seed; reproduce such a failure with a filtered run, which
   keeps the failing world (`landFeaturesStayCheap`, v0.39.0: vanilla sculk read two chunks out of a 3x3 region).
12. **A heavy blow cratered the 3x3 floor.** Since 0.44.0 a hit of impact weight 0.85+ drives a grounded target into a
   temporary crater (`impact/Impact`), taking the test's floor with it. A later spawn on that spot (`findSpot`,
   `standable`) then finds no ground, and whether it falls back to the surface depends on the seed. Lay the floor again
   (`floor(helper)`) after the blow (`bountyIsPaidOnceAndToTheLeader`, v0.46.0).
13. **A sparring ninja's first-tick dice.** On its first `aiStep` a `SparringNinja` with no clan rolls one (a Senju
   heals, an Uchiha may wake eyes), may roll a tailed beast, and later swallows a blood pill when hurt. Any of these can
   undo or change the hit a test checks. Call `steady(ninja)` (`TestKit`) right after the spawn
   (`amaterasuBurnsThroughWater`, `aHurtNinjaSwallowsABloodPill`, `dodgeIntoCounterLandsBehind`, 2026-12-15).
14. **One late look at something that comes and goes.** A cut that heals back, a swarm that has already eaten its
   target and flown home: check every tick with `helper.onEachTick` and remember that it happened, then assert the
   flag (`vacuumWaveCutsAllAround`, `npcAburameKeepsDistanceAndSpheres`, 2026-12-15).
15. **The first match of several.** A seeded roll that `continue`s past a held beast skips its draws and shifts the
   rest (give each item its own `RandomSource` drawn first); a ward that takes the *first* potential village anchor
   misses the real village beside an empty site (try them all). Both were real bugs, not test bugs
   (`theWorldRollIsTheSameForTheSameSeed`, `wardsBuildTheSameVillageAsTheCore`, 2026-12-15).
16. **What lies outside the arena.** A blow knocks a fighter off the 3x3 floor, now and then into water or a hole; a
   neighbour test's crater closes under yours (`Destruction` heals by the clock). Wall the floor in (`ring` in
   `WaterStreamGameTests`) or `Destruction.healNear` first (`stillWaterFillsTheBar`, `colossusFistsCrashOnTheEnemy`, 2026-12-23).
   The same goes for anything that walks by itself: a circle three blocks wide leaves the floor, and there can be lava out there.
   `TestKit.openHall` over the whole path (`izanamiHoldsThemUntilTheyAccept`, 2026-12-31).
   The arena lies underground, so gravel can fall in from an opened ceiling: use `TestKit.openHall` (walls and a roof)
   for anything that flies far (`theUltimateFromRealPresses`, 2026-12-23). Since 0.62.0 `TestWorld.litterFalls` stops sand and gravel
   that starts from a ceiling (`shieldsBlockWhileGuarding` lost 1.25 health: `inWall`, buried).
   Heal first, then clear: `healNear` puts an old crater's blocks back, so `openFloor` belongs after it
   (`aRoofKeepsAFallingStarOff`, 2026-12-30: exactly half the blast's sight lines were blocked).
17. **The ground was still asleep.** The server runs test ticks as fast as it can while chunks load on other threads: on a
   busy machine a test starts before its chunk ticks entities, and what it spawns is found by no search. Waiting N ticks
   doesn't help. `TestKit.floor` / `openFloor` now call `settle`, which waits in real time (and logs "was asleep"); call it
   yourself in a test with its own floor (`wallEatsChakraProjectile`, `vacuumWaveCutsAllAround`, 2026-12-23).
18. **The foe dies before the count is full.** A test that waits for "six moves" at a standing ninja of 40 health fails when four good
   blows end it: give it 400 (`aFightingNinjaNeverLaysTheStoneAtAir`, 3 of 150, 2026-12-24). And a flame that went out may be lit again
   by its neighbour: remember that it went out (`aPlayersFireNeverDies`).
19. **Weather.** In a cold biome it snows on whatever hangs in the sky or stands open: blocks turn up that no code of ours placed
   (`theLittleMoonHangsUntilItIsCalledDown`, a real bug: the snow stayed up there, 2026-12-24). Let the message list the blocks.
20. **A target that wanders.** A living ninja picks another target while the test waits: set it again right before the check
   (`standingByAComradeAwakensIt`, 2026-12-24).
21. **A ninja saved and loaded gets another clan.** The `TestClans` clans aren't in the world's list, so a loaded ninja rolls a new
   clan, now and then one with great eyes that write over what the test checks. Give the test such a ninja on purpose
   (`sixWhoFellStandUpWithYourEyes`, 2026-12-30: a real bug, raised bodies lost their master's eyes).
22. **A wave still under way.** `RinneArts.push` lets off a `GroundWave` that travels for a few seconds; a test that
   succeeds at once leaves it to stagger the next test's fighters (`nobodyDiesInTheirOwnCrater` broke
   `aMetGuardIsRaisedAgainForTheNextBlow`, 2026-12-31). Wait it out before `succeed`.
23. **One look at a fixed tick, and the effect was redone since.** The forest now rolls out from its caster, so the trunk under
   the enemy comes at tick 4 to 9; a look at tick 4 passed only by luck. Watch every tick, assert the flag
   (`deepForestEmergesUnderTheEnemy`, 2027-01-01).
24. **The country underfoot.** The land under the arena comes from the test world's random seed, and gifts, clothes and folk follow
   it (`Folk.styleOf`): accept every country's version (`geninTestUnlocksWithPointsAndPassesNonLethally` wanted the Leaf headband, 0.68.0).
25. **Something left hanging high above.** Arenas lie in a grid, so one new test moves every later one under what a neighbour
   left 40 blocks up, and whatever looks for the sky or a roof finds that first. Clear the column as high as the code looks
   (`aRoofKeepsAFallingStarOff`, 2027-01-01).
26. **Measured too late.** A dodge carries a fighter off the 3x3 floor, and rock or a hole hurts it ticks after the blow was
   over. Take the health while the blow is still the only thing that could have done it (`aRaisedLockedGuardSwaysOutOfTheBlow`).
27. **Machine load / timeouts:** only after 1-26 are ruled out, raise `timeoutTicks`, never the assertion.

## 3. Fix and prove
- **To catch a rare one,** loop it: a throwaway class with a `@GameTestGenerator` that returns a few hundred `TestFunction`s
  (own batch and name each, `template "noirm:empty"`) calling the same method; 240 runs take about two minutes. Put what you
  need to know in the assertion's message. (`attempts` on `@GameTest` doesn't do it: reruns overlap other tests.)
- Change the test (or a real bug it found). Run it alone x3, its batch, then one full run.
- Remove the test from the flaky list in `docs/STATUS.md` once it has passed 3 full runs (CI counts); add the cause to
  this list if it's new, and a line in the CHANGELOG.

## Current flaky list
Kept in `docs/STATUS.md` "Known flaky tests" (one list, so it can't drift). Count failures across past CI runs with
`gh api "repos/{owner}/{repo}/actions/runs?per_page=100"` and each test job's log: a test that fails on several
branches is a real flake, one that fails on one branch is usually that branch's bug.
