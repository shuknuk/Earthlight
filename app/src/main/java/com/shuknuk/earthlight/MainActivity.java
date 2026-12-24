package com.shuknuk.earthlight;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.drawable.*;
import android.location.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.text.DateFormat;
import java.util.Date;
import static android.view.ViewGroup.LayoutParams.*;
import static com.shuknuk.earthlight.EarthControls.*;

public final class MainActivity extends Activity {
    private static final int WHITE=0xfff3f7ff, MUTED=0xffaab6ca, BLUE=0xffb1dcff,
        DARK=0xff071a2c, SURFACE=0xec151c27;
    private FrameLayout root;
    private LinearLayout header, bottom;
    private ScrollView sheet;
    private EarthPreview preview;
    private SharedPreferences settings;
    private TextView cityLabel, clockLabel, forecast, sky, time, live, motion, lock, aod;
    private final TextView[] tabs=new TextView[3];
    private SeekBar scrub;
    private int mode, simulated=-1;
    private boolean studio, immersive;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private LocationListener locating;
    private final SharedPreferences.OnSharedPreferenceChangeListener changed=(p,key)->{
        updateLabels();
        preview.refresh();
    };
    private final Runnable minute=new Runnable() {
        public void run() {
            updateLabels();
            if (SystemClock.elapsedRealtime()-lastRefresh>=600000) refreshData();
            handler.postDelayed(this,60000);
        }
    };

