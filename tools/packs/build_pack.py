#!/usr/bin/env python3
"""
Builds a country pack zip from its source folder (packs/<cc>/), with the same checks as the app (PackManifest.java).

  python tools/packs/build_pack.py packs/en-GB --no-voice                      # offline: data only
  python tools/packs/build_pack.py packs/pt-PT                                 # + generic voice clips (edge-tts)
  python tools/packs/build_pack.py packs/pt-PT --names-limit 20 --snapshot     # + names library, + home snapshot

Steps:
  1. manifest.json is validated; every file it references must exist (strings, quiz, allowlist, language, phrases,
     flag) and a LICENSE*/LICENCE* file is required. quiz.json, strings.json and language.json are checked too.
  2. Voice (unless --no-voice): tools/voice/gen_voice.py --generic-only with the pack's voice.generator settings and
     phrases.txt -> voice/<key>.ogg. Clips are cached in <out>/cache/<id>/ (delete it, or --force-voice, to redo).
  3. Names library (names.txt, "Name" or "Name | how to say it"; --names / --names-limit): only the phrases with
     {nome} -> names/<normalised>/<key>__nome.ogg (normalised like KidsNamePhrases.normalise).
  4. Snapshot (--snapshot): the /videos tab of every enabled channel (and aliases), no Shorts, no live, <= 40 per
     section, newest first -> snapshot/home.json.
  5. Every zip entry is checked (types, sizes, count), then <out>/<id>-<version>.zip is written in a stable order.
     If it would be over --split-mb (30 MB) the names library goes into <id>-names-<version>.zip instead (its own
     minimal manifest, id "<id>.names", so it can be imported separately).
"""

import argparse
import datetime
import io
import json
import os
import subprocess
import sys
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
GEN_VOICE = os.path.join(ROOT, "tools", "voice", "gen_voice.py")
sys.path.insert(0, HERE)
import packlib  # noqa: E402

AUDIO = (".ogg", ".mp3")
SNAPSHOT_PER_SECTION = 40
MIN_VIDEO_SECONDS = 61  # Shorts are up to 60 s (3 min since 2024, but those are flagged by the page/RSS)


class BuildError(Exception):
    pass


def read_json(path, what):
    try:
        with open(path, encoding="utf-8") as f:
            return json.load(f)
    except ValueError as e:
        raise BuildError(f"{what} is not valid JSON: {e}")
    except UnicodeDecodeError:
        raise BuildError(f"{what} is not UTF-8")


def read_names(path, limit=None):
    """names.txt: one name per line, optional 'Name | how to say it', '#' comments. -> [(name, say)]"""
    result = []
    seen = set()
    with open(path, encoding="utf-8") as f:
        for raw in f:
            line = raw.strip()
            if not line or line.startswith("#"):
                continue
            name, _, say = (part.strip() for part in line.partition("|"))
            key = packlib.normalise_name(name)
            if key and key not in seen:
                seen.add(key)
                result.append((name, say or name))
            if limit is not None and len(result) >= limit:
                break
    return result


