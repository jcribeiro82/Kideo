package com.liskovsoft.smartyoutubetv2.common.kids;

import org.json.JSONObject;
import org.junit.Test;

import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class KidsHomeSnapshotTest {
    @Test
    public void parsesSectionsIntoCacheRows() {
        StringBuilder many = new StringBuilder();
        for (int i = 0; i < 50; i++) {
            many.append(i > 0 ? "," : "").append("{\"id\":\"abcdefghi").append(String.format("%02d", i))
                    .append("\",\"title\":\"T\",\"channelId\":\"UCbig\",\"duration\":65}");
        }
        String json = "{\"built\":\"2026-11-26\",\"sections\":[{\"title\":\"Songs\",\"videos\":["
                + "{\"id\":\"dQw4w9WgXcQ\",\"title\":\"A\",\"channelId\":\"UC1\",\"channel\":\"One\",\"duration\":3725},"
                + "{\"id\":\"bad\",\"channelId\":\"UC1\"},{\"id\":\"live0000000\",\"channelId\":\"UC1\",\"live\":true},"
                + "{\"id\":\"xyz12345678\",\"channelId\":\"UC2\",\"thumb\":\"https://i.ytimg.com/vi/xyz12345678/hq.jpg\"}]},"
                + "{\"title\":\"Big\",\"videos\":[" + many + "]}]}";
        Map<String, List<JSONObject>> rows = KidsHomeSnapshot.parse(json);
        assertEquals(1, rows.get("UC1").size());
        JSONObject first = rows.get("UC1").get(0);
        assertEquals("dQw4w9WgXcQ", first.optString("v"));
        assertEquals("1:02:05", first.optString("d"));
        assertEquals("One", first.optString("a"));
        assertTrue(first.optString("i").contains("dQw4w9WgXcQ"));
        assertEquals("https://i.ytimg.com/vi/xyz12345678/hq.jpg", rows.get("UC2").get(0).optString("i"));
        assertEquals(KidsHomeSnapshot.MAX_PER_SECTION, rows.get("UCbig").size());
        assertEquals("1:05", rows.get("UCbig").get(0).optString("d"));
        assertTrue(KidsHomeSnapshot.parse("not json").isEmpty());
    }
}
