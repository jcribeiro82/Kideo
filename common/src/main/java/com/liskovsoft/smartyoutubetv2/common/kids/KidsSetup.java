package com.liskovsoft.smartyoutubetv2.common.kids;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.AssetManager;

import com.liskovsoft.sharedutils.helpers.FileHelpers;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.kids.packs.PackManager;
import com.liskovsoft.smartyoutubetv2.common.kids.packs.PackManifest;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.utils.SimpleEditDialog;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * SmartTubeKids first run (new installs only; an existing install keeps its language): pick the country/language
 * (preselected from the device locale) among the built-in one and the packs bundled in the APK
 * (assets/kids/packs/&lt;name&gt;/), then the child's name. Everything can be changed later in the parent settings.
 */
public final class KidsSetup {
    private static final String KEY_PENDING = "kids_setup_pending";
    private static final String BUNDLED = "kids/packs";

    private KidsSetup() {
    }

    /**
     * Called once, on the very first start
     */
    public static void markPending(Context context) {
        AppPrefs.instance(context).putBoolean(KEY_PENDING, true);
    }

    public static boolean isPending(Context context) {
        return AppPrefs.instance(context).getBoolean(KEY_PENDING, false);
    }

    private static final class Choice {
        final String title;
        final String asset; // null = built-in
        final String locale;

        Choice(String title, String asset, String locale) {
            this.title = title;
            this.asset = asset;
            this.locale = locale;
        }
    }

    /**
     * @return true if the setup dialog is shown (the greeting waits)
     */
    public static boolean showIfPending(Activity activity) {
        if (!isPending(activity) || activity.isFinishing() || KidsDemo.isActive()) {
            return false; // screenshots (debug demo intents): no first-run dialogs
        }
        if (offerFoundConfig(activity)) {
            return true;
        }
        showCountry(activity);
        return true;
    }

    /**
     * Fresh install with a configuration zip in Download (an export, or tools/migrate/export_old_app.py) and no PIN
     * yet: one tap imports it (nothing to protect yet); then the parent creates a PIN (or later).
     */
    private static boolean offerFoundConfig(Activity activity) {
        Context context = activity.getApplicationContext();
        if (com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData.instance(context).getSettingsPassword() != null) {
            return false; // once a PIN exists, imports stay in the parent settings
        }
        java.io.File file = KidsConfigIO.getImportFile();
        KidsConfig config;
        try {
            config = file.isFile() ? KidsConfigIO.peek(file) : null;
        } catch (Exception e) {
            config = null;
        }
        if (config == null) {
            return false;
        }
        Object child = config.prefs.get("kids_child_name");
        String summary = activity.getString(R.string.kids_setup_import_summary, child != null && !"".equals(child) ? child : "-",
                config.prefs.size(), java.text.DateFormat.getDateInstance().format(new java.util.Date(config.created)));
        new AlertDialog.Builder(activity)
                .setTitle(R.string.kids_setup_import_found)
                .setMessage(summary)
                .setCancelable(false)
                .setPositiveButton(R.string.kids_setup_import, (dialog, which) -> {
                    try {
                        KidsConfigIO.importMerge(context, file, true);
                        AppPrefs.instance(context).putBoolean(KEY_PENDING, false);
                        MessageHelpers.showLongMessage(context, R.string.kids_restart_needed);
                        if (com.liskovsoft.smartyoutubetv2.common.prefs.GeneralData.instance(context).getSettingsPassword() == null) {
                            KidsManager.checkParentPin(activity, () -> { }); // create the PIN now (Cancel = later)
                        }
                    } catch (Exception e) {
                        MessageHelpers.showLongMessage(context, context.getString(R.string.kids_config_import_error, e.getMessage()));
                        showCountry(activity);
                    }
                })
                .setNegativeButton(R.string.kids_setup_not_now, (dialog, which) -> showCountry(activity))
                .show();
        return true;
    }