def check_sources(pack, manifest):
    """Checks the source files. Returns (files: {zip path: source path}, warnings). Raises BuildError."""
    files = {"manifest.json": os.path.join(pack, "manifest.json")}
    warnings = []
    for rel in manifest["referenced"]:
        src = os.path.join(pack, *rel.split("/"))
        if not os.path.isfile(src):
            raise BuildError(f"{rel} is referenced by manifest.json but missing in {pack}")
        files[rel] = src
    licences = [n for n in os.listdir(pack) if n.lower().startswith(("license", "licence"))
                and os.path.isfile(os.path.join(pack, n))]
    if not licences:
        raise BuildError("LICENSE.txt (or LICENCE*) is required")
    for name in licences:
        files[name] = os.path.join(pack, name)

    if manifest.get("strings"):
        problems = packlib.check_strings(read_json(files[manifest["strings"]], manifest["strings"]))
        warnings += problems
    quiz = None
    if manifest.get("quiz"):
        quiz = read_json(files[manifest["quiz"]], manifest["quiz"])
        problems = packlib.check_quiz(quiz)
        if problems:
            raise BuildError("\n  ".join(["quiz.json:"] + problems))
    if manifest.get("language"):
        language = read_json(files[manifest["language"]], manifest["language"])
        variant = language.get("variant") if isinstance(language.get("variant"), dict) else language
        if not isinstance(variant.get("positive"), list) or not isinstance(variant.get("negative"), list):
            raise BuildError("language.json needs 'positive' and 'negative' word lists (flat or in 'variant')")
        try:
            packlib.load_markers(language)
        except Exception as e:  # bad regex
            raise BuildError(f"language.json: {e}")
    if manifest.get("allowlist"):
        with open(files[manifest["allowlist"]], encoding="utf-8") as f:
            entries = packlib.parse_allowlist(f.read())
        enabled = sum(1 for e in entries if e.enabled)
        if not enabled:
            warnings.append("allowlist.txt has no enabled channel")
        ids = [i for e in entries for i in e.ids]
        if len(ids) != len(set(ids)):
            warnings.append("allowlist.txt has duplicate channel ids (run verify_list.py)")
    if manifest.get("phrases"):
        with open(files[manifest["phrases"]], encoding="utf-8") as f:
            keys = set(packlib.read_phrase_keys(f.read()))
        if quiz is not None:
            missing = sorted(packlib.quiz_clip_keys(quiz) - keys)
            if missing:
                warnings.append(f"phrases.txt lacks {len(missing)} quiz clip keys (TTS is used instead): "
                                + ", ".join(missing[:12]) + (" ..." if len(missing) > 12 else ""))
    for name in os.listdir(pack):
        src = os.path.join(pack, name)
        if os.path.isfile(src) and name not in files and name not in ("README.md", "names.txt"):
            warnings.append(f"{name} is not referenced by manifest.json: left out")
    return files, warnings


def generator_args(manifest):
    g = manifest.get("generator") or {}
    engine = g.get("engine", "edge-tts")
    if engine != "edge-tts":
        raise BuildError(f"voice.generator.engine '{engine}' is not supported (edge-tts)")
    if not g.get("voice"):
        raise BuildError("voice.generator.voice is required to generate the clips")
    return ["--voice", g["voice"], "--rate", g.get("rate") or "+0%", "--pitch", g.get("pitch") or "+0Hz",
            "--effect", g.get("effect") or "none", "--format", "ogg"]


def run_gen_voice(extra, force=False):
    command = [sys.executable, GEN_VOICE] + extra + (["--force"] if force else [])
    print("  $ " + " ".join(command))
    result = subprocess.run(command, cwd=ROOT)
    if result.returncode != 0:
        raise BuildError("gen_voice.py failed")


def audio_files(folder, keys, suffix=""):
    """{key+suffix+ext: path} of the clips in folder whose key is in keys."""
    found = {}
    if os.path.isdir(folder):
        for name in sorted(os.listdir(folder)):
            stem, ext = os.path.splitext(name)
            if ext in AUDIO and stem.endswith(suffix) and stem[:len(stem) - len(suffix)] in keys:
                found[name] = os.path.join(folder, name)
    return found


def build_voice(pack, manifest, cache, force):
    phrases = os.path.join(pack, manifest["phrases"])
    out = os.path.join(cache, "voice")
    run_gen_voice(["--generic-only", "--phrases", phrases, "--out", out] + generator_args(manifest), force)
    with open(phrases, encoding="utf-8") as f:
        keys = set(packlib.read_phrase_keys(f.read()))
    clips = (manifest.get("clips") or "voice/").rstrip("/")
    return {f"{clips}/{name}": path for name, path in audio_files(out, keys).items()}


