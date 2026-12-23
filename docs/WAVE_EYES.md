# The eyes waves (Sharingan, Byakugan and beyond)

The owner's brief (2026-12-15): "do some BIG research and come up with some ideas for the sharingan and the byakugan",
then, after answering 390 questions in the research doc ("NOIRM: Sharingan and Byakugan research", a Claude Doc):
"you have a lot of creative freedom, go crazy, but also dont get too carried away from cannon and what i stablished".
Every finished wave gets a fresh reviewer's score (1–10 on systems, visuals, canon and code); under 8.5 it is redone.

| Wave | What | State |
|---|---|---|
| E1 | Kamui and two separate eyes | this file, below |
| E2 | Awakening and insight (Sharingan) | 0.54.0: `WAVE_SHARINGAN.md`; the Byakugan half moved to E4 |
| E3 | Mangekyō, genjutsu, Susanoo stages 1–3 | planned |
| E4 | Hyūga rework | planned |
| E5 | Eye trade and Danzō | planned |
| E6 | Rinnegan | planned |
| E7 | Tenseigan | planned |

## E1: Kamui and two separate eyes

The owner's answers that shape it: Kamui first and as in canon; split by eye; a slow chakra drain limits time
inside; creatures stay inside until let out; headband and eyepatch covers; old saves copy into both eyes; two HUD
icons; strain never heals; canon power, no holding back; "the visuals must look great".

### Two eyes
- `EyeData` keeps **strain per eye** (`StrainLeft`, `StrainRight`; `Strain` is still written for older builds and
  read as both eyes when the new keys are missing). `strain()` is the worse eye; `setStrain(v)` sets both.
- A technique wears the eye that did it (`Mangekyo.addStrain(entity, amount, side)`; null = every eye there is).
  One eye dark: the message `message.noirm.eyes.one_blind.<side>`, perception at half the bonus
  (`Sharingan.eyeShare`), that eye's ability gone, no Susanoo. Both dark: blind, as before.
- An implant sits in one eye (`implantSide`). It can't be closed, only **covered**: with the slanted headband or the
  eyepatch on (tag `noirm:eye_covers`), the eye key pulls the cover down or lifts it. Taking the cover off uncovers it.
- The eye HUD (bottom left, `client/eyes/EyeHud`) draws both eyes from the packet `EyeSync.EyeState`: tomoe or the
  Mangekyō, a film over a blind eye, a band over a covered one, a swirl while phased, a strain bar under each, and
  the count held in the Kamui.

### Kamui
Canon split (Obito's right eye, Kakashi's left; Naruto ch. 487, 595–608, 630):

| Eye | Jutsu | What it does |
|---|---|---|
| Left | `mangekyo/kamui` (charge) | Look at someone and hold: a vortex grows on them. Let go once it's big enough for their size (`Kamui.chargeNeeded`: ½ charge for a person; more for big things, never above 4 people's volume; ×1.6 for an implant, ×0.6 Eternal) and they're taken whole; too early and the part it covered is torn away (damage and posture up to 2× the jutsu's). Weapons and arrows flying at you while you charge are swallowed into the store. Crouch at full charge: warp yourself in or out (Kakashi, ch. 608) |
| Right | `mangekyo/kamui_phase` | Intangible for up to 5 min: blows and projectiles pass, you pass through walls up to 4 thick (press into one for 3 ticks) and sink through floors (crouch). You can't strike, cast other jutsu (`Result.PHASED`), use items, pick things up or touch blocks and creatures; /kill, the void and hunger still reach you. Solid again (free): a 12-tick gap before the next phase. 0.6 chakra/s |
| Right | `mangekyo/kamui_warp` | In or out of the Kamui space; with someone within reach (3 blocks), takes them instead |
| Both | `mangekyo/kamui_release` | Let everyone held out in front of you, thrown the way you look; with no one held, fire up to 12 stored weapons out of a vortex; crouch: open the store (27 slots) |

