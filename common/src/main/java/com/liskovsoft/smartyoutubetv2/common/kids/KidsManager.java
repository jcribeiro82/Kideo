package com.liskovsoft.smartyoutubetv2.common.kids;

import android.content.Context;
import android.os.Environment;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.Pair;

import androidx.annotation.Nullable;

import com.liskovsoft.googlecommon.common.locale.LocaleManager;
import com.liskovsoft.mediaserviceinterfaces.ContentService;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.sharedutils.helpers.FileHelpers;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.sharedutils.locale.LocaleUpdater;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.sharedutils.rx.RxHelper;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SimpleMediaItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerConstants;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.service.SidebarService;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.settings.GeneralSettingsPresenter;
import com.liskovsoft.smartyoutubetv2.common.misc.AppDataSourceManager;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.ExoFormatItem;
import com.liskovsoft.smartyoutubetv2.common.kids.cache.KidsPrefetch;
import com.liskovsoft.smartyoutubetv2.common.kids.cache.KidsVideoCache;
import com.liskovsoft.smartyoutubetv2.common.kids.cache.KidsVideoStats;
import com.liskovsoft.smartyoutubetv2.common.kids.fun.KidsFun;
import com.liskovsoft.smartyoutubetv2.common.kids.voice.KidsVoice;
import com.liskovsoft.smartyoutubetv2.common.prefs.AllowedChannelData;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.prefs.MainUIData;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerTweaksData;
import com.liskovsoft.smartyoutubetv2.common.prefs.RemoteControlData;
import com.liskovsoft.smartyoutubetv2.common.prefs.SponsorBlockData;
import com.liskovsoft.smartyoutubetv2.common.utils.SimpleEditDialog;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import io.reactivex.Observable;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.schedulers.Schedulers;

/**
 * SmartTubeKids glue: first run defaults, forced locale, kids Home feed, parent PIN, allow-list files.
 */
public final class KidsManager {
    private static final String TAG = KidsManager.class.getSimpleName();
    public static final String KIDS_LANG = "pt_PT";
    public static final String KIDS_COUNTRY = "PT";
    public static final String ALLOW_LIST_FILE_NAME = "kideo_canais.txt";
    private static final String OLD_ALLOW_LIST_FILE_NAME = "smarttubekids_canais.txt"; // earlier builds (read only)
    public static final long PAUSE_DURATION_MS = 30 * 60 * 1_000;
    private static final String KEY_KIDS_UI_V1 = "kids_ui_v1";
    private static final String KEY_KIDS_UI_V2 = "kids_ui_v2";
    private static final String KEY_KIDS_UI_V3 = "kids_ui_v3";
    // Row label for channels without dialogue (clapper board emoji)
    private static final String WORDLESS_PREFIX = ""; // emoji not available on all Android 5 devices
    private static final String KEY_SEED_SEEN = "kids_seed_seen";
    private static final long HOME_CACHE_TTL_MS = 3 * 60 * 60 * 1_000; // stale-while-revalidate
    private static final int HOME_FETCH_CONCURRENCY = 3;
    private static boolean sGreeted;
    private static KidsVoice sGreetingVoice;
    private static final int CHANNELS_PER_SECTION_NOW = 3;
    private static final int MAX_SECTION_ITEMS = 40;
    private static final String OTHERS_SECTION = "Outros canais";
    // Glide default disk cache dir (InternalCacheDiskCacheFactory)
    public static final String THUMBNAIL_CACHE_DIR = "image_manager_disk_cache";
    private static final AtomicBoolean sRefreshRunning = new AtomicBoolean();
    private static final int MIN_ROW_VIDEOS = 8;
    private static boolean sShowLive;
    private static volatile boolean sOffline;

    private KidsManager() {
    }

    /**
     * Offline Home: one row with the fully cached videos, most watched first
     */
    private static List<MediaGroup> createOfflineRows(Context context) {
        List<MediaItem> items = new ArrayList<>();
        File thumbs = new File(new File(context.getFilesDir(), "kids_home"), "thumbs");
        for (KidsVideoStats.Stat stat : KidsVideoCache.getOfflineVideos(context)) {
            Video video = new Video();
            video.videoId = stat.videoId;
            video.title = stat.title;
            video.author = stat.author;
            video.channelId = stat.channelId;
            File thumb = new File(thumbs, stat.videoId + ".jpg");
            video.cardImageUrl = thumb.length() > 0 ? thumb.getAbsolutePath() : stat.thumbUrl;
            KidsContentFilter.rememberAllowed(stat.videoId);
            items.add(SimpleMediaItem.from(video));
        }
        List<MediaGroup> rows = new ArrayList<>();
        rows.add(new KidsChannelGroup(items, context.getString(items.isEmpty() ? R.string.kids_offline_empty : R.string.kids_offline_title), null));
        return rows;
    }

    /**
     * Home shows the saved videos only (no internet)
     */
    public static boolean isOffline() {
        return sOffline;
    }

