#!/usr/bin/env python3
"""
SmartTube Kids - shared helpers for the pack tools (find_channels.py, verify_list.py, build_pack.py).

Pure parsing functions (unit tested on fixtures, no network):
  - allow-list text format: parse / format, same semantics as AllowedChannelData.parseText (Java)
  - manifest and zip entry rules: same as PackManifest.java
  - YouTube pages: ytInitialData from the search results and the channel /videos tab, the channel RSS feed
  - language scoring of titles with a pack's language.json markers
  - heuristic flags: Shorts, live 24/7, inactivity, templated "AI slop" titles
  - name normalisation (KidsNamePhrases.normalise)

Network helpers (standard library only, no API key) are at the end of the file, clearly separated.
"""

import collections
import datetime
import difflib
import json
import re
import time
import unicodedata
import urllib.error
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET

# ---------------------------------------------------------------------------------------------------------------
# Names
# ---------------------------------------------------------------------------------------------------------------

NAME_SUFFIXES = ("topic", "vevo", "oficial", "official")


def strip_accents(text):
    return "".join(c for c in unicodedata.normalize("NFD", text) if not unicodedata.combining(c))


def normalise_name(name):
    """
    Folder name of a child's name in the names library, same as KidsNamePhrases.normalise (Java):
    lowercase, accents stripped (NFD, combining marks dropped), runs of non [a-z0-9] -> "_", "_" trimmed.
    """
    plain = strip_accents(name.strip().lower())
    return re.sub(r"[^a-z0-9]+", "_", plain).strip("_")


def normalize_channel_name(name):
    """
    AllowedChannelData.normalize (Java): accents stripped, lowercase, only [a-z0-9], and the suffixes
    topic/vevo/oficial/official removed (repeatedly) when something meaningful is left.
    """
    if name is None:
        return None
    result = re.sub(r"[^a-z0-9]", "", strip_accents(name).lower())
    changed = True
    while changed:
        changed = False
        for suffix in NAME_SUFFIXES:
            if result.endswith(suffix) and len(result) > len(suffix) + 2:
                result = result[:-len(suffix)]
                changed = True
    return result


# ---------------------------------------------------------------------------------------------------------------
# Allow-list text format
# ---------------------------------------------------------------------------------------------------------------

CHANNEL_ID = re.compile(r"(UC[0-9A-Za-z_-]{22})")


class Entry:
    """One channel line: 'ID[,aliasID...] | name | notes', '- ' prefix = disabled."""

    def __init__(self, channel_id, name=None, enabled=True, aliases=None, notes=None, section=None,
                 wordless=False, calm=False):
        self.channel_id = channel_id
        self.name = name
        self.enabled = enabled
        self.aliases = list(aliases or [])
        self.notes = notes
        self.section = section
        self.wordless = wordless
        self.calm = calm

    @property
    def ids(self):
        return [self.channel_id] + self.aliases

    def __repr__(self):
        return (f"Entry({self.channel_id!r}, {self.name!r}, enabled={self.enabled}, aliases={self.aliases}, "
                f"section={self.section!r}, wordless={self.wordless}, calm={self.calm})")


def clean_section(header):
    """AllowedChannelData.cleanSection (Java): the row title derived from a '# header' comment, or None."""
    if "====" in header:
        return None
    result = header
    open_idx = result.find("(")
    if open_idx > 0:
        close = result.find(")", open_idx)
        inside = result[open_idx + 1:close].strip() if close > open_idx else ""
        if not inside or " " in inside or "," in inside:
            result = result[:open_idx]
        else:
            result = result[:close + 1]
    for separator in (":", " - "):
        idx = result.find(separator)
        if idx > 0:
            result = result[:idx]
    result = result.strip()
    if len(result) > 40 and result.find(",") > 0:
        result = result[:result.find(",")].strip()
    if result.startswith("Confirmados"):
        return "Os preferidos"
    return result


def _notes_flags(notes):
    plain = re.sub(r"[^a-z0-9]", "", strip_accents(notes or "").lower())
    wordless = "semdialogos" in plain or "sempalavras" in plain
    calm = "calm" in plain
    return wordless, calm


def _parse_channel_line(line):
    """
    The channel part of a line (no section). Returns (entry, notes) or None when the line has no channel id.
    Mirrors the Java branch: '- ' / '-UC' = disabled; 'id | name | notes' or 'id # name'.
    """
    enabled = True
    if line.startswith("- ") or line.startswith("-UC"):
        enabled = False
        line = line[1:].strip()
    name = None
    notes = None
    id_part = line
    wordless = calm = False
    if "|" in line:
        fields = line.split("|")
        # Java String.split drops trailing empty fields; the field count only matters for "fields.length > 2"
        while len(fields) > 1 and fields[-1] == "":
            fields.pop()
        id_part = fields[0]
        name = fields[1].strip() if len(fields) > 1 else None
        if len(fields) > 2:
            notes = fields[2].strip()
            wordless, calm = _notes_flags(fields[2])
    elif "#" in line:
        idx = line.index("#")
        id_part = line[:idx]
        name = line[idx + 1:].strip()
    if name is not None and name == "":
        name = None
    ids = []
    for match in CHANNEL_ID.finditer(id_part):
        if match.group(1) not in ids:
            ids.append(match.group(1))
    if not ids:
        return None
    entry = Entry(ids[0], name, enabled, ids[1:], notes, None, wordless, calm)
    return entry


