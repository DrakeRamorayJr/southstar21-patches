package app.southstar21.extension.instagram.settings;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Before Instagram restarts: a full screen with the southstar21.dev logo, "Applying changes" and
 * a thin line filling up, then the restart.
 */
public final class RestartSplash {
    private static final long FADE_MS = 280;
    private static final long FILL_MS = 900;
    private static final PathInterpolator EASE = new PathInterpolator(0.2f, 0.9f, 0.3f, 1f);
    private static final PathInterpolator FILL = new PathInterpolator(0.45f, 0f, 0.25f, 1f);

    private RestartSplash() {
    }

    /** Shows the splash, then restarts Instagram. If the splash can't show, restarts at once. */
    public static void restart(Activity activity) {
        try {
            show(activity);
        } catch (Throwable t) {
            Log.e("southstar21", "Restart splash failed", t);
            SettingsMenu.restartApp(activity);
        }
    }

    private static final String PREFERENCES = "southstar21_restart";
    private static final String KEY_AT = "splash_at";
    /** How long after the restart the reopened app still counts as the same restart. */
    private static final long CARRY_MS = 20_000;

    /** The splash's views, built the same before the restart and after it. */
    private static final class Screen {
        final FrameLayout root;
        final ImageView logo;
        final TextView label;
        final Line line;

        Screen(Activity activity) {
            float density = activity.getResources().getDisplayMetrics().density;
            int mode = activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            boolean dark = mode == Configuration.UI_MODE_NIGHT_YES;
            root = new FrameLayout(activity);
            root.setBackgroundColor(dark ? Color.BLACK : 0xFFF2F2F7);
            LinearLayout column = new LinearLayout(activity);
            column.setOrientation(LinearLayout.VERTICAL);
            column.setGravity(Gravity.CENTER_HORIZONTAL);

            logo = new ImageView(activity);
            logo.setImageDrawable(new Logo(dark));
            logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            logo.setContentDescription("southstar21.dev");
            float unit = 40 * density / Logo.HEIGHT;
            LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    Math.round((Logo.HEIGHT + Logo.PAD_TOP + Logo.PAD_BOTTOM) * unit));
            logoLp.leftMargin = logoLp.rightMargin = Math.round(40 * density);
            column.addView(logo, logoLp);

            label = new TextView(activity);
            label.setText("Applying changes");
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            label.setTextColor(dark ? 0xFF98989F : 0xFF6C6C70);
            label.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            labelLp.topMargin = Math.round(18 * density);
            column.addView(label, labelLp);

            line = new Line(activity, dark);
            LinearLayout.LayoutParams lineLp = new LinearLayout.LayoutParams(Math.round(132 * density),
                    Math.round(4 * density));
            lineLp.topMargin = Math.round(14 * density);
            column.addView(line, lineLp);

            root.addView(column, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        }
    }

    private static void show(Activity activity) {
        int mode = activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        boolean dark = mode == Configuration.UI_MODE_NIGHT_YES;
        Dialog dialog = new Dialog(activity, dark
                ? android.R.style.Theme_DeviceDefault_NoActionBar
                : android.R.style.Theme_DeviceDefault_Light_NoActionBar) {
            @Override
            public void onBackPressed() {
                // It's restarting: nothing to go back to.
            }
        };
        dialog.setCancelable(false);
        Screen screen = new Screen(activity);
        FrameLayout root = screen.root;
        ImageView logo = screen.logo;
        TextView label = screen.label;
        Line line = screen.line;
        dialog.setContentView(root);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(Color.TRANSPARENT);
            window.setWindowAnimations(0);
        }

