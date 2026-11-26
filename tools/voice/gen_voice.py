#!/usr/bin/env python3
"""
SmartTube Kids PT-PT - hero voice pack generator (pt-PT neural voice via edge-tts + optional Praat effect).

Every phrase in phrases.txt is synthesised as ONE whole sentence (no concatenation):
  key | generic phrase | phrase with {nome}/{heroi} (optional) | @voz=<preset> (optional, any column after the 2nd)
  <key>.ogg        generic phrase (no names)
  <key>__nome.ogg  same phrase with the child's and/or hero's name inside (only phrases that have a named version)

Requirements: Python 3.8+ and `pip install -r tools/voice/requirements.txt`
  edge-tts>=7.3 (6.x fails with HTTP 403), praat-parselmouth (voice effect, reads the MP3), soundfile (writes Ogg Vorbis).
  ffmpeg is NOT needed (it's only used as a fallback when parselmouth/soundfile are missing).

Voices (presets; a phrase without @voz uses "heroi"):
  heroi       pt-PT-DuarteNeural  +0%   +0Hz   effect "child"   (the hero; --voice/--rate/--pitch/--effect change it)
  treinadora  pt-PT-RaquelNeural  +12%  +10Hz  no effect        (optional coach voice; not used by default)
  --preset nome=VOZ,RATE,PITCH[,EFFECT] changes or adds a preset (repeatable; EFFECT = child | none).

Effect "child" (Praat "Change gender" via praat-parselmouth) turns the adult voice into a boy's voice:
  pitch floor 75 Hz, pitch ceiling 600 Hz, formant shift ratio 1.22 (--formant), new pitch median 270 Hz (--median),
  pitch range factor 1.5 (--range), duration factor 0.88 (--duration, < 1 = faster); then peak-normalised to 0.95 and
  written as Ogg Vorbis mono with soundfile. The parameters go into pack.json.

Usage:
  python gen_voice.py --name José --hero Heroi --hero-say Eroi   # pack in tools/voice/out/pack (generic + named)
  python gen_voice.py --name José --zip                          # also tools/voice/out/voz.zip (parent imports it: Download/voz.zip)
  python gen_voice.py --bundle                                    # generic phrases into smarttubetv/src/stkids/assets/voice/
  python gen_voice.py --median 250 --formant 1.18 --force         # a slightly older-sounding hero
  python gen_voice.py --effect none --rate +15% --pitch +35Hz --force   # the previous voice (no effect)
  python gen_voice.py --generic-only --phrases packs/en-GB/phrases.txt --voice en-GB-MaisieNeural --effect none --out DIR
  python gen_voice.py --named-only --name Rita --out DIR/names/rita     # names library (tools/packs/build_pack.py)

Put the pack on the device (debug build):
  adb push tools/voice/out/pack /sdcard/Download/voz      (then Settings -> SmartTube Kids -> Importar pack de voz)

NOTE: the generated audio isn't committed (the licence of the speech service is unclear); the output folders are gitignored.
NOTE: Android 5 can't play Opus inside .ogg, so the clips are Ogg Vorbis (mono, small).
"""

import argparse
import asyncio
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import time
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
DEFAULT_VOICE = "pt-PT-DuarteNeural"
DEFAULT_RATE = "+0%"
DEFAULT_PITCH = "+0Hz"
NAMED_SUFFIX = "__nome"
HERO_PRESET = "heroi"
EFFECT_CHILD = "child"
EFFECT_NONE = "none"
# Praat "Change gender" parameters of the "child" effect (overridable on the command line)
CHILD_EFFECT = {
    "pitch_floor": 75.0,
    "pitch_ceiling": 600.0,
    "formant_shift": 1.22,
    "pitch_median": 270.0,
    "pitch_range": 1.5,
    "duration": 0.88,
    "peak": 0.95,
}
DEFAULT_PRESETS = {
    HERO_PRESET: {"voice": DEFAULT_VOICE, "rate": DEFAULT_RATE, "pitch": DEFAULT_PITCH, "effect": EFFECT_CHILD},
    "treinadora": {"voice": "pt-PT-RaquelNeural", "rate": "+12%", "pitch": "+10Hz", "effect": EFFECT_NONE},  # optional coach
}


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
            preset = HERO_PRESET
            named = None
            for extra in parts[2:]:
                if extra.startswith("@voz="):
                    preset = extra[len("@voz="):].strip() or HERO_PRESET
                elif extra and named is None:
                    named = extra
            phrases.append((key, generic, named, preset))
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


