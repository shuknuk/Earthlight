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
    private final Context app;
    private EGLDisplay display = EGL_NO_DISPLAY;
    private EGLContext context = EGL_NO_CONTEXT;
    private EGLSurface window = EGL_NO_SURFACE;
    private int program;
    private final int[] maps = new int[4];
    private final long[] versions = {-1,-1,-1,-1};

    Globe(Context app) { this.app = app; }

    private static void check(boolean ok) {
        if (!ok) throw new IllegalStateException("EGL error " + eglGetError());
    }

    private int shader(int type, String name) throws IOException {
        int id = glCreateShader(type);
        try (Scanner input = new Scanner(app.getAssets().open("marvelous/"+name), "UTF-8")) {
            glShaderSource(id,input.useDelimiter("\\A").next());
        }
        glCompileShader(id);
        int[] status = new int[1];
        glGetShaderiv(id,GL_COMPILE_STATUS,status,0);
        if (status[0]==0) throw new IOException(glGetShaderInfoLog(id));
        return id;
    }

    void open(Surface surface) throws IOException {
        display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
        int[] value = new int[1];
        check(eglInitialize(display,value,0,value,0));
        EGLConfig[] configs = new EGLConfig[1];
        int[] attributes = {EGL_RENDERABLE_TYPE, 0x40, EGL_SURFACE_TYPE,EGL_WINDOW_BIT,
            EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,EGL_NONE};
        check(eglChooseConfig(display,attributes,0,configs,0,1,value,0) && value[0]>0);
        context = eglCreateContext(display,configs[0],EGL_NO_CONTEXT,new int[]{EGL_CONTEXT_CLIENT_VERSION,3,EGL_NONE},0);
        window = eglCreateWindowSurface(display,configs[0],surface,new int[]{EGL_NONE},0);
        check(eglMakeCurrent(display,window,window,context));
        program = glCreateProgram();
        glAttachShader(program,shader(GL_VERTEX_SHADER,"globe.vert"));
        glAttachShader(program,shader(GL_FRAGMENT_SHADER,"globe.frag"));
        glLinkProgram(program);
        glGetProgramiv(program,GL_LINK_STATUS,value,0);
        if (value[0]==0) throw new IOException(glGetProgramInfoLog(program));
        glUseProgram(program);
        glGenTextures(4,maps,0);
        String[] names = {"dayMap","nightMap","clouds","storms"};
        for(int i=0;i<4;i++) glUniform1i(uniform(names[i]),i);
        texture(0,"day.jpg");
        texture(1,"night.jpg");
    }

    private int uniform(String name) { return glGetUniformLocation(program,name); }

    private void texture(int slot,String name) throws IOException {
        File file = new File(app.getFilesDir(),name);
        long stamp = slot>=2 ? file.lastModified() : 0;
        if (versions[slot]==stamp) return;
        Bitmap bitmap = stamp>0 ? BitmapFactory.decodeFile(file.getPath()) : null;
        if (bitmap==null && slot==3) bitmap = Bitmap.createBitmap(1,1,Bitmap.Config.ARGB_8888);
        if (bitmap==null) {
            BitmapFactory.Options options = new BitmapFactory.Options();
            int[] limit = new int[1];
            glGetIntegerv(GL_MAX_TEXTURE_SIZE,limit,0);
            if (slot==0 && limit[0]<5400) options.inSampleSize=2;
            try(InputStream in=app.getAssets().open("marvelous/"+name)) {
                bitmap = BitmapFactory.decodeStream(in,null,options);
            }
        }
        if(bitmap==null) throw new IOException(name);
        glActiveTexture(GL_TEXTURE0+slot);
        glBindTexture(GL_TEXTURE_2D,maps[slot]);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR_MIPMAP_LINEAR);
        GLUtils.texImage2D(GL_TEXTURE_2D,0,bitmap,0);
        bitmap.recycle();
        glGenerateMipmap(GL_TEXTURE_2D);
        versions[slot]=stamp;
    }

    boolean draw(int w,int h,double lat,double lon,long now,float zoom,float ambient,float hour) throws IOException {
        texture(2,"clouds.jpg");
        texture(3,"storms.png");
        boolean fresh=versions[3]>now-1800000;
        double days=now/86400000.0-10957.5;
        double anomaly=toRadians(357.529+.98560028*days);
        double lambda=toRadians(280.459+.98564736*days+1.915*sin(anomaly)+.020*sin(2*anomaly));
        double tilt=toRadians(23.439);
        double sunLat=asin(sin(tilt)*sin(lambda));
        double sunLon=atan2(cos(tilt)*sin(lambda),cos(lambda))-toRadians(280.46061837+360.98564736629*days);
        glUniform1f(uniform("localHour"),hour);
        glUniform1f(uniform("zoom"),zoom);
        glUniform1f(uniform("ambient"),ambient);
        glViewport(0,0,w,h);
        glUniform2f(uniform("resolution"),w,h);
        glUniform2f(uniform("center"),(float)toRadians(lon),(float)toRadians(lat));
        glUniform2f(uniform("sun"),(float)(sunLon%(2*PI)),(float)sunLat);
        glUniform1f(uniform("clock"),now%60000/1000f);
        glUniform1f(uniform("stormEnabled"),fresh?1:0);
        glDrawArrays(GL_TRIANGLES,0,3);
        check(eglSwapBuffers(display,window));
        return fresh;
    }

    void close() {
        if(display==EGL_NO_DISPLAY) return;
        eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
        if(window!=EGL_NO_SURFACE) eglDestroySurface(display,window);
        if(context!=EGL_NO_CONTEXT) eglDestroyContext(display,context);
        eglTerminate(display);
        display=EGL_NO_DISPLAY;
    }
}
