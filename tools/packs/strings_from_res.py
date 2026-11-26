#!/usr/bin/env python3
"""
Writes a country pack's strings.json from the app's kids string resources (kids_* keys), e.g. the built-in pt-PT:

    python tools/packs/strings_from_res.py common/src/main/res/values-pt-rPT/kids_strings.xml packs/pt-PT/strings.json

A new language starts from the English file (common/src/main/res/values/kids_strings.xml) and is then translated.
"""
import json
import re
import sys
import xml.etree.ElementTree as ET


def unescape(text):
    # Android string escapes: \' \" \n \t \\ and @/? prefixes
    text = text or ""
    text = re.sub(r"\\(['\"])", r"\1", text)
    text = text.replace("\\n", "\n").replace("\\t", "\t").replace("\\\\", "\\")
    return text


def main():
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    root = ET.parse(sys.argv[1]).getroot()
    strings = {}
    for node in root.findall("string"):
        name = node.get("name", "")
        if name.startswith("kids_"):
            strings[name] = unescape("".join(node.itertext()))
    with open(sys.argv[2], "w", encoding="utf-8", newline="\n") as f:
        json.dump(strings, f, ensure_ascii=False, indent=1, sort_keys=True)
        f.write("\n")
    print(f"{len(strings)} strings -> {sys.argv[2]}")


if __name__ == "__main__":
    main()
