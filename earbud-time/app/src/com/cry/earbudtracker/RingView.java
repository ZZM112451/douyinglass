package com.cry.earbudtracker;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;

/** Dotted circular progress ring, like Eario's daily ring. */
public class RingView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float progress = 0f; // 0..1
    private java.util.List<float[]> arcs = new java.util.ArrayList<>(); // [startFrac,endFrac] of day

    public void setArcs(java.util.List<float[]> a) {
        arcs = a == null ? new java.util.ArrayList<float[]>() : a;
        invalidate();
    }

    public RingView(Context c) {
        super(c);
    }

    public void setProgress(float p) {
        progress = Math.max(0f, Math.min(1f, p));
        invalidate();
    }

    private int lerpColor(int a, int b, float t) {
        return Color.rgb(
                (int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float radius = Math.min(cx, cy) - dp(14);
        int dots = 72;
        int lit = Math.round(dots * progress);
        int purple = Color.rgb(168, 130, 255);
        int cyan = Color.rgb(64, 224, 208);
        for (int i = 0; i < dots; i++) {
            double angle = -Math.PI / 2 + (2 * Math.PI * i / dots);
            float x = cx + (float) (radius * Math.cos(angle));
            float y = cy + (float) (radius * Math.sin(angle));
            if (i < lit) {
                int col = lerpColor(purple, cyan, dots <= 1 ? 0 : (float) i / dots);
                paint.setColor(col);
                paint.setShadowLayer(dp(6), 0, 0, col);
                canvas.drawCircle(x, y, dp(3.2f), paint);
                paint.clearShadowLayer();
            } else {
                paint.setColor(Color.argb(46, 255, 255, 255));
                canvas.drawCircle(x, y, dp(2.2f), paint);
            }
        }
        // today's sessions as arcs on an inner 24h timeline
        float arcR = radius - dp(26);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(5));
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(Color.argb(26, 255, 255, 255));
        canvas.drawCircle(cx, cy, arcR, paint);
        for (float[] seg : arcs) {
            float startAng = -90 + seg[0] * 360f;
            float sweep = Math.max(2f, (seg[1] - seg[0]) * 360f);
            float mid = (seg[0] + seg[1]) / 2f;
            int col = mid < 0.21f ? Color.rgb(168, 130, 255)
                    : mid < 0.46f ? Color.rgb(255, 196, 110)
                    : mid < 0.71f ? Color.rgb(64, 200, 220)
                    : Color.rgb(255, 130, 150);
            paint.setColor(col);
            paint.setShadowLayer(dp(5), 0, 0, col);
            canvas.drawArc(cx - arcR, cy - arcR, cx + arcR, cy + arcR,
                    startAng, sweep, false, paint);
            paint.clearShadowLayer();
        }
        paint.setStyle(Paint.Style.FILL);

        // liquid-glass inner disc
        float inner = radius - dp(38);
        android.graphics.LinearGradient disc = new android.graphics.LinearGradient(
                cx, cy - inner, cx, cy + inner,
                new int[]{Color.argb(42, 255, 255, 255),
                        Color.argb(14, 200, 215, 255),
                        Color.argb(22, 150, 170, 255)},
                new float[]{0f, 0.5f, 1f}, android.graphics.Shader.TileMode.CLAMP);
        paint.setShader(disc);
        canvas.drawCircle(cx, cy, inner, paint);
        paint.setShader(null);
        // rim
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.1f));
        paint.setColor(Color.argb(110, 255, 255, 255));
        canvas.drawArc(cx - inner, cy - inner, cx + inner, cy + inner, 150, 180, false, paint);
        paint.setColor(Color.argb(40, 180, 210, 255));
        canvas.drawArc(cx - inner, cy - inner, cx + inner, cy + inner, -30, 180, false, paint);
        paint.setStyle(Paint.Style.FILL);
        // specular highlight blob, top-left
        paint.setColor(Color.argb(38, 255, 255, 255));
        canvas.save();
        canvas.rotate(-24, cx - inner * 0.42f, cy - inner * 0.62f);
        canvas.drawOval(cx - inner * 0.78f, cy - inner * 0.78f,
                cx - inner * 0.06f, cy - inner * 0.46f, paint);
        canvas.restore();
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
    }
}
