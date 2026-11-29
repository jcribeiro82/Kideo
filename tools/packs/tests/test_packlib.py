"""
Unit tests for tools/packs/packlib.py (no network). Run: python -m unittest discover tools/packs/tests
"""

import datetime
import json
import os
import sys
import unittest

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.dirname(HERE))
import packlib  # noqa: E402

FIXTURES = os.path.join(HERE, "fixtures")


def fixture(name):
    with open(os.path.join(FIXTURES, name), encoding="utf-8") as f:
        return f.read()


UTC = datetime.timezone.utc

SAMPLE_LIST = """# Kideo - test list
# Format: ID | name | notes

# Confirmados PT-PT
UCdFnXETzOn-BQT_ZtQE1nTw | RTP zigzag | RTP, conteúdo infantil
UCrRCYfAdzBO3ViaOseB9dJw,UCvw-R-r3p6Hc-yj1qyoPslQ | Panda e os Caricas | música infantil

# Sem diálogos (servem em qualquer língua), canais oficiais
UCS7H8U-n5mINVJjJsaRtGHg | Ovelha Choné | sem diálogos, serve em qualquer língua
UCOOi7JtIMDaYsaUjDBSTSIQ | Minúsculos | insetos, sem diálogos, calma
- UCkAGrHCLFmlK3H2kd6isipg | Mr Bean (oficial) | 7+

# PT-PT mas para crianças mais velhas (7+)
# segunda linha de comentário: não é título de secção
-UCC6wGz6GgAPuEs8vO_dRwVA | Cartoon Network Portugal | 7+
UC-9l7xPrNNdFsZ4I2LlehKw # Disney Channel PT

# ===== Adicionados =====

# Canções e cantigas: cantigas tradicionais
UCUlXvib5Tp2jMTySMWHbf0Q,UCqwSc9FrLQqpHiftnwyGOTA | Tucantar (+ Tópico) |
not a channel line
"""


