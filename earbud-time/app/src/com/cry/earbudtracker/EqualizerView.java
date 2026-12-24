package com.cry.earbudtracker;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/** Animated equalizer bars shown while earbuds are connected. */
public class EqualizerView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean active = false;
    private long startTime = System.currentTimeMillis();

    public EqualizerView(Context c) {
        super(c);
    }

    public void setActive(boolean a) {
        if (active != a) {
            active = a;
            startTime = System.currentTimeMillis();
            invalidate();
        }
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int bars = 18;
        float w = getWidth();
        float h = getHeight();
        float slot = w / bars;
        float barW = dp(2.6f);
        float t = (System.currentTimeMillis() - startTime) / 1000f;
        for (int i = 0; i < bars; i++) {
            float cx = slot * i + slot / 2;
            float frac;
            if (active) {
                double v = Math.sin(t * 3.1 + i * 0.85) * 0.5
                        + Math.sin(t * 5.3 + i * 1.7) * 0.3
                        + Math.sin(t * 1.7 + i * 0.4) * 0.2;
                frac = 0.22f + 0.68f * (float) Math.abs(v);
            } else {
                frac = 0.10f + 0.05f * (float) Math.abs(Math.sin(i * 0.9));
            }
            float barH = h * frac;
            float top = (h - barH) / 2;
            int topColor = active ? Color.rgb(168, 130, 255) : Color.argb(90, 200, 210, 240);
            int botColor = active ? Color.rgb(64, 224, 208) : Color.argb(60, 160, 180, 220);
            paint.setShader(new LinearGradient(0, top, 0, top + barH,
                    topColor, botColor, Shader.TileMode.CLAMP));
            if (active) paint.setShadowLayer(dp(5), 0, 0, Color.argb(80, 124, 92, 255));
            canvas.drawRoundRect(new RectF(cx - barW / 2, top, cx + barW / 2, top + barH),
                    barW / 2, barW / 2, paint);
            paint.clearShadowLayer();
            paint.setShader(null);
        }
        if (active) postInvalidateDelayed(50);
    }
}
