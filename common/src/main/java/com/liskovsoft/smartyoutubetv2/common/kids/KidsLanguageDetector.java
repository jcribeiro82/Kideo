package com.liskovsoft.smartyoutubetv2.common.kids;

import androidx.annotation.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Best-effort text heuristics (no network, no ML).<br/>
 * Used only for suggestions to the parent and for blocking obvious wrong languages, never to approve content on its own.
 */
public final class KidsLanguageDetector {
    private static final Pattern WORD = Pattern.compile("[\\p{L}]+");
    // Continuous aspect: PT "estou a brincar" vs BR "estou brincando"
    private static final Pattern PT_PT_GERUND = Pattern.compile(
            "\\b(estou|est[aá]s?|estamos|est[aã]o|estava|estavam|ando|anda|andamos|fica|ficou)\\s+a\\s+\\p{L}+(ar|er|ir|or)\\b");
    private static final Pattern PT_BR_GERUND = Pattern.compile(
            "\\b(estou|est[aá]s?|estamos|est[aã]o|estava|estavam|vou|vamos|fica|ficou|t[aô])\\s+\\p{L}+ndo\\b");
    private static final Map<String, Integer> PT_PT_WORDS = new HashMap<>();
    private static final Map<String, Integer> PT_BR_WORDS = new HashMap<>();
    private static final Map<String, Set<String>> STOP_WORDS = new HashMap<>();

    /**
     * Country pack markers (language.json): positive = the wanted variant, negative = the variant to tell apart
     */
    public static synchronized void addMarkers(java.util.Collection<String> positive, java.util.Collection<String> negative) {
        for (String word : positive) {
            PT_PT_WORDS.put(word, 2);
        }
        for (String word : negative) {
            PT_BR_WORDS.put(word, 2);
        }
    }

    static {
        // European Portuguese markers
        for (String word : new String[] {"autocarro", "comboio", "ecrã", "telemóvel", "telemóveis", "equipa", "gelado", "gelados",
                "miúdos", "miúda", "miúdas", "miúdo", "fixe", "rapariga", "raparigas", "sumo", "frigorífico", "rebuçado", "rebuçados",
                "pastilha", "apelido", "carrinha", "casa de banho", "pequeno-almoço", "bué", "giro", "gira", "facto", "receção",
                "registo", "contacto", "contactos", "antónio", "bebé", "bebés", "génio", "económico", "cómico", "ténis", "fátima",
                "canalizador", "talho", "comboios", "pequenote", "malta", "porreiro", "chávena", "betão", "camião", "camiões"}) {
            PT_PT_WORDS.put(word, 2);
        }

        // Brazilian Portuguese markers
        for (String word : new String[] {"ônibus", "trem", "tela", "celular", "celulares", "time", "sorvete", "sorvetes", "banheiro",
                "legal", "galera", "moleque", "garota", "garotas", "garoto", "suco", "geladeira", "bala", "balas", "chiclete",
                "sobrenome", "fato", "recepção", "registro", "contato", "contatos", "antônio", "bebê", "bebês", "gênio", "econômico",
                "cômico", "tênis", "pra", "pro", "né", "tá", "cê", "vocês", "você", "café da manhã", "caminhão", "caminhões",
                "encanador", "açougue", "xícara", "concreto", "nenê", "neném", "brincadeirinha", "turminha", "mamãe", "papai"}) {
            PT_BR_WORDS.put(word, 2);
        }
        // 'a gente' is used in PT too
        PT_BR_WORDS.put("a gente", 1);
        // 'você' is rare in PT but exists
        PT_BR_WORDS.put("você", 1);

        STOP_WORDS.put("pt", set("não", "uma", "um", "para", "com", "do", "da", "dos", "das", "os", "as", "ao", "aos", "mais",
                "como", "é", "está", "isso", "isto", "muito", "também", "são", "coisa", "meu", "minha", "novo", "nova", "vamos",
                "aprender", "brincar", "cores", "números", "canção", "canções", "música", "músicas", "desenhos", "animados",
                "história", "histórias", "crianças", "infantil", "episódio", "episódios", "português"));
        STOP_WORDS.put("es", set("el", "los", "las", "del", "por", "una", "muy", "pero", "y", "es", "está", "para", "canción",
                "canciones", "niños", "cuentos", "aprende", "colores", "números", "dibujos", "español", "con", "en", "su", "más"));
        STOP_WORDS.put("en", set("the", "and", "is", "of", "to", "with", "for", "you", "this", "how", "kids", "song", "songs",
                "learn", "colors", "numbers", "story", "stories", "nursery", "rhymes", "cartoon", "english", "episode", "my", "new"));
        STOP_WORDS.put("fr", set("le", "les", "des", "est", "et", "pour", "une", "avec", "dans", "chanson", "chansons", "enfants",
                "dessin", "animé", "français", "apprendre", "couleurs", "histoire", "du", "au"));
        STOP_WORDS.put("de", set("der", "die", "und", "das", "ist", "mit", "für", "nicht", "kinder", "lied", "lieder", "deutsch",
                "lernen", "farben", "geschichte", "ein", "eine", "zum"));
        STOP_WORDS.put("it", set("il", "gli", "della", "che", "per", "sono", "bambini", "canzone", "canzoni", "italiano",
                "impara", "colori", "storia", "cartoni", "animati", "di", "un"));
    }

    private KidsLanguageDetector() {
    }

    /**
     * @return positive = European Portuguese, negative = Brazilian Portuguese, 0 = unknown
     */
    public static int ptVariantScore(@Nullable String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }

        String lower = text.toLowerCase(Locale.ROOT);
        int score = 0;

        for (String word : words(lower)) {
            Integer pt = PT_PT_WORDS.get(word);
            Integer br = PT_BR_WORDS.get(word);
            if (pt != null) {
                score += pt;
            }
            if (br != null) {
                score -= br;
            }
        }

        // Multi-word markers
        for (Map.Entry<String, Integer> entry : PT_PT_WORDS.entrySet()) {
            if (entry.getKey().contains(" ") && lower.contains(entry.getKey())) {
                score += entry.getValue();
            }
        }
        for (Map.Entry<String, Integer> entry : PT_BR_WORDS.entrySet()) {
            if (entry.getKey().contains(" ") && lower.contains(entry.getKey())) {
                score -= entry.getValue();
            }
        }

        score += 2 * count(PT_PT_GERUND, lower);
        score -= 2 * count(PT_BR_GERUND, lower);

        return score;
    }

    /**
     * Rough language guess based on function words.
     * @return "pt", "es", "en", "fr", "de", "it" or null when unsure
     */
    @Nullable
    public static String detectLanguage(@Nullable String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }

        String lower = text.toLowerCase(Locale.ROOT);
        Iterable<String> words = words(lower);
        Map<String, Integer> hits = new HashMap<>();

        for (String word : words) {
            for (Map.Entry<String, Set<String>> entry : STOP_WORDS.entrySet()) {
                if (entry.getValue().contains(word)) {
                    Integer old = hits.get(entry.getKey());
                    hits.put(entry.getKey(), old != null ? old + 1 : 1);
                }
            }
        }

        // Strong orthographic hints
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

    private static Iterable<String> words(String text) {
        Set<String> result = new HashSet<>();
        Matcher matcher = WORD.matcher(text);
        while (matcher.find()) {
            result.add(matcher.group());
        }
        // keep hyphenated words like 'pequeno-almoço'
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

    private static Set<String> set(String... words) {
        Set<String> result = new HashSet<>();
        for (String word : words) {
            result.add(word);
        }
        return result;
    }
}
