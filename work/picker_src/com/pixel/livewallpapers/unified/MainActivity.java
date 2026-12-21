package com.pixel.livewallpapers.unified;

import android.Manifest;
import android.app.Activity;
import android.app.WallpaperInfo;
import android.app.WallpaperManager;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity {

    private static final int REQ_PERMS = 1001;

    private ThemePalette palette;
    private ThumbnailLoader thumbnailLoader;
    private List<PixelCatalog.WallpaperEntry> fullCatalog;

    Runnable earthPermission;
    private PixelCatalog.Generation selectedGen = null; // null == All
    private String searchQuery = "";
    private boolean searchVisible = false;
    private String lastRenderedActiveService = null;

    private FrameLayout rootOverlay;
    private LinearLayout mainContainer;
    private LinearLayout chipRow;
    private LinearLayout contentList;
    private LinearLayout permBanner;
    private EditText searchBox;
    private WallpaperDetailSheet activeSheet;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        palette = ThemePalette.resolve(this);
        thumbnailLoader = new ThumbnailLoader(this);
        fullCatalog = PixelCatalog.loadCatalog(this);

        setupEdgeToEdge();

        rootOverlay = new FrameLayout(this);
        rootOverlay.setBackgroundColor(palette.bg);

        mainContainer = new LinearLayout(this);
        mainContainer.setOrientation(LinearLayout.VERTICAL);
        rootOverlay.addView(mainContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        mainContainer.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                int top = insets.getSystemWindowInsetTop();
                int bottom = insets.getSystemWindowInsetBottom();
                v.setPadding(0, top, 0, bottom);
                return insets;
            }
        });

        buildHeader();
        buildSearchBar();
        buildPermissionBanner();
        buildFilterChips();

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        contentList = new LinearLayout(this);
        contentList.setOrientation(LinearLayout.VERTICAL);
        int hPad = dp(14);
        contentList.setPadding(hPad, dp(6), hPad, dp(32));
        scroll.addView(contentList);
        mainContainer.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        renderCatalog();
        setContentView(rootOverlay);
    }

    @Override
    protected void onResume() {
        super.onResume();
        updatePermissionBanner();
        String activeNow = getActiveWallpaperServiceName();
        if (!activeNow.equals(lastRenderedActiveService)) {
            renderCatalog();
        }
    }

    @Override
    public void onBackPressed() {
        if (activeSheet != null) {
            activeSheet.dismiss();
            return;
        }
        super.onBackPressed();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 901) {
            Runnable pending = earthPermission;
            earthPermission = null;
            if (pending != null && checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                    == PackageManager.PERMISSION_GRANTED) pending.run();
            return;
        }
        if (requestCode == REQ_PERMS) {
            updatePermissionBanner();
            if (hasAllRecommendedPermissions()) {
                Toast.makeText(this, "Live Earth weather & notifications enabled!", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void setupEdgeToEdge() {
        Window w = getWindow();
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= 30) {
            w.setDecorFitsSystemWindows(false);
        } else {
            w.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    private void buildHeader() {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(18), dp(14), dp(18), dp(8));

        // Left title column
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);

        TextView title = new TextView(this);
        title.setText("Pixel Wallpapers");
        title.setTextColor(palette.textPrimary);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        left.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Pixel 1 – Pixel 5 • " + fullCatalog.size() + " Live Artworks");
        sub.setTextColor(palette.textSecondary);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        sub.setPadding(0, dp(2), 0, 0);
        left.addView(sub);

        header.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Search toggle button
        TextView searchBtn = new TextView(this);
        searchBtn.setText("Search");
        searchBtn.setTextColor(palette.textPrimary);
        searchBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        searchBtn.setTypeface(Typeface.DEFAULT_BOLD);
        searchBtn.setBackground(ThemePalette.roundedRect(
                palette.surfaceElevated, dp(99), dp(1), palette.cardBorder));
        searchBtn.setPadding(dp(14), dp(8), dp(14), dp(8));
        searchBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                searchVisible = !searchVisible;
                searchBox.setVisibility(searchVisible ? View.VISIBLE : View.GONE);
                if (!searchVisible) {
                    searchBox.setText("");
                }
            }
        });
        header.addView(searchBtn);

        mainContainer.addView(header);
    }

    private void buildSearchBar() {
        searchBox = new EditText(this);
        searchBox.setHint("Search by name, place, or Pixel (e.g. Doodle, Earth, Pixel 4)");
        searchBox.setHintTextColor(palette.textSecondary);
        searchBox.setTextColor(palette.textPrimary);
        searchBox.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        searchBox.setSingleLine(true);
        searchBox.setBackground(ThemePalette.roundedRect(
                palette.surface, dp(16), dp(1), palette.cardBorder));
        searchBox.setPadding(dp(16), dp(12), dp(16), dp(12));
        searchBox.setVisibility(View.GONE);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(16), dp(4), dp(16), dp(8));
        searchBox.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                searchQuery = s != null ? s.toString().trim().toLowerCase(Locale.US) : "";
                renderCatalog();
            }
        });
        mainContainer.addView(searchBox, lp);
    }

    private void buildPermissionBanner() {
        permBanner = new LinearLayout(this);
        permBanner.setOrientation(LinearLayout.HORIZONTAL);
        permBanner.setGravity(Gravity.CENTER_VERTICAL);
        permBanner.setBackground(ThemePalette.roundedRect(
                palette.surface, dp(16), dp(1), palette.cardBorder));
        permBanner.setPadding(dp(14), dp(10), dp(12), dp(10));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(16), dp(2), dp(16), dp(8));
        mainContainer.addView(permBanner, lp);
        updatePermissionBanner();
    }

    private void updatePermissionBanner() {
        permBanner.removeAllViews();
        boolean ready = hasAllRecommendedPermissions();
        if (ready) {
            TextView ok = new TextView(this);
            ok.setText("Live Earth Weather & Location Ready ✓");
            ok.setTextColor(0xFF81C995);
            ok.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            ok.setTypeface(Typeface.DEFAULT_BOLD);
            permBanner.addView(ok);
            return;
        }

        LinearLayout txtCol = new LinearLayout(this);
        txtCol.setOrientation(LinearLayout.VERTICAL);
        TextView t1 = new TextView(this);
        t1.setText("Enable Live Earth Weather");
        t1.setTextColor(palette.textPrimary);
        t1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        t1.setTypeface(Typeface.DEFAULT_BOLD);
        txtCol.addView(t1);

        TextView t2 = new TextView(this);
        t2.setText("Grant location & notifications for real-time clouds & sunlight");
        t2.setTextColor(palette.textSecondary);
        t2.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        txtCol.addView(t2);
        permBanner.addView(txtCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button grant = new Button(this);
        grant.setText("Allow");
        grant.setAllCaps(false);
        grant.setTextColor(palette.onPrimary);
        grant.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        grant.setTypeface(Typeface.DEFAULT_BOLD);
        grant.setBackground(ThemePalette.roundedRect(palette.primary, dp(12)));
        grant.setPadding(dp(14), dp(6), dp(14), dp(6));
        grant.setMinHeight(0);
        grant.setMinimumHeight(0);
        grant.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                requestNeededPermissions();
            }
        });
        permBanner.addView(grant);
    }

    private void buildFilterChips() {
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);

        chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        chipRow.setPadding(dp(16), dp(4), dp(16), dp(8));
        hsv.addView(chipRow);

        mainContainer.addView(hsv);
        renderFilterChips();
    }

    private void renderFilterChips() {
        chipRow.removeAllViews();
        Map<PixelCatalog.Generation, List<PixelCatalog.WallpaperEntry>> grouped =
                PixelCatalog.groupByGeneration(fullCatalog);

        chipRow.addView(makeFilterChip("All (" + fullCatalog.size() + ")", null, palette.primary));
        for (PixelCatalog.Generation g : PixelCatalog.Generation.values()) {
            int count = grouped.get(g).size();
            if (count > 0) {
                chipRow.addView(makeFilterChip(g.title + " (" + count + ")", g, g.accentColor));
            }
        }
    }

    private View makeFilterChip(String label, final PixelCatalog.Generation gen, int dotColor) {
        boolean active = (selectedGen == gen);
        LinearLayout chip = new LinearLayout(this);
        chip.setOrientation(LinearLayout.HORIZONTAL);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setBackground(ThemePalette.roundedRect(
                active ? dotColor : palette.chipInactiveBg,
                dp(99),
                active ? 0 : dp(1),
                palette.cardBorder));
        chip.setPadding(dp(12), dp(8), dp(14), dp(8));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(8);
        chip.setLayoutParams(lp);

        View dot = new View(this);
        dot.setBackground(ThemePalette.roundedRect(active ? 0xFF0E1015 : dotColor, dp(99)));
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(8), dp(8));
        dotLp.rightMargin = dp(7);
        chip.addView(dot, dotLp);

        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(active ? 0xFF0E1015 : palette.textPrimary);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        chip.addView(tv);

        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectedGen = gen;
                renderFilterChips();
                renderCatalog();
            }
        });
        return chip;
    }

    private void renderCatalog() {
        contentList.removeAllViews();

        String activeServiceName = getActiveWallpaperServiceName();
        lastRenderedActiveService = activeServiceName;
        List<PixelCatalog.WallpaperEntry> filtered = new ArrayList<>();
        for (PixelCatalog.WallpaperEntry e : fullCatalog) {
            if (selectedGen != null && e.generation != selectedGen) continue;
            if (!searchQuery.isEmpty()) {
                String hay = (e.label + " " + e.author + " " + e.description + " " + e.generation.title)
                        .toLowerCase(Locale.US);
                if (!hay.contains(searchQuery)) continue;
            }
            filtered.add(e);
        }

        if (filtered.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("No wallpapers match \"" + searchQuery + "\"");
            empty.setTextColor(palette.textSecondary);
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(48), 0, dp(48));
            contentList.addView(empty);
            return;
        }

        Map<PixelCatalog.Generation, List<PixelCatalog.WallpaperEntry>> grouped =
                PixelCatalog.groupByGeneration(filtered);

        for (Map.Entry<PixelCatalog.Generation, List<PixelCatalog.WallpaperEntry>> sec : grouped.entrySet()) {
            List<PixelCatalog.WallpaperEntry> items = sec.getValue();
            if (items.isEmpty()) continue;

            contentList.addView(buildGenerationBanner(sec.getKey(), items.size()));
            buildTwoColumnGrid(items, activeServiceName);
        }
    }

    private View buildGenerationBanner(PixelCatalog.Generation gen, int count) {
        LinearLayout banner = new LinearLayout(this);
        banner.setOrientation(LinearLayout.HORIZONTAL);
        banner.setGravity(Gravity.CENTER_VERTICAL);
        banner.setBackground(ThemePalette.roundedRect(
                palette.surface, dp(18), dp(1), palette.cardBorder));
        banner.setPadding(dp(12), dp(10), dp(14), dp(10));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        lp.bottomMargin = dp(10);
        banner.setLayoutParams(lp);

        PixelPhoneBadgeView phoneView = new PixelPhoneBadgeView(this, gen);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(dp(34), dp(46));
        pLp.rightMargin = dp(12);
        banner.addView(phoneView, pLp);

        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText(gen.title);
        title.setTextColor(palette.textPrimary);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        txt.addView(title);

        TextView tag = new TextView(this);
        tag.setText(gen.tagline);
        tag.setTextColor(gen.accentColor);
        tag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        txt.addView(tag);

        banner.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView badge = new TextView(this);
        badge.setText(String.valueOf(count));
        badge.setTextColor(0xFF0E1015);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(ThemePalette.roundedRect(gen.accentColor, dp(99)));
        badge.setPadding(dp(10), dp(4), dp(10), dp(4));
        banner.addView(badge);

        return banner;
    }

    private void buildTwoColumnGrid(List<PixelCatalog.WallpaperEntry> items, String activeServiceName) {
        int cardWidth = (getResources().getDisplayMetrics().widthPixels - dp(28) - dp(10)) / 2;
        int cardHeight = Math.round(cardWidth * 1.48f);

        for (int i = 0; i < items.size(); i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rLp.bottomMargin = dp(10);
            contentList.addView(row, rLp);

            View leftCard = buildArtworkCard(items.get(i), cardHeight, activeServiceName);
            LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(0, cardHeight, 1f);
            lLp.rightMargin = dp(5);
            row.addView(leftCard, lLp);

            if (i + 1 < items.size()) {
                View rightCard = buildArtworkCard(items.get(i + 1), cardHeight, activeServiceName);
                LinearLayout.LayoutParams rrLp = new LinearLayout.LayoutParams(0, cardHeight, 1f);
                rrLp.leftMargin = dp(5);
                row.addView(rightCard, rrLp);
            } else {
                View spacer = new View(this);
                LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(0, cardHeight, 1f);
                spLp.leftMargin = dp(5);
                row.addView(spacer, spLp);
            }
        }
    }

    private View buildArtworkCard(
            final PixelCatalog.WallpaperEntry entry,
            int cardHeight,
            String activeServiceName) {
        final boolean isActive = entry.getServiceName().equals(activeServiceName);

        FrameLayout card = new FrameLayout(this);
        card.setBackground(ThemePalette.roundedRect(
                palette.surfaceElevated, dp(20),
                isActive ? dp(2) : dp(1),
                isActive ? 0xFF81C995 : palette.cardBorder));
        ThemePalette.clipRounded(card, dp(20));

        // Full-bleed artwork thumbnail
        ImageView art = new ImageView(this);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        card.addView(art, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        thumbnailLoader.loadThumbnail(entry.info, art);

        // Bottom dark gradient scrim for crisp text legibility
        View scrim = new View(this);
        GradientDrawable gd = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x000A0C10, 0x330A0C10, 0xEB0A0C10});
        scrim.setBackground(gd);
        FrameLayout.LayoutParams scLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(cardHeight * 0.56f));
        scLp.gravity = Gravity.BOTTOM;
        card.addView(scrim, scLp);

        // Top badges row
        LinearLayout topBadges = new LinearLayout(this);
        topBadges.setOrientation(LinearLayout.HORIZONTAL);
        topBadges.setPadding(dp(10), dp(10), dp(10), 0);

        TextView genTag = new TextView(this);
        genTag.setText(entry.generation.title);
        genTag.setTextColor(entry.generation.accentColor);
        genTag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        genTag.setTypeface(Typeface.DEFAULT_BOLD);
        genTag.setBackground(ThemePalette.roundedRect(0xAA0E1015, dp(99)));
        genTag.setPadding(dp(8), dp(4), dp(8), dp(4));
        topBadges.addView(genTag);

        View topSpacer = new View(this);
        topBadges.addView(topSpacer, new LinearLayout.LayoutParams(0, 1, 1f));

        if (isActive) {
            TextView actTag = new TextView(this);
            actTag.setText("ACTIVE ✓");
            actTag.setTextColor(0xFF062E14);
            actTag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
            actTag.setTypeface(Typeface.DEFAULT_BOLD);
            actTag.setBackground(ThemePalette.roundedRect(0xFF81C995, dp(99)));
            actTag.setPadding(dp(7), dp(4), dp(7), dp(4));
            topBadges.addView(actTag);
        } else if (entry.sliceUri != null) {
            TextView custTag = new TextView(this);
            custTag.setText("✦ Custom");
            custTag.setTextColor(Color.WHITE);
            custTag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
            custTag.setTypeface(Typeface.DEFAULT_BOLD);
            custTag.setBackground(ThemePalette.roundedRect(0x990E1015, dp(99)));
            custTag.setPadding(dp(7), dp(4), dp(7), dp(4));
            topBadges.addView(custTag);
        }
        card.addView(topBadges, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Bottom text overlay
        LinearLayout bottomText = new LinearLayout(this);
        bottomText.setOrientation(LinearLayout.VERTICAL);
        bottomText.setPadding(dp(12), dp(8), dp(12), dp(12));

        TextView title = new TextView(this);
        title.setText(entry.label);
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setMaxLines(2);
        bottomText.addView(title);

        if (!entry.author.isEmpty()) {
            TextView sub = new TextView(this);
            sub.setText(entry.author);
            sub.setTextColor(0xCCCFD5E0);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            sub.setMaxLines(1);
            sub.setPadding(0, dp(2), 0, 0);
            bottomText.addView(sub);
        }

        FrameLayout.LayoutParams btLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        btLp.gravity = Gravity.BOTTOM;
        card.addView(bottomText, btLp);

        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openDetailSheet(entry, isActive);
            }
        });
        return card;
    }

    private void openDetailSheet(PixelCatalog.WallpaperEntry entry, boolean isActive) {
        if (activeSheet != null) {
            rootOverlay.removeView(activeSheet);
            activeSheet = null;
        }
        activeSheet = new WallpaperDetailSheet(
                this,
                palette,
                thumbnailLoader,
                entry,
                isActive,
                new Runnable() {
                    @Override
                    public void run() {
                        if (activeSheet != null) {
                            rootOverlay.removeView(activeSheet);
                            activeSheet = null;
                        }
                    }
                });
        rootOverlay.addView(activeSheet, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private String getActiveWallpaperServiceName() {
        try {
            WallpaperInfo current = WallpaperManager.getInstance(this).getWallpaperInfo();
            if (current != null && getPackageName().equals(current.getPackageName())) {
                return current.getServiceName();
            }
        } catch (Exception ignored) {}
        return "";
    }

    private boolean hasAllRecommendedPermissions() {
        boolean loc = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        boolean notif = true;
        if (Build.VERSION.SDK_INT >= 33) {
            notif = checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                    == PackageManager.PERMISSION_GRANTED;
        }
        return loc && notif;
    }

    private void requestNeededPermissions() {
        List<String> perms = new ArrayList<>();
        perms.add(Manifest.permission.ACCESS_FINE_LOCATION);
        perms.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        if (Build.VERSION.SDK_INT >= 33) {
            perms.add("android.permission.POST_NOTIFICATIONS");
        }
        requestPermissions(perms.toArray(new String[0]), REQ_PERMS);
    }

    private int dp(int v) {
        return ThemePalette.dp(this, v);
    }
}
