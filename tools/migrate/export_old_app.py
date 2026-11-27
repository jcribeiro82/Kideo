#!/usr/bin/env python3
"""
Moves the settings of the old debug test app (package org.smarttube.kids, "SmartTube Kids PT-PT") to Kideo without the
parent PIN: reads its data with `adb exec-out run-as` (debuggable builds only) and writes a configuration zip in the
same format as the app's "Exportar configuração" (KidsConfig/KidsConfigIO: config.json, allowlist.txt,
favorites.json, voice/), then pushes it to /sdcard/Download/kideo_config.zip. On a fresh Kideo install the first-run
screen offers "Importar configuração encontrada".

  python tools/migrate/export_old_app.py [--package org.smarttube.kids] [--out kideo_config.zip] [--no-push] [--no-voice]

--include-pin (this migration only) also copies the parent PIN exactly as the old app stores it (never printed), into
migration/pin.json; Kideo applies it only on its first-run import, when the device has no PIN yet.

Kept in sync with the app: the exported preference keys follow the skip list read from KidsConfig.java, the PIN
(settings_password, not a kids_* key) is never included, and the allow-list text is the one of
AllowedChannelData.exportToText. Needs adb (Android SDK platform-tools) in PATH and one device connected.
"""
import argparse
import io
import json
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
KIDS_CONFIG = os.path.join(ROOT, "common", "src", "main", "java", "com", "liskovsoft", "smartyoutubetv2", "common", "kids",
                           "KidsConfig.java")
GENERAL_DATA = os.path.join(ROOT, "common", "src", "main", "java", "com", "liskovsoft", "smartyoutubetv2", "common", "prefs",
                            "GeneralData.java")
VOICE_FILE = re.compile(r"^[A-Za-z0-9_.-]+$")
MAX_VOICE_FILES = 600


def adb_bytes(*args):
    return subprocess.run(["adb", "exec-out"] + list(args), check=True, capture_output=True).stdout


def run_as(package, command):
    return adb_bytes("run-as", package, "sh", "-c", command)


def skip_prefixes():
    """The app's own list (KidsConfig.SKIP_PREFIXES): counters and run state are never exported"""
    source = io.open(KIDS_CONFIG, encoding="utf-8").read()
    block = re.search(r"SKIP_PREFIXES\s*=\s*\{(.*?)\};", source, re.S).group(1)
    return re.findall(r'"([^"]+)"', block)


def config_constants():
    source = io.open(KIDS_CONFIG, encoding="utf-8").read()
    app = re.search(r'String APP\s*=\s*"([^"]+)"', source).group(1)
    fmt = int(re.search(r"int FORMAT\s*=\s*(\d+)", source).group(1))
    return app, fmt


def is_exported(key, skips):
    return key.startswith("kids_") and not any(key.startswith(p) for p in skips)


def read_prefs(xml_bytes):
    """SharedPreferences XML -> {key: (type, value)} with the KidsConfig type letters"""
    prefs = {}
    for node in ET.fromstring(xml_bytes):
        name = node.get("name")
        if node.tag == "string":
            prefs[name] = ("s", node.text or "")
        elif node.tag == "int":
            prefs[name] = ("i", int(node.get("value")))
        elif node.tag == "long":
            prefs[name] = ("l", int(node.get("value")))
        elif node.tag == "boolean":
            prefs[name] = ("b", node.get("value") == "true")
        elif node.tag == "float":
            prefs[name] = ("f", node.get("value"))
    return prefs


def pin_token(prefs):
    """The stored settings password: field of GeneralData's merged "general_data" preference (index read from the source)"""
    source = io.open(GENERAL_DATA, encoding="utf-8").read()
    index = int(re.search(r"mSettingsPassword\s*=\s*Helpers\.parseStr\(split,\s*(\d+)\)", source).group(1))
    names = [n for n in prefs if n == "general_data"] + sorted(n for n in prefs if n.endswith("_general_data"))
    for name in names:
        kind, value = prefs[name]
        if kind == "s" and value:
            fields = value.split("%OB%")
            token = fields[index] if len(fields) > index else None
            if token and token != "null":
                return token
    return None