class Line:
    """A line of an allow-list file, kept for a lossless round trip. kind: blank | comment | channel | other."""

    def __init__(self, kind, raw, entry=None):
        self.kind = kind
        self.raw = raw
        self.entry = entry
        self.modified = False


def parse_lines(text):
    """Every line of the file (comments and blanks too), with the parsed entry and its section on channel lines."""
    lines = []
    section = None
    header_candidate = None
    previous_is_comment = False
    for raw in re.split(r"\r?\n", text or ""):
        line = raw.strip()
        if not line:
            previous_is_comment = False
            lines.append(Line("blank", raw))
            continue
        if line.startswith("#"):
            header_candidate = None if previous_is_comment else line[1:].strip()
            previous_is_comment = True
            lines.append(Line("comment", raw))
            continue
        if header_candidate is not None:
            cleaned = clean_section(header_candidate)
            if cleaned is not None:
                section = cleaned
            header_candidate = None
        previous_is_comment = False
        entry = _parse_channel_line(line)
        if entry is None:
            lines.append(Line("other", raw))
        else:
            entry.section = section
            lines.append(Line("channel", raw, entry))
    # split() leaves a last empty string after a final newline: keep it so format_lines restores the newline
    return lines


def parse_allowlist(text):
    """The channel entries, like AllowedChannelData.parseText."""
    return [line.entry for line in parse_lines(text) if line.kind == "channel"]


def format_entry(entry):
    """'- UCmain,UCalias | name | notes' (the '- ' only when disabled; empty trailing columns are left out)."""
    text = ("" if entry.enabled else "- ") + ",".join(entry.ids)
    if entry.name or entry.notes:
        text += " | " + (entry.name or "")
    if entry.notes:
        text += " | " + entry.notes
    return text


def format_lines(lines):
    """Back to text: unchanged lines keep their exact original text."""
    out = []
    for line in lines:
        if line.kind == "channel" and line.modified:
            out.append(format_entry(line.entry))
        else:
            out.append(line.raw)
    return "\n".join(out)


def format_allowlist(entries, header=None):
    """A new file from entries, with a '# section' header line whenever the section changes."""
    out = []
    if header:
        out.extend("# " + h for h in header.splitlines())
    section = None
    for entry in entries:
        if entry.section and entry.section != section:
            out.append("")
            out.append("# " + entry.section)
            section = entry.section
        out.append(format_entry(entry))
    return "\n".join(out) + "\n"


# ---------------------------------------------------------------------------------------------------------------
# Manifest and zip entry rules (PackManifest.java)
# ---------------------------------------------------------------------------------------------------------------

TYPE_HERO = "hero"
TYPE_COUNTRY = "country"
FORMAT = 1
APP_PACK_LEVEL = 1
ID_RE = re.compile(r"[a-z0-9._-]{3,64}")
COLOR_RE = re.compile(r"#[0-9A-Fa-f]{6}")
LOCALE_RE = re.compile(r"[a-z]{2,3}(-[A-Z]{2})?")

MAX_ENTRIES = 2000
MAX_ZIP_HERO = 40 * 1024 * 1024
MAX_ZIP_COUNTRY = 60 * 1024 * 1024
MAX_TEXT = 512 * 1024
MAX_AUDIO = 1024 * 1024
MAX_IMAGE_FILE = 4 * 1024 * 1024
MAX_IMAGE_W, MAX_IMAGE_H, MAX_SQUARE = 1280, 800, 512


class ManifestError(ValueError):
    pass


def check_path(path):
    if not isinstance(path, str) or not path or path.startswith("/") or "\\" in path or ".." in path or ":" in path:
        raise ManifestError(f"invalid path in manifest: {path}")
    return path


def _opt_int(root, key, default):
    """org.json optInt: numbers and numeric strings, else the default."""
    value = root.get(key, default)
    if isinstance(value, bool):
        return default
    if isinstance(value, (int, float)):
        return int(value)
    if isinstance(value, str):
        try:
            return int(float(value))
        except ValueError:
            return default
    return default


def _opt_string(root, key, default=""):
    value = root.get(key)
    if value is None:
        return default
    if isinstance(value, bool):
        return "true" if value else "false"
    return value if isinstance(value, str) else str(value)


def _required(root, key):
    value = _opt_string(root, key).strip()
    if not value:
        raise ManifestError(f"{key} is required")
    return value


def _opt_path(root, key):
    value = root.get(key)
    if value is None or value == "":
        return None
    return check_path(_opt_string(root, key))


