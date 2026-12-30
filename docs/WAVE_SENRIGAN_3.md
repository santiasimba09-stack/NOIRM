# Senrigan 3: the far view (0.64.0, inside the `senrigan` jar)

The owner's answers: `/mnt/project-files/research/far-view/answers.md` (second round wins), and 2026-12-30: "get some heavy inspiration from
voxy, you can figure it out". Public ideas only (table in [`WAVE_FAR_VIEW.md`](WAVE_FAR_VIEW.md)); our own code. Distant Horizons keeps every world that isn't ours.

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
