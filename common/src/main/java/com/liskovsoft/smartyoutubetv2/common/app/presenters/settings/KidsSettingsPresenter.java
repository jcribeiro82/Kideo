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
import com.liskovsoft.smartyoutubetv2.common.kids.KidsCandidateData.Candidate;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsData;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsLockManager;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsManager;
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

    private void showInt() {
        AppDialogPresenter settingsPresenter = AppDialogPresenter.instance(getContext());

        appendModeCategory(settingsPresenter);
        appendChannelsButton(settingsPresenter);
        appendSuggestionsButton(settingsPresenter);
        appendLanguagesCategory(settingsPresenter);
        appendUnknownCategory(settingsPresenter);
        appendHighlightsCategory(settingsPresenter);
        appendQuizCategory(settingsPresenter);
        appendSearchCategory(settingsPresenter);
        appendMiscCategory(settingsPresenter);
        appendLockCategory(settingsPresenter);

        settingsPresenter.showDialog(getContext().getString(R.string.kids_settings_title), () -> {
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

        for (String lang : KidsData.SUPPORTED_LANGUAGES) {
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
     * 'Destaques' row at the top of the kids Home (title keywords, e.g. Spidey)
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
            int[][] frequencies = {{1, R.string.kids_quiz_every_1}, {2, R.string.kids_quiz_every_2}, {3, R.string.kids_quiz_every_3},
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
                    R.string.kids_quiz_cat_colours, R.string.kids_quiz_cat_shapes};
            for (int i = 0; i < KidsData.QUIZ_CATEGORIES.length; i++) {
                String category = KidsData.QUIZ_CATEGORIES[i];
                categories.add(UiOptionItem.from(getContext().getString(names[i]),
                        option -> mKidsData.setQuizCategoryEnabled(category, option.isSelected()),
                        mKidsData.isQuizCategoryEnabled(category)));
            }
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

        settingsPresenter.appendCheckedCategory(getContext().getString(R.string.kids_other), options);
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
