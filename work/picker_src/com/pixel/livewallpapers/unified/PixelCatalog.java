package com.pixel.livewallpapers.unified;

import android.app.WallpaperInfo;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.service.wallpaper.WallpaperService;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class PixelCatalog {

    public enum Generation {
        PIXEL_1(1, "Pixel 1", "2016 • Live Earth & Horizons", 0xFF8AB4F8),
        PIXEL_2(2, "Pixel 2", "2017 • Living Universe", 0xFFF28B82),
        PIXEL_3(3, "Pixel 3", "2018 • Come Alive", 0xFFF6AEA9),
        PIXEL_4(4, "Pixel 4", "2019 • Motion & Doodle", 0xFFFAD285),
        PIXEL_5(5, "Pixel 5", "2020 • Moving Shadows & Rhythm", 0xFF81C995),
        PIXEL_6(6, "Pixel 6", "2021 • Material You & Play", 0xFFD7AEFB);

        public final int number;
        public final String title;
        public final String tagline;
        public final int accentColor;

        Generation(int number, String title, String tagline, int accentColor) {
            this.number = number;
            this.title = title;
            this.tagline = tagline;
            this.accentColor = accentColor;
        }
    }

    public static final class WallpaperEntry {
        public final WallpaperInfo info;
        public final Generation generation;
        public final String label;
        public final String author;
        public final String description;
        public final Uri sliceUri;
        public final boolean supportsLocation;

        public WallpaperEntry(
                WallpaperInfo info,
                Generation generation,
                String label,
                String author,
                String description,
                Uri sliceUri,
                boolean supportsLocation) {
            this.info = info;
            this.generation = generation;
            this.label = label;
            this.author = author;
            this.description = description;
            this.sliceUri = sliceUri;
            this.supportsLocation = supportsLocation;
        }

        public String getServiceName() {
            return info.getServiceName();
        }
    }

    private PixelCatalog() {}

    public static List<WallpaperEntry> loadCatalog(Context context) {
        PackageManager pm = context.getPackageManager();
        Intent query = new Intent(WallpaperService.SERVICE_INTERFACE);
        query.setPackage(context.getPackageName());
        List<ResolveInfo> resolved = pm.queryIntentServices(query, PackageManager.GET_META_DATA);

        List<WallpaperEntry> entries = new ArrayList<>();
        for (ResolveInfo ri : resolved) {
            String svcName = ri.serviceInfo != null ? ri.serviceInfo.name : "";
            if (svcName.contains("FeatureDeletionService")) {
                continue;
            }
            try {
                WallpaperInfo wi = new WallpaperInfo(context, ri);
                CharSequence lbl = wi.loadLabel(pm);
                String label = lbl != null ? lbl.toString().trim() : svcName;
                String author = "";
                try {
                    CharSequence au = wi.loadAuthor(pm);
                    if (au != null) author = au.toString().trim();
                } catch (Exception ignored) {}
                String desc = "";
                try {
                    CharSequence ds = wi.loadDescription(pm);
                    if (ds != null) desc = ds.toString().trim();
                } catch (Exception ignored) {}

                Uri sliceUri = wi.getSettingsSliceUri();
                Generation gen = classifyGeneration(svcName);
                boolean hasLocation = isLocationAware(svcName);

                entries.add(new WallpaperEntry(wi, gen, label, author, desc, sliceUri, hasLocation));
            } catch (Exception ignored) {}
        }

        Collections.sort(entries, new Comparator<WallpaperEntry>() {
            @Override
            public int compare(WallpaperEntry a, WallpaperEntry b) {
                int g = Integer.compare(a.generation.number, b.generation.number);
                if (g != 0) return g;
                return a.label.compareToIgnoreCase(b.label);
            }
        });
        return entries;
    }

    public static Map<Generation, List<WallpaperEntry>> groupByGeneration(List<WallpaperEntry> list) {
        Map<Generation, List<WallpaperEntry>> map = new LinkedHashMap<>();
        for (Generation g : Generation.values()) {
            map.put(g, new ArrayList<WallpaperEntry>());
        }
        for (WallpaperEntry e : list) {
            map.get(e.generation).add(e);
        }
        return map;
    }

    private static Generation classifyGeneration(String cn) {
        if (cn.contains("Whitehaven") || cn.contains("Kent") || cn.contains("HalfDome")
                || cn.contains("SunsetOnBattery") || cn.contains("Moab")
                || cn.contains("Togo") || cn.contains("Pantheon")
                || cn.contains("EarthOrbit")) {
            return Generation.PIXEL_1;
        }
        if (cn.contains("Canyons") || cn.contains("MarsWallpaper") || cn.contains("Windy")
                || cn.contains("Honolulu") || cn.contains("Vesuvius") || cn.contains("Lagos")
                || cn.contains("Uyuni") || cn.contains("MonumentValley")) {
            return Generation.PIXEL_2;
        }
        if (cn.contains("SoundViz") || cn.contains("Delight") || cn.contains("Tactile")
                || cn.contains("Miniman") || cn.contains("SurfAndTurf")
                || cn.contains("SanFrancisco") || cn.contains("NewYork")
                || cn.contains("EarthWallpaper") || cn.contains("MoonWallpaper")
                || cn.contains("PlutoWallpaper") || cn.contains("Fiji")
                || cn.contains("Mexico") || cn.contains("Utah")
                || cn.contains("Switzerland") || cn.contains("Imprint")) {
            return Generation.PIXEL_3;
        }
        if (cn.contains("wallpapers19") || cn.contains("Pokemon")) {
            return Generation.PIXEL_4;
        }
        if (cn.contains("wallpapers20") || cn.contains("Sundial")
                || cn.contains("Stack") || cn.contains("Conveyor")) {
            return Generation.PIXEL_5;
        }
        return Generation.PIXEL_6;
    }

    private static boolean isLocationAware(String cn) {
        return cn.contains("Earth") || cn.contains("Windy")
                || cn.contains("Compass") || cn.contains("Sights")
                || cn.contains("Sundial") || cn.contains("Togo")
                || cn.contains("HalfDome") || cn.contains("Whitehaven")
                || cn.contains("Honolulu") || cn.contains("Lagos")
                || cn.contains("Vesuvius") || cn.contains("Uyuni")
                || cn.contains("MonumentValley") || cn.contains("Switzerland")
                || cn.contains("Uluru") || cn.contains("Arabia");
    }
}