class AllowListTest(unittest.TestCase):
    def test_parse(self):
        entries = packlib.parse_allowlist(SAMPLE_LIST)
        self.assertEqual(8, len(entries))
        rtp = entries[0]
        self.assertEqual("UCdFnXETzOn-BQT_ZtQE1nTw", rtp.channel_id)
        self.assertEqual("RTP zigzag", rtp.name)
        self.assertTrue(rtp.enabled)
        self.assertEqual("Os preferidos", rtp.section)  # 'Confirmados ...' -> 'Os preferidos'
        self.assertEqual(["UCvw-R-r3p6Hc-yj1qyoPslQ"], entries[1].aliases)
        shaun = entries[2]
        self.assertEqual("Sem diálogos", shaun.section)  # explanation in brackets dropped
        self.assertTrue(shaun.wordless)
        self.assertFalse(shaun.calm)
        self.assertTrue(entries[3].calm and entries[3].wordless)
        self.assertFalse(entries[4].enabled)
        # two comment lines in a row: no new section, the previous one stays
        cartoon = entries[5]
        self.assertFalse(cartoon.enabled)
        self.assertEqual("Sem diálogos", cartoon.section)
        self.assertEqual("Disney Channel PT", entries[6].name)  # 'id # name'
        tucantar = entries[7]
        self.assertEqual("Canções e cantigas", tucantar.section)  # cut at ':'
        self.assertEqual("Tucantar (+ Tópico)", tucantar.name)
        self.assertEqual(["UCqwSc9FrLQqpHiftnwyGOTA"], tucantar.aliases)

    def test_round_trip_unchanged(self):
        lines = packlib.parse_lines(SAMPLE_LIST)
        self.assertEqual(SAMPLE_LIST, packlib.format_lines(lines))

    def test_round_trip_modified(self):
        lines = packlib.parse_lines(SAMPLE_LIST)
        channel = next(line for line in lines if line.kind == "channel")
        channel.entry.notes = "nova nota"
        channel.entry.enabled = False
        channel.modified = True
        text = packlib.format_lines(lines)
        self.assertIn("- UCdFnXETzOn-BQT_ZtQE1nTw | RTP zigzag | nova nota\n", text)
        again = packlib.parse_allowlist(text)
        self.assertFalse(again[0].enabled)
        self.assertEqual("nova nota", again[0].notes)
        self.assertEqual(len(packlib.parse_allowlist(SAMPLE_LIST)), len(again))

    def test_format_allowlist_sections(self):
        entries = packlib.parse_allowlist(SAMPLE_LIST)
        text = packlib.format_allowlist(entries, header="generated")
        again = packlib.parse_allowlist(text)
        self.assertEqual([e.ids for e in entries], [e.ids for e in again])
        self.assertEqual([e.enabled for e in entries], [e.enabled for e in again])
        self.assertEqual([e.section for e in entries], [e.section for e in again])

    def test_format_entry(self):
        entry = packlib.Entry("UC" + "a" * 22, "Name", False, ["UC" + "b" * 22], "note")
        self.assertEqual("- UC%s,UC%s | Name | note" % ("a" * 22, "b" * 22), packlib.format_entry(entry))
        self.assertEqual("UC" + "a" * 22, packlib.format_entry(packlib.Entry("UC" + "a" * 22)))

    def test_clean_section(self):
        self.assertIsNone(packlib.clean_section("===== Adicionados a 2026 ====="))
        self.assertEqual("Música clássica (concertos)", packlib.clean_section("Música clássica (concertos)"))
        self.assertEqual("Learn English (songs)", packlib.clean_section("Learn English (songs)"))
        self.assertEqual("Learn English", packlib.clean_section("Learn English: songs"))
        self.assertEqual("Numbers", packlib.clean_section("Numbers - counting"))

    def test_real_seed_lists_parse(self):
        root = os.path.abspath(os.path.join(HERE, "..", "..", ".."))
        for path in ("packs/pt-PT/allowlist.txt", "packs/en-GB/allowlist.txt"):
            full = os.path.join(root, path)
            if os.path.exists(full):
                with open(full, encoding="utf-8") as f:
                    text = f.read()
                entries = packlib.parse_allowlist(text)
                self.assertTrue(entries, path)
                self.assertEqual(text, packlib.format_lines(packlib.parse_lines(text)), path)


GOOD_COUNTRY = {
    "format": 1, "type": "country", "id": "org.example.country.en-gb", "version": 2, "name": "English",
    "author": "Someone", "licence": "CC-BY-4.0", "locale": "en-GB", "displayName": "English (UK)",
    "content": {"hl": "en-GB", "gl": "GB"}, "quiz": "quiz.json", "allowlist": "allowlist.txt",
    "language": "language.json", "flag": "flag.webp",
    "voice": {"phrases": "phrases.txt", "clips": "voice/",
              "generator": {"engine": "edge-tts", "voice": "en-GB-MaisieNeural", "rate": "+0%", "pitch": "+0Hz",
                            "effect": "none"}},
}

GOOD_HERO = {
    "format": 1, "type": "hero", "id": "org.example.hero.rocket", "version": 1, "name": "Rocket", "author": "Jane",
    "licence": "CC-BY-4.0", "displayName": "Rocket", "palette": {"primary": "#1565C0"},
    "art": {"mark": "art/mark.webp", "hero": "art/hero.webp", "glove": "art/glove.webp"},
}


