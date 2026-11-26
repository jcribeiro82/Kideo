package com.liskovsoft.smartyoutubetv2.common.kids.quiz;

import com.liskovsoft.smartyoutubetv2.common.kids.KidsData;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Switching the quiz words (built-in pt-PT vs a country pack): prompts follow the language, clip ids stay the same keys
 */
public class KidsQuizContentTest {
    static String builtin() throws Exception {
        File file = new File("src/main/res/raw/kids_quiz.json");
        if (!file.isFile()) {
            file = new File("common/src/main/res/raw/kids_quiz.json");
        }
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    static final String EN = "{\"letters\":\"ABCDEFGHIJKLMNOPRSTUVWY\",\"easyLetters\":\"ABCDEFST\","
            + "\"count\":{\"prompt\":\"How many {word}?\",\"objects\":["
            + "{\"emoji\":\"a\",\"word\":\"apples\",\"clip\":\"macas\"},{\"emoji\":\"b\",\"word\":\"stars\",\"clip\":\"estrelas\"},"
            + "{\"emoji\":\"c\",\"word\":\"balloons\",\"clip\":\"baloes\"},{\"emoji\":\"d\",\"word\":\"fish\",\"clip\":\"peixes\"},"
            + "{\"emoji\":\"e\",\"word\":\"flowers\",\"clip\":\"flores\"},{\"emoji\":\"f\",\"word\":\"cars\",\"clip\":\"carros\"}]},"
            + "\"fingers\":\"How many fingers?\",\"whichHand\":\"Which hand shows {n}?\",\"dominoTile\":\"How many dots on the tile?\","
            + "\"dominoBlack\":\"How many black dots?\",\"whichDomino\":\"Which tile has {n} dots?\",\"touchNumber\":\"Touch {n}\","
            + "\"whereMore\":\"Where are there more {word}?\",\"touchLetter\":\"Touch {x}\",\"touchLetterSpeech\":\"Touch the letter {x}\","
            + "\"firstLetterPrompt\":\"What letter does {word} start with?\",\"firstLetter\":["
            + "{\"letter\":\"A\",\"word\":\"Apple\",\"clip\":\"apple\"},{\"letter\":\"B\",\"word\":\"Ball\",\"clip\":\"ball\"},"
            + "{\"letter\":\"C\",\"word\":\"Cat\",\"clip\":\"cat\"}],"
            + "\"colors\":[{\"name\":\"red\",\"color\":\"#E53935\",\"clip\":\"vermelho\"},{\"name\":\"blue\",\"color\":\"#1E88E5\",\"clip\":\"azul\"},"
            + "{\"name\":\"yellow\",\"color\":\"#FDD835\",\"clip\":\"amarelo\"}],\"touchColor\":\"Touch {x}\","
            + "\"shapes\":[{\"symbol\":\"o\",\"target\":\"the circle\",\"clip\":\"no_circulo\"},{\"symbol\":\"s\",\"target\":\"the square\",\"clip\":\"no_quadrado\"},"
            + "{\"symbol\":\"t\",\"target\":\"the triangle\",\"clip\":\"no_triangulo\"},{\"symbol\":\"x\",\"target\":\"the star\",\"clip\":\"na_estrela\"}],"
            + "\"touchShape\":\"Touch {target}\",\"animals\":[{\"name\":\"the cow\",\"sound\":\"moo\",\"clip\":\"vaca\"},"
            + "{\"name\":\"the cat\",\"sound\":\"meow\",\"clip\":\"gato\"},{\"name\":\"the dog\",\"sound\":\"woof\",\"clip\":\"cao\"},"
            + "{\"name\":\"the duck\",\"sound\":\"quack\",\"clip\":\"pato\"},{\"name\":\"the sheep\",\"sound\":\"baa\",\"clip\":\"ovelha\"},"
            + "{\"name\":\"the pig\",\"sound\":\"oink\",\"clip\":\"porco\"}],\"animalSound\":\"Which one says {sound}?\","
            + "\"animalWhich\":\"Which one is {name}?\",\"shadow\":\"Which one is the shadow?\",\"biggest\":\"Which one is the biggest?\","
            + "\"smallest\":\"Which one is the smallest?\"}";

    @Test
    public void builtinContentIsComplete() throws Exception {
        KidsQuizContent pt = KidsQuizContent.parse(builtin());
        assertEquals(KidsQuizContent.OBJECTS, pt.objects.size());
        assertEquals(16, pt.firstLetter.size());
        assertEquals(8, pt.colors.size());
    }

    @Test
    public void switchingContentChangesPromptsButKeepsClipKeys() throws Exception {
        KidsQuizContent pt = KidsQuizContent.parse(builtin());
        KidsQuizContent en = KidsQuizContent.parse(EN);
        for (String category : KidsData.QUIZ_CATEGORIES) {
            for (int seed = 0; seed < 20; seed++) {
                KidsQuestion a = KidsQuestion.create(category, 10, seed % 2 == 0, new Random(seed), pt);
                KidsQuestion b = KidsQuestion.create(category, 10, seed % 2 == 0, new Random(seed), en);
                assertTrue(a.prompt, a.prompt != null && !a.prompt.isEmpty() && !a.prompt.contains("{"));
                assertTrue(b.prompt, b.prompt != null && !b.prompt.isEmpty() && !b.prompt.contains("{"));
                assertTrue(category + ": " + b.clip, b.clip.matches("q_[a-z0-9_]+"));
                if (!KidsData.QUIZ_LETTERS.equals(category) && !KidsData.QUIZ_COLOURS.equals(category)) { // list sizes differ
                    assertEquals(category, a.clip, b.clip);
                }
            }
        }
        KidsQuestion fingers = KidsQuestion.create(KidsData.QUIZ_FINGERS, 5, false, new Random(1), en);
        assertEquals("How many fingers?", fingers.prompt);
        assertEquals("q_quantos_dedos", fingers.clip);
        KidsQuestion count = KidsQuestion.create(KidsData.QUIZ_COUNT, 5, false, new Random(3), pt);
        assertTrue(count.prompt, count.prompt.endsWith(" há?"));
    }

    @Test
    public void incompleteContentIsRejected() {
        try {
            KidsQuizContent.parse(EN.replace("{\"emoji\":\"f\",\"word\":\"cars\",\"clip\":\"carros\"}", "")
                    .replace("\"clip\":\"flores\"},]", "\"clip\":\"flores\"}]"));
            fail();
        } catch (IllegalArgumentException e) {
            // 5 objects: the pictures need exactly 6
        }
        try {
            KidsQuizContent.parse(EN.replace("\"clip\":\"apple\"", "\"clip\":\"Apple!\""));
            fail();
        } catch (IllegalArgumentException e) {
            // clip ids are [a-z0-9_]
        }
    }
}
