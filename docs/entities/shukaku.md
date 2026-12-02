# Shukaku, the One-Tail (shukaku)

Step 1 brief (skill `noirm-entity-design`). It is the look and behaviour of beast #1 (`TailedBeast` with 1 tail);
the zoglin placeholder stays for beasts 2–9.

## Source anchors
Checked 2026-11-26 on Narutopedia ([One-Tailed Shukaku](https://naruto.fandom.com/wiki/One-Tailed_Shukaku),
[Drilling Air Bullet](https://naruto.fandom.com/wiki/Drilling_Air_Bullet)). Chapter numbers: sources disagree (134 or 135
for the full debut, Gaara vs Naruto and Gamabunta), so **unverified**.

| Anchor | Source | Status | In the model |
|---|---|---|---|
| A tanuki (raccoon dog) with a huge round belly | Narutopedia, Appearance | verified | ✓ belly + chest are the biggest masses |
| Hunched and top-heavy, moving on all fours like a gorilla; long thick arms; short hind legs; rears up only to roar or swipe | owner's reference images (manga colour, anime, 3D render, figure), 2026-11-26 | owner | ✓ quadruped rig |
| Sandy-brown body | Narutopedia | verified | ✓ base `#C9A46A` (pushed down a step) |
| Cursed-seal markings over face, body and tail: black in the manga, dark blue in the anime | Narutopedia | verified | ✓ indigo-black `#2A2F55` (between the two) |
| Black sclera, yellow iris, black four-pointed star pupil with four dots around it | Narutopedia | verified | ✓ painted at full texel density, glowing |
| Dark patches around small, mean eyes | Narutopedia art; owner's references | verified look | ✓ filled black patches |
| A jagged, concave mouth with no tongue | Narutopedia | verified | ✓ zig-zag teeth, dark inside, no tongue |
| One enormous tail, as big as the body, rising from the lower back and arching up and forward over the back, made of layered sand plates each with a dark mark | Narutopedia; owner's references | verified + owner | ✓ 7 segments, 3 plates each |
| Markings: curling swirls, flame streaks, "comma" spirals, stripes across arms/legs/belly, spirals on shoulders and forehead; black eye patches | owner's references | owner | ✓ painted as 3D functions |
| Skin like packed sand or sandstone; sand pours off it | owner's references | owner | ✓ speckled grain, sand particles |
| Personality: proud ("ore-sama"), short-tempered, juvenile, bloodthirsty, loud | Narutopedia, Personality | verified | moods + idle |
| Drilling Air Bullet: pounds its belly, the pressure fires a ball of wind from its mouth; repeated drums fire several | Narutopedia, Drilling Air Bullet | verified | ✓ the `drum` action → `futon/vacuum_bullets` |
| Wind + sand; sand bullets with Gaara's sand | Narutopedia | verified | sand particles, wind affinity |
| Size: towers over trees, matches Gamabunta | manga (Gaara vs Naruto) | verified look, no number | configurable scale |
| Jinchūriki: Gaara (Sunagakure) | Narutopedia | verified | (existing jinchūriki system) |

Manga vs anime: markings black (manga) vs dark blue (anime); we use a deep indigo-black so both read.

## Role
Beast (tailed beast #1, tier 1). Fought, subdued and sealed through the existing beast systems
(`/noirm beast spawn 1`, the One-Tail spawn egg, Sealing Scroll). No boss phases (it already has the subdue stage).

## Bone tree (pixels; y up, front -z, pivots at the real joints)
```
root (0,0,0)
  body (0,15,7)              pivots over the hind legs: +x rears the front up (roar, swipe, belly drum)
    belly (0,15,-2)          breathing scale
    chest (0,26,-6)          shoulders and hump: top-heavy
      head (0,26,-16)        low, sunk between the shoulders
        jaw (0,21.5,-21)     hinge at the back of a very wide mouth
        brow (0,30,-26)      angry: down
        eye_l / eye_r        flat panels on the face (painted, alpha almond)
        lid_l / lid_r        rest above the eye, slide down to blink
        ear_l (-6.5,31,-19.5) → ear_l_tip ; ear_r mirrored (short, pointed, set to the sides)
      arm_l (-11,28,-10) → forearm_l (-11.5,16,-10) → hand_l (-11.5,3.5,-10.5) + 5 claws ; arm_r mirrored (front legs)
    tail1 (0,16,12) → tail2 … tail7   each 6 px long, ~10 % thinner, core + top/left/right plates
  leg_l (-7.5,15,8) → shin_l (-8,7,9) → foot_l (-8,2.5,8) + 4 toe claws ; leg_r mirrored (under root, so rearing keeps them planted)
```
34 bones, 83 cubes (budget: ≤ 60 bones / 250 cubes).

## Silhouette
- Front: a wide gorilla stance: two thick arms planted like pillars, a low head between big shoulders, a gaping
  jagged mouth, small ears to the sides, the plated tail fanning up behind the shoulders.
- Side: low head, high shoulders sloping down to short haunches, the belly slung low, the tail rising straight up from
  the hips and arching forward over the back like a fan of stacked slabs.
- Top: broad shoulders, a round body, the tail covering the back.
Readable from the shadow alone: the hunch + the huge arched tail.

## Size
Authored about 3 blocks long and 2.4 tall at the shoulders (the tail arch higher). Hitbox 1.35 × 2.3 blocks ×
`creatures.shukakuScale` (default 1.3 → 1.75 × 3.0; min 0.5, max 4). Canon Shukaku is building-sized; the default stays
partner-sized for the arena fights the beast system was tuned for. Above about 6 blocks it would need multi-part
hitboxes (not done yet; open question).

## Palette (hex)
| Material | ink | shadow | base | light | highlight |
|---|---|---|---|---|---|
| sand skin | `#2A1C14` | `#8E6A45` | `#C9A46A` | `#E2C48C` | `#F2E2BC` |
| belly (lighter) | `#2A1C14` | `#A4825A` | `#D9BC86` | `#ECD6A6` | `#F6EACA` |
| tail plates (sandstone) | `#241812` | `#7E5E3E` | `#B8935E` | `#D6B47E` | `#EAD3A4` |
| seal markings | `#14162A` | `#1E2240` | `#2A2F55` | `#3B4373` | – |
| mouth inside | `#140A0A` | `#2A1212` | `#3A1818` | – | – |
| teeth / claws | `#3A3226` | `#BDB49A` | `#E6E0CC` | `#F8F4E8` | – |
| eyes | sclera `#0E0C10`, iris `#E8C030`, iris light `#FFE680`, pupil `#0E0C10` | | | | |
| glow | iris `#FFD84A` (eyes only) | | | | |

## Personality
Proud, loud, short-tempered, bloodthirsty, childish: a wild, cackling beast.

## Moods
| mood | posture | speed | breath | eyes | enter / exit |
|---|---|---|---|---|---|
| calm | on all fours, head level, tail arched, ears relaxed | 1.0 | slow (0.25 Hz) | open, half-lid now and then | no target and no player within 12 blocks for 30 s |
| alert | front raised a little, head up, ears forward, tail raised | 1.0 | 0.35 Hz | wide | a player within 12 blocks, or a target |
| angry | front dipped, head low, brow down, ears back, jaw ajar, tail stiff | 1.15 | fast (0.6 Hz) | narrowed | it was hurt in the last 3 s, or its target is in reach + 3 |
| manic | head up, jaw open in a grin, tail whipping, cackles | 1.2 | fast | wide | its target is below 30 % health (Shukaku smells blood) |
| tired | head hanging, tail drooping, ears drooping | 0.75 | deep, slow | heavy-lidded | below 35 % health |
| subdued | lying on its side, eyes shut, tail limp | 0 | very slow | closed | the existing subdue (10 % health) |
Each mood holds at least 30 ticks before it can change.

## Idle life
| action | how often | bones |
|---|---|---|
| breathing (2 waves, 1 : 0.37) | always | belly, chest |
| blink (sometimes double) | every 2–6 s, seeded per beast | lid_l, lid_r |
| ear flick | every 3–8 s, one ear | ear_l/_r, tips |
| tail sway + curl springs | always | tail1–6 |
| sniff the ground (head low, quick sniffs, sweeping) | 10–25 s | head, chest, ears |
| shake off sand like a wet dog (sand burst) | 20–40 s | body, head, chest, ears |
| cackle (half rears, jaw flapping, arms flailing) | 20–40 s | body, head, jaw, belly, arms |
| yawn → shakes it off (it hates sleep) | 30–60 s | jaw, head, lids |
| look around | 10–20 s (vanilla goal) | neck/head/eyes split |

## Reactions
- Looks at the nearest player (vanilla look goal), its target in a fight; the angle splits chest 25 % / head 75 %, eased.
- Hurt: a slow rock away from the hit and a head jerk, eyes shut briefly (it is big).
- Death: tips over backwards with a chakra burst (existing).
- Intimidation when it turns angry: it crouches, then rears onto its hind legs, arms wide, mouth gaping (the roar).

## Effects
- Emissive: the yellow irises (`shukaku_glow.png`), brighter when angry or manic, off when subdued.
- Aura: sand dusting off it (tan dust) instead of the orange beast dust, denser when angry; sand pouring while it
  moves, swipes and shakes; a sand cloud when it lands.
- Summon/dismiss: it spawns with a sand-coloured smoke poof and a scale-in (0.6 → 1.05 → 1.0 over 8 ticks).

## Attacks & AI
- Movement (owner: "feel like a beast"): it walks on all fours (diagonal pairs), prowls in a circle around its prey
  while its claws recover, then charges at a gallop (1.6× speed).
- Existing beast style: claws and slam (wind-ups from `BeastFightGoal`); on screen it rears up, raises one claw high
  and rakes down. And the Tailed Beast Ball.
- Signature: **Drilling Air Bullet**. At 5–20 blocks it stops, drums its belly twice (14-tick wind-up the player can
  read and hear), then fires `futon/vacuum_bullets` (three wind bullets, charge 1.5). It rears up onto its hind legs to drum.
  Shukaku has wind affinity.

## Open questions for the owner
1. Default size: partner-sized (scale 1.3, about 3 blocks tall and 4 long) or canon-giant (needs multi-part hitboxes)?
2. Markings: indigo-black (our mix) or pure manga black or anime blue?
3. Should Shukaku talk ("ore-sama" taunts in chat) when it turns manic?
4. Sand moves: a sand-wave or sand-bullet attack next?

## Giant form (owner, 2026-12-02: "a big Shukaku, like 60 blocks tall")
No canon height exists (sources only say it matched Gamabunta, whose Part II profile lists 17 m), so the owner's 60
blocks is the spec. By default (`creatures.shukakuSize` = 22) the One-Tail is the giant; below 6 it is the partner-sized
prototype (the old `creatures.shukakuScale` key was renamed so saved 1.3 values don't hide the giant).

**Its own model** (`shukaku_giant.bbmodel`, `tools/beastgen/gen_shukaku_giant.py`, painted with the shared
`tools/beastgen/beastkit.py`). The owner's second set of references (statue, anime art, figures, renders) set the body form:
- a huge **round egg of a body**: a ball of a belly almost on the ground with a radiating sunburst of navy lines, an
  arched back and a hunched chest rising out of it;
- a **small head** sunk between broad shoulders, poking forward a little; an **almost flat face** (owner: "his face is
  supposed to be almost flat") with the wide mouth opening right in it, jagged diamond teeth top and bottom, a small flat
  nose, small eyes in black patches with a dark stripe back to each ear, pointed ears swept back with dark tips;
- **long, muscular arms** (bicep, triceps and forearm bulges) bent at the elbow, reaching the ground in front, big hands
  with four long finger-like claws (tapering, curled digits fanning out, dark points) and a thumb; short haunches bulging from the belly's sides, clawed feet poking out;
- a **tail as big as the body**: 12 segments that rise tall behind and curl forward over the back, fanning wide in the
  middle, covered in staggered rows of big pointed leaf-shaped scales (cut-out cards), each with an eye-shaped navy oval;
- thin flowing navy **vein lines** everywhere instead of blobs.
Round masses are stacks of slices (three cubes each: wide, deep, and one turned 45°) shaded from the ellipsoid's own
normal, so they read as one smooth body; the file stores each mass's shape (`noirm_form`) so the game lights it with smooth
normals too. 39 bones, 663 cubes, a 1920 px sheet (big plain masses painted at lower density).
Authored 7.17 blocks tall; drawn at 22 × 2.76 / 7.17 ≈ 8.5 so it stands 60 blocks.

**Behaviour** (`entity/BeastGiant`):
- no pathfinding (nothing that size fits a path): it walks straight, turning 2.5° a tick, its paws following the ground's
  height over hills;
- it tramples trees and plants (terrain rules + mobGriefing; they grow back);
- each footfall is a camera quake, sand and a thud; when angry it stomps what's under its paws;
- a boss bar, 6× health (900; vanilla caps health at 1024), sees 96 blocks, can't be knocked back or pushed.

Fights:
- **claw slam**: rears and raises a paw for 26 ticks, then slams where you stood when it raised it. Run out from under
  it. The ground cracks.
- **Drilling Air Bullet**: drums its belly, then three wind balls fly from its mouth to where you were, bursting in craters.
- Its actions play at 0.6× speed: weight.

**Tail** (owner: "move around like a real tail, in any direction"): it wanders side to side and up and down on seeded
paths at a mood-set pace (lazy when calm, lashing when angry). Waves travel down it as S-curves, springs carry the motion
to the tip, it twists a little, the tip flicks now and then, and it streams back in a charge.

Not done yet (follow-ups): multi-part hitboxes (one big box for now), sand attacks, the giant's own taunts; check in game
whether the silhouette outline still steps on the sliced masses now that they have smooth normals (if so, turn it off
for the giant: `OUTLINE_PX` path in `ShukakuRenderer`).

## Reference sheet (giant, 2026-12-02; skill noirm-reference-reading)
Five references (local in `refs/shukaku/`, never committed). The owner's angle notes are in `refs/shukaku/views.md`.
| # | Source | Camera (refcompare view) | Pose | Trust |
|---|---|---|---|---|
| 01 | official-style colour art | 3/4 from its left-front, a little above (50:10) | crouched, mouth agape, near arm to the ground | high |
| 02 | anime still | front, slightly low (0:-5) | standing, tail arcing over and away to its right | high: the only uncropped front |
| 03 | anime still | front, turned a little (-25:5) | hunched, arm forward (cropped) | medium |
| 04 | anime still | side, facing image-right, low (-70:-5) | arm raised, body twisted | arm and tail proportions |
| 05 | anime still | front, level (0:0) | hunched, arms down (cropped) | medium |

Measurements (H = body height without the tail, W = body width, h = head width):
| Ratio | 01 | 02 | 03 | 04 | 05 | Consensus |
|---|---|---|---|---|---|---|
| W ÷ H (front) | - | 1.2-1.3 | cropped | - | > 1.5 (cropped, close) | **1.2** |
| h ÷ W | - | 0.26 | small | - | ≤ 0.18 | **0.22** |
| head top below the body's top, ÷ H | head under the dome | 0.21 | below the hump | below the shoulder | 0.2 | **0.2** |
| head centre height ÷ H | 0.6 | 0.62 | - | 0.6 | - | **0.6** |
| face profile | flat, mouth agape | flat | flat | flat, jagged mouth | flat | **flat, no snout** |
| ear size ÷ h | - | - | 0.3 | - | 0.32 | **0.3** (blue, upper corners) |
| arm thickness ÷ H | 0.25 | merged in the dome's sides | 0.28 | 0.28 | 0.28 | **0.27** |
| arm length (shoulder to wrist) ÷ H | - | - | - | 0.78 | - | **0.75** |
| belly ball diameter ÷ H | 0.65 | 0.6 | - | - | - | **0.65** |
| tail length ÷ W | fan (foreshortened) | 2.6 | - | > 2 | - | **2.6** |
| tail thickness ÷ W | - | 0.22 | - | 0.25 (root) | - | **0.22**, even, tapering only at the tip |
| tail arc top above the body's top, ÷ H | - | 0.6 | - | 0.4 | - | **0.6** |

Must match (most identity first):
1. a **dome silhouette** about 1.2× wider than tall, with the shoulders and back rising above the head;
2. a **long tail** (2.6 W) of even thickness rising from behind and arcing high over the body (its top 0.6 H above), then
   trailing away to one side;
3. a **small head** (h = 0.22 W) set into the upper front of the dome with no neck, and a **flat face**;
4. **thick arms** (0.27 H across, 0.75 H long) merging into the dome's sides;
5. the face: a black mask round yellow eyes, blue triangular marks above them, blue-lined ears (0.3 h) at the head's
   upper corners, a wide jagged mouth low on the face that opens very wide;
6. a big belly ball (0.65 H) with the radiating lines;
7. hands with long finger-like claws; hind feet poking out under the belly.

Conflicts:
- 01 (art) shows the tail as a compact fan. The stills show a long arcing tail; 01 is foreshortened toward the camera,
  so the stills win.
- Markings differ by era (flame streaks in 02/04, curly swirls in 03/05): use a mix.

Unknowns for the owner:
- Does "60 blocks tall" mean the body or the top of the tail's arc?
- At rest, does the tail trail to one side as in 02, or arc symmetrically over the back?

Owner's answers at the first blockout check (2026-12-02):
- the width is right;
- the arms were too straight: they should be bigger and muscular, bent, with real hands with curved, spread claw fingers;
- copy the wide swing at the tail's base, and make the tail much bigger: now 3.2 W long, 0.3 W thick, rising higher;
- 60 blocks = the **body's** height, and the tail reaches higher above it;
- map the parts in the images first, then build to the map and compare (new skill `noirm-ref-part-map`, tool
  `tools/models/refmap.py`; the maps are in `refs/shukaku/*.map.json`, local).

Second blockout: muscular bent arms, hands with spread curved fingers, a bigger tail swinging out low on its left.
The part-by-part compare is within about 0.1 body heights on the neutral views, except what the poses explain (the
raised arm in 04, the tail's swing) and the belly in 02, which the trees hide.

## Blockout check 2 and the build (owner, 2026-12-02)
- "The arms look awesome"; the claws must spread from a palm, not one point → a palm cube with a knuckle per finger,
  the fingers fanning out and curling down. The tail "should be thicker, just that" → radius 0.2 × body width.
  "Else, it's great": the detailed model reuses the blockout's shapes exactly (`gen_shukaku_giant.py` imports
  `blockout_shukaku_giant.py`) and only adds paint and small parts (teeth, nose, scales, claws).
- Tail motion: "if he goes forward, it should kind of lean back a bit" → the tail leans against his speed in his own
  frame (forward, sideways, up/down), the springs carry it down the tail, and it swings past rest when he stops.
- In game the body (feet to the top of the back) is 60 blocks at size 22; the claw tips sink a few blocks into the
  ground (the fingers curl below the feet), which reads as gripping the earth at that size.
