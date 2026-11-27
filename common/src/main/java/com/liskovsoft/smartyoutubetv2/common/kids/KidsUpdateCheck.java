package com.liskovsoft.smartyoutubetv2.common.kids;

import android.content.Context;

import androidx.annotation.Nullable;

import com.liskovsoft.sharedutils.helpers.FileHelpers;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * SmartTubeKids update check (parent settings only): asks GitHub Releases for the latest release of
 * jcribeiro82/Kideo and shows the version and the link. Never downloads or installs anything,
 * no Google services. Off by default; when on, at most once a day, when the parent opens the settings.
 */
public final class KidsUpdateCheck {
    public static final String REPO = "jcribeiro82/Kideo"; // the old repo name redirects
    private static final String API = "https://api.github.com/repos/" + REPO + "/releases/latest";
    private static final String KEY_ENABLED = "kids_update_check";
    private static final String KEY_LAST = "kids_update_last";
    private static final String KEY_FOUND = "kids_update_found"; // "version|url"
    private static final long DAY_MS = 24 * 60 * 60 * 1000L;
    private static final Pattern VERSION = Pattern.compile("(\\d+(?:\\.\\d+)*)(?:-kids\\.(\\d+))?");

    private KidsUpdateCheck() {
    }

    public static boolean isEnabled(Context context) {
        return AppPrefs.instance(context).getBoolean(KEY_ENABLED, false);
    }

    public static void setEnabled(Context context, boolean enabled) {
        AppPrefs.instance(context).putBoolean(KEY_ENABLED, enabled);
    }

    /**
     * @return {version, url} of a newer release found by the last check, or null
     */
    @Nullable
    public static String[] getFound(Context context) {
        String found = AppPrefs.instance(context).getString(KEY_FOUND, "");
        int split = found.indexOf('|');
        if (split <= 0 || compare(found.substring(0, split), currentVersion(context)) <= 0) {
            return null;
        }
        return new String[] {found.substring(0, split), found.substring(split + 1)};
    }

    /**
     * Background check when enabled and the last one is older than a day
     */
    public static void checkIfDue(Context context) {
        if (!isEnabled(context)) {
            return;
        }
        long last = AppPrefs.instance(context).getLong(KEY_LAST, 0);
        if (Math.abs(System.currentTimeMillis() - last) < DAY_MS) {
            return;
        }
        Context appContext = context.getApplicationContext();
        new Thread(() -> checkNow(appContext), "KidsUpdateCheck").start();
    }

    /**
     * Blocking. @return {version, url} of the latest release, or null (no release yet / offline)
     */
    @Nullable
    public static String[] checkNow(Context context) {
        AppPrefs prefs = AppPrefs.instance(context);
        prefs.putLong(KEY_LAST, System.currentTimeMillis());
        HttpURLConnection connection = null;
        InputStream is = null;
        try {
            connection = (HttpURLConnection) new URL(API).openConnection();
            connection.setConnectTimeout(10_000);
            connection.setReadTimeout(10_000);
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            connection.setRequestProperty("User-Agent", "SmartTubeKids");
            if (connection.getResponseCode() != 200) {
                KidsPerf.log("update: no release (%d)", connection.getResponseCode());
                return null; // 404 = no release published yet
            }
            is = connection.getInputStream();
            String[] latest = parseRelease(Helpers.toString(is));
            if (latest != null) {
                prefs.putString(KEY_FOUND, latest[0] + "|" + latest[1]);
                KidsPerf.log("update: latest %s (this %s)", latest[0], currentVersion(context));
            }
            return latest;
        } catch (Exception e) {
            KidsPerf.log("update: check failed %s", e.getClass().getSimpleName());
            return null;
        } finally {
            FileHelpers.closeStream(is);
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    /**
     * GitHub "latest release" JSON: {version, page url}. Drafts/prereleases are ignored.
     */
    @Nullable
    public static String[] parseRelease(String json) {
        try {
            JSONObject root = new JSONObject(json);
            if (root.optBoolean("draft") || root.optBoolean("prerelease")) {
                return null;
            }
            String tag = root.optString("tag_name", "");
            String url = root.optString("html_url", "");
            JSONArray assets = root.optJSONArray("assets");
            if (tag.isEmpty() || !url.startsWith("https://github.com/" + REPO + "/")) {
                return null;
            }
            return new String[] {tag.startsWith("v") ? tag.substring(1) : tag, url, String.valueOf(assets != null ? assets.length() : 0)};
        } catch (Exception e) {
            return null;
        }
    }

    public static String currentVersion(Context context) {
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "0";
        }
    }

    /**
     * Compares "32.83-kids.2" style versions (upstream version first, then the kids release number)
     */
    public static int compare(String a, String b) {
        long[] va = parse(a);
        long[] vb = parse(b);
        for (int i = 0; i < Math.max(va.length, vb.length); i++) {
            long x = i < va.length ? va[i] : 0;
            long y = i < vb.length ? vb[i] : 0;
            if (x != y) {
                return x < y ? -1 : 1;
            }
        }
        return 0;
    }

    private static long[] parse(String version) {
        Matcher matcher = VERSION.matcher(version != null ? version : "");
        if (!matcher.find()) {
            return new long[0];
        }
        String[] parts = matcher.group(1).split("\\.");
        long[] result = new long[5];
        for (int i = 0; i < Math.min(4, parts.length); i++) {
            try {
                result[i] = Long.parseLong(parts[i]);
            } catch (NumberFormatException e) {
                result[i] = 0;
            }
        }
        result[4] = matcher.group(2) != null ? Long.parseLong(matcher.group(2)) : 0;
        return result;
    }
}
