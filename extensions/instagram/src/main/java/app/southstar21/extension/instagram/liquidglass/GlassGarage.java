package app.southstar21.extension.instagram.liquidglass;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.PixelCopy;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.Window;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import app.southstar21.extension.instagram.settings.BooleanSetting;
import app.southstar21.extension.instagram.settings.ColorWheelView;
import app.southstar21.extension.instagram.settings.ChoiceSetting;
import app.southstar21.extension.instagram.settings.Icons;
import app.southstar21.extension.instagram.settings.IntSetting;
import app.southstar21.extension.instagram.settings.Setting;
import app.southstar21.extension.instagram.settings.SpringSwitch;

/**
 * The glass garage: a full screen builder for the liquid glass bar, like tuning a car in a game.
 * The real bar renders on a stage at the top from a draft of the look; touching a setting makes
 * the stage point at what it changes (a caption, rulers, a close-up), dragging along a slider
 * or across the tints and builds puts that look on the stage, and once it differs from the bar
 * a line splits the stage: the bar as it is on the left, the new look on the right, moved by
 * dragging. Play runs a setting from end to end. Nothing is stored until Apply.
 */
final class GlassGarage {
    private static final int ACCENT = 0xFF0095F6;
    private static final int ACCENT_LIGHT = 0xFF64D2FF;
    private static final int ORANGE = 0xFFFF9F0A;
    private static final int GREEN = 0xFF30D158;
    private static final int RED = 0xFFFF453A;
    private static final int BG = Color.BLACK;
    private static final int SURFACE = 0xFF111113;
    private static final int CARD = 0xFF1C1C1E;
    private static final int TRACK = 0xFF2C2C2E;
    private static final int TEXT = 0xFFF5F5F5;
    private static final int TEXT2 = 0xFF98989F;
    private static final int TEXT3 = 0xFF636366;
    /** Small labels: the same face as the rest of the menu, in capitals. */
    private static final Typeface COND = Typeface.create("sans-serif-medium", Typeface.BOLD);
    private static final Typeface BOLD = Typeface.create("sans-serif-medium", Typeface.BOLD);
    private static final PathInterpolator EASE = new PathInterpolator(0.2f, 0.9f, 0.3f, 1f);
    private static final PathInterpolator SPRING = new PathInterpolator(0.3f, 1.3f, 0.5f, 1f);
    private static final long UNFOCUS_MS = 1800;
    /** The stage's selected tab: the middle one, so the line splits the selection at the start. */
    private static final int SPLIT_TAB = 2;
    /** Room on the stage above the tallest of the two bars, for the line's handle and the rulers. */
    private static final int HEADROOM_DP = 48;

    /** Each look setting's place in the garage and how it explains itself. */
    private static final class Part {
        final Setting setting;
        String lo = "", hi = "";
        /** Where the stage points: bar, topEdge, leftEnd, rightEnd, under, cap; or null. */
        String at;
        /** Rulers to draw: h, side, gap, round, tabInset, selW, selIn; or null. */
        String dims;
        boolean loupe, dim, press, grid;
        /** Only shows in this theme: true dark, false light, null both. */
        Boolean dark;
        int minSdk;
        Say say;
        String note;
        /** The name the header shows, where the setting's own reads oddly there; null for its title. */
        String name;
        /** What the line under the slider says while nothing hides it; null for the usual words. */
        String maskOk;

        Part(Setting setting) {
            this.setting = setting;
        }

        Part name(String name) {
            this.name = name;
            return this;
        }

        Part maskOk(String text) {
            this.maskOk = text;
            return this;
        }

        String title() {
            return name != null ? name : setting.title;
        }

        Part range(String lo, String hi) {
            this.lo = lo;
            this.hi = hi;
            return this;
        }

        Part at(String at) {
            this.at = at;
            return this;
        }

        Part dims(String dims) {
            this.dims = dims;
            return this;
        }

        /** Shows on a grid backdrop: its straight lines show where the glass bends them. */
        Part grid() {
            grid = true;
            return this;
        }

        Part loupe() {
            loupe = true;
            return this;
        }

        Part dim() {
            dim = true;
            return this;
        }

        Part press() {
            press = true;
            return this;
        }

        Part onlyDark(boolean dark) {
            this.dark = dark;
            return this;
        }

        Part sdk(int minSdk) {
            this.minSdk = minSdk;
            return this;
        }

        Part say(Say say) {
            this.say = say;
            return this;
        }

        Part note(String note) {
            this.note = note;
            return this;
        }

        /** Another setting that can hide this one, and how to undo that. */
        Setting maskedBy;
        Hides hides;
        String maskWhy;
        int fixValue;
        String fixLabel;

        /**
         * Notes that {@code other} hides this setting while {@code hides} holds for its value:
         * the card and the caption then say why ({@code why}, with the value for %s) and offer
         * to set it to {@code fixValue}.
         */
        Part maskedBy(Setting other, Hides hides, String why, int fixValue, String fixLabel) {
            this.maskedBy = other;
            this.hides = hides;
            this.maskWhy = why;
            this.fixValue = fixValue;
            this.fixLabel = fixLabel;
            return this;
        }
    }

    private interface Say {
        String say(int value);
    }

    private interface Hides {
        boolean hides(int value);
    }

    /** Opacity from which the material covers most of what the glass does to the backdrop. */
    private static final int OPAQUE_FROM = 60;

    /** Why {@code part} barely shows with the draft as it is, or null when nothing hides it. */
    private String masked(Part part) {
        if (part.maskedBy == null) return null;
        int v = value(part.maskedBy);
        return part.hides.hides(v) ? String.format(part.maskWhy, format(part.maskedBy, v)) : null;
    }

    private static final String[] CATEGORIES = {"Glass", "Light", "Paint", "Shape", "Select", "Motion"};
    private final List<List<Part>> parts = new ArrayList<>();

    private void defineParts() {
        List<Part> glass = new ArrayList<>(), light = new ArrayList<>(), paint = new ArrayList<>(),
                shape = new ArrayList<>(), select = new ArrayList<>(), motion = new ArrayList<>();
        glass.add(new Part(LiquidGlassNavBarPatch.BLUR_RADIUS).range("Sharp", "Frosted").at("bar").sdk(31)
                .say(x -> x <= 2 ? "Sharp: you can still read what's behind the bar."
                        : x <= 14 ? "Soft: shapes and colors show through." : "Frosted: only colors come through.")
                .maskedBy(NavbarStyle.OPACITY, o -> o >= OPAQUE_FROM + 20,
                        "Opacity %s covers most of the blur.", 50, "Lower to 50%"));
        glass.add(new Part(LiquidGlassNavBarPatch.REFRACTION).range("Flat", "Thick lens").at("leftEnd").loupe().grid().sdk(33)
                .say(x -> x < 10 ? "Flat: the rim doesn't bend anything."
                        : x < 60 ? "The rim bends what's behind it a little." : "Thick lens: the rim bends the feed strongly.")
                .note("On a grid now: watch the lines curve at the bar's rounded ends.")
                .maskedBy(NavbarStyle.OPACITY, o -> o >= OPAQUE_FROM,
                        "Opacity %s covers most of the bend.",
                        30, "Lower to 30%"));
        glass.add(new Part(NavbarStyle.OPACITY).range("Clear", "Solid").at("bar")
                .say(x -> x < 35 ? "Mostly clear glass." : x < 75 ? "Half glass, half material."
                        : "Mostly solid material, little shows through.")
                .note("From about " + OPAQUE_FROM + "%, the material hides most of Refraction, and Blur and "
                        + "Vibrancy show less."));
        glass.add(new Part(NavbarStyle.VIBRANCY).range("Muted", "Vivid").at("bar")
                .say(x -> x < 95 ? "Colors behind the bar are muted."
                        : x < 150 ? "Colors behind the bar are a little richer." : "Colors behind the bar pop.")
                .maskedBy(NavbarStyle.OPACITY, o -> o >= OPAQUE_FROM + 20,
                        "Opacity %s covers most of the colors.", 50,
                        "Lower to 50%"));

        light.add(new Part(NavbarStyle.RIM).range("None", "Bright").at("topEdge").dim()
                .say(x -> x < 30 ? "No visible outline." : x < 130 ? "A fine line traces the bar."
                        : "A bright, glowing outline."));
        light.add(new Part(NavbarStyle.EDGE_CLARITY).range("Hazy", "Clear").at("leftEnd").loupe().grid().onlyDark(true)
                .say(x -> x < 35 ? "The rim blurs what it bends." : x < 75 ? "The rim shows what it bends, softly."
                        : "The rim shows what it bends, sharply."));
        light.add(new Part(NavbarStyle.GLARE).range("None", "Strong").at("rightEnd").loupe().onlyDark(false)
                .say(x -> x < 10 ? "No glare on the ends." : x < 55 ? "A soft white sheen on the rounded ends."
                        : "Bright white glare on the rounded ends."));
        light.add(new Part(NavbarStyle.SHADOW).range("Flat", "Floating").at("under").dim()
                .say(x -> x < 15 ? "The bar sits flat on the page." : x < 60 ? "A soft shadow lifts the bar."
                        : "A deep shadow: the bar floats high."));
        light.add(new Part(LiquidGlassNavBarPatch.TILT_LIGHT).at("topEdge").dim()
                .say(x -> x != 0 ? "A glint slides along the rim as you tilt the phone."
                        : "The rim's light stays put."));

        paint.add(new Part(NavbarStyle.TINT).at("bar").dim().say(x -> x == 0 ? "Plain glass, no color mixed in."
                : "A color mixed into the whole glass: subtle in light mode, stronger in dark."));

        shape.add(new Part(NavbarStyle.HEIGHT).range("Slim", "Tall").dims("h").say(x -> "The bar is " + x + " dp tall."));
        shape.add(new Part(NavbarStyle.SIDE_MARGIN).range("Wide bar", "Narrow bar").dims("side")
                .say(x -> x + " dp between the bar and each screen edge."));
        shape.add(new Part(NavbarStyle.BOTTOM_GAP).range("Low", "High").dims("gap")
                .say(x -> "The bar sits " + x + " dp above the bottom edge."));
        shape.add(new Part(NavbarStyle.ROUNDNESS).range("Square", "Pill").dims("round")
                .say(x -> x >= 95 ? "A full pill." : x >= 50 ? "A rounded rectangle." : "Nearly square corners."));
        shape.add(new Part(NavbarStyle.TAB_INSET).range("Spread out", "Tucked in").dims("tabInset")
                .say(x -> "The outer tabs sit " + x + " dp in from the ends."));

        select.add(new Part(NavbarStyle.SELECTION_SHADE).range("Hidden", "Bold").at("cap").dim()
                .say(x -> x < 30 ? "The selected tab has almost no capsule."
                        : x < 150 ? "A grey capsule marks the selected tab." : "A bold capsule marks the selected tab."));
        select.add(new Part(NavbarStyle.SELECTION_WIDTH).range("Tight", "Wide").dims("selW")
                .say(x -> "The capsule is " + x + " dp wider than its tab."));
        select.add(new Part(NavbarStyle.SELECTION_INSET).range("Fills the bar", "Floats inside").dims("selIn")
                .say(x -> x + " dp between the capsule and the bar's top and bottom."));
        select.add(new Part(LiquidGlassNavBarPatch.GLASSY_PILL).at("cap").dim()
                .say(x -> x != 0 ? "The capsule gets a glass body: highlight, rim and shadow."
                        : "A flat capsule."));

        motion.add(new Part(LiquidGlassNavBarPatch.SOUTHSTAR21_STYLE).name("Press style").at("cap").press()
                .say(x -> x != 0 ? "Pressed, the selection swells into a drop and the bar leans in."
                        : "Pressed, the grey capsule glides along the bar, like iOS."));
        motion.add(new Part(NavbarStyle.DROP_SIZE).range("No swell", "Big drop").at("cap").dim().press()
                .say(x -> "A pressed tab swells to " + x + "%.")
                .maskedBy(LiquidGlassNavBarPatch.SOUTHSTAR21_STYLE, st -> st == 0,
                        "The %s style has no drop.", 1,
                        "Switch style")
                .maskOk("Shows: the southstar21 style swells into a drop."));
        motion.add(new Part(LiquidGlassNavBarPatch.GLASS_WHILE_DRAGGING).at("cap").dim().press()
                .say(x -> x != 0 ? "Under your finger the capsule turns to clear glass."
                        : "The capsule stays grey while you drag it."));
        motion.add(new Part(LiquidGlassNavBarPatch.EDGE_COLORS).range("None", "Rainbow").at("cap").dim().press().sdk(33)
                .say(x -> x < 10 ? "No colored fringe on the pressed selection."
                        : "Rainbow fringes on the pressed selection's edge."));

        parts.add(glass);
        parts.add(light);
        parts.add(paint);
        parts.add(shape);
        parts.add(select);
        parts.add(motion);
    }

    /** The dot by each build's name, and a word for it. */
    private static final Map<String, Integer> PRESET_COLORS = new HashMap<>();

    static {
        PRESET_COLORS.put("iOS", 0xFF8E8E93);
        PRESET_COLORS.put("Clear", ACCENT_LIGHT);
        PRESET_COLORS.put("Frosted", 0xFFC7C7CC);
        PRESET_COLORS.put("Bold", ORANGE);
        PRESET_COLORS.put("Minimal", GREEN);
        PRESET_COLORS.put("Neon", 0xFFFF2D55);
    }

    private final Activity activity;
    private final float density;
    private final Runnable onClose;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Dialog dialog;
    /** The window's content: the garage, and over it the welcome note on a first open. */
    private FrameLayout frame;
    private FrameLayout root;
    private LinearLayout column;
    private final android.graphics.RectF origin;

    /** The look being built, the look on the bar now, and the stock look; by setting key. */
    private final Map<String, Integer> draft;
    private Map<String, Integer> saved;
    private final Map<String, Integer> stock;
    private NavbarStyle draftStyle, stockStyle;
    private boolean styleStale = true;

    private NavbarPreview preview;
    private Annotations annotations;
    private LinearLayout caption;
    private TextView captionName, captionValue, captionSay;
    private TextView stamp, driveLabel, buildName, applyButton;
    private Stats stats;
    private PresetStrip presetStrip;
    private LinearLayout partsList;
    private ScrollView partsScroll;
    private View categoryRow;
    private final List<TextView> categoryTabs = new ArrayList<>();
    private int category;
    private final List<Runnable> refreshers = new ArrayList<>();

    private Part focus;
    private String themeNote;
    private boolean comparing, driving, closing;
    private ValueAnimator sweep;
    private Part sweeping;
    private final Runnable unfocus = () -> setFocus(null);

    /** The value under the finger while dragging, and what it was. */
    private LinearLayout chip;
    private TextView chipValue, chipWas;

    /**
     * Your bar | New: while the draft differs from the bar the feed stops, and the stage left of a
     * line the user drags shows a picture of the stage with the bar as it is, so the two looks
     * meet on the same backdrop.
     */
    private FrameLayout stageView;
    private View stageHolder;
    private ValueAnimator stageResize;
    private View headerTitles;
    private TextView backLabel;
    private Compare compare;
    private Bitmap before;
    /** What the picture was taken of: the stored look, theme, backdrop, selected tab and size. */
    private int beforeKey;
    private Map<String, Integer> savedFor;
    private NavbarStyle savedStyle;
    private boolean capturing, compareOn;
    private int compareToken;
    /** Where the line is, as a fraction of the stage's width. */
    private float wipeAt = 0.5f;
    /** Whether the stage last showed the draft with no changes, i.e. the stored look. */
    private boolean cleanShown = true;

    private boolean refreshPending;
    private final Choreographer.FrameCallback refreshFrame = t -> {
        refreshPending = false;
        refresh();
    };

    private GlassGarage(Activity activity, View from, Runnable onClose) {
        this.activity = activity;
        this.density = activity.getResources().getDisplayMetrics().density;
        this.onClose = onClose;
        if (from != null && from.isAttachedToWindow()) {
            int[] at = new int[2];
            from.getLocationOnScreen(at);
            origin = new RectF(at[0], at[1], at[0] + from.getWidth(), at[1] + from.getHeight());
        } else {
            origin = null;
        }
        saved = NavbarStyle.storedValues();
        draft = new HashMap<>(saved);
        stock = NavbarStyle.defaultValues();
        defineParts();
    }

    /**
     * Opens the garage, growing out of {@code from} (the card that opens it).
     *
     * @param onClose runs once it's closed, e.g. to rebuild the page under it
     */
    static void open(Activity activity, View from, Runnable onClose) {
        open(activity, from, onClose, null);
    }

    /** Like {@link #open(Activity, View, Runnable)}, with {@code onClosing} run as it starts to close. */
    static void openWithClosing(Activity activity, View from, Runnable onClosing, Runnable onClose) {
        GlassGarage garage = new GlassGarage(activity, from, onClose);
        garage.onClosing = onClosing;
        garage.show();
    }

    private Runnable onClosing;

    /** Opens the garage with a build in it as the draft, e.g. a community theme to try. */
    static void openWithBuild(Activity activity, String name, String code, Runnable onClose) {
        Map<String, Integer> values;
        try {
            values = BuildCode.decode(code);
        } catch (BuildCode.BadCode e) {
            return;
        }
        GlassGarage garage = new GlassGarage(activity, null, onClose);
        garage.show();
        garage.handler.postDelayed(() -> garage.loadBuild(name, BuildCode.encode(values), garage.loadable(values)), 420);
    }

    /** Opens the garage on {@code focus}: its category, scrolled to it and pointed at on the stage. */
    static void open(Activity activity, View from, Runnable onClose, Setting focus) {
        GlassGarage garage = new GlassGarage(activity, from, onClose);
        garage.show();
        if (focus != null) garage.handler.postDelayed(() -> garage.reveal(focus), 420);
    }

