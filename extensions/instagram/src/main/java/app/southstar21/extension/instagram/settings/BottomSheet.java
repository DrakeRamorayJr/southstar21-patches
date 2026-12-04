package app.southstar21.extension.instagram.settings;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsAnimation;
import android.view.WindowManager;
import android.widget.FrameLayout;

import java.util.List;

/**
 * The menu's bottom sheet, for the settings menu and the glass garage alike: it springs up while
 * what's behind dims, follows a finger dragging it down, and closes when dragged far enough, on
 * a tap outside or on back. It's a window of its own, over whatever opened it.
 */
public final class BottomSheet {
    private BottomSheet() {
    }

    /**
     * Shows {@code content} (its background drawn by the caller, with its handle) as a sheet.
     *
     * @param typing    the content opens to type in: the keyboard comes up with the sheet if a
     *                  field has focus (from Android 11 the sheet rides up above it either way)
     * @param onDismiss runs once the sheet is gone, however it closed; null for nothing
     * @return closes the sheet with its slide down
     */
    public static Runnable present(Activity activity, View content, float dimAmount, boolean dark,
                                   boolean typing, Runnable onDismiss) {
        float density = activity.getResources().getDisplayMetrics().density;
        boolean[] closing = {false};
        Runnable[] close = new Runnable[1];
        Dialog sheet = new Dialog(activity, dark
                ? android.R.style.Theme_DeviceDefault_NoActionBar
                : android.R.style.Theme_DeviceDefault_Light_NoActionBar) {
            @Override
            public void onBackPressed() {
                close[0].run();
            }
        };
        FrameLayout frame = new FrameLayout(activity);
        View dim = new View(activity);
        dim.setBackgroundColor(Color.BLACK);
        dim.setAlpha(0f);
        frame.addView(dim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        // The sheet reaches past the bottom edge, so its spring overshoot never shows a gap under it.
        int overhang = Math.round(48 * density);
        FrameLayout.LayoutParams liftLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        liftLp.bottomMargin = -overhang;
        // Holds the sheet and rides up with the keyboard, apart from the sheet's own slide and drag.
        FrameLayout lift = new FrameLayout(activity);
        lift.addView(content, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        frame.addView(lift, liftLp);
        int padBottom = content.getPaddingBottom() + overhang;
        // From Android 11 the keyboard's own animation moves the sheet, frame by frame, without
        // laying it out again; before, the sheet's padding makes room for the keyboard at once.
        boolean follow = Build.VERSION.SDK_INT >= 30;
        boolean[] keyboardMoving = {false};
        frame.setOnApplyWindowInsetsListener((v, insets) -> {
            int bar = follow ? insets.getInsets(WindowInsets.Type.systemBars()).bottom
                    : insets.getSystemWindowInsetBottom();
            if (content.getPaddingBottom() != padBottom + bar) {
                content.setPadding(content.getPaddingLeft(), content.getPaddingTop(), content.getPaddingRight(),
                        padBottom + bar);
            }
            if (follow && !keyboardMoving[0]) lift.setTranslationY(-keyboardAbove(insets));
            return insets;
        });
        if (follow) {
            frame.setWindowInsetsAnimationCallback(new WindowInsetsAnimation.Callback(
                    WindowInsetsAnimation.Callback.DISPATCH_MODE_STOP) {
                @Override
                public void onPrepare(WindowInsetsAnimation animation) {
                    if ((animation.getTypeMask() & WindowInsets.Type.ime()) != 0) keyboardMoving[0] = true;
                }

                @Override
                public WindowInsets onProgress(WindowInsets insets, List<WindowInsetsAnimation> running) {
                    lift.setTranslationY(-keyboardAbove(insets));
                    return insets;
                }

                @Override
                public void onEnd(WindowInsetsAnimation animation) {
                    if ((animation.getTypeMask() & WindowInsets.Type.ime()) == 0) return;
                    keyboardMoving[0] = false;
                    WindowInsets now = frame.getRootWindowInsets();
                    if (now != null) lift.setTranslationY(-keyboardAbove(now));
                }
            });
        }

        close[0] = () -> {
            if (closing[0]) return;
            closing[0] = true;
            // The keyboard goes down with the sheet, not after it.
            android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager)
                    activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(frame.getWindowToken(), 0);
            dim.animate().alpha(0f).setDuration(240).start();
            content.animate().translationY(content.getHeight() + 20 * density).setDuration(260)
                    .setInterpolator(Motion.EASE).withEndAction(sheet::dismiss).start();
        };
        dim.setOnClickListener(v -> close[0].run());
        if (onDismiss != null) sheet.setOnDismissListener(d -> onDismiss.run());

        // Dragging the sheet down: it follows the finger, the dim fades with it.
        float[] startY = new float[1];
        VelocityTracker[] tracker = new VelocityTracker[1];
        content.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    content.animate().cancel();
                    startY[0] = event.getRawY() - content.getTranslationY();
                    tracker[0] = VelocityTracker.obtain();
                    tracker[0].addMovement(event);
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    if (tracker[0] != null) tracker[0].addMovement(event);
                    float dy = event.getRawY() - startY[0];
                    float y = dy > 0 ? dy : -Math.min(16 * density, -dy / 5f);
                    content.setTranslationY(y);
                    dim.setAlpha(dimAmount * Math.max(0f, 1f - Math.max(0f, y) / Math.max(1, content.getHeight())));
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    float velocity = 0f;
                    if (tracker[0] != null) {
                        tracker[0].addMovement(event);
                        tracker[0].computeCurrentVelocity(1000);
                        velocity = tracker[0].getYVelocity();
                        tracker[0].recycle();
                        tracker[0] = null;
                    }
                    float y = content.getTranslationY();
                    if (y > content.getHeight() * 0.3f || (y > 24 * density && velocity > 1200 * density / 3f)) {
                        close[0].run();
                    } else {
                        content.animate().translationY(0f).setDuration(380).setInterpolator(Motion.SPRING).start();
                        dim.animate().alpha(dimAmount).setDuration(200).start();
                    }
                    return true;
                }
                default:
                    return true;
            }
        });

        sheet.setContentView(frame);
        Window window = sheet.getWindow();
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setWindowAnimations(0);
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(Color.TRANSPARENT);
            // The sheet places itself by the insets, the keyboard's included.
            if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false);
            // From Android 11 the sheet rides up with the keyboard by itself, for any field in it:
            // the window mustn't also pan to the field, or the sheet moves twice.
            int state = typing ? WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE : 0;
            if (follow) {
                window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING | state);
            } else if (typing) {
                window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE | state);
            }
        }
        content.setVisibility(View.INVISIBLE);
        sheet.show();
        content.post(() -> {
            content.setTranslationY(content.getHeight() + 20 * density);
            content.setVisibility(View.VISIBLE);
            content.animate().translationY(0f).setDuration(480).setInterpolator(Motion.SPRING).start();
            dim.animate().alpha(dimAmount).setDuration(300).start();
        });
        return close[0];
    }

    /** How far the keyboard reaches above the navigation bar, which the sheet already clears. */
    @android.annotation.TargetApi(30)
    private static int keyboardAbove(WindowInsets insets) {
        int keyboard = insets.getInsets(WindowInsets.Type.ime()).bottom;
        int bar = insets.getInsets(WindowInsets.Type.systemBars()).bottom;
        return Math.max(0, keyboard - bar);
    }
}
