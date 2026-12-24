# NOIRM art style (owner's direction, 2026-10-22)

Our own designs, drawn by our generator scripts (`tools/skingen/`, `tools/gear/`, `tools/goregen/`).
Textures are **HD at 4×** (256×256 for the 64×64 skin layout, 256×128 for armor). The owner shared
reference images (kept outside the repo; they're other people's art, for mood only: never copy,
trace or sample them).

## The mood: "raw and tough"
- **Ink first.** High contrast: deep near-black shadows, hard light edges, few mid-tones. Shapes read
  from far away by their dark/light pattern.
- **Outlines on what matters (owner, 2026-11-30).** Ink the features (eyes, mouth, fur tufts, claws, markings) and
  the silhouette, never every cube or voxel edge, and not so much that a model looks rough. Creatures: skill
  `noirm-entity-textures`, section 2.
- **Raw texture.** Gritty grain, ink scratches, dry-brush streaks and splatter instead of smooth
  gradients. Edges a little rough, never airbrushed.
- **Anatomy that cuts.** Muscle groups carved with hard shadows (chest, abs, shoulders, forearms),
  tendons and veins as thin dark lines. Lean and wiry rather than bulky.
- **Palette:** ash blacks and greys, bone/off-white highlights, desaturated skin tones, and **blood
  red** as the accent (seals, trims, blood, eyes). Chakra blue/green only for chakra effects.
- **Faces:** sharp, intense eyes, strong brows, a **soft** jaw (owner, 2026-11-12: the jaw was "way too sharp": its
  shadow shapes start low on the face and are one tone lighter). **The eye rule (2026-11-12, from the owner's eye
  references, after "too bubbly / too gentle" and then "too round"):** aggressive and raw, never round or bubbly.
  - **Shape:** a long, narrow leaf. The upper lid rises fast at the inner corner, then runs **almost flat**,
    slanting down towards the nose like a glare, and tapers into a **sharp outer point**. The lower lid is a
    shallow curve that meets it there. Both corners are points.
  - **Size:** compact, not stretched (owner, 2026-11-12, fourth pass): about 2.5 model pixels wide.
  - **The ends:** the heavy upper lash line **tapers into the outer point and stops there**: nothing black runs
    past the eye, and there is no hook. No separate lashes.
  - **Lines:** **no crease line and no lid shadow** above the eye (owner: "the eyelid… I don't like"); a thin lower
    lid line on the middle-to-outer part only (open at the outer corner).
  - **Iris:** medium to small, its top cut by the upper lid, with a dark rim, fibres, a small pupil and **one
    small highlight**.
  - **Shapes in the creator:** Steady (default), Sharp (aggressive: flatter, narrower, smaller iris), Fierce (a
    wide glare), Narrow (sleepy and cold, with a line under the eye), plus Pale for the Hyūga.
  - **Resolution:** the high-detail eye is drawn at 32 px per model pixel so the points and the sweep stay crisp.
  This rule still holds for **new** eyes, with one change (owner, 2026-12-24): calm, not angry. See the next section.

## People (owner, 2026-12-24; replaces every older rule about hair, faces and bodies below)
In the owner's words: "just the base form for steve stays, everything put on it has to be very different and look good",
"more of an anime style", then "i dont want them to be angry, just make eyes less round", then "ye, that looks nice".
- **Form:** Steve's boxes, untouched: no sculpted chest, no fingers. Limbs bend as one skin (`client/BendBox`).
- **Ink and cel tones:** eight painted pixels to a model pixel. Six tones from one colour (light, skin, shade, dark, line,
  ink: `creator/Tones`), hard edges, no grain, no gradients. Lines taper at both ends. Every shade is a shape somebody meant.
- **Hair:** tapered locks with a ridge, split into points, an ink outline and a jagged band of shine; never cubes, never wood
  grain. It always starts somewhere: a hairline is painted under the fringe (`Hair.forehead`), so no forehead is bald.
- **Faces:** calm. Long leaf-shaped eyes: the upper lid rises fast at the nose, then runs almost flat; one near-black line
  that tapers into the outer point and stops there; a bright iris with a dark rim and one light. Small nose, small mouth,
  brows close to the eyes. Shapes are numbers in `assets/noirm/face/shapes.json`, painted live by `creator/FacePaint`, so
  they blink, look, talk, grit their teeth and wince (`client/Faces`).
- **Bodies:** muscles as a few clean shapes and lines (four strengths), the head's shadow on the neck, no dirt.
  A woman always wears a top, whatever the underwear.
- **Not everyone alike:** ninja differ by a second roll (men and women, jaws, noses, ages, beards, builds, wraps) on top of
  their clan's traits: `tools/skingen/ninja_looks.py`.

## Clothing
- Like the clothing references: the outfit reads as **real cloth on a body**: big folds and
  creases with dark crevices and lit ridges, layered pieces (robe over shirt, sash over robe, wraps
  over sleeves), visible seams, stitching and trims, belts and knots that stand out.
