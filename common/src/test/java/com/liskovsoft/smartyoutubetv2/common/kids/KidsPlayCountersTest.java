package com.liskovsoft.smartyoutubetv2.common.kids;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Time-based counting: short videos don't count, a video counts once at 30 s, breaks and challenges by playback time.
 */
public class KidsPlayCountersTest {
    @Test
    public void shortVideosDontCount() {
        KidsPlayCounters counters = new KidsPlayCounters();
        assertFalse(counters.addPlayback("a", 15_000));
        assertFalse(counters.addPlayback("a", 14_000)); // 29 s
        assertFalse(counters.addPlayback("b", 20_000)); // switched: starts again
        assertFalse(counters.addPlayback("c", 5_000));
    }

    @Test
    public void aVideoCountsOnceAt30Seconds() {
        KidsPlayCounters counters = new KidsPlayCounters();
        assertFalse(counters.addPlayback("a", 15_000));
        assertTrue(counters.addPlayback("a", 15_000)); // 30 s
        assertFalse(counters.addPlayback("a", 60_000)); // only once
        assertEquals(90_000, counters.getVideoMs());
        assertTrue(counters.addPlayback("b", 31_000)); // a new video counts on its own
    }

    @Test
    public void breakIsTimeBasedByDefault() {
        // defaults: every 20 min, video trigger off
        assertFalse(KidsPlayCounters.isBreakDue(0, 20, 50, 19 * 60_000L)); // many videos, not enough time
        assertTrue(KidsPlayCounters.isBreakDue(0, 20, 1, 20 * 60_000L));
        // the parent can still use the video trigger
        assertTrue(KidsPlayCounters.isBreakDue(3, 20, 3, 0));
        assertFalse(KidsPlayCounters.isBreakDue(0, 0, 100, 100 * 60_000L)); // both off
    }

    @Test
    public void quizAtMostOncePerTenMinutesOfPlayback() {
        assertFalse(KidsPlayCounters.isQuizDueByTime(10, 9 * 60_000L + 59_000));
        assertTrue(KidsPlayCounters.isQuizDueByTime(10, 10 * 60_000L));
        assertFalse(KidsPlayCounters.isQuizDueByTime(0, 60 * 60_000L)); // off
        assertTrue(KidsPlayCounters.isQuizDueByTime(5, 5 * 60_000L));
    }
}
