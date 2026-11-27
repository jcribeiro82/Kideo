package com.liskovsoft.smartyoutubetv2.common.kids;

import android.app.admin.DeviceAdminReceiver;

/**
 * SmartTubeKids: minimal device admin, needed only to become device owner (optional) for the locked mode:<br/>
 * <code>adb shell dpm set-device-owner io.github.jcribeiro82.kideo/com.liskovsoft.smartyoutubetv2.common.kids.KidsDeviceAdminReceiver</code><br/>
 * Declared only in the stkids flavor manifest.
 */
public class KidsDeviceAdminReceiver extends DeviceAdminReceiver {
}
