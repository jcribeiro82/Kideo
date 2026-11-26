package com.liskovsoft.smartyoutubetv2.common.kids.voice;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class KidsNamePhrasesTest {
    @Test
    public void parsesThePhraseList() {
        List<KidsNamePhrases.Phrase> phrases = KidsNamePhrases.parse("# comment\nhello | Hello! | Hello, {nome}! I am {heroi}!\n"
                + "move_jump | Jump!\ncoach | Go! | | @voz=coach\n");
        assertEquals(3, phrases.size());
        assertNull(phrases.get(1).named);
        assertNull(phrases.get(2).named);
        assertEquals(1, KidsNamePhrases.named(phrases).size());
    }

    @Test
    public void spokenTextHasNoCommaNextToNames() {
        assertEquals("Muito bem Zé!", KidsNamePhrases.spoken("Muito bem, {nome}!", "Zé", "Herói"));
        assertEquals("Olá Rita! Eu sou o Herói!", KidsNamePhrases.spoken("Olá, {nome}! Eu sou o {heroi}!", "Rita", "Herói"));
        assertEquals("Zé vamos!", KidsNamePhrases.spoken("{nome}, vamos!", "Zé", "x"));
    }

    @Test
    public void normalisesNamesForTheLibrary() {
        assertEquals("jose", KidsNamePhrases.normalise("José"));
        assertEquals("ana_rita", KidsNamePhrases.normalise(" Ana  Rita "));
        assertEquals("joao", KidsNamePhrases.normalise("JOÃO"));
    }
}
