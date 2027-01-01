#!/usr/bin/env python3
"""Every garment of the mod (docs/WAVE_WARDROBE.md): python3 tools/wear/gen_wear.py [names...].
basics.py: the first ones and the brushes; clothes.py: robes, coats, cloaks, street and season clothes; armour.py: vests and plates;
heads.py: headbands, masks, hats, jewellery; more.py: the creator's second helping (0.69.0); gear_looks.py: what every item of the mod looks like when it is worn. The drawing tools are in wear_kit.py."""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import basics  # noqa: E402,F401
import clothes  # noqa: E402,F401
import armour  # noqa: E402,F401
import heads  # noqa: E402,F401
import special  # noqa: E402,F401
import training  # noqa: E402,F401
import more  # noqa: E402,F401
import gear_looks  # noqa: E402
from wear_kit import write_all  # noqa: E402

if __name__ == "__main__":
    write_all(sys.argv[1:])
    gear_looks.write()