def validate_manifest(manifest):
    """
    Same checks as PackManifest.parse (Java). `manifest` is the JSON text or an already parsed dict.
    Returns a dict with the parsed fields (type, id, version, ..., referenced = files that must exist).
    Raises ManifestError with a readable reason.
    """
    if isinstance(manifest, (str, bytes)):
        try:
            root = json.loads(manifest)
        except ValueError:
            raise ManifestError("manifest.json is not valid JSON")
    else:
        root = manifest
    if not isinstance(root, dict):
        raise ManifestError("manifest.json is not valid JSON")
    m = {}
    fmt = _opt_int(root, "format", 0)
    if fmt != FORMAT:
        raise ManifestError(f"unsupported manifest format {fmt}")
    m["type"] = _opt_string(root, "type")
    if m["type"] not in (TYPE_HERO, TYPE_COUNTRY):
        raise ManifestError("type must be 'hero' or 'country'")
    m["id"] = _opt_string(root, "id")
    if not ID_RE.fullmatch(m["id"]):
        raise ManifestError("invalid id (a-z 0-9 . _ -, 3-64 characters)")
    m["version"] = _opt_int(root, "version", 0)
    if m["version"] < 1:
        raise ManifestError("version must be 1 or more")
    if _opt_int(root, "minApp", 1) > APP_PACK_LEVEL:
        raise ManifestError("needs a newer app")
    for key in ("name", "author", "licence"):
        m[key] = _required(root, key)
    m["credits"] = _opt_string(root, "credits")
    referenced = []
    if m["type"] == TYPE_HERO:
        m["displayName"] = _required(root, "displayName")
        palette = root.get("palette")
        if isinstance(palette, dict):
            for key, value in palette.items():
                if not isinstance(value, str) or not COLOR_RE.fullmatch(value):
                    raise ManifestError(f"palette.{key} must be #RRGGBB")
        art = root.get("art")
        if not isinstance(art, dict):
            raise ManifestError("art is required")
        m["art"] = {}
        for key, value in art.items():
            if isinstance(value, str):
                m["art"][key] = check_path(value)
                referenced.append(value)
        for key in ("mark", "hero", "glove"):
            if key not in m["art"]:
                raise ManifestError(f"art.{key} is required")
        voice = root.get("voice")
        if isinstance(voice, dict):
            for key in voice:
                check_path(_opt_string(voice, key))
    else:
        m["locale"] = _required(root, "locale")
        if not LOCALE_RE.fullmatch(m["locale"]):
            raise ManifestError("locale must look like pt-PT")
        m["displayName"] = _required(root, "displayName")
        content = root.get("content") if isinstance(root.get("content"), dict) else {}
        m["hl"] = content.get("hl")
        m["gl"] = content.get("gl")
        for key in ("flag", "strings", "quiz", "allowlist", "language"):
            m[key] = _opt_path(root, key)
            if m[key]:
                referenced.append(m[key])
        m["names"] = _opt_path(root, "names")  # names library folder (ignored by the Java parser)
        voice = root.get("voice") if isinstance(root.get("voice"), dict) else {}
        m["phrases"] = _opt_path(voice, "phrases")
        if m["phrases"]:
            referenced.append(m["phrases"])
        clips = voice.get("clips")
        m["clips"] = check_path(_opt_string(voice, "clips")) if clips is not None else None
        generator = voice.get("generator")
        m["generator"] = {k: _opt_string(generator, k) for k in generator} if isinstance(generator, dict) else {}
    m["referenced"] = referenced
    return m


def check_entry(name, size):
    """PackManifest.checkEntry: None if the zip entry is allowed, else the reason."""
    if name.startswith("/") or "\\" in name or ".." in name or ":" in name:
        return f"unsafe path: {name}"
    if name.endswith("/"):
        return None
    file = name[name.rfind("/") + 1:]
    lower = file.lower()
    if lower.startswith("license") or lower.startswith("licence"):
        return "licence file too big" if size > MAX_TEXT else None
    ext = lower[lower.rfind("."):] if "." in lower else ""
    if ext in (".json", ".txt"):
        return f"text file too big: {name}" if size > MAX_TEXT else None
    if ext in (".webp", ".png"):
        return f"image file too big: {name}" if size > MAX_IMAGE_FILE else None
    if ext in (".ogg", ".mp3"):
        return f"audio clip too big: {name}" if size > MAX_AUDIO else None
    return f"file type not allowed: {name}"


def check_zip_entries(entries, pack_type, zip_size=None):
    """
    entries: [(name, size)]. Returns a list of problems (empty = OK): entry rules, entry count, zip size.
    """
    problems = []
    if len(entries) > MAX_ENTRIES:
        problems.append(f"too many entries: {len(entries)} > {MAX_ENTRIES}")
    for name, size in entries:
        reason = check_entry(name, size)
        if reason:
            problems.append(reason)
    limit = MAX_ZIP_HERO if pack_type == TYPE_HERO else MAX_ZIP_COUNTRY
    if zip_size is not None and zip_size > limit:
        problems.append(f"zip too big: {zip_size} bytes > {limit}")
    return problems


def check_strings(data):
    """strings.json: problems list (non kids_ keys, unknown {tokens})."""
    problems = []
    if not isinstance(data, dict):
        return ["strings.json must be an object"]
    for key, value in data.items():
        if not key.startswith("kids_"):
            problems.append(f"strings.json: key {key} ignored (only kids_*)")
        elif not isinstance(value, str) or "{" in re.sub(r"\{(name|hero)\}", "", value):
            problems.append(f"strings.json: {key} has an unknown {{token}} (only {{name}} and {{hero}})")
    return problems


QUIZ_COUNT_CLIPS = ["macas", "estrelas", "baloes", "peixes", "flores", "carros"]
QUIZ_ANIMAL_CLIPS = ["vaca", "gato", "cao", "pato", "ovelha", "porco"]
QUIZ_SHAPE_CLIPS = ["no_circulo", "no_quadrado", "no_triangulo", "na_estrela"]
QUIZ_COLOR_CLIPS = ["vermelho", "azul", "amarelo", "verde", "laranja", "roxo", "preto", "branco"]


