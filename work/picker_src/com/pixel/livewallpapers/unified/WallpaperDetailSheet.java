package com.pixel.livewallpapers.unified;

import android.app.WallpaperInfo;
import android.app.WallpaperManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

public class WallpaperDetailSheet extends FrameLayout {

    private final ThemePalette palette;
    private final ThumbnailLoader loader;
    private final Runnable onDismiss;
    private final LinearLayout sheetCard;

    public WallpaperDetailSheet(
            Context context,
            ThemePalette palette,
            ThumbnailLoader loader,
            PixelCatalog.WallpaperEntry entry,
            boolean isActive,
            Runnable onDismiss) {
        super(context);
        this.palette = palette;
        this.loader = loader;
        this.onDismiss = onDismiss;

        setBackgroundColor(0xB8000000);
        setClickable(true);
        setFocusable(true);
        setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                dismiss();
            }
        });

        int sideMargin = ThemePalette.dp(context, 14);
        int topMargin = ThemePalette.dp(context, 48);
        int bottomMargin = ThemePalette.dp(context, 24);

        sheetCard = new LinearLayout(context);
        sheetCard.setOrientation(LinearLayout.VERTICAL);
        sheetCard.setBackground(ThemePalette.roundedRect(
                palette.surface, ThemePalette.dp(context, 28),
                ThemePalette.dp(context, 1), palette.cardBorder));
        sheetCard.setClickable(true);

        LayoutParams sheetLp = new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sheetLp.gravity = Gravity.BOTTOM;
        sheetLp.setMargins(sideMargin, topMargin, sideMargin, bottomMargin);
        addView(sheetCard, sheetLp);

        buildContent(context, entry, isActive);

        // Smooth entrance animation
        setAlpha(0f);
        sheetCard.setTranslationY(ThemePalette.dp(context, 48));
        animate().alpha(1f).setDuration(180).start();
        sheetCard.animate().translationY(0f).setDuration(220).start();
    }

    public void dismiss() {
        animate().alpha(0f).setDuration(150).withEndAction(onDismiss).start();
    }

    private void buildContent(final Context ctx, final PixelCatalog.WallpaperEntry entry, boolean isActive) {
        ScrollView scroll = new ScrollView(ctx);
        scroll.setVerticalScrollBarEnabled(false);

        LinearLayout body = new LinearLayout(ctx);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad = ThemePalette.dp(ctx, 18);
        body.setPadding(pad, ThemePalette.dp(ctx, 14), pad, pad);
        scroll.addView(body);

        // Top drag handle + close row
        LinearLayout topRow = new LinearLayout(ctx);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        body.addView(topRow);

        // Generation Pill + Pixel phone silhouette
        LinearLayout genPill = new LinearLayout(ctx);
        genPill.setOrientation(LinearLayout.HORIZONTAL);
        genPill.setGravity(Gravity.CENTER_VERTICAL);
        genPill.setBackground(ThemePalette.roundedRect(palette.surfaceElevated, ThemePalette.dp(ctx, 99)));
        genPill.setPadding(ThemePalette.dp(ctx, 10), ThemePalette.dp(ctx, 6),
                ThemePalette.dp(ctx, 12), ThemePalette.dp(ctx, 6));

        PixelPhoneBadgeView phoneIcon = new PixelPhoneBadgeView(ctx, entry.generation);
        genPill.addView(phoneIcon, new LinearLayout.LayoutParams(
                ThemePalette.dp(ctx, 20), ThemePalette.dp(ctx, 26)));

        TextView genTxt = new TextView(ctx);
        genTxt.setText(entry.generation.title + " • " + entry.generation.tagline.split("•")[0].trim());
        genTxt.setTextColor(entry.generation.accentColor);
        genTxt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        genTxt.setTypeface(Typeface.DEFAULT_BOLD);
        genTxt.setPadding(ThemePalette.dp(ctx, 6), 0, 0, 0);
        genPill.addView(genTxt);
        topRow.addView(genPill);

        View spacer = new View(ctx);
        topRow.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        TextView closeBtn = new TextView(ctx);
        closeBtn.setText("✕");
        closeBtn.setTextColor(palette.textSecondary);
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setBackground(ThemePalette.roundedRect(palette.surfaceElevated, ThemePalette.dp(ctx, 99)));
        closeBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                dismiss();
            }
        });
        topRow.addView(closeBtn, new LinearLayout.LayoutParams(
                ThemePalette.dp(ctx, 34), ThemePalette.dp(ctx, 34)));

        // Hero Artwork Preview Frame
        FrameLayout artWrap = new FrameLayout(ctx);
        artWrap.setBackground(ThemePalette.roundedRect(0xFF0A0C10, ThemePalette.dp(ctx, 22)));
        ThemePalette.clipRounded(artWrap, ThemePalette.dp(ctx, 22));
        LinearLayout.LayoutParams artLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ThemePalette.dp(ctx, 280));
        artLp.topMargin = ThemePalette.dp(ctx, 14);
        body.addView(artWrap, artLp);

        ImageView artView = new ImageView(ctx);
        artView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        artWrap.addView(artView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        loader.loadFullDrawable(entry.info, artView);

        if (isActive) {
            TextView activeBadge = new TextView(ctx);
            activeBadge.setText("ACTIVE WALLPAPER ✓");
            activeBadge.setTextColor(0xFF062E14);
            activeBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            activeBadge.setTypeface(Typeface.DEFAULT_BOLD);
            activeBadge.setBackground(ThemePalette.roundedRect(0xFF81C995, ThemePalette.dp(ctx, 99)));
            activeBadge.setPadding(ThemePalette.dp(ctx, 10), ThemePalette.dp(ctx, 5),
                    ThemePalette.dp(ctx, 10), ThemePalette.dp(ctx, 5));
            FrameLayout.LayoutParams abLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            abLp.gravity = Gravity.TOP | Gravity.END;
            abLp.setMargins(0, ThemePalette.dp(ctx, 12), ThemePalette.dp(ctx, 12), 0);
            artWrap.addView(activeBadge, abLp);
        }

        // Title & Author
        TextView title = new TextView(ctx);
        title.setText(entry.label);
        title.setTextColor(palette.textPrimary);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(0, ThemePalette.dp(ctx, 14), 0, ThemePalette.dp(ctx, 4));
        body.addView(title);

        if (!entry.author.isEmpty()) {
            TextView author = new TextView(ctx);
            author.setText(entry.author);
            author.setTextColor(entry.generation.accentColor);
            author.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            author.setTypeface(Typeface.DEFAULT_BOLD);
            body.addView(author);
        }

        if (!entry.description.isEmpty()) {
            TextView desc = new TextView(ctx);
            desc.setText(entry.description);
            desc.setTextColor(palette.textSecondary);
            desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            desc.setPadding(0, ThemePalette.dp(ctx, 8), 0, ThemePalette.dp(ctx, 6));
            body.addView(desc);
        }

        // Interactive Slice Controls Container (Doodle themes, DIY mode, Moving Shadows, etc.)
        final LinearLayout controlsBox = new LinearLayout(ctx);
        controlsBox.setOrientation(LinearLayout.VERTICAL);
        body.addView(controlsBox);

        if (entry.sliceUri != null) {
            SliceHelper.loadControls(ctx, entry.sliceUri, new SliceHelper.Callback() {
                @Override
                public void onLoaded(List<SliceHelper.SliceControl> controls) {
                    renderSliceControls(ctx, controlsBox, entry, controls);
                }
            });
        }

        // Action Buttons Row
        LinearLayout btnRow = new LinearLayout(ctx);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        brLp.topMargin = ThemePalette.dp(ctx, 16);
        body.addView(btnRow, brLp);

        if (entry.supportsLocation) {
            Button locBtn = new Button(ctx);
            locBtn.setText("Location");
            locBtn.setAllCaps(false);
            locBtn.setTextColor(palette.textPrimary);
            locBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            locBtn.setTypeface(Typeface.DEFAULT_BOLD);
            locBtn.setBackground(ThemePalette.roundedRect(palette.surfaceElevated, ThemePalette.dp(ctx, 16)));
            locBtn.setPadding(ThemePalette.dp(ctx, 16), ThemePalette.dp(ctx, 12),
                    ThemePalette.dp(ctx, 16), ThemePalette.dp(ctx, 12));
            locBtn.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    openLocationSettingsOrRequest(ctx);
                }
            });
            LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lLp.rightMargin = ThemePalette.dp(ctx, 10);
            btnRow.addView(locBtn, lLp);
        }

        Button setBtn = new Button(ctx);
        setBtn.setText("Preview & Set Wallpaper");
        setBtn.setAllCaps(false);
        setBtn.setTextColor(palette.onPrimary);
        setBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        setBtn.setTypeface(Typeface.DEFAULT_BOLD);
        setBtn.setBackground(ThemePalette.roundedRect(palette.primary, ThemePalette.dp(ctx, 16)));
        setBtn.setPadding(ThemePalette.dp(ctx, 16), ThemePalette.dp(ctx, 14),
                ThemePalette.dp(ctx, 16), ThemePalette.dp(ctx, 14));
        setBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                launchWallpaperSetter(ctx, entry.info);
            }
        });
        btnRow.addView(setBtn, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Secondary Google Wallpapers button (required on Samsung One UI) + System Chooser
        boolean hasGoogleWallpapers = isPackageInstalled(ctx, "com.google.android.apps.wallpaper");
        Button gwBtn = new Button(ctx);
        gwBtn.setText(hasGoogleWallpapers
                ? "Set via Google Wallpapers (Samsung Fix)"
                : "Install Google Wallpapers (Required for Samsung)");
        gwBtn.setAllCaps(false);
        gwBtn.setTextColor(palette.textPrimary);
        gwBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        gwBtn.setTypeface(Typeface.DEFAULT_BOLD);
        gwBtn.setBackground(ThemePalette.roundedRect(
                palette.surfaceElevated, ThemePalette.dp(ctx, 14),
                ThemePalette.dp(ctx, 1), entry.generation.accentColor));
        gwBtn.setPadding(ThemePalette.dp(ctx, 14), ThemePalette.dp(ctx, 12),
                ThemePalette.dp(ctx, 14), ThemePalette.dp(ctx, 12));
        gwBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                openGoogleWallpapersOrPlayStore(ctx, entry.label);
            }
        });
        LinearLayout.LayoutParams gwLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gwLp.topMargin = ThemePalette.dp(ctx, 10);
        body.addView(gwBtn, gwLp);

        Button chooserBtn = new Button(ctx);
        chooserBtn.setText("Open System Live Wallpaper Chooser");
        chooserBtn.setAllCaps(false);
        chooserBtn.setTextColor(palette.textSecondary);
        chooserBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        chooserBtn.setBackground(ThemePalette.roundedRect(palette.surfaceElevated, ThemePalette.dp(ctx, 14)));
        chooserBtn.setPadding(ThemePalette.dp(ctx, 14), ThemePalette.dp(ctx, 10),
                ThemePalette.dp(ctx, 14), ThemePalette.dp(ctx, 10));
        chooserBtn.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                launchSystemChooser(ctx);
            }
        });
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cLp.topMargin = ThemePalette.dp(ctx, 8);
        body.addView(chooserBtn, cLp);

        sheetCard.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void renderSliceControls(
            final Context ctx,
            final LinearLayout container,
            final PixelCatalog.WallpaperEntry entry,
            List<SliceHelper.SliceControl> controls) {
        container.removeAllViews();
        if (controls == null || controls.isEmpty()) return;

        TextView header = new TextView(ctx);
        header.setText("CUSTOMIZE WALLPAPER");
        header.setTextColor(palette.textSecondary);
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        header.setTypeface(Typeface.DEFAULT_BOLD);
        header.setPadding(0, ThemePalette.dp(ctx, 12), 0, ThemePalette.dp(ctx, 8));
        container.addView(header);

        for (final SliceHelper.SliceControl ctrl : controls) {
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(ThemePalette.roundedRect(palette.surfaceElevated, ThemePalette.dp(ctx, 14)));
            row.setPadding(ThemePalette.dp(ctx, 14), ThemePalette.dp(ctx, 10),
                    ThemePalette.dp(ctx, 14), ThemePalette.dp(ctx, 10));
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rLp.bottomMargin = ThemePalette.dp(ctx, 8);
            container.addView(row, rLp);

            TextView lbl = new TextView(ctx);
            lbl.setText(ctrl.title);
            lbl.setTextColor(palette.textPrimary);
            lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            row.addView(lbl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            if (ctrl.isToggle) {
                Switch sw = new Switch(ctx);
                sw.setChecked(ctrl.isChecked);
                sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        SliceHelper.fireControl(ctx, ctrl, isChecked);
                    }
                });
                row.addView(sw);
            } else {
                TextView applyTag = new TextView(ctx);
                applyTag.setText("Apply");
                applyTag.setTextColor(palette.primary);
                applyTag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                applyTag.setTypeface(Typeface.DEFAULT_BOLD);
                row.addView(applyTag);
                row.setOnClickListener(new OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (SliceHelper.fireControl(ctx, ctrl, false)) {
                            Toast.makeText(ctx, "Updated: " + ctrl.title, Toast.LENGTH_SHORT).show();
                        }
                    }
                });
            }
        }
    }

    private void openLocationSettingsOrRequest(Context ctx) {
        boolean fine = ctx.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)
                == android.content.pm.PackageManager.PERMISSION_GRANTED;
        boolean bg = ctx.checkSelfPermission("android.permission.ACCESS_BACKGROUND_LOCATION")
                == android.content.pm.PackageManager.PERMISSION_GRANTED;

        if (!fine) {
            if (ctx instanceof android.app.Activity) {
                ((android.app.Activity) ctx).requestPermissions(
                        new String[]{
                                android.Manifest.permission.ACCESS_FINE_LOCATION,
                                android.Manifest.permission.ACCESS_COARSE_LOCATION
                        }, 1001);
            }
            return;
        }
        if (!bg) {
            Toast.makeText(ctx,
                    "Set Location permission to \"Allow all the time\" so Live Earth works on your home screen.",
                    Toast.LENGTH_LONG).show();
            try {
                Intent intent = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                intent.setData(android.net.Uri.parse("package:" + ctx.getPackageName()));
                ctx.startActivity(intent);
            } catch (Exception ignored) {}
            return;
        }
        Toast.makeText(ctx,
                "Live Location is active (Allow all the time)! Live Earth & Weather use your live GPS.",
                Toast.LENGTH_LONG).show();
    }

    private boolean isPackageInstalled(Context ctx, String pkg) {
        try {
            ctx.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void openGoogleWallpapersOrPlayStore(Context ctx, String label) {
        try {
            Intent gw = ctx.getPackageManager().getLaunchIntentForPackage("com.google.android.apps.wallpaper");
            if (gw != null) {
                Toast.makeText(ctx,
                        "Scroll down to \"Live wallpapers\" and select \"" + label + "\"",
                        Toast.LENGTH_LONG).show();
                ctx.startActivity(gw);
                return;
            }
        } catch (Exception ignored) {}
        try {
            Toast.makeText(ctx,
                    "Install Google Wallpapers, then open \"Live wallpapers\" inside it.",
                    Toast.LENGTH_LONG).show();
            ctx.startActivity(new Intent(Intent.ACTION_VIEW,
                    android.net.Uri.parse("market://details?id=com.google.android.apps.wallpaper")));
        } catch (Exception ex) {
            try {
                ctx.startActivity(new Intent(Intent.ACTION_VIEW,
                        android.net.Uri.parse("https://play.google.com/store/apps/details?id=com.google.android.apps.wallpaper")));
            } catch (Exception ignored) {}
        }
    }

    private void launchWallpaperSetter(Context ctx, WallpaperInfo info) {
        ComponentName comp = new ComponentName(ctx.getPackageName(), info.getServiceName());
        try {
            Intent intent = new Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER);
            intent.putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, comp);

            // Prefer AOSP LiveWallpapersPicker if present (more reliable on Samsung One UI than Dressroom)
            List<android.content.pm.ResolveInfo> handlers =
                    ctx.getPackageManager().queryIntentActivities(intent, 0);
            for (android.content.pm.ResolveInfo ri : handlers) {
                if (ri.activityInfo != null
                        && "com.android.wallpaper.livepicker".equals(ri.activityInfo.packageName)) {
                    intent.setClassName(ri.activityInfo.packageName, ri.activityInfo.name);
                    break;
                }
            }
            if (!handlers.isEmpty()) {
                ctx.startActivity(intent);
                return;
            }
        } catch (Exception ignored) {}
        launchSystemChooser(ctx);
    }

    private void launchSystemChooser(Context ctx) {
        try {
            Intent chooser = new Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER);
            if (chooser.resolveActivity(ctx.getPackageManager()) != null) {
                ctx.startActivity(chooser);
                return;
            }
        } catch (Exception ignored) {}
        try {
            Intent gw = ctx.getPackageManager().getLaunchIntentForPackage("com.google.android.apps.wallpaper");
            if (gw != null) {
                ctx.startActivity(gw);
                return;
            }
        } catch (Exception ignored) {}
        try {
            ctx.startActivity(Intent.createChooser(
                    new Intent(Intent.ACTION_SET_WALLPAPER), "Select Live Wallpaper"));
        } catch (Exception ex) {
            Toast.makeText(ctx, "Unable to open wallpaper setter: " + ex.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }
}
