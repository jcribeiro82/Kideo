#!/usr/bin/env python3
"""
Finds candidate channels for a country pack's allow-list (no API key).

  python tools/packs/find_channels.py "canções infantis" "desenhos animados" --pack packs/pt-PT --out draft.txt

For every query: the YouTube channel search, then each candidate's RSS feed (15 latest uploads), scored with the
pack's language.json markers, and flagged: likely official, VEVO/Topic alias, mostly Shorts, live 24/7, inactive
since YYYY (latest upload > 12 months), possible AI slop (templated titles). Draft lines:
  UC... | name | notes                 suggested enabled
  - UC... | name | notes               suggested disabled (reason in the notes)
  # excluded: UC... | name | reason    excluded
A human reviews every line before it goes into allowlist.txt (see CONTRIBUTING-packs.md).
"""

import argparse
import datetime
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import packlib  # noqa: E402


def pack_settings(pack):
    """(markers or None, hl, gl, known ids) from a pack folder."""
    markers, hl, gl, known = None, "en", "US", set()
    if not pack:
        return markers, hl, gl, known
    manifest_path = os.path.join(pack, "manifest.json")
    if os.path.exists(manifest_path):
        with open(manifest_path, encoding="utf-8") as f:
            manifest = json.load(f)
        content = manifest.get("content") or {}
        hl = content.get("hl") or manifest.get("locale") or hl
        gl = content.get("gl") or gl
        language = os.path.join(pack, manifest.get("language") or "language.json")
        allowlist = os.path.join(pack, manifest.get("allowlist") or "allowlist.txt")
    else:
        language = os.path.join(pack, "language.json")
        allowlist = os.path.join(pack, "allowlist.txt")
    if os.path.exists(language):
        markers = packlib.load_markers(language)
        locale = manifest.get("locale") if os.path.exists(manifest_path) else ""
        markers["lang"] = markers["lang"] or (locale or "").split("-")[0]
    if os.path.exists(allowlist):
        with open(allowlist, encoding="utf-8") as f:
            for entry in packlib.parse_allowlist(f.read()):
                known.update(entry.ids)
    return markers, hl, gl, known


def describe(candidate, feed, flags):
    lang = flags["language"]
    latest = max((e["published"] for e in feed["entries"] if e["published"]), default=None) if feed else None
    parts = [
        f"{candidate['id']}  {candidate['title']}" + (f"  @{candidate['handle']}" if candidate.get("handle") else ""),
        f"    subscribers: {candidate.get('subscribers') or '?'}; verified: {'yes' if candidate.get('verified') else 'no'}"
        f"; latest upload: {latest.date() if latest else '-'}; titles: {flags['titles']}",
        f"    official: {'likely' if flags['official'] else '?'}; alias: {'yes' if flags['alias'] else 'no'}"
        f"; shorts: {flags['shorts']:.0%}; live: {flags['live']:.0%}; slop: {flags['slop']:.2f}"
        + (f" ({', '.join(flags['slop_words'])})" if flags["slop_words"] else "")
        + (f"; inactive since {flags['inactive']}" if flags["inactive"] else ""),
    ]
    if lang is not None:
        parts.append(f"    language score: {lang['score']:+d}  +{sorted(set(lang['positive']))[:6]}"
                     f"  -{sorted(set(lang['negative']))[:6]}")
    if feed:
        for e in feed["entries"][:5]:
            parts.append(f"      {e['published'].date() if e['published'] else '?'}  {e['title'][:100]}")
    return "\n".join(parts)


def draft_line(candidate, verdict, reason):
    name = candidate["title"].replace("|", "/")
    if verdict == "enabled":
        return f"{candidate['id']} | {name} | {reason}"
    if verdict == "disabled":
        return f"- {candidate['id']} | {name} | {reason}"
    return f"# excluded: {candidate['id']} | {name} | {reason}"


def main():
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    parser = argparse.ArgumentParser(description="Find candidate channels for a country pack allow-list")
    parser.add_argument("queries", nargs="+", help="search queries (one channel search each)")
    parser.add_argument("--pack", help="pack source folder (language.json markers, hl/gl, already listed ids)")
    parser.add_argument("--out", help="write the draft allow-list lines to this file")
    parser.add_argument("--max", type=int, default=6, help="candidates per query (6)")
    parser.add_argument("--hl", help="search interface language (default: the pack's content.hl)")
    parser.add_argument("--gl", help="search region (default: the pack's content.gl)")
    parser.add_argument("--delay", type=float, default=1.0, help="seconds between requests (1.0)")
    args = parser.parse_args()
    packlib.DELAY = args.delay

    markers, hl, gl, known = pack_settings(args.pack)
    hl, gl = args.hl or hl, args.gl or gl
    seen = set()
    lines = [f"# Draft from find_channels.py on {datetime.date.today()} (queries: {', '.join(args.queries)})",
             "# Review every line by hand: official channel? 10+ recent titles in the right language variant?"]
    for query in args.queries:
        print(f"\n=== {query}")
        try:
            candidates = packlib.search_channels(query, hl, gl)
        except Exception as e:  # network
            print(f"  search failed: {e}")
            continue
        lines.append("")
        lines.append(f"# {query}")
        for candidate in candidates[:args.max]:
            if candidate["id"] in seen:
                continue
            seen.add(candidate["id"])
            feed = packlib.fetch_rss(candidate["id"])
            if feed is None:
                print(f"{candidate['id']}  {candidate['title']}: no RSS feed (404)")
                continue
            flags = packlib.channel_flags(feed, markers, query, candidate.get("verified"))
            verdict, reason = packlib.decide(flags)
            if candidate["id"] in known:
                reason += "; already in the pack allow-list"
            print(describe(candidate, feed, flags))
            print(f"    -> {verdict}: {reason}")
            lines.append(draft_line(candidate, verdict, reason))
    text = "\n".join(lines) + "\n"
    if args.out:
        with open(args.out, "w", encoding="utf-8") as f:
            f.write(text)
        print(f"\ndraft written to {args.out}")
    else:
        print("\n" + text)


if __name__ == "__main__":
    main()
