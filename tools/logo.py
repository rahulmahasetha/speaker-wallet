#!/usr/bin/env python3
"""Draws the Suna logo (a loudspeaker marked Rs) and writes the app icons and logo/*.svg.

Needs: pip install shapely fonttools brotli
Usage: logo.py <poppins-latin-700-normal.woff2>   (Poppins Bold, SIL Open Font License)
"""
import math, pathlib, sys
from fontTools.ttLib import TTFont
from fontTools.pens.recordingPen import DecomposingRecordingPen
from shapely import affinity
from shapely.geometry import LineString, Polygon
from shapely.geometry.polygon import orient
from shapely.ops import unary_union

ROOT = pathlib.Path(__file__).resolve().parent.parent
INK, GOLD = "#16181D", "#FFB81C"

def word(font, text, height, cx, cy):
    f = TTFont(font); gs = f.getGlyphSet(); cmap = f.getBestCmap(); x = 0; rings = []
    for ch in text:
        pen = DecomposingRecordingPen(gs); gs[cmap[ord(ch)]].draw(pen); cur = []
        for op, a in pen.value:
            if op == "moveTo": cur = [a[0]]
            elif op == "lineTo": cur.append(a[0])
            elif op in ("qCurveTo", "curveTo"):
                assert op == "qCurveTo"; s, pts = cur[-1], list(a)
                for k in range(len(pts) - 1):
                    c = pts[k]; e = pts[k + 1] if k == len(pts) - 2 else ((c[0] + pts[k + 1][0]) / 2, (c[1] + pts[k + 1][1]) / 2)
                    cur += [((1 - t) ** 2 * s[0] + 2 * t * (1 - t) * c[0] + t * t * e[0], (1 - t) ** 2 * s[1] + 2 * t * (1 - t) * c[1] + t * t * e[1]) for t in (i / 10 for i in range(1, 11))]
                    s = e
            else: rings.append([(px + x, -py) for px, py in cur])
        x += gs[cmap[ord(ch)]].width
    shape = Polygon()
    for r in sorted((Polygon(r).buffer(0) for r in rings), key=lambda p: -p.area): shape = shape.symmetric_difference(r)
    x0, y0, x1, y1 = shape.bounds; s = height / (y1 - y0)
    return affinity.translate(affinity.scale(shape, s, s, origin=(0, 0)), cx - s * (x0 + x1) / 2, cy - s * (y0 + y1) / 2)

def wave(r, a, w): return LineString([(55 + r * math.cos(t), 54 + r * math.sin(t)) for t in (math.radians(-a + 2 * a * i / 40) for i in range(41))]).buffer(w / 2, 16)

def path(g):
    out = ""
    for p in (g.geoms if hasattr(g, "geoms") else [g]):
        p = orient(p.simplify(.012))   # holes run the other way, so no fill rule is needed
        for r in [p.exterior, *p.interiors]: out += "M" + "L".join(f"{x:.2f},{y:.2f}" for x, y in list(r.coords)[:-1]) + "Z"
    return out

def main(font):
    horn = Polygon([(26, 44.5), (35.5, 44.5), (56, 31), (61, 31), (61, 77), (56, 77), (35.5, 63.5), (26, 63.5)]).buffer(-1.5).buffer(3.4, 32).buffer(-1.9)
    rs = word(font, "Rs", 12.5, 46.6, 54); waves = unary_union([wave(16, 42, 4), wave(24.5, 40, 4)])
    mark = affinity.translate(unary_union([horn.difference(rs), waves]), -.3, 0); d = path(mark)
    svg = lambda vb, body: f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{vb}">{body}</svg>\n'
    out = ROOT / "logo"; out.mkdir(exist_ok=True)
    m = f'<path fill="{INK}" d="{d}"/>'
    (out / "suna-logo.svg").write_text(svg("18 18 72 72", f'<path fill="{GOLD}" d="M18 18h72v72H18z"/>{m}'))
    (out / "suna-logo-round.svg").write_text(svg("18 18 72 72", f'<circle cx="54" cy="54" r="36" fill="{GOLD}"/>{m}'))
    (out / "suna-logo-one-colour.svg").write_text(svg("22 24 64 60", m))
    res = ROOT / "app/src/main/res"
    for name in ("ic_foreground", "ic_mono"):   # ic_mono is for themed icons on Android 13 and newer
        (res / f"drawable/{name}.xml").write_text(f'''<?xml version="1.0" encoding="utf-8"?>
<!-- A loudspeaker marked Rs. Drawn by tools/logo.py. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <path android:fillColor="{INK}" android:pathData="{d}" />
</vector>
''')
    print(d)

if __name__ == "__main__": main(sys.argv[1])
