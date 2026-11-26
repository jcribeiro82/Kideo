package com.liskovsoft.smartyoutubetv2.common.kids;

import org.junit.After;
import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * The language data: built-in (pt-PT vs pt-BR) and a pack switching it (en-GB vs en-US)
 */
public class KidsLanguageDataTest {
    static String builtin() throws Exception {
        File file = new File("src/main/res/raw/kids_language.json");
        if (!file.isFile()) {
            file = new File("common/src/main/res/raw/kids_language.json");
        }
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    @After
    public void reset() throws Exception {
        KidsLanguageDetector.load(builtin(), null);
    }

    @Test
    public void builtinTellsPtPtFromPtBr() throws Exception {
        KidsLanguageDetector.load(builtin(), null);
        assertEquals("pt-PT", KidsLanguageDetector.getVariantLocale());
        assertTrue(KidsLanguageDetector.variantScore("Vamos apanhar o autocarro e o comboio") > 0);
        assertTrue(KidsLanguageDetector.variantScore("Vamos pegar o ônibus com a mamãe") < 0);
        assertTrue(KidsLanguageDetector.variantScore("Estou a brincar com o meu cão") > 0);
        assertTrue(KidsLanguageDetector.variantScore("Estou brincando com meu cachorro") < 0);
        assertEquals("pt", KidsLanguageDetector.detectLanguage("Canções para crianças com muito amor"));
        assertEquals("en", KidsLanguageDetector.detectLanguage("Learn colors with the nursery rhymes song for kids"));
    }

    @Test
    public void packSwitchesTheVariantAndAddsSections() throws Exception {
        String pack = "{\"variant\":{\"locale\":\"en-GB\",\"other\":\"en-US\",\"positive\":[\"colour\",\"mum\",\"favourite\"],"
                + "\"negative\":[\"color\",\"mom\",\"favorite\"]},\"sections\":{\"learn\":[\"phonics\"]}}";
        KidsLanguageDetector.load(builtin(), pack);
        assertEquals("en-GB", KidsLanguageDetector.getVariantLocale());
        assertEquals("en-US", KidsLanguageDetector.getOtherLocale());
        assertTrue(KidsLanguageDetector.variantScore("My favourite colour song with Mum") > 0);
        assertTrue(KidsLanguageDetector.variantScore("Learn the color song with Mom") < 0);
        assertEquals(0, KidsLanguageDetector.variantScore("autocarro")); // the pt markers are replaced
        assertEquals("learn", KidsLanguageDetector.sectionType("Phonics & ABC"));
        // the flat language.json form ({"positive": [...], "negative": [...]}) works too
        KidsLanguageDetector.load(builtin(), "{\"positive\":[\"nappy\"],\"negative\":[\"diaper\"]}", "en-GB");
        assertTrue(KidsLanguageDetector.variantScore("nappy time") > 0);
        assertEquals("en-GB", KidsLanguageDetector.getVariantLocale());
        assertEquals(0, KidsLanguageDetector.variantScore("autocarro"));
    }

    @Test
    public void sectionKeywords() throws Exception {
        KidsLanguageDetector.load(builtin(), null);
        assertEquals("songs", KidsLanguageDetector.sectionType("Canções e música"));
        assertEquals("nowords", KidsLanguageDetector.sectionType("Sem diálogos"));
        assertEquals("songs", KidsLanguageDetector.sectionType("Learn English: songs"));
        assertNull(KidsLanguageDetector.sectionType("Xyz"));
    }
}
