package com.liskovsoft.smartyoutubetv2.common.kids;

import android.content.Context;
import android.graphics.Typeface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.Nullable;

/**
 * SmartTubeKids fonts, bundled only in the kids build (smarttubetv/src/stkids/assets/fonts, made by
 * tools/fonts/make_fonts.py): Fredoka SemiBold/Bold (SIL OFL 1.1) for titles, buttons, numbers and letters;
 * Luckiest Guy (Apache 2.0) for the big greeting and celebration words. Android 5 has no res/font, so they are
 * loaded once from the assets and cached. Without the files (regular builds) everything falls back to the
 * system bold font.
 */
public final class KidsFonts {
    private static Typeface sSemiBold;
    private static Typeface sBold;
    private static Typeface sFun;
    private static boolean sLoaded;

    private KidsFonts() {
    }

    private static synchronized void load(Context context) {
        if (sLoaded) {
            return;
        }
        sLoaded = true;
        if (!KidsData.instance(context).isKidsBuild()) {
            return;
        }
        sSemiBold = fromAsset(context, "fonts/Fredoka-SemiBold.ttf");
        sBold = fromAsset(context, "fonts/Fredoka-Bold.ttf");
        sFun = fromAsset(context, "fonts/LuckiestGuy-Regular.ttf");
    }

    @Nullable
    private static Typeface fromAsset(Context context, String path) {
        try {
            return Typeface.createFromAsset(context.getApplicationContext().getAssets(), path);
        } catch (Exception e) { // not bundled
            return null;
        }
    }

    /**
     * Fredoka SemiBold: row titles, card titles, menus
     */
    public static Typeface semiBold(Context context) {
        load(context);
        return sSemiBold != null ? sSemiBold : Typeface.DEFAULT_BOLD;
    }

    /**
     * Fredoka Bold: buttons, quiz numbers and letters, screen titles
     */
    public static Typeface bold(Context context) {
        load(context);
        return sBold != null ? sBold : Typeface.DEFAULT_BOLD;
    }

    /**
     * Luckiest Guy: the big greeting and celebration words only
     */
    public static Typeface fun(Context context) {
        load(context);
        return sFun != null ? sFun : bold(context);
    }

    public static boolean isAvailable(Context context) {
        load(context);
        return sBold != null;
    }

    /**
     * Applies Fredoka (bold if the text was bold) to a view tree, kids build only
     */
    public static void apply(@Nullable View view) {
        if (view == null || !isAvailable(view.getContext())) {
            return;
        }
        if (view instanceof TextView) {
            TextView text = (TextView) view;
            Typeface current = text.getTypeface();
            boolean bold = current != null && current.isBold();
            if (current != sSemiBold && current != sBold && current != sFun) {
                text.setTypeface(bold ? sBold : sSemiBold);
            }
        } else if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                apply(group.getChildAt(i));
            }
        }
    }
}
