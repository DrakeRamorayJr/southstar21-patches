package app.southstar21.extension.instagram.settings;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.InputFilter;
import android.text.format.DateFormat;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import app.southstar21.extension.instagram.compat.Compatibility;

/**
 * Full-screen southstar21 Patches menu.
 * <p>
 * The first page lists every included patch; tapping one slides in that patch's own page
 * with its on/off switch and settings. Built from plain views so it needs no resources or
 * manifest entries.
 */
@SuppressWarnings("deprecation")
public final class SettingsMenu {
    private static final int ACCENT = 0xFF0095F6; // Instagram blue
    private static final int GREEN = 0xFF34C759;
    private static final int RED = 0xFFFF3B30;
    private static final int ORANGE = 0xFFFF9500;
    private static final int PURPLE = 0xFFAF52DE;
    private static final long PUSH_MS = 320;

    private final Activity activity;
    private final float density;
    private final boolean dark;
    private final int background, card, textPrimary, textSecondary, textTertiary, divider, pressed;

    private Dialog dialog;
    private FrameLayout root;
    private FrameLayout pages;
    private View restartBanner;
    private TextView restartTitle, restartSummary;
    /** Shown since a reset or a HushGram fix, which can't be undone by switching back. */
    private boolean restartForced;
    /** Each restart setting's value when it was first changed in this menu, by key. */
    private final Map<String, Object> restartOriginal = new HashMap<>();
    /** Restart settings now different from that value: key to the name shown in the banner. */
    private final Map<String, String> restartChanged = new LinkedHashMap<>();
    /** Names for the banner where a setting's own title says too little, e.g. a patch's "Enabled". */
    private final Map<String, String> restartNames = new HashMap<>();
    /** The "changed" dots on screen, by setting key. */
    private final Map<String, List<View>> dots = new HashMap<>();
    private View undoBar, undoDrain;
    private TextView undoText;
    private Runnable undoAction;
    private final Runnable hideUndoLater = this::hideUndo;
    /** What's typed in search, kept so the page comes back with it after opening a result. */
    private String searchQuery = "";
    /** A setting to scroll to and make glow on the next page pushed, after picking it in search. */
    private String pendingReveal;
    /** The icon of the row just tapped, flown into the next page's header. */
    private View sharedIcon;
    /** The system's predictive back callback (API 34+), registered while a page can be popped. */
    private Object backCallback;
    private boolean backRegistered;
    /** The views of the page being dragged back by the predictive back gesture. */
    private View backTop, backBelow;
    /** Open pages, the list at the bottom. */
    private final ArrayDeque<Page> stack = new ArrayDeque<>();
    /** Set while a page slides, so a quick second tap or back press can't mix up the pages. */
    private boolean animating;
    /** Shown in the first page's back button: where the menu was opened from, or null for none. */
    private String rootBackLabel;
    /** Instagram's own views, slid along as the menu slides in or out over them. */
    private final List<View> behind = new ArrayList<>();
    /** Shades Instagram while the menu covers it. */
    private View scrim;
    private boolean closing;

    /** A page and how to rebuild it, so the list can refresh when you come back to it. */
    private interface Page {
        View build();
    }

    /**
     * A page that slides back in as it was left and is built again once it's still, for pages
     * that are heavy to build and draw: Community's, whose bar previews would otherwise all
     * draw their glass again right as the page slides in.
     */
    private interface LatePage extends Page {
    }

    public static void show(Activity activity) {
        show(activity, null);
    }

    /**
     * Opens the menu from the profile page's button: it grows out of {@code source} the way an
     * app opens from its icon on iOS, while the profile zooms in a little behind it.
     */
    public static void show(Activity activity, View source) {
        Settings.init(activity);
        SettingsMenu menu = new SettingsMenu(activity);
        menu.rootBackLabel = "Profile";
        if (source != null && source.isAttachedToWindow()) {
            int[] at = new int[2];
            source.getLocationOnScreen(at);
            // A rounded square, about the size of an app icon, centered on the button.
            float side = Math.min(source.getHeight(), 44 * menu.density);
            float cx = at[0] + source.getWidth() / 2f, cy = at[1] + source.getHeight() / 2f;
            menu.origin = new android.graphics.RectF(cx - side / 2, cy - side / 2, cx + side / 2, cy + side / 2);
        }
        menu.open(false);
    }

    /** Opens the menu on the changelog, with the patch list behind it. */
    public static void showChangelog(Activity activity) {
        Settings.init(activity);
        SettingsMenu menu = new SettingsMenu(activity);
        menu.startOnChangelog = true;
        menu.open(false);
    }

    private boolean startOnChangelog;

    /** Opens the menu on the Compatibility page, with the patch list behind it. */
    public static void showCompatibility(Activity activity) {
        Settings.init(activity);
        new SettingsMenu(activity).open(true);
    }

    private SettingsMenu(Activity activity) {
        this.activity = activity;
        this.density = activity.getResources().getDisplayMetrics().density;
        int mode = activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        this.dark = mode == Configuration.UI_MODE_NIGHT_YES;
        background = dark ? Color.BLACK : 0xFFF2F2F7;
        card = dark ? 0xFF1C1C1E : Color.WHITE;
        textPrimary = dark ? 0xFFF5F5F5 : Color.BLACK;
        textSecondary = dark ? 0xFF98989F : 0xFF6C6C70;
        textTertiary = dark ? 0xFF636366 : 0xFFAEAEB2;
        divider = dark ? 0xFF38383A : 0xFFE5E5EA;
        pressed = dark ? 0x33FFFFFF : 0x1A000000;
    }

    /**
     * Takes a picture of Instagram first, so the zoom behind the menu moves a picture: zooming
     * Instagram itself makes it draw its whole screen, glass bar and all, on every frame.
     */
    private void open(boolean compatibility) {
        Window app = activity.getWindow();
        View decor = app != null ? app.getDecorView() : null;
        if (android.os.Build.VERSION.SDK_INT >= 26 && decor != null && decor.getWidth() > 0 && decor.getHeight() > 0) {
            try {
                android.graphics.Bitmap shot = android.graphics.Bitmap.createBitmap(decor.getWidth(), decor.getHeight(),
                        android.graphics.Bitmap.Config.ARGB_8888);
                android.view.PixelCopy.request(app, shot,
                        result -> open(compatibility, result == android.view.PixelCopy.SUCCESS ? shot : null),
                        new android.os.Handler(android.os.Looper.getMainLooper()));
                return;
            } catch (Throwable ignored) {
            }
        }
        open(compatibility, null);
    }

    /** The picture of Instagram behind the menu, zoomed in its place; null when there's none. */
    private ImageView backdrop;

