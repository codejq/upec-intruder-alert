package com.piisoft.upecfacerecognition;

import android.app.admin.DeviceAdminReceiver;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.UserHandle;
import android.provider.Settings;
import android.util.Log;

/** Device admin with only the "watch-login" policy: tells us about wrong unlock attempts. */
public class AdminReceiver extends DeviceAdminReceiver {

    public static ComponentName component(Context c) { return new ComponentName(c, AdminReceiver.class); }

    public static boolean active(Context c) {
        DevicePolicyManager dpm = c.getSystemService(DevicePolicyManager.class);
        return dpm != null && dpm.isAdminActive(component(c));
    }

    @Override public void onPasswordFailed(Context context, Intent intent, UserHandle user) {
        Prefs prefs = new Prefs(context);
        Log.i("Intruder", "password failed; protection=" + prefs.enabled());
        if (!prefs.enabled()) return;
        int failed = 1;
        try {
            DevicePolicyManager dpm = context.getSystemService(DevicePolicyManager.class);
            failed = dpm.getCurrentFailedPasswordAttempts();
        } catch (SecurityException ignored) { }
        if (failed < prefs.threshold()) return;
        // Only once per streak of wrong attempts (threshold, then every 3 more).
        if (failed > prefs.threshold() && (failed - prefs.threshold()) % 3 != 0) return;
        Log.i("Intruder", "failed=" + failed + " threshold=" + prefs.threshold() + " overlay=" + Settings.canDrawOverlays(context));
        if (!Settings.canDrawOverlays(context)) return;
        Intent i = new Intent(context, CaptureActivity.class)
                .putExtra(CaptureActivity.EXTRA_ATTEMPTS, failed)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        context.startActivity(i);
    }

    @Override public CharSequence onDisableRequested(Context context, Intent intent) {
        return context.getString(R.string.admin_disable_warning);
    }
}
