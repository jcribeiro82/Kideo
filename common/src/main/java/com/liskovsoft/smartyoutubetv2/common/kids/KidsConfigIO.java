package com.liskovsoft.smartyoutubetv2.common.kids;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Environment;
import android.preference.PreferenceManager;

import androidx.annotation.Nullable;

import com.liskovsoft.sharedutils.helpers.FileHelpers;
import com.liskovsoft.smartyoutubetv2.common.kids.packs.PackManager;
import com.liskovsoft.smartyoutubetv2.common.kids.packs.PackManifest;
import com.liskovsoft.smartyoutubetv2.common.prefs.AllowedChannelData;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * SmartTubeKids configuration export/import (parent settings, behind the PIN).<br/>
 * One zip in Download/: config.json (settings, names, packs), allowlist.txt (with sections, enabled/disabled),
 * favorites.json and, optionally, the personal voice clips (voice/). Never imported automatically: the parent
 * picks the file and confirms; the import merges (channels added/updated, favourites added).
 */
public final class KidsConfigIO {
    public static final String FILE_NAME = "kideo_config.zip";
    private static final String OLD_FILE_NAME = "smarttubekids_config.zip"; // exports of the earlier builds
    private static final long MAX_ENTRY = 2L * 1024 * 1024;
    private static final int MAX_VOICE_FILES = 600;

    private KidsConfigIO() {
    }