def quiz_clip_keys(quiz):
    """The voice clip keys the app asks for with this quiz.json (the phrases.txt of the pack should have them)."""
    keys = {"q_quantos_dedos", "q_bolinhas_peca", "q_bolinhas_pretas", "q_sombra", "q_maior", "q_mais_pequeno"}
    keys |= {f"q_qual_mao_mostra_{n}" for n in range(1, 11)}
    keys |= {f"q_qual_peca_tem_{n}" for n in range(1, 7)}
    keys |= {f"q_toca_no_{n}" for n in range(0, 21)}
    for o in (quiz.get("count") or {}).get("objects", []):
        keys |= {"q_quantos_" + o.get("clip", ""), "q_onde_ha_mais_" + o.get("clip", "")}
    for letter in quiz.get("letters", ""):
        keys.add("q_toca_na_letra_" + letter.lower())
    for w in quiz.get("firstLetter", []):
        keys.add("q_comeca_" + w.get("clip", ""))
    for c in quiz.get("colors", []):
        keys.add("q_toca_no_" + c.get("clip", ""))
    for s in quiz.get("shapes", []):
        keys.add("q_toca_" + s.get("clip", ""))
    for a in quiz.get("animals", []):
        keys |= {"q_som_" + a.get("clip", ""), "q_qual_" + a.get("clip", "")}
    return keys


def check_quiz(quiz):
    """quiz.json structure (the app draws pictures by index, so counts and clip ids are fixed)."""
    problems = []
    if not isinstance(quiz, dict):
        return ["quiz.json must be an object"]

    def fixed(path, items, clips, fields):
        if not isinstance(items, list) or [i.get("clip") for i in items if isinstance(i, dict)] != clips:
            problems.append(f"quiz.json: {path} must be {len(clips)} entries with clip ids {clips} in that order")
            return
        for i, item in enumerate(items):
            for field in fields:
                if not item.get(field):
                    problems.append(f"quiz.json: {path}[{i}].{field} is missing")

    fixed("count.objects", (quiz.get("count") or {}).get("objects"), QUIZ_COUNT_CLIPS, ("emoji", "word"))
    fixed("animals", quiz.get("animals"), QUIZ_ANIMAL_CLIPS, ("name", "sound"))
    fixed("shapes", quiz.get("shapes"), QUIZ_SHAPE_CLIPS, ("symbol", "target"))
    fixed("colors", quiz.get("colors"), QUIZ_COLOR_CLIPS, ("name", "color"))
    for c in quiz.get("colors") or []:
        if isinstance(c, dict) and not COLOR_RE.fullmatch(str(c.get("color", ""))):
            problems.append(f"quiz.json: colour {c.get('name')} must be #RRGGBB")
    numbers = quiz.get("numbers")
    if not isinstance(numbers, list) or len(numbers) != 11:
        problems.append("quiz.json: numbers must be the 11 words for 0-10")
    letters = quiz.get("letters", "")
    if not letters or not letters.isalpha() or letters != letters.upper():
        problems.append("quiz.json: letters must be uppercase letters")
    for i, w in enumerate(quiz.get("firstLetter") or []):
        if len(w.get("letter", "")) != 1 or not w.get("word") or not w.get("clip"):
            problems.append(f"quiz.json: firstLetter[{i}] needs letter (1 char), word and clip")
        elif not strip_accents(w["word"]).upper().startswith(w["letter"].upper()):
            problems.append(f"quiz.json: firstLetter {w['word']} does not start with {w['letter']}")
    for key in ("fingers", "whichHand", "dominoTile", "dominoBlack", "whichDomino", "touchNumber", "whereMore",
                "touchLetter", "touchLetterSpeech", "firstLetterPrompt", "touchColor", "touchShape", "animalSound",
                "animalWhich", "shadow", "biggest", "smallest"):
        if not isinstance(quiz.get(key), str) or not quiz.get(key):
            problems.append(f"quiz.json: {key} is missing")
    return problems


def read_phrase_keys(text):
    """Keys of a phrases.txt ('key | generic | named | @voz=...')."""
    keys = []
    for raw in text.splitlines():
        line = raw.strip()
        if line and not line.startswith("#") and "|" in line:
            keys.append(line.split("|")[0].strip())
    return keys


# ---------------------------------------------------------------------------------------------------------------
# YouTube pages: pure parsers
# ---------------------------------------------------------------------------------------------------------------

def extract_initial_data(html):
    """The ytInitialData JSON object embedded in a YouTube HTML page (None if not found)."""
    for marker in ("var ytInitialData = ", "window[\"ytInitialData\"] = ", "ytInitialData = "):
        idx = html.find(marker)
        if idx >= 0:
            start = html.find("{", idx)
            try:
                obj, _ = json.JSONDecoder().raw_decode(html, start)
                return obj
            except ValueError:
                continue
    return None


def walk(node, key):
    """Every value stored under `key` anywhere in a nested JSON structure (depth first, document order)."""
    found = []

    def visit(current):
        if isinstance(current, dict):
            for k, v in current.items():
                if k == key:
                    found.append(v)
                visit(v)
        elif isinstance(current, list):
            for v in current:
                visit(v)

    visit(node)
    return found


def text_of(node):
    """{'simpleText': ...} or {'runs': [{'text': ...}]} or {'content': ...} -> str."""
    if node is None:
        return ""
    if isinstance(node, str):
        return node
    if "simpleText" in node:
        return node["simpleText"]
    if "runs" in node:
        return "".join(run.get("text", "") for run in node["runs"])
    if "content" in node:
        return node["content"]
    return ""


def _badges(renderer):
    styles = []
    for badge in renderer.get("ownerBadges", []) + renderer.get("badges", []):
        b = badge.get("metadataBadgeRenderer", {})
        styles.append((b.get("style", "") + " " + b.get("tooltip", "") + " " + b.get("label", "")).strip())
    return styles


