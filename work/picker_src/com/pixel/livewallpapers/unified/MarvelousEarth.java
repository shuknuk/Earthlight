package com.pixel.livewallpapers.unified;

import android.content.SharedPreferences;
import android.os.*;
import android.service.wallpaper.WallpaperService;
import android.view.*;
import java.io.IOException;

public final class MarvelousEarth extends WallpaperService {
    @Override public Engine onCreateEngine() { return new EarthEngine(); }

    private final class EarthEngine extends Engine implements SharedPreferences.OnSharedPreferenceChangeListener {
        private final HandlerThread thread = new HandlerThread("Earth renderer");
        private final SharedPreferences prefs = EarthControls.prefs(MarvelousEarth.this);
        private final Handler worker;
        private final Runnable render = this::draw;
        private volatile boolean visible, ready, dragging;
        private volatile int width, height;
        private volatile float offset;
        private float start;
        private volatile long released;
        private Globe globe;
        private long nextRefresh;

        EarthEngine() {
            thread.start();
            worker = new Handler(thread.getLooper());
            prefs.registerOnSharedPreferenceChangeListener(this);
        }

        @Override public void onCreate(SurfaceHolder holder) {
            super.onCreate(holder);
            setTouchEventsEnabled(true);
        }

        private void redraw() {
            worker.removeCallbacks(render);
            if (visible && ready) worker.post(render);
        }

        private float displacement(long time) {
            if (dragging) return offset;
            float t = Math.max(0,Math.min(1,(time-released-750)/1700f));
            return offset*(1-t*t*(3-2*t));
        }

        @Override public void onTouchEvent(MotionEvent event) {
            long time = SystemClock.uptimeMillis();
            float x = event.getX()*135/Math.max(1,width);
            switch(event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    offset = displacement(time);
                    start = x+offset;
                    dragging = true;
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (dragging) offset = start-x;
                    break;
                case MotionEvent.ACTION_CANCEL:
                case MotionEvent.ACTION_UP:
                    released = time;
                    dragging = false;
                    break;
            }
            redraw();
        }

        @Override public void onVisibilityChanged(boolean value) {
            visible = value;
            if (!visible) { dragging=false; offset=0; }
            redraw();
        }

        @Override public void onSurfaceChanged(SurfaceHolder holder,int format,int w,int h) {
            width=w;
            height=h;
            ready=true;
            redraw();
        }

        private void release() {
            if (globe!=null) globe.close();
            globe=null;
        }

        @Override public void onSurfaceDestroyed(SurfaceHolder holder) {
            ready=false;
            worker.removeCallbacks(render);
            worker.post(this::release);
            super.onSurfaceDestroyed(holder);
        }

        @Override public void onSharedPreferenceChanged(SharedPreferences p,String key) { redraw(); }

        @Override public void onDestroy() {
            visible=false;
            prefs.unregisterOnSharedPreferenceChangeListener(this);
            worker.removeCallbacks(render);
            worker.post(this::release);
            thread.quitSafely();
            super.onDestroy();
        }

        private void draw() {
            if (!ready || !visible) return;
            int city = prefs.getInt("city",0);
            int period = EarthControls.minutes[prefs.getInt("motion",0)];
            long now = System.currentTimeMillis();
            if (now>=nextRefresh) {
                nextRefresh=now+900000;
                EarthControls.network.execute(() -> EarthControls.refresh(getApplicationContext(),city));
            }
            long delay=5000;
            try {
                if (globe==null) {
                    globe=new Globe(getApplicationContext());
                    globe.open(getSurfaceHolder().getSurface());
                }
                float shift=displacement(SystemClock.uptimeMillis());
                double lon=EarthControls.longitude(prefs,city)+shift;
                if (period>0) lon+=360.0*(now%(period*60000L))/(period*60000L);
                boolean storms=globe.draw(width,height,EarthControls.latitude(prefs,city),lon,now);
                delay=dragging || shift!=0 ? 16 : storms ? 125 : period>0 ? 250 : 60000;
            } catch (IOException | IllegalStateException | IllegalArgumentException error) {
                release();
                android.util.Log.w("Earth","Renderer reset",error);
            }
            if (ready && visible && !worker.hasCallbacks(render)) worker.postDelayed(render,delay);
        }
    }
}
