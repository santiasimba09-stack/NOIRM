# The Rinnegan (0.57.0, protocol 72)

The owner, 2026-12-23: "build the rinnegan, i want you specially foccused on giving a great rinnegan so thats why i leave it alone, do
not go short on the research". Earlier: "give me a rinnegan NOONE will ever forget when using it", "make them crazy and cannon like".

- **Research and plan:** https://claude.ai/artifact/Gf4TENCszgiWuZL2fixqkv
- **The owner's question round** (71 questions, the "Your answer" column; empty = the default in the same row):
  https://claude.ai/artifact/DfAvKzSwYuutQ3kxAbtUjt . **Nothing under "Waits for the answers" is built before it is answered.**

**The idea.** The wheel of life: the eye is a wheel and you turn it. Rings are everywhere: the wheel on screen, the ripples in the air,
the crater a great push leaves. Models, scenes and words are NOIRM's own; the names and roles the owner picked stay.

## Built

- **Who** (`rinnegan/Rinnegan`): Uchiha blood, Senju blood (or Hashirama's cells) and Eternal eyes. A blow that leaves 15% health stirs
  them (shake, blur, a heartbeat). Then five nights of the wheel (`client/rinnegan/WheelDream`) and a dawn without sound
  (`RinneOpening`): blind eyes see again, and the choice **one eye or both** is asked once (`RinneChoice`).
- **One eye:** the left one; the right keeps its Mangekyō; the paths are a quarter weaker and rest 1.35 times as long. **Both:** the
  Mangekyō powers are gone, Susanoo stays. **Borrowed:** only the paths (0.65), and they drink chakra unless the body is Uzumaki.
- **The path wheel** (`client/rinnegan/PathWheel`): hold the Mangekyō key. X and Y are the path's two powers. The same keys belong to
  the Flying Raijin marks while the rings are shut (`HiraishinClient.forTheRings`).
- **The gods** (`RinneArts`, `GroundWave`, `LittleMoon`). X: tap to push, hold five seconds for the great push (50 blocks, a crater of
  about 62 in the eye's rings, roofs and windows torn off beyond it). Y: tap to pull, hold for the little moon (24 wide, real blocks,
  hangs ten minutes, Y again brings it down where you look). No moon in a cave or under the Nether's roof.
- **The price** (`Rinnegan.pay`): the great ones take two hearts; one comes back each day; three always stay; an Uzumaki gives half.
- **The ground heals** (`world/Destruction.uproot`): plants, water and chests go too. What was in a chest is saved with the world
  (`world/Uprooted`) and comes back with it, also after a crash.
- **Seen by others:** `Mangekyo.look` carries the rings and the path; `RippleView` bends the air (shader `rinne_ripple`), turns the
  world grey before a great push and leaves only the eyes in colour; `RinneSky` draws the rings over the sky.
- **Try it:** `/noirm rinnegan give both`, `path`, `stir`, `dream 1-5`, `open`, `rested`, `push 0-1`, `moon`.

## Waits for the answers

The other six paths, trading places and doors (one eye), the unseen shadows and stars (both), the worn body (grey hair, thin face),
who else has these eyes, how the world treats you, the Eyes screen's page, the handbook chapter, the size and price of a mastered push.

## Rules learned

- Great arts use `Destruction.uproot`, never `erase`: `erase` leaves chests, fires and water hanging in the air.
- A key shared by two systems asks `HiraishinClient.uses(key)` or `PathWheel.PathKeys.ours(key)` first.
- Post shaders are rebuilt on a resource reload (`RippleView.rippleClock`), or a change can't be seen.
- `tools/animgen/gen_anims.py` rewrites 41 files that were tuned by hand later: keep only the new `rinne_*` ones.
- The full suite keeps about 25,000 chunks loaded: `gameTestServer` runs with 7 GB.
- Tests: `RinneganGameTests` (`tools/dev/test.sh rinne`).
