package com.pixel.livewallpapers.unified;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.View;
import android.view.ViewOutlineProvider;

public final class ThemePalette {

    public final int bg;
    public final int surface;
    public final int surfaceElevated;
    public final int cardBorder;
    public final int primary;
    public final int onPrimary;
    public final int textPrimary;
    public final int textSecondary;
    public final int chipInactiveBg;

    private ThemePalette(
            int bg,
            int surface,
            int surfaceElevated,
            int cardBorder,
            int primary,
            int onPrimary,
            int textPrimary,
            int textSecondary,
            int chipInactiveBg) {
        this.bg = bg;
        this.surface = surface;
        this.surfaceElevated = surfaceElevated;
        this.cardBorder = cardBorder;
        this.primary = primary;
        this.onPrimary = onPrimary;
        this.textPrimary = textPrimary;
        this.textSecondary = textSecondary;
        this.chipInactiveBg = chipInactiveBg;
    }

    public static ThemePalette resolve(Context ctx) {
        int bg = 0xFF0E1015;
        int surface = 0xFF171A21;
        int surfaceElevated = 0xFF20242E;
        int cardBorder = 0x22FFFFFF;
        int primary = 0xFFA8C7FA;
        int onPrimary = 0xFF062E6F;
        int textPrimary = 0xFFE6E8EE;
        int textSecondary = 0xFF9AA0AC;
        int chipInactiveBg = 0xFF1E222B;

        if (Build.VERSION.SDK_INT >= 31) {
            try {
                bg = blend(ctx.getColor(android.R.color.system_neutral1_900), 0xFF0B0D12, 0.35f);
                surface = ctx.getColor(android.R.color.system_neutral1_800);
                surfaceElevated = blend(ctx.getColor(android.R.color.system_neutral1_700), surface, 0.45f);
                primary = ctx.getColor(android.R.color.system_accent1_200);
                onPrimary = ctx.getColor(android.R.color.system_accent1_900);
                textPrimary = ctx.getColor(android.R.color.system_neutral1_50);
                textSecondary = ctx.getColor(android.R.color.system_neutral2_200);
                chipInactiveBg = surfaceElevated;
            } catch (Exception ignored) {}
        }

        return new ThemePalette(
                bg, surface, surfaceElevated, cardBorder,
                primary, onPrimary, textPrimary, textSecondary, chipInactiveBg);
    }

    private static int blend(int c1, int c2, float ratio) {
        float inv = 1f - ratio;
        int a = Math.round(Color.alpha(c1) * inv + Color.alpha(c2) * ratio);
        int r = Math.round(Color.red(c1) * inv + Color.red(c2) * ratio);
        int g = Math.round(Color.green(c1) * inv + Color.green(c2) * ratio);
        int b = Math.round(Color.blue(c1) * inv + Color.blue(c2) * ratio);
        return Color.argb(a, r, g, b);
    }

    public static GradientDrawable roundedRect(int fillColor, float radiusPx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fillColor);
        gd.setCornerRadius(radiusPx);
        return gd;
    }

    public static GradientDrawable roundedRect(int fillColor, float radiusPx, int strokeWidthPx, int strokeColor) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fillColor);
        gd.setCornerRadius(radiusPx);
        gd.setStroke(strokeWidthPx, strokeColor);
        return gd;
    }

    public static void clipRounded(View view, final float radiusPx) {
        view.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline outline) {
                outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radiusPx);
            }
        });
        view.setClipToOutline(true);
    }

    public static int dp(Context ctx, int dp) {
        return Math.round(dp * ctx.getResources().getDisplayMetrics().density);
    }
}
