package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.annotation.SuppressLint;
import android.content.Context;

import androidx.annotation.Nullable;

import com.liskovsoft.sharedutils.helpers.Helpers;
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
import java.text.Normalizer;

/**
 * SmartTubeKids: the channel allow-list (modelled on {@link BlockedChannelData}).<br/>
 * Channels are keyed by channel id (UC...). The name is used as a fallback when a list item lacks the channel id.<br/>
 * A channel can be kept in the list but disabled (shown unticked in the parent settings).
 */
public class AllowedChannelData {
    private static final String ALLOWED_CHANNEL_DATA = "kids_allowed_channel_data";
    private static final Pattern CHANNEL_ID = Pattern.compile("(UC[0-9A-Za-z_-]{22})");
    private static final String[] NAME_SUFFIXES = {"topic", "vevo", "oficial", "official"};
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
        /**
         * No dialogue (works in any language), e.g. 'sem diálogos' in the notes column
         */
        public boolean wordless;
        /**
         * Calm content ('calma'/'calmo' in the notes column): the only rows in the 30 min before bedtime
         */
        public boolean calm;
        /**
         * Section from the seed file ('# Section' header above the channel), used for the kids Home rows. May be null.
         */
        public String section;
        /**
         * Other channels of the same artist/brand (e.g. VEVO or '- Topic' channels that own the music videos)
         */
        public final List<String> aliases = new ArrayList<>();

