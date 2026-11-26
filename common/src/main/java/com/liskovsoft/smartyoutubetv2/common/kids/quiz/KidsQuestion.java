package com.liskovsoft.smartyoutubetv2.common.kids.quiz;

import com.liskovsoft.smartyoutubetv2.common.kids.KidsData;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * One learning question with 3 answers. Generated offline from simple shapes and the words of the active
 * language ({@link KidsQuizContent}: the country pack's quiz.json or the built-in res/raw/kids_quiz.json).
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

    private static KidsQuizContent sContent;

    /**
     * The words of the active language (null = load the built-in ones)
     */
    public static synchronized void setContent(@androidx.annotation.Nullable KidsQuizContent content) {
        sContent = content;
    }

    /**
     * The active words: set by {@link #setContent}, else the built-in res/raw/kids_quiz.json
     */
    public static synchronized KidsQuizContent content(android.content.Context context) {
        if (sContent == null) {
            java.io.InputStream is = null;
            try {
                is = context.getResources().openRawResource(com.liskovsoft.smartyoutubetv2.common.R.raw.kids_quiz);
                sContent = KidsQuizContent.parse(com.liskovsoft.sharedutils.helpers.Helpers.toString(is));
            } finally {
                com.liskovsoft.sharedutils.helpers.FileHelpers.closeStream(is);
            }
        }
        return sContent;
    }

    /**
     * Text -> clip id ('no círculo' -> 'no_circulo')
     */
    static String slug(String text) {
        return java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(java.util.Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_");
    }

    private KidsQuestion() {
    }

    /**
     * Random question from the enabled categories (falls back to counting)
     */
    public static KidsQuestion create(KidsData data, Random random) {
        return create(data, random, sContent);
    }

    public static KidsQuestion create(KidsData data, Random random, KidsQuizContent c) {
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
        return create(category, max, reverse, random, c);
    }

    /**
     * One question of a category (KidsData.QUIZ_*) with the given words (plain Java, unit tested)
     */
    static KidsQuestion create(String category, int max, boolean reverse, Random random, KidsQuizContent c) {
        switch (category) {
            case KidsData.QUIZ_FINGERS:
                return reverse && random.nextBoolean() ? fingersReverse(c, max, random) : fingers(c, max, random);
            case KidsData.QUIZ_DOMINO:
                return reverse && random.nextBoolean() ? dominoReverse(c, random) : domino(c, max, random);
            case KidsData.QUIZ_NUMBERS:
                return numbers(c, max, random);
            case KidsData.QUIZ_MORE:
                return more(c, max, random);
            case KidsData.QUIZ_LETTERS:
                return random.nextBoolean() ? letters(c, max, random) : firstLetter(c, random);
            case KidsData.QUIZ_COLOURS:
                return colours(c, random);
            case KidsData.QUIZ_SHAPES:
                return shapes(c, random);
            case KidsData.QUIZ_ANIMALS:
                return animals(c, random);
            case KidsData.QUIZ_SHADOWS:
                return shadows(c, random);
            case KidsData.QUIZ_SIZES:
                return sizes(c, random);
            case KidsData.QUIZ_COUNT:
            default:
                return count(c, max, random);
        }
    }

    private static KidsQuestion count(KidsQuizContent c, int max, Random random) {
        int type = random.nextInt(KidsQuizContent.OBJECTS);
        KidsQuizContent.Item object = c.objects.get(type);
        int n = 1 + random.nextInt(max);
        KidsQuestion q = new KidsQuestion();
        q.prompt = object.prompt != null ? object.prompt : KidsQuizContent.fill(c.countPrompt, "word", object.word);
        q.speech = q.prompt;
        q.clip = "q_quantos_" + object.clip;
        q.visual = VISUAL_OBJECTS;
        q.visualA = n;
        q.visualB = type; // same order as KidsShapeView APPLE..CAR
        q.numberOptions(n, 1, max, random);
        q.reinforceFingers = n <= 10 ? n : -1;
        return q;
    }

    private static KidsQuestion fingers(KidsQuizContent c, int max, Random random) {
        int n = 1 + random.nextInt(Math.min(max, 10));
        KidsQuestion q = new KidsQuestion();
        q.prompt = c.fingers;
        q.speech = q.prompt;
        q.clip = "q_quantos_dedos";
        q.visual = VISUAL_HAND;
        q.visualA = n;
        q.numberOptions(n, 1, Math.min(Math.max(max, 3), 10), random);
        return q;
    }

    private static KidsQuestion fingersReverse(KidsQuizContent c, int max, Random random) {
        int top = Math.min(Math.max(max, 3), 10);
        int n = 1 + random.nextInt(top);
        KidsQuestion q = new KidsQuestion();
        q.prompt = KidsQuizContent.fill(c.whichHand, "n", String.valueOf(n));
        q.speech = q.prompt;
        q.clip = "q_qual_mao_mostra_" + n;
        q.optionType = OPTION_HAND;
        q.numberOptions(n, 1, top, random);
        return q;
    }

    private static KidsQuestion domino(KidsQuizContent c, int max, Random random) {
        KidsQuestion q = new KidsQuestion();
        if (max >= 10 && random.nextBoolean()) { // whole tile: count both halves
            int a;
            int b;
            do {
                a = random.nextInt(7);
                b = random.nextInt(7);
            } while (a + b == 0 || a + b > Math.min(12, max));
            q.prompt = c.dominoTile;
            q.visual = VISUAL_DOMINO_TILE;
            q.visualA = a;
            q.visualB = b;
            q.numberOptions(a + b, 1, Math.min(12, max), random);
            q.reinforceFingers = a + b <= 10 ? a + b : -1;
        } else { // one half
            int n = 1 + random.nextInt(Math.min(6, max));
            q.prompt = c.dominoBlack;
            q.visual = VISUAL_DOMINO_HALF;
            q.visualA = n;
            q.numberOptions(n, 1, Math.min(6, Math.max(max, 3)), random);
            q.reinforceFingers = n;
        }
        q.speech = q.prompt;
        q.clip = q.visual == VISUAL_DOMINO_TILE ? "q_bolinhas_peca" : "q_bolinhas_pretas";
        return q;
    }

    private static KidsQuestion dominoReverse(KidsQuizContent c, Random random) {
        int n = 1 + random.nextInt(6);
        KidsQuestion q = new KidsQuestion();
        q.prompt = KidsQuizContent.fill(c.whichDomino, "n", String.valueOf(n));
        q.speech = q.prompt;
        q.clip = "q_qual_peca_tem_" + n;
        q.optionType = OPTION_DOMINO;
        q.numberOptions(n, 1, 6, random);
        return q;
    }

    private static KidsQuestion numbers(KidsQuizContent c, int max, Random random) {
        int n = random.nextInt(max + 1);
        KidsQuestion q = new KidsQuestion();
        q.prompt = KidsQuizContent.fill(c.touchNumber, "n", String.valueOf(n));
        q.speech = q.prompt;
        q.clip = "q_toca_no_" + n;
        q.numberOptions(n, 0, max, random);
        return q;
    }

    private static KidsQuestion more(KidsQuizContent c, int max, Random random) {
        int type = random.nextInt(KidsQuizContent.OBJECTS);
        KidsQuizContent.Item object = c.objects.get(type);
        int top = Math.min(Math.max(max, 3), 8);
        List<Integer> counts = distinct(3, 1, top, random);
        KidsQuestion q = new KidsQuestion();
        q.prompt = object.morePrompt != null ? object.morePrompt : KidsQuizContent.fill(c.whereMore, "word", object.word);
        q.speech = q.prompt;
        q.clip = "q_onde_ha_mais_" + object.clip;
        q.optionType = OPTION_OBJECTS;
        q.optionObject = type;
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

    private static KidsQuestion letters(KidsQuizContent c, int max, Random random) {
        String letters = max <= 5 ? c.easyLetters : c.letters;
        List<Integer> picks = distinct(3, 0, letters.length() - 1, random);
        KidsQuestion q = new KidsQuestion();
        q.correct = random.nextInt(3);
        for (int i = 0; i < 3; i++) {
            q.optionTexts[i] = String.valueOf(letters.charAt(picks.get(i)));
        }
        q.prompt = KidsQuizContent.fill(c.touchLetter, "x", q.optionTexts[q.correct]);
        q.speech = KidsQuizContent.fill(c.touchLetterSpeech, "x", q.optionTexts[q.correct]);
        q.clip = "q_toca_na_letra_" + q.optionTexts[q.correct].toLowerCase();
        return q;
    }

    private static KidsQuestion firstLetter(KidsQuizContent c, Random random) {
        KidsQuizContent.Item word = c.firstLetter.get(random.nextInt(c.firstLetter.size()));
        char first = word.letter != null && !word.letter.isEmpty() ? word.letter.charAt(0) : Character.toUpperCase(word.word.charAt(0));
        KidsQuestion q = new KidsQuestion();
        q.prompt = KidsQuizContent.fill(c.firstLetterPrompt, "word", word.word);
        q.speech = q.prompt;
        q.clip = "q_comeca_" + word.clip;
        q.visual = VISUAL_TEXT;
        q.visualText = "_" + word.word.substring(1).toUpperCase(); // first letter hidden
        List<Character> letters = new ArrayList<>();
        letters.add(first);
        while (letters.size() < 3) {
            char letter = c.letters.charAt(random.nextInt(c.letters.length()));
            if (!letters.contains(letter)) {
                letters.add(letter);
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

    private static KidsQuestion colours(KidsQuizContent c, Random random) {
        List<Integer> picks = distinct(3, 0, c.colors.size() - 1, random);
        KidsQuestion q = new KidsQuestion();
        q.optionType = OPTION_COLOR;
        q.correct = random.nextInt(3);
        for (int i = 0; i < 3; i++) {
            q.optionTexts[i] = c.colors.get(picks.get(i)).word;
            q.optionValues[i] = c.colors.get(picks.get(i)).color;
        }
        q.prompt = KidsQuizContent.fill(c.touchColor, "x", q.optionTexts[q.correct]);
        q.speech = q.prompt;
        q.clip = "q_toca_no_" + c.colors.get(picks.get(q.correct)).clip;
        return q;
    }

    private static KidsQuestion shapes(KidsQuizContent c, Random random) {
        List<Integer> picks = distinct(3, 0, KidsQuizContent.SHAPES - 1, random);
        KidsQuestion q = new KidsQuestion();
        q.correct = random.nextInt(3);
        q.optionType = OPTION_SHAPE;
        for (int i = 0; i < 3; i++) {
            q.optionTexts[i] = c.shapes.get(picks.get(i)).word;
            q.optionValues[i] = KidsShapeView.SHAPE_CIRCLE + picks.get(i); // circle, square, triangle, star
        }
        KidsQuizContent.Item shape = c.shapes.get(picks.get(q.correct));
        q.prompt = KidsQuizContent.fill(c.touchShape, "target", shape.word);
        q.speech = q.prompt;
        q.clip = "q_toca_" + shape.clip;
        return q;
    }

    /**
     * "Which one is the cow?" or "Which one says moo?" - three animal pictures (same order as KidsAnimalView)
     */
    private static KidsQuestion animals(KidsQuizContent c, Random random) {
        List<Integer> picks = distinct(3, 0, KidsAnimalView.COUNT - 1, random);
        KidsQuestion q = new KidsQuestion();
        q.optionType = OPTION_ANIMAL;
        q.correct = random.nextInt(3);
        for (int i = 0; i < 3; i++) {
            q.optionValues[i] = picks.get(i);
            q.optionTexts[i] = c.animals.get(picks.get(i)).word;
        }
        KidsQuizContent.Item animal = c.animals.get(picks.get(q.correct));
        if (random.nextBoolean() && animal.sound != null) {
            q.prompt = KidsQuizContent.fill(c.animalSound, "sound", animal.sound);
            q.clip = "q_som_" + animal.clip;
        } else {
            q.prompt = KidsQuizContent.fill(c.animalWhich, "name", animal.word);
            q.clip = "q_qual_" + animal.clip;
        }
        q.speech = q.prompt;
        return q;
    }

    /**
     * "Which one is the shadow?" - a coloured object and three black shadows
     */
    private static KidsQuestion shadows(KidsQuizContent c, Random random) {
        List<Integer> picks = distinct(3, 0, KidsQuizContent.OBJECTS - 1, random);
        KidsQuestion q = new KidsQuestion();
        q.optionType = OPTION_SILHOUETTE;
        q.correct = random.nextInt(3);
        for (int i = 0; i < 3; i++) {
            q.optionValues[i] = picks.get(i);
            q.optionTexts[i] = c.objects.get(picks.get(i)).word;
        }
        q.visual = VISUAL_OBJECTS;
        q.visualA = 1;
        q.visualB = picks.get(q.correct);
        q.prompt = c.shadow;
        q.speech = q.prompt;
        q.clip = "q_sombra";
        return q;
    }

    /**
     * "Which one is the biggest/smallest?" - the same object in three sizes
     */
    private static KidsQuestion sizes(KidsQuizContent c, Random random) {
        int[] percents = {45, 70, 100};
        List<Integer> order = distinct(3, 0, 2, random);
        boolean biggest = random.nextBoolean();
        KidsQuestion q = new KidsQuestion();
        q.optionType = OPTION_SIZED;
        q.optionObject = random.nextInt(KidsQuizContent.OBJECTS);
        for (int i = 0; i < 3; i++) {
            q.optionValues[i] = percents[order.get(i)];
            q.optionTexts[i] = String.valueOf(percents[order.get(i)]);
            if (order.get(i) == (biggest ? 2 : 0)) {
                q.correct = i;
            }
        }
        q.prompt = biggest ? c.biggest : c.smallest;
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