class ManifestTest(unittest.TestCase):
    def test_good_country(self):
        m = packlib.validate_manifest(json.dumps(GOOD_COUNTRY))
        self.assertEqual("country", m["type"])
        self.assertEqual("en-GB", m["hl"])
        self.assertEqual("voice/", m["clips"])
        self.assertEqual("en-GB-MaisieNeural", m["generator"]["voice"])
        self.assertEqual({"flag.webp", "quiz.json", "allowlist.txt", "language.json", "phrases.txt"},
                         set(m["referenced"]))

    def test_good_hero(self):
        m = packlib.validate_manifest(GOOD_HERO)
        self.assertEqual({"art/mark.webp", "art/hero.webp", "art/glove.webp"}, set(m["referenced"]))

    def bad(self, base, message, **changes):
        manifest = json.loads(json.dumps(base))
        for key, value in changes.items():
            if value is None:
                manifest.pop(key, None)
            else:
                manifest[key] = value
        with self.assertRaises(packlib.ManifestError) as ctx:
            packlib.validate_manifest(manifest)
        self.assertIn(message, str(ctx.exception))

    def test_bad(self):
        with self.assertRaises(packlib.ManifestError):
            packlib.validate_manifest("{not json")
        self.bad(GOOD_COUNTRY, "format", format=2)
        self.bad(GOOD_COUNTRY, "type", type="theme")
        self.bad(GOOD_COUNTRY, "invalid id", id="Org.Example")
        self.bad(GOOD_COUNTRY, "invalid id", id="ab")
        self.bad(GOOD_COUNTRY, "invalid id", id="a" * 65)
        self.bad(GOOD_COUNTRY, "version", version=0)
        self.bad(GOOD_COUNTRY, "newer app", minApp=2)
        self.bad(GOOD_COUNTRY, "name is required", name=" ")
        self.bad(GOOD_COUNTRY, "author is required", author=None)
        self.bad(GOOD_COUNTRY, "licence is required", licence=None)
        self.bad(GOOD_COUNTRY, "locale", locale="english")
        self.bad(GOOD_COUNTRY, "displayName", displayName=None)
        self.bad(GOOD_COUNTRY, "invalid path", quiz="../quiz.json")
        self.bad(GOOD_COUNTRY, "invalid path", allowlist="/etc/passwd")
        self.bad(GOOD_COUNTRY, "invalid path", flag="C:flag.webp")
        self.bad(GOOD_HERO, "art is required", art=None)
        self.bad(GOOD_HERO, "art.glove", art={"mark": "a.webp", "hero": "b.webp"})
        self.bad(GOOD_HERO, "palette.primary", palette={"primary": "blue"})
        self.bad(GOOD_HERO, "displayName", displayName=None)

    def test_entries(self):
        self.assertIsNone(packlib.check_entry("voice/hello.ogg", 1000))
        self.assertIsNone(packlib.check_entry("LICENSE", 10))
        self.assertIsNone(packlib.check_entry("voice/", 0))
        self.assertIn("unsafe", packlib.check_entry("../x.json", 1))
        self.assertIn("unsafe", packlib.check_entry("a\\b.json", 1))
        self.assertIn("not allowed", packlib.check_entry("run.sh", 1))
        self.assertIn("not allowed", packlib.check_entry("inner.zip", 1))
        self.assertIn("too big", packlib.check_entry("a.txt", packlib.MAX_TEXT + 1))
        self.assertIn("too big", packlib.check_entry("a.ogg", packlib.MAX_AUDIO + 1))
        self.assertIsNone(packlib.check_entry("a.png", packlib.MAX_IMAGE_FILE))
        self.assertIn("too big", packlib.check_entry("a.webp", packlib.MAX_IMAGE_FILE + 1))
        many = [(f"voice/{i}.ogg", 10) for i in range(packlib.MAX_ENTRIES + 1)]
        self.assertTrue(any("too many" in p for p in packlib.check_zip_entries(many, "country")))
        self.assertTrue(packlib.check_zip_entries([], "hero", packlib.MAX_ZIP_HERO + 1))
        self.assertFalse(packlib.check_zip_entries([], "country", packlib.MAX_ZIP_HERO + 1))

    def test_strings(self):
        self.assertEqual([], packlib.check_strings({"kids_hello": "Olá, {name}! Sou o {hero}."}))
        self.assertEqual(1, len(packlib.check_strings({"kids_hello": "Olá {nome}"})))
        self.assertEqual(1, len(packlib.check_strings({"app_name": "x"})))

    def test_pack_quiz_files(self):
        root = os.path.abspath(os.path.join(HERE, "..", "..", ".."))
        for path in ("packs/pt-PT/quiz.json", "packs/en-GB/quiz.json"):
            full = os.path.join(root, path)
            if os.path.exists(full):
                with open(full, encoding="utf-8") as f:
                    quiz = json.load(f)
                self.assertEqual([], packlib.check_quiz(quiz), path)
        self.assertTrue(packlib.check_quiz({"count": {"objects": [{"clip": "macas"}]}}))


