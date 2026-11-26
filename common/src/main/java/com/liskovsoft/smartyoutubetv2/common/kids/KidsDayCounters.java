package com.liskovsoft.smartyoutubetv2.common.kids;

/**
 * SmartTubeKids daily screen-time counters, kept apart from Android so the day rollover is unit tested.<br/>
 * A new local day ("yyyyMMdd" in the device time zone) resets everything of the previous day: watched time, extra
 * time given by the parent, "no limit today" and the 5-minute warning. Nothing carries over.
 */
public final class KidsDayCounters {
    public static final String KEY_DAY = "kids_time_day";
    public static final String KEY_WATCHED = "kids_watched_ms";
    public static final String KEY_EXTRA = "kids_extra_ms";
    public static final String KEY_UNLIMITED = "kids_unlimited_today";
    public static final String KEY_WARNED = "kids_warned_today";

    /**
     * Minimal key-value storage (the app preferences, or a map in the tests)
     */
    public interface Store {
        String getString(String key, String defValue);

        void putString(String key, String value);

        long getLong(String key, long defValue);

        void putLong(String key, long value);

        boolean getBoolean(String key, boolean defValue);

        void putBoolean(String key, boolean value);
    }

    private KidsDayCounters() {
    }

    /**
     * @return true if a new day started (the counters were reset)
     */
    public static boolean rollIfNewDay(Store store, String today) {
        if (today.equals(store.getString(KEY_DAY, ""))) {
            return false;
        }
        store.putString(KEY_DAY, today);
        store.putLong(KEY_WATCHED, 0);
        store.putLong(KEY_EXTRA, 0);
        store.putBoolean(KEY_UNLIMITED, false);
        store.putBoolean(KEY_WARNED, false);
        return true;
    }

    /**
     * @return milliseconds left today, -1 = no limit (off, or unlocked for today by the parent)
     */
    public static long remainingMs(Store store, String today, int dailyLimitMin) {
        rollIfNewDay(store, today);
        if (dailyLimitMin <= 0 || store.getBoolean(KEY_UNLIMITED, false)) {
            return -1;
        }
        return Math.max(0, dailyLimitMin * 60_000L + store.getLong(KEY_EXTRA, 0) - store.getLong(KEY_WATCHED, 0));
    }

    public static boolean isLimitReached(Store store, String today, int dailyLimitMin) {
        return remainingMs(store, today, dailyLimitMin) == 0;
    }
}
