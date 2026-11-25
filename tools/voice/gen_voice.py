#!/usr/bin/env python3
"""
SmartTube Kids PT-PT - hero voice pack generator (pt-PT neural voice via edge-tts).

Every phrase in phrases.txt is synthesised as ONE whole sentence (no concatenation):
  <key>.ogg        generic phrase (no names)
  <key>__nome.ogg  same phrase with the child's and/or hero's name inside (only phrases that have a named version)

Requirements: Python 3.8+, `pip install "edge-tts>=7.3"` (6.x fails with HTTP 403).
Optional: ffmpeg on PATH -> smaller Ogg Vorbis clips; without ffmpeg the clips stay MP3 (the app plays both).

Usage:
  python gen_voice.py --name José --hero SpyD --hero-say Spai-Di   # pack in tools/voice/out/pack (generic + named)
  python gen_voice.py --name José --hero SpyD --hero-say Spai-Di --zip   # also tools/voice/out/voz.zip (parent imports it: Download/voz.zip)
  python gen_voice.py --bundle                              # generic phrases into smarttubetv/src/stkids/assets/voice/

Put the pack on the device (debug build):
  adb push tools/voice/out/pack /sdcard/Download/voz      (then Settings -> SmartTube Kids -> Importar pack de voz)

NOTE: the generated audio isn't committed (the licence of the speech service is unclear); the output folders are gitignored.
NOTE: Android 5 can't play Opus inside .ogg, so the clips are Ogg Vorbis (mono, small).
"""

import argparse
import asyncio
import os
import re
import shutil
import subprocess
import sys
import tempfile
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
DEFAULT_VOICE = "pt-PT-DuarteNeural"
DEFAULT_RATE = "+15%"
DEFAULT_PITCH = "+35Hz"
NAMED_SUFFIX = "__nome"


def read_phrases(path):
    phrases = []
    with open(path, encoding="utf-8") as f:
        for raw in f:
            line = raw.strip()
            if not line or line.startswith("#"):
                continue
            parts = [p.strip() for p in line.split("|")]
            if len(parts) < 2:
                continue
            key, generic = parts[0], parts[1]
            named = parts[2] if len(parts) > 2 and parts[2] else None
            phrases.append((key, generic, named))
    return phrases


def spoken_text(named, args):
    """
    Text for synthesis: the names with their spoken spelling and no commas next to the names
    (a comma makes the voice pause too long): 'Muito bem, {nome}!' -> 'Muito bem José!'.
    The on-screen text in the app keeps the normal punctuation.
    """
    text = re.sub(r"\s*,\s*(\{nome\}|\{heroi\})", r" \1", named)
    text = re.sub(r"(\{nome\}|\{heroi\})\s*,", r"\1", text)
    text = text.replace("{nome}", args.name_say or args.name or "").replace("{heroi}", args.hero_say or args.hero)
    return re.sub(r"\s+", " ", text).strip()


async def synthesise(text, mp3_path, voice, rate, pitch):
    import edge_tts  # pip install "edge-tts>=7.3"
    communicate = edge_tts.Communicate(text, voice, rate=rate, pitch=pitch)
    await communicate.save(mp3_path)


def to_ogg(mp3_path, ogg_path):
    # Ogg Vorbis, mono, 22 kHz, ~32 kbps (plays on Android 5)
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", mp3_path,
                    "-ac", "1", "-ar", "22050", "-c:a", "libvorbis", "-q:a", "2", ogg_path], check=True)


