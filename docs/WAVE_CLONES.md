# More for the creator, one clan kept, and clones that work (0.69.0, protocol 82)

## The owner's words (2027-01-01, after playing 0.68.0)

"now i want a rather small wave, just give more things to the creator, more eyes, hairs, clothing, etc.... anything that gets to mind even
references to other anime would be nice, make it so you can keep one of the two spinned clans and roll the other so if i get for example
uchija x hoshigaki i can roll hoshigaki only for other tho it costs 2 spins to lock one clan, also make it so shadow clones look like you
and so you can kind of program them to train, fight, train a certain thing, gather senjutsu chakra, etc..... think about the naruto journey
to mastering the rasen shuriken, the clones should be a way to make the procces faster, gl"

No question round ("gl" = go). Readings chosen, all easy to change: **a spin with one clan kept costs 2 rolls** (each time); **work of the
body comes back only in part**, craft comes back whole; **the price is the tired mind** that clones already had (`training/CloneTraining`).

## One clan kept

Click a clan's plate on the creator's You page: a padlock. The button then spins only the other one, for `CharacterCreator.LOCKED_SPIN_COST`
(2) rolls. The server does it (`CharacterCreator.rerollPartner`, `Bloodlines.partner`); a pure clan has nothing to keep.

## Clones

**Looks.** An exact copy, with no mark (the owner asked for that earlier): body, face, hair, clothes, height, what hangs on the back.
`client/Likeness` holds it, `ShadowCloneRenderer` draws it. Your own clones show their job over their heads, to you only, from up to 12 blocks.

**Jobs** (`clone/CloneJob`, `CloneWork`, `CloneOrders`). Right-click a clone, press K with clones out, or `/noirm clones`:

| Job | What it does | What comes back when it goes |
|---|---|---|
| Stay with me | fights who you fight, trains along with you | as before: 80% of what you earned beside it |
| Guard | keeps a spot, fights what comes within 14 blocks | what its hits taught it |
| Scout | goes round up to 72 blocks out | who is there and where; a little speed and perception |
| Strength, Run | sets on the floor, laps around you | part: a body learns to move, the muscle goes with the clone |
| Spar | forms alone; two of them spar and learn a quarter more | taijutsu, speed, perception |
| Chakra control | leaf, water, seals | control, seals |
| Practise a jutsu | one you know and have not mastered, again and again | casts of it by rank: 3 a minute for E and D, 2.4, 1.8, 1.2, 0.7 for S |
| Chakra nature | the nature you are ready to learn, or two you are bringing together | drill seconds (50 a minute), points of a fusion (5 a minute) |
| Gather senjutsu | sits still; only if you can gather yourself | nature energy, as if you had sat there |

A working clone lasts ten minutes and eats 7% of its chakra a minute. "Same next time" keeps the plan: the next clones go to work by themselves.
Everything comes back at once when they pop; many at once tire the mind (40 tired, 75 exhausted, 95 no more clones until you rest).

## More in the creator (about 130 choices)

9 eye shapes, 6 pupils, 6 irises, the white of the eye (new: 7 shades, also one side only), 4 brows, 5 mouths, 5 expressions, 6 scars, 7 marks,
6 eye details, 6 face paints, 7 tattoos, 15 hairstyles (8 calm), 4 fringes, 8 things for the hair (horns, cat ears, a fox mask, goggles,
headphones, a flower crown...), 6 earrings, 5 kinds of eyewear, 4 necklaces, 17 garments and 16 first outfits.

**Nods to other anime are types, never copies**: our own names, drawings and words (a straw hat and a red shirt, a checked haori, two halves
of two haori, an orange fighting gi, a captain's white coat, a dark school uniform...). Keep it that way for anything added later.

Where: options are ids at the end of their list in `creator/PlayerLook.Slot` (**never in the middle**: looks are saved by number), drawn by
`tools/skingen/gen_look.py`, `gen_hair.py`, `gen_ornaments.py` (run that one again after the hair), `face/shapes.json`, `tools/wear/more.py`, and
the outfits in `data/noirm/wear/first_clothes.json`.

## Fixed on the way

Cloth hats (cap, beanie, hood, nightcap, earmuffs, the straw hat) landed in the hand: they have Minecraft's head slot now
(`Wearables.vanilla`, `WearItem.getEquipmentSlot`), go on with a right click, and Minecraft no longer draws a second small one over the head
(`mixin/CustomHeadLayerMixin`).

## Left for later

New clothes on village folk (`data/noirm/wear/folk.json`); clones at real training posts.
