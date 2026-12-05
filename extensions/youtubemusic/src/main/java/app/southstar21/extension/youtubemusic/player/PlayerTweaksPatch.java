package app.southstar21.extension.youtubemusic.player;

import android.app.Activity;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.SystemClock;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;

import app.southstar21.extension.youtubemusic.YouTubeMusicHooks;
import app.southstar21.extension.youtubemusic.liquidglass.LiquidGlassNavBarPatch;
import app.southstar21.extension.youtubemusic.settings.Settings;

/**
 * Player tweaks: buttons under the song with only their icons, no album art in the player and
 * the mini player, bigger times under the seek bar, and the player staying open when a mix is
 * started from it.
 * <p>
 * The buttons under the song (like, lyrics, comments, save, share, download, mix) are built by
 * YouTube Music's server driven UI (Litho), which draws the labels itself; there's no label view
 * to hide. Every text it builds passes through {@link #lithoText}, which leaves the labels of
 * this bar empty, and every layout style through {@link #layoutStyle}, which drops the labels'
 * margin and the buttons' minimum width, so each button is laid out around its icon.
 */
@SuppressWarnings("unused")
public final class PlayerTweaksPatch {
    /** The time sizes, in the menu's order, and how much each scales YouTube Music's 12sp. */
    public static final String[] TIME_SIZE_NAMES = {"Default", "Large", "Extra large"};
    private static final float[] TIME_SCALES = {1f, 1.3f, 1.6f};

    /** How long after a tap on a button under the song YouTube Music may not close the player. */
    private static final long MIX_GUARD_MS = 2000;

    private static WeakReference<Activity> installedOn = new WeakReference<>(null);
    private static boolean layoutPending = true;

    private static int coverId, pagerId, thumbnailId, spacerId, actionBarId, timeBarId;

    /** Views this changed and what they had, to give back when a setting is switched off. */
    private static final Map<View, Float> alphas = new WeakHashMap<>();
    private static final Map<View, int[]> spacerParams = new WeakHashMap<>();

    /** The time bar's text paints, with the size YouTube Music gave each. */
    private static final Map<Paint, Float> timePaints = new WeakHashMap<>();

    /** The player's last state, by its enum name (MINIMIZED, MAXIMIZED_NOW_PLAYING...). */
    private static String playerState = "MINIMIZED";

    private static WeakReference<View> actionBar = new WeakReference<>(null);
    private static boolean actionTapDown;
    private static long lastActionTap;
    private static final Rect hit = new Rect();
    private static final int[] location = new int[2];

    private PlayerTweaksPatch() {
    }

    /** The patch makes this return true. */
    public static boolean isIncluded() {
        return false;
    }

    /** Whether the album art is hidden right now (the Liquid Glass dock makes no room for it then). */
    public static boolean coverHidden() {
        return isIncluded() && Settings.hideCover();
    }

    /** Called by YouTubeMusicHooks whenever the main activity gains or loses focus. */
    public static void onMainActivityReady(Activity activity) {
        try {
            if (installedOn.get() == activity) return;
            installedOn = new WeakReference<>(activity);
            coverId = LiquidGlassNavBarPatch.id(activity, "watch_fragment_container");
            pagerId = LiquidGlassNavBarPatch.id(activity, "player_view_pager_container");
            thumbnailId = LiquidGlassNavBarPatch.id(activity, "player_thumbnail");
            spacerId = LiquidGlassNavBarPatch.id(activity, "mini_player_watch_fragment_spacer");
            actionBarId = LiquidGlassNavBarPatch.id(activity, "video_action_bar");
            timeBarId = LiquidGlassNavBarPatch.id(activity, "time_bar");
            ViewTreeObserver observer = activity.getWindow().getDecorView().getViewTreeObserver();
            observer.addOnGlobalLayoutListener(() -> layoutPending = true);
            observer.addOnPreDrawListener(() -> {
                apply(activity);
                return true;
            });
        } catch (Throwable t) {
            Log.e(YouTubeMusicHooks.TAG, "Player tweaks", t);
        }
    }

    /** A setting changed: applies it, or gives back what this changed. */
    public static void refresh() {
        Activity activity = installedOn.get();
        if (activity == null) return;
        layoutPending = true;
        refreshTimes(activity);
        View root = activity.getWindow().getDecorView();
        root.requestLayout();
        root.invalidate();
    }

