# Senrigan 1: speed, fights that stay above ground, ninja running (0.61.0)

The first of the three Senrigan releases (plan and owner's words: [`WAVE_FAR_VIEW.md`](WAVE_FAR_VIEW.md)). All of it is inside NOIRM: no second jar yet, no packet change.
The owner: "a big optimization to all without losing much quality"; "fights with big jutsu just go underground until one dies and the terrain regenerates on top of
it drowning you"; "i dont quite like the terrain regen, maybe it softens a bit and grass grows on it"; Leaf to Sand in about 20 minutes.
Their computer: 6 cores, a 4 GB graphics card, 129 mods, 4 GB given to the game. Goal: 90 frames in open land, 75 in a village, never under 60 with 20 ninjas.

## The ground (`world/ground`, `world/Destruction`)
- `Craters`: a hole is at most 2 blocks deep, 4 for a very strong blow, counted from the land **before the fight** (`GroundMemory`), so holes never add up to a shaft.
  What can't go down goes sideways; too hard a block passes its share to its neighbours. Cracks, raised slabs, furrows and rubble by kind of jutsu.
  The block they turn into is `torn_earth`. Only the great arts (`Destruction#great`) dig a pit.
- **Scars stay.** Grass covers them after `world.scarGrassDays` (3 since 0.67.0, then flowers), edges soften after `world.scarSoftDays` (24), only while nobody is near. This includes villages and the
  player's own builds (their answer 17: "break like the rest"). `world.scarsStay = false` brings the old regrowth back; then the ground lifts whoever stands in it.
- Tests: `GroundGameTests`.

## Running like a ninja (`movement/NinjaRun`, `movement/Leap`, `client/NinjaRunClient`)
- Hold sprint for 2 s outside a fight. Speed grows with the speed stat (a beginner about 10 blocks a second, a strong ninja 18 to 20). Full speed costs stamina; tired, you cruise and catch
  your breath. Any hit ends it. A jump is helped onto the next branch, roof or ledge in front of you. Crew, hounds and toads keep up in formation.
- At the edge of the land that is ready it slows down softly. `world.ninjaRun`, `world.ninjaRunSpeed`. Tests: `NinjaRunGameTests`.

## No waiting for land (`world/Land`, `living/origin/Birthplace`)
- `hasChunkAt` says yes while a chunk is still being made, and the next read then **waits** for it. Ask `Land.ready` / `Land.top` instead: they never wait. 36 files changed.
- The place a new character starts at is chosen and made while the creator is open. Before: one freeze of 4 s; now none.
- The surface rules of the lands check depth and height before the biome (`tools/landgen/gen_lands.py`): 289 chunks in 14.7 s instead of 20.7 (plain Minecraft 13.2).

## Drawing less (`client/speed`)
- `Speed.simple`: ninjas beyond the level's distance (24 / 32 / 40 / 72 blocks; more when you zoom or they are huge) use a still cloth sheet, 14 hair locks and no second skins:
  4218 to 1251 corners, 68 to 36 µs each. **Within 24 blocks nobody ever changes.** Layers ask `Drawing.simple()`.
- `Unseen` + `speed/Sight`: people wholly behind walls aren't drawn. Off for spectators, open eyes and whoever glows.
- `SmokeColumns`: a chimney is one light column instead of hundreds of particles, and shows from farther away.
- When the picture falls under 60, things give way in this order: far ninjas' detail, far sparks, rubble. Never your jutsu, never the number of ninjas.

## Small speed ideas, our own code (each steps back when the mod that does it is there: `speed/OtherMods`)
| Ours | Idea from | What it does |
|---|---|---|
| `QuickStart` | Fastload | Your own world opens with 25 chunks ready, not 441 (8 s instead of 37 for a new world here); the rest follows ring by ring after 35 s |
| `Rest` | Dynamic FPS | 20 frames in another window, 5 minimised; threads that make land run behind the picture while you play |
| `Saving` | Fast Async World Save | The five-minute sweep is left to the game's own slow saving while ticks have time; leaving the world saves all |
| `OrbClumps` | Clumps | Experience drops join; every point is kept |
| `Unseen` | Entity Culling | above |

Not done, on purpose: BadOptimizations (its light table saves next to nothing here), ImmediatelyFast, Flerovium, Better FPS Distance, Chunk Sending and the graphics memory fix.
They work deep in the drawing code, are good at it, and run beside NOIRM; keep them. Villagers that think slower: a village with 19 ninjas costs the world 8 of 50 ms, so nothing to win.
The "prepare this world" button and land made ahead of you come with the new world (release 2).

## The speed page (`/noirm speed`)
- `speed/SlowWatch` costs nothing until a tick or a frame has taken 70 ms (and 2.5 times the usual); then a small thread looks every 8 ms at what is running. `Causes` turns that into
  words (`speed.noirm.cause.*`, tips `speed.noirm.tip.*`). From 400 ms it also writes one line to the log: "Slow tick: ...".
- `SpeedTest`: twenty ninjas who exist only on your screen, one turn of the view for each level, dearest first; the dearest that keeps 75 frames (45 in its worst twentieth) is yours.
  Offered once in chat after three quiet minutes.
- Settings: `config/noirm-client.toml`, everything that starts with `speed`. Tests: `SpeedGameTests`.

## Learned
- On a client the height "without leaves" is always the bottom of the world (the server doesn't send it): use `client/Underfoot`.
- The start to the menu is mostly Minecraft and the other mods; NOIRM's own share is about 2 s of 18 on a warm disk.
- Two writes to a config file right after each other can be read half-finished and set back to defaults: `SpeedSettings` writes one at a time.
- Checked in the real game with Embeddium, Oculus, Entity Culling, ModernFix, FerriteCore, Radium, BadOptimizations, Flerovium and ImmediatelyFast, with Complementary Reimagined and MakeUp.