    private void open(boolean compatibility, android.graphics.Bitmap shot) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        dialog = new Dialog(activity, dark
                ? android.R.style.Theme_DeviceDefault_NoActionBar
                : android.R.style.Theme_DeviceDefault_Light_NoActionBar) {
            @Override
            public void onBackPressed() {
                if (!pop()) close();
            }
        };
        // The menu's window is see-through: the menu slides in over Instagram, which slides a
        // little to the left under a shade, like a pushed page on iOS.
        FrameLayout shell = new FrameLayout(activity);
        if (shot != null) {
            backdrop = new ImageView(activity);
            backdrop.setScaleType(ImageView.ScaleType.FIT_XY);
            backdrop.setImageBitmap(shot);
            shell.addView(backdrop, new FrameLayout.LayoutParams(shot.getWidth(), shot.getHeight()));
        }
        scrim = new View(activity);
        scrim.setBackgroundColor(Color.BLACK);
        scrim.setAlpha(0f);
        shell.addView(scrim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        shell.addView(buildRoot(), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        dialog.setContentView(shell);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(Color.TRANSPARENT);
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setWindowAnimations(0);
            window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        Window app = activity.getWindow();
        if (backdrop != null) {
            behind.add(backdrop);
        } else if (app != null && app.getDecorView() instanceof ViewGroup) {
            ViewGroup decor = (ViewGroup) app.getDecorView();
            for (int i = 0; i < decor.getChildCount(); i++) behind.add(decor.getChildAt(i));
        }
        dialog.setOnDismissListener(d -> {
            // However the menu went away, Instagram goes back where it was.
            for (View view : behind) {
                view.setScaleX(1f);
                view.setScaleY(1f);
            }
        });
        push(this::buildPatchList, false);
        if (compatibility) push(this::buildCompatibilityPage, false);
        if (startOnChangelog) push(this::buildChangelogPage, false);
        root.setAlpha(0f);
        dialog.show();
        updateBackCallback();
        root.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                root.getViewTreeObserver().removeOnPreDrawListener(this);
                setOpenProgress(0f);
                // The first frame builds the whole menu and its window: start moving once that's
                // done, so the first steps of the animation don't get swallowed by it.
                root.buildLayer();
                android.view.Choreographer c = android.view.Choreographer.getInstance();
                c.postFrameCallback(t1 -> c.postFrameCallback(t2 -> animateOpen(1f, OPEN_MS, OPEN_CURVE, null)));
                return true;
            }
        });
    }

    private static final long OPEN_MS = 520;
    /** Quick out of the icon, a hint of overshoot, then settles: the iOS app-open feel. */
    private static final PathInterpolator OPEN_CURVE = new PathInterpolator(0.25f, 1.08f, 0.35f, 1f);
    private static final PathInterpolator CLOSE_CURVE = new PathInterpolator(0.3f, 0.8f, 0.3f, 1f);

    /** Where the menu grows from and shrinks back into, on screen; null for the middle of the screen. */
    private android.graphics.RectF origin;
    private final android.graphics.RectF frame = new android.graphics.RectF();
    private float frameRadius;

    /** How far the menu has slid in: 0 off to the right, 1 covering Instagram. */
    private float openProgress;
    private android.animation.ValueAnimator openAnimator;

    private static float lerp(float a, float b, float f) {
        return a + (b - a) * f;
    }

    /**
     * Places the menu {@code f} of the way from its icon (0) to full screen (1): a rounded card
     * whose frame morphs from the icon's square to the screen, the menu scaled to its width inside.
     */
    /** Where the shell sits on screen; it never moves, so it's looked up once. */
    private int[] shellAt;
    private float clipHeight;
    private boolean layered, pivotsSet;

    /** One outline for every frame, reading the frame's size: no new object per frame. */
    private final android.view.ViewOutlineProvider openOutline = new android.view.ViewOutlineProvider() {
        @Override
        public void getOutline(View view, android.graphics.Outline outline) {
            outline.setRoundRect(0, 0, view.getWidth(), Math.round(Math.min(view.getHeight(), clipHeight)), frameRadius);
        }
    };

    private void setOpenProgress(float f) {
        openProgress = f;
        float width = root.getWidth(), height = root.getHeight();
        if (width <= 0 || height <= 0) return;
        if (shellAt == null) {
            shellAt = new int[2];
            ((View) root.getParent()).getLocationOnScreen(shellAt);
        }
        android.graphics.RectF from = new android.graphics.RectF();
        if (origin != null) {
            from.set(origin);
            from.offset(-shellAt[0], -shellAt[1]);
        } else {
            float side = 64 * density;
            from.set(width / 2 - side / 2, height / 2 - side / 2, width / 2 + side / 2, height / 2 + side / 2);
        }
        frame.set(lerp(from.left, 0, f), lerp(from.top, 0, f), lerp(from.right, width, f), lerp(from.bottom, height, f));
        float scale = frame.width() / width;
        // Rounded like an icon at first, like the screen's corners on the way, square once it's there.
        float radius = lerp(from.width() * 0.3f, 38 * density, Math.min(1f, f));
        if (f > 0.9f) radius *= Math.max(0f, (1f - f) / 0.1f);
        frameRadius = radius / Math.max(0.01f, scale);
        clipHeight = frame.height() / Math.max(0.01f, scale);

        boolean settled = f >= 1f;
        // While it moves the menu is drawn once into a layer, and each frame only moves, scales
        // and fades that picture: nothing inside is drawn again.
        if (settled == layered) {
            layered = !settled;
            root.setLayerType(layered ? View.LAYER_TYPE_HARDWARE : View.LAYER_TYPE_NONE, null);
            root.setElevation(layered ? 12 * density : 0f);
            root.setClipToOutline(layered);
            root.setOutlineProvider(layered ? openOutline : android.view.ViewOutlineProvider.BACKGROUND);
        }
        root.setPivotX(0f);
        root.setPivotY(0f);
        root.setScaleX(scale);
        root.setScaleY(scale);
        root.setTranslationX(frame.left);
        root.setTranslationY(frame.top);
        // The menu shows through as it leaves the icon.
        root.setAlpha(Math.max(0f, Math.min(1f, f / 0.25f)));
        if (layered) root.invalidateOutline();

        // Instagram zooms in toward the icon and dims, like the home screen behind an opening app.
        float zoom = 1f + 0.08f * Math.max(0f, Math.min(1.1f, f));
        if (!pivotsSet) {
            pivotsSet = true;
            float px = origin != null ? origin.centerX() : width / 2, py = origin != null ? origin.centerY() : height / 2;
            if (backdrop != null) {
                // The picture sits where Instagram is on screen, which the menu's window may not.
                int[] decorAt = new int[2];
                activity.getWindow().getDecorView().getLocationOnScreen(decorAt);
                backdrop.setTranslationX(decorAt[0] - shellAt[0]);
                backdrop.setTranslationY(decorAt[1] - shellAt[1]);
                backdrop.setPivotX(px - decorAt[0]);
                backdrop.setPivotY(py - decorAt[1]);
            } else {
                for (View view : behind) {
                    view.setPivotX(px - view.getLeft());
                    view.setPivotY(py - view.getTop());
                }
            }
        }
        for (View view : behind) {
            view.setScaleX(zoom);
            view.setScaleY(zoom);
        }
        scrim.setAlpha((dark ? 0.5f : 0.25f) * Math.max(0f, Math.min(1f, f)));
    }

    /**
     * Retakes the picture of Instagram, which may have changed under the menu (a new bar style),
     * then runs {@code then}. Instagram's own window is copied, so the menu isn't in it.
     */
    private void refreshBackdrop(Runnable then) {
        Window app = activity.getWindow();
        android.graphics.drawable.Drawable old = backdrop != null ? backdrop.getDrawable() : null;
        if (old == null || app == null || android.os.Build.VERSION.SDK_INT < 26) {
            if (then != null) then.run();
            return;
        }
        View decor = app.getDecorView();
        try {
            android.graphics.Bitmap shot = android.graphics.Bitmap.createBitmap(decor.getWidth(), decor.getHeight(),
                    android.graphics.Bitmap.Config.ARGB_8888);
            android.view.PixelCopy.request(app, shot, result -> {
                if (result == android.view.PixelCopy.SUCCESS) backdrop.setImageBitmap(shot);
                if (then != null) then.run();
            }, new android.os.Handler(android.os.Looper.getMainLooper()));
        } catch (Throwable t) {
            if (then != null) then.run();
        }
    }

    private void animateOpen(float target, long duration, Runnable end) {
        animateOpen(target, duration, CLOSE_CURVE, end);
    }

    private void animateOpen(float target, long duration, android.animation.TimeInterpolator curve, Runnable end) {
        if (openAnimator != null) openAnimator.cancel();
        android.animation.ValueAnimator animator = android.animation.ValueAnimator.ofFloat(openProgress, target);
        animator.setDuration(duration);
        animator.setInterpolator(curve);
        animator.addUpdateListener(a -> setOpenProgress((float) a.getAnimatedValue()));
        animator.addListener(new android.animation.AnimatorListenerAdapter() {
            boolean cancelled;

            @Override
            public void onAnimationCancel(android.animation.Animator animation) {
                cancelled = true;
            }

            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                if (!cancelled && end != null) end.run();
            }
        });
        openAnimator = animator;
        animator.start();
    }

    /** Slides the menu away to the right, Instagram coming back with it, then closes it. */
    private void close() {
        if (closing) return;
        closing = true;
        updateBackCallback();
        hideKeyboard(root);
        long duration = Math.max(200, Math.round(440 * Math.min(1f, openProgress)));
        refreshBackdrop(() -> animateOpen(0f, duration, () -> {
            if (dialog.isShowing()) dialog.dismiss();
        }));
    }

    private View buildRoot() {
        root = new FrameLayout(activity);
        root.setBackgroundColor(background);

        pages = new FrameLayout(activity);
        root.addView(pages, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        restartBanner = buildRestartBanner();
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        lp.setMargins(dp(12), 0, dp(12), dp(12));
        root.addView(restartBanner, lp);
        restartBanner.setVisibility(View.GONE);

        undoBar = buildUndoBar();
        FrameLayout.LayoutParams undoLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        undoLp.setMargins(dp(12), 0, dp(12), dp(12));
        root.addView(undoBar, undoLp);
        undoBar.setVisibility(View.GONE);

        // The window is drawn edge to edge: keep the content clear of the status and nav bars.
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        return root;
    }

    // region Navigation

    private void push(Page page, boolean animate) {
        View from = sharedIcon;
        sharedIcon = null;
        if (animating) return;
        View previous = pages.getChildCount() > 0 ? pages.getChildAt(pages.getChildCount() - 1) : null;
        boolean keep = stack.peek() instanceof LatePage;
        View view = page.build();
        stack.push(page);
        pages.addView(view);
        updateBackCallback();
        String reveal = pendingReveal;
        pendingReveal = null;
        if (reveal != null) view.postDelayed(() -> revealSetting(view, reveal), animate ? PUSH_MS : 60);
        if (!animate || previous == null) return;
        if (from != null) flyIconAfterLayout(view, from, view.findViewWithTag("shared_icon"));

        float width = pages.getWidth() > 0 ? pages.getWidth() : activity.getResources().getDisplayMetrics().widthPixels;
        view.setTranslationX(width);
        view.setElevation(dp(2));
        animating = true;
        view.animate().translationX(0f).setDuration(PUSH_MS).setInterpolator(ease())
                .withEndAction(() -> animating = false).start();
        previous.animate().translationX(-width * 0.3f).alpha(0.6f).setDuration(PUSH_MS).setInterpolator(ease())
                .withEndAction(() -> stash(previous, keep)).start();
    }

    /** @return false if already on the first page. */
    private boolean pop() {
        if (animating) return true;
        if (stack.size() <= 1 || pages.getChildCount() < 2) return false;
        stack.pop();
        animating = true;
        View top = pages.getChildAt(pages.getChildCount() - 1);
        View below = pages.getChildAt(pages.getChildCount() - 2);
        leave(top);

        Page under = stack.peek();
        boolean late = under instanceof LatePage;
        View fresh;
        if (late) {
            // As it was left; built again once it's in place, below.
            fresh = below;
            unstash(fresh);
        } else {
            // Rebuild the page underneath so it shows what changed (e.g. a patch's On/Off).
            int index = pages.indexOfChild(below);
            fresh = under.build();
            fresh.setTranslationX(below.getTranslationX());
            fresh.setAlpha(below.getAlpha());
            fresh.setVisibility(View.VISIBLE);
            pages.removeView(below);
            pages.addView(fresh, index);
            restoreScroll(below, fresh);
        }
        updateBackCallback();

        // The header icon flies back into its row, when the row is on screen.
        Object key = top.getTag();
        View header = top.findViewWithTag("shared_icon");
        if (key instanceof String && ((String) key).startsWith("page:") && header != null) {
            String rowTag = "row_icon:" + ((String) key).substring(5);
            fresh.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
                @Override
                public boolean onPreDraw() {
                    fresh.getViewTreeObserver().removeOnPreDrawListener(this);
                    View row = fresh.findViewWithTag(rowTag);
                    if (row != null) flyIcon(header, 0f, row, fresh);
                    return true;
                }
            });
        }

        float width = pages.getWidth();
        fresh.animate().translationX(0f).alpha(1f).setDuration(PUSH_MS).setInterpolator(ease()).start();
        top.animate().translationX(width).scaleX(Math.min(1f, top.getScaleX())).setDuration(PUSH_MS).setInterpolator(ease())
                .withEndAction(() -> {
                    pages.removeView(top);
                    animating = false;
                    // A frame later, so the last frame of the slide isn't held up by it.
                    if (late) pages.post(() -> rebuild(under, fresh));
                }).start();
        return true;
    }

    /**
     * Hides a page under the one on top. A {@link LatePage} only moves off screen: hidden, it would
     * drop out of what's drawn, and Android would let go of its drawing, so it would all be drawn
     * again (the bar previews' glass too) as it slides back.
     */
    private void stash(View page, boolean keep) {
        if (!keep) {
            page.setVisibility(View.INVISIBLE);
            return;
        }
        page.setTranslationX(-Math.max(pages.getWidth(), page.getWidth()));
        page.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    }

    /** Shows a page put away by {@link #stash}, where a page under the top one sits. */
    private void unstash(View page) {
        page.setVisibility(View.VISIBLE);
        page.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        float under = -pages.getWidth() * 0.3f;
        if (page.getTranslationX() < under) page.setTranslationX(under);
    }

    /**
     * A page on its way out (slid or dragged away) is drawn once and then only moved: its live
     * bar previews hold still, and it's kept as a picture while it slides.
     */
    private void leave(View page) {
        app.southstar21.extension.instagram.liquidglass.Builds.hold(page, true);
        page.setLayerType(View.LAYER_TYPE_HARDWARE, null);
    }

    /** Undoes {@link #leave}: the page stayed after all. */
    private void stay(View page) {
        page.setLayerType(View.LAYER_TYPE_NONE, null);
        app.southstar21.extension.instagram.liquidglass.Builds.hold(page, false);
    }

    /** Whether the page under the top one is a {@link LatePage}. */
    private boolean lateUnder() {
        java.util.Iterator<Page> it = stack.iterator();
        if (!it.hasNext()) return false;
        it.next();
        return it.hasNext() && it.next() instanceof LatePage;
    }

    /** Builds {@code page} again in place of {@code view}, if they're still the page on top. */
    private void rebuild(Page page, View view) {
        if (stack.isEmpty() || stack.peek() != page || pages.getChildCount() == 0
                || pages.getChildAt(pages.getChildCount() - 1) != view) return;
        if (animating || backTop != null) {
            // Not while it's being dragged or slid: once it's still again.
            pages.postDelayed(() -> rebuild(page, view), PUSH_MS);
            return;
        }
        refreshTop();
    }

    private static void restoreScroll(View from, View to) {
        if (from instanceof ViewGroup && to instanceof ViewGroup) {
            ScrollView a = findScroll((ViewGroup) from), b = findScroll((ViewGroup) to);
            if (a != null && b != null) {
                // Scrolled before the first frame, not after it: no flash of the top of the page,
                // and the row an icon flies back into is already where it will stay.
                int y = a.getScrollY();
                b.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
                    @Override
                    public boolean onPreDraw() {
                        b.getViewTreeObserver().removeOnPreDrawListener(this);
                        b.scrollTo(0, y);
                        return true;
                    }
                });
            }
        }
    }

    private static ScrollView findScroll(ViewGroup group) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof ScrollView) return (ScrollView) child;
        }
        return null;
    }

    private static PathInterpolator ease() {
        return new PathInterpolator(0.2f, 0.9f, 0.3f, 1f);
    }

    /** Flies {@code from} into {@code to} once {@code page} is laid out, which happens on its first frame. */
    private void flyIconAfterLayout(View page, View from, View to) {
        if (to == null) return;
        page.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                page.getViewTreeObserver().removeOnPreDrawListener(this);
                flyIcon(from, 0f, to, page);
                return true;
            }
        });
    }

    /**
     * Flies a copy of the icon {@code from} to where {@code to} will be once {@code toPage} has
     * slid back into place, hiding both meanwhile so only the copy moves. The target is looked up
     * on every frame, so a page scrolled during the flight still gets the icon landing on its row.
     */
    private void flyIcon(View from, float fromShiftX, View to, View toPage) {
        if (!(from instanceof ImageView) || root == null || from.getWidth() == 0 || to.getWidth() == 0) return;
        int[] rootAt = new int[2], fromAt = new int[2], toAt = new int[2];
        root.getLocationInWindow(rootAt);
        from.getLocationInWindow(fromAt);
        to.getLocationInWindow(toAt);
        float fx = fromAt[0] - rootAt[0] - fromShiftX, fy = fromAt[1] - rootAt[1];
        float tx = toAt[0] - rootAt[0] - toPage.getTranslationX(), ty = toAt[1] - rootAt[1];
        if (ty < -to.getHeight() || ty > root.getHeight()) return;

        ImageView copy = new ImageView(activity);
        copy.setImageDrawable(((ImageView) from).getDrawable().getConstantState() != null
                ? ((ImageView) from).getDrawable().getConstantState().newDrawable() : ((ImageView) from).getDrawable());
        root.addView(copy, new FrameLayout.LayoutParams(from.getWidth(), from.getHeight()));
        copy.setPivotX(0f);
        copy.setPivotY(0f);
        copy.setX(fx);
        copy.setY(fy);
        copy.setElevation(dp(8));
        from.setAlpha(0f);
        to.setAlpha(0f);
        float scale = to.getWidth() / (float) from.getWidth();
        android.animation.ValueAnimator flight = android.animation.ValueAnimator.ofFloat(0f, 1f);
        flight.setDuration(440);
        flight.setInterpolator(new PathInterpolator(0.3f, 1.15f, 0.5f, 1f));
        float[] target = {tx, ty};
        flight.addUpdateListener(a -> {
            // Where the row is now: it moves if its page is scrolled mid-flight.
            if (to.isAttachedToWindow()) {
                root.getLocationInWindow(rootAt);
                to.getLocationInWindow(toAt);
                target[0] = toAt[0] - rootAt[0] - toPage.getTranslationX();
                target[1] = toAt[1] - rootAt[1];
            }
            float f = (float) a.getAnimatedValue();
            copy.setX(fx + (target[0] - fx) * f);
            copy.setY(fy + (target[1] - fy) * f);
            copy.setScaleX(1f + (scale - 1f) * f);
            copy.setScaleY(1f + (scale - 1f) * f);
        });
        flight.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                to.setAlpha(1f);
                from.setAlpha(1f);
                root.removeView(copy);
            }
        });
        flight.start();
    }

    /**
     * Lets the system's predictive back gesture drag the top page (Android 14+): it shrinks into a
     * card that follows the finger, with the page underneath sliding in behind it.
     */
    private void updateBackCallback() {
        if (android.os.Build.VERSION.SDK_INT < 34 || dialog == null) return;
        // On the first page the gesture drags the whole menu off, back to Instagram.
        boolean want = !closing;
        if (want == backRegistered) return;
        android.window.OnBackInvokedDispatcher dispatcher = dialog.getOnBackInvokedDispatcher();
        if (backCallback == null) backCallback = new android.window.OnBackAnimationCallback() {
            boolean closeDrag;

            @Override
            public void onBackStarted(android.window.BackEvent event) {
                closeDrag = stack.size() <= 1 && !animating;
                if (closeDrag) refreshBackdrop(null);
                if (closeDrag) {
                    if (openAnimator != null) openAnimator.cancel();
                } else {
                    startBackDrag();
                }
            }

            @Override
            public void onBackProgressed(android.window.BackEvent event) {
                if (closeDrag) setOpenProgress(1f - 0.55f * event.getProgress());
                else dragBack(event.getProgress(), event.getSwipeEdge() == android.window.BackEvent.EDGE_RIGHT);
            }

            @Override
            public void onBackInvoked() {
                if (closeDrag) {
                    closeDrag = false;
                    close();
                    return;
                }
                backTop = backBelow = null;
                if (!pop()) close();
            }

            @Override
            public void onBackCancelled() {
                if (closeDrag) {
                    closeDrag = false;
                    animateOpen(1f, 300, OPEN_CURVE, null);
                } else {
                    cancelBackDrag();
                }
            }
        };
        android.window.OnBackInvokedCallback callback = (android.window.OnBackInvokedCallback) backCallback;
        if (want) dispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback);
        else dispatcher.unregisterOnBackInvokedCallback(callback);
        backRegistered = want;
    }

    private void startBackDrag() {
        if (animating || pages.getChildCount() < 2) return;
        backTop = pages.getChildAt(pages.getChildCount() - 1);
        backBelow = pages.getChildAt(pages.getChildCount() - 2);
        unstash(backBelow);
        leave(backTop);
        backTop.setClipToOutline(true);
    }

    private void dragBack(float progress, boolean fromRight) {
        if (backTop == null) return;
        float width = pages.getWidth();
        float eased = 1f - (1f - progress) * (1f - progress);
        float scale = 1f - 0.1f * eased;
        backTop.setScaleX(scale);
        backTop.setScaleY(scale);
        backTop.setTranslationX((fromRight ? -1 : 1) * dp(40) * eased);
        float radius = dp(28) * eased;
        backTop.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
        });
        backBelow.setTranslationX(-width * 0.3f * (1f - eased * 0.6f));
        backBelow.setAlpha(0.6f + 0.25f * eased);
    }

    private void cancelBackDrag() {
        View top = backTop, below = backBelow;
        backTop = backBelow = null;
        if (top == null) return;
        stay(top);
        float width = pages.getWidth();
        top.animate().scaleX(1f).scaleY(1f).translationX(0f).setDuration(220).setInterpolator(ease())
                .withEndAction(() -> {
                    top.setClipToOutline(false);
                    top.setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);
                }).start();
        below.animate().translationX(-width * 0.3f).alpha(0.6f).setDuration(220).setInterpolator(ease())
                .withEndAction(() -> stash(below, lateUnder())).start();
    }

    // endregion

    // region Pages

    private View buildPatchList() {
        LinearLayout list = pageList();

        // southstar21.dev logo, centered, the glass one from the README for this theme. Its view
        // is taller than the 26dp lettering, to leave room for the shadow.
        ImageView logo = new ImageView(activity);
        logo.setImageDrawable(new Logo(dark));
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setContentDescription("southstar21.dev");
        // Holding the logo replays the first-launch welcome.
        logo.setOnLongClickListener(v -> {
            v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            WhatsNew.showWelcome(activity, dialog != null ? dialog.getWindow() : activity.getWindow());
            return true;
        });
        float logoUnit = dp(26) / Logo.HEIGHT;
        LinearLayout.LayoutParams logoParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                Math.round((Logo.HEIGHT + Logo.PAD_TOP + Logo.PAD_BOTTOM) * logoUnit));
        logoParams.setMargins(dp(12), Math.max(0, dp(8) - Math.round(Logo.PAD_TOP * logoUnit)), dp(12), 0);
        list.addView(logo, logoParams);
        TextView subtitle = text("southstar21 Patches for Instagram", 15, textSecondary, false);
        subtitle.setTag("bar_anchor");
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setPadding(dp(4), Math.max(0, dp(10) - Math.round(Logo.PAD_BOTTOM * logoUnit)), dp(4), dp(3));
        list.addView(subtitle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView madeBy = text("Made with \u2764\uFE0F by southstar21 | "
                + app.southstar21.extension.instagram.BuildConfig.PATCHES_VERSION, 13, textTertiary, false);
        madeBy.setGravity(Gravity.CENTER);
        madeBy.setPadding(dp(4), 0, dp(4), dp(10));
        list.addView(madeBy, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        int searchable = searchIndex().size();
        if (searchable > 0) {
            TextView search = searchField("Search " + searchable + " settings");
            search.setOnClickListener(v -> {
                if (!animating) push(this::buildSearchPage, true);
            });
            LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40));
            searchLp.topMargin = dp(8);
            list.addView(search, searchLp);
        }

        // First: the community, before the patches.
        list.addView(sectionHeader("Community"));
        LinearLayout community = cardView();
        community.addView(navigationRow(Icons.Glyph.COMMUNITY, PURPLE, "Community",
                app.southstar21.extension.instagram.community.CommunityPatch.isIncluded()
                        ? "Glass themes by other people" : "Glass themes by other people. Needs its patch.", "Beta",
                this::openCommunity));
        list.addView(community);

        List<PatchSettings> patches = Settings.includedPatches();
        if (patches.isEmpty()) {
            list.addView(sectionHeader(null));
            LinearLayout empty = cardView();
            TextView message = text("No patches with settings are included in this build.", 15, textSecondary, false);
            message.setPadding(dp(16), dp(16), dp(16), dp(16));
            empty.addView(message);
            list.addView(empty);
        } else {
            int on = 0;
            for (PatchSettings p : patches) if (p.enabled.get()) on++;
            list.addView(sectionHeader("Installed patches"));
            LinearLayout patchCard = cardView();
            for (int i = 0; i < patches.size(); i++) {
                PatchSettings patch = patches.get(i);
                if (i > 0) patchCard.addView(dividerView(true));
                patchCard.addView(navigationRow(patch.glyph, patch.color, patch.title, shortDescription(patch),
                        patch.enabled.get() ? "On" : "Off", () -> push(() -> buildPatchPage(patch), true)));
            }
            list.addView(patchCard);
            list.addView(sectionFooter(on + " of " + patches.size() + (patches.size() == 1 ? " patch" : " patches")
                    + " on. Patches not selected in Morphe Manager aren't listed."));
        }

        list.addView(sectionHeader("Compatibility"));
        LinearLayout compat = cardView();
        compat.addView(compatibilityRow());
        list.addView(compat);

        list.addView(sectionHeader("App"));
        LinearLayout app = cardView();
        app.addView(actionRow(Icons.Glyph.RESTART, GREEN, "Restart Instagram", textPrimary,
                () -> RestartSplash.restart(activity)));
        if (!patches.isEmpty()) {
            app.addView(dividerView(true));
            app.addView(actionRow(Icons.Glyph.RESET, RED, "Reset all settings", RED, () -> confirm(
                    "Reset all settings?",
                    "Every patch goes back to its defaults and is switched on.",
                    "Reset", () -> {
                        for (PatchSettings p : patches) p.reset();
                        markRestartNeeded();
                        replaceTop();
                    })));
        }
        list.addView(app);

        // Last: what's new after updates, and every change so far.
        list.addView(sectionHeader("Updates"));
        LinearLayout updates = cardView();
        updates.addView(switchRow(WhatsNew.SHOW, WhatsNew.SHOW.title, WhatsNew.SHOW.summary, null));
        updates.addView(dividerView(false));
        updates.addView(navigationRow(Icons.Glyph.NEWS, ACCENT, "Changelog", null, Changelog.installed(),
                () -> push(this::buildChangelogPage, true)));
        list.addView(updates);

        return page(rootBackLabel, "Patches", list, null);
    }

    /** Community themes' pages, made the first time Community is opened. */
    private app.southstar21.extension.instagram.community.Pages communityPages;

    private void openCommunity() {
        if (!app.southstar21.extension.instagram.community.CommunityPatch.isIncluded()) {
            push(this::buildCommunityPage, true);
            return;
        }
        if (communityPages == null) {
            communityPages = app.southstar21.extension.instagram.community.Community.pages(activity,
                    new app.southstar21.extension.instagram.community.Host() {
                        @Override
                        public void push(PageBuilder page) {
                            SettingsMenu.this.push((LatePage) page::build, true);
                        }

                        @Override
                        public void back() {
                            pop();
                        }

                        @Override
                        public void refresh() {
                            refreshTop();
                        }

                        @Override
                        public View frame(String backLabel, String title, LinearLayout content) {
                            return page(backLabel, title, content, null);
                        }

                        @Override
                        public LinearLayout list() {
                            return pageList();
                        }
                    });
        }
        communityPages.open();
    }

    /** Builds the page on top again in place, scrolled where it was. */
    private void refreshTop() {
        if (animating || stack.isEmpty() || pages.getChildCount() == 0) return;
        View old = pages.getChildAt(pages.getChildCount() - 1);
        View fresh = stack.peek().build();
        int index = pages.indexOfChild(old);
        pages.removeView(old);
        pages.addView(fresh, index);
        restoreScroll(old, fresh);
    }

    /** Without the Community themes patch: what it is, and how to get it. */
    private View buildCommunityPage() {
        LinearLayout list = pageList();
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setGravity(Gravity.CENTER_HORIZONTAL);
        header.setPadding(dp(16), dp(8), dp(16), dp(8));
        ImageView icon = new ImageView(activity);
        icon.setImageDrawable(Icons.tile(Icons.Glyph.COMMUNITY, PURPLE, density));
        header.addView(icon, new LinearLayout.LayoutParams(dp(64), dp(64)));
        TextView name = text("Community", 24, textPrimary, true);
        name.setTag("bar_anchor");
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, dp(12), 0, 0);
        header.addView(name);
        TextView soon = text("Glass bar themes made by other people: try them on your bar, add the ones you "
                + "like and share your own builds.", 15, textSecondary, false);
        soon.setGravity(Gravity.CENTER);
        soon.setPadding(0, dp(6), 0, 0);
        header.addView(soon);
        list.addView(header);
        list.addView(sectionFooter("To use it, patch Instagram again with the Community themes patch turned on. "
                + "It's off by default, so nothing goes to the server unless you choose it."));
        return page("Patches", "Community", list, null);
    }

    /** Every version's changes for Instagram, newest first, one card each. */
    private View buildChangelogPage() {
        LinearLayout list = pageList();
        TextView title = text("Changelog", 30, textPrimary, true);
        title.setTag("bar_anchor");
        title.setPadding(dp(4), dp(4), dp(4), dp(4));
        list.addView(title);

        String installed = Changelog.installed();
        for (Changelog.Version version : Changelog.all()) {
            LinearLayout card = cardView();
            card.setPadding(dp(16), dp(14), dp(16), dp(10));
            LinearLayout head = new LinearLayout(activity);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.addView(text(version.name, 18, textPrimary, true));
            if (version.name.equals(installed)) {
                TextView badge = text("INSTALLED", 11, dark ? 0xFF64B5FF : 0xFF0077C8, true);
                GradientDrawable shape = new GradientDrawable();
                shape.setColor(dark ? 0x330095F6 : 0xFFE6F3FE);
                shape.setCornerRadius(dp(10));
                badge.setBackground(shape);
                badge.setPadding(dp(8), dp(2), dp(8), dp(2));
                LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                badgeLp.leftMargin = dp(8);
                head.addView(badge, badgeLp);
            }
            View fill = new View(activity);
            head.addView(fill, new LinearLayout.LayoutParams(0, 1, 1f));
            head.addView(text(WhatsNew.shortDate(version.date), 13, textSecondary, false));
            card.addView(head);
            for (Changelog.Section section : version.sections) {
                TextView label = text(Changelog.label(section.kind), 12, WhatsNew.kindColorFor(section.kind, dark), true);
                label.setLetterSpacing(0.04f);
                label.setPadding(0, dp(12), 0, dp(2));
                card.addView(label);
                for (String item : section.items) {
                    LinearLayout row = new LinearLayout(activity);
                    row.setPadding(0, dp(5), 0, dp(5));
                    View dot = new View(activity);
                    GradientDrawable dotShape = new GradientDrawable();
                    dotShape.setShape(GradientDrawable.OVAL);
                    dotShape.setColor(textTertiary);
                    dot.setBackground(dotShape);
                    LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(6), dp(6));
                    dotLp.topMargin = dp(8);
                    dotLp.rightMargin = dp(10);
                    row.addView(dot, dotLp);
                    TextView words = text(item, 15, textPrimary, false);
                    words.setLineSpacing(0f, 1.12f);
                    row.addView(words, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    card.addView(row);
                }
            }
            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            cardLp.topMargin = dp(12);
            list.addView(card, cardLp);
        }
        list.addView(sectionFooter("Instagram changes only: other apps' changes and the links to commits "
                + "and issues are left out."));
        return page("Patches", "Changelog", list, null);
    }

    /** The Compatibility row on the first page: a tick when nothing clashes, else how many settings do. */
    private View compatibilityRow() {
        List<Compatibility.Clash> clashes = Compatibility.active();
        String summary;
        if (!Compatibility.hushGramInstalled()) summary = "HushGram isn't installed. Nothing clashes.";
        else if (Compatibility.hushGramPaused()) summary = "HushGram is paused. Nothing clashes.";
        else if (clashes.isEmpty()) summary = "None of your HushGram settings clash.";
        else summary = clashes.size() == 1 ? "1 of its settings clashes. Tap to see which."
                    : clashes.size() + " of its settings clash. Tap to see which.";
        boolean ok = clashes.isEmpty();
        return navigationRow(ok ? Icons.Glyph.CHECK : Icons.Glyph.WARNING, ok ? GREEN : ORANGE, "HushGram",
                summary, ok ? "" : String.valueOf(clashes.size()),
                () -> push(this::buildCompatibilityPage, true));
    }

    /** Which HushGram settings break these patches, and where in HushGram to turn them off. */
    private View buildCompatibilityPage() {
        LinearLayout list = pageList();
        boolean installed = Compatibility.hushGramInstalled();
        List<Compatibility.Clash> clashes = Compatibility.active();
        boolean ok = clashes.isEmpty();

        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setGravity(Gravity.CENTER_HORIZONTAL);
        header.setPadding(dp(16), dp(8), dp(16), dp(8));
        ImageView icon = new ImageView(activity);
        icon.setImageDrawable(Icons.tile(ok ? Icons.Glyph.CHECK : Icons.Glyph.WARNING, ok ? GREEN : ORANGE, density));
        header.addView(icon, new LinearLayout.LayoutParams(dp(64), dp(64)));
        TextView name = text("HushGram", 24, textPrimary, true);
        name.setTag("bar_anchor");
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, dp(12), 0, 0);
        header.addView(name);
        TextView about = text("Some HushGram settings break these patches when both are on. This page "
                + "lists the ones you have on and turns them off for you.", 15, textSecondary, false);
        about.setGravity(Gravity.CENTER);
        about.setPadding(0, dp(6), 0, 0);
        header.addView(about);
        list.addView(header);

        if (!installed) {
            list.addView(sectionHeader(null));
            LinearLayout card = cardView();
            card.addView(statusRow(Icons.Glyph.CHECK, GREEN, "You're good",
                    "HushGram isn't installed, so nothing clashes."));
            list.addView(card);
            list.addView(sectionFooter("If you also patch Instagram with HushGram, the settings of it that "
                    + "clash with these patches show up here."));
            return tagged(page("Patches", "HushGram", list, null), "HushGram", icon);
        }

        if (Compatibility.hushGramPaused()) {
            list.addView(sectionHeader(null));
            LinearLayout card = cardView();
            card.addView(statusRow(Icons.Glyph.CHECK, GREEN, "HushGram is paused",
                    "All its settings are off until you resume it, so nothing clashes."));
            list.addView(card);
        } else if (ok) {
            list.addView(sectionHeader(null));
            LinearLayout card = cardView();
            card.addView(statusRow(Icons.Glyph.CHECK, GREEN, "You're good",
                    "None of your HushGram settings clash with these patches."));
            list.addView(card);
        } else {
            list.addView(sectionHeader(clashes.size() == 1 ? "Turn this off" : "Turn these off"));
            LinearLayout card = cardView();
            for (int i = 0; i < clashes.size(); i++) {
                Compatibility.Clash clash = clashes.get(i);
                if (i > 0) card.addView(dividerView(false));
                card.addView(clashRow(clash));
            }
            list.addView(card);
            if (clashes.size() > 1) {
                list.addView(sectionHeader(null));
                LinearLayout all = cardView();
                all.addView(actionRow(Icons.Glyph.CHECK, GREEN, "Turn all off", ACCENT,
                        () -> fixed(Compatibility.turnOffAll(clashes))));
                list.addView(all);
            }
            list.addView(sectionFooter("Turn off changes the setting in HushGram. You can also turn it off "
                    + "there, or turn off the patch it breaks in this menu."));
        }

        list.addView(sectionHeader(null));
        LinearLayout open = cardView();
        open.addView(actionRow(Icons.Glyph.PATCH, ACCENT, "Open HushGram settings", ACCENT, () -> {
            dialog.dismiss();
            if (!Compatibility.openHushGramSettings(activity)) {
                Toast.makeText(activity, "Open HushGram settings from the top of Instagram's Settings "
                        + "and activity.", Toast.LENGTH_LONG).show();
            }
        }));
        list.addView(open);
        list.addView(sectionFooter("They also open from the top of Instagram's Settings and activity."));
        return tagged(page("Patches", "HushGram", list, null), "HushGram", icon);
    }

    /** An icon, a title and a summary, with nothing to tap. */
    private View statusRow(Icons.Glyph glyph, int color, String title, String summary) {
        LinearLayout row = rowContainer(dp(60));
        row.addView(iconView(glyph, color, 32));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = dp(12);
        row.addView(labels(title, summary, false), lp);
        return row;
    }

    /** A clashing setting: its name, what it breaks, where it is in HushGram, and a button to turn it off. */
    private View clashRow(Compatibility.Clash clash) {
        LinearLayout row = rowContainer(dp(60));
        LinearLayout labels = labels(clash.setting, clash.problem, false);
        TextView where = text("In " + clash.where()
                + (clash.restart ? ". Needs a restart." : "."), 13, textSecondary, false);
        where.setPadding(0, dp(6), dp(8), 0);
        labels.addView(where);
        row.addView(labels, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView button = text("Turn off", 14, ACCENT, true);
        button.setPadding(dp(12), dp(6), dp(12), dp(6));
        GradientDrawable chip = new GradientDrawable();
        chip.setColor((ACCENT & 0x00FFFFFF) | (dark ? 0x33000000 : 0x1F000000));
        chip.setCornerRadius(dp(14));
        button.setBackground(chip);
        button.setContentDescription("Turn off " + clash.setting + " in HushGram");
        button.setOnClickListener(v -> fixed(Compatibility.turnOff(clash)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(4);
        row.addView(button, lp);
        return row;
    }

    /** After turning HushGram settings off: shows the restart banner if needed, and redraws the page. */
    private void fixed(boolean restart) {
        if (restart) markRestartNeeded();
        replaceTop();
    }

    private View buildPatchPage(PatchSettings patch) {
        LinearLayout list = pageList();

        // Header: big icon, name and what the patch does.
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setGravity(Gravity.CENTER_HORIZONTAL);
        header.setPadding(dp(16), dp(8), dp(16), dp(8));
        ImageView icon = new ImageView(activity);
        icon.setImageDrawable(Icons.tile(patch.glyph, patch.color, density));
        header.addView(icon, new LinearLayout.LayoutParams(dp(64), dp(64)));
        TextView name = text(patch.title, 24, textPrimary, true);
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, dp(12), 0, 0);
        name.setTag("bar_anchor");
        header.addView(name);
        if (!TextUtils.isEmpty(patch.description)) {
            TextView description = text(patch.description, 15, textSecondary, false);
            description.setGravity(Gravity.CENTER);
            description.setPadding(dp(8), dp(4), dp(8), 0);
            header.addView(description);
        }
        if (!TextUtils.isEmpty(patch.aboutWhat)) {
            TextView about = text("What is this?", 15, ACCENT, false);
            about.setGravity(Gravity.CENTER);
            about.setPadding(dp(12), dp(6), dp(12), dp(6));
            about.setBackground(ripple());
            about.setOnClickListener(v -> push(() -> buildAboutPage(patch), true));
            LinearLayout.LayoutParams aboutLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            aboutLp.topMargin = dp(4);
            header.addView(about, aboutLp);
        }
        list.addView(header);

        List<View> dependent = new ArrayList<>();

        list.addView(sectionHeader(null));
        LinearLayout main = cardView();
        restartNames.put(patch.enabled.key, patch.title);
        TextView offHint = text("While it's off, Instagram works as without the patch. Your settings here are kept.",
                13, textSecondary, false);
        offHint.setPadding(dp(16), dp(7), dp(16), 0);
        offHint.setVisibility(patch.enabled.get() ? View.GONE : View.VISIBLE);
        main.addView(switchRow(patch.enabled, "Enabled", null, enabled -> {
            setEnabled(dependent, enabled);
            if (enabled) Motion.collapse(offHint);
            else Motion.expand(offHint);
        }));
        list.addView(main);
        list.addView(offHint, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        if (patch.header != null) {
            View block = null;
            try {
                block = patch.header.create(activity, this::replaceTop);
            } catch (Throwable t) {
                android.util.Log.e("southstar21", "Header failed", t);
            }
            if (block != null) {
                LinearLayout.LayoutParams blockLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                blockLp.topMargin = dp(18);
                list.addView(block, blockLp);
                dependent.add(block);
            }
        }

        PatchSettings.CustomizePage page = patch.activeCustomizePage();
        if (page != null && page.preview != null) {
            View space = sectionHeader(null);
            list.addView(space);
            LinearLayout customize = cardView();
            customize.addView(navigationRow(patch.glyph, patch.color, page.title, page.summary,
                    "", () -> push(() -> buildCustomizePage(patch, page), true)));
            list.addView(customize);
            dependent.add(space);
            dependent.add(customize);
        }

        addGroups(list, patch, patch.groups, dependent, false);
        setEnabled(dependent, patch.enabled.get());

        list.addView(sectionHeader(null));
        LinearLayout reset = cardView();
        TextView resetText = text("Reset to defaults", 16, ACCENT, false);
        resetText.setGravity(Gravity.CENTER);
        resetText.setMinHeight(dp(50));
        resetText.setBackground(ripple());
        resetText.setOnClickListener(v -> resetWithUndo(patch.allSettings(), patch.title + " reset to defaults",
                patch::reset, true));
        reset.addView(resetText, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        list.addView(reset);
        list.addView(sectionFooter("A blue dot marks a setting you changed from its default. Long press "
                + "a setting to put it back on its own."));

        return tagged(page("Patches", patch.title, list, null), patch.title, icon);
    }

    /**
     * A patch's customization page: its live preview pinned at the top, under the top bar,
     * and its settings scrolling beneath. Sliders apply while they're dragged, so the preview
     * follows the finger.
     */
    private View buildCustomizePage(PatchSettings patch, PatchSettings.CustomizePage page) {
        LinearLayout list = pageList();
        addGroups(list, patch, page.groups, new ArrayList<>(), true);

        list.addView(sectionHeader(null));
        LinearLayout reset = cardView();
        TextView resetText = text("Reset to defaults", 16, ACCENT, false);
        resetText.setGravity(Gravity.CENTER);
        resetText.setMinHeight(dp(50));
        resetText.setBackground(ripple());
        resetText.setOnClickListener(v -> resetWithUndo(page.settings, page.title + " reset to defaults", () -> {
            for (Setting setting : page.settings) setting.reset();
        }, false));
        reset.addView(resetText, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        list.addView(reset);

        View preview = null;
        try {
            preview = page.preview.create(activity, this::replaceTop);
        } catch (Throwable t) {
            android.util.Log.e("southstar21", "Preview failed", t);
        }
        return page(patch.title, null, list, preview);
    }

    /**
     * Adds {@code groups} to {@code list} as titled cards, collecting their views in
     * {@code dependent} so the patch's switch can grey them out.
     *
     * @param live sliders save while they're dragged rather than when let go
     */
    private void addGroups(LinearLayout list, PatchSettings patch, List<SettingsGroup> groups,
                           List<View> dependent, boolean live) {
        helpPatch = patch;
        Map<BooleanSetting, List<View>> folds = new HashMap<>();
        for (SettingsGroup group : groups) {
            View headerView = sectionHeader(group.title);
            list.addView(headerView);
            LinearLayout groupCard = cardView();
            for (Setting setting : group.settings) {
                View row;
                if (setting instanceof TimeSetting) {
                    row = timeRow((TimeSetting) setting);
                } else if (setting instanceof StringSetting) {
                    row = textRow((StringSetting) setting);
                } else if (setting instanceof ActionSetting) {
                    row = buttonRow((ActionSetting) setting);
                } else if (setting instanceof IntSetting) {
                    row = sliderRow((IntSetting) setting, live);
                } else if (setting instanceof ChoiceSetting) {
                    row = choiceRow((ChoiceSetting) setting);
                } else {
                    // Switching a setting that others depend on unfolds or folds them away.
                    BooleanSetting parent = (BooleanSetting) setting;
                    row = switchRow(parent, setting.title, setting.summary, checked -> {
                        List<View> children = folds.get(parent);
                        if (children == null) return;
                        for (View child : children) {
                            if (checked) Motion.expand(child);
                            else Motion.collapse(child);
                        }
                    });
                }
                row.setTag("setting:" + setting.key);
                boolean first = groupCard.getChildCount() == 0;
                if (setting.shownWhen != null) {
                    // Divider and row fold together.
                    LinearLayout fold = new LinearLayout(activity);
                    fold.setOrientation(LinearLayout.VERTICAL);
                    if (!first) fold.addView(dividerView(false));
                    fold.addView(row);
                    fold.setVisibility(setting.shownWhen.get() ? View.VISIBLE : View.GONE);
                    List<View> children = folds.get(setting.shownWhen);
                    if (children == null) folds.put(setting.shownWhen, children = new ArrayList<>());
                    children.add(fold);
                    groupCard.addView(fold, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT));
                } else {
                    if (!first) groupCard.addView(dividerView(false));
                    groupCard.addView(row);
                }
            }
            list.addView(groupCard);
            dependent.add(headerView);
            dependent.add(groupCard);
            if (!TextUtils.isEmpty(group.footer)) {
                View footer = sectionFooter(group.footer);
                list.addView(footer);
                dependent.add(footer);
            }
        }
    }

    /** "What is this?": what a patch does and what it's for, in plain words. */
    private View buildAboutPage(PatchSettings patch) {
        LinearLayout list = pageList();

        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setGravity(Gravity.CENTER_HORIZONTAL);
        header.setPadding(dp(16), dp(8), dp(16), dp(8));
        ImageView icon = new ImageView(activity);
        icon.setImageDrawable(Icons.tile(patch.glyph, patch.color, density));
        header.addView(icon, new LinearLayout.LayoutParams(dp(64), dp(64)));
        TextView name = text(patch.title, 24, textPrimary, true);
        name.setGravity(Gravity.CENTER);
        name.setPadding(0, dp(12), 0, 0);
        header.addView(name);
        list.addView(header);

        addAboutSection(list, "What it does", patch.aboutWhat);
        addAboutSection(list, "What it's for", patch.aboutWhy);
        return page(patch.title, null, list, null);
    }

    private void addAboutSection(LinearLayout list, String title, String body) {
        if (TextUtils.isEmpty(body)) return;
        list.addView(sectionHeader(title));
        LinearLayout section = cardView();
        TextView text = text(body, 16, textPrimary, false);
        text.setLineSpacing(0, 1.2f);
        text.setPadding(dp(16), dp(14), dp(16), dp(14));
        section.addView(text);
        list.addView(section);
    }

    /** Rebuilds the visible page in place, e.g. after a reset. */
    private void replaceTop() {
        Page page = stack.peek();
        if (page == null) return;
        View old = pages.getChildAt(pages.getChildCount() - 1);
        View fresh = page.build();
        pages.removeView(old);
        pages.addView(fresh);
        restoreScroll(old, fresh);
    }

    /**
     * A page: a top bar with a back button, and the scrolling content. On the first page
     * the back button closes the menu.
     */
    /** Marks a page and its header icon so the icon can fly to and from the row that opened it. */
    private static View tagged(View page, String key, View icon) {
        page.setTag("page:" + key);
        icon.setTag("shared_icon");
        return page;
    }

    /**
     * A page with {@code pinned} (e.g. a live preview) fixed between the top bar and the content.
     *
     * @param barTitle shown small in the top bar once the page's own title (tagged "bar_anchor")
     *                 has scrolled under it; null for none
     */
    private View page(String backLabel, String barTitle, LinearLayout content, View pinned) {
        LinearLayout page = new LinearLayout(activity);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(background);
        page.setClickable(true); // Don't let touches fall through to the page underneath.

        FrameLayout bar = new FrameLayout(activity);
        LinearLayout back = new LinearLayout(activity);
        back.setGravity(Gravity.CENTER_VERTICAL);
        back.setPadding(dp(8), 0, dp(12), 0);
        ImageView chevron = new ImageView(activity);
        chevron.setImageDrawable(Icons.chevron(backLabel == null ? textPrimary : ACCENT, density, true));
        back.addView(chevron, new LinearLayout.LayoutParams(dp(24), dp(24)));
        if (backLabel != null) {
            back.addView(text(backLabel, 17, ACCENT, false));
            back.setContentDescription("Back to " + backLabel);
        } else {
            back.setContentDescription("Close");
        }
        back.setBackground(ripple());
        back.setOnClickListener(v -> {
            if (!pop()) close();
        });
        bar.addView(back, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48),
                Gravity.START | Gravity.CENTER_VERTICAL));
        TextView barTitleView = null;
        View hairline = new View(activity);
        hairline.setBackgroundColor(divider);
        hairline.setAlpha(0f);
        bar.addView(hairline, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                Math.max(1, Math.round(0.5f * density)), Gravity.BOTTOM));
        if (barTitle != null) {
            barTitleView = text(barTitle, 17, textPrimary, true);
            barTitleView.setSingleLine(true);
            barTitleView.setEllipsize(TextUtils.TruncateAt.END);
            barTitleView.setGravity(Gravity.CENTER);
            barTitleView.setAlpha(0f);
            FrameLayout.LayoutParams titleLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
            titleLp.leftMargin = titleLp.rightMargin = dp(104);
            bar.addView(barTitleView, titleLp);
        }
        page.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));

        if (pinned != null) {
            LinearLayout.LayoutParams pinnedLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            pinnedLp.setMargins(dp(16), 0, dp(16), dp(4));
            page.addView(pinned, pinnedLp);
        }

        ScrollView scroll = new ScrollView(activity);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        scroll.addView(content);
        page.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // The title fades into the bar, with a hairline under it, as the page's own title scrolls away.
        TextView titleView = barTitleView;
        View anchor = content.findViewWithTag("bar_anchor");
        if (titleView != null && anchor == null) titleView.setAlpha(1f);
        scroll.setOnScrollChangeListener((v, x, y, oldX, oldY) -> {
            hairline.setAlpha(Math.min(1f, y / (float) dp(12)));
            if (titleView == null || anchor == null) return;
            int bottom = anchor.getBottom();
            for (View p = (View) anchor.getParent(); p != null && p != content; p = (View) p.getParent()) {
                bottom += p.getTop();
            }
            float f = Math.max(0f, Math.min(1f, (y - bottom + dp(6)) / (float) dp(22)));
            titleView.setAlpha(f);
            titleView.setTranslationY((1f - f) * dp(6));
        });
        return page;
    }

    private LinearLayout pageList() {
        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        // Room at the bottom for the restart banner.
        list.setPadding(dp(16), 0, dp(16), dp(104));
        return list;
    }

    // endregion

    // region Search

    /** A setting as search finds it: its patch, the customization page it's on (or null) and its group. */
    private static final class Hit {
        final PatchSettings patch;
        final PatchSettings.CustomizePage page;
        final String group;
        final Setting setting;
        /** In the patch's full screen editor rather than on a page. */
        final boolean studio;

        Hit(PatchSettings patch, PatchSettings.CustomizePage page, String group, Setting setting) {
            this(patch, page, group, setting, false);
        }

        Hit(PatchSettings patch, PatchSettings.CustomizePage page, String group, Setting setting, boolean studio) {
            this.patch = patch;
            this.page = page;
            this.group = group;
            this.setting = setting;
            this.studio = studio;
        }
    }

    /** Every setting with a row, in menu order, each once. */
    private static List<Hit> searchIndex() {
        List<Hit> hits = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (PatchSettings patch : Settings.includedPatches()) {
            for (SettingsGroup group : patch.groups) {
                for (Setting s : group.settings) {
                    if (seen.add(s.key)) hits.add(new Hit(patch, null, group.title, s));
                }
            }
            // A setting in both goes where the patch's page leads now: the editor unless a page is linked.
            boolean studioFirst = patch.studio != null && patch.activeCustomizePage() == null;
            if (studioFirst) addStudioHits(hits, seen, patch);
            for (PatchSettings.CustomizePage page : patch.customizePages) {
                for (SettingsGroup group : page.groups) {
                    for (Setting s : group.settings) {
                        if (seen.add(s.key)) hits.add(new Hit(patch, page, group.title, s));
                    }
                }
            }
            if (!studioFirst && patch.studio != null) addStudioHits(hits, seen, patch);
        }
        return hits;
    }

    private static void addStudioHits(List<Hit> hits, java.util.Set<String> seen, PatchSettings patch) {
        for (SettingsGroup group : patch.studioGroups) {
            for (Setting s : group.settings) {
                if (seen.add(s.key)) hits.add(new Hit(patch, null, group.title, s, true));
            }
        }
    }

    /** A rounded field with a magnifier, as on the first page and the search page. */
    private TextView searchField(String hint) {
        TextView field = text(hint, 16, textSecondary, false);
        field.setGravity(Gravity.CENTER_VERTICAL);
        field.setSingleLine(true);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(dark ? 0xFF1C1C1E : 0xFFE3E3E8);
        shape.setCornerRadius(dp(12));
        field.setBackground(shape);
        field.setPadding(dp(12), 0, dp(12), 0);
        field.setCompoundDrawablePadding(dp(8));
        field.setCompoundDrawablesRelative(magnifier(), null, null, null);
        return field;
    }

    private android.graphics.drawable.Drawable magnifier() {
        int size = dp(18);
        int color = textSecondary;
        android.graphics.drawable.Drawable d = new android.graphics.drawable.Drawable() {
            private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);

            @Override
            public void draw(android.graphics.Canvas canvas) {
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeWidth(2 * density);
                paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);
                paint.setColor(color);
                float s = getBounds().width();
                canvas.drawCircle(s * 0.44f, s * 0.44f, s * 0.3f, paint);
                canvas.drawLine(s * 0.66f, s * 0.66f, s * 0.88f, s * 0.88f, paint);
            }

            @Override
            public void setAlpha(int alpha) {
            }

            @Override
            public void setColorFilter(android.graphics.ColorFilter filter) {
            }

            @Override
            public int getOpacity() {
                return android.graphics.PixelFormat.TRANSLUCENT;
            }
        };
        d.setBounds(0, 0, size, size);
        return d;
    }

    /** Search across every setting: by name, by what it does, or by words in its help. */
    private View buildSearchPage() {
        LinearLayout list = pageList();

        LinearLayout box = new LinearLayout(activity);
        box.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(dark ? 0xFF1C1C1E : 0xFFE3E3E8);
        shape.setCornerRadius(dp(12));
        box.setBackground(shape);
        box.setPadding(dp(12), 0, dp(6), 0);
        ImageView glass = new ImageView(activity);
        glass.setImageDrawable(magnifier());
        box.addView(glass, new LinearLayout.LayoutParams(dp(18), dp(18)));
        EditText field = new EditText(activity);
        field.setBackground(null);
        field.setSingleLine(true);
        field.setHint("Search settings");
        field.setHintTextColor(textTertiary);
        field.setTextColor(textPrimary);
        field.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        field.setPadding(dp(8), 0, dp(4), 0);
        field.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        field.setText(searchQuery);
        field.setSelection(field.getText().length());
        box.addView(field, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        TextView clear = text("\u2715", 13, textSecondary, true);
        clear.setGravity(Gravity.CENTER);
        clear.setContentDescription("Clear");
        clear.setOnClickListener(v -> field.setText(""));
        box.addView(clear, new LinearLayout.LayoutParams(dp(36), dp(36)));
        box.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)));

        LinearLayout results = new LinearLayout(activity);
        results.setOrientation(LinearLayout.VERTICAL);
        list.addView(results);
        renderResults(results, searchQuery);
        clear.setVisibility(searchQuery.isEmpty() ? View.INVISIBLE : View.VISIBLE);
        field.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
                searchQuery = s.toString();
                clear.setVisibility(searchQuery.isEmpty() ? View.INVISIBLE : View.VISIBLE);
                renderResults(results, searchQuery);
            }
        });
        field.setOnEditorActionListener((v, actionId, event) -> {
            hideKeyboard(field);
            return true;
        });

        View page = page("Patches", null, list, box);
        if (searchQuery.isEmpty()) {
            field.postDelayed(() -> {
                field.requestFocus();
                android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager)
                        activity.getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(field, 0);
            }, PUSH_MS);
        }
        return page;
    }

    private void hideKeyboard(View view) {
        android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager)
                activity.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
    }

    private void renderResults(LinearLayout results, String query) {
        results.removeAllViews();
        String q = query.trim().toLowerCase(java.util.Locale.ROOT);
        List<Hit> all = searchIndex();
        if (q.isEmpty()) {
            int patches = Settings.includedPatches().size();
            results.addView(sectionFooter("Search the " + all.size() + " settings of your " + patches
                    + (patches == 1 ? " patch" : " patches") + " by their name, what they do, or words in their help."));
            return;
        }
        // Name matches first, then what it does, then its help.
        List<Hit> found = new ArrayList<>();
        for (int pass = 0; pass < 3; pass++) {
            for (Hit hit : all) {
                if (found.contains(hit)) continue;
                String text = pass == 0 ? hit.setting.title : pass == 1 ? hit.setting.summary : hit.setting.help;
                if (text != null && text.toLowerCase(java.util.Locale.ROOT).contains(q)) found.add(hit);
            }
        }
        if (found.isEmpty()) {
            results.addView(sectionFooter("No setting matches \u201C" + query.trim() + "\u201D."));
            return;
        }
        Map<PatchSettings, List<Hit>> byPatch = new LinkedHashMap<>();
        for (Hit hit : found) {
            List<Hit> list = byPatch.get(hit.patch);
            if (list == null) byPatch.put(hit.patch, list = new ArrayList<>());
            list.add(hit);
        }
        for (Map.Entry<PatchSettings, List<Hit>> entry : byPatch.entrySet()) {
            results.addView(sectionHeader(entry.getKey().title));
            LinearLayout card = cardView();
            List<Hit> hits = entry.getValue();
            for (int i = 0; i < hits.size(); i++) {
                if (i > 0) card.addView(dividerView(true));
                card.addView(resultRow(hits.get(i), q));
            }
            results.addView(card);
        }
        results.addView(sectionFooter(found.size() + (found.size() == 1 ? " setting" : " settings") + " in "
                + byPatch.size() + (byPatch.size() == 1 ? " patch." : " patches.")));
    }

    private View resultRow(Hit hit, String q) {
        Setting s = hit.setting;
        LinearLayout row = rowContainer(dp(60));
        View icon = iconView(hit.patch.glyph, hit.patch.color, 30);
        row.addView(icon);

        LinearLayout labels = new LinearLayout(activity);
        labels.setOrientation(LinearLayout.VERTICAL);
        TextView title = text(s.title, 16, textPrimary, false);
        title.setText(highlight(s.title, q));
        labels.addView(title);
        String where;
        String lowerTitle = s.title.toLowerCase(java.util.Locale.ROOT);
        String summary = s.summary == null ? "" : s.summary;
        if (!lowerTitle.contains(q) && !summary.toLowerCase(java.util.Locale.ROOT).contains(q) && s.help != null) {
            where = "In its help: " + snippet(s.help, q);
        } else {
            where = hit.studio ? hit.patch.studioTitle + (hit.group != null ? " \u203A " + hit.group : "")
                    : hit.page != null ? hit.page.title + (hit.group != null ? " \u203A " + hit.group : "")
                    : (hit.group != null ? hit.group : hit.patch.title);
            if (s.shownWhen != null && !s.shownWhen.get()) where += ". Shows when " + s.shownWhen.title + " is on";
        }
        TextView sub = text(where, 13, textSecondary, false);
        sub.setText(highlight(where, q));
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        sub.setPadding(0, dp(2), dp(8), 0);
        labels.addView(sub);
        LinearLayout.LayoutParams labelsLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        labelsLp.leftMargin = dp(12);
        row.addView(labels, labelsLp);

        String value = valueText(s);
        if (value != null) row.addView(text(value, 15, textSecondary, false));
        row.setBackground(ripple());
        squeezeOnPress(row, icon);
        row.setOnClickListener(v -> {
            if (animating) return;
            hideKeyboard(v);
            if (hit.studio) {
                // The patch's page, then its editor over it, opened on the setting.
                push(() -> buildPatchPage(hit.patch), true);
                v.postDelayed(() -> {
                    try {
                        hit.patch.studio.open(activity, s, this::replaceTop);
                    } catch (Throwable t) {
                        android.util.Log.e("southstar21", "Editor failed", t);
                    }
                }, PUSH_MS);
            } else if (hit.page == null) {
                pendingReveal = s.key;
                push(() -> buildPatchPage(hit.patch), true);
            } else {
                push(() -> buildPatchPage(hit.patch), false);
                pendingReveal = s.key;
                push(() -> buildCustomizePage(hit.patch, hit.page), true);
            }
        });
        return row;
    }

    /** {@code text} with each place {@code q} appears in it tinted. */
    private CharSequence highlight(String text, String q) {
        android.text.SpannableString span = new android.text.SpannableString(text);
        String lower = text.toLowerCase(java.util.Locale.ROOT);
        for (int at = lower.indexOf(q); at >= 0 && !q.isEmpty(); at = lower.indexOf(q, at + q.length())) {
            span.setSpan(new android.text.style.BackgroundColorSpan((ACCENT & 0x00FFFFFF) | 0x4D000000), at,
                    at + q.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            span.setSpan(new android.text.style.ForegroundColorSpan(textPrimary), at, at + q.length(),
                    android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return span;
    }

    /** A few words of {@code text} around where {@code q} appears. */
    private static String snippet(String text, String q) {
        int at = text.toLowerCase(java.util.Locale.ROOT).indexOf(q);
        if (at < 0) return text;
        int start = Math.max(0, text.lastIndexOf(' ', Math.max(0, at - 24)) + 1);
        int end = Math.min(text.length(), at + q.length() + 40);
        int space = text.indexOf(' ', end);
        if (space > 0 && space < end + 12) end = space;
        return (start > 0 ? "\u2026" : "") + text.substring(start, end) + (end < text.length() ? "\u2026" : "");
    }

    /** A setting's current value in words, for search results. */
    private String valueText(Setting s) {
        if (s instanceof BooleanSetting) return ((BooleanSetting) s).get() ? "On" : "Off";
        if (s instanceof IntSetting) return format((IntSetting) s, ((IntSetting) s).get());
        if (s instanceof ChoiceSetting) return choiceLabel((ChoiceSetting) s, ((ChoiceSetting) s).get());
        if (s instanceof TimeSetting) return TimeSetting.format(((TimeSetting) s).get());
        return null;
    }

    /** Scrolls {@code page} to the setting's row and makes it glow twice, so it's easy to find. */
    private void revealSetting(View page, String key) {
        View row = page.findViewWithTag("setting:" + key);
        if (row == null || !(page instanceof ViewGroup) || !row.isShown()) return;
        ScrollView scroll = findScroll((ViewGroup) page);
        if (scroll == null) return;
        int top = row.getTop();
        for (View p = (View) row.getParent(); p != null && p != scroll; p = (View) p.getParent()) top += p.getTop();
        scroll.smoothScrollTo(0, Math.max(0, top - dp(120)));
        ColorDrawable glow = new ColorDrawable((ACCENT & 0x00FFFFFF) | 0x55000000);
        glow.setAlpha(0);
        row.setForeground(glow);
        android.animation.ValueAnimator animator = android.animation.ValueAnimator.ofFloat(0f, 1f);
        animator.setStartDelay(250);
        animator.setDuration(1500);
        animator.addUpdateListener(a -> {
            float f = (float) a.getAnimatedValue();
            glow.setAlpha(Math.round(255 * Math.abs((float) Math.sin(f * Math.PI * 2))));
        });
        animator.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                row.setForeground(null);
            }
        });
        animator.start();
    }

    // endregion

    // region Rows

    private interface BooleanListener {
        void onChanged(boolean value);
    }

    /** A patch in the list: icon, name, short description, status and a chevron. */
    private View navigationRow(Icons.Glyph glyph, int color, String title, String summary, String status,
                               Runnable onClick) {
        LinearLayout row = rowContainer(dp(60));
        View icon = iconView(glyph, color, 32);
        icon.setTag("row_icon:" + title);
        row.addView(icon);

        LinearLayout labels = labels(title, summary, true);
        LinearLayout.LayoutParams labelsLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        labelsLp.leftMargin = dp(12);
        row.addView(labels, labelsLp);

        boolean beta = "Beta".equals(status);
        boolean pill = "On".equals(status) || "Off".equals(status) || beta;
        TextView value = text(status, pill ? 13 : 16, textSecondary, pill);
        if (pill) {
            boolean on = "On".equals(status);
            int fg = beta ? (dark ? 0xFFFF9F0A : 0xFFC93400) : on ? (dark ? 0xFF30D158 : 0xFF248A3D) : textSecondary;
            value.setTextColor(fg);
            GradientDrawable shape = new GradientDrawable();
            shape.setCornerRadius(dp(10));
            shape.setColor(on || beta ? (fg & 0x00FFFFFF) | 0x29000000 : (dark ? 0xFF2C2C2E : 0xFFE5E5EA));
            value.setBackground(shape);
            value.setPadding(dp(9), dp(3), dp(9), dp(3));
            LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            pillLp.leftMargin = dp(8);
            pillLp.rightMargin = dp(4);
            row.addView(value, pillLp);
        } else {
            value.setPadding(dp(8), 0, dp(2), 0);
            row.addView(value);
        }
        ImageView chevron = new ImageView(activity);
        chevron.setImageDrawable(Icons.chevron(textTertiary, density, false));
        row.addView(chevron, new LinearLayout.LayoutParams(dp(18), dp(18)));

        row.setBackground(ripple());
        squeezeOnPress(row, icon);
        row.setOnClickListener(v -> {
            if (animating) return;
            sharedIcon = icon;
            onClick.run();
            sharedIcon = null;
        });
        return row;
    }

    private View actionRow(Icons.Glyph glyph, int color, String title, int titleColor, Runnable onClick) {
        LinearLayout row = rowContainer(dp(52));
        View icon = iconView(glyph, color, 30);
        row.addView(icon);
        squeezeOnPress(row, icon);
        TextView label = text(title, 16, titleColor, false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = dp(12);
        row.addView(label, lp);
        row.setBackground(ripple());
        row.setOnClickListener(v -> onClick.run());
        return row;
    }

    private View timeRow(TimeSetting setting) {
        LinearLayout row = rowContainer(dp(52));
        row.addView(labels(setting.title, setting.summary, false),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView value = text(TimeSetting.format(setting.get()), 14, ACCENT, true);
        value.setPadding(dp(10), dp(4), dp(10), dp(4));
        GradientDrawable chip = new GradientDrawable();
        chip.setColor((ACCENT & 0x00FFFFFF) | (dark ? 0x33000000 : 0x1F000000));
        chip.setCornerRadius(dp(12));
        value.setBackground(chip);
        row.addView(value);
        row.setBackground(ripple());
        row.setOnClickListener(v -> {
            int minutes = setting.get();
            new TimePickerDialog(activity, dark
                    ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                    : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert,
                    (picker, hour, minute) -> {
                        setting.set(hour * 60 + minute);
                        replaceTop();
                    }, minutes / 60, minutes % 60, DateFormat.is24HourFormat(activity)).show();
        });
        return row;
    }

    private View textRow(StringSetting setting) {
        LinearLayout row = rowContainer(dp(52));
        String current = setting.get();
        LinearLayout labels = labels(setting.title,
                TextUtils.isEmpty(current) ? setting.summary : "\u201C" + current + "\u201D", false);
        row.addView(labels, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageView chevron = new ImageView(activity);
        chevron.setImageDrawable(Icons.chevron(textTertiary, density, false));
        row.addView(chevron, new LinearLayout.LayoutParams(dp(12), dp(20)));
        row.setBackground(ripple());
        row.setOnClickListener(v -> {
            EditText input = new EditText(activity);
            input.setText(current);
            input.setHint(setting.hint);
            input.setSingleLine(false);
            input.setMaxLines(3);
            input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(setting.maxLength)});
            input.setSelection(input.getText().length());
            FrameLayout box = new FrameLayout(activity);
            box.setPadding(dp(20), dp(8), dp(20), 0);
            box.addView(input);
            new AlertDialog.Builder(activity, dark
                    ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                    : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
                    .setTitle(setting.title)
                    .setView(box)
                    .setNegativeButton("Cancel", null)
                    .setNeutralButton("Clear", (d, w) -> {
                        setting.set("");
                        replaceTop();
                    })
                    .setPositiveButton("Save", (d, w) -> {
                        setting.set(input.getText().toString().trim());
                        replaceTop();
                    })
                    .show();
        });
        return row;
    }

    private View buttonRow(ActionSetting setting) {
        LinearLayout row = rowContainer(dp(52));
        LinearLayout labels = labels(setting.title, setting.summary, false);
        ((TextView) labels.getChildAt(0)).setTextColor(ACCENT);
        row.addView(labels, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.setBackground(ripple());
        row.setOnClickListener(v -> {
            String message = setting.action.run();
            if (message != null) Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
        });
        return row;
    }

    private View switchRow(BooleanSetting setting, String title, String summary, BooleanListener listener) {
        LinearLayout row = rowContainer(dp(52));
        row.addView(labels(title, summary, false, setting), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        SpringSwitch toggle = new SpringSwitch(activity, dark, GREEN);
        toggle.setChecked(setting.get(), false);
        toggle.setContentDescription(title);
        toggle.setListener(checked -> {
            setting.set(checked);
            trackChange(setting, !checked, checked);
            refreshDots(setting);
            if (listener != null) listener.onChanged(checked);
        });
        LinearLayout.LayoutParams toggleLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        toggleLp.leftMargin = dp(8);
        row.addView(toggle, toggleLp);
        row.setBackground(ripple());
        row.setOnClickListener(v -> toggle.toggle());
        // Pressing anywhere on the row stretches the thumb, as if the switch itself were held.
        row.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == android.view.MotionEvent.ACTION_DOWN) toggle.hold(true);
            else if (action == android.view.MotionEvent.ACTION_UP || action == android.view.MotionEvent.ACTION_CANCEL) {
                toggle.hold(false);
            }
            return false;
        });
        if (!"Enabled".equals(title) || summary != null) attachLongPress(row, setting);
        return row;
    }

    private View sliderRow(IntSetting setting) {
        return sliderRow(setting, false);
    }

    /** @param live save while dragging, so a live preview follows the finger */
    private View sliderRow(IntSetting setting, boolean live) {
        LinearLayout row = rowContainer(dp(52));
        row.setOrientation(LinearLayout.VERTICAL);
        row.setGravity(Gravity.NO_GRAVITY);
        row.setPadding(dp(16), dp(12), dp(16), dp(8));

        LinearLayout top = new LinearLayout(activity);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(labels(setting.title, setting.summary, false, setting),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView value = text(format(setting, setting.get()), 14, ACCENT, true);
        value.setPadding(dp(10), dp(4), dp(10), dp(4));
        GradientDrawable chip = new GradientDrawable();
        chip.setColor((ACCENT & 0x00FFFFFF) | (dark ? 0x33000000 : 0x1F000000));
        chip.setCornerRadius(dp(12));
        value.setBackground(chip);
        LinearLayout.LayoutParams valueLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        valueLp.leftMargin = dp(8);
        top.addView(value, valueLp);
        row.addView(top);

        LinearLayout track = new LinearLayout(activity);
        track.setGravity(Gravity.CENTER_VERTICAL);
        track.addView(text(format(setting, setting.min), 12, textTertiary, false));
        SeekBar slider = new SeekBar(activity);
        slider.setMax(setting.max - setting.min);
        slider.setProgress(setting.get() - setting.min);
        slider.setProgressTintList(ColorStateList.valueOf(ACCENT));
        slider.setProgressBackgroundTintList(ColorStateList.valueOf(dark ? 0xFF48484A : 0xFFD1D1D6));
        slider.setThumbTintList(ColorStateList.valueOf(ACCENT));
        int defaultProgress = setting.getDefault() - setting.min;
        // Within this many steps of the default, the thumb snaps onto it.
        int snap = Math.max(1, Math.round((setting.max - setting.min) * 0.025f));

        // A small mark under the track where the default is.
        FrameLayout trackBox = new FrameLayout(activity);
        View tick = new View(activity);
        GradientDrawable tickShape = new GradientDrawable();
        tickShape.setColor(textTertiary);
        tickShape.setCornerRadius(dp(1));
        tick.setBackground(tickShape);
        trackBox.addView(tick, new FrameLayout.LayoutParams(dp(2), dp(12), Gravity.CENTER_VERTICAL));
        trackBox.addView(slider, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_VERTICAL));
        trackBox.addOnLayoutChangeListener((v, l, tp, r, b, ol, ot, or, ob) -> {
            int inner = slider.getWidth() - slider.getPaddingLeft() - slider.getPaddingRight();
            float f = slider.getMax() == 0 ? 0f : defaultProgress / (float) slider.getMax();
            tick.setTranslationX(slider.getPaddingLeft() + inner * f - dp(1));
        });
        tick.setContentDescription("Default " + format(setting, setting.getDefault()));

        // Double tap the value to put the default back.
        android.view.GestureDetector doubleTap = new android.view.GestureDetector(activity,
                new android.view.GestureDetector.SimpleOnGestureListener() {
                    @Override
                    public boolean onDown(android.view.MotionEvent e) {
                        return true;
                    }

                    @Override
                    public boolean onDoubleTap(android.view.MotionEvent e) {
                        int before = setting.get();
                        slider.setProgress(defaultProgress);
                        setting.set(setting.getDefault());
                        trackChange(setting, before, setting.getDefault());
                        refreshDots(setting);
                        value.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                        return true;
                    }
                });
        value.setOnTouchListener((v, e) -> doubleTap.onTouchEvent(e));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            int shown = slider.getProgress();

            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser && progress != defaultProgress && Math.abs(progress - defaultProgress) <= snap) {
                    boolean wasDefault = shown == defaultProgress;
                    seekBar.setProgress(defaultProgress);
                    if (!wasDefault) seekBar.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                    if (live) setting.set(setting.getDefault());
                    return;
                }
                if (fromUser && progress != shown && (progress == defaultProgress || progress == 0
                        || progress == seekBar.getMax())) {
                    seekBar.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                }
                if (progress != shown) bump(value);
                shown = progress;
                value.setText(format(setting, setting.min + progress));
                if (live && fromUser) setting.set(setting.min + progress);
            }

            int before;

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                before = setting.get();
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                int after = setting.min + seekBar.getProgress();
                setting.set(after);
                trackChange(setting, before, after);
                refreshDots(setting);
            }
        });
        track.addView(trackBox, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        track.addView(text(format(setting, setting.max), 12, textTertiary, false));
        LinearLayout.LayoutParams trackLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        trackLp.topMargin = dp(6);
        row.addView(track, trackLp);
        attachLongPress(row, setting);
        return row;
    }

    /**
     * A choice: the title, then a row of color swatches (or text chips when the setting has no
     * colors) with the chosen one ringed.
     */
    private View choiceRow(ChoiceSetting setting) {
        LinearLayout row = rowContainer(dp(52));
        row.setOrientation(LinearLayout.VERTICAL);
        row.setGravity(Gravity.NO_GRAVITY);
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        TextView chosen = text(choiceLabel(setting, setting.get()), 14, ACCENT, true);
        LinearLayout top = new LinearLayout(activity);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(labels(setting.title, setting.summary, false, setting),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(chosen);
        row.addView(top);

        LinearLayout options = new LinearLayout(activity);
        options.setGravity(Gravity.CENTER_VERTICAL);
        List<View> chips = new ArrayList<>();
        for (int i = 0; i < setting.labels.length; i++) {
            final int index = i;
            View chip;
            if (setting.colors != null) {
                chip = new View(activity);
                GradientDrawable dot = new GradientDrawable();
                dot.setShape(GradientDrawable.OVAL);
                if (setting.isCustom(i)) {
                    // A rainbow ring around the picked color.
                    dot.setGradientType(GradientDrawable.SWEEP_GRADIENT);
                    dot.setColors(new int[]{0xFFFF3B30, 0xFFFFCC00, 0xFF34C759, 0xFF32ADE6, 0xFF5856D6,
                            0xFFFF2D55, 0xFFFF3B30});
                    GradientDrawable inner = new GradientDrawable();
                    inner.setShape(GradientDrawable.OVAL);
                    inner.setColor(setting.getCustomColor());
                    inner.setStroke(dp(2), card);
                    chip.setForeground(new android.graphics.drawable.InsetDrawable(inner, dp(6)));
                } else {
                    dot.setColor(setting.colors[i] != 0 ? setting.colors[i] : (dark ? 0xFF3A3A3C : 0xFFE5E5EA));
                }
                chip.setBackground(dot);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(30), dp(30));
                lp.rightMargin = dp(10);
                chip.setLayoutParams(lp);
            } else {
                TextView label = text(setting.labels[i], 14, textPrimary, false);
                label.setPadding(dp(12), dp(6), dp(12), dp(6));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.rightMargin = dp(8);
                label.setLayoutParams(lp);
                chip = label;
            }
            chip.setContentDescription(setting.labels[i]);
            chip.setOnClickListener(v -> {
                if (setting.isCustom(index)) {
                    showColorPicker(setting, index, () -> {
                        refreshCustomSwatch(setting, v);
                        chosen.setText(choiceLabel(setting, setting.get()));
                        markChoice(setting, chips, setting.get());
                        refreshDots(setting);
                    });
                    return;
                }
                int before = setting.get();
                setting.set(index);
                trackChange(setting, before, index);
                refreshDots(setting);
                chosen.setText(choiceLabel(setting, index));
                markChoice(setting, chips, index);
            });
            chips.add(chip);
            options.addView(chip);
        }
        markChoice(setting, chips, setting.get());
        android.widget.HorizontalScrollView scroller = new android.widget.HorizontalScrollView(activity);
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.addView(options);
        LinearLayout.LayoutParams scrollerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scrollerLp.topMargin = dp(10);
        row.addView(scroller, scrollerLp);
        attachLongPress(row, setting);
        return row;
    }

    /** Rings the chosen swatch, or fills the chosen chip. */
    private void markChoice(ChoiceSetting setting, List<View> chips, int chosen) {
        for (int i = 0; i < chips.size(); i++) {
            View chip = chips.get(i);
            boolean on = i == chosen;
            if (setting.colors != null) {
                GradientDrawable dot = (GradientDrawable) chip.getBackground();
                // A hairline keeps a white swatch visible on a white card.
                boolean faint = !dark && !setting.isCustom(i) && isLight(setting.colors[i]);
                if (on) dot.setStroke(dp(3), ACCENT);
                else if (faint) dot.setStroke(Math.max(1, dp(1)), 0xFFC7C7CC);
                else dot.setStroke(0, Color.TRANSPARENT);
                chip.setScaleX(on ? 1.08f : 1f);
                chip.setScaleY(on ? 1.08f : 1f);
            } else {
                GradientDrawable pill = new GradientDrawable();
                pill.setCornerRadius(dp(16));
                pill.setColor(on ? ACCENT : (dark ? 0xFF2C2C2E : 0xFFE5E5EA));
                chip.setBackground(pill);
                ((TextView) chip).setTextColor(on ? Color.WHITE : textPrimary);
            }
        }
    }

    /** The option's name, with the picked color's hex for the custom one. */
    private static String choiceLabel(ChoiceSetting setting, int index) {
        if (!setting.isCustom(index)) return setting.labels[index];
        return hex(setting.getCustomColor());
    }

    private static String hex(int color) {
        return String.format("#%06X", color & 0xFFFFFF);
    }

    private static boolean isLight(int color) {
        return color != 0 && Color.red(color) + Color.green(color) + Color.blue(color) > 690;
    }

    private void refreshCustomSwatch(ChoiceSetting setting, View chip) {
        android.graphics.drawable.Drawable fg = chip.getForeground();
        if (fg instanceof android.graphics.drawable.InsetDrawable) {
            android.graphics.drawable.Drawable inner = ((android.graphics.drawable.InsetDrawable) fg).getDrawable();
            if (inner instanceof GradientDrawable) ((GradientDrawable) inner).setColor(setting.getCustomColor());
        }
    }

    /**
     * Slides up a color wheel for {@code setting}'s custom option. The color applies live, so
     * the preview above shows it; Cancel (or a tap outside) puts back what was there before.
     *
     * @param onDone runs after the sheet closes either way, to refresh the row
     */
    private void showColorPicker(ChoiceSetting setting, int customIndex, Runnable onDone) {
        final int previousIndex = setting.get();
        final int previousColor = setting.getCustomColor();
        final boolean[] kept = {false};

        Dialog sheet = new Dialog(activity, dark
                ? android.R.style.Theme_DeviceDefault_Dialog_NoActionBar
                : android.R.style.Theme_DeviceDefault_Light_Dialog_NoActionBar);
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(10), dp(20), dp(20));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(card);
        float r = dp(24);
        shape.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        content.setBackground(shape);

        View handle = new View(activity);
        GradientDrawable handleShape = new GradientDrawable();
        handleShape.setColor(textTertiary);
        handleShape.setCornerRadius(dp(3));
        handle.setBackground(handleShape);
        LinearLayout.LayoutParams handleLp = new LinearLayout.LayoutParams(dp(36), dp(5));
        handleLp.gravity = Gravity.CENTER_HORIZONTAL;
        handleLp.bottomMargin = dp(14);
        content.addView(handle, handleLp);

        // Title, then the color as a swatch and an editable hex code.
        LinearLayout top = new LinearLayout(activity);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(text("Custom " + setting.title.toLowerCase(java.util.Locale.ROOT), 22, textPrimary, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        View swatch = new View(activity);
        GradientDrawable swatchShape = new GradientDrawable();
        swatchShape.setShape(GradientDrawable.OVAL);
        swatchShape.setStroke(Math.max(1, dp(1)), divider);
        swatch.setBackground(swatchShape);
        top.addView(swatch, new LinearLayout.LayoutParams(dp(28), dp(28)));
        EditText hexInput = new EditText(activity);
        hexInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        hexInput.setTextColor(textPrimary);
        hexInput.setTypeface(Typeface.MONOSPACE);
        hexInput.setSingleLine(true);
        hexInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(7)});
        hexInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        hexInput.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        hexInput.setBackgroundTintList(ColorStateList.valueOf(ACCENT));
        LinearLayout.LayoutParams hexLp = new LinearLayout.LayoutParams(dp(110), ViewGroup.LayoutParams.WRAP_CONTENT);
        hexLp.leftMargin = dp(10);
        top.addView(hexInput, hexLp);
        content.addView(top);

        ColorWheelView wheel = new ColorWheelView(activity);
        LinearLayout.LayoutParams wheelLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        wheelLp.topMargin = dp(12);
        content.addView(wheel, wheelLp);

        ColorWheelView.BrightnessBar brightness = new ColorWheelView.BrightnessBar(activity);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40));
        barLp.topMargin = dp(8);
        content.addView(brightness, barLp);
        wheel.attach(brightness);

        // Set while one of the wheel and the hex field updates the other, so it doesn't echo back.
        final boolean[] syncing = {false};
        wheel.setListener((color, fromUser) -> {
            swatchShape.setColor(color);
            if (!syncing[0]) {
                syncing[0] = true;
                hexInput.setText(hex(color));
                if (hexInput.hasFocus()) hexInput.setSelection(hexInput.getText().length());
                syncing[0] = false;
            }
            if (fromUser) {
                // Live, so the preview above follows the wheel.
                setting.setCustomColor(color);
                if (setting.get() != customIndex) setting.set(customIndex);
            }
        });
        hexInput.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
                if (syncing[0]) return;
                String value = s.toString().trim();
                if (value.startsWith("#")) value = value.substring(1);
                if (value.length() != 6) return;
                int color;
                try {
                    color = 0xFF000000 | Integer.parseInt(value, 16);
                } catch (NumberFormatException e) {
                    return;
                }
                syncing[0] = true;
                wheel.setColor(color);
                syncing[0] = false;
                setting.setCustomColor(color);
                if (setting.get() != customIndex) setting.set(customIndex);
            }
        });
        wheel.setColor(previousColor);
        if (previousIndex != customIndex) setting.set(customIndex); // show it in the preview right away

        LinearLayout buttons = new LinearLayout(activity);
        LinearLayout.LayoutParams buttonsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        buttonsLp.topMargin = dp(14);
        TextView cancel = text("Cancel", 16, textPrimary, true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setMinHeight(dp(48));
        GradientDrawable cancelPill = new GradientDrawable();
        cancelPill.setColor(dark ? 0xFF2C2C2E : 0xFFE5E5EA);
        cancelPill.setCornerRadius(dp(24));
        cancel.setBackground(new RippleDrawable(ColorStateList.valueOf(pressed), cancelPill, null));
        cancel.setOnClickListener(v -> sheet.cancel());
        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cancelLp.rightMargin = dp(10);
        buttons.addView(cancel, cancelLp);
        TextView done = text("Done", 16, Color.WHITE, true);
        done.setGravity(Gravity.CENTER);
        done.setMinHeight(dp(48));
        GradientDrawable donePill = new GradientDrawable();
        donePill.setColor(ACCENT);
        donePill.setCornerRadius(dp(24));
        done.setBackground(new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), donePill, null));
        done.setOnClickListener(v -> {
            kept[0] = true;
            setting.setCustomColor(wheel.getColor());
            setting.set(customIndex);
            if (setting.requiresRestart) markRestartNeeded();
            sheet.dismiss();
        });
        buttons.addView(done, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        content.addView(buttons, buttonsLp);

        sheet.setOnDismissListener(d -> {
            if (!kept[0]) {
                setting.setCustomColor(previousColor);
                setting.set(previousIndex);
            }
            onDone.run();
        });
        sheet.setContentView(content);
        Window window = sheet.getWindow();
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            window.setGravity(Gravity.BOTTOM);
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setWindowAnimations(android.R.style.Animation_InputMethod);
            // Light, so the live preview at the top of the page stays easy to see.
            window.setDimAmount(0.15f);
            window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        sheet.setCanceledOnTouchOutside(true);
        sheet.show();
    }

    // endregion

    // region Help

    /**
     * Slides up a sheet explaining {@code setting}: its name, a short looping demo of what it
     * changes (when the patch has demos) and the explanation.
     */
    private void showHelp(PatchSettings patch, Setting setting) {
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(10), dp(20), dp(20));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(card);
        float r = dp(24);
        shape.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        content.setBackground(shape);

        View handle = new View(activity);
        GradientDrawable handleShape = new GradientDrawable();
        handleShape.setColor(textTertiary);
        handleShape.setCornerRadius(dp(3));
        handle.setBackground(handleShape);
        LinearLayout.LayoutParams handleLp = new LinearLayout.LayoutParams(dp(36), dp(5));
        handleLp.gravity = Gravity.CENTER_HORIZONTAL;
        handleLp.bottomMargin = dp(14);
        content.addView(handle, handleLp);

        content.addView(text(setting.title, 22, textPrimary, true));

        View demo = null;
        if (patch != null && patch.demo != null) {
            try {
                demo = patch.demo.create(activity, setting);
            } catch (Throwable t) {
                android.util.Log.e("southstar21", "Demo failed", t);
            }
        }
        if (demo != null) {
            LinearLayout.LayoutParams demoLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(210));
            demoLp.topMargin = dp(14);
            content.addView(demo, demoLp);
            TextView hint = text("Plays on its own. Touch it to try it yourself.", 13, textSecondary, false);
            hint.setGravity(Gravity.CENTER);
            hint.setPadding(0, dp(8), 0, 0);
            content.addView(hint);
        }

        TextView body = text(setting.help, 16, textPrimary, false);
        body.setLineSpacing(0, 1.2f);
        body.setPadding(0, dp(14), 0, dp(18));
        content.addView(body);

        TextView done = text("Got it", 16, Color.WHITE, true);
        done.setGravity(Gravity.CENTER);
        done.setMinHeight(dp(48));
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(ACCENT);
        pill.setCornerRadius(dp(24));
        done.setBackground(new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), pill, null));
        content.addView(done, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        Runnable close = presentSheet(content, 0.45f);
        done.setOnClickListener(v -> close.run());
    }

    /** Shows {@code content} as the menu's bottom sheet; returns what closes it with its slide down. */
    private Runnable presentSheet(View content, float dimAmount) {
        return BottomSheet.present(activity, content, dimAmount, dark, false, null);
    }

    // endregion

    // region Restart

    private View buildRestartBanner() {
        LinearLayout bar = new LinearLayout(activity);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(16), dp(12), dp(12), dp(12));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(dark ? 0xFF2C2C2E : Color.WHITE);
        shape.setCornerRadius(dp(18));
        bar.setBackground(shape);
        bar.setElevation(dp(8));
        bar.setClickable(true);

        LinearLayout labels = new LinearLayout(activity);
        labels.setOrientation(LinearLayout.VERTICAL);
        restartTitle = text("Restart required", 15, textPrimary, true);
        restartTitle.setPivotX(0f);
        labels.addView(restartTitle);
        restartSummary = text("Some changes apply after Instagram restarts.", 13, textSecondary, false);
        restartSummary.setSingleLine(true);
        restartSummary.setEllipsize(TextUtils.TruncateAt.END);
        labels.addView(restartSummary);
        bar.addView(labels, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView restart = text("Restart", 15, Color.WHITE, true);
        restart.setGravity(Gravity.CENTER);
        restart.setPadding(dp(18), dp(9), dp(18), dp(9));
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(ACCENT);
        pill.setCornerRadius(dp(20));
        restart.setBackground(new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), pill, null));
        restart.setOnClickListener(v -> {
            // Answers the tap at once: the button says what's happening before the app closes.
            restart.setText("Restarting");
            restart.setEnabled(false);
            restart.postDelayed(() -> RestartSplash.restart(activity), 120);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = dp(12);
        bar.addView(restart, lp);
        return bar;
    }

    /** For changes that can't be undone by switching back, like a reset: the banner stays. */
    private void markRestartNeeded() {
        restartForced = true;
        updateRestartBanner();
    }

    /**
     * Notes a change of {@code setting} from {@code before} to {@code after}. A setting that needs a
     * restart counts in the banner until it's back where it was when first changed here.
     */
    private void trackChange(Setting setting, Object before, Object after) {
        if (!setting.requiresRestart) return;
        if (!restartOriginal.containsKey(setting.key)) restartOriginal.put(setting.key, before);
        if (Objects.equals(restartOriginal.get(setting.key), after)) {
            restartChanged.remove(setting.key);
        } else {
            String name = restartNames.get(setting.key);
            restartChanged.put(setting.key, name != null ? name : setting.title);
        }
        updateRestartBanner();
    }

    private boolean bannerShown;

    private void updateRestartBanner() {
        int count = restartChanged.size();
        boolean show = restartForced || count > 0;
        if (count > 0) {
            restartTitle.setText(count == 1 ? "1 change waits for a restart" : count + " changes wait for a restart");
            restartSummary.setText(TextUtils.join(", ", restartChanged.values()));
        } else {
            restartTitle.setText("Restart required");
            restartSummary.setText("Some changes apply after Instagram restarts.");
        }
        restartBanner.animate().cancel();
        if (show && !bannerShown) {
            restartBanner.setVisibility(View.VISIBLE);
            restartBanner.setAlpha(0f);
            restartBanner.setTranslationY(dp(60));
            restartBanner.animate().alpha(1f).translationY(0f).setDuration(460)
                    .setInterpolator(Motion.SPRING).start();
        } else if (show) {
            restartBanner.setAlpha(1f);
            restartBanner.setTranslationY(0f);
            restartTitle.animate().cancel();
            restartTitle.setScaleX(1.08f);
            restartTitle.setScaleY(1.08f);
            restartTitle.animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(Motion.SPRING).start();
        } else if (bannerShown) {
            restartBanner.animate().alpha(0f).translationY(dp(80)).setDuration(240).setInterpolator(Motion.EASE)
                    .withEndAction(() -> restartBanner.setVisibility(View.GONE)).start();
        }
        bannerShown = show;
        positionUndoBar();
    }

    // endregion

    // region Undo

    private View buildUndoBar() {
        LinearLayout bar = new LinearLayout(activity);
        bar.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(dark ? 0xFF2C2C2E : 0xFF1C1C1E);
        shape.setCornerRadius(dp(16));
        bar.setBackground(shape);
        bar.setClipToOutline(true);
        bar.setElevation(dp(10));
        bar.setClickable(true);

        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(6), dp(6), dp(6));
        undoText = text("", 15, 0xFFF5F5F5, false);
        row.addView(undoText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView undo = text("Undo", 15, ACCENT, true);
        undo.setPadding(dp(14), dp(12), dp(14), dp(12));
        undo.setOnClickListener(v -> {
            Runnable action = undoAction;
            hideUndo();
            if (action != null) action.run();
        });
        row.addView(undo);
        bar.addView(row);

        undoDrain = new View(activity);
        undoDrain.setBackgroundColor(ACCENT);
        undoDrain.setPivotX(0f);
        bar.addView(undoDrain, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3)));
        return bar;
    }

    /** Shows {@code message} with an Undo button for four seconds, a line draining under it. */
    private void showUndo(String message, Runnable undo) {
        undoAction = undo;
        undoText.setText(message);
        root.removeCallbacks(hideUndoLater);
        positionUndoBar();
        undoBar.animate().cancel();
        undoBar.setVisibility(View.VISIBLE);
        undoBar.setAlpha(1f);
        undoBar.setTranslationY(dp(90));
        undoBar.animate().translationY(0f).setDuration(420).setInterpolator(Motion.SPRING).start();
        undoDrain.animate().cancel();
        undoDrain.setScaleX(1f);
        undoDrain.animate().scaleX(0f).setDuration(4000).setInterpolator(new android.view.animation.LinearInterpolator())
                .start();
        root.postDelayed(hideUndoLater, 4000);
    }

    private void hideUndo() {
        root.removeCallbacks(hideUndoLater);
        undoAction = null;
        if (undoBar.getVisibility() != View.VISIBLE) return;
        undoBar.animate().cancel();
        undoBar.animate().translationY(dp(90)).alpha(0f).setDuration(220).setInterpolator(Motion.EASE)
                .withEndAction(() -> undoBar.setVisibility(View.GONE)).start();
    }

    /** Keeps the Undo bar above the restart banner when both show. */
    private void positionUndoBar() {
        if (undoBar == null) return;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) undoBar.getLayoutParams();
        int banner = restartBanner.getHeight() > 0 ? restartBanner.getHeight() : dp(64);
        int bottom = bannerShown ? dp(12) + banner + dp(8) : dp(12);
        if (lp.bottomMargin == bottom) return;
        lp.bottomMargin = bottom;
        undoBar.setLayoutParams(lp);
    }

    /**
     * Resets {@code settings} right away, without asking first, and offers to undo it: their
     * stored values are kept until the Undo bar goes.
     */
    private void resetWithUndo(List<Setting> settings, String message, Runnable reset, boolean patchSwitch) {
        boolean anyChanged = false, restart = false;
        for (Setting s : settings) {
            if (s.isChanged()) {
                anyChanged = true;
                if (s.requiresRestart) restart = true;
            }
        }
        if (!anyChanged && !patchSwitch) {
            Toast.makeText(activity, "Everything here is already at its default.", Toast.LENGTH_SHORT).show();
            return;
        }
        Motion.Snapshot snapshot = new Motion.Snapshot(settings);
        reset.run();
        if (restart) markRestartNeeded();
        replaceTop();
        showUndo(message, () -> {
            snapshot.restore();
            replaceTop();
        });
    }

    /**
     * Relaunches Instagram: starts its launcher activity in a fresh task while Instagram is still
     * in front, then ends the process, and Android brings that task back up in a new one. An
     * alarm firing the launch after the process is gone counts as a background start, which
     * newer Android versions block.
     */
    public static void restartApp(Context context) {
        Intent launch = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
        if (launch == null) return;
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        context.startActivity(launch);
        Runtime.getRuntime().exit(0);
    }

    // endregion

    // region Building blocks

    private void confirm(String title, String message, String action, Runnable onConfirm) {
        new AlertDialog.Builder(activity, dark
                ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
                .setTitle(title)
                .setMessage(message)
                .setNegativeButton("Cancel", null)
                .setPositiveButton(action, (d, w) -> onConfirm.run())
                .show();
    }

    private LinearLayout cardView() {
        LinearLayout cardView = new LinearLayout(activity);
        cardView.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(card);
        shape.setCornerRadius(dp(14));
        cardView.setBackground(shape);
        cardView.setClipToOutline(true);
        return cardView;
    }

    private View sectionHeader(String title) {
        if (TextUtils.isEmpty(title)) {
            View space = new View(activity);
            space.setLayoutParams(new LinearLayout.LayoutParams(1, dp(20)));
            return space;
        }
        TextView header = text(title.toUpperCase(), 13, textSecondary, false);
        header.setLetterSpacing(0.03f);
        header.setPadding(dp(16), dp(24), dp(16), dp(7));
        return header;
    }

    private View sectionFooter(String value) {
        TextView footer = text(value, 13, textSecondary, false);
        footer.setPadding(dp(16), dp(7), dp(16), 0);
        return footer;
    }

    private LinearLayout rowContainer(int minHeight) {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(minHeight);
        row.setPadding(dp(16), dp(10), dp(14), dp(10));
        return row;
    }

    private View iconView(Icons.Glyph glyph, int color, int sizeDp) {
        ImageView icon = new ImageView(activity);
        icon.setImageDrawable(Icons.tile(glyph, color, density));
        icon.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return icon;
    }

    private LinearLayout labels(String title, String summary, boolean singleLineSummary) {
        return labels(title, summary, singleLineSummary, null);
    }

    /** The patch whose settings are being laid out, for the rows' "?" buttons. */
    private PatchSettings helpPatch;

    /** Title and summary; with a {@code setting} that has help, a "?" button after the title. */
    private LinearLayout labels(String title, String summary, boolean singleLineSummary, Setting setting) {
        LinearLayout labels = new LinearLayout(activity);
        labels.setOrientation(LinearLayout.VERTICAL);
        if (setting != null) {
            LinearLayout titleRow = new LinearLayout(activity);
            titleRow.setGravity(Gravity.CENTER_VERTICAL);
            titleRow.addView(text(title, 16, textPrimary, false));
            if (!"Enabled".equals(title)) titleRow.addView(changedDot(setting));
            if (!TextUtils.isEmpty(setting.help)) titleRow.addView(helpButton(title, setting));
            labels.addView(titleRow);
        } else {
            labels.addView(text(title, 16, textPrimary, false));
        }
        if (!TextUtils.isEmpty(summary)) {
            TextView s = text(summary, 13, textSecondary, false);
            s.setPadding(0, dp(2), dp(8), 0);
            if (singleLineSummary) {
                s.setSingleLine(true);
                s.setEllipsize(TextUtils.TruncateAt.END);
            }
            labels.addView(s);
        }
        return labels;
    }

    /** A small blue dot after a setting's title while it differs from its default. */
    private View changedDot(Setting setting) {
        View dot = new View(activity);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(ACCENT);
        dot.setBackground(circle);
        dot.setContentDescription("Changed");
        dot.setVisibility(setting.isChanged() ? View.VISIBLE : View.GONE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(7), dp(7));
        lp.leftMargin = dp(7);
        dot.setLayoutParams(lp);
        List<View> list = dots.get(setting.key);
        if (list == null) dots.put(setting.key, list = new ArrayList<>());
        list.add(dot);
        return dot;
    }

    private void refreshDots(Setting setting) {
        List<View> list = dots.get(setting.key);
        if (list == null) return;
        boolean changed = setting.isChanged();
        for (View dot : list) Motion.pop(dot, changed);
    }

    private View helpButton(String title, Setting setting) {
        {
            TextView help = text("?", 13, ACCENT, true);
            help.setGravity(Gravity.CENTER);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor((ACCENT & 0x00FFFFFF) | (dark ? 0x40000000 : 0x24000000));
            help.setBackground(circle);
            help.setContentDescription("What " + title + " does");
            PatchSettings patch = helpPatch;
            help.setOnClickListener(v -> showHelp(patch, setting));
            LinearLayout.LayoutParams helpLp = new LinearLayout.LayoutParams(dp(22), dp(22));
            helpLp.leftMargin = dp(8);
            help.setLayoutParams(helpLp);
            return help;
        }
    }

    /** Long pressing a setting's row offers to put just that setting back to its default. */
    private void attachLongPress(View row, Setting setting) {
        row.setLongClickable(true);
        row.setOnLongClickListener(v -> {
            showSettingMenu(v, setting);
            return true;
        });
    }

    private static Object currentValue(Setting setting) {
        if (setting instanceof BooleanSetting) return ((BooleanSetting) setting).get();
        if (setting instanceof IntSetting) return ((IntSetting) setting).get();
        if (setting instanceof ChoiceSetting) return ((ChoiceSetting) setting).get();
        if (setting instanceof TimeSetting) return ((TimeSetting) setting).get();
        if (setting instanceof StringSetting) return ((StringSetting) setting).get();
        return null;
    }

    /** What a setting goes back to, in words, e.g. "83%" or "On". */
    private static String defaultText(Setting setting) {
        if (setting instanceof BooleanSetting) return ((BooleanSetting) setting).getDefault() ? "On" : "Off";
        if (setting instanceof IntSetting) {
            IntSetting s = (IntSetting) setting;
            return format(s, s.getDefault());
        }
        if (setting instanceof ChoiceSetting) {
            ChoiceSetting s = (ChoiceSetting) setting;
            return s.labels[s.getDefault()];
        }
        return null;
    }

    /** A small menu by the row: reset this one setting, and what it does when it has help. */
    private void showSettingMenu(View row, Setting setting) {
        LinearLayout menu = new LinearLayout(activity);
        menu.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(dark ? 0xFF2C2C2E : Color.WHITE);
        shape.setCornerRadius(dp(14));
        menu.setBackground(shape);
        menu.setClipToOutline(true);
        menu.setElevation(dp(12));
        android.widget.PopupWindow popup = new android.widget.PopupWindow(menu, dp(240),
                ViewGroup.LayoutParams.WRAP_CONTENT, true);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setElevation(dp(12));

        boolean changed = setting.isChanged();
        String target = defaultText(setting);
        TextView reset = text(changed ? (target != null ? "Reset to " + target : "Reset to default")
                : "Already at its default", 16, changed ? textPrimary : textTertiary, false);
        reset.setPadding(dp(16), dp(13), dp(16), dp(13));
        if (changed) {
            reset.setBackground(ripple());
            reset.setOnClickListener(v -> {
                Object before = currentValue(setting);
                setting.reset();
                trackChange(setting, before, currentValue(setting));
                popup.dismiss();
                replaceTop();
            });
        }
        menu.addView(reset);
        if (!TextUtils.isEmpty(setting.help)) {
            View line = new View(activity);
            line.setBackgroundColor(divider);
            menu.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    Math.max(1, Math.round(0.5f * density))));
            TextView what = text("What it does", 16, textPrimary, false);
            what.setPadding(dp(16), dp(13), dp(16), dp(13));
            what.setBackground(ripple());
            PatchSettings patch = helpPatch;
            what.setOnClickListener(v -> {
                popup.dismiss();
                showHelp(patch, setting);
            });
            menu.addView(what);
        }

        // The row lifts while its menu is open.
        row.animate().scaleX(1.02f).scaleY(1.02f).setDuration(160).setInterpolator(Motion.EASE).start();
        popup.setOnDismissListener(() -> row.animate().scaleX(1f).scaleY(1f).setDuration(200)
                .setInterpolator(Motion.EASE).start());
        menu.setPivotX(dp(20));
        menu.setPivotY(0f);
        menu.setScaleX(0.85f);
        menu.setScaleY(0.85f);
        menu.setAlpha(0f);
        popup.showAsDropDown(row, dp(16), -dp(6));
        menu.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(220).setInterpolator(Motion.SPRING).start();
    }

    /** Hairline between rows, indented past the icon when the rows have one. */
    private View dividerView(boolean pastIcon) {
        View line = new View(activity);
        line.setBackgroundColor(divider);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                Math.max(1, Math.round(0.5f * density)));
        lp.leftMargin = pastIcon ? dp(16 + 32 + 12) : dp(16);
        line.setLayoutParams(lp);
        return line;
    }

    /** An instant highlight while pressed, fading out after: the iOS feel, rather than a ripple. */
    private android.graphics.drawable.Drawable ripple() {
        android.graphics.drawable.StateListDrawable highlight = new android.graphics.drawable.StateListDrawable();
        highlight.addState(new int[]{android.R.attr.state_pressed}, new ColorDrawable(pressed));
        highlight.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
        highlight.setExitFadeDuration(200);
        return highlight;
    }

    /** A quick swell of a value that just changed. */
    private static void bump(View view) {
        if (view.getScaleX() > 1.01f) return;
        view.animate().cancel();
        view.setScaleX(1.1f);
        view.setScaleY(1.1f);
        view.animate().scaleX(1f).scaleY(1f).setDuration(200).setInterpolator(Motion.SPRING).start();
    }

    /** Squeezes a row's icon while the row is pressed, springing back on release. */
    private static void squeezeOnPress(View row, View icon) {
        row.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == android.view.MotionEvent.ACTION_DOWN) {
                icon.animate().scaleX(0.88f).scaleY(0.88f).setDuration(120).setInterpolator(Motion.EASE).start();
            } else if (action == android.view.MotionEvent.ACTION_UP || action == android.view.MotionEvent.ACTION_CANCEL) {
                icon.animate().scaleX(1f).scaleY(1f).setDuration(280).setInterpolator(Motion.SPRING).start();
            }
            return false;
        });
    }

    private TextView text(String value, int sp, int color, boolean bold) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        return view;
    }

    private void setEnabled(List<View> views, boolean enabled) {
        for (View view : views) {
            view.animate().alpha(enabled ? 1f : 0.4f).setDuration(150).start();
            setEnabledRecursive(view, enabled);
        }
    }

    private static void setEnabledRecursive(View view, boolean enabled) {
        view.setEnabled(enabled);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) setEnabledRecursive(group.getChildAt(i), enabled);
        }
    }

    /** The first sentence of the description, for the list. */
    private static String shortDescription(PatchSettings patch) {
        String d = patch.description;
        if (TextUtils.isEmpty(d)) return null;
        int end = d.indexOf(". ");
        return end > 0 ? d.substring(0, end + 1) : d;
    }

    private static String format(IntSetting setting, int value) {
        if (setting.unit == null) return String.valueOf(value);
        // An hour of the day, shown like the times picked with a time picker: "4:00 AM" or "4:00".
        if (":00".equals(setting.unit)) return TimeSetting.format(value * 60);
        // Units like "%" or "×" go straight after the number.
        boolean attached = "%".equals(setting.unit) || setting.unit.startsWith(":") || "×".equals(setting.unit);
        return attached ? value + setting.unit : value + " " + setting.unit;
    }

    private int dp(int value) {
        return Math.round(value * density);
    }

    // endregion
}
