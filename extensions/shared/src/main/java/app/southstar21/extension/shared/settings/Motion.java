package app.southstar21.extension.shared.settings;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.TimeInterpolator;
import android.animation.ValueAnimator;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;

/** Small animation helpers for the menu, all on plain views. */
public final class Motion {
    /** Fast out, long settle: pages, folds and fades. */
    public static final TimeInterpolator EASE = new PathInterpolator(0.2f, 0.9f, 0.3f, 1f);
    /** Eases in and settles at its size, never past it: things that pop in. */
    public static final TimeInterpolator SPRING = new PathInterpolator(0.25f, 1f, 0.35f, 1f);

    /** The settle for sheets and pages closing: a touch shorter than {@link #EASE}. */
    public static final TimeInterpolator CLOSE = new PathInterpolator(0.3f, 0.8f, 0.3f, 1f);

    /** Hides and quick fades. */
    public static final int FAST = 120;
    /** Fades in and out, small pops away. */
    public static final int SHORT = 180;
    /** Chips, tabs, small moves. */
    public static final int BASE = 220;
    /** The usual move or fade. */
    public static final int STANDARD = 260;
    /** Larger folds and sheets. */
    public static final int LONG = 320;
    /** Pages that come in with a settle. */
    public static final int SLOW = 360;

    private Motion() {
    }

    /** Unfolds {@code view} to its natural height, fading it in. */
    public static void expand(View view) {
        Object running = view.getTag(TAG_ANIMATOR);
        if (running instanceof Animator) ((Animator) running).cancel();
        View parent = (View) view.getParent();
        int width = parent == null ? 0 : parent.getWidth() - parent.getPaddingLeft() - parent.getPaddingRight();
        if (width <= 0 || view.getVisibility() == View.VISIBLE && view.getAlpha() == 1f) {
            view.setVisibility(View.VISIBLE);
            view.setAlpha(1f);
            return;
        }
        view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int target = view.getMeasuredHeight();
        int start = view.getVisibility() == View.VISIBLE ? view.getHeight() : 0;
        setHeight(view, start);
        view.setVisibility(View.VISIBLE);
        ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(LONG);
        animator.setInterpolator(EASE);
        float startAlpha = view.getAlpha() < 1f && start > 0 ? view.getAlpha() : 0f;
        animator.addUpdateListener(a -> {
            float f = (float) a.getAnimatedValue();
            setHeight(view, Math.round(start + (target - start) * f));
            view.setAlpha(startAlpha + (1f - startAlpha) * Math.min(1f, f * 1.4f));
        });
        animator.addListener(new AnimatorListenerAdapter() {
            boolean cancelled;

            @Override
            public void onAnimationCancel(Animator animation) {
                cancelled = true;
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                view.setTag(TAG_ANIMATOR, null);
                if (!cancelled) setHeight(view, ViewGroup.LayoutParams.WRAP_CONTENT);
            }
        });
        view.setTag(TAG_ANIMATOR, animator);
        animator.start();
    }

    /** Folds {@code view} away to nothing, fading it out, then hides it. */
    public static void collapse(View view) {
        collapse(view, 1.6f);
    }

    /**
     * Folds {@code view} away; {@code fade} is how much faster than the fold it fades: 1 keeps
     * what's inside readable as the fold clips it, higher clears it first.
     */
    public static void collapse(View view, float fade) {
        Object running = view.getTag(TAG_ANIMATOR);
        if (running instanceof Animator) ((Animator) running).cancel();
        if (view.getVisibility() != View.VISIBLE) return;
        int start = view.getHeight();
        if (start == 0) {
            view.setVisibility(View.GONE);
            return;
        }
        ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(280);
        animator.setInterpolator(EASE);
        float startAlpha = view.getAlpha();
        animator.addUpdateListener(a -> {
            float f = (float) a.getAnimatedValue();
            setHeight(view, Math.round(start * (1f - f)));
            view.setAlpha(startAlpha * Math.max(0f, 1f - f * fade));
        });
        animator.addListener(new AnimatorListenerAdapter() {
            boolean cancelled;

            @Override
            public void onAnimationCancel(Animator animation) {
                cancelled = true;
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                view.setTag(TAG_ANIMATOR, null);
                if (cancelled) return;
                view.setVisibility(View.GONE);
                view.setAlpha(1f);
                setHeight(view, ViewGroup.LayoutParams.WRAP_CONTENT);
            }
        });
        view.setTag(TAG_ANIMATOR, animator);
        animator.start();
    }

    private static void setHeight(View view, int height) {
        ViewGroup.LayoutParams lp = view.getLayoutParams();
        if (lp == null) return;
        lp.height = height;
        view.setLayoutParams(lp);
    }

    /** A key no other code uses, for the running fold animator. */
    private static final int TAG_ANIMATOR = 0x7f5a0001;

    /** Pops {@code view} in from nothing, or shrinks it away. */
    public static void pop(View view, boolean show) {
        view.animate().cancel();
        if (show) {
            if (view.getVisibility() == View.VISIBLE && view.getAlpha() == 1f) return;
            view.setVisibility(View.VISIBLE);
            view.setScaleX(0f);
            view.setScaleY(0f);
            view.setAlpha(1f);
            view.animate().scaleX(1f).scaleY(1f).setDuration(300).setInterpolator(SPRING).start();
        } else {
            if (view.getVisibility() != View.VISIBLE) return;
            view.animate().scaleX(0f).scaleY(0f).alpha(0f).setDuration(180).setInterpolator(EASE)
                    .withEndAction(() -> view.setVisibility(View.GONE)).start();
        }
    }
}
