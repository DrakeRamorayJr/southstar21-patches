package app.southstar21.extension.instagram.ui;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewPropertyAnimator;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import app.southstar21.extension.shared.settings.BottomSheet;
import app.southstar21.extension.shared.settings.Dims;
import app.southstar21.extension.shared.settings.Fluid;
import app.southstar21.extension.shared.settings.Motion;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import app.southstar21.extension.instagram.ui.PatchIcons;
import app.southstar21.extension.instagram.ui.StudioBase;
import app.southstar21.extension.instagram.settings.Setting;

/**
 * What the full screen studios (Glass, Look, Mascot) share: their window, the page that scrolls
 * under a band of glass with the round buttons, the floating bar at the bottom, the insets, back,
 * and the sheet that asks about changes that aren't applied yet. Each studio lays out its own
 * page and keeps its own motion; this only builds the parts they have in common.
 */
public abstract class StudioBase {
    protected final Activity activity;
    protected final Fluid.Palette p;
    protected final float density;
    protected final Runnable onClose;

    protected Dialog dialog;
    /** The window's content: the page ({@link #root}), and over it whatever flies in or out. */
    protected FrameLayout host;
    protected FrameLayout root;
    protected ScrollView scroll;
    protected TextView apply;
    protected boolean closing;

    protected StudioBase(Activity activity, Runnable onClose) {
        this.activity = activity;
        this.p = Fluid.Palette.of(activity);
        this.density = activity.getResources().getDisplayMetrics().density;
        this.onClose = onClose;
    }

    protected int dp(float v) {
        return Dims.dp(density, v);
    }

    // region What each studio has

    /** The settings that differ from what's stored, as Apply would store them. */
    protected abstract List<Setting> changed();

    /** How many changes Apply would store. */
    protected int changes() {
        return changed().size();
    }

    /** Closes, first asking about changes that aren't applied yet. */
    protected abstract void requestClose();

    /** Closes right away, with the studio's own motion. */
    protected abstract void close();

    /** The sheet listing the changes, with Apply. */
    protected abstract void applySheet();

    /** Those of {@code settings} that {@code differs}, in order. */
    protected static List<Setting> changedOf(Iterable<Setting> settings, Predicate<Setting> differs) {
        List<Setting> list = new ArrayList<>();
        for (Setting s : settings) {
            if (differs.test(s)) list.add(s);
        }
        return list;
    }

    // endregion

    // region Window

    /** The studio's window, in the system's light or dark theme; back asks before closing. */
    protected Dialog newDialog() {
        return new Dialog(activity, p.dark ? android.R.style.Theme_DeviceDefault_NoActionBar
                : android.R.style.Theme_DeviceDefault_Light_NoActionBar) {
            @Override
            public void onBackPressed() {
                requestClose();
            }
        };
    }

    /** The page's root, in the page's color. */
    protected FrameLayout newRoot() {
        FrameLayout root = new FrameLayout(activity);
        root.setBackgroundColor(p.bg);
        return root;
    }

    /** The scrolling page with {@code list} in it, over the whole of {@link #root}. */
    protected ScrollView addScroll(LinearLayout list) {
        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        return scroll;
    }

