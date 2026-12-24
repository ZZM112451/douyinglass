package com.cry.earbudtracker;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/** Minimal line headphone on a frosted disc. */
public class HeadphoneIconView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public HeadphoneIconView(Context c) {
        super(c);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float cx = w / 2f;
        float cy = h / 2f;
        float r = Math.min(w, h) / 2f;

        // frosted disc
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0, 0, 0, h,
                Color.argb(64, 255, 255, 255),
                Color.argb(34, 205, 218, 250), Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, r, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, r * 0.035f));
        paint.setColor(Color.argb(110, 255, 255, 255));
        canvas.drawCircle(cx, cy, r - paint.getStrokeWidth(), paint);

        // thin headphone line-art
        paint.setColor(Color.argb(235, 255, 255, 255));
        paint.setStrokeWidth(r * 0.09f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        float bandR = r * 0.50f;
        canvas.drawArc(new RectF(cx - bandR, cy - bandR - r * 0.06f,
                cx + bandR, cy + bandR - r * 0.06f), 180, 180, false, paint);
        paint.setStyle(Paint.Style.FILL);
        float cupW = r * 0.20f;
        float cupH = r * 0.44f;
        float cupY = cy - r * 0.02f;
        canvas.drawRoundRect(new RectF(cx - bandR - cupW / 2, cupY,
                cx - bandR + cupW / 2, cupY + cupH), cupW / 2, cupW / 2, paint);
        canvas.drawRoundRect(new RectF(cx + bandR - cupW / 2, cupY,
                cx + bandR + cupW / 2, cupY + cupH), cupW / 2, cupW / 2, paint);
    }
}
