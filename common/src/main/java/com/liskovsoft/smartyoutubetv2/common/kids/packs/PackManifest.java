package com.liskovsoft.smartyoutubetv2.common.kids.packs;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * SmartTubeKids pack manifest (docs/PACKS.md): a hero pack (name, palette, images, voice clips) or a country pack
 * (locale, strings, quiz words, channel seed, hl/gl, language markers, voice). Data only: no code.<br/>
 * Plain Java: parsing and the validation rules are unit tested (the same rules as tools/packs/build_pack.py).
 */
public final class PackManifest {
    public static final String TYPE_HERO = "hero";
    public static final String TYPE_COUNTRY = "country";
    public static final int FORMAT = 1;
    public static final int APP_PACK_LEVEL = 1; // minApp must be <= this
    private static final Pattern ID = Pattern.compile("[a-z0-9._-]{3,64}");
    private static final Pattern COLOR = Pattern.compile("#[0-9A-Fa-f]{6}");
    private static final Pattern LOCALE = Pattern.compile("[a-z]{2,3}(-[A-Z]{2})?");

    public String type;
    public String id;
    public int version;
    public String name;
    public String author;
    public String licence;
    public String credits;

    // Hero
    public String displayName;
    public String spokenName;
    public final Map<String, Integer> palette = new LinkedHashMap<>(); // primary, secondary, accent, background
    public final Map<String, String> art = new LinkedHashMap<>(); // mark, hero, glove, logo, splash, ...
    public final Map<String, String> voice = new LinkedHashMap<>(); // locale -> folder (hero) / "clips" (country)

    // Country
    public String locale;
    public String flag;
    public String hl;
    public String gl;
    public String strings;
    public String quiz;
    public String allowlist;
    public String language;
    public String phrases;
    public final Map<String, String> generator = new LinkedHashMap<>();

    /**
     * @throws IllegalArgumentException with a readable reason when the manifest is not valid
     */
    public static PackManifest parse(String json) {
        JSONObject root;
        try {
            root = new JSONObject(json);
        } catch (JSONException e) {
            throw new IllegalArgumentException("manifest.json is not valid JSON");
        }
        PackManifest m = new PackManifest();
        int format = root.optInt("format", 0);
        if (format != FORMAT) {
            throw new IllegalArgumentException("unsupported manifest format " + format);
        }
        m.type = root.optString("type", "");
        if (!TYPE_HERO.equals(m.type) && !TYPE_COUNTRY.equals(m.type)) {
            throw new IllegalArgumentException("type must be 'hero' or 'country'");
        }
        m.id = root.optString("id", "");
        if (!ID.matcher(m.id).matches()) {
            throw new IllegalArgumentException("invalid id (a-z 0-9 . _ -, 3-64 characters)");
        }
        m.version = root.optInt("version", 0);
        if (m.version < 1) {
            throw new IllegalArgumentException("version must be 1 or more");
        }
        if (root.optInt("minApp", 1) > APP_PACK_LEVEL) {
            throw new IllegalArgumentException("needs a newer app");
        }
        m.name = required(root, "name");
        m.author = required(root, "author");
        m.licence = required(root, "licence");
        m.credits = root.optString("credits", "");

        if (TYPE_HERO.equals(m.type)) {
            m.displayName = required(root, "displayName");
            m.spokenName = root.optString("spokenName", m.displayName);
            JSONObject palette = root.optJSONObject("palette");
            if (palette != null) {
                for (Iterator<String> keys = palette.keys(); keys.hasNext(); ) {
                    String key = keys.next();
                    String value = palette.optString(key, "");
                    if (!COLOR.matcher(value).matches()) {
                        throw new IllegalArgumentException("palette." + key + " must be #RRGGBB");
                    }
                    m.palette.put(key, (int) (0xFF000000L | Long.parseLong(value.substring(1), 16)));
                }
            }
            JSONObject art = root.optJSONObject("art");
            if (art == null) {
                throw new IllegalArgumentException("art is required");
            }
            for (Iterator<String> keys = art.keys(); keys.hasNext(); ) {
                String key = keys.next();
                Object value = art.opt(key);
                if (value instanceof String) {
                    m.art.put(key, checkPath((String) value));
                }
            }
            for (String required : new String[] {"mark", "hero", "glove"}) {
                if (!m.art.containsKey(required)) {
                    throw new IllegalArgumentException("art." + required + " is required");
                }
            }
            JSONObject voice = root.optJSONObject("voice");
            if (voice != null) {
                for (Iterator<String> keys = voice.keys(); keys.hasNext(); ) {
                    String key = keys.next();
                    m.voice.put(key, checkPath(voice.optString(key, "")));
                }
            }
        } else {
            m.locale = required(root, "locale");
            if (!LOCALE.matcher(m.locale).matches()) {
                throw new IllegalArgumentException("locale must look like pt-PT");
            }
            m.displayName = required(root, "displayName");
            m.flag = optPath(root, "flag");
            JSONObject content = root.optJSONObject("content");
            if (content != null) {
                m.hl = content.optString("hl", null);
                m.gl = content.optString("gl", null);
            }
            m.strings = optPath(root, "strings");
            m.quiz = optPath(root, "quiz");
            m.allowlist = optPath(root, "allowlist");
            m.language = optPath(root, "language");
            JSONObject voice = root.optJSONObject("voice");
            if (voice != null) {
                m.phrases = optPath(voice, "phrases");
                String clips = voice.optString("clips", null);
                if (clips != null) {
                    m.voice.put(m.locale, checkPath(clips));
                }
                JSONObject generator = voice.optJSONObject("generator");
                if (generator != null) {
                    for (Iterator<String> keys = generator.keys(); keys.hasNext(); ) {
                        String key = keys.next();
                        m.generator.put(key, generator.optString(key, ""));
                    }
                }
            }
        }
        return m;
    }

