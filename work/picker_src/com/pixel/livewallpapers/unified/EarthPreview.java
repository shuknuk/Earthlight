package com.pixel.livewallpapers.unified;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.SurfaceTexture;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.Choreographer;
import android.view.Surface;
import android.view.TextureView;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;

/** Own EGL on a worker thread. The wallpaper and editor share the same renderer. */
final class EarthPreview extends TextureView implements TextureView.SurfaceTextureListener {
    private final SharedPreferences prefs;
    private volatile Renderer renderer;
    private volatile boolean visible;
    private volatile int mode,width,height;
    private volatile boolean fit;
    private final float aspect;

    EarthPreview(Context context) {
        super(context);
        prefs=EarthControls.prefs(context);
        android.util.DisplayMetrics dm=getResources().getDisplayMetrics();
        aspect=(float)dm.widthPixels/dm.heightPixels;
        setSurfaceTextureListener(this);
        setContentDescription("Live Earth preview");
    }

    private volatile long started;
    private Runnable finish;
    void show(int tab) {
        if (finish!=null) removeCallbacks(finish);
        started=0;
        mode=tab;
        refresh();
    }

    void playUnlock(Runnable end) {
        started=android.os.SystemClock.elapsedRealtime();
        finish=end;
        postDelayed(finish,550+EarthControls.zoomDuration(prefs));
        refresh();
    }

    private float ease(float value) {
        float t=Math.max(0,Math.min(1,value));
        return t*t*(3-2*t);
    }
    void fit(boolean value) { fit=value; refresh(); }
    void refresh() {
        Renderer current=renderer;
        if (current==null) return;
        current.queue.removeCallbacks(current);
        if (visible) current.queue.post(current);
    }
    @Override public void onVisibilityAggregated(boolean shown) {
        super.onVisibilityAggregated(shown);
        visible=shown;
        refresh();
    }

    @Override protected void onDetachedFromWindow() {
        if (finish!=null) removeCallbacks(finish);
        visible=false;
        refresh();
        super.onDetachedFromWindow();
        // TextureView can dispatch destruction AFTER this method returns.
        // Keep the render queue alive until its texture is actually released.
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture texture,int w,int h) {
        width=w; height=h;
        renderer=new Renderer(texture);
        visible=isShown() && getWindowVisibility()==VISIBLE;
        refresh();
    }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture texture,int w,int h) {
        width=w; height=h; refresh();
    }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture texture) {}
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
        Renderer old=renderer;
        if (old==null || old.texture!=texture) return true;
        visible=false;
        renderer=null;
        old.release();
        return false;
    }

    // Each texture owns its EGL state, including during a rapid detach/reattach.
    private final class Renderer implements Runnable, Choreographer.FrameCallback {
        final HandlerThread thread=new HandlerThread("Earth studio");
        final Handler queue;
        final SurfaceTexture texture;
        final Surface surface;
        Globe globe;

        Renderer(SurfaceTexture texture) {
            this.texture=texture;
            surface=new Surface(texture);
            thread.start();
            queue=new Handler(thread.getLooper());
        }

        void release() {
            queue.removeCallbacks(this);
            // Finish any swap before releasing the surface and its texture.
            queue.post(()->{
                try {
                    if (globe!=null) globe.close();
                } finally {
                    surface.release();
                    texture.release();
                    thread.quitSafely();
                }
            });
        }

        @Override public void doFrame(long time) {
            if (!queue.hasCallbacks(this)) run();
        }

        @Override public void run() {
            if (!visible || renderer!=this) return;
            int city=prefs.getInt("city",0), period=EarthControls.minutes[prefs.getInt("motion",0)];
            long now=System.currentTimeMillis();
            int tab=mode;
            long start=started;
            float elapsed=start==0 ? 0 : android.os.SystemClock.elapsedRealtime()-start-500;
            boolean ring=tab==2 || (tab==1 && EarthControls.lockStyle(prefs)==1);
            float shade=ring ? 1-ease(elapsed/1250) : 0;
            float zoom=tab==0 ? .95f : .28f+.67f*ease(elapsed/EarthControls.zoomDuration(prefs));
            float fill=tab==0 ? 1 : ease(elapsed/EarthControls.FILL_MS);
            try {
                if(globe==null) {
                    globe=new Globe(getContext().getApplicationContext(),true);
                    globe.open(surface);
                }
                float hour=Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalTime().toNanoOfDay()/3_600_000_000_000f;
                double lon=EarthControls.longitude(prefs,city);
                if(period>0) lon+=360.0*(now%(period*60000L))/(period*60000L);
                int w=width,h=height;
                boolean full=fit;
                int vw=full ? Math.min(w,Math.round(h*aspect)) : ring ? Math.min(w,h)-6 : w;
                int vh=full ? Math.min(h,Math.round(w/aspect)) : Math.max(h,Math.round(w/aspect));
                globe.frame(w,h);
                globe.draw(vw,vh,EarthControls.latitude(prefs,city),lon,now,zoom,
                    shade,fill,hour,EarthControls.aodStyle(prefs));
            } catch(IOException | RuntimeException e) {
                android.util.Log.w("Earth","Studio preview failed",e);
                if(globe!=null) globe.close();
                globe=null;
                return;
            }
            if (!visible || renderer!=this || queue.hasCallbacks(this)) return;
            if (start!=0 && elapsed<EarthControls.zoomDuration(prefs)) {
                Choreographer clock=Choreographer.getInstance();
                clock.removeFrameCallback(this);
                clock.postFrameCallback(this);
            } else {
                queue.postDelayed(this,ring ? 60000 : period>0 ? 125 : 250);
            }
        }
    }
}
