package com.pixel.livewallpapers.unified;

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
    private final int[] maps = new int[6];
    private final long[] versions = {-1, -1, -1, -1, -1, -1};
    private long lastStatCheck;
    private float maxAnisotropy = 1f;

    private int uResolution, uCenter, uSun, uClock, uStormEnabled;
    private int uZoom, uAmbient, uLocalHour, uAodShift, uAodStyle;

    Globe(Context app) { this.app = app; }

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
        uClock = uniform("clock");
        uStormEnabled = uniform("stormEnabled");
        uZoom = uniform("zoom");
        uAmbient = uniform("ambient");
        uLocalHour = uniform("localHour");
        uAodShift = uniform("aodShift");
        uAodStyle = uniform("aodStyle");

        glGenTextures(maps.length, maps, 0);
        String[] names = {"dayMap", "nightMap", "clouds", "storms", "terrain", "sunlight"};
        for (int i = 0; i < maps.length; i++) glUniform1i(uniform(names[i]), i);
        texture(0, "day.jpg");
        texture(1, "night.jpg");
        texture(4, "terrain.png");
        texture(5, "sunlight.png");
        lastStatCheck = 0;
    }

    private int uniform(String name) { return glGetUniformLocation(program, name); }

    private void texture(int slot, String name) throws IOException {
        File file = new File(app.getFilesDir(), name);
        long stamp = (slot == 2 || slot == 3) ? file.lastModified() : 0;
        if (versions[slot] == stamp) return;
        Bitmap bitmap = stamp > 0 ? BitmapFactory.decodeFile(file.getPath()) : null;
        if (bitmap == null && slot == 3) bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
        if (bitmap == null) {
            BitmapFactory.Options options = new BitmapFactory.Options();
            int[] limit = new int[1];
            glGetIntegerv(GL_MAX_TEXTURE_SIZE, limit, 0);
            if (slot == 0 && limit[0] < 5400) options.inSampleSize = 2;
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
        if (slot < 3 && maxAnisotropy > 1f) {
            glTexParameterf(GL_TEXTURE_2D, GL_TEXTURE_MAX_ANISOTROPY_EXT, maxAnisotropy);
        }
        GLUtils.texImage2D(GL_TEXTURE_2D, 0, bitmap, 0);
        bitmap.recycle();
        glGenerateMipmap(GL_TEXTURE_2D);
        versions[slot] = stamp;
    }

    boolean draw(int w, int h, double lat, double lon, long now, float zoom, float ambient, float hour, int aodStyle) throws IOException {
        long tick = android.os.SystemClock.elapsedRealtime();
        if (versions[2] < 0 || versions[3] < 0 || tick - lastStatCheck >= 5000) {
            lastStatCheck = tick;
            texture(2, "clouds.jpg");
            texture(3, "storms.png");
        }
        boolean fresh = versions[3] > now - 1800000;
        double days = now / 86400000.0 - 10957.5;
        double anomaly = toRadians(357.529 + .98560028 * days);
        double lambda = toRadians(280.459 + .98564736 * days + 1.915 * sin(anomaly) + .020 * sin(2 * anomaly));
        double tilt = toRadians(23.439);
        double sunLat = asin(sin(tilt) * sin(lambda));
        double sunLon = atan2(cos(tilt) * sin(lambda), cos(lambda)) - toRadians(280.46061837 + 360.98564736629 * days);

        // Sample the shift on a redraw. Never wake the renderer just to shift AOD.
        float shiftX = 0f, shiftY = 0f;
        if (ambient > 0.001f) {
            long minute = now / 60000L;
            shiftX = (float)(2.0 * sin(minute * 0.6180339887));
            shiftY = (float)(2.0 * cos(minute * 0.3819660113));
        }

        glViewport(0, 0, w, h);
        glUniform2f(uResolution, w, h);
        glUniform2f(uCenter, (float)toRadians(lon), (float)toRadians(lat));
        glUniform2f(uSun, (float)(sunLon % (2 * PI)), (float)sunLat);
        glUniform1f(uLocalHour, hour);
        glUniform1f(uZoom, zoom);
        glUniform1f(uAmbient, ambient);
        glUniform1f(uClock, now % 60000 / 1000f);
        glUniform1f(uStormEnabled, fresh ? 1f : 0f);
        glUniform2f(uAodShift, shiftX, shiftY);
        glUniform1f(uAodStyle, aodStyle);
        glDrawArrays(GL_TRIANGLES, 0, 3);
        check(eglSwapBuffers(display, window));
        return fresh;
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