    // region Album art

    private static View cover, pager, thumbnail;

    private static void apply(Activity activity) {
        try {
            boolean relayout = layoutPending;
            layoutPending = false;
            View root = activity.getWindow().getDecorView();
            if (relayout || cover == null || !cover.isAttachedToWindow()) {
                cover = find(root, coverId);
                pager = find(root, pagerId);
                thumbnail = find(root, thumbnailId);
                View bar = find(root, actionBarId);
                if (bar != null) actionBar = new WeakReference<>(bar);
            }
            // The art goes while a song plays; a video still shows in the open player (its
            // thumbnail is hidden then), but not in the mini player, which has no room for it.
            boolean song = thumbnail != null && thumbnail.getVisibility() == View.VISIBLE;
            boolean hide = Settings.hideCover() && (song || "MINIMIZED".equals(playerState));
            setAlpha(cover, hide);
            setAlpha(pager, hide);
            if (relayout) {
                // YouTube Music's own mini player: its space for the art closes up. With the
                // Liquid Glass dock, the dock makes no room for it instead.
                if (!LiquidGlassNavBarPatch.isIncluded()) closeSpacer(find(root, spacerId), Settings.hideCover());
                View bar = actionBar.get();
                if (bar != null) centerIcons(bar, Settings.iconOnlyButtons());
            }
        } catch (Throwable t) {
            Log.e(YouTubeMusicHooks.TAG, "Player tweaks", t);
        }
    }

    private static View find(View root, int id) {
        return id == 0 ? null : root.findViewById(id);
    }

    private static void setAlpha(View view, boolean hide) {
        if (view == null) return;
        if (hide) {
            if (view.getAlpha() == 0f) return;
            if (!alphas.containsKey(view)) alphas.put(view, view.getAlpha());
            view.setAlpha(0f);
        } else {
            Float original = alphas.remove(view);
            if (original != null && view.getAlpha() == 0f) view.setAlpha(original);
        }
    }

    private static void closeSpacer(View spacer, boolean close) {
        if (spacer == null || !(spacer.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) return;
        ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) spacer.getLayoutParams();
        if (close) {
            if (lp.width == 0 && lp.getMarginEnd() == 0) return;
            if (!spacerParams.containsKey(spacer)) spacerParams.put(spacer, new int[]{lp.width, lp.getMarginEnd()});
            lp.width = 0;
            lp.setMarginEnd(0);
            spacer.setLayoutParams(lp);
        } else {
            int[] original = spacerParams.remove(spacer);
            if (original == null) return;
            lp.width = original[0];
            lp.setMarginEnd(original[1]);
            spacer.setLayoutParams(lp);
        }
    }

    // endregion

    // region Icon-only buttons

    private static final String ACTION_BAR_PATH = "video_action_bar.eml";

    /** Icons this moved to their button's middle. */
    private static final Map<View, Boolean> centered = new WeakHashMap<>();

    /**
     * Without its label a button keeps more padding after the icon than before it (room YouTube
     * Music leaves for the label), which leaves the icon left of the middle: each icon is moved
     * over to its button's middle.
     */
    private static void centerIcons(View view, boolean on) {
        if (!(view instanceof ViewGroup)) return;
        ViewGroup group = (ViewGroup) view;
        if (view.isClickable() && group.getChildCount() > 0) {
            View icon = group.getChildAt(0);
            // Only once the label is gone: YouTube Music builds the button again for that (on
            // the next song), and until then the label is still beside the icon. Without it,
            // what's right of the icon is its padding plus the label's small margin.
            int after = view.getWidth() - icon.getRight();
            float density = view.getResources().getDisplayMetrics().density;
            boolean labelGone = after - icon.getLeft() < 16 * density;
            if (on && labelGone) {
                float shift = (view.getWidth() - icon.getWidth()) / 2f - icon.getLeft();
                if (icon.getTranslationX() != shift) icon.setTranslationX(shift);
                centered.put(icon, Boolean.TRUE);
            } else if (centered.remove(icon) != null) {
                icon.setTranslationX(0f);
            }
            return;
        }
        for (int i = 0; i < group.getChildCount(); i++) centerIcons(group.getChildAt(i), on);
    }

