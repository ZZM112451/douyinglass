package com.cry.earbudtracker;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())
                && Store.isMonitoring(context) && !Store.isUserPaused(context)) {
            try {
                Intent i = new Intent(context, MonitorService.class);
                if (Build.VERSION.SDK_INT >= 26) {
                    context.startForegroundService(i);
                } else {
                    context.startService(i);
                }
            } catch (Exception ignored) {
                // Some OEM ROMs block this; the user can reopen the app to resume.
            }
        }
    }
}
