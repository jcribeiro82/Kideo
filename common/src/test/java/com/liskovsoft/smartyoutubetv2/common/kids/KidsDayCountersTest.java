package com.liskovsoft.smartyoutubetv2.common.kids;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Day rollover of the screen-time counters with a simulated clock: a limit reached (and extra time given) on day N
 * must not block day N+1.
 */
public class KidsDayCountersTest {
    private static final class MapStore implements KidsDayCounters.Store {
        final Map<String, Object> values = new HashMap<>();

        @Override
        public String getString(String key, String defValue) {
            Object value = values.get(key);
            return value != null ? (String) value : defValue;
        }

        @Override
        public void putString(String key, String value) {
            values.put(key, value);
        }

        @Override
        public long getLong(String key, long defValue) {
            Object value = values.get(key);
            return value != null ? (Long) value : defValue;
        }

        @Override
        public void putLong(String key, long value) {
            values.put(key, value);
        }

        @Override
        public boolean getBoolean(String key, boolean defValue) {
            Object value = values.get(key);
            return value != null ? (Boolean) value : defValue;
        }

        @Override
        public void putBoolean(String key, boolean value) {
            values.put(key, value);
        }
    }

    @Test
    public void limitReachedOnDayNIsNotBlockingDayN1() {
        MapStore store = new MapStore();
        String dayN = "20261125";
        String dayN1 = "20261126";

        // Day N: 45 min limit, +30 min from the parent, everything watched
        KidsDayCounters.rollIfNewDay(store, dayN);
        store.putLong(KidsDayCounters.KEY_EXTRA, 30 * 60_000L);
        store.putLong(KidsDayCounters.KEY_WATCHED, 75 * 60_000L);
        store.putBoolean(KidsDayCounters.KEY_WARNED, true);
        assertTrue(KidsDayCounters.isLimitReached(store, dayN, 45));

        // Day N+1: not blocked, extra time and warning gone, full limit available
        assertFalse(KidsDayCounters.isLimitReached(store, dayN1, 45));
        assertEquals(45 * 60_000L, KidsDayCounters.remainingMs(store, dayN1, 45));
        assertEquals(0L, store.getLong(KidsDayCounters.KEY_EXTRA, -1));
        assertEquals(0L, store.getLong(KidsDayCounters.KEY_WATCHED, -1));
        assertFalse(store.getBoolean(KidsDayCounters.KEY_WARNED, true));
        assertEquals(dayN1, store.getString(KidsDayCounters.KEY_DAY, null));
    }

    @Test
    public void unlimitedTodayDoesNotCarryOver() {
        MapStore store = new MapStore();
        KidsDayCounters.rollIfNewDay(store, "20261125");
        store.putBoolean(KidsDayCounters.KEY_UNLIMITED, true);
        store.putLong(KidsDayCounters.KEY_WATCHED, 200 * 60_000L);
        assertEquals(-1L, KidsDayCounters.remainingMs(store, "20261125", 45));
        assertTrue(KidsDayCounters.isLimitReached(store, "20261126", 0) == false);
        assertEquals(45 * 60_000L, KidsDayCounters.remainingMs(store, "20261126", 45));
        assertFalse(store.getBoolean(KidsDayCounters.KEY_UNLIMITED, true));
    }

    @Test
    public void sameDayKeepsTheCounters() {
        MapStore store = new MapStore();
        KidsDayCounters.rollIfNewDay(store, "20261125");
        store.putLong(KidsDayCounters.KEY_WATCHED, 10 * 60_000L);
        assertFalse(KidsDayCounters.rollIfNewDay(store, "20261125"));
        assertEquals(35 * 60_000L, KidsDayCounters.remainingMs(store, "20261125", 45));
    }
}
