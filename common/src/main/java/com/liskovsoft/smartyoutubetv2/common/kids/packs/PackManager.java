package com.liskovsoft.smartyoutubetv2.common.kids.packs;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import androidx.annotation.Nullable;

import com.liskovsoft.sharedutils.helpers.FileHelpers;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsPerf;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * SmartTubeKids packs (docs/PACKS.md): import (validated, extracted to a temp folder, then moved into
 * files/packs/&lt;type&gt;/&lt;id&gt;/), list, activate, delete. Data only: nothing is ever executed, and nothing is
 * loaded from Download/. With no pack active the built-in hero ("Herói", drawn in code) and the built-in pt-PT
 * country (app resources) are used.
 */
public final class PackManager {
    private static final String DIR = "packs";
    private static final String KEY_ACTIVE = "kids_pack_active_";
    @Nullable
    private static Pack sHero;
    @Nullable
    private static Pack sCountry;
    private static boolean sLoaded;
    @Nullable
    private static Map<String, String> sStrings;

    public static final class Pack {
        public final PackManifest manifest;
        public final File dir;

        Pack(PackManifest manifest, File dir) {
            this.manifest = manifest;
            this.dir = dir;
        }

        public File file(String relative) {
            return new File(dir, relative);
        }

        @Nullable
        public String readText(@Nullable String relative) {
            if (relative == null) {
                return null;
            }
            File file = file(relative);
            if (!file.isFile()) {
                return null;
            }
            InputStream is = null;
            try {
                is = new FileInputStream(file);
                return Helpers.toString(is);
            } catch (Exception e) {
                return null;
            } finally {
                FileHelpers.closeStream(is);
            }
        }
    }

    private PackManager() {
    }

    // ---- Installed packs ----

    public static List<Pack> list(Context context, String type) {
        List<Pack> result = new ArrayList<>();
        File[] dirs = new File(new File(context.getFilesDir(), DIR), type).listFiles();
        if (dirs == null) {
            return result;
        }
        for (File dir : dirs) {
            Pack pack = load(dir);
            if (pack != null && type.equals(pack.manifest.type)) {
                result.add(pack);
            }
        }
        Collections.sort(result, (a, b) -> a.manifest.name.compareToIgnoreCase(b.manifest.name));
        return result;
    }

    @Nullable
    private static Pack load(File dir) {
        File manifest = new File(dir, "manifest.json");
        if (!manifest.isFile()) {
            return null;
        }
        InputStream is = null;
        try {
            is = new FileInputStream(manifest);
            return new Pack(PackManifest.parse(Helpers.toString(is)), dir);
        } catch (Exception e) {
            return null;
        } finally {
            FileHelpers.closeStream(is);
        }
    }

    /**
     * The active hero pack, or null for the built-in hero
     */
    @Nullable
    public static synchronized Pack hero(Context context) {
        ensureLoaded(context);
        return sHero;
    }

    /**
     * The active country pack, or null for the built-in pt-PT
     */
    @Nullable
    public static synchronized Pack country(Context context) {
        ensureLoaded(context);
        return sCountry;
    }

    public static synchronized String getActiveId(Context context, String type) {
        return AppPrefs.instance(context).getString(KEY_ACTIVE + type, "");
    }

    /**
     * @param id null or "" = the built-in pack
     */
    public static synchronized void activate(Context context, String type, @Nullable String id) {
        AppPrefs.instance(context).putString(KEY_ACTIVE + type, id != null ? id : "");
        sLoaded = false;
        sStrings = null;
        KidsPerf.log("packs: active %s = %s", type, id == null || id.isEmpty() ? "built-in" : id);
    }

    public static synchronized void delete(Context context, String type, String id) {
        if (id.equals(getActiveId(context, type))) {
            activate(context, type, null);
        }
        FileHelpers.delete(new File(new File(new File(context.getFilesDir(), DIR), type), id));
        sLoaded = false;
    }

    private static void ensureLoaded(Context context) {
        if (sLoaded) {
            return;
        }
        sLoaded = true;
        sHero = find(context, PackManifest.TYPE_HERO, getActiveId(context, PackManifest.TYPE_HERO));
        sCountry = find(context, PackManifest.TYPE_COUNTRY, getActiveId(context, PackManifest.TYPE_COUNTRY));
    }