def build_names(pack, manifest, names, cache, force):
    phrases = os.path.join(pack, manifest["phrases"])
    with open(phrases, encoding="utf-8") as f:
        named_keys = set()
        for raw in f:
            parts = [p.strip() for p in raw.strip().split("|")]
            if len(parts) > 2 and not parts[0].startswith("#") and any("{nome}" in p for p in parts[2:]):
                named_keys.add(parts[0])
    g = manifest.get("generator") or {}
    hero, hero_say = g.get("hero") or "Herói", g.get("heroSay") or ""
    folder = (manifest.get("names") or "names/").rstrip("/")
    files = {}
    for name, say in names:
        norm = packlib.normalise_name(name)
        out = os.path.join(cache, "names", norm)
        print(f"  name {name} ({say}) -> {folder}/{norm}/")
        run_gen_voice(["--named-only", "--name", name, "--name-say", say, "--hero", hero]
                      + (["--hero-say", hero_say] if hero_say else [])
                      + ["--phrases", phrases, "--out", out] + generator_args(manifest), force)
        for file, path in audio_files(out, named_keys, "__nome").items():
            files[f"{folder}/{norm}/{file}"] = path
    return files


def video_age_days(video, exact, now):
    if video["id"] in exact:
        return (now - exact[video["id"]]).total_seconds() / 86400
    age = packlib.parse_relative_age_days(video.get("publishedText"))
    return age if age is not None else 10 ** 6


def build_snapshot(pack, manifest):
    """snapshot/home.json from the /videos tab of the enabled channels."""
    with open(os.path.join(pack, manifest["allowlist"]), encoding="utf-8") as f:
        entries = [e for e in packlib.parse_allowlist(f.read()) if e.enabled]
    hl, gl = manifest.get("hl") or manifest["locale"], manifest.get("gl") or "US"
    now = datetime.datetime.now(datetime.timezone.utc)
    sections = []
    by_title = {}
    for entry in entries:
        title = entry.section or "Videos"
        if title not in by_title:
            by_title[title] = []
            sections.append(title)
        for channel_id in entry.ids:
            print(f"  snapshot {channel_id} {entry.name or ''}")
            try:
                page = packlib.fetch_channel_videos(channel_id, hl, gl)
                feed = packlib.fetch_rss(channel_id)
            except Exception as e:  # network
                print(f"    failed: {e}")
                continue
            if not page:
                print("    no videos page")
                continue
            exact = {}
            shorts = set()
            for item in (feed or {}).get("entries", []):
                if item["published"]:
                    exact[item["video_id"]] = item["published"]
                if item["shorts"]:
                    shorts.add(item["video_id"])
            for video in page["videos"]:
                if video["shorts"] or video["live"] or video["id"] in shorts:
                    continue
                if not video["duration"] or video["duration"] < MIN_VIDEO_SECONDS:
                    continue
                by_title[title].append({
                    "id": video["id"],
                    "title": video["title"],
                    "channelId": channel_id,
                    "channel": entry.name or page["title"],
                    "duration": video["duration"],
                    "published": exact[video["id"]].date().isoformat() if video["id"] in exact
                    else video["publishedText"],
                    "thumb": video["thumb"],
                    "_age": video_age_days(video, exact, now),
                })
    result = {"built": datetime.date.today().isoformat(), "sections": []}
    for title in sections:
        seen = set()
        videos = []
        for v in sorted(by_title[title], key=lambda v: v["_age"]):
            if v["id"] not in seen:
                seen.add(v["id"])
                videos.append({k: val for k, val in v.items() if k != "_age"})
        if videos:
            result["sections"].append({"title": title, "videos": videos[:SNAPSHOT_PER_SECTION]})
    data = json.dumps(result, ensure_ascii=False, indent=1).encode("utf-8")
    print(f"  snapshot: {len(result['sections'])} sections, "
          f"{sum(len(s['videos']) for s in result['sections'])} videos, {len(data) // 1024} KB")
    return data


def entry_size(source):
    return len(source) if isinstance(source, bytes) else os.path.getsize(source)


NAMES_MAX_ENTRIES = packlib.MAX_ENTRIES - 100  # room for the manifest and licence


