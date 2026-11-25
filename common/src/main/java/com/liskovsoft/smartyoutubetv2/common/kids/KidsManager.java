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
    public static final String ALLOW_LIST_FILE_NAME = "smarttubekids_canais.txt";
    public static final long PAUSE_DURATION_MS = 30 * 60 * 1_000;
    private static final String KEY_KIDS_UI_V1 = "kids_ui_v1";
    private static final String KEY_KIDS_UI_V2 = "kids_ui_v2";
    // Row label for channels without dialogue (clapper board emoji)
    private static final String WORDLESS_PREFIX = "\uD83C\uDFAC ";
    private static final String KEY_SEED_SEEN = "kids_seed_seen";
    private static final long HOME_CACHE_TTL_MS = 3 * 60 * 60 * 1_000; // stale-while-revalidate
    private static final int HOME_FETCH_CONCURRENCY = 3;
    // Glide default disk cache dir (InternalCacheDiskCacheFactory)
    public static final String THUMBNAIL_CACHE_DIR = "image_manager_disk_cache";
    private static final AtomicBoolean sRefreshRunning = new AtomicBoolean();
    private static final int MIN_ROW_VIDEOS = 8;

    private KidsManager() {
    }

    /**
     * Call on app start, before any network request.
     */
    public static void init(Context context) {
        KidsData data = KidsData.instance(context);

        if (!data.isKidsBuild()) {
            return;
        }

        KidsPerf.onAppStart();
        File thumbnailCache = new File(context.getCacheDir(), THUMBNAIL_CACHE_DIR);
        Schedulers.io().scheduleDirect(() ->
                KidsPerf.log("thumbnail disk cache: %d KB", KidsPerf.dirSize(thumbnailCache) / 1024));

        if (!data.isInitialized()) {
            applyFirstRunDefaults(context);
            data.setInitialized();
        }

        // Bundled allow-list: new seed channels are merged on app updates
        mergeSeedAllowList(context);

        AppPrefs prefs = AppPrefs.instance(context);
        if (!prefs.getBoolean(KEY_KIDS_UI_V1, false)) {
            applyKidsUiDefaults(context);
            prefs.putBoolean(KEY_KIDS_UI_V1, true);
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

    public static boolean isStrictHomeEnabled(Context context) {
        KidsData data = KidsData.instance(context);
        return data.isKidsBuild() && data.getMode() == KidsData.MODE_STRICT;
    }

    /**
     * Kids Home: one row per allowed channel (row title = channel name), 'Destaques' at the top.<br/>
     * 1) Rows saved on disk are shown immediately (stale-while-revalidate: old rows are refreshed in the background
     * for the next time). 2) Channels without saved rows are fetched up to 3 at a time and shown as they arrive.
     */
    public static Observable<List<MediaGroup>> getHomeRowsObserve(Context context) {
        Context appContext = context.getApplicationContext();
        return Observable.<List<MediaGroup>>defer(() -> {
            List<AllowedChannelData.Entry> channels = AllowedChannelData.instance(appContext).getEnabledEntries();

            if (channels.isEmpty()) {
                return Observable.empty();
            }

            List<MediaGroup> cachedRows = new ArrayList<>();
            List<AllowedChannelData.Entry> missing = new ArrayList<>();
            List<AllowedChannelData.Entry> stale = new ArrayList<>();

            for (AllowedChannelData.Entry channel : channels) {
                KidsHomeCache.Row row = KidsHomeCache.get(appContext, channel.channelId);
                if (row != null && !row.items.isEmpty()) {
                    cachedRows.add(createRow(channel, row.items));
                    if (System.currentTimeMillis() - row.timeMs > HOME_CACHE_TTL_MS) {
                        stale.add(channel);
                    }
                } else {
                    missing.add(channel);
                }
            }

            List<MediaGroup> firstBatch = new ArrayList<>();
            if (!cachedRows.isEmpty()) {
                MediaGroup highlights = createHighlightsRow(appContext, cachedRows);
                if (highlights != null) {
                    firstBatch.add(highlights); // 'Destaques' at the top
                }
                firstBatch.addAll(cachedRows);
            }

            List<MediaGroup> fetchedRows = Collections.synchronizedList(new ArrayList<>());

            Observable<List<MediaGroup>> cached = firstBatch.isEmpty() ? Observable.empty() : Observable.just(firstBatch);

            Observable<List<MediaGroup>> fetched = Observable.fromIterable(missing)
                    .concatMapEager(channel -> Observable.fromCallable(() -> createRow(channel, fetchAndSave(appContext, channel)))
                            .subscribeOn(Schedulers.io())
                            .onErrorResumeNext(Observable.empty()), HOME_FETCH_CONCURRENCY, 1)
                    .doOnNext(fetchedRows::add)
                    .map(Collections::singletonList);

            // First run (nothing saved yet): 'Destaques' comes after the rows
            Observable<List<MediaGroup>> highlightsTail = Observable.defer(() -> {
                if (!firstBatch.isEmpty()) {
                    return Observable.empty();
                }
                MediaGroup highlights = createHighlightsRow(appContext, fetchedRows);
                return highlights != null ? Observable.just(Collections.singletonList(highlights)) : Observable.empty();
            });

            return Observable.concat(cached, fetched, highlightsTail)
                    .doOnNext(rows -> KidsPerf.onFirstRow(firstBatch.isEmpty() ? "network" : "disk cache"))
                    .doOnComplete(() -> refreshInBackground(appContext, stale));
        })
        .subscribeOn(Schedulers.io())
        .observeOn(AndroidSchedulers.mainThread());
    }

    private static MediaGroup createRow(AllowedChannelData.Entry channel, List<MediaItem> items) {
        for (MediaItem item : items) {
            KidsContentFilter.rememberAllowed(item.getVideoId()); // fetched from an allowed channel
        }
        return new KidsChannelGroup(items, (channel.wordless ? WORDLESS_PREFIX : "") + channel.channelName, channel.channelId);
    }

    private static List<MediaItem> fetchAndSave(Context context, AllowedChannelData.Entry channel) {
        long startMs = SystemClock.elapsedRealtime();
        List<String> channelIds = new ArrayList<>();
        channelIds.add(channel.channelId);
        channelIds.addAll(channel.aliases);

        List<MediaItem> items = fetchChannelItems(channelIds);

        KidsPerf.onChannelFetched(channel.channelId, SystemClock.elapsedRealtime() - startMs, items.size());

        if (!items.isEmpty()) {
            KidsHomeCache.put(context, channel.channelId, items);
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

    public static void clearHomeCache(Context context) {
        KidsHomeCache.clear(context);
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
     * 'Destaques': videos from the allowed channels whose title contains one of the parent keywords (default: Spidey), newest first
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

        return new KidsChannelGroup(result, context.getString(R.string.kids_highlights), null);
    }

    /**
     * Parent entry when the Settings section is hidden (long-press on the logo): PIN, then the settings list.
     */
    public static void openParentSettings(Context context) {
        checkParentPin(context, () -> {
            AppDialogPresenter dialog = AppDialogPresenter.instance(context);

            for (SettingsItem item : AppDataSourceManager.instance().getSettingItems(context)) {
                dialog.appendSingleButton(UiOptionItem.from(item.title, option -> item.onClick.run()));
            }

            dialog.showDialog(context.getString(R.string.header_settings));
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

        if (password == null) {
            SimpleEditDialog.showPassword(
                    context,
                    context.getString(R.string.kids_create_pin),
                    null,
                    newValue -> {
                        if (newValue == null || newValue.trim().length() < 4) {
                            return false;
                        }
                        generalData.setSettingsPassword(newValue.trim());
                        onSuccess.run();
                        return true;
                    });
        } else {
            SimpleEditDialog.showPassword(
                    context,
                    context.getString(R.string.kids_enter_pin),
                    null,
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
     * @return a readable allow-list file: Download/smarttubekids_canais.txt or the app's external files dir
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
                appDir != null ? new File(appDir, ALLOW_LIST_FILE_NAME) : null
        };
    }

    private static void forceLocale(Context context) {
        LocaleUpdater updater = new LocaleUpdater(context);

        if (KIDS_LANG.equals(updater.getPreferredLanguage()) && KIDS_COUNTRY.equals(updater.getPreferredCountry())) {
            return;
        }

        // hl=pt-PT, gl=PT for all InnerTube requests (see LocaleManager/PostDataHelper) and the app UI
        updater.setPreferredLanguage(KIDS_LANG);
        updater.setPreferredCountry(KIDS_COUNTRY);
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
    public static void showBlockedMessage(Context context) {
        Utils.postDelayed(() -> {
            AppDialogPresenter dialog = AppDialogPresenter.instance(context);
            dialog.appendSingleButton(UiOptionItem.from(context.getString(R.string.kids_back), option -> dialog.closeDialog()));
            dialog.showDialog(context.getString(R.string.kids_video_not_allowed));
        }, 500);
    }

    /**
     * Default allow-list bundled with the build (res/raw/kids_allowlist_seed.txt, pt-PT channels in the stkids flavor)
     */
    private static void mergeSeedAllowList(Context context) {
        InputStream is = null;
        try {
            is = context.getResources().openRawResource(R.raw.kids_allowlist_seed);
            List<AllowedChannelData.Entry> seed = AllowedChannelData.parseText(Helpers.toString(is));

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
                allowedChannelData.setWordless(channel.channelId, channel.wordless);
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
