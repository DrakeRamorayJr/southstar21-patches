package app.southstar21.extension.instagram.liquidglass;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Builds, for the rest of the extension (Community themes): codes, the real stage to show one
 * on, the saved builds and the garage. Everything else about the glass stays in this package.
 */
public final class Builds {
    private Builds() {
    }

    /** The code written the one way, or null if {@code text} holds no build code that reads. */
    public static String canonical(String text) {
        try {
            return BuildCode.encode(BuildCode.decode(text));
        } catch (BuildCode.BadCode e) {
            return null;
        }
    }

    /** Why {@code text} doesn't read as a build, or null if it does. */
    public static String problem(String text) {
        try {
            BuildCode.decode(text);
            return null;
        } catch (BuildCode.BadCode e) {
            return e.getMessage();
        }
    }

    /** Whether {@code text} has something that looks like a code in it (SS21-G...). */
    public static boolean looksLikeCode(String text) {
        return BuildCode.find(text) != null;
    }

    /** The real stage, as the garage shows it, with a build on it. */
    public static final class Stage {
        public final View view;
        private final NavbarPreview preview;

        Stage(View view, NavbarPreview preview) {
            this.view = view;
            this.preview = preview;
        }

        /** What the bar sits over: 0 photos, 1 text, 2 colors; in dark or light mode. */
        public void backdrop(int kind, boolean dark) {
            preview.garageTheme(dark);
            preview.garageBackdrop(kind);
        }
    }

    /**
     * The real stage with {@code code} on it, laid out {@code virtualDp} wide and scaled to fit
     * whatever size it's given. A still draws until the glass settles and stops, so a list can
     * show many; a live one keeps the feed moving. Null if the code doesn't read.
     */
    public static Stage stage(Activity activity, String code, float virtualDp, float cornerPx, boolean live) {
        Map<String, Integer> values;
        try {
            values = BuildCode.decode(code);
        } catch (BuildCode.BadCode e) {
            return null;
        }
        float density = activity.getResources().getDisplayMetrics().density;
        NavbarStyle style = NavbarStyle.withOverrides(values);
        NavbarPreview preview = NavbarPreview.garage(activity, () -> style);
        preview.garageTheme(true);
        preview.garageBackdrop(0);
        if (!live) preview.still();
        preview.setPivotX(0);
        preview.setPivotY(0);
        int virtualW = Math.round(virtualDp * density);
        FrameLayout box = new FrameLayout(activity) {
            @Override
            public boolean onInterceptTouchEvent(MotionEvent e) {
                // A still is a picture: touches go to what holds it.
                return !live;
            }

            @Override
            public boolean onTouchEvent(MotionEvent e) {
                return false;
            }

            @Override
            protected void onSizeChanged(int w, int h, int oldW, int oldH) {
                super.onSizeChanged(w, h, oldW, oldH);
                if (w == 0) return;
                float s = w / (float) virtualW;
                preview.setScaleX(s);
                preview.setScaleY(s);
                int virtualH = (int) Math.ceil(h / s);
                ViewGroup.LayoutParams lp = preview.getLayoutParams();
                if (lp.height != virtualH) {
                    lp.height = virtualH;
                    post(() -> preview.setLayoutParams(lp));
                }
            }
        };
        if (cornerPx > 0) {
            GradientDrawable round = new GradientDrawable();
            round.setColor(0xFF000000);
            round.setCornerRadius(cornerPx);
            box.setBackground(round);
            box.setClipToOutline(true);
        }
        box.setClipChildren(true);
        box.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        box.addView(preview, new FrameLayout.LayoutParams(virtualW, Math.round(virtualW * 0.55f)));
        return new Stage(box, preview);
    }

    /** Whether a build with this code is among the saved ones. */
    public static boolean isSaved(String code) {
        String c = canonical(code);
        return c != null && SavedBuilds.withCode(c) != null;
    }

    /** Saves a build, at the top of the garage's builds; nothing if it's saved already. */
    public static void save(String name, String code) {
        String c = canonical(code);
        if (c == null || SavedBuilds.withCode(c) != null) return;
        SavedBuilds.add(name, c);
    }

    public static void unsave(String code) {
        String c = canonical(code);
        if (c != null) SavedBuilds.remove(c);
    }

    /** The saved builds, newest first, as {name, code} pairs. */
    public static List<String[]> saved() {
        List<String[]> out = new ArrayList<>();
        for (SavedBuilds.Build b : SavedBuilds.all()) {
            if (canonical(b.code) != null) out.add(new String[]{b.name, b.code});
        }
        return out;
    }

    /** Opens the garage with the build in it as the draft: nothing changes until Apply. */
    public static void tryInGarage(Activity activity, String name, String code, Runnable onClose) {
        GlassGarage.openWithBuild(activity, name, code, onClose);
    }
}
