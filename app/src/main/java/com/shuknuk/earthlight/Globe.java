package com.shuknuk.earthlight;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.opengl.*;
import android.view.Surface;
import java.io.*;
import java.util.Scanner;
import static android.opengl.EGL14.*;
import static android.opengl.GLES30.*;
import static java.lang.Math.*;

/** All EGL state belongs to a single wallpaper engine's render thread. */
final class Globe {
    private static final int GL_TEXTURE_MAX_ANISOTROPY_EXT = 0x84FE;
    private static final int GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT = 0x84FF;

    private final Context app;
    private EGLDisplay display = EGL_NO_DISPLAY;
    private EGLContext context = EGL_NO_CONTEXT;
    private EGLSurface window = EGL_NO_SURFACE;
    private int program;
    private final int[] maps = new int[13];
    private final Celestial sky = new Celestial();
    private int uMoon, uSky, uSeason, loadedMonth;
    private final long[] versions = {-1, -1, -1, -1, -1, -1, -1, -1, -1};
    private long lastStatCheck;
    private float maxAnisotropy = 1f;

    private int uTrace, uReveal, maskCode=-1;
    private CountryMask countries;
    private int uInfrared, uOrigin, uAurora, uCloudClock, uFlow, uBlend;
    private final boolean preview;
    private boolean hasFlow;
    private int uResolution, uCenter, uSun, uClock, uStormEnabled;
    private int uZoom, uAmbient, uLocalHour, uAodShift, uAodStyle;

    Globe(Context app) { this(app,false); }
    Globe(Context app, boolean preview) { this.app=app; this.preview=preview; }

    private static void check(boolean ok) {
        if (!ok) throw new IllegalStateException("EGL error " + eglGetError());
    }

    private int shader(int type, String name) throws IOException {
        int id = glCreateShader(type);
        try (Scanner input = new Scanner(app.getAssets().open("marvelous/" + name), "UTF-8")) {
            glShaderSource(id, input.useDelimiter("\\A").next());
        }
        glCompileShader(id);
        int[] status = new int[1];
        glGetShaderiv(id, GL_COMPILE_STATUS, status, 0);
        if (status[0] == 0) throw new IOException(glGetShaderInfoLog(id));
        return id;
    }

    void open(Surface surface) throws IOException {
        display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
        int[] value = new int[1];
        check(eglInitialize(display, value, 0, value, 0));
        EGLConfig[] configs = new EGLConfig[1];
        int[] attributes = {EGL_RENDERABLE_TYPE, 0x40, EGL_SURFACE_TYPE, EGL_WINDOW_BIT,
            EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_NONE};
        check(eglChooseConfig(display, attributes, 0, configs, 0, 1, value, 0) && value[0] > 0);
        context = eglCreateContext(display, configs[0], EGL_NO_CONTEXT, new int[]{EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE}, 0);
        window = eglCreateWindowSurface(display, configs[0], surface, new int[]{EGL_NONE}, 0);
        check(eglMakeCurrent(display, window, window, context));
        program = glCreateProgram();
        glAttachShader(program, shader(GL_VERTEX_SHADER, "globe.vert"));
        glAttachShader(program, shader(GL_FRAGMENT_SHADER, "globe.frag"));
        glLinkProgram(program);
        glGetProgramiv(program, GL_LINK_STATUS, value, 0);
        if (value[0] == 0) throw new IOException(glGetProgramInfoLog(program));
        glUseProgram(program);

        String extensions = glGetString(GL_EXTENSIONS);
        if (extensions != null && extensions.contains("GL_EXT_texture_filter_anisotropic")) {
            float[] maxAniso = new float[1];
            glGetFloatv(GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT, maxAniso, 0);
            maxAnisotropy = Math.min(4f, Math.max(1f, maxAniso[0]));
        }

        uResolution = uniform("resolution");
        uCenter = uniform("center");
        uSun = uniform("sun");
        uMoon = uniform("moon");
        uSky = uniform("skyAngles");
        uSeason = uniform("season");
        uClock = uniform("clock");
        uStormEnabled = uniform("stormEnabled");
        uZoom = uniform("zoom");
        uAmbient = uniform("ambient");
        uLocalHour = uniform("localHour");
        uAodShift = uniform("aodShift");
        uAodStyle = uniform("aodStyle");

        uTrace=uniform("traceOn");
        uReveal=uniform("reveal");
        uInfrared=uniform("infrared");
        uOrigin=uniform("origin");
        uAurora=uniform("auroraOn");
        uCloudClock=uniform("cloudClock");
        uFlow=uniform("flowOn");
        uBlend=uniform("cloudMix");
        glGenTextures(maps.length, maps, 0);
        String[] names = {"dayMap", "nightMap", "clouds", "storms", "terrain", "sunlight", "ovation", "previousClouds", "motionField", "countryMask", "nextMonth", "starMap", "luna"};
        for (int i = 0; i < maps.length; i++) glUniform1i(uniform(names[i]), i);
        loadedMonth = 0;
        texture(11, "stars.png");
        texture(12, "luna.jpg");
        texture(1, "night.jpg");
        texture(4, "terrain.png");
        texture(5, "sunlight.png");
        lastStatCheck = 0;
    }

