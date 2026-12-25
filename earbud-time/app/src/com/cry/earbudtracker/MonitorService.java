package com.cry.earbudtracker;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import java.util.Set;

public class MonitorService extends Service {
    public static volatile boolean running = false;
    private String lastScannedDevice = null;
    private boolean firstScanDone = false;
    private long lastHighVolumeNotify = 0;
    private long lastPollAt = 0;
    private int lastVolumePct = -1;
    private static final String CHANNEL = "earbud_monitor";
    private static final int NOTIF_ID = 1;

    private AudioManager audioManager;
    private Handler handler;
    private boolean firstScan = true;

    private final AudioDeviceCallback callback = new AudioDeviceCallback() {
        @Override
        public void onAudioDevicesAdded(AudioDeviceInfo[] addedDevices) {
            scan();
        }

        @Override
        public void onAudioDevicesRemoved(AudioDeviceInfo[] removedDevices) {
            scan();
        }
    };

    private long restNotifiedForStart = 0;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            scan();
            updateNotification();
            maybeRestReminder();
            maybeMilestone();
            maybeScheduledReports();
            TodayWidgetProvider.updateAll(MonitorService.this);
            handler.postDelayed(this, 30000);
        }
    };

    /** Gentle nudge after 2h of continuous listening, once per session. */
    private void maybeRestReminder() {
        String cur = Store.currentDevice(this);
        long start = Store.currentStart(this);
        if (cur == null || start == 0) return;
        boolean enabled = getSharedPreferences("earbud_data", MODE_PRIVATE)
                .getBoolean("rest_reminder", true);
        if (!enabled) return;
        long elapsed = System.currentTimeMillis() - start;
        int thresholdMin = getSharedPreferences("earbud_data", MODE_PRIVATE)
                .getInt("rest_threshold_min", 120);
        if (elapsed >= thresholdMin * 60000L && restNotifiedForStart != start) {
            restNotifiedForStart = start;
            NotificationManager nm = (NotificationManager)
                    getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                try {
                    nm.notify(2, buildNotification(
                            "已经连续听了 " + Store.fmtDuration(elapsed)
                                    + "，摘下来让耳朵休息一下吧"));
                } catch (Exception ignored) {
                }
            }
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        running = true;
        Store.repairData(this);
        Store.logEvent(this, "监测启动", "后台监测服务已运行");
        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        handler = new Handler(Looper.getMainLooper());
        createChannel();
        Notification n = buildNotification("正在等待耳机连接…");
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
        } else {
            startForeground(NOTIF_ID, n);
        }
        if (audioManager != null) {
            audioManager.registerAudioDeviceCallback(callback, handler);
        }
        scan();
        handler.postDelayed(ticker, 30000);
        handler.postDelayed(audioPoller, 5000);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        scan();
        updateNotification();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        Store.logEvent(this, "监测停止", "后台监测服务已停止");
        if (handler != null) {
            handler.removeCallbacks(ticker);
            handler.removeCallbacks(audioPoller);
        }
        if (audioManager != null) {
            try {
                audioManager.unregisterAudioDeviceCallback(callback);
            } catch (Exception ignored) {
            }
        }
        // Only close the session when monitoring was explicitly turned off.
        // If the system kills us, the open session is reconciled on restart.
        if (!Store.isMonitoring(this)) {
            Store.closeCurrent(this, System.currentTimeMillis());
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    /** One-time celebration notifications for companion/total milestones. */
    private void maybeMilestone() {
        try {
            android.content.SharedPreferences prefs =
                    getSharedPreferences("earbud_data", MODE_PRIVATE);
            java.util.List<Store.Session> sessions = Store.sessions(this);
            java.util.Map<String, Long> totals = Store.totalsByDevice(this);
            java.util.Map<String, Long> firsts = new java.util.HashMap<>();
            for (Store.Session sess : sessions) {
                Long f = firsts.get(sess.device);
                if (f == null || sess.start < f) firsts.put(sess.device, sess.start);
            }
            long[] hourMarks = {10, 50, 100, 250, 500, 1000};
            long[] dayMarks = {30, 100, 365};
            for (java.util.Map.Entry<String, Long> e : totals.entrySet()) {
                for (long mark : hourMarks) {
                    String key = "mile_h_" + e.getKey() + "_" + mark;
                    if (e.getValue() >= mark * 3600000L && !prefs.getBoolean(key, false)) {
                        prefs.edit().putBoolean(key, true).apply();
                        notifyMilestone(e.getKey() + " 已经陪你听了 " + mark + " 小时");
                        return;
                    }
                }
                Long first = firsts.get(e.getKey());
                if (first != null) {
                    long days = (System.currentTimeMillis() - first) / 86400000L + 1;
                    for (long mark : dayMarks) {
                        String key = "mile_d_" + e.getKey() + "_" + mark;
                        if (days >= mark && !prefs.getBoolean(key, false)) {
                            prefs.edit().putBoolean(key, true).apply();
                            notifyMilestone(e.getKey() + " 陪你第 " + mark + " 天了");
                            return;
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void notifyMilestone(String text) {
        NotificationManager nm = (NotificationManager)
                getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            try {
                nm.notify(3, buildNotification("✦ 里程碑 · " + text));
            } catch (Exception ignored) {
            }
        }
    }

    private final Runnable audioPoller = new Runnable() {
        @Override
        public void run() {
            pollAudioActivity();
            handler.postDelayed(this, 5000);
        }
    };

    /**
     * Sample actual audio activity every 5s while an earphone is connected.
     * Media vs call is distinguished by audio mode; this is an estimate,
     * clearly labelled as such in the UI.
     */
    static String routeName(android.media.AudioDeviceInfo di) {
        String kind;
        switch (di.getType()) {
            case android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
            case android.media.AudioDeviceInfo.TYPE_BLE_HEADSET:
            case android.media.AudioDeviceInfo.TYPE_BLE_SPEAKER:
                kind = "蓝牙"; break;
            case android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER:
                kind = "手机扬声器"; break;
            case android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET:
            case android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
                kind = "有线耳机"; break;
            case android.media.AudioDeviceInfo.TYPE_USB_HEADSET:
            case android.media.AudioDeviceInfo.TYPE_USB_DEVICE:
                kind = "USB"; break;
            case android.media.AudioDeviceInfo.TYPE_BUILTIN_EARPIECE:
                kind = "听筒"; break;
            default:
                kind = "其他输出"; break;
        }
        CharSequence name = di.getProductName();
        return name == null || name.length() == 0 ? kind : kind + " · " + name;
    }

    private void pollAudioActivity() {
        try {
            String device = Store.currentDevice(this);
            if (audioManager == null) return;
            int mode = audioManager.getMode();
            boolean inCall = mode == AudioManager.MODE_IN_CALL
                    || mode == AudioManager.MODE_IN_COMMUNICATION;
            boolean music = false;
            try {
                music = audioManager.isMusicActive();
            } catch (Exception ignored) {
            }
            String route = "";
            try {
                java.util.List<android.media.AudioPlaybackConfiguration> configs =
                        audioManager.getActivePlaybackConfigurations();
                for (android.media.AudioPlaybackConfiguration cfg : configs) {
                    int usage = cfg.getAudioAttributes().getUsage();
                    if (usage == android.media.AudioAttributes.USAGE_MEDIA
                            || usage == android.media.AudioAttributes.USAGE_GAME
                            || usage == android.media.AudioAttributes.USAGE_UNKNOWN) {
                        music = true;
                        try {
                            android.media.AudioDeviceInfo di = cfg.getAudioDeviceInfo();
                            if (di != null) route = routeName(di);
                        } catch (Exception ignored) {
                        }
                        break;
                    }
                }
            } catch (Exception ignored) {
            }
            long nowMs = System.currentTimeMillis();
            long delta = lastPollAt == 0 ? 5000
                    : Math.min(15000, Math.max(1000, nowMs - lastPollAt));
            lastPollAt = nowMs;
            // Heartbeat so the UI/diagnosis can tell sampling is alive.
            getSharedPreferences("earbud_data", MODE_PRIVATE).edit()
                    .putLong("last_poll_at", nowMs)
                    .putBoolean("last_music_active", music || inCall)
                    .putString("last_playback_route", route)
                    .apply();
            if (device == null) return;
            if (!inCall && !music) return;
            int stream = inCall ? AudioManager.STREAM_VOICE_CALL
                    : AudioManager.STREAM_MUSIC;
            int vol = audioManager.getStreamVolume(stream);
            int max = Math.max(1, audioManager.getStreamMaxVolume(stream));
            int pct = Math.round(100f * vol / max);
            Store.addActive(this, device, inCall, delta, pct);
            if (pct != lastVolumePct) {
                lastVolumePct = pct;
                Store.logVolume(this, pct);
            }
            boolean highOn = getSharedPreferences("earbud_data", MODE_PRIVATE)
                    .getBoolean("high_volume_reminder", true);
            long now = System.currentTimeMillis();
            if (highOn && !inCall && pct >= 85
                    && now - lastHighVolumeNotify > 30 * 60000L) {
                lastHighVolumeNotify = now;
                Store.logEvent(this, "高音量", device + " 音量 " + pct + "%");
                NotificationManager nm = (NotificationManager)
                        getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null) {
                    try {
                        nm.notify(4, buildNotification(
                                "音量已达 " + pct + "%，调低一点更护耳（音量百分比，非分贝）"));
                    } catch (Exception ignored) {
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void maybeScheduledReports() {
        try {
            android.content.SharedPreferences prefs =
                    getSharedPreferences("earbud_data", MODE_PRIVATE);
            java.util.Calendar cal = java.util.Calendar.getInstance();
            int hour = cal.get(java.util.Calendar.HOUR_OF_DAY);
            int minute = cal.get(java.util.Calendar.MINUTE);
            String today = new java.text.SimpleDateFormat("yyyy-MM-dd",
                    java.util.Locale.CHINA).format(cal.getTime());

            // late-night reminder at 23:30 if still listening
            if (prefs.getBoolean("late_night_reminder", true)
                    && hour == 23 && minute >= 30
                    && Store.currentDevice(this) != null
                    && !today.equals(prefs.getString("late_night_sent", ""))) {
                prefs.edit().putString("late_night_sent", today).apply();
                Store.logEvent(this, "深夜提醒", Store.currentDevice(this));
                notifyText(5, "夜深了，还戴着耳机呢。早点休息，耳朵和睡眠都重要。");
            }
            // auto daily report at 22:00, weekly on Sunday 20:00
            if (prefs.getBoolean("auto_reports", false)) {
                if (hour == 22 && minute < 5
                        && !today.equals(prefs.getString("daily_report_sent", ""))) {
                    prefs.edit().putString("daily_report_sent", today).apply();
                    long ms = Store.totalMillis(this, Store.startOfToday(),
                            System.currentTimeMillis());
                    notifyText(6, "今日聆听小结：共 " + Store.fmtDuration(ms)
                            + "，打开Echotime看完整报告。");
                }
                if (cal.get(java.util.Calendar.DAY_OF_WEEK) == java.util.Calendar.SUNDAY
                        && hour == 20 && minute < 5
                        && !today.equals(prefs.getString("weekly_report_sent", ""))) {
                    prefs.edit().putString("weekly_report_sent", today).apply();
                    long weekStart = Store.startOfToday() - 6L * 86400000L;
                    long ms = Store.totalMillis(this, weekStart,
                            System.currentTimeMillis());
                    notifyText(7, "本周聆听小结：共 " + Store.fmtDuration(ms)
                            + "，可以生成本周小结分享了。");
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void notifyText(int id, String text) {
        NotificationManager nm = (NotificationManager)
                getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            try {
                nm.notify(id, buildNotification(text));
            } catch (Exception ignored) {
            }
        }
    }

    private void scan() {
        String device = detectEarphone();
        if (firstScanDone) {
            if (device != null && !device.equals(lastScannedDevice)) {
                Store.logEvent(this, "耳机连接", device);
                checkAbnormalConnections(device);
            } else if (device == null && lastScannedDevice != null) {
                Store.logEvent(this, "耳机断开", lastScannedDevice);
            }
        }
        firstScanDone = true;
        lastScannedDevice = device;
        if (firstScan) {
            firstScan = false;
            Store.reconcileOnStart(this, device);
        } else {
            Store.onDeviceSeen(this, device);
        }
        updateNotification();
        TodayWidgetProvider.updateAll(this);
    }

    /** Warn if the earphone keeps dropping: 5+ short sessions in 30 minutes. */
    private void checkAbnormalConnections(String device) {
        try {
            long now = System.currentTimeMillis();
            int shortCount = 0;
            for (Store.Session sess : Store.sessions(this)) {
                if (device.equals(sess.device) && sess.end > 0
                        && sess.end - sess.start < 60000
                        && now - sess.end < 30 * 60000L) {
                    shortCount++;
                }
            }
            android.content.SharedPreferences prefs =
                    getSharedPreferences("earbud_data", MODE_PRIVATE);
            if (shortCount >= 5
                    && now - prefs.getLong("abnormal_notified", 0) > 3600000L) {
                prefs.edit().putLong("abnormal_notified", now).apply();
                Store.logEvent(this, "异常连接",
                        device + " 30 分钟内短暂断开 " + shortCount + " 次");
                notifyText(8, device + " 最近频繁断开（30 分钟内 " + shortCount
                        + " 次短连接），检查一下电量和蓝牙距离。");
            }
        } catch (Exception ignored) {
        }
    }

    /** Returns a display name for the connected earphone output, or null if none. */
    private String detectEarphone() {
        if (audioManager == null) return null;
        AudioDeviceInfo[] devices;
        try {
            devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS);
        } catch (Exception e) {
            return null;
        }
        AudioDeviceInfo best = null;
        int bestPriority = Integer.MAX_VALUE;
        for (AudioDeviceInfo d : devices) {
            int p = priority(d.getType());
            if (p >= 0 && p < bestPriority) {
                bestPriority = p;
                best = d;
            }
        }
        if (best == null) return null;
        return displayName(best);
    }

    private int priority(int type) {
        switch (type) {
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:
                return 1;
            case 26: // TYPE_BLE_HEADSET (API 31)
                return 2;
            case AudioDeviceInfo.TYPE_WIRED_HEADSET:
            case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
                return 3;
            case AudioDeviceInfo.TYPE_USB_HEADSET:
                return 4;
            case 23: // TYPE_HEARING_AID
                return 5;
            case AudioDeviceInfo.TYPE_BLUETOOTH_SCO:
                return 6;
            default:
                return -1;
        }
    }

    private String displayName(AudioDeviceInfo info) {
        // Try to resolve the real Bluetooth device name from its address.
        try {
            String address = Build.VERSION.SDK_INT >= 28 ? info.getAddress() : null;
            if (address != null && address.contains(":")) {
                BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
                if (adapter != null) {
                    Set<BluetoothDevice> bonded = adapter.getBondedDevices();
                    if (bonded != null) {
                        for (BluetoothDevice bd : bonded) {
                            if (address.equalsIgnoreCase(bd.getAddress())) {
                                String name = bd.getName();
                                if (name != null && !name.trim().isEmpty()) return name.trim();
                            }
                        }
                    }
                }
            }
        } catch (SecurityException ignored) {
            // BLUETOOTH_CONNECT not granted yet; fall through to product name.
        } catch (Exception ignored) {
        }
        CharSequence product = info.getProductName();
        if (product != null && product.toString().trim().length() > 0) {
            return product.toString().trim();
        }
        switch (info.getType()) {
            case AudioDeviceInfo.TYPE_WIRED_HEADSET:
            case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:
                return "有线耳机";
            case AudioDeviceInfo.TYPE_USB_HEADSET:
                return "USB耳机";
            default:
                return "蓝牙耳机";
        }
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && nm.getNotificationChannel(CHANNEL) == null) {
                NotificationChannel ch = new NotificationChannel(
                        CHANNEL, "Echotime", NotificationManager.IMPORTANCE_LOW);
                ch.setDescription("自动识别并记录耳机使用时长");
                nm.createNotificationChannel(ch);
            }
        }
    }

    private Notification buildNotification(String text) {
        Intent open = new Intent(this, MainActivity.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getActivity(this, 0, open, flags);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL)
                : new Notification.Builder(this);
        return b.setContentTitle("Echotime · 自动记录中")
                .setContentText(text)
                .setSmallIcon(android.R.drawable.stat_sys_headset)
                .setContentIntent(pi)
                .setOngoing(true)
                .build();
    }

    private void updateNotification() {
        String cur = Store.currentDevice(this);
        String text;
        if (cur != null) {
            long elapsed = System.currentTimeMillis() - Store.currentStart(this);
            text = "正在使用：" + cur + " · 本次 " + Store.fmtDuration(Math.max(0, elapsed));
        } else {
            text = "正在等待耳机连接…";
        }
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            try {
                nm.notify(NOTIF_ID, buildNotification(text));
            } catch (Exception ignored) {
            }
        }
    }
}
