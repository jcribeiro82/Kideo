package com.liskovsoft.smartyoutubetv2.common.kids.packs;

import org.junit.Test;

import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Pack manifest parsing and the import rules (docs/PACKS.md)
 */
public class PackManifestTest {
    private static final String HERO = "{\"format\":1,\"type\":\"hero\",\"id\":\"org.example.hero.rocket\",\"version\":2,"
            + "\"name\":\"Rocket\",\"author\":\"Jane\",\"licence\":\"CC-BY-4.0\",\"credits\":\"Art: Jane\","
            + "\"displayName\":\"Foguete\",\"palette\":{\"primary\":\"#1565C0\",\"secondary\":\"#D32F2F\"},"
            + "\"art\":{\"mark\":\"art/mark.png\",\"hero\":\"art/hero.webp\",\"glove\":\"art/glove.png\","
            + "\"loader\":{\"frames\":[\"art/l0.webp\"]}},\"voice\":{\"pt-PT\":\"voice/pt-PT/\"}}";
    private static final String COUNTRY = "{\"format\":1,\"type\":\"country\",\"id\":\"org.smarttube.kids.country.pt-pt\","
            + "\"version\":1,\"name\":\"Portugal\",\"author\":\"SmartTube Kids\",\"licence\":\"MIT\",\"locale\":\"pt-PT\","
            + "\"displayName\":\"Português (Portugal)\",\"content\":{\"hl\":\"pt-PT\",\"gl\":\"PT\"},\"strings\":\"strings.json\","
            + "\"quiz\":\"quiz.json\",\"allowlist\":\"allowlist.txt\",\"language\":\"language.json\","
            + "\"voice\":{\"phrases\":\"phrases.txt\",\"clips\":\"voice/\",\"generator\":{\"engine\":\"edge-tts\","
            + "\"voice\":\"pt-PT-DuarteNeural\",\"effect\":\"child\"}}}";

    @Test
    public void parsesAHeroPack() {
        PackManifest m = PackManifest.parse(HERO);
        assertEquals(PackManifest.TYPE_HERO, m.type);
        assertEquals("Foguete", m.displayName);
        assertEquals("Foguete", m.spokenName);
        assertEquals(0xFF1565C0, (int) m.palette.get("primary"));
        assertEquals("art/hero.webp", m.art.get("hero"));
        assertNull(m.art.get("loader")); // objects are not plain images (frames: later)
        assertEquals("voice/pt-PT/", m.voice.get("pt-PT"));
        assertTrue(m.referencedFiles().contains("art/glove.png"));
    }

    @Test
    public void parsesACountryPack() {
        PackManifest m = PackManifest.parse(COUNTRY);
        assertEquals("pt-PT", m.locale);
        assertEquals("pt-PT", m.hl);
        assertEquals("PT", m.gl);
        assertEquals("allowlist.txt", m.allowlist);
        assertEquals("voice/", m.voice.get("pt-PT"));
        assertEquals("child", m.generator.get("effect"));
    }

    @Test
    public void rejectsBadManifests() {
        expectInvalid(HERO.replace("\"format\":1", "\"format\":2"), "format");
        expectInvalid(HERO.replace("org.example.hero.rocket", "Bad Id!"), "id");
        expectInvalid(HERO.replace("\"licence\":\"CC-BY-4.0\",", ""), "licence");
        expectInvalid(HERO.replace("\"glove\":\"art/glove.png\",", ""), "glove");
        expectInvalid(HERO.replace("art/mark.png", "../../etc/x.png"), "path");
        expectInvalid(HERO.replace("#1565C0", "blue"), "palette");
        expectInvalid(COUNTRY.replace("\"locale\":\"pt-PT\"", "\"locale\":\"portugues\""), "locale");
        expectInvalid("not json", "JSON");
    }

    @Test
    public void zipEntryRules() {
        assertNull(PackManifest.checkEntry("art/hero.webp", 100_000));
        assertNull(PackManifest.checkEntry("LICENSE.txt", 1_000));
        assertNull(PackManifest.checkEntry("voice/pt-PT/hello.ogg", 30_000));
        assertNotNull(PackManifest.checkEntry("../evil.txt", 10));
        assertNotNull(PackManifest.checkEntry("/abs.json", 10));
        assertNotNull(PackManifest.checkEntry("code.dex", 10));
        assertNotNull(PackManifest.checkEntry("inner.zip", 10));
        assertNotNull(PackManifest.checkEntry("page.html", 10));
        assertNotNull(PackManifest.checkEntry("voice/huge.ogg", 2 * 1024 * 1024));
        assertNotNull(PackManifest.checkEntry("strings.json", 600 * 1024));
        assertNull(PackManifest.checkImageSize("hero", 512, 512));
        assertNotNull(PackManifest.checkImageSize("hero", 600, 600));
        assertNull(PackManifest.checkImageSize("background", 1280, 800));
        assertNotNull(PackManifest.checkImageSize("background", 1920, 1080));
    }

    @Test
    public void stringsAndQuizWords() {
        Map<String, String> strings = PackManifest.parseStrings(
                "{\"kids_greet_morning\":\"Good morning, {name}!\",\"app_name\":\"x\",\"kids_bad\":\"{evil}\"}");
        assertEquals(1, strings.size());
        assertEquals("Good morning, {name}!", strings.get("kids_greet_morning"));
        List<String[]> words = PackManifest.parseFirstLetterWords(
                "{\"firstLetter\":[{\"letter\":\"a\",\"word\":\"Abelha\"},{\"letter\":\"BB\",\"word\":\"x\"}]}");
        assertEquals(1, words.size());
        assertEquals("A", words.get(0)[0]);
    }

    private static void expectInvalid(String json, String hint) {
        try {
            PackManifest.parse(json);
            fail("expected invalid: " + hint);
        } catch (IllegalArgumentException e) {
            // ok
        }
    }
}