def parse_search_channels(data):
    """
    Channel results of a search page (ytInitialData). Each: {id, title, handle, subscribers, verified, artist,
    description}. Newer pages put the @handle in subscriberCountText and the subscribers in videoCountText.
    """
    result = []
    seen = set()
    for r in walk(data, "channelRenderer"):
        cid = r.get("channelId")
        if not cid or cid in seen:
            continue
        seen.add(cid)
        sub = text_of(r.get("subscriberCountText"))
        vids = text_of(r.get("videoCountText"))
        url = (r.get("navigationEndpoint", {}).get("browseEndpoint", {}).get("canonicalBaseUrl") or "")
        handle = url[2:] if url.startswith("/@") else ""
        if sub.startswith("@"):
            handle = handle or sub[1:]
            sub = vids
        badges = " ".join(_badges(r)).upper()
        result.append({
            "id": cid,
            "title": text_of(r.get("title")),
            "handle": urllib.parse.unquote(handle),
            "subscribers": sub,
            "verified": "VERIFIED" in badges,
            "artist": "ARTIST" in badges,
            "description": text_of(r.get("descriptionSnippet")),
        })
    return result


ATOM = "{http://www.w3.org/2005/Atom}"
YT = "{http://www.youtube.com/xml/schemas/2015}"
MEDIA = "{http://search.yahoo.com/mrss/}"


def parse_rss(xml_text):
    """
    Channel RSS (the 15 latest uploads). Returns {channel_id, title, author, entries: [{video_id, title, published
    (datetime, UTC), link, shorts (link is /shorts/), views}]}.
    """
    root = ET.fromstring(xml_text)
    feed = {"channel_id": (root.findtext(YT + "channelId") or "").strip(),
            "title": (root.findtext(ATOM + "title") or "").strip(),
            "author": (root.findtext(ATOM + "author/" + ATOM + "name") or "").strip(),
            "entries": []}
    if feed["channel_id"] and not feed["channel_id"].startswith("UC"):
        feed["channel_id"] = "UC" + feed["channel_id"]
    for e in root.findall(ATOM + "entry"):
        link_el = e.find(ATOM + "link")
        link = link_el.get("href", "") if link_el is not None else ""
        stats = e.find(MEDIA + "group/" + MEDIA + "community/" + MEDIA + "statistics")
        feed["entries"].append({
            "video_id": (e.findtext(YT + "videoId") or "").strip(),
            "title": (e.findtext(ATOM + "title") or "").strip(),
            "published": parse_iso(e.findtext(ATOM + "published")),
            "link": link,
            "shorts": "/shorts/" in link,
            "views": int(stats.get("views", "0")) if stats is not None and stats.get("views", "").isdigit() else None,
        })
    return feed


def parse_iso(text):
    if not text:
        return None
    try:
        return datetime.datetime.fromisoformat(text.strip().replace("Z", "+00:00"))
    except ValueError:
        return None


def parse_duration(text):
    """'1:02:03' -> 3723 seconds, '' -> None."""
    if not text:
        return None
    parts = re.findall(r"\d+", text)
    if not parts or not re.fullmatch(r"[\d:.\s]+", text.strip()):
        return None
    seconds = 0
    for part in parts:
        seconds = seconds * 60 + int(part)
    return seconds


_REL_UNITS = [
    (("second", "segundo"), 1 / 86400),
    (("minute", "minuto"), 1 / 1440),
    (("hour", "hora"), 1 / 24),
    (("day", "dia"), 1),
    (("week", "semana"), 7),
    (("month", "mês", "mes"), 30),
    (("year", "ano"), 365),
]
_REL_ABBREV = {"s": 1 / 86400, "sec": 1 / 86400, "min": 1 / 1440, "h": 1 / 24, "hr": 1 / 24, "hrs": 1 / 24, "d": 1,
               "wk": 7, "wks": 7, "w": 7, "mo": 30, "mos": 30, "yr": 365, "yrs": 365, "y": 365}


def parse_relative_age_days(text):
    """'3 days ago' / '3 wk ago' / 'há 2 semanas' / 'Streamed 1 year ago' -> approximate age in days, else None."""
    if not text:
        return None
    lower = text.lower()
    match = re.search(r"(\d+)\s*([^\W\d_]+)", lower)
    if not match:
        return None
    number, unit = int(match.group(1)), match.group(2)
    if unit in _REL_ABBREV:
        return number * _REL_ABBREV[unit]
    for names, days in _REL_UNITS:
        if any(unit.startswith(n) for n in names):
            return number * days
    return None


def _video_from_renderer(r):
    title = text_of(r.get("title"))
    length = text_of(r.get("lengthText"))
    overlays = json.dumps(r.get("thumbnailOverlays", []))
    badges = " ".join(_badges(r)).upper()
    live = ("LIVE" in badges) or ('"style": "LIVE"' in overlays) or bool(r.get("upcomingEventData"))
    if not length:
        for overlay in r.get("thumbnailOverlays", []):
            status = overlay.get("thumbnailOverlayTimeStatusRenderer")
            if status:
                length = text_of(status.get("text"))
                live = live or status.get("style") == "LIVE"
    thumbs = (r.get("thumbnail") or {}).get("thumbnails") or []
    return {
        "id": r.get("videoId"),
        "title": title,
        "duration": parse_duration(length),
        "lengthText": length,
        "publishedText": text_of(r.get("publishedTimeText")),
        "thumb": thumbs[-1]["url"].split("?")[0] if thumbs else f"https://i.ytimg.com/vi/{r.get('videoId')}/hqdefault.jpg",
        "live": live,
        "shorts": False,
    }


