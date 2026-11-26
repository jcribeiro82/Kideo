package com.liskovsoft.smartyoutubetv2.common.kids.quiz;

import com.liskovsoft.smartyoutubetv2.common.kids.KidsData;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * One learning question with 3 answers. Generated offline from word lists and simple shapes (pt-PT).
 */
public final class KidsQuestion {
    public static final int VISUAL_NONE = 0;
    public static final int VISUAL_TEXT = 1; // emoji / big text
    public static final int VISUAL_HAND = 2;
    public static final int VISUAL_DOMINO_HALF = 3;
    public static final int VISUAL_DOMINO_TILE = 4;
    public static final int VISUAL_OBJECTS = 5; // visualA = count, visualB = KidsShapeView type
    public static final int OPTION_TEXT = 0;
    public static final int OPTION_COLOR = 1;
    public static final int OPTION_HAND = 2;
    public static final int OPTION_DOMINO = 3;
    public static final int OPTION_OBJECTS = 4; // optionValues = count, optionObject = KidsShapeView type
    public static final int OPTION_SHAPE = 5; // optionValues = KidsShapeView shape type
    public static final int OPTION_ANIMAL = 6; // optionValues = KidsAnimalView animal
    public static final int OPTION_SILHOUETTE = 7; // optionValues = KidsShapeView object type, drawn as a black shadow
    public static final int OPTION_SIZED = 8; // optionObject = KidsShapeView type, optionValues = size in percent
    public int optionObject;

    public String prompt;
    public String speech;
    /**
     * Voice clip key (whole phrase), see tools/voice/phrases.txt
     */
    public String clip;
    public int visual = VISUAL_NONE;
    public String visualText;
    public int visualA;
    public int visualB;
    public int optionType = OPTION_TEXT;
    public final String[] optionTexts = new String[3];
    public final int[] optionValues = new int[3];
    public int correct;
    /**
     * After a correct counting answer: show this many fingers (1-10) to link numbers and fingers, -1 = none
     */
    public int reinforceFingers = -1;

    // Emoji available on Android 5 (Unicode 6)
    private static final String[][] OBJECTS = {
            {"🍎", "maçãs", "Quantas", "macas"}, {"⭐", "estrelas", "Quantas", "estrelas"}, {"🎈", "balões", "Quantos", "baloes"},
            {"🐟", "peixes", "Quantos", "peixes"}, {"🌼", "flores", "Quantas", "flores"}, {"🚗", "carros", "Quantos", "carros"}};

