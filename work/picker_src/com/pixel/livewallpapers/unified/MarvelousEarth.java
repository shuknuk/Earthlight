package com.pixel.livewallpapers.unified;

import android.content.*;
import android.app.KeyguardManager;
import android.hardware.display.DisplayManager;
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

        private final KeyguardManager keyguard=getSystemService(KeyguardManager.class);
        private final PowerManager power=getSystemService(PowerManager.class);
        private volatile boolean asleep, locked;
        private final DisplayManager displays=getSystemService(DisplayManager.class);
        private final DisplayManager.DisplayListener listener=new DisplayManager.DisplayListener() {
            @Override public void onDisplayAdded(int id) {}
            @Override public void onDisplayRemoved(int id) {}
            @Override public void onDisplayChanged(int id) {
                if (id==Display.DEFAULT_DISPLAY && sleeping()!=asleep) updateScreen();
            }
        };

        private boolean sleeping() {
            Display display=displays.getDisplay(Display.DEFAULT_DISPLAY);
            int state=display==null ? Display.STATE_UNKNOWN : display.getState();
            return !power.isInteractive() || state==Display.STATE_DOZE ||
                    state==Display.STATE_DOZE_SUSPEND || state==Display.STATE_OFF;
        }
        private volatile float launcherZoom;
        // Only the render thread advances the camera.
        private float zoom, shade=1;
        private long lastFrame;

        private final BroadcastReceiver screen=new BroadcastReceiver() {
            @Override public void onReceive(Context context,Intent intent) {
                updateScreen();
            }
        };

        private void updateScreen() {
            asleep=sleeping();
            locked=!isPreview() && keyguard.isKeyguardLocked();
            redraw();
        }

        EarthEngine() {
            thread.start();
            worker = new Handler(thread.getLooper());
            prefs.registerOnSharedPreferenceChangeListener(this);
        }

        @Override public void onCreate(SurfaceHolder holder) {
            super.onCreate(holder);
            setTouchEventsEnabled(true);
            IntentFilter events=new IntentFilter(Intent.ACTION_SCREEN_OFF);
            events.addAction(Intent.ACTION_SCREEN_ON);
            events.addAction(Intent.ACTION_USER_PRESENT);
            displays.registerDisplayListener(listener,null);
            registerReceiver(screen,events);
            updateScreen();
        }

        @Override public void onZoomChanged(float amount) {
            launcherZoom=Math.max(0,Math.min(1,amount));
            redraw();
        }

        private void redraw() {
            worker.removeCallbacks(render);
            if (asleep) {
                worker.post(() -> { zoom=0; shade=1; lastFrame=0; });
            }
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
            updateScreen();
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
            displays.unregisterDisplayListener(listener);
            unregisterReceiver(screen);
            prefs.unregisterOnSharedPreferenceChangeListener(this);
            worker.removeCallbacks(render);
            worker.post(this::release);
            thread.quitSafely();
            super.onDestroy();
        }

        private float approach(float value,float target,float dt,float tau) {
            float delta=(value-target)*(float)Math.exp(-dt/tau);
            return Math.abs(delta)<.004f ? target : target+delta;
        }

        private void draw() {
            if (!ready || !visible) return;
            int city = prefs.getInt("city",0);
            int period = EarthControls.minutes[prefs.getInt("motion",0)];
            long now = System.currentTimeMillis();
            boolean sleeping=asleep;
            boolean outline=sleeping || (locked && prefs.getBoolean("outline",false));
            if (!outline && now>=nextRefresh) {
                nextRefresh=now+900000;
                EarthControls.network.execute(() -> EarthControls.refresh(getApplicationContext(),city));
            }
            long delay=5000;
            try {
                if (globe==null) {
                    globe=new Globe(getApplicationContext());
                    globe.open(getSurfaceHolder().getSurface());
                }
                long tick=SystemClock.uptimeMillis();
                float dt=lastFrame==0 ? 0 : Math.min(64,tick-lastFrame);
                lastFrame=tick;
                float target=outline ? 0 : locked ? .28f : .95f-.32f*launcherZoom;
                float darkness=outline ? 1 : 0;
                zoom=approach(zoom,target,dt,560);
                shade=approach(shade,darkness,dt,245);
                float shift=displacement(tick);
                double lon=EarthControls.longitude(prefs,city)+shift;
                if (period>0) lon+=360.0*(now%(period*60000L))/(period*60000L);
                boolean storms=globe.draw(width,height,EarthControls.latitude(prefs,city),lon,now,zoom,shade);
                if (sleeping) return;
                boolean moving=zoom!=target || shade!=darkness;
                delay=moving || dragging || shift!=0 ? 16 : outline ? 60000 : storms ? 125 : period>0 ? 250 : 60000;
            } catch (IOException | IllegalStateException | IllegalArgumentException error) {
                release();
                android.util.Log.w("Earth","Renderer reset",error);
            }
            if (ready && visible && !worker.hasCallbacks(render)) worker.postDelayed(render,delay);
        }
    }
}
