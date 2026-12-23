# The Rinnegan (0.57.0, protocol 72)

The owner, 2026-12-23: "build the rinnegan, i want you specially foccused on giving a great rinnegan so thats why i leave it alone, do
not go short on the research". Earlier: "give me a rinnegan NOONE will ever forget when using it", "make them crazy and cannon like".

- **Research and plan:** https://claude.ai/artifact/Gf4TENCszgiWuZL2fixqkv
- **The owner's question round** (71 questions, the "Your answer" column; empty = the default in the same row):
  https://claude.ai/artifact/DfAvKzSwYuutQ3kxAbtUjt . Trading places, the Hungry and the doors were built on those defaults while
  the answers were on their way: read questions 42-43 and 54-57 again before calling them finished.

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
- **The ground stays broken** (the owner: "i dont want it to regenerate"; `world/Destruction.uproot`, config `world.greatScarsHeal`):
  plants, water and chests go too, what was in a chest falls out of it, and an older small hole inside doesn't grow back either.
  `Destruction.settle` then lets the land at the edge notice: water runs in, sand slides, torches fall. With `greatScarsHeal` on, all
  of it grows back, chests with what was in them (`world/Uprooted`, also after a crash).
- **Seen by others:** `Mangekyo.look` carries the rings and the path; `RippleView` bends the air (shader `rinne_ripple`), turns the
  world grey before a great push and leaves only the eyes in colour; `RinneSky` draws the rings over the sky.
- **Trading places** (one eye; `RinneTrade`, `client/rinnegan/TradeView`; crouch + X): what you look at up to 48 blocks off, a ring half a
  heartbeat before, then you stand there and it stands here. The speed belongs to the place: trade with a kunai and you fly on. Three
  in a row, then ten seconds.
- **Doors** (one eye; `RinneDoor`, `RinneDoors`, `DoorPlaces`, `DoorSight`; crouch + Y tap: the last one, hold: the ring of six):
  - *Places:* the other world (`world`: Nether or Overworld), the End (both once you have been there), home, three you keep.
  - *The water:* black until the other side is known. `DoorSight` walks outwards from the other door through everything open (32 blocks)
    and tells the client those blocks once; `DoorScene` builds them into meshes with the light of that world, `DoorRenderer` draws them
    behind the shader `rinne_door`. So it is the real land, but a still picture: nothing moves in it.
  - *Going through:* everybody and everything may (bosses can't), with their speed and their look turned. `DoorCrossing` (client) draws the
    picture round the player until the real land is there: no loading screen, nobody falls.
  - *Ground:* `RinneDoors.before` keeps off a brink; `DoorPlaces.spot` wants five steps of ground before the other door.
- **The Hungry** (`RinneHunger`): X drinks jutsu (and people, hand on them), Y gives it back; too full and it breaks out.
- **Try it:** `door world|end|home|1|2|3`, `keep 1-3`; `/noirm rinnegan give both`, `path`, `stir`, `dream 1-5`, `open`, `rested`, `push 0-1`, `moon`.

## Waits for the answers

The other five paths, the unseen shadows and stars (both), the worn body (grey hair, thin face),
who else has these eyes, how the world treats you, the Eyes screen's page, the handbook chapter, the size and price of a mastered push.

## Rules learned

- Great arts use `Destruction.uproot`, never `erase`: `erase` leaves chests, fires and water hanging in the air.
- A key shared by two systems asks `HiraishinClient.uses(key)` or `PathWheel.PathKeys.ours(key)` first.
- Post shaders are rebuilt on a resource reload (`RippleView.rippleClock`), or a change can't be seen.
- `tools/animgen/gen_anims.py` rewrites 41 files that were tuned by hand later: keep only the new `rinne_*` ones.
- The full suite keeps about 25,000 chunks loaded: `gameTestServer` runs with 7 GB.
- A world with nobody in it stops ticking after 300 ticks, tickets or not: call `ServerLevel.resetEmptyTime()` (`RinneDoor.hold`).
- `RenderLevelStageEvent.AFTER_LEVEL` hands over the lens, not the camera's turn: draw things in the world at `AFTER_WEATHER` or before.
- On the client `hasChunk` always says yes: ask `getChunkSource().getChunk(x, z, FULL, false) != null`.
- Several ticks can pass between two pictures: what must happen before the first step in a new place goes in the tick, not the frame.
- Tests: `RinneganGameTests` (`tools/dev/test.sh rinne`).