def _video_from_lockup(lockup):
    """Newer layout: lockupViewModel (contentType LOCKUP_CONTENT_TYPE_VIDEO)."""
    vid = lockup.get("contentId")
    if not vid or "VIDEO" not in lockup.get("contentType", "VIDEO"):
        return None
    meta = lockup.get("metadata", {}).get("lockupMetadataViewModel", {})
    title = (meta.get("title") or {}).get("content", "")
    published = ""
    for row in walk(meta, "metadataParts"):
        for part in row:
            for text in (part.get("accessibilityLabel", ""), (part.get("text") or {}).get("content", "")):
                if not published and parse_relative_age_days(text) is not None and "view" not in text.lower()                         and "visualiza" not in text.lower():
                    published = text
    length = ""
    live = False
    for badge in walk(lockup.get("contentImage", {}), "thumbnailBadgeViewModel"):
        text = badge.get("text", "")
        if re.fullmatch(r"[\d:]+", text):
            length = text
        elif "LIVE" in text.upper() or "DIRETO" in text.upper():
            live = True
    return {"id": vid, "title": title, "duration": parse_duration(length), "lengthText": length,
            "publishedText": published, "thumb": f"https://i.ytimg.com/vi/{vid}/hqdefault.jpg", "live": live,
            "shorts": False}


def parse_channel_videos(data):
    """
    The /videos tab of a channel (ytInitialData): {channel_id, title, videos: [{id, title, duration (s), lengthText,
    publishedText, thumb, live, shorts}]}. Shorts shelves (reelItemRenderer / shortsLockupViewModel) are marked.
    """
    meta = next(iter(walk(data, "channelMetadataRenderer")), {})
    videos = []
    seen = set()
    for r in walk(data, "videoRenderer") + walk(data, "gridVideoRenderer"):
        v = _video_from_renderer(r)
        if v["id"] and v["id"] not in seen:
            seen.add(v["id"])
            videos.append(v)
    for lockup in walk(data, "lockupViewModel"):
        v = _video_from_lockup(lockup)
        if v and v["id"] not in seen:
            seen.add(v["id"])
            videos.append(v)
    for r in walk(data, "reelItemRenderer"):
        if r.get("videoId") and r["videoId"] not in seen:
            seen.add(r["videoId"])
            videos.append({"id": r["videoId"], "title": text_of(r.get("headline")), "duration": None,
                           "lengthText": "", "publishedText": "", "thumb": "", "live": False, "shorts": True})
    return {"channel_id": meta.get("externalId", ""), "title": meta.get("title", ""), "videos": videos}


# ---------------------------------------------------------------------------------------------------------------
# Language scoring
# ---------------------------------------------------------------------------------------------------------------

def java_regex(regex):
    """The Java regexes of language.json in Python syntax (\\p{L} -> letters)."""
    return re.compile(regex.replace(r"\p{L}", r"[^\W\d_]"))


def load_markers(path_or_dict):
    """
    language.json, either flat {"positive": [...], "negative": [...], "negativeLocale": "pt-BR"} or with a
    "variant" object {"locale", "other", "positive", "negative", "positiveWeak", "negativeWeak", "positivePatterns",
    "negativePatterns"} (KidsLanguageDetector.apply). Returns {"positive": {word: weight}, "negative": {...},
    "positivePatterns": [re], "negativePatterns": [re], "locale", "negativeLocale", "lang"}.
    """
    if isinstance(path_or_dict, dict):
        data = path_or_dict
    else:
        with open(path_or_dict, encoding="utf-8") as f:
            data = json.load(f)
    variant = data.get("variant") if isinstance(data.get("variant"), dict) else data

    def words(key):
        return [w.strip().lower() for w in variant.get(key, []) if isinstance(w, str) and w.strip()]

    positive = {w: 2 for w in words("positive")}
    positive.update({w: 1 for w in words("positiveWeak")})
    negative = {w: 2 for w in words("negative")}
    negative.update({w: 1 for w in words("negativeWeak")})
    locale = variant.get("locale", "")
    return {"positive": positive, "negative": negative,
            "positivePatterns": [java_regex(r) for r in variant.get("positivePatterns", []) if r],
            "negativePatterns": [java_regex(r) for r in variant.get("negativePatterns", []) if r],
            "locale": locale,
            "negativeLocale": variant.get("other") or variant.get("negativeLocale") or data.get("negativeLocale", ""),
            "lang": data.get("lang") or locale.split("-")[0]}


def score_text(text, markers):
    """
    KidsLanguageDetector.variantScore with the pack markers: + weight per positive word, - weight per negative word
    (2, or 1 for the *Weak lists), multi-word markers matched as substrings, +-2 per pattern match.
    Returns (score, positive hits, negative hits).
    """
    if not text:
        return 0, [], []
    lower = text.lower()
    positive, negative = markers["positive"], markers["negative"]
    score = 0
    pos_hits, neg_hits = [], []
    for word in re.findall(r"[^\W\d_]+", lower):
        if word in positive:
            score += positive[word]
            pos_hits.append(word)
        if word in negative:
            score -= negative[word]
            neg_hits.append(word)
    for marker, weight in positive.items():
        if " " in marker and marker in lower:
            score += weight
            pos_hits.append(marker)
    for marker, weight in negative.items():
        if " " in marker and marker in lower:
            score -= weight
            neg_hits.append(marker)
    for pattern in markers.get("positivePatterns", []):
        for m in pattern.finditer(lower):
            score += 2
            pos_hits.append(m.group(0))
    for pattern in markers.get("negativePatterns", []):
        for m in pattern.finditer(lower):
            score -= 2
            neg_hits.append(m.group(0))
    return score, pos_hits, neg_hits


