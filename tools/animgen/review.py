"""review.py: fighting moves on one sheet, and what is wrong with them, without the game.

python3 tools/animgen/review.py out.png style [style ...]     a row per move: start, wind-up, the blow, and on the way back
Prints blows that hardly reach out. (Low stances put the feet under the ground here; in the game HumanoidAnimator.plantFeet bends the knees for them.)
"""
import glob
import json
import os
import sys

sys.path.insert(0, os.path.dirname(__file__))
from gym import draw, solid  # noqa: E402

ROOT = os.path.join(os.path.dirname(__file__), "../../src/main/resources")


class Pose:
    def __init__(self, bones):
        self.bones = bones


def at(animation, t):
    out = {}
    for bone in ("body", "torso", "head", "right_arm", "left_arm", "right_leg", "left_leg"):
        b, got = animation["bones"].get(bone, {}), {}
        for channel, name in (("rotation", "rot"), ("position", "pos"), ("bend", "bend")):
            keys = sorted((float(k), v["vector"] if isinstance(v, dict) else v) for k, v in b.get(channel, {}).items())
            if not keys:
                v = [0.0, 0.0, 0.0] if name != "bend" else [0.0]
            else:
                before = [k for k in keys if k[0] <= t + 1e-6] or [keys[0]]
                after = [k for k in keys if k[0] >= t - 1e-6] or [keys[-1]]
                (t0, a), (t1, c) = before[-1], after[0]
                q = 0 if t1 == t0 else (t - t0) / (t1 - t0)
                v = [x + (y - x) * q for x, y in zip(a, c)]
            got[name] = v[0] if name == "bend" else tuple(v)
        out[bone] = got
    return Pose(out)


def moves(style):
    for f in sorted(glob.glob(os.path.join(ROOT, "data/noirm/combat/moves", style, "*.json"))):
        m = json.load(open(f))
        a = os.path.join(ROOT, "assets/noirm/player_animation", m.get("animation", "x:x").split(":")[1] + ".json")
        if os.path.exists(a):
            yield os.path.basename(f)[:-5], m, next(iter(json.load(open(a))["animations"].values()))


def main():
    from PIL import Image, ImageDraw
    rows = [(s, *m) for s in sys.argv[2:] for m in moves(s)]
    size, cols = 104, 3
    across = (len(rows) + cols * 6) // (cols * 6) and 3
    img = Image.new("RGB", (across * (4 * size + 10), ((len(rows) + across - 1) // across) * size), (250, 248, 242))
    d = ImageDraw.Draw(img)
    for i, (style, name, move, animation) in enumerate(rows):
        ox, oy = i % across * (4 * size + 10), i // across * size
        t = move["timing"]
        strike = animation.get("strike", t["windup"] / 20)
        end = animation["animation_length"]
        for c, when in enumerate((0, strike * 0.6, strike, strike + (end - strike) * 0.55)):
            pose = at(animation, when)
            draw(img, pose, ox + size * c + size / 2, oy + size * 0.86, size / 52, 62)
            if c == 2:
                far = max(p[2] for _, cs in solid(pose)[3:] for p in cs)
                if far < 9:
                    print(f"{style}/{name}: reaches only {far:.1f} px forward")
        d.text((ox + 3, oy + 2), f"{style}/{name}  {move.get('hit', {}).get('damage', 0)}", fill=(150, 30, 24))
    img.save(sys.argv[1])


if __name__ == "__main__":
    main()
