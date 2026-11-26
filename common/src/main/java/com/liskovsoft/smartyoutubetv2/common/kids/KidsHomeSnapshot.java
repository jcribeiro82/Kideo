package com.liskovsoft.smartyoutubetv2.common.kids;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The Home snapshot of a country pack (snapshot/home.json, made by tools/packs/build_pack.py --snapshot): the kids
 * Home per section at pack-build time, shown at once on a first run (no Home saved yet) and refreshed from the
 * network in the background as usual. Plain Java, unit tested.<br/>
 * Format: {"built": "YYYY-MM-DD", "sections": [{"title", "videos": [{"id", "title", "channelId", "channel",
 * "duration" (s), "published", "thumb"}]}]}
 */
public final class KidsHomeSnapshot {
    public static final int MAX_PER_SECTION = 40;

    private KidsHomeSnapshot() {
    }

    /**
     * @return channel id -> items in the Home cache format (v, t, a, c, i, d), at most 40 per section, no lives
     */
    public static Map<String, List<JSONObject>> parse(String json) {
        Map<String, List<JSONObject>> result = new LinkedHashMap<>();
        try {
            JSONArray sections = new JSONObject(json).optJSONArray("sections");
            for (int s = 0; sections != null && s < sections.length(); s++) {
                JSONArray videos = sections.getJSONObject(s).optJSONArray("videos");
                int count = 0;
                for (int i = 0; videos != null && i < videos.length() && count < MAX_PER_SECTION; i++) {
                    JSONObject video = videos.optJSONObject(i);
                    String id = video != null ? video.optString("id", "") : "";
                    String channelId = video != null ? video.optString("channelId", "") : "";
                    if (!id.matches("[A-Za-z0-9_-]{11}") || channelId.isEmpty() || video.optBoolean("live")) {
                        continue;
                    }
                    JSONObject item = new JSONObject();
                    item.put("v", id);
                    item.putOpt("t", emptyToNull(video.optString("title", "")));
                    item.putOpt("a", emptyToNull(video.optString("channel", "")));
                    item.put("c", channelId);
                    String thumb = video.optString("thumb", "");
                    item.put("i", thumb.startsWith("https://") ? thumb : "https://i.ytimg.com/vi/" + id + "/mqdefault.jpg");
                    int duration = video.optInt("duration", 0);
                    if (duration > 0) {
                        item.put("d", formatDuration(duration));
                    }
                    List<JSONObject> row = result.get(channelId);
                    if (row == null) {
                        row = new ArrayList<>();
                        result.put(channelId, row);
                    }
                    row.add(item);
                    count++;
                }
            }
        } catch (Exception e) {
            // a broken snapshot: nothing shown from it
        }
        return result;
    }

    static String formatDuration(int seconds) {
        int h = seconds / 3600;
        int m = seconds % 3600 / 60;
        int s = seconds % 60;
        return h > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s) : String.format(Locale.ROOT, "%d:%02d", m, s);
    }

    private static String emptyToNull(String value) {
        return value == null || value.isEmpty() ? null : value;
    }
}
