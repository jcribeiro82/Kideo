package com.liskovsoft.smartyoutubetv2.common.kids;

import android.app.Activity;
import androidx.appcompat.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;

import androidx.annotation.Nullable;

import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.prefs.AppPrefs;
import com.liskovsoft.smartyoutubetv2.common.utils.SimpleEditDialog;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/**
 * SmartTubeKids: menus and parent mode close by themselves.
 * <ul>
 *     <li>Every side panel/menu (AppDialogActivity) closes after 15 s without a touch/key, back to the Home/player.</li>
 *     <li>After the PIN, the parent session uses the parent timeout (60 s by default; 30 s/1/2/5 min in the settings),
 *     with a hint in the last 10 s that any touch cancels. It also ends when the app goes to the background or the
 *     screen turns off. The PIN is asked again next time; the locked mode (lock task) is restored.</li>
 *     <li>The PIN prompt closes after 15 s without input and at once after 3 wrong PINs (then the parent entry does
 *     nothing for 30 s, with no hint). The hero says "That's for grown-ups!".</li>
 * </ul>
 */
public final class KidsParentSession {
    public static final long MENU_TIMEOUT_MS = 15_000;
    public static final long PIN_TIMEOUT_MS = 15_000;
    public static final long COOLDOWN_MS = 30_000;
    public static final int MAX_WRONG = 3;
    public static final int[] TIMEOUTS_SEC = {30, 60, 120, 300};
    private static final String KEY_TIMEOUT = "kids_parent_timeout_sec";
    private static final long HINT_MS = 10_000;
    private static final Handler sHandler = new Handler(Looper.getMainLooper());
    private static final List<WeakReference<Activity>> sPanels = new ArrayList<>();
    private static boolean sActive;
    private static long sLastInteraction;
    private static long sCooldownUntil;
    private static boolean sHintShown;
    @Nullable
    private static BroadcastReceiver sScreenOff;
    @Nullable
    private static Context sContext;
    private static final Runnable sTick = KidsParentSession::tick;

    private KidsParentSession() {
    }

    public static int getTimeoutSec(Context context) {
        return AppPrefs.instance(context).getInt(KEY_TIMEOUT, 60);
    }

    public static void setTimeoutSec(Context context, int seconds) {
        AppPrefs.instance(context).putInt(KEY_TIMEOUT, seconds);
    }

    public static boolean isActive() {
        return sActive;
    }

    /**
     * The PIN was right: parent mode until the inactivity timeout
     */
    public static void start(Context context) {
        if (!KidsManager.isKidsUiEnabled()) {
            return;
        }
        sContext = context.getApplicationContext();
        sActive = true;
        onInteraction();
        if (sScreenOff == null) {
            sScreenOff = new BroadcastReceiver() {
                @Override
                public void onReceive(Context c, Intent intent) {
                    end("screen off");
                }
            };
            sContext.registerReceiver(sScreenOff, new IntentFilter(Intent.ACTION_SCREEN_OFF));
        }
        schedule();
        KidsPerf.log("parent: session started (%d s)", getTimeoutSec(sContext));
    }

    /**
     * Any touch/key in a kids activity or menu
     */
    public static void onInteraction() {
        sLastInteraction = System.currentTimeMillis();
        sHintShown = false;
    }

    /**
     * A side panel/menu is shown (AppDialogActivity.onResume)
     */
    public static void onPanelResumed(Activity panel) {
        if (!KidsManager.isKidsUiEnabled()) {
            return;
        }
        sContext = panel.getApplicationContext();
        for (int i = sPanels.size() - 1; i >= 0; i--) {
            if (sPanels.get(i).get() == null || sPanels.get(i).get() == panel) {
                sPanels.remove(i);
            }
        }
        sPanels.add(new WeakReference<>(panel));
        onInteraction();
        schedule();
    }

    public static void onPanelPaused(Activity panel) {
        for (int i = sPanels.size() - 1; i >= 0; i--) {
            if (sPanels.get(i).get() == null || sPanels.get(i).get() == panel) {
                sPanels.remove(i);
            }
        }
    }

    private static int sStarted;
    private static final Runnable sBackgroundCheck = () -> {
        if (sStarted <= 0 && sActive) {
            end("background");
        }
    };

    public static void onActivityStarted() {
        sStarted++;
        sHandler.removeCallbacks(sBackgroundCheck);
    }

    /**
     * No app activity in front for a moment (not just switching between them): the app went to the background
     */
    public static void onActivityStopped() {
        sStarted = Math.max(0, sStarted - 1);
        if (sStarted == 0) {
            sHandler.removeCallbacks(sBackgroundCheck);
            sHandler.postDelayed(sBackgroundCheck, 1_500);
        }
    }

