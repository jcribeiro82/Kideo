package com.liskovsoft.smartyoutubetv2.common.kids;

import android.annotation.TargetApi;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.os.Build.VERSION;

import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.common.R;

import java.lang.ref.WeakReference;

/**
 * SmartTubeKids "locked mode" (lock task / screen pinning, API 21+).<br/>
 * <ul>
 *     <li>Device owner (set with adb dpm set-device-owner): the app is whitelisted with setLockTaskPackages,
 *     pinning starts without confirmation and can't be undone with system gestures.</li>
 *     <li>Otherwise: regular screen pinning. The system asks to confirm and the user can unpin with Back + Overview
 *     (the system asks for the device PIN only if that option is enabled in the Android settings).</li>
 * </ul>
 * NOTE: lock task keeps the user inside a single task. On Android 5.x only one task is allowed,
 * so the stkids flavor runs all activities in one task (see smarttubetv/src/stkids/AndroidManifest.xml).
 */
public final class KidsLockManager {
    private static final String TAG = KidsLockManager.class.getSimpleName();
    private static WeakReference<Activity> sLastActivity = new WeakReference<>(null);
    // Ask for screen pinning only once per app start (the system shows a confirmation without device owner)
    private static boolean sLockRequested;
    // The parent left the locked mode: don't lock again until the next app start
    private static boolean sUnlockedByParent;

    private KidsLockManager() {
    }

    public static boolean isSupported() {
        return VERSION.SDK_INT >= 21;
    }

    /**
     * Lock task keeps the user inside one task, but upstream activities are singleInstance (one task each).
     * Works only with the single task build (-PkidsSingleTask) or, on Android 6+, with device owner
     * (whitelisted packages may use several tasks).
     */
    public static boolean isAvailable(Context context) {
        if (!isSupported() || context == null) {
            return false;
        }

        return context.getResources().getBoolean(R.bool.kids_single_task) || (VERSION.SDK_INT >= 23 && isDeviceOwner(context));
    }

    public static void onActivityResumed(Activity activity) {
        if (!isSupported() || activity == null) {
            return;
        }

        sLastActivity = new WeakReference<>(activity);

        KidsData data = KidsData.instance(activity);

        if (!data.isKidsBuild() || !data.isLockOnStartEnabled() || sUnlockedByParent || sLockRequested || !isAvailable(activity)) {
            return;
        }

        sLockRequested = true;
        startLock(activity);
    }

    /**
     * Lock now (from the parent settings)
     */
    public static void lockNow() {
        Activity activity = sLastActivity.get();

        if (activity == null || !isAvailable(activity)) {
            return;
        }

        sUnlockedByParent = false;
        startLock(activity);
    }

    /**
     * Leave the locked mode (parent, PIN checked by the caller)
     */
    @TargetApi(21)
    public static void unlock() {
        sUnlockedByParent = true;
        Activity activity = sLastActivity.get();

        if (activity == null || !isSupported()) {
            return;
        }

        try {
            activity.stopLockTask();
        } catch (Exception e) { // SecurityException, IllegalStateException etc
            Log.e(TAG, "stopLockTask error: %s", e.getMessage());
        }
    }

    @SuppressWarnings("deprecation")
    @TargetApi(21)
    public static boolean isLocked(Context context) {
        if (!isSupported() || context == null) {
            return false;
        }

        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);

        if (am == null) {
            return false;
        }

        if (VERSION.SDK_INT >= 23) {
            return am.getLockTaskModeState() != ActivityManager.LOCK_TASK_MODE_NONE;
        }

        return am.isInLockTaskMode();
    }

    @TargetApi(21)
    public static boolean isDeviceOwner(Context context) {
        if (!isSupported() || context == null) {
            return false;
        }

        DevicePolicyManager dpm = (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);

        return dpm != null && dpm.isDeviceOwnerApp(context.getPackageName());
    }

    /**
     * Remove the device owner (parent, PIN checked by the caller). After that the app can be uninstalled normally.
     */
    @SuppressWarnings("deprecation")
    @TargetApi(21)
    public static boolean clearDeviceOwner(Context context) {
        if (!isDeviceOwner(context)) {
            return false;
        }

        unlock();

        try {
            DevicePolicyManager dpm = (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
            dpm.clearDeviceOwnerApp(context.getPackageName());
            return true;
        } catch (Exception e) {
            Log.e(TAG, "clearDeviceOwnerApp error: %s", e.getMessage());
            return false;
        }
    }

    @TargetApi(21)
    private static void startLock(Activity activity) {
        if (isLocked(activity)) {
            return;
        }

        try {
            if (isDeviceOwner(activity)) {
                DevicePolicyManager dpm = (DevicePolicyManager) activity.getSystemService(Context.DEVICE_POLICY_SERVICE);
                ComponentName admin = new ComponentName(activity, KidsDeviceAdminReceiver.class);
                dpm.setLockTaskPackages(admin, new String[] {activity.getPackageName()});
            }

            activity.startLockTask();
        } catch (Exception e) { // SecurityException, IllegalArgumentException etc
            Log.e(TAG, "startLockTask error: %s", e.getMessage());
        }
    }
}