def has_python_audio():
    try:
        import parselmouth  # noqa: F401
        import soundfile  # noqa: F401
        return True
    except ImportError:
        return False


def process_audio(mp3_path, ogg_path, effect, params):
    """
    Reads the MP3 with Praat (parselmouth), applies the effect (or none), peak-normalises and writes Ogg Vorbis mono
    with soundfile.
    """
    import numpy as np
    import parselmouth
    import soundfile
    from parselmouth.praat import call

    sound = parselmouth.Sound(mp3_path)
    if sound.n_channels > 1:
        sound = sound.convert_to_mono()
    if effect == EFFECT_CHILD:
        sound = call(sound, "Change gender", params["pitch_floor"], params["pitch_ceiling"], params["formant_shift"],
                     params["pitch_median"], params["pitch_range"], params["duration"])
    samples = np.asarray(sound.values[0], dtype=np.float64)
    peak = float(np.max(np.abs(samples))) if samples.size else 0.0
    if peak > 0:
        samples = samples * (params["peak"] / peak)
    soundfile.write(ogg_path, samples.astype(np.float32), int(round(sound.sampling_frequency)),
                    format="OGG", subtype="VORBIS")


def to_ogg_ffmpeg(mp3_path, ogg_path):
    # Fallback without parselmouth/soundfile: Ogg Vorbis, mono, 22 kHz, ~32 kbps (plays on Android 5), no effect
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", mp3_path,
                    "-ac", "1", "-ar", "22050", "-c:a", "libvorbis", "-q:a", "2", ogg_path], check=True)


async def generate(phrases, out_dir, args, named_only=False, generic_only=False):
    os.makedirs(out_dir, exist_ok=True)
    tmp = tempfile.mkdtemp()
    count = 0
    try:
        for key, generic, named, preset in phrases:
            if args.only and not any(key.startswith(prefix) for prefix in args.only):
                continue
            if preset not in args.presets:
                sys.exit(f"{key}: unknown voice preset '{preset}' (known: {', '.join(sorted(args.presets))})")
            p = args.presets[preset]
            jobs = []
            if not named_only:
                jobs.append((key, generic))
            if named and not generic_only and (not args.child_named_only or "{nome}" in named):
                text = spoken_text(named, args)
                if args.name or "{nome}" not in named:
                    jobs.append((key + NAMED_SUFFIX, text))
            for file_key, text in jobs:
                ext = ".ogg" if args.format == "ogg" else ".mp3"
                out = os.path.join(out_dir, file_key + ext)
                if os.path.exists(out) and not args.force:
                    continue
                mp3 = os.path.join(tmp, file_key + ".mp3")
                print(f"{file_key} [{preset}{'' if p['effect'] == EFFECT_NONE else ' +' + p['effect']}]: {text}")
                await synthesise(text, mp3, p["voice"], p["rate"], p["pitch"])
                if args.format == "ogg" and args.python_audio:
                    process_audio(mp3, out, p["effect"], args.effect_params)
                elif args.format == "ogg":
                    to_ogg_ffmpeg(mp3, out)
                else:
                    shutil.move(mp3, out)
                count += 1
    finally:
        shutil.rmtree(tmp, ignore_errors=True)
    return count


