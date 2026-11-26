package com.liskovsoft.smartyoutubetv2.common.kids.cache;

import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * A fully cached video saved by an older version of kids_video_stats.json (before the DASH pair, the 30 s counting and
 * the error penalty fields) must still start from the cache.
 */
public class KidsVideoStatsCacheTest {
    // As written by the first cache version (progressive itag 18)
    private static final String OLD_ENTRY = "{\"v\":\"J8pCYJQJvmI\",\"p\":2,\"c\":1,\"l\":1800000000000,\"i\":\"18\","
            + "\"b\":11074560,\"f\":true,\"t\":\"Video\",\"a\":\"Canal\",\"ch\":\"UCabcdefghijklmnopqrstuv\","
            + "\"th\":\"https://i.ytimg.com/vi/J8pCYJQJvmI/hqdefault.jpg\",\"d\":180000}";

    @Test
    public void oldProgressiveEntryStillHits() throws Exception {
        KidsVideoStats.Stat stat = KidsVideoStats.fromJson(new JSONObject(OLD_ENTRY));
        assertTrue(stat.fullyCached);
        assertEquals("18", stat.itag);
        assertNull(stat.audioItag);
        assertEquals(0, stat.effectiveErrors(System.currentTimeMillis()));
        assertFalse(stat.permanent);
        assertEquals("UCabcdefghijklmnopqrstuv", stat.channelId); // used by the filter on links/autoplay
        assertNull(KidsVideoStats.cacheMissReason(stat, (videoId, itag) ->
                "J8pCYJQJvmI".equals(videoId) && "18".equals(itag) ? 11074560 : 0));
    }

    @Test
    public void missReasonsAreExplicit() throws Exception {
        KidsVideoStats.Stat stat = KidsVideoStats.fromJson(new JSONObject(OLD_ENTRY));
        assertEquals("not in stats", KidsVideoStats.cacheMissReason(null, (v, i) -> 1));
        assertTrue(KidsVideoStats.cacheMissReason(stat, (v, i) -> 0).startsWith("file missing"));
        stat.fullyCached = false;
        assertEquals("not fully cached", KidsVideoStats.cacheMissReason(stat, (v, i) -> 1));
    }

    @Test
    public void dashPairNeedsBothTracks() throws Exception {
        KidsVideoStats.Stat stat = KidsVideoStats.fromJson(new JSONObject(OLD_ENTRY));
        stat.itag = "134";
        stat.audioItag = "140";
        stat.formats = "{}";
        assertNull(KidsVideoStats.cacheMissReason(stat, (v, i) -> 1000));
        assertTrue(KidsVideoStats.cacheMissReason(stat, (v, i) -> "140".equals(i) ? 0 : 1000).startsWith("audio file missing"));
    }
}
