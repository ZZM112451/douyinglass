package com.cry.earbudtracker;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;

/** Minimal glowing line chart with gradient fill. */
public class ChartView extends View {
    private float[] values = new float[0];
    private String[] labels = new String[0];
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public ChartView(Context c) {
        super(c);
    }

    public void setData(float[] values, String[] labels) {
        this.values = values == null ? new float[0] : values;
        this.labels = labels == null ? new String[0] : labels;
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
        float padL = dp(6), padR = dp(6), padT = dp(14), padB = dp(22);
        float chartW = w - padL - padR;
        float chartH = h - padT - padB;

        // grid
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(0.7f));
        paint.setColor(Color.argb(28, 255, 255, 255));
        for (int i = 0; i <= 3; i++) {
            float y = padT + chartH * i / 3f;
            canvas.drawLine(padL, y, w - padR, y, paint);
        }

        if (values.length == 0) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(140, 255, 255, 255));
            paint.setTextSize(dp(13));
            paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("戴上耳机后，这里会出现你的聆听趋势", w / 2, h / 2, paint);
            return;
        }

        float max = 0.001f;
        for (float v : values) max = Math.max(max, v);
        max *= 1.15f;

        int n = values.length;
        float[] xs = new float[n];
        float[] ys = new float[n];
        for (int i = 0; i < n; i++) {
            xs[i] = n == 1 ? padL + chartW / 2 : padL + chartW * i / (n - 1);
            ys[i] = padT + chartH * (1 - values[i] / max);
        }

        // smooth path (quadratic midpoints)
        Path line = new Path();
        line.moveTo(xs[0], ys[0]);
        for (int i = 1; i < n; i++) {
            float mx = (xs[i - 1] + xs[i]) / 2;
            float my = (ys[i - 1] + ys[i]) / 2;
            line.quadTo(xs[i - 1], ys[i - 1], mx, my);
        }
        line.lineTo(xs[n - 1], ys[n - 1]);

        // fill under
        Path fill = new Path(line);
        fill.lineTo(xs[n - 1], padT + chartH);
        fill.lineTo(xs[0], padT + chartH);
        fill.close();
        LinearGradient grad = new LinearGradient(0, padT, 0, padT + chartH,
                Color.argb(120, 124, 92, 255), Color.argb(0, 64, 224, 208),
                Shader.TileMode.CLAMP);
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(grad);
        canvas.drawPath(fill, paint);
        paint.setShader(null);

        // line with horizontal purple->cyan gradient
        LinearGradient lineGrad = new LinearGradient(padL, 0, w - padR, 0,
                Color.rgb(168, 130, 255), Color.rgb(64, 224, 208),
                Shader.TileMode.CLAMP);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(2.2f));
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setShader(lineGrad);
        paint.setShadowLayer(dp(8), 0, dp(2), Color.argb(100, 124, 92, 255));
        canvas.drawPath(line, paint);
        paint.clearShadowLayer();
        paint.setShader(null);

        // peak dot
        int peak = 0;
        for (int i = 1; i < n; i++) if (values[i] > values[peak]) peak = i;
        if (values[peak] > 0) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.WHITE);
            canvas.drawCircle(xs[peak], ys[peak], dp(3.4f), paint);
            paint.setColor(Color.rgb(124, 92, 255));
            canvas.drawCircle(xs[peak], ys[peak], dp(2f), paint);
        }

        // labels (sparse)
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.argb(150, 255, 255, 255));
        paint.setTextSize(dp(10.5f));
        int step = Math.max(1, (int) Math.ceil(n / 6.0));
        for (int i = 0; i < n; i += step) {
            if (i >= labels.length || labels[i] == null) continue;
            paint.setTextAlign(i == 0 ? Paint.Align.LEFT
                    : (i >= n - step ? Paint.Align.RIGHT : Paint.Align.CENTER));
            canvas.drawText(labels[i], xs[i], h - dp(6), paint);
        }
    }
}
