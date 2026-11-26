package com.liskovsoft.smartyoutubetv2.common.kids;

import org.junit.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/**
 * Home section row order with a fixed date seed: most watched, then new, then a daily shuffle without channel runs.
 */
public class KidsRowOrderTest {
    private static final long NOW = 1_800_000_000_000L;
    private static final long DAY = 24L * 60 * 60 * 1000;

    private static final class V {
        final String id;
        final String channel;
        final long published;

        V(String id, String channel, long ageDays) {
            this.id = id;
            this.channel = channel;
            this.published = NOW - ageDays * DAY;
        }
    }

    private final Map<String, Double> mScores = new HashMap<>();

    private final KidsRowOrder.Info<V> mInfo = new KidsRowOrder.Info<V>() {
        @Override
        public String videoId(V item) {
            return item.id;
        }

        @Override
        public String channelId(V item) {
            return item.channel;
        }

        @Override
        public long publishedMs(V item) {
            return item.published;
        }

        @Override
        public double watchScore(V item) {
            Double score = mScores.get(item.id);
            return score != null ? score : 0;
        }
    };

    /**
     * 3 channels x 8 videos, round-robin newest first (age 1, 2, ... days), plus a duplicate
     */
    private static List<V> row() {
        List<V> items = new ArrayList<>();
        for (int age = 1; age <= 8; age++) {
            items.add(new V("a" + age, "A", age * 2L - 1));
            items.add(new V("b" + age, "B", age * 2L));
            items.add(new V("c" + age, "C", age * 2L + 1));
        }
        items.add(new V("a1", "A", 1)); // duplicate
        return items;
    }

    @Test
    public void mostWatchedFirstThenNewThenRest() {
        mScores.put("c7", 2.0);
        mScores.put("b5", 9.0); // e.g. a favourite
        mScores.put("a8", 4.5);
        mScores.put("c2", 1.0); // 4th: not in the top 3

        List<V> ordered = KidsRowOrder.order(row(), mInfo, NOW, "20261126|Canções", 40);

        assertEquals("b5", ordered.get(0).id);
        assertEquals("a8", ordered.get(1).id);
        assertEquals("c7", ordered.get(2).id);
        // then up to 3 new ones (<= 7 days), in the incoming round-robin order
        assertEquals("a1", ordered.get(3).id);
        assertEquals("b1", ordered.get(4).id);
        assertEquals("c1", ordered.get(5).id);
        assertEquals(24, ordered.size()); // deduped
    }

    @Test
    public void dailyShuffleIsStableForTheDayAndChangesTomorrow() {
        List<V> today1 = KidsRowOrder.order(row(), mInfo, NOW, "20261126|Canções", 40);
        List<V> today2 = KidsRowOrder.order(row(), mInfo, NOW, "20261126|Canções", 40);
        List<V> tomorrow = KidsRowOrder.order(row(), mInfo, NOW, "20261127|Canções", 40);
        assertEquals(ids(today1), ids(today2));
        assertNotEquals(ids(today1).subList(3, 24), ids(tomorrow).subList(3, 24));
    }

    @Test
    public void noTwoOfTheSameChannelInARowInTheShuffledPart() {
        List<V> ordered = KidsRowOrder.order(row(), mInfo, NOW, "20261126|Canções", 40);
        for (int i = 4; i < ordered.size(); i++) {
            assertTrue("position " + i, !ordered.get(i).channel.equals(ordered.get(i - 1).channel));
        }
    }

    @Test
    public void atMostMaxVideos() {
        assertEquals(10, KidsRowOrder.order(row(), mInfo, NOW, "x", 10).size());
    }

    private static List<String> ids(List<V> items) {
        List<String> result = new ArrayList<>();
        for (V item : items) {
            result.add(item.id);
        }
        return result;
    }
}
