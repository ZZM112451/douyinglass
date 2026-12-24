package com.cry.earbudtracker;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** GitHub-style listening calendar: columns are weeks, rows are weekdays. */
public class HeatmapView extends View {
    private float[] days = new float[0]; // minutes, oldest first, length multiple of 7
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public HeatmapView(Context c) {
        super(c);
    }

    public void setData(float[] d) {
        days = d == null ? new float[0] : d;
        invalidate();
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (days.length == 0) return;
        int cols = days.length / 7;
        float gap = dp(4);
        float cell = Math.min((getWidth() - gap * (cols - 1)) / cols,
                (getHeight() - gap * 6) / 7);
        float totalW = cols * cell + (cols - 1) * gap;
        float startX = (getWidth() - totalW) / 2;
        float max = 1f;
        for (float v : days) max = Math.max(max, v);
        for (int i = 0; i < days.length; i++) {
            int col = i / 7;
            int row = i % 7;
            float x = startX + col * (cell + gap);
            float y = row * (cell + gap);
            float v = days[i];
            if (v <= 0) {
                paint.setColor(Color.argb(22, 255, 255, 255));
            } else {
                float t = Math.min(1f, v / max);
                // deep violet -> bright cyan as listening grows
                int r = (int) (92 + (64 - 92) * t);
                int g = (int) (60 + (224 - 60) * t);
                int b = (int) (190 + (208 - 190) * t);
                int a = (int) (110 + 145 * t);
                paint.setColor(Color.argb(a, r, g, b));
                if (t > 0.75f) {
                    paint.setShadowLayer(dp(6), 0, 0, Color.argb(150, 64, 224, 208));
                }
            }
            canvas.drawRoundRect(new RectF(x, y, x + cell, y + cell),
                    cell * 0.32f, cell * 0.32f, paint);
            paint.clearShadowLayer();
        }
    }
}