    public static File getFile() {
        return new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), FILE_NAME);
    }

    /**
     * The export to import: kideo_config.zip, else one made by an earlier build (smarttubekids_config.zip)
     */
    public static File getImportFile() {
        File file = getFile();
        if (!file.isFile()) {
            File old = new File(file.getParentFile(), OLD_FILE_NAME);
            if (old.isFile()) {
                return old;
            }
        }
        return file;
    }

    private static SharedPreferences prefs(Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context);
    }

    /**
     * @return the written zip
     * @throws Exception when it can't be written
     */
    public static File export(Context context, boolean withVoice) throws Exception {
        KidsConfig config = KidsConfig.fromPrefs(prefs(context).getAll(), System.currentTimeMillis());
        String hero = PackManager.getActiveId(context, PackManifest.TYPE_HERO);
        String country = PackManager.getActiveId(context, PackManifest.TYPE_COUNTRY);
        config.heroPack = hero.isEmpty() ? null : hero;
        config.countryPack = country.isEmpty() ? null : country;
        File[] clips = withVoice ? new File(context.getFilesDir(), "voice").listFiles() : null;
        config.hasVoice = clips != null && clips.length > 0;

        File file = getFile();
        file.getParentFile().mkdirs();
        File tmp = new File(file.getPath() + ".tmp");
        ZipOutputStream zip = new ZipOutputStream(new FileOutputStream(tmp));
        try {
            put(zip, "config.json", config.toJson().getBytes("UTF-8"));
            put(zip, "allowlist.txt", AllowedChannelData.instance(context).exportToText().getBytes("UTF-8"));
            put(zip, "favorites.json", KidsFavorites.exportJson(context).getBytes("UTF-8"));
            for (int i = 0; clips != null && i < clips.length && i < MAX_VOICE_FILES; i++) {
                if (clips[i].isFile() && isVoiceFile(clips[i].getName())) {
                    put(zip, "voice/" + clips[i].getName(), readAll(new FileInputStream(clips[i]), MAX_ENTRY));
                }
            }
        } finally {
            zip.close();
        }
        FileHelpers.delete(file);
        if (!tmp.renameTo(file)) {
            throw new IllegalStateException("rename failed");
        }
        KidsPerf.log("config: exported %s (voice=%s)", file, config.hasVoice);
        return file;
    }

    /**
     * Reads the export without changing anything (for the confirmation)
     */
    public static KidsConfig peek(File file) throws Exception {
        ZipFile zip = new ZipFile(file);
        try {
            ZipEntry entry = zip.getEntry("config.json");
            if (entry == null) {
                throw new IllegalArgumentException("config.json is missing");
            }
            return KidsConfig.parse(new String(readAll(zip.getInputStream(entry), MAX_ENTRY), "UTF-8"));
        } finally {
            zip.close();
        }
    }

    /**
     * The changes the import would make to the settings
     */
    public static Map<String, Object> preview(Context context, KidsConfig config) {
        return config.changesAgainst(prefs(context).getAll());
    }

    /**
     * Merges the export into this device. Call after the parent confirmed.
     * @return the number of channels added
     */
    public static int importMerge(Context context, File file) throws Exception {
        return importMerge(context, file, false);
    }

    /**
     * @param firstRun the first-run import of a fresh install: a parent PIN copied by tools/migrate/export_old_app.py
     *                 (--include-pin) is applied, only if this device has no PIN yet
     */
    public static int importMerge(Context context, File file, boolean firstRun) throws Exception {
        ZipFile zip = new ZipFile(file);
        int added;
        try {
            KidsConfig config = KidsConfig.parse(text(zip, "config.json"));

            SharedPreferences.Editor editor = prefs(context).edit();
            for (Map.Entry<String, Object> entry : config.prefs.entrySet()) {
                Object value = entry.getValue();
                if (value instanceof Integer) {
                    editor.putInt(entry.getKey(), (Integer) value);
                } else if (value instanceof Long) {
                    editor.putLong(entry.getKey(), (Long) value);
                } else if (value instanceof Boolean) {
                    editor.putBoolean(entry.getKey(), (Boolean) value);
                } else if (value instanceof Float) {
                    editor.putFloat(entry.getKey(), (Float) value);
                } else {
                    editor.putString(entry.getKey(), String.valueOf(value));
                }
            }
            editor.commit();

            // Channels: new ones added, the exported enabled/disabled state applied
            String allowList = text(zip, "allowlist.txt");
            added = 0;
            if (allowList != null) {
                AllowedChannelData data = AllowedChannelData.instance(context);
                added = data.importFromText(allowList);
                for (AllowedChannelData.Entry entry : AllowedChannelData.parseText(allowList)) {
                    data.setChannelEnabled(entry.channelId, null, entry.enabled);
                }
            }

            String favorites = text(zip, "favorites.json");
            if (favorites != null) {
                KidsFavorites.mergeJson(context, favorites);
            }

            // Personal voice clips (names): plain files only, no paths
            File voiceDir = new File(context.getFilesDir(), "voice");
            int count = 0;
            for (java.util.Enumeration<? extends ZipEntry> entries = zip.entries(); entries.hasMoreElements() && count < MAX_VOICE_FILES; ) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (entry.isDirectory() || !name.startsWith("voice/") || name.indexOf('/', 6) >= 0 || name.contains("..")
                        || !isVoiceFile(name.substring(6))) {
                    continue;
                }
                voiceDir.mkdirs();
                byte[] data = readAll(zip.getInputStream(entry), MAX_ENTRY);
                OutputStream os = new FileOutputStream(new File(voiceDir, name.substring(6)));
                try {
                    os.write(data);
                } finally {
                    os.close();
                }
                count++;
            }

            // Packs: activated only if they are installed here
            if (KidsTheme.WEB_HERO_ID.equals(config.heroPack) || (config.heroPack == null && config.legacyTheme)) {
                PackManager.activate(context, PackManifest.TYPE_HERO, KidsTheme.WEB_HERO_ID); // built-in web hero (also for old exports)
            } else {
                activateIfInstalled(context, PackManifest.TYPE_HERO, config.heroPack);
            }
            activateIfInstalled(context, PackManifest.TYPE_COUNTRY, config.countryPack);
            KidsManager.applyPacks(context);
            boolean pin = firstRun && applyMigratedPin(context, zip, config);
            KidsPerf.log("config: imported %d settings, %d new channels, %d clips, PIN %s", config.prefs.size(), added, count,
                    pin ? "kept" : "not included"); // never the PIN itself
        } finally {
            zip.close();
        }
        return added;
    }

    /**
     * The old app's PIN as it stored it (same GeneralData format in both builds), only from the migration script and
     * only when there is no PIN here yet. Never logged.
     */
    private static boolean applyMigratedPin(Context context, ZipFile zip, KidsConfig config) {
        if (!"export_old_app".equals(config.migration)) {
            return false;
        }
        com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData general =
                com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData.instance(context);
        if (general.getSettingsPassword() != null) {
            return false;
        }
        try {
            String json = text(zip, "migration/pin.json");
            String token = json != null ? new org.json.JSONObject(json).optString("settingsPasswordToken", null) : null;
            String pin = com.liskovsoft.sharedutils.helpers.Helpers.parseStr(token);
            if (pin == null || pin.isEmpty()) {
                return false;
            }
            general.setSettingsPassword(pin);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static void activateIfInstalled(Context context, String type, @Nullable String id) {
        if (id == null) {
            return;
        }
        for (PackManager.Pack pack : PackManager.list(context, type)) {
            if (pack.manifest.id.equals(id)) {
                PackManager.activate(context, type, id);
            }
        }
    }

    private static boolean isVoiceFile(String name) {
        return name.matches("[A-Za-z0-9_.-]+") && (name.endsWith(".ogg") || name.endsWith(".mp3") || name.endsWith(".wav")
                || "pack.json".equals(name));
    }

    @Nullable
    private static String text(ZipFile zip, String name) throws Exception {
        ZipEntry entry = zip.getEntry(name);
        return entry != null ? new String(readAll(zip.getInputStream(entry), MAX_ENTRY), "UTF-8") : null;
    }

    private static void put(ZipOutputStream zip, String name, byte[] data) throws Exception {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(data);
        zip.closeEntry();
    }

    private static byte[] readAll(InputStream is, long limit) throws Exception {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[16 * 1024];
            int read;
            while ((read = is.read(buffer)) > 0) {
                out.write(buffer, 0, read);
                if (out.size() > limit) {
                    throw new IllegalArgumentException("file too big");
                }
            }
            return out.toByteArray();
        } finally {
            FileHelpers.closeStream(is);
        }
    }
}
