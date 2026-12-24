package com.pixel.livewallpapers.unified;

import android.content.*;
import android.app.KeyguardManager;
import android.hardware.display.DisplayManager;
import android.os.*;
import android.service.wallpaper.WallpaperService;
import android.view.*;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;

public final class MarvelousEarth extends WallpaperService {
    @Override public Engine onCreateEngine() { return new EarthEngine(); }

    private final class EarthEngine extends Engine implements SharedPreferences.OnSharedPreferenceChangeListener {
        private final HandlerThread thread = new HandlerThread("Earth renderer");
        private final SharedPreferences prefs = EarthControls.prefs(MarvelousEarth.this);
        private final Handler worker;
        private final Runnable render = this::draw;
        // Vsync only during transitions. Coalesce broadcasts with an outstanding
        // frame and leave the low-frequency idle and doze paths on the Handler.
        private final Choreographer.FrameCallback frame=this::onFrame;
        private void onFrame(long time) {
            if (!worker.hasCallbacks(render)) render.run();
        }
        private volatile boolean visible, ready;
        private volatile int width, height;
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
        // Only the render thread advances transitions. Retarget from the current
        // frame when the user wakes the phone halfway through the fade.
        private final Transition camera=new Transition(.28f);
        private final Transition darkness=new Transition(1);
        private final Transition colorFill=new Transition(0);

        private final class Transition {
            private float from, target;
            private long start, duration;

            Transition(float initial) { from=target=initial; }

            float sample(long now,float destination,long millis) {
                float t=duration==0 ? 1 : Math.min(1,(now-start)/(float)duration);
                float value=t>=1 ? target : from+(target-from)*t*t*(3-2*t);
                if (destination!=target) {
                    from=value;
                    target=destination;
                    start=now;
                    duration=millis;
                }
                return value;
            }
        }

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
            setTouchEventsEnabled(false);
            setOffsetNotificationsEnabled(false);
            IntentFilter events=new IntentFilter(Intent.ACTION_SCREEN_OFF);
            events.addAction(Intent.ACTION_SCREEN_ON);
            events.addAction(Intent.ACTION_USER_PRESENT);
            displays.registerDisplayListener(listener,null);
            registerReceiver(screen,events);
            updateScreen();
        }

        private void redraw() {
            worker.removeCallbacks(render);
            if (visible && ready) worker.post(render);
        }

        @Override public void onVisibilityChanged(boolean value) {
            visible = value;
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

        // Camera framing uses device wall time. Solar lighting still uses UTC.
        private float localHour(long now) {
            return Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())
                    .toLocalTime().toNanoOfDay()/3_600_000_000_000f;
        }

        private boolean changingView(float hour) {
            // Keep in sync with the four smoothstep windows in globe.frag.
            return Math.abs(hour - 5f) <= .5f || Math.abs(hour - 10f) <= .5f
                    || Math.abs(hour - 16.5f) <= .5f || Math.abs(hour - 20f) <= .5f;
        }

        private void draw() {
            if (!ready || !visible) return;
            int city = prefs.getInt("city",0);
            int period = EarthControls.minutes[prefs.getInt("motion",0)];
            long now = System.currentTimeMillis();
            boolean sleeping=asleep;
            boolean outline=sleeping || (locked && EarthControls.lockStyle(prefs)==1);
            if (!outline && now>=nextRefresh) {
                nextRefresh=now+600000;
                EarthControls.network.execute(() -> EarthControls.refresh(getApplicationContext(),city));
            }
            long delay=5000;
            try {
                if (globe==null) {
                    globe=new Globe(getApplicationContext());
                    globe.open(getSurfaceHolder().getSurface());
                }
                long tick=SystemClock.elapsedRealtime();
                float target=locked || sleeping ? .28f : .95f;
                float zoom=camera.sample(tick,target,outline ? 650 : locked ? 1100 : EarthControls.zoomDuration(prefs));
                float shade=darkness.sample(tick,outline ? 1 : 0,outline ? 650 : 1250);
                float fillTarget=locked || sleeping ? 0 : 1;
                float fill=colorFill.sample(tick,fillTarget,outline ? 650 : locked ? 900 : EarthControls.FILL_MS);
                double lon=EarthControls.longitude(prefs,city);
                if (period>0) lon+=360.0*(now%(period*60000L))/(period*60000L);
                float hour=localHour(now);
                int style = EarthControls.aodStyle(prefs);
                boolean activeSky=globe.draw(width,height,EarthControls.latitude(prefs,city),lon,now,zoom,shade,fill,hour,style);
                if (sleeping && shade==1) return;
                boolean moving=fill!=fillTarget || zoom!=target || shade!=(outline ? 1 : 0);
                if (moving) {
                    Choreographer clock=Choreographer.getInstance();
                    clock.removeFrameCallback(frame);
                    clock.postFrameCallback(frame);
                    return;
                }
                delay=outline ? 60000 : activeSky ? 150 : period>0 ? 250 : changingView(hour) ? 1000 : 2000;
            } catch (IOException | IllegalStateException | IllegalArgumentException error) {
                release();
                android.util.Log.w("Earth","Renderer reset",error);
            }
            if (ready && visible && !worker.hasCallbacks(render)) worker.postDelayed(render,delay);
        }
    }
}