    /** Puts {@link #host} in the window and makes the window full screen, see-through at the bars. */
    protected void fillWindow(boolean resizeForKeyboard) {
        Fluid.mirrorText(host);
        dialog.setContentView(host);
        Window window = dialog.getWindow();
        if (window == null) return;
        window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        // Typing in a field, the page makes room for the keyboard.
        if (resizeForKeyboard) window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setWindowAnimations(0);
        window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | (p.dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR));
    }

    /** 1 when pages and carousels run from the left to the right, -1 mirrored. */
    protected float dir() {
        return Dims.isRtl(activity) ? -1f : 1f;
    }

    /** The page coming in: from a little smaller and see-through, to full size. */
    protected ViewPropertyAnimator growIn() {
        return root.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(420).setInterpolator(Motion.SPRING);
    }

    /** The page going: a little smaller as it fades. */
    protected ViewPropertyAnimator shrinkOut() {
        return root.animate().alpha(0f).scaleX(0.96f).scaleY(0.96f).setDuration(Motion.BASE)
                .setInterpolator(Motion.EASE);
    }

    // endregion

    // region Header and bar

    /** The top: one band of glass under the round buttons, which blurs for all of them. */
    protected Fluid.Glass addBand(FrameLayout.LayoutParams lp) {
        Fluid.Glass band = new Fluid.Glass(activity, p, Fluid.Glass.BAND);
        band.setSource(scroll);
        root.addView(band, lp);
        return band;
    }

    /**
     * The round buttons at the top: Back, and at the end "What each thing does" and Reset when
     * there's {@code help}, Reset alone without, or nothing more without either.
     */
    protected FrameLayout addTopRow(Runnable help, Runnable reset) {
        FrameLayout top = new FrameLayout(activity);
        top.addView(Fluid.roundButton(activity, p, Fluid.Icon.BACK, "Back", this::requestClose),
                new FrameLayout.LayoutParams(dp(44), dp(44), Gravity.START | Gravity.CENTER_VERTICAL));
        if (help != null) {
            // What each thing does, then Reset.
            LinearLayout tools = new LinearLayout(activity);
            View helpButton = Fluid.roundButton(activity, p, Fluid.Icon.RESET, "What each thing does", help);
            ((ImageView) ((FrameLayout) helpButton).getChildAt(0)).setImageDrawable(
                    PatchIcons.line("help", p.icon, density, 22, 1.9f));
            tools.addView(helpButton, new LinearLayout.LayoutParams(dp(44), dp(44)));
            LinearLayout.LayoutParams resetLp = new LinearLayout.LayoutParams(dp(44), dp(44));
            resetLp.setMarginStart(dp(8));
            tools.addView(Fluid.roundButton(activity, p, Fluid.Icon.RESET, "Reset to defaults", reset), resetLp);
            top.addView(tools, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(44),
                    Gravity.END | Gravity.CENTER_VERTICAL));
        } else if (reset != null) {
            top.addView(Fluid.roundButton(activity, p, Fluid.Icon.RESET, "Reset to defaults", reset),
                    new FrameLayout.LayoutParams(dp(44), dp(44), Gravity.END | Gravity.CENTER_VERTICAL));
        }
        top.setPadding(dp(14), 0, dp(14), 0);
        root.addView(top, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56), Gravity.TOP));
        return top;
    }

    /** The bottom: {@code content} (Apply, and whatever goes with it) on a floating glass bar. */
    protected Fluid.Glass addBar(View content, FrameLayout.LayoutParams barLp) {
        Fluid.Glass bar = new Fluid.Glass(activity, p, Fluid.Glass.BAR);
        bar.setSource(scroll);
        bar.setPadding(dp(7), dp(7), dp(7), dp(7));
        bar.addView(content, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));
        root.addView(bar, barLp);
        return bar;
    }

    /** The bar's Apply as words, dim until there's something to apply (see the studio's updateStatus). */
    protected TextView applyText(Runnable onTap) {
        TextView t = Fluid.text(activity, "Apply", 17, p.sub, Fluid.BOLD);
        t.setGravity(Gravity.CENTER);
        t.setClickable(true);
        t.setFocusable(true);
        t.setOnClickListener(v -> onTap.run());
        Fluid.press(t);
        return t;
    }

    // endregion

    // region Insets

    /** The window's insets as the studios lay out around them. */
    protected static final class Bars {
        public final int top, bottom, left, right, keyboard;

        Bars(int top, int bottom, int left, int right, int keyboard) {
            this.top = top;
            this.bottom = bottom;
            this.left = left;
            this.right = right;
            this.keyboard = keyboard;
        }

        /** The bars and a cutout (the sides too, in landscape), and the keyboard on its own. */
        public static Bars of(WindowInsets insets) {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                android.graphics.Insets cut = insets.getInsets(WindowInsets.Type.displayCutout());
                return new Bars(Math.max(bars.top, cut.top), Math.max(bars.bottom, cut.bottom),
                        Math.max(bars.left, cut.left), Math.max(bars.right, cut.right),
                        insets.getInsets(WindowInsets.Type.ime()).bottom);
            }
            int t = insets.getSystemWindowInsetTop();
            int b = insets.getSystemWindowInsetBottom();
            int l = insets.getSystemWindowInsetLeft();
            int r = insets.getSystemWindowInsetRight();
            DisplayCutout cut = insets.getDisplayCutout();
            if (cut != null) {
                t = Math.max(t, cut.getSafeInsetTop());
                l = Math.max(l, cut.getSafeInsetLeft());
                r = Math.max(r, cut.getSafeInsetRight());
            }
            return new Bars(t, b, l, r, 0);
        }

        /** The system window insets alone, without a cutout of their own. */
        public static Bars system(WindowInsets insets) {
            return new Bars(insets.getSystemWindowInsetTop(), insets.getSystemWindowInsetBottom(),
                    insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetRight(), 0);
        }
    }

    // endregion

    // region Sheets

    /** A sheet's card, with its grabber. */
    protected LinearLayout sheetCard() {
        return BottomSheet.card(activity, p);
    }

    protected TextView sheetTitle(String s) {
        return BottomSheet.title(activity, p, s);
    }

    protected TextView sheetText(String s) {
        return BottomSheet.note(activity, p, s);
    }

    /** A sheet's quieter button, such as Discard. */
    protected TextView sheetPlain(String label, Runnable action) {
        return BottomSheet.plain(activity, p, label, action);
    }

    /** Two buttons side by side at the bottom of a sheet. */
    protected View sheetButtons(View left, View right) {
        return BottomSheet.buttons(activity, left, right);
    }

    /** How much the sheets dim the studio under them. */
    protected float sheetDim() {
        return 0.3f;
    }

    /**
     * Asks about {@code count} changes that aren't applied yet: Discard closes, Apply opens the
     * apply sheet once this one is down. With {@code once}, only the first tap of either counts.
     * {@code hold} runs as the sheet comes up and as Apply is tapped, {@code release} as each of
     * those is over (the sheet gone, the apply sheet opening), or both are null.
     */
    protected void askApply(int count, boolean once, Runnable hold, Runnable release) {
        LinearLayout sheet = sheetCard();
        sheet.addView(sheetTitle("Apply your changes?"));
        sheet.addView(sheetText(count == 1 ? "You changed 1 thing that isn't applied yet."
                : "You changed " + count + " things that aren't applied yet."));
        Runnable[] dismiss = new Runnable[1];
        boolean[] chosen = {false};
        TextView discard = sheetPlain("Discard", () -> {
            if (once) {
                if (chosen[0]) return;
                chosen[0] = true;
            }
            dismiss[0].run();
            close();
        });
        // Red: it throws the changes away.
        discard.setTextColor(p.danger);
        sheet.addView(sheetButtons(discard, Fluid.button(activity, p, "Apply", true, () -> {
            if (once) {
                if (chosen[0]) return;
                chosen[0] = true;
            }
            if (hold != null) hold.run();
            dismiss[0].run();
            root.postDelayed(() -> {
                if (release != null) release.run();
                applySheet();
            }, 320);
        })));
        if (hold != null) hold.run();
        dismiss[0] = BottomSheet.present(activity, sheet, sheetDim(), p.dark, false, release);
    }

    // endregion
}
