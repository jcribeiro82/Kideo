package com.liskovsoft.smartyoutubetv2.common.kids.cache;

import android.content.Context;
import android.net.Uri;

import androidx.annotation.Nullable;

import com.google.android.exoplayer2.offline.StreamKey;
import com.google.android.exoplayer2.source.dash.manifest.AdaptationSet;
import com.google.android.exoplayer2.source.dash.manifest.DashManifest;
import com.google.android.exoplayer2.source.dash.manifest.Period;
import com.google.android.exoplayer2.source.dash.manifest.Representation;
import com.google.android.exoplayer2.upstream.DataSource;
import com.google.android.exoplayer2.upstream.DataSpec;
import com.google.android.exoplayer2.upstream.FileDataSourceFactory;
import com.google.android.exoplayer2.upstream.cache.Cache;
import com.google.android.exoplayer2.upstream.cache.CacheDataSink;
import com.google.android.exoplayer2.upstream.cache.CacheDataSinkFactory;
import com.google.android.exoplayer2.upstream.cache.CacheDataSource;
import com.google.android.exoplayer2.upstream.cache.CacheDataSourceFactory;
import com.google.android.exoplayer2.upstream.cache.CacheKeyFactory;
import com.google.android.exoplayer2.upstream.cache.ContentMetadataMutations;
import com.liskovsoft.mediaserviceinterfaces.data.MediaFormat;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsPerf;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * SmartTubeKids video cache for the ADAPTIVE (DASH) path. YouTube rarely sends the progressive itag 18 now, so the
 * player gets separate video and audio files (one URL per itag, read in byte ranges).
 * <ul>
 *     <li>When the cache is on, the manifest keeps ONE video track (AVC, ≤ 360p) and ONE audio track (AAC), always
 *     chosen the same way, so a replay asks for the same bytes.</li>
 *     <li>Cache key = videoId + "_" + itag (the googlevideo URLs expire); the position inside the file is the byte
 *     range of the request, so every segment (and the init/index ranges) lands in the right place.</li>
 *     <li>The content length (clen) is written to the cache metadata, so "fully cached" can be checked for
 *     the video + audio pair.</li>
 *     <li>The format details (itag, mime, codecs, size, clen, init/index ranges) are saved in the stats, so a fully
 *     cached video is rebuilt as a local manifest and starts without any player request (also offline).</li>
 * </ul>
 * SABR-only answers (no URLs, a POST streaming protocol) aren't cacheable; it's logged in KidsPerf.
 */
public final class KidsDashCache {
    private static final int MAX_VIDEO_HEIGHT = 360;
    private static final String AUDIO_ITAG_PREFERRED = "140"; // AAC 128 kbps

    /**
     * The chosen pair for the current video
     */
    public static final class Pair {
        public final String videoId;
        public final MediaFormat video;
        public final MediaFormat audio;

        Pair(String videoId, MediaFormat video, MediaFormat audio) {
            this.videoId = videoId;
            this.video = video;
            this.audio = audio;
        }
    }

    private KidsDashCache() {
    }

    /**
     * KidsPerf: what YouTube offered for this video (decides if it can be cached)
     */
    public static void logOffered(String videoId, @Nullable MediaItemFormatInfo info) {
        if (info == null) {
            return;
        }

        StringBuilder adaptive = new StringBuilder();
        int dash = 0;
        int sabr = 0;
        if (info.getAdaptiveFormats() != null) {
            for (MediaFormat format : info.getAdaptiveFormats()) {
                if (format.getFormatType() == MediaFormat.FORMAT_TYPE_SABR) {
                    sabr++;
                } else if (format.getFormatType() == MediaFormat.FORMAT_TYPE_DASH) {
                    dash++;
                }
                if (adaptive.length() > 0) {
                    adaptive.append(' ');
                }
                adaptive.append(format.getITag()).append(':').append(shortMime(format.getMimeType()));
                if (format.getHeight() > 0) {
                    adaptive.append(format.getHeight()).append('p');
                }
                if (format.getUrl() == null) {
                    adaptive.append("(nourl)");
                }
                if (format.isOtf()) {
                    adaptive.append("(otf)");
                }
            }
        }

        StringBuilder legacy = new StringBuilder();
        if (info.getUrlFormats() != null) {
            for (MediaFormat format : info.getUrlFormats()) {
                legacy.append(format.getITag()).append(' ');
            }
        }

        KidsPerf.log("video cache: offered %s: progressive=[%s] dash=%d sabr=%d sabrUrl=%s live=%s adaptive=[%s]", videoId,
                legacy.toString().trim(), dash, sabr, info.getServerAbrStreamingUrl() != null, info.isLive(), adaptive);
    }

