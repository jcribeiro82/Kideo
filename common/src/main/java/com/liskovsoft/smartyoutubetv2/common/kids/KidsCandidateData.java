package com.liskovsoft.smartyoutubetv2.common.kids;

import android.annotation.SuppressLint;
import android.content.Context;

import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * SmartTubeKids: channels seen in Balanced mode that aren't in the allow-list yet.<br/>
 * Scored with best-effort heuristics and shown to the parent as suggestions (never approved automatically).
 */
public class KidsCandidateData {
    private static final String KEY_CANDIDATES = "kids_candidate_channels";
    private static final int MAX_CANDIDATES = 150;
    @SuppressLint("StaticFieldLeak")
    private static KidsCandidateData sInstance;
    private final AppPrefs mPrefs;
    private final Map<String, Candidate> mCandidates = new LinkedHashMap<>();
    private final Runnable mPersistStateInt = this::persistStateInt;

    public static class Candidate {
        public final String channelId;
        public String channelName;
        /**
         * Sum of pt-PT (+) / pt-BR (-) text scores
         */
        public int ptScore;
        /**
         * Number of videos seen
         */
        public int samples;
        /**
         * Last detected language (text/captions/audio), may be null
         */
        public String language;
        public long lastSeenMs;

        Candidate(String channelId) {
            this.channelId = channelId;
        }
    }

    private KidsCandidateData(Context context) {
        mPrefs = AppPrefs.instance(context);
        restoreState();
    }

    public static KidsCandidateData instance(Context context) {
        if (sInstance == null) {
            sInstance = new KidsCandidateData(context.getApplicationContext());
        }

        return sInstance;
    }

    public synchronized void record(String channelId, String channelName, int ptScore, String language) {
        if (channelId == null) {
            return;
        }

        Candidate candidate = mCandidates.get(channelId);

        if (candidate == null) {
            if (mCandidates.size() >= MAX_CANDIDATES) {
                evictOldest();
            }
            candidate = new Candidate(channelId);
            mCandidates.put(channelId, candidate);
        }

        if (channelName != null) {
            candidate.channelName = channelName;
        }
        candidate.ptScore += ptScore;
        candidate.samples++;
        if (language != null) {
            candidate.language = language;
        }
        candidate.lastSeenMs = System.currentTimeMillis();

        persistState();
    }

    public synchronized void remove(String channelId) {
        mCandidates.remove(channelId);
        persistState();
    }

    public synchronized void clear() {
        mCandidates.clear();
        persistState();
    }

    /**
     * Best candidates first (pt-PT score, then number of videos seen)
     */
    public synchronized List<Candidate> getSorted() {
        List<Candidate> result = new ArrayList<>(mCandidates.values());
        Collections.sort(result, (o1, o2) -> {
            if (o1.ptScore != o2.ptScore) {
                return o2.ptScore - o1.ptScore;
            }
            return o2.samples - o1.samples;
        });
        return result;
    }

    private void evictOldest() {
        Candidate oldest = null;
        for (Candidate candidate : mCandidates.values()) {
            if (oldest == null || candidate.lastSeenMs < oldest.lastSeenMs) {
                oldest = candidate;
            }
        }
        if (oldest != null) {
            mCandidates.remove(oldest.channelId);
        }
    }

    private synchronized void restoreState() {
        String data = mPrefs.getString(KEY_CANDIDATES, null);

        if (data == null) {
            return;
        }

        try {
            JSONArray array = new JSONArray(data);
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.getJSONObject(i);
                Candidate candidate = new Candidate(item.getString("id"));
                candidate.channelName = item.has("name") ? item.optString("name", null) : null;
                candidate.ptScore = item.optInt("score");
                candidate.samples = item.optInt("samples");
                candidate.language = item.has("lang") ? item.optString("lang", null) : null;
                candidate.lastSeenMs = item.optLong("seen");
                mCandidates.put(candidate.channelId, candidate);
            }
        } catch (JSONException e) {
            e.printStackTrace();
        }
    }

    private void persistState() {
        Utils.postDelayed(mPersistStateInt, 10_000);
    }

    private synchronized void persistStateInt() {
        JSONArray array = new JSONArray();

        try {
            for (Candidate candidate : mCandidates.values()) {
                JSONObject item = new JSONObject();
                item.put("id", candidate.channelId);
                if (candidate.channelName != null) {
                    item.put("name", candidate.channelName);
                }
                item.put("score", candidate.ptScore);
                item.put("samples", candidate.samples);
                if (candidate.language != null) {
                    item.put("lang", candidate.language);
                }
                item.put("seen", candidate.lastSeenMs);
                array.put(item);
            }
        } catch (JSONException e) {
            e.printStackTrace();
        }

        mPrefs.putString(KEY_CANDIDATES, array.toString());
    }
}
