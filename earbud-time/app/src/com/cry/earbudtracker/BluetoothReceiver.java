package com.cry.earbudtracker;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * Wakes the monitor service whenever a Bluetooth device connects/disconnects
 * or the phone reboots, so recording is fully automatic after first setup.
 */
public class BluetoothReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Store.isMonitoring(context) || Store.isUserPaused(context)) return;
        try {
            Intent i = new Intent(context, MonitorService.class);
            if (Build.VERSION.SDK_INT >= 26) {
                context.startForegroundService(i);
            } else {
                context.startService(i);
            }
        } catch (Exception ignored) {
            // Foreground-service start can be restricted on some ROMs;
            // the already-running service (or next app open) still covers detection.
        }
    }
}