    /**
     * One AVC video (≤ 360p, else the smallest AVC) and one AAC audio (itag 140 if present), both plain DASH files
     * with URL, clen and init/index ranges. Null when the answer can't be cached.
     */
    @Nullable
    public static Pair pick(String videoId, MediaItemFormatInfo info) {
        if (info == null || info.isLive() || info.getAdaptiveFormats() == null) {
            return null;
        }

        MediaFormat video = null;
        MediaFormat audio = null;

        for (MediaFormat format : info.getAdaptiveFormats()) {
            if (!isCacheable(format)) {
                continue;
            }
            String mime = format.getMimeType();
            if (mime.startsWith("video/mp4") && mime.contains("avc1")) {
                video = betterVideo(video, format);
            } else if (mime.startsWith("audio/mp4") && !format.isDrc() && isOriginalAudio(format)) {
                audio = betterAudio(audio, format);
            }
        }

        if (video == null || audio == null) {
            KidsPerf.log("video cache: %s no cacheable DASH pair (video %s, audio %s)", videoId,
                    video != null ? video.getITag() : "-", audio != null ? audio.getITag() : "-");
            return null;
        }

        return new Pair(videoId, video, audio);
    }

    private static boolean isCacheable(MediaFormat format) {
        return format.getFormatType() == MediaFormat.FORMAT_TYPE_DASH && format.getUrl() != null && !format.isOtf()
                && format.getMimeType() != null && format.getITag() != null
                && format.getSegmentUrlList() == null && format.getGlobalSegmentList() == null
                && isRange(format.getInit()) && isRange(format.getIndex()) && parseLong(format.getClen()) > 0;
    }

    private static boolean isOriginalAudio(MediaFormat format) {
        String track = format.getAudioTrackId();
        return track == null || track.endsWith(".4"); // ".4" = original language (dubbed tracks are skipped)
    }

    private static MediaFormat betterVideo(@Nullable MediaFormat current, MediaFormat candidate) {
        if (current == null) {
            return candidate;
        }
        int c = current.getHeight();
        int n = candidate.getHeight();
        boolean cOk = c <= MAX_VIDEO_HEIGHT;
        boolean nOk = n <= MAX_VIDEO_HEIGHT;
        if (cOk != nOk) {
            return nOk ? candidate : current;
        }
        if (n != c) {
            return cOk ? (n > c ? candidate : current) : (n < c ? candidate : current); // highest ≤ 360p, else the smallest
        }
        return parseLong(candidate.getBitrate()) < parseLong(current.getBitrate()) ? candidate : current; // e.g. lower fps
    }

    private static MediaFormat betterAudio(@Nullable MediaFormat current, MediaFormat candidate) {
        if (current == null) {
            return candidate;
        }
        if (AUDIO_ITAG_PREFERRED.equals(current.getITag())) {
            return current;
        }
        if (AUDIO_ITAG_PREFERRED.equals(candidate.getITag())) {
            return candidate;
        }
        return parseLong(candidate.getBitrate()) > parseLong(current.getBitrate()) ? candidate : current;
    }

