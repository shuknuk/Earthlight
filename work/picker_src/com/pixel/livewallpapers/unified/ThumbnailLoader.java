package com.pixel.livewallpapers.unified;

import android.app.WallpaperInfo;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.content.res.XmlResourceParser;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import org.xmlpull.v1.XmlPullParser;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ThumbnailLoader {

    private static final int GRID_MAX_W = 280;
    private static final int GRID_MAX_H = 480;
    private static final int FULL_MAX_W = 720;
    private static final int FULL_MAX_H = 1280;

    private final Context appContext;
    private final PackageManager pm;
    private final LruCache<String, Bitmap> cache;
    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public ThumbnailLoader(Context context) {
        this.appContext = context.getApplicationContext();
        this.pm = this.appContext.getPackageManager();
        int maxKb = (int) (Runtime.getRuntime().maxMemory() / 1024L);
        int cacheKb = Math.min(maxKb / 8, 24 * 1024);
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
        if (cached != null && !cached.isRecycled()) {
            target.setImageBitmap(cached);
            return;
        }
        target.setImageDrawable(null);

        executor.execute(new Runnable() {
            @Override
            public void run() {
                final Bitmap bmp = decodeDownsampled(info, GRID_MAX_W, GRID_MAX_H, Bitmap.Config.RGB_565);
                if (bmp != null) {
                    cache.put(key, bmp);
                }
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (key.equals(target.getTag()) && bmp != null && !bmp.isRecycled()) {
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
        Bitmap cached = cache.get(key);
        if (cached != null && !cached.isRecycled()) {
            target.setImageBitmap(cached);
        }
        executor.execute(new Runnable() {
            @Override
            public void run() {
                final Bitmap bmp = decodeDownsampled(info, FULL_MAX_W, FULL_MAX_H, Bitmap.Config.ARGB_8888);
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (key.equals(target.getTag()) && bmp != null && !bmp.isRecycled()) {
                            target.setImageBitmap(bmp);
                        }
                    }
                });
            }
        });
    }

    private Bitmap decodeDownsampled(WallpaperInfo info, int reqW, int reqH, Bitmap.Config config) {
        try {
            int resId = resolveThumbnailResId(info);
            Resources res = appContext.getResources();
            if (resId != 0) {
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeResource(res, resId, bounds);
                if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                    BitmapFactory.Options opts = new BitmapFactory.Options();
                    opts.inSampleSize = calcSampleSize(bounds.outWidth, bounds.outHeight, reqW, reqH);
                    opts.inPreferredConfig = config;
                    Bitmap decoded = BitmapFactory.decodeResource(res, resId, opts);
                    if (decoded != null) {
                        return decoded;
                    }
                }
            }

            // Fallback for XML/layer-list thumbnails
            Drawable d = info.loadThumbnail(pm);
            if (d == null) d = info.loadIcon(pm);
            if (d == null) return null;
            if (d instanceof BitmapDrawable) {
                Bitmap src = ((BitmapDrawable) d).getBitmap();
                if (src != null && !src.isRecycled()) {
                    float scale = Math.min(
                            (float) reqW / Math.max(1, src.getWidth()),
                            (float) reqH / Math.max(1, src.getHeight()));
                    if (scale < 1f) {
                        return Bitmap.createScaledBitmap(
                                src,
                                Math.max(1, Math.round(src.getWidth() * scale)),
                                Math.max(1, Math.round(src.getHeight() * scale)),
                                true);
                    }
                    return src;
                }
            }
            Bitmap out = Bitmap.createBitmap(reqW, reqH, config);
            Canvas c = new Canvas(out);
            d.setBounds(0, 0, reqW, reqH);
            d.draw(c);
            return out;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private int resolveThumbnailResId(WallpaperInfo info) {
        XmlResourceParser parser = null;
        try {
            parser = info.getServiceInfo().loadXmlMetaData(pm, "android.service.wallpaper");
            if (parser == null) return 0;
            int type;
            while ((type = parser.next()) != XmlPullParser.END_DOCUMENT) {
                if (type == XmlPullParser.START_TAG && "wallpaper".equals(parser.getName())) {
                    return parser.getAttributeResourceValue(
                            "http://schemas.android.com/apk/res/android", "thumbnail", 0);
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (parser != null) {
                try { parser.close(); } catch (Throwable ignored) {}
            }
        }
        return 0;
    }

    private static int calcSampleSize(int width, int height, int reqW, int reqH) {
        int inSampleSize = 1;
        if (height > reqH || width > reqW) {
            int halfH = height / 2;
            int halfW = width / 2;
            while ((halfH / inSampleSize) >= reqH && (halfW / inSampleSize) >= reqW) {
                inSampleSize *= 2;
            }
        }
        return inSampleSize;
    }
}
