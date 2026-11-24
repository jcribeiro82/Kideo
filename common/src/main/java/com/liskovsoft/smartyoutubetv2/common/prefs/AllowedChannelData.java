package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.annotation.SuppressLint;
import android.content.Context;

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
 * Channels are keyed by channel id (UC...). The name is used as a fallback when a list item lacks the channel id.<br/>
 * A channel can be kept in the list but disabled (shown unticked in the parent settings).
 */
public class AllowedChannelData {
    private static final String ALLOWED_CHANNEL_DATA = "kids_allowed_channel_data";
    private static final Pattern CHANNEL_ID = Pattern.compile("(UC[0-9A-Za-z_-]{22})");
    @SuppressLint("StaticFieldLeak")
    private static AllowedChannelData sInstance;
    private final AppPrefs mPrefs;
    // channelId -> entry
    private final Map<String, Entry> mChannels = new LinkedHashMap<>();
    // normalized name -> channelId (enabled channels only)
    private final Map<String, String> mNames = new LinkedHashMap<>();
    private final Runnable mPersistStateInt = this::persistStateInt;

    public static class Entry {
        public final String channelId;
        public String channelName;
        public boolean enabled;

        public Entry(String channelId, String channelName, boolean enabled) {
            this.channelId = channelId;
            this.channelName = channelName;
            this.enabled = enabled;
        }
    }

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

    /**
     * Add (or enable) a channel
     * @return true if the channel is new
     */
    public synchronized boolean addChannel(String channelId, String channelName) {
        if (channelId == null) {
            return false;
        }

        Entry entry = mChannels.get(channelId);
        boolean isNew = entry == null;

        if (isNew) {
            mChannels.put(channelId, new Entry(channelId, channelName, true));
        } else {
            entry.enabled = true;
            if (channelName != null) {
                entry.channelName = channelName;
            }
        }

        updateNames();
        persistState();

        return isNew;
    }

    /**
     * Add a channel only if it isn't in the list yet (never changes the parent's choice)
     * @return true if the channel was added
     */
    public synchronized boolean addChannelIfNew(String channelId, String channelName, boolean enabled) {
        if (channelId == null || mChannels.containsKey(channelId)) {
            return false;
        }

        mChannels.put(channelId, new Entry(channelId, channelName, enabled));
        updateNames();
        persistState();

        return true;
    }

    /**
     * Enable/disable a channel (by id or, as a fallback, by name). Disabled channels stay in the list.
     */
    public synchronized void setChannelEnabled(String channelId, String channelName, boolean enabled) {
        Entry entry = findEntry(channelId, channelName);

        if (entry == null) {
            return;
        }

        entry.enabled = enabled;
        updateNames();
        persistState();
    }

    /**
     * Remove a channel from the list completely
     */
    public synchronized void removeChannel(String channelId, String channelName) {
        Entry entry = findEntry(channelId, channelName);

        if (entry == null) {
            return;
        }

        mChannels.remove(entry.channelId);
        updateNames();
        persistState();
    }

    /**
     * Is the channel allowed (enabled)? Match by id first. Fallback to the name when the id is missing (e.g. some TV tiles).
     */
    public synchronized boolean containsChannel(String channelId, String channelName) {
        if (mChannels.isEmpty()) {
            return false;
        }

        if (channelId != null) {
            Entry entry = mChannels.get(channelId);
            return entry != null && entry.enabled;
        }

        String name = normalize(channelName);

        return name != null && mNames.containsKey(name);
    }

    /**
     * Remember the channel name when we see an allowed channel (imported ids may not have names).
     */
    public synchronized void updateNameIfNeeded(String channelId, String channelName) {
        if (channelId == null || channelName == null) {
            return;
        }

        Entry entry = mChannels.get(channelId);

        if (entry == null || entry.channelName != null) {
            return;
        }

        entry.channelName = channelName;
        updateNames();
        persistState();
    }

    /**
     * All channels (enabled and disabled)
     */
    public synchronized List<Entry> getEntries() {
        return new ArrayList<>(mChannels.values());
    }