    /**
     * Back online after an offline Home: reload the normal Home
     */
    private static void registerConnectivityReceiver(Context context) {
        android.content.BroadcastReceiver receiver = new android.content.BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, android.content.Intent intent) {
                if (sOffline && KidsVideoCache.isOnline(ctx)) {
                    KidsPerf.log("Home: back online, reloading");
                    sOffline = false;
                    com.liskovsoft.smartyoutubetv2.common.app.presenters.BrowsePresenter.instance(ctx).refresh();
                }
            }
        };
        context.getApplicationContext().registerReceiver(receiver,
                new android.content.IntentFilter(android.net.ConnectivityManager.CONNECTIVITY_ACTION));
    }

    /**
     * Call on app start, before any network request.
     */
    public static void init(Context context) {
        KidsData data = KidsData.instance(context);

        if (!data.isKidsBuild()) {
            return;
        }

        KidsPerf.onAppStart(context);
        applyPacks(context);
        com.liskovsoft.smartyoutubetv2.common.kids.voice.KidsNameVoice.retryIfNeeded(context); // names changed / last run offline
        registerConnectivityReceiver(context);
        KidsVideoCache.applyClientOption(context);
        Context cacheContext = context.getApplicationContext();
        com.liskovsoft.smartyoutubetv2.common.kids.cache.KidsBackgroundComplete.apply(cacheContext);
        Schedulers.io().scheduleDirect(() -> KidsVideoCache.logState(cacheContext));
        registerTrimMemory(context);
        File thumbnailCache = new File(context.getCacheDir(), THUMBNAIL_CACHE_DIR);
        Schedulers.io().scheduleDirect(() ->
                KidsPerf.log("thumbnail disk cache: %d KB", KidsPerf.dirSize(thumbnailCache) / 1024));
        Schedulers.io().scheduleDirect(() -> KidsHomeCache.pruneThumbnails(context.getApplicationContext()));

        KidsTheme.migrate(context, data.isInitialized()); // existing installs keep the web hero
        if (!data.isInitialized()) {
            applyFirstRunDefaults(context);
            data.setInitialized();
            KidsSetup.markPending(context); // new install: country/language and names on the first Home
        }
        data.migrateToTimeBasedLimits(); // once: breaks and challenges by playback time

        // Bundled allow-list: new seed channels are merged on app updates
        mergeSeedAllowList(context);

        AppPrefs prefs = AppPrefs.instance(context);
        if (!prefs.getBoolean(KEY_KIDS_UI_V1, false)) {
            applyKidsUiDefaults(context);
            prefs.putBoolean(KEY_KIDS_UI_V1, true);
        }

        if (!prefs.getBoolean(KEY_KIDS_UI_V3, false)) {
            applyKidsUiDefaultsV3(context);
            prefs.putBoolean(KEY_KIDS_UI_V3, true);
        }

        if (!prefs.getBoolean(KEY_KIDS_UI_V2, false)) {
            applyKidsUiDefaultsV2(context);
            prefs.putBoolean(KEY_KIDS_UI_V2, true);
        }

        if (data.isLocaleForced()) {
            forceLocale(context);
        }

        if (data.isFilterActive()) {
            // No casting/remote control in kids mode
            RemoteControlData remoteControlData = RemoteControlData.instance(context);
            if (remoteControlData.isRemoteListeningEnabled()) {
                remoteControlData.enableDeviceLink(false);
                remoteControlData.enableDial(false);
            }
        }
    }

    /**
     * 1 GB devices: free what can be rebuilt when Android asks for memory (Glide trims itself)
     */
    private static void registerTrimMemory(Context context) {
        context.getApplicationContext().registerComponentCallbacks(new android.content.ComponentCallbacks2() {
            @Override
            public void onTrimMemory(int level) {
                if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
                        || level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
                        || level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) {
                    com.liskovsoft.smartyoutubetv2.common.kids.fun.KidsSfx.release();
                }
                if (level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
                        || level >= android.content.ComponentCallbacks2.TRIM_MEMORY_MODERATE) {
                    KidsPerf.log("memory: trim level %d", level);
                }
            }

            @Override
            public void onConfigurationChanged(android.content.res.Configuration newConfig) {
            }

            @Override
            public void onLowMemory() {
                com.liskovsoft.smartyoutubetv2.common.kids.fun.KidsSfx.release();
                KidsPerf.log("memory: low memory");
            }
        });
    }

    /**
     * The active hero/country packs: hero palette, language markers, quiz words (call again after a change)
     */
    public static void applyPacks(Context context) {
        com.liskovsoft.smartyoutubetv2.common.kids.packs.PackManager.Pack hero =
                com.liskovsoft.smartyoutubetv2.common.kids.packs.PackManager.hero(context);
        com.liskovsoft.smartyoutubetv2.common.kids.hero.KidsHeroPainter.setPalette(
                hero != null ? hero.manifest.palette.get("primary") : null,
                hero != null ? hero.manifest.palette.get("secondary") : null,
                hero != null ? hero.manifest.palette.get("accent") : null);
        com.liskovsoft.smartyoutubetv2.common.kids.packs.PackManager.Pack country =
                com.liskovsoft.smartyoutubetv2.common.kids.packs.PackManager.country(context);
        InputStream languageIs = null;
        try { // language guess words, variant markers, section keywords: built-in + the pack's language.json
            languageIs = context.getResources().openRawResource(R.raw.kids_language);
            KidsLanguageDetector.load(Helpers.toString(languageIs), country != null ? country.readText(country.manifest.language) : null,
                    country != null ? country.manifest.locale : null);
        } catch (Exception e) {
            Log.e(TAG, "Language data: %s", e.getMessage());
        } finally {
            FileHelpers.closeStream(languageIs);
        }
        String quiz = country != null ? country.readText(country.manifest.quiz) : null;
        try { // the pack's quiz words, else the built-in ones (loaded when first needed)
            com.liskovsoft.smartyoutubetv2.common.kids.quiz.KidsQuestion.setContent(
                    quiz != null ? com.liskovsoft.smartyoutubetv2.common.kids.quiz.KidsQuizContent.parse(quiz) : null);
        } catch (IllegalArgumentException e) {
            Log.e(TAG, "Pack quiz.json: %s", e.getMessage());
            com.liskovsoft.smartyoutubetv2.common.kids.quiz.KidsQuestion.setContent(null);
        }
    }

    public static boolean isStrictHomeEnabled(Context context) {
        KidsData data = KidsData.instance(context);
        return data.isKidsBuild() && data.getMode() == KidsData.MODE_STRICT;
    }

    /**
     * Kids Home: one row per SECTION of the allow-list ('# Canções e cantigas' headers in the seed), mixing the newest
     * videos of the section's channels (round-robin), 'Destaques' first, concerts towards the end.<br/>
     * Fast and gentle on a 1 GB device:
     * <ul>
     *     <li>rows are built from the per channel disk cache and shown immediately (stale channels refreshed in the
     *     background for the next opening)</li>
     *     <li>sections without any saved channel fetch only a few channels now (3 sections at a time) and the rest
     *     in the background</li>
     * </ul>
     */
    public static Observable<List<MediaGroup>> getHomeRowsObserve(Context context) {
        Context appContext = context.getApplicationContext();
        return Observable.<List<MediaGroup>>defer(() -> {
            sShowLive = KidsData.instance(appContext).isLiveAllowed(); // live streams hidden by default
            if (KidsVideoCache.isEnabled(appContext) && !KidsVideoCache.isOnline(appContext)) {
                sOffline = true;
                KidsPerf.log("Home: offline, %d saved videos", KidsVideoCache.getFullyCachedCount(appContext));
                return Observable.just(createOfflineRows(appContext));
            }
            sOffline = false;
            long homeOpenMs = SystemClock.elapsedRealtime();
            int[] homeRows = {0};
            List<AllowedChannelData.Entry> enabled = AllowedChannelData.instance(appContext).getEnabledEntries();
            // Bedtime routine: in the 30 min before bedtime only the calm channels ('calma' in the list), if any
            if (KidsScreenTime.isCalmTime(KidsData.instance(appContext))) {
                List<AllowedChannelData.Entry> calm = new ArrayList<>();
                for (AllowedChannelData.Entry entry : enabled) {
                    if (entry.calm) {
                        calm.add(entry);
                    }
                }
                if (!calm.isEmpty()) {
                    enabled = calm;
                    KidsPerf.log("Home: calm time, %d calm channels", calm.size());
                }
            }
            Map<String, List<AllowedChannelData.Entry>> sections = groupBySection(enabled);

            if (sections.isEmpty()) {
                return Observable.empty();
            }

            List<MediaGroup> firstBatch = new ArrayList<>();
            List<String> toFetch = new ArrayList<>();
            List<AllowedChannelData.Entry> background = new ArrayList<>();
            MediaGroup concerts = null;

            for (Map.Entry<String, List<AllowedChannelData.Entry>> section : sections.entrySet()) {
                List<List<MediaItem>> cached = new ArrayList<>();
                for (AllowedChannelData.Entry channel : section.getValue()) {
                    KidsHomeCache.Row row = KidsHomeCache.get(appContext, channel.channelId);
                    if (row != null && !row.items.isEmpty()) {
                        cached.add(row.items);
                        KidsHomeCache.backfillThumbnails(appContext, channel.channelId, row.items); // only the missing ones
                        if (System.currentTimeMillis() - row.timeMs > HOME_CACHE_TTL_MS) {
                            background.add(channel); // stale-while-revalidate
                        }
                    } else {
                        background.add(channel); // not saved yet: fetched later (or now, see below)
                    }
                }

                if (cached.isEmpty()) {
                    toFetch.add(section.getKey());
                } else {
                    MediaGroup row = createSectionRow(section.getKey(), section.getValue(), cached);
                    if (isConcerts(section.getKey())) {
                        concerts = row;
                    } else {
                        firstBatch.add(row);
                    }
                }
            }

            List<MediaGroup> head = new ArrayList<>();
            if (!firstBatch.isEmpty() || concerts != null) {
                List<MediaGroup> all = new ArrayList<>(firstBatch);
                if (concerts != null) {
                    all.add(concerts);
                }
                MediaGroup highlights = createHighlightsRow(appContext, all);
                if (highlights != null) {
                    head.add(highlights); // 'Destaques' at the top
                }
                head.addAll(firstBatch);
            }

            List<MediaGroup> fetchedRows = Collections.synchronizedList(new ArrayList<>());
            Set<String> fetchedNow = Collections.synchronizedSet(new HashSet<>());

            // 'Favoritos' right after 'Destaques' (or first, before anything is saved)
            List<MediaGroup> first = new ArrayList<>(head);
            MediaGroup favorites = KidsFavorites.createRow(appContext);
            if (favorites != null) {
                boolean afterHighlights = !first.isEmpty() && KidsStrings.get(appContext, R.string.kids_highlights).equals(first.get(0).getTitle());
                first.add(afterHighlights ? 1 : 0, favorites);
            }

            Observable<List<MediaGroup>> cachedObs = first.isEmpty() ? Observable.empty() : Observable.just(first);
            if (!first.isEmpty()) {
                KidsPrefetch.onHomeRows(appContext, first); // 'Destaques' and 'Favoritos' first videos
            }

            // Sections with nothing saved: a few channels now, concerts last
            List<String> fetchOrder = new ArrayList<>();
            String concertsKey = null;
            for (String key : toFetch) {
                if (isConcerts(key)) {
                    concertsKey = key;
                } else {
                    fetchOrder.add(key);
                }
            }
            if (concertsKey != null) {
                fetchOrder.add(concertsKey);
            }

            Observable<List<MediaGroup>> fetchedObs = Observable.fromIterable(fetchOrder)
                    .concatMapEager(key -> Observable.fromCallable(() -> {
                                List<AllowedChannelData.Entry> channels = sections.get(key);
                                List<List<MediaItem>> lists = new ArrayList<>();
                                for (int i = 0; i < channels.size() && i < CHANNELS_PER_SECTION_NOW; i++) {
                                    lists.add(fetchAndSave(appContext, channels.get(i)));
                                    fetchedNow.add(channels.get(i).channelId);
                                }
                                return createSectionRow(key, channels, lists);
                            })
                            .subscribeOn(Schedulers.io())
                            .onErrorResumeNext(Observable.empty()), HOME_FETCH_CONCURRENCY, 1)
                    .filter(row -> !row.isEmpty())
                    .doOnNext(fetchedRows::add)
                    .map(Collections::singletonList);

            MediaGroup concertsRow = concerts;
            Observable<List<MediaGroup>> tail = Observable.defer(() -> {
                List<MediaGroup> result = new ArrayList<>();
                if (concertsRow != null) {
                    result.add(concertsRow); // concerts towards the end
                }
                if (head.isEmpty()) { // first run: 'Destaques' after the rows
                    MediaGroup highlights = createHighlightsRow(appContext, fetchedRows);
                    if (highlights != null) {
                        result.add(highlights);
                    }
                }
                return result.isEmpty() ? Observable.empty() : Observable.just(result);
            });

            return Observable.concat(cachedObs, fetchedObs, tail)
                    .switchIfEmpty(Observable.defer(() -> { // every request failed: offline Home if there are saved videos
                        if (KidsVideoCache.isEnabled(appContext) && KidsVideoCache.getFullyCachedCount(appContext) > 0) {
                            sOffline = true;
                            KidsPerf.log("Home: requests failed, showing the saved videos");
                            return Observable.just(createOfflineRows(appContext));
                        }
                        return Observable.empty();
                    }))
                    .doOnNext(rows -> KidsPerf.onFirstRow(head.isEmpty() ? "network" : "disk cache"))
                    .doOnNext(rows -> greetOnce(appContext))
                    .doOnNext(rows -> {
                        if (homeRows[0] == 0) {
                            KidsPerf.log("Home open -> first rows shown: %d ms (%s)", SystemClock.elapsedRealtime() - homeOpenMs,
                                    head.isEmpty() ? "network" : "disk cache");
                        }
                        homeRows[0] += rows.size();
                    })
                    .doOnComplete(() -> KidsPerf.log("Home open -> complete: %d ms, %d rows",
                            SystemClock.elapsedRealtime() - homeOpenMs, homeRows[0]))
                    .doOnComplete(() -> {
                        List<AllowedChannelData.Entry> later = new ArrayList<>();
                        for (AllowedChannelData.Entry channel : background) {
                            if (!fetchedNow.contains(channel.channelId)) {
                                later.add(channel);
                            }
                        }
                        refreshInBackground(appContext, later);
                    });
        })
        .subscribeOn(Schedulers.io())
        .observeOn(AndroidSchedulers.mainThread());
    }

    /**
     * Sections in seed order; channels without a section (added by the parent) go to 'Outros canais'
     */
    private static Map<String, List<AllowedChannelData.Entry>> groupBySection(List<AllowedChannelData.Entry> channels) {
        Map<String, List<AllowedChannelData.Entry>> result = new LinkedHashMap<>();
        List<AllowedChannelData.Entry> others = new ArrayList<>();

        for (AllowedChannelData.Entry channel : channels) {
            if (channel.section == null) {
                others.add(channel);
                continue;
            }
            List<AllowedChannelData.Entry> list = result.get(channel.section);
            if (list == null) {
                list = new ArrayList<>();
                result.put(channel.section, list);
            }
            list.add(channel);
        }

        if (!others.isEmpty()) {
            result.put(OTHERS_SECTION, others);
        }

        return result;
    }

    private static boolean isConcerts(String section) {
        return section != null && section.toLowerCase(Locale.ROOT).contains("concertos");
    }

    /**
     * How much the child watches a video: plays (30 s or more) + completions/2, favourites +5
     */
    private static final KidsRowOrder.Info<MediaItem> sRowOrderInfo = new KidsRowOrder.Info<MediaItem>() {
        @Override
        public String videoId(MediaItem item) {
            return item.getVideoId();
        }

        @Override
        public String channelId(MediaItem item) {
            return item.getChannelId();
        }

        @Override
        public long publishedMs(MediaItem item) {
            return item.getPublishedDate();
        }

        @Override
        public double watchScore(MediaItem item) {
            Context context = GlobalPreferences.context();
            if (context == null) {
                return 0;
            }
            KidsVideoStats.Stat stat = KidsVideoStats.peek(context, item.getVideoId());
            double score = stat != null ? stat.plays + stat.completed * 0.5 : 0;
            return score + (KidsFavorites.isFavorite(context, item.getVideoId()) ? 5 : 0);
        }

        @Override
        public int errors(MediaItem item) {
            Context context = GlobalPreferences.context();
            return context != null ? KidsVideoStats.getErrors(context, item.getVideoId()) : 0;
        }
    };

    /**
     * Round-robin mix of the channels' newest videos (no channel takes the whole row), then ordered for the child:
     * most watched, new, the rest shuffled once a day (see KidsRowOrder)
     */
    private static MediaGroup createSectionRow(String section, List<AllowedChannelData.Entry> channels, List<List<MediaItem>> lists) {
        List<MediaItem> items = new ArrayList<>();
        Set<String> videoIds = new HashSet<>();
        int index = 0;
        boolean added = true;
        int candidates = MAX_SECTION_ITEMS * 2; // more candidates: the most watched may be older

        while (added && items.size() < candidates) {
            added = false;
            for (List<MediaItem> list : lists) {
                if (index < list.size() && items.size() < candidates) {
                    MediaItem item = list.get(index);
                    if (item.getVideoId() != null && (sShowLive || !item.isLive()) && videoIds.add(item.getVideoId())) {
                        items.add(item);
                        KidsContentFilter.rememberAllowed(item.getVideoId()); // from an allowed channel
                    }
                    added = true;
                }
            }
            index++;
        }

        // Most watched first, then the new ones, then the rest shuffled once a day (KidsRowOrder)
        items = KidsRowOrder.order(items, sRowOrderInfo, System.currentTimeMillis(), KidsData.today() + "|" + section,
                MAX_SECTION_ITEMS);

        String channelId = channels.size() == 1 ? channels.get(0).channelId : null;
        // No emoji in the title: Android 5 devices may lack a colour emoji font
        return new KidsChannelGroup(items, section, channelId);
    }

    private static String sectionEmoji(String section, List<AllowedChannelData.Entry> channels) {
        String type = KidsLanguageDetector.sectionType(section); // keywords: language data (kids_language.json, pack)
        if ("nowords".equals(type) || (channels.size() == 1 && channels.get(0).wordless)) {
            return "\uD83C\uDFAC "; // clapper board
        }
        if (type == null) {
            return "\uD83D\uDCCC "; // pin
        }
        switch (type) {
            case "concerts":
                return "\uD83C\uDFBB "; // violin
            case "songs":
                return "\uD83C\uDFB5 "; // notes
            case "cartoons":
                return "\uD83D\uDCFA "; // tv
            case "stories":
                return "\uD83D\uDCD6 "; // book
            case "theatre":
                return "\uD83C\uDFAD "; // masks
            case "nature":
                return "\uD83D\uDD2C "; // microscope
            case "learn":
                return "\u270F "; // pencil
            case "move":
                return "\u26BD "; // ball
            case "favorites":
                return "\uD83C\uDF88 "; // balloon
            default:
                return "\uD83D\uDCCC "; // pin
        }
    }

    private static List<MediaItem> fetchAndSave(Context context, AllowedChannelData.Entry channel) {
        long startMs = SystemClock.elapsedRealtime();
        List<String> channelIds = new ArrayList<>();
        channelIds.add(channel.channelId);
        channelIds.addAll(channel.aliases);

        List<MediaItem> items = fetchChannelItems(channelIds);

        KidsPerf.onChannelFetched(channel.channelId, SystemClock.elapsedRealtime() - startMs, items.size());

        if (!items.isEmpty()) {
            // Thumbnails are downloaded right away (3 at a time) and stored next to the saved list;
            // the list is saved together with them. The row is shown now with the network URLs.
            KidsHomeCache.putWithThumbnails(context, channel.channelId, items);
        }

        return items;
    }

    /**
     * Refresh the old saved rows one by one (gentle on a slow device); the next Home opening shows them
     */
    private static void refreshInBackground(Context context, List<AllowedChannelData.Entry> stale) {
        if (stale.isEmpty() || !sRefreshRunning.compareAndSet(false, true)) {
            return;
        }

        Schedulers.io().scheduleDirect(() -> {
            try {
                for (AllowedChannelData.Entry channel : stale) {
                    fetchAndSave(context, channel);
                }
            } finally {
                sRefreshRunning.set(false);
            }
        });
    }

    /**
     * Videos tab of the channel and of its aliases (VEVO/Topic), merged, deduped, Shorts excluded, newest first.
     * Loads one more page when there are too few videos. Falls back to the RSS feeds.
     */
    private static List<MediaItem> fetchChannelItems(List<String> channelIds) {
        ContentService contentService = YouTubeServiceManager.instance().getContentService();
        List<MediaItem> result = new ArrayList<>();
        Set<String> videoIds = new HashSet<>();
        MediaGroup mainGroup = null;

        for (String id : channelIds) {
            try {
                Video channel = new Video();
                channel.channelId = id;
                MediaGroup group = contentService.getGroup(SimpleMediaItem.from(channel)); // channel's Videos tab (no Shorts)
                if (mainGroup == null) {
                    mainGroup = group;
                }
                addVideos(result, videoIds, group);
            } catch (Exception e) {
                Log.e(TAG, "Channel videos error: %s", e.getMessage());
            }
        }

        if (result.size() < MIN_ROW_VIDEOS && mainGroup != null && mainGroup.getNextPageKey() != null) {
            try {
                addVideos(result, videoIds, contentService.continueGroup(mainGroup));
            } catch (Exception e) {
                Log.e(TAG, "Channel continuation error: %s", e.getMessage());
            }
        }

        if (result.size() < MIN_ROW_VIDEOS) { // fallback: RSS of all the ids
            try {
                addVideos(result, videoIds, contentService.getRssFeed(channelIds.toArray(new String[0])));
            } catch (Exception e) {
                Log.e(TAG, "RSS error: %s", e.getMessage());
            }
        }

        // Newest first when the date is known (stable sort keeps the channel order otherwise)
        Collections.sort(result, (o1, o2) -> Long.compare(o2.getPublishedDate(), o1.getPublishedDate()));

        return result;
    }

    private static void addVideos(List<MediaItem> result, Set<String> videoIds, @Nullable MediaGroup group) {
        if (group == null || group.getMediaItems() == null) {
            return;
        }

        for (MediaItem item : group.getMediaItems()) {
            if (item == null || item.getVideoId() == null || item.isShorts() || isShortDuration(item) || !videoIds.add(item.getVideoId())) {
                continue;
            }
            result.add(item);
            KidsContentFilter.rememberAllowed(item.getVideoId()); // fetched from an allowed channel
        }
    }

    private static boolean isShortDuration(MediaItem item) {
        long durationMs = item.getDurationMs();
        return durationMs > 0 && durationMs <= 60_000;
    }

    /**
     * The channel of a video from what the app saved (Home rows, Favoritos), or null
     */
    @Nullable
    public static String findKnownChannel(Context context, String videoId) {
        String channelId = KidsHomeCache.findChannelOf(context, videoId);
        return channelId != null ? channelId : KidsFavorites.findChannelOf(context, videoId);
    }

    public static void clearHomeCache(Context context) {
        KidsHomeCache.clear(context);
        KidsChannelCache.clear(context);
    }

    /**
     * Upstream deletes the whole cache dir when the app is closed. The kids build keeps the thumbnail cache
     * (Glide 'image_manager_disk_cache'), so thumbnails don't have to be downloaded again on every start.
     */
    public static void deleteCacheKeepThumbnails(Context context) {
        File[] files = context.getCacheDir().listFiles();

        if (files != null) {
            for (File file : files) {
                if (!THUMBNAIL_CACHE_DIR.equals(file.getName())) {
                    FileHelpers.delete(file);
                }
            }
        }

        File externalCache = context.getExternalCacheDir();
        if (externalCache != null) {
            FileHelpers.deleteContent(externalCache);
        }
    }

    /**
     * 'Destaques': videos from the allowed channels whose title contains one of the parent keywords (none by default), newest first
     */
    @Nullable
    private static MediaGroup createHighlightsRow(Context context, List<MediaGroup> rows) {
        KidsData data = KidsData.instance(context);

        if (!data.isHighlightsEnabled()) {
            return null;
        }

        List<String> keywords = new ArrayList<>();
        for (String keyword : data.getHighlightKeywords().split(",")) {
            String normalized = AllowedChannelData.normalize(keyword);
            if (normalized != null && !normalized.isEmpty()) {
                keywords.add(normalized);
            }
        }

        if (keywords.isEmpty()) {
            return null;
        }

        List<MediaItem> result = new ArrayList<>();
        Set<String> videoIds = new HashSet<>();

        for (MediaGroup row : rows) {
            if (row.getMediaItems() == null) {
                continue;
            }
            for (MediaItem item : row.getMediaItems()) {
                String title = AllowedChannelData.normalize(item.getTitle());
                if (title == null || item.getVideoId() == null || videoIds.contains(item.getVideoId())) {
                    continue;
                }
                for (String keyword : keywords) {
                    if (title.contains(keyword)) {
                        result.add(item);
                        videoIds.add(item.getVideoId());
                        break;
                    }
                }
            }
        }

        if (result.isEmpty()) {
            return null;
        }

        Collections.sort(result, (o1, o2) -> Long.compare(o2.getPublishedDate(), o1.getPublishedDate()));

        return new KidsChannelGroup(result, KidsStrings.get(context, R.string.kids_highlights), null);
    }

    /**
     * Parent entry when the Settings section is hidden (long-press on the logo): PIN, then the settings list.
     */
    public static void openParentSettings(Context context) {
        if (KidsParentSession.isCoolingDown()) {
            return; // after 3 wrong PINs: nothing for a while (no hint)
        }
        checkParentPin(context, () -> {
            AppDialogPresenter dialog = AppDialogPresenter.instance(context);

            for (SettingsItem item : AppDataSourceManager.instance().getSettingItems(context)) {
                dialog.appendSingleButton(UiOptionItem.from(item.title, option -> item.onClick.run()));
            }

            dialog.showDialog(context.getString(R.string.header_settings));
        });
    }

    /**
     * Voice pack (made by tools/voice/gen_voice.py) from Download/voz.zip or Download/voz/ into files/voice/.
     * It can also be pushed directly: adb push voice/. /data/data/io.github.jcribeiro82.kideo/files/voice/ (debug build: run-as).
     * @return number of imported .ogg phrases
     */
    /**
     * Only when the parent chooses "Importar pack de voz" (never automatic). The clips are MERGED (added/replaced, never
     * deleted). If the installed pack is newer (pack.json "created"), only the missing clips are added.
     */
    public static int importVoicePack(Context context) {
        File target = new File(context.getFilesDir(), "voice");
        target.mkdirs();
        File download = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        int count = 0;
        long installed = packCreated(new File(target, "pack.json"));

        File zip = new File(download, "voz.zip");
        long zipCreated = zip.isFile() ? zipPackCreated(zip) : 0;
        boolean zipOlder = installed > 0 && zipCreated > 0 && zipCreated < installed;
        if (zip.isFile()) {
            java.util.zip.ZipInputStream zis = null;
            try {
                zis = new java.util.zip.ZipInputStream(new FileInputStream(zip));
                java.util.zip.ZipEntry entry;
                byte[] buffer = new byte[8192];
                while ((entry = zis.getNextEntry()) != null) {
                    String name = new File(entry.getName()).getName(); // no paths (zip slip)
                    boolean meta = "pack.json".equals(name);
                    if (entry.isDirectory() || !(name.endsWith(".ogg") || name.endsWith(".mp3") || meta)) {
                        continue;
                    }
                    File out = new File(target, name);
                    if (zipOlder && (meta || out.exists())) { // an older pack: only the missing clips
                        continue;
                    }
                    OutputStream os = new FileOutputStream(out);
                    try {
                        int read;
                        while ((read = zis.read(buffer)) > 0) {
                            os.write(buffer, 0, read);
                        }
                    } finally {
                        os.close();
                    }
                    if (!meta) {
                        count++;
                    }
                }
            } catch (Exception e) {
                Log.e(TAG, "Voice zip error: %s", e.getMessage());
            } finally {
                FileHelpers.closeStream(zis);
            }
        }

        File dir = new File(download, "voz");
        long dirCreated = packCreated(new File(dir, "pack.json"));
        boolean dirOlder = installed > 0 && dirCreated > 0 && dirCreated < Math.max(installed, zipCreated);
        File[] files = dir.listFiles();
        if (files != null) {
            for (File file : files) {
                boolean meta = "pack.json".equals(file.getName());
                if (file.isFile() && (file.getName().endsWith(".ogg") || file.getName().endsWith(".mp3") || meta)) {
                    if (dirOlder && (meta || new File(target, file.getName()).exists())) {
                        continue;
                    }
                    InputStream is = null;
                    try {
                        is = new FileInputStream(file);
                        OutputStream os = new FileOutputStream(new File(target, file.getName()));
                        try {
                            byte[] buffer = new byte[8192];
                            int read;
                            while ((read = is.read(buffer)) > 0) {
                                os.write(buffer, 0, read);
                            }
                        } finally {
                            os.close();
                        }
                        if (!meta) {
                            count++;
                        }
                    } catch (Exception e) {
                        Log.e(TAG, "Voice copy error: %s", e.getMessage());
                    } finally {
                        FileHelpers.closeStream(is);
                    }
                }
            }
        }

        KidsPerf.log("voice: imported %d clips (installed pack %d, zip %d, folder %d)", count, installed, zipCreated, dirCreated);
        return count;
    }

    /**
     * pack.json "created" (seconds), 0 = unknown
     */
    private static long packCreated(File packJson) {
        if (!packJson.isFile()) {
            return 0;
        }
        InputStream is = null;
        try {
            is = new FileInputStream(packJson);
            return new org.json.JSONObject(Helpers.toString(is)).optLong("created", 0);
        } catch (Exception e) {
            return 0;
        } finally {
            FileHelpers.closeStream(is);
        }
    }

    private static long zipPackCreated(File zip) {
        java.util.zip.ZipFile zipFile = null;
        try {
            zipFile = new java.util.zip.ZipFile(zip);
            java.util.zip.ZipEntry entry = zipFile.getEntry("pack.json");
            if (entry == null) {
                return 0;
            }
            InputStream is = zipFile.getInputStream(entry);
            try {
                return new org.json.JSONObject(Helpers.toString(is)).optLong("created", 0);
            } finally {
                FileHelpers.closeStream(is);
            }
        } catch (Exception e) {
            return 0;
        } finally {
            if (zipFile != null) {
                try {
                    zipFile.close();
                } catch (Exception e) {
                    // ignore
                }
            }
        }
    }

    /**
     * Puts the child's name into a text with a '{name}' token ("Olá, {name}!" -> "Olá, José!" or "Olá!")
     */
    public static String withName(Context context, String template) {
        KidsData data = KidsData.instance(context);
        template = template.replace("{hero}", data.getHeroName());
        String name = data.getChildName();

        if (name == null || name.isEmpty()) {
            return template.replace(", {name}", "").replace(" {name}", "").replace("{name}", "");
        }

        return template.replace("{name}", name);
    }

    /**
     * 'Bom dia, José!' (06-12h), 'Boa tarde, José!' (12-20h), 'Boa noite, José!' (20-06h); without a name: 'Bom dia!'
     */
    public static String getGreeting(Context context) {
        int hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        int resId = hour >= 6 && hour < 12 ? R.string.kids_greet_morning :
                hour >= 12 && hour < 20 ? R.string.kids_greet_afternoon : R.string.kids_greet_night;
        return withName(context, context.getString(resId));
    }

    /**
     * Hello when the Home is ready (once per app start)
     */
    private static void greetOnce(Context context) {
        if (sGreeted) {
            return;
        }
        sGreeted = true;
        KidsPerf.log("home: rows shown%s", KidsDemo.isActive() ? " (demo ready)" : ""); // screenshots wait for this line
        Utils.post(() -> {
            // The hero greets with a few sentences and movements (KidsChatter); "Só o essencial": the short hello
            android.app.Activity home = KidsFun.getHomeActivity();
            if (home != null && KidsSetup.showIfPending(home)) {
                return; // first run: the parent picks the language and names first
            }
            if (home != null && com.liskovsoft.smartyoutubetv2.common.kids.fun.KidsChatter.greet(home)) {
                KidsFun.onHomeReady(context, false); // calm time only, no extra wave
                return;
            }
            String text = withName(context, KidsStrings.get(context, R.string.kids_hello));
            MessageHelpers.showMessage(context, text);
            if (sGreetingVoice == null) {
                sGreetingVoice = new KidsVoice(context);
            }
            sGreetingVoice.say(text, "hello");
            com.liskovsoft.smartyoutubetv2.common.kids.fun.KidsSectionIcons.quietFor(4_000); // let the greeting finish
            KidsFun.onHomeReady(context, true); // the hero waves (first Home of the day)
        });
    }

    /**
     * Kids look (bigger cards with title only, simplified top bar). Only in the kids build.
     */
    public static boolean isKidsUiEnabled() {
        Context context = GlobalPreferences.context();
        return context != null && KidsData.instance(context).isKidsBuild();
    }

    /**
     * Search button visibility follows the kids search mode
     */
    public static void applySearchMode(Context context) {
        KidsData data = KidsData.instance(context);
        MainUIData mainUIData = MainUIData.instance(context);

        if (data.getSearchMode() == KidsData.SEARCH_FILTERED || !data.isFilterActive()) {
            mainUIData.setTopButtonEnabled(MainUIData.TOP_BUTTON_SEARCH);
        } else {
            mainUIData.setTopButtonDisabled(MainUIData.TOP_BUTTON_SEARCH);
        }
    }

    /**
     * Parent PIN (the existing settings password). When there's no PIN yet, ask to create one.
     */
    public static void checkParentPin(Context context, Runnable onSuccess) {
        GeneralData generalData = GeneralData.instance(context);
        String password = generalData.getSettingsPassword();

        // The prompt closes by itself (15 s without input, 3 wrong PINs) and starts the parent session (KidsParentSession)
        if (password == null) {
            KidsParentSession.askPin(
                    context,
                    KidsStrings.get(context, R.string.kids_create_pin),
                    newValue -> {
                        if (newValue == null || newValue.trim().length() < 4) {
                            return false;
                        }
                        generalData.setSettingsPassword(newValue.trim());
                        onSuccess.run();
                        return true;
                    });
        } else {
            KidsParentSession.askPin(
                    context,
                    KidsStrings.get(context, R.string.kids_enter_pin),
                    newValue -> {
                        if (Utils.passwordMatch(password, newValue)) {
                            onSuccess.run();
                            return true;
                        }
                        return false;
                    });
        }
    }

    /**
     * @return a readable allow-list file: Download/kideo_canais.txt, the app's external files dir, or the old name
     */
    @Nullable
    public static File findAllowListFile(Context context) {
        for (File file : getAllowListFiles(context)) {
            if (file != null && file.isFile() && file.canRead()) {
                return file;
            }
        }

        return null;
    }

    /**
     * @return number of imported channels or -1 if no file was found
     */
    public static int importAllowList(Context context) {
        File file = findAllowListFile(context);

        if (file == null) {
            return -1;
        }

        InputStream is = null;
        try {
            is = new FileInputStream(file);
            String content = Helpers.toString(is);
            return AllowedChannelData.instance(context).importFromText(content);
        } catch (Exception e) {
            Log.e(TAG, "Import error: %s", e.getMessage());
            return -1;
        } finally {
            FileHelpers.closeStream(is);
        }
    }

    /**
     * @return the written file or null
     */
    @Nullable
    public static File exportAllowList(Context context) {
        String content = AllowedChannelData.instance(context).exportToText();

        for (File file : getAllowListFiles(context)) {
            if (file == null) {
                continue;
            }

            try {
                File parent = file.getParentFile();
                if (parent != null && !parent.exists()) {
                    parent.mkdirs();
                }
                OutputStream os = new FileOutputStream(file);
                try {
                    os.write(content.getBytes("UTF-8"));
                } finally {
                    os.close();
                }
                return file;
            } catch (Exception e) {
                Log.e(TAG, "Export error: %s", e.getMessage());
            }
        }

        return null;
    }

    private static File[] getAllowListFiles(Context context) {
        File download = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        File appDir = context.getExternalFilesDir(null);
        return new File[] {
                download != null ? new File(download, ALLOW_LIST_FILE_NAME) : null,
                appDir != null ? new File(appDir, ALLOW_LIST_FILE_NAME) : null,
                download != null ? new File(download, OLD_ALLOW_LIST_FILE_NAME) : null
        };
    }

    private static void forceLocale(Context context) {
        LocaleUpdater updater = new LocaleUpdater(context);
        String lang = KIDS_LANG;
        String country = KIDS_COUNTRY;
        com.liskovsoft.smartyoutubetv2.common.kids.packs.PackManager.Pack pack =
                com.liskovsoft.smartyoutubetv2.common.kids.packs.PackManager.country(context);
        if (pack != null && pack.manifest.gl != null) { // the country pack's hl/gl
            country = pack.manifest.gl;
            String hl = pack.manifest.hl != null ? pack.manifest.hl : pack.manifest.locale;
            lang = hl.contains("-") ? hl.replace('-', '_') : hl + "_" + country;
        }

        if (lang.equals(updater.getPreferredLanguage()) && country.equals(updater.getPreferredCountry())) {
            return;
        }

        // hl/gl (pt-PT/PT by default) for all InnerTube requests (see LocaleManager/PostDataHelper) and the app UI
        updater.setPreferredLanguage(lang);
        updater.setPreferredCountry(country);
        LocaleUpdater.clearCache();
        LocaleManager.unhold();
        LocaleUpdater.applySavedLocale(context);
    }

    /**
     * Kids mode (extends the existing Child mode) + defaults for low-end devices (1 GB RAM, Android 5)
     */
    private static void applyFirstRunDefaults(Context context) {
        // Existing child mode: no search button, limited menus, list playback mode, no suggestions rows
        GeneralSettingsPresenter.instance(context).enableChildMode(true);
        BrowsePresenter browsePresenter = BrowsePresenter.instance(context);
        browsePresenter.enableSection(MediaGroup.TYPE_HOME, true);
        // Subscriptions need a Google account (the kids build is meant to be used without one)
        browsePresenter.enableSection(MediaGroup.TYPE_SUBSCRIPTIONS, false);

        applySearchMode(context);

        // Performance
        PlayerData playerData = PlayerData.instance(context);
        playerData.setFormat(ExoFormatItem.fromVideoSpec("854,480,30,avc", false)); // max 480p, AVC/H.264 (hw decoder)
        playerData.setVideoBufferType(PlayerData.BUFFER_LOW); // less RAM
        playerData.setBackgroundMode(PlayerConstants.BACKGROUND_MODE_DEFAULT); // no background playback
        MainUIData.instance(context).setCardPreviewType(MainUIData.CARD_PREVIEW_DISABLED); // no animated previews
        SponsorBlockData.instance(context).setSponsorBlockEnabled(false);
        RemoteControlData remoteControlData = RemoteControlData.instance(context);
        remoteControlData.enableDeviceLink(false);
        remoteControlData.enableDial(false);
        remoteControlData.enableConnectMessages(false);

    }

    /**
     * Kids look: own color scheme, bigger cards, no account button, Settings section hidden
     * (parents open it with a long-press on the logo).
     */
    private static void applyKidsUiDefaults(Context context) {
        MainUIData mainUIData = MainUIData.instance(context);
        MainUIData.ColorScheme kidsScheme = mainUIData.getKidsColorScheme();
        if (kidsScheme != null) {
            mainUIData.setColorScheme(kidsScheme);
        }
        mainUIData.setVideoGridScale(1.35f);
        mainUIData.setCardMultilineTitleEnabled(true);
        mainUIData.setTopButtonDisabled(MainUIData.TOP_BUTTON_BROWSE_ACCOUNTS | MainUIData.TOP_BUTTON_CHANGE_LANGUAGE);
        SidebarService.instance(context).enableSettingsSection(false);
    }

    /**
     * The kids Home is the start section and the only YouTube feed: the YouTube sections (YouTube Kids, trending,
     * music, gaming, news, sports, live, shorts) are off, so a fresh install never opens them first
     */
    private static void applyKidsUiDefaultsV3(Context context) {
        BrowsePresenter browsePresenter = BrowsePresenter.instance(context);
        for (int section : new int[] {MediaGroup.TYPE_KIDS_HOME, MediaGroup.TYPE_TRENDING, MediaGroup.TYPE_MUSIC,
                MediaGroup.TYPE_GAMING, MediaGroup.TYPE_NEWS, MediaGroup.TYPE_SPORTS, MediaGroup.TYPE_LIVE, MediaGroup.TYPE_SHORTS}) {
            browsePresenter.enableSection(section, false);
        }
        browsePresenter.enableSection(MediaGroup.TYPE_HOME, true);
        SidebarService.instance(context).setBootSectionId(MediaGroup.TYPE_HOME);
    }

    /**
     * Kids player: only the buttons a child needs (parents can re-enable others in Settings, behind the PIN)
     */
    private static void applyKidsUiDefaultsV2(Context context) {
        PlayerTweaksData tweaksData = PlayerTweaksData.instance(context);
        tweaksData.setPlayerButtonDisabled(Integer.MAX_VALUE);
        tweaksData.setPlayerButtonEnabled(PlayerTweaksData.PLAYER_BUTTON_PLAY_PAUSE |
                PlayerTweaksData.PLAYER_BUTTON_PREVIOUS | PlayerTweaksData.PLAYER_BUTTON_NEXT);
    }

    /**
     * Friendly full-screen message when a video isn't allowed (no technical text)
     */
    // Links (VIEW intents) to a video: never silently ignored
    private static final long LINK_WATCH_MS = 15_000;
    @Nullable
    private static volatile String sLinkVideoId;
    private static Context sLinkContext;
    private static final Runnable sLinkWatch = () -> {
        String videoId = sLinkVideoId;
        sLinkVideoId = null;
        if (videoId != null && sLinkContext != null) {
            KidsPerf.log("link: nothing started for %s, showing the blocked scene", videoId);
            showBlockedMessage(sLinkContext);
        }
    };

    /**
     * A link to a video arrived (kids filter on): it plays if its channel is allowed, otherwise the blocked scene shows;
     * if nothing at all happens within 15 s, the blocked scene shows anyway
     */
    public static void onLinkVideo(Context context, String videoId) {
        if (!KidsData.instance(context).isFilterActive()) {
            return;
        }
        KidsPerf.log("link: open video %s", videoId);
        sLinkContext = context.getApplicationContext();
        sLinkVideoId = videoId;
        Utils.removeCallbacks(sLinkWatch);
        Utils.postDelayed(sLinkWatch, LINK_WATCH_MS);
    }

    /**
     * The link's video started loading, or a kids screen (challenge, break, blocked) took over
     */
    public static void onLinkHandled(@Nullable String videoId) {
        String pending = sLinkVideoId;
        if (pending != null && (videoId == null || videoId.equals(pending))) {
            sLinkVideoId = null;
            Utils.removeCallbacks(sLinkWatch);
        }
    }

    /**
     * Kids logs: every intent that reaches the app (to see if links arrive at all)
     */
    public static void logIntent(@Nullable android.content.Intent intent) {
        if (intent != null && isKidsUiEnabled() && intent.getData() != null) {
            KidsPerf.log("intent: %s %s", intent.getAction(), intent.getDataString());
        }
    }

    public static void showBlockedMessage(Context context) {
        onLinkHandled(null);
        // The hero shrugs and points at a big back button (spoken: the child can't read)
        try {
            android.content.Intent intent = new android.content.Intent(context, KidsTimeActivity.class);
            intent.putExtra(KidsTimeActivity.EXTRA_MODE, KidsTimeActivity.MODE_BLOCKED);
            if (!(context instanceof android.app.Activity)) {
                intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            }
            context.startActivity(intent);
            return;
        } catch (Exception e) {
            // not declared: the dialog below
        }
        Utils.postDelayed(() -> {
            AppDialogPresenter dialog = AppDialogPresenter.instance(context);
            dialog.appendSingleButton(UiOptionItem.from(KidsStrings.get(context, R.string.kids_back), option -> dialog.closeDialog()));
            dialog.showDialog(KidsStrings.get(context, R.string.kids_video_not_allowed));
        }, 500);
    }

    /**
     * Default allow-list bundled with the build (res/raw/kids_allowlist_seed.txt, pt-PT channels in the stkids flavor)
     */
    private static void mergeSeedAllowList(Context context) {
        InputStream is = null;
        try {
            // The active country pack brings its own channel seed; otherwise the bundled pt-PT one
            com.liskovsoft.smartyoutubetv2.common.kids.packs.PackManager.Pack country =
                    com.liskovsoft.smartyoutubetv2.common.kids.packs.PackManager.country(context);
            String packSeed = country != null ? country.readText(country.manifest.allowlist) : null;
            String seedText;
            if (packSeed != null) {
                seedText = packSeed;
            } else {
                is = context.getResources().openRawResource(R.raw.kids_allowlist_seed);
                seedText = Helpers.toString(is);
            }
            List<AllowedChannelData.Entry> seed = AllowedChannelData.parseText(seedText);

            // Add only the seed channels never offered before (enabled or, for '- ' lines, disabled),
            // so a channel removed/unticked by the parent is never changed
            AppPrefs prefs = AppPrefs.instance(context);
            String seenData = prefs.getString(KEY_SEED_SEEN, "");
            Set<String> seen = new HashSet<>(Arrays.asList(seenData.split(",")));
            AllowedChannelData allowedChannelData = AllowedChannelData.instance(context);
            boolean changed = false;

            for (AllowedChannelData.Entry channel : seed) {
                if (seen.add(channel.channelId)) {
                    allowedChannelData.addChannelIfNew(channel.channelId, channel.channelName, channel.enabled);
                    changed = true;
                }
                // Aliases (VEVO/Topic channels) are always merged, they don't change the parent's choice
                allowedChannelData.addAliases(channel.channelId, channel.aliases);
                allowedChannelData.setSeedInfo(channel.channelId, channel.wordless, channel.calm, channel.section);
            }

            if (changed) {
                seen.remove("");
                prefs.putString(KEY_SEED_SEEN, TextUtils.join(",", seen));
            }
        } catch (Exception e) {
            Log.e(TAG, "Seed import error: %s", e.getMessage());
        } finally {
            FileHelpers.closeStream(is);
        }
    }
}
