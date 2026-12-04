package app.southstar21.extension.instagram.settings;

import android.app.Activity;
import android.app.Dialog;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.PixelCopy;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/**
 * Once, on the first launch after the patches are installed: thanks, and where the settings
 * are, over a blurred Instagram. After every update of the patches: a banner at the top with
 * what changed since the version before, unless that's switched off in the menu.
 */
public final class WhatsNew {
    private static final String TAG = "southstar21";
    private static final String KEY_SEEN = "whats_new_seen_version";
    private static final int ACCENT = 0xFF0095F6;
    private static final PathInterpolator EASE = new PathInterpolator(0.2f, 0.9f, 0.3f, 1f);
    private static final PathInterpolator SPRING = new PathInterpolator(0.3f, 1.25f, 0.5f, 1f);

    public static final BooleanSetting SHOW = new BooleanSetting("show_whats_new",
            "Show what's new after updates", "A banner with the changes, once per update", false, true);

    private static boolean checked;

    private WhatsNew() {
    }

    /** From the main activity's first focus: the welcome, the banner or nothing. */
    public static void onLaunch(Activity activity) {
        if (checked) return;
        checked = true;
        try {
            SharedPreferences prefs = Settings.preferencesOrNull();
            if (prefs == null) return;
            String now = Changelog.installed();
            String seen = prefs.getString(KEY_SEEN, null);
            if (seen != null && Changelog.compare(seen, now) >= 0) return;
            prefs.edit().putString(KEY_SEEN, now).apply();
            View decor = activity.getWindow().getDecorView();
            if (seen == null && freshInstall(activity)) {
                decor.postDelayed(() -> {
                    if (!activity.isFinishing()) showWelcome(activity);
                }, 1200);
                return;
            }
            if (!SHOW.get()) return;
            List<Changelog.Section> changes = Changelog.since(seen);
            if (changes.isEmpty()) return;
            decor.postDelayed(() -> {
                if (!activity.isFinishing()) showBanner(activity, changes);
            }, 1400);
        } catch (Throwable t) {
            Log.e(TAG, "What's new failed", t);
        }
    }