def write_metadata(out_dir, args):
    """
    The names and spoken spellings, the voice presets with their effect parameters and "created" (seconds):
    the app keeps the newer pack when importing (an older pack only adds missing clips)
    """
    presets = {}
    for name, p in sorted(args.presets.items()):
        entry = dict(p)
        if p["effect"] == EFFECT_CHILD:
            entry["effect_params"] = dict(args.effect_params)
        presets[name] = entry
    with open(os.path.join(out_dir, "pack.json"), "w", encoding="utf-8") as f:
        json.dump({"created": int(time.time()), "name": args.name, "name_say": args.name_say or args.name,
                   "hero": args.hero, "hero_say": args.hero_say or args.hero,
                   "voice": args.voice, "rate": args.rate, "pitch": args.pitch, "effect": args.effect,
                   "presets": presets}, f, ensure_ascii=False, indent=2)


def parse_presets(args):
    presets = {k: dict(v) for k, v in DEFAULT_PRESETS.items()}
    presets[HERO_PRESET] = {"voice": args.voice, "rate": args.rate, "pitch": args.pitch, "effect": args.effect}
    for item in args.preset or []:
        name, _, spec = item.partition("=")
        fields = [x.strip() for x in spec.split(",")]
        if not name or len(fields) not in (3, 4):
            sys.exit(f"--preset {item}: expected nome=VOZ,RATE,PITCH[,EFFECT]")
        effect = fields[3] if len(fields) == 4 else EFFECT_NONE
        if effect not in (EFFECT_CHILD, EFFECT_NONE):
            sys.exit(f"--preset {item}: unknown effect '{effect}' (child | none)")
        presets[name.strip()] = {"voice": fields[0], "rate": fields[1], "pitch": fields[2], "effect": effect}
    return presets