- Worn and lived in: frayed hems, dirt toward the feet, faded patches. Metal (forehead protectors,
  vest plates) gets scratches and a hard highlight.
- Each outfit keeps one clear silhouette and two or three main colours plus the accent.

## Gore
- Same ink language: blood is deep red to near-black, splattered and dripping with rough edges;
  dried blood darker and duller.

## Jutsu effects (owner's references, 2026-10-22: fire and lightning release panels)
- **Fire:** big, layered, *cellular* flame masses: bright yellow-white cores, orange bodies, deep red
  edges, with dark outline-like smoke at the rim; flames curl in tongues and swirls; shockwaves throw
  dust, rocks and splinters; streams leave ash and embers; Phoenix Flower is many small fire bullets
  with trailing tails; dragons have readable heads (jaw, eyes) made of swirling flame.
- **Lightning:** blue-white, jagged and branching, never smooth: arcs that crawl over the body
  (armor), bolts that fork across the ground and between targets, sharp spark bursts ("ice-shard"
  shaped) at contact points; a pale blue glow on everything nearby; heavy contrast with dark shadows.
- Both: readable at a distance, a strong first frame (impact), then a slower decay; screen shake and
  hit-stop for the big ones.

## Wood Release ideas (owner's references, 2026-10-22; NOT to build yet, "just get the idea")
The owner's direction for Wood Release (Mokuton) at its most epic, for later:
- **Wood clones** standing behind the user in a fan, rough grey-brown wood texture, bark grain carved
  like the user's own face and armor (the user clasping a seal in front).
- **Wood Dragon:** a long coiling dragon of bark-scaled wood that wraps and binds a target (or a
  tailed beast), horned head with an open jaw.
- **Giant wooden statues and golems:** a huge seated/standing wooden figure with countless arms
  fanning out behind it like a halo (a "thousand hands" scale: towering over tailed beasts and
  Susanoo), a fist-forest of hands crashing down.
- **Deep Forest Emergence:** a forest of huge twisting green trunks bursting out of the ground,
  throwing up dust clouds and rock.
- Look: raw grey-green wood with deep ink grain, dust and debris on every emergence, overwhelming
  scale (bigger than anything else we have), slow heavy motion.

## Hair, eyes and bodies rework (owner's brief, 2026-11-11)
The owner: "Rework the hair based on these types of hair references; you can also go through the eyes and
the bodies." Then: "Adapt the bodies to be more to our vision, but this is a great base to build the work
around." The references are **mood only**. Some are other mods' art or franchise images, so never copy,
trace or sample them. What they show, in words:
- **Hair, 3D clumps:** hair built from many small angled cuboid clumps and locks sticking out of the head,
  each a short box at its own angle, in 2–3 shades. Styles: spiky, messy, swept, curly, wild manes, one
  big swept lock. Very readable silhouettes in bright colours.
- **Hair, draped sheets:** layered 3D sheets with strand textures that hang. Styles: long straight hair
  down the back, side bangs over one eye, messy shoulder length, long locks in front of the shoulders.
  About 40 hair colours.
- **Eyes:** big, wide, sharp anime eyes with:
  - white sclera;
  - a thick dark upper lash line that flicks out at the outer corner;
  - a large detailed iris (a crisp, high-detail Sharingan or Mangekyō pattern);
  - dark brows;
  - sharp corners, never round or bubbly.
- **Bodies (the "great base"):** a base skin in black underwear (boxers, plus a black top for the female
  variant), with strong shaded muscle definition (pecs, abs, arms), big messy 3D hair clumps and sharp
  narrow eyes. Clean, readable and high-contrast.

**The plan** (the owner didn't pick from the options, so these are the recommended ones; the owner can
redirect):
- **Hair:**
  - 3D clumps for short and spiky styles, and draped sheets for long styles (long straight, ponytail,
    high ponytail, braid, bangs over one eye, twin buns, wild mane).
  - **About 20 styles** defined as data, plus a hair-colour picker with about 40 swatches and a custom
    colour.
  - NPC clans keep their own hair: Uchiha dark and spiky, Hyūga long and straight, Uzumaki red, and so on.
  - Hats, helmets, hoods and masks hide or squash the hair.
- **Eyes:** bigger and more detailed, but sharp, not bubbly; 3–4 eye shapes in the creator; the
  Sharingan, Mangekyō and Byakugan redrawn at higher detail as our own designs.
- **Bodies:**
  - Keep the HD 4× pipeline, adapted to the base's clean, high-contrast feel, and start in underwear.
  - Add body types in the creator: slim, average, athletic, broad.
  - Armor still has to fit.