    /** The context of the text being built on this thread (Litho builds on several). */
    private static final ThreadLocal<Object> textContext = new ThreadLocal<>();
    /** The context's field with the component's path ("...eml|..."), found once. */
    private static volatile java.lang.reflect.Field pathField;
    private static volatile boolean pathFieldSearched;

    /** Called by the patch right before a Litho text component builds its text. */
    public static void lithoTextContext(Object context) {
        textContext.set(context);
    }

    /**
     * Called by the patch with the text a Litho text component just built. Returns what to show:
     * nothing for the buttons under the song with icon-only buttons on, so YouTube Music lays
     * each button out around its icon alone.
     */
    public static CharSequence lithoText(CharSequence text) {
        try {
            if (!isIncluded() || text == null || text.length() == 0 || !Settings.iconOnlyButtons()) return text;
            Object context = textContext.get();
            if (context == null) return text;
            CharSequence path = path(context);
            // The buttons under the song, labels and counts alike; the bar is its own component.
            return path != null && startsWith(path, ACTION_BAR_PATH) ? "" : text;
        } catch (Throwable t) {
            Log.e(YouTubeMusicHooks.TAG, "Litho text", t);
            return text;
        }
    }

    /**
     * The layout style's getters, by name: width check, width, height check, height, minimum
     * width check. The patch replaces this with the names it found, or "" if it found none.
     */
    public static String layoutStyleGetters() {
        return "";
    }

    private static String[] getters;
    /** An icon's size in the button bar, as the server gives it (an ImageType's width). */
    private static volatile Object iconSize;

    /**
     * Called by the patch with the layout style YouTube Music is about to give a component, the
     * component's context set just before. Returns the style to use, or null for none. With
     * icon-only buttons, under the button bar: no style for the labels (their margin goes), no
     * minimum width for the buttons, and the like button's animation in a box the size of the
     * other icons (the animation is drawn larger than its box, centered, as before).
     */
    public static Object layoutStyle(Object style) {
        try {
            if (!isIncluded() || style == null || !Settings.iconOnlyButtons()) return style;
            Object context = textContext.get();
            CharSequence path = context == null ? null : path(context);
            if (path == null || !startsWith(path, ACTION_BAR_PATH)) return style;
            if (endsWith(path, "|TextType|")) return null;
            if (getters == null) {
                String names = layoutStyleGetters();
                getters = names.isEmpty() ? new String[0] : names.split(",");
            }
            if (getters.length != 5) return style;
            boolean image = endsWith(path, "|ImageType|");
            boolean likeBox = !image && isLikeBox(path.toString());
            Class<?>[] interfaces = style.getClass().getInterfaces();
            if (interfaces.length == 0) return style;
            return java.lang.reflect.Proxy.newProxyInstance(style.getClass().getClassLoader(), interfaces,
                    (proxy, method, args) -> {
                        String name = method.getName();
                        if (args == null || args.length == 0) {
                            if (name.equals(getters[4])) return false;
                            if (likeBox && iconSize != null) {
                                if (name.equals(getters[0]) || name.equals(getters[2])) return true;
                                if (name.equals(getters[1]) || name.equals(getters[3])) return iconSize;
                            }
                        }
                        Object result = method.invoke(style, args);
                        if (image && name.equals(getters[1]) && result != null) iconSize = result;
                        return result;
                    });
        } catch (Throwable t) {
            Log.e(YouTubeMusicHooks.TAG, "Layout style", t);
            return style;
        }
    }

    private static final String LIKE_ICON_PATH = "|animated_like_icon.eml";

    private static boolean endsWith(CharSequence text, String suffix) {
        int start = text.length() - suffix.length();
        if (start < 0) return false;
        for (int i = 0; i < suffix.length(); i++) {
            if (text.charAt(start + i) != suffix.charAt(i)) return false;
        }
        return true;
    }

    /** The like animation's box: the container right under animated_like_icon ("...eml-fe|id|ContainerType|"). */
    private static boolean isLikeBox(String path) {
        int start = path.lastIndexOf(LIKE_ICON_PATH);
        if (start < 0) return false;
        String rest = path.substring(start + 1);
        int bars = 0;
        for (int i = 0; i < rest.length(); i++) if (rest.charAt(i) == '|') bars++;
        return bars == 3 && rest.endsWith("|ContainerType|");
    }

