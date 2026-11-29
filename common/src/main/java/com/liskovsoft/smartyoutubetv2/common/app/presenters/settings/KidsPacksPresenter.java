package com.liskovsoft.smartyoutubetv2.common.app.presenters.settings;

import android.content.Context;
import android.os.Environment;

import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.presenters.AppDialogPresenter;
import com.liskovsoft.smartyoutubetv2.common.kids.KidsManager;
import com.liskovsoft.smartyoutubetv2.common.kids.packs.PackManager;
import com.liskovsoft.smartyoutubetv2.common.kids.packs.PackManifest;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipFile;

/**
 * SmartTubeKids parent settings: "Pacotes" - active hero/country, import from Download/, credits, delete.
 * Reached only from the kids settings (behind the parent PIN).
 */
public final class KidsPacksPresenter {
    private final Context mContext;

    private KidsPacksPresenter(Context context) {
        mContext = context;
    }

    public static void show(Context context) {
        new KidsPacksPresenter(context).showInt();
    }

    private void showInt() {
        AppDialogPresenter dialog = AppDialogPresenter.instance(mContext);
        appendChoice(dialog, PackManifest.TYPE_HERO, R.string.kids_packs_hero, R.string.kids_packs_builtin_hero);
        appendChoice(dialog, PackManifest.TYPE_COUNTRY, R.string.kids_packs_country, R.string.kids_packs_builtin_country);

        dialog.appendSingleButton(UiOptionItem.from(mContext.getString(R.string.kids_packs_import), option -> {
            dialog.closeDialog();
            showImport();
        }));
        dialog.appendSingleButton(UiOptionItem.from(mContext.getString(R.string.kids_packs_credits), option -> {
            dialog.closeDialog();
            showCredits();
        }));
        dialog.appendSingleButton(UiOptionItem.from(mContext.getString(R.string.kids_packs_delete), option -> {
            dialog.closeDialog();
            showDelete();
        }));
        dialog.showDialog(mContext.getString(R.string.kids_packs));
    }

    private void appendChoice(AppDialogPresenter dialog, String type, int titleId, int builtinId) {
        String active = PackManager.getActiveId(mContext, type);
        List<OptionItem> options = new ArrayList<>();
        options.add(UiOptionItem.from(mContext.getString(builtinId), option -> select(type, null), active.isEmpty()));
        if (PackManifest.TYPE_HERO.equals(type)) { // built-in optional hero with the web theme
            options.add(UiOptionItem.from(mContext.getString(R.string.kids_packs_web_hero),
                    option -> select(type, com.liskovsoft.smartyoutubetv2.common.kids.KidsTheme.WEB_HERO_ID),
                    com.liskovsoft.smartyoutubetv2.common.kids.KidsTheme.WEB_HERO_ID.equals(active)));
        }
        for (PackManager.Pack pack : PackManager.list(mContext, type)) {
            if (PackManager.isNamesPack(pack)) {
                continue; // names library parts: used by the voice, not a country to choose
            }
            options.add(UiOptionItem.from(pack.manifest.name, pack.manifest.displayName,
                    option -> select(type, pack.manifest.id), pack.manifest.id.equals(active)));
        }
        dialog.appendRadioCategory(mContext.getString(titleId), options);
    }

    private void select(String type, String id) {
        PackManager.activate(mContext, type, id);
        KidsManager.applyPacks(mContext);
        if (PackManifest.TYPE_COUNTRY.equals(type)) { // its language is allowed (the parent can change it)
            String locale = com.liskovsoft.smartyoutubetv2.common.kids.KidsLanguageDetector.getVariantLocale();
            if (!locale.isEmpty()) {
                com.liskovsoft.smartyoutubetv2.common.kids.KidsData.instance(mContext).setLanguageAllowed(locale, true);
            }
        }
        MessageHelpers.showLongMessage(mContext, R.string.kids_restart_needed);
    }

    private void showImport() {
        List<File> zips = findPackZips();
        if (zips.isEmpty()) {
            MessageHelpers.showLongMessage(mContext, R.string.kids_packs_import_none);
            return;
        }
        AppDialogPresenter dialog = AppDialogPresenter.instance(mContext);
        for (File zip : zips) {
            dialog.appendSingleButton(UiOptionItem.from(zip.getName(), option -> {
                dialog.closeDialog();
                try {
                    PackManager.Pack pack = PackManager.importZip(mContext, zip);
                    MessageHelpers.showLongMessage(mContext, mContext.getString(R.string.kids_packs_import_ok, pack.manifest.name));
                } catch (IllegalArgumentException e) {
                    MessageHelpers.showLongMessage(mContext, mContext.getString(R.string.kids_packs_import_error, e.getMessage()));
                }
            }));
        }
        dialog.showDialog(mContext.getString(R.string.kids_packs_import));
    }

    /**
     * Zips in Download/ with a manifest.json at the root
     */
    private static List<File> findPackZips() {
        List<File> result = new ArrayList<>();
        File[] files = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).listFiles();
        for (int i = 0; files != null && i < files.length; i++) {
            File file = files[i];
            if (!file.isFile() || !file.getName().toLowerCase().endsWith(".zip")) {
                continue;
            }
            ZipFile zip = null;
            try {
                zip = new ZipFile(file);
                if (zip.getEntry("manifest.json") != null) {
                    result.add(file);
                }
            } catch (Exception e) {
                // not a zip
            } finally {
                if (zip != null) {
                    try {
                        zip.close();
                    } catch (Exception e) {
                        // ignore
                    }
                }
            }
        }
        return result;
    }

    private void showCredits() {
        AppDialogPresenter dialog = AppDialogPresenter.instance(mContext);
        List<OptionItem> items = new ArrayList<>();
        for (String type : new String[] {PackManifest.TYPE_HERO, PackManifest.TYPE_COUNTRY}) {
            for (PackManager.Pack pack : PackManager.list(mContext, type)) {
                PackManifest m = pack.manifest;
                items.add(UiOptionItem.from(mContext.getString(R.string.kids_packs_by, m.name, m.author, m.licence),
                        m.credits.isEmpty() ? m.id + " v" + m.version : m.credits, option -> { }, false));
            }
        }
        items.add(UiOptionItem.from(com.liskovsoft.smartyoutubetv2.common.kids.KidsStrings.appName(mContext), "Fredoka (OFL), Luckiest Guy (Apache 2.0), voice: Microsoft Edge TTS", option -> { }, false));
        dialog.appendStringsCategory(mContext.getString(R.string.kids_packs_credits), items);
        dialog.showDialog(mContext.getString(R.string.kids_packs_credits));
    }

    private void showDelete() {
        AppDialogPresenter dialog = AppDialogPresenter.instance(mContext);
        for (String type : new String[] {PackManifest.TYPE_HERO, PackManifest.TYPE_COUNTRY}) {
            for (PackManager.Pack pack : PackManager.list(mContext, type)) {
                dialog.appendSingleButton(UiOptionItem.from(pack.manifest.name + " (" + pack.manifest.id + ")", option -> {
                    dialog.closeDialog();
                    PackManager.delete(mContext, type, pack.manifest.id);
                    KidsManager.applyPacks(mContext);
                    MessageHelpers.showLongMessage(mContext, R.string.kids_packs_deleted);
                }));
            }
        }
        dialog.showDialog(mContext.getString(R.string.kids_packs_delete));
    }
}
