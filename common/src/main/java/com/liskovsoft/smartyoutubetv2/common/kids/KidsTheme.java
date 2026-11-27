package com.liskovsoft.smartyoutubetv2.common.kids;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;

import androidx.core.content.ContextCompat;

import com.liskovsoft.smartyoutubetv2.common.kids.packs.PackManager;
import com.liskovsoft.smartyoutubetv2.common.kids.packs.PackManifest;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;

/**
 * SmartTubeKids visual theme, owned by the active hero:
 * <ul>
 *     <li>no hero pack: the core's neutral theme (plain navy/teal gradient, plain play shield, the hero rocks while
 *     loading, no web effects);</li>
 *     <li>the built-in optional "web hero" ({@link #WEB_HERO_ID}, chosen in Pacotes): red/blue, web backgrounds,
 *     web-line loader, the web-shooting card transition, web logo;</li>
 *     <li>a hero pack: its palette, background image and style ("theme": {"style": "web" | "plain"}).</li>
 * </ul>
 */
public final class KidsTheme {
    public static final String WEB_HERO_ID = "builtin.hero.web";
    private static final String KEY_THEME_V1 = "kids_theme_v1";
    // Core (neutral)
    public static final int NEUTRAL_BAR = 0xFF12355B;
    public static final int NEUTRAL_START = 0xFF12355B;
    public static final int NEUTRAL_END = 0xFF1F6F8B;
    // Web hero
    public static final int WEB_BAR = 0xFF0D3C8C;

    private KidsTheme() {
    }

    /**
     * Once: installs from before the theme split keep the web hero they had (new installs start neutral)
     */
    public static void migrate(Context context, boolean existingInstall) {
        AppPrefs prefs = AppPrefs.instance(context);
        if (prefs.getBoolean(KEY_THEME_V1, false)) {
            return;
        }
        prefs.putBoolean(KEY_THEME_V1, true);
        if (existingInstall && PackManager.getActiveId(context, PackManifest.TYPE_HERO).isEmpty()) {
            PackManager.activate(context, PackManifest.TYPE_HERO, WEB_HERO_ID);
        }
    }

    /**
     * Web decorations (web backgrounds, web-line loader, web-shooting transition)
     */
    public static boolean isWeb(Context context) {
        if (WEB_HERO_ID.equals(PackManager.getActiveId(context, PackManifest.TYPE_HERO))) {
            return true;
        }
        PackManager.Pack hero = PackManager.hero(context);
        return hero != null && "web".equals(hero.manifest.style);
    }

    /**
     * Title bar / panel colour
     */
    public static int barColor(Context context) {
        PackManager.Pack hero = PackManager.hero(context);
        Integer color = hero != null ? hero.manifest.palette.get("background") : null;
        if (color != null) {
            return color;
        }
        return isWeb(context) ? WEB_BAR : NEUTRAL_BAR;
    }

    /**
     * Full-screen background: the hero pack's image, the web background, or the neutral gradient
     */
    public static Drawable background(Context context) {
        Bitmap image = PackManager.heroImage(context, "background", 1280);
        if (image != null) {
            return new BitmapDrawable(context.getResources(), image);
        }
        int res = resource(context, isWeb(context) ? "kids_web_background" : "kids_theme_background");
        Drawable drawable = res != 0 ? ContextCompat.getDrawable(context, res) : null;
        if (drawable != null) {
            return drawable;
        }
        return new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] {NEUTRAL_START, NEUTRAL_END});
    }

    /**
     * The window background of a kids activity
     */
    public static void applyWindow(Activity activity) {
        activity.getWindow().setBackgroundDrawable(background(activity));
    }

    /**
     * Title logo (shield): the web one for the web hero, else the plain one (0 = the theme's appLogo)
     */
    public static int logoRes(Context context) {
        return resource(context, isWeb(context) ? "kids_logo_web" : "kids_logo");
    }

    /**
     * Loader animation: the hero on its web line (web hero) or rocking (core)
     */
    public static int loaderRes(Context context) {
        return resource(context, isWeb(context) ? "progress_large_web" : "progress_large_holo");
    }

    private static int resource(Context context, String name) {
        return context.getResources().getIdentifier(name, "drawable", context.getPackageName());
    }
}
