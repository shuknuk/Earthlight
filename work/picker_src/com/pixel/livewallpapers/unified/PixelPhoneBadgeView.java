package com.pixel.livewallpapers.unified;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Draws an iconic vector back-silhouette of each Pixel phone generation (Pixel 1 through 6). */
public class PixelPhoneBadgeView extends View {

    private final PixelCatalog.Generation generation;
    private final Paint bodyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint visorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lensPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final RectF subRect = new RectF();

    public PixelPhoneBadgeView(Context context, PixelCatalog.Generation generation) {
        super(context);
        this.generation = generation;

        bodyPaint.setStyle(Paint.Style.FILL);
        bodyPaint.setColor(0xFF282D38);

        visorPaint.setStyle(Paint.Style.FILL);
        visorPaint.setColor(generation.accentColor);

        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setColor(0x66FFFFFF);

        lensPaint.setStyle(Paint.Style.FILL);
        lensPaint.setColor(0xFF0E1015);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        float pad = w * 0.14f;
        float bodyW = w - pad * 2f;
        float bodyH = h - pad * 1.2f;
        float left = (w - bodyW) * 0.5f;
        float top = (h - bodyH) * 0.5f;
        float corner = bodyW * 0.22f;

        rect.set(left, top, left + bodyW, top + bodyH);
        strokePaint.setStrokeWidth(Math.max(1.5f, w * 0.045f));

        // Base body
        canvas.drawRoundRect(rect, corner, corner, bodyPaint);

        switch (generation) {
            case PIXEL_1:
            case PIXEL_2:
            case PIXEL_3:
                // Classic Pixel two-tone upper glass window
                subRect.set(left, top, left + bodyW, top + bodyH * 0.34f);
                visorPaint.setAlpha(generation == PixelCatalog.Generation.PIXEL_1 ? 225 : 200);
                canvas.drawRoundRect(subRect, corner, corner, visorPaint);
                // Square off bottom of glass visor
                canvas.drawRect(left, top + bodyH * 0.20f, left + bodyW, top + bodyH * 0.34f, visorPaint);
                // Single rear camera + fingerprint circle
                canvas.drawCircle(left + bodyW * 0.26f, top + bodyH * 0.16f, bodyW * 0.09f, lensPaint);
                canvas.drawCircle(left + bodyW * 0.50f, top + bodyH * 0.48f, bodyW * 0.11f, strokePaint);
                break;

            case PIXEL_4:
                // Iconic rounded-square camera module
                subRect.set(left + bodyW * 0.14f, top + bodyH * 0.08f,
                        left + bodyW * 0.58f, top + bodyH * 0.36f);
                canvas.drawRoundRect(subRect, bodyW * 0.10f, bodyW * 0.10f, lensPaint);
                canvas.drawCircle(left + bodyW * 0.27f, top + bodyH * 0.17f, bodyW * 0.065f, visorPaint);
                canvas.drawCircle(left + bodyW * 0.44f, top + bodyH * 0.27f, bodyW * 0.065f, visorPaint);
                break;

            case PIXEL_5:
                // Rounded-square camera + centered fingerprint ring
                subRect.set(left + bodyW * 0.14f, top + bodyH * 0.08f,
                        left + bodyW * 0.54f, top + bodyH * 0.34f);
                canvas.drawRoundRect(subRect, bodyW * 0.10f, bodyW * 0.10f, lensPaint);
                canvas.drawCircle(left + bodyW * 0.26f, top + bodyH * 0.16f, bodyW * 0.06f, visorPaint);
                canvas.drawCircle(left + bodyW * 0.41f, top + bodyH * 0.25f, bodyW * 0.06f, visorPaint);
                canvas.drawCircle(left + bodyW * 0.50f, top + bodyH * 0.48f, bodyW * 0.11f, visorPaint);
                break;

            case PIXEL_6:
                // Signature Pixel 6 full-width Camera Bar
                visorPaint.setAlpha(190);
                canvas.drawRoundRect(rect, corner, corner, visorPaint);
                subRect.set(left - w * 0.02f, top + bodyH * 0.18f,
                        left + bodyW + w * 0.02f, top + bodyH * 0.33f);
                canvas.drawRoundRect(subRect, bodyW * 0.06f, bodyW * 0.06f, lensPaint);
                // Dual camera lenses inside bar
                Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
                dot.setColor(Color.WHITE);
                dot.setAlpha(180);
                canvas.drawCircle(left + bodyW * 0.30f, top + bodyH * 0.255f, bodyW * 0.055f, dot);
                canvas.drawCircle(left + bodyW * 0.50f, top + bodyH * 0.255f, bodyW * 0.055f, dot);
                break;
        }

        // Crisp outer phone frame stroke
        canvas.drawRoundRect(rect, corner, corner, strokePaint);
    }
}
