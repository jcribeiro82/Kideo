package com.liskovsoft.smartyoutubetv2.common.kids.voice;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The phrase list format of tools/voice/phrases.txt and of the country packs
 * ("key | generic phrase | phrase with {nome}/{heroi} | @voz=preset"), the spoken text of a named phrase
 * (same rules as gen_voice.py) and the names library folder names. Plain Java, unit tested.
 */
public final class KidsNamePhrases {
    public static final String NAME = "{nome}";
    public static final String HERO = "{heroi}";

    public static final class Phrase {
        public final String key;
        public final String generic;
        public final String named; // null = no named variant

        Phrase(String key, String generic, String named) {
            this.key = key;
            this.generic = generic;
            this.named = named;
        }
    }

    private KidsNamePhrases() {
    }

    public static List<Phrase> parse(String text) {
        List<Phrase> result = new ArrayList<>();
        for (String raw : text.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            String[] parts = line.split("\\|");
            if (parts.length < 2) {
                continue;
            }
            String named = null;
            for (int i = 2; i < parts.length; i++) {
                String extra = parts[i].trim();
                if (!extra.isEmpty() && !extra.startsWith("@") && named == null) {
                    named = extra;
                }
            }
            result.add(new Phrase(parts[0].trim(), parts[1].trim(), named));
        }
        return result;
    }

    /**
     * Only the phrases with a name inside (the ones the device has to make)
     */
    public static List<Phrase> named(List<Phrase> phrases) {
        List<Phrase> result = new ArrayList<>();
        for (Phrase phrase : phrases) {
            if (phrase.named != null && (phrase.named.contains(NAME) || phrase.named.contains(HERO))) {
                result.add(phrase);
            }
        }
        return result;
    }

    /**
     * Text for the voice: spoken spellings, no comma next to a name (a comma makes the voice pause too long)
     */
    public static String spoken(String named, String nameSay, String heroSay) {
        String text = named.replaceAll("\\s*,\\s*(\\{nome\\}|\\{heroi\\})", " $1");
        text = text.replaceAll("(\\{nome\\}|\\{heroi\\})\\s*,", "$1");
        return text.replace(NAME, nameSay).replace(HERO, heroSay).replaceAll("\\s+", " ").trim();
    }

    /**
     * Names library folder: lower case, no accents, letters/digits only ("José" -> "jose", "Ana Rita" -> "ana_rita")
     */
    public static String normalise(String name) {
        String plain = Normalizer.normalize(name.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return plain.replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
    }
}
