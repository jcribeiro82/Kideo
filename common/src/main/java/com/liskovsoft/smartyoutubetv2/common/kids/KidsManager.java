package com.liskovsoft.smartyoutubetv2.common.kids;

import android.content.Context;
import android.os.Environment;
import android.text.TextUtils;
import android.util.Pair;

import androidx.annotation.Nullable;

import com.liskovsoft.googlecommon.common.locale.LocaleManager;
import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.sharedutils.helpers.FileHelpers;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.locale.LocaleUpdater;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsItem;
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
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.reactivex.Observable;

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
    private static final String KEY_SEED_SEEN = "kids_seed_seen";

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
     * Kids Home: one row per allowed channel (latest uploads from the channel RSS feed, row title = channel name).<br/>
     * Rows are loaded one by one (less memory/CPU on low-end devices). Evaluated on each refresh.
     */
    public static Observable<List<MediaGroup>> getHomeRowsObserve(Context context) {
        Context appContext = context.getApplicationContext();
        return Observable.defer(() -> {
            List<AllowedChannelData.Entry> channels = AllowedChannelData.instance(appContext).getEnabledEntries();

            if (channels.isEmpty()) {
                return Observable.empty();
            }

            return Observable.fromIterable(channels)
                    .concatMap(channel -> YouTubeServiceManager.instance().getContentService().getRssFeedObserve(channel.channelId)
                            .map(group -> Collections.<MediaGroup>singletonList(new KidsChannelGroup(group, channel.channelName, channel.channelId)))
                            .onErrorResumeNext(Observable.empty()));
        });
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