        // The screen fades in, the logo settles from a little larger, then the line fills.
        root.setAlpha(0f);
        logo.setScaleX(1.08f);
        logo.setScaleY(1.08f);
        logo.setAlpha(0f);
        label.setAlpha(0f);
        line.setAlpha(0f);
        dialog.show();
        root.animate().alpha(1f).setDuration(FADE_MS).setInterpolator(EASE).start();
        logo.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(60).setDuration(520).setInterpolator(EASE).start();
        label.animate().alpha(1f).setStartDelay(200).setDuration(260).start();
        line.animate().alpha(1f).setStartDelay(200).setDuration(260).start();
        android.animation.ValueAnimator fill = android.animation.ValueAnimator.ofFloat(0f, 1f);
        fill.setStartDelay(FADE_MS);
        fill.setDuration(FILL_MS);
        fill.setInterpolator(FILL);
        fill.addUpdateListener(a -> line.set((float) a.getAnimatedValue()));
        fill.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                // Tells the reopened app to pick the splash up where it ends here.
                activity.getSharedPreferences(PREFERENCES, android.content.Context.MODE_PRIVATE).edit()
                        .putLong(KEY_AT, System.currentTimeMillis()).commit();
                // A beat on the full line, then the restart.
                root.postDelayed(() -> SettingsMenu.restartApp(activity), 120);
            }
        });
        fill.start();
    }

    /**
     * Right after a restart from the splash, before Instagram's first frame: the same screen, line
     * full, over Instagram. It says the changes are applied, then fades away to show Instagram.
     */
    public static void continueAfterRestart(Activity activity) {
        try {
            android.content.SharedPreferences prefs =
                    activity.getSharedPreferences(PREFERENCES, android.content.Context.MODE_PRIVATE);
            long at = prefs.getLong(KEY_AT, 0);
            if (at == 0) return;
            prefs.edit().remove(KEY_AT).apply();
            long since = System.currentTimeMillis() - at;
            if (since < 0 || since > CARRY_MS) return;
            if (!(activity.getWindow().getDecorView() instanceof ViewGroup)) return;
            ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();

            Screen screen = new Screen(activity);
            screen.line.set(1f);
            screen.root.setClickable(true); // Touches wait until it's gone.
            screen.root.setElevation(1000f);
            decor.addView(screen.root, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));

            // Once Instagram is drawing: "Changes applied" in green, then the screen fades out.
            screen.root.postDelayed(() -> {
                screen.label.animate().alpha(0f).setDuration(140).withEndAction(() -> {
                    screen.label.setText("Changes applied");
                    screen.label.setTextColor(0xFF34C759);
                    screen.label.animate().alpha(1f).setDuration(180).start();
                }).start();
                screen.line.turn(0xFF34C759);
            }, 350);
            screen.root.postDelayed(() -> screen.root.animate().alpha(0f).setDuration(360).setInterpolator(EASE)
                    .withEndAction(() -> decor.removeView(screen.root)).start(), 1300);
        } catch (Throwable t) {
            Log.e("southstar21", "Restart splash after restart failed", t);
        }
    }

    /** A thin rounded track and how far it's filled. */
    private static final class Line extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final int track;
        private int ink;
        private float progress;

        Line(android.content.Context context, boolean dark) {
            super(context);
            track = dark ? 0x33FFFFFF : 0x1F000000;
            ink = dark ? 0xFFF5F5F5 : 0xFF1C1C1E;
        }

        /** Fades the filled part to {@code color}. */
        void turn(int color) {
            android.animation.ValueAnimator a = android.animation.ValueAnimator.ofArgb(ink, color);
            a.setDuration(320);
            a.addUpdateListener(v -> {
                ink = (int) v.getAnimatedValue();
                invalidate();
            });
            a.start();
        }

        void set(float f) {
            progress = f;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float h = getHeight(), r = h / 2f;
            rect.set(0, 0, getWidth(), h);
            paint.setColor(track);
            canvas.drawRoundRect(rect, r, r, paint);
            rect.right = Math.max(h, getWidth() * progress);
            paint.setColor(ink);
            canvas.drawRoundRect(rect, r, r, paint);
        }
    }
}
