package com.liskovsoft.smartyoutubetv2.common.kids.cache;

import com.liskovsoft.smartyoutubetv2.common.kids.KidsRowOrder;

import org.junit.Test;

import java.lang.reflect.Constructor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Error penalty of one video: counting, 7-day decay, permanent after failing again once decayed, parent clear.
 */
public class KidsVideoStatsPenaltyTest {
    private static final long DAY = 24L * 60 * 60 * 1000;
    private static final long T0 = 1_800_000_000_000L;

    private static KidsVideoStats.Stat newStat() throws Exception {
        Constructor<KidsVideoStats.Stat> constructor = KidsVideoStats.Stat.class.getDeclaredConstructor(String.class);
        constructor.setAccessible(true);
        return constructor.newInstance("v1");
    }

    @Test
    public void errorsCountAndDecayAfterSevenDays() throws Exception {
        KidsVideoStats.Stat stat = newStat();
        assertFalse(stat.applyError(T0, "player data"));
        assertFalse(stat.applyError(T0 + DAY, "no first frame"));
        assertEquals(2, stat.effectiveErrors(T0 + 2 * DAY));
        assertEquals(0, stat.effectiveErrors(T0 + 9 * DAY)); // 7 days after the last error
        assertTrue(stat.hadErrors);
    }

    @Test
    public void failingAgainAfterTheDecayIsPermanent() throws Exception {
        KidsVideoStats.Stat stat = newStat();
        stat.applyError(T0, "unplayable");
        assertTrue(stat.applyError(T0 + 10 * DAY, "unplayable")); // the old penalty had decayed
        assertTrue(stat.permanent);
        assertTrue(stat.effectiveErrors(T0 + 100 * DAY) >= KidsRowOrder.HIDE_ERRORS); // hidden forever
        assertFalse(stat.applyError(T0 + 101 * DAY, "again")); // already permanent: reported once
    }

    @Test
    public void failingAgainWithinSevenDaysIsNotPermanent() throws Exception {
        KidsVideoStats.Stat stat = newStat();
        stat.applyError(T0, "a");
        assertFalse(stat.applyError(T0 + 3 * DAY, "b"));
        assertFalse(stat.permanent);
        assertEquals(2, stat.effectiveErrors(T0 + 3 * DAY));
    }

    @Test
    public void parentClearRemovesEverything() throws Exception {
        KidsVideoStats.Stat stat = newStat();
        stat.applyError(T0, "a");
        stat.applyError(T0 + 10 * DAY, "b");
        stat.clearErrors();
        assertFalse(stat.permanent);
        assertFalse(stat.hadErrors);
        assertEquals(0, stat.effectiveErrors(T0 + 10 * DAY));
        assertFalse(stat.applyError(T0 + 30 * DAY, "c")); // a fresh start, not permanent
    }
}
