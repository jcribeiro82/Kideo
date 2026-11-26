package com.liskovsoft.smartyoutubetv2.common.kids;

import android.content.Context;

import androidx.annotation.Nullable;

import com.liskovsoft.mediaserviceinterfaces.data.MediaFormat;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.mediaserviceinterfaces.data.MediaSubtitle;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.prefs.AllowedChannelData;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * SmartTubeKids content filter.<br/>
 * <ul>
 *     <li>STRICT (default): only channels from the allow-list (reliable)</li>
 *     <li>BALANCED: allow-list + (optionally) unknown channels whose language looks allowed (best-effort).
 *     Unknown channels are recorded as suggestions for the parent.</li>
 *     <li>OFF: no filtering</li>
 * </ul>
 * Heuristics are never used to approve a channel automatically.
 */
public final class KidsContentFilter {
    private static final String LOG_TAG = "KidsFilter";

    private KidsContentFilter() {
    }

    public static boolean isActive() {
        Context context = GlobalPreferences.context();
        return context != null && KidsData.instance(context).isFilterActive();
    }

    /**
     * List filter (Home, Subscriptions, Search, Channel, Suggestions, History etc).
     */
    public static boolean allowInList(@Nullable Video video) {
        if (video == null || !isActive()) {
            return true;
        }

        // Chapters, 'more' buttons at the end of rows
        if (video.isChapter || (video.isChannel() && video.cardImageUrl == null)) {
            return true;
        }

        // Items fetched directly from an allowed channel (kids Home rows) may not carry the channel id
        if (isAllowedBySource(video.videoId)) {
            return true;
        }

        Context context = GlobalPreferences.context();
        String channelId = video.channelId;
        String channelName = video.getAuthor();
        AllowedChannelData allowed = AllowedChannelData.instance(context);

        if (allowed.containsChannel(channelId, channelName)) {
            allowed.updateNameIfNeeded(channelId, channelName);
            rememberAllowed(video.videoId);
            return true;
        }

        KidsData data = KidsData.instance(context);

        if (data.getMode() != KidsData.MODE_BALANCED) {
            return false;
        }

        String text = video.getTitle();
        int ptScore = KidsLanguageDetector.variantScore(text);
        String lang = KidsLanguageDetector.detectLanguage(text);

        KidsCandidateData.instance(context).record(channelId, channelName, ptScore, toTag(lang, ptScore));

        if (data.getUnknownAction() != KidsData.UNKNOWN_ALLOW_IF_LANGUAGE_OK) {
            return false;
        }

        // Only block on positive evidence of a non-allowed language
        boolean result = lang == null || isLanguageAllowed(data, lang, ptScore);
        if (result) {
            rememberAllowed(video.videoId);
        }
        return result;
    }

    /**
     * Final gate before the playback starts (covers links, remote control, autoplay, queue).
     */
    public static boolean allowPlayback(@Nullable Video video, @Nullable MediaItemFormatInfo formatInfo) {
        if (!isActive()) {
            return true;
        }

        String videoId = video != null ? video.videoId : formatInfo != null ? formatInfo.getVideoId() : null;
        String infoChannelId = formatInfo != null ? emptyToNull(formatInfo.getChannelId()) : null;
        String videoChannelId = video != null ? emptyToNull(video.channelId) : null;
        String infoAuthor = formatInfo != null ? emptyToNull(formatInfo.getAuthor()) : null;
        String videoAuthor = video != null ? emptyToNull(video.getAuthor()) : null;
        String channelId = infoChannelId != null ? infoChannelId : videoChannelId;
        String channelName = infoAuthor != null ? infoAuthor : videoAuthor;

        Context context = GlobalPreferences.context();
        AllowedChannelData allowed = AllowedChannelData.instance(context);

        // 1) Trust the source: the video was shown in a list that already passed the filter (kids Home, allowed channel etc).
        //    Fixes videos owned by another channel of the same artist (VEVO, '- Topic') and missing player metadata.
        if (isAllowedBySource(videoId)) {
            log(videoId, channelId, channelName, "source", true);
            return true;
        }

        // 2) Channel id from the player response or from the list item (incl. aliases), 3) normalized channel name
        if (allowed.containsChannelId(infoChannelId) || allowed.containsChannelId(videoChannelId)
                || allowed.containsName(infoAuthor) || allowed.containsName(videoAuthor)) {
            allowed.updateNameIfNeeded(channelId, channelName);
            log(videoId, channelId, channelName, "channel", true);
            return true;
        }

        KidsData data = KidsData.instance(context);

        if (data.getMode() != KidsData.MODE_BALANCED) {
            log(videoId, channelId, channelName, "strict", false);
            return false;
        }

        String text = formatInfo != null ? join(formatInfo.getTitle(), formatInfo.getDescription()) :
                video != null ? video.getTitle() : null;
        int ptScore = KidsLanguageDetector.variantScore(text);
        String lang = getMediaLanguage(formatInfo);
        if (lang == null) {
            lang = toTag(KidsLanguageDetector.detectLanguage(text), ptScore);
        }

        KidsCandidateData.instance(context).record(channelId, channelName, ptScore, lang);

        if (data.getUnknownAction() != KidsData.UNKNOWN_ALLOW_IF_LANGUAGE_OK) {
            log(videoId, channelId, channelName, "balanced-unknown", false);
            return false;
        }

        boolean result = lang == null || isLanguageAllowed(data, lang, ptScore);
        log(videoId, channelId, channelName, "balanced-lang:" + lang, result);
        return result;
    }

