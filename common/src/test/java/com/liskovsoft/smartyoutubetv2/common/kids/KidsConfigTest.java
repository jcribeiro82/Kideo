package com.liskovsoft.smartyoutubetv2.common.kids;

import org.json.JSONArray;
import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * Configuration export/import round trip
 */
public class KidsConfigTest {
    @Test
    public void roundTripKeepsTypesAndSkipsCounters() {
        Map<String, Object> prefs = new HashMap<>();
        prefs.put("kids_child_name", "Rita");
        prefs.put("kids_hero_name", "Foguete");
        prefs.put("kids_daily_limit", 60);
        prefs.put("kids_quiz_level", 3);
        prefs.put("kids_stickers", 7);
        prefs.put("kids_video_cache", true);
        prefs.put("kids_bedtime_start", 1_234_567_890_123L);
        prefs.put("kids_volume", 0.5f);
        prefs.put("kids_videos_today", 4); // counter
        prefs.put("kids_since_break_ms", 1000L); // counter
        prefs.put("kids_allowed_channel_data", "[...]"); // travels as allowlist.txt
        prefs.put("app_theme", "dark"); // not a kids setting

        KidsConfig config = KidsConfig.fromPrefs(prefs, 42);
        config.heroPack = "org.example.hero.rocket";
        config.hasVoice = true;
        KidsConfig back = KidsConfig.parse(config.toJson());

        assertEquals(8, back.prefs.size());
        assertEquals("Rita", back.prefs.get("kids_child_name"));
        assertEquals(60, back.prefs.get("kids_daily_limit"));
        assertEquals(1_234_567_890_123L, back.prefs.get("kids_bedtime_start"));
        assertEquals(Boolean.TRUE, back.prefs.get("kids_video_cache"));
        assertEquals(0.5f, back.prefs.get("kids_volume"));
        assertFalse(back.prefs.containsKey("kids_videos_today"));
        assertFalse(back.prefs.containsKey("kids_allowed_channel_data"));
        assertFalse(back.prefs.containsKey("app_theme"));
        assertEquals("org.example.hero.rocket", back.heroPack);
        assertTrue(back.hasVoice);
        assertFalse(back.legacyTheme);
        assertEquals(null, back.migration); // the in-app export is never a PIN migration
        assertEquals("export_old_app", KidsConfig.parse("{\"app\":\"smarttube-kids\",\"format\":1,\"migration\":\"export_old_app\"}").migration);
        assertTrue(KidsConfig.parse("{\"app\":\"smarttube-kids\",\"format\":1}").legacyTheme); // exports of the earlier builds
        assertEquals(42, back.created);
    }

    @Test
    public void changesAreOnlyTheDifferences() {
        Map<String, Object> exported = new HashMap<>();
        exported.put("kids_child_name", "Rita");
        exported.put("kids_daily_limit", 60);
        KidsConfig config = KidsConfig.parse(KidsConfig.fromPrefs(exported, 1).toJson());

        Map<String, Object> device = new HashMap<>();
        device.put("kids_child_name", "Rita");
        device.put("kids_daily_limit", 45);
        Map<String, Object> changes = config.changesAgainst(device);
        assertEquals(1, changes.size());
        assertEquals(60, changes.get("kids_daily_limit"));
    }

    @Test
    public void rejectsOtherFilesAndUnknownKeys() {
        try {
            KidsConfig.parse("{\"app\":\"other\",\"format\":1}");
            fail();
        } catch (IllegalArgumentException e) {
            // ok
        }
        KidsConfig config = KidsConfig.parse("{\"app\":\"smarttube-kids\",\"format\":1,\"prefs\":{"
                + "\"settings_password\":[\"s\",\"0000\"],\"kids_mode\":[\"i\",1],\"kids_videos_today\":[\"i\",9]}}");
        assertEquals(1, config.prefs.size()); // the PIN and counters are never imported
    }

    @Test
    public void favouritesMergeByVideoId() throws Exception {
        String device = "[{\"v\":\"a\",\"t\":\"A\"},{\"v\":\"b\"}]";
        String imported = "[{\"v\":\"b\",\"t\":\"B2\"},{\"v\":\"c\"}]";
        JSONArray merged = new JSONArray(KidsConfig.mergeFavorites(device, imported));
        assertEquals(3, merged.length());
        assertEquals("a", merged.getJSONObject(0).getString("v"));
        assertFalse(merged.getJSONObject(1).has("t")); // the device's entry is kept
        assertEquals("c", merged.getJSONObject(2).getString("v"));
    }
}
