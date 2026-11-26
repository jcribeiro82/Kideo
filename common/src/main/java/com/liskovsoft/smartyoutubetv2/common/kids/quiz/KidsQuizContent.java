package com.liskovsoft.smartyoutubetv2.common.kids.quiz;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The words of the learning questions (quiz.json of the country pack; the built-in one is res/raw/kids_quiz.json).
 * Pictures are drawn by index, so objects, animals and shapes keep a fixed order; clip ids are language-neutral
 * keys of the voice phrase list. Plain Java, unit tested.
 */
public final class KidsQuizContent {
    public static final int OBJECTS = 6; // apple, star, balloon, fish, flower, car (KidsShapeView)
    public static final int ANIMALS = 6; // cow, cat, dog, duck, sheep, pig (KidsAnimalView)
    public static final int SHAPES = 4; // circle, square, triangle, star

    public static final class Item {
        public String emoji;
        public String word;
        public String clip;
        public String prompt; // optional override
        public String morePrompt; // optional override
        public String sound; // animals
        public int color; // colours
        public String letter; // first-letter words
    }

    public String letters;
    public String easyLetters;
    public final List<Item> objects = new ArrayList<>();
    public final List<Item> firstLetter = new ArrayList<>();
    public final List<Item> colors = new ArrayList<>();
    public final List<Item> shapes = new ArrayList<>();
    public final List<Item> animals = new ArrayList<>();
    public String countPrompt;
    public String fingers;
    public String whichHand;
    public String dominoTile;
    public String dominoBlack;
    public String whichDomino;
    public String touchNumber;
    public String whereMore;
    public String touchLetter;
    public String touchLetterSpeech;
    public String firstLetterPrompt;
    public String touchColor;
    public String touchShape;
    public String animalSound;
    public String animalWhich;
    public String shadow;
    public String biggest;
    public String smallest;

    /**
     * @throws IllegalArgumentException when the file is not complete
     */
    public static KidsQuizContent parse(String json) {
        try {
            JSONObject root = new JSONObject(json);
            KidsQuizContent c = new KidsQuizContent();
            c.letters = text(root, "letters").toUpperCase(Locale.ROOT);
            c.easyLetters = root.optString("easyLetters", c.letters.substring(0, Math.min(8, c.letters.length()))).toUpperCase(Locale.ROOT);
            JSONObject count = root.getJSONObject("count");
            c.countPrompt = text(count, "prompt");
            items(count.getJSONArray("objects"), c.objects, OBJECTS, "objects");
            items(root.getJSONArray("firstLetter"), c.firstLetter, -1, "firstLetter");
            items(root.getJSONArray("colors"), c.colors, -1, "colors");
            items(root.getJSONArray("shapes"), c.shapes, SHAPES, "shapes");
            items(root.getJSONArray("animals"), c.animals, ANIMALS, "animals");
            if (c.colors.size() < 3 || c.firstLetter.size() < 3 || c.letters.length() < 3) {
                throw new IllegalArgumentException("quiz.json: at least 3 colours, words and letters");
            }
            c.fingers = text(root, "fingers");
            c.whichHand = text(root, "whichHand");
            c.dominoTile = text(root, "dominoTile");
            c.dominoBlack = text(root, "dominoBlack");
            c.whichDomino = text(root, "whichDomino");
            c.touchNumber = text(root, "touchNumber");
            c.whereMore = text(root, "whereMore");
            c.touchLetter = text(root, "touchLetter");
            c.touchLetterSpeech = root.optString("touchLetterSpeech", c.touchLetter);
            c.firstLetterPrompt = text(root, "firstLetterPrompt");
            c.touchColor = text(root, "touchColor");
            c.touchShape = text(root, "touchShape");
            c.animalSound = text(root, "animalSound");
            c.animalWhich = text(root, "animalWhich");
            c.shadow = text(root, "shadow");
            c.biggest = text(root, "biggest");
            c.smallest = text(root, "smallest");
            return c;
        } catch (JSONException e) {
            throw new IllegalArgumentException("quiz.json: " + e.getMessage());
        }
    }

    private static String text(JSONObject root, String key) {
        String value = root.optString(key, "").trim();
        if (value.isEmpty()) {
            throw new IllegalArgumentException("quiz.json: " + key + " is missing");
        }
        return value;
    }

    private static void items(JSONArray array, List<Item> out, int exact, String name) throws JSONException {
        if (exact > 0 && array.length() != exact) {
            throw new IllegalArgumentException("quiz.json: " + name + " needs exactly " + exact + " entries");
        }
        for (int i = 0; i < array.length(); i++) {
            JSONObject o = array.getJSONObject(i);
            Item item = new Item();
            item.emoji = o.optString("emoji", o.optString("symbol", ""));
            item.word = o.optString("word", o.optString("name", o.optString("target", ""))).trim();
            item.clip = o.optString("clip", "").trim();
            item.prompt = o.has("prompt") ? o.optString("prompt") : null;
            item.morePrompt = o.has("morePrompt") ? o.optString("morePrompt") : null;
            item.sound = o.has("sound") ? o.optString("sound") : null;
            item.letter = o.has("letter") ? o.optString("letter").toUpperCase(Locale.ROOT) : null;
            String color = o.optString("color", "");
            if (color.matches("#[0-9A-Fa-f]{6}")) {
                item.color = (int) (0xFF000000L | Long.parseLong(color.substring(1), 16));
            }
            if (item.word.isEmpty() || item.clip.isEmpty() || !item.clip.matches("[a-z0-9_]+")) {
                throw new IllegalArgumentException("quiz.json: " + name + "[" + i + "] needs a word and a clip id [a-z0-9_]");
            }
            out.add(item);
        }
    }

    /**
     * "Touch {n}" -> "Touch 3"
     */
    public static String fill(String template, String key, String value) {
        return template.replace("{" + key + "}", value);
    }
}