    private void reveal(Setting setting) {
        for (int c = 0; c < parts.size(); c++) {
            List<Part> list = parts.get(c);
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i).setting != setting) continue;
                Part part = list.get(i);
                int index = i;
                showCategory(c);
                partsList.post(() -> {
                    View card = partsList.getChildAt(index);
                    if (card == null) return;
                    partsScroll.smoothScrollTo(0, Math.max(0, partsList.getTop() + card.getTop() - dp(12)));
                    setFocus(part);
                    releaseFocus();
                    flash(card);
                });
                return;
            }
        }
    }

    /** Outlines {@code card} for a moment, so the eye finds it. */
    private void flash(View card) {
        android.graphics.drawable.Drawable before = card.getBackground();
        GradientDrawable ring = round(SURFACE, dp(16));
        ring.setStroke(dp(2), ACCENT);
        if (before != null) card.setBackground(ring);
        card.animate().scaleX(1.03f).scaleY(1.03f).setDuration(160).setInterpolator(EASE)
                .withEndAction(() -> card.animate().scaleX(1f).scaleY(1f).setDuration(320).setInterpolator(SPRING).start())
                .start();
        if (before != null) handler.postDelayed(() -> card.setBackground(before), 1600);
    }

    private int dp(float value) {
        return Math.round(value * density);
    }

    // region Looks

    /** What the stage shows: the draft, or the stock look while held. Always the glass. */
    private NavbarStyle stageStyle() {
        if (styleStale) {
            draftStyle = look(draft);
            styleStale = false;
        }
        if (capturing) return savedStyle();
        if (comparing) {
            if (stockStyle == null) stockStyle = look(stock);
            return stockStyle;
        }
        return draftStyle;
    }

    /** The look stored on the bar, for the picture left of the line. */
    private NavbarStyle savedStyle() {
        if (savedFor != saved) {
            savedFor = saved;
            savedStyle = look(saved);
        }
        return savedStyle;
    }

    private static NavbarStyle look(Map<String, Integer> values) {
        Map<String, Integer> map = new HashMap<>(values);
        map.put(LiquidGlassNavBarPatch.SOLID.key, 0);
        map.put(LiquidGlassNavBarPatch.HAPTICS.key, 0);
        return NavbarStyle.withOverrides(map);
    }

    private int value(Setting setting) {
        Integer v = draft.get(setting.key);
        return v != null ? v : 0;
    }

    private void set(Setting setting, int value) {
        Integer old = draft.get(setting.key);
        if (old != null && old == value) return;
        draft.put(setting.key, value);
        changed();
    }

    private void setAll(Map<String, Integer> values) {
        // A build leaves the Custom tint's color alone.
        String customKey = NavbarStyle.TINT.customKey();
        Integer custom = draft.get(customKey);
        draft.clear();
        draft.putAll(values);
        if (custom != null && !values.containsKey(customKey)) draft.put(customKey, custom);
        changed();
    }

    /** Marks the draft changed; the page catches up once, on the next frame, however many changes come. */
    private void changed() {
        styleStale = true;
        // Right away, before the stage draws the change: the first change takes the picture of
        // the bar as it is while the stage still shows it.
        if (!compareOn) syncWipe(!cleanShown);
        if (refreshPending) return;
        refreshPending = true;
        Choreographer.getInstance().postFrameCallback(refreshFrame);
    }

    private int changes() {
        int count = 0;
        for (Map.Entry<String, Integer> e : draft.entrySet()) {
            if (!e.getValue().equals(saved.get(e.getKey()))) count++;
        }
        return count;
    }

    private String format(Setting setting, int v) {
        if (setting instanceof IntSetting) {
            String unit = ((IntSetting) setting).unit;
            return v + ("%".equals(unit) ? "%" : " " + unit);
        }
        if (setting instanceof ChoiceSetting) return ((ChoiceSetting) setting).labels[Math.max(0,
                Math.min(((ChoiceSetting) setting).labels.length - 1, v))];
        if (setting == LiquidGlassNavBarPatch.SOUTHSTAR21_STYLE) return v != 0 ? "southstar21" : "iOS";
        return v != 0 ? "On" : "Off";
    }

    // endregion

    // region Window

    private void show() {
        dialog = new Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar) {
            @Override
            public void onBackPressed() {
                if (buildsPage != null) closeBuilds();
                else if (welcome != null) dismissWelcome();
                else requestClose();
            }

            // A touch anywhere but the value being typed finishes typing it.
            @Override
            public boolean dispatchTouchEvent(android.view.MotionEvent ev) {
                View typing = getCurrentFocus();
                if (ev.getActionMasked() == android.view.MotionEvent.ACTION_DOWN && typing instanceof android.widget.EditText) {
                    int[] at = new int[2];
                    typing.getLocationOnScreen(at);
                    float x = ev.getRawX(), y = ev.getRawY();
                    if (x < at[0] || x > at[0] + typing.getWidth() || y < at[1] || y > at[1] + typing.getHeight()) {
                        typing.clearFocus();
                    }
                }
                return super.dispatchTouchEvent(ev);
            }
        };
        root = new FrameLayout(activity);
        root.setBackgroundColor(BG);
        // Holds focus itself, so a typed value letting go of it doesn't hand it to the next one.
        root.setFocusable(true);
        root.setFocusableInTouchMode(true);
        column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        root.addView(column, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            column.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });

        column.addView(header());
        stageHolder = stage();
        column.addView(stageHolder, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, stageHeight()));
        // Only the stage stays put: the controls, builds, stats and settings scroll under it.
        partsScroll = new ScrollView(activity);
        partsScroll.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.addView(stageControls());
        content.addView(presets());
        stats = new Stats();
        LinearLayout.LayoutParams statsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64));
        statsLp.setMargins(dp(16), dp(6), dp(16), 0);
        content.addView(stats, statsLp);
        categoryRow = categories();
        content.addView(categoryRow);
        partsList = new LinearLayout(activity);
        partsList.setOrientation(LinearLayout.VERTICAL);
        partsList.setPadding(dp(16), dp(4), dp(16), dp(16));
        content.addView(partsList);
        partsScroll.addView(content);
        // Tall enough that the category row can always scroll up to the top, so switching to a
        // short category doesn't drop the page.
        partsScroll.addOnLayoutChangeListener((v, l, top, r, bottom, ol, ot, or, ob) -> {
            int min = Math.max(0, (bottom - top) - categoryRow.getHeight());
            if (partsList.getMinimumHeight() != min) partsList.setMinimumHeight(min);
        });
        column.addView(partsScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        column.addView(buttons());

        chip = buildChip();
        root.addView(chip, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        chip.setVisibility(View.GONE);

        frame = new FrameLayout(activity);
        frame.addView(root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        dialog.setContentView(frame);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(Color.TRANSPARENT);
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setWindowAnimations(0);
            // Typing a value: the page shrinks above the keyboard, the stage stays where it is.
            window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    | android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        }
        dialog.setOnDismissListener(d -> {
            stopSweep();
            endCompare();
            hideCover();
            if (stageResize != null) stageResize.cancel();
            Choreographer.getInstance().removeFrameCallback(refreshFrame);
            handler.removeCallbacksAndMessages(null);
            if (onClose != null) onClose.run();
        });
        showCategory(0);
        refresh();
        root.setAlpha(0f);
        dialog.show();
        root.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                root.getViewTreeObserver().removeOnPreDrawListener(this);
                // The middle tab, so the line splits the selection.
                preview.selectTab(SPLIT_TAB);
                animateOpen(true, () -> handler.postDelayed(GlassGarage.this::maybeWelcome, 450));
                return true;
            }
        });
    }

    private static final PathInterpolator BOUNCE = new PathInterpolator(0.3f, 1.3f, 0.5f, 1f);

    /** Grows the garage out of the card that opened it, or shrinks it back in. */
    private void animateOpen(boolean open, Runnable end) {
        float w = root.getWidth(), h = root.getHeight();
        RectF from = new RectF();
        if (origin != null && w > 0) {
            int[] at = new int[2];
            ((View) root.getParent()).getLocationOnScreen(at);
            from.set(origin);
            from.offset(-at[0], -at[1]);
        } else {
            from.set(w * 0.1f, h * 0.3f, w * 0.9f, h * 0.6f);
        }
        ValueAnimator animator = ValueAnimator.ofFloat(open ? 0f : 1f, open ? 1f : 0f);
        animator.setDuration(open ? 480 : 380);
        animator.setInterpolator(open ? new PathInterpolator(0.25f, 1.05f, 0.35f, 1f) : EASE);
        animator.addUpdateListener(a -> {
            float f = (float) a.getAnimatedValue();
            float left = from.left + (0 - from.left) * f, top = from.top + (0 - from.top) * f;
            float right = from.right + (w - from.right) * f, bottom = from.bottom + (h - from.bottom) * f;
            float scale = (right - left) / w;
            float clipH = (bottom - top) / Math.max(0.01f, scale);
            float radius = (20 * density + (38 - 20) * density * Math.min(1f, f)) * (f > 0.9f ? Math.max(0f, (1f - f) / 0.1f) : 1f);
            root.setPivotX(0);
            root.setPivotY(0);
            root.setScaleX(scale);
            root.setScaleY(scale);
            root.setTranslationX(left);
            root.setTranslationY(top);
            root.setAlpha(Math.min(1f, Math.max(0f, f / 0.2f)));
            boolean full = f >= 1f;
            root.setClipToOutline(!full);
            int clip = Math.round(Math.min(h, clipH));
            float r = radius / Math.max(0.01f, scale);
            root.setOutlineProvider(full ? ViewOutlineProvider.BACKGROUND : new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), clip, r);
                }
            });
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (end != null) end.run();
            }
        });
        animator.start();
    }

    // region Welcome

    private static final String PREFERENCES = "southstar21_garage";
    private static final String WELCOMED = "welcomed";
    private View welcome, welcomeVeil;
    private ValueAnimator welcomeBlur;

    /** On the first open only: a note from me over the garage, blurred behind it. */
    private void maybeWelcome() {
        if (closing || welcome != null) return;
        android.content.SharedPreferences prefs = activity.getSharedPreferences(PREFERENCES, android.content.Context.MODE_PRIVATE);
        if (prefs.getBoolean(WELCOMED, false)) return;
        prefs.edit().putBoolean(WELCOMED, true).apply();
        showWelcome();
    }

    private void showWelcome() {
        View veil = new View(activity);
        veil.setBackgroundColor(0x59000000);
        veil.setAlpha(0f);
        veil.setOnClickListener(v -> dismissWelcome());
        veil.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        frame.addView(veil, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        veil.animate().alpha(1f).setDuration(360).start();
        welcomeVeil = veil;
        blurGarage(true);

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = round(0xF21C1C1E, dp(30));
        bg.setStroke(Math.max(1, dp(0.5f)), 0x1FFFFFFF);
        card.setBackground(bg);
        card.setElevation(dp(24));
        card.setPadding(dp(22), dp(22), dp(22), dp(18));
        card.setClickable(true);

        LinearLayout from = new LinearLayout(activity);
        from.setGravity(Gravity.CENTER_VERTICAL);
        from.addView(text("A note from", 13, TEXT2, false));
        View logo = new View(activity);
        logo.setBackground(new app.southstar21.extension.instagram.settings.Logo(true));
        logo.setContentDescription("southstar21");
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(146), dp(20));
        logoLp.leftMargin = dp(4);
        from.addView(logo, logoLp);
        card.addView(from);

        TextView title = text("Thanks for downloading my patch!", 22, TEXT, true);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.topMargin = dp(8);
        card.addView(title, titleLp);

        TextView body = text("This version brings the Glass garage, a new way to customize the navigation bar. "
                + "Here's what you can do:", 15, 0xFFE5E5EA, false);
        body.setLineSpacing(0f, 1.12f);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        bodyLp.topMargin = dp(12);
        card.addView(body, bodyLp);

        String[][] features = {
                {"A live stage", "Your real bar at the top, changing as you drag. Touch a setting and the stage "
                        + "points at what it does."},
                {"Your bar | New", "Drag the line across the stage to compare your bar with the new look."},
                {"Builds", "Start from iOS, Clear, Frosted, Bold, Minimal or Neon and tweak from there."},
                {"Help where it hides", "If one setting covers another, the garage tells you and fixes it in a tap."},
        };
        int[] colors = {ACCENT, 0xFF5E5CE6, ORANGE, GREEN};
        List<View> rows = new ArrayList<>();
        for (int i = 0; i < features.length; i++) {
            LinearLayout row = new LinearLayout(activity);
            // The tile's top lines up with the title, as in a list of what's new on iOS.
            row.setGravity(Gravity.TOP);
            row.addView(new FeatureIcon(i, colors[i]), new LinearLayout.LayoutParams(dp(40), dp(40)));
            LinearLayout words = new LinearLayout(activity);
            words.setOrientation(LinearLayout.VERTICAL);
            TextView name = text(features[i][0], 15, TEXT, true);
            name.setIncludeFontPadding(false);
            words.addView(name);
            TextView say = text(features[i][1], 13, TEXT2, false);
            say.setLineSpacing(dp(1), 1f);
            say.setIncludeFontPadding(false);
            say.setPadding(0, dp(3), 0, 0);
            words.addView(say);
            LinearLayout.LayoutParams wordsLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            wordsLp.leftMargin = dp(14);
            row.addView(words, wordsLp);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.topMargin = dp(i == 0 ? 18 : 14);
            card.addView(row, rowLp);
            rows.add(row);
        }

        TextView foot = text("Nothing changes on your bar until you press Apply.", 13, TEXT2, false);
        LinearLayout.LayoutParams footLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        footLp.topMargin = dp(16);
        card.addView(foot, footLp);

        TextView go = text("Let's tune! \u2764\uFE0F", 16, Color.WHITE, true);
        go.setGravity(Gravity.CENTER);
        go.setBackground(round(ACCENT, dp(25)));
        go.setOnClickListener(v -> dismissWelcome());
        pressable(go);
        LinearLayout.LayoutParams goLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(50));
        goLp.topMargin = dp(16);
        card.addView(go, goLp);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.setMargins(dp(12), 0, dp(12), column.getPaddingBottom() + dp(16));
        frame.addView(card, lp);
        welcome = card;

        card.setAlpha(0f);
        card.setTranslationY(dp(40));
        card.setScaleX(0.92f);
        card.setScaleY(0.92f);
        card.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f).setDuration(560)
                .setInterpolator(BOUNCE).start();
        for (int i = 0; i < rows.size(); i++) {
            View row = rows.get(i);
            row.setAlpha(0f);
            row.setTranslationX(-dp(10));
            row.animate().alpha(1f).translationX(0f).setStartDelay(260 + i * 70L).setDuration(380)
                    .setInterpolator(BOUNCE).start();
        }
        card.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_FOCUSED);
        go.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
    }

    private void dismissWelcome() {
        View card = welcome, veil = welcomeVeil;
        if (card == null) return;
        welcome = null;
        welcomeVeil = null;
        card.animate().cancel();
        card.animate().alpha(0f).translationY(dp(16)).scaleX(0.96f).scaleY(0.96f).setDuration(220)
                .setInterpolator(EASE).withEndAction(() -> frame.removeView(card)).start();
        if (veil != null) veil.animate().alpha(0f).setDuration(260).withEndAction(() -> frame.removeView(veil)).start();
        blurGarage(false);
    }

    /** Blurs the garage behind the welcome note (Android 12+), or brings it back. */
    private void blurGarage(boolean on) {
        if (Build.VERSION.SDK_INT < 31) return;
        if (welcomeBlur != null) welcomeBlur.cancel();
        float max = 22 * density;
        ValueAnimator a = ValueAnimator.ofFloat(on ? 0f : 1f, on ? 1f : 0f);
        a.setDuration(on ? 380 : 260);
        a.setInterpolator(EASE);
        a.addUpdateListener(v -> {
            float r = max * (float) v.getAnimatedValue();
            root.setRenderEffect(r < 0.5f ? null
                    : android.graphics.RenderEffect.createBlurEffect(r, r, android.graphics.Shader.TileMode.CLAMP));
        });
        welcomeBlur = a;
        a.start();
    }

    /** A colored tile with a small line icon for each thing the welcome note lists. */
    private final class FeatureIcon extends View {
        private final int kind, color;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF rect = new RectF();

        FeatureIcon(int kind, int color) {
            super(activity);
            this.kind = kind;
            this.color = color;
            ink.setStyle(Paint.Style.STROKE);
            ink.setStrokeCap(Paint.Cap.ROUND);
            ink.setStrokeJoin(Paint.Join.ROUND);
            ink.setColor(Color.WHITE);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            fill.setColor(color);
            rect.set(0, 0, w, h);
            canvas.drawRoundRect(rect, 12 * density, 12 * density, fill);
            // Drawn on a 24 unit grid, 22dp across, in the middle of the tile.
            float u = 22 * density / 24f;
            canvas.save();
            canvas.translate((w - 24 * u) / 2f, (h - 24 * u) / 2f);
            canvas.scale(u, u);
            ink.setStrokeWidth(2f);
            path.reset();
            switch (kind) {
                case 0: { // sliders being tuned
                    float[] ys = {6, 12, 18}, xs = {15, 8, 13};
                    for (int i = 0; i < 3; i++) {
                        canvas.drawLine(4, ys[i], 20, ys[i], ink);
                        fill.setColor(color);
                        canvas.drawCircle(xs[i], ys[i], 2.6f, fill);
                        canvas.drawCircle(xs[i], ys[i], 2.6f, ink);
                    }
                    break;
                }
                case 1: // the line with its handle's arrows
                    path.moveTo(12, 3);
                    path.lineTo(12, 21);
                    path.moveTo(7.5f, 8);
                    path.lineTo(3.5f, 12);
                    path.lineTo(7.5f, 16);
                    path.moveTo(16.5f, 8);
                    path.lineTo(20.5f, 12);
                    path.lineTo(16.5f, 16);
                    canvas.drawPath(path, ink);
                    break;
                case 2: // four builds
                    for (int i = 0; i < 4; i++) {
                        float x = i % 2 == 0 ? 3.5f : 13.5f, y = i < 2 ? 3.5f : 13.5f;
                        rect.set(x, y, x + 7, y + 7);
                        canvas.drawRoundRect(rect, 2f, 2f, ink);
                    }
                    break;
                default: // a warning sign
                    path.moveTo(12, 3.5f);
                    path.lineTo(21, 19.5f);
                    path.lineTo(3, 19.5f);
                    path.close();
                    canvas.drawPath(path, ink);
                    canvas.drawLine(12, 9.5f, 12, 13.5f, ink);
                    canvas.drawPoint(12, 16.5f, ink);
                    break;
            }
            canvas.restore();
        }
    }

    // endregion

    private void close() {
        if (closing) return;
        closing = true;
        preview.carryOut();
        if (onClosing != null) onClosing.run();
        stopSweep();
        hideChip();
        endCompare();
        animateOpen(false, () -> {
            if (dialog.isShowing()) dialog.dismiss();
        });
    }

    /** Closes, first asking what to do with changes that aren't on the bar yet. */
    private void requestClose() {
        int count = changes();
        if (count == 0) {
            close();
            return;
        }
        new AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Apply your build?")
                .setMessage(count == 1 ? "You changed 1 setting that isn't on your bar yet."
                        : "You changed " + count + " settings that aren't on your bar yet.")
                .setPositiveButton("Apply", (d, w) -> {
                    apply();
                    close();
                })
                .setNegativeButton("Discard", (d, w) -> close())
                .setNeutralButton("Keep tuning", null)
                .show();
    }

    // endregion

    // region Header and stage

    private TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(activity);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        return t;
    }

    private TextView cond(String s, float sp, int color) {
        TextView t = text(s.toUpperCase(java.util.Locale.ROOT), sp, color, false);
        t.setTypeface(COND);
        t.setLetterSpacing(0.04f);
        return t;
    }

    private static GradientDrawable round(int color, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    private View pressable(View view) {
        view.setOnTouchListener((v, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) {
                v.animate().scaleX(0.94f).scaleY(0.94f).setDuration(110).setInterpolator(EASE).start();
            } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                v.animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(SPRING).start();
            }
            return false;
        });
        return view;
    }

    private View header() {
        FrameLayout bar = new FrameLayout(activity);
        bar.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)));

        // Back to the page the garage opened from, as on every page of the menu.
        LinearLayout back = new LinearLayout(activity);
        back.setGravity(Gravity.CENTER_VERTICAL);
        back.setPadding(dp(8), 0, dp(12), 0);
        ImageView chevron = new ImageView(activity);
        chevron.setImageDrawable(Icons.chevron(ACCENT, density, true));
        back.addView(chevron, new LinearLayout.LayoutParams(dp(24), dp(24)));
        String backTo = LiquidGlassNavBarPatch.SETTINGS.title;
        backLabel = text(backTo, 17, ACCENT, false);
        backLabel.setSingleLine(true);
        back.addView(backLabel);
        back.setContentDescription("Back to " + backTo);
        back.setOnClickListener(v -> requestClose());
        pressable(back);
        bar.addView(back, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48),
                Gravity.START | Gravity.CENTER_VERTICAL));

        LinearLayout titles = new LinearLayout(activity);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView title = text("Glass garage", 17, TEXT, true);
        title.setGravity(Gravity.CENTER);
        titles.addView(title, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        buildName = text("My build", 12, TEXT2, false);
        buildName.setGravity(Gravity.CENTER);
        titles.addView(buildName, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        headerTitles = titles;
        // The welcome note again, for anyone who skipped it.
        titles.setOnClickListener(v -> {
            if (welcome == null && caption.getVisibility() != View.VISIBLE) showWelcome();
        });
        titles.setContentDescription("Glass garage. Shows what's new.");
        titles.setPadding(dp(12), dp(4), dp(12), dp(4));
        pressable(titles);
        bar.addView(titles, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        // On a narrow screen the page's name would run into the title: then the chevron alone.
        bar.addOnLayoutChangeListener((v, l, tp, r, b, ol, ot, or, ob) -> {
            boolean fits = back.getLeft() + chevron.getRight() + backLabel.getMeasuredWidth() + dp(20) <= titles.getLeft();
            int vis = fits ? View.VISIBLE : View.GONE;
            if (backLabel.getVisibility() != vis) bar.post(() -> backLabel.setVisibility(vis));
        });

        // Share what's on the stage, saved or not: the way to share that's always in reach.
        FrameLayout share = new FrameLayout(activity);
        share.addView(new Glyph("share", ACCENT), new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        share.setContentDescription("Share this build");
        share.setOnClickListener(v -> openShare(draftName(), BuildCode.encode(draft), new HashMap<>(draft)));
        pressable(share);
        FrameLayout.LayoutParams shareLp = new FrameLayout.LayoutParams(dp(48), dp(48),
                Gravity.END | Gravity.CENTER_VERTICAL);
        shareLp.rightMargin = dp(4);
        bar.addView(share, shareLp);
        headerShare = share;

        // What the touched setting does, in words, in place of the titles: the stage is only as
        // tall as the bar, with no room for it.
        caption = new LinearLayout(activity);
        caption.setOrientation(LinearLayout.VERTICAL);
        caption.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout top = new LinearLayout(activity);
        top.setGravity(Gravity.CENTER);
        captionName = text("", 15, ORANGE, true);
        top.addView(captionName);
        captionValue = text("", 15, TEXT, true);
        captionValue.setPadding(dp(8), 0, 0, 0);
        top.addView(captionValue);
        caption.addView(top);
        captionSay = text("", 12, TEXT2, false);
        captionSay.setMaxLines(2);
        captionSay.setEllipsize(TextUtils.TruncateAt.END);
        captionSay.setLineSpacing(0f, 0.92f);
        captionSay.setGravity(Gravity.CENTER_HORIZONTAL);
        caption.addView(captionSay);
        caption.setVisibility(View.GONE);
        FrameLayout.LayoutParams capLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        capLp.setMargins(dp(48), 0, dp(48), 0);
        bar.addView(caption, capLp);
        return bar;
    }

    /** The header's share button: hidden while a caption takes the header. */
    private View headerShare;

    private View stage() {
        FrameLayout stage = new FrameLayout(activity);
        stageView = stage;
        stage.setClipToOutline(true);
        stage.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), 22 * density);
            }
        });

        preview = NavbarPreview.garage(activity, this::stageStyle);
        // The preview zooms inside this for a close-up; the line and the pointers stay over it.
        zoomLayer = new FrameLayout(activity);
        zoomLayer.addView(preview, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        stage.addView(zoomLayer, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        preview.garageTheme(true);
        // A tapped tab moves the selection on the New side: once it has glided over, the picture
        // of the bar as it is is taken again with the same tab.
        preview.onSelectionChange(() -> {
            handler.removeCallbacks(syncWipe);
            handler.postDelayed(syncWipe, 480);
        });
        stage.addOnLayoutChangeListener((v, l, top, r, bottom, ol, ot, or, ob) -> {
            if (r - l != or - ol || bottom - top != ob - ot) stage.post(this::syncWipe);
        });

        compare = new Compare();
        stage.addView(compare, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        annotations = new Annotations();
        stage.addView(annotations, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        // In the room above the bar, where the line's handle is (hidden while held), clear of the bar.
        stamp = text("Stock iOS 26", 13, Color.WHITE, true);
        stamp.setIncludeFontPadding(false);
        stamp.setBackground(round(0xCC000000, dp(13)));
        stamp.setPadding(dp(12), dp(6), dp(12), dp(6));
        stamp.setVisibility(View.GONE);
        FrameLayout.LayoutParams stampLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        stampLp.topMargin = dp(12);
        stage.addView(stamp, stampLp);

        driveLabel = text("Test drive", 13, Color.BLACK, true);
        driveLabel.setBackground(round(ORANGE, dp(10)));
        driveLabel.setPadding(dp(10), dp(4), dp(10), dp(4));
        driveLabel.setVisibility(View.GONE);
        FrameLayout.LayoutParams driveLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
        driveLp.setMargins(0, dp(12), dp(12), 0);
        stage.addView(driveLabel, driveLp);

        FrameLayout wrap = new FrameLayout(activity);
        wrap.setPadding(dp(8), 0, dp(8), 0);
        wrap.addView(stage, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        return wrap;
    }

    private TextView[] themeSegments, backdropSegments;
    /** The backdrop picked below the stage, and whether a setting swapped in the grid for now. */
    private int backdrop;
    private boolean gridOn;

    private View stageControls() {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(8), dp(12), dp(2));
        themeSegments = segmented(row, new String[]{"Dark", "Light"}, 0, i -> setTheme(i == 0, null));
        View gap = new View(activity);
        row.addView(gap, new LinearLayout.LayoutParams(dp(8), 1));
        backdropSegments = segmented(row, new String[]{"Photos", "Text", "Colors"}, 0, i -> {
            backdrop = i;
            gridOn = false;
            preview.garageBackdrop(i);
            syncWipe();
        });
        View gap2 = new View(activity);
        row.addView(gap2, new LinearLayout.LayoutParams(dp(8), 1));
        TextView hold = text("Hold for stock", 13, TEXT, true);
        hold.setBackground(round(TRACK, dp(16)));
        hold.setPadding(dp(12), dp(6), dp(12), dp(6));
        hold.setContentDescription("Hold to see the stock iOS 26 look");
        hold.setOnTouchListener((v, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) setComparing(true);
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) setComparing(false);
            return true;
        });
        row.addView(hold);
        HorizontalScrollView scroller = new HorizontalScrollView(activity);
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.addView(row);
        return scroller;
    }

    private interface Pick {
        void pick(int index);
    }

    private TextView[] segmented(LinearLayout into, String[] labels, int chosen, Pick pick) {
        LinearLayout track = new LinearLayout(activity);
        track.setPadding(dp(2), dp(2), dp(2), dp(2));
        track.setBackground(round(CARD, dp(10)));
        TextView[] segments = new TextView[labels.length];
        for (int i = 0; i < labels.length; i++) {
            int index = i;
            TextView s = text(labels[i], 13, TEXT, false);
            s.setGravity(Gravity.CENTER);
            s.setPadding(dp(11), dp(5), dp(11), dp(5));
            s.setOnClickListener(v -> {
                markSegments(segments, index);
                pick.pick(index);
            });
            segments[i] = s;
            track.addView(s);
        }
        markSegments(segments, chosen);
        into.addView(track);
        return segments;
    }

    private void markSegments(TextView[] segments, int chosen) {
        for (int k = 0; k < segments.length; k++) {
            boolean on = k == chosen;
            segments[k].setBackground(on ? round(0xFF48484A, dp(8)) : null);
            segments[k].setTypeface(on ? Typeface.create("sans-serif-medium", Typeface.BOLD) : Typeface.DEFAULT);
        }
    }

    /** Switches the stage's theme; {@code note} says why when a setting switched it. */
    private void setTheme(boolean dark, String note) {
        preview.garageTheme(dark);
        markSegments(themeSegments, dark ? 0 : 1);
        themeNote = note;
        syncWipe();
        presetStrip.invalidate();
        annotations.invalidate();
    }

    private void setComparing(boolean on) {
        if (comparing == on) return;
        comparing = on;
        if (on) {
            stamp.setVisibility(View.VISIBLE);
            stamp.setScaleX(1.25f);
            stamp.setScaleY(1.25f);
            stamp.setAlpha(0f);
            stamp.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(260).setInterpolator(SPRING).start();
            stamp.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        } else {
            stamp.animate().alpha(0f).setDuration(160).withEndAction(() -> stamp.setVisibility(View.GONE)).start();
        }
        annotations.invalidate();
        compare.invalidate();
        updateCaption();
        if (!on) syncWipe();
    }

    // endregion

    // region Saved builds

    /** The builds page over the garage, or null. */
    private FrameLayout buildsPage;
    /** Closes the sheet open over the page (share, name, load, a build's menu), or null. */
    private Runnable sheetClose;
    /** Whether a sheet's window is up (open or closing), and the sheet waiting for it to go. */
    private boolean sheetUp;
    private Runnable nextSheet;
    /** The page while it slides away, and whether the stage's line waits for it to be gone. */
    private View leavingPage;
    private boolean wipeAfterPage;
    private LinearLayout buildsList;
    /**
     * Keeps the page clear of the navigation bar and the keyboard: the garage pads its column
     * with the window's insets, and the page follows that padding.
     */
    private final android.view.ViewTreeObserver.OnGlobalLayoutListener followInsets = () -> {
        int bottom = column.getPaddingBottom();
        if (buildsPage != null) {
            View col = buildsPage.getChildAt(0);
            if (col.getPaddingBottom() != bottom) col.setPadding(col.getPaddingLeft(), col.getPaddingTop(), col.getPaddingRight(), bottom);
        }
    };
    /** The saved builds, read once and kept in step with every change. */
    private List<SavedBuilds.Build> savedBuilds;
    /** The last build loaded from a code, so the header can name it while it's unchanged. */
    private String loadedCode, loadedName;

    private List<SavedBuilds.Build> savedBuilds() {
        if (savedBuilds == null) savedBuilds = SavedBuilds.all();
        return savedBuilds;
    }

    private void savedBuildsChanged() {
        savedBuilds = null;
        fillBuilds();
        fillSavedRow();
        refresh();
    }

    /** The saved build {@code values} are, or null. */
    private SavedBuilds.Build savedBuildOf(Map<String, Integer> values) {
        String code = BuildCode.encode(values);
        for (SavedBuilds.Build b : savedBuilds()) if (b.code.equals(code)) return b;
        return null;
    }

    /** The draft's name for the header: a saved build's, a starter build's, or a loaded one's. */
    private String draftName() {
        SavedBuilds.Build build = savedBuildOf(draft);
        if (build != null) return build.name;
        String preset = NavbarStyle.presetMatching(draft);
        if (preset != null) return preset + " build";
        if (loadedCode != null && loadedCode.equals(BuildCode.encode(draft))) return loadedName;
        return changes() == 0 ? "My build" : "My build, edited";
    }

    /** Whether the draft is saved, and how far it is from the bar. */
    private String draftStatus() {
        int n = changes();
        String bar = n == 0 ? "on your bar" : n == 1 ? "1 change from your bar" : n + " changes from your bar";
        return (savedBuildOf(draft) != null ? "Saved, " : "Not saved yet, ") + bar;
    }

    /** The page's link, next to the starter builds. */
    private View buildsLink() {
        LinearLayout link = new LinearLayout(activity);
        link.setGravity(Gravity.CENTER_VERTICAL);
        link.setPadding(dp(12), dp(6), 0, dp(6));
        link.addView(text("Save and share", 13, ACCENT, true));
        ImageView chevron = new ImageView(activity);
        chevron.setImageDrawable(Icons.chevron(ACCENT, density, false));
        link.addView(chevron, new LinearLayout.LayoutParams(dp(16), dp(16)));
        link.setContentDescription("Save and share builds");
        link.setOnClickListener(v -> openBuilds());
        pressable(link);
        return link;
    }

    private void openBuilds() {
        if (buildsPage != null || closing) return;
        releaseFocus();
        stopSweep();
        hideChip();
        savedBuilds = null;
        FrameLayout page = new FrameLayout(activity);
        page.setBackgroundColor(BG);
        page.setClickable(true);
        LinearLayout col = new LinearLayout(activity);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(column.getPaddingLeft(), column.getPaddingTop(), column.getPaddingRight(), column.getPaddingBottom());
        page.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        col.addView(buildsHeader());
        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        buildsList = new LinearLayout(activity);
        buildsList.setOrientation(LinearLayout.VERTICAL);
        buildsList.setPadding(dp(16), dp(4), dp(16), dp(24));
        scroll.addView(buildsList);
        col.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        buildsPage = page;
        root.getViewTreeObserver().addOnGlobalLayoutListener(followInsets);
        fillBuilds();
        page.setTranslationX(root.getWidth());
        root.addView(page, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        // Slides in once it's laid out, so the first frame isn't spent building it; then the
        // garage under it stops drawing.
        afterLayout(page, () -> page.animate().translationX(0f).setDuration(340).setInterpolator(EASE).withLayer()
                .withEndAction(() -> {
                    if (buildsPage == page) column.setVisibility(View.INVISIBLE);
                }).start());
    }

    private void closeBuilds() {
        FrameLayout page = buildsPage;
        if (page == null) return;
        closeSheet();
        buildsPage = null;
        buildsList = null;
        root.getViewTreeObserver().removeOnGlobalLayoutListener(followInsets);
        hideKeyboard(page);
        column.setVisibility(View.VISIBLE);
        leavingPage = page;
        page.animate().translationX(root.getWidth()).setDuration(280).setInterpolator(EASE).withLayer()
                .withEndAction(() -> {
                    root.removeView(page);
                    if (leavingPage == page) leavingPage = null;
                    if (wipeAfterPage && buildsPage == null && leavingPage == null) {
                        wipeAfterPage = false;
                        syncWipe();
                    }
                }).start();
    }

    /** Runs {@code then} once {@code view} has been laid out, before it draws. */
    private static void afterLayout(View view, Runnable then) {
        view.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                view.getViewTreeObserver().removeOnPreDrawListener(this);
                then.run();
                return true;
            }
        });
    }

    private View buildsHeader() {
        FrameLayout bar = new FrameLayout(activity);
        bar.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)));
        LinearLayout back = new LinearLayout(activity);
        back.setGravity(Gravity.CENTER_VERTICAL);
        back.setPadding(dp(8), 0, dp(12), 0);
        ImageView chevron = new ImageView(activity);
        chevron.setImageDrawable(Icons.chevron(ACCENT, density, true));
        back.addView(chevron, new LinearLayout.LayoutParams(dp(24), dp(24)));
        back.addView(text("Garage", 17, ACCENT, false));
        back.setContentDescription("Back to the garage");
        back.setOnClickListener(v -> closeBuilds());
        pressable(back);
        bar.addView(back, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48),
                Gravity.START | Gravity.CENTER_VERTICAL));
        TextView title = text("Builds", 17, TEXT, true);
        bar.addView(title, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        return bar;
    }

    /** (Re)builds the page: the garage's build big with its actions, then your builds as a grid. */
    private void fillBuilds() {
        LinearLayout list = buildsList;
        if (list == null) return;
        list.removeAllViews();
        String barCode = BuildCode.encode(saved);
        String draftCode = BuildCode.encode(draft);
        SavedBuilds.Build current = savedBuildOf(draft);

        // The build in the garage, as big as the bar.
        FrameLayout hero = new FrameLayout(activity);
        hero.addView(realStage(new HashMap<>(draft), 360, dp(20), true),
                new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        TextView chipLabel = text("IN THE GARAGE", 11, TEXT, true);
        chipLabel.setLetterSpacing(0.04f);
        chipLabel.setPadding(dp(9), dp(4), dp(9), dp(4));
        chipLabel.setBackground(round(0x73000000, dp(9)));
        FrameLayout.LayoutParams chipLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
        chipLp.setMargins(dp(12), dp(12), 0, 0);
        hero.addView(chipLabel, chipLp);
        list.addView(hero, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(200)));

        // Its name, with a pencil to name it, and where it stands.
        LinearLayout nameRow = new LinearLayout(activity);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);
        nameRow.setPadding(0, dp(14), 0, 0);
        TextView name = text(draftName(), 22, TEXT, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        nameRow.addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, 0f));
        LinearLayout.LayoutParams pencilLp = new LinearLayout.LayoutParams(dp(18), dp(18));
        pencilLp.leftMargin = dp(8);
        nameRow.addView(new Glyph("pencil", TEXT2), pencilLp);
        nameRow.setContentDescription(current != null ? "Rename " + current.name : "Name and save this build");
        nameRow.setOnClickListener(v -> {
            if (current != null) renameBuild(current);
            else saveDraft();
        });
        list.addView(nameRow);
        TextView status = text(draftStatus(), 13, TEXT2, false);
        status.setPadding(0, dp(3), 0, 0);
        list.addView(status);

        LinearLayout actions = new LinearLayout(activity);
        actions.setPadding(0, dp(14), 0, 0);
        View save;
        if (current == null) {
            save = actionButton("Save", "save", true);
            save.setOnClickListener(v -> saveDraft());
        } else {
            save = actionButton("Saved", "check", false);
            ((TextView) ((LinearLayout) save).getChildAt(1)).setTextColor(GREEN);
            ((Glyph) ((LinearLayout) save).getChildAt(0)).setColor(GREEN);
            save.setOnClickListener(v -> renameBuild(current));
        }
        actions.addView(save, new LinearLayout.LayoutParams(0, dp(48), 1.2f));
        View share = actionButton("Share", "share", false);
        share.setOnClickListener(v -> openShare(draftName(), draftCode, new HashMap<>(draft)));
        LinearLayout.LayoutParams shareLp = new LinearLayout.LayoutParams(0, dp(48), 1f);
        shareLp.leftMargin = dp(8);
        actions.addView(share, shareLp);
        LinearLayout copy = actionButton("Copy", "copy", false);
        copy.setOnClickListener(v -> copyCode(draftCode, (TextView) copy.getChildAt(1)));
        LinearLayout.LayoutParams copyLp = new LinearLayout.LayoutParams(0, dp(48), 1f);
        copyLp.leftMargin = dp(8);
        actions.addView(copy, copyLp);
        list.addView(actions);

        // Your builds, two by two, and a tile to load one from a code.
        List<SavedBuilds.Build> builds = savedBuilds();
        LinearLayout head = new LinearLayout(activity);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(4), dp(24), dp(4), dp(10));
        head.addView(cond("Your builds", 12, TEXT2), new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        list.addView(head);

        List<View> tiles = new ArrayList<>();
        for (SavedBuilds.Build build : builds) {
            Map<String, Integer> values;
            try {
                values = loadable(BuildCode.decode(build.code));
            } catch (BuildCode.BadCode e) {
                continue;
            }
            tiles.add(buildTile(build, values, build.code.equals(barCode), build.code.equals(draftCode)));
        }
        // Counts the builds shown: one this version can't read is left out.
        if (!tiles.isEmpty()) head.addView(text(String.valueOf(tiles.size()), 13, TEXT3, false));
        tiles.add(loadTile());
        for (int i = 0; i < tiles.size(); i += 2) {
            LinearLayout row = new LinearLayout(activity);
            row.setBaselineAligned(false);
            for (int k = 0; k < 2; k++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
                if (k == 1) lp.leftMargin = dp(10);
                row.addView(i + k < tiles.size() ? tiles.get(i + k) : new View(activity), lp);
            }
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) rowLp.topMargin = dp(10);
            list.addView(row, rowLp);
        }
        if (builds.isEmpty()) {
            TextView note = text("Save a build and it shows up here, ready to load again or share.", 13, TEXT2, false);
            note.setLineSpacing(0, 1.15f);
            note.setPadding(dp(4), dp(12), dp(4), 0);
            list.addView(note);
        }
    }

    /** A wide rounded button with a glyph and a label: the hero's Save, Share and Copy. */
    private LinearLayout actionButton(String label, String glyph, boolean primary) {
        LinearLayout b = new LinearLayout(activity);
        b.setGravity(Gravity.CENTER);
        b.setBackground(round(primary ? ACCENT : TRACK, dp(24)));
        int color = primary ? Color.WHITE : TEXT;
        b.addView(new Glyph(glyph, color), new LinearLayout.LayoutParams(dp(18), dp(18)));
        TextView t = text(label, 15, color, true);
        t.setPadding(dp(8), 0, 0, 0);
        b.addView(t);
        b.setContentDescription(label);
        pressable(b);
        return b;
    }

    private void copyCode(String code, TextView label) {
        android.content.ClipboardManager clipboard = (android.content.ClipboardManager)
                activity.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
        if (clipboard == null) return;
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Build code", code));
        CharSequence was = label.getText();
        int color = label.getCurrentTextColor();
        label.setText("Copied");
        label.setTextColor(GREEN);
        label.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        handler.postDelayed(() -> {
            label.setText(was);
            label.setTextColor(color);
        }, 1600);
    }

    /** A saved build: its bar on a small stage, its name and where it stands. Tap to load it. */
    private View buildTile(SavedBuilds.Build build, Map<String, Integer> values, boolean onBar, boolean inGarage) {
        LinearLayout tile = new LinearLayout(activity);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setBackground(round(SURFACE, dp(16)));
        tile.setClipToOutline(true);
        if (onBar) {
            GradientDrawable ring = new GradientDrawable();
            ring.setCornerRadius(dp(16));
            ring.setStroke(dp(2), GREEN);
            tile.setForeground(ring);
        }
        tile.addView(realStage(values, 360, 0, false),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(92)));

        LinearLayout info = new LinearLayout(activity);
        info.setGravity(Gravity.CENTER_VERTICAL);
        info.setPadding(dp(11), dp(8), dp(2), dp(10));
        LinearLayout words = new LinearLayout(activity);
        words.setOrientation(LinearLayout.VERTICAL);
        TextView name = text(build.name, 14, TEXT, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        words.addView(name);
        String state = onBar ? "On your bar" : inGarage ? "In the garage" : savedLabel(build.savedAt);
        LinearLayout stateRow = new LinearLayout(activity);
        stateRow.setGravity(Gravity.CENTER_VERTICAL);
        stateRow.setPadding(0, dp(3), 0, 0);
        if (onBar || inGarage) {
            View dot = new View(activity);
            dot.setBackground(round(onBar ? GREEN : ACCENT, dp(4)));
            LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(7), dp(7));
            dotLp.rightMargin = dp(5);
            stateRow.addView(dot, dotLp);
        }
        TextView stateText = text(state, 12, onBar ? GREEN : inGarage ? ACCENT : TEXT2, onBar || inGarage);
        stateText.setSingleLine(true);
        stateRow.addView(stateText);
        words.addView(stateRow);
        info.addView(words, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Glyph more = new Glyph("dots", TEXT2);
        more.setPadding(dp(9), dp(9), dp(9), dp(9));
        more.setContentDescription("More for " + build.name);
        more.setOnClickListener(v -> buildMenu(build));
        info.addView(more, new LinearLayout.LayoutParams(dp(38), dp(38)));
        tile.addView(info);

        tile.setContentDescription(build.name + ", " + state + ". Opens it in the garage.");
        tile.setOnClickListener(v -> loadBuild(build.name, build.code, values));
        tile.setOnLongClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            buildMenu(build);
            return true;
        });
        pressable(tile);
        return tile;
    }

    private static String savedLabel(long at) {
        if (at <= 0) return "Saved";
        java.util.Locale locale = java.util.Locale.getDefault();
        String pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "dMMM");
        return "Saved " + new java.text.SimpleDateFormat(pattern, locale).format(new java.util.Date(at));
    }

    /** The last tile: a dashed outline that opens the sheet to paste a code. */
    private View loadTile() {
        LinearLayout tile = new LinearLayout(activity);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setMinimumHeight(dp(146));
        GradientDrawable dashed = new GradientDrawable();
        dashed.setCornerRadius(dp(16));
        dashed.setStroke(Math.max(2, dp(1.5f)), 0xFF3A3A3C, dp(6), dp(5));
        tile.setBackground(dashed);
        tile.addView(new Glyph("paste", ACCENT), new LinearLayout.LayoutParams(dp(24), dp(24)));
        TextView t = text("Load from a code", 14, ACCENT, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(8), 0, 0);
        tile.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        tile.setContentDescription("Load a build from a code");
        tile.setOnClickListener(v -> loadSheet());
        pressable(tile);
        return tile;
    }

    /** {@code values} over the draft: the look settings a code leaves out keep what the draft has. */
    private Map<String, Integer> loadable(Map<String, Integer> values) {
        Map<String, Integer> merged = new HashMap<>(draft);
        merged.putAll(values);
        return merged;
    }

    /** Opens a build in the garage as the draft, with a few seconds to undo it. Nothing is stored. */
    private void loadBuild(String name, String code, Map<String, Integer> values) {
        Map<String, Integer> before = new HashMap<>(draft);
        String wasCode = loadedCode, wasName = loadedName;
        loadedCode = code;
        loadedName = name;
        closeBuilds();
        setAll(values);
        showToast("“" + name + "” is in the garage", () -> {
            loadedCode = wasCode;
            loadedName = wasName;
            setAll(before);
        });
    }

    /** A glyph drawn in a 24 unit box: the page's icons, and the stage's tab icons. */
    private static void drawGlyph(Canvas canvas, Paint paint, String kind, float left, float top, float size, int color) {
        canvas.save();
        canvas.translate(left, top);
        canvas.scale(size / 24f, size / 24f);
        paint.setColor(color);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        Path p = new Path();
        switch (kind) {
            case "save":
                p.moveTo(6, 4);
                p.lineTo(18, 4);
                p.lineTo(18, 20);
                p.lineTo(12, 16);
                p.lineTo(6, 20);
                p.close();
                break;
            case "check":
                p.moveTo(5, 12.5f);
                p.lineTo(10, 17);
                p.lineTo(19, 7);
                break;
            case "share":
                p.moveTo(12, 3);
                p.lineTo(12, 15);
                p.moveTo(7.5f, 7.5f);
                p.lineTo(12, 3);
                p.lineTo(16.5f, 7.5f);
                p.moveTo(7, 11);
                p.lineTo(5, 11);
                p.lineTo(5, 20);
                p.lineTo(19, 20);
                p.lineTo(19, 11);
                p.lineTo(17, 11);
                break;
            case "copy":
                p.addRoundRect(new RectF(8, 8, 20, 20), 3, 3, Path.Direction.CW);
                p.moveTo(16, 8);
                p.lineTo(16, 4);
                p.lineTo(4, 4);
                p.lineTo(4, 16);
                p.lineTo(8, 16);
                break;
            case "pencil":
                p.moveTo(5, 19);
                p.lineTo(6, 15);
                p.lineTo(16, 5);
                p.lineTo(19, 8);
                p.lineTo(9, 18);
                p.close();
                break;
            case "paste":
                p.addRoundRect(new RectF(5, 5, 19, 21), 3, 3, Path.Direction.CW);
                canvas.drawPath(p, paint);
                p.reset();
                paint.setStyle(Paint.Style.FILL);
                p.addRoundRect(new RectF(9, 3, 15, 7), 1.5f, 1.5f, Path.Direction.CW);
                break;
            case "dots":
                paint.setStyle(Paint.Style.FILL);
                for (int i = 0; i < 3; i++) p.addCircle(6 + 6 * i, 12, 1.8f, Path.Direction.CW);
                break;
            case "home":
                p.moveTo(4, 11);
                p.lineTo(12, 5);
                p.lineTo(20, 11);
                p.lineTo(20, 19);
                p.lineTo(4, 19);
                p.close();
                break;
            case "reels":
                p.addRoundRect(new RectF(4, 4, 20, 20), 5, 5, Path.Direction.CW);
                canvas.drawPath(p, paint);
                p.reset();
                paint.setStyle(Paint.Style.FILL);
                p.moveTo(10, 9);
                p.lineTo(15, 12);
                p.lineTo(10, 15);
                p.close();
                break;
            case "send":
                p.moveTo(4, 12);
                p.lineTo(20, 5);
                p.lineTo(14, 21);
                p.lineTo(11, 15);
                p.close();
                break;
            case "search":
                p.addCircle(11, 11, 6, Path.Direction.CW);
                p.moveTo(16, 16);
                p.lineTo(20, 20);
                break;
            case "profile":
                paint.setStyle(Paint.Style.FILL);
                paint.setAlpha(Math.round(Color.alpha(color) * 0.85f));
                p.addCircle(12, 12, 8, Path.Direction.CW);
                break;
            default:
                break;
        }
        canvas.drawPath(p, paint);
        canvas.restore();
        paint.setStyle(Paint.Style.FILL);
    }

    /** One glyph as a view, filling its padded size. */
    private final class Glyph extends View {
        private final String kind;
        private int color;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Glyph(String kind, int color) {
            super(activity);
            this.kind = kind;
            this.color = color;
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void setColor(int color) {
            this.color = color;
            invalidate();
        }

        @Override
        public void setOnClickListener(OnClickListener l) {
            super.setOnClickListener(l);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float size = Math.min(getWidth() - getPaddingLeft() - getPaddingRight(),
                    getHeight() - getPaddingTop() - getPaddingBottom());
            drawGlyph(canvas, paint, kind, getPaddingLeft(), getPaddingTop(), size, color);
        }
    }

    /**
     * The real stage, as in the garage: the bar drawn in {@code values} over the feed, laid out
     * {@code virtualDp} wide and scaled to fit, so a small one shows the same as a big one. A
     * still draws until its glass has settled and stops; a live one keeps the feed moving and
     * takes touches (a tap moves the selection). Rounded by {@code corner}.
     */
    private View realStage(Map<String, Integer> values, float virtualDp, float corner, boolean live) {
        NavbarStyle style = NavbarStyle.withOverrides(values);
        NavbarPreview preview = NavbarPreview.garage(activity, () -> style);
        preview.garageTheme(true);
        preview.garageBackdrop(0);
        if (!live) preview.still();
        preview.setPivotX(0);
        preview.setPivotY(0);
        int virtualW = dp(virtualDp);
        FrameLayout box = new FrameLayout(activity) {
            @Override
            public boolean onInterceptTouchEvent(MotionEvent e) {
                // A still is a picture: touches go to what holds it, e.g. a tile to load.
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
        if (corner > 0) {
            box.setBackground(round(BG, corner));
            box.setClipToOutline(true);
        }
        box.setClipChildren(true);
        box.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        box.addView(preview, new FrameLayout.LayoutParams(virtualW, Math.round(virtualW * 0.55f)));
        // A still is kept as a picture once settled: scrolling moves it without drawing the glass.
        if (!live) box.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        return box;
    }

    /** A text field in the garage's look: dark and rounded, ringed in blue while typing. */
    private android.widget.EditText field(String hint, float sp) {
        android.widget.EditText field = new android.widget.EditText(activity);
        field.setHint(hint);
        field.setTextColor(TEXT);
        field.setHintTextColor(TEXT3);
        field.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        field.setSingleLine(true);
        GradientDrawable bg = round(CARD, dp(12));
        bg.setStroke(dp(2), CARD);
        field.setBackground(bg);
        field.setOnFocusChangeListener((v, has) -> bg.setStroke(dp(2), has ? ACCENT : CARD));
        field.setPadding(dp(14), dp(13), dp(14), dp(13));
        field.setHighlightColor(0x660095F6);
        if (Build.VERSION.SDK_INT >= 29) {
            GradientDrawable cursor = new GradientDrawable();
            cursor.setColor(ACCENT);
            cursor.setSize(dp(2), dp(20));
            field.setTextCursorDrawable(cursor);
        }
        return field;
    }

    /** The last text pasted in, whole, for the build's name in it. */
    private String pendingPaste;

    /** A loaded build's name: yours or a starter's, the one in the shared message, or "Shared build". */
    private String nameFor(String typed, String code, Map<String, Integer> values) {
        SavedBuilds.Build mine = savedBuildOf(values);
        if (mine != null) return mine.name;
        String preset = NavbarStyle.presetMatching(values);
        if (preset != null) return preset;
        String pastedCode = BuildCode.find(pendingPaste);
        String message = pastedCode != null && pastedCode.equalsIgnoreCase(BuildCode.find(typed)) ? pendingPaste : typed;
        String name = BuildCode.nameIn(message);
        return name != null ? name : "Shared build";
    }

    // Sheets: share, a name, a code to load, a build's menu. One at a time, in the garage's look.

    /**
     * Opens a sheet, the menu's own (it springs up, drags down to close), with its handle and a
     * title unless null, and returns it to fill. {@code typing}: it has a field to type in.
     */
    private LinearLayout openSheet(String title, boolean typing) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(SURFACE);
        float r = dp(26);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        card.setBackground(bg);
        card.setPadding(dp(16), dp(8), dp(16), dp(16));
        View handle = new View(activity);
        handle.setBackground(round(0xFF3A3A3C, dp(3)));
        LinearLayout.LayoutParams handleLp = new LinearLayout.LayoutParams(dp(36), dp(5));
        handleLp.gravity = Gravity.CENTER_HORIZONTAL;
        handleLp.bottomMargin = dp(14);
        card.addView(handle, handleLp);
        if (title != null) {
            TextView head = text(title, 20, TEXT, true);
            head.setGravity(Gravity.CENTER);
            head.setSingleLine(true);
            head.setEllipsize(TextUtils.TruncateAt.END);
            card.addView(head, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        Runnable show = () -> {
            Runnable[] mine = new Runnable[1];
            mine[0] = app.southstar21.extension.instagram.settings.BottomSheet.present(activity, card, 0.45f, true,
                    typing, () -> {
                        if (sheetClose == mine[0]) sheetClose = null;
                        sheetUp = false;
                        // A sheet opened from this one (Rename from a build's menu) comes up now
                        // it's gone, not over it while it slides away.
                        Runnable next = nextSheet;
                        nextSheet = null;
                        if (next != null && buildsPage != null) next.run();
                    });
            sheetClose = mine[0];
            sheetUp = true;
        };
        if (sheetUp) {
            nextSheet = show;
            closeSheet();
        } else {
            show.run();
        }
        return card;
    }

    private void closeSheet() {
        Runnable close = sheetClose;
        sheetClose = null;
        if (close != null) close.run();
    }

    private TextView sheetText(String s) {
        TextView say = text(s, 14, TEXT2, false);
        say.setGravity(Gravity.CENTER);
        say.setLineSpacing(0, 1.15f);
        say.setPadding(dp(8), dp(8), dp(8), 0);
        return say;
    }

    /** Two buttons side by side at the bottom of a sheet. */
    private LinearLayout sheetButtons(View left, View right) {
        LinearLayout row = new LinearLayout(activity);
        row.addView(left, new LinearLayout.LayoutParams(0, dp(50), 1f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(50), 1f);
        lp.leftMargin = dp(10);
        row.addView(right, lp);
        return row;
    }

    private LinearLayout.LayoutParams below(int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(top);
        return lp;
    }

    /** A build's menu: share, rename or delete it. */
    private void buildMenu(SavedBuilds.Build build) {
        LinearLayout card = openSheet(build.name, false);
        LinearLayout group = new LinearLayout(activity);
        group.setOrientation(LinearLayout.VERTICAL);
        group.setBackground(round(CARD, dp(14)));
        // Share opens the share sheet, which also shares to Community when that's there.
        String[] items = {"Share", "Rename", "Delete"};
        String[] glyphs = {"share", "pencil", null};
        int delete = items.length - 1;
        for (int i = 0; i < items.length; i++) {
            if (i > 0) {
                View line = new View(activity);
                line.setBackgroundColor(TRACK);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
                lp.leftMargin = dp(16);
                group.addView(line, lp);
            }
            LinearLayout row = new LinearLayout(activity);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(16), 0, dp(16), 0);
            row.addView(text(items[i], 17, i == delete ? RED : TEXT, false), new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (glyphs[i] != null) row.addView(new Glyph(glyphs[i], TEXT2), new LinearLayout.LayoutParams(dp(20), dp(20)));
            String item = items[i];
            row.setOnClickListener(v -> {
                if ("Share".equals(item)) {
                    try {
                        openShare(build.name, build.code, loadable(BuildCode.decode(build.code)));
                    } catch (BuildCode.BadCode ignored) {
                        closeSheet();
                    }
                } else if ("Rename".equals(item)) {
                    renameBuild(build);
                } else {
                    closeSheet();
                    deleteBuild(build);
                }
            });
            group.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));
        }
        card.addView(group, below(18));
    }

    private void deleteBuild(SavedBuilds.Build build) {
        int index = 0;
        List<SavedBuilds.Build> builds = savedBuilds();
        for (int i = 0; i < builds.size(); i++) if (builds.get(i).code.equals(build.code)) index = i;
        int at = index;
        SavedBuilds.remove(build.code);
        savedBuildsChanged();
        showToast("Deleted “" + build.name + "”", () -> {
            SavedBuilds.restore(at, build);
            savedBuildsChanged();
        });
    }

    private void saveDraft() {
        nameSheet("Save build", "Keeps it here to load again or share", suggestedName(), "Save",
                new HashMap<>(draft), name -> {
                    SavedBuilds.add(name, BuildCode.encode(draft));
                    loadedCode = null;
                    savedBuildsChanged();
                });
    }

    private void renameBuild(SavedBuilds.Build build) {
        Map<String, Integer> values;
        try {
            values = loadable(BuildCode.decode(build.code));
        } catch (BuildCode.BadCode e) {
            return;
        }
        nameSheet("Rename build", null, build.name, "Rename", values, name -> {
            SavedBuilds.rename(build.code, name);
            savedBuildsChanged();
        });
    }

    /** The draft's name, made unique among the saved builds. */
    private String suggestedName() {
        String base = draftName();
        if (base.equals("My build, edited")) base = "My build";
        java.util.Set<String> taken = new java.util.HashSet<>();
        for (SavedBuilds.Build b : savedBuilds()) taken.add(b.name);
        String name = base;
        for (int n = 2; taken.contains(name); n++) name = base + " " + n;
        return name;
    }

    private interface NameCallback {
        void named(String name);
    }

    /**
     * Asks for a name in a sheet over the keyboard: the build small, a title and what saving
     * does, the name all selected, with a button to clear it.
     */
    private void nameSheet(String title, String say, String start, String ok, Map<String, Integer> values,
                           NameCallback then) {
        LinearLayout card = openSheet(null, true);
        LinearLayout head = new LinearLayout(activity);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(realStage(values, 360, dp(10), false),
                new LinearLayout.LayoutParams(dp(72), dp(46)));
        LinearLayout words = new LinearLayout(activity);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPadding(dp(12), 0, 0, 0);
        words.addView(text(title, 18, TEXT, true));
        if (say != null) {
            TextView sub = text(say, 13, TEXT2, false);
            sub.setPadding(0, dp(2), 0, 0);
            words.addView(sub);
        }
        head.addView(words);
        card.addView(head);

        FrameLayout box = new FrameLayout(activity);
        android.widget.EditText field = field("Name", 17);
        field.setPadding(dp(14), dp(13), dp(44), dp(13));
        field.setText(start);
        field.setSelectAllOnFocus(true);
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        field.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(40)});
        box.addView(field, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        View clear = new View(activity) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override
            protected void onDraw(Canvas canvas) {
                float c = getWidth() / 2f, r = dp(11);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xFF48484A);
                canvas.drawCircle(c, c, r, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(1.8f));
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setColor(SURFACE);
                float k = dp(4);
                canvas.drawLine(c - k, c - k, c + k, c + k, paint);
                canvas.drawLine(c + k, c - k, c - k, c + k, paint);
            }
        };
        clear.setContentDescription("Clear the name");
        clear.setOnClickListener(v -> field.setText(""));
        FrameLayout.LayoutParams clearLp = new FrameLayout.LayoutParams(dp(40), dp(40), Gravity.END | Gravity.CENTER_VERTICAL);
        clearLp.rightMargin = dp(4);
        box.addView(clear, clearLp);
        clear.setVisibility(start.isEmpty() ? View.GONE : View.VISIBLE);
        card.addView(box, below(16));

        TextView cancel = sheetButton("Cancel", false);
        cancel.setOnClickListener(v -> closeSheet());
        TextView done = sheetButton(ok, true);
        card.addView(sheetButtons(cancel, done), below(14));

        field.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                clear.setVisibility(s.length() == 0 ? View.GONE : View.VISIBLE);
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
            }
        });
        Runnable finish = () -> {
            String name = SavedBuilds.clean(field.getText().toString());
            closeSheet();
            then.named(name);
            done.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        };
        done.setOnClickListener(v -> finish.run());
        field.setOnEditorActionListener((v, actionId, event) -> {
            finish.run();
            return true;
        });
        // The keyboard comes up with the sheet.
        field.post(() -> {
            field.requestFocus();
            android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager)
                    activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(field, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
        });
    }

    /** A full width button for a sheet. */
    private TextView sheetButton(String s, boolean primary) {
        TextView b = text(s, 16, primary ? Color.WHITE : TEXT, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(round(primary ? ACCENT : TRACK, dp(25)));
        pressable(b);
        return b;
    }

    /** A button for a sheet with a glyph before its label. */
    private LinearLayout sheetAction(String label, String glyph, boolean primary) {
        LinearLayout b = actionButton(label, glyph, primary);
        b.setBackground(round(primary ? ACCENT : TRACK, dp(25)));
        return b;
    }

    /** The sheet to paste a code: Paste reads the clipboard and loads it right away. */
    private void loadSheet() {
        LinearLayout card = openSheet("Load a build", true);
        card.addView(sheetText("Paste a code someone shared. It opens in the garage first, "
                + "and nothing changes until you tap Apply."));
        android.widget.EditText field = field("SS21-G1-…", 16);
        field.setTypeface(Typeface.MONOSPACE);
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                | android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        field.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_GO);
        field.setContentDescription("Build code");
        card.addView(field, below(16));
        TextView error = text("", 13, RED, false);
        error.setPadding(dp(4), dp(8), dp(4), 0);
        error.setVisibility(View.GONE);
        card.addView(error);
        LinearLayout paste = sheetAction("Paste", "paste", false);
        TextView load = sheetButton("Load", true);
        card.addView(sheetButtons(paste, load), below(14));

        Runnable tryLoad = () -> {
            String text = field.getText().toString();
            try {
                Map<String, Integer> values = loadable(BuildCode.decode(text));
                String code = BuildCode.encode(values);
                String name = nameFor(text, code, values);
                closeSheet();
                loadBuild(name, code, values);
            } catch (BuildCode.BadCode e) {
                error.setText(e.getMessage());
                error.setVisibility(View.VISIBLE);
                field.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            }
        };
        load.setOnClickListener(v -> tryLoad.run());
        field.setOnEditorActionListener((v, actionId, event) -> {
            tryLoad.run();
            return true;
        });
        field.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                if (error.getVisibility() != View.GONE) error.setVisibility(View.GONE);
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
            }
        });
        paste.setOnClickListener(v -> {
            android.content.ClipboardManager clipboard = (android.content.ClipboardManager)
                    activity.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
            android.content.ClipData clip = clipboard != null ? clipboard.getPrimaryClip() : null;
            CharSequence pasted = clip != null && clip.getItemCount() > 0 ? clip.getItemAt(0).coerceToText(activity) : null;
            if (pasted == null || pasted.length() == 0) {
                error.setText("Nothing to paste: copy a build code first.");
                error.setVisibility(View.VISIBLE);
                return;
            }
            // A whole shared message: keep its name, show only the code.
            String code = BuildCode.find(pasted.toString());
            pendingPaste = pasted.toString();
            field.setText(code != null ? code : pasted.toString());
            field.setSelection(field.getText().length());
            if (code != null) tryLoad.run();
        });
    }

    /** The share sheet: the build, its code to copy, and Send to share it with its name. */
    private void openShare(String name, String code, Map<String, Integer> values) {
        LinearLayout card = openSheet("Share “" + name + "”", false);
        View preview = realStage(values, 360, dp(18), false);
        LinearLayout.LayoutParams previewLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(140));
        previewLp.topMargin = dp(14);
        card.addView(preview, previewLp);

        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setBackground(round(CARD, dp(16)));
        box.setPadding(dp(10), dp(16), dp(10), dp(14));
        TextView label = cond("Build code", 11, TEXT3);
        box.addView(label);
        TextView codeText = text(code, 18, TEXT, true);
        codeText.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        codeText.setGravity(Gravity.CENTER);
        codeText.setPadding(0, dp(8), 0, 0);
        box.addView(codeText);
        TextView say = text("Holds every tuning value. Paste it into any garage.", 12, TEXT2, false);
        say.setGravity(Gravity.CENTER);
        say.setPadding(0, dp(8), 0, 0);
        box.addView(say);
        card.addView(box, below(14));

        // With Community themes: for everyone, after a look. Not saved first: sending is enough.
        boolean community = app.southstar21.extension.instagram.community.CommunityPatch.isIncluded();
        if (community) {
            LinearLayout everyone = sheetAction("Share to Community", "send", true);
            everyone.setOnClickListener(v -> {
                closeSheet();
                // Once this sheet has gone down.
                handler.postDelayed(() -> app.southstar21.extension.instagram.community.Community
                        .shareBuild(activity, name, code), 280);
            });
            LinearLayout.LayoutParams everyoneLp = below(14);
            everyoneLp.height = dp(50);
            card.addView(everyone, everyoneLp);
        }
        LinearLayout copy = sheetAction("Copy", "copy", false);
        copy.setOnClickListener(v -> copyCode(code, (TextView) copy.getChildAt(1)));
        LinearLayout send = sheetAction("Send", "share", !community);
        send.setOnClickListener(v -> {
            android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(android.content.Intent.EXTRA_TEXT, BuildCode.message(name, code));
            try {
                activity.startActivity(android.content.Intent.createChooser(intent, "Share “" + name + "”"));
            } catch (RuntimeException ignored) {
                // Nothing to share with: the code is still there to copy.
            }
        });
        card.addView(sheetButtons(copy, send), below(community ? 10 : 14));
    }

    // endregion

    // region Builds

    // The Builds section: two big buttons, Starter builds and My builds, each opening a shelf of
    // chips under them. One shelf is open at a time; which one stays while the app runs.
    private static final int SHELF_NONE = -1, SHELF_STARTER = 0, SHELF_MINE = 1;
    private static int openShelf = SHELF_NONE;
    private final LinearLayout[] shelfButtons = new LinearLayout[2];
    private final TextView[] shelfTitles = new TextView[2];
    private final ImageView[] shelfChevrons = new ImageView[2];
    private TextView mineCount;
    private FrameLayout shelf;
    private ValueAnimator shelfAnim;
    /** My builds' shelf: chips two by two, or a note with none saved. */
    private LinearLayout savedRow;
    private final List<TextView> savedChips = new ArrayList<>();

    private View presets() {
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(4), dp(16), 0);
        LinearLayout head = new LinearLayout(activity);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(cond("Builds", 12, TEXT2), new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(buildsLink());
        box.addView(head);

        LinearLayout buttons = new LinearLayout(activity);
        buttons.addView(shelfButton(SHELF_STARTER), new LinearLayout.LayoutParams(0, dp(60), 1f));
        LinearLayout.LayoutParams mineLp = new LinearLayout.LayoutParams(0, dp(60), 1f);
        mineLp.leftMargin = dp(8);
        buttons.addView(shelfButton(SHELF_MINE), mineLp);
        LinearLayout.LayoutParams buttonsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        buttonsLp.topMargin = dp(2);
        box.addView(buttons, buttonsLp);

        shelf = new FrameLayout(activity);
        presetStrip = new PresetStrip();
        FrameLayout.LayoutParams stripLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(78));
        stripLp.topMargin = dp(8);
        shelf.addView(presetStrip, stripLp);
        savedRow = new LinearLayout(activity);
        savedRow.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams savedLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        savedLp.topMargin = dp(8);
        shelf.addView(savedRow, savedLp);
        box.addView(shelf, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0));
        fillSavedRow();
        showShelf(openShelf, false);
        return box;
    }

    /** A big button over a shelf: a picture of what's in it, its name and count, and a chevron. */
    private LinearLayout shelfButton(int which) {
        boolean starter = which == SHELF_STARTER;
        LinearLayout b = new LinearLayout(activity);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setPadding(dp(12), 0, dp(10), 0);
        if (starter) {
            b.addView(new Swatch(), new LinearLayout.LayoutParams(dp(34), dp(34)));
        } else {
            FrameLayout tile = new FrameLayout(activity);
            tile.setBackground(round(TRACK, dp(17)));
            tile.addView(new Glyph("save", ACCENT_LIGHT), new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
            b.addView(tile, new LinearLayout.LayoutParams(dp(34), dp(34)));
        }
        LinearLayout words = new LinearLayout(activity);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPadding(dp(10), 0, dp(4), 0);
        TextView title = text(starter ? "Starter builds" : "My builds", 15, TEXT, true);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        words.addView(title);
        TextView count = text(starter ? NavbarStyle.PRESETS.size() + " to start from" : "", 12, TEXT2, false);
        count.setSingleLine(true);
        words.addView(count);
        b.addView(words, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageView chevron = new ImageView(activity);
        chevron.setImageDrawable(Icons.chevron(TEXT2, density, false));
        chevron.setRotation(90);
        b.addView(chevron, new LinearLayout.LayoutParams(dp(18), dp(18)));
        b.setOnClickListener(v -> {
            tick(b);
            showShelf(openShelf == which ? SHELF_NONE : which, true);
        });
        pressable(b);
        shelfButtons[which] = b;
        shelfTitles[which] = title;
        shelfChevrons[which] = chevron;
        if (!starter) mineCount = count;
        return b;
    }

    private static void tick(View v) {
        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
    }

    /** The starter builds' colors, four dots in a ring: the picture on their button. */
    private final class Swatch extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Swatch() {
            super(activity);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float r = getWidth() / 2f;
            paint.setColor(TRACK);
            canvas.drawCircle(r, r, r, paint);
            String[] names = {"Clear", "Bold", "Minimal", "Neon"};
            float d = 5.5f * density, off = 5.5f * density;
            float[][] at = {{-off, -off}, {off, -off}, {-off, off}, {off, off}};
            for (int i = 0; i < names.length; i++) {
                Integer c = PRESET_COLORS.get(names[i]);
                paint.setColor(c != null ? c : TEXT2);
                canvas.drawCircle(r + at[i][0], r + at[i][1], d / 1.6f + 1.2f * density, paint);
            }
        }
    }

    /** Opens a shelf (or none), sliding it open or shut and popping its chips in. */
    private void showShelf(int which, boolean animate) {
        openShelf = which;
        for (int i = 0; i < 2; i++) {
            boolean on = i == which;
            GradientDrawable bg = round(on ? 0x260095F6 : CARD, dp(18));
            if (on) bg.setStroke(Math.round(1.5f * density), ACCENT);
            shelfButtons[i].setBackground(bg);
            shelfTitles[i].setTextColor(on ? ACCENT_LIGHT : TEXT);
            shelfButtons[i].setContentDescription(shelfTitles[i].getText() + (on ? ", open" : ", closed"));
            float turn = on ? 270 : 90;
            if (animate) shelfChevrons[i].animate().rotation(turn).setDuration(280).setInterpolator(EASE).start();
            else shelfChevrons[i].setRotation(turn);
        }
        if (shelfAnim != null) shelfAnim.cancel();
        ViewGroup.LayoutParams lp = shelf.getLayoutParams();
        if (which != SHELF_NONE) {
            presetStrip.setVisibility(which == SHELF_STARTER ? View.VISIBLE : View.GONE);
            savedRow.setVisibility(which == SHELF_MINE ? View.VISIBLE : View.GONE);
            presetStrip.setAlpha(1f);
            savedRow.setAlpha(1f);
        }
        if (!animate || shelf.getWidth() == 0) {
            lp.height = which == SHELF_NONE ? 0 : ViewGroup.LayoutParams.WRAP_CONTENT;
            shelf.setLayoutParams(lp);
            return;
        }
        int target = 0;
        if (which != SHELF_NONE) {
            shelf.measure(View.MeasureSpec.makeMeasureSpec(shelf.getWidth(), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
            target = shelf.getMeasuredHeight() + dp(2);
            if (which == SHELF_STARTER) presetStrip.reveal();
            else revealSaved();
        } else {
            presetStrip.animate().alpha(0f).setDuration(140).start();
            savedRow.animate().alpha(0f).setDuration(140).start();
        }
        int from = shelf.getHeight();
        ValueAnimator anim = ValueAnimator.ofInt(from, target);
        anim.setDuration(which == SHELF_NONE ? 240 : 360);
        anim.setInterpolator(EASE);
        anim.addUpdateListener(a -> {
            lp.height = (int) a.getAnimatedValue();
            shelf.setLayoutParams(lp);
        });
        anim.addListener(new AnimatorListenerAdapter() {
            private boolean cancelled;

            @Override
            public void onAnimationCancel(Animator animation) {
                cancelled = true;
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                if (cancelled) return;
                // Open: as tall as it needs, so a build saved or deleted while open fits.
                if (openShelf != SHELF_NONE) {
                    lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                    shelf.setLayoutParams(lp);
                }
            }
        });
        shelfAnim = anim;
        anim.start();
    }

    /** My builds' chips pop in one after another. */
    private void revealSaved() {
        for (int i = 0; i < savedRow.getChildCount(); i++) {
            View row = savedRow.getChildAt(i);
            if (!(row instanceof LinearLayout)) {
                row.setAlpha(0f);
                row.animate().alpha(1f).setStartDelay(80).setDuration(240).start();
            }
        }
        for (int i = 0; i < savedChips.size(); i++) {
            TextView chip = savedChips.get(i);
            chip.setAlpha(0f);
            chip.setScaleX(0.8f);
            chip.setScaleY(0.8f);
            chip.setTranslationY(-dp(8));
            chip.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
                    .setStartDelay(40L * Math.min(i, 8)).setDuration(340).setInterpolator(SPRING).start();
        }
    }

    private void fillSavedRow() {
        if (savedRow == null) return;
        savedRow.removeAllViews();
        savedChips.clear();
        LinearLayout row = null;
        for (SavedBuilds.Build build : savedBuilds()) {
            Map<String, Integer> values;
            try {
                values = loadable(BuildCode.decode(build.code));
            } catch (BuildCode.BadCode e) {
                continue;
            }
            TextView chip = text(build.name, 14, TEXT, false);
            chip.setSingleLine(true);
            chip.setEllipsize(TextUtils.TruncateAt.END);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(12), 0, dp(12), 0);
            chip.setTag(build.code);
            chip.setContentDescription("Load " + build.name);
            chip.setOnClickListener(v -> loadBuild(build.name, build.code, values));
            boolean first = savedChips.size() % 2 == 0;
            if (first) {
                row = new LinearLayout(activity);
                LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(36));
                if (!savedChips.isEmpty()) rowLp.topMargin = dp(6);
                savedRow.addView(row, rowLp);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            if (!first) lp.leftMargin = dp(6);
            row.addView(chip, lp);
            savedChips.add(chip);
        }
        // An odd one out keeps its half width.
        if (row != null && row.getChildCount() == 1) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, 1, 1f);
            lp.leftMargin = dp(6);
            row.addView(new View(activity), lp);
        }
        int n = savedChips.size();
        if (n == 0) {
            TextView none = text("Nothing here yet. Save a build in Save and share, or add one from Community.",
                    13, TEXT2, false);
            none.setGravity(Gravity.CENTER);
            none.setPadding(dp(12), dp(10), dp(12), dp(10));
            none.setBackground(round(CARD, dp(16)));
            savedRow.addView(none, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        if (mineCount != null) mineCount.setText(n == 0 ? "None yet" : n == 1 ? "1 saved" : n + " saved");
        markSavedRow();
    }

    /** Rings the build that's in the garage now, like the starter chips. */
    private void markSavedRow() {
        if (savedChips.isEmpty()) return;
        String code = BuildCode.encode(draft);
        for (TextView chip : savedChips) {
            boolean on = code.equals(chip.getTag());
            GradientDrawable bg = round(on ? 0x330095F6 : CARD, dp(18));
            if (on) bg.setStroke(Math.round(1.5f * density), ACCENT);
            chip.setBackground(bg);
            chip.setTextColor(on ? ACCENT_LIGHT : TEXT);
            chip.setTypeface(on ? BOLD : Typeface.DEFAULT);
        }
    }

    /** A build's name: the starter build it matches, or "My build". */
    private static String buildLabel(Map<String, Integer> values) {
        String preset = NavbarStyle.presetMatching(values);
        return preset != null ? preset : "My build";
    }

    private static Map<String, Integer> presetValues(String name) {
        Map<String, Integer> values = NavbarStyle.defaultValues();
        Map<String, Integer> preset = NavbarStyle.PRESETS.get(name);
        if (preset != null) values.putAll(preset);
        return values;
    }

    /**
     * The starter builds as a row of chips. Tap one to load it; slide a finger across them and a
     * the stage shows each build under it, keeping the one you let go on.
     */
    private final class PresetStrip extends View {
        private final List<String> names = new ArrayList<>(NavbarStyle.PRESETS.keySet());
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private int hover = -1;
        private Map<String, Integer> atDown;
        private String wasName;
        /** When the shelf opened, for the chips' pop in; 0 once they're all in. */
        private long revealAt;

        void reveal() {
            revealAt = android.os.SystemClock.uptimeMillis();
            invalidate();
        }

        PresetStrip() {
            super(activity);
            paint.setTextAlign(Paint.Align.LEFT);
            setContentDescription("Starter builds");
        }

        // To TalkBack: the build loaded, and an action to load each of them.
        @Override
        public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            if (Build.VERSION.SDK_INT >= 30) info.setStateDescription(buildLabel(draft));
            for (int i = 0; i < names.size(); i++) {
                info.addAction(new AccessibilityNodeInfo.AccessibilityAction(ACTION_BASE + i, "Load " + names.get(i)));
            }
        }

        @Override
        public boolean performAccessibilityAction(int action, Bundle arguments) {
            int i = action - ACTION_BASE;
            if (i < 0 || i >= names.size()) return super.performAccessibilityAction(action, arguments);
            setAll(presetValues(names.get(i)));
            return true;
        }

        /** Ids for the load-a-build actions; any not used by Android's own. */
        private static final int ACTION_BASE = 0x7f5a1000;
        /** Two rows of three, so each name has room. */
        private static final int COLUMNS = 3;

        private float gap() {
            return 6 * density;
        }

        private float chipWidth() {
            return (getWidth() - (COLUMNS - 1) * gap()) / COLUMNS;
        }

        private float chipHeight() {
            int rows = (names.size() + COLUMNS - 1) / COLUMNS;
            return (getHeight() - (rows - 1) * gap()) / rows;
        }

        private void chipRect(int i, RectF out) {
            float w = chipWidth(), h = chipHeight();
            float left = (i % COLUMNS) * (w + gap()), top = (i / COLUMNS) * (h + gap());
            out.set(left, top, left + w, top + h);
        }

        private int indexAt(float x, float y) {
            int col = Math.max(0, Math.min(COLUMNS - 1, (int) (x / (chipWidth() + gap()))));
            int row = Math.max(0, (int) (y / (chipHeight() + gap())));
            return Math.max(0, Math.min(names.size() - 1, row * COLUMNS + col));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            String current = NavbarStyle.presetMatching(draft);
            paint.setTextSize(14 * density);
            long now = android.os.SystemClock.uptimeMillis();
            for (int i = 0; i < names.size(); i++) {
                String name = names.get(i);
                chipRect(i, rect);
                float h = rect.height();
                int save = -1;
                if (revealAt != 0) {
                    float p = Math.max(0f, Math.min(1f, (now - revealAt - 40L * i) / 340f));
                    float e = SPRING.getInterpolation(p);
                    save = canvas.saveLayerAlpha(0, 0, getWidth(), getHeight(), Math.round(255 * Math.min(1f, p * 1.8f)));
                    float s = 0.8f + 0.2f * e;
                    canvas.translate(0, (1f - e) * -8 * density);
                    canvas.scale(s, s, rect.centerX(), rect.centerY());
                }
                boolean on = name.equals(current);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(i == hover ? 0xFF3A3A3C : on ? 0x330095F6 : CARD);
                canvas.drawRoundRect(rect, h / 2, h / 2, paint);
                if (on) {
                    // Inside the chip's edge: a stroke on it would be half outside the strip, cut off.
                    float sw = 1.5f * density;
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(sw);
                    paint.setColor(ACCENT);
                    rect.inset(sw / 2, sw / 2);
                    canvas.drawRoundRect(rect, h / 2 - sw / 2, h / 2 - sw / 2, paint);
                    rect.inset(-sw / 2, -sw / 2);
                    paint.setStyle(Paint.Style.FILL);
                }
                // The typeface first, so the measured width is the drawn one and the pair centers.
                paint.setTypeface(on ? BOLD : Typeface.DEFAULT);
                float textW = paint.measureText(name);
                float dot = 8 * density, space = 7 * density;
                float start = rect.centerX() - (textW + dot + space) / 2;
                float cy = rect.centerY();
                Integer c = PRESET_COLORS.get(name);
                paint.setColor(c != null ? c : TEXT2);
                canvas.drawCircle(start + dot / 2, cy, dot / 2, paint);
                paint.setColor(on ? ACCENT_LIGHT : TEXT);
                Paint.FontMetrics fm = paint.getFontMetrics();
                canvas.drawText(name, start + dot + space, cy - (fm.ascent + fm.descent) / 2, paint);
                if (save != -1) canvas.restoreToCount(save);
            }
            if (revealAt != 0) {
                if (now - revealAt > 340 + 40L * names.size()) revealAt = 0;
                else postInvalidateOnAnimation();
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    getParent().requestDisallowInterceptTouchEvent(true);
                    handler.removeCallbacks(unfocus);
                    stopSweep();
                    atDown = new HashMap<>(draft);
                    wasName = buildLabel(atDown);
                    syncWipe();
                    hoverAt(e);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    hoverAt(e);
                    return true;
                case MotionEvent.ACTION_UP:
                    // The build under the finger is already on the stage: letting go keeps it.
                    hover = -1;
                    hideChip();
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    invalidate();
                    releaseFocus();
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    hover = -1;
                    hideChip();
                    if (atDown != null) setAll(atDown);
                    invalidate();
                    releaseFocus();
                    return true;
                default:
                    return true;
            }
        }

        /** Puts the build under the finger on the stage, with its name above the finger. */
        private void hoverAt(MotionEvent e) {
            int i = indexAt(e.getX(), e.getY());
            String name = names.get(i);
            if (i != hover) {
                if (hover != -1) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                hover = i;
                setAll(presetValues(name));
                invalidate();
            }
            chipRect(i, rect);
            float cx = rect.centerX();
            showChip(this, cx, name, name.equals(wasName) ? "now" : "was " + wasName);
        }
    }

    // endregion

    // region Stats

    private static int clamp(double v) {
        return (int) Math.max(0, Math.min(100, Math.round(v)));
    }

    /** Frost, clarity, shine and performance, from a look's values: a rough guide, like a car's. */
    private static int[] statsOf(Map<String, Integer> v) {
        double blur = get(v, LiquidGlassNavBarPatch.BLUR_RADIUS), opac = get(v, NavbarStyle.OPACITY);
        double edge = get(v, NavbarStyle.EDGE_CLARITY), rim = get(v, NavbarStyle.RIM);
        double glare = get(v, NavbarStyle.GLARE), vib = get(v, NavbarStyle.VIBRANCY);
        double refr = get(v, LiquidGlassNavBarPatch.REFRACTION);
        boolean tilt = get(v, LiquidGlassNavBarPatch.TILT_LIGHT) != 0;
        boolean ss = get(v, LiquidGlassNavBarPatch.SOUTHSTAR21_STYLE) != 0;
        return new int[]{
                clamp(blur / 40 * 70 + opac * 0.3),
                clamp((100 - opac) * 0.45 + edge * 0.35 + (1 - blur / 40) * 20),
                clamp(rim / 200 * 40 + glare * 0.25 + (vib - 50) / 150 * 20 + (tilt ? 15 : 0)),
                clamp(100 - blur / 40 * 30 - refr * 0.25 - (tilt ? 15 : 0) - (ss ? 12 : 0) - Math.max(0, vib - 100) / 10)
        };
    }

    private static int get(Map<String, Integer> values, Setting setting) {
        Integer v = values.get(setting.key);
        return v != null ? v : 0;
    }

    /** The four stats as bars: what's on the bar now, with the draft's gain in green or loss in red. */
    private final class Stats extends View {
        private final String[] names = {"Frost", "Clarity", "Shine", "Performance"};
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final float[] shownNow = new float[4], shownWas = new float[4];
        private int[] now = new int[4], was = new int[4];
        private boolean first = true;
        private long lastFrame;

        Stats() {
            super(activity);
        }

        void update() {
            int[] n = statsOf(draft), w = statsOf(saved);
            if (!first && java.util.Arrays.equals(n, now) && java.util.Arrays.equals(w, was)) return;
            now = n;
            was = w;
            if (first) {
                first = false;
                for (int i = 0; i < 4; i++) {
                    shownNow[i] = n[i];
                    shownWas[i] = w[i];
                }
            }
            invalidate();
            setContentDescription(describe());
        }

        /** Moves the bars a step toward their values; true while they're still moving. */
        private boolean step() {
            long t = System.nanoTime();
            float dt = lastFrame == 0 ? 0.016f : Math.min(0.05f, (t - lastFrame) / 1e9f);
            lastFrame = t;
            float k = 1f - (float) Math.exp(-dt * 14f);
            boolean moving = false;
            for (int i = 0; i < 4; i++) {
                shownNow[i] += (now[i] - shownNow[i]) * k;
                shownWas[i] += (was[i] - shownWas[i]) * k;
                if (Math.abs(now[i] - shownNow[i]) > 0.2f || Math.abs(was[i] - shownWas[i]) > 0.2f) moving = true;
                else {
                    shownNow[i] = now[i];
                    shownWas[i] = was[i];
                }
            }
            return moving;
        }

        private String describe() {
            StringBuilder s = new StringBuilder();
            for (int i = 0; i < 4; i++) s.append(names[i]).append(' ').append(now[i]).append(". ");
            return s.toString();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (step()) postInvalidateOnAnimation();
            else lastFrame = 0;
            float colW = (getWidth() - 16 * density) / 2f;
            float rowH = getHeight() / 2f;
            for (int i = 0; i < 4; i++) {
                float x = (i % 2) * (colW + 16 * density);
                float y = (i / 2) * rowH;
                paint.setTypeface(COND);
                paint.setTextSize(11 * density);
                paint.setLetterSpacing(0.04f);
                paint.setTextAlign(Paint.Align.LEFT);
                paint.setColor(TEXT2);
                canvas.drawText(names[i].toUpperCase(java.util.Locale.ROOT), x, y + 12 * density, paint);
                paint.setLetterSpacing(0f);
                paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                paint.setTextSize(12 * density);
                paint.setTextAlign(Paint.Align.RIGHT);
                paint.setColor(TEXT);
                String value = String.valueOf(now[i]);
                canvas.drawText(value, x + colW, y + 12 * density, paint);
                int d = now[i] - was[i];
                if (d != 0) {
                    paint.setColor(d > 0 ? GREEN : RED);
                    canvas.drawText((d > 0 ? "+" : "") + d + "  ", x + colW - paint.measureText(value), y + 12 * density, paint);
                }
                float barY = y + 18 * density, barH = 5 * density;
                rect.set(x, barY, x + colW, barY + barH);
                paint.setColor(TRACK);
                canvas.drawRoundRect(rect, barH / 2, barH / 2, paint);
                float a = shownWas[i], b = shownNow[i];
                float lo = Math.min(a, b), hi = Math.max(a, b);
                rect.set(x, barY, x + colW * lo / 100f, barY + barH);
                paint.setColor(0xFFE5E5EA);
                canvas.drawRoundRect(rect, barH / 2, barH / 2, paint);
                if (hi - lo > 0.3f) {
                    rect.set(x + colW * lo / 100f, barY, x + colW * hi / 100f, barY + barH);
                    paint.setColor(b > a ? GREEN : 0xB3FF453A);
                    canvas.drawRoundRect(rect, barH / 2, barH / 2, paint);
                }
            }
        }
    }

    // endregion

    // region Categories and parts

    private View categories() {
        LinearLayout row = new LinearLayout(activity);
        row.setPadding(dp(8), dp(10), dp(8), 0);
        for (int i = 0; i < CATEGORIES.length; i++) {
            int index = i;
            LinearLayout tab = new LinearLayout(activity);
            tab.setOrientation(LinearLayout.VERTICAL);
            tab.setGravity(Gravity.CENTER_HORIZONTAL);
            tab.addView(new CategoryIcon(i), new LinearLayout.LayoutParams(dp(22), dp(22)));
            TextView name = cond(CATEGORIES[i], 12, TEXT2);
            name.setLetterSpacing(0.04f);
            name.setSingleLine(true);
            name.setGravity(Gravity.CENTER);
            name.setIncludeFontPadding(false);
            name.setPadding(0, dp(5), 0, dp(6));
            tab.addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            View underline = new View(activity);
            underline.setBackground(round(ACCENT, dp(1.5f)));
            tab.addView(underline, new LinearLayout.LayoutParams(dp(22), dp(3)));
            tab.setContentDescription(CATEGORIES[i]);
            tab.setOnClickListener(v -> showCategory(index));
            categoryTabs.add(name);
            row.addView(tab, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        return row;
    }

    private void showCategory(int index) {
        category = index;
        for (int i = 0; i < categoryTabs.size(); i++) {
            TextView name = categoryTabs.get(i);
            boolean on = i == index;
            name.setTextColor(on ? TEXT : TEXT2);
            LinearLayout tab = (LinearLayout) name.getParent();
            tab.getChildAt(0).setAlpha(on ? 1f : 0.55f);
            tab.getChildAt(2).setVisibility(on ? View.VISIBLE : View.INVISIBLE);
        }
        partsList.removeAllViews();
        refreshers.clear();
        for (Part part : parts.get(index)) partsList.addView(partView(part));
        // The new cards' texts and warnings come from the draft as it is now.
        for (Runnable r : refreshers) r.run();
        TextView hint = text("Touch any setting and the stage points at what it changes. Once your build differs "
                + "from your bar, a line splits the stage: your bar on the left, the new look on the right. Drag it "
                + "across to compare. Play runs a setting from end to end.", 12, TEXT3, false);
        hint.setPadding(dp(2), dp(12), dp(2), 0);
        partsList.addView(hint);
        // Keep the category row in view: back up to it if the old category was scrolled past it.
        if (partsScroll.getScrollY() > categoryRow.getTop()) partsScroll.scrollTo(0, categoryRow.getTop());
        // The new parts rise in one after another.
        for (int i = 0; i < partsList.getChildCount(); i++) {
            View child = partsList.getChildAt(i);
            child.setAlpha(0f);
            child.setTranslationY(dp(12));
            child.animate().alpha(1f).translationY(0f).setStartDelay(i * 35L).setDuration(320).setInterpolator(EASE).start();
        }
    }

    /** The sign by each category's name. */
    private final class CategoryIcon extends View {
        private final int kind;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        CategoryIcon(int kind) {
            super(activity);
            this.kind = kind;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.8f * density);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setColor(TEXT);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float s = getWidth() / 24f;
            canvas.save();
            canvas.scale(s, s);
            paint.setStrokeWidth(1.8f);
            path.reset();
            switch (kind) {
                case 0: // a drop
                    path.moveTo(12, 3.5f);
                    path.cubicTo(15, 7.5f, 18, 10.5f, 18, 14);
                    path.cubicTo(18, 17.3f, 15.3f, 20, 12, 20);
                    path.cubicTo(8.7f, 20, 6, 17.3f, 6, 14);
                    path.cubicTo(6, 10.5f, 9, 7.5f, 12, 3.5f);
                    canvas.drawPath(path, paint);
                    break;
                case 1: // a sun
                    canvas.drawCircle(12, 12, 3.2f, paint);
                    for (int i = 0; i < 8; i++) {
                        double a = i * Math.PI / 4;
                        canvas.drawLine((float) (12 + 6 * Math.cos(a)), (float) (12 + 6 * Math.sin(a)),
                                (float) (12 + 8.5 * Math.cos(a)), (float) (12 + 8.5 * Math.sin(a)), paint);
                    }
                    break;
                case 2: // a palette
                    canvas.drawCircle(12, 12, 8.5f, paint);
                    paint.setStyle(Paint.Style.FILL);
                    canvas.drawCircle(8.5f, 10.5f, 1.3f, paint);
                    canvas.drawCircle(12, 7.5f, 1.3f, paint);
                    canvas.drawCircle(15.5f, 10, 1.3f, paint);
                    paint.setStyle(Paint.Style.STROKE);
                    break;
                case 3: // a pill
                    canvas.drawRoundRect(3, 10, 21, 18, 4, 4, paint);
                    canvas.drawLine(7, 6, 17, 6, paint);
                    break;
                case 4: // a capsule in a bar
                    canvas.drawRoundRect(3, 9, 13, 15, 3, 3, paint);
                    canvas.drawLine(15, 12, 21, 12, paint);
                    break;
                default: // a wave
                    path.moveTo(4, 16);
                    path.cubicTo(7, 16, 7, 8, 10, 8);
                    path.cubicTo(13, 8, 13, 16, 16, 16);
                    path.cubicTo(19, 16, 19, 12, 20, 12);
                    canvas.drawPath(path, paint);
                    break;
            }
            canvas.restore();
        }
    }

    private View partView(Part part) {
        Setting s = part.setting;
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(round(SURFACE, dp(16)));
        box.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        box.setLayoutParams(lp);
        // Touching a part anywhere points the stage at it.
        box.setOnTouchListener((v, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) setFocus(part);
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) releaseFocus();
            return false;
        });

        if (s == LiquidGlassNavBarPatch.SOUTHSTAR21_STYLE) return styleCards(box, part);
        if (s instanceof IntSetting) return sliderPart(box, part, (IntSetting) s);
        if (s instanceof ChoiceSetting) return swatchPart(box, part, (ChoiceSetting) s);
        return switchPart(box, part, (BooleanSetting) s);
    }

    private TextView badge(Part part) {
        if (part.minSdk == 0 || Build.VERSION.SDK_INT >= part.minSdk) return null;
        TextView b = text("Android " + (part.minSdk == 31 ? "12" : part.minSdk == 33 ? "13" : String.valueOf(part.minSdk)) + "+",
                10, Color.BLACK, true);
        b.setBackground(round(ORANGE, dp(6)));
        b.setPadding(dp(6), dp(1), dp(6), dp(1));
        b.setContentDescription("Needs a newer Android, so it won't show on this phone");
        return b;
    }

    /** Play: runs the setting from its value up to the top, down to the bottom and back. */
    private View playButton(Part part, IntSetting s) {
        View play = new View(activity) {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path tri = new Path();

            @Override
            protected void onDraw(Canvas canvas) {
                boolean on = sweeping == part;
                p.setColor(on ? ORANGE : TRACK);
                float c = getWidth() / 2f;
                canvas.drawCircle(c, c, c, p);
                p.setColor(on ? Color.BLACK : TEXT);
                tri.reset();
                float d = density;
                tri.moveTo(c - 3 * d, c - 4.5f * d);
                tri.lineTo(c + 4.5f * d, c);
                tri.lineTo(c - 3 * d, c + 4.5f * d);
                tri.close();
                canvas.drawPath(tri, p);
            }
        };
        play.setContentDescription("Show what " + s.title + " does");
        play.setOnClickListener(v -> startSweep(part, s));
        pressable(play);
        refreshers.add(play::invalidate);
        return play;
    }

    /** Puts the cursor in a value and brings up the number keyboard. */
    private void editValue(android.widget.EditText field) {
        field.requestFocus();
        field.selectAll();
        android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager)
                activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(field, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
    }

    private void hideKeyboard(View view) {
        android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager)
                activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
    }

    private View sliderPart(LinearLayout box, Part part, IntSetting s) {
        LinearLayout top = new LinearLayout(activity);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(text(s.title, 16, TEXT, false));
        TextView badge = badge(part);
        if (badge != null) {
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.leftMargin = dp(6);
            top.addView(badge, blp);
        }
        LinearLayout.LayoutParams playLp = new LinearLayout.LayoutParams(dp(26), dp(26));
        playLp.leftMargin = dp(8);
        top.addView(playButton(part, s), playLp);
        View spacer = new View(activity);
        top.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
        // The value, in a pill: tap it to type a number.
        LinearLayout pill = new LinearLayout(activity);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setBackground(round(0x1F0095F6, dp(14)));
        pill.setPadding(dp(10), 0, dp(10), 0);
        android.widget.EditText field = new android.widget.EditText(activity);
        field.setBackground(null);
        field.setPadding(0, 0, 0, 0);
        field.setIncludeFontPadding(false);
        field.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        field.setTextColor(ACCENT_LIGHT);
        field.setTypeface(BOLD);
        field.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        field.setSingleLine(true);
        field.setSelectAllOnFocus(true);
        field.setHighlightColor(0x660095F6);
        field.setMinWidth(dp(14));
        field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                | (s.min < 0 ? android.text.InputType.TYPE_NUMBER_FLAG_SIGNED : 0));
        field.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        // Only numbers in the setting's range can be typed: a key that would go over the top
        // (or under 0) does nothing. One still on its way up to a higher minimum, like the 4 of
        // 48, is let through and lifted to the minimum when typing ends.
        field.setFilters(new android.text.InputFilter[]{(source, start, end, dest, dstart, dend) -> {
            String next = dest.subSequence(0, dstart) + source.subSequence(start, end).toString()
                    + dest.subSequence(dend, dest.length());
            if (next.isEmpty() || (s.min < 0 && next.equals("-"))) return null;
            try {
                long v = Long.parseLong(next);
                if (v > s.max || v < Math.min(0, s.min) || next.length() > String.valueOf(s.max).length() + 1) return "";
                return null;
            } catch (NumberFormatException e) {
                return "";
            }
        }});
        field.setContentDescription(s.title + ", type a value from " + s.min + " to " + s.max);
        pill.addView(field, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(28)));
        TextView unit = text("%".equals(s.unit) ? "%" : " " + s.unit, 15, ACCENT_LIGHT, true);
        unit.setIncludeFontPadding(false);
        pill.addView(unit);
        pill.setOnClickListener(v -> editValue(field));
        top.addView(pill, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(28)));
        TextView valueText = field;
        box.addView(top);

        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, 0);
        int step = Math.max(1, Math.round((s.max - s.min) / 20f));
        TextView minus = stepButton("−", "Less " + s.title, () -> set(s, Math.max(s.min, value(s) - step)));
        row.addView(minus, new LinearLayout.LayoutParams(dp(34), dp(34)));
        SegSlider slider = new SegSlider(part, s);
        LinearLayout.LayoutParams sliderLp = new LinearLayout.LayoutParams(0, dp(34), 1f);
        sliderLp.setMargins(dp(10), 0, dp(10), 0);
        row.addView(slider, sliderLp);
        TextView plus = stepButton("+", "More " + s.title, () -> set(s, Math.min(s.max, value(s) + step)));
        row.addView(plus, new LinearLayout.LayoutParams(dp(34), dp(34)));
        box.addView(row);

        // Under the slider: its two ends, and in the middle the stock value, which a tap goes back to.
        LinearLayout ends = new LinearLayout(activity);
        ends.setGravity(Gravity.CENTER_VERTICAL);
        ends.setPadding(dp(44), dp(4), dp(44), 0);
        TextView lo = text(part.lo, 11, TEXT3, false);
        ends.addView(lo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView stockText = text("Stock " + format(s, s.getDefault()), 11, TEXT3, false);
        stockText.setGravity(Gravity.CENTER);
        stockText.setPadding(dp(6), dp(2), dp(6), dp(2));
        stockText.setContentDescription("Back to stock, " + format(s, s.getDefault()));
        stockText.setOnClickListener(v -> {
            if (value(s) == s.getDefault()) return;
            setFocus(part);
            set(s, s.getDefault());
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            releaseFocus();
        });
        ends.addView(stockText);
        TextView hi = text(part.hi, 11, TEXT3, false);
        hi.setGravity(Gravity.END);
        ends.addView(hi, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(ends);

        Runnable commit = () -> {
            String typed = field.getText().toString().trim();
            int v = value(s);
            try {
                v = Math.max(s.min, Math.min(s.max, Integer.parseInt(typed)));
            } catch (NumberFormatException ignored) {
            }
            field.setText(String.valueOf(v));
            if (v != value(s)) {
                setFocus(part);
                set(s, v);
            }
            if (focus == part) releaseFocus();
        };
        // The stage follows as you type, once the number is in range.
        field.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence c, int a, int b, int n) {
            }

            @Override
            public void onTextChanged(CharSequence c, int a, int b, int n) {
            }

            @Override
            public void afterTextChanged(android.text.Editable e) {
                // A digit typed after a lone 0 replaces it: 0 then 5 is 5, not 05.
                int zeros = 0;
                while (zeros < e.length() - 1 && e.charAt(zeros) == '0') zeros++;
                if (zeros > 0) {
                    e.delete(0, zeros);
                    return;
                }
                if (!field.hasFocus()) return;
                try {
                    int v = Integer.parseInt(e.toString().trim());
                    if (v >= s.min && v <= s.max && v != value(s)) {
                        setFocus(part);
                        set(s, v);
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        });
        field.setOnEditorActionListener((v, action, event) -> {
            field.clearFocus();
            return true;
        });
        field.setOnFocusChangeListener((v, has) -> {
            if (has) {
                pill.setBackground(round(0x400095F6, dp(14)));
                return;
            }
            pill.setBackground(round(0x1F0095F6, dp(14)));
            commit.run();
            hideKeyboard(field);
        });
        View hint = maskHint(part);
        if (hint != null) box.addView(hint);

        int[] last = {Integer.MIN_VALUE};
        refreshers.add(() -> {
            int v = value(s);
            if (v != last[0]) {
                if (last[0] != Integer.MIN_VALUE) bump(valueText);
                last[0] = v;
                if (!field.hasFocus()) valueText.setText(String.valueOf(v));
                stockText.setTextColor(v == s.getDefault() ? TEXT2 : TEXT3);
                slider.invalidate();
                if (Build.VERSION.SDK_INT >= 30) slider.setStateDescription(format(s, v));
            }
        });
        return box;
    }

    /**
     * Under a setting another one hides: why it barely shows, and a button that changes the other
     * setting so it does. Only there while it's hidden.
     */
    /**
     * One slim line under a setting that another one can hide, the same height either way so
     * dragging the other setting never moves the page: an orange mark, why it's hidden and a fix
     * while it is; a green check and a quiet note while it shows.
     */
    private View maskHint(Part part) {
        if (part.maskedBy == null) return null;
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        StatusMark mark = new StatusMark();
        row.addView(mark, new LinearLayout.LayoutParams(dp(16), dp(16)));
        TextView why = text("", 13, TEXT2, false);
        why.setSingleLine(true);
        why.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams whyLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        whyLp.leftMargin = dp(8);
        row.addView(why, whyLp);
        TextView fix = text(part.fixLabel, 12, Color.BLACK, true);
        fix.setGravity(Gravity.CENTER);
        fix.setBackground(round(ORANGE, dp(13)));
        fix.setPadding(dp(11), 0, dp(11), 0);
        fix.setOnClickListener(v -> {
            if (masked(part) == null) return;
            setFocus(part);
            set(part.maskedBy, part.fixValue);
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            releaseFocus();
        });
        pressable(fix);
        LinearLayout.LayoutParams fixLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(26));
        fixLp.leftMargin = dp(8);
        row.addView(fix, fixLp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(30));
        lp.topMargin = dp(8);
        row.setLayoutParams(lp);

        boolean[] warned = {masked(part) != null};
        Runnable look = () -> {
            boolean warn = warned[0];
            why.setTextColor(warn ? 0xFFFFD60A : TEXT2);
            fix.setVisibility(warn ? View.VISIBLE : View.GONE);
        };
        Runnable update = () -> {
            String hidden = masked(part);
            String text = hidden != null ? hidden
                    : part.maskOk != null ? part.maskOk
                    : "Shows: nothing covers it at " + part.maskedBy.title + " " + format(part.maskedBy, value(part.maskedBy)) + ".";
            if (!text.contentEquals(why.getText())) why.setText(text);
            boolean warn = hidden != null;
            if (warn == warned[0]) return;
            warned[0] = warn;
            mark.set(warn, true);
            look.run();
            if (warn) {
                fix.setAlpha(0f);
                fix.setScaleX(0.8f);
                fix.setScaleY(0.8f);
                fix.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(240).setInterpolator(SPRING).start();
            }
        };
        mark.set(warned[0], false);
        look.run();
        refreshers.add(update);
        update.run();
        return row;
    }

    /** A small round mark: an orange "!" or a green check, turning from one to the other. */
    private final class StatusMark extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private boolean warn;
        private float turn = 1f;

        StatusMark() {
            super(activity);
            ink.setStyle(Paint.Style.STROKE);
            ink.setStrokeCap(Paint.Cap.ROUND);
            ink.setStrokeJoin(Paint.Join.ROUND);
            ink.setColor(Color.BLACK);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void set(boolean warn, boolean animate) {
            this.warn = warn;
            animate().cancel();
            if (!animate) {
                setScaleX(1f);
                setScaleY(1f);
                invalidate();
                return;
            }
            setScaleX(0.5f);
            setScaleY(0.5f);
            animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(SPRING).start();
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight(), c = w / 2f, d = density;
            fill.setColor(warn ? ORANGE : GREEN);
            canvas.drawCircle(c, h / 2f, Math.min(w, h) / 2f, fill);
            ink.setStrokeWidth(1.8f * d);
            path.reset();
            if (warn) {
                canvas.drawLine(c, h / 2f - 4 * d, c, h / 2f + 0.5f * d, ink);
                canvas.drawPoint(c, h / 2f + 3.5f * d, ink);
            } else {
                path.moveTo(c - 3.5f * d, h / 2f);
                path.lineTo(c - 1 * d, h / 2f + 2.5f * d);
                path.lineTo(c + 3.8f * d, h / 2f - 2.8f * d);
                canvas.drawPath(path, ink);
            }
        }
    }

    private TextView stepButton(String label, String description, Runnable action) {
        TextView b = text(label, 18, TEXT, false);
        b.setGravity(Gravity.CENTER);
        b.setBackground(round(TRACK, dp(10)));
        b.setContentDescription(description);
        b.setOnClickListener(v -> {
            action.run();
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        });
        pressable(b);
        return b;
    }

    private static void bump(View view) {
        view.animate().cancel();
        view.setScaleX(1.12f);
        view.setScaleY(1.12f);
        view.animate().scaleX(1f).scaleY(1f).setDuration(220).setInterpolator(SPRING).start();
    }

    /**
     * A slider in segments, like a car game's tuning bar, with a white mark at the stock value.
     * Dragging along it shows the value above the finger; it snaps to stock nearby and
     * ticks at every segment it crosses.
     */
    private final class SegSlider extends View {
        private static final int SEGMENTS = 14;
        private final Part part;
        private final IntSetting s;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private int lastSegment = -1;
        private int atDown;
        /** Where the finger is, as a fraction of the width, while dragging; -1 otherwise. */
        private float finger = -1f;

        SegSlider(Part part, IntSetting s) {
            super(activity);
            this.part = part;
            this.s = s;
            setContentDescription(s.title);
        }

        private float fraction(int v) {
            return s.max == s.min ? 0f : (v - s.min) / (float) (s.max - s.min);
        }

        // A slider to TalkBack: its range and value, and swipes up or down (or volume keys) move it.
        @Override
        public CharSequence getAccessibilityClassName() {
            return android.widget.SeekBar.class.getName();
        }

        @Override
        public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(
                    AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT, s.min, s.max, value(s)));
            if (Build.VERSION.SDK_INT >= 30) info.setStateDescription(format(s, value(s)));
            if (value(s) < s.max) info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
            if (value(s) > s.min) info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
            if (Build.VERSION.SDK_INT >= 24) info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS);
        }

        @Override
        public boolean performAccessibilityAction(int action, Bundle arguments) {
            int step = Math.max(1, Math.round((s.max - s.min) / 20f));
            int v = value(s), to;
            if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) to = v + step;
            else if (action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) to = v - step;
            else if (Build.VERSION.SDK_INT >= 24 && action == android.R.id.accessibilityActionSetProgress
                    && arguments != null) {
                to = Math.round(arguments.getFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE));
            } else {
                return super.performAccessibilityAction(action, arguments);
            }
            setFocus(part);
            set(s, Math.max(s.min, Math.min(s.max, to)));
            releaseFocus();
            return true;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            float gap = 3 * density, segH = 14 * density;
            float segW = (w - gap * (SEGMENTS - 1)) / SEGMENTS;
            // Under the finger while dragging, so the fill keeps up with it between values.
            float f = finger >= 0 ? finger : fraction(value(s));
            float end = f * w;
            float top = (h - segH) / 2;
            float r = 3 * density;
            for (int i = 0; i < SEGMENTS; i++) {
                float left = i * (segW + gap);
                rect.set(left, top, left + segW, top + segH);
                paint.setColor(TRACK);
                canvas.drawRoundRect(rect, r, r, paint);
                // Segments fill smoothly, the one under the finger partly.
                if (end > left) {
                    rect.right = Math.min(left + segW, end);
                    paint.setColor(i / (float) SEGMENTS > 0.75f ? ACCENT_LIGHT : ACCENT);
                    canvas.drawRoundRect(rect, r, r, paint);
                }
            }
            float sx = fraction(s.getDefault()) * w;
            paint.setColor(0x99FFFFFF);
            rect.set(sx - 1 * density, top - 5 * density, sx + 1 * density, top + segH + 5 * density);
            canvas.drawRoundRect(rect, density, density, paint);
            // The knob.
            float kx = Math.max(3 * density, Math.min(w - 3 * density, end));
            paint.setColor(Color.WHITE);
            rect.set(kx - 3 * density, top - 6 * density, kx + 3 * density, top + segH + 6 * density);
            canvas.drawRoundRect(rect, 3 * density, 3 * density, paint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    getParent().requestDisallowInterceptTouchEvent(true);
                    stopSweep();
                    atDown = value(s);
                    setFocus(part);
                    scrub(e);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    scrub(e);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    hideChip();
                    lastSegment = -1;
                    finger = -1f;
                    invalidate();
                    releaseFocus();
                    return true;
                default:
                    return true;
            }
        }

        private void scrub(MotionEvent e) {
            float f = Math.max(0f, Math.min(1f, e.getX() / Math.max(1, getWidth())));
            int v = Math.round(s.min + f * (s.max - s.min));
            int snap = Math.max(1, Math.round((s.max - s.min) * 0.03f));
            boolean snapped = Math.abs(v - s.getDefault()) <= snap;
            if (snapped) v = s.getDefault();
            finger = snapped ? fraction(v) : f;
            invalidate();
            int segment = Math.min(SEGMENTS - 1, (int) (fraction(v) * SEGMENTS));
            if (lastSegment != -1 && segment != lastSegment) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            lastSegment = segment;
            set(s, v);
            showChip(this, fraction(v) * getWidth(), format(s, v), v == atDown ? "no change" : "was " + format(s, atDown));
        }
    }

    private View switchPart(LinearLayout box, Part part, BooleanSetting s) {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout labels = new LinearLayout(activity);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.addView(text(s.title, 16, TEXT, false));
        TextView summary = text(s.summary, 12, TEXT2, false);
        summary.setPadding(0, dp(2), dp(8), 0);
        labels.addView(summary);
        row.addView(labels, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        SpringSwitch toggle = new SpringSwitch(activity, true, 0xFF34C759);
        toggle.setChecked(value(s) != 0, false);
        toggle.setContentDescription(s.title);
        toggle.setListener(checked -> {
            setFocus(part);
            set(s, checked ? 1 : 0);
            releaseFocus();
        });
        row.addView(toggle);
        box.addView(row);
        box.setOnClickListener(v -> toggle.toggle());
        refreshers.add(() -> {
            boolean on = value(s) != 0;
            if (toggle.isChecked() != on) toggle.setChecked(on, true);
        });
        return box;
    }

    private View swatchPart(LinearLayout box, Part part, ChoiceSetting s) {
        LinearLayout top = new LinearLayout(activity);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(text(s.title, 16, TEXT, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView name = text("", 15, ACCENT_LIGHT, true);
        top.addView(name);
        box.addView(top);
        Swatches swatches = new Swatches(part, s);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
        lp.topMargin = dp(10);
        box.addView(swatches, lp);
        TextView note = text("Slide across the colors to preview each, and let go on the one you want. "
                + "Custom opens a color wheel.", 12, TEXT3, false);
        note.setPadding(0, dp(6), 0, 0);
        box.addView(note);
        View wheel = customWheel(part, s);
        box.addView(wheel);
        refreshers.add(() -> {
            name.setText(format(s, value(s)));
            swatches.invalidate();
            if (Build.VERSION.SDK_INT >= 30) swatches.setStateDescription(format(s, value(s)));
            boolean custom = s.isCustom(value(s));
            if (custom != (wheel.getVisibility() == View.VISIBLE)) {
                wheel.setVisibility(custom ? View.VISIBLE : View.GONE);
                if (custom) {
                    wheel.setAlpha(0f);
                    wheel.animate().alpha(1f).setDuration(220).setInterpolator(EASE).start();
                }
            }
        });
        return box;
    }

    /** The Custom tint's color, as the draft has it. */
    private int customColor(ChoiceSetting s) {
        Integer c = draft.get(s.customKey());
        return (c != null ? c : s.getCustomColor()) | 0xFF000000;
    }

    private int customIndex(ChoiceSetting s) {
        for (int i = 0; i < s.labels.length; i++) if (s.isCustom(i)) return i;
        return -1;
    }

    /** A color wheel and brightness bar for the Custom tint, shown while it's the tint. */
    private View customWheel(Part part, ChoiceSetting s) {
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        ColorWheelView wheel = new ColorWheelView(activity);
        LinearLayout.LayoutParams wheelLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        wheelLp.topMargin = dp(10);
        panel.addView(wheel, wheelLp);
        ColorWheelView.BrightnessBar brightness = new ColorWheelView.BrightnessBar(activity);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40));
        barLp.topMargin = dp(6);
        panel.addView(brightness, barLp);
        wheel.attach(brightness);
        wheel.setColor(customColor(s));
        wheel.setListener((color, fromUser) -> {
            if (!fromUser) return;
            draft.put(s.customKey(), color | 0xFF000000);
            int custom = customIndex(s);
            if (custom >= 0 && value(s) != custom) draft.put(s.key, custom);
            changed();
        });
        View.OnTouchListener focusWhileTouched = (v, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) setFocus(part);
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) releaseFocus();
            return false;
        };
        wheel.setOnTouchListener(focusWhileTouched);
        brightness.setOnTouchListener(focusWhileTouched);
        wheel.setContentDescription("Custom tint color wheel");
        panel.setVisibility(s.isCustom(value(s)) ? View.VISIBLE : View.GONE);
        return panel;
    }

    /** The tints as a row of circles: slide across to put each on the stage, let go to keep it. */
    private final class Swatches extends View {
        private final Part part;
        private final ChoiceSetting s;
        private final List<Integer> options = new ArrayList<>();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int hover = -1;
        private int atDown;

        Swatches(Part part, ChoiceSetting s) {
            super(activity);
            this.part = part;
            this.s = s;
            for (int i = 0; i < s.labels.length; i++) options.add(i);
            setContentDescription("Tint");
        }

        // To TalkBack: the tint chosen, and swipes up or down step through the others.
        @Override
        public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(info);
            if (Build.VERSION.SDK_INT >= 30) info.setStateDescription(format(s, value(s)));
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
        }

        @Override
        public boolean performAccessibilityAction(int action, Bundle arguments) {
            int k = options.indexOf(value(s));
            if (action == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) k++;
            else if (action == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) k--;
            else return super.performAccessibilityAction(action, arguments);
            k = Math.floorMod(k, options.size());
            setFocus(part);
            set(s, options.get(k));
            releaseFocus();
            return true;
        }

        private float step() {
            return getWidth() / (float) options.size();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            // Room for the biggest circle (pressed, 1.12x) and the ring around the chosen one, so
            // neither is cut off at the strip's ends or its top and bottom.
            float step = step(), room = Math.min(step, getHeight()) / 2f - 6 * density;
            float r = Math.min(19 * density, room / 1.12f), cy = getHeight() / 2f;
            int chosen = value(s);
            for (int k = 0; k < options.size(); k++) {
                int i = options.get(k);
                float cx = step * (k + 0.5f);
                float scale = i == chosen ? 1.08f : k == hover ? 1.12f : 1f;
                float rr = r * scale;
                int color = s.isCustom(i) ? customColor(s) : s.colorAt(i);
                paint.setStyle(Paint.Style.FILL);
                if (i == 0) {
                    paint.setColor(0xFF3A3A3C);
                    canvas.drawCircle(cx, cy, rr, paint);
                    paint.setColor(0xFF2C2C2E);
                    paint.setStrokeWidth(3 * density);
                    canvas.save();
                    Path clip = new Path();
                    clip.addCircle(cx, cy, rr, Path.Direction.CW);
                    canvas.clipPath(clip);
                    for (float x = -rr * 2; x < rr * 2; x += 8 * density) {
                        canvas.drawLine(cx + x, cy + rr, cx + x + rr * 2, cy - rr, paint);
                    }
                    canvas.restore();
                } else {
                    paint.setColor(color);
                    canvas.drawCircle(cx, cy, rr, paint);
                }
                if (s.isCustom(i)) {
                    // A rainbow rim: this one is any color, picked on a wheel.
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(3 * density);
                    paint.setShader(new android.graphics.SweepGradient(cx, cy, new int[]{0xFFFF375F, 0xFFFFD60A,
                            0xFF30D158, 0xFF0A84FF, 0xFFBF5AF2, 0xFFFF375F}, null));
                    canvas.drawCircle(cx, cy, rr - 1.5f * density, paint);
                    paint.setShader(null);
                }
                if (i == chosen) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2 * density);
                    paint.setColor(ACCENT);
                    canvas.drawCircle(cx, cy, rr + 4 * density, paint);
                }
            }
        }

        private int optionAt(float x) {
            return Math.max(0, Math.min(options.size() - 1, (int) (x / Math.max(1f, step()))));
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            int k = optionAt(e.getX());
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    getParent().requestDisallowInterceptTouchEvent(true);
                    atDown = value(s);
                    setFocus(part);
                    hoverOn(k);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    hoverOn(k);
                    return true;
                case MotionEvent.ACTION_UP:
                    // The tint under the finger is already on the stage: letting go keeps it.
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    hover = -1;
                    hideChip();
                    releaseFocus();
                    invalidate();
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    hover = -1;
                    hideChip();
                    set(s, atDown);
                    releaseFocus();
                    invalidate();
                    return true;
                default:
                    return true;
            }
        }

        /** Puts the tint under the finger on the stage, with its name above the finger. */
        private void hoverOn(int k) {
            int i = options.get(k);
            if (k != hover) {
                if (hover != -1) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                hover = k;
                set(s, i);
                invalidate();
            }
            showChip(this, step() * (k + 0.5f), s.labels[i], i == atDown ? "now" : "was " + s.labels[atDown]);
        }
    }

    private View styleCards(LinearLayout box, Part part) {
        box.setBackground(null);
        box.setPadding(0, 0, 0, 0);
        LinearLayout row = new LinearLayout(activity);
        String[][] cards = {{"iOS", "Grey capsule, glides along the bar"}, {"southstar21", "Swells into a drop, bar leans in"}};
        List<View> views = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            int on = i;
            LinearLayout card = new LinearLayout(activity);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(12), dp(12), dp(12), dp(12));
            card.addView(text(cards[i][0], 16, TEXT, true));
            TextView sub = text(cards[i][1], 12, TEXT2, false);
            sub.setPadding(0, dp(3), 0, 0);
            card.addView(sub);
            card.setContentDescription(cards[i][0] + " style: " + cards[i][1]);
            card.setOnClickListener(v -> {
                setFocus(part);
                set(part.setting, on);
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                releaseFocus();
            });
            pressable(card);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i == 1) lp.leftMargin = dp(10);
            row.addView(card, lp);
            views.add(card);
        }
        box.addView(row);
        refreshers.add(() -> {
            int v = value(part.setting);
            for (int i = 0; i < views.size(); i++) {
                GradientDrawable d = round(CARD, dp(14));
                if (i == v) d.setStroke(dp(2), ACCENT);
                views.get(i).setBackground(d);
            }
        });
        return box;
    }

    // endregion

    // region Focus, caption and annotations

    private void setFocus(Part part) {
        handler.removeCallbacks(unfocus);
        if (part == null) fitStage();
        if (part == focus) {
            updateCaption();
            return;
        }
        focus = part;
        if (part != null && part.dark != null && part.dark != preview.isDark()) {
            setTheme(part.dark, part.dark ? "Switched to Dark: clear edge only shows in dark mode."
                    : "Switched to Light: end glare only shows in light mode.");
        } else if (part != null) {
            themeNote = null;
        }
        // The grid while a setting that bends the backdrop is touched; the picked backdrop after.
        boolean grid = part != null && part.grid;
        if (grid != gridOn) {
            gridOn = grid;
            preview.garageBackdrop(grid ? 4 : backdrop);
            markSegments(backdropSegments, grid ? -1 : backdrop);
        }
        // Pressed looks show on a press and glide the stage acts out while the setting is touched.
        preview.garageGlide(part != null && part.press);
        zoomEnd(part != null && part.loupe);
        updateCaption();
        annotations.invalidate();
        syncWipe();
    }

    private void releaseFocus() {
        handler.removeCallbacks(unfocus);
        if (sweeping != null) return;
        handler.postDelayed(unfocus, UNFOCUS_MS);
    }

    private void updateCaption() {
        Part part = comparing ? null : focus;
        if (part == null) {
            if (caption.getVisibility() == View.VISIBLE) {
                caption.animate().alpha(0f).translationY(-dp(6)).setDuration(160)
                        .withEndAction(() -> caption.setVisibility(View.GONE)).start();
                headerTitles.animate().alpha(1f).setDuration(200).start();
                headerShare.animate().alpha(1f).setDuration(200).start();
                headerShare.setClickable(true);
                backLabel.animate().alpha(1f).setDuration(200).start();
            }
            return;
        }
        int v = value(part.setting);
        captionName.setText(part.title());
        captionValue.setText(format(part.setting, v));
        String say = part.say != null ? part.say.say(v) : "";
        if (part.press) say += " The stage acts it out.";
        // What hides the setting is on its card, with the fix; here only what the stage did and why.
        String note = themeNote != null ? themeNote : part.note;
        if (part.minSdk > 0 && Build.VERSION.SDK_INT < part.minSdk) {
            note = "This phone's Android is too old for it, so it won't show here or on your bar.";
        }
        captionSay.setText(TextUtils.isEmpty(note) ? say : say + " " + note);
        if (caption.getVisibility() != View.VISIBLE) {
            caption.setVisibility(View.VISIBLE);
            caption.setAlpha(0f);
            caption.setTranslationY(-dp(6));
            caption.animate().alpha(1f).translationY(0f).setDuration(220).setInterpolator(EASE).start();
            headerTitles.animate().alpha(0f).setDuration(140).start();
            headerShare.animate().alpha(0f).setDuration(140).start();
            headerShare.setClickable(false);
            // The caption is wider than the title: the page's name makes way, the chevron stays.
            backLabel.animate().alpha(0f).setDuration(140).start();
        }
        caption.setContentDescription(part.title() + ", " + format(part.setting, v) + ". " + say);
    }

    /** The bar's pill, the tab width and the selected capsule, in the stage's coordinates. */
    private final class Geometry {
        final RectF pill = new RectF(), capsule = new RectF();
        float tabW, inner, radius;

        Geometry() {
            NavbarStyle st = stageStyle();
            float w = preview.getWidth(), h = preview.getHeight();
            float side = st.sideMarginDp * density;
            float max = 520 * density;
            if (w - 2 * side > max) side = (w - max) / 2;
            float gap = st.bottomGapDp * density, height = st.heightDp * density;
            pill.set(side, h - gap - height, w - side, h - gap);
            radius = height / 2f * st.roundness;
            inner = st.tabInsetDp * density;
            tabW = (pill.width() - 2 * inner) / 5f;
            int sel = preview.selectedTab();
            float cx = pill.left + inner + tabW * (sel + 0.5f);
            float cw = Math.min(tabW + st.selectionWidthDp * density, pill.width());
            float inset = st.selectionInsetDp * density;
            capsule.set(cx - cw / 2, pill.top + inset, cx + cw / 2, pill.bottom - inset);
        }
    }

    /**
     * Drawn over the stage while a setting is touched: a dot where it acts (pulsing), a line up
     * to the caption, rulers with their measures for sizes, an outline for shapes, and a shade
     * over everything but the bar for settings that change only the bar.
     */
    private final class Annotations extends View {
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF rect = new RectF();
        private final DashPathEffect dash;

        Annotations() {
            super(activity);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeCap(Paint.Cap.ROUND);
            label.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            label.setTextAlign(Paint.Align.CENTER);
            dash = new DashPathEffect(new float[]{4 * density, 4 * density}, 0);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            Part part = focus;
            if (part == null || comparing || capturing || preview.getWidth() == 0) return;
            Geometry g = new Geometry();
            float d = density;
            boolean split = compare.showing();

            // Not with the line on the stage: the shade would cover your bar, left of it.
            if (part.dim && !split) {
                path.reset();
                path.setFillType(Path.FillType.EVEN_ODD);
                path.addRect(0, 0, getWidth(), getHeight(), Path.Direction.CW);
                rect.set(g.pill);
                rect.inset(-6 * d, -6 * d);
                path.addRoundRect(rect, g.radius + 6 * d, g.radius + 6 * d, Path.Direction.CW);
                fill.setColor(0x73000000);
                canvas.drawPath(path, fill);
            }

            if (part.dims != null) drawDims(canvas, part.dims, g);
            postInvalidateOnAnimation();
        }

        private void ruler(Canvas canvas, float x1, float y1, float x2, float y2) {
            float d = density;
            line.setColor(ORANGE);
            line.setStrokeWidth(1.5f * d);
            canvas.drawLine(x1, y1, x2, y2, line);
            double a = Math.atan2(y2 - y1, x2 - x1);
            float px = (float) (-Math.sin(a) * 5 * d), py = (float) (Math.cos(a) * 5 * d);
            canvas.drawLine(x1 - px, y1 - py, x1 + px, y1 + py, line);
            canvas.drawLine(x2 - px, y2 - py, x2 + px, y2 + py, line);
        }

        private void tag(Canvas canvas, float x, float y, String text) {
            float d = density;
            label.setTextSize(11 * d);
            float w = label.measureText(text) + 12 * d, h = 18 * d;
            x = Math.max(w / 2 + 4 * d, Math.min(getWidth() - w / 2 - 4 * d, x));
            rect.set(x - w / 2, y - h / 2, x + w / 2, y + h / 2);
            fill.setColor(ORANGE);
            canvas.drawRoundRect(rect, h / 2, h / 2, fill);
            label.setColor(Color.BLACK);
            Paint.FontMetrics fm = label.getFontMetrics();
            canvas.drawText(text, x, y - (fm.ascent + fm.descent) / 2, label);
        }

        private void drawDims(Canvas canvas, String dims, Geometry g) {
            float d = density;
            NavbarStyle st = stageStyle();
            RectF p = g.pill;
            switch (dims) {
                case "h":
                    ruler(canvas, p.left + 18 * d, p.top, p.left + 18 * d, p.bottom);
                    tag(canvas, p.left + 18 * d, p.top - 16 * d, st.heightDp + " dp");
                    break;
                case "side":
                    ruler(canvas, 0, p.centerY(), p.left, p.centerY());
                    ruler(canvas, p.right, p.centerY(), getWidth(), p.centerY());
                    tag(canvas, Math.max(30 * d, p.left / 2), p.top - 16 * d, st.sideMarginDp + " dp");
                    break;
                case "gap":
                    ruler(canvas, getWidth() / 2f, p.bottom, getWidth() / 2f, getHeight() - 1);
                    tag(canvas, getWidth() / 2f + 44 * d, p.bottom + Math.max(9 * d, (getHeight() - p.bottom) / 2), st.bottomGapDp + " dp");
                    break;
                case "round":
                    line.setColor(ORANGE);
                    line.setStrokeWidth(2 * d);
                    canvas.drawRoundRect(p, g.radius, g.radius, line);
                    tag(canvas, p.left + 56 * d, p.top - 16 * d, "corners " + Math.round(g.radius / d) + " dp");
                    break;
                case "tabInset":
                    ruler(canvas, p.left, p.bottom - 8 * d, p.left + g.inner, p.bottom - 8 * d);
                    ruler(canvas, p.right - g.inner, p.bottom - 8 * d, p.right, p.bottom - 8 * d);
                    tag(canvas, p.left + 30 * d, p.top - 16 * d, st.tabInsetDp + " dp");
                    break;
                case "selW":
                    ruler(canvas, g.capsule.left, p.top - 6 * d, g.capsule.right, p.top - 6 * d);
                    tag(canvas, g.capsule.centerX(), p.top - 22 * d, "tab + " + st.selectionWidthDp + " dp");
                    break;
                case "selIn": {
                    float x = g.capsule.centerX();
                    if (st.selectionInsetDp > 0) {
                        ruler(canvas, x, p.top, x, g.capsule.top);
                        ruler(canvas, x, g.capsule.bottom, x, p.bottom);
                    }
                    line.setColor(ORANGE);
                    line.setStrokeWidth(2 * d);
                    float cr = g.capsule.height() / 2f * st.roundness;
                    canvas.drawRoundRect(g.capsule, cr, cr, line);
                    tag(canvas, x, p.top - 16 * d, st.selectionInsetDp + " dp");
                    break;
                }
                default:
                    break;
            }
        }
    }

    // endregion

    // region Close-up

    private FrameLayout zoomLayer;
    /** Whether the stage is zoomed on the bar's end, and while it's getting there or back. */
    private boolean zoomOn, zooming;

    /**
     * Zooms the stage in on the bar's right end, for settings that act on its edge: the line
     * splits the close-up, the bar as it is on the left and the new look on the right.
     */
    private void zoomEnd(boolean on) {
        if (zoomLayer == null || on == zoomOn) return;
        zoomOn = on;
        float s = 1f, tx = 0f, ty = 0f;
        if (on && preview.getWidth() > 0) {
            Geometry g = new Geometry();
            float w = preview.getWidth(), h = preview.getHeight();
            s = Math.max(1.3f, Math.min(2.6f, (h - 12 * density) / g.pill.height()));
            // The end's tip a little in from the stage's right edge, the bar centered top to bottom.
            tx = (w - 14 * density) - g.pill.right * s;
            ty = h / 2f - g.pill.centerY() * s;
        }
        zooming = true;
        // The line goes at once: a picture of the bar at the old zoom has no place on a moving
        // stage. It comes back, fading in, once the close-up has settled.
        endCompare(0);
        zoomLayer.setPivotX(0f);
        zoomLayer.setPivotY(0f);
        zoomLayer.animate().cancel();
        zoomLayer.animate().scaleX(s).scaleY(s).translationX(tx).translationY(ty)
                .setDuration(320).setInterpolator(EASE)
                .withEndAction(() -> {
                    zooming = false;
                    syncWipe();
                }).start();
    }

    // endregion

    // region Value chip

    private LinearLayout buildChip() {
        LinearLayout c = new LinearLayout(activity);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setBackground(round(0xF22C2C2E, dp(14)));
        c.setPadding(dp(12), dp(6), dp(12), dp(7));
        c.setElevation(dp(8));
        chipValue = text("", 17, TEXT, true);
        c.addView(chipValue);
        chipWas = text("", 11, TEXT2, false);
        c.addView(chipWas);
        return c;
    }

    /**
     * Shows the value under the finger, and what it was, over {@code anchor} at {@code x} (in its
     * coordinates). Just two lines of text: the look itself shows on the stage.
     */
    private void showChip(View anchor, float x, String value, String was) {
        int[] a = new int[2], r = new int[2];
        anchor.getLocationInWindow(a);
        root.getLocationInWindow(r);
        if (!value.contentEquals(chipValue.getText())) {
            chipValue.setText(value);
            if (chip.getVisibility() == View.VISIBLE) bump(chipValue);
        }
        if (!was.contentEquals(chipWas.getText())) chipWas.setText(was);
        chip.measure(View.MeasureSpec.makeMeasureSpec(root.getWidth(), View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int cw = chip.getMeasuredWidth(), ch = chip.getMeasuredHeight();
        float left = a[0] - r[0] + x - cw / 2f;
        left = Math.max(dp(6), Math.min(root.getWidth() - cw - dp(6), left));
        chip.setTranslationX(left);
        chip.setTranslationY(a[1] - r[1] - ch - dp(8));
        if (capturing) {
            // Out of the picture being taken of the stage; it shows once that's done.
            if (chip.getVisibility() == View.GONE) chip.setVisibility(View.INVISIBLE);
            return;
        }
        if (chip.getVisibility() != View.VISIBLE) {
            chip.setVisibility(View.VISIBLE);
            chip.setPivotX(cw / 2f);
            chip.setPivotY(ch);
            chip.setScaleX(0.6f);
            chip.setScaleY(0.6f);
            chip.setAlpha(0f);
            chip.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(200).setInterpolator(SPRING).start();
        }
    }

    private void hideChip() {
        if (chip != null && chip.getVisibility() == View.INVISIBLE) chip.setVisibility(View.GONE);
        if (chip == null || chip.getVisibility() != View.VISIBLE) return;
        chip.animate().scaleX(0.7f).scaleY(0.7f).alpha(0f).setDuration(130).setInterpolator(EASE)
                .withEndAction(() -> chip.setVisibility(View.GONE)).start();
    }

    // endregion

    // region Your bar | New

    /** The bar's height and the gap under it, in dp, for a set of values. */
    private static int barSpan(Map<String, Integer> values) {
        Integer h = values.get(NavbarStyle.HEIGHT.key), g = values.get(NavbarStyle.BOTTOM_GAP.key);
        return (h != null ? h : 64) + (g != null ? g : 8);
    }

    /** Just the bar and a little room above it, for whichever of the two bars is taller. */
    private int stageHeight() {
        return dp(Math.max(barSpan(saved), barSpan(draft)) + HEADROOM_DP);
    }

    /**
     * Grows or shrinks the stage to fit the bars. Only once a setting is let go: resizing under a
     * finger would move the slider it's on.
     */
    private void fitStage() {
        if (stageHolder == null || closing) return;
        ViewGroup.LayoutParams lp = stageHolder.getLayoutParams();
        int target = stageHeight();
        if (lp == null || (lp.height == target && stageResize == null)) return;
        if (stageResize != null) stageResize.cancel();
        endCompare();
        ValueAnimator a = ValueAnimator.ofInt(lp.height, target);
        a.setDuration(280);
        a.setInterpolator(EASE);
        a.addUpdateListener(v -> {
            lp.height = (int) v.getAnimatedValue();
            stageHolder.requestLayout();
        });
        a.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (stageResize != a) return;
                stageResize = null;
                stageView.post(GlassGarage.this::syncWipe);
            }
        });
        stageResize = a;
        a.start();
    }

    /** Whether the stage should show the line: the draft differs from the bar and nothing else is playing. */
    private boolean wipeWanted() {
        return !closing && !driving && !zooming && stageResize == null && Build.VERSION.SDK_INT >= 26
                && !(focus != null && focus.press) && stageView != null && stageView.getWidth() > 0
                && changes() > 0;
    }

    private int wipeKey() {
        int h = System.identityHashCode(saved);
        h = 31 * h + (preview.isDark() ? 1 : 0);
        h = 31 * h + (gridOn ? 4 : backdrop);
        h = 31 * h + preview.selectedTab();
        h = 31 * h + (zoomOn ? 1 : 0);
        h = 31 * h + stageView.getWidth();
        return 31 * h + stageView.getHeight();
    }

    private final Runnable syncWipe = this::syncWipe;

    /**
     * Shows or hides the line, and retakes the picture of the bar as it is whenever what's on the
     * stage around the bar changed: the theme, the backdrop, the selected tab or the stage's size.
     * The picture is the stage drawn once more with the stored look while the feed stands still.
     */
    private void syncWipe() {
        syncWipe(true);
    }

    /**
     * @param cover whether the stage may show something else than the stored look right now: then
     *              a still of it covers the stage while the picture is taken, so the stored look
     *              doesn't flash up. Not for the first change, when the stage still shows it.
     */
    private void syncWipe(boolean cover) {
        if (stageView == null || comparing) return;
        // The pictures are copies of the window: not while the builds page is over the stage.
        if (buildsPage != null || leavingPage != null) {
            wipeAfterPage = true;
            return;
        }
        if (!wipeWanted()) {
            endCompare();
            return;
        }
        int key = wipeKey();
        if (compareOn && key == beforeKey) {
            compare.invalidate();
            return;
        }
        compareOn = true;
        beforeKey = key;
        int token = ++compareToken;
        preview.feedSpeed(0f);
        if (cover) coverStage(token, () -> startCapture(token));
        else startCapture(token);
    }

    private void startCapture(int token) {
        if (token != compareToken || !compareOn) return;
        capturing = true;
        preview.feedSpeed(0f);
        // The value chip may hang over the stage: out of the picture.
        if (chip.getVisibility() == View.VISIBLE) chip.setVisibility(View.INVISIBLE);
        annotations.invalidate();
        compare.invalidate();
        // A few frames for the frozen feed, a theme switch and the glass to settle into the window.
        Choreographer c = Choreographer.getInstance();
        c.postFrameCallback(t1 -> c.postFrameCallback(t2 -> c.postFrameCallback(t3 -> copyStage(token))));
    }

    private void copyStage(int token) {
        if (token == compareToken && (buildsPage != null || leavingPage != null)) {
            // The page came over the stage meanwhile: retaken once it's gone.
            beforeKey = 0;
            wipeAfterPage = true;
            endCapture();
            hideCover();
            return;
        }
        Window window = dialog.getWindow();
        if (token != compareToken || !compareOn || window == null || Build.VERSION.SDK_INT < 26) {
            if (token == compareToken) endCapture();
            return;
        }
        int w = stageView.getWidth(), h = stageView.getHeight();
        int[] at = new int[2];
        stageView.getLocationInWindow(at);
        if (before == null || before.getWidth() != w || before.getHeight() != h) {
            before = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        }
        try {
            PixelCopy.request(window, new Rect(at[0], at[1], at[0] + w, at[1] + h), before, result -> {
                if (token != compareToken) return;
                endCapture();
                if (result == PixelCopy.SUCCESS && compareOn) compare.reveal(180);
                // A frame or two for the line to be on screen under the still, then the still goes.
                Choreographer c = Choreographer.getInstance();
                c.postFrameCallback(t1 -> c.postFrameCallback(t2 -> hideCover()));
            }, handler);
        } catch (Throwable t) {
            endCapture();
            hideCover();
        }
    }

    private android.widget.PopupWindow stageCover;
    private Bitmap coverShot;

    /**
     * Copies the stage as it shows now and lays the copy over it in a window of its own, which
     * the picture of the stored look leaves out, then runs {@code next} once it's on screen.
     */
    private void coverStage(int token, Runnable next) {
        Window window = dialog.getWindow();
        int w = stageView.getWidth(), h = stageView.getHeight();
        if (window == null || Build.VERSION.SDK_INT < 26 || w == 0 || h == 0) {
            next.run();
            return;
        }
        int[] at = new int[2];
        stageView.getLocationInWindow(at);
        if (coverShot == null || coverShot.getWidth() != w || coverShot.getHeight() != h) {
            coverShot = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        }
        Bitmap shot = coverShot;
        try {
            PixelCopy.request(window, new Rect(at[0], at[1], at[0] + w, at[1] + h), shot, result -> {
                if (token != compareToken) return;
                if (result != PixelCopy.SUCCESS || !stageView.isAttachedToWindow()) {
                    next.run();
                    return;
                }
                hideCover();
                android.widget.ImageView still = new android.widget.ImageView(activity);
                still.setImageBitmap(shot);
                android.widget.PopupWindow popup = new android.widget.PopupWindow(still, w, h, false);
                popup.setTouchable(false);
                popup.setClippingEnabled(false);
                popup.setAnimationStyle(0);
                popup.setElevation(0f);
                popup.setBackgroundDrawable(null);
                int[] in = new int[2];
                stageView.getLocationInWindow(in);
                popup.showAtLocation(stageView, Gravity.TOP | Gravity.START, in[0], in[1]);
                stageCover = popup;
                // Once the still has been drawn and shown.
                Choreographer c = Choreographer.getInstance();
                c.postFrameCallback(t1 -> c.postFrameCallback(t2 -> c.postFrameCallback(t3 -> next.run())));
            }, handler);
        } catch (Throwable t) {
            next.run();
        }
    }

    private void hideCover() {
        if (stageCover == null) return;
        try {
            stageCover.dismiss();
        } catch (Throwable ignored) {
        }
        stageCover = null;
    }

    private void endCapture() {
        capturing = false;
        if (chip.getVisibility() == View.INVISIBLE) {
            chip.animate().cancel();
            chip.setScaleX(1f);
            chip.setScaleY(1f);
            chip.setAlpha(1f);
            chip.setVisibility(View.VISIBLE);
        }
        annotations.invalidate();
    }

    /** Hides the line and lets the feed run again. */
    private void endCompare() {
        endCompare(200);
    }

    private void endCompare(long fadeMs) {
        if (!compareOn) return;
        compareOn = false;
        compareToken++;
        endCapture();
        hideCover();
        if (compare != null) compare.conceal(fadeMs);
    }

    /**
     * Over the stage: the picture of the bar as it is left of the line, the live stage right of
     * it, a handle on the line in the room above the bar, and a tag in each top corner. Dragging
     * anywhere but on the bar moves the line; the bar's tabs still take taps.
     */
    private final class Compare extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final Path chevron = new Path();
        private boolean shown, dragging;

        Compare() {
            super(activity);
            label.setTypeface(COND);
            label.setTextAlign(Paint.Align.CENTER);
            label.setLetterSpacing(0.04f);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeJoin(Paint.Join.ROUND);
            stroke.setColor(0xFF111113);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        boolean showing() {
            return shown && !capturing && !comparing;
        }

        float lineX() {
            return getWidth() * wipeAt;
        }

        void reveal(long fadeMs) {
            animate().cancel();
            shown = true;
            if (fadeMs <= 0) {
                setAlpha(1f);
            } else {
                setAlpha(0f);
                animate().alpha(1f).setDuration(fadeMs).setInterpolator(EASE).start();
            }
            invalidate();
        }

        void conceal(long fadeMs) {
            animate().cancel();
            dragging = false;
            if (shown && fadeMs <= 0) {
                setAlpha(0f);
                shown = false;
                if (!compareOn && !driving && changes() == 0) preview.feedSpeed(1f);
                invalidate();
                return;
            }
            if (!shown) {
                if (!driving && changes() == 0) preview.feedSpeed(1f);
                return;
            }
            animate().alpha(0f).setDuration(fadeMs).setInterpolator(EASE).withEndAction(() -> {
                shown = false;
                // Still while there are changes, so the stage doesn't jump when the line comes back.
                if (!compareOn && !driving && changes() == 0) preview.feedSpeed(1f);
                invalidate();
            }).start();
        }

        /** The top of the taller of the two bars. */
        private float barsTop() {
            NavbarStyle now = stageStyle(), was = savedStyle();
            float tallest = Math.max(now.bottomGapDp + now.heightDp, was.bottomGapDp + was.heightDp);
            return getHeight() - tallest * density;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (!showing() || before == null || before.isRecycled()) return;
            float w = getWidth(), h = getHeight(), d = density;
            float x = lineX();

            canvas.save();
            canvas.clipRect(0, 0, x, h);
            canvas.drawBitmap(before, 0, 0, null);
            canvas.restore();

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x59000000);
            rect.set(x - 1.75f * d, 0, x + 1.75f * d, h);
            canvas.drawRect(rect, paint);
            paint.setColor(Color.WHITE);
            rect.set(x - d, 0, x + d, h);
            canvas.drawRect(rect, paint);

            // The handle and the tags make way for the rulers and labels of a touched setting.
            if (focus != null) return;
            float cy = Math.max(15 * d, barsTop() / 2f);
            paint.setColor(0x47000000);
            canvas.drawCircle(x, cy + 1.5f * d, 15 * d, paint);
            paint.setColor(Color.WHITE);
            canvas.drawCircle(x, cy, 14 * d, paint);
            stroke.setStrokeWidth(2 * d);
            chevron.reset();
            chevron.moveTo(x - 2 * d, cy - 4.5f * d);
            chevron.lineTo(x - 6.5f * d, cy);
            chevron.lineTo(x - 2 * d, cy + 4.5f * d);
            chevron.moveTo(x + 2 * d, cy - 4.5f * d);
            chevron.lineTo(x + 6.5f * d, cy);
            chevron.lineTo(x + 2 * d, cy + 4.5f * d);
            canvas.drawPath(chevron, stroke);

            tag(canvas, true, cy, x, "Your bar", 0xE61C1C1E, TEXT);
            tag(canvas, false, cy, x, "New", ACCENT, Color.WHITE);
        }

        /** A tag in a top corner, faded out while the handle passes over it. */
        private void tag(Canvas canvas, boolean left, float cy, float lineX, String text, int bg, int fg) {
            float d = density;
            label.setTextSize(12 * d);
            String s = text.toUpperCase(java.util.Locale.ROOT);
            float tw = label.measureText(s) + 16 * d, th = 20 * d;
            float x0 = left ? 10 * d : getWidth() - 10 * d - tw;
            rect.set(x0, cy - th / 2, x0 + tw, cy + th / 2);
            float gap = left ? lineX - 16 * d - rect.right : rect.left - (lineX + 16 * d);
            float alpha = Math.max(0f, Math.min(1f, gap / (12 * d)));
            if (alpha <= 0f) return;
            paint.setColor(bg);
            paint.setAlpha(Math.round(Color.alpha(bg) * alpha));
            canvas.drawRoundRect(rect, th / 2, th / 2, paint);
            label.setColor(fg);
            label.setAlpha(Math.round(255 * alpha));
            Paint.FontMetrics fm = label.getFontMetrics();
            canvas.drawText(s, rect.centerX(), cy - (fm.ascent + fm.descent) / 2, label);
            paint.setAlpha(255);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (!showing() && !dragging) return false;
            float x = e.getX(), y = e.getY(), d = density;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: {
                    // On the bar, away from the line, the touch is the bar's: a tap on a tab.
                    boolean nearLine = Math.abs(x - lineX()) < 24 * d;
                    if (!nearLine && y >= barsTop() - 4 * d) return false;
                    dragging = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    moveTo(x);
                    return true;
                }
                case MotionEvent.ACTION_MOVE:
                    if (dragging) moveTo(x);
                    return dragging;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    dragging = false;
                    return true;
                default:
                    return dragging;
            }
        }

        private void moveTo(float x) {
            float at = Math.max(0.03f, Math.min(0.97f, x / Math.max(1, getWidth())));
            if (at == wipeAt) return;
            wipeAt = at;
            invalidate();
            annotations.invalidate();
        }
    }

    // endregion

    // region Play, test drive and apply

    private void startSweep(Part part, IntSetting s) {
        if (sweeping != null) {
            stopSweep();
            return;
        }
        setFocus(part);
        int orig = value(s);
        int[] range = NavbarStyle.demoRange(s);
        int lo = range[0], hi = range[1];
        sweeping = part;
        sweep = ValueAnimator.ofFloat(0f, 1f);
        sweep.setDuration(3000);
        sweep.setInterpolator(new android.view.animation.LinearInterpolator());
        sweep.addUpdateListener(a -> {
            float f = (float) a.getAnimatedValue();
            float v;
            if (f < 1 / 3f) v = orig + (hi - orig) * ease(f * 3);
            else if (f < 2 / 3f) v = hi + (lo - hi) * ease((f - 1 / 3f) * 3);
            else v = lo + (orig - lo) * ease((f - 2 / 3f) * 3);
            set(s, Math.round(v));
        });
        sweep.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                set(s, orig);
                sweeping = null;
                sweep = null;
                refresh();
                releaseFocus();
            }
        });
        sweep.start();
        refresh();
    }

    private static float ease(float t) {
        return t < 0.5f ? 2 * t * t : 1 - (float) Math.pow(-2 * t + 2, 2) / 2;
    }

    private void stopSweep() {
        if (sweep != null) sweep.end();
    }

    private View buttons() {
        LinearLayout row = new LinearLayout(activity);
        row.setPadding(dp(16), dp(8), dp(16), dp(10));
        TextView drive = text("Test drive", 16, TEXT, true);
        drive.setGravity(Gravity.CENTER);
        drive.setBackground(round(CARD, dp(24)));
        drive.setOnClickListener(v -> testDrive());
        pressable(drive);
        row.addView(drive, new LinearLayout.LayoutParams(0, dp(48), 1f));
        applyButton = text("Apply", 16, Color.WHITE, true);
        applyButton.setGravity(Gravity.CENTER);
        applyButton.setOnClickListener(v -> {
            if (changes() > 0) apply();
        });
        pressable(applyButton);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(48), 1.4f);
        lp.leftMargin = dp(10);
        row.addView(applyButton, lp);
        return row;
    }

    /** Drives the bar for a few seconds: the feed rushes past and the selection hops along the tabs. */
    private void testDrive() {
        if (driving) return;
        driving = true;
        setFocus(null);
        // Straight away: with nothing focused, setFocus leaves the line alone.
        endCompare(120);
        driveLabel.setVisibility(View.VISIBLE);
        driveLabel.setAlpha(0f);
        driveLabel.animate().alpha(1f).setDuration(180).start();
        preview.feedSpeed(4f);
        int start = preview.selectedTab();
        int[] order = {1, 2, 3, 4, 3, start};
        for (int i = 0; i < order.length; i++) {
            int tab = order[i];
            handler.postDelayed(() -> preview.selectTab(tab), 350L + i * 520L);
        }
        handler.postDelayed(() -> {
            preview.feedSpeed(1f);
            driving = false;
            syncWipe();
            driveLabel.animate().alpha(0f).setDuration(200).withEndAction(() -> driveLabel.setVisibility(View.GONE)).start();
        }, 350L + order.length * 520L);
    }

    /** Stores the draft on the bar, with a few seconds to undo it. */
    private void apply() {
        Map<String, Integer> before = new HashMap<>(saved);
        NavbarStyle.store(draft);
        saved = new HashMap<>(draft);
        refresh();
        fitStage();
        applyButton.performHapticFeedback(Build.VERSION.SDK_INT >= 30
                ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.CLOCK_TICK);
        showToast("Applied to your bar", () -> {
            NavbarStyle.store(before);
            saved = before;
            refresh();
            fitStage();
        });
    }

    private View toast;

    private void showToast(String message, Runnable undo) {
        if (toast != null) root.removeView(toast);
        LinearLayout bar = new LinearLayout(activity);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(round(0xFF2C2C2E, dp(16)));
        bar.setPadding(dp(16), dp(4), dp(6), dp(4));
        bar.setElevation(dp(10));
        bar.addView(text(message, 15, TEXT, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView undoText = text("Undo", 15, ACCENT, true);
        undoText.setPadding(dp(14), dp(12), dp(14), dp(12));
        bar.addView(undoText);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        lp.setMargins(dp(12), 0, dp(12), column.getPaddingBottom() + dp(70));
        root.addView(bar, lp);
        toast = bar;
        Runnable hide = () -> {
            if (toast != bar) return;
            bar.animate().translationY(dp(40)).alpha(0f).setDuration(200)
                    .withEndAction(() -> root.removeView(bar)).start();
            toast = null;
        };
        undoText.setOnClickListener(v -> {
            undo.run();
            hide.run();
        });
        bar.setTranslationY(dp(60));
        bar.animate().translationY(0f).setDuration(380).setInterpolator(SPRING).start();
        handler.postDelayed(hide, 4000);
    }

    // endregion

    private void refresh() {
        for (Runnable r : refreshers) r.run();
        if (stats != null) stats.update();
        if (presetStrip != null) presetStrip.invalidate();
        markSavedRow();
        int count = changes();
        buildName.setText(draftName());
        applyButton.setText(count == 0 ? "On your bar" : count == 1 ? "Apply 1 change" : "Apply " + count + " changes");
        applyButton.setBackground(round(count == 0 ? 0xFF1F3A26 : ACCENT, dp(24)));
        applyButton.setTextColor(count == 0 ? GREEN : Color.WHITE);
        updateCaption();
        if (annotations != null) annotations.invalidate();
        syncWipe();
        cleanShown = count == 0;
    }
}