### As built (how the rework works; hair, eyes and bodies replaced on 2026-12-24, see "People")
- **Hair is 3D, built from locks.** A lock is a short polyline with a width and a thickness at each point:
  short, it's a chunky tapered clump at its own angle; long and flat, it's a draped ribbon with jagged strand
  tips. Styles are data: `assets/noirm/hair/styles/<id>.json`, written by `tools/skingen/gen_hair.py` (edit
  the recipes there and rerun; `--preview out.png` draws a contact sheet from four sides with a small
  z-buffered renderer that matches the game). 23 styles: spiky, messy, short, swept, bowl, buzz, topknot,
  back spikes, bun, hime cut, ponytail, long, high ponytail, braid, side bangs, shoulder length, twin buns,
  wild mane, undercut, ridge, slicked back, curly, twin tails (and bald).
  - Short styles are **shingles**: rows of 2.5–3.5 px clumps lying along the skull, flowing away from a
    whorl, top rows lighter than lower ones (2–3 shades), plus bangs rooted on the forehead's hairline.
  - Long styles hang: back sheets over the back of the skull and down the back, side locks in front of the
    shoulders, tails and braids. Hanging locks **swing** a little (walking, falling) and stay with the body
    when the head turns.
  - **Texture:** `textures/entity/hair/strands.png`, gray strands with inked edges, root shadow, a broken
    sheen band and jagged sheet tips, coloured per hair colour with the skin tint rule.
  - The painted **scalp** under the 3D hair is a skin part (`ninja/parts/scalp_<name>`, by `gen_parts.py`).
  - **Head gear** (`assets/noirm/hair/headgear.json`): forehead protectors press the hair in, hats and
    helmets leave only the hanging hair, hoods hide it, masks leave it alone.
  - **Colours:** 40 swatches of our own palette (20 natural shades first), plus any custom colour.
  - **Clans:** Uchiha dark with back spikes or spikes, Hyūga long and straight (hime, braids), Uzumaki red and
    spiky, Senju long; generated clans use everything.
- **Eyes:** see the eye rule under "Faces" above.
- **Bodies:** the HD 4× ink pipeline (`anatomy.py`, `gen_player_parts.py`), starting in black boxers.
  - **Build** (slim, average, athletic, broad): an ink shading layer (`build_*`: ribs for slim, a hard V
    taper and shoulder caps for athletic, lit shoulders and dark flanks for broad) plus a small width change
    of the torso and arms (`client/BodyShape`). Armor still fits around it.
  - **Frame:** masculine or feminine. The feminine frame redraws the body (`fem_*`, at each muscle level)
    with a rounded bust, softer abs and a shaded waist, and adds a black crop top (`under_top`) to the
    boxers.

## The creator wave (owner's brief, 2026-11-19: "get crazy with the hairs and eyes… a lot of choices")
All new options are added at the end of their lists (saves store ids, the look packet stores indexes), so every
older look is unchanged (a game test rebuilds old looks' skins against the v0.19 rules).
- **Hair:** 38 more 3D styles (61 in all), in `gen_hair.py` after "none": drill, flame and crown spikes,
  porcupine, windswept, bedhead, messy layers, shaggy, wolf cut, mullet, side part, textured crop, side shave,
  faux hawk, tall mohawk, shaved knot, twin and side braids, mushroom, curtain and veil bangs, drill tails, high
  twin tails, side ponytail, spiky tail, half up, buns with tails, horn buns, curly puff, locs (loose and tied),
  ronin, spiky fringe, rat tail, crescent sweep, swept-back long, spiky long, ocean wave. Shapes of ninja anime
  in general, never one character's hair. **Dyes** with a second colour: dyed tips, coloured roots, ombré,
  highlights (drawn into the strand texture) and streaks, split, coloured bangs (locks picked in the mesh: the
  hair texture's right half is the second colour). 18 more hair swatches.
- **Eyes:** 8 more shapes, all sharp leaves with pointed corners, no crease, nothing past the outer point:
  fox, hawk, hooded, drooping, keen, slit, bold, glare. **Pupils** (the atlas's second row): round, slit,
  pinprick, wide, hollow, ringed. **Around the eyes:** tired bags, dark circles, lines, red liner, tear mark,
  temple veins (never inside the eye: the high-detail eye is drawn on top). 8 more brows (arched, straight,
  angled, short, bushy, dots, split, none) and 16 more iris colours. The newer shapes use the "round" fit for
  the skin-level dōjutsu layers; their high-detail atlases carry the Sharingan and Byakugan.
- **Bodies:** builds lean, wiry, stocky, heavy, hulking (shading in `gen_player_parts.py`, widths incl. legs in
  `client/BodyShape`), muscle toned and ripped, 14 more skin tones (very pale to very deep, olive, golden, and
  two unusual ones: ash grey and pale jade).
- **Face and body details:** 9 more scars (lip, jaw, cross, brow, claw marks, burn, chest claws, shoulder,
  stab wound), 4 more marks (mole, many freckles, birthmark, blush lines), **face paint** in a paint colour
  (eye band, cheek fangs, jaw lines, chin stripe, forehead dot, crescent, cheek bars, tear trails, lightning,
  spiral, brow flames, half mask) and **tattoos** (shoulder seal, arm bands, chest seal, back crest, flame
  sleeve, spine marks, rib slashes, leg bands), all our own designs.