async def generate(phrases, out_dir, args, named_only=False, generic_only=False):
    os.makedirs(out_dir, exist_ok=True)
    tmp = tempfile.mkdtemp()
    count = 0
    try:
        for key, generic, named in phrases:
            jobs = []
            if not named_only:
                jobs.append((key, generic))
            if named and not generic_only:
                text = spoken_text(named, args)
                if args.name or "{nome}" not in named:
                    jobs.append((key + NAMED_SUFFIX, text))
            for file_key, text in jobs:
                ext = ".ogg" if args.format == "ogg" else ".mp3"
                ogg = os.path.join(out_dir, file_key + ext)
                if os.path.exists(ogg) and not args.force:
                    continue
                mp3 = os.path.join(tmp, file_key + ".mp3")
                print(f"{file_key}: {text}")
                await synthesise(text, mp3, args.voice, args.rate, args.pitch)
                if args.format == "ogg":
                    to_ogg(mp3, ogg)
                else:
                    shutil.move(mp3, ogg)
                count += 1
    finally:
        shutil.rmtree(tmp, ignore_errors=True)
    return count


def write_metadata(out_dir, args):
    """Reference only: the names and spoken spellings used for this pack (the app only stores the written names)"""
    import json
    with open(os.path.join(out_dir, "pack.json"), "w", encoding="utf-8") as f:
        json.dump({"name": args.name, "name_say": args.name_say or args.name, "hero": args.hero,
                   "hero_say": args.hero_say or args.hero, "voice": args.voice, "rate": args.rate, "pitch": args.pitch},
                  f, ensure_ascii=False, indent=2)


def main():
    parser = argparse.ArgumentParser(description="SmartTube Kids PT-PT voice pack generator")
    parser.add_argument("--name", default="", help="child's name (only goes into the local pack)")
    parser.add_argument("--hero", default="Herói", help="hero's name")
    parser.add_argument("--name-say", default="", help="how to say the child's name (spelling for the voice), default --name")
    parser.add_argument("--hero-say", default="", help="how to say the hero's name, e.g. --hero SpyD --hero-say Spai-Di")
    parser.add_argument("--voice", default=DEFAULT_VOICE)
    parser.add_argument("--rate", default=DEFAULT_RATE)
    parser.add_argument("--pitch", default=DEFAULT_PITCH)
    parser.add_argument("--phrases", default=os.path.join(HERE, "phrases.txt"))
    parser.add_argument("--out", default=os.path.join(HERE, "out", "pack"))
    parser.add_argument("--zip", action="store_true", help="also write out/voz.zip")
    parser.add_argument("--bundle", action="store_true",
                        help="write the generic phrases into smarttubetv/src/stkids/assets/voice/ (built into the APK)")
    parser.add_argument("--format", default="auto", choices=["auto", "ogg", "mp3"],
                        help="ogg (needs ffmpeg) or mp3; auto = ogg if ffmpeg is available")
    parser.add_argument("--force", action="store_true", help="regenerate existing files")
    args = parser.parse_args()

    if args.format == "auto":
        args.format = "ogg" if shutil.which("ffmpeg") else "mp3"
    if args.format == "ogg" and shutil.which("ffmpeg") is None:
        sys.exit("ffmpeg not found on PATH (use --format mp3)")
    print(f"format: {args.format}")

    phrases = read_phrases(args.phrases)
    print(f"{len(phrases)} phrases, voice {args.voice} rate {args.rate} pitch {args.pitch}")

    if args.bundle:
        bundle_dir = os.path.join(ROOT, "smarttubetv", "src", "stkids", "assets", "voice")
        n = asyncio.run(generate(phrases, bundle_dir, args, generic_only=True))
        print(f"bundled {n} generic clips in {bundle_dir}")
        return

    n = asyncio.run(generate(phrases, args.out, args))
    print(f"generated {n} clips in {args.out}")
    write_metadata(args.out, args)

    if args.zip:
        zip_path = os.path.join(os.path.dirname(args.out), "voz.zip")
        with zipfile.ZipFile(zip_path, "w", zipfile.ZIP_STORED) as z:
            for name in sorted(os.listdir(args.out)):
                if name.endswith(".ogg") or name.endswith(".mp3"):
                    z.write(os.path.join(args.out, name), name)
        print(f"zip: {zip_path}")


if __name__ == "__main__":
    main()
