package com.liskovsoft.smartyoutubetv2.common.kids;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * SmartTubeKids order of the videos inside a Home section row (plain Java, unit tested):
 * <ol>
 *     <li>the 3 videos the child watches most in this section (plays, completions; favourites weigh a lot);</li>
 *     <li>then up to 3 new ones (published in the last 7 days), in the given order (newest, round-robin across channels);</li>
 *     <li>then the rest shuffled once a day (seed = local date + section: the same all day, different tomorrow),
 *     avoiding two videos of the same channel in a row where possible.</li>
 * </ol>
 * Videos that failed to load/play: with 1+ errors they leave groups 1 and 2 and go to the end of the row (more errors,
 * further back); with {@link #HIDE_ERRORS}+ errors they are hidden (still on their channel page).
 * No duplicates, at most {@code max} videos. Destaques and Favoritos keep their own order.
 */
public final class KidsRowOrder {
    public static final int MOST_WATCHED = 3;
    public static final int NEWEST = 3;
    public static final long NEW_MS = 7L * 24 * 60 * 60 * 1000;
    public static final int HIDE_ERRORS = 3;

    /**
     * What the order needs to know about an item
     */
    public interface Info<T> {
        String videoId(T item);

        String channelId(T item);

        long publishedMs(T item);

        /**
         * How much the child watches it (0 = never); favourites should get a big bonus
         */
        double watchScore(T item);

        /**
         * Recent load/play errors (0 = fine)
         */
        int errors(T item);
    }

    private KidsRowOrder() {
    }

    /**
     * @param items the row's videos, newest first and round-robin across channels (duplicates allowed)
     * @param seed  stable for the day, e.g. "20261126|Canções"
     */
    public static <T> List<T> order(List<T> items, Info<T> info, long nowMs, String seed, int max) {
        // Dedupe, keeping the incoming (newest, round-robin) order
        List<T> unique = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (T item : items) {
            String id = info.videoId(item);
            if (id != null && info.errors(item) < HIDE_ERRORS && ids.add(id)) { // 3+ errors: hidden
                unique.add(item);
            }
        }

        List<T> result = new ArrayList<>();
        Set<String> used = new HashSet<>();

        // 1. Most watched (stable sort: ties keep the newest first)
        List<T> watched = new ArrayList<>();
        for (T item : unique) {
            if (info.watchScore(item) > 0 && info.errors(item) == 0) {
                watched.add(item);
            }
        }
        Collections.sort(watched, (a, b) -> Double.compare(info.watchScore(b), info.watchScore(a)));
        for (int i = 0; i < watched.size() && i < MOST_WATCHED; i++) {
            add(result, used, watched.get(i), info);
        }

        // 2. Newest (last 7 days), in the incoming round-robin order
        int added = 0;
        for (T item : unique) {
            if (added >= NEWEST) {
                break;
            }
            long published = info.publishedMs(item);
            if (!used.contains(info.videoId(item)) && info.errors(item) == 0 && published > 0 && nowMs - published <= NEW_MS) {
                add(result, used, item, info);
                added++;
            }
        }

        // 3. The rest, shuffled once a day, no two of the same channel in a row where possible
        List<T> rest = new ArrayList<>();
        for (T item : unique) {
            if (!used.contains(info.videoId(item))) {
                rest.add(item);
            }
        }
        Collections.shuffle(rest, new Random(seed != null ? seed.hashCode() : 0));
        // failed videos to the end, more errors further back (stable: the daily shuffle stays within each level)
        Collections.sort(rest, (a, b) -> Integer.compare(info.errors(a), info.errors(b)));
        String previous = result.isEmpty() ? null : info.channelId(result.get(result.size() - 1));
        for (int i = 0; i < rest.size(); i++) {
            String channel = info.channelId(rest.get(i));
            if (channel != null && channel.equals(previous)) {
                int level = info.errors(rest.get(i));
                for (int j = i + 1; j < rest.size() && info.errors(rest.get(j)) == level; j++) { // same error level only
                    if (!channel.equals(info.channelId(rest.get(j)))) {
                        Collections.swap(rest, i, j);
                        break;
                    }
                }
            }
            previous = info.channelId(rest.get(i));
        }
        for (T item : rest) {
            add(result, used, item, info);
        }

        return result.size() > max ? new ArrayList<>(result.subList(0, max)) : result;
    }

    private static <T> void add(List<T> result, Set<String> used, T item, Info<T> info) {
        if (used.add(info.videoId(item))) {
            result.add(item);
        }
    }
}
