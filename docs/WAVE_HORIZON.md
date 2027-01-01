# Wave: eight times faster, and a far view better than Voxy (0.68.0, protocol still 81)

**Owner (2026-12-31):** everything 8 times better and faster than today, without losing quality; compare Senrigan with Voxy until it wins
in speed and in looks; the land more realistic, building on what exists. Study a lot, plan a lot, then test and apply. No question round.

**Rules for this wave:** every gain is a measured number, before and after, with the same scene; nothing gets uglier (same picture side by
side); a world already begun keeps its land. Voxy is all rights reserved: public ideas and measurements only.

## How we measure (this machine draws in software, so frames per second here mean nothing)

Counted per frame: milliseconds of the render thread's own work, vertices, faces, fragments and megabytes on the card (a counter between the
game and the graphics driver, works for any game, Voxy's too); Java profiles by system; megabytes alive after a clean-up; chunks a second;
seconds from start to the world. Their PC writes its own slow frames to the log.

## Baseline (0.67.0, the real jars with Oculus and Embeddium)

| What | Today | Where it goes |
|---|---|---|
| 20 ninjas fighting, work of the render thread | 30 % of it is our characters | bodies 11 %, clothes 7 %, wounds 7 %, hair 5 %; a quarter of *all* the time is bounds checks while writing corners one number at a time |
| Sky and far land, same scene | 8.5 % + 8 % | the sky's gradient is made anew every frame; the list of far tiles too |
| Land maps in memory | 37 MB each, 7 alive = 260 MB | 18 MB of each is the road planner's scratch paper, never let go; 16 MB are four floats per point |
| Columns kept by each worker | 46 MB | 4096 to a thread on about 75 threads |
| Painted skins, jutsu shapes | 19 + 19 MB | kept in memory after they are on the card |
| Making one map | 65 % is finding roads | a boxed queue; the same answer can come many times faster |
| First frame in a world | 1.7 s (2.4 s on their PC) | eye drawings 33 %, first draws 25 %, far view's start 12 % |
| Ground making | 26 chunks a second here, 70 to 140 on their PC | the game's own ores, geodes and cave plants, put in one try at a time, are 50 %; our land itself 21 %; light 14 % |
| Ticks around a fight (server) | ninjas' own thinking 22 %, asking blocks "are you a fence, a ladder..." 13 % | tag lookups, goats' long jumps, path finding |

## The plan, in order (each step: measure, build, same picture or same land checked, measure again)