    /**
     * Enabled channels only
     */
    public synchronized List<Entry> getEnabledEntries() {
        List<Entry> result = new ArrayList<>();

        for (Entry entry : mChannels.values()) {
            if (entry.enabled) {
                result.add(entry);
            }
        }

        return result;
    }

    public synchronized int getChannelCount() {
        return getEnabledEntries().size();
    }

    public synchronized boolean isEmpty() {
        return getChannelCount() == 0;
    }

    /**
     * Import channels, one per line. Lines starting with '#' are comments (ignored).<br/>
     * Accepted formats:<br/>
     * <code>UCxxxxxxxxxxxxxxxxxxxxxx | Channel name | notes</code><br/>
     * <code>- UCxxxxxxxxxxxxxxxxxxxxxx | Channel name</code> (added disabled, the parent can tick it later)<br/>
     * <code>UCxxxxxxxxxxxxxxxxxxxxxx # Channel name</code><br/>
     * <code>https://www.youtube.com/channel/UCxxxxxxxxxxxxxxxxxxxxxx</code><br/>
     * Channels that are already in the list aren't changed.<br/>
     * NOTE: @handle urls can't be resolved offline and are skipped.
     * @return number of new channels
     */
    public int importFromText(String text) {
        int added = 0;

        for (Entry entry : parseText(text)) {
            if (addChannelIfNew(entry.channelId, entry.channelName, entry.enabled)) {
                added++;
            } else {
                updateNameIfNeeded(entry.channelId, entry.channelName);
            }
        }

        return added;
    }

    /**
     * Parses the allow-list text format (see {@link #importFromText(String)}).
     */
    public static List<Entry> parseText(String text) {
        List<Entry> result = new ArrayList<>();

        if (text == null) {
            return result;
        }

        for (String rawLine : text.split("[\\r\\n]+")) {
            String line = rawLine.trim();

            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }

            boolean enabled = true;

            if (line.startsWith("- ") || line.startsWith("-UC")) { // disabled channel
                enabled = false;
                line = line.substring(1).trim();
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

            result.add(new Entry(id, name, enabled));
        }

        return result;
    }

    public synchronized String exportToText() {
        StringBuilder result = new StringBuilder(
                "# SmartTubeKids - canais permitidos (formato: ID do canal | nome; '- ' no início = desativado)\n");

        for (Entry entry : mChannels.values()) {
            if (!entry.enabled) {
                result.append("- ");
            }
            result.append(entry.channelId);
            if (entry.channelName != null) {
                result.append(" | ").append(entry.channelName);
            }
            result.append("\n");
        }

        return result.toString();
    }

    public void persistNow() {
        Utils.post(mPersistStateInt);
    }

    @Nullable
    private Entry findEntry(String channelId, String channelName) {
        if (channelId == null) {
            String name = normalize(channelName);
            if (name != null) {
                for (Entry entry : mChannels.values()) {
                    if (name.equals(normalize(entry.channelName))) {
                        return entry;
                    }
                }
            }
            return null;
        }

        return mChannels.get(channelId);
    }

    @Nullable
    private static String normalize(String name) {
        return name != null ? name.trim().toLowerCase(Locale.ROOT) : null;
    }

    private void updateNames() {
        mNames.clear();
        for (Entry entry : mChannels.values()) {
            String name = normalize(entry.channelName);
            if (entry.enabled && name != null && !name.isEmpty()) {
                mNames.put(name, entry.channelId);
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
                    boolean enabled = !item.optBoolean("disabled", false);
                    if (id != null) {
                        mChannels.put(id, new Entry(id, name, enabled));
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
            for (Entry entry : mChannels.values()) {
                JSONObject item = new JSONObject();
                item.put("id", entry.channelId);
                if (entry.channelName != null) {
                    item.put("name", entry.channelName);
                }
                if (!entry.enabled) {
                    item.put("disabled", true);
                }
                array.put(item);
            }
        } catch (JSONException e) {
            e.printStackTrace();
        }

        mPrefs.putString(ALLOWED_CHANNEL_DATA, array.toString());
    }
}