    private static void schedule() {
        sHandler.removeCallbacks(sTick);
        sHandler.postDelayed(sTick, 1_000);
    }

    private static void tick() {
        boolean panels = hasPanels();
        if (!sActive && !panels) {
            return; // nothing to watch
        }
        long idle = System.currentTimeMillis() - sLastInteraction;
        long timeout = sActive && sContext != null ? getTimeoutSec(sContext) * 1_000L : MENU_TIMEOUT_MS;
        if (idle >= timeout) {
            if (sActive) {
                end("inactive");
            } else {
                closePanels();
            }
            return;
        }
        if (sActive && timeout - idle <= HINT_MS && !sHintShown && sContext != null) {
            sHintShown = true;
            MessageHelpers.showMessage(sContext, R.string.kids_parent_closing);
        }
        schedule();
    }

    private static boolean hasPanels() {
        for (WeakReference<Activity> ref : sPanels) {
            Activity activity = ref.get();
            if (activity != null && !activity.isFinishing()) {
                return true;
            }
        }
        return false;
    }

    private static void closePanels() {
        List<WeakReference<Activity>> panels = new ArrayList<>(sPanels);
        sPanels.clear();
        for (WeakReference<Activity> ref : panels) {
            Activity activity = ref.get();
            if (activity != null && !activity.isFinishing()) {
                activity.finish();
            }
        }
    }

    /**
     * Parent mode ends: menus closed, PIN needed again, locked mode restored
     */
    public static void end(String reason) {
        boolean wasActive = sActive;
        sActive = false;
        sHandler.removeCallbacks(sTick);
        closePanels();
        if (sScreenOff != null && sContext != null) {
            try {
                sContext.unregisterReceiver(sScreenOff);
            } catch (Exception e) {
                // not registered
            }
            sScreenOff = null;
        }
        if (wasActive && sContext != null) {
            if (KidsData.instance(sContext).isLockOnStartEnabled()) {
                KidsLockManager.lockNow(); // back into the locked mode if the parent had left it
            }
            KidsPerf.log("parent: session ended (%s)", reason);
        }
    }

    // ---- The PIN prompt ----

    public static boolean isCoolingDown() {
        return System.currentTimeMillis() < sCooldownUntil;
    }

    /**
     * The PIN prompt with the kids guards (15 s without input, 3 wrong PINs)
     * @param check true if the value is right (it also does what follows)
     */
    public static void askPin(Context context, String title, SimpleEditDialog.OnChange check) {
        if (!KidsManager.isKidsUiEnabled()) {
            SimpleEditDialog.showPassword(context, title, null, check);
            return;
        }
        if (isCoolingDown()) {
            return; // silent: nothing a child could learn from
        }
        final int[] wrong = {0};
        final AlertDialog[] shown = new AlertDialog[1];
        final boolean[] timedOut = {false};
        Runnable timeout = () -> {
            timedOut[0] = true;
            if (shown[0] != null && shown[0].isShowing()) {
                shown[0].dismiss();
            }
            sayGrownUps(context);
        };
        SimpleEditDialog.showPassword(context, title, null, value -> {
            sHandler.removeCallbacks(timeout);
            if (check.onChange(value)) {
                start(context);
                return true;
            }
            wrong[0]++;
            if (wrong[0] >= MAX_WRONG) {
                sCooldownUntil = System.currentTimeMillis() + COOLDOWN_MS;
                KidsPerf.log("parent: %d wrong PINs, cooldown", wrong[0]);
                sHandler.post(timeout);
                return true;
            }
            sHandler.postDelayed(timeout, PIN_TIMEOUT_MS);
            return false;
        }, () -> sHandler.removeCallbacks(timeout), (dialog, field) -> {
            shown[0] = dialog;
            sHandler.postDelayed(timeout, PIN_TIMEOUT_MS);
            field.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    sHandler.removeCallbacks(timeout); // typing: the 15 s start again
                    sHandler.postDelayed(timeout, PIN_TIMEOUT_MS);
                }

                @Override
                public void afterTextChanged(Editable s) {
                }
            });
        });
    }

    private static void sayGrownUps(Context context) {
        String text = KidsManager.withName(context,
                com.liskovsoft.smartyoutubetv2.common.kids.voice.KidsPhraseBook.template(context, "parents_only"));
        com.liskovsoft.smartyoutubetv2.common.kids.fun.KidsFun.say(context, text, "parents_only");
    }

    /**
     * Matches the parent PIN (settings password)
     */
    public static boolean matches(@Nullable String password, String value) {
        return Utils.passwordMatch(password, value);
    }
}