        public Entry(String channelId, String channelName, boolean enabled) {
            this.channelId = channelId;
            this.channelName = channelName;
            this.enabled = enabled;
        }
    }

    // alias channelId -> main channelId
    private final Map<String, String> mAliases = new LinkedHashMap<>();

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
        return containsChannelId(channelId) || containsName(channelName);
    }

    /**
     * Enabled channel by id or alias id
     */
    public synchronized boolean containsChannelId(String channelId) {
        if (channelId == null || mChannels.isEmpty()) {
            return false;
        }

        Entry entry = mChannels.get(channelId);

        if (entry == null) {
            String mainId = mAliases.get(channelId);
            entry = mainId != null ? mChannels.get(mainId) : null;
        }

        return entry != null && entry.enabled;
    }

    /**
     * Enabled channel by name (case, accents, spaces, 'VEVO', '- Topic', 'Oficial' ignored)
     */
    public synchronized boolean containsName(String channelName) {
        String name = normalize(channelName);

        return name != null && !name.isEmpty() && mNames.containsKey(name);
    }

    /**
     * Cosmetic flag from the seed (row label), doesn't change the parent's choice
     */
    public synchronized void setSeedInfo(String channelId, boolean wordless, String section) {
        setSeedInfo(channelId, wordless, false, section);
    }

    public synchronized void setSeedInfo(String channelId, boolean wordless, boolean calm, String section) {
        Entry entry = channelId != null ? mChannels.get(channelId) : null;

        if (entry == null || (entry.wordless == wordless && entry.calm == calm && Helpers.equals(entry.section, section))) {
            return;
        }

        entry.wordless = wordless;
        entry.calm = calm;
        entry.section = section;
        persistState();
    }

    /**
     * '# Sem diálogos (servem em qualquer língua), canais oficiais' -> 'Sem diálogos'
     */
    @Nullable
    static String cleanSection(String header) {
        if (header.contains("====")) {
            return null;
        }

        String result = header;

        // Drop explanations in brackets, but keep a single word, e.g. 'Música clássica (concertos)'
        int open = result.indexOf('(');
        if (open > 0) {
            int close = result.indexOf(')', open);
            String inside = close > open ? result.substring(open + 1, close).trim() : "";
            result = inside.isEmpty() || inside.contains(" ") || inside.contains(",") ?
                    result.substring(0, open) : result.substring(0, close + 1);
        }

        for (String separator : new String[] {":", " - "}) {
            int idx = result.indexOf(separator);
            if (idx > 0) {
                result = result.substring(0, idx);
            }
        }
        result = result.trim();

        if (result.length() > 40 && result.indexOf(',') > 0) {
            result = result.substring(0, result.indexOf(',')).trim();
        }

        if (result.startsWith("Confirmados")) {
            return "Os preferidos";
        }

        return result.isEmpty() || result.length() > 40 ? null : result;
    }

    /**
     * Add alias ids to an existing channel (doesn't change enabled/disabled)
     */
    public synchronized void addAliases(String channelId, List<String> aliases) {
        Entry entry = channelId != null ? mChannels.get(channelId) : null;

        if (entry == null || aliases == null) {
            return;
        }

        boolean changed = false;

        for (String alias : aliases) {
            if (!alias.equals(channelId) && !entry.aliases.contains(alias)) {
                entry.aliases.add(alias);
                changed = true;
            }
        }

        if (changed) {
            updateNames();
            persistState();
        }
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
                setSeedInfo(entry.channelId, entry.wordless, entry.calm, entry.section);
            } else {
                updateNameIfNeeded(entry.channelId, entry.channelName);
            }
            addAliases(entry.channelId, entry.aliases);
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

        String section = null;
        String headerCandidate = null;
        boolean previousIsComment = false;

        for (String rawLine : text.split("\\r?\\n")) {
            String line = rawLine.trim();

            if (line.isEmpty()) {
                previousIsComment = false;
                continue;
            }

            if (line.startsWith("#")) {
                // A single-line comment right above the channels is a section header ('# Canções e cantigas')
                headerCandidate = previousIsComment ? null : line.substring(1).trim();
                previousIsComment = true;
                continue;
            }

            if (headerCandidate != null) {
                String cleaned = cleanSection(headerCandidate);
                if (cleaned != null) {
                    section = cleaned;
                }
                headerCandidate = null;
            }
            previousIsComment = false;

            boolean enabled = true;

            if (line.startsWith("- ") || line.startsWith("-UC")) { // disabled channel
                enabled = false;
                line = line.substring(1).trim();
            }

            String name = null;
            String idPart = line;
            boolean wordless = false;
            boolean calm = false;
            int pipeIdx = line.indexOf('|');
            int commentIdx = line.indexOf('#');

            if (pipeIdx != -1) { // id | name | notes
                String[] fields = line.split("\\|");
                idPart = fields[0];
                name = fields.length > 1 ? fields[1].trim() : null;
                if (fields.length > 2) {
                    String notes = normalize(fields[2]);
                    wordless = notes != null && (notes.contains("semdialogos") || notes.contains("sempalavras"));
                    calm = notes != null && notes.contains("calm"); // 'calma' / 'calmo'
                }
            } else if (commentIdx != -1) { // id # name
                idPart = line.substring(0, commentIdx);
                name = line.substring(commentIdx + 1).trim();
            }

            if (name != null && name.isEmpty()) {
                name = null;
            }

            // 'UCmain,UCalias1,UCalias2' - the first id is the channel, the rest are aliases (VEVO, '- Topic' etc)
            Matcher matcher = CHANNEL_ID.matcher(idPart);
            Entry entry = null;

            while (matcher.find()) {
                if (entry == null) {
                    entry = new Entry(matcher.group(1), name, enabled);
                    entry.wordless = wordless;
                    entry.calm = calm;
                    entry.section = section;
                } else if (!entry.aliases.contains(matcher.group(1))) {
                    entry.aliases.add(matcher.group(1));
                }
            }

            if (entry != null) {
                result.add(entry);
            }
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
            for (String alias : entry.aliases) {
                result.append(",").append(alias);
            }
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

    /**
     * Name key for matching: no accents/case/spaces/punctuation, without 'VEVO', 'Topic', 'Oficial', 'Official' suffixes.<br/>
     * E.g. "Panda e Os Caricas", "PandaEOsCaricasVEVO" and "Panda e os Caricas - Topic" -> "pandaeoscaricas"
     */
    @Nullable
    public static String normalize(String name) {
        if (name == null) {
            return null;
        }

        String result = Normalizer.normalize(name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]", "");

        boolean changed = true;
        while (changed) {
            changed = false;
            for (String suffix : NAME_SUFFIXES) {
                if (result.endsWith(suffix) && result.length() > suffix.length() + 2) {
                    result = result.substring(0, result.length() - suffix.length());
                    changed = true;
                }
            }
        }

        return result;
    }

    private void updateNames() {
        mNames.clear();
        mAliases.clear();
        for (Entry entry : mChannels.values()) {
            for (String alias : entry.aliases) {
                mAliases.put(alias, entry.channelId);
            }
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
                        Entry entry = new Entry(id, name, enabled);
                        entry.wordless = item.optBoolean("wordless", false);
                        entry.calm = item.optBoolean("calm", false);
                        entry.section = item.has("section") ? item.optString("section", null) : null;
                        JSONArray aliases = item.optJSONArray("aliases");
                        if (aliases != null) {
                            for (int j = 0; j < aliases.length(); j++) {
                                entry.aliases.add(aliases.getString(j));
                            }
                        }
                        mChannels.put(id, entry);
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
                if (entry.wordless) {
                    item.put("wordless", true);
                }
                if (entry.calm) {
                    item.put("calm", true);
                }
                if (entry.section != null) {
                    item.put("section", entry.section);
                }
                if (!entry.aliases.isEmpty()) {
                    item.put("aliases", new JSONArray(entry.aliases));
                }
                array.put(item);
            }
        } catch (JSONException e) {
            e.printStackTrace();
        }

        mPrefs.putString(ALLOWED_CHANNEL_DATA, array.toString());
    }
}
