package com.cry.earbudtracker;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * iOS "liquid glass" style surface: translucent gradient fill, bright
 * specular top edge, gradient rim light, diagonal sheen and soft shadow.
 */
public class GlassDrawable extends Drawable {
    private final float radius;
    private final float density;
    private final int strength; // 0..100, how milky the glass is
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public GlassDrawable(Context c, float radiusDp) {
        this(c, radiusDp, 50);
    }

    public GlassDrawable(Context c, float radiusDp, int strength) {
        this.density = c.getResources().getDisplayMetrics().density;
        this.radius = radiusDp * density;
        this.strength = strength;
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        float inset = 6 * density;
        RectF r = new RectF(b.left + inset, b.top + inset,
                b.right - inset, b.bottom - inset);
        if (r.width() <= 0 || r.height() <= 0) return;

        // soft drop shadow
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setColor(Color.argb(60, 0, 0, 0));
        paint.setShadowLayer(14 * density, 0, 6 * density, Color.argb(120, 0, 0, 0));
        canvas.drawRoundRect(r, radius, radius, paint);
        paint.clearShadowLayer();

        // translucent body: brighter at top, deeper at bottom
        int topA = 52 + strength / 2;
        int botA = 34 + strength / 3;
        LinearGradient body = new LinearGradient(r.left, r.top, r.left, r.bottom,
                new int[]{
                        Color.argb(topA, 255, 255, 255),
                        Color.argb(botA + 6, 210, 220, 255),
                        Color.argb(botA, 160, 180, 255)},
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP);
        paint.setShader(body);
        canvas.drawRoundRect(r, radius, radius, paint);
        paint.setShader(null);

        // diagonal sheen, clipped to the rounded shape
        canvas.save();
        Path clip = new Path();
        clip.addRoundRect(r, radius, radius, Path.Direction.CW);
        canvas.clipPath(clip);
        LinearGradient sheen = new LinearGradient(r.left, r.top, r.right, r.bottom,
                new int[]{Color.argb(20, 255, 255, 255),
                        Color.argb(0, 255, 255, 255),
                        Color.argb(0, 255, 255, 255),
                        Color.argb(10, 180, 220, 255)},
                new float[]{0f, 0.38f, 0.72f, 1f}, Shader.TileMode.CLAMP);
        paint.setShader(sheen);
        canvas.drawRect(r, paint);
        paint.setShader(null);
        // top specular bloom
        LinearGradient bloom = new LinearGradient(r.left, r.top, r.left, r.top + r.height() * 0.5f,
                Color.argb(30, 255, 255, 255), Color.argb(0, 255, 255, 255),
                Shader.TileMode.CLAMP);
        paint.setShader(bloom);
        canvas.drawRect(r.left, r.top, r.right, r.top + r.height() * 0.5f, paint);
        paint.setShader(null);
        canvas.restore();

        // rim light: bright top-left fading to faint bottom-right
        LinearGradient rim = new LinearGradient(r.left, r.top, r.right, r.bottom,
                new int[]{Color.argb(140, 255, 255, 255),
                        Color.argb(70, 200, 215, 255),
                        Color.argb(36, 140, 200, 255),
                        Color.argb(90, 255, 255, 255)},
                new float[]{0f, 0.35f, 0.75f, 1f}, Shader.TileMode.CLAMP);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.1f * density);
        paint.setShader(rim);
        RectF rimRect = new RectF(r.left + density * 0.6f, r.top + density * 0.6f,
                r.right - density * 0.6f, r.bottom - density * 0.6f);
        canvas.drawRoundRect(rimRect, radius, radius, paint);
        paint.setShader(null);

        // crisp specular line along the very top edge
        paint.setStrokeWidth(1.6f * density);
        paint.setStrokeCap(Paint.Cap.ROUND);
        LinearGradient spec = new LinearGradient(r.left, 0, r.right, 0,
                new int[]{Color.argb(0, 255, 255, 255),
                        Color.argb(150, 255, 255, 255),
                        Color.argb(0, 255, 255, 255)},
                new float[]{0.08f, 0.5f, 0.92f}, Shader.TileMode.CLAMP);
        paint.setShader(spec);
        float y = r.top + 1.2f * density;
        canvas.drawLine(r.left + radius * 0.7f, y, r.right - radius * 0.7f, y, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
    }

    @Override
    public void setAlpha(int alpha) {
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