    /**
     * Keeps only the chosen video and audio representations (no switching, so replays hit the same cache keys)
     */
    @Nullable
    public static DashManifest filter(DashManifest manifest, Pair pair) {
        List<StreamKey> keys = new ArrayList<>();
        boolean hasVideo = false;
        boolean hasAudio = false;

        for (int p = 0; p < manifest.getPeriodCount(); p++) {
            Period period = manifest.getPeriod(p);
            for (int g = 0; g < period.adaptationSets.size(); g++) {
                AdaptationSet set = period.adaptationSets.get(g);
                for (int r = 0; r < set.representations.size(); r++) {
                    Representation representation = set.representations.get(r);
                    String id = representation.format.id;
                    if (representation.format.isDrc) {
                        continue;
                    }
                    if (!hasVideo && pair.video.getITag().equals(id)) {
                        keys.add(new StreamKey(p, g, r));
                        hasVideo = true;
                    } else if (!hasAudio && pair.audio.getITag().equals(id)) {
                        keys.add(new StreamKey(p, g, r));
                        hasAudio = true;
                    }
                }
            }
        }

        if (!hasVideo || !hasAudio) {
            KidsPerf.log("video cache: %s chosen tracks not in the manifest (video %s, audio %s)", pair.videoId, hasVideo, hasAudio);
            return null;
        }

        return manifest.copy(keys);
    }

    /**
     * Cache data source for the DASH chunks of one video: key = videoId + itag (from the URL), position = byte range
     */
    public static DataSource.Factory wrap(Cache cache, DataSource.Factory upstream, String videoId) {
        CacheKeyFactory keyFactory = new CacheKeyFactory() {
            @Override
            public String buildCacheKey(DataSpec dataSpec) {
                String itag = itagOf(dataSpec.uri);
                if (itag != null) {
                    return KidsVideoCache.key(videoId, itag);
                }
                return dataSpec.key != null ? dataSpec.key : dataSpec.uri.toString();
            }

            @Override
            public int maxDownloadParallelSegments() {
                return 1;
            }
        };
        return new CacheDataSourceFactory(cache, upstream, new FileDataSourceFactory(),
                new CacheDataSinkFactory(cache, CacheDataSink.DEFAULT_FRAGMENT_SIZE),
                CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR, null, keyFactory);
    }

    /**
     * Writes the file sizes to the cache metadata (needed to know when a track is complete)
     */
    public static void setContentLengths(Cache cache, Pair pair) {
        setContentLength(cache, KidsVideoCache.key(pair.videoId, pair.video.getITag()), parseLong(pair.video.getClen()));
        setContentLength(cache, KidsVideoCache.key(pair.videoId, pair.audio.getITag()), parseLong(pair.audio.getClen()));
    }

    private static void setContentLength(Cache cache, String key, long length) {
        try {
            ContentMetadataMutations mutations = new ContentMetadataMutations();
            ContentMetadataMutations.setContentLength(mutations, length);
            cache.applyContentMetadataMutations(key, mutations);
        } catch (Exception e) {
            KidsPerf.log("video cache: can't set the length of %s: %s", key, e.getMessage());
        }
    }

    /**
     * Format details saved with the stats (for the local manifest)
     */
    public static String toJson(Pair pair, @Nullable String lengthSeconds) {
        try {
            JSONObject json = new JSONObject();
            json.put("v", trackJson(pair.video));
            json.put("a", trackJson(pair.audio));
            json.putOpt("len", lengthSeconds);
            return json.toString();
        } catch (Exception e) {
            return null;
        }
    }

    private static JSONObject trackJson(MediaFormat format) throws Exception {
        JSONObject json = new JSONObject();
        json.put("itag", format.getITag());
        json.put("mime", format.getMimeType());
        json.put("w", format.getWidth());
        json.put("h", format.getHeight());
        json.putOpt("fps", format.getFps());
        json.putOpt("br", format.getBitrate());
        json.put("clen", format.getClen());
        json.put("init", format.getInit());
        json.put("index", format.getIndex());
        json.putOpt("asr", format.getAudioSamplingRate());
        return json;
    }

