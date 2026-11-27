#!/usr/bin/env python3
"""
Writes the "Kideo" wordmark as vector path data (Fredoka Bold outlines, SIL OFL) for gen_kids_art.sh:
tools/kids_art/kideo_wordmark.txt = "<width> <path data>", the path in a box 10 units high (cap height = 10, top = 0,
y down) like the block font of the generator.

    pip install fonttools && python tools/kids_art/wordmark.py
"""
import os

from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.transformPen import TransformPen
from fontTools.ttLib import TTFont

HERE = os.path.dirname(os.path.abspath(__file__))
FONT = os.path.join(HERE, "..", "..", "smarttubetv", "src", "stkids", "assets", "fonts", "Fredoka-Bold.ttf")
TEXT = "Kideo"


def main():
    font = TTFont(FONT)
    glyphs = font.getGlyphSet()
    cmap = font.getBestCmap()
    cap = font["OS/2"].sCapHeight or 700
    scale = 10.0 / cap
    pen = SVGPathPen(glyphs, ntos=lambda v: ("%.2f" % v).rstrip("0").rstrip("."))
    x = 0.0
    for ch in TEXT:
        name = cmap[ord(ch)]
        # font units (y up, baseline 0) -> box units (y down, cap top = 0)
        glyphs[name].draw(TransformPen(pen, (scale, 0, 0, -scale, x * scale, 10.0)))
        x += glyphs[name].width
    width = x * scale
    out = os.path.join(HERE, "kideo_wordmark.txt")
    with open(out, "w", encoding="utf-8", newline="\n") as f:
        f.write("%.2f %s\n" % (width, pen.getCommands()))
    print("%s: width %.2f" % (out, width))


if __name__ == "__main__":
    main()
