package com.liskovsoft.smartyoutubetv2.common.kids;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Best-effort text heuristics (no network, no ML).<br/>
 * Used only for suggestions to the parent and for blocking obvious wrong languages, never to approve content on its own.<br/>
 * Language-neutral: the words come from data (res/raw/kids_language.json, the active country pack's language.json):
 * function words per language, the markers of the pack's variant against a close one (pt-PT vs pt-BR, en-GB vs
 * en-US...) and the row title keywords of the section icons.
 */
public final class KidsLanguageDetector {
    private static final Pattern WORD = Pattern.compile("[\\p{L}]+");
    private static final Map<String, Set<String>> STOP_WORDS = new HashMap<>();
    private static final Map<String, Integer> POSITIVE = new HashMap<>();
    private static final Map<String, Integer> NEGATIVE = new HashMap<>();
    private static final List<Pattern> POSITIVE_PATTERNS = new ArrayList<>();
    private static final List<Pattern> NEGATIVE_PATTERNS = new ArrayList<>();
    private static final Map<String, List<String>> SECTIONS = new LinkedHashMap<>();
    // JSON objects have no order: the more specific types first
    private static final String[] SECTION_ORDER = {"nowords", "concerts", "songs", "cartoons", "stories", "theatre", "nature",
            "learn", "move", "favorites"};
    private static String sLocale = "";
    private static String sOther = "";

    private KidsLanguageDetector() {
    }

    /**
     * Loads the built-in data, then the pack's language.json (its "variant" replaces the built-in one, its
     * "sections"/"stopWords" are added)
     */
    public static synchronized void load(String builtinJson, @Nullable String packJson) {
        load(builtinJson, packJson, null);
    }

    /**
     * @param packLocale the country pack's locale (its variant when language.json doesn't say)
     */
    public static synchronized void load(String builtinJson, @Nullable String packJson, @Nullable String packLocale) {
        STOP_WORDS.clear();
        SECTIONS.clear();
        apply(builtinJson, true);
        if (packLocale != null) {
            sLocale = packLocale;
            sOther = "";
            POSITIVE.clear();
            NEGATIVE.clear();
            POSITIVE_PATTERNS.clear();
            NEGATIVE_PATTERNS.clear();
        }
        if (packJson != null) {
            apply(packJson, false);
        }
    }

    private static void apply(String json, boolean builtin) {
        try {
            JSONObject root = new JSONObject(json);
            JSONObject stops = root.optJSONObject("stopWords");
            for (Iterator<String> keys = stops != null ? stops.keys() : null; keys != null && keys.hasNext(); ) {
                String lang = keys.next();
                Set<String> set = STOP_WORDS.get(lang);
                if (set == null) {
                    set = new HashSet<>();
                    STOP_WORDS.put(lang, set);
                }
                set.addAll(list(stops.optJSONArray(lang)));
            }
            // A pack's language.json may be flat ({"positive": [...], "negative": [...]}) or have "variant"
            JSONObject variant = root.optJSONObject("variant");
            if (variant == null && (root.has("positive") || root.has("negative"))) {
                variant = root;
            }
            if (variant != null) {
                POSITIVE.clear();
                NEGATIVE.clear();
                POSITIVE_PATTERNS.clear();
                NEGATIVE_PATTERNS.clear();
                sLocale = variant.optString("locale", builtin ? "" : sLocale);
                sOther = variant.optString("other", builtin ? "" : sOther);
                for (String word : list(variant.optJSONArray("positive"))) {
                    POSITIVE.put(word, 2);
                }
                for (String word : list(variant.optJSONArray("negative"))) {
                    NEGATIVE.put(word, 2);
                }
                for (String word : list(variant.optJSONArray("negativeWeak"))) {
                    NEGATIVE.put(word, 1);
                }
                for (String word : list(variant.optJSONArray("positiveWeak"))) {
                    POSITIVE.put(word, 1);
                }
                for (String regex : patterns(variant.optJSONArray("positivePatterns"))) {
                    POSITIVE_PATTERNS.add(Pattern.compile(regex));
                }
                for (String regex : patterns(variant.optJSONArray("negativePatterns"))) {
                    NEGATIVE_PATTERNS.add(Pattern.compile(regex));
                }
            }
            JSONObject sections = root.optJSONObject("sections");
            for (Iterator<String> keys = sections != null ? sections.keys() : null; keys != null && keys.hasNext(); ) {
                String type = keys.next();
                List<String> words = SECTIONS.get(type);
                if (words == null) {
                    words = new ArrayList<>();
                    SECTIONS.put(type, words);
                }
                words.addAll(list(sections.optJSONArray(type)));
            }
        } catch (Exception e) {
            // a broken pack file: keep what was loaded
        }
    }

    private static List<String> patterns(@Nullable JSONArray array) {
        List<String> result = new ArrayList<>();
        for (int i = 0; array != null && i < array.length(); i++) {
            String regex = array.optString(i, "");
            if (!regex.isEmpty()) {
                result.add(regex);
            }
        }
        return result;
    }

