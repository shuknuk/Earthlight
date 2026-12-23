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
import android.view.Gravity;
import android.view.View;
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

    private static TextView label(Context c,String name,int color,int size) {
        TextView t=new TextView(c);
        t.setText(name); t.setTextColor(color); t.setTextSize(size);
        return t;
    }

    private static LinearLayout row(LinearLayout parent,int height) {
        LinearLayout r=new LinearLayout(parent.getContext());
        r.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(r,-1,ThemePalette.dp(parent.getContext(),height));
        return r;
    }

    private static TextView action(Context c,String text,int color,Runnable click) {
        TextView t=label(c,text,color,14);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t.setOnClickListener(v->click.run());
        return t;
    }

    static void add(LinearLayout card,ThemePalette palette,boolean active,Runnable close,Runnable apply,
                    Runnable chooser,Runnable google) {
        Context ctx=card.getContext();
        SharedPreferences settings=prefs(ctx);
        int pad=ThemePalette.dp(ctx,16), gap=ThemePalette.dp(ctx,8);
        int ink=palette.textPrimary,accent=palette.primary,muted=palette.textSecondary;
        card.setPadding(pad,gap,pad,pad);
        LinearLayout header=row(card,48);
        TextView title=label(ctx,"Marvelous Earth",ink,19);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        TextView done=action(ctx,"Done",accent,close);


        FrameLayout stage=new FrameLayout(ctx);
        stage.setBackgroundColor(0xff000000);
        ThemePalette.clipRounded(stage,pad);
        int height=Math.min(ThemePalette.dp(ctx,344),(int)(ctx.getResources().getDisplayMetrics().heightPixels*.38f));
        card.addView(stage,-1,height);
        EarthPreview preview=new EarthPreview(ctx);
        stage.addView(preview,-1,-1);
        TextView fit=label(ctx,"Fit",accent,14);
        fit.setGravity(Gravity.CENTER);
        fit.setContentDescription("Switch between filled and full screen preview");
        fit.setBackground(ThemePalette.roundedRect(0xb3263142,pad));
        fit.setOnClickListener(v->{
            boolean full=!v.isSelected();
            v.setSelected(full); preview.fit(full); fit.setText(full?"Fill":"Fit");
        });
        header.addView(fit,pad*3,ThemePalette.dp(ctx,36));
        header.addView(done,ThemePalette.dp(ctx,56),-1);
        LinearLayout tabs=row(card,52);
        TextView[] tab=new TextView[3];
        java.util.function.IntConsumer select=index->{
            for(int i=0;i<tab.length;i++) {
                tab[i].setSelected(i==index);
                tab[i].setTextColor(i==index?palette.onPrimary:ink);
                tab[i].setBackground(ThemePalette.roundedRect(i==index?accent:palette.surfaceElevated,pad*2));
            }
            preview.show(index);
        };
        for(int i=0;i<tab.length;i++) {
            final int at=i;
            tab[i]=action(ctx,new String[]{"Home","Lock","AOD"}[i],ink,()->select.accept(at));
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,ThemePalette.dp(ctx,40),1);
            if(i!=0) params.leftMargin=gap;
            tabs.addView(tab[i],params);
        }
        select.accept(0);
        ScrollView scroll=new ScrollView(ctx);
        card.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout body=new LinearLayout(ctx);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.setVerticalScrollBarEnabled(true);
        scroll.addView(body);

        LinearLayout place=row(body,52);
        Spinner city=choice(place,options(settings),settings.getInt("city",0));
        city.setContentDescription("Earth location");
        TextView locate=label(ctx,"Use device",accent,14);
        locate.setGravity(Gravity.CENTER);
        locate.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        if(active) {
            TextView hint=label(ctx,"Changes apply live",accent,12);
            hint.setGravity(Gravity.CENTER);
            card.addView(hint,-1,ThemePalette.dp(ctx,22));
        }
        locate.setContentDescription("Use device location once");
        place.addView(locate,pad*6,-1);
        LinearLayout orbit=row(body,50);
        orbit.addView(label(ctx,"Motion",muted,14),pad*5,-2);
        Spinner motion=choice(orbit,new String[]{"Your Location","Orbit · 10 min","Orbit · 20 min","Orbit · 60 min"},settings.getInt("motion",0));
        LinearLayout aod=row(body,50);
        aod.addView(label(ctx,"AOD style",muted,14),pad*5,-2);
        Spinner style=choice(aod,new String[]{"Classic Halo","Solar Crescent","Living Earth"},aodStyle(settings));
        LinearLayout lock=row(body,50);
        lock.addView(label(ctx,"Lock style",muted,14),pad*5,-2);
        Spinner lockChoice=choice(lock,new String[]{"Full Earth","AOD outline","First light"},lockStyle(settings));
        lockChoice.setOnItemSelectedListener(selection(i->{
            if(lockStyle(settings)==i) return;
            settings.edit().putInt("lock_style",i).apply();
            select.accept(1);
        }));
        LinearLayout effects=row(body,50);
        Switch lights=new Switch(ctx);
        lights.setText("Aurora  ");
        lights.setTextSize(15);
        lights.setTextColor(ink);
        int[][] states={{android.R.attr.state_checked},{}};
        lights.setThumbTintList(new android.content.res.ColorStateList(states,new int[]{accent,muted}));
        lights.setTrackTintList(new android.content.res.ColorStateList(states,new int[]{0xff526684,0xff535962}));
        lights.setChecked(settings.getBoolean("aurora",true));
        lights.setOnCheckedChangeListener((button,on)->{
            settings.edit().putBoolean("aurora",on).apply();
            select.accept(0);
            if(on) network.execute(()->EarthAtmosphere.refresh(ctx.getApplicationContext()));
        });
        effects.addView(lights,new LinearLayout.LayoutParams(0,-1,1));
        TextView play=action(ctx,"Play unlock",accent,()->{
            select.accept(1);
            preview.playUnlock(()->select.accept(0));
        });
        effects.addView(play,new LinearLayout.LayoutParams(0,-1,1));
        TextView weather=label(ctx,"",ink,13);
        TextView sky=label(ctx,"",muted,13);
        weather.setPadding(0,gap,0,gap);
        body.addView(weather); body.addView(sky);
        TextView credit=label(ctx,"Natural Earth · NASA Earth Observatory · SRTM15+ via GMT · NOAA nowCOAST · Contains modified EUMETSAT data · EUMETView & Live Cloud Maps",muted,12);
        credit.setPadding(0,gap,0,pad);
        body.addView(credit);
        LinearLayout alternatives=row(body,48);
        alternatives.addView(action(ctx,"System chooser",accent,chooser),new LinearLayout.LayoutParams(0,-1,1));
        alternatives.addView(action(ctx,"Google Wallpapers",accent,google),new LinearLayout.LayoutParams(0,-1,1));

        Runnable update=()->{
            long now=System.currentTimeMillis();
            long forecast=settings.getLong("ovationForecast",0);
            long clouds=settings.getLong("irTime",0);
            DateFormat fmt=DateFormat.getDateTimeInstance(3,3);
            String aurora=!settings.getBoolean("aurora",true)?"off":EarthField.valid(forecast,now)?"forecast for "+fmt.format(new Date(forecast)):"no current forecast";
            String source=clouds==0?"bundled map":"IR · "+fmt.format(new Date(clouds));
            boolean pair=clouds>0 && settings.getLong("flowFrame",0)>0 && now-clouds<12*3600000L;
            if (clouds>0 && now-clouds>=12*3600000L) source+=" (cached)";
            sky.setText("NOAA OVATION · "+aurora+"\nClouds · "+source+"\n"+(pair?"Motion estimated from two IR frames":"Illustrative drift · awaiting a fresh pair"));
        };
        update.run();
        SharedPreferences.OnSharedPreferenceChangeListener observer=(p,key)->{
            update.run();
            preview.refresh();
        };
        Runnable status=new Runnable() {
            public void run() {
                if (!card.isAttachedToWindow()) return;
                if (card.isShown() && card.getWindowVisibility()==View.VISIBLE) {
                    update.run();
                    network.execute(()->EarthAtmosphere.refresh(ctx.getApplicationContext()));
                }
                card.postDelayed(this,60000);
            }
        };
        card.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){settings.registerOnSharedPreferenceChangeListener(observer); card.postDelayed(status,60000);}
            public void onViewDetachedFromWindow(View v){settings.unregisterOnSharedPreferenceChangeListener(observer); card.removeCallbacks(status);}
        });
        locate.setOnClickListener(v->{
            MainActivity activity=(MainActivity)ctx;
            Runnable start=()->{if(city.isAttachedToWindow()) locate(activity,city,weather);};
            if(ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED) start.run();
            else {
                activity.earthPermission=start;
                activity.requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},901);
            }
        });
        city.setOnItemSelectedListener(selection(i->{
            settings.edit().putInt("city",i).apply();
            select.accept(0);
            weather.setText(settings.getString("forecast"+i,"Loading Open-Meteo forecast…"));
            network.execute(()->{
                refresh(ctx.getApplicationContext(),i);
                weather.post(()->{
                    if(city.getSelectedItemPosition()==i) weather.setText(settings.getString("forecast"+i,"Open-Meteo forecast unavailable"));
                });
            });
        }));
        motion.setOnItemSelectedListener(selection(i->{
            if(settings.getInt("motion",0)!=i) select.accept(0);
            settings.edit().putInt("motion",i).apply();
        }));
        style.setOnItemSelectedListener(selection(i->{
            if(aodStyle(settings)!=i) select.accept(2);
            settings.edit().putInt("aod_style",i).apply();
        }));
        TextView footer=action(ctx,active?"Open system preview":"Preview & set wallpaper",palette.onPrimary,apply);
        footer.setBackground(ThemePalette.roundedRect(accent,pad*2));
        LinearLayout.LayoutParams bottom=new LinearLayout.LayoutParams(-1,ThemePalette.dp(ctx,48));
        bottom.topMargin=gap;
        card.addView(footer,bottom);
    }

    static final int FILL_MS=1500, FIRST_LIGHT_ZOOM_MS=3000, DEFAULT_ZOOM_MS=2600;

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

    private static String[] options(SharedPreferences p) {
        if (!p.contains("latitude")) return cities;
        String[] labels = java.util.Arrays.copyOf(cities,cities.length+1);
        labels[cities.length] = "Device location";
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
        parent.addView(spinner,new LinearLayout.LayoutParams(0,-1,1));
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
