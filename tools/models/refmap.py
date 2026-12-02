#!/usr/bin/env python3
"""Map the parts of a subject in reference images, then compare a model with the map part by part
(skills noirm-ref-part-map and noirm-reference-reading).

A map is one JSON per reference image, next to it: refs/<subject>/<image>.map.json
    {
      "view": "0:-5",                         camera for the model (yaw:pitch, as preview.py)
      "parts":  {"body": [x0, y0, x1, y1], "head": [...], "arm_r": [...], "hand_r": [...], ...},   boxes, image pixels
      "points": {"shoulder_r": [x, y], "elbow_r": [x, y], "wrist_r": [x, y], "tail_root": [x, y], "tail_top": [x, y], ...},
      "lines":  {"tail": [[x, y], ...]},      centre lines (tails, snakes, tentacles), root first
      "widths": {"tail": 60}                  their thickness in pixels
    }
Part names are the model's: <part>_l is the creature's own left. And refs/<subject>/parts.json says which bones make
each part: {"body": ["body", "-tail1", "-arm_l", "-arm_r", "-head"], "head": ["head"], "tail": ["tail1"], ...}
("name" = that bone and everything under it, "-name" = leave that subtree out). Points name bones whose pivot they are
({"shoulder_r": "arm_r", "elbow_r": "forearm_r"}, under "points" in parts.json); "tail_tip": "tail18!" = the far end
of that bone's cubes.

    python3 -I tools/models/refmap.py draw refs/shukaku/*.png              # check the maps: each image with its map
    python3 -I tools/models/refmap.py compare MODEL refs/shukaku/*.png     # the model's parts over the map + a diff list

compare fits the model to the map's "body" box (same height, same bottom centre), draws the reference's parts (thin)
and the model's (thick) in one colour per part, its points as dots and its centre lines, and prints for every part
its size and position in body heights, reference vs model, worst first. Output: build/preview/refmap_*.png.
"""
import argparse
import json
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bbmodel as bb  # noqa: E402
import preview  # noqa: E402

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
COLOURS = [(230, 60, 60), (60, 160, 240), (60, 200, 90), (240, 180, 40), (200, 80, 220), (40, 210, 210),
           (255, 120, 40), (150, 150, 255), (170, 230, 70), (255, 90, 160), (120, 90, 60), (240, 240, 240)]


def colour(name, names):
    return COLOURS[sorted(names).index(name) % len(COLOURS)]


def load_map(img_path):
    p = os.path.splitext(img_path)[0] + '.map.json'
    if not os.path.exists(p):
        return None
    with open(p, encoding='utf-8') as f:
        return json.load(f)


# ---------------------------------------------------------------- the model: quads and pivots per bone

def bone_geometry(doc):
    """{bone: [world points of its own cubes]}, {bone: world pivot}, {bone: parent}, {bone: [children]}."""
    by_uuid = {e['uuid']: e for e in doc.get('elements', []) if e.get('type', 'cube') == 'cube'}
    pts, pivots, parent, children = {}, {}, {}, {}

    def xf(stack, p):
        for (pivot, rot) in reversed(stack):
            p = bb.rotate(p, pivot, rot)
        return p

    def walk(node, stack, par):
        name = node['name']
        parent[name] = par
        children.setdefault(name, [])
        if par:
            children.setdefault(par, []).append(name)
        pivots[name] = xf(stack, tuple(node.get('origin', [0, 0, 0])))
        own = stack + [(tuple(node.get('origin', [0, 0, 0])), node.get('rotation', [0, 0, 0]))]
        pts[name] = []
        for ch in node.get('children', []):
            if isinstance(ch, str):
                c = by_uuid.get(ch)
                if c:
                    for side, q, uv, n, t in bb.cube_quads(c, doc.get('meta', {}).get('box_uv', False)):
                        pts[name].extend(xf(own, p) for p in q)
            else:
                walk(ch, own, name)

    for n in doc.get('outliner', []):
        if isinstance(n, dict):
            walk(n, [], None)
    return pts, pivots, parent, children