    private static void showCountry(Activity activity) {
        if (activity.isFinishing()) {
            return;
        }
        Context context = activity.getApplicationContext();
        List<Choice> choices = new ArrayList<>();
        choices.add(new Choice(context.getString(R.string.kids_packs_builtin_country), null, "pt-PT"));
        for (String name : bundled(context)) {
            PackManifest manifest = bundledManifest(context, name);
            if (manifest != null && PackManifest.TYPE_COUNTRY.equals(manifest.type)) {
                choices.add(new Choice(manifest.displayName, name, manifest.locale));
            }
        }
        // Preselected: the device language and country, else the same language, else the built-in one
        Locale device = Locale.getDefault();
        String tag = device.getLanguage() + "-" + device.getCountry();
        int selected = 0;
        for (int i = 0; i < choices.size(); i++) {
            if (choices.get(i).locale.equalsIgnoreCase(tag)) {
                selected = i;
                break;
            }
            if (selected == 0 && choices.get(i).locale.startsWith(device.getLanguage() + "-")) {
                selected = i;
            }
        }
        String[] titles = new String[choices.size()];
        for (int i = 0; i < titles.length; i++) {
            titles[i] = choices.get(i).title;
        }
        final int[] chosen = {selected};
        new AlertDialog.Builder(activity)
                .setTitle(R.string.kids_setup_country)
                .setSingleChoiceItems(titles, selected, (dialog, which) -> chosen[0] = which)
                .setCancelable(false)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    apply(context, choices.get(chosen[0]));
                    askName(activity);
                })
                .show();
    }

    private static void apply(Context context, Choice choice) {
        AppPrefs.instance(context).putBoolean(KEY_PENDING, false);
        if (choice.asset == null) {
            return; // built-in language
        }
        try {
            PackManager.Pack pack = installBundled(context, choice.asset);
            PackManager.activate(context, PackManifest.TYPE_COUNTRY, pack.manifest.id);
            KidsManager.applyPacks(context);
            KidsData.instance(context).setLanguageAllowed(pack.manifest.locale, true);
            MessageHelpers.showLongMessage(context, R.string.kids_restart_needed); // the app language changes on restart
        } catch (Exception e) {
            KidsPerf.log("setup: bundled pack %s failed: %s", choice.asset, e.getMessage());
        }
    }

    private static void askName(Activity activity) {
        if (activity.isFinishing()) {
            return;
        }
        SimpleEditDialog.show(activity, activity.getString(R.string.kids_child_name_hint), "", newValue -> {
            KidsData.instance(activity).setChildName(newValue);
            return true;
        });
    }

    // ---- Packs bundled in the APK ----

    public static List<String> bundled(Context context) {
        List<String> result = new ArrayList<>();
        try {
            String[] names = context.getAssets().list(BUNDLED);
            for (int i = 0; names != null && i < names.length; i++) {
                result.add(names[i]);
            }
        } catch (Exception e) {
            // none
        }
        return result;
    }

    private static PackManifest bundledManifest(Context context, String name) {
        InputStream is = null;
        try {
            is = context.getAssets().open(BUNDLED + "/" + name + "/manifest.json");
            return PackManifest.parse(Helpers.toString(is));
        } catch (Exception e) {
            return null;
        } finally {
            FileHelpers.closeStream(is);
        }
    }

    /**
     * Copies a bundled pack into files/packs/&lt;type&gt;/&lt;id&gt;/ (same rules as an imported pack)
     */
    public static PackManager.Pack installBundled(Context context, String name) throws Exception {
        PackManifest manifest = bundledManifest(context, name);
        if (manifest == null) {
            throw new IllegalArgumentException("no manifest");
        }
        File target = new File(new File(new File(context.getFilesDir(), "packs"), manifest.type), manifest.id);
        copyAssets(context.getAssets(), BUNDLED + "/" + name, target);
        return new PackManager.Pack(manifest, target);
    }

    private static void copyAssets(AssetManager assets, String path, File target) throws Exception {
        String[] children = assets.list(path);
        if (children == null || children.length == 0) { // a file
            if (PackManifest.checkEntry(target.getName(), 0) != null) {
                return; // not a pack file type
            }
            target.getParentFile().mkdirs();
            InputStream is = assets.open(path);
            OutputStream os = new FileOutputStream(target);
            try {
                byte[] buffer = new byte[16 * 1024];
                int read;
                while ((read = is.read(buffer)) > 0) {
                    os.write(buffer, 0, read);
                }
            } finally {
                os.close();
                FileHelpers.closeStream(is);
            }
            return;
        }
        for (String child : children) {
            copyAssets(assets, path + "/" + child, new File(target, child));
        }
    }
}
