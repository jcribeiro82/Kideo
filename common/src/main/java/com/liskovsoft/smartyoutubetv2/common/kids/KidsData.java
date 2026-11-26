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
    public static final String DEFAULT_HIGHLIGHT_KEYWORDS = ""; // the parent writes the keywords (none in the public build)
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

    private final Context mContext;

    private KidsData(Context context) {
        mContext = context;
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
     * Child's first name for friendly texts ("Olá, José!"). Stored only in the app preferences, never sent anywhere.
     */
    public String getChildName() {
        String demo = KidsDemo.childName(); // screenshots (debug builds): never saved
        if (demo != null) {
            return demo;
        }
        return mPrefs.getString("kids_child_name", "");
    }

    public void setChildName(String name) {
        mPrefs.putString("kids_child_name", name != null ? name.trim() : "");
    }

    /**
     * Name of the hero character used in texts and in the voice pack (neutral default)
     */
    public String getHeroName() {
        String demo = KidsDemo.heroName();
        if (demo != null) {
            return demo;
        }
        String name = mPrefs.getString("kids_hero_name", "");
        if (name == null || name.trim().isEmpty()) {
            com.liskovsoft.smartyoutubetv2.common.kids.packs.PackManager.Pack hero =
                    com.liskovsoft.smartyoutubetv2.common.kids.packs.PackManager.hero(mContext);
            return hero != null ? hero.manifest.displayName : getDefaultHeroName();
        }
        return name.trim();
    }

    public void setHeroName(String name) {
        mPrefs.putString("kids_hero_name", name != null ? name.trim() : "");
    }

    /**
     * How to say the child's name (spelling for the voice), default the name
     */
    public String getChildNameSay() {
        String say = mPrefs.getString("kids_child_name_say", "");
        return say == null || say.trim().isEmpty() ? getChildName() : say.trim();
    }

    public void setChildNameSay(String say) {
        mPrefs.putString("kids_child_name_say", say != null ? say.trim() : "");
    }

    /**
     * How to say the hero's name, default the hero pack's spoken name or the hero's name
     */
    public String getHeroNameSay() {
        String say = mPrefs.getString("kids_hero_name_say", "");
        if (say != null && !say.trim().isEmpty()) {
            return say.trim();
        }
        if (isDefaultHeroName()) {
            com.liskovsoft.smartyoutubetv2.common.kids.packs.PackManager.Pack hero =
                    com.liskovsoft.smartyoutubetv2.common.kids.packs.PackManager.hero(mContext);
            if (hero != null && hero.manifest.spokenName != null) {
                return hero.manifest.spokenName;
            }
        }
        return getHeroName();
    }

    public void setHeroNameSay(String say) {
        mPrefs.putString("kids_hero_name_say", say != null ? say.trim() : "");
    }

    /**
     * The built-in hero's name in the app language ("Hero", "Herói"...)
     */
    public String getDefaultHeroName() {
        return mContext.getString(com.liskovsoft.smartyoutubetv2.common.R.string.kids_hero_default);
    }

    /**
     * The parent didn't rename the hero (the pre-made names library can be used)
     */
    public boolean isDefaultHeroName() {
        String name = mPrefs.getString("kids_hero_name", "");
        String say = mPrefs.getString("kids_hero_name_say", "");
        return (name == null || name.trim().isEmpty() || getDefaultHeroName().equals(name.trim())) && (say == null || say.trim().isEmpty());
    }

    /**
     * Live streams in the kids Home (off by default: endless, not cacheable)
     */
    public boolean isLiveAllowed() {
        return mPrefs.getBoolean("kids_show_live", false);
    }

    public void setLiveAllowed(boolean allowed) {
        mPrefs.putBoolean("kids_show_live", allowed);
    }

    /**
     * At the end of a video: play the next allowed video of the same row (off by default: back to the Home)
     */
    public boolean isContinueSameRowEnabled() {
        return mPrefs.getBoolean("kids_continue_row", false);
    }

    public void setContinueSameRowEnabled(boolean enabled) {
        mPrefs.putBoolean("kids_continue_row", enabled);
    }

    /**
     * "O herói fala": 0 = só o essencial, 1 = pouco, 2 = normal (default), 3 = muito (see KidsChatter)
     */
    public int getHeroTalkLevel() {
        return mPrefs.getInt("kids_hero_talk", 2);
    }

    public void setHeroTalkLevel(int level) {
        mPrefs.putInt("kids_hero_talk", level);
    }

    /**
     * Chatter lines already said today (never the same line twice in a day)
     */
    public boolean isChatterUsedToday(String key) {
        return today().equals(mPrefs.getString("kids_chatter_day", ""))
                && ("," + mPrefs.getString("kids_chatter_used", "") + ",").contains("," + key + ",");
    }

    public void markChatterUsedToday(String key) {
        String used = today().equals(mPrefs.getString("kids_chatter_day", "")) ? mPrefs.getString("kids_chatter_used", "") : "";
        mPrefs.putString("kids_chatter_day", today());
        mPrefs.putString("kids_chatter_used", used.isEmpty() ? key : used + "," + key);
    }

    /**
     * Video cache + offline mode (off by default; the user is responsible for complying with YouTube's terms)
     */
    public boolean isVideoCacheEnabled() {
        return mPrefs.getBoolean("kids_video_cache", false);
    }

    public void setVideoCacheEnabled(boolean enabled) {
        mPrefs.putBoolean("kids_video_cache", enabled);
    }

    /**
     * "Arranque rÃ¡pido": player data from a client with direct URLs first (faster on old devices) and prefetch of
     * the likely next videos. On by default; the normal clients are the fallback.
     */
    public boolean isFastStartEnabled() {
        return mPrefs.getBoolean("kids_fast_start", true);
    }

    public void setFastStartEnabled(boolean enabled) {
        mPrefs.putBoolean("kids_fast_start", enabled);
    }

    /**
     * Complete partially saved videos in the background (Wi-Fi, charging, screen off). Off by default.
     */
    public boolean isBackgroundCompleteEnabled() {
        return mPrefs.getBoolean("kids_bg_complete", false);
    }

    public void setBackgroundCompleteEnabled(boolean enabled) {
        mPrefs.putBoolean("kids_bg_complete", enabled);
    }

    /**
     * Cache size in MB (default 1.5 GB)
     */
    public int getVideoCacheSizeMb() {
        return mPrefs.getInt("kids_video_cache_mb", 1536);
    }

    public void setVideoCacheSizeMb(int mb) {
        mPrefs.putInt("kids_video_cache_mb", mb);
    }

    // Screen time ("Tempo de ecrã") and breaks ("Pausas")

    /**
     * Daily playback limit in minutes, 0 = off (default 45)
     */
    public int getDailyLimitMin() {
        return mPrefs.getInt("kids_daily_limit", 45);
    }

    public void setDailyLimitMin(int minutes) {
        mPrefs.putInt("kids_daily_limit", minutes);
    }

    public boolean isBedtimeEnabled() {
        return mPrefs.getBoolean("kids_bedtime", false);
    }

    public void setBedtimeEnabled(boolean enabled) {
        mPrefs.putBoolean("kids_bedtime", enabled);
    }

    /**
     * Minutes from midnight (default 20:30)
     */
    public int getBedtimeStart() {
        return mPrefs.getInt("kids_bedtime_start", 20 * 60 + 30);
    }

    public void setBedtimeStart(int minutes) {
        mPrefs.putInt("kids_bedtime_start", minutes);
    }

    /**
     * Minutes from midnight (default 07:30)
     */
    public int getBedtimeEnd() {
        return mPrefs.getInt("kids_bedtime_end", 7 * 60 + 30);
    }

    public void setBedtimeEnd(int minutes) {
        mPrefs.putInt("kids_bedtime_end", minutes);
    }

    /**
     * Break after N videos in a row, 0 = off (default 3)
     */
    public int getBreakEveryVideos() {
        return mPrefs.getInt("kids_break_videos", 0); // off by default: breaks are time-based
    }

    public void setBreakEveryVideos(int videos) {
        mPrefs.putInt("kids_break_videos", videos);
    }

    /**
     * Break after N minutes of watching, 0 = off (default 20)
     */
    public int getBreakEveryMinutes() {
        return mPrefs.getInt("kids_break_minutes", 20);
    }

    public void setBreakEveryMinutes(int minutes) {
        mPrefs.putInt("kids_break_minutes", minutes);
    }

    /**
     * Break duration in seconds (default 60)
     */
    public int getBreakDurationSec() {
        return mPrefs.getInt("kids_break_duration", 60);
    }

    public void setBreakDurationSec(int seconds) {
        mPrefs.putInt("kids_break_duration", seconds);
    }

    /**
     * Today's counters (reset at midnight, persisted across restarts and reboots)
     */
    private void checkDay() {
        KidsDayCounters.rollIfNewDay(mDayStore, today());
    }

    /**
     * Local date (device time zone), the same everywhere for the daily counters
     */
    public static String today() {
        return new java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.ROOT).format(new java.util.Date());
    }

    private final KidsDayCounters.Store mDayStore = new KidsDayCounters.Store() {
        @Override
        public String getString(String key, String defValue) {
            return mPrefs.getString(key, defValue);
        }

        @Override
        public void putString(String key, String value) {
            mPrefs.putString(key, value);
        }

        @Override
        public long getLong(String key, long defValue) {
            return mPrefs.getLong(key, defValue);
        }

        @Override
        public void putLong(String key, long value) {
            mPrefs.putLong(key, value);
        }

        @Override
        public boolean getBoolean(String key, boolean defValue) {
            return mPrefs.getBoolean(key, defValue);
        }

        @Override
        public void putBoolean(String key, boolean value) {
            mPrefs.putBoolean(key, value);
        }
    };

    public long getWatchedMsToday() {
        checkDay();
        return mPrefs.getLong("kids_watched_ms", 0);
    }

    public void addWatchedMs(long ms) {
        checkDay();
        mPrefs.putLong("kids_watched_ms", mPrefs.getLong("kids_watched_ms", 0) + ms);
        mPrefs.putLong("kids_since_break_ms", mPrefs.getLong("kids_since_break_ms", 0) + ms);
        mPrefs.putLong("kids_since_quiz_ms", mPrefs.getLong("kids_since_quiz_ms", 0) + ms);
    }

    /**
     * Real playback time since the last challenge
     */
    public long getMsSinceQuiz() {
        return mPrefs.getLong("kids_since_quiz_ms", 0);
    }

    public void resetQuizTimer() {
        mPrefs.putLong("kids_since_quiz_ms", 0);
    }

    public long getExtraMsToday() {
        checkDay();
        return mPrefs.getLong("kids_extra_ms", 0);
    }

    public void addExtraMsToday(long ms) {
        checkDay();
        mPrefs.putLong("kids_extra_ms", mPrefs.getLong("kids_extra_ms", 0) + ms);
        mPrefs.putBoolean("kids_warned_today", false);
    }

    public boolean isUnlimitedToday() {
        checkDay();
        return mPrefs.getBoolean("kids_unlimited_today", false);
    }

    public void setUnlimitedToday() {
        checkDay();
        mPrefs.putBoolean("kids_unlimited_today", true);
    }

    public boolean isWarnedToday() {
        checkDay();
        return mPrefs.getBoolean("kids_warned_today", false);
    }

    public void setWarnedToday() {
        mPrefs.putBoolean("kids_warned_today", true);
    }

    public long getMsSinceBreak() {
        return mPrefs.getLong("kids_since_break_ms", 0);
    }

    public int getVideosSinceBreak() {
        return mPrefs.getInt("kids_since_break_videos", 0);
    }

    public void incVideosSinceBreak() {
        mPrefs.putInt("kids_since_break_videos", getVideosSinceBreak() + 1);
    }

    public void resetBreakCounters() {
        mPrefs.putInt("kids_since_break_videos", 0);
        mPrefs.putLong("kids_since_break_ms", 0);
    }

    // Learning challenge before the next video ("Desafio")
    public static final int QUIZ_ONLY_AUTOPLAY = 0;
    /**
     * Challenge frequency by playback time only (the default; see {@link #getQuizEveryMinutes()})
     */
    public static final int QUIZ_BY_TIME = -1;
    public static final String QUIZ_COUNT = "count";
    public static final String QUIZ_FINGERS = "fingers";
    public static final String QUIZ_DOMINO = "domino";
    public static final String QUIZ_NUMBERS = "numbers";
    public static final String QUIZ_MORE = "more";
    public static final String QUIZ_LETTERS = "letters";
    public static final String QUIZ_COLOURS = "colours";
    public static final String QUIZ_SHAPES = "shapes";
    public static final String QUIZ_ANIMALS = "animals";
    public static final String QUIZ_SHADOWS = "shadows";
    public static final String QUIZ_SIZES = "sizes";
    public static final String[] QUIZ_CATEGORIES = {QUIZ_COUNT, QUIZ_FINGERS, QUIZ_DOMINO, QUIZ_NUMBERS, QUIZ_MORE,
            QUIZ_LETTERS, QUIZ_COLOURS, QUIZ_SHAPES, QUIZ_ANIMALS, QUIZ_SHADOWS, QUIZ_SIZES};

    public boolean isQuizEnabled() {
        return mPrefs.getBoolean("kids_quiz", true);
    }

    public void setQuizEnabled(boolean enabled) {
        mPrefs.putBoolean("kids_quiz", enabled);
    }

    /**
     * {@link #QUIZ_BY_TIME} (default), every N counted videos (1, 2, 3) or {@link #QUIZ_ONLY_AUTOPLAY}
     */
    public int getQuizFrequency() {
        return mPrefs.getInt("kids_quiz_frequency", QUIZ_BY_TIME);
    }

    /**
     * Challenge at most once per N minutes of real playback (5, 10 default, 15, 20; 0 = never by time)
     */
    public int getQuizEveryMinutes() {
        return mPrefs.getInt("kids_quiz_every_min", 10);
    }

    public void setQuizEveryMinutes(int minutes) {
        mPrefs.putInt("kids_quiz_every_min", minutes);
    }

    /**
     * Once: count-based limits of older versions -> the time-based defaults, unless the parent changed them
     * (a stored value different from the old default)
     */
    void migrateToTimeBasedLimits() {
        if (mPrefs.getBoolean("kids_limits_v2", false)) {
            return;
        }
        if (mPrefs.getInt("kids_break_videos", 3) == 3) { // old default (or never set)
            mPrefs.putInt("kids_break_videos", 0);
        }
        if (mPrefs.getInt("kids_quiz_frequency", 2) == 2) { // old default (or never set)
            mPrefs.putInt("kids_quiz_frequency", QUIZ_BY_TIME);
        }
        mPrefs.putBoolean("kids_limits_v2", true);
    }

    public void setQuizFrequency(int frequency) {
        mPrefs.putInt("kids_quiz_frequency", frequency);
    }

    /**
     * Biggest number in the questions: 5 (default), 10 or 20
     */
    public int getQuizMaxNumber() {
        return mPrefs.getInt("kids_quiz_max_number", 5);
    }

    public void setQuizMaxNumber(int max) {
        mPrefs.putInt("kids_quiz_max_number", max);
    }

    /**
     * 'Reverse' questions (given a number, pick the hand/tile/group): off by default
     */
    public boolean isQuizReverseEnabled() {
        return mPrefs.getBoolean("kids_quiz_reverse", false);
    }

    public void setQuizReverseEnabled(boolean enabled) {
        mPrefs.putBoolean("kids_quiz_reverse", enabled);
    }

    /**
     * Counting questions: the hero counts the objects with the child before the first answer (off by default:
     * he always counts after a wrong answer)
     */
    public boolean isQuizDemoEnabled() {
        return mPrefs.getBoolean("kids_quiz_demo", false);
    }

    public void setQuizDemoEnabled(boolean enabled) {
        mPrefs.putBoolean("kids_quiz_demo", enabled);
    }

    /**
     * Adaptive difficulty: the biggest number moves up after 5 right answers in a row (first try) and down after
     * 2 missed questions in a row, between 3 and the parent's maximum. On by default.
     */
    public boolean isQuizAdaptive() {
        return mPrefs.getBoolean("kids_quiz_adaptive", true);
    }

    public void setQuizAdaptive(boolean adaptive) {
        mPrefs.putBoolean("kids_quiz_adaptive", adaptive);
    }

    private static final int[] QUIZ_LEVELS = {3, 5, 10, 20};

    /**
     * The biggest number used now (the parent's maximum, or the adaptive level)
     */
    public int getQuizEffectiveMax() {
        int parentMax = getQuizMaxNumber();
        if (!isQuizAdaptive()) {
            return parentMax;
        }
        int level = Math.min(mPrefs.getInt("kids_quiz_level", Math.min(5, parentMax)), parentMax);
        return Math.max(3, level);
    }

    /**
     * @param firstTry right on the first try; {@code false} = a missed question (answer shown or several tries)
     */
    public void onQuizResult(boolean firstTry) {
        if (!isQuizAdaptive()) {
            return;
        }
        int streak = mPrefs.getInt("kids_quiz_streak", 0);
        int misses = mPrefs.getInt("kids_quiz_misses", 0);
        int level = getQuizEffectiveMax();
        if (firstTry) {
            streak++;
            misses = 0;
        } else {
            misses++;
            streak = 0;
        }
        int index = 0;
        for (int i = 0; i < QUIZ_LEVELS.length; i++) {
            if (QUIZ_LEVELS[i] <= level) {
                index = i;
            }
        }
        if (streak >= 5 && index + 1 < QUIZ_LEVELS.length && QUIZ_LEVELS[index + 1] <= getQuizMaxNumber()) {
            level = QUIZ_LEVELS[index + 1];
            streak = 0;
        } else if (misses >= 2 && index > 0) {
            level = QUIZ_LEVELS[index - 1];
            misses = 0;
        }
        mPrefs.putInt("kids_quiz_streak", streak);
        mPrefs.putInt("kids_quiz_misses", misses);
        mPrefs.putInt("kids_quiz_level", level);
    }

    public boolean isQuizCategoryEnabled(String category) {
        // Default: forward counting questions only (count what you see, pick the number)
        boolean defaultValue = QUIZ_COUNT.equals(category) || QUIZ_FINGERS.equals(category) || QUIZ_DOMINO.equals(category)
                || QUIZ_ANIMALS.equals(category) || QUIZ_SHADOWS.equals(category) || QUIZ_SIZES.equals(category); // no reading needed
        return mPrefs.getBoolean("kids_quiz_cat_" + category, defaultValue);
    }

    public void setQuizCategoryEnabled(String category, boolean enabled) {
        mPrefs.putBoolean("kids_quiz_cat_" + category, enabled);
    }

    /**
     * Playful animations (quiz celebration, hints)
     */
    public boolean isFunAnimationsEnabled() {
        return mPrefs.getBoolean("kids_fun_animations", true);
    }

    public void setFunAnimationsEnabled(boolean enabled) {
        mPrefs.putBoolean("kids_fun_animations", enabled);
    }

    /**
     * Tiny synthesised sound effects (balloon pop, confetti, quiz right/wrong). The hero voice has its own toggle.
     */
    public boolean isSoundsEnabled() {
        return mPrefs.getBoolean("kids_sfx", true);
    }

    public void setSoundsEnabled(boolean enabled) {
        mPrefs.putBoolean("kids_sfx", enabled);
    }

    /**
     * Heart on the cards / player and the 'Favoritos' row
     */
    public boolean isFavoritesEnabled() {
        return mPrefs.getBoolean("kids_favorites", true);
    }

    public void setFavoritesEnabled(boolean enabled) {
        mPrefs.putBoolean("kids_favorites", enabled);
    }

    /**
     * Once a day surprises (hero wave on the Home, confetti on the first video)
     * @return true the first time it's called today for this key
     */
    public boolean takeFirstToday(String key) {
        String today = new java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.ROOT).format(new java.util.Date());
        String prefKey = "kids_first_" + key;
        if (today.equals(mPrefs.getString(prefKey, ""))) {
            return false;
        }
        mPrefs.putString(prefKey, today);
        return true;
    }

    /**
     * Android text-to-speech when a recorded clip is missing - only with a real pt-PT voice. Off by default
     * (otherwise silent: the hero's movements and the pictograms still show what to do).
     */
    public boolean isSystemVoiceEnabled() {
        return mPrefs.getBoolean("kids_system_voice", false);
    }

    public void setSystemVoiceEnabled(boolean enabled) {
        mPrefs.putBoolean("kids_system_voice", enabled);
    }

    /**
     * Spoken questions (Android text-to-speech, pt-PT voice when available)
     */
    public boolean isSpeechEnabled() {
        return mPrefs.getBoolean("kids_speech", true);
    }

    public void setSpeechEnabled(boolean enabled) {
        mPrefs.putBoolean("kids_speech", enabled);
    }

    /**
     * Videos started today (shown as a small sticker, no streaks)
     */
    public int incVideosToday() {
        String today = new java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.ROOT).format(new java.util.Date());
        int count = today.equals(mPrefs.getString("kids_videos_day", "")) ? mPrefs.getInt("kids_videos_today", 0) : 0;
        count++;
        mPrefs.putString("kids_videos_day", today);
        mPrefs.putInt("kids_videos_today", count);
        return count;
    }

    public int getVideosToday() {
        String today = new java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.ROOT).format(new java.util.Date());
        return today.equals(mPrefs.getString("kids_videos_day", "")) ? mPrefs.getInt("kids_videos_today", 0) : 0;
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
