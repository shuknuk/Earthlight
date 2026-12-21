package com.pixel.livewallpapers.unified;

import android.content.SharedPreferences;
import android.graphics.*;
import android.os.*;
import android.service.wallpaper.WallpaperService;
import android.view.SurfaceHolder;
import java.io.*;

public final class MarvelousEarth extends WallpaperService {
    @Override public Engine onCreateEngine() { return new EarthEngine(); }

    private final class EarthEngine extends Engine implements SharedPreferences.OnSharedPreferenceChangeListener {
        private final HandlerThread thread = new HandlerThread("Earth renderer");
        private final SharedPreferences prefs = EarthControls.prefs(MarvelousEarth.this);
        private final Handler worker;
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private volatile boolean visible, ready;
        private int[] land, clouds, pixels;
        private Bitmap frame;
        private long cloudVersion = -1, nextRefresh;
        private final Runnable render = this::draw;

        EarthEngine() {
            thread.start();
            worker = new Handler(thread.getLooper());
            prefs.registerOnSharedPreferenceChangeListener(this);
        }

        private void redraw() {
            worker.removeCallbacks(render);
            if (visible && ready) worker.post(render);
        }

        @Override public void onVisibilityChanged(boolean value) { visible = value; redraw(); }
        @Override public void onSurfaceChanged(SurfaceHolder holder, int format, int w, int h) {
            ready = true;
            redraw();
        }
        @Override public void onSurfaceDestroyed(SurfaceHolder holder) {
            ready = false;
            redraw();
            super.onSurfaceDestroyed(holder);
        }
        @Override public void onSharedPreferenceChanged(SharedPreferences p, String key) { redraw(); }
        @Override public void onDestroy() {
            visible = false;
            prefs.unregisterOnSharedPreferenceChangeListener(this);
            thread.quitSafely();
            super.onDestroy();
        }

        private int[] texture(String name) throws IOException {
            Bitmap image = name.equals("clouds.jpg") ?
                    BitmapFactory.decodeFile(new File(getFilesDir(), name).getPath()) : null;
            if (image == null) {
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inSampleSize = name.equals("day.jpg") ? 2 : 1;
                try (InputStream stream = getAssets().open("marvelous/"+name)) {
                    image = BitmapFactory.decodeStream(stream, null, options);
                }
            }
            if (image == null) throw new IOException("Missing "+name);
            Bitmap scaled = Bitmap.createScaledBitmap(image, Globe.WIDTH, Globe.HEIGHT, true);
            int[] colors = new int[Globe.WIDTH * Globe.HEIGHT];
            scaled.getPixels(colors, 0, Globe.WIDTH, 0, 0, Globe.WIDTH, Globe.HEIGHT);
            scaled.recycle();
            if (image != scaled) image.recycle();
            return colors;
        }

        private void draw() {
            if (!ready || !visible) return;
            int city = prefs.getInt("city", 0);
            int period = EarthControls.minutes[prefs.getInt("motion", 0)];
            long now = System.currentTimeMillis();
            if (now >= nextRefresh) {
                nextRefresh = now + 900000;
                EarthControls.network.execute(() -> EarthControls.refresh(getApplicationContext(), city));
            }
            try {
                if (land == null) land = texture("day.jpg");
                long version = prefs.getLong("clouds", 0);
                if (version != cloudVersion) {
                    clouds = texture("clouds.jpg");
                    cloudVersion = version;
                }
                int size = period == 0 ? 1080 : 640;
                if (frame == null || frame.getWidth() != size) {
                    frame = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
                    pixels = new int[size * size];
                }
                double longitude = EarthControls.lon[city];
                if (period > 0) longitude += 360.0 * (now % (period * 60000L)) / (period * 60000L);
                Globe.draw(pixels, size, land, clouds, EarthControls.lat[city], longitude, now);
                frame.setPixels(pixels, 0, size, 0, 0, size, size);
                if (!ready || !visible) return;
                SurfaceHolder holder = getSurfaceHolder();
                Canvas canvas = holder.lockCanvas();
                if (canvas != null) {
                    try {
                        canvas.drawColor(Color.BLACK);
                        int side = Math.min(canvas.getWidth(), canvas.getHeight());
                        int x = (canvas.getWidth()-side)/2, y = (canvas.getHeight()-side)/2;
                        canvas.drawBitmap(frame, null, new Rect(x,y,x+side,y+side), paint);
                    } finally { holder.unlockCanvasAndPost(canvas); }
                }
            } catch (IOException | IllegalArgumentException | IllegalStateException e) {
                android.util.Log.w("Earth", "Frame unavailable", e);
            }
            if (visible && ready && !worker.hasCallbacks(render))
                worker.postDelayed(render, period == 0 ? 60000 : 500);
        }
    }
}
