# Wave: eight times faster, and a far view better than Voxy (planned 0.68.0 / protocol 82)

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

**Open numbers to fill in:** Voxy's memory, work per frame, first-sight time and picture at 2 km.