    private static List<String> list(@Nullable JSONArray array) {
        List<String> result = new ArrayList<>();
        for (int i = 0; array != null && i < array.length(); i++) {
            String word = array.optString(i, "").trim().toLowerCase(Locale.ROOT);
            if (!word.isEmpty()) {
                result.add(word);
            }
        }
        return result;
    }

    /**
     * The pack's language variant, e.g. "pt-PT" (empty when unknown)
     */
    public static synchronized String getVariantLocale() {
        return sLocale;
    }

    /**
     * The close variant it is told apart from, e.g. "pt-BR"
     */
    public static synchronized String getOtherLocale() {
        return sOther;
    }

    /**
     * @deprecated use {@link #variantScore(String)}
     */
    @Deprecated
    public static int ptVariantScore(@Nullable String text) {
        return variantScore(text);
    }

    /**
     * @return positive = the pack's variant (e.g. pt-PT), negative = the close one (e.g. pt-BR), 0 = unknown
     */
    public static synchronized int variantScore(@Nullable String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }

        String lower = text.toLowerCase(Locale.ROOT);
        int score = 0;

        for (String word : words(lower)) {
            Integer positive = POSITIVE.get(word);
            Integer negative = NEGATIVE.get(word);
            if (positive != null) {
                score += positive;
            }
            if (negative != null) {
                score -= negative;
            }
        }

        // Multi-word markers
        for (Map.Entry<String, Integer> entry : POSITIVE.entrySet()) {
            if (entry.getKey().contains(" ") && lower.contains(entry.getKey())) {
                score += entry.getValue();
            }
        }
        for (Map.Entry<String, Integer> entry : NEGATIVE.entrySet()) {
            if (entry.getKey().contains(" ") && lower.contains(entry.getKey())) {
                score -= entry.getValue();
            }
        }

        for (Pattern pattern : POSITIVE_PATTERNS) {
            score += 2 * count(pattern, lower);
        }
        for (Pattern pattern : NEGATIVE_PATTERNS) {
            score -= 2 * count(pattern, lower);
        }

        return score;
    }

    /**
     * Rough language guess based on function words.
     * @return a language code of the data ("pt", "es", "en"...) or null when unsure
     */
    @Nullable
    public static synchronized String detectLanguage(@Nullable String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }

        String lower = text.toLowerCase(Locale.ROOT);
        Iterable<String> words = words(lower);
        Map<String, Integer> hits = new HashMap<>();

        for (String word : words) {
            for (Map.Entry<String, Set<String>> entry : STOP_WORDS.entrySet()) {
                if (entry.getValue().contains(word)) {
                    add(hits, entry.getKey(), 1);
                }
            }
        }

        // Strong orthographic hints (ã õ / ñ ¿ ¡ / ß ü)
        if (lower.contains("ção") || lower.contains("ções") || lower.contains("ã") || lower.contains("õ")) {
            add(hits, "pt", 2);
        }
        if (lower.contains("ñ") || lower.contains("¿") || lower.contains("¡") || lower.contains("ción")) {
            add(hits, "es", 2);
        }
        if (lower.contains("ß") || lower.contains("ü")) {
            add(hits, "de", 1);
        }

        String best = null;
        int bestCount = 0;
        int secondCount = 0;

        for (Map.Entry<String, Integer> entry : hits.entrySet()) {
            int value = entry.getValue();
            if (value > bestCount) {
                secondCount = bestCount;
                bestCount = value;
                best = entry.getKey();
            } else if (value > secondCount) {
                secondCount = value;
            }
        }

        // Need some evidence and a margin
        return bestCount >= 2 && bestCount > secondCount ? best : null;
    }

    /**
     * Section type of a row title from the keywords ("songs", "cartoons"... see kids_language.json), or null
     */
    @Nullable
    public static synchronized String sectionType(@Nullable String title) {
        if (title == null) {
            return null;
        }
        String lower = title.toLowerCase(Locale.ROOT);
        List<String> order = new ArrayList<>(java.util.Arrays.asList(SECTION_ORDER));
        for (String type : SECTIONS.keySet()) {
            if (!order.contains(type)) {
                order.add(type);
            }
        }
        for (String type : order) {
            List<String> words = SECTIONS.get(type);
            for (int i = 0; words != null && i < words.size(); i++) {
                if (lower.contains(words.get(i))) {
                    return type;
                }
            }
        }
        return null;
    }

    private static Iterable<String> words(String text) {
        Set<String> result = new HashSet<>();
        Matcher matcher = WORD.matcher(text);
        while (matcher.find()) {
            result.add(matcher.group());
        }
        // keep hyphenated words (e.g. compound nouns)
        for (String token : text.split("[\\s,.!?;:()\\[\\]\"|/]+")) {
            if (token.contains("-")) {
                result.add(token);
            }
        }
        return result;
    }

    private static int count(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        int count = 0;
        while (matcher.find()) {
            count++;
        }
        return count;
    }

    private static void add(Map<String, Integer> hits, String lang, int value) {
        Integer old = hits.get(lang);
        hits.put(lang, old != null ? old + value : value);
    }
}