    private int dp(int n) { return Math.round(n*getResources().getDisplayMetrics().density); }
    private GradientDrawable pill(int color,int radius) {
        GradientDrawable g=new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }
    private LinearLayout line(boolean vertical) {
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(vertical?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    private TextView label(String s,int size,int color) {
        TextView v=new TextView(this);
        v.setText(s);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }
    private TextView button(String s,int size,int color,Runnable f) {
        TextView v=label(s,size,color);
        v.setGravity(Gravity.CENTER);
        v.setTypeface(android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL));
        v.setOnClickListener(view->f.run());
        v.setFocusable(true);
        return v;
    }
    private Drawable icon(int id,int tint,int size) {
        Drawable d=getDrawable(id).mutate();
        d.setTint(tint);
        d.setBounds(0,0,dp(size),dp(size));
        return d;
    }
    private void startIcon(TextView v,int id,int tint) {
        v.setCompoundDrawablePadding(dp(8));
        v.setCompoundDrawables(icon(id,tint,20),null,null,null);
    }
    private LinearLayout.LayoutParams weight(int height) {
        return new LinearLayout.LayoutParams(0,dp(height),1);
    }
    private void spacer(LinearLayout l,int height) { l.addView(new View(this),1,dp(height)); }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        settings=prefs(this);
        root=new FrameLayout(this);
        root.setBackgroundColor(0xff000000);
        preview=new EarthPreview(this);
        preview.setOnClickListener(v->{ if(!studio) hideControls(!immersive); });
        root.addView(preview,MATCH_PARENT,MATCH_PARENT);
        header=line(false);
        header.setPadding(dp(21),0,dp(21),0);
        TextView title=label("Earthlight",24,WHITE);
        title.setLetterSpacing(-.035f);
        title.setCompoundDrawables(iconMark(),null,null,null);
        title.setCompoundDrawablePadding(dp(9));
        header.addView(title,weight(56));
        TextView edit=button("Studio",15,WHITE,()->openStudio(true));
        startIcon(edit,R.drawable.studio,BLUE);
        edit.setBackground(pill(SURFACE,25));
        edit.setPadding(dp(17),0,dp(17),0);
        header.addView(edit,WRAP_CONTENT,dp(46));
        root.addView(header,new FrameLayout.LayoutParams(MATCH_PARENT,dp(76),Gravity.TOP));

        bottom=line(true);
        bottom.setPadding(dp(22),dp(24),dp(22),dp(12));
        bottom.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0x00000000,0xc0000000,0xff000000}));
        LinearLayout place=line(false);
        LinearLayout titleBlock=line(true);
        cityLabel=label("",26,WHITE);
        cityLabel.setLetterSpacing(-.03f);
        cityLabel.setCompoundDrawables(null,null,icon(R.drawable.chevron,BLUE,19),null);
        cityLabel.setCompoundDrawablePadding(dp(7));
        titleBlock.addView(cityLabel,WRAP_CONTENT,WRAP_CONTENT);
        clockLabel=label("",13,MUTED);
        titleBlock.addView(clockLabel);
        titleBlock.setOnClickListener(v->chooseCity());
        titleBlock.setFocusable(true);
        place.addView(titleBlock,weight(72));
        TextView play=button("Unlock",14,BLUE,()->{
            select(1);
            preview.playUnlock(()->select(0));
        });
        startIcon(play,R.drawable.play,BLUE);
        play.setContentDescription("Play unlock transition");
        play.setPadding(dp(10),0,dp(6),0);
        place.addView(play,WRAP_CONTENT,dp(48));
        bottom.addView(place);
        spacer(bottom,10);
        LinearLayout strip=line(false);
        strip.setPadding(dp(4),dp(4),dp(4),dp(4));
        strip.setBackground(pill(SURFACE,30));
        String[] names={"Home","Lock","AOD"};
        for(int i=0;i<3;i++) {
            int tab=i;
            tabs[i]=button(names[i],15,WHITE,()->select(tab));
            strip.addView(tabs[i],weight(43));
        }
        bottom.addView(strip);
        spacer(bottom,14);
        TextView apply=button("Set wallpaper",17,DARK,this::applyWallpaper);
        apply.setBackground(pill(BLUE,32));
        bottom.addView(apply,MATCH_PARENT,dp(56));
        root.addView(bottom,new FrameLayout.LayoutParams(MATCH_PARENT,WRAP_CONTENT,Gravity.BOTTOM));
        buildStudio();
        root.setOnApplyWindowInsetsListener((v,in)->{
            int top=in.getSystemWindowInsetTop(), foot=in.getSystemWindowInsetBottom();
            ((FrameLayout.LayoutParams)header.getLayoutParams()).topMargin=top;
            bottom.setPadding(dp(22),dp(24),dp(22),foot+dp(12));
            sheet.setPadding(0,0,0,foot);
            header.requestLayout();
            return in;
        });
        setContentView(root);
        root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(r-l!=or-ol || b-t!=ob-ot) layoutPreview();
        });
        if(Build.VERSION.SDK_INT>=33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
            android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::back);
        settings.registerOnSharedPreferenceChangeListener(changed);
        select(state==null?0:state.getInt("mode"));
        if (state!=null) {
            simulated=state.getInt("minute",-1);
            preview.previewMinute(simulated);
            if (state.getBoolean("studio")) openStudio(true);
        }
        refreshData();
    }

    private Drawable iconMark() {
        Drawable d=getDrawable(R.drawable.mark);
        d.setBounds(0,0,dp(33),dp(33));
        return d;
    }
    private void select(int tab) {
        mode=tab;
        for(int i=0;i<tabs.length;i++) {
            tabs[i].setSelected(i==tab);
            tabs[i].setTextColor(i==tab?WHITE:MUTED);
            tabs[i].setBackground(pill(i==tab?0xff344358:0,25));
        }
        preview.show(tab);
    }
    private void applyWallpaper() {
        if (simulated>=0) resetTime();
        select(0);
        try {
            startActivity(new Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                    new ComponentName(this,MarvelousEarth.class)));
        } catch(ActivityNotFoundException | SecurityException e) {
            try { startActivity(new Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)); }
            catch(ActivityNotFoundException | SecurityException ignored) { toast("Open Live wallpapers in Settings and choose Earthlight."); }
        }
    }
    private void hideControls(boolean hide) {
        immersive=hide;
        header.setVisibility(hide?View.GONE:View.VISIBLE);
        bottom.setVisibility(hide?View.GONE:View.VISIBLE);
        layoutPreview();
    }
    private void layoutPreview() {
        int h=root.getHeight(), w=root.getWidth();
        if(h==0) return;
        FrameLayout.LayoutParams f=(FrameLayout.LayoutParams)preview.getLayoutParams();
        int panel=(int)(h*.56);
        if(studio) {
            sheet.getLayoutParams().height=panel;
            sheet.requestLayout();
        }
        f.gravity=Gravity.TOP;
        f.height=studio?h-panel:immersive?h:h-Math.min(h/6,dp(124));
        preview.setLayoutParams(f);
        boolean compact=w>h;
        header.setVisibility(studio||immersive?View.GONE:View.VISIBLE);
        if(compact&&!studio&&!immersive) {
            f.width=w/2;
            f.height=h;
            bottom.getLayoutParams().width=w/2;
            ((FrameLayout.LayoutParams)bottom.getLayoutParams()).gravity=Gravity.END|Gravity.CENTER_VERTICAL;
        } else {
            f.width=MATCH_PARENT;
            bottom.getLayoutParams().width=MATCH_PARENT;
            ((FrameLayout.LayoutParams)bottom.getLayoutParams()).gravity=Gravity.BOTTOM;
        }
        bottom.requestLayout();
    }

    private void openStudio(boolean open) {
        studio=open;
        header.setVisibility(open?View.GONE:View.VISIBLE);
        bottom.setVisibility(open?View.GONE:View.VISIBLE);
        sheet.setVisibility(open?View.VISIBLE:View.GONE);
        if(open) {
            sheet.scrollTo(0,0);
            sheet.setTranslationY(dp(40));
            sheet.animate().translationY(0).setDuration(230).start();
        }
        layoutPreview();
    }

    private TextView option(LinearLayout parent,String name,Runnable click) {
        LinearLayout row=line(false);
        row.addView(label(name,16,WHITE),weight(52));
        TextView value=label("",15,BLUE);
        value.setCompoundDrawables(null,null,icon(R.drawable.chevron,MUTED,16),null);
        value.setCompoundDrawablePadding(dp(6));
        row.addView(value,WRAP_CONTENT,dp(52));
        row.setOnClickListener(v->click.run());
        row.setFocusable(true);
        parent.addView(row);
        parent.addView(divider(),MATCH_PARENT,1);
        return value;
    }
    private View divider() {
        View v=new View(this);
        v.setBackgroundColor(0x24ffffff);
        return v;
    }
    private final String[] motionNames={"Your location","Orbit · 10 min","Orbit · 20 min","Orbit · 60 min"};
    private final String[] lockNames={"Full Earth","AOD outline","First light"};
    private final String[] aodNames={"Classic halo","Solar crescent","Living Earth"};

    private void buildStudio() {
        sheet=new ScrollView(this);
        sheet.setVisibility(View.GONE);
        sheet.setBackground(pill(0xff101620,28));
        LinearLayout body=line(true);
        body.setPadding(dp(23),dp(12),dp(23),dp(24));
        sheet.addView(body);
        LinearLayout bar=line(false);
        bar.addView(label("Studio",24,WHITE),weight(50));
        bar.addView(button("Done",16,BLUE,()->openStudio(false)),dp(60),dp(48));
        body.addView(bar);
        LinearLayout times=line(false);
        time=label("",15,WHITE);
        times.addView(time,weight(44));
        live=button("Live",14,BLUE,this::resetTime);
        times.addView(live,dp(60),dp(44));
        body.addView(times);
        scrub=new SeekBar(this);
        scrub.setMax(1439);
        scrub.setContentDescription("Preview time on this phone");
        scrub.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar,int value,boolean user) {
                if(!user) return;
                simulated=value;
                if(mode!=0) select(0);
                preview.previewMinute(value);
                updateClock();
            }
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {}
        });
        body.addView(scrub,MATCH_PARENT,dp(40));
        body.addView(label("Preview only. Your wallpaper follows the real sky.",13,MUTED));
        spacer(body,12);
        motion=option(body,"Motion",()->pick("Motion",motionNames,"motion",0));
        lock=option(body,"Lock screen",()->pick("Lock screen",lockNames,"lock_style",1));
        aod=option(body,"Always-on display",()->pick("Always-on display",aodNames,"aod_style",2));
        Switch lights=new Switch(this);
        lights.setText("Aurora");
        lights.setTextColor(WHITE);
        lights.setTextSize(16);
        lights.setChecked(settings.getBoolean("aurora",true));
        lights.setOnCheckedChangeListener((v,on)->{
            settings.edit().putBoolean("aurora",on).apply();
            select(0);
            if(on) refreshData();
        });
        body.addView(lights,MATCH_PARENT,dp(54));
        body.addView(divider(),MATCH_PARENT,1);
        spacer(body,16);
        forecast=label("",14,WHITE);
        sky=label("",13,MUTED);
        body.addView(forecast);
        spacer(body,12);
        body.addView(sky);
        spacer(body,8);
        TextView info=button("Data sources & privacy",14,BLUE,this::credits);
        body.addView(info,WRAP_CONTENT,dp(48));
        root.addView(sheet,new FrameLayout.LayoutParams(MATCH_PARENT,dp(400),Gravity.BOTTOM));
    }

    private void credits() {
        String credit;
        try(java.io.InputStream in=getAssets().open("marvelous/CREDITS.txt");
            java.util.Scanner scanner=new java.util.Scanner(in,"UTF-8")) {
            credit=scanner.useDelimiter("\\A").next();
        } catch(java.io.IOException e) { credit="See the Earthlight repository for full credits."; }
        new AlertDialog.Builder(this).setTitle("Earthlight  2.0.0")
            .setMessage("Choose a city or request one approximate location fix. Device coordinates are rounded to 0.1° and saved locally. Open-Meteo receives the selected coordinates for forecasts. There is no continuous location tracking.\n\nClouds use EUMETView infrared imagery with a bundled fallback. Lightning illustrates NOAA regional density. Aurora uses NOAA forecasts.\n\n"+getString(R.string.earth_credit)+"\n\n"+credit)
            .setPositiveButton("Close",null).show();
    }

    private void pick(String name,String[] names,String key,int tab) {
        int index=tab==1?lockStyle(settings):tab==2?aodStyle(settings):settings.getInt(key,0);
        new AlertDialog.Builder(this).setTitle(name).setSingleChoiceItems(names,index,(d,i)->{
            settings.edit().putInt(key,i).apply();
            select(tab);
            d.dismiss();
        }).show();
    }
    private void chooseCity() {
        String[] items=java.util.Arrays.copyOf(cities,cities.length+1);
        items[cities.length]="Use device location";
        new AlertDialog.Builder(this).setTitle("View from")
            .setSingleChoiceItems(items,settings.getInt("city",0),(d,i)->{
                d.dismiss();
                if(i<cities.length) choose(i);
                else if(checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED) locate();
                else new AlertDialog.Builder(this).setTitle("Use approximate location?")
                    .setMessage("Earthlight takes one fix and saves it rounded to 0.1°. Open-Meteo receives the rounded coordinates for weather.")
                    .setPositiveButton("Continue",(dialog,which)->requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION},901))
                    .setNegativeButton("Cancel",null).show();
            }).show();
    }
    private void choose(int city) {
        stopLocation();
        settings.edit().putInt("city",city).apply();
        select(0);
        refreshData();
    }

    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results) {
        super.onRequestPermissionsResult(code,permissions,results);
        if(code!=901) return;
        if(results.length>0 && results[0]==PackageManager.PERMISSION_GRANTED) locate();
        else toast("Location is optional. You can still choose a city.");
    }
    private final Runnable timeout=()->{stopLocation();toast("No location fix. Try again or choose a city.");};
    private void stopLocation() {
        handler.removeCallbacks(timeout);
        if(locating!=null) getSystemService(LocationManager.class).removeUpdates(locating);
        locating=null;
    }
    private void locate() {
        stopLocation();
        LocationManager manager=getSystemService(LocationManager.class);
        locating=new LocationListener() {
            public void onLocationChanged(Location fix) {
                if(locating!=this) return;
                stopLocation();
                String suffix=""+cities.length;
                settings.edit().putFloat("latitude",Math.round(fix.getLatitude()*10)/10f)
                    .putFloat("longitude",Math.round(fix.getLongitude()*10)/10f)
                    .remove("forecast"+suffix).remove("updated"+suffix).apply();
                choose(cities.length);
            }
            public void onProviderEnabled(String provider) {}
            public void onProviderDisabled(String provider) {}
            public void onStatusChanged(String provider,int status,Bundle extras) {}
        };
        toast("Finding approximate location…");
        handler.postDelayed(timeout,20000);
        for(String provider:new String[]{"fused","network"}) {
            try {
                if(manager.isProviderEnabled(provider)) manager.requestLocationUpdates(provider,0,0,locating);
            } catch(SecurityException | IllegalArgumentException ignored) {}
        }
    }
    private long lastRefresh;
    private void refreshData() {
        lastRefresh=SystemClock.elapsedRealtime();
        Context app=getApplicationContext();
        int index=settings.getInt("city",0);
        network.execute(()->refresh(app,index));
    }
    private void resetTime() {
        simulated=-1;
        preview.previewMinute(-1);
        updateClock();
    }
    private void updateClock() {
        LocalTime t=simulated<0?LocalTime.now():LocalTime.of(simulated/60,simulated%60);
        String value=t.format(DateTimeFormatter.ofPattern("HH:mm"));
        if(simulated<0) scrub.setProgress(t.getHour()*60+t.getMinute());
        clockLabel.setText((simulated<0?"Live":"Preview")+"  ·  "+value+"  ·  Phone time");
        time.setText("Preview time    "+value);
        live.setText(simulated<0?"● Live":"Reset");
    }
    private void updateLabels() {
        int i=settings.getInt("city",0);
        cityLabel.setText(i<cities.length?cities[i]:"Device location");
        motion.setText(motionNames[settings.getInt("motion",0)]);
        lock.setText(lockNames[lockStyle(settings)]);
        aod.setText(aodNames[aodStyle(settings)]);
        forecast.setText(settings.getString("forecast"+i,"Open-Meteo · No cached forecast"));
        long clouds=settings.getLong("irTime",0), aurora=settings.getLong("ovationForecast",0);
        DateFormat fmt=DateFormat.getDateTimeInstance(3,3);
        sky.setText("Clouds  ·  "+(clouds==0?"Bundled map":"EUMETSAT  "+fmt.format(new Date(clouds)))+
            "\nAurora  ·  "+(!settings.getBoolean("aurora",true)?"Off":EarthField.valid(aurora,System.currentTimeMillis())?"NOAA  "+fmt.format(new Date(aurora)):"No current forecast"));
        updateClock();
    }
    private void toast(String text) { Toast.makeText(this,text,Toast.LENGTH_SHORT).show(); }
    private void back() {
        if(studio) openStudio(false);
        else if(immersive) hideControls(false);
        else if(simulated>=0) resetTime();
        else finish();
    }
    // Android 13+ uses the dispatcher registered in onCreate. API 29–32 use this fallback.
    @android.annotation.SuppressLint("GestureBackNavigation")
    @Override public void onBackPressed() { back(); }
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("mode",mode);
        state.putInt("minute",simulated);
        state.putBoolean("studio",studio);
    }
    @Override protected void onStart() {
        super.onStart();
        minute.run();
    }
    @Override protected void onStop() {
        handler.removeCallbacks(minute);
        stopLocation();
        super.onStop();
    }
    @Override protected void onDestroy() {
        settings.unregisterOnSharedPreferenceChangeListener(changed);
        super.onDestroy();
    }
}