class YouTubeParsingTest(unittest.TestCase):
    def test_search(self):
        data = packlib.extract_initial_data(fixture("search_channels.html"))
        self.assertIsNotNone(data)
        channels = packlib.parse_search_channels(data)
        self.assertEqual(["UC_qs3c0ehDvZkbiEbOj6Drg", "UCN0mw6_bK3FsN1QeOOYhUFg", "UCsXRpvDatOujlCf4LiOxgsQ"],
                         [c["id"] for c in channels])
        alpha = channels[0]
        self.assertEqual("Alphablocks", alpha["title"])
        self.assertEqual("officialalphablocks", alpha["handle"])
        self.assertEqual("4.22M subscribers", alpha["subscribers"])
        self.assertTrue(alpha["verified"])
        self.assertIn("Learn to read", alpha["description"])
        self.assertFalse(channels[1]["verified"])
        self.assertTrue(channels[2]["artist"])
        self.assertEqual("12K subscribers", channels[2]["subscribers"])

    def test_no_initial_data(self):
        self.assertIsNone(packlib.extract_initial_data("<html></html>"))

    def test_rss(self):
        feed = packlib.parse_rss(fixture("feed.xml"))
        self.assertEqual("UCQkuKPaVlYK7QCIVTb0lV2Q", feed["channel_id"])
        self.assertEqual("Colourblocks", feed["title"])
        self.assertEqual(3, len(feed["entries"]))
        first = feed["entries"][0]
        self.assertEqual("aaaaaaaaaaa", first["video_id"])
        self.assertEqual(datetime.datetime(2026, 11, 20, 15, 0, tzinfo=UTC), first["published"])
        self.assertEqual(12345, first["views"])
        self.assertFalse(first["shorts"])
        self.assertTrue(feed["entries"][1]["shorts"])

    def test_channel_videos(self):
        page = packlib.parse_channel_videos(packlib.extract_initial_data(fixture("channel_videos.html")))
        self.assertEqual("UCPlwvN0w4qFSP1FllALB92w", page["channel_id"])
        self.assertEqual("Numberblocks", page["title"])
        videos = {v["id"]: v for v in page["videos"]}
        self.assertEqual(725, videos["vid00000001"]["duration"])
        self.assertEqual("3 days ago", videos["vid00000001"]["publishedText"])
        self.assertEqual("https://i.ytimg.com/vi/vid00000001/hqdefault.jpg", videos["vid00000001"]["thumb"])
        self.assertTrue(videos["vid00000002"]["live"])
        self.assertEqual(3723, videos["vid00000003"]["duration"])
        self.assertEqual("2 weeks ago", videos["vid00000003"]["publishedText"])

    def test_durations_and_ages(self):
        self.assertEqual(65, packlib.parse_duration("1:05"))
        self.assertIsNone(packlib.parse_duration(""))
        self.assertIsNone(packlib.parse_duration("LIVE"))
        self.assertEqual(3, packlib.parse_relative_age_days("3 days ago"))
        self.assertEqual(21, packlib.parse_relative_age_days("3 wk ago"))
        self.assertEqual(14, packlib.parse_relative_age_days("há 2 semanas"))
        self.assertEqual(365, packlib.parse_relative_age_days("Streamed 1 year ago"))
        self.assertEqual(60, packlib.parse_relative_age_days("há 2 meses"))
        self.assertIsNone(packlib.parse_relative_age_days("yesterday"))