    /** Installed, never updated: Instagram (patched) was put on the phone with these patches. */
    private static boolean freshInstall(Activity activity) {
        try {
            PackageInfo info = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0);
            return info.lastUpdateTime - info.firstInstallTime < 60_000;
        } catch (Exception e) {
            return false;
        }
    }

    // region Welcome

    private static boolean dark(Activity activity) {
        int mode = activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }

    private static int dp(Activity activity, float v) {
        return Math.round(v * activity.getResources().getDisplayMetrics().density);
    }

    private static TextView text(Activity activity, String value, float sp, int color, boolean bold) {
        TextView t = new TextView(activity);
        t.setText(value);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        return t;
    }

    /** Shrinks a little while held, like a button on iOS. */
    private static void pressable(View view) {
        view.setOnTouchListener((v, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(100).start();
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                v.animate().scaleX(1f).scaleY(1f).setDuration(220).start();
            }
            return false;
        });
    }

    private static GradientDrawable round(int color, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    /** Thanks, and where the settings are, on a card over a blurred Instagram. */
    public static void showWelcome(Activity activity) {
        showWelcome(activity, activity.getWindow());
    }

    /**
     * Like {@link #showWelcome(Activity)}, over {@code behind} (the settings menu, when it's
     * replayed from there). The blur is drawn from a picture of that window rather than asked of
     * the system, which many phones (Samsung's among them) have switched off for apps.
     */
    public static void showWelcome(Activity activity, Window behind) {
        View decor = behind != null ? behind.getDecorView() : null;
        if (Build.VERSION.SDK_INT < 31 || decor == null || decor.getWidth() == 0 || decor.getHeight() == 0) {
            buildWelcome(activity, null, null);
            return;
        }
        Bitmap shot = Bitmap.createBitmap(decor.getWidth(), decor.getHeight(), Bitmap.Config.ARGB_8888);
        try {
            PixelCopy.request(behind, shot, result -> {
                if (activity.isFinishing()) return;
                buildWelcome(activity, result == PixelCopy.SUCCESS ? shot : null, decor);
            }, new Handler(Looper.getMainLooper()));
        } catch (Throwable t) {
            buildWelcome(activity, null, null);
        }
    }

    private static void buildWelcome(Activity activity, Bitmap shot, View shotOf) {
        boolean dark = dark(activity);
        int textPrimary = dark ? 0xFFF5F5F5 : Color.BLACK;
        int textSecondary = dark ? 0xFFC7C7CC : 0xFF3A3A3C;
        int inset = dark ? 0xFF2C2C2E : 0xFFF2F2F7;

        Dialog dialog = new Dialog(activity, dark
                ? android.R.style.Theme_DeviceDefault_NoActionBar
                : android.R.style.Theme_DeviceDefault_Light_NoActionBar);
        FrameLayout root = new FrameLayout(activity);
        root.setOnClickListener(v -> dialog.dismiss());
        // The screen behind, blurred and dimmed, under the card.
        View backdrop = null;
        if (shot != null) {
            FrameLayout behind = new FrameLayout(activity);
            ImageView blurred = new ImageView(activity);
            blurred.setImageBitmap(shot);
            blurred.setScaleType(ImageView.ScaleType.MATRIX);
            float r = dp(activity, 24);
            blurred.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(r, r,
                    android.graphics.Shader.TileMode.CLAMP));
            behind.addView(blurred, new FrameLayout.LayoutParams(shot.getWidth(), shot.getHeight()));
            View dim = new View(activity);
            dim.setBackgroundColor(dark ? 0x73000000 : 0x47000000);
            behind.addView(dim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            root.addView(behind, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            backdrop = behind;
            behind.setAlpha(0f);
            // Lines the picture up with the screen, wherever this window starts on it.
            root.post(() -> {
                int[] rootAt = new int[2], shotAt = new int[2];
                root.getLocationOnScreen(rootAt);
                shotOf.getLocationOnScreen(shotAt);
                blurred.setTranslationX(shotAt[0] - rootAt[0]);
                blurred.setTranslationY(shotAt[1] - rootAt[1]);
                behind.animate().alpha(1f).setDuration(260).setInterpolator(EASE).start();
            });
        }

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setClickable(true);
        card.setBackground(round(dark ? 0xFF1C1C1E : Color.WHITE, dp(activity, 30)));
        card.setElevation(dp(activity, 24));
        card.setPadding(dp(activity, 22), dp(activity, 24), dp(activity, 22), dp(activity, 18));

        ImageView logo = new ImageView(activity);
        logo.setImageDrawable(new Logo(dark));
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setContentDescription("southstar21.dev");
        float unit = dp(activity, 28) / Logo.HEIGHT;
        card.addView(logo, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                Math.round((Logo.HEIGHT + Logo.PAD_TOP + Logo.PAD_BOTTOM) * unit)));

        TextView title = text(activity, "Thanks for installing my patches!", 24, textPrimary, true);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(activity, 10), 0, 0);
        card.addView(title);
        TextView body = text(activity, "Here's where the settings are:", 15, textSecondary, false);
        body.setGravity(Gravity.CENTER);
        body.setPadding(0, dp(activity, 8), 0, 0);
        card.addView(body);

        // A small copy of the profile's top bar, the settings button ringed, and the two steps.
        LinearLayout guide = new LinearLayout(activity);
        guide.setOrientation(LinearLayout.VERTICAL);
        guide.setBackground(round(inset, dp(activity, 18)));
        guide.setPadding(dp(activity, 10), dp(activity, 12), dp(activity, 10), dp(activity, 14));
        guide.addView(new ProfileBar(activity, dark), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                dp(activity, 52)));
        guide.addView(step(activity, "1", "Open your profile tab", null, textSecondary, 12));
        guide.addView(step(activity, "2", "Tap", "at the top right", textSecondary, 8));
        LinearLayout.LayoutParams guideLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        guideLp.topMargin = dp(activity, 18);
        card.addView(guide, guideLp);

        LinearLayout buttons = new LinearLayout(activity);
        TextView later = text(activity, "Later", 16, textPrimary, true);
        later.setGravity(Gravity.CENTER);
        later.setBackground(round(inset, dp(activity, 25)));
        later.setOnClickListener(v -> dialog.dismiss());
        pressable(later);
        buttons.addView(later, new LinearLayout.LayoutParams(0, dp(activity, 50), 1f));
        TextView show = text(activity, "Show me", 16, Color.WHITE, true);
        show.setGravity(Gravity.CENTER);
        show.setBackground(round(ACCENT, dp(activity, 25)));
        show.setOnClickListener(v -> {
            dialog.dismiss();
            showMe(activity);
        });
        pressable(show);
        LinearLayout.LayoutParams showLp = new LinearLayout.LayoutParams(0, dp(activity, 50), 1.4f);
        showLp.leftMargin = dp(activity, 10);
        buttons.addView(show, showLp);
        LinearLayout.LayoutParams buttonsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        buttonsLp.topMargin = dp(activity, 18);
        card.addView(buttons, buttonsLp);

        int width = Math.min(activity.getResources().getDisplayMetrics().widthPixels - dp(activity, 36), dp(activity, 380));
        root.addView(card, new FrameLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        dialog.setContentView(root);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(Color.TRANSPARENT);
            window.setWindowAnimations(0);
            if (backdrop == null) {
                // No picture to blur: a plain dim.
                window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                window.setDimAmount(dark ? 0.45f : 0.28f);
            }
        }
        card.setAlpha(0f);
        card.setScaleX(0.9f);
        card.setScaleY(0.9f);
        dialog.show();
        card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(420).setInterpolator(SPRING).start();
    }

    /** "1  Open your profile tab", or "2  Tap [the button] at the top right". */
    private static View step(Activity activity, String number, String before, String after, int color, int top) {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(activity, 6), dp(activity, top), dp(activity, 6), 0);
        TextView n = text(activity, number, 12, Color.WHITE, true);
        n.setGravity(Gravity.CENTER);
        n.setBackground(round(ACCENT, dp(activity, 11)));
        row.addView(n, new LinearLayout.LayoutParams(dp(activity, 22), dp(activity, 22)));
        TextView a = text(activity, before, 14, color, false);
        a.setPadding(dp(activity, 8), 0, 0, 0);
        row.addView(a);
        if (after != null) {
            SlidersIcon icon = new SlidersIcon(activity, color);
            LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(activity, 20), dp(activity, 20));
            iconLp.leftMargin = iconLp.rightMargin = dp(activity, 4);
            row.addView(icon, iconLp);
            row.addView(text(activity, after, 14, color, false));
        }
        return row;
    }

    /** The settings button's icon: two sliders, like the one on the profile. */
    private static final class SlidersIcon extends View {
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint knob = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int fill = Color.TRANSPARENT;

        SlidersIcon(Activity activity, int color) {
            super(activity);
            float d = activity.getResources().getDisplayMetrics().density;
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeCap(Paint.Cap.ROUND);
            line.setStrokeWidth(1.8f * d);
            line.setColor(color);
            knob.setStyle(Paint.Style.STROKE);
            knob.setStrokeWidth(1.8f * d);
            knob.setColor(color);
        }

        void fill(int color) {
            fill = color;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float s = Math.min(getWidth(), getHeight()), u = s / 24f;
            float ox = (getWidth() - s) / 2f, oy = (getHeight() - s) / 2f;
            Paint f = new Paint(Paint.ANTI_ALIAS_FLAG);
            f.setColor(fill);
            canvas.drawLine(ox + 4 * u, oy + 8 * u, ox + 20 * u, oy + 8 * u, line);
            canvas.drawLine(ox + 4 * u, oy + 16 * u, ox + 20 * u, oy + 16 * u, line);
            canvas.drawCircle(ox + 9 * u, oy + 8 * u, 2.6f * u, f);
            canvas.drawCircle(ox + 9 * u, oy + 8 * u, 2.6f * u, knob);
            canvas.drawCircle(ox + 15 * u, oy + 16 * u, 2.6f * u, f);
            canvas.drawCircle(ox + 15 * u, oy + 16 * u, 2.6f * u, knob);
        }
    }

    /** A profile's top bar in small: a name, then the settings button, ringed, and two more. */
    private static final class ProfileBar extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF rect = new RectF();
        private final boolean dark;
        private final float d;
        private final long start = System.nanoTime();

        ProfileBar(Activity activity, boolean dark) {
            super(activity);
            this.dark = dark;
            d = activity.getResources().getDisplayMetrics().density;
            setContentDescription("The settings button is at the top right of your profile");
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight(), cy = h / 2f;
            int ink = dark ? Color.WHITE : Color.BLACK;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(dark ? 0xFF000000 : Color.WHITE);
            rect.set(0, 0, w, h);
            canvas.drawRoundRect(rect, 12 * d, 12 * d, paint);
            // The username, as a bar: whoever's it is.
            paint.setColor(dark ? 0xFF3A3A3C : 0xFFD1D1D6);
            rect.set(16 * d, cy - 6 * d, 16 * d + Math.min(110 * d, w * 0.35f), cy + 6 * d);
            canvas.drawRoundRect(rect, 6 * d, 6 * d, paint);

            float step = 40 * d, right = w - 8 * d;
            float menuX = right - step / 2f, addX = menuX - step, settingsX = addX - step;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2 * d);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(ink);
            // A new post square and the menu lines, as on the profile.
            rect.set(addX - 10 * d, cy - 10 * d, addX + 10 * d, cy + 10 * d);
            canvas.drawRoundRect(rect, 5 * d, 5 * d, paint);
            canvas.drawLine(addX, cy - 5 * d, addX, cy + 5 * d, paint);
            canvas.drawLine(addX - 5 * d, cy, addX + 5 * d, cy, paint);
            for (int i = -1; i <= 1; i++) canvas.drawLine(menuX - 9 * d, cy + i * 6 * d, menuX + 9 * d, cy + i * 6 * d, paint);
            // The settings button: two sliders.
            canvas.drawLine(settingsX - 9 * d, cy - 4 * d, settingsX + 9 * d, cy - 4 * d, paint);
            canvas.drawLine(settingsX - 9 * d, cy + 4 * d, settingsX + 9 * d, cy + 4 * d, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(dark ? 0xFF000000 : Color.WHITE);
            canvas.drawCircle(settingsX - 3 * d, cy - 4 * d, 2.6f * d, paint);
            canvas.drawCircle(settingsX + 3 * d, cy + 4 * d, 2.6f * d, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(ink);
            canvas.drawCircle(settingsX - 3 * d, cy - 4 * d, 2.6f * d, paint);
            canvas.drawCircle(settingsX + 3 * d, cy + 4 * d, 2.6f * d, paint);
            // A blue ring round it, and one pulsing out of it.
            float t = ((System.nanoTime() - start) / 1e6f % 1600f) / 1600f;
            paint.setColor(ACCENT);
            paint.setStrokeWidth(2.5f * d);
            canvas.drawCircle(settingsX, cy, 17 * d, paint);
            paint.setAlpha(Math.round(255 * (1 - t)));
            canvas.drawCircle(settingsX, cy, (17 + 9 * t) * d, paint);
            paint.setAlpha(255);
            postInvalidateOnAnimation();
        }
    }

    // endregion

    // region Show me

    /** Goes to the profile and spotlights the real settings button; else just opens the menu. */
    private static void showMe(Activity activity) {
        int tabId = activity.getResources().getIdentifier("profile_tab", "id", activity.getPackageName());
        View tab = tabId != 0 ? activity.findViewById(tabId) : null;
        if (tab != null) tab.performClick();
        Handler handler = new Handler(Looper.getMainLooper());
        long until = System.currentTimeMillis() + 3000;
        Runnable look = new Runnable() {
            @Override
            public void run() {
                View button = findButton(activity.getWindow().getDecorView());
                if (button != null && button.isShown() && button.getWidth() > 0) {
                    // A moment for the profile to finish drawing, for the picture behind.
                    handler.postDelayed(() -> spotlight(activity, button), 250);
                } else if (System.currentTimeMillis() < until) {
                    handler.postDelayed(this, 150);
                } else {
                    SettingsMenu.show(activity);
                }
            }
        };
        handler.postDelayed(look, 250);
    }

    private static View findButton(View view) {
        if (view instanceof ProfileSettingsButton && view.isShown()) return view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findButton(group.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    /**
     * The profile, blurred and dimmed, but for a clear circle round the settings button with a
     * ring pulsing out of it, and a bubble under it saying what it is.
     */
    private static void spotlight(Activity activity, View button) {
        Window app = activity.getWindow();
        View decor = app.getDecorView();
        if (Build.VERSION.SDK_INT < 26 || decor.getWidth() == 0) {
            SettingsMenu.show(activity, button);
            return;
        }
        Bitmap shot = Bitmap.createBitmap(decor.getWidth(), decor.getHeight(), Bitmap.Config.ARGB_8888);
        try {
            PixelCopy.request(app, shot, result -> {
                if (result == PixelCopy.SUCCESS && !activity.isFinishing()) showSpotlight(activity, button, shot);
                else SettingsMenu.show(activity, button);
            }, new Handler(Looper.getMainLooper()));
        } catch (Throwable t) {
            SettingsMenu.show(activity, button);
        }
    }

    private static void showSpotlight(Activity activity, View button, Bitmap shot) {
        boolean dark = dark(activity);
        Dialog dialog = new Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar);
        FrameLayout root = new FrameLayout(activity);

        ImageView blurred = new ImageView(activity);
        blurred.setImageBitmap(shot);
        blurred.setScaleType(ImageView.ScaleType.MATRIX);
        if (Build.VERSION.SDK_INT >= 31) {
            float r = dp(activity, 14);
            blurred.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(r, r,
                    android.graphics.Shader.TileMode.CLAMP));
        }
        root.addView(blurred, new FrameLayout.LayoutParams(shot.getWidth(), shot.getHeight()));
        Hole hole = new Hole(activity, shot);
        root.addView(hole, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        // The bubble: what it is, and Got it.
        LinearLayout bubble = new LinearLayout(activity);
        bubble.setOrientation(LinearLayout.VERTICAL);
        bubble.setClickable(true);
        bubble.setBackground(round(dark ? 0xFF2C2C2E : Color.WHITE, dp(activity, 20)));
        bubble.setElevation(dp(activity, 16));
        bubble.setPadding(dp(activity, 16), dp(activity, 14), dp(activity, 16), dp(activity, 12));
        bubble.addView(text(activity, "Your settings are here", 16, dark ? 0xFFF5F5F5 : Color.BLACK, true));
        TextView say = text(activity, "Every patch, its options and the Glass garage. Tap it any time.", 14,
                dark ? 0xFFC7C7CC : 0xFF3A3A3C, false);
        say.setPadding(0, dp(activity, 4), 0, 0);
        bubble.addView(say);
        TextView ok = text(activity, "Got it", 15, Color.WHITE, true);
        ok.setGravity(Gravity.CENTER);
        ok.setBackground(round(ACCENT, dp(activity, 18)));
        ok.setPadding(dp(activity, 18), 0, dp(activity, 18), 0);
        ok.setOnClickListener(v -> dialog.dismiss());
        pressable(ok);
        LinearLayout.LayoutParams okLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(activity, 36));
        okLp.gravity = Gravity.END;
        okLp.topMargin = dp(activity, 10);
        bubble.addView(ok, okLp);
        int bubbleW = Math.min(dp(activity, 260), activity.getResources().getDisplayMetrics().widthPixels - dp(activity, 32));
        root.addView(bubble, new FrameLayout.LayoutParams(bubbleW, ViewGroup.LayoutParams.WRAP_CONTENT));

        root.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() != MotionEvent.ACTION_UP) return true;
            dialog.dismiss();
            // A tap on the button itself opens the menu, as it would.
            if (hole.contains(e.getX(), e.getY())) SettingsMenu.show(activity, button);
            return true;
        });

        dialog.setContentView(root);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(Color.TRANSPARENT);
            window.setWindowAnimations(0);
        }
        root.setAlpha(0f);
        dialog.show();
        root.post(() -> {
            // Lines the picture up with the screen, wherever this window starts on it.
            int[] rootAt = new int[2], decorAt = new int[2], at = new int[2];
            root.getLocationOnScreen(rootAt);
            activity.getWindow().getDecorView().getLocationOnScreen(decorAt);
            button.getLocationOnScreen(at);
            float dx = decorAt[0] - rootAt[0], dy = decorAt[1] - rootAt[1];
            blurred.setTranslationX(dx);
            blurred.setTranslationY(dy);
            float cx = at[0] - rootAt[0] + button.getWidth() / 2f, cy = at[1] - rootAt[1] + button.getHeight() / 2f;
            hole.place(cx, cy, dp(activity, 30), dx, dy);
            float bx = Math.max(dp(activity, 16), Math.min(root.getWidth() - bubbleW - dp(activity, 16), cx - bubbleW * 0.62f));
            bubble.setTranslationX(bx);
            bubble.setTranslationY(cy + dp(activity, 46));
            bubble.setPivotX(cx - bx);
            bubble.setPivotY(0);
            bubble.setScaleX(0.85f);
            bubble.setScaleY(0.85f);
            root.animate().alpha(1f).setDuration(240).start();
            bubble.animate().scaleX(1f).scaleY(1f).setStartDelay(120).setDuration(380).setInterpolator(SPRING).start();
        });
    }

    /** The dim over the blurred picture, with a clear circle of the sharp one and its ring. */
    private static final class Hole extends View {
        private final Bitmap shot;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path circle = new Path();
        private final float d;
        private final long start = System.nanoTime();
        private float cx = -1000, cy = -1000, r, dx, dy;

        Hole(Activity activity, Bitmap shot) {
            super(activity);
            this.shot = shot;
            d = activity.getResources().getDisplayMetrics().density;
        }

        void place(float cx, float cy, float r, float dx, float dy) {
            this.cx = cx;
            this.cy = cy;
            this.r = r;
            this.dx = dx;
            this.dy = dy;
            invalidate();
        }

        boolean contains(float x, float y) {
            float ax = x - cx, ay = y - cy;
            return ax * ax + ay * ay <= r * r;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            circle.reset();
            circle.addCircle(cx, cy, r, Path.Direction.CW);
            // The dim everywhere but the circle.
            canvas.save();
            canvas.clipOutPath(circle);
            canvas.drawColor(0x61000000);
            canvas.restore();
            // The button as it is, sharp, in the circle.
            canvas.save();
            canvas.clipPath(circle);
            canvas.drawBitmap(shot, dx, dy, null);
            canvas.restore();
            float t = ((System.nanoTime() - start) / 1e6f % 1600f) / 1600f;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(3 * d);
            paint.setColor(Color.WHITE);
            canvas.drawCircle(cx, cy, r, paint);
            paint.setAlpha(Math.round(230 * (1 - t)));
            canvas.drawCircle(cx, cy, r + 14 * d * t, paint);
            paint.setAlpha(255);
            postInvalidateOnAnimation();
        }
    }

    // endregion

    // region Banner

    /** Slides down from the top with what changed; swipe it up or tap the X to close it. */
    static void showBanner(Activity activity, List<Changelog.Section> changes) {
        if (!(activity.getWindow().getDecorView() instanceof ViewGroup)) return;
        ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
        boolean dark = dark(activity);
        int textPrimary = dark ? 0xFFF5F5F5 : 0xFF1C1C1E;
        int textSecondary = dark ? 0xFF98989F : 0xFF6C6C70;
        int count = 0;
        for (Changelog.Section s : changes) count += s.items.size();

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setClickable(true);
        GradientDrawable bg = round(dark ? 0xF71C1C1E : 0xF7FFFFFF, dp(activity, 26));
        bg.setStroke(Math.max(1, dp(activity, 0.5f)), dark ? 0x33FFFFFF : 0x14000000);
        card.setBackground(bg);
        card.setElevation(dp(activity, 18));
        card.setPadding(dp(activity, 16), dp(activity, 14), dp(activity, 16), dp(activity, 10));

        LinearLayout head = new LinearLayout(activity);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView tile = text(activity, "21", 14, Color.WHITE, true);
        tile.setGravity(Gravity.CENTER);
        GradientDrawable tileBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF3DA8FF, 0xFF0077E6});
        tileBg.setCornerRadius(dp(activity, 10));
        tile.setBackground(tileBg);
        head.addView(tile, new LinearLayout.LayoutParams(dp(activity, 36), dp(activity, 36)));
        LinearLayout names = new LinearLayout(activity);
        names.setOrientation(LinearLayout.VERTICAL);
        names.setPadding(dp(activity, 10), 0, dp(activity, 8), 0);
        names.addView(text(activity, "Updated to " + Changelog.installed(), 15, textPrimary, true));
        names.addView(text(activity, "southstar21 Patches, " + count + (count == 1 ? " change" : " changes"), 12,
                textSecondary, false));
        head.addView(names, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = text(activity, "✕", 14, textSecondary, false);
        close.setGravity(Gravity.CENTER);
        close.setBackground(round(dark ? 0x1FFFFFFF : 0x0F000000, dp(activity, 14)));
        close.setContentDescription("Close");
        head.addView(close, new LinearLayout.LayoutParams(dp(activity, 28), dp(activity, 28)));
        card.addView(head);

        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        for (Changelog.Section s : changes) {
            TextView label = text(activity, Changelog.label(s.kind), 12, kindColor(s.kind, dark), true);
            label.setLetterSpacing(0.04f);
            label.setPadding(0, dp(activity, 12), 0, dp(activity, 2));
            list.addView(label);
            for (String item : s.items) {
                TextView t = text(activity, item, 14, textPrimary, false);
                t.setLineSpacing(0f, 1.15f);
                t.setPadding(0, dp(activity, 3), 0, dp(activity, 3));
                list.addView(t);
            }
        }
        TextView all = text(activity, "Full changelog", 14, ACCENT, true);
        all.setPadding(0, dp(activity, 12), 0, dp(activity, 4));
        list.addView(all);
        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(list);
        int maxList = Math.round(activity.getResources().getDisplayMetrics().heightPixels * 0.42f);
        card.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        scroll.post(() -> {
            if (scroll.getHeight() > maxList) {
                scroll.getLayoutParams().height = maxList;
                scroll.requestLayout();
            }
        });
        View handle = new View(activity);
        handle.setBackground(round(dark ? 0x4DFFFFFF : 0x2E000000, dp(activity, 3)));
        LinearLayout.LayoutParams handleLp = new LinearLayout.LayoutParams(dp(activity, 36), dp(activity, 5));
        handleLp.gravity = Gravity.CENTER_HORIZONTAL;
        handleLp.topMargin = dp(activity, 8);
        card.addView(handle, handleLp);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP);
        lp.leftMargin = lp.rightMargin = dp(activity, 10);
        int top = 0;
        if (Build.VERSION.SDK_INT >= 23 && decor.getRootWindowInsets() != null) {
            top = decor.getRootWindowInsets().getSystemWindowInsetTop();
        }
        lp.topMargin = top + dp(activity, 6);
        decor.addView(card, lp);

        Handler handler = new Handler(Looper.getMainLooper());
        boolean[] gone = {false};
        Runnable dismiss = () -> {
            if (gone[0]) return;
            gone[0] = true;
            handler.removeCallbacksAndMessages(null);
            card.animate().translationY(-card.getHeight() - lp.topMargin).alpha(0.6f).setDuration(260)
                    .setInterpolator(EASE).withEndAction(() -> decor.removeView(card)).start();
        };
        close.setOnClickListener(v -> dismiss.run());
        all.setOnClickListener(v -> {
            dismiss.run();
            SettingsMenu.showChangelog(activity);
        });
        // Closes by itself after a while, unless it's being read (touched or scrolled).
        handler.postDelayed(dismiss, 15_000);

        // Swipe up to close: the card follows the finger up, and springs back if let go early.
        float[] downY = {0};
        boolean[] dragging = {false};
        View.OnTouchListener swipe = (v, e) -> {
            handler.removeCallbacksAndMessages(null);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downY[0] = e.getRawY();
                    dragging[0] = false;
                    return v == card;
                case MotionEvent.ACTION_MOVE: {
                    float dy = e.getRawY() - downY[0];
                    if (!dragging[0] && dy < -dp(activity, 8)) dragging[0] = true;
                    if (dragging[0]) {
                        card.setTranslationY(Math.min(0, dy));
                        return true;
                    }
                    return v == card;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (dragging[0]) {
                        if (card.getTranslationY() < -dp(activity, 40)) dismiss.run();
                        else card.animate().translationY(0).setDuration(220).setInterpolator(SPRING).start();
                        dragging[0] = false;
                        return true;
                    }
                    return v == card;
                default:
                    return false;
            }
        };
        card.setOnTouchListener(swipe);
        head.setOnTouchListener(swipe);

        card.setTranslationY(-dp(activity, 200));
        card.setAlpha(0f);
        card.post(() -> {
            card.setTranslationY(-card.getHeight() - lp.topMargin);
            card.setAlpha(1f);
            card.animate().translationY(0).setDuration(520).setInterpolator(SPRING).start();
        });
    }

    private static int kindColor(String kind, boolean dark) {
        if (Changelog.NEW.equals(kind)) return dark ? 0xFF30D158 : 0xFF248A3D;
        if (Changelog.FIX.equals(kind)) return dark ? 0xFFFF453A : 0xFFD70015;
        return dark ? 0xFF0A84FF : 0xFF0071E3;
    }

    // endregion

    /** For the changelog page: a version's date as "Dec 3", or as written if it won't parse. */
    static String shortDate(String date) {
        if (TextUtils.isEmpty(date)) return "";
        try {
            java.text.SimpleDateFormat in = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US);
            return new java.text.SimpleDateFormat("MMM d", java.util.Locale.getDefault()).format(in.parse(date));
        } catch (Exception e) {
            return date;
        }
    }

    static int kindColorFor(String kind, boolean dark) {
        return kindColor(kind, dark);
    }
}
