package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.annotation.SuppressLint;
import android.content.Context;
import android.util.Pair;

import androidx.annotation.Nullable;

import com.liskovsoft.smartyoutubetv2.common.utils.Utils;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * SmartTubeKids: the channel allow-list (modelled on {@link BlockedChannelData}).<br/>
 * Channels are keyed by channel id (UC...). The name is used as a fallback when a list item lacks the channel id.
 */
public class AllowedChannelData {
    private static final String ALLOWED_CHANNEL_DATA = "kids_allowed_channel_data";
    private static final Pattern CHANNEL_ID = Pattern.compile("(UC[0-9A-Za-z_-]{22})");
    @SuppressLint("StaticFieldLeak")
    private static AllowedChannelData sInstance;
    private final AppPrefs mPrefs;
    // channelId -> channelName (name may be null)
    private final Map<String, String> mChannels = new LinkedHashMap<>();
    // normalized name -> channelId
    private final Map<String, String> mNames = new LinkedHashMap<>();
    private final Runnable mPersistStateInt = this::persistStateInt;

    private AllowedChannelData(Context context) {
        mPrefs = AppPrefs.instance(context);
        restoreState();
    }

    public static AllowedChannelData instance(Context context) {
        if (sInstance == null) {
            sInstance = new AllowedChannelData(context.getApplicationContext());
        }

        return sInstance;
    }

    /**
     * Extracts a channel id from a raw id or url (e.g. https://www.youtube.com/channel/UCxxxx).<br/>
     * NOTE: handles (@name) and custom urls can't be resolved offline.
     */
    @Nullable
    public static String extractChannelId(String text) {
        if (text == null) {
            return null;
        }

        Matcher matcher = CHANNEL_ID.matcher(text);

        return matcher.find() ? matcher.group(1) : null;
    }

    public synchronized boolean addChannel(String channelId, String channelName) {
        if (channelId == null) {
            return false;
        }

        boolean isNew = !mChannels.containsKey(channelId);
        String oldName = mChannels.get(channelId);
        mChannels.put(channelId, channelName != null ? channelName : oldName);
        updateNames();
        persistState();

        return isNew;
    }

    public synchronized void removeChannel(String channelId, String channelName) {
        if (channelId == null) {
            String name = normalize(channelName);
            channelId = name != null ? mNames.get(name) : null;
        }

        if (channelId == null) {
            return;
        }

        mChannels.remove(channelId);
        updateNames();
        persistState();
    }

    /**
     * Match by id first. Fallback to the name when the id is missing (e.g. some TV tiles).
     */
    public synchronized boolean containsChannel(String channelId, String channelName) {
        if (mChannels.isEmpty()) {
            return false;
        }

        if (channelId != null) {
            return mChannels.containsKey(channelId);
        }

        String name = normalize(channelName);

        return name != null && mNames.containsKey(name);
    }

    /**
     * Remember the channel name when we see an allowed channel (imported ids don't have names).
     */
    public synchronized void updateNameIfNeeded(String channelId, String channelName) {
        if (channelId == null || channelName == null || !mChannels.containsKey(channelId) || mChannels.get(channelId) != null) {
            return;
        }

        mChannels.put(channelId, channelName);
        updateNames();
        persistState();
    }

    public synchronized List<Pair<String, String>> getChannelIdsWithNames() {
        List<Pair<String, String>> result = new ArrayList<>();

        for (Map.Entry<String, String> entry : mChannels.entrySet()) {
            result.add(new Pair<>(entry.getKey(), entry.getValue()));
        }

        return result;
    }

    public synchronized String[] getChannelIds() {
        return mChannels.keySet().toArray(new String[0]);
    }

    public synchronized int getChannelCount() {
        return mChannels.size();
    }

    public synchronized boolean isEmpty() {
        return mChannels.isEmpty();
    }

