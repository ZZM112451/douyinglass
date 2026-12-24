package com.cry.earbudtracker;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/** 24-hour listening distribution, rounded gradient bars. */
public class HourChartView extends View {
    private float[] values = new float[24]; // minutes per hour
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public HourChartView(Context c) {
        super(c);
    }

    public void setData(float[] v) {
        values = v == null ? new float[24] : v;
        invalidate();
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float padB = dp(20);
        float chartH = h - padB - dp(8);
        float slot = w / 24f;
        float barW = slot * 0.52f;
        float max = 0.001f;
        int peak = 0;
        for (int i = 0; i < 24; i++) {
            if (values[i] > max) {
                max = values[i];
                peak = i;
            }
        }
        for (int i = 0; i < 24; i++) {
            float cx = slot * i + slot / 2;
            float frac = values[i] / max;
            float barH = Math.max(dp(3), chartH * frac);
            float top = dp(8) + chartH - barH;
            RectF r = new RectF(cx - barW / 2, top, cx + barW / 2, dp(8) + chartH);
            if (values[i] <= 0) {
                paint.setShader(null);
                paint.setColor(Color.argb(26, 255, 255, 255));
            } else {
                int topColor = i == peak ? Color.rgb(255, 176, 102) : Color.rgb(168, 130, 255);
                int botColor = i == peak ? Color.rgb(255, 110, 90) : Color.rgb(64, 180, 208);
                paint.setShader(new LinearGradient(0, top, 0, r.bottom,
                        topColor, botColor, Shader.TileMode.CLAMP));
                if (i == peak) {
                    paint.setShadowLayer(dp(8), 0, 0, Color.argb(170, 255, 150, 90));
                }
            }
            canvas.drawRoundRect(r, barW / 2, barW / 2, paint);
            paint.clearShadowLayer();
            paint.setShader(null);
        }
        paint.setColor(Color.argb(140, 255, 255, 255));
        paint.setTextSize(dp(10));
        paint.setTextAlign(Paint.Align.CENTER);
        int[] marks = {0, 6, 12, 18, 23};
        for (int m : marks) {
            float cx = slot * m + slot / 2;
            canvas.drawText(m + "时", cx, h - dp(5), paint);
        }
    }
}
