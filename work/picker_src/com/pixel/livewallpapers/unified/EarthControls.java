package com.pixel.livewallpapers.unified;

import android.content.Context;
import android.app.Activity;
import android.location.LocationManager;
import android.location.LocationListener;
import android.location.Location;
import android.os.*;
import android.Manifest;
import android.content.pm.PackageManager;
import android.content.SharedPreferences;
import android.graphics.BitmapFactory;
import android.widget.*;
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

    static void add(LinearLayout body) {
        Context ctx = body.getContext();
        SharedPreferences settings = prefs(ctx);
        TextView weather = new TextView(ctx);
        weather.setTextColor(0xffbfe6ea);
        Spinner city = choice(body, options(settings), settings.getInt("city", 0));
        Spinner motion = choice(body, new String[]{"Your Location", "Orbit · 10 min", "Orbit · 20 min", "Orbit · 60 min"}, settings.getInt("motion", 0));
        Button locate = new Button(ctx);
        locate.setAllCaps(false);
        locate.setText("Use device location · approximate weather");
        body.addView(locate);
        Switch outline = new Switch(ctx);
        outline.setText("Show only the Earth outline while locked");
        outline.setTextColor(0xffbfe6ea);
        outline.setChecked(settings.getBoolean("outline",false));
        outline.setOnCheckedChangeListener((button,on) -> settings.edit().putBoolean("outline",on).apply());
        body.addView(outline);
        Spinner style = choice(body, new String[]{"AOD · Classic Halo", "AOD · Solar Crescent",
                "AOD · Living Earth with city lights"}, aodStyle(settings));
        style.setOnItemSelectedListener(selection(i -> settings.edit().putInt("aod_style", i).apply()));
        body.addView(weather);
        locate.setOnClickListener(v -> {
            MainActivity activity = (MainActivity)ctx;
            Runnable start = () -> locate(activity, city, weather);
            if (ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                start.run();
            } else {
                activity.earthPermission = start;
                activity.requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION}, 901);
            }
        });
        city.setOnItemSelectedListener(selection(i -> {
            settings.edit().putInt("city", i).apply();
            weather.setText(settings.getString("forecast"+i, "Loading Open-Meteo forecast…"));
            network.execute(() -> {
                refresh(ctx.getApplicationContext(), i);
                weather.post(() -> {
                    if (city.getSelectedItemPosition() == i)
                        weather.setText(settings.getString("forecast"+i, "Open-Meteo forecast unavailable"));
                });
            });
        }));
        motion.setOnItemSelectedListener(selection(i -> settings.edit().putInt("motion", i).apply()));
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

    private static String[] options(SharedPreferences p) {
        if (!p.contains("latitude")) return cities;
        String[] labels = java.util.Arrays.copyOf(cities,cities.length+1);
        labels[cities.length] = "Device location · last fix";
        return labels;
    }

    private static void locate(Activity ctx, Spinner city, TextView weather) {
        LocationManager manager = ctx.getSystemService(LocationManager.class);
        Handler handler = new Handler(Looper.getMainLooper());
        weather.setText("Finding your location…");
        class Fix implements LocationListener, Runnable {
            boolean done;
            public void run() {
                if (done) return;
                done = true;
                manager.removeUpdates(this);
                weather.setText("Location unavailable. Choose a city or retry.");
            }
            public void onLocationChanged(Location location) {
                if (done) return;
                done = true;
                handler.removeCallbacks(this);
                manager.removeUpdates(this);
                if (!city.isAttachedToWindow()) return;
                SharedPreferences p = prefs(ctx);
                p.edit().putFloat("latitude", Math.round(location.getLatitude()*10)/10f)
                        .putFloat("longitude", Math.round(location.getLongitude()*10)/10f)
                        .putInt("city",cities.length).remove("updated"+cities.length)
                        .remove("forecast"+cities.length).apply();
                city.setAdapter(new ArrayAdapter<>(city.getContext(),android.R.layout.simple_spinner_dropdown_item,options(p)));
                city.setSelection(cities.length);
            }
            public void onProviderEnabled(String provider) {}
            public void onProviderDisabled(String provider) {}
            public void onStatusChanged(String provider,int status,Bundle extras) {}
        }
        Fix fix = new Fix();
        handler.postDelayed(fix,20000);
        for (String provider : new String[]{"fused","gps","network"}) {
            try {
                if (manager.isProviderEnabled(provider)) manager.requestLocationUpdates(provider,0,0,fix);
            } catch (SecurityException | IllegalArgumentException ignored) { }
        }
    }

    private static Spinner choice(LinearLayout parent, String[] items, int index) {
        Spinner spinner = new Spinner(new android.view.ContextThemeWrapper(parent.getContext(), android.R.style.Theme_Material));
        spinner.setAdapter(new ArrayAdapter<>(spinner.getContext(), android.R.layout.simple_spinner_dropdown_item, items));
        spinner.setSelection(index);
        parent.addView(spinner);
        return spinner;
    }

    private static AdapterView.OnItemSelectedListener selection(java.util.function.IntConsumer callback) {
        return new AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(AdapterView<?> view) {}
            public void onItemSelected(AdapterView<?> view, android.view.View row, int index, long id) {
                callback.accept(index);
            }
        };
    }

    private static byte[] download(String url, int limit) throws IOException {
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
        updateMap(ctx, "clouds.jpg", 10800000, "https://clouds.matteason.co.uk/images/4096x2048/clouds.jpg");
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