class LanguageTest(unittest.TestCase):
    def test_flat_markers(self):
        markers = packlib.load_markers(os.path.join(FIXTURES, "language.json"))
        self.assertEqual("en-US", markers["negativeLocale"])
        score, pos, neg = packlib.score_text("My Favourite Colours song", markers)
        self.assertEqual(4, score)
        self.assertEqual(["favourite", "colours"], pos)
        score, pos, neg = packlib.score_text("Learn colors with the fire truck", markers)
        self.assertEqual(-4, score)
        self.assertEqual({"colors", "fire truck"}, set(neg))
        self.assertEqual((0, [], []), packlib.score_text("", markers))

    def test_variant_markers(self):
        markers = packlib.load_markers(os.path.join(FIXTURES, "language_variant.json"))
        self.assertEqual("pt", markers["lang"])
        self.assertEqual("pt-BR", markers["negativeLocale"])
        self.assertEqual(4, packlib.score_text("Estou a brincar no autocarro", markers)[0])
        self.assertEqual(2, packlib.score_text("Onde fica a casa de banho?", markers)[0])
        # ônibus -2, você -1 (weak), 'estou brincando' -2
        self.assertEqual(-5, packlib.score_text("Estou brincando no ônibus com você", markers)[0])

    def test_score_titles(self):
        markers = packlib.load_markers(os.path.join(FIXTURES, "language.json"))
        result = packlib.score_titles(["Colours!", "Colors and Mom", "Hello"], markers)
        self.assertEqual(2 - 4, result["score"])
        self.assertEqual(["Colors and Mom"], result["negative_titles"])

    def test_detect_language(self):
        self.assertEqual("en", packlib.detect_language("Learn the numbers song for kids"))
        self.assertEqual("pt", packlib.detect_language("Canções para crianças em português"))
        self.assertEqual("es", packlib.detect_language("Canciones de los niños"))
        self.assertIsNone(packlib.detect_language("Numberblocks"))
        self.assertEqual(0.5, packlib.other_language_share(["Learn the colours", "Aprender as cores", "1 2 3"], "en"))


