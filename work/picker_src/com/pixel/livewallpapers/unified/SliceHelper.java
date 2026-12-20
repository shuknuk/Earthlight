package com.pixel.livewallpapers.unified;

import android.app.PendingIntent;
import android.app.slice.Slice;
import android.app.slice.SliceItem;
import android.app.slice.SliceManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class SliceHelper {

    public static final class SliceControl {
        public final String title;
        public final boolean isToggle;
        public final boolean isChecked;
        public final PendingIntent action;
        public final Icon icon;

        public SliceControl(String title, boolean isToggle, boolean isChecked, PendingIntent action, Icon icon) {
            this.title = title;
            this.isToggle = isToggle;
            this.isChecked = isChecked;
            this.action = action;
            this.icon = icon;
        }
    }

    public interface Callback {
        void onLoaded(List<SliceControl> controls);
    }

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private SliceHelper() {}

    public static void loadControls(final Context context, final Uri sliceUri, final Callback cb) {
        if (sliceUri == null) {
            cb.onLoaded(Collections.<SliceControl>emptyList());
            return;
        }
        EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                final List<SliceControl> controls = new ArrayList<>();
                try {
                    SliceManager sm = context.getSystemService(SliceManager.class);
                    if (sm != null) {
                        Slice slice = sm.bindSlice(sliceUri, Collections.<android.app.slice.SliceSpec>emptySet());
                        if (slice != null) {
                            extractFromSlice(slice, controls, 0);
                        }
                    }
                } catch (Throwable ignored) {}
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        cb.onLoaded(controls);
                    }
                });
            }
        });
    }

    public static boolean fireControl(Context context, SliceControl ctrl, boolean newToggleValue) {
        if (ctrl.action == null) return false;
        try {
            Intent fill = new Intent();
            if (ctrl.isToggle) {
                fill.putExtra(Slice.EXTRA_TOGGLE_STATE, newToggleValue);
            }
            ctrl.action.send(context, 0, fill);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void extractFromSlice(Slice slice, List<SliceControl> out, int depth) {
        if (slice == null || depth > 5) return;
        String rowTitle = null;
        PendingIntent rowAction = null;
        boolean rowToggle = false;
        boolean rowChecked = false;
        Icon rowIcon = null;

        for (SliceItem item : slice.getItems()) {
            String fmt = item.getFormat();
            if (SliceItem.FORMAT_TEXT.equals(fmt)) {
                CharSequence t = item.getText();
                if (t != null && t.length() > 0 && rowTitle == null) {
                    rowTitle = t.toString().trim();
                }
            } else if (SliceItem.FORMAT_IMAGE.equals(fmt)) {
                if (rowIcon == null) rowIcon = item.getIcon();
            } else if (SliceItem.FORMAT_ACTION.equals(fmt)) {
                PendingIntent pi = item.getAction();
                boolean isTog = Slice.SUBTYPE_TOGGLE.equals(item.getSubType()) || item.hasHint("toggle");
                boolean isChk = item.hasHint(Slice.HINT_SELECTED);
                String actTitle = findFirstText(item.getSlice());
                Icon actIcon = findFirstIcon(item.getSlice());
                if (pi != null) {
                    if (actTitle != null && !actTitle.isEmpty()) {
                        out.add(new SliceControl(actTitle, isTog, isChk, pi, actIcon));
                    } else {
                        rowAction = pi;
                        rowToggle = isTog;
                        rowChecked = isChk;
                        if (actIcon != null) rowIcon = actIcon;
                    }
                }
            } else if (SliceItem.FORMAT_SLICE.equals(fmt)) {
                extractFromSlice(item.getSlice(), out, depth + 1);
            }
        }

        if (rowAction != null && (rowTitle != null || rowIcon != null)) {
            out.add(new SliceControl(
                    rowTitle != null ? rowTitle : "Option",
                    rowToggle, rowChecked, rowAction, rowIcon));
        }
    }

    private static String findFirstText(Slice s) {
        if (s == null) return null;
        for (SliceItem item : s.getItems()) {
            if (SliceItem.FORMAT_TEXT.equals(item.getFormat()) && item.getText() != null) {
                String str = item.getText().toString().trim();
                if (!str.isEmpty()) return str;
            }
            if (SliceItem.FORMAT_SLICE.equals(item.getFormat())) {
                String nested = findFirstText(item.getSlice());
                if (nested != null) return nested;
            }
        }
        return null;
    }

    private static Icon findFirstIcon(Slice s) {
        if (s == null) return null;
        for (SliceItem item : s.getItems()) {
            if (SliceItem.FORMAT_IMAGE.equals(item.getFormat())) {
                return item.getIcon();
            }
        }
        return null;
    }
}