    private void bindCountry(android.content.SharedPreferences prefs, boolean enabled) throws IOException {
        int code=0;
        if (enabled) {
            if (countries==null) countries=new CountryMask(app.getAssets().open("marvelous/countries.bin"));
            int city=prefs.getInt("city",0);
            code=countries.country(EarthControls.latitude(prefs,city),EarthControls.longitude(prefs,city));
        }
        if (code==maskCode) return;
        int[] limit=new int[1];
        glGetIntegerv(GL_MAX_TEXTURE_SIZE,limit,0);
        int stride=limit[0]<CountryMask.WIDTH ? 2 : 1;
        glActiveTexture(GL_TEXTURE0+9);
        glBindTexture(GL_TEXTURE_2D,maps[9]);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR_MIPMAP_LINEAR);
        if (code==0) {
            glTexImage2D(GL_TEXTURE_2D,0,GL_R8,1,1,0,GL_RED,GL_UNSIGNED_BYTE,java.nio.ByteBuffer.allocateDirect(4));
        } else {
            glTexImage2D(GL_TEXTURE_2D,0,GL_R8,CountryMask.WIDTH/stride,CountryMask.HEIGHT/stride,
                    0,GL_RED,GL_UNSIGNED_BYTE,countries.coverage(code,stride));
        }
        glGenerateMipmap(GL_TEXTURE_2D);
        maskCode=code;
    }

    private int uniform(String name) { return glGetUniformLocation(program, name); }

    private void texture(int slot, String name) throws IOException {
        texture(slot,name,true);
    }

    private void texture(int slot, String name, boolean enabled) throws IOException {
        File file = new File(app.getFilesDir(), slot==2?"ir.jpg":name);
        boolean dynamic = slot == 2 || slot == 3 || (slot >= 6 && slot <= 8);
        long stamp = enabled && dynamic ? file.lastModified() : 0;
        if (dynamic && versions[slot] == stamp) return;
        BitmapFactory.Options options = new BitmapFactory.Options();
        if (slot==7 || (preview && (slot==0 || slot==10 || slot==1 || slot==2 || slot==4))) options.inSampleSize=2;
        Bitmap bitmap = stamp > 0 ? BitmapFactory.decodeFile(file.getPath(),options) : null;
        if (bitmap == null && dynamic && slot!=2) bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
        if (bitmap == null) {
            int[] limit = new int[1];
            glGetIntegerv(GL_MAX_TEXTURE_SIZE, limit, 0);
            if ((slot == 0 || slot == 10 || slot == 11) && limit[0] < 4096) options.inSampleSize = 2;
            if (slot == 11) options.inPreferredConfig = Bitmap.Config.RGB_565;
            try (InputStream in = app.getAssets().open("marvelous/" + name)) {
                bitmap = BitmapFactory.decodeStream(in, null, options);
            }
        }
        if (bitmap == null) throw new IOException(name);
        glActiveTexture(GL_TEXTURE0 + slot);
        glBindTexture(GL_TEXTURE_2D, maps[slot]);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, slot == 5 ? GL_CLAMP_TO_EDGE : GL_REPEAT);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        if ((slot < 3 || slot == 10) && maxAnisotropy > 1f) {
            glTexParameterf(GL_TEXTURE_2D, GL_TEXTURE_MAX_ANISOTROPY_EXT, maxAnisotropy);
        }
        GLUtils.texImage2D(GL_TEXTURE_2D, 0, bitmap, 0);
        bitmap.recycle();
        glGenerateMipmap(GL_TEXTURE_2D);
        if (dynamic) versions[slot] = stamp;
    }

    private int frameWidth,frameHeight;
    void frame(int w,int h) {
        frameWidth=w; frameHeight=h;
        glClearColor(0,0,0,1);
        glClear(GL_COLOR_BUFFER_BIT);
    }

    boolean draw(int w, int h, double lat, double lon, long now, float zoom, float ambient, float reveal, float hour, int aodStyle) throws IOException {
        long observed = preview ? System.currentTimeMillis() : now;
        long tick = android.os.SystemClock.elapsedRealtime();
        if (versions[2] < 0 || tick - lastStatCheck >= 5000) {
            lastStatCheck = tick;
            texture(2, "clouds.jpg");
            texture(3, "storms.png");
            texture(6, "ovation.png");
            android.content.SharedPreferences prefs=EarthControls.prefs(app);
            hasFlow=versions[2]>0 && prefs.getLong("flowFrame",0)==versions[2]
                    && observed-prefs.getLong("irTime",0)<12*3600000L;
            texture(8,"flow.png",hasFlow);
            hasFlow &= versions[8]>0;
            texture(7,"previous.jpg",hasFlow && observed-versions[2]<180000);

        }
        boolean fresh = versions[3] > observed - 1800000;
        sky.update(now);
        if (loadedMonth != sky.month) {
            texture(0, "month" + sky.month + ".jpg");
            texture(10, "month" + (sky.month % 12 + 1) + ".jpg");
            loadedMonth = sky.month;
        }
        glUniform1f(uSeason, sky.blend);
        glUniform3f(uMoon, (float)(sky.ra - sky.sidereal), (float)sky.dec, (float)sky.distance);
        glUniform2f(uSky, (float)sky.sidereal, (float)(sky.days / 36525.0));
        double days = sky.days;
        double anomaly = toRadians(357.529 + .98560028 * days);
        double lambda = toRadians(280.459 + .98564736 * days + 1.915 * sin(anomaly) + .020 * sin(2 * anomaly));
        double tilt = toRadians(23.439);
        double sunLat = asin(sin(tilt) * sin(lambda));
        double sunLon = atan2(cos(tilt) * sin(lambda), cos(lambda)) - sky.sidereal;

        // Sample the shift on a redraw. Never wake the renderer just to shift AOD.
        float shiftX = 0f, shiftY = 0f;
        if (ambient > 0.001f) {
            long minute = now / 60000L;
            shiftX = (float)(2.0 * sin(minute * 0.6180339887));
            shiftY = (float)(2.0 * cos(minute * 0.3819660113));
        }

        int x=preview?(frameWidth-w)/2:0, y=preview?(frameHeight-h)/2:0;
        glViewport(x, y, w, h);
        glUniform2f(uOrigin,x,y);
        glUniform2f(uResolution, w, h);
        glUniform2f(uCenter, (float)toRadians(lon), (float)toRadians(lat));
        glUniform2f(uSun, (float)(sunLon % (2 * PI)), (float)sunLat);
        android.content.SharedPreferences settings=EarthControls.prefs(app);
        boolean trace=EarthControls.lockStyle(settings)==2;
        bindCountry(settings,trace);
        glUniform1f(uTrace,trace ? 1 : 0);
        glUniform1f(uReveal,reveal);
        boolean aurora=settings.getBoolean("aurora",true) && EarthField.valid(versions[6],observed);
        glUniform1f(uAurora,aurora ? 1 : 0);
        glUniform1f(uCloudClock,(observed%240000L)/240000f);
        glUniform1f(uInfrared,versions[2]>0 ? 1 : 0);
        glUniform1f(uFlow,hasFlow ? 1 : 0);
        float blend=hasFlow && versions[7]>0 ? Math.min(1f, Math.max(0f,(observed-versions[2])/180000f)) : 1;
        glUniform1f(uBlend,blend);
        glUniform1f(uLocalHour, hour);
        glUniform1f(uZoom, zoom);
        glUniform1f(uAmbient, ambient);
        glUniform1f(uClock, observed % 60000 / 1000f);
        glUniform1f(uStormEnabled, fresh ? 1f : 0f);
        glUniform2f(uAodShift, shiftX, shiftY);
        glUniform1f(uAodStyle, aodStyle);
        glDrawArrays(GL_TRIANGLES, 0, 3);
        check(eglSwapBuffers(display, window));
        return fresh || aurora || blend<1;
    }

    void close() {
        if (display == EGL_NO_DISPLAY) return;
        eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
        if (window != EGL_NO_SURFACE) eglDestroySurface(display, window);
        if (context != EGL_NO_CONTEXT) eglDestroyContext(display, context);
        eglTerminate(display);
        display = EGL_NO_DISPLAY;
    }
}
