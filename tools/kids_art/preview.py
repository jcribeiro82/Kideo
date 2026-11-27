#!/usr/bin/env python3
"""
Preview of the generated vector art: converts the VectorDrawables to SVG and writes build/art-preview/index.html
(open it in a browser, or screenshot it headless:
  msedge --headless --screenshot=build/art-preview/preview.png --window-size=1400,1100 build/art-preview/index.html).
"""
import os
import sys
import xml.etree.ElementTree as ET

A = "{http://schemas.android.com/apk/res/android}"
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.join(HERE, "..", "..")
RES = os.path.join(ROOT, "smarttubetv", "src", "stkids", "res")
OUT = os.path.join(ROOT, "build", "art-preview")
NAMES = ["kids_icon_legacy", "kids_icon_foreground", "kids_banner", "kids_logo", "kids_logo_web", "kids_splash",
         "kids_web_background", "kids_loader_vector", "kids_loader_web_vector"]


def color(value):
    if not value or not value.startswith("#"):
        return None, 1.0
    v = value[1:]
    if len(v) == 8:
        return "#" + v[2:], int(v[:2], 16) / 255.0
    return "#" + v, 1.0


def convert(node):
    tag = node.tag
    if tag == "group":
        tx = float(node.get(A + "translateX", 0))
        ty = float(node.get(A + "translateY", 0))
        sx = float(node.get(A + "scaleX", 1))
        sy = float(node.get(A + "scaleY", 1))
        px = float(node.get(A + "pivotX", 0))
        py = float(node.get(A + "pivotY", 0))
        rot = float(node.get(A + "rotation", 0))
        transform = "translate(%s %s) translate(%s %s) rotate(%s) scale(%s %s) translate(%s %s)" % (
            tx, ty, px, py, rot, sx, sy, -px, -py)
        return '<g transform="%s">%s</g>' % (transform, "".join(convert(c) for c in node))
    if tag == "path":
        fill, fill_alpha = color(node.get(A + "fillColor"))
        stroke, stroke_alpha = color(node.get(A + "strokeColor"))
        attrs = ['d="%s"' % node.get(A + "pathData")]
        attrs.append('fill="%s"' % (fill or "none"))
        attrs.append('fill-opacity="%s"' % (float(node.get(A + "fillAlpha", 1)) * fill_alpha))
        if stroke:
            attrs.append('stroke="%s"' % stroke)
            attrs.append('stroke-opacity="%s"' % (float(node.get(A + "strokeAlpha", 1)) * stroke_alpha))
            attrs.append('stroke-width="%s"' % node.get(A + "strokeWidth", "1"))
            attrs.append('stroke-linecap="%s"' % node.get(A + "strokeLineCap", "butt"))
            attrs.append('stroke-linejoin="%s"' % node.get(A + "strokeLineJoin", "miter"))
        return "<path %s/>" % " ".join(attrs)
    return ""


def main():
    os.makedirs(OUT, exist_ok=True)
    cells = []
    for name in NAMES:
        path = os.path.join(RES, "drawable", name + ".xml")
        root = ET.parse(path).getroot()
        w = root.get(A + "viewportWidth")
        h = root.get(A + "viewportHeight")
        svg = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 %s %s" width="%s" height="%s">%s</svg>' % (
            w, h, min(600, float(w) * 2.5), min(600, float(w) * 2.5) * float(h) / float(w), "".join(convert(c) for c in root))
        cells.append('<div style="display:inline-block;margin:8px;vertical-align:top;background:#555;padding:6px">'
                     '<div style="color:#fff;font:14px sans-serif">%s</div>%s</div>' % (name, svg))
    with open(os.path.join(OUT, "index.html"), "w", encoding="utf-8") as f:
        f.write("<html><body style='background:#333;margin:0'>%s</body></html>" % "".join(cells))
    print(os.path.join(OUT, "index.html"))


if __name__ == "__main__":
    sys.exit(main())