def allowlist_text(json_text):
    """Same text as AllowedChannelData.exportToText()"""
    lines = ["# SmartTubeKids - canais permitidos (formato: ID do canal | nome; '- ' no início = desativado)"]
    for entry in json.loads(json_text or "[]"):
        line = ("- " if entry.get("disabled") else "") + entry["id"]
        for alias in entry.get("aliases", []):
            line += "," + alias
        if entry.get("name"):
            line += " | " + entry["name"]
        lines.append(line)
    return "\n".join(lines) + "\n"


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--package", default="org.smarttube.kids")
    parser.add_argument("--out", default=os.path.join(ROOT, "build", "kideo_config.zip"))
    parser.add_argument("--no-push", action="store_true", help="only write the zip here")
    parser.add_argument("--no-voice", action="store_true", help="leave the personal voice clips out")
    parser.add_argument("--include-pin", action="store_true",
                        help="keep the same parent PIN (copied as stored, never shown; applied only on a device without PIN)")
    args = parser.parse_args()

    pkg = args.package
    try:
        prefs_xml = run_as(pkg, "cat shared_prefs/%s_preferences.xml" % pkg)
    except subprocess.CalledProcessError as e:
        sys.exit("can't read the old app's data (is it a debug build, installed, and the device connected?): %s"
                 % (e.stderr or b"").decode(errors="replace").strip())
    prefs = read_prefs(prefs_xml)
    skips = skip_prefixes()
    app, fmt = config_constants()

    exported = {k: [t, v] for k, (t, v) in sorted(prefs.items()) if is_exported(k, skips)}
    voice_names = []
    if not args.no_voice:
        listing = run_as(pkg, "ls files/voice 2>/dev/null || true").decode(errors="replace").split()
        voice_names = [n for n in listing if VOICE_FILE.match(n) and (n.endswith((".ogg", ".mp3", ".wav")) or n == "pack.json")]
        voice_names = voice_names[:MAX_VOICE_FILES]
    config = {
        "format": fmt,
        "app": app,
        "created": int(time.time() * 1000),
        "voice": bool(voice_names),
        # no "themes" key: an export of a build from before the hero themes -> Kideo keeps the web hero
        "prefs": exported,
        "migration": "export_old_app",  # made by this script (the in-app export never carries the PIN)
    }
    pin = pin_token(prefs) if args.include_pin else None
    if args.include_pin and pin is None:
        print("no parent PIN set in the old app: nothing to copy")
    allowlist = allowlist_text(prefs.get("kids_allowed_channel_data", ("s", "[]"))[1])
    try:
        favorites = run_as(pkg, "cat files/kids_favorites.json")
    except subprocess.CalledProcessError:
        favorites = b"[]"

    os.makedirs(os.path.dirname(os.path.abspath(args.out)), exist_ok=True)
    with zipfile.ZipFile(args.out, "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("config.json", json.dumps(config, ensure_ascii=False, indent=1))
        z.writestr("allowlist.txt", allowlist)
        z.writestr("favorites.json", favorites)
        if pin is not None:
            z.writestr("migration/pin.json", json.dumps({"settingsPasswordToken": pin}))
        for name in voice_names:
            z.writestr("voice/" + name, run_as(pkg, "cat files/voice/" + name))
    print("%s: %d settings, %d channels, %d favourites, %d voice files" % (
        args.out, len(exported), allowlist.count("\n") - 1, len(json.loads(favorites.decode("utf-8") or "[]")), len(voice_names)))
    print("parent PIN: %s" % ("copied (hidden)" if pin is not None else "not included"))

    if not args.no_push:
        subprocess.run(["adb", "push", args.out, "/sdcard/Download/kideo_config.zip"], check=True)
        print("pushed to /sdcard/Download/kideo_config.zip - install Kideo, the first run offers to import it")


if __name__ == "__main__":
    main()
