# Senrigan 3: the far view (0.64.0, inside the `senrigan` jar)

The owner's answers: `/mnt/project-files/research/far-view/answers.md` (second round wins), and 2026-12-30: "get some heavy inspiration from
voxy, you can figure it out". Public ideas only (table in [`WAVE_FAR_VIEW.md`](WAVE_FAR_VIEW.md)); our own code. Distant Horizons keeps every world that isn't ours
(`client/far/OtherHorizon` asks it to rest in ours, through its public API).

## What you see
- **16 km** in every direction from the first minute, with a slider (off, 2, 4, 8, 12, 16 km). Real blocks to about 2 km, then the land turns into ink and
  watercolour: fewer tones, paper grain, ink lines along the ridges, layers of haze between them (thicker at dawn, a tint for each land).
- **What you have seen is remembered** as it was: your house, your crater, a burned village. 500 MB a world, then the oldest detail goes first and the rough shape stays.
- **What you haven't seen** comes from the plan of the world: ground, water, trees in their real places. A village you haven't found is only lights and smoke in the haze.
- **The Land of the Mist** is a white wall from outside.
- Near land melts softly over far land. Never a hole.
- **Eyes:** zooming brings detail by itself; the Byakugan looks across the land; the Sharingan sees chakra far away.
- **A living horizon:** wars (flashes, smoke, late thunder; go there and it is real), a pillar of chakra for the greatest powers, every village lit at night,
  signal fires that run over the hills when you are hunted, a drawn bird that brings news.

## How it works
1. **Tiles.** Land is cut into squares of 32x32 columns at levels 0 to 6; a level-L column is 2^L blocks wide. A column is a list of runs (from, to, material, light), so
   bridges, arches and tree tops keep their shape and a tile weighs a few KB. Dark insides (no sky light) count as solid.
2. **Sources.** `PlanSource` makes any tile from the map (`AtlasMap.column`, `Painter`, `Flora`); `Recorder` turns a chunk into columns the moment the client lets go of it;
   `Store` keeps those on disk, one file per 16x16 tiles and level, and passes them up the levels. A tile is the plan with what was seen laid over it.
3. **Mesher.** Merged faces, 8 bytes each: place, size, side, material, light and the number of the cube it belongs to. The graphics card reads them from one big buffer, so
   the whole land is one draw call (needs only OpenGL 3.2; nothing special for old cards).
4. **What is drawn.** A tree of tiles; a tile splits when its columns are larger than so many pixels on the screen ("how fine"). Hidden tiles are skipped with a
   horizon line kept per direction, front to back (works on any card, no reading back). A missing tile is stood in for by its parent; new ones melt in.
5. **Picture.** Drawn into its own buffer with its own depth, right after the sky, then laid under the near world with the ink, haze and lines worked out from that depth. A small
   map of loaded chunks says where near land has taken over.
6. **Budgets:** 512 MB video memory (setting), 2 ms of work per frame at most, builders on low-priority threads that rest when the server is behind.

## Numbers to reach
90 FPS in open land and 75 in a village on the owner's PC (RX 6500 XT); whole 16 km horizon within 30 s of joining; nothing longer than 4 ms on the drawing thread.

## Order
Tiles, plan source, mesher (tests without a screen) → drawing → recorder and store → ink, haze, Mist, lights and smoke → wars, pillars, signal fires, birds → eyes, settings,
shaders → full test, release.

## As built (2026-12-30)
| Part | Where | Worth knowing |
|---|---|---|
| Land from the map | `world/FarLand` on `FarCanvas` | The same `Painter`, `Flora`, `Nooks` and `Relics` that build the world draw on a coarser canvas. Levels 0 to 6 |
| Land as it was seen | `far/FarSeen` (a chunk let go, by `mixin/LandLeftMixin`) → `far/FarStore` (`<world>/senrigan/far/`) | Laid over the plan column by column, passed up every level. Files keep block names, not numbers |
| What a block is from afar | `far/Mats` | Nothing you can walk through counts, except lamps; plants under water are water |
| Faces, card memory, which tiles | `far/Mesher`, `client/far/FarGpu`, `FarTree` | 8 bytes a face; a tile not ready is stood in for by its parent; coarser by itself when memory or speed runs short |
| Picture | `client/far/FarDraw` + `shaders/far/` | After the sky; with a shader pack after the whole level, with the matrices of AFTER_SKY |
| Where near land has taken over | `FarView.near` | A chunk counts when its sections are compiled |
| The Mist's wall | `client/far/MistWall`, `ink.fsh` | A wobbly ring about 1080 m round its capital |
| Horizon | `horizon/Horizon` (server), `client/far/Sights` | Packet `Sight`; NOIRM only says "a great art was used" (`world/GreatPower`) |
| Message bird (since 0.67.0 a real hawk) | NOIRM `living/news/{LetterPost,LetterHawk,LetterItem}`, `client/LetterScreen` | Regional news; only big news fills the screen |

**Tests:** `far/FarGameTests`, `horizon/HorizonGameTests` (`tools/dev/test.sh senrigan_far,senrigan_horizon`).

**Traps:** short grass, ferns and kelp have a big outline but no body: as blocks they were grey cubes on the land and holes in the sea. Clear near water ends where
its floor ends and showed the sky, so the far sea reaches in under it and melts (`land.fsh`). Counts in `FarCanvas` are shorts: a level-6 step holds 262,144 blocks.
Coarse cubes round the sea's height up, so `land.vsh` holds it at 63.

**Not measured:** frames a second on a real graphics card (the test machine draws in software). The numbers above are goals, not results.

## Not in 0.64.0
Multiplayer servers and worlds of the old land have no far view (Distant Horizons still draws there). Tiles behind mountains are not skipped yet.
