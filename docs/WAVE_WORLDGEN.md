# Wave: NOIRM world generation (owner, 2026-12-02)

**Priority:** the owner's top priority, ahead of masters parts 2 and 3. Split across two sessions:
- **WG-1:** the engine, lands, biomes, borders, settlements, roads, and Mount Myōboku as the first sage land.
- **WG-2:** the canon places, the other sage lands, ruins and battlefields.

## The owner's request
"Continue with the integration of Mount Myōboku and a custom world-gen engine just for our mod: villages more
frequent, structures better placed, biomes, as many canon things of the Naruto universe as possible in our own
world gen. If you think it's pertinent to add more structures, sanctuaries, etc., add them."

## The owner's answers
- **A NOIRM world type.** A new world preset with our own generator, chosen **by default** on the Create World
  screen (vanilla types stay selectable). Normal Minecraft worlds keep today's vanilla-plus behaviour.
- **Fully procedural lands.** The world is divided into lands; each great land's kind is generated differently
  every world (not a fixed canon map).
- **Scale:** a great land is about **4,000 blocks** across.
- **Single jar:** no library mods such as TerraBlender; we build it ourselves.
- **New biomes:**
  - **Land of Fire forests:** lush, tall broadleaf forests, giant trees, rivers, cliffs.
  - **Wind desert canyons:** huge dune seas, red-orange canyon mazes, mesas.
  - **Water mist isles:** fog-covered archipelagos and lakes.
  - **Lightning peaks:** jagged thunder mountains with storms.
  - **Earth rock wastes:** stony badlands, rock spires, boulder fields.
- **Vanilla, mixed in with ours dominating:**
  - our lands are mostly our biomes, with some vanilla biomes blended in for variety;
  - vanilla villages are removed (ninja towns replace them);
  - caves, ores, mineshafts, strongholds and the End portal **stay**, so normal progression still works.
- **Borders:** mixed and natural: mountain ranges, rivers, seas, and small neutral lands between great nations,
  with **border outposts and checkpoints** on roads.
- **Settlements:**
  - planned per land: **one matching hidden village per great land** (Fire → Leaf-style, Wind → Sand-style,
    Water → Mist-style, Lightning → Cloud-style, Earth → Stone-style; we already have the six looks), placed in a
    fitting spot;
  - several towns and many outposts per land;
  - all linked by **dirt roads and bridges**, with travellers and patrols walking the roads.
- **Terrain:** dramatic but walkable: big cliffs, tall rock spires, deep canyons and giant trees, with plenty of
  open land for villages and fights. Ninja wall-running makes cliffs fun.
- **Canon places the owner picked:**
  - the **Forest of Death** (a fenced, huge, dark forest arena with giant trees and beasts) and Leaf-style
    **training grounds** (logs, memorial stone);
  - **Uzushio ruins:** the destroyed whirlpool village on an island ringed by whirlpools, with sealing-scroll loot
    and Uzumaki lore;
  - the three sage lands, **rare but several of each**:
    - **Mount Myōboku** (toads): see the full description in `docs/WAVE_MASTERS.md`, "The owner's answers to the
      expanded design" item 4: giant leaf plants on curved stalks, red giant mushrooms, curved horn-shaped
      sandstone pillars and arches, big lakes, tall thin waterfalls; huge but rare; toads very rare;
    - **Ryūchi Cave** (snakes): a dark cave system;
    - **Shikkotsu Forest** (slugs): a damp forest of giant mushrooms;
  - **Tanzaku Town, hot-spring towns, gambling dens:** bigger civilian towns with a castle, gambling halls and hot
    springs (where Tsunade and Jiraiya hang out; tie into the masters wave).
- **Ruins and battlefields:**
  - **war battlefields:** scarred land with craters, broken weapons stuck in the ground, jutsu remains (ice, burnt
    earth), restless rogue ninjas, loot;
  - **ruined forts and villages:** abandoned shinobi forts and destroyed villages with sealed vaults and scrolls;
  - **abandoned labs:** Orochimaru-style hidden laboratories (they tie into his master arc).
- **Not requested** (don't build unless asked): fast travel, a world map screen, the Valley of the End, the Land
  of Waves bridge, Akatsuki-style hideouts, the Land of Iron / Rain / Kiri-mist lands.

## Technical notes for the builder
- **Today:** villages are structures (`world/village`, `NinjaVillageStructure`, `VillageKind` with maxSlope) placed
  by structure sets (spacing). v0.7 doubled the slope limits and tightened spacing. The capital (hidden village) is
  built from per-chunk wards.
- **The NOIRM world type** needs:
  - a world preset (`data/noirm/worldgen/world_preset/`) set as the default (Forge allows a default world type via
    config or `level-type`);
  - a custom `BiomeSource` that lays out lands (a Voronoi or cellular land map, about 4,000-block cells, each with a
    land kind, neutral strips and border features), with biomes inside each land from our biome set plus some
    vanilla;
  - a noise-settings setup for "dramatic but walkable" terrain (density functions per land kind);
  - a **settlement planner**: one hidden village per great land at a fitting site, towns and outposts by rules,
    and a road graph between them (roads carved as surface features along paths), with bridges over rivers and
    border checkpoints;
  - travellers and patrols on roads (reuse the wild-ninja and village NPC systems).
- **Performance and determinism:** everything is seeded by the world seed and computed on demand per region, never
  by scanning the whole world. Cache land and road data per region.
- **New worlds only.** Existing worlds keep working.
- **Skills:** `village-worldgen`, `noirm-ref-place` (canon places), `game-tests` (worldgen tests on fresh worlds;
  move stale `run/world` aside), `add-config-option`, `add-entity` (toads etc.).

---
## The owner's instruction for after this round (2026-12-02)
When the current three waves are finished (world gen part 1, masters part 1, and the combat wave), the orchestrator
does a **process review**:
- **What to look at:** how we could be better, faster and cheaper; bottlenecks and things slowing us down; things
  that would speed us up; token optimisation.
- **Research:** look into these, always applied to this mod and our setup (cloud sessions, helpers, GitHub CI, the
  Forge game tests, the owner testing builds).
- **New skills:** write skills for repeated tasks that could have been done faster, cheaper or better.
- **Deliver:** the feedback to the owner, and apply the improvements.