    /**
     * Video ids that passed the list filter (bounded, most recent kept)
     */
    private static final Map<String, Boolean> sAllowedVideoIds = new LinkedHashMap<String, Boolean>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
            return size() > 2_000;
        }
    };

    static void rememberAllowed(@Nullable String videoId) {
        if (videoId == null) {
            return;
        }

        synchronized (sAllowedVideoIds) {
            sAllowedVideoIds.put(videoId, true);
        }
    }

    private static boolean isAllowedBySource(@Nullable String videoId) {
        if (videoId == null) {
            return false;
        }

        synchronized (sAllowedVideoIds) {
            return sAllowedVideoIds.containsKey(videoId);
        }
    }

    /**
     * logcat: adb logcat -s KidsFilter
     */
    private static void log(String videoId, String channelId, String author, String source, boolean allowed) {
        android.util.Log.i(LOG_TAG, String.format("videoId=%s channelId=%s author=%s source=%s decision=%s",
                videoId, channelId, author, source, allowed ? "ALLOW" : "BLOCK"));
    }

    @Nullable
    private static String emptyToNull(@Nullable String value) {
        return value == null || value.trim().isEmpty() ? null : value;
    }

    public static boolean isChannelAllowed(@Nullable String channelId, @Nullable String channelName) {
        if (!isActive()) {
            return true;
        }

        Context context = GlobalPreferences.context();

        if (AllowedChannelData.instance(context).containsChannel(channelId, channelName)) {
            return true;
        }

        KidsData data = KidsData.instance(context);

        return data.getMode() == KidsData.MODE_BALANCED && data.getUnknownAction() == KidsData.UNKNOWN_ALLOW_IF_LANGUAGE_OK;
    }

    /**
     * Search is hidden by default in the kids build. When enabled, the results go through {@link #allowInList(Video)}.
     */
    public static boolean isSearchAllowed() {
        Context context = GlobalPreferences.context();
        return context == null || !isActive() || KidsData.instance(context).getSearchMode() == KidsData.SEARCH_FILTERED;
    }

    /**
     * Audio track (only multi-language videos, e.g. "pt-BR.4" = original) or auto-generated captions (spoken language, no region).
     */
    @Nullable
    private static String getMediaLanguage(@Nullable MediaItemFormatInfo formatInfo) {
        if (formatInfo == null) {
            return null;
        }

        List<MediaFormat> formats = formatInfo.getAdaptiveFormats();

        if (formats != null) {
            for (MediaFormat format : formats) {
                String trackId = format.getAudioTrackId(); // e.g. "pt-BR.4"
                if (trackId != null && trackId.endsWith(".4")) { // original track
                    return trackId.substring(0, trackId.indexOf('.'));
                }
            }
        }

        List<MediaSubtitle> subtitles = formatInfo.getSubtitles();

        if (subtitles != null) {
            for (MediaSubtitle subtitle : subtitles) {
                String vssId = subtitle.getVssId(); // "a.pt" = auto-generated (ASR)
                if (vssId != null && vssId.startsWith("a.") && subtitle.getLanguageCode() != null) {
                    return subtitle.getLanguageCode();
                }
            }
        }

        return null;
    }

    /**
     * @param lang e.g. "pt", "pt-BR", "pt-PT", "en", "en-US"
     */
    private static boolean isLanguageAllowed(KidsData data, String lang, int ptScore) {
        String lower = lang.toLowerCase();
        // The pack's variant against a close one (pt-PT/pt-BR, en-GB/en-US...): generic "pt" + markers
        String variant = KidsLanguageDetector.getVariantLocale();
        String other = KidsLanguageDetector.getOtherLocale();
        String variantBase = base(variant);

        if (!variant.isEmpty() && lower.startsWith(variantBase)) {
            if (lower.equals(other.toLowerCase()) || (lower.equals(variantBase) && ptScore < 0)) {
                return data.isLanguageAllowed(other);
            }
            if (lower.equals(variant.toLowerCase()) || ptScore > 0) {
                return data.isLanguageAllowed(variant);
            }
            return data.isLanguageAllowed(variant) || data.isLanguageAllowed(other) || data.isLanguageAllowed(variantBase);
        }

        int dash = lower.indexOf('-');
        String base = dash != -1 ? lower.substring(0, dash) : lower;

        return data.isLanguageAllowed(base);
    }

    @Nullable
    private static String toTag(@Nullable String lang, int ptScore) {
        String variant = KidsLanguageDetector.getVariantLocale();
        if (lang == null || variant.isEmpty() || !lang.equals(base(variant))) {
            return lang;
        }

        return ptScore > 0 ? variant : ptScore < 0 ? KidsLanguageDetector.getOtherLocale() : lang;
    }

    private static String base(String locale) {
        int dash = locale.indexOf('-');
        return (dash != -1 ? locale.substring(0, dash) : locale).toLowerCase();
    }

    private static String join(String first, String second) {
        if (first == null) {
            return second;
        }
        if (second == null) {
            return first;
        }
        return first + "\n" + second;
    }
}