    /**
     * Every file the manifest points to (must exist in the pack)
     */
    public List<String> referencedFiles() {
        List<String> files = new ArrayList<>(art.values());
        for (String path : new String[] {flag, strings, quiz, allowlist, language, phrases}) {
            if (path != null) {
                files.add(path);
            }
        }
        return files;
    }

    private static String required(JSONObject root, String key) {
        String value = root.optString(key, "").trim();
        if (value.isEmpty()) {
            throw new IllegalArgumentException(key + " is required");
        }
        return value;
    }

    @Nullable
    private static String optPath(JSONObject root, String key) {
        String value = root.optString(key, null);
        return value == null || value.isEmpty() ? null : checkPath(value);
    }

    /**
     * Relative path inside the pack: no "..", no absolute path, no backslash
     */
    public static String checkPath(String path) {
        if (path == null || path.isEmpty() || path.startsWith("/") || path.contains("\\") || path.contains("..")
                || path.contains(":")) {
            throw new IllegalArgumentException("invalid path in manifest: " + path);
        }
        return path;
    }

    // ---- Zip entry rules (checked for every entry before anything is installed) ----

    public static final int MAX_ENTRIES = 2000;
    public static final long MAX_ZIP_HERO = 40L * 1024 * 1024;
    public static final long MAX_ZIP_COUNTRY = 60L * 1024 * 1024;
    public static final long MAX_TEXT = 512L * 1024;
    public static final long MAX_AUDIO = 1024L * 1024;
    public static final long MAX_IMAGE_FILE = 4L * 1024 * 1024;
    public static final int MAX_IMAGE_W = 1280;
    public static final int MAX_IMAGE_H = 800;
    public static final int MAX_SQUARE = 512;

    /**
     * @return null if the entry is allowed, else the reason
     */
    @Nullable
    public static String checkEntry(String name, long size) {
        if (name.startsWith("/") || name.contains("\\") || name.contains("..") || name.contains(":")) {
            return "unsafe path: " + name;
        }
        if (name.endsWith("/")) {
            return null; // folder
        }
        String file = name.substring(name.lastIndexOf('/') + 1);
        String lower = file.toLowerCase(Locale.ROOT);
        if (lower.startsWith("license") || lower.startsWith("licence")) {
            return size > MAX_TEXT ? "licence file too big" : null;
        }
        String ext = lower.contains(".") ? lower.substring(lower.lastIndexOf('.')) : "";
        switch (ext) {
            case ".json":
            case ".txt":
                return size > MAX_TEXT ? "text file too big: " + name : null;
            case ".webp":
            case ".png":
                return size > MAX_IMAGE_FILE ? "image file too big: " + name : null;
            case ".ogg":
            case ".mp3":
                return size > MAX_AUDIO ? "audio clip too big: " + name : null;
            default:
                return "file type not allowed: " + name;
        }
    }

    /**
     * @return null if an image of this size is allowed for this art key, else the reason
     */
    @Nullable
    public static String checkImageSize(String artKey, int width, int height) {
        if (width <= 0 || height <= 0) {
            return "not a valid image (" + artKey + ")";
        }
        boolean square = "mark".equals(artKey) || "hero".equals(artKey) || "glove".equals(artKey);
        if (square && (width > MAX_SQUARE || height > MAX_SQUARE)) {
            return artKey + " must be at most " + MAX_SQUARE + "x" + MAX_SQUARE;
        }
        if (width > MAX_IMAGE_W || height > MAX_IMAGE_H) {
            return artKey + " must be at most " + MAX_IMAGE_W + "x" + MAX_IMAGE_H;
        }
        return null;
    }

    /**
     * strings.json: only kids_* keys, the {name}/{hero} tokens of a text must be among the allowed ones
     */
    public static Map<String, String> parseStrings(String json) {
        Map<String, String> result = new LinkedHashMap<>();
        try {
            JSONObject root = new JSONObject(json);
            for (Iterator<String> keys = root.keys(); keys.hasNext(); ) {
                String key = keys.next();
                String value = root.optString(key, null);
                if (key.startsWith("kids_") && value != null && value.replaceAll("\\{(name|hero)\\}", "").indexOf('{') < 0) {
                    result.put(key, value);
                }
            }
        } catch (JSONException e) {
            throw new IllegalArgumentException("strings.json is not valid JSON");
        }
        return result;
    }

    /**
     * quiz.json first-letter words: [{"letter":"A","word":"ABELHA"}, ...]
     */
    public static List<String[]> parseFirstLetterWords(String json) {
        List<String[]> result = new ArrayList<>();
        try {
            JSONArray words = new JSONObject(json).optJSONArray("firstLetter");
            for (int i = 0; words != null && i < words.length(); i++) {
                JSONObject word = words.getJSONObject(i);
                String letter = word.optString("letter", "");
                String text = word.optString("word", "");
                if (letter.length() == 1 && !text.isEmpty()) {
                    result.add(new String[] {letter.toUpperCase(Locale.ROOT), text});
                }
            }
        } catch (JSONException e) {
            throw new IllegalArgumentException("quiz.json is not valid JSON");
        }
        return result;
    }
}