def main():
    parser = argparse.ArgumentParser(description="SmartTube Kids PT-PT voice pack generator")
    parser.add_argument("--name", default="", help="child's name (only goes into the local pack)")
    parser.add_argument("--hero", default="Herói", help="hero's name")
    parser.add_argument("--preset", action="append", help="voice preset nome=VOZ,RATE,PITCH[,EFFECT] (repeatable)")
    parser.add_argument("--only", action="append", help="only keys starting with this prefix (repeatable)")
    parser.add_argument("--name-say", default="", help="how to say the child's name (spelling for the voice), default --name")
    parser.add_argument("--hero-say", default="", help="how to say the hero's name (spelling for the voice)")
    parser.add_argument("--voice", default=DEFAULT_VOICE, help="hero voice (edge-tts name)")
    parser.add_argument("--rate", default=DEFAULT_RATE, help="hero voice rate, e.g. +0%%")
    parser.add_argument("--pitch", default=DEFAULT_PITCH, help="hero voice pitch, e.g. +0Hz")
    parser.add_argument("--effect", default=EFFECT_CHILD, choices=[EFFECT_CHILD, EFFECT_NONE],
                        help="hero voice effect: child (Praat 'Change gender') or none")
    parser.add_argument("--formant", type=float, default=CHILD_EFFECT["formant_shift"], help="formant shift ratio (1.22)")
    parser.add_argument("--median", type=float, default=CHILD_EFFECT["pitch_median"], help="new pitch median in Hz (270)")
    parser.add_argument("--range", type=float, default=CHILD_EFFECT["pitch_range"], help="pitch range factor (1.5)")
    parser.add_argument("--duration", type=float, default=CHILD_EFFECT["duration"], help="duration factor (0.88, < 1 = faster)")
    parser.add_argument("--pitch-floor", type=float, default=CHILD_EFFECT["pitch_floor"], help="pitch floor in Hz (75)")
    parser.add_argument("--pitch-ceiling", type=float, default=CHILD_EFFECT["pitch_ceiling"], help="pitch ceiling in Hz (600)")
    parser.add_argument("--peak", type=float, default=CHILD_EFFECT["peak"], help="peak normalisation (0.95)")
    parser.add_argument("--phrases", default=os.path.join(HERE, "phrases.txt"))
    parser.add_argument("--out", default=os.path.join(HERE, "out", "pack"))
    parser.add_argument("--zip", action="store_true", help="also write out/voz.zip")
    parser.add_argument("--bundle", action="store_true",
                        help="write the generic phrases into smarttubetv/src/stkids/assets/voice/ (built into the APK)")
    parser.add_argument("--format", default="auto", choices=["auto", "ogg", "mp3"],
                        help="ogg or mp3; auto = ogg with parselmouth+soundfile (or ffmpeg), otherwise mp3")
    parser.add_argument("--force", action="store_true", help="regenerate existing files")
    parser.add_argument("--generic-only", action="store_true",
                        help="only the generic clips (no names), into --out (used by tools/packs/build_pack.py)")
    parser.add_argument("--named-only", action="store_true",
                        help="only the <key>__nome clips of phrases with {nome} (names library of a country pack)")
    args = parser.parse_args()

    args.effect_params = {
        "pitch_floor": args.pitch_floor,
        "pitch_ceiling": args.pitch_ceiling,
        "formant_shift": args.formant,
        "pitch_median": args.median,
        "pitch_range": args.range,
        "duration": args.duration,
        "peak": args.peak,
    }
    args.presets = parse_presets(args)
    if args.generic_only and args.named_only:
        sys.exit("--generic-only and --named-only can't be used together")
    args.child_named_only = args.named_only
    args.python_audio = has_python_audio()
    uses_effect = any(p["effect"] != EFFECT_NONE for p in args.presets.values())

    if args.format == "auto":
        args.format = "ogg" if args.python_audio or shutil.which("ffmpeg") else "mp3"
    if args.format == "ogg" and not args.python_audio and shutil.which("ffmpeg") is None:
        sys.exit("Ogg needs praat-parselmouth + soundfile (pip install -r tools/voice/requirements.txt) or ffmpeg")
    if uses_effect and not args.python_audio:
        sys.exit("the voice effect needs praat-parselmouth and soundfile: pip install -r tools/voice/requirements.txt "
                 "(or use --effect none)")
    if uses_effect and args.format != "ogg":
        sys.exit("the voice effect writes Ogg Vorbis: use --format ogg (or --effect none)")
    print(f"format: {args.format}" + (" (parselmouth + soundfile)" if args.format == "ogg" and args.python_audio else ""))

    phrases = read_phrases(args.phrases)
    print(f"{len(phrases)} phrases; presets: " + ", ".join(
        f"{k}={v['voice']} {v['rate']} {v['pitch']} {v['effect']}" for k, v in sorted(args.presets.items())))
    if uses_effect:
        print("child effect: " + ", ".join(f"{k}={v}" for k, v in args.effect_params.items()))

    if args.bundle:
        bundle_dir = os.path.join(ROOT, "smarttubetv", "src", "stkids", "assets", "voice")
        n = asyncio.run(generate(phrases, bundle_dir, args, generic_only=True))
        print(f"bundled {n} generic clips in {bundle_dir}")
        return

    if args.generic_only or args.named_only:
        n = asyncio.run(generate(phrases, args.out, args, named_only=args.named_only, generic_only=args.generic_only))
        print(f"generated {n} clips in {args.out}")
        return

    n = asyncio.run(generate(phrases, args.out, args))
    print(f"generated {n} clips in {args.out}")
    write_metadata(args.out, args)

    if args.zip:
        zip_path = os.path.join(os.path.dirname(args.out), "voz.zip")
        with zipfile.ZipFile(zip_path, "w", zipfile.ZIP_STORED) as z:
            for name in sorted(os.listdir(args.out)):
                if name.endswith(".ogg") or name.endswith(".mp3") or name == "pack.json":
                    z.write(os.path.join(args.out, name), name)
        print(f"zip: {zip_path}")


if __name__ == "__main__":
    main()