def split_names(names_files, max_bytes):
    """names/<name>/... clips grouped by name into parts within the entry and size limits"""
    by_name = {}
    for path, source in sorted(names_files.items()):
        by_name.setdefault(path.split("/")[1], {})[path] = source
    chunks, current, entries, size = [], {}, 0, 0
    for name in sorted(by_name):
        clips = by_name[name]
        clip_size = sum(entry_size(s) for s in clips.values())
        if current and (entries + len(clips) > NAMES_MAX_ENTRIES or size + clip_size > max_bytes):
            chunks.append(current)
            current, entries, size = {}, 0, 0
        current.update(clips)
        entries += len(clips)
        size += clip_size
    if current:
        chunks.append(current)
    return chunks


def write_zip(path, files):
    """Stable order, fixed timestamps; audio stored (already compressed), text deflated."""
    with zipfile.ZipFile(path, "w") as z:
        for name in sorted(files, key=lambda n: (n != "manifest.json", n)):
            info = zipfile.ZipInfo(name, date_time=(1980, 1, 1, 0, 0, 0))
            info.compress_type = zipfile.ZIP_STORED if name.endswith(AUDIO) else zipfile.ZIP_DEFLATED
            info.external_attr = 0o644 << 16
            source = files[name]
            if not isinstance(source, bytes):
                with open(source, "rb") as f:
                    source = f.read()
            z.writestr(info, source)
    return os.path.getsize(path)


def validate_zip(path, pack_type):
    """Re-reads the written zip and applies the app's import rules."""
    with zipfile.ZipFile(path) as z:
        infos = z.infolist()
        entries = [(i.filename, i.file_size) for i in infos]
        problems = packlib.check_zip_entries(entries, pack_type, os.path.getsize(path))
        manifest = packlib.validate_manifest(z.read("manifest.json").decode("utf-8"))
        names = {i.filename for i in infos}
        for rel in manifest["referenced"]:
            if rel not in names:
                problems.append(f"{rel} referenced but not in the zip")
        for info in infos:
            if info.filename.endswith((".json", ".txt")):
                try:
                    z.read(info).decode("utf-8")
                except UnicodeDecodeError:
                    problems.append(f"{info.filename} is not UTF-8")
    return problems


def mb(size):
    return f"{size / 1024 / 1024:.2f} MB"


