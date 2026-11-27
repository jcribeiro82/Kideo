package com.liskovsoft.smartyoutubetv2.common.kids;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * SmartTubeKids "Exportar/Importar configuração": the config.json of the export zip (plain Java, unit tested).<br/>
 * Settings = the kids_* preferences without the day/run counters; the allow-list, favourites and the optional
 * voice clips travel as separate files in the same zip (see {@link KidsConfigIO}).
 */
public final class KidsConfig {
    public static final int FORMAT = 1;
    public static final String APP = "smarttube-kids";

    /** Counters and run state: never exported (they belong to the device and the day) */
    private static final String[] SKIP_PREFIXES = {
            "kids_time_day", "kids_videos_day", "kids_videos_today", "kids_watched_ms", "kids_extra_ms", "kids_since_",
            "kids_warned_today", "kids_unlimited_today", "kids_chatter_", "kids_first_", "kids_initialized", "kids_seed_seen",
            "kids_quiz_streak", "kids_quiz_misses", "kids_day_", "kids_home", "kids_candidate_channels",
            "kids_allowed_channel_data", "kids_bg_complete_last", "kids_pack_active_", "kids_voice_names"
    };

    public final Map<String, Object> prefs = new LinkedHashMap<>();
    public long created;
    @Nullable
    public String heroPack;
    @Nullable
    public String countryPack;
    public boolean hasVoice;
    /** Made by a build from before the hero themes (it had the web theme) */
    public boolean legacyTheme;
    /** "export_old_app" when made by tools/migrate/export_old_app.py */
    @Nullable
    public String migration;

    public static boolean isExported(String key) {
        if (!key.startsWith("kids_")) {
            return false;
        }
        for (String prefix : SKIP_PREFIXES) {
            if (key.startsWith(prefix)) {
                return false;
            }
        }
        return true;
    }

    /**
     * @param all every preference (only exported kids_* keys are kept)
     */
    public static KidsConfig fromPrefs(Map<String, ?> all, long now) {
        KidsConfig config = new KidsConfig();
        config.created = now;
        for (Map.Entry<String, ?> entry : all.entrySet()) {
            Object value = entry.getValue();
            if (isExported(entry.getKey()) && (value instanceof String || value instanceof Integer || value instanceof Long
                    || value instanceof Boolean || value instanceof Float)) {
                config.prefs.put(entry.getKey(), value);
            }
        }
        return config;
    }

    public String toJson() {
        try {
            JSONObject root = new JSONObject();
            root.put("format", FORMAT);
            root.put("app", APP);
            root.put("created", created);
            root.putOpt("heroPack", heroPack);
            root.putOpt("countryPack", countryPack);
            root.put("voice", hasVoice);
            root.put("themes", 1); // hero themes exist (see legacyTheme)
            JSONObject prefs = new JSONObject();
            for (Map.Entry<String, Object> entry : this.prefs.entrySet()) {
                Object value = entry.getValue();
                // typed: a Long and an Integer look the same in JSON
                JSONArray typed = new JSONArray();
                typed.put(value instanceof Integer ? "i" : value instanceof Long ? "l" : value instanceof Boolean ? "b"
                        : value instanceof Float ? "f" : "s");
                typed.put(value instanceof Float ? String.valueOf(value) : value);
                prefs.put(entry.getKey(), typed);
            }
            root.put("prefs", prefs);
            return root.toString(1);
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * @throws IllegalArgumentException if this isn't a Kideo config
     */
    public static KidsConfig parse(String json) {
        try {
            JSONObject root = new JSONObject(json);
            if (!APP.equals(root.optString("app")) || root.optInt("format") != FORMAT) {
                throw new IllegalArgumentException("not a kids configuration file");
            }
            KidsConfig config = new KidsConfig();
            config.created = root.optLong("created");
            config.heroPack = root.has("heroPack") ? root.optString("heroPack", null) : null;
            config.countryPack = root.has("countryPack") ? root.optString("countryPack", null) : null;
            config.hasVoice = root.optBoolean("voice");
            config.legacyTheme = !root.has("themes");
            config.migration = root.has("migration") ? root.optString("migration", null) : null;
            JSONObject prefs = root.optJSONObject("prefs");
            for (Iterator<String> keys = prefs != null ? prefs.keys() : null; keys != null && keys.hasNext(); ) {
                String key = keys.next();
                JSONArray typed = prefs.optJSONArray(key);
                if (typed == null || typed.length() != 2 || !isExported(key)) {
                    continue; // unknown or not allowed: ignored, never imported
                }
                switch (typed.optString(0)) {
                    case "i":
                        config.prefs.put(key, typed.optInt(1));
                        break;
                    case "l":
                        config.prefs.put(key, typed.optLong(1));
                        break;
                    case "b":
                        config.prefs.put(key, typed.optBoolean(1));
                        break;
                    case "f":
                        config.prefs.put(key, Float.parseFloat(typed.optString(1, "0")));
                        break;
                    case "s":
                        config.prefs.put(key, typed.optString(1, ""));
                        break;
                }
            }
            return config;
        } catch (JSONException | NumberFormatException e) {
            throw new IllegalArgumentException("config.json is not valid");
        }
    }

    /**
     * The settings that an import would change on this device (shown to the parent before merging)
     */
    public Map<String, Object> changesAgainst(Map<String, ?> current) {
        Map<String, Object> changes = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : prefs.entrySet()) {
            Object now = current.get(entry.getKey());
            if (now == null || !now.equals(entry.getValue())) {
                changes.put(entry.getKey(), entry.getValue());
            }
        }
        return changes;
    }

    /**
     * Favourites (kids_favorites.json arrays) merged by video id: the device's entries are kept, new ones added
     */
    public static String mergeFavorites(@Nullable String deviceJson, @Nullable String importedJson) {
        try {
            JSONArray device = deviceJson != null && !deviceJson.isEmpty() ? new JSONArray(deviceJson) : new JSONArray();
            JSONArray imported = importedJson != null && !importedJson.isEmpty() ? new JSONArray(importedJson) : new JSONArray();
            Map<String, JSONObject> merged = new LinkedHashMap<>();
            for (JSONArray array : new JSONArray[] {device, imported}) {
                for (int i = 0; i < array.length(); i++) {
                    JSONObject item = array.optJSONObject(i);
                    String id = item != null ? item.optString("v", "") : "";
                    if (!id.isEmpty() && !merged.containsKey(id)) {
                        merged.put(id, item);
                    }
                }
            }
            JSONArray result = new JSONArray();
            for (JSONObject item : merged.values()) {
                result.put(item);
            }
            return result.toString();
        } catch (JSONException e) {
            return deviceJson != null ? deviceJson : "[]";
        }
    }
}
