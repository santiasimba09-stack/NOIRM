#!/usr/bin/env python3
"""Put reference images and the model, seen from the same angle, side by side (skill noirm-reference-reading).

    python3 -I tools/models/refcompare.py MODEL.bbmodel refs/shukaku/02_front_forest.png=0:5 refs/shukaku/01_threequarter_crouch.png=-35:15
    python3 -I tools/models/refcompare.py MODEL.bbmodel refs/x/a.png=30:10 --flat --out build/preview/compare.png

Each pair is IMAGE=YAW:PITCH[@X0,Y0,X1,Y1] (degrees; yaw 0 = the model faces the camera; positive yaw turns it to face
image-left (as preview.py's 'side'), negative image-right; pitch > 0 looks down). The optional box is where the subject sits in the reference (pixels, read off
`--grid`): the render's outline is then scaled and moved onto it, so proportions compare directly. --hide (e.g.
tail1) leaves a bone chain out of the render, to fit the body alone when the reference's tail is framed differently. One row per pair: the reference on the left, the render on the right, both the same height, with
a silhouette outline of the render drawn over a faint copy of the reference in the middle, so differences in shape and
proportion jump out. Options: --flat (untextured clay, for blockouts), --anim/--time (a pose), --height (row pixels).
Output: build/preview/<model>_compare.png. References stay local (refs/ is not committed: the art is copyrighted).
"""
import argparse
import os
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bbmodel as bb  # noqa: E402
import preview  # noqa: E402

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))


def render_view(doc, path, yaw, pitch, size, flat, anim, time, hide=()):
    preview.dw = doc.get('resolution', {}).get('width', 16)   # the UV resolution the renderer scales by
    preview.dh = doc.get('resolution', {}).get('height', 16)
    tex = preview.flat_texture() if flat else preview.load_texture(doc, path, None)
    pose = preview.animation_pose(doc, anim, time) if anim else {}
    for b in hide:
        pose.setdefault(b, {})['visible'] = False
    quads = bb.model_quads(doc, pose)
    pts = np.array([p for q in quads for p in q[1]])
    center = (pts.min(0) + pts.max(0)) / 2
    radius = np.linalg.norm(pts - center, axis=1).max()
    scale = (size * 0.46) / max(radius, 1e-3)
    return Image.fromarray(preview.render(quads, tex, yaw, pitch, size, scale, center))