def score_titles(titles, markers):
    """Sum over titles: {score, positive: [...hits], negative: [...hits], negative_titles: [...]}."""
    total = 0
    pos, neg, neg_titles = [], [], []
    for title in titles:
        s, p, n = score_text(title, markers)
        total += s
        pos += p
        neg += n
        if n:
            neg_titles.append(title)
    return {"score": total, "positive": pos, "negative": neg, "negative_titles": neg_titles,
            "negativeLocale": markers.get("negativeLocale", "")}


STOP_WORDS = {
    "pt": set("não uma um para com do da dos das os as ao aos mais como é está isso isto muito também são coisa meu minha "
              "novo nova vamos aprender brincar cores números canção canções música músicas desenhos animados história "
              "histórias crianças infantil episódio episódios português".split()),
    "es": set("el los las del por una muy pero y es está para canción canciones niños cuentos aprende colores números "
              "dibujos español con en su más".split()),
    "en": set("the and is of to with for you this how kids song songs learn colors colours numbers story stories "
              "nursery rhymes cartoon english episode my new".split()),
    "fr": set("le les des est et pour une avec dans chanson chansons enfants dessin animé français apprendre couleurs "
              "histoire du au".split()),
    "de": set("der die und das ist mit für nicht kinder lied lieder deutsch lernen farben geschichte ein eine "
              "zum".split()),
    "it": set("il gli della che per sono bambini canzone canzoni italiano impara colori storia cartoni animati di "
              "un".split()),
}


def detect_language(text):
    """Rough guess from function words (KidsLanguageDetector.detectLanguage): 'pt', 'en', ... or None."""
    lower = (text or "").lower()
    counts = collections.Counter()
    for word in re.findall(r"[^\W\d_]+", lower):
        for lang, words in STOP_WORDS.items():
            if word in words:
                counts[lang] += 1
    if "ção" in lower or "ções" in lower or "ã" in lower or "õ" in lower:
        counts["pt"] += 2
    if "ñ" in lower or "¿" in lower or "¡" in lower or "ción" in lower:
        counts["es"] += 2
    if "ß" in lower or "ü" in lower:
        counts["de"] += 2
    if not counts:
        return None
    (best, n), *rest = counts.most_common(2) + [(None, 0)]
    return best if n > rest[0][1] else None


def other_language_share(titles, lang):
    """Share of titles detected as another language than `lang` (titles with no guess are ignored)."""
    guesses = [detect_language(t) for t in titles]
    known = [g for g in guesses if g]
    if not known or not lang:
        return 0.0
    return sum(1 for g in known if g != lang) / len(known)


# ---------------------------------------------------------------------------------------------------------------
# Heuristic flags
# ---------------------------------------------------------------------------------------------------------------

def shorts_ratio(entries):
    """Share of Shorts among RSS entries (/shorts/ link or #shorts in the title)."""
    if not entries:
        return 0.0
    n = sum(1 for e in entries if e.get("shorts") or "#short" in e.get("title", "").lower())
    return n / len(entries)


LIVE_RE = re.compile(r"24/7|24h|live\s*stream|🔴|ao vivo|em direto|\blive\b", re.I)


def live_ratio(titles):
    if not titles:
        return 0.0
    return sum(1 for t in titles if LIVE_RE.search(t)) / len(titles)


def inactive_since(entries, now=None, months=12):
    """The year of the latest upload when it is older than `months`, else None (also None without entries)."""
    dates = [e["published"] for e in entries if e.get("published")]
    if not dates:
        return None
    latest = max(dates)
    now = now or datetime.datetime.now(datetime.timezone.utc)
    if (now - latest).days > months * 30.4:
        return latest.year
    return None


def _template(title):
    text = strip_accents(title.lower())
    text = re.sub(r"\d+", "#", text)
    text = re.sub(r"[^\w#]+", " ", text)
    return text.split()


def strip_branding(titles):
    """Drops the ' | '-separated title segments repeated in 40%+ of the titles (channel name, series tagline)."""
    split = [[seg.strip() for seg in re.split(r"\s+\|\s+|\s*\|\s*", t) if seg.strip()] for t in titles]
    counts = collections.Counter(seg.lower() for segs in split for seg in set(segs))
    common = {seg for seg, n in counts.items() if n >= max(2, 0.4 * len(titles))}
    result = []
    for t, segs in zip(titles, split):
        kept = [seg for seg in segs if seg.lower() not in common]
        result.append(" | ".join(kept) if kept else t)
    return result


def slop_score(titles):
    """
    0..1: how templated the titles are (mass-produced / AI channels), after dropping repeated branding segments:
    the share of titles that share their first three words with the most common prefix, or the average similarity
    of title pairs, whichever is higher. Legitimate series ('Letter A', 'Letter B', ...) also score high, so a
    verified channel is only flagged, never excluded, for this.
    """
    titles = strip_branding([t for t in titles if t])
    if len(titles) < 6:
        return 0.0
    prefixes = collections.Counter(" ".join(_template(t)[:3]) for t in titles)
    prefix_share = prefixes.most_common(1)[0][1] / len(titles)
    norm = [" ".join(_template(t)) for t in titles]
    pairs = [(a, b) for i, a in enumerate(norm) for b in norm[i + 1:]]
    similarity = sum(difflib.SequenceMatcher(None, a, b).ratio() for a, b in pairs) / len(pairs)
    return max(prefix_share, similarity)