def subtree(name, children):
    out = [name]
    for c in children.get(name, []):
        out.extend(subtree(c, children))
    return out


def part_points(spec, pts, children):
    keep, drop = set(), set()
    for s in spec:
        (drop if s.startswith('-') else keep).update(subtree(s.lstrip('-'), children))
    out = []
    for b in keep - drop:
        out.extend(pts.get(b, []))
    return out


def project(points, yaw, pitch):
    M = preview.view_matrix(yaw, pitch)
    P = np.asarray(points, dtype=np.float64) @ M.T
    return np.stack([P[:, 0], -P[:, 1]], axis=1)   # screen x right, y down (model units)


# ---------------------------------------------------------------- drawing

def draw_map(d, mp, names, width=1, k=1.0):
    for n, b in mp.get('parts', {}).items():
        c = colour(n, names)
        d.rectangle([v * k for v in b], outline=c, width=width)
        d.text((b[0] * k + 2, b[1] * k + 1), n, fill=c)
    for n, line in mp.get('lines', {}).items():
        c = colour(n, names)
        d.line([(x * k, y * k) for x, y in line], fill=c, width=max(1, int(mp.get('widths', {}).get(n, 4) * k / 6)))
    for n, (x, y) in mp.get('points', {}).items():
        d.ellipse([x * k - 3, y * k - 3, x * k + 3, y * k + 3], outline=(255, 255, 255), fill=(0, 0, 0))
        d.text((x * k + 4, y * k - 4), n, fill=(255, 255, 255))


def all_names(mp, cfg=None):
    names = set(mp.get('parts', {})) | set(mp.get('lines', {}))
    if cfg:
        names |= set(cfg.get('parts', {}))
    return names


def cmd_draw(args):
    for img_path in args.images:
        mp = load_map(img_path)
        if not mp:
            print('no map for', img_path)
            continue
        im = Image.open(img_path).convert('RGB')
        k = max(1.0, 600 / im.width)
        im = im.resize((round(im.width * k), round(im.height * k)))
        draw_map(ImageDraw.Draw(im), mp, all_names(mp), 2, k)
        out = os.path.join(ROOT, 'build', 'preview', 'refmap_' + os.path.basename(img_path))
        os.makedirs(os.path.dirname(out), exist_ok=True)
        im.save(out)
        print(out)


