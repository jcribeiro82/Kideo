package com.liskovsoft.smartyoutubetv2.common.app.presenters.settings;

import android.content.Context;
import android.util.Pair;

import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.base.BasePresenter;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsCandidateData;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsConfig;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsConfigIO;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsUpdateCheck;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsCandidateData.Candidate;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsData;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsFavorites;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsLanguageDetector;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsLockManager;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsManager;
import com.liskovsoft.smartyoutubetv2.common.kids.cache.KidsVideoCache;
import com.liskovsoft.smartyoutubetv2.common.kids.voice.KidsNameVoice;
import com.liskovsoft.smartyoutubetv2.common.kids.voice.KidsVoice;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsScreenTime;
import com.liskovsoft.smartyoutubetv2.common.prefs.AllowedChannelData;
import com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData;
import com.liskovsoft.smartyoutubetv2.common.utils.SimpleEditDialog;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * SmartTubeKids parent settings (PIN protected)
 */
public class KidsSettingsPresenter extends BasePresenter<Void> {
    private final KidsData mKidsData;
    private final AllowedChannelData mAllowedChannelData;
    private boolean mRestartApp;

    private KidsSettingsPresenter(Context context) {
        super(context);
        mKidsData = KidsData.instance(context);
        mAllowedChannelData = AllowedChannelData.instance(context);
    }

    public static KidsSettingsPresenter instance(Context context) {
        return new KidsSettingsPresenter(context);
    }

    /**
     * Opened from the Settings section, which already asks for the PIN (settings password) when it's set.
     * When there's no PIN yet, ask to create one first.
     */
    public void show() {
        if (GeneralData.instance(getContext()).getSettingsPassword() == null) {
            KidsManager.checkParentPin(getContext(), this::showInt);
        } else {
            showInt();
        }
    }

    /**
     * Screenshots (KidsDemo, debug builds only): the parent settings without the PIN
     */
    public void showForDemo() {
        showInt();
    }

    private void showInt() {
        AppDialogPresenter settingsPresenter = AppDialogPresenter.instance(getContext());

        appendModeCategory(settingsPresenter);
        appendChannelsButton(settingsPresenter);
        appendSuggestionsButton(settingsPresenter);
        appendLanguagesCategory(settingsPresenter);
        appendUnknownCategory(settingsPresenter);
        appendChildCategory(settingsPresenter);
        appendTimeCategory(settingsPresenter);
        appendHighlightsCategory(settingsPresenter);
        appendQuizCategory(settingsPresenter);
        appendFunCategory(settingsPresenter);
        appendVideoCacheCategory(settingsPresenter);
        appendSearchCategory(settingsPresenter);
        appendMiscCategory(settingsPresenter);
        appendLockCategory(settingsPresenter);
        appendPacksAndConfig(settingsPresenter);
        appendParentTimeout(settingsPresenter);
        appendAbout(settingsPresenter);

        settingsPresenter.showDialog(withFlag(getContext().getString(R.string.kids_settings_title, com.liskovsoft.smartyoutubetv2.common.kids.KidsStrings.appName(getContext()))), () -> {
            if (mRestartApp) {
                mRestartApp = false;
                MessageHelpers.showLongMessage(getContext(), R.string.kids_restart_needed);
            }
        });
    }

    private void appendModeCategory(AppDialogPresenter settingsPresenter) {
        List<OptionItem> options = new ArrayList<>();

        for (int[] pair : new int[][] {
                {KidsData.MODE_STRICT, R.string.kids_mode_strict},
                {KidsData.MODE_BALANCED, R.string.kids_mode_balanced},
                {KidsData.MODE_OFF, R.string.kids_mode_off}}) {
            options.add(UiOptionItem.from(getContext().getString(pair[1]),
                    option -> {
                        mKidsData.setMode(pair[0]);
                        KidsManager.applySearchMode(getContext());
                        mRestartApp = true; // Home section type depends on the mode
                    },
                    mKidsData.getMode() == pair[0]));
        }

        settingsPresenter.appendRadioCategory(getContext().getString(R.string.kids_mode), options);
    }

