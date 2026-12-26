package com.cry.earbudtracker;

import android.content.Context;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

/**
 * The backdrop everything sits on: deep base, layered soft colour fields,
 * two blurred aurora ribbons, fine grain and a vignette. Frosted glass
 * cards pick up these colours, so the palette stays harmonious.
 */
public class AuroraView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int palette = 0; // 0紫夜 1青冥 2落日 3墨绿 4圣诞夜 5雪夜 6跨年夜

    public AuroraView(Context c) {
        super(c);
        setLayerType(View.LAYER_TYPE_SOFTWARE, null); // for blur mask
    }

    public void setPalette(int p) {
        palette = p;
        invalidate();
    }

    /** [baseTop, baseBottom, glowA, glowB, glowC, ribbonA, ribbonB] */
    private int[] colors() {
        switch (palette) {
            case 1: // 青冥
                return new int[]{Color.rgb(6, 18, 30), Color.rgb(4, 10, 18),
                        Color.argb(150, 18, 110, 160), Color.argb(130, 12, 170, 150),
                        Color.argb(80, 30, 80, 180),
                        Color.argb(90, 70, 210, 200), Color.argb(70, 60, 140, 230)};
            case 2: // 落日
                return new int[]{Color.rgb(24, 10, 26), Color.rgb(12, 6, 16),
                        Color.argb(155, 190, 80, 90), Color.argb(135, 235, 130, 60),
                        Color.argb(85, 130, 60, 170),
                        Color.argb(95, 255, 170, 100), Color.argb(75, 220, 90, 150)};
            case 3: // 墨绿
                return new int[]{Color.rgb(6, 20, 16), Color.rgb(4, 12, 10),
                        Color.argb(145, 24, 140, 95), Color.argb(125, 18, 170, 145),
                        Color.argb(75, 30, 100, 90),
                        Color.argb(90, 120, 235, 180), Color.argb(70, 70, 200, 160)};
            case 4: // 圣诞夜：深松绿底，雾金与克制的暗红，不做亮红亮绿
                return new int[]{Color.rgb(7, 22, 18), Color.rgb(5, 10, 12),
                        Color.argb(150, 22, 105, 72), Color.argb(120, 190, 138, 62),
                        Color.argb(82, 128, 42, 52),
                        Color.argb(92, 238, 196, 118), Color.argb(66, 96, 190, 150)};
            case 5: // 雪夜：冷灰蓝与银白，低饱和
                return new int[]{Color.rgb(13, 20, 34), Color.rgb(6, 9, 18),
                        Color.argb(145, 72, 112, 168), Color.argb(118, 132, 172, 205),
                        Color.argb(78, 88, 104, 168),
                        Color.argb(88, 205, 226, 248), Color.argb(64, 126, 168, 224)};
            case 6: // 跨年夜：深靛蓝底，香槟金与克制的雾玫瑰，像零点前的夜空
                return new int[]{Color.rgb(10, 12, 32), Color.rgb(5, 6, 16),
                        Color.argb(150, 58, 64, 160), Color.argb(122, 198, 158, 92),
                        Color.argb(80, 150, 84, 110),
                        Color.argb(94, 240, 210, 150), Color.argb(66, 130, 150, 235)};
            default: // 紫夜
                return new int[]{Color.rgb(14, 12, 34), Color.rgb(5, 6, 14),
                        Color.argb(160, 96, 64, 200), Color.argb(135, 20, 120, 140),
                        Color.argb(90, 60, 50, 170),
                        Color.argb(95, 170, 140, 255), Color.argb(75, 80, 220, 210)};
        }
    }

    private void glow(Canvas canvas, float cx, float cy, float r, int color) {
        int a = Color.alpha(color);
        int mid = Color.argb(a / 2, Color.red(color), Color.green(color), Color.blue(color));
        RadialGradient g = new RadialGradient(cx, cy, r,
                new int[]{color, mid, Color.TRANSPARENT},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
        paint.setShader(g);
        paint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(cx, cy, r, paint);
        paint.setShader(null);
    }

    private void ribbon(Canvas canvas, int w, int h, float yBase, float amp,
                        int colorA, int colorB, float width) {
        Path path = new Path();
        path.moveTo(-w * 0.2f, yBase + amp);
        path.cubicTo(w * 0.25f, yBase - amp, w * 0.55f, yBase + amp * 1.2f,
                w * 1.2f, yBase - amp * 0.6f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(width);
        paint.setShader(new LinearGradient(0, 0, w, 0,
                new int[]{Color.TRANSPARENT, colorA, colorB, Color.TRANSPARENT},
                new float[]{0f, 0.35f, 0.7f, 1f}, Shader.TileMode.CLAMP));
        paint.setMaskFilter(new BlurMaskFilter(width * 0.55f, BlurMaskFilter.Blur.NORMAL));
        canvas.drawPath(path, paint);
        paint.setMaskFilter(null);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        int[] c = colors();

        // deep base
        paint.setShader(new LinearGradient(0, 0, w * 0.3f, h,
                c[0], c[1], Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(null);

        // layered colour fields
        glow(canvas, w * 0.05f, h * 0.00f, w * 1.05f, c[2]);
        glow(canvas, w * 1.05f, h * 0.22f, w * 0.95f, c[3]);
        glow(canvas, w * 0.45f, h * 0.55f, w * 0.90f, c[4]);
        glow(canvas, w * 0.10f, h * 1.02f, w * 0.95f, c[2]);
        glow(canvas, w * 0.95f, h * 0.88f, w * 0.70f, c[3]);

        // aurora ribbons
        ribbon(canvas, w, h, h * 0.20f, h * 0.07f, c[5], c[6], w * 0.16f);
        ribbon(canvas, w, h, h * 0.68f, h * 0.06f, c[6], c[5], w * 0.13f);

        // fine grain / star dust, very faint
        long seed = 42;
        for (int i = 0; i < 140; i++) {
            seed = seed * 6364136223846793005L + 1442695040888963407L;
            float x = ((seed >>> 16) % 1000) / 1000f * w;
            seed = seed * 6364136223846793005L + 1442695040888963407L;
            float y = ((seed >>> 16) % 1000) / 1000f * h;
            int a = 10 + (int) ((seed >>> 8) % 34);
            paint.setColor(Color.argb(a, 255, 255, 255));
            canvas.drawCircle(x, y, 1.3f, paint);
        }

        // vignette to settle the edges
        RadialGradient vig = new RadialGradient(w / 2f, h / 2f,
                Math.max(w, h) * 0.78f,
                new int[]{Color.TRANSPARENT, Color.argb(120, 0, 0, 0)},
                new float[]{0.62f, 1f}, Shader.TileMode.CLAMP);
        paint.setShader(vig);
        canvas.drawRect(0, 0, w, h, paint);
        paint.setShader(null);
    }
}
