package com.cry.earbudtracker;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class Store {
    private static final String PREF = "earbud_data";

    public static class Session {
        public String device;
        public long start;
        public long end; // 0 = ongoing
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static synchronized void setMonitoring(Context c, boolean on) {
        prefs(c).edit().putBoolean("monitoring", on).apply();
    }

    public static synchronized boolean isMonitoring(Context c) {
        return prefs(c).getBoolean("monitoring", false);
    }

    public static synchronized void setUserPaused(Context c, boolean paused) {
        prefs(c).edit().putBoolean("user_paused", paused).apply();
    }

    public static synchronized boolean isUserPaused(Context c) {
        return prefs(c).getBoolean("user_paused", false);
    }

    public static synchronized String currentDevice(Context c) {
        return prefs(c).getString("cur_device", null);
    }

    public static synchronized long currentStart(Context c) {
        return prefs(c).getLong("cur_start", 0);
    }

    public static synchronized void touch(Context c) {
        if (currentDevice(c) != null) {
            prefs(c).edit().putLong("cur_last_seen", System.currentTimeMillis()).apply();
        }
    }

    /** Called by the service whenever the connected earphone set changes. device==null means none. */
    public static synchronized void onDeviceSeen(Context c, String device) {
        long now = System.currentTimeMillis();
        String cur = currentDevice(c);
        if (device == null) {
            if (cur != null) closeCurrent(c, now);
            return;
        }
        if (cur == null) {
            prefs(c).edit()
                    .putString("cur_device", device)
                    .putLong("cur_start", now)
                    .putLong("cur_last_seen", now)
                    .apply();
        } else if (!cur.equals(device)) {
            closeCurrent(c, now);
            prefs(c).edit()
                    .putString("cur_device", device)
                    .putLong("cur_start", now)
                    .putLong("cur_last_seen", now)
                    .apply();
        } else {
            touch(c);
        }
    }

    /** On service (re)start: if a session was left open and the device is gone, close it at last-seen. */
    public static synchronized void reconcileOnStart(Context c, String deviceNow) {
        String cur = currentDevice(c);
        if (cur != null && deviceNow == null) {
            long lastSeen = prefs(c).getLong("cur_last_seen", currentStart(c));
            closeCurrent(c, Math.max(lastSeen, currentStart(c)));
        } else {
            onDeviceSeen(c, deviceNow);
        }
    }

    public static synchronized void closeCurrent(Context c, long end) {
        String cur = currentDevice(c);
        long start = currentStart(c);
        if (cur != null && start > 0 && end > start) {
            appendSession(c, cur, start, end);
        }
        prefs(c).edit().remove("cur_device").remove("cur_start").remove("cur_last_seen").apply();
    }

    private static void appendSession(Context c, String device, long start, long end) {
        try {
            JSONArray arr = new JSONArray(prefs(c).getString("sessions", "[]"));
            JSONObject o = new JSONObject();
            o.put("device", device);
            o.put("start", start);
            o.put("end", end);
            arr.put(o);
            prefs(c).edit().putString("sessions", arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    public static synchronized List<Session> sessions(Context c) {
        List<Session> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs(c).getString("sessions", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Session s = new Session();
                s.device = o.optString("device", "耳机");
                s.start = o.optLong("start");
                s.end = o.optLong("end");
                if (s.end > s.start) out.add(s);
            }
        } catch (Exception ignored) {
        }
        String cur = currentDevice(c);
        if (cur != null && currentStart(c) > 0) {
            Session s = new Session();
            s.device = cur;
            s.start = currentStart(c);
            s.end = 0;
            out.add(s);
        }
        return out;
    }

    public static synchronized void addManualSession(Context c, String device,
                                                     long start, long end) {
        if (device != null && end > start) appendSession(c, device, start, end);
    }

    /** Replace all sessions from a backup JSON string. Returns count, or -1 if invalid. */
    public static synchronized int replaceSessionsJson(Context c, String json) {
        try {
            JSONArray arr = new JSONArray(json.trim());
            JSONArray clean = new JSONArray();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                String device = o.optString("device", "");
                long start = o.optLong("start");
                long end = o.optLong("end");
                if (!device.isEmpty() && end > start) {
                    JSONObject n = new JSONObject();
                    n.put("device", device);
                    n.put("start", start);
                    n.put("end", end);
                    clean.put(n);
                }
            }
            prefs(c).edit().putString("sessions", clean.toString()).apply();
            return clean.length();
        } catch (Exception e) {
            return -1;
        }
    }

    public static synchronized void clearAll(Context c) {
        prefs(c).edit().remove("sessions").apply();
    }

    /** Totals in millis per device, counting the ongoing session up to now. */
    public static Map<String, Long> totalsByDevice(Context c) {
        Map<String, Long> map = new LinkedHashMap<>();
        long now = System.currentTimeMillis();
        for (Session s : sessions(c)) {
            long e = s.end == 0 ? now : s.end;
            Long v = map.get(s.device);
            map.put(s.device, (v == null ? 0 : v) + Math.max(0, e - s.start));
        }
        return map;
    }

    public static long totalMillis(Context c, long from, long to) {
        long sum = 0;
        long now = System.currentTimeMillis();
        for (Session s : sessions(c)) {
            long e = s.end == 0 ? now : s.end;
            long a = Math.max(s.start, from);
            long b = Math.min(e, to);
            if (b > a) sum += b - a;
        }
        return sum;
    }

    public static long startOfToday() {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    // ---------- event log ----------
    public static synchronized void logEvent(Context c, String type, String detail) {
        try {
            JSONArray arr = new JSONArray(prefs(c).getString("event_log", "[]"));
            JSONObject o = new JSONObject();
            o.put("t", System.currentTimeMillis());
            o.put("type", type);
            o.put("detail", detail == null ? "" : detail);
            arr.put(o);
            while (arr.length() > 300) arr.remove(0);
            prefs(c).edit().putString("event_log", arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    public static synchronized java.util.List<String> eventLogLines(Context c) {
        java.util.List<String> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs(c).getString("event_log", "[]"));
            java.text.SimpleDateFormat f =
                    new java.text.SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA);
            for (int i = arr.length() - 1; i >= 0; i--) {
                JSONObject o = arr.getJSONObject(i);
                out.add(f.format(new java.util.Date(o.optLong("t"))) + "  "
                        + o.optString("type") + "  " + o.optString("detail"));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    // ---------- actual audio activity (sampled estimate) ----------
    private static String todayKey() {
        return new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)
                .format(new java.util.Date());
    }

    public static synchronized void addActive(Context c, String device, boolean isCall,
                                              long ms, int volumePct) {
        try {
            JSONObject root = new JSONObject(prefs(c).getString("active_stats", "{}"));
            if (!todayKey().equals(root.optString("date"))) {
                root.put("date", todayKey());
                root.put("todayMedia", 0);
                root.put("todayCall", 0);
                root.put("todayExposure", 0.0);
            }
            root.put(isCall ? "todayCall" : "todayMedia",
                    root.optLong(isCall ? "todayCall" : "todayMedia") + ms);
            double factor = volumePct < 50 ? 0.5 : volumePct < 70 ? 1.0
                    : volumePct < 85 ? 2.0 : 4.0;
            double exposure = (ms / 60000.0) * factor;
            root.put("todayExposure", root.optDouble("todayExposure") + exposure);
            JSONObject devices = root.optJSONObject("devices");
            if (devices == null) devices = new JSONObject();
            JSONObject dev = devices.optJSONObject(device);
            if (dev == null) dev = new JSONObject();
            dev.put(isCall ? "call" : "media",
                    dev.optLong(isCall ? "call" : "media") + ms);
            dev.put("exposure", dev.optDouble("exposure") + exposure);
            dev.put("lastVolume", volumePct);
            devices.put(device, dev);
            root.put("devices", devices);
            prefs(c).edit().putString("active_stats", root.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    public static synchronized JSONObject activeStats(Context c) {
        try {
            JSONObject root = new JSONObject(prefs(c).getString("active_stats", "{}"));
            if (!todayKey().equals(root.optString("date"))) {
                root.put("todayMedia", 0);
                root.put("todayCall", 0);
                root.put("todayExposure", 0.0);
            }
            return root;
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    public static synchronized void logVolume(Context c, int volumePct) {
        try {
            JSONArray arr = new JSONArray(prefs(c).getString("volume_log", "[]"));
            if (arr.length() > 0) {
                JSONObject last = arr.getJSONObject(arr.length() - 1);
                if (last.optInt("v") == volumePct) return;
            }
            JSONObject o = new JSONObject();
            o.put("t", System.currentTimeMillis());
            o.put("v", volumePct);
            arr.put(o);
            while (arr.length() > 200) arr.remove(0);
            prefs(c).edit().putString("volume_log", arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    // ---------- device merge & data repair ----------
    public static synchronized int mergeDevices(Context c, String from, String to) {
        int changed = 0;
        try {
            JSONArray arr = new JSONArray(prefs(c).getString("sessions", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                if (from.equals(o.optString("device"))) {
                    o.put("device", to);
                    changed++;
                }
            }
            prefs(c).edit().putString("sessions", arr.toString()).apply();
            if (from.equals(currentDevice(c))) {
                prefs(c).edit().putString("cur_device", to).apply();
            }
            logEvent(c, "设备合并", from + " → " + to + "（" + changed + " 条）");
        } catch (Exception ignored) {
        }
        return changed;
    }

    /** Dedupe, drop invalid/future sessions, clip overlaps. Returns a report. */
    public static synchronized String repairData(Context c) {
        int removed = 0, clipped = 0, deduped = 0;
        try {
            JSONArray arr = new JSONArray(prefs(c).getString("sessions", "[]"));
            java.util.List<JSONObject> list = new ArrayList<>();
            java.util.Set<String> seen = new java.util.HashSet<>();
            long now = System.currentTimeMillis();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                String device = o.optString("device", "");
                long start = o.optLong("start");
                long end = o.optLong("end");
                if (device.isEmpty() || end <= start || start > now) {
                    removed++;
                    continue;
                }
                if (end > now) end = now;
                String key = device + "|" + start + "|" + end;
                if (!seen.add(key)) {
                    deduped++;
                    continue;
                }
                JSONObject n = new JSONObject();
                n.put("device", device);
                n.put("start", start);
                n.put("end", end);
                list.add(n);
            }
            java.util.Collections.sort(list, new java.util.Comparator<JSONObject>() {
                public int compare(JSONObject a, JSONObject b) {
                    return Long.compare(a.optLong("start"), b.optLong("start"));
                }
            });
            JSONArray out = new JSONArray();
            long lastEnd = 0;
            for (JSONObject o : list) {
                long start = o.optLong("start");
                long end = o.optLong("end");
                if (start < lastEnd) {
                    start = lastEnd;
                    clipped++;
                    if (end <= start) {
                        removed++;
                        continue;
                    }
                    o.put("start", start);
                }
                lastEnd = Math.max(lastEnd, end);
                out.put(o);
            }
            prefs(c).edit().putString("sessions", out.toString()).apply();
            String report = "检查完成：保留 " + out.length() + " 条，"
                    + "去重 " + deduped + " 条，移除无效 " + removed
                    + " 条，修正重叠 " + clipped + " 条。";
            logEvent(c, "数据修复", report);
            return report;
        } catch (Exception e) {
            return "修复失败：" + e.getMessage();
        }
    }

    public static synchronized int[] integrityCounts(Context c) {
        // [total, overlappingPairs, invalid]
        int total = 0, overlap = 0, invalid = 0;
        try {
            JSONArray arr = new JSONArray(prefs(c).getString("sessions", "[]"));
            java.util.List<long[]> spans = new ArrayList<>();
            long now = System.currentTimeMillis();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                long start = o.optLong("start");
                long end = o.optLong("end");
                total++;
                if (end <= start || start > now) invalid++;
                else spans.add(new long[]{start, end});
            }
            java.util.Collections.sort(spans, new java.util.Comparator<long[]>() {
                public int compare(long[] a, long[] b) {
                    return Long.compare(a[0], b[0]);
                }
            });
            long lastEnd = 0;
            for (long[] sp : spans) {
                if (sp[0] < lastEnd) overlap++;
                lastEnd = Math.max(lastEnd, sp[1]);
            }
        } catch (Exception ignored) {
        }
        return new int[]{total, overlap, invalid};
    }

    public static String fmtDuration(long ms) {
        long sec = ms / 1000;
        long h = sec / 3600;
        long m = (sec % 3600) / 60;
        long s = sec % 60;
        if (h > 0) return h + " 小时 " + m + " 分钟";
        if (m > 0) return m + " 分钟 " + s + " 秒";
        return s + " 秒";
    }

    public static String fmtTime(long t) {
        return new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(new Date(t));
    }

    public static String exportCsv(Context c) {
        StringBuilder sb = new StringBuilder("耳机,开始,结束,时长(分钟)\n");
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA);
        long now = System.currentTimeMillis();
        for (Session s : sessions(c)) {
            long e = s.end == 0 ? now : s.end;
            sb.append(s.device.replace(",", " ")).append(',')
                    .append(f.format(new Date(s.start))).append(',')
                    .append(s.end == 0 ? "进行中" : f.format(new Date(e))).append(',')
                    .append(String.format(Locale.US, "%.1f", (e - s.start) / 60000.0))
                    .append('\n');
        }
        return sb.toString();
    }
}
