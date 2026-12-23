package com.pixel.livewallpapers.unified;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.JsonReader;
import android.util.Log;
import java.io.*;
import java.time.Instant;

/** Network thread only. Publish maps only after decoding and validating them. */
final class EarthAtmosphere {
    static final long MINUTE=60000L;
    static final long CLOUD_INTERVAL=180*MINUTE;
    private static final String OVATION="https://services.swpc.noaa.gov/json/ovation_aurora_latest.json";
    private static final String SERVICE="https://view.eumetsat.int/geoserver/";
    private static final String CAPS=SERVICE+"mumi/ows?service=WMS&request=GetCapabilities&version=1.3.0";
    private static final String MAP=SERVICE+"ows?service=WMS&request=GetMap&version=1.3.0"
        +"&layers=mumi:worldcloudmap_ir108&styles=&format=image/jpeg&crs=EPSG:4326&bbox=-90,-180,90,180";

    static void refresh(Context ctx) {
        SharedPreferences prefs=EarthControls.prefs(ctx);
        long now=System.currentTimeMillis();
        if (prefs.getBoolean("aurora",true) && now-prefs.getLong("ovationCheck",0)>=10*MINUTE) {
            prefs.edit().putLong("ovationCheck",now).apply();
            try {
                byte[] bytes=EarthControls.download(OVATION,3000000);
                long observation=0,forecast=0;
                int[] pixels=new int[360*181];
                int count=0;
                try (JsonReader reader=new JsonReader(new InputStreamReader(new ByteArrayInputStream(bytes),"UTF-8"))) {
                    reader.beginObject();
                    while (reader.hasNext()) {
                        String key=reader.nextName();
                        if (key.equals("Observation Time")) observation=Instant.parse(reader.nextString()).toEpochMilli();
                        else if (key.equals("Forecast Time")) forecast=Instant.parse(reader.nextString()).toEpochMilli();
                        else if (key.equals("coordinates")) {
                            reader.beginArray();
                            while (reader.hasNext()) {
                                reader.beginArray();
                                int lon=reader.nextInt(),lat=reader.nextInt(),value=reader.nextInt();
                                reader.endArray();
                                if (value<0 || value>100)
                                    throw new IOException("OVATION bounds");
                                int index=EarthField.index(lon,lat);
                                if (pixels[index]!=0) throw new IOException("Duplicate OVATION point");
                                pixels[index]=0xff000000 | Math.round(value*2.55f)*0x010101;
                                count++;
                            }
                            reader.endArray();
                        } else reader.skipValue();
                    }
                    reader.endObject();
                }
                if (count!=pixels.length || !EarthField.valid(forecast,now) || observation>now+5*MINUTE ||
                    observation<now-180*MINUTE || forecast<observation) throw new IOException("Stale or incomplete OVATION grid");
                File out=new File(ctx.getFilesDir(),"ovation.png");
                if (forecast<out.lastModified() && EarthField.valid(out.lastModified(),now)) throw new IOException("Older OVATION grid");
                File tmp=new File(ctx.getFilesDir(),"ovation.tmp");
                save(tmp,Bitmap.createBitmap(pixels,360,181,Bitmap.Config.ARGB_8888));
                // Couple the timestamp to the image across process restarts and atomic replacement.
                if (!tmp.setLastModified(forecast) || !tmp.renameTo(out)) throw new IOException("OVATION cache");
                prefs.edit().putLong("ovationForecast",forecast).apply();
                Log.i("Earth","OVATION grid updated: "+count+" points, forecast "+Instant.ofEpochMilli(forecast));
            } catch (IOException | RuntimeException e) { Log.w("Earth","OVATION unavailable",e); }
        }
        File dir=ctx.getFilesDir(), current=new File(dir,"ir.jpg");
        long check=prefs.getLong("cloudCheck",0);
        if (now>=check && now-check<30*MINUTE) return;
        prefs.edit().putLong("cloudCheck",now).apply();
        try {
            String caps=new String(EarthControls.download(CAPS,500000),"UTF-8");
            int start=caps.indexOf("<Name>worldcloudmap_ir108</Name>");
            if(start<0) throw new IOException("Missing IR layer");
            String layer=caps.substring(start,caps.indexOf("</Layer>",start));
            java.util.regex.Matcher time=java.util.regex.Pattern.compile("name=\"time\"[^>]+default=\"([^\"]+)").matcher(layer);
            if(!time.find()) throw new IOException("Missing IR timestamp");
            long stamp=Instant.parse(time.group(1)).toEpochMilli();
            if(stamp<now-12*60*MINUTE || stamp>now+5*MINUTE) throw new IOException("Stale IR frame");
            if(current.exists() && prefs.getLong("irTime",0)==stamp) return;

            File next=fetch(dir,"next.jpg",stamp,4096);
            File prior=new File(dir,"previous.jpg"), flow=new File(dir,"flow.png");
            boolean consecutive=current.exists() && prefs.getLong("irTime",0)==stamp-CLOUD_INTERVAL;
            int[] after=small(next);
            boolean pair=false;
            try {
                File source=consecutive ? current : fetch(dir,"history.jpg",stamp-CLOUD_INTERVAL,1024);
                int[] before=small(source);
                if (!java.util.Arrays.equals(before,after)) {
                    File tmp=new File(dir,"flow.tmp");
                    save(tmp,Bitmap.createBitmap(EarthField.estimate(before,after),64,32,Bitmap.Config.ARGB_8888));
                    if (!tmp.renameTo(flow) || !source.renameTo(prior)) throw new IOException("Cloud history");
                    pair=true;
                }
            } catch(IOException badHistory) {
                Log.w("Earth","Using single satellite frame",badHistory);
            }
            if (!next.renameTo(current)) {
                if (pair && consecutive) prior.renameTo(current);
                throw new IOException("Cloud cache");
            }
            prefs.edit().putLong("irTime",stamp)
                .putLong("flowFrame",pair?current.lastModified():0).apply();
            Log.i("Earth","EUMETSAT IR "+Instant.ofEpochMilli(stamp)+" paired="+pair);
        } catch (IOException | RuntimeException e) { Log.w("Earth","Cloud update failed",e); }
    }

