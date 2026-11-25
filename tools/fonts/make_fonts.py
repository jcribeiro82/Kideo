#!/usr/bin/env python3
"""
SmartTube Kids PT-PT - bundled fonts (kids build only: smarttubetv/src/stkids/assets/fonts/).

Downloads the fonts from the official google/fonts repository, makes static instances of the
variable Fredoka (SemiBold 600 and Bold 700, width 100) and subsets every font to
Basic Latin + Latin-1 Supplement + Latin Extended-A + common punctuation (all pt-PT accents).

  pip install fonttools
  python tools/fonts/make_fonts.py

Licences: Fredoka - SIL Open Font License 1.1 (tools/fonts/OFL-Fredoka.txt);
          Luckiest Guy - Apache License 2.0 (tools/fonts/LICENSE-LuckiestGuy.txt).
"""
import os
import shutil
import tempfile
import urllib.request

from fontTools.subset import Options, Subsetter
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer

BASE = "https://raw.githubusercontent.com/google/fonts/main/"
FREDOKA = "ofl/fredoka/Fredoka%5Bwdth,wght%5D.ttf"
LUCKIEST = "apache/luckiestguy/LuckiestGuy-Regular.ttf"
ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
OUT = os.path.join(ROOT, "smarttubetv", "src", "stkids", "assets", "fonts")
HERE = os.path.dirname(os.path.abspath(__file__))
UNICODES = list(range(0x20, 0x7F)) + list(range(0xA0, 0x180)) + \
    [0x2013, 0x2014, 0x2018, 0x2019, 0x201A, 0x201C, 0x201D, 0x201E, 0x2022, 0x2026, 0x20AC]


def download(path, tmp):
    target = os.path.join(tmp, os.path.basename(path).replace("%5B", "[").replace("%5D", "]"))
    urllib.request.urlretrieve(BASE + path, target)
    return target


def subset(font, target):
    options = Options()
    options.layout_features = ["kern", "liga", "calt", "ccmp", "locl", "mark", "mkmk"]
    options.name_IDs = ["*"]
    options.notdef_outline = True
    subsetter = Subsetter(options)
    subsetter.populate(unicodes=UNICODES)
    subsetter.subset(font)
    font.save(target)
    print("%s: %d KB" % (os.path.basename(target), os.path.getsize(target) // 1024))


def main():
    os.makedirs(OUT, exist_ok=True)
    tmp = tempfile.mkdtemp()
    try:
        fredoka = download(FREDOKA, tmp)
        for weight, name in ((600, "Fredoka-SemiBold.ttf"), (700, "Fredoka-Bold.ttf")):
            font = instancer.instantiateVariableFont(TTFont(fredoka), {"wght": weight, "wdth": 100})
            subset(font, os.path.join(OUT, name))
        subset(TTFont(download(LUCKIEST, tmp)), os.path.join(OUT, "LuckiestGuy-Regular.ttf"))
        for licence in ("OFL-Fredoka.txt", "LICENSE-LuckiestGuy.txt"):
            shutil.copy(os.path.join(HERE, licence), os.path.join(OUT, licence))
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


if __name__ == "__main__":
    main()
