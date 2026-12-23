# The Mangekyō wave (E3a) · 0.55.0 · protocol 70

From the owner's answers in "NOIRM: Sharingan and Byakugan research" (questions 107-166, 181-196, 251-262, 359-378) and
the word on it all: "cannon like, dont hold back the power or abilities becouse its not balanced". E3 ships in two
releases: this one is the Mangekyō and Susanoo; **E3b (0.56.0)** is genjutsu, Izanagi and Izanami, the Naka shrine and
Uchiha life (`WAVE_UCHIHA.md`). E4 (0.57.0) is the Byakugan and the Hyūga.

## Susanoo, rebuilt as a model (129-150: "go crazy… stunning")
The first three stages; the complete body and the Perfect one come later. One generated Blockbench model
(`tools/susanoogen/gen_susanoo.py`), one shader (`rendertype_noirm_susanoo`: the user's colour, a bright rim, chakra
rising through it), drawn round the user in the world, so you stand inside it in first person too.

| Stage | Look | Height | Taken | Drain/s | Unlocked by |
|---|---|---|---|---|---|
| 1 Ribs | a spine and ribcage that grow bone by bone | 3.2 | ×0.45 | 3 | the Mangekyō |
| 2 Skeleton | skull, shoulders and two bone arms, sinew over them | 5.2 | ×0.3 | 5 | 150 Susanoo XP |
| 3 Warrior | armour, helmet, robe of flame, its weapon | 7.5 | ×0.15 | 7 | 600 Susanoo XP |

- **Growth** (130): each cast rises through the stages it has earned, 1.5 s each (Eternal: half). XP: 1 a second standing
  in a fight, 10 per enemy it strikes down, damage it stops / 4.
- **It fights as itself.** With the fight stance on, your light and heavy presses are its fists and its weapon:
  stage 1 its ribs only shield you (your own blows still work), stage 2 fists and a backhand, stage 3 slashes and a
  ground-breaking overhead. Your guard is its guard, your grab is its hand (lifts someone, throws them where you look).
- **Weapons by pattern** (137-141): see the table of patterns. The Susanoo key is the weapon's own art.
- **Rules** (142-146): jutsu are cast from inside; crew mates within 2.5 blocks are inside too (stage 2+); a blow past
  its strength cracks it: it has its own health (60 / 140 / 260), the armour rebuilds only when raised again; genjutsu,
  gaze and sound still pass; no pain in the cells (owner); it breaks blocks only if `eyes.susanooBreaksBlocks` (off).
- **Lowering it**: crouch + its key goes down a stage; at the ribs it lets go. **Worn close** (149, Madara): hold guard
  while raising it (or crouch at stage 3): armour on your own body, stage-2 defence, half the drain, no giant blows.
- **Colour** (147): one per user; the **colour seal** (item, 4 dyes round an ink sac) changes it. A transplanted pair of eyes brings
  its Susanoo with it (150).

## Patterns (107-112, 118)
24 patterns: our 8, 6 more of ours, and 10 from canon. A pattern has a Susanoo weapon; a canon pattern brings its own
eyes when they are known. An awakening is a canon pattern three times in ten.

| Canon pattern | Left | Right | Susanoo |
|---|---|---|---|
| Itachi | Tsukuyomi | Amaterasu | Totsuka Sword (seals) and Yata Mirror |
| Sasuke | Amaterasu | Kagutsuchi | bow of flame |
| Obito, Kakashi | Kamui | Kamui | Kamui shuriken |
| Shisui | Kotoamatsukami | Kotoamatsukami | spear |
| Madara | rolled | rolled | twin blades, magatama |
| Izuna | rolled | rolled | sword |
| Fugaku | rolled | rolled | sword |
| Shin | rolled | telekinesis | floating blades |
| Sarada (Boruto) | rolled | Ōhirume | bow |
| Indra | rolled | rolled | bow |

## New eyes
- **Kagutsuchi** (canon, right eye; always with Amaterasu in the left): tap throws a spear of black flame, hold raises a
  ring of flame thorns; crouch puts out every black flame within 24 blocks.
- **Ōhirume** (Boruto: Two Blue Vortex ch. 20-21, Sarada): a black sphere at a point you look at that pulls everything in
  and crushes it; hold to make it bigger (0.5 to 2.5 blocks), crouch and it carries you there.
- **Telekinesis** (Shin, rare): touch marks a creature or a dropped weapon; the key pulls marked things or hurls them.
- **Ours, labelled as inventions:** *Yatagarasu* (you burst into crows: the next blow finds nothing, and you come
  together behind whoever struck), *Tokoyo* (one creature or everything flying at you stands still in time for 3 s),
  *Yasakani* (a cord between you and one person: half of what you suffer, they suffer).
- **Amaterasu** (119-121): black flames are a real fire now: they cling to a body, spread over blocks
  (`eyes.amaterasuSpreads`, on in single-player, off on a server), never go out in water; only the user (crouch + the
  key), Kagutsuchi or a sealing puts them out.
- **Kotoamatsukami** (115): once a Minecraft year (config days), and for good: an NPC ninja joins you, a creature is yours.
- **Tsukuyomi** (122): the mind breaks: chakra emptied by half as well as the wound.
- **The loss steers the roll** (113): a crew mate's death leans to Tsukuyomi and Amaterasu, your own near-death to Kamui
  and Yatagarasu, a player's death to Kotoamatsukami and Yasakani.

## Strain (181-196)
Blur from 60, dark edges from 80, blind at 100, a dark tear from 85. The skin round the eyes darkens with strain, for
everyone to see. The Eternal Mangekyō takes any Mangekyō donor, never rejects, and **keeps the donor's abilities too**.

## Keys and looks (359-378)
- **The Mangekyō key** (default `` ` ``, left of 1; V is the guard): tap opens or shuts the Mangekyō on top of the
  Sharingan, hold opens a **wheel** with everything your eyes can do: let go on one to use it.
- The pattern spins open, a beat like a heart, a dark flash; the screen's colour drains a little while it is open; veins
  stand out round the eyes at high strain; open eyes glow in the dark in third person; an eye volume option.
- Every eye art shows its Japanese name with the meaning under it.

## Ninjas with a Mangekyō (251-262)
- 8% of 3-tomoe Uchiha as before; they raise Susanoo through its stages, fight with it, use every ability.
- **Named ones** can appear once a world each: Itachi, Shisui, Obito, Madara, Fugaku, Izuna, with their own eyes.
- **Your crew** awaken a Mangekyō by the same losses you do, take strain, and can go blind.

## Tests
`SusanooGameTests` (stages, health, close armour, blows, crew inside, colour seal), `MangekyoArtsGameTests` (each new
ability, black fire and who puts it out, the year, the wheel's rules), `MangekyoGameTests` updated.
