package com.pixel.livewallpapers.unified;

import android.content.Context;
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
        Spinner city = choice(body, cities, settings.getInt("city", 0));
        Spinner motion = choice(body, new String[]{"Your Location", "Orbit · 10 min", "Orbit · 20 min", "Orbit · 60 min"}, settings.getInt("motion", 0));
        body.addView(weather);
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
                String url = "https://api.open-meteo.com/v1/forecast?latitude="+lat[i]+"&longitude="+lon[i]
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
        File file = new File(ctx.getFilesDir(), "clouds.jpg");
        if (now - file.lastModified() < 10800000) return;
        try {
            byte[] image = download("https://clouds.matteason.co.uk/images/2048x1024/clouds.jpg", 4000000);
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(image, 0, image.length, options);
            if (options.outWidth != Globe.WIDTH || options.outHeight != Globe.HEIGHT) return;
            File temp = new File(ctx.getFilesDir(), "clouds.tmp");
            try (FileOutputStream out = new FileOutputStream(temp)) { out.write(image); }
            if (temp.renameTo(file)) prefs.edit().putLong("clouds", now).apply();
        } catch (IOException e) { android.util.Log.w("Earth", "Cloud refresh failed", e); }
    }
}