    @Nullable
    private static Pack find(Context context, String type, String id) {
        if (id == null || id.isEmpty()) {
            return null;
        }
        return load(new File(new File(new File(context.getFilesDir(), DIR), type), id));
    }

    // ---- What the app reads from the active packs ----

    /**
     * kids_* string override from the active country pack, or null
     */
    @Nullable
    public static synchronized String string(Context context, String key) {
        if (sStrings == null) {
            Pack country = country(context);
            String json = country != null ? country.readText(country.manifest.strings) : null;
            try {
                sStrings = json != null ? PackManifest.parseStrings(json) : Collections.emptyMap();
            } catch (IllegalArgumentException e) {
                sStrings = Collections.emptyMap();
            }
        }
        return sStrings.get(key);
    }

    /**
     * Voice clip folders of the active packs, in lookup order (hero pack for the locale, then the country pack)
     */
    public static List<File> voiceDirs(Context context) {
        List<File> dirs = new ArrayList<>();
        Pack country = country(context);
        String locale = country != null ? country.manifest.locale : "pt-PT";
        Pack hero = hero(context);
        if (hero != null && hero.manifest.voice.get(locale) != null) {
            dirs.add(hero.file(hero.manifest.voice.get(locale)));
        }
        if (country != null && country.manifest.voice.get(locale) != null) {
            dirs.add(country.file(country.manifest.voice.get(locale)));
        }
        return dirs;
    }