def cmd_compare(args):
    doc = bb.load(args.model)
    pts, pivots, parent, children = bone_geometry(doc)
    subject = os.path.dirname(args.images[0])
    with open(os.path.join(subject, 'parts.json'), encoding='utf-8') as f:
        cfg = json.load(f)
    rows, report = [], []
    for img_path in args.images:
        mp = load_map(img_path)
        if not mp or 'body' not in mp.get('parts', {}):
            print('skipping (no map or no body box):', img_path)
            continue
        yaw, pitch = preview.parse_view(mp['view'])
        names = all_names(mp, cfg)
        # the model's parts on screen (model units)
        mparts = {}
        for n, spec in cfg['parts'].items():
            p = part_points(spec, pts, children)
            if p:
                s = project(p, yaw, pitch)
                mparts[n] = [s[:, 0].min(), s[:, 1].min(), s[:, 0].max(), s[:, 1].max()]
        mpoints = {}
        for n, spec in cfg.get('points', {}).items():
            bone = spec.rstrip('!')
            if spec.endswith('!'):   # the far end of the bone's own cubes (from its pivot)
                own = np.asarray(pts.get(bone, []))
                if len(own):
                    pv = np.asarray(pivots[bone])
                    far = own[np.argmax(((own - pv) ** 2).sum(1))]
                    mpoints[n] = project([far], yaw, pitch)[0]
            elif bone in pivots:
                mpoints[n] = project([pivots[bone]], yaw, pitch)[0]
        # fit: the model's body box onto the map's (same height, same bottom centre)
        rb = mp['parts']['body']
        mb = mparts['body']
        sc = (rb[3] - rb[1]) / max(1e-6, mb[3] - mb[1])
        ox = (rb[0] + rb[2]) / 2 - sc * (mb[0] + mb[2]) / 2
        oy = rb[3] - sc * mb[3]
        fit = lambda x, y: (ox + sc * x, oy + sc * y)
        im = Image.open(img_path).convert('RGB')
        k = max(1.0, 600 / im.width)
        im = Image.blend(im, Image.new('RGB', im.size, (255, 255, 255)), 0.45).resize((round(im.width * k), round(im.height * k)))
        d = ImageDraw.Draw(im)
        draw_map(d, mp, names, 1, k)
        H = rb[3] - rb[1]
        for n, b in mparts.items():
            x0, y0 = fit(b[0], b[1])
            x1, y1 = fit(b[2], b[3])
            c = colour(n, names)
            d.rectangle([x0 * k, y0 * k, x1 * k, y1 * k], outline=c, width=3)
            if n in mp.get('parts', {}):
                r = mp['parts'][n]
                for what, rv, mv in (('width', (r[2] - r[0]) / H, (x1 - x0) / H), ('height', (r[3] - r[1]) / H, (y1 - y0) / H),
                                     ('centre x', ((r[0] + r[2]) / 2 - (rb[0] + rb[2]) / 2) / H, ((x0 + x1) / 2 - (rb[0] + rb[2]) / 2) / H),
                                     ('centre y', (rb[3] - (r[1] + r[3]) / 2) / H, (rb[3] - (y0 + y1) / 2) / H)):
                    report.append((abs(mv - rv), os.path.basename(img_path), n, what, rv, mv))
        for n, (x, y) in mpoints.items():
            fx, fy = fit(x, y)
            d.ellipse([fx * k - 5, fy * k - 5, fx * k + 5, fy * k + 5], fill=(255, 40, 40))
            d.text((fx * k + 6, fy * k), n, fill=(200, 0, 0))
            if n in mp.get('points', {}):
                rx, ry = mp['points'][n]
                d.line([(rx * k, ry * k), (fx * k, fy * k)], fill=(255, 0, 0), width=1)
                report.append((math.hypot(fx - rx, fy - ry) / H, os.path.basename(img_path), n, 'point offset', 0.0,
                               math.hypot(fx - rx, fy - ry) / H))
        d.text((4, 4), os.path.basename(img_path) + '  view ' + mp['view'] + '  thin = reference, thick = model',
               fill=(0, 0, 0))
        rows.append(im)
    if not rows:
        return
    width = max(r.width for r in rows)
    sheet = Image.new('RGB', (width, sum(r.height for r in rows)), (30, 32, 36))
    y = 0
    for r in rows:
        sheet.paste(r, (0, y))
        y += r.height
    out = args.out or os.path.join(ROOT, 'build', 'preview', 'refmap_compare_' + os.path.splitext(os.path.basename(args.model))[0] + '.png')
    os.makedirs(os.path.dirname(out), exist_ok=True)
    sheet.save(out, optimize=True)
    print(out)
    print('%-28s %-12s %-13s %8s %8s %8s' % ('reference', 'part', 'measure', 'ref', 'model', 'diff'))
    for err, ref, n, what, rv, mv in sorted(report, reverse=True)[:args.top]:
        print('%-28s %-12s %-13s %8.2f %8.2f %+8.2f' % (ref[:28], n, what, rv, mv, mv - rv))
    print('(sizes and positions in body heights; centre y measured up from the body box bottom)')


def main():
    ap = argparse.ArgumentParser()
    sub = ap.add_subparsers(dest='cmd', required=True)
    d = sub.add_parser('draw')
    d.add_argument('images', nargs='+')
    c = sub.add_parser('compare')
    c.add_argument('model')
    c.add_argument('images', nargs='+')
    c.add_argument('--out')
    c.add_argument('--top', type=int, default=25)
    args = ap.parse_args()
    (cmd_draw if args.cmd == 'draw' else cmd_compare)(args)


if __name__ == '__main__':
    main()