    /**
     * 'no círculo' -> 'no_circulo' (voice clip keys)
     */
    static String slug(String text) {
        return java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(java.util.Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_");
    }
    private static final String[][] WORDS = {
            {"🐝", "Abelha"}, {"⚽", "Bola"}, {"🏠", "Casa"}, {"🎲", "Dado"},
            {"🐘", "Elefante"}, {"🐱", "Gato"}, {"🌙", "Lua"}, {"🍎", "Maçã"},
            {"🐟", "Peixe"}, {"🐭", "Rato"}, {"🐸", "Sapo"}, {"🐮", "Vaca"},
            {"🐻", "Urso"}, {"🚗", "Carro"}, {"🚢", "Navio"}, {"🍌", "Banana"}};
    private static final String[][] COLOURS = {
            {"vermelho", "#E53935"}, {"azul", "#1E88E5"}, {"amarelo", "#FDD835"}, {"verde", "#43A047"},
            {"laranja", "#FB8C00"}, {"roxo", "#8E24AA"}, {"preto", "#212121"}, {"branco", "#FFFFFF"}};
    private static final String[][] SHAPES = {
            {"●", "no círculo"}, {"■", "no quadrado"}, {"▲", "no triângulo"}, {"★", "na estrela"}};
    private static final String EASY_LETTERS = "AEIOUBCD";
    private static final String ALL_LETTERS = "ABCDEFGHIJLMNOPQRSTUVXZ";

    private KidsQuestion() {
    }

    /**
     * Random question from the enabled categories (falls back to counting)
     */
    public static KidsQuestion create(KidsData data, Random random) {
        List<String> categories = new ArrayList<>();
        for (String category : KidsData.QUIZ_CATEGORIES) {
            if (data.isQuizCategoryEnabled(category)) {
                categories.add(category);
            }
        }
        if (categories.isEmpty()) {
            categories.add(KidsData.QUIZ_COUNT);
        }

        int max = Math.max(3, data.getQuizEffectiveMax()); // adaptive difficulty (parents can turn it off)
        // 'Reverse' questions (number -> pick the picture) only when enabled or at the highest difficulty
        boolean reverse = data.isQuizReverseEnabled() || max >= 20;
        String category = categories.get(random.nextInt(categories.size()));

        switch (category) {
            case KidsData.QUIZ_FINGERS:
                return reverse && random.nextBoolean() ? fingersReverse(max, random) : fingers(max, random);
            case KidsData.QUIZ_DOMINO:
                return reverse && random.nextBoolean() ? dominoReverse(random) : domino(max, random);
            case KidsData.QUIZ_NUMBERS:
                return numbers(max, random);
            case KidsData.QUIZ_MORE:
                return more(max, random);
            case KidsData.QUIZ_LETTERS:
                return random.nextBoolean() ? letters(max, random) : firstLetter(random);
            case KidsData.QUIZ_COLOURS:
                return colours(random);
            case KidsData.QUIZ_SHAPES:
                return shapes(random);
            case KidsData.QUIZ_ANIMALS:
                return animals(random);
            case KidsData.QUIZ_SHADOWS:
                return shadows(random);
            case KidsData.QUIZ_SIZES:
                return sizes(random);
            case KidsData.QUIZ_COUNT:
            default:
                return count(max, random);
        }
    }

    private static KidsQuestion count(int max, Random random) {
        String[] object = OBJECTS[random.nextInt(OBJECTS.length)];
        int n = 1 + random.nextInt(max);
        KidsQuestion q = new KidsQuestion();
        q.prompt = object[2] + " " + object[1] + " há?";
        q.speech = q.prompt;
        q.clip = "q_quantos_" + object[3];
        q.visual = VISUAL_OBJECTS;
        q.visualA = n;
        q.visualB = objectType(object);
        q.numberOptions(n, 1, max, random);
        q.reinforceFingers = n <= 10 ? n : -1;
        return q;
    }

    private static int objectType(String[] object) {
        for (int i = 0; i < OBJECTS.length; i++) {
            if (OBJECTS[i] == object) {
                return i; // same order as KidsShapeView APPLE..CAR
            }
        }
        return KidsShapeView.APPLE;
    }

    private static KidsQuestion fingers(int max, Random random) {
        int n = 1 + random.nextInt(Math.min(max, 10));
        KidsQuestion q = new KidsQuestion();
        q.prompt = "Quantos dedos?";
        q.speech = q.prompt;
        q.clip = "q_quantos_dedos";
        q.visual = VISUAL_HAND;
        q.visualA = n;
        q.numberOptions(n, 1, Math.min(Math.max(max, 3), 10), random);
        return q;
    }

    private static KidsQuestion fingersReverse(int max, Random random) {
        int top = Math.min(Math.max(max, 3), 10);
        int n = 1 + random.nextInt(top);
        KidsQuestion q = new KidsQuestion();
        q.prompt = "Qual mão mostra " + n + "?";
        q.speech = q.prompt;
        q.clip = "q_qual_mao_mostra_" + n;
        q.optionType = OPTION_HAND;
        q.numberOptions(n, 1, top, random);
        return q;
    }

    private static KidsQuestion domino(int max, Random random) {
        KidsQuestion q = new KidsQuestion();
        if (max >= 10 && random.nextBoolean()) { // whole tile: count both halves
            int a;
            int b;
            do {
                a = random.nextInt(7);
                b = random.nextInt(7);
            } while (a + b == 0 || a + b > Math.min(12, max));
            q.prompt = "Quantas bolinhas há na peça?";
            q.visual = VISUAL_DOMINO_TILE;
            q.visualA = a;
            q.visualB = b;
            q.numberOptions(a + b, 1, Math.min(12, max), random);
            q.reinforceFingers = a + b <= 10 ? a + b : -1;
        } else { // one half
            int n = 1 + random.nextInt(Math.min(6, max));
            q.prompt = "Quantas bolinhas pretas?";
            q.visual = VISUAL_DOMINO_HALF;
            q.visualA = n;
            q.numberOptions(n, 1, Math.min(6, Math.max(max, 3)), random);
            q.reinforceFingers = n;
        }
        q.speech = q.prompt;
        q.clip = q.visual == VISUAL_DOMINO_TILE ? "q_bolinhas_peca" : "q_bolinhas_pretas";
        return q;
    }

    private static KidsQuestion dominoReverse(Random random) {
        int n = 1 + random.nextInt(6);
        KidsQuestion q = new KidsQuestion();
        q.prompt = "Qual peça tem " + n + " bolinhas?";
        q.speech = q.prompt;
        q.clip = "q_qual_peca_tem_" + n;
        q.optionType = OPTION_DOMINO;
        q.numberOptions(n, 1, 6, random);
        return q;
    }

    private static KidsQuestion numbers(int max, Random random) {
        int n = random.nextInt(max + 1);
        KidsQuestion q = new KidsQuestion();
        q.prompt = "Toca no " + n;
        q.speech = q.prompt;
        q.clip = "q_toca_no_" + n;
        q.numberOptions(n, 0, max, random);
        return q;
    }

    private static KidsQuestion more(int max, Random random) {
        String[] object = OBJECTS[random.nextInt(OBJECTS.length)];
        int top = Math.min(Math.max(max, 3), 8);
        List<Integer> counts = distinct(3, 1, top, random);
        KidsQuestion q = new KidsQuestion();
        q.prompt = "Onde há mais " + object[1] + "?";
        q.speech = q.prompt;
        q.clip = "q_onde_ha_mais_" + object[3];
        q.optionType = OPTION_OBJECTS;
        q.optionObject = objectType(object);
        int best = 0;
        for (int i = 0; i < 3; i++) {
            q.optionTexts[i] = String.valueOf(counts.get(i));
            q.optionValues[i] = counts.get(i);
            if (counts.get(i) > counts.get(best)) {
                best = i;
            }
        }
        q.correct = best;
        return q;
    }

    private static KidsQuestion letters(int max, Random random) {
        String letters = max <= 5 ? EASY_LETTERS : ALL_LETTERS;
        List<Integer> picks = distinct(3, 0, letters.length() - 1, random);
        KidsQuestion q = new KidsQuestion();
        q.correct = random.nextInt(3);
        for (int i = 0; i < 3; i++) {
            q.optionTexts[i] = String.valueOf(letters.charAt(picks.get(i)));
        }
        q.prompt = "Toca no " + q.optionTexts[q.correct];
        q.speech = "Toca na letra " + q.optionTexts[q.correct];
        q.clip = "q_toca_na_letra_" + q.optionTexts[q.correct].toLowerCase();
        return q;
    }

    @androidx.annotation.Nullable
    private static java.util.List<String[]> sPackWords; // {letter, word} from the country pack

    /**
     * First-letter words from the active country pack (null = the built-in pt-PT words)
     */
    public static void setFirstLetterWords(@androidx.annotation.Nullable java.util.List<String[]> words) {
        sPackWords = words != null && words.size() >= 3 ? words : null;
    }

    private static KidsQuestion firstLetter(Random random) {
        String[] word = sPackWords != null ? new String[] {"", sPackWords.get(random.nextInt(sPackWords.size()))[1]}
                : WORDS[random.nextInt(WORDS.length)];
        char first = Character.toUpperCase(word[1].charAt(0));
        KidsQuestion q = new KidsQuestion();
        q.prompt = word[1] + " começa com que letra?";
        q.speech = q.prompt;
        q.clip = "q_comeca_" + slug(word[1]);
        q.visual = VISUAL_TEXT;
        q.visualText = "_" + word[1].substring(1).toUpperCase(); // first letter hidden
        List<Character> letters = new ArrayList<>();
        letters.add(first);
        while (letters.size() < 3) {
            char c = ALL_LETTERS.charAt(random.nextInt(ALL_LETTERS.length()));
            if (!letters.contains(c)) {
                letters.add(c);
            }
        }
        Collections.shuffle(letters, random);
        for (int i = 0; i < 3; i++) {
            q.optionTexts[i] = String.valueOf(letters.get(i));
            if (letters.get(i) == first) {
                q.correct = i;
            }
        }
        return q;
    }

    private static KidsQuestion colours(Random random) {
        List<Integer> picks = distinct(3, 0, COLOURS.length - 1, random);
        KidsQuestion q = new KidsQuestion();
        q.optionType = OPTION_COLOR;
        q.correct = random.nextInt(3);
        for (int i = 0; i < 3; i++) {
            q.optionTexts[i] = COLOURS[picks.get(i)][0];
            q.optionValues[i] = (int) Long.parseLong(COLOURS[picks.get(i)][1].substring(1), 16) | 0xFF000000;
        }
        q.prompt = "Toca no " + q.optionTexts[q.correct];
        q.speech = q.prompt;
        q.clip = "q_toca_no_" + q.optionTexts[q.correct];
        return q;
    }

    private static KidsQuestion shapes(Random random) {
        List<Integer> picks = distinct(3, 0, SHAPES.length - 1, random);
        KidsQuestion q = new KidsQuestion();
        q.correct = random.nextInt(3);
        q.optionType = OPTION_SHAPE;
        for (int i = 0; i < 3; i++) {
            q.optionTexts[i] = SHAPES[picks.get(i)][1];
            q.optionValues[i] = KidsShapeView.SHAPE_CIRCLE + picks.get(i); // circle, square, triangle, star
        }
        q.prompt = "Toca " + SHAPES[picks.get(q.correct)][1];
        q.speech = q.prompt;
        q.clip = "q_toca_" + slug(SHAPES[picks.get(q.correct)][1]);
        return q;
    }

    // Animals: name, sound (spoken; pt-PT onomatopoeia), clip slug - same order as KidsAnimalView
    private static final String[][] ANIMALS = {
            {"a vaca", "muuu", "vaca"}, {"o gato", "miau", "gato"}, {"o cão", "ão ão", "cao"},
            {"o pato", "quá quá", "pato"}, {"a ovelha", "mé", "ovelha"}, {"o porco", "óinc óinc", "porco"}};

    /**
     * "Qual é a vaca?" or "Qual faz muuu?" - three animal pictures
     */
    private static KidsQuestion animals(Random random) {
        List<Integer> picks = distinct(3, 0, KidsAnimalView.COUNT - 1, random);
        KidsQuestion q = new KidsQuestion();
        q.optionType = OPTION_ANIMAL;
        q.correct = random.nextInt(3);
        for (int i = 0; i < 3; i++) {
            q.optionValues[i] = picks.get(i);
            q.optionTexts[i] = ANIMALS[picks.get(i)][0];
        }
        String[] animal = ANIMALS[picks.get(q.correct)];
        if (random.nextBoolean()) {
            q.prompt = "Qual faz " + animal[1] + "?";
            q.clip = "q_som_" + animal[2];
        } else {
            q.prompt = "Qual é " + animal[0] + "?";
            q.clip = "q_qual_" + animal[2];
        }
        q.speech = q.prompt;
        return q;
    }

    /**
     * "Qual é a sombra?" - a coloured object and three black shadows
     */
    private static KidsQuestion shadows(Random random) {
        List<Integer> picks = distinct(3, 0, OBJECTS.length - 1, random);
        KidsQuestion q = new KidsQuestion();
        q.optionType = OPTION_SILHOUETTE;
        q.correct = random.nextInt(3);
        for (int i = 0; i < 3; i++) {
            q.optionValues[i] = picks.get(i);
            q.optionTexts[i] = OBJECTS[picks.get(i)][1];
        }
        q.visual = VISUAL_OBJECTS;
        q.visualA = 1;
        q.visualB = picks.get(q.correct);
        q.prompt = "Qual é a sombra?";
        q.speech = q.prompt;
        q.clip = "q_sombra";
        return q;
    }

    /**
     * "Qual é o maior?" / "Qual é o mais pequeno?" - the same object in three sizes
     */
    private static KidsQuestion sizes(Random random) {
        int[] percents = {45, 70, 100};
        List<Integer> order = distinct(3, 0, 2, random);
        boolean biggest = random.nextBoolean();
        KidsQuestion q = new KidsQuestion();
        q.optionType = OPTION_SIZED;
        q.optionObject = random.nextInt(OBJECTS.length);
        for (int i = 0; i < 3; i++) {
            q.optionValues[i] = percents[order.get(i)];
            q.optionTexts[i] = String.valueOf(percents[order.get(i)]);
            if (order.get(i) == (biggest ? 2 : 0)) {
                q.correct = i;
            }
        }
        q.prompt = biggest ? "Qual é o maior?" : "Qual é o mais pequeno?";
        q.speech = q.prompt;
        q.clip = biggest ? "q_maior" : "q_mais_pequeno";
        return q;
    }

    /**
     * 3 number answers: the right one plus 2 different ones from [min, max]
     */
    private void numberOptions(int answer, int min, int max, Random random) {
        List<Integer> values = new ArrayList<>();
        values.add(answer);
        int range = Math.max(max, min + 2);
        while (values.size() < 3) {
            int value = min + random.nextInt(range - min + 1);
            if (!values.contains(value)) {
                values.add(value);
            }
        }
        Collections.shuffle(values, random);
        for (int i = 0; i < 3; i++) {
            optionValues[i] = values.get(i);
            optionTexts[i] = String.valueOf(values.get(i));
            if (values.get(i) == answer) {
                correct = i;
            }
        }
    }

    private static List<Integer> distinct(int count, int min, int max, Random random) {
        List<Integer> result = new ArrayList<>();
        while (result.size() < count) {
            int value = min + random.nextInt(max - min + 1);
            if (!result.contains(value)) {
                result.add(value);
            }
        }
        return result;
    }
}