def main():
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    parser = argparse.ArgumentParser(description="Build a country pack zip")
    parser.add_argument("pack", help="pack source folder, e.g. packs/pt-PT")
    parser.add_argument("--out", default=os.path.join(ROOT, "dist", "packs"), help="output folder (dist/packs)")
    parser.add_argument("--names", help="names list (default: names.txt in the pack when the manifest has 'names')")
    parser.add_argument("--names-limit", type=int, help="only the first N names")
    parser.add_argument("--snapshot", action="store_true", help="fetch the channels' videos into snapshot/home.json")
    parser.add_argument("--no-voice", action="store_true", help="skip voice and names generation (offline build)")
    parser.add_argument("--force-voice", action="store_true", help="regenerate cached clips")
    parser.add_argument("--split-mb", type=float, default=30, help="names go into a separate zip above this size")
    parser.add_argument("--delay", type=float, default=1.0, help="seconds between YouTube requests (snapshot)")
    args = parser.parse_args()
    packlib.DELAY = args.delay

    pack = os.path.abspath(args.pack)
    try:
        manifest_text = open(os.path.join(pack, "manifest.json"), encoding="utf-8").read()
        manifest = packlib.validate_manifest(manifest_text)
        if manifest["type"] != packlib.TYPE_COUNTRY:
            raise BuildError("build_pack.py builds country packs (type 'country')")
        print(f"pack {manifest['id']} v{manifest['version']} ({manifest['locale']}, {manifest['displayName']})")
        files, warnings = check_sources(pack, manifest)
        for w in warnings:
            print("warning: " + w)

        cache = os.path.join(os.path.abspath(args.out), "cache", manifest["id"])
        names_files = {}
        if not args.no_voice and manifest.get("phrases"):
            print("voice: generic clips")
            files.update(build_voice(pack, manifest, cache, args.force_voice))
            names_path = args.names or (os.path.join(pack, "names.txt") if manifest.get("names") else None)
            if names_path and os.path.exists(names_path):
                names = read_names(names_path, args.names_limit)
                print(f"voice: names library, {len(names)} names")
                names_files = build_names(pack, manifest, names, cache, args.force_voice)
        elif args.no_voice:
            print("voice: skipped (--no-voice)")
        if args.snapshot:
            if not manifest.get("allowlist"):
                raise BuildError("--snapshot needs an allowlist")
            print("snapshot: fetching the channels' videos")
            files["snapshot/home.json"] = build_snapshot(pack, manifest)
            # also next to the pack sources (gitignored): the app build bundles packs/pt-PT/snapshot/home.json
            os.makedirs(os.path.join(pack, "snapshot"), exist_ok=True)
            with open(os.path.join(pack, "snapshot", "home.json"), "wb") as f:
                f.write(files["snapshot/home.json"])

        os.makedirs(args.out, exist_ok=True)
        main_zip = os.path.join(args.out, f"{manifest['id']}-{manifest['version']}.zip")
        all_files = dict(files)
        all_files.update(names_files)
        pre = packlib.check_zip_entries([(n, entry_size(s)) for n, s in files.items()], manifest["type"])
        if pre:
            raise BuildError("\n  ".join(["zip entries:"] + pre))

        names_zips = []
        fits = (len(all_files) <= NAMES_MAX_ENTRIES and not packlib.check_zip_entries(
            [(n, entry_size(s)) for n, s in all_files.items()], manifest["type"]))
        size = write_zip(main_zip, all_files) if fits else 0
        if names_files and (not fits or size > args.split_mb * 1024 * 1024):
            # The names library in parts (whole names, each part within the app's limits: entries and size); the
            # app looks for a name in every installed names part of the active language
            size = write_zip(main_zip, files)
            chunks = split_names(names_files, args.split_mb * 1024 * 1024)
            print(f"names library: {len(names_files)} clips in {len(chunks)} part(s)")
            for index, chunk in enumerate(chunks, 1):
                part = f"{index}" if len(chunks) > 1 else ""
                names_manifest = {
                    "format": 1, "type": "country", "id": manifest["id"] + ".names" + (f"-{part}" if part else ""),
                    "version": manifest["version"],
                    "name": manifest["name"] + f" (names{' ' + part + '/' + str(len(chunks)) if part else ''})",
                    "author": manifest["author"], "licence": manifest["licence"],
                    "credits": manifest.get("credits", ""), "locale": manifest["locale"],
                    "displayName": manifest["displayName"], "names": manifest.get("names") or "names/",
                }
                packlib.validate_manifest(names_manifest)
                extra = {"manifest.json": json.dumps(names_manifest, ensure_ascii=False, indent=2).encode("utf-8")}
                extra.update({n: s for n, s in files.items() if n.lower().startswith(("license", "licence"))})
                extra.update(chunk)
                path = os.path.join(args.out, f"{manifest['id']}-names{'-' + part if part else ''}-{manifest['version']}.zip")
                write_zip(path, extra)
                names_zips.append(path)
        elif not fits:
            raise BuildError("\n  ".join(["zip entries:"] + packlib.check_zip_entries(
                [(n, entry_size(s)) for n, s in all_files.items()], manifest["type"])))

        problems = validate_zip(main_zip, manifest["type"])
        for path in names_zips:
            problems += validate_zip(path, manifest["type"])
        if problems:
            raise BuildError("\n  ".join(["the zip does not pass the app's import checks:"] + problems))
    except (BuildError, packlib.ManifestError) as e:
        sys.exit(f"error: {e}")

    def summary(path):
        with zipfile.ZipFile(path) as z:
            infos = z.infolist()
        audio = sum(1 for i in infos if i.filename.endswith(AUDIO))
        return f"{path}: {mb(os.path.getsize(path))}, {len(infos)} entries ({audio} audio clips)"

    print("OK " + summary(main_zip))
    for path in names_zips:
        print("OK " + summary(path))


if __name__ == "__main__":
    main()
