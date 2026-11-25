package com.liskovsoft.smartyoutubetv2.common.kids;

import android.annotation.SuppressLint;
import android.content.Context;

import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * SmartTubeKids parent settings.<br/>
 * Active only in the kids build (see <code>R.bool.kids_build</code>), so regular SmartTube builds aren't affected.
 */
public class KidsData {
    public static final int MODE_OFF = 0;
    public static final int MODE_STRICT = 1;
    public static final int MODE_BALANCED = 2;
    public static final int UNKNOWN_BLOCK = 0;
    public static final int UNKNOWN_ALLOW_IF_LANGUAGE_OK = 1;
    public static final int SEARCH_HIDDEN = 0;
    public static final int SEARCH_FILTERED = 1;
    public static final String LANG_PT_PT = "pt-PT";
    public static final String LANG_PT_BR = "pt-BR";
    /**
     * Languages the parent can pick from
     */
    public static final String[] SUPPORTED_LANGUAGES = {LANG_PT_PT, LANG_PT_BR, "en", "es", "fr", "de", "it"};
    private static final String KEY_MODE = "kids_mode";
    private static final String KEY_LANGUAGES = "kids_languages";
    private static final String KEY_UNKNOWN = "kids_unknown_action";
    private static final String KEY_FORCE_LOCALE = "kids_force_locale";
    private static final String KEY_SEARCH = "kids_search_mode";
    private static final String KEY_INITIALIZED = "kids_initialized";
    private static final String KEY_LOCK_ON_START = "kids_lock_on_start";
    private static final String KEY_HIGHLIGHTS = "kids_highlights";
    private static final String KEY_HIGHLIGHT_KEYWORDS = "kids_highlight_keywords";
    public static final String DEFAULT_HIGHLIGHT_KEYWORDS = "Spidey";
    @SuppressLint("StaticFieldLeak")
    private static KidsData sInstance;
    private final AppPrefs mPrefs;
    private final boolean mIsKidsBuild;
    private int mMode;
    private final Set<String> mLanguages = new LinkedHashSet<>();
    private int mUnknownAction;
    private boolean mIsLocaleForced;
    private int mSearchMode;
    private long mPausedUntilMs;

    private KidsData(Context context) {
        mPrefs = AppPrefs.instance(context);
        mIsKidsBuild = context.getResources().getBoolean(R.bool.kids_build);
        restoreState();
    }

    public static KidsData instance(Context context) {
        if (sInstance == null) {
            sInstance = new KidsData(context.getApplicationContext());
        }

        return sInstance;
    }

    public boolean isKidsBuild() {
        return mIsKidsBuild;
    }

    /**
     * The filter is applied right now (kids build, mode isn't off, not paused by the parent)
     */
    public boolean isFilterActive() {
        return mIsKidsBuild && mMode != MODE_OFF && !isPaused();
    }

    public int getMode() {
        return mMode;
    }

    public void setMode(int mode) {
        mMode = mode;
        mPrefs.putInt(KEY_MODE, mode);
    }

    public Set<String> getLanguages() {
        return Collections.unmodifiableSet(mLanguages);
    }

    public boolean isLanguageAllowed(String lang) {
        return mLanguages.contains(lang);
    }

    public void setLanguageAllowed(String lang, boolean allowed) {
        if (allowed) {
            mLanguages.add(lang);
        } else {
            mLanguages.remove(lang);
        }
        persistLanguages();
    }

    public int getUnknownAction() {
        return mUnknownAction;
    }

    public void setUnknownAction(int action) {
        mUnknownAction = action;
        mPrefs.putInt(KEY_UNKNOWN, action);
    }

    public boolean isLocaleForced() {
        return mIsKidsBuild && mIsLocaleForced;
    }

    public void setLocaleForced(boolean forced) {
        mIsLocaleForced = forced;
        mPrefs.putBoolean(KEY_FORCE_LOCALE, forced);
    }

    public int getSearchMode() {
        return mSearchMode;
    }

    public void setSearchMode(int mode) {
        mSearchMode = mode;
        mPrefs.putInt(KEY_SEARCH, mode);
    }

    /**
     * 'Destaques' row at the top of the kids Home
     */
    public boolean isHighlightsEnabled() {
        return mPrefs.getBoolean(KEY_HIGHLIGHTS, true);
    }

    public void setHighlightsEnabled(boolean enabled) {
        mPrefs.putBoolean(KEY_HIGHLIGHTS, enabled);
    }

    /**
     * Comma separated title keywords for the 'Destaques' row
     */
    public String getHighlightKeywords() {
        return mPrefs.getString(KEY_HIGHLIGHT_KEYWORDS, DEFAULT_HIGHLIGHT_KEYWORDS);
    }

    public void setHighlightKeywords(String keywords) {
        mPrefs.putString(KEY_HIGHLIGHT_KEYWORDS, keywords != null ? keywords.trim() : "");
    }

    /**
     * Locked mode (lock task / screen pinning) when the app starts
     */
    public boolean isLockOnStartEnabled() {
        return mPrefs.getBoolean(KEY_LOCK_ON_START, false);
    }

    public void setLockOnStartEnabled(boolean enabled) {
        mPrefs.putBoolean(KEY_LOCK_ON_START, enabled);
    }

    public boolean isInitialized() {
        return mPrefs.getBoolean(KEY_INITIALIZED, false);
    }

    public void setInitialized() {
        mPrefs.putBoolean(KEY_INITIALIZED, true);
    }

    /**
     * Temporarily disable the filter (parent only, not persisted)
     */
    public void pause(long durationMs) {
        mPausedUntilMs = durationMs > 0 ? System.currentTimeMillis() + durationMs : 0;
    }

    public boolean isPaused() {
        return mPausedUntilMs > System.currentTimeMillis();
    }

    public long getPausedUntilMs() {
        return mPausedUntilMs;
    }

    private void restoreState() {
        mMode = mPrefs.getInt(KEY_MODE, MODE_STRICT);
        mUnknownAction = mPrefs.getInt(KEY_UNKNOWN, UNKNOWN_BLOCK);
        mIsLocaleForced = mPrefs.getBoolean(KEY_FORCE_LOCALE, true);
        mSearchMode = mPrefs.getInt(KEY_SEARCH, SEARCH_HIDDEN);
        String languages = mPrefs.getString(KEY_LANGUAGES, LANG_PT_PT);
        mLanguages.clear();
        if (languages != null && !languages.isEmpty()) {
            mLanguages.addAll(Arrays.asList(languages.split(",")));
        }
    }

    private void persistLanguages() {
        StringBuilder result = new StringBuilder();
        for (String lang : mLanguages) {
            if (result.length() > 0) {
                result.append(",");
            }
            result.append(lang);
        }
        mPrefs.putString(KEY_LANGUAGES, result.toString());
    }
}