- **The Kamui space** (`noirm:kamui`): an evenly lit pale grey haze (ambient light 0.8) filled with a loose grid of
  big axis-aligned stone blocks (`KamuiBoxesFeature`: one per 28×34×28 cell, pillars, blocks and flat slabs, about one
  cell in six open, from y 48 up), a dome sky darkening to slate with a slow dark spiral overhead, and fog from 24 to
  128 blocks (`client/eyes/KamuiSky`), and a hollow airy drone for its sound. Each Kamui origin has its own region
  4096 blocks apart, with a stone slab, four steps, open space round it and eight lines of stepping stones out to
  46 blocks (3×3 pads, 2-block gaps a player jumps and a creature doesn't; `KamuiSpace.pathPads`). Falling below
  y 40 brings you back to the slab.
- **Rules inside:** no placing or breaking blocks or using buckets outside creative (Q160); dropped items never
  despawn (Q166);
  whoever dies inside is no longer held or walked in. Going in yourself strains the eye 5 (Q165).
- **Origin:** a pair of eyes opens one Kamui. Awakened eyes take their owner; an eye item carries its first owner's
  id (`EyeInfo.origin`; older items fall back to the donor's name), so a transplanted eye opens the same space
  (Kakashi's left reached Obito's, ch. 597). Two users of the same origin can't warp each other. Implants go in the
  left socket, as Kakashi's did.
- **Walls while phased:** the client owns your movement, so it does the pass (`client/eyes/ClientPhaseWalls`, using
  `Kamui.wallExit`); the server turns a phased player's physics off, so it takes the move and you don't suffocate.
- **Walking inside is a road** (Q164): each block you walk from the slab along the stepping stones is 8 blocks from
  where you went in when you come out (at most 256, 32 blocks out). Standing inside drains 0.5 chakra/s; at 0 you're pushed out.
- **Coming out** lands you on real ground (`KamuiSpace.safeSpot`): the nearest block down, then up, within 24, with
  sturdy ground, room for a body and no lava, fire, cactus or water. With none, you come out where you went in.
- **Held:** creatures stay until let out (their chunks are held loaded; a release only clears the record once
  they're out, so one not loaded yet after a restart stays held). One that wanders more than 12 blocks from its slab
  is pulled back; only a death or a discard frees its record. Held players without a Sharingan still see the
  time left on the HUD. Players held come out after 180 s, or when
  no one online holds their Kamui, and on login. Config `kamui.trapPlayers` turns taking players off.
- **NPCs** keep the old single Kamui (`MangekyoAbilities.kamui`, its own numbers `KAMUI_NPC_*`): hurt and warp
  8–14 blocks, a 2 s phase.

### Visuals
- `KamuiVortex`: camera-facing spiral layers (a thin dark rippling rim, cool grey arms, dark faster arms, a black
  core) that grow with the charge, pulse with a pale halo when ready and spin shut when it closes. The target twists
  and thins while it grows (`client/eyes/KamuiTwist`). A **flash** (mode 3) is the right eye's: a quick swirl that
  twists the user in and back out at every phase, solidify, warp in and arrival. A wall pass twists you for a moment.
  A **veil** (mode 4) stays on the user while intangible: a faint slow rim and thin arms round the body, which
  ripples gently, so everyone can see blows will pass through (not drawn on your own first-person camera).
  The layers sit a little in front of the target, toward the camera, so the body doesn't hide them. In first person
  your own flash isn't drawn on the camera: rims of the vortex close in round the screen's edges instead, leaving
  the middle clear (`client/eyes/KamuiScreenSwirl`, a 512 px rim so it stays smooth at full screen; a wall pass
  gives a lighter one).
- The sky's spiral is near black (22, 20, 30 at alpha 210) against the slate zenith, so it reads plainly.
- Sound: a low mirror whoosh under a deep warp (`KamuiSpace.warpSound`), pitched per use.
- Spirals of dark particles at every warp, arrival and departure, a shard burst for a tear.
- Textures from `tools/kamuigen/gen_kamui.py`: the stone (light and dark), the vortex layers and rim, the eyepatch.
- The HUD hides while the chat is open, and shows your own eye plainly beside an implanted one.

### Where to tune
`docs/TUNING.md` rows "The Kamui" (config) and "Kamui details" (constants at the top of `Kamui` and `KamuiSpace`,
and the four `data/noirm/jutsu/mangekyo/kamui*.json`).

### Tests
`gametest/KamuiGameTests`: per-eye strain and blindness, old saves, the cover, each Kamui jutsu needing its eye,
taking a ninja whole and letting it out, a short charge tearing, swallowing and firing back a kunai, same-origin
users, a transplanted eye opening its first owner's space, the phase and its gap (no blows, jutsu or items while
phased, the veil, solidifying for free), walking through a wall, the store saved and read back, dying inside, the exit point, the stepping stones,
the void catch, coming out on ground and never on lava or in a berry bush.

### Not yet
Playing it in the real client: the HUD, the vortex, the sky and the twist were written but have only been looked
at as code. Kamui users as roaming NPC bosses (Obito) come with a later wave.