    /**
     * A local DASH manifest for a fully cached pair. The URLs point to an invalid host: every byte comes from the cache.
     */
    @Nullable
    public static InputStream buildLocalMpd(String formatsJson, long durationMs) {
        try {
            JSONObject json = new JSONObject(formatsJson);
            JSONObject video = json.getJSONObject("v");
            JSONObject audio = json.getJSONObject("a");
            double seconds = durationMs > 0 ? durationMs / 1000.0 : parseDouble(json.optString("len", "0"));
            if (seconds <= 0) {
                return null;
            }
            String duration = String.format(Locale.ROOT, "PT%.3fS", seconds);
            StringBuilder mpd = new StringBuilder();
            mpd.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
                    .append("<MPD xmlns=\"urn:mpeg:DASH:schema:MPD:2011\" type=\"static\" minBufferTime=\"PT1.5S\"")
                    .append(" profiles=\"urn:mpeg:dash:profile:isoff-on-demand:2011\" mediaPresentationDuration=\"").append(duration).append("\">\n")
                    .append("<Period duration=\"").append(duration).append("\">\n");
            appendSet(mpd, 0, video, true);
            appendSet(mpd, 1, audio, false);
            mpd.append("</Period>\n</MPD>\n");
            return new ByteArrayInputStream(mpd.toString().getBytes(Charset.forName("UTF-8")));
        } catch (Exception e) {
            KidsPerf.log("video cache: bad saved formats: %s", e.getMessage());
            return null;
        }
    }

    private static void appendSet(StringBuilder mpd, int id, JSONObject track, boolean isVideo) {
        String mime = track.optString("mime", "");
        String type = mime.contains(";") ? mime.substring(0, mime.indexOf(';')).trim() : mime.trim();
        String codecs = "";
        int c = mime.indexOf("codecs=\"");
        if (c != -1) {
            int end = mime.indexOf('"', c + 8);
            codecs = end != -1 ? mime.substring(c + 8, end) : "";
        }
        String itag = track.optString("itag");
        mpd.append("<AdaptationSet id=\"").append(id).append("\" mimeType=\"").append(type).append("\" subsegmentAlignment=\"true\">\n")
                .append("<Representation id=\"").append(itag).append("\" codecs=\"").append(codecs)
                .append("\" bandwidth=\"").append(parseLong(track.optString("br", "0"))).append('"');
        if (isVideo) {
            mpd.append(" width=\"").append(track.optInt("w")).append("\" height=\"").append(track.optInt("h")).append('"');
            String fps = track.optString("fps", "");
            if (!fps.isEmpty()) {
                mpd.append(" frameRate=\"").append(fps).append('"');
            }
            mpd.append(">\n");
        } else {
            String asr = track.optString("asr", "");
            mpd.append(" audioSamplingRate=\"").append(asr.isEmpty() ? "44100" : asr).append("\">\n")
                    .append("<AudioChannelConfiguration schemeIdUri=\"urn:mpeg:dash:23003:3:audio_channel_configuration:2011\" value=\"2\"/>\n");
        }
        mpd.append("<BaseURL>").append(KidsVideoCache.OFFLINE_URL.replace("&", "&amp;")).append(itag).append("</BaseURL>\n")
                .append("<SegmentBase indexRange=\"").append(track.optString("index")).append("\" indexRangeExact=\"true\">")
                .append("<Initialization range=\"").append(track.optString("init")).append("\"/></SegmentBase>\n")
                .append("</Representation>\n</AdaptationSet>\n");
    }

    @Nullable
    static String itagOf(@Nullable Uri uri) {
        try {
            return uri != null ? uri.getQueryParameter("itag") : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean isRange(@Nullable String range) {
        return range != null && range.contains("-") && !"0-0".equals(range);
    }

    static long parseLong(@Nullable String value) {
        try {
            return value != null ? Long.parseLong(value.trim()) : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static double parseDouble(@Nullable String value) {
        try {
            return value != null ? Double.parseDouble(value.trim()) : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String shortMime(@Nullable String mime) {
        if (mime == null) {
            return "?";
        }
        String codec = mime.contains("avc1") ? "avc" : mime.contains("vp9") || mime.contains("vp09") ? "vp9" :
                mime.contains("av01") ? "av1" : mime.contains("mp4a") ? "aac" : mime.contains("opus") ? "opus" : "";
        return (mime.startsWith("video") ? "v" : mime.startsWith("audio") ? "a" : "") + codec;
    }

    static boolean isFullyCached(Context context, String videoId, @Nullable String videoItag, @Nullable String audioItag) {
        return videoItag != null && audioItag != null && KidsVideoCache.checkFullyCached(context, videoId, videoItag) > 0
                && KidsVideoCache.checkFullyCached(context, videoId, audioItag) > 0;
    }
}
