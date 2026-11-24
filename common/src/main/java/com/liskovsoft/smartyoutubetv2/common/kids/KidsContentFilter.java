package com.liskovsoft.smartyoutubetv2.common.kids;

import android.content.Context;

import androidx.annotation.Nullable;

import com.liskovsoft.mediaserviceinterfaces.data.MediaFormat;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.mediaserviceinterfaces.data.MediaSubtitle;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.prefs.AllowedChannelData;

import java.util.List;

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

        Context context = GlobalPreferences.context();
        String channelId = video.channelId;
        String channelName = video.getAuthor();
        AllowedChannelData allowed = AllowedChannelData.instance(context);

        if (allowed.containsChannel(channelId, channelName)) {
            allowed.updateNameIfNeeded(channelId, channelName);
            return true;
        }

        KidsData data = KidsData.instance(context);

        if (data.getMode() != KidsData.MODE_BALANCED) {
            return false;
        }

        String text = video.getTitle();
        int ptScore = KidsLanguageDetector.ptVariantScore(text);
        String lang = KidsLanguageDetector.detectLanguage(text);

        KidsCandidateData.instance(context).record(channelId, channelName, ptScore, toTag(lang, ptScore));

        if (data.getUnknownAction() != KidsData.UNKNOWN_ALLOW_IF_LANGUAGE_OK) {
            return false;
        }

        // Only block on positive evidence of a non-allowed language
        return lang == null || isLanguageAllowed(data, lang, ptScore);
    }

    /**
     * Final gate before the playback starts (covers links, remote control, autoplay, queue).
     */
    public static boolean allowPlayback(@Nullable Video video, @Nullable MediaItemFormatInfo formatInfo) {
        if (!isActive()) {
            return true;
        }

        String channelId = formatInfo != null && formatInfo.getChannelId() != null ? formatInfo.getChannelId() :
                video != null ? video.channelId : null;
        String channelName = formatInfo != null && formatInfo.getAuthor() != null ? formatInfo.getAuthor() :
                video != null ? video.getAuthor() : null;

        Context context = GlobalPreferences.context();
        AllowedChannelData allowed = AllowedChannelData.instance(context);

        if (allowed.containsChannel(channelId, channelId == null ? channelName : null)) {
            allowed.updateNameIfNeeded(channelId, channelName);
            return true;
        }

        KidsData data = KidsData.instance(context);

        if (data.getMode() != KidsData.MODE_BALANCED) {
            return false;
        }

        String text = formatInfo != null ? join(formatInfo.getTitle(), formatInfo.getDescription()) :
                video != null ? video.getTitle() : null;
        int ptScore = KidsLanguageDetector.ptVariantScore(text);
        String lang = getMediaLanguage(formatInfo);
        if (lang == null) {
            lang = toTag(KidsLanguageDetector.detectLanguage(text), ptScore);
        }

        KidsCandidateData.instance(context).record(channelId, channelName, ptScore, lang);

        if (data.getUnknownAction() != KidsData.UNKNOWN_ALLOW_IF_LANGUAGE_OK) {
            return false;
        }

        return lang == null || isLanguageAllowed(data, lang, ptScore);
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

        if (lower.startsWith("pt")) {
            if (lower.equals("pt-br") || (lower.equals("pt") && ptScore < 0)) {
                return data.isLanguageAllowed(KidsData.LANG_PT_BR);
            }
            if (lower.equals("pt-pt") || ptScore > 0) {
                return data.isLanguageAllowed(KidsData.LANG_PT_PT);
            }
            return data.isLanguageAllowed(KidsData.LANG_PT_PT) || data.isLanguageAllowed(KidsData.LANG_PT_BR);
        }

        int dash = lower.indexOf('-');
        String base = dash != -1 ? lower.substring(0, dash) : lower;

        return data.isLanguageAllowed(base);
    }

    @Nullable
    private static String toTag(@Nullable String lang, int ptScore) {
        if (!"pt".equals(lang)) {
            return lang;
        }

        return ptScore > 0 ? KidsData.LANG_PT_PT : ptScore < 0 ? KidsData.LANG_PT_BR : lang;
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
