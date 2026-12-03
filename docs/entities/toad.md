# The toads of Mount Myōboku (toad)

Step 1 brief (skill `noirm-entity-design`), wave "Jiraiya" ([`../WAVE_JIRAIYA.md`](../WAVE_JIRAIYA.md)). One model,
`models/bb/toad.bbmodel` (`tools/beastgen/gen_toad.py`), for every kind of `summon/Toad`: the rare wild toads, the two
elders, the messenger, your partner, the battle toad and the giant chief. Built in one solid pass (no owner references
yet): a blockout check-in and reference reading come when the owner sends pictures.

## Canon anchors (mood only; our own drawing)
| Anchor | Source | Status | In the model |
|---|---|---|---|
| Toads, not frogs: squat, wide, warty skin, a wide mouth, eyes on top of the head | Narutopedia (Mount Myōboku, Gamakichi) | verified look | ✓ squat body, warts, high eyes |
| Myōboku toads come in many colours (orange, red, blue, green) | Narutopedia | verified | olive-brown base; colour variants left for later |
| The elders (Fukasaku, Shima) are tiny, old, with a cloak | Narutopedia | verified look | ✓ scale 0.45, a cape bone only they show |
| The chief toad is huge, with a vest and a weapon at his side | Narutopedia (Gamabunta) | verified look | ✓ scale 6, a vest bone only big toads show (no pipe, no blade yet) |
| Toad Oil, the tongue, swallowing (Toad Mouth Trap) | manga | verified | jaw + throat-sac bones, spit and tongue actions |

## Bone tree (pixels; y up, front -z)
```
root (0,0,0)
  body (0,6,2)            the trunk; crouch / launch pivot
    belly (0,5,1)         breathing
    head (0,8,-4)         look, nod
      jaw (0,7,-3)        open for tongue, spit, croak
      throat (0,6,-5)     the croak sac (scale pulse)
      eye_l / eye_r       on top of the head
    vest (0,6,2)          chief and battle toads only
    cape (0,10,4)         elders only
  arm_l / arm_r (±4,6,-3) front legs (upper + hand)
  thigh_l / thigh_r (±5,5,4)  folded back legs
    shin_l / shin_r
      foot_l / foot_r
```

## Size and scale
Authored ~0.9 blocks tall (wild toad). In game: `Toad.Kind.scale` (elder 0.45, messenger 0.55, wild 1.0, partner
0.8 → 2.0 by level, battle 2.4, chief 6.0). The chief stays one hitbox (6 × 4.8 blocks): no multi-part hitboxes yet.

## Palette
Skin olive-brown `#7A6A3A` (shadow `#4E4224`, light `#A08C52`), warts darker `#4A3C20` with light rims, belly cream
`#D8C79A`, mouth `#5A2A26`, eyes amber `#E0A030` with a black horizontal bar pupil, glowing faintly. Vest red-brown,
cape deep blue-grey.

## Personality and moods (synced `MOOD`, `ACTION`)
- Wild: shy, lazy; croaks now and then. Partner: proud, greedy for sweets, sulks when ignored (mood happy / content /
  grumpy / sulking: the throat puffs more when happy, the head hangs when sulking).
- Idle life: breathing (belly and throat on their own rhythm), croak (throat balloon, jaw), look round, a hop when it
  moves.
- Actions: tongue (jaw snaps open, head lunges), spit (head rears then thrusts, jaw open), stomp (big crouch, slam),
  croak, smoke (summon poof: a quick scale-in).

## Open questions for the owner (defaults used)
1. Colours per kind (Gamakichi orange, a red chief, blue elders)? Default: one olive-brown skin for all.
2. The chief's pipe and blade? Default: a vest only.
3. Send reference images for a proper blockout pass.