class FlagsTest(unittest.TestCase):
    NOW = datetime.datetime(2026, 11, 26, tzinfo=UTC)

    def entries(self, titles, days_ago=1, shorts=False):
        return [{"title": t, "published": self.NOW - datetime.timedelta(days=days_ago + i), "shorts": shorts}
                for i, t in enumerate(titles)]

    def test_shorts(self):
        feed = packlib.parse_rss(fixture("feed.xml"))
        self.assertAlmostEqual(1 / 3, packlib.shorts_ratio(feed["entries"]))
        self.assertEqual(1.0, packlib.shorts_ratio([{"title": "fun #Shorts", "shorts": False}]))
        self.assertEqual(0.0, packlib.shorts_ratio([]))

    def test_inactive(self):
        self.assertIsNone(packlib.inactive_since(self.entries(["a"], days_ago=30), self.NOW))
        self.assertEqual(2024, packlib.inactive_since(
            [{"published": datetime.datetime(2024, 5, 12, tzinfo=UTC)}], self.NOW))
        self.assertIsNone(packlib.inactive_since([], self.NOW))

    def test_live(self):
        self.assertEqual(1.0, packlib.live_ratio(["🔴 24/7 Kids Songs Live Stream", "LIVE: lullabies 24/7"]))
        self.assertEqual(0.0, packlib.live_ratio(["The Wheels on the Bus"]))

    def test_slop(self):
        slop = [f"Wrong Heads Superheroes Finger Family Song {i} | Learn Colors for Kids" for i in range(10)]
        varied = ["The Wheels on the Bus", "Five Little Ducks", "Counting to Ten with the Numberblocks",
                  "Bath Song", "Hello Song for Kids", "Phonics: the letter A", "What Colour is the Sky?",
                  "Head Shoulders Knees and Toes"]
        self.assertGreaterEqual(packlib.slop_score(slop), 0.7)
        self.assertLess(packlib.slop_score(varied), 0.5)
        self.assertEqual(0.0, packlib.slop_score(["a", "b"]))
        # branding segments repeated in every title don't count
        branded = [t + " | Super Simple Songs" for t in varied]
        self.assertLess(packlib.slop_score(branded), 0.5)

    def test_flags_and_decision(self):
        markers = packlib.load_markers(os.path.join(FIXTURES, "language.json"))
        good = {"title": "Colourblocks", "entries": self.entries(
            ["Learn your colours", "My favourite colour", "Red song", "Blue and yellow", "Mixing colours",
             "Rainbow time", "The colour green", "Orange fun", "Purple day", "Black and white", "Colour quiz"])}
        flags = packlib.channel_flags(good, markers, "Colourblocks", verified=True, now=self.NOW)
        self.assertTrue(flags["official"])
        self.assertGreater(flags["language"]["score"], 0)
        self.assertEqual("enabled", packlib.decide(flags)[0])

        us = {"title": "Kids Colors", "entries": self.entries(["Learn colors", "My favorite color"] * 5)}
        self.assertEqual("excluded", packlib.decide(packlib.channel_flags(us, markers, now=self.NOW))[0])
        self.assertEqual("disabled", packlib.decide(packlib.channel_flags(us, markers, verified=True,
                                                                            now=self.NOW))[0])

        old = {"title": "Old Channel", "entries": self.entries(["a song", "b song"], days_ago=800)}
        flags = packlib.channel_flags(old, None, "Old Channel", now=self.NOW)
        self.assertTrue(flags["inactive"])
        self.assertEqual("disabled", packlib.decide(flags)[0])

        shorts = {"title": "S", "entries": self.entries([f"Clip {i} about cats" for i in range(5)], shorts=True)}
        verdict, reason = packlib.decide(packlib.channel_flags(shorts, None, now=self.NOW))
        self.assertEqual(("disabled", "mostly Shorts"), (verdict, reason))

        topic = {"title": "Jack Hartmann - Topic", "entries": []}
        flags = packlib.channel_flags(topic, None, now=self.NOW)
        self.assertTrue(flags["alias"])
        self.assertEqual("excluded", packlib.decide(flags)[0])


class NamesTest(unittest.TestCase):
    def test_normalise(self):
        self.assertEqual("jose", packlib.normalise_name("José"))
        self.assertEqual("ana_rita", packlib.normalise_name(" Ana  Rita "))
        self.assertEqual("joao", packlib.normalise_name("JOÃO"))
        self.assertEqual("iris", packlib.normalise_name("Íris"))
        self.assertEqual("ana_rita", packlib.normalise_name("Ana-Rita!"))
        self.assertEqual("", packlib.normalise_name("  "))

    def test_channel_name(self):
        self.assertEqual("xanatoctoc", packlib.normalize_channel_name("Xana Toc Toc - Topic"))
        self.assertEqual("disneymusicpt", packlib.normalize_channel_name("Disney Music PT VEVO"))
        self.assertEqual("vevo", packlib.normalize_channel_name("VEVO"))


if __name__ == "__main__":
    unittest.main()


class SplitNamesTest(unittest.TestCase):
    def test_parts_keep_whole_names_within_limits(self):
        import importlib.util, os
        spec = importlib.util.spec_from_file_location(
            "build_pack", os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "build_pack.py"))
        build_pack = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(build_pack)
        files = {}
        for n in range(199):
            for k in range(28):
                files[f"names/name{n:03d}/key{k}__nome.ogg"] = b"x" * 1000
        chunks = build_pack.split_names(files, 30 * 1024 * 1024)
        self.assertEqual(sum(len(c) for c in chunks), len(files))
        for chunk in chunks:
            self.assertLessEqual(len(chunk), build_pack.NAMES_MAX_ENTRIES)
            names = {p.split("/")[1] for p in chunk}
            for other in chunks:
                if other is not chunk:
                    self.assertFalse(names & {p.split("/")[1] for p in other})  # a name is never split
