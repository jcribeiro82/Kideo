package com.liskovsoft.smartyoutubetv2.common.kids.voice;

import android.content.Context;

import com.liskovsoft.sharedutils.helpers.FileHelpers;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.smartyoutubetv2.common.kids.packs.PackManager;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * The hero's sentences as text (shown on screen and read by the Android voice fallback), from the same phrase list
 * as the voice clips: the active country pack's phrases.txt, else assets/kids/phrases.txt (tools/voice/phrases.txt).
 * Templates use {name}/{hero} (see KidsManager.withName).
 */
public final class KidsPhraseBook {
    private static Map<String, KidsNamePhrases.Phrase> sPhrases;
    private static String sSource;

    private KidsPhraseBook() {
    }

    /**
     * The text of a phrase key: the variant with the names when there is one, else the generic one; "" if unknown
     */
    public static synchronized String template(Context context, String key) {
        ensureLoaded(context);
        KidsNamePhrases.Phrase phrase = sPhrases.get(key);
        if (phrase == null) {
            return "";
        }
        String text = phrase.named != null ? phrase.named : phrase.generic;
        return text.replace(KidsNamePhrases.NAME, "{name}").replace(KidsNamePhrases.HERO, "{hero}");
    }

    public static synchronized boolean has(Context context, String key) {
        ensureLoaded(context);
        return sPhrases.containsKey(key);
    }

    private static void ensureLoaded(Context context) {
        PackManager.Pack country = PackManager.country(context);
        String source = country != null && country.manifest.phrases != null ? country.manifest.id : "builtin";
        if (sPhrases != null && source.equals(sSource)) {
            return;
        }
        sSource = source;
        sPhrases = new HashMap<>();
        String text = country != null && country.manifest.phrases != null ? country.readText(country.manifest.phrases) : null;
        if (text == null) {
            InputStream is = null;
            try {
                is = context.getAssets().open("kids/phrases.txt");
                text = Helpers.toString(is);
            } catch (Exception e) {
                text = "";
            } finally {
                FileHelpers.closeStream(is);
            }
        }
        for (KidsNamePhrases.Phrase phrase : KidsNamePhrases.parse(text)) {
            sPhrases.put(phrase.key, phrase);
        }
    }
}
