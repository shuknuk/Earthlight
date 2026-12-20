package com.pixel.livewallpapers.unified;

import android.app.WallpaperInfo;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ThumbnailLoader {

    private static final int TARGET_W = 360;
    private static final int TARGET_H = 600;

    private final PackageManager pm;
    private final LruCache<String, Bitmap> cache;
    private final ExecutorService executor = Executors.newFixedThreadPool(3);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public ThumbnailLoader(Context context) {
        this.pm = context.getPackageManager();
        int maxKb = (int) (Runtime.getRuntime().maxMemory() / 1024L);
        int cacheKb = Math.min(maxKb / 5, 40 * 1024);
        this.cache = new LruCache<String, Bitmap>(cacheKb) {
            @Override
            protected int sizeOf(String key, Bitmap value) {
                return value.getByteCount() / 1024;
            }
        };
    }

    public void loadThumbnail(final WallpaperInfo info, final ImageView target) {
        final String key = info.getServiceName();
        target.setTag(key);
        Bitmap cached = cache.get(key);
        if (cached != null) {
            target.setImageBitmap(cached);
            return;
        }
        target.setImageDrawable(null);

        executor.execute(new Runnable() {
            @Override
            public void run() {
                final Bitmap bmp = decodeSampled(info);
                if (bmp != null) {
                    cache.put(key, bmp);
                }
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (key.equals(target.getTag()) && bmp != null) {
                            target.setImageBitmap(bmp);
                        }
                    }
                });
            }
        });
    }

    public void loadFullDrawable(final WallpaperInfo info, final ImageView target) {
        final String key = info.getServiceName();
        target.setTag(key);
        executor.execute(new Runnable() {
            @Override
            public void run() {
                Drawable d = null;
                try {
                    d = info.loadThumbnail(pm);
                    if (d == null) d = info.loadIcon(pm);
                } catch (Exception ignored) {}
                final Drawable result = d;
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (key.equals(target.getTag()) && result != null) {
                            target.setImageDrawable(result);
                        }
                    }
                });
            }
        });
    }

    private Bitmap decodeSampled(WallpaperInfo info) {
        try {
            Drawable d = info.loadThumbnail(pm);
            if (d == null) d = info.loadIcon(pm);
            if (d == null) return null;

            if (d instanceof BitmapDrawable) {
                Bitmap src = ((BitmapDrawable) d).getBitmap();
                if (src != null && !src.isRecycled()) {
                    float scale = Math.min(
                            (float) TARGET_W / Math.max(1, src.getWidth()),
                            (float) TARGET_H / Math.max(1, src.getHeight()));
                    if (scale < 1f) {
                        int nw = Math.max(1, Math.round(src.getWidth() * scale));
                        int nh = Math.max(1, Math.round(src.getHeight() * scale));
                        return Bitmap.createScaledBitmap(src, nw, nh, true);
                    }
                    return src;
                }
            }

            Bitmap out = Bitmap.createBitmap(TARGET_W, TARGET_H, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(out);
            d.setBounds(0, 0, TARGET_W, TARGET_H);
            d.draw(c);
            return out;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
