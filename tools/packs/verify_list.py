#!/usr/bin/env python3
"""
Re-checks a pack allow-list (no API key).

  python tools/packs/verify_list.py packs/pt-PT/allowlist.txt [--pack packs/pt-PT] [--aliases] [--rewrite]

Checks every channel (and its aliases) through the RSS feed: dead channel (404), renamed (feed title differs from
the listed name), language drift (pack markers), inactivity (> 12 months), Shorts / live / templated titles,
duplicate ids. --aliases also searches "<name> - Topic" / "<name>VEVO" for missing music aliases (slower).
--rewrite updates the notes column in place with a "[verify YYYY-MM-DD: ...]" tag (the previous tag is replaced);
enabled/disabled, names and comments are kept.
"""

import argparse
import collections
import datetime
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import packlib  # noqa: E402
from find_channels import pack_settings  # noqa: E402

TAG_RE = re.compile(r"\s*\[verify \d{4}-\d{2}-\d{2}:[^\]]*\]")


def names_match(listed, actual):
    a = packlib.normalize_channel_name(re.sub(r"\(.*?\)", "", listed or ""))
    b = packlib.normalize_channel_name(actual or "")
    full = packlib.normalize_channel_name(listed or "")
    return not a or not b or a in b or b in a or b in full


def check_entry(entry, markers, now, find_aliases, hl, gl):
    findings = []
    feed = packlib.fetch_rss(entry.channel_id)
    if feed is None:
        return ["dead: RSS 404 (channel deleted or terminated)"], None
    if not names_match(entry.name, feed["title"]):
        findings.append(f"renamed? now '{feed['title']}'")
    flags = packlib.channel_flags(feed, markers, entry.name, now=now)
    lang = flags["language"]
    if lang and lang["score"] < 0 and len(lang["negative"]) > len(lang["positive"]):
        findings.append("language drift: " + ", ".join(sorted(set(lang["negative"]))[:5]))
    if flags["inactive"]:
        findings.append(f"inactive since {flags['inactive']}")
    if flags["shorts"] >= 0.6:
        findings.append(f"mostly Shorts ({flags['shorts']:.0%})")
    if flags["live"] >= 0.5:
        findings.append("live 24/7")
    if flags["slop"] >= 0.7:
        findings.append(f"templated titles (slop {flags['slop']:.2f})")
    for alias in entry.aliases:
        alias_feed = packlib.fetch_rss(alias)
        if alias_feed is None:
            findings.append(f"alias {alias} dead (404)")
    if find_aliases and entry.enabled and not entry.aliases:
        base = re.sub(r"\(.*?\)", "", feed["title"]).strip()
        for query in (base + " - Topic", base + "VEVO"):
            try:
                for c in packlib.search_channels(query, hl, gl)[:3]:
                    title = c["title"]
                    if (title.endswith(" - Topic") or "vevo" in title.lower()) and \
                            packlib.normalize_channel_name(title) == packlib.normalize_channel_name(base):
                        findings.append(f"missing alias? {c['id']} ({title})")
            except Exception as e:  # network
                findings.append(f"alias search failed: {e}")
    return findings, feed


def main():
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    parser = argparse.ArgumentParser(description="Re-check a pack allow-list")
    parser.add_argument("allowlist")
    parser.add_argument("--pack", help="pack folder (language.json, hl/gl); default: the allow-list's folder")
    parser.add_argument("--aliases", action="store_true", help="search for missing VEVO/Topic aliases (slower)")
    parser.add_argument("--rewrite", action="store_true", help="write the findings into the notes column")
    parser.add_argument("--delay", type=float, default=1.0)
    args = parser.parse_args()
    packlib.DELAY = args.delay

    markers, hl, gl, _ = pack_settings(args.pack or os.path.dirname(os.path.abspath(args.allowlist)))
    with open(args.allowlist, encoding="utf-8") as f:
        text = f.read()
    lines = packlib.parse_lines(text)
    channels = [line for line in lines if line.kind == "channel"]

    ids = collections.Counter(i for line in channels for i in line.entry.ids)
    duplicates = {i for i, n in ids.items() if n > 1}
    now = datetime.datetime.now(datetime.timezone.utc)
    today = datetime.date.today().isoformat()
    problems = 0

    print(f"{len(channels)} channels in {args.allowlist}")
    for line in channels:
        entry = line.entry
        findings = []
        dup = [i for i in entry.ids if i in duplicates]
        if dup:
            findings.append("duplicate id " + ", ".join(dup))
        try:
            more, feed = check_entry(entry, markers, now, args.aliases, hl, gl)
            findings += more
        except Exception as e:  # network
            findings.append(f"check failed: {e}")
        state = "on " if entry.enabled else "off"
        status = "; ".join(findings) if findings else "ok"
        print(f"[{state}] {entry.channel_id} {entry.name or ''}: {status}")
        problems += bool(findings)
        if args.rewrite:
            notes = TAG_RE.sub("", entry.notes or "").strip()
            if findings:
                notes = (notes + " " if notes else "") + f"[verify {today}: {'; '.join(findings)}]"
            if notes != (entry.notes or ""):
                entry.notes = notes or None
                line.modified = True

    print(f"\n{problems} of {len(channels)} channels need a look")
    if args.rewrite:
        with open(args.allowlist, "w", encoding="utf-8", newline="\n") as f:
            f.write(packlib.format_lines(lines))
        print(f"notes updated in {args.allowlist}")


if __name__ == "__main__":
    main()
