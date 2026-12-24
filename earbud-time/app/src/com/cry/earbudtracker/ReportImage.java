package com.cry.earbudtracker;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

/** Draws a shareable monthly listening report poster (1080x1440). */
public class ReportImage {
    public static class Data {
        public String monthLabel;
        public long totalMs;
        public int count;
        public long longestMs;
        public int streak;
        public String topDevice;
        public long topDeviceMs;
        public int peakHour;
        public float[] dailyMinutes;
        public String title = "我的聆听报告";
        public String totalLabel = "本月总聆听";
        public String barsLabel = "每日聆听";
    }

    private static String fmtHM(long ms) {
        long m = ms / 60000;
        if (m >= 60) return (m / 60) + "h " + (m % 60) + "min";
        if (m >= 1) return m + "min";
        return (ms / 1000) + "s";
    }

    public static Bitmap create(Data d) {
        int w = 1080;
        int h = 1440;
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        // background
        p.setShader(new LinearGradient(0, 0, 0, h,
                Color.rgb(8, 8, 20), Color.rgb(5, 6, 12), Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
        glow(c, p, 90, 60, 720, Color.argb(150, 92, 60, 190));
        glow(c, p, 1060, 420, 640, Color.argb(120, 14, 110, 130));
        glow(c, p, 160, 1400, 680, Color.argb(95, 170, 70, 35));
        // stars
        long seed = 7;
        for (int i = 0; i < 110; i++) {
            seed = seed * 6364136223846793005L + 1442695040888963407L;
            float x = ((seed >>> 16) % 1000) / 1000f * w;
            seed = seed * 6364136223846793005L + 1442695040888963407L;
            float y = ((seed >>> 16) % 1000) / 1000f * h;
            p.setColor(Color.argb(30 + (int) ((seed >>> 8) % 70), 255, 255, 255));
            c.drawCircle(x, y, 2f, p);
        }

        Typeface light = Typeface.create("sans-serif-light", Typeface.NORMAL);
        Typeface medium = Typeface.create("sans-serif-medium", Typeface.NORMAL);
        Typeface regular = Typeface.create("sans-serif", Typeface.NORMAL);

        // header
        p.setTypeface(medium);
        p.setTextSize(34);
        p.setColor(Color.WHITE);
        p.setTextAlign(Paint.Align.LEFT);
        c.drawText("◉ Echotime", 72, 110, p);
        p.setTypeface(regular);
        p.setTextSize(30);
        p.setColor(Color.argb(180, 220, 224, 240));
        p.setTextAlign(Paint.Align.RIGHT);
        c.drawText(d.monthLabel, w - 72, 110, p);

        // title
        p.setTextAlign(Paint.Align.LEFT);
        p.setTypeface(medium);
        p.setTextSize(66);
        p.setColor(Color.WHITE);
        c.drawText(d.title, 72, 226, p);
        p.setTypeface(regular);
        p.setTextSize(30);
        p.setColor(Color.argb(175, 220, 224, 240));
        c.drawText("每一分钟聆听，都值得被记住", 72, 282, p);

        // dotted ring
        float cx = w / 2f;
        float cy = 560;
        float radius = 196;
        int dots = 72;
        int lit = (int) (dots * 0.78f);
        for (int i = 0; i < dots; i++) {
            double ang = -Math.PI / 2 + 2 * Math.PI * i / dots;
            float x = cx + (float) (radius * Math.cos(ang));
            float y = cy + (float) (radius * Math.sin(ang));
            if (i < lit) {
                float t = (float) i / dots;
                int col = Color.rgb(
                        (int) (168 + (64 - 168) * t),
                        (int) (130 + (224 - 130) * t),
                        (int) (255 + (208 - 255) * t));
                p.setColor(col);
                p.setShadowLayer(16, 0, 0, col);
                c.drawCircle(x, y, 7f, p);
                p.clearShadowLayer();
            } else {
                p.setColor(Color.argb(50, 255, 255, 255));
                c.drawCircle(x, y, 5f, p);
            }
        }
        // glass disc
        p.setShader(new LinearGradient(cx, cy - radius, cx, cy + radius,
                new int[]{Color.argb(44, 255, 255, 255),
                        Color.argb(14, 200, 215, 255),
                        Color.argb(24, 150, 170, 255)},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, radius - 34, p);
        p.setShader(null);

        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(regular);
        p.setTextSize(28);
        p.setColor(Color.argb(190, 220, 224, 240));
        c.drawText(d.totalLabel, cx, cy - 66, p);
        p.setTypeface(light);
        p.setTextSize(104);
        p.setShader(new LinearGradient(cx - 260, 0, cx + 260, 0,
                new int[]{Color.WHITE, Color.rgb(214, 196, 255), Color.rgb(168, 240, 232)},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawText(fmtHM(d.totalMs), cx, cy + 52, p);
        p.setShader(null);
        p.setTypeface(regular);
        p.setTextSize(28);
        p.setColor(Color.rgb(64, 224, 208));
        String top = d.topDevice == null ? "" : "主力耳机 · " + d.topDevice;
        c.drawText(top, cx, cy + 112, p);

        // stat boxes 2x2
        String[][] stats = {
                {d.count + " 次", "使用次数"},
                {fmtHM(d.longestMs), "最长一次"},
                {d.streak + " 天", "连续聆听"},
                {d.peakHour < 0 ? "—" : d.peakHour + ":00", "最爱时段"},
        };
        float boxW = (w - 144 - 28) / 2f;
        float boxH = 150;
        float startY = 852;
        for (int i = 0; i < 4; i++) {
            float x = 72 + (i % 2) * (boxW + 28);
            float y = startY + (i / 2) * (boxH + 28);
            glassBox(c, p, new RectF(x, y, x + boxW, y + boxH), 36);
            p.setTextAlign(Paint.Align.LEFT);
            p.setTypeface(light);
            p.setTextSize(56);
            p.setColor(Color.WHITE);
            c.drawText(stats[i][0], x + 36, y + 78, p);
            p.setTypeface(regular);
            p.setTextSize(26);
            p.setColor(Color.argb(175, 220, 224, 240));
            c.drawText(stats[i][1], x + 36, y + 120, p);
        }

        // daily bars
        float chartTop = 1236;
        float chartH = 110;
        float chartL = 72;
        float chartW = w - 144;
        p.setTextAlign(Paint.Align.LEFT);
        p.setTypeface(regular);
        p.setTextSize(26);
        p.setColor(Color.argb(175, 220, 224, 240));
        c.drawText(d.barsLabel, chartL, chartTop - 18, p);
        float[] daily = d.dailyMinutes == null ? new float[0] : d.dailyMinutes;
        float max = 1f;
        for (float v : daily) max = Math.max(max, v);
        if (daily.length > 0) {
            float slot = chartW / daily.length;
            float barW = slot * 0.52f;
            for (int i = 0; i < daily.length; i++) {
                float bx = chartL + slot * i + slot / 2;
                float barH = Math.max(6, chartH * daily[i] / max);
                RectF r = new RectF(bx - barW / 2, chartTop + chartH - barH,
                        bx + barW / 2, chartTop + chartH);
                if (daily[i] <= 0) {
                    p.setShader(null);
                    p.setColor(Color.argb(30, 255, 255, 255));
                } else {
                    p.setShader(new LinearGradient(0, r.top, 0, r.bottom,
                            Color.rgb(168, 130, 255), Color.rgb(64, 180, 208),
                            Shader.TileMode.CLAMP));
                }
                c.drawRoundRect(r, barW / 2, barW / 2, p);
                p.setShader(null);
            }
        }

        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(26);
        p.setColor(Color.argb(140, 220, 224, 240));
        c.drawText("Echotime · 自动统计", cx, h - 48, p);
        return bmp;
    }

    private static void glow(Canvas c, Paint p, float cx, float cy, float r, int color) {
        p.setShader(new RadialGradient(cx, cy, r,
                new int[]{color, Color.TRANSPARENT},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, p);
        p.setShader(null);
    }

    private static void glassBox(Canvas c, Paint p, RectF r, float radius) {
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(r.left, r.top, r.left, r.bottom,
                new int[]{Color.argb(52, 255, 255, 255),
                        Color.argb(20, 200, 215, 255),
                        Color.argb(26, 160, 180, 255)},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        c.drawRoundRect(r, radius, radius, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2f);
        p.setShader(new LinearGradient(r.left, r.top, r.right, r.bottom,
                new int[]{Color.argb(180, 255, 255, 255),
                        Color.argb(50, 160, 200, 255)},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        c.drawRoundRect(r, radius, radius, p);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
    }
}