    private void appendChannelsButton(AppDialogPresenter settingsPresenter) {
        String title = getContext().getString(R.string.kids_allowed_channels, mAllowedChannelData.getChannelCount());

        settingsPresenter.appendSingleButton(UiOptionItem.from(title, optionItem -> {
            AppDialogPresenter dialog = AppDialogPresenter.instance(getContext());

            List<OptionItem> channels = new ArrayList<>();
            for (AllowedChannelData.Entry channel : mAllowedChannelData.getEntries()) {
                String name = channel.channelName != null ? channel.channelName : channel.channelId;
                channels.add(UiOptionItem.from(name, channel.section != null ? channel.section : channel.channelId,
                        option -> mAllowedChannelData.setChannelEnabled(channel.channelId, null, option.isSelected()),
                        channel.enabled));
            }
            dialog.appendCheckedCategory(title, channels);

            dialog.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.kids_add_channel), option -> {
                dialog.closeDialog();
                SimpleEditDialog.show(getContext(), getContext().getString(R.string.kids_add_channel), null, newValue -> {
                    List<AllowedChannelData.Entry> entries = AllowedChannelData.parseText(newValue);
                    for (AllowedChannelData.Entry entry : entries) {
                        mAllowedChannelData.addChannel(entry.channelId, entry.channelName); // add or enable
                    }
                    if (!entries.isEmpty()) {
                        MessageHelpers.showMessage(getContext(), R.string.kids_channel_added);
                        return true;
                    }
                    MessageHelpers.showLongMessage(getContext(), R.string.kids_invalid_channel);
                    return false;
                });
            }));

            dialog.appendSingleButton(UiOptionItem.from(
                    getContext().getString(R.string.kids_import, "Download/" + KidsManager.ALLOW_LIST_FILE_NAME), option -> {
                int added = KidsManager.importAllowList(getContext());
                if (added < 0) {
                    MessageHelpers.showLongMessage(getContext(),
                            getContext().getString(R.string.kids_import_not_found, "Download/" + KidsManager.ALLOW_LIST_FILE_NAME));
                } else {
                    MessageHelpers.showLongMessage(getContext(), getContext().getString(R.string.kids_import_result, added));
                }
            }));

            dialog.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.kids_export), option -> {
                File file = KidsManager.exportAllowList(getContext());
                if (file != null) {
                    MessageHelpers.showLongMessage(getContext(), getContext().getString(R.string.kids_export_result, file.getAbsolutePath()));
                } else {
                    MessageHelpers.showLongMessage(getContext(), R.string.kids_export_error);
                }
            }));

            dialog.showDialog(title);
        }));
    }

    /**
     * Balanced mode: channels seen but not allowed, best pt-PT score first. Checking one allows it.
     */
    private void appendSuggestionsButton(AppDialogPresenter settingsPresenter) {
        KidsCandidateData candidateData = KidsCandidateData.instance(getContext());
        List<Candidate> candidates = candidateData.getSorted();

        if (candidates.isEmpty()) {
            return;
        }

        String title = getContext().getString(R.string.kids_suggestions, candidates.size());

        settingsPresenter.appendSingleButton(UiOptionItem.from(title, optionItem -> {
            AppDialogPresenter dialog = AppDialogPresenter.instance(getContext());

            List<OptionItem> options = new ArrayList<>();
            for (Candidate candidate : candidateData.getSorted()) {
                String name = candidate.channelName != null ? candidate.channelName : candidate.channelId;
                String desc = String.format(Locale.ROOT, "PT %+d · %d · %s", candidate.ptScore, candidate.samples,
                        candidate.language != null ? candidate.language : "?");
                options.add(UiOptionItem.from(name, desc,
                        option -> {
                            if (option.isSelected()) {
                                mAllowedChannelData.addChannel(candidate.channelId, candidate.channelName);
                            } else {
                                mAllowedChannelData.removeChannel(candidate.channelId, null);
                            }
                        },
                        mAllowedChannelData.containsChannel(candidate.channelId, null)));
            }
            dialog.appendCheckedCategory(title, options);

            dialog.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.kids_clear_suggestions), option -> {
                candidateData.clear();
                dialog.closeDialog();
            }));

            dialog.showDialog(title);
        }));
    }

    private void appendLanguagesCategory(AppDialogPresenter settingsPresenter) {
        List<OptionItem> options = new ArrayList<>();

        // The language variants of the active country pack (e.g. en-GB / en-US) come first
        List<String> languages = new ArrayList<>();
        for (String lang : new String[] {KidsLanguageDetector.getVariantLocale(), KidsLanguageDetector.getOtherLocale()}) {
            if (!lang.isEmpty() && !languages.contains(lang)) {
                languages.add(lang);
            }
        }
        for (String lang : KidsData.SUPPORTED_LANGUAGES) {
            if (!languages.contains(lang)) {
                languages.add(lang);
            }
        }
        for (String lang : languages) {
            Locale locale = Locale.forLanguageTag(lang);
            String title = String.format("%s (%s)", locale.getDisplayName(locale), lang);
            options.add(UiOptionItem.from(title,
                    option -> mKidsData.setLanguageAllowed(lang, option.isSelected()),
                    mKidsData.isLanguageAllowed(lang)));
        }

        settingsPresenter.appendCheckedCategory(getContext().getString(R.string.kids_languages), options);
    }

    private void appendUnknownCategory(AppDialogPresenter settingsPresenter) {
        List<OptionItem> options = new ArrayList<>();

        options.add(UiOptionItem.from(getContext().getString(R.string.kids_unknown_block),
                option -> mKidsData.setUnknownAction(KidsData.UNKNOWN_BLOCK),
                mKidsData.getUnknownAction() == KidsData.UNKNOWN_BLOCK));
        options.add(UiOptionItem.from(getContext().getString(R.string.kids_unknown_allow),
                option -> mKidsData.setUnknownAction(KidsData.UNKNOWN_ALLOW_IF_LANGUAGE_OK),
                mKidsData.getUnknownAction() == KidsData.UNKNOWN_ALLOW_IF_LANGUAGE_OK));

        settingsPresenter.appendRadioCategory(getContext().getString(R.string.kids_unknown), options);
    }

    /**
     * 'Destaques' row at the top of the kids Home (title keywords chosen by the parent)
     */
    private void appendHighlightsCategory(AppDialogPresenter settingsPresenter) {
        settingsPresenter.appendSingleSwitch(UiOptionItem.from(getContext().getString(R.string.kids_highlights_enabled),
                option -> {
                    mKidsData.setHighlightsEnabled(option.isSelected());
                },
                mKidsData.isHighlightsEnabled()));

        String title = getContext().getString(R.string.kids_highlights_keywords, mKidsData.getHighlightKeywords());

        settingsPresenter.appendSingleButton(UiOptionItem.from(title, option -> {
            settingsPresenter.closeDialog();
            SimpleEditDialog.show(getContext(), getContext().getString(R.string.kids_highlights_keywords_hint),
                    mKidsData.getHighlightKeywords(), newValue -> {
                        mKidsData.setHighlightKeywords(newValue);
                        return true;
                    });
        }));
    }

    /**
     * Child's name (texts and voice pack) - stored only in the app preferences
     */
    private void appendChildCategory(AppDialogPresenter settingsPresenter) {
        String name = mKidsData.getChildName();
        settingsPresenter.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.kids_child_name, name.isEmpty() ? "-" : name),
                optionItem -> {
                    settingsPresenter.closeDialog();
                    SimpleEditDialog.show(getContext(), getContext().getString(R.string.kids_child_name_hint), name, newValue -> {
                        mKidsData.setChildName(newValue);
                        prepareNameVoice();
                        return true;
                    });
                }));

        String nameSay = mKidsData.getChildNameSay();
        settingsPresenter.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.kids_child_name_say, nameSay.isEmpty() ? "-" : nameSay),
                optionItem -> {
                    settingsPresenter.closeDialog();
                    SimpleEditDialog.show(getContext(), getContext().getString(R.string.kids_child_name_say_hint), nameSay, newValue -> {
                        mKidsData.setChildNameSay(newValue);
                        prepareNameVoice();
                        return true;
                    });
                }));

        String hero = mKidsData.getHeroName();
        settingsPresenter.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.kids_hero_name, hero),
                optionItem -> {
                    settingsPresenter.closeDialog();
                    SimpleEditDialog.show(getContext(), getContext().getString(R.string.kids_hero_name_hint), hero, newValue -> {
                        mKidsData.setHeroName(newValue);
                        prepareNameVoice();
                        return true;
                    });
                }));

        String heroSay = mKidsData.getHeroNameSay();
        settingsPresenter.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.kids_hero_name_say, heroSay),
                optionItem -> {
                    settingsPresenter.closeDialog();
                    SimpleEditDialog.show(getContext(), getContext().getString(R.string.kids_hero_name_say_hint), heroSay, newValue -> {
                        mKidsData.setHeroNameSay(newValue);
                        prepareNameVoice();
                        return true;
                    });
                }));

        if (!mKidsData.getChildName().isEmpty() || KidsNameVoice.packNeedsVoice(getContext())) {
            boolean ready = KidsNameVoice.isReady(getContext());
            settingsPresenter.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.kids_name_voice,
                    getContext().getString(ready ? R.string.kids_name_voice_ready : R.string.kids_name_voice_missing)),
                    optionItem -> {
                        settingsPresenter.closeDialog();
                        showNameVoiceDialog();
                    }));
        }

        settingsPresenter.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.kids_voice_import), optionItem -> {
            int count = KidsManager.importVoicePack(getContext());
            MessageHelpers.showLongMessage(getContext(), count > 0 ?
                    getContext().getString(R.string.kids_voice_import_ok, count) : getContext().getString(R.string.kids_voice_import_missing));
        }));
    }

    private void showNameVoiceDialog() {
        AppDialogPresenter dialog = AppDialogPresenter.instance(getContext());
        dialog.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.kids_name_voice_make), option -> {
            dialog.closeDialog();
            prepareNameVoice();
        }));
        dialog.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.kids_name_voice_listen), option -> {
            KidsVoice voice = new KidsVoice(getContext());
            voice.say(null, "hello", null);
        }));
        dialog.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.kids_name_voice_note), option -> { }));
        dialog.showDialog(getContext().getString(R.string.kids_name_voice,
                getContext().getString(KidsNameVoice.isReady(getContext()) ? R.string.kids_name_voice_ready : R.string.kids_name_voice_missing)));
    }

    /**
     * Makes the named phrases in the background, with a progress bar (needs internet; about a minute on old tablets)
     */
    @SuppressWarnings("deprecation")
    private void prepareNameVoice() {
        Context context = getContext();
        if ((mKidsData.getChildName().isEmpty() && !KidsNameVoice.packNeedsVoice(context)) || KidsNameVoice.isRunning()) {
            return;
        }
        android.app.ProgressDialog progress = null;
        if (context instanceof android.app.Activity) {
            progress = new android.app.ProgressDialog(context);
            progress.setProgressStyle(android.app.ProgressDialog.STYLE_HORIZONTAL);
            progress.setMessage(context.getString(R.string.kids_name_voice_preparing));
            progress.setCancelable(true);
            progress.setIndeterminate(false);
            progress.show();
        } else {
            MessageHelpers.showLongMessage(context, R.string.kids_name_voice_preparing);
        }
        final android.app.ProgressDialog bar = progress;
        new Thread(() -> KidsNameVoice.generate(context, new KidsNameVoice.Listener() {
            @Override
            public void onProgress(int done, int total) {
                com.liskovsoft.smartyoutubetv2.common.utils.Utils.post(() -> {
                    if (bar != null) {
                        bar.setMax(total);
                        bar.setProgress(done);
                    }
                });
            }

            @Override
            public void onFinished(int made, String error) {
                com.liskovsoft.smartyoutubetv2.common.utils.Utils.post(() -> {
                    if (bar != null && bar.isShowing()) {
                        try {
                            bar.dismiss();
                        } catch (Exception e) {
                            // the activity is gone
                        }
                    }
                    MessageHelpers.showLongMessage(context, error == null ? context.getString(R.string.kids_name_voice_done, made)
                            : context.getString(R.string.kids_name_voice_failed, error));
                });
            }
        }), "KidsNameVoice").start();
    }

    /**
     * Screen time: daily limit, bedtime, breaks
     */
    private void appendTimeCategory(AppDialogPresenter settingsPresenter) {
        long remaining = KidsScreenTime.getRemainingMs(mKidsData);
        String status = getContext().getString(R.string.kids_time_status, mKidsData.getWatchedMsToday() / 60_000,
                remaining < 0 ? getContext().getString(R.string.kids_time_no_limit) :
                        getContext().getString(R.string.kids_minutes, remaining / 60_000));
        String title = getContext().getString(R.string.kids_time);

        settingsPresenter.appendSingleButton(UiOptionItem.from(title, status, optionItem -> {
            AppDialogPresenter dialog = AppDialogPresenter.instance(getContext());

            List<OptionItem> limits = new ArrayList<>();
            for (int minutes : new int[] {0, 15, 30, 45, 60, 90, 120, 180}) {
                limits.add(UiOptionItem.from(minutes == 0 ? getContext().getString(R.string.kids_off) :
                                getContext().getString(R.string.kids_minutes, minutes),
                        option -> mKidsData.setDailyLimitMin(minutes), mKidsData.getDailyLimitMin() == minutes));
            }
            dialog.appendRadioCategory(getContext().getString(R.string.kids_time_limit), limits);

            dialog.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.kids_time_add_15),
                    option -> mKidsData.addExtraMsToday(15 * 60_000L)));
            dialog.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.kids_time_add_30),
                    option -> mKidsData.addExtraMsToday(30 * 60_000L)));
            dialog.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.kids_time_unlock_day),
                    option -> mKidsData.setUnlimitedToday()));

            dialog.appendSingleSwitch(UiOptionItem.from(getContext().getString(R.string.kids_bedtime),
                    option -> mKidsData.setBedtimeEnabled(option.isSelected()), mKidsData.isBedtimeEnabled()));

            List<OptionItem> starts = new ArrayList<>();
            for (int minutes : new int[] {19 * 60, 19 * 60 + 30, 20 * 60, 20 * 60 + 30, 21 * 60, 21 * 60 + 30}) {
                starts.add(UiOptionItem.from(time(minutes), option -> mKidsData.setBedtimeStart(minutes),
                        mKidsData.getBedtimeStart() == minutes));
            }
            dialog.appendRadioCategory(getContext().getString(R.string.kids_bedtime_start), starts);

            List<OptionItem> ends = new ArrayList<>();
            for (int minutes : new int[] {6 * 60 + 30, 7 * 60, 7 * 60 + 30, 8 * 60, 8 * 60 + 30}) {
                ends.add(UiOptionItem.from(time(minutes), option -> mKidsData.setBedtimeEnd(minutes),
                        mKidsData.getBedtimeEnd() == minutes));
            }
            dialog.appendRadioCategory(getContext().getString(R.string.kids_bedtime_end), ends);

            List<OptionItem> breakVideos = new ArrayList<>();
            for (int videos : new int[] {0, 2, 3, 4, 5}) {
                breakVideos.add(UiOptionItem.from(videos == 0 ? getContext().getString(R.string.kids_off) :
                                getContext().getString(R.string.kids_videos, videos),
                        option -> mKidsData.setBreakEveryVideos(videos), mKidsData.getBreakEveryVideos() == videos));
            }
            dialog.appendRadioCategory(getContext().getString(R.string.kids_break_videos), breakVideos);

            List<OptionItem> breakMinutes = new ArrayList<>();
            for (int minutes : new int[] {0, 15, 20, 30, 45}) {
                breakMinutes.add(UiOptionItem.from(minutes == 0 ? getContext().getString(R.string.kids_off) :
                                getContext().getString(R.string.kids_minutes, minutes),
                        option -> mKidsData.setBreakEveryMinutes(minutes), mKidsData.getBreakEveryMinutes() == minutes));
            }
            dialog.appendRadioCategory(getContext().getString(R.string.kids_break_minutes), breakMinutes);

            List<OptionItem> durations = new ArrayList<>();
            for (int seconds : new int[] {30, 60, 90, 120}) {
                durations.add(UiOptionItem.from(getContext().getString(R.string.kids_seconds, seconds),
                        option -> mKidsData.setBreakDurationSec(seconds), mKidsData.getBreakDurationSec() == seconds));
            }
            dialog.appendRadioCategory(getContext().getString(R.string.kids_break_duration), durations);

            dialog.showDialog(title);
        }));
    }

    /**
     * 'Vídeos guardados': video cache + offline mode
     */
    private void appendVideoCacheCategory(AppDialogPresenter settingsPresenter) {
        String title = getContext().getString(R.string.kids_video_cache);
        String status = mKidsData.isVideoCacheEnabled() ? getContext().getString(R.string.kids_video_cache_status,
                KidsVideoCache.getUsedBytes(getContext()) / (1024 * 1024), KidsVideoCache.getFullyCachedCount(getContext())) :
                getContext().getString(R.string.kids_off);

        settingsPresenter.appendSingleButton(UiOptionItem.from(title, status, optionItem -> {
            AppDialogPresenter dialog = AppDialogPresenter.instance(getContext());

            dialog.appendSingleSwitch(UiOptionItem.from(getContext().getString(R.string.kids_video_cache_enabled),
                    option -> {
                        mKidsData.setVideoCacheEnabled(option.isSelected());
                        KidsVideoCache.applyClientOption(getContext());
                    }, mKidsData.isVideoCacheEnabled()));

            List<OptionItem> sizes = new ArrayList<>();
            for (int mb : new int[] {512, 1024, 1536, 2048, 3072, 4096}) {
                sizes.add(UiOptionItem.from(String.format(Locale.ROOT, mb % 1024 == 0 ? "%.0f GB" : "%.1f GB", mb / 1024f),
                        option -> mKidsData.setVideoCacheSizeMb(mb), mKidsData.getVideoCacheSizeMb() == mb));
            }
            dialog.appendRadioCategory(getContext().getString(R.string.kids_video_cache_size), sizes);

            dialog.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.kids_video_cache_status,
                    KidsVideoCache.getUsedBytes(getContext()) / (1024 * 1024), KidsVideoCache.getFullyCachedCount(getContext())),
                    option -> { }));

            dialog.appendSingleSwitch(UiOptionItem.from(getContext().getString(R.string.kids_bg_complete),
                    com.liskovsoft.smartyoutubetv2.common.kids.cache.KidsBackgroundComplete.getStatus(getContext()),
                    option -> {
                        mKidsData.setBackgroundCompleteEnabled(option.isSelected());
                        com.liskovsoft.smartyoutubetv2.common.kids.cache.KidsBackgroundComplete.apply(getContext());
                    }, mKidsData.isBackgroundCompleteEnabled()));

            int[] favouritesSaved = com.liskovsoft.smartyoutubetv2.common.kids.cache.KidsBackgroundComplete.getFavouritesSaved(getContext());
            dialog.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.kids_favorites_saved,
                    favouritesSaved[0], favouritesSaved[1]), option -> { }));

            dialog.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.kids_video_errors,
                    com.liskovsoft.smartyoutubetv2.common.kids.cache.KidsVideoStats.getPenalisedCount(getContext())),
                    getContext().getString(R.string.kids_video_errors_desc), option -> {
                com.liskovsoft.smartyoutubetv2.common.kids.cache.KidsVideoStats.clearErrors(getContext());
                MessageHelpers.showMessage(getContext(), R.string.kids_video_errors_cleared);
                dialog.closeDialog();
            }));

            dialog.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.kids_video_cache_clear), option -> {
                KidsVideoCache.clear(getContext());
                MessageHelpers.showMessage(getContext(), R.string.kids_video_cache_cleared);
                dialog.goBack();
            }));

            dialog.showDialog(title);
        }));
    }

    /**
     * Title with the mini flag of the bundled country (kids flavor art), plain text otherwise
     */
    private CharSequence withFlag(String title) {
        int flag = getContext().getResources().getIdentifier("kids_flag_pt", "drawable", getContext().getPackageName());
        if (flag == 0) {
            return title;
        }
        try {
            android.graphics.drawable.Drawable drawable = getContext().getResources().getDrawable(flag);
            float density = getContext().getResources().getDisplayMetrics().density;
            drawable.setBounds(0, 0, (int) (27 * density), (int) (18 * density));
            android.text.SpannableString text = new android.text.SpannableString("  " + title);
            text.setSpan(new android.text.style.ImageSpan(drawable, android.text.style.ImageSpan.ALIGN_BASELINE), 0, 1, 0);
            return text;
        } catch (Exception e) {
            return title;
        }
    }

    private static String time(int minutes) {
        return String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60);
    }

    /**
     * 'Desafio antes do próximo vídeo': learning questions
     */
    private void appendQuizCategory(AppDialogPresenter settingsPresenter) {
        String title = getContext().getString(R.string.kids_quiz);

        settingsPresenter.appendSingleButton(UiOptionItem.from(title, optionItem -> {
            AppDialogPresenter dialog = AppDialogPresenter.instance(getContext());

            dialog.appendSingleSwitch(UiOptionItem.from(getContext().getString(R.string.kids_quiz_enabled),
                    getContext().getString(R.string.kids_quiz_desc),
                    option -> mKidsData.setQuizEnabled(option.isSelected()),
                    mKidsData.isQuizEnabled()));

            List<OptionItem> frequency = new ArrayList<>();
            List<OptionItem> byTime = new ArrayList<>();
            for (int minutes : new int[] {0, 5, 10, 15, 20}) {
                byTime.add(UiOptionItem.from(minutes == 0 ? getContext().getString(R.string.kids_off) :
                                getContext().getString(R.string.kids_quiz_every_minutes, minutes),
                        option -> {
                            mKidsData.setQuizEveryMinutes(minutes);
                            mKidsData.setQuizFrequency(KidsData.QUIZ_BY_TIME);
                        },
                        mKidsData.getQuizFrequency() == KidsData.QUIZ_BY_TIME && mKidsData.getQuizEveryMinutes() == minutes));
            }
            dialog.appendRadioCategory(getContext().getString(R.string.kids_quiz_by_time), byTime);

            // Secondary: count-based (only videos watched for 30 s or more count)
            int[][] frequencies = {{KidsData.QUIZ_BY_TIME, R.string.kids_quiz_by_time_short}, {1, R.string.kids_quiz_every_1},
                    {2, R.string.kids_quiz_every_2}, {3, R.string.kids_quiz_every_3},
                    {KidsData.QUIZ_ONLY_AUTOPLAY, R.string.kids_quiz_only_autoplay}};
            for (int[] pair : frequencies) {
                frequency.add(UiOptionItem.from(getContext().getString(pair[1]),
                        option -> mKidsData.setQuizFrequency(pair[0]), mKidsData.getQuizFrequency() == pair[0]));
            }
            dialog.appendRadioCategory(getContext().getString(R.string.kids_quiz_frequency), frequency);

            List<OptionItem> difficulty = new ArrayList<>();
            for (int max : new int[] {5, 10, 20}) {
                difficulty.add(UiOptionItem.from(getContext().getString(R.string.kids_quiz_numbers_up_to, max),
                        option -> mKidsData.setQuizMaxNumber(max), mKidsData.getQuizMaxNumber() == max));
            }
            dialog.appendRadioCategory(getContext().getString(R.string.kids_quiz_difficulty), difficulty);

            List<OptionItem> categories = new ArrayList<>();
            int[] names = {R.string.kids_quiz_cat_count, R.string.kids_quiz_cat_fingers, R.string.kids_quiz_cat_domino,
                    R.string.kids_quiz_cat_numbers, R.string.kids_quiz_cat_more, R.string.kids_quiz_cat_letters,
                    R.string.kids_quiz_cat_colours, R.string.kids_quiz_cat_shapes, R.string.kids_quiz_cat_animals,
                    R.string.kids_quiz_cat_shadows, R.string.kids_quiz_cat_sizes};
            for (int i = 0; i < KidsData.QUIZ_CATEGORIES.length; i++) {
                String category = KidsData.QUIZ_CATEGORIES[i];
                categories.add(UiOptionItem.from(getContext().getString(names[i]),
                        option -> mKidsData.setQuizCategoryEnabled(category, option.isSelected()),
                        mKidsData.isQuizCategoryEnabled(category)));
            }
            categories.add(UiOptionItem.from(getContext().getString(R.string.kids_quiz_adaptive),
                    option -> mKidsData.setQuizAdaptive(option.isSelected()), mKidsData.isQuizAdaptive()));
            categories.add(UiOptionItem.from(getContext().getString(R.string.kids_quiz_demo),
                    option -> mKidsData.setQuizDemoEnabled(option.isSelected()), mKidsData.isQuizDemoEnabled()));
            categories.add(UiOptionItem.from(getContext().getString(R.string.kids_quiz_reverse),
                    option -> mKidsData.setQuizReverseEnabled(option.isSelected()), mKidsData.isQuizReverseEnabled()));
            dialog.appendCheckedCategory(getContext().getString(R.string.kids_quiz_categories), categories);

            List<OptionItem> fun = new ArrayList<>();
            fun.add(UiOptionItem.from(getContext().getString(R.string.kids_fun_animations),
                    option -> mKidsData.setFunAnimationsEnabled(option.isSelected()), mKidsData.isFunAnimationsEnabled()));
            fun.add(UiOptionItem.from(getContext().getString(R.string.kids_speech),
                    option -> mKidsData.setSpeechEnabled(option.isSelected()), mKidsData.isSpeechEnabled()));
            dialog.appendCheckedCategory(getContext().getString(R.string.kids_other), fun);

            dialog.showDialog(title);
        }));
    }

    /**
     * Balloons, tools, hero wave, confetti, sounds and the child's favourites
     */
    private void appendFunCategory(AppDialogPresenter settingsPresenter) {
        settingsPresenter.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.kids_fun), optionItem -> {
            AppDialogPresenter dialog = AppDialogPresenter.instance(getContext());

            dialog.appendSingleSwitch(UiOptionItem.from(getContext().getString(R.string.kids_fun_animations),
                    getContext().getString(R.string.kids_fun_desc),
                    option -> mKidsData.setFunAnimationsEnabled(option.isSelected()), mKidsData.isFunAnimationsEnabled()));
            List<OptionItem> talk = new ArrayList<>();
            int[] talkNames = {R.string.kids_hero_talk_essential, R.string.kids_hero_talk_little, R.string.kids_hero_talk_normal,
                    R.string.kids_hero_talk_lots};
            for (int level = 0; level < talkNames.length; level++) {
                final int value = level;
                talk.add(UiOptionItem.from(getContext().getString(talkNames[level]),
                        option -> mKidsData.setHeroTalkLevel(value), mKidsData.getHeroTalkLevel() == value));
            }
            dialog.appendRadioCategory(getContext().getString(R.string.kids_hero_talk), talk);

            dialog.appendSingleSwitch(UiOptionItem.from(getContext().getString(R.string.kids_sounds),
                    option -> mKidsData.setSoundsEnabled(option.isSelected()), mKidsData.isSoundsEnabled()));
            dialog.appendSingleSwitch(UiOptionItem.from(getContext().getString(R.string.kids_favorites),
                    option -> mKidsData.setFavoritesEnabled(option.isSelected()), mKidsData.isFavoritesEnabled()));
            dialog.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.kids_favorites_clear,
                    KidsFavorites.getCount(getContext())), option -> {
                KidsFavorites.clear(getContext());
                MessageHelpers.showMessage(getContext(), R.string.kids_favorites_cleared);
                dialog.closeDialog();
            }));

            dialog.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.kids_album_reset,
                    com.liskovsoft.smartyoutubetv2.common.kids.fun.KidsStickers.getCount(getContext())), option -> {
                com.liskovsoft.smartyoutubetv2.common.kids.fun.KidsStickers.clear(getContext());
                dialog.closeDialog();
            }));

            dialog.showDialog(getContext().getString(R.string.kids_fun));
        }));
    }

    private void appendSearchCategory(AppDialogPresenter settingsPresenter) {
        List<OptionItem> options = new ArrayList<>();

        options.add(UiOptionItem.from(getContext().getString(R.string.kids_search_hidden),
                option -> {
                    mKidsData.setSearchMode(KidsData.SEARCH_HIDDEN);
                    KidsManager.applySearchMode(getContext());
                },
                mKidsData.getSearchMode() == KidsData.SEARCH_HIDDEN));
        options.add(UiOptionItem.from(getContext().getString(R.string.kids_search_filtered),
                option -> {
                    mKidsData.setSearchMode(KidsData.SEARCH_FILTERED);
                    KidsManager.applySearchMode(getContext());
                },
                mKidsData.getSearchMode() == KidsData.SEARCH_FILTERED));

        settingsPresenter.appendRadioCategory(getContext().getString(R.string.kids_search), options);
    }

    private void appendMiscCategory(AppDialogPresenter settingsPresenter) {
        List<OptionItem> options = new ArrayList<>();

        options.add(UiOptionItem.from(getContext().getString(R.string.kids_force_locale),
                option -> {
                    mKidsData.setLocaleForced(option.isSelected());
                    mRestartApp = true;
                },
                mKidsData.isLocaleForced()));

        options.add(UiOptionItem.from(getContext().getString(R.string.kids_pause_filter),
                option -> {
                    mKidsData.pause(option.isSelected() ? KidsManager.PAUSE_DURATION_MS : 0);
                    KidsManager.applySearchMode(getContext());
                    if (option.isSelected()) {
                        MessageHelpers.showMessage(getContext(), R.string.kids_filter_paused);
                    }
                },
                mKidsData.isPaused()));

        options.add(UiOptionItem.from(getContext().getString(R.string.kids_continue_row),
                option -> mKidsData.setContinueSameRowEnabled(option.isSelected()), mKidsData.isContinueSameRowEnabled()));

        options.add(UiOptionItem.from(getContext().getString(R.string.kids_system_voice),
                option -> mKidsData.setSystemVoiceEnabled(option.isSelected()), mKidsData.isSystemVoiceEnabled()));

        options.add(UiOptionItem.from(getContext().getString(R.string.kids_fast_start),
                option -> {
                    mKidsData.setFastStartEnabled(option.isSelected());
                    KidsVideoCache.applyClientOption(getContext());
                },
                mKidsData.isFastStartEnabled()));

        options.add(UiOptionItem.from(getContext().getString(R.string.kids_show_live),
                option -> {
                    mKidsData.setLiveAllowed(option.isSelected()); // applied on the next Home opening
                },
                mKidsData.isLiveAllowed()));

        settingsPresenter.appendCheckedCategory(getContext().getString(R.string.kids_other), options);
    }

    /**
     * Packs (hero, country) and the configuration export/import
     */
    /**
     * About: Kideo version, the SmartTube version it is based on, the disclaimer
     */
    private void appendAbout(AppDialogPresenter settingsPresenter) {
        Context context = getContext();
        int upstreamId = context.getResources().getIdentifier("kids_upstream_version", "string", context.getPackageName());
        String upstream = upstreamId != 0 ? context.getString(upstreamId) : "?";
        String about = context.getString(R.string.kids_about, com.liskovsoft.smartyoutubetv2.common.kids.KidsStrings.appName(context),
                KidsUpdateCheck.currentVersion(context), upstream);
        List<OptionItem> items = new ArrayList<>();
        items.add(UiOptionItem.from(about, context.getString(R.string.kids_disclaimer), option -> { }, false));
        settingsPresenter.appendStringsCategory(about, items);
    }

    private void appendParentTimeout(AppDialogPresenter settingsPresenter) {
        List<OptionItem> options = new ArrayList<>();
        int current = com.liskovsoft.smartyoutubetv2.common.kids.KidsParentSession.getTimeoutSec(getContext());
        for (int seconds : com.liskovsoft.smartyoutubetv2.common.kids.KidsParentSession.TIMEOUTS_SEC) {
            String title = seconds < 60 ? seconds + " s" : seconds / 60 + " min";
            options.add(UiOptionItem.from(title,
                    option -> com.liskovsoft.smartyoutubetv2.common.kids.KidsParentSession.setTimeoutSec(getContext(), seconds),
                    current == seconds));
        }
        settingsPresenter.appendRadioCategory(getContext().getString(R.string.kids_parent_timeout), options);
    }

    private void appendPacksAndConfig(AppDialogPresenter settingsPresenter) {
        settingsPresenter.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.kids_packs), option -> {
            settingsPresenter.closeDialog();
            KidsPacksPresenter.show(getContext());
        }));
        String[] update = KidsUpdateCheck.getFound(getContext());
        settingsPresenter.appendSingleButton(UiOptionItem.from(update != null ? getContext().getString(R.string.kids_update_found,
                update[0], update[1]) : getContext().getString(R.string.kids_update), option -> {
            settingsPresenter.closeDialog();
            showUpdateDialog();
        }));
        KidsUpdateCheck.checkIfDue(getContext());
        settingsPresenter.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.kids_config), option -> {
            settingsPresenter.closeDialog();
            showConfigDialog();
        }));
    }

    private void showUpdateDialog() {
        AppDialogPresenter dialog = AppDialogPresenter.instance(getContext());
        dialog.appendSingleSwitch(UiOptionItem.from(getContext().getString(R.string.kids_update_auto),
                option -> KidsUpdateCheck.setEnabled(getContext(), option.isSelected()), KidsUpdateCheck.isEnabled(getContext())));
        dialog.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.kids_update_now,
                KidsUpdateCheck.currentVersion(getContext())), option -> {
            Context context = getContext();
            new Thread(() -> {
                String[] latest = KidsUpdateCheck.checkNow(context);
                String message = latest == null ? context.getString(R.string.kids_update_error)
                        : KidsUpdateCheck.compare(latest[0], KidsUpdateCheck.currentVersion(context)) > 0
                        ? context.getString(R.string.kids_update_found, latest[0], latest[1]) : context.getString(R.string.kids_update_none);
                com.liskovsoft.smartyoutubetv2.common.utils.Utils.post(() -> MessageHelpers.showLongMessage(context, message));
            }, "KidsUpdateCheck").start();
        }));
        dialog.showDialog(getContext().getString(R.string.kids_update));
    }

    private void showConfigDialog() {
        AppDialogPresenter dialog = AppDialogPresenter.instance(getContext());
        for (boolean withVoice : new boolean[] {false, true}) {
            dialog.appendSingleButton(UiOptionItem.from(getContext().getString(withVoice ? R.string.kids_config_export_voice
                    : R.string.kids_config_export), option -> {
                dialog.closeDialog();
                try {
                    File file = KidsConfigIO.export(getContext(), withVoice);
                    MessageHelpers.showLongMessage(getContext(), getContext().getString(R.string.kids_config_exported, file.getPath()));
                } catch (Exception e) {
                    MessageHelpers.showLongMessage(getContext(), R.string.kids_config_export_error);
                }
            }));
        }
        dialog.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.kids_config_import), option -> {
            dialog.closeDialog();
            confirmConfigImport();
        }));
        dialog.showDialog(getContext().getString(R.string.kids_config));
    }

    /**
     * Never automatic: shows what changes, imports only on the parent's confirmation
     */
    private void confirmConfigImport() {
        File file = KidsConfigIO.getImportFile();
        if (!file.isFile()) {
            MessageHelpers.showLongMessage(getContext(), R.string.kids_config_import_none);
            return;
        }
        KidsConfig config;
        java.util.Map<String, Object> changes;
        try {
            config = KidsConfigIO.peek(file);
            changes = KidsConfigIO.preview(getContext(), config);
        } catch (Exception e) {
            MessageHelpers.showLongMessage(getContext(), getContext().getString(R.string.kids_config_import_error, e.getMessage()));
            return;
        }
        AppDialogPresenter dialog = AppDialogPresenter.instance(getContext());
        List<OptionItem> items = new ArrayList<>();
        for (java.util.Map.Entry<String, Object> change : changes.entrySet()) {
            items.add(UiOptionItem.from(change.getKey(), String.valueOf(change.getValue()), option -> { }, false));
        }
        if (!items.isEmpty()) {
            dialog.appendStringsCategory(getContext().getString(R.string.kids_config_import_from,
                    java.text.DateFormat.getDateTimeInstance().format(new java.util.Date(config.created))), items);
        }
        dialog.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.kids_config_import_confirm, changes.size()), option -> {
            dialog.closeDialog();
            try {
                int added = KidsConfigIO.importMerge(getContext(), file);
                mRestartApp = true;
                MessageHelpers.showLongMessage(getContext(), getContext().getString(R.string.kids_config_imported, added));
            } catch (Exception e) {
                MessageHelpers.showLongMessage(getContext(), getContext().getString(R.string.kids_config_import_error, e.getMessage()));
            }
        }));
        dialog.showDialog(getContext().getString(R.string.kids_config));
    }

    /**
     * Locked mode: lock task / screen pinning (Android 5.0+)
     */
    private void appendLockCategory(AppDialogPresenter settingsPresenter) {
        if (!KidsLockManager.isSupported()) {
            return;
        }

        boolean isDeviceOwner = KidsLockManager.isDeviceOwner(getContext());

        if (!KidsLockManager.isAvailable(getContext())) {
            settingsPresenter.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.kids_lock_on_start),
                    getContext().getString(R.string.kids_lock_unavailable),
                    option -> MessageHelpers.showLongMessage(getContext(), R.string.kids_lock_unavailable)));
            return;
        }

        settingsPresenter.appendSingleSwitch(UiOptionItem.from(getContext().getString(R.string.kids_lock_on_start),
                getContext().getString(isDeviceOwner ? R.string.kids_lock_desc_owner : R.string.kids_lock_desc_pinning),
                option -> {
                    mKidsData.setLockOnStartEnabled(option.isSelected());
                    if (option.isSelected()) {
                        KidsLockManager.lockNow();
                    }
                },
                mKidsData.isLockOnStartEnabled()));

        if (KidsLockManager.isLocked(getContext())) {
            settingsPresenter.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.kids_unlock), option -> {
                settingsPresenter.closeDialog();
                KidsLockManager.unlock();
            }));
        } else {
            settingsPresenter.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.kids_lock_now), option -> {
                settingsPresenter.closeDialog();
                KidsLockManager.lockNow();
            }));
        }

        if (isDeviceOwner) {
            settingsPresenter.appendSingleButton(UiOptionItem.from(getContext().getString(R.string.kids_clear_device_owner), option -> {
                settingsPresenter.closeDialog();
                boolean cleared = KidsLockManager.clearDeviceOwner(getContext());
                MessageHelpers.showLongMessage(getContext(),
                        cleared ? R.string.kids_device_owner_cleared : R.string.kids_device_owner_clear_error);
            }));
        }
    }
}