SLOP_WORDS = re.compile(r"\b(ai|a\.i\.|ia)\b|wrong heads|wrong colou?rs?|finger family|surprise eggs?|unboxing|prank|"
                        r"toy review|brinquedos? surpresa|ovos? surpresa|abrindo", re.I)


def channel_flags(feed, markers=None, query=None, verified=False, now=None):
    """
    Flags for a candidate channel from its RSS feed (and the search result badge). Returns a dict:
      official, alias (VEVO/Topic), shorts, live, inactive (year or None), slop (0..1), slop_words, language
      (score_titles result), titles (count)
    """
    entries = feed.get("entries", []) if feed else []
    titles = [e["title"] for e in entries]
    title = (feed or {}).get("title", "")
    flags = {
        "titles": len(titles),
        "alias": title.endswith(" - Topic") or "vevo" in title.lower(),
        "official": bool(verified) or bool(query and normalize_channel_name(title) == normalize_channel_name(query))
                    or bool(re.search(r"\b(official|oficial)\b", title, re.I)),
        "shorts": shorts_ratio(entries),
        "live": live_ratio(titles),
        "inactive": inactive_since(entries, now),
        "slop": slop_score(titles),
        "slop_words": sorted({m.group(0).lower() for t in titles for m in [SLOP_WORDS.search(t)] if m}),
        "language": score_titles(titles, markers) if markers else None,
        "other_language": other_language_share(titles, (markers or {}).get("lang")),
        "verified": bool(verified),
    }
    return flags


def decide(flags, min_titles=10):
    """
    ('enabled' | 'disabled' | 'excluded', reason) from channel_flags. A human still reviews every line.
    """
    lang = flags.get("language")
    if flags["titles"] == 0:
        return "excluded", "no recent uploads in the RSS feed"
    if flags["live"] >= 0.5:
        return "excluded", "live 24/7 streams"
    if len(flags["slop_words"]) >= 2 or (flags["slop"] >= 0.7 and not flags.get("verified")):
        return "excluded", "possible AI slop / templated titles" + (
            f" ({', '.join(flags['slop_words'])})" if flags["slop_words"] else "")
    if flags.get("other_language", 0) >= 0.5:
        return "excluded", "titles mostly in another language"
    if lang and lang["score"] < 0 and len(lang["negative"]) > len(lang["positive"]):
        words = ", ".join(sorted(set(lang["negative"]))[:5])
        if flags.get("verified"):
            return "disabled", f"official, but titles look {lang.get('negativeLocale') or 'like the other variant'}: {words}"
        return "excluded", "language variant: " + words
    if flags["shorts"] >= 0.6:
        return "disabled", "mostly Shorts"
    if flags["inactive"]:
        return "disabled", f"inactive since {flags['inactive']}"
    if not flags["official"]:
        return "disabled", "not verified as official: check by hand"
    if flags["titles"] < min_titles:
        return "disabled", f"only {flags['titles']} recent titles"
    if flags["slop"] >= 0.7:
        return "enabled", "official; very regular titles (a series?): check by hand"
    return "enabled", "official, recent titles look fine"


# ---------------------------------------------------------------------------------------------------------------
# Network (standard library only, no API key). Keep everything above free of network access.
# ---------------------------------------------------------------------------------------------------------------

USER_AGENT = "SmartTubeKids-packs/1.0"
DELAY = 1.0
_last_request = [0.0]


class NotFound(Exception):
    pass


def fetch(url, delay=None, retries=2):
    """GET with a polite User-Agent, a small delay between requests and the EU consent cookie (no consent page)."""
    wait = (DELAY if delay is None else delay) - (time.time() - _last_request[0])
    if wait > 0:
        time.sleep(wait)
    request = urllib.request.Request(url, headers={
        "User-Agent": USER_AGENT,
        "Accept-Language": "en-GB,en;q=0.8",
        "Cookie": "CONSENT=YES+cb; SOCS=CAI",
    })
    for attempt in range(retries + 1):
        try:
            _last_request[0] = time.time()
            with urllib.request.urlopen(request, timeout=30) as response:
                return response.read().decode("utf-8", errors="replace")
        except urllib.error.HTTPError as e:
            if e.code == 404:
                raise NotFound(url)
            if attempt == retries or e.code not in (429, 500, 502, 503):
                raise
        except urllib.error.URLError:
            if attempt == retries:
                raise
        time.sleep(3 * (attempt + 1))
    return ""


def search_channels(query, hl="en", gl="GB"):
    """Channel search results (no API key): the results page with the 'channels' filter."""
    url = ("https://www.youtube.com/results?search_query=" + urllib.parse.quote_plus(query)
           + "&sp=EgIQAg%3D%3D&hl=" + urllib.parse.quote(hl) + "&gl=" + urllib.parse.quote(gl))
    data = extract_initial_data(fetch(url))
    return parse_search_channels(data) if data else []


def fetch_rss(channel_id):
    """The channel RSS feed parsed, or None when the channel does not exist (404)."""
    try:
        return parse_rss(fetch("https://www.youtube.com/feeds/videos.xml?channel_id=" + channel_id))
    except NotFound:
        return None


def fetch_channel_videos(channel_id, hl="en", gl="GB"):
    """The /videos tab (about 30 latest long-form videos) parsed, or None (404)."""
    url = f"https://www.youtube.com/channel/{channel_id}/videos?hl={urllib.parse.quote(hl)}&gl={urllib.parse.quote(gl)}"
    try:
        data = extract_initial_data(fetch(url))
    except NotFound:
        return None
    return parse_channel_videos(data) if data else None
