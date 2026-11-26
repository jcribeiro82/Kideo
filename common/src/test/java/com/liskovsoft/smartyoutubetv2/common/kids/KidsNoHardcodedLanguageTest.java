package com.liskovsoft.smartyoutubetv2.common.kids;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.Assert.assertTrue;

/**
 * Lint: the kids Java code has no Portuguese text in string literals; texts come from resources, the phrase list and
 * the language data (res/raw, country packs). Comments and clip ids (a-z0-9_) are not checked.
 */
public class KidsNoHardcodedLanguageTest {
    // Common Portuguese words of the kids UI/voice (a literal containing one of them as a whole word fails)
    private static final String[] WORDS = {"não", "vamos", "olá", "muito", "toca", "qual", "quantos", "quantas", "você", "desenhos",
            "canções", "herói", "vídeos", "vídeo", "pausa", "escolhe", "conseguiste", "tenta", "outra", "vez", "boa", "bom",
            "dia", "noite", "tarde", "sabias", "maior", "pequeno", "sombra", "letra", "começa", "mão", "dedos", "bolinhas",
            "peça", "onde", "há", "mais", "autocolante", "álbum", "criança", "pais", "palavras", "histórias", "aprender",
            "natureza", "ciência", "teatro", "música", "obrigado", "adeus", "amanhã", "hoje", "olha", "fixe", "és", "tu"};
    private static final Pattern LITERAL = Pattern.compile("\"((?:[^\"\\\\\\n]|\\\\.)*)\"");

    @Test
    public void kidsSourcesHaveNoPortugueseLiterals() throws IOException {
        File root = new File("src/main/java/com/liskovsoft/smartyoutubetv2/common/kids");
        if (!root.isDirectory()) {
            root = new File("common/src/main/java/com/liskovsoft/smartyoutubetv2/common/kids");
        }
        assertTrue("kids sources not found from " + new File(".").getAbsolutePath(), root.isDirectory());
        List<String> problems = new ArrayList<>();
        scan(root, problems);
        assertTrue("Portuguese text in kids code (move it to resources / phrase list / language data):\n"
                + String.join("\n", problems), problems.isEmpty());
    }

    private static void scan(File dir, List<String> problems) throws IOException {
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        for (File file : files) {
            if (file.isDirectory()) {
                scan(file, problems);
            } else if (file.getName().endsWith(".java") || file.getName().endsWith(".kt")) {
                List<String> lines = Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);
                boolean inComment = false;
                for (int i = 0; i < lines.size(); i++) {
                    String line = lines.get(i);
                    String code = line;
                    if (inComment) {
                        int end = code.indexOf("*/");
                        if (end < 0) {
                            continue;
                        }
                        code = code.substring(end + 2);
                        inComment = false;
                    }
                    int start = code.indexOf("/*");
                    if (start >= 0 && !inString(code, start)) {
                        int end = code.indexOf("*/", start + 2);
                        if (end < 0) {
                            inComment = true;
                            code = code.substring(0, start);
                        } else {
                            code = code.substring(0, start) + code.substring(end + 2);
                        }
                    }
                    int lineComment = code.indexOf("//");
                    if (lineComment >= 0 && !inString(code, lineComment)) {
                        code = code.substring(0, lineComment);
                    }
                    Matcher matcher = LITERAL.matcher(code);
                    while (matcher.find()) {
                        String literal = matcher.group(1);
                        if (literal.matches("[a-z0-9_.{}-]*") || literal.contains("://")) {
                            continue; // ids, keys, tokens, urls
                        }
                        String lower = literal.toLowerCase(Locale.ROOT);
                        for (String word : WORDS) {
                            if (Pattern.compile("(^|[^\\p{L}])" + Pattern.quote(word) + "($|[^\\p{L}])").matcher(lower).find()) {
                                problems.add(file.getName() + ":" + (i + 1) + " \"" + literal + "\"");
                                break;
                            }
                        }
                    }
                }
            }
        }
    }

    private static boolean inString(String code, int index) {
        int quotes = 0;
        for (int i = 0; i < index; i++) {
            if (code.charAt(i) == '"' && (i == 0 || code.charAt(i - 1) != '\\')) {
                quotes++;
            }
        }
        return quotes % 2 == 1;
    }
}