    /**
     * A hero image decoded close to the wanted size (memory on 1 GB devices), or null
     */
    @Nullable
    public static Bitmap heroImage(Context context, String artKey, int maxPx) {
        Pack hero = hero(context);
        String path = hero != null ? hero.manifest.art.get(artKey) : null;
        if (path == null) {
            return null;
        }
        File file = hero.file(path);
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getPath(), bounds);
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = 1;
        while (bounds.outWidth / (options.inSampleSize * 2) >= maxPx || bounds.outHeight / (options.inSampleSize * 2) >= maxPx) {
            options.inSampleSize *= 2;
        }
        return BitmapFactory.decodeFile(file.getPath(), options);
    }

    /**
     * Language markers of the active country pack: [positive, negative]
     */
    @Nullable
    public static Set<String>[] languageMarkers(Context context) {
        Pack country = country(context);
        String json = country != null ? country.readText(country.manifest.language) : null;
        if (json == null) {
            return null;
        }
        try {
            JSONObject root = new JSONObject(json);
            @SuppressWarnings("unchecked")
            Set<String>[] result = new Set[] {toSet(root.optJSONArray("positive")), toSet(root.optJSONArray("negative"))};
            return result;
        } catch (Exception e) {
            return null;
        }
    }

    private static Set<String> toSet(@Nullable JSONArray array) {
        Set<String> result = new HashSet<>();
        for (int i = 0; array != null && i < array.length(); i++) {
            String word = array.optString(i, "").trim().toLowerCase(java.util.Locale.ROOT);
            if (!word.isEmpty()) {
                result.add(word);
            }
        }
        return result;
    }

    // ---- Import ----

    /**
     * Validates and installs a pack zip. Nothing is installed if any check fails.
     * @return the installed pack
     * @throws IllegalArgumentException with the reason
     */
    public static Pack importZip(Context context, File zipFile) {
        ZipFile zip = null;
        File tmp = new File(new File(context.getFilesDir(), DIR), "tmp_" + System.currentTimeMillis());
        try {
            zip = new ZipFile(zipFile);
            ZipEntry manifestEntry = zip.getEntry("manifest.json");
            if (manifestEntry == null) {
                throw new IllegalArgumentException("manifest.json is missing");
            }
            PackManifest manifest = PackManifest.parse(readEntry(zip, manifestEntry));
            long limit = PackManifest.TYPE_HERO.equals(manifest.type) ? PackManifest.MAX_ZIP_HERO : PackManifest.MAX_ZIP_COUNTRY;
            if (zipFile.length() > limit) {
                throw new IllegalArgumentException("pack too big (" + zipFile.length() / (1024 * 1024) + " MB)");
            }
            if (zip.getEntry("LICENSE.txt") == null && zip.getEntry("LICENSE") == null && zip.getEntry("LICENCE.txt") == null) {
                throw new IllegalArgumentException("LICENSE.txt is missing");
            }
            if (zip.size() > PackManifest.MAX_ENTRIES) {
                throw new IllegalArgumentException("too many files");
            }
            Set<String> names = new HashSet<>();
            for (Enumeration<? extends ZipEntry> entries = zip.entries(); entries.hasMoreElements(); ) {
                ZipEntry entry = entries.nextElement();
                String reason = PackManifest.checkEntry(entry.getName(), entry.getSize());
                if (reason != null) {
                    throw new IllegalArgumentException(reason);
                }
                names.add(entry.getName());
            }
            for (String path : manifest.referencedFiles()) {
                if (!names.contains(path)) {
                    throw new IllegalArgumentException("missing file: " + path);
                }
            }

            // Extract (sizes re-checked while copying: a zip can lie about them)
            tmp.mkdirs();
            for (Enumeration<? extends ZipEntry> entries = zip.entries(); entries.hasMoreElements(); ) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory()) {
                    continue;
                }
                File out = new File(tmp, entry.getName());
                if (!out.getCanonicalPath().startsWith(tmp.getCanonicalPath() + File.separator)) {
                    throw new IllegalArgumentException("unsafe path: " + entry.getName());
                }
                out.getParentFile().mkdirs();
                copyLimited(zip.getInputStream(entry), out, Math.max(entry.getSize(), 0) + 1, PackManifest.MAX_IMAGE_FILE);
            }

            // Images: real size within the limits
            for (Map.Entry<String, String> art : manifest.art.entrySet()) {
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(new File(tmp, art.getValue()).getPath(), bounds);
                String reason = PackManifest.checkImageSize(art.getKey(), bounds.outWidth, bounds.outHeight);
                if (reason != null) {
                    throw new IllegalArgumentException(reason);
                }
            }
            Pack checked = new Pack(manifest, tmp);
            if (manifest.strings != null) {
                PackManifest.parseStrings(checked.readText(manifest.strings));
            }
            if (manifest.quiz != null) {
                PackManifest.parseFirstLetterWords(checked.readText(manifest.quiz));
            }

            // Install: a newer version replaces the installed one
            File target = new File(new File(new File(context.getFilesDir(), DIR), manifest.type), manifest.id);
            Pack installed = load(target);
            if (installed != null && installed.manifest.version >= manifest.version) {
                throw new IllegalArgumentException("already installed (version " + installed.manifest.version + ")");
            }
            FileHelpers.delete(target);
            target.getParentFile().mkdirs();
            if (!tmp.renameTo(target)) {
                throw new IllegalArgumentException("can't install the pack");
            }
            synchronized (PackManager.class) {
                sLoaded = false;
                sStrings = null;
            }
            KidsPerf.log("packs: installed %s %s v%d", manifest.type, manifest.id, manifest.version);
            return new Pack(manifest, target);
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("can't read the zip (" + e.getClass().getSimpleName() + ")");
        } finally {
            FileHelpers.delete(tmp);
            if (zip != null) {
                try {
                    zip.close();
                } catch (Exception e) {
                    // ignore
                }
            }
        }
    }

    private static String readEntry(ZipFile zip, ZipEntry entry) throws Exception {
        if (entry.getSize() > PackManifest.MAX_TEXT) {
            throw new IllegalArgumentException("manifest.json too big");
        }
        InputStream is = zip.getInputStream(entry);
        try {
            return Helpers.toString(is);
        } finally {
            FileHelpers.closeStream(is);
        }
    }

    private static void copyLimited(InputStream is, File out, long declared, long hardLimit) throws Exception {
        OutputStream os = new FileOutputStream(out);
        try {
            byte[] buffer = new byte[16 * 1024];
            long total = 0;
            int read;
            while ((read = is.read(buffer)) > 0) {
                total += read;
                if (total > Math.max(declared, 1) + 1024 || total > hardLimit) {
                    throw new IllegalArgumentException("file bigger than declared: " + out.getName());
                }
                os.write(buffer, 0, read);
            }
        } finally {
            os.close();
            FileHelpers.closeStream(is);
        }
    }
}
