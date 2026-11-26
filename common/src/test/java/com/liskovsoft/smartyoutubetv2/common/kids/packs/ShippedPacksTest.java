package com.liskovsoft.smartyoutubetv2.common.kids.packs;

import com.liskovsoft.smartyoutubetv2.common.kids.KidsData;
import com.liskovsoft.smartyoutubetv2.common.kids.quiz.KidsQuizContent;
import com.liskovsoft.smartyoutubetv2.common.kids.voice.KidsNamePhrases;

import org.junit.Test;

import java.io.File;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/**
 * The country packs in packs/ (pt-PT, en-GB): manifests valid for the app, quiz.json complete, every voice clip key a
 * question can ask for is in the pack's phrase list, and switching pack switches the texts.
 */
public class ShippedPacksTest {
    private static File packs() {
        File dir = new File("../packs");
        return dir.isDirectory() ? dir : new File("packs");
    }

    private static String read(File file) throws Exception {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    @Test
    public void packsAreValidAndCoverTheirClipKeys() throws Exception {
        for (String name : new String[] {"pt-PT", "en-GB"}) {
            File dir = new File(packs(), name);
            PackManifest manifest = PackManifest.parse(read(new File(dir, "manifest.json")));
            assertEquals(PackManifest.TYPE_COUNTRY, manifest.type);
            assertEquals(name, manifest.locale);
            for (String path : manifest.referencedFiles()) {
                assertTrue(name + ": " + path, new File(dir, path).isFile());
            }
            KidsQuizContent quiz = KidsQuizContent.parse(read(new File(dir, manifest.quiz)));
            Set<String> keys = new HashSet<>();
            for (KidsNamePhrases.Phrase phrase : KidsNamePhrases.parse(read(new File(dir, manifest.phrases)))) {
                keys.add(phrase.key);
            }
            Method create = Class.forName("com.liskovsoft.smartyoutubetv2.common.kids.quiz.KidsQuestion")
                    .getDeclaredMethod("create", String.class, int.class, boolean.class, Random.class, KidsQuizContent.class);
            create.setAccessible(true);
            Set<String> missing = new HashSet<>();
            for (String category : KidsData.QUIZ_CATEGORIES) {
                for (int seed = 0; seed < 60; seed++) {
                    Object question = create.invoke(null, category, 5 + seed % 6, seed % 2 == 0, new Random(seed), quiz);
                    String clip = (String) question.getClass().getField("clip").get(question);
                    if (!keys.contains(clip)) {
                        missing.add(clip);
                    }
                }
            }
            assertTrue(name + " phrases.txt lacks " + missing, missing.isEmpty());
            for (String key : new String[] {"hello", "p_praise_1", "r_tenta_1", "g_bomdia", "c_gostaste", "row_mais", "break_start"}) {
                assertTrue(name + " lacks " + key, keys.contains(key));
            }
        }
    }

    @Test
    public void switchingPackSwitchesTexts() throws Exception {
        List<KidsNamePhrases.Phrase> pt = KidsNamePhrases.parse(read(new File(packs(), "pt-PT/phrases.txt")));
        List<KidsNamePhrases.Phrase> en = KidsNamePhrases.parse(read(new File(packs(), "en-GB/phrases.txt")));
        assertNotEquals(find(pt, "hello"), find(en, "hello"));
        KidsQuizContent ptQuiz = KidsQuizContent.parse(read(new File(packs(), "pt-PT/quiz.json")));
        KidsQuizContent enQuiz = KidsQuizContent.parse(read(new File(packs(), "en-GB/quiz.json")));
        assertNotEquals(ptQuiz.fingers, enQuiz.fingers);
        assertEquals(ptQuiz.objects.get(0).clip, enQuiz.objects.get(0).clip); // same picture, same clip id
    }

    private static String find(List<KidsNamePhrases.Phrase> phrases, String key) {
        for (KidsNamePhrases.Phrase phrase : phrases) {
            if (phrase.key.equals(key)) {
                return phrase.generic;
            }
        }
        return null;
    }
}