def silhouette(img, bg):
    """A mask of the pixels that differ from the background colour."""
    a = np.asarray(img.convert('RGB'), dtype=np.int16)
    return (np.abs(a - np.array(bg, dtype=np.int16)).sum(-1) > 24)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('model')
    ap.add_argument('pairs', nargs='+', help='IMAGE=YAW:PITCH')
    ap.add_argument('--height', type=int, default=300)
    ap.add_argument('--flat', action='store_true')
    ap.add_argument('--anim')
    ap.add_argument('--time', type=float, default=0.0)
    ap.add_argument('--out')
    ap.add_argument('--hide', default='', help='comma-separated bones to leave out (e.g. tail1)')
    ap.add_argument('--grid', action='store_true', help='just write each reference with a 50 px grid (to read boxes)')
    args = ap.parse_args()
    doc = bb.load(args.model)
    h = args.height
    hide = [b for b in args.hide.split(',') if b]
    if args.grid:
        for pair in args.pairs:
            img_path = pair.split('=', 1)[0]
            im = Image.open(img_path).convert('RGB')
            d = ImageDraw.Draw(im)
            for x in range(0, im.width, 50):
                d.line([(x, 0), (x, im.height)], fill=(255, 0, 0) if x % 100 == 0 else (255, 160, 160))
                d.text((x + 2, 2), str(x), fill=(255, 0, 0))
            for y in range(0, im.height, 50):
                d.line([(0, y), (im.width, y)], fill=(255, 0, 0) if y % 100 == 0 else (255, 160, 160))
                d.text((2, y + 2), str(y), fill=(255, 0, 0))
            out = os.path.join(ROOT, 'build', 'preview', 'grid_' + os.path.basename(img_path))
            os.makedirs(os.path.dirname(out), exist_ok=True)
            im.save(out)
            print(out)
        return
    rows = []
    for pair in args.pairs:
        img_path, view = pair.rsplit('=', 1)
        box = None
        if '@' in view:
            view, b = view.split('@', 1)
            box = [float(v) for v in b.split(',')]
        yaw, pitch = preview.parse_view(view)
        ref0 = Image.open(img_path).convert('RGB')
        k = h / ref0.height
        ref = ref0.resize((max(1, round(ref0.width * k)), h))
        model = render_view(doc, args.model, yaw, pitch, h, args.flat, args.anim, args.time, hide).convert('RGB')
        # the outline comes from an untextured render: dark paint can't punch holes in it
        clay = render_view(doc, args.model, yaw, pitch, h, True, args.anim, args.time, hide).convert('RGB')
        mask = silhouette(clay, clay.getpixel((0, 0)))
        if box and mask.any():
            ys, xs = np.nonzero(mask)
            mx0, mx1, my0, my1 = xs.min(), xs.max() + 1, ys.min(), ys.max() + 1
            bx0, by0, bx1, by1 = (v * k for v in box)
            sc = (by1 - by0) / (my1 - my0)  # fit the heights, keep the render's own width: widths then compare
            crop = Image.fromarray(mask[my0:my1, mx0:mx1].astype(np.uint8) * 255)
            crop = crop.resize((max(1, round((mx1 - mx0) * sc)), max(1, round((my1 - my0) * sc))))
            canvas = np.zeros((h, ref.width), dtype=bool)
            cx = int(round((bx0 + bx1) / 2 - crop.width / 2))
            cy = int(round(by0))
            cm = np.asarray(crop) > 127
            y0, x0 = max(0, cy), max(0, cx)
            y1, x1 = min(h, cy + crop.height), min(ref.width, cx + crop.width)
            if y1 > y0 and x1 > x0:
                canvas[y0:y1, x0:x1] = cm[y0 - cy:y1 - cy, x0 - cx:x1 - cx]
            mask_on_ref = canvas
        else:
            mask_on_ref = np.zeros((h, ref.width), dtype=bool)
            ox = (ref.width - h) // 2
            for yy, xx in zip(*np.nonzero(mask)):
                if 0 <= xx + ox < ref.width:
                    mask_on_ref[yy, xx + ox] = True
        edge = np.asarray(Image.fromarray(mask_on_ref.astype(np.uint8) * 255).filter(ImageFilter.FIND_EDGES)) > 0
        edge = np.asarray(Image.fromarray(edge.astype(np.uint8) * 255).filter(ImageFilter.MaxFilter(3))) > 0
        # middle panel: a faint reference with the render's outline in red over it
        ghost = Image.blend(ref, Image.new('RGB', ref.size, (255, 255, 255)), 0.55)
        m = np.asarray(ghost).copy()
        m[edge] = (220, 30, 30)
        if box:
            d = ImageDraw.Draw(img_box := Image.fromarray(m))
            d.rectangle([v * k for v in box], outline=(30, 120, 255))
            m = np.asarray(img_box)
        mid = Image.fromarray(m)
        row = Image.new('RGB', (ref.width * 2 + h, h), (30, 32, 36))
        row.paste(ref, (0, 0))
        row.paste(mid, (ref.width, 0))
        row.paste(model, (ref.width * 2, 0))
        ImageDraw.Draw(row).text((4, 4), os.path.basename(img_path) + '  view ' + view, fill=(255, 255, 0))
        rows.append(row)
    width = max(r.width for r in rows)
    sheet = Image.new('RGB', (width, sum(r.height for r in rows)), (30, 32, 36))
    y = 0
    for r in rows:
        sheet.paste(r, (0, y))
        y += r.height
    out = args.out or os.path.join(ROOT, 'build', 'preview', os.path.splitext(os.path.basename(args.model))[0] + '_compare.png')
    os.makedirs(os.path.dirname(os.path.abspath(out)), exist_ok=True)
    sheet.save(out, optimize=True)
    print('%s  (%dx%d)' % (out, sheet.width, sheet.height))


if __name__ == '__main__':
    main()
