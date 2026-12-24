package com.shuknuk.earthlight;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.BitmapFactory;
import java.io.*;
import java.net.*;
import java.text.DateFormat;
import java.util.Date;
import java.util.concurrent.*;
import org.json.*;

final class EarthControls {
    static final String[] cities = {"New York", "San Francisco", "London", "New Delhi", "Tokyo", "Sydney", "São Paulo", "Cape Town"};
    static final double[] lat = {40.71,37.77,51.51,28.61,35.68,-33.87,-23.55,-33.92};
    static final double[] lon = {-74,-122.42,-.13,77.21,139.69,151.21,-46.63,18.42};
    static final int[] minutes = {0, 10, 20, 60};
    static final ExecutorService network = Executors.newSingleThreadExecutor();

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("marvelous_earth", Context.MODE_PRIVATE);
    }

    static final int FILL_MS=1800, FIRST_LIGHT_ZOOM_MS=2800, DEFAULT_ZOOM_MS=2600;

    static int zoomDuration(SharedPreferences settings) {
        return lockStyle(settings)==2 ? FIRST_LIGHT_ZOOM_MS : DEFAULT_ZOOM_MS;
    }

    static int lockStyle(SharedPreferences settings) {
        return settings.getInt("lock_style",settings.getBoolean("outline",true) ? 2 : 0);
    }

    static int aodStyle(SharedPreferences settings) {
        // Preserve an explicit preference from the v1.5.0 test build.
        return settings.getInt("aod_style", settings.getBoolean("aod_cities", true) ? 2 : 1);
    }

    static double latitude(SharedPreferences p, int index) {
        return index == cities.length ? p.getFloat("latitude",0) : lat[index];
    }

    static double longitude(SharedPreferences p, int index) {
        return index == cities.length ? p.getFloat("longitude",0) : lon[index];
    }

    static byte[] download(String url, int limit) throws IOException {
        HttpURLConnection conn = (HttpURLConnection)new URL(url).openConnection();
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(12000);
        try (InputStream in = conn.getInputStream(); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            byte[] block = new byte[8192];
            int count;
            while ((count = in.read(block)) != -1) {
                if (bytes.size()+count > limit) throw new IOException("Response too large");
                bytes.write(block, 0, count);
            }
            return bytes.toByteArray();
        } finally { conn.disconnect(); }
    }

    static void refresh(Context ctx, int i) {
        EarthAtmosphere.refresh(ctx);
        SharedPreferences prefs = prefs(ctx);
        long now = System.currentTimeMillis();
        if (now - prefs.getLong("updated"+i, 0) >= 3600000) {
            try {
                String url = "https://api.open-meteo.com/v1/forecast?latitude="+latitude(prefs,i)+"&longitude="+longitude(prefs,i)
                        +"&hourly=precipitation_probability,cloud_cover&forecast_hours=6";
                JSONObject data = new JSONObject(new String(download(url, 65536), "UTF-8")).getJSONObject("hourly");
                JSONArray rain = data.getJSONArray("precipitation_probability");
                int peak = 0;
                for (int h=0; h<6; h++) peak = Math.max(peak, rain.getInt(h));
                String report = data.getJSONArray("cloud_cover").getInt(0)+"% cloud cover · "+peak+
                    "% peak precipitation chance over 6h\nOpen-Meteo · "+DateFormat.getDateTimeInstance(3,3).format(new Date(now));
                prefs.edit().putLong("updated"+i, now).putString("forecast"+i, report).apply();
            } catch (IOException | JSONException e) { android.util.Log.w("Earth", "Forecast unavailable", e); }
        }
        updateMap(ctx, "storms.png", 900000, "https://nowcoast.noaa.gov/geoserver/observations/lightning_detection/ows?service=WMS&version=1.1.1&request=GetMap&layers=lightning_detection:ldn_lightning_strike_density&styles=&srs=EPSG:4326&bbox=-180,-90,180,90&width=2048&height=1024&format=image/png&transparent=true");

    }

    private static void updateMap(Context ctx, String name, long interval, String url) {
        long now = System.currentTimeMillis();
        File file = new File(ctx.getFilesDir(), name);
        if (now - file.lastModified() < interval) return;
        try {
            byte[] image = download(url, 8000000);
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(image, 0, image.length, options);
            if (options.outWidth < 2048 || options.outWidth > 4096 || options.outWidth != options.outHeight * 2) return;
            File temp = new File(ctx.getFilesDir(), name+".tmp");
            try (FileOutputStream out = new FileOutputStream(temp)) { out.write(image); }
            if (temp.renameTo(file)) prefs(ctx).edit().putLong(name, now).apply();
        } catch (IOException e) { android.util.Log.w("Earth", "Map refresh failed", e); }
    }
}