    /** Without copying the path: this runs for every text YouTube Music builds. */
    private static boolean startsWith(CharSequence text, String prefix) {
        if (text.length() < prefix.length()) return false;
        for (int i = 0; i < prefix.length(); i++) {
            if (text.charAt(i) != prefix.charAt(i)) return false;
        }
        return true;
    }

    private static CharSequence path(Object context) throws IllegalAccessException {
        java.lang.reflect.Field field = pathField;
        if (field == null) {
            if (pathFieldSearched) return null;
            for (java.lang.reflect.Field f : context.getClass().getDeclaredFields()) {
                if (f.getType() == StringBuilder.class) {
                    f.setAccessible(true);
                    field = f;
                    break;
                }
            }
            pathField = field;
            pathFieldSearched = true;
            if (field == null) return null;
        }
        return (CharSequence) field.get(context);
    }

    // endregion

    // region Times

    /**
     * Called by the patch each time YouTube Music sets up one of the time bar's text paints
     * (elapsed and total time): scales the size it gave to the chosen one.
     */
    public static void timeTextPaint(Paint paint) {
        try {
            if (!isIncluded() || paint == null) return;
            float base = paint.getTextSize();
            timePaints.put(paint, base);
            paint.setTextSize(base * timeScale());
        } catch (Throwable t) {
            Log.e(YouTubeMusicHooks.TAG, "Player times", t);
        }
    }

    private static float timeScale() {
        int size = Settings.timeSize();
        return size >= 0 && size < TIME_SCALES.length ? TIME_SCALES[size] : 1f;
    }

    private static void refreshTimes(Activity activity) {
        float scale = timeScale();
        for (Map.Entry<Paint, Float> entry : timePaints.entrySet()) {
            Paint paint = entry.getKey();
            if (paint != null) paint.setTextSize(entry.getValue() * scale);
        }
        View bar = find(activity.getWindow().getDecorView(), timeBarId);
        if (bar != null) {
            bar.requestLayout();
            bar.invalidate();
        }
    }

    // endregion

    // region Mix

    /**
     * Called by the patch with every touch on the main layout (the player and the pages under
     * it), before YouTube Music handles it: notes a tap on the buttons under the song.
     */
    public static void onPlayerTouch(MotionEvent event) {
        try {
            if (!isIncluded() || event == null) return;
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                actionTapDown = inActionBar(event);
                // Any other touch ends the guard: a swipe down or the collapse button closes the
                // player as usual.
                if (!actionTapDown) lastActionTap = 0;
            } else if (action == MotionEvent.ACTION_UP && actionTapDown) {
                actionTapDown = false;
                if (inActionBar(event)) lastActionTap = SystemClock.uptimeMillis();
            } else if (action == MotionEvent.ACTION_CANCEL) {
                actionTapDown = false;
            }
        } catch (Throwable t) {
            Log.e(YouTubeMusicHooks.TAG, "Player tweaks touch", t);
        }
    }

    private static boolean inActionBar(MotionEvent event) {
        View bar = actionBar.get();
        if (bar == null || !bar.isShown() || bar.getWidth() == 0) return false;
        bar.getLocationOnScreen(location);
        hit.set(location[0], location[1], location[0] + bar.getWidth(), location[1] + bar.getHeight());
        return hit.contains((int) event.getRawX(), (int) event.getRawY());
    }

    /**
     * Called by the patch when YouTube Music moves the player to a new state (open, mini player,
     * closed...). Returns false to keep it where it is: YouTube Music minimizes the player right
     * after a mix is started from its button, which isn't what the button is for.
     */
    public static boolean allowPlayerState(Object state) {
        try {
            if (!isIncluded() || !(state instanceof Enum)) return true;
            String name = ((Enum<?>) state).name();
            if ("MINIMIZED".equals(name) && Settings.keepPlayerOnMix() && lastActionTap != 0
                    && SystemClock.uptimeMillis() - lastActionTap <= MIX_GUARD_MS) {
                Log.i(YouTubeMusicHooks.TAG, "Kept the player open after a button under the song");
                return false;
            }
            playerState = name;
            return true;
        } catch (Throwable t) {
            Log.e(YouTubeMusicHooks.TAG, "Player state", t);
            return true;
        }
    }

    // endregion
}
