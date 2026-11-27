package com.liskovsoft.smartyoutubetv2.common.kids;

import android.content.Context;

import com.liskovsoft.smartyoutubetv2.common.kids.packs.PackManager;

/**
 * SmartTubeKids texts: the active country pack can override any kids_* string (strings.json); otherwise the app
 * resources (pt-PT) are used.
 */
public final class KidsStrings {
    private KidsStrings() {
    }

    public static String get(Context context, int resId) {
        try {
            String override = PackManager.string(context, context.getResources().getResourceEntryName(resId));
            if (override != null) {
                return override;
            }
        } catch (Exception e) {
            // not a named resource: the app text
        }
        return context.getString(resId);
    }

    /**
     * The app's name (one string resource: app_name of the app module), for texts that mention it
     */
    public static String appName(Context context) {
        try {
            return String.valueOf(context.getApplicationInfo().loadLabel(context.getPackageManager()));
        } catch (Exception e) {
            return "Kids";
        }
    }

    public static String get(Context context, int resId, Object... args) {
        return String.format(java.util.Locale.getDefault(), get(context, resId), args);
    }
}