**1. Characters** (goal: 8 times less work for each). Corners written straight into the card's buffer in one go (through the speed mod's own
open door when it is there, our own otherwise, the old way when neither fits); body, clothes, wounds and hair of one person in one pass over
the same bones instead of four; parts nobody can see (behind, under full clothes) left out; far people already simpler, and redone only
every few frames beyond 48 blocks.
**2. Land maps** (goal: 260 MB to under 35). Roads found with a plain number queue, scratch paper let go; heights and the rest in two
bytes a point; maps of far squares dropped when nobody asks for them. Roads and land of worlds already begun stay the same to the block.
**3. Making land** (goal: 4 times or more; 8 is the dream). Ores, stone pockets and cave dressing laid by our own builder straight into the
chunk, same amounts and heights as today; light started only once; fewer half-made chunks waiting while "prepare this world" runs.
Only new chunks change, and only where single ores sit.
**4. Memory for the rest** (goal: half of today's in all). Skins and jutsu shapes let go once they are on the card, columns kept in one small
shared store.
**5. Starting** (goal: no frame over 0.3 s). Drawings, programs and skins readied while the loading screen shows.
**6. Server ticks.** Block questions answered from a small table; ninjas far from anyone think less often; far animals rest.
**7. The far view against Voxy.** Same land, same place, same distance, same counter. Then: finer steps near (today 4 pixels), no flecks or pale trees
beside shader packs, smooth change between sizes, hidden land left out before it reaches the card.
**8. The land itself.** Judged from pictures first: valleys, cliffs, river banks, forests' edges, beaches, snow lines. Only for new worlds
or unseen land.

# As built (0.68.0)

## Before and after (same machine, same scene, real jars)

| What | 0.67.0 | 0.68.0 | |
|---|---|---|---|
| Drawing one ninja close up | 438 µs | about 295 µs | 1.5 to 1.7 times |
| Drawing one ninja beyond 14 blocks | 438 µs | 137 to 160 µs | 2.7 to 3.2 times |
| Sky and edge of far land, share of a frame | 28 % + 9 % | 4.5 % + 1 % | about 6 to 9 times |
| One land map with its roads | 7.0 s | 2.6 s (the new land: 3.1 to 3.6) | 2.7 times |
| Making land, 4,225 chunks on a server | 55.9 s, 136 s of processor | 30.4 s, 95 s of processor | 1.8 times |
| ... our own builder alone | | 2,000 chunks a second on 4 threads | |
| Memory alive in the same world, all in all | 955 MB | 746 MB | |
| ... our part of it | about 250 MB | about 55 MB | 4.5 times |
| Longest frame while a world opens | 2.1 s | 0.4 to 0.7 s | 3 to 5 times |
| Land already on disk, read for the far view | not done | 2,300 to 3,260 chunks a second | |

So 8 times was reached for the far view and the sky, not for everything: a ninja close up and making land are 1.5 to 2 times. What is left there is
mostly Minecraft's own (light, saving, chunk steps taken one by one) or the look itself. **Frames a second on a real card are still not measured**
(this machine draws in software): that number has to come from the owner's PC.

## Against Voxy (0.2.16 on Minecraft 1.21.11, both on the same vanilla land, 2 km, 2 pixels a step, 1280x720, three views A, B, C)

| | Senrigan | Voxy |
|---|---|---|
| Corners drawn in a frame | 1.35 / 1.77 / 0.82 million | 10.9 / 7.6 / 4.6 million |
| A whole frame (software drawing) | 123 / 168 / 112 ms | 572 / 461 / 359 ms |
| Memory on the card | 242 to 270 MB | 738 to 804 MB |
| On disk for the same land | about 40 MB | 506 MB |
| Reading land that exists | 2,300 to 3,260 chunks a second | about 480 |

Voxy still shows more: vines, tall grass and flowers far out, holes in far leaves, slightly finer shapes. Ours has snow on far trees, ice, land
nobody has visited yet, shader packs, and runs on Forge 1.20.1.

## What does it, and the traps

- **`client/speed/Corners`**: a model's corners go to the buffer in one piece, through Sodium's door if there is one. **`Sheet`**: clothes, hair and ornaments on
  shared pictures, so they go along in one batch. **`Mould`**: who stands beyond 14 blocks is worked out every 24, 45 or 90 ms and moved along in
  between; never in the shadow pass. **`Tailor` / `Early`**: a newcomer's skin, clothes and hair are made on two threads and sent to the card a few a frame.
- **`atlas/Planner`**: the road finder with a number queue. Maps of squares nobody asks for are dropped and made again the same.
- **Two makes of land** (`Atlas.make`, `AtlasMap.of(seed, make)`): worlds begun before 0.68.0 keep make 1 to the block (`LandMakingGameTests.oldWorldsGoOnAsTheyBegan`
  watches it); the world type now names `senrigan:land2` as its settings, and that is all that tells them apart. Another change of the land needs a make 3.
- **Make 2** (`Carver`): mountains worn by water, river plains, lakes along their rivers, ragged coasts, beaches by distance from the water (30 to 64 blocks), a
  belt of stones under the snow line, peaks up to about 460, frozen lakes.
- **Drawing a chunk** (`Builder`, `Canvas`, `Ink`, `Packer`): blocks are small numbers until the end. Arrays of blocks were far slower inside a server than in
  a test alone, because the memory keeper notes every write of a reference; numbers cost nothing. Rock without a cave near is filled four blocks at a time.
- **`Veins`, `Sculk`, `Lean`**: ores and sculk are laid by us, as many as Minecraft's, and its own are taken off the list. Minecraft's sculk spreads block by
  block and was a sixth of all the work. `Sculk.creep` goes over an ancient city's bricks after it is built. On make 2 the deep dark lies only under three regions in ten.
- **`Ahead.village`**: a town within 800 blocks is made whole before the strip ahead of the walker.
- **`far/FarReader`, `FarDisk`**: land the game has on disk is read for the far view, in any world, also an old or a vanilla one. Chunks without light yet are not remembered.
- Measuring: a server with Chunky has to forget its last task (`config/chunky`), or it does nothing and looks endlessly fast.

**Left for another time:** geodes, freezing and glow lichen laid by us (about 7 % of making land), saving with lighter packing (IO 15 s of 95), hair with fewer corners between 5 and 10
blocks, a speed test on the owner's PC.