    private static File fetch(File dir,String name,long stamp,int width) throws IOException {
        String url=MAP+"&width="+width+"&height="+(width/2)+"&time="+Instant.ofEpochMilli(stamp);
        byte[] bytes=EarthControls.download(url,8000000);
        BitmapFactory.Options info=new BitmapFactory.Options();
        info.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(bytes,0,bytes.length,info);
        if(info.outWidth!=width || info.outHeight*2!=width || bytes.length<2 ||
                bytes[bytes.length-2]!=(byte)0xff || bytes[bytes.length-1]!=(byte)0xd9)
            throw new IOException("Invalid satellite image");
        File file=new File(dir,name);
        try (FileOutputStream stream=new FileOutputStream(file)) { stream.write(bytes); }
        return file;
    }

    private static void save(File file,Bitmap map) throws IOException {
        try (FileOutputStream out=new FileOutputStream(file)) {
            if (!map.compress(Bitmap.CompressFormat.PNG,100,out)) throw new IOException("Map encoding");
        } finally { map.recycle(); }
    }

    private static int[] small(File f) throws IOException {
        BitmapFactory.Options opt=new BitmapFactory.Options();
        opt.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(f.getPath(),opt);
        opt.inJustDecodeBounds=false;
        opt.inSampleSize=Math.max(1,opt.outWidth/512);
        Bitmap image=BitmapFactory.decodeFile(f.getPath(),opt);
        if (image==null) throw new IOException("Unreadable cloud map");
        Bitmap scaled=Bitmap.createScaledBitmap(image,512,256,true);
        if (image!=scaled) image.recycle();
        int[] data=new int[512*256];
        scaled.getPixels(data,0,512,0,0,512,256);
        scaled.recycle();
        for(int i=0;i<data.length;i++) data[i]&=255;
        return data;
    }

}
