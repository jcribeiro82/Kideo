#!/usr/bin/env python3
"""
Validates the app's on-device child voice effect (Java, KidsChildVoice) against Praat "Change gender"
(parselmouth, the effect of gen_voice.py): same input phrases, then compares F0 median, spectral centroid and
duration of both outputs.

Usage (from the repository root, needs a JDK and `pip install -r tools/voice/requirements.txt`):
    python tools/voice/validate_child_effect.py                 # synthesises test phrases with edge-tts
    python tools/voice/validate_child_effect.py --wav a.wav ... # or your own recordings (16-bit WAV)

Exit code 1 if a phrase is outside the tolerances (F0 median 10 %, centroid 15 %, duration 6 %).
"""
import argparse
import asyncio
import os
import shutil
import subprocess
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
DSP = os.path.join(ROOT, "common", "src", "main", "java", "com", "liskovsoft", "smartyoutubetv2", "common", "kids",
                   "voice", "KidsChildVoice.java")
PHRASES = ["Olá! Vamos ver vídeos?", "Muito bem! Conseguiste!", "Hora de uma pausa! Vamos mexer!",
           "Quantas bolas vês? Conta comigo!"]
TOLERANCE = {"f0": 0.10, "centroid": 0.15, "duration": 0.06}
PARAMS = (75.0, 600.0, 1.22, 270.0, 1.5, 0.88)


def java_tool(name):
    home = os.environ.get("JAVA_HOME")
    if home and os.path.exists(os.path.join(home, "bin", name + (".exe" if os.name == "nt" else ""))):
        return os.path.join(home, "bin", name)
    found = shutil.which(name)
    if not found:
        sys.exit(f"{name} not found (install a JDK or set JAVA_HOME)")
    return found


def measure(path):
    import parselmouth
    from parselmouth.praat import call
    sound = parselmouth.Sound(path)
    pitch = sound.to_pitch_ac(pitch_floor=75.0, pitch_ceiling=600.0)
    f0 = call(pitch, "Get quantile", 0, 0, 0.5, "Hertz")
    centroid = sound.to_spectrum().get_centre_of_gravity(2.0)
    return {"f0": f0, "centroid": centroid, "duration": sound.duration}


async def synthesise(text, path):
    import edge_tts
    await edge_tts.Communicate(text, "pt-PT-DuarteNeural", rate="+0%", pitch="+0Hz").save(path)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--wav", nargs="*", help="input recordings (16-bit WAV); default: edge-tts test phrases")
    parser.add_argument("--keep", help="folder to keep the outputs")
    args = parser.parse_args()

    import parselmouth
    from parselmouth.praat import call

    work = args.keep or tempfile.mkdtemp(prefix="childfx_")
    os.makedirs(work, exist_ok=True)
    classes = os.path.join(work, "classes")
    subprocess.run([java_tool("javac"), "-d", classes, DSP, os.path.join(HERE, "ChildEffectCli.java")], check=True)

    inputs = []
    if args.wav:
        inputs = args.wav
    else:
        for i, text in enumerate(PHRASES):
            mp3 = os.path.join(work, f"in_{i}.mp3")
            asyncio.run(synthesise(text, mp3))
            wav = os.path.join(work, f"in_{i}.wav")
            parselmouth.Sound(mp3).save(wav, "WAV")
            inputs.append(wav)

    failures = 0
    print(f"{'phrase':<12}{'F0 praat':>10}{'F0 java':>10}{'centroid praat':>16}{'centroid java':>15}{'dur praat':>11}{'dur java':>10}")
    for i, wav in enumerate(inputs):
        praat_out = os.path.join(work, f"praat_{i}.wav")
        java_out = os.path.join(work, f"java_{i}.wav")
        sound = parselmouth.Sound(wav)
        changed = call(sound, "Change gender", *PARAMS)
        changed.scale_peak(0.95)
        changed.save(praat_out, "WAV")
        result = subprocess.run([java_tool("java"), "-cp", classes, "ChildEffectCli", wav, java_out],
                                check=True, capture_output=True, text=True)
        p, j = measure(praat_out), measure(java_out)
        row = f"{os.path.basename(wav):<12}{p['f0']:>10.1f}{j['f0']:>10.1f}{p['centroid']:>16.0f}{j['centroid']:>15.0f}" \
              f"{p['duration']:>11.2f}{j['duration']:>10.2f}  {result.stdout.strip()}"
        bad = [k for k in TOLERANCE if abs(j[k] - p[k]) > TOLERANCE[k] * abs(p[k])]
        if bad:
            failures += 1
            row += "  OUT: " + ", ".join(bad)
        print(row)
    print(f"outputs in {work}")
    sys.exit(1 if failures else 0)


if __name__ == "__main__":
    main()