    /**
     * Import channels, one per line. Lines starting with '#' are comments (ignored).<br/>
     * Accepted formats:<br/>
     * <code>UCxxxxxxxxxxxxxxxxxxxxxx | Channel name | notes</code><br/>
     * <code>UCxxxxxxxxxxxxxxxxxxxxxx # Channel name</code><br/>
     * <code>https://www.youtube.com/channel/UCxxxxxxxxxxxxxxxxxxxxxx</code><br/>
     * NOTE: @handle urls can't be resolved offline and are skipped.
     * @return number of new channels
     */
    public int importFromText(String text) {
        int added = 0;

        for (Pair<String, String> channel : parseText(text)) {
            if (addChannel(channel.first, channel.second)) {
                added++;
            }
        }

        return added;
    }

    /**
     * Parses the allow-list text format (see {@link #importFromText(String)}).
     * @return list of channelId -> channel name (the name may be null)
     */
    public static List<Pair<String, String>> parseText(String text) {
        List<Pair<String, String>> result = new ArrayList<>();

        if (text == null) {
            return result;
        }

        for (String rawLine : text.split("[\\r\\n]+")) {
            String line = rawLine.trim();

            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }

            String name = null;
            String idPart = line;
            int pipeIdx = line.indexOf('|');
            int commentIdx = line.indexOf('#');

            if (pipeIdx != -1) { // id | name | notes
                String[] fields = line.split("\\|");
                idPart = fields[0];
                name = fields.length > 1 ? fields[1].trim() : null;
            } else if (commentIdx != -1) { // id # name
                idPart = line.substring(0, commentIdx);
                name = line.substring(commentIdx + 1).trim();
            }

            if (name != null && name.isEmpty()) {
                name = null;
            }

            String id = extractChannelId(idPart);

            if (id == null) {
                continue;
            }

            result.add(new Pair<>(id, name));
        }

        return result;
    }

    public synchronized String exportToText() {
        StringBuilder result = new StringBuilder("# SmartTubeKids - canais permitidos (formato: ID do canal | nome)\n");

        for (Map.Entry<String, String> entry : mChannels.entrySet()) {
            result.append(entry.getKey());
            if (entry.getValue() != null) {
                result.append(" | ").append(entry.getValue());
            }
            result.append("\n");
        }

        return result.toString();
    }

    public void persistNow() {
        Utils.post(mPersistStateInt);
    }

    @Nullable
    private static String normalize(String name) {
        return name != null ? name.trim().toLowerCase(Locale.ROOT) : null;
    }

    private void updateNames() {
        mNames.clear();
        for (Map.Entry<String, String> entry : mChannels.entrySet()) {
            String name = normalize(entry.getValue());
            if (name != null && !name.isEmpty()) {
                mNames.put(name, entry.getKey());
            }
        }
    }

    private synchronized void restoreState() {
        mChannels.clear();
        String data = mPrefs.getString(ALLOWED_CHANNEL_DATA, null);

        if (data != null) {
            try {
                JSONArray array = new JSONArray(data);
                for (int i = 0; i < array.length(); i++) {
                    JSONObject item = array.getJSONObject(i);
                    String id = item.optString("id", null);
                    String name = item.has("name") ? item.optString("name", null) : null;
                    if (id != null) {
                        mChannels.put(id, name);
                    }
                }
            } catch (JSONException e) {
                e.printStackTrace();
            }
        }

        updateNames();
    }

    private void persistState() {
        Utils.postDelayed(mPersistStateInt, 1_000);
    }

    private synchronized void persistStateInt() {
        JSONArray array = new JSONArray();

        try {
            for (Map.Entry<String, String> entry : mChannels.entrySet()) {
                JSONObject item = new JSONObject();
                item.put("id", entry.getKey());
                if (entry.getValue() != null) {
                    item.put("name", entry.getValue());
                }
                array.put(item);
            }
        } catch (JSONException e) {
            e.printStackTrace();
        }

        mPrefs.putString(ALLOWED_CHANNEL_DATA, array.toString());
    }
}
