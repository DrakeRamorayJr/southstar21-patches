package app.southstar21.extension.instagram.liquidglass;

import app.southstar21.extension.instagram.Health;
import app.southstar21.extension.instagram.compat.Yields;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Application;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.RecordingCanvas;
import android.graphics.Rect;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewTreeObserver;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.WeakHashMap;

/**
 * Liquid Glass for a chat: the top bar (back, avatar, name, call buttons) and the message bar
 * become glass, and the messages scroll on underneath them.
 * <p>
 * Chats open in Instagram's ModalActivity, so every modal activity is watched as it comes up,
 * besides the main one. A pre-draw listener on the window looks for the chat's views (a few times
 * a second while there are none) and, when Glass chats is on, a {@link Session} takes over.
 * <p>
 * In a chat the header (direct_thread_header) sits above direct_thread_content_below_action_bar,
 * which Instagram places under it with a top margin. The session takes that margin away so the
 * content starts at the header's top, removes the bottom margins that keep the list short of the
 * composer's bottom, and pads the list (clipToPadding off on the list only) by what it gained, so
 * the first and last message still clear the bars. The header is lifted over the content with
 * translationZ, and a full screen overlay (the long press menu) over the header while it's up. The bars'
 * backgrounds become {@link Glass}. Nothing else moves: the composer and the keyboard work as
 * Instagram made them. Everything changed is put back when the chat closes or the setting is off.
 * <p>
 * The glass is a tint with a rim and a sheen (Lightweight), or, with Blur messages on, also a
 * blur of the messages behind it, recorded again only when the messages under the bars moved.
 */
final class ChatGlass {
    /** Glass chats in Health: also reported when a chat comes in Instagram's newer layout, which it can't style yet. */
    private static final Health.Feature FEATURE = Health.feature("Liquid Glass", "Glass chats");
    private static final long LOOK_MS = 200;
    /** Layout corrections in a row before giving up and leaving the chat alone. */
    private static final int MAX_CORRECTIONS = 8;
    /** Times Instagram may reset the list's padding in a row before the chat is left alone. */
    private static final int MAX_PADDING_FIGHTS = 12;
    /** Full blur: how often changes inside the rows (a GIF, typing dots) are recorded again at most. */
    private static final long ROW_REDRAW_MS = 500;
    /** Times a short thread goes back to running under the header for a new row, before it stays put. */
    private static final int MAX_SHORT_FLIPS = 8;
    /** Frames held back after a flip at most, while the list is still settling into it. */
    private static final int MAX_FLIP_FRAMES = 6;
    /** How far a stretched short thread's first row may start above Instagram's own top padding. */
    private static final float STRETCH_SLACK_DP = 16f;
    /** Most space a row's spacing leaves under the newest row when the list sits at its end. */
    private static final float ROW_GAP_DP = 32f;

    private static final WeakHashMap<Activity, Boolean> watched = new WeakHashMap<>();
    private static boolean hooked;
    private static String mainName;
    private static String lastNote;

    private ChatGlass() {
    }

    /**
     * Called from the main activity, whatever the settings: registers once for the activities
     * chats open in, and watches the main one when Glass chats is on. Each resume checks the
     * setting again, so switching it on later works too. Safe to call repeatedly.
     */
    static void watch(Activity activity) {
        mainName = activity.getClass().getName();
        if (!hooked) {
            hooked = true;
            activity.getApplication().registerActivityLifecycleCallbacks(new Hosts());
        }
        if (on()) watchWindow(activity);
    }

    private static void watchWindow(Activity activity) {
        if (watched.containsKey(activity)) return;
        watched.put(activity, Boolean.TRUE);
        View decor = activity.getWindow().getDecorView();
        decor.getViewTreeObserver().addOnPreDrawListener(new Watcher(activity, decor));
    }

    /** ModalActivity and its transparent kinds, where Instagram opens a chat. */
    private static boolean hostsChats(Activity activity) {
        String name = activity.getClass().getName();
        return name.startsWith("com.instagram.") && name.endsWith("ModalActivity");
    }

    /** Logs a line once, not again until a different one comes. */
    private static void note(String text) {
        if (text.equals(lastNote)) return;
        lastNote = text;
        Log.i(LiquidGlassNavBarPatch.TAG, text);
    }

    private static final class Hosts implements Application.ActivityLifecycleCallbacks {
        @Override
        public void onActivityResumed(Activity activity) {
            try {
                // Off, the chat screen isn't watched at all; it's picked up on the next resume.
                if (watched.containsKey(activity) || !on()) return;
                if (!hostsChats(activity) && !activity.getClass().getName().equals(mainName)) return;
                watchWindow(activity);
                note("Chat glass: watching " + activity.getClass().getSimpleName());
            } catch (Throwable t) {
                Log.e(LiquidGlassNavBarPatch.TAG, "Chat glass couldn't watch an activity", t);
            }
        }

        @Override
        public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
        }

        @Override
        public void onActivityStarted(Activity activity) {
        }

        @Override
        public void onActivityPaused(Activity activity) {
        }

        @Override
        public void onActivityStopped(Activity activity) {
        }

        @Override
        public void onActivitySaveInstanceState(Activity activity, Bundle outState) {
        }

        @Override
        public void onActivityDestroyed(Activity activity) {
        }
    }

    private static int id(Resources res, String pkg, String name) {
        int id = res.getIdentifier(name, "id", "com.instagram.android");
        return id != 0 ? id : res.getIdentifier(name, "id", pkg);
    }

    private static boolean on() {
        return LiquidGlassNavBarPatch.effect(LiquidGlassNavBarPatch.GLASS_CHATS)
                && !Yields.yields(Yields.Part.GLASS_CHATS);
    }

    private static boolean full() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !Glass.broken
                && LiquidGlassNavBarPatch.effect(LiquidGlassNavBarPatch.CHATS_BLUR);
    }

    private static final class Watcher implements ViewTreeObserver.OnPreDrawListener {
        private final Activity activity;
        private final View decor;
        private final int list, header, blurView, composerBlur, background, loadMore, composeList;
        private final int[] composers;
        private final Runnable lookLater = this::lookLater;
        private Session session;
        private long lookAt;
        private boolean failed, pending;

        Watcher(Activity activity, View decor) {
            this.activity = activity;
            this.decor = decor;
            Resources res = activity.getResources();
            String pkg = activity.getPackageName();
            list = id(res, pkg, "message_list");
            composeList = id(res, pkg, "direct_thread_lazy_column_host");
            header = id(res, pkg, "direct_thread_header");
            blurView = id(res, pkg, "thread_action_bar_background_blur");
            composerBlur = id(res, pkg, "blurred_background");
            background = id(res, pkg, "thread_background_view_container");
            loadMore = id(res, pkg, "row_load_more_button");
            composers = new int[]{id(res, pkg, "row_thread_composer_container"),
                    id(res, pkg, "row_thread_composer_bottom_container")};
        }

        @Override
        public boolean onPreDraw() {
            if (failed) return true;
            try {
                return frame();
            } catch (Throwable t) {
                fail(t);
                return true;
            }
        }

        private void fail(Throwable t) {
            failed = true;
            decor.getViewTreeObserver().removeOnPreDrawListener(this);
            decor.removeCallbacks(lookLater);
            Log.e(LiquidGlassNavBarPatch.TAG, "Chat glass failed, the chat is left as Instagram draws it", t);
            Health.report(FEATURE, t);
            endQuietly();
        }

        private void endQuietly() {
            Session s = session;
            session = null;
            if (s == null) return;
            try {
                s.end();
                note("Chat glass off");
            } catch (Throwable ignored) {
                // Already failing: leave the screen as it is.
            }
        }

        /** @return false to have the frame drawn again after a layout change */
        private boolean frame() {
            if (session != null) {
                if (!on() || !session.alive()) {
                    endQuietly();
                    return false;
                }
                int r = session.frame();
                if (r < 0) {
                    // Couldn't be settled: back to Instagram's layout, and no new try for this window.
                    failed = true;
                    decor.getViewTreeObserver().removeOnPreDrawListener(this);
                    endQuietly();
                    return false;
                }
                return r == 0;
            }
            long wait = LOOK_MS - (SystemClock.uptimeMillis() - lookAt);
            if (wait > 0) {
                // The screen may go still before the next frame: look once more when it has.
                if (!pending) {
                    pending = true;
                    decor.postDelayed(lookLater, wait);
                }
                return true;
            }
            if (!look()) return true;
            session.frame();
            return false;
        }

        private void lookLater() {
            pending = false;
            if (failed || session != null) return;
            try {
                // Started outside a frame: its layout request brings the next one.
                look();
            } catch (Throwable t) {
                fail(t);
            }
        }

        /**
         * Some accounts get Instagram's newer chat screen, whose messages are a Compose list
         * (direct_thread_lazy_column_host) instead of message_list. Glass chats can't style it yet,
         * so it says so in Health the first time one shows up, instead of doing nothing quietly.
         */
        private void noteNewLayout() {
            if (composeList == 0 || Health.isBroken(FEATURE)) return;
            View c = decor.findViewById(composeList);
            View h = decor.findViewById(header);
            if (c != null && c.isShown() && c.getWidth() > 0 && h != null && h.isShown()) {
                Health.report(FEATURE, new UnsupportedOperationException(
                        "This chat uses the newer Instagram chat screen, which Glass chats does not support yet"));
            }
        }

        /** Looks for a chat on screen and starts a session on it. @return whether one started */
        private boolean look() {
            lookAt = SystemClock.uptimeMillis();
            if (list == 0 || header == 0 || !on()) return false;
            View l = decor.findViewById(list);
            if (!(l instanceof ViewGroup) || !l.isShown() || l.getWidth() == 0) {
                noteNewLayout();
                return false;
            }
            View h = decor.findViewById(header);
            if (h == null || !h.isShown() || h.getHeight() == 0) return false;
            View c = null;
            for (int id : composers) {
                if (id == 0) continue;
                View v = decor.findViewById(id);
                if (v != null && v.isShown() && v.getHeight() > 0) {
                    c = v;
                    break;
                }
            }
            if (c == null) return false;
            Session s = Session.create(activity, (ViewGroup) l, h, c, blurView, composerBlur, background, loadMore);
            if (s == null) return false;
            session = s;
            return true;
        }
    }

    /** What was changed on one view, to put back. */
    private static final class Saved {
        final View view;
        Drawable background;
        ViewOutlineProvider outline;
        float translationZ, alpha;
        boolean clipToPadding;
        boolean changedBackground, changedZ, changedAlpha, changedClip, changedOutline;

        Saved(View view) {
            this.view = view;
        }

        void restore() {
            if (changedBackground) view.setBackground(background);
            if (changedZ) view.setTranslationZ(translationZ);
            if (changedOutline) view.setOutlineProvider(outline);
            if (changedAlpha) view.setAlpha(alpha);
            if (changedClip && view instanceof ViewGroup) ((ViewGroup) view).setClipToPadding(clipToPadding);
        }
    }

    /**
     * One margin (top or bottom) of one view. Instagram sets some of these itself, so a value
     * that isn't the one set here is taken as Instagram's new one and worked from.
     */
    private static final class Edge {
        final View view;
        final boolean top;
        int base, set;
        /** For pushed views: where it was before the last push, and whether pushing does nothing. */
        int movedFrom = Integer.MIN_VALUE;
        boolean stuck;

        Edge(View view, boolean top) {
            this.view = view;
            this.top = top;
            base = set = current();
        }

        int current() {
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) view.getLayoutParams();
            return top ? lp.topMargin : lp.bottomMargin;
        }

        void sync() {
            int c = current();
            if (c != set) base = set = c;
        }

        /** @return whether it changed */
        boolean apply(int m) {
            set = m;
            if (m == current()) return false;
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) view.getLayoutParams();
            if (top) lp.topMargin = m;
            else lp.bottomMargin = m;
            view.setLayoutParams(lp);
            return true;
        }

        void restore() {
            // Changed by Instagram since: that's its value now.
            if (current() == set) apply(base);
        }

        static boolean fits(View v) {
            return v.getLayoutParams() instanceof ViewGroup.MarginLayoutParams;
        }
    }

    private static final class Session {
        private final ViewGroup list;
        private final View topBar, bottomBar, topBranch, bottomBranch, topHolder, bottomHolder;
        private final View blurView, composerBlur, backdropView;
        /** The row that starts a thread (older messages load there), present once its oldest end is laid out. */
        private final int loadMoreId;
        private final float density;
        private final Glass topGlass, bottomGlass;
        private final ArrayList<Saved> saved = new ArrayList<>();
        /** The header's place: the holder's top margin. */
        private final Edge topEdge;
        /** Bottom margins from the list up to its holder, taken away so the list reaches the composer's bottom. */
        private final ArrayList<Edge> bottomEdges = new ArrayList<>();
        /** Top margins added to things that would sit under the header (a pinned message, a banner). */
        private final ArrayList<Edge> pushed = new ArrayList<>();
        private final int[] a = new int[2], b = new int[2];
        private final int startOverlap;
        private int igPadTop, igPadBottom, padTop = -1, padBottom = -1;
        private int corrections, paddingFights, settled;
        private boolean full;
        private long signature;
        /** Full blur: when the glass was last recorded, and whether a last record is on its way. */
        private long recordedAt;
        private boolean recordPosted;
        private final Runnable recordLater = this::recordLater;
        /** Height and child count of each bar when its fills were last cleared. */
        private int topFills, bottomFills;
        private int night;
        /**
         * A thread too short to scroll: Instagram stretches its first row to fill the list, from
         * a height that leaves out the top padding, so running under the header only pushed that
         * row up under it. Such a thread keeps the header's place until its row count changes,
         * it can scroll down or its start is no longer laid out.
         */
        private boolean shortThread;
        /** Rows when it went short, -1 until they were counted with nothing animating. */
        private int shortRows, shortFlips, scrollFlips;
        /** After a flip: frames left to hold back, and the rows' places in the last one. */
        private int flipWait;
        private long flipSig;
        /** A full screen overlay (the long press menu) raised over the header while it shows. */
        private View raisedOverlay;
        private boolean overlaySeen;

        private Session(ViewGroup list, View topBar, View bottomBar, View topBranch, View bottomBranch,
                        View topHolder, View bottomHolder, View blurView, View composerBlur,
                        View backdropView, int loadMoreId, float density, boolean topDark, boolean bottomDark) {
            this.list = list;
            this.topBar = topBar;
            this.bottomBar = bottomBar;
            this.topBranch = topBranch;
            this.bottomBranch = bottomBranch;
            this.topHolder = topHolder;
            this.bottomHolder = bottomHolder;
            this.blurView = blurView;
            this.composerBlur = composerBlur;
            this.backdropView = backdropView;
            this.loadMoreId = loadMoreId;
            this.density = density;
            topGlass = new Glass(topBar, list, backdropView, true, density, topDark);
            bottomGlass = new Glass(bottomBar, list, backdropView, false, density, bottomDark);
            topEdge = new Edge(topHolder, true);
            for (View v = list; ; v = (View) v.getParent()) {
                if (Edge.fits(v)) bottomEdges.add(new Edge(v, false));
                if (v == bottomHolder || !(v.getParent() instanceof View)) break;
            }
            topBar.getLocationInWindow(b);
            list.getLocationInWindow(a);
            // Instagram's own overlap, if any, is its to pad for.
            startOverlap = Math.max(0, b[1] + topBar.getHeight() - a[1]);
        }

        /** Null when the screen isn't laid out the way this expects. */
        static Session create(Activity activity, ViewGroup list, View header, View composer, int blurId,
                              int composerBlurId, int backgroundId, int loadMoreId) {
            View decor = activity.getWindow().getDecorView();
            int screenW = decor.getWidth();
            int screenH = decor.getHeight();
            if (screenW == 0 || screenH == 0) return null;
            HashSet<View> up = new HashSet<>();
            for (Object p = list; p instanceof View; p = ((View) p).getParent()) up.add((View) p);
            View topBranch = branch(up, header);
            View bottomBranch = branch(up, composer);
            if (topBranch == null || bottomBranch == null) {
                note("Chat glass: the bars and the list share no parent");
                return null;
            }
            // Where the list's own branch leaves the shared parent.
            View topHolder = listBranch(up, topBranch);
            View bottomHolder = listBranch(up, bottomBranch);
            if (topHolder == null || bottomHolder == null || topHolder == topBranch
                    || bottomHolder == bottomBranch || !Edge.fits(topHolder)) {
                note("Chat glass: the chat isn't laid out as expected");
                return null;
            }
            View topBar = barOf(header, topBranch, screenW, screenH);
            // The whole composer block (reply bar, banners and the field), when it's a bar.
            View bottomBar = bottomBranch.getWidth() >= screenW * 0.95f && bottomBranch.getHeight() <= screenH * 0.35f
                    ? bottomBranch : barOf(composer, bottomBranch, screenW, screenH);
            View blur = blurId != 0 ? decor.findViewById(blurId) : null;
            View composerBlur = composerBlurId != 0 ? bottomBar.findViewById(composerBlurId) : null;
            View backdrop = backgroundId != 0 ? decor.findViewById(backgroundId) : null;
            if (backdrop != null && (up.contains(backdrop) || isAncestor(backdrop, topBar)
                    || isAncestor(backdrop, bottomBar))) backdrop = null;
            boolean dark = readDark(activity.getResources(), null, topBar, bottomBar);
            float density = activity.getResources().getDisplayMetrics().density;
            boolean topDark = textDark(topBar, dark);
            // Each chat tries the blur again: a drawing that failed once in another chat mustn't
            // leave Blur messages off for good while its switch shows on.
            Glass.broken = false;
            Session s = new Session(list, topBar, bottomBar, topBranch, bottomBranch, topHolder, bottomHolder,
                    blur, composerBlur, backdrop, loadMoreId, density, topDark, textDark(bottomBar, topDark));
            s.start();
            note("Chat glass on (" + (s.full ? "blur" : "lightweight") + ")");
            return s;
        }

        private static boolean isAncestor(View ancestor, View v) {
            for (Object p = v; p instanceof View; p = ((View) p).getParent()) if (p == ancestor) return true;
            return false;
        }

        /** The ancestor of {@code v} (or v) whose parent is on the list's path, or null. */
        private static View branch(HashSet<View> up, View v) {
            View cur = v;
            while (cur != null && !up.contains(cur)) {
                Object p = cur.getParent();
                cur = p instanceof View ? (View) p : null;
            }
            // cur is the shared parent; the branch is the child just below it.
            if (cur == null || cur == v) return null;
            View child = v;
            while (child.getParent() != cur) child = (View) child.getParent();
            return child;
        }

        /** The view on the list's path that is a sibling of {@code other}. */
        private static View listBranch(HashSet<View> up, View other) {
            Object parent = other.getParent();
            if (!(parent instanceof ViewGroup)) return null;
            ViewGroup g = (ViewGroup) parent;
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (up.contains(c)) return c;
            }
            return null;
        }

        /**
         * The bar to draw the glass on: the view or its ancestors up to the branch, taken as soon
         * as it spans the screen's width (the title alone is narrower), as long as it's no tall panel.
         */
        private static View barOf(View v, View branch, int screenW, int screenH) {
            View cur = v;
            while (cur != branch && cur.getWidth() < screenW * 0.95f && cur.getParent() instanceof View) {
                cur = (View) cur.getParent();
            }
            if (cur.getHeight() > screenH * 0.35f) return v;
            return cur;
        }

        /** @param session when the glass is on: the bars' own backgrounds are the ones it replaced */
        private static boolean readDark(Resources res, Session session, View... bars) {
            for (View v : bars) {
                for (Object p = v; p instanceof View; p = ((View) p).getParent()) {
                    Drawable d = session != null ? session.backgroundOf((View) p) : ((View) p).getBackground();
                    if (d instanceof ColorDrawable) {
                        int c = ((ColorDrawable) d).getColor();
                        if (Color.alpha(c) > 0xA0) {
                            double l = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255;
                            return l < 0.4;
                        }
                    }
                }
            }
            int mode = res.getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            return mode == Configuration.UI_MODE_NIGHT_YES;
        }

        /** Instagram's background for {@code v}, under the glass if there is one. */
        private Drawable backgroundOf(View v) {
            for (Saved s : saved) if (s.view == v && s.changedBackground) return s.background;
            return v.getBackground();
        }

        /** Dark mode switched without the chat being opened again: the glass follows. */
        private void rereadDark() {
            boolean dark = readDark(list.getResources(), this, topBar, bottomBar);
            boolean topDark = textDark(topBar, dark);
            topGlass.setDark(topDark);
            bottomGlass.setDark(textDark(bottomBar, topDark));
        }

        /**
         * Dark glass under light text: a chat theme can give the bars light text in light mode
         * (or the other way round), and the glass has to keep it readable.
         */
        private static boolean textDark(View bar, boolean fallback) {
            TextView t = firstText(bar, 0);
            if (t == null) return fallback;
            int c = t.getCurrentTextColor();
            if (Color.alpha(c) < 0x60) return fallback;
            double l = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255;
            if (l > 0.6) return true;
            if (l < 0.4) return false;
            return fallback;
        }

        private static TextView firstText(View v, int depth) {
            if (v.getVisibility() != View.VISIBLE) return null;
            // The message field counts empty too: its text color is set all the same.
            if (v instanceof EditText || v instanceof TextView && ((TextView) v).length() > 0) return (TextView) v;
            if (!(v instanceof ViewGroup) || depth > 6) return null;
            ViewGroup g = (ViewGroup) v;
            for (int i = 0, n = g.getChildCount(); i < n; i++) {
                TextView t = firstText(g.getChildAt(i), depth + 1);
                if (t != null) return t;
            }
            return null;
        }

        private Saved save(View v) {
            for (Saved s : saved) if (s.view == v) return s;
            Saved s = new Saved(v);
            s.background = v.getBackground();
            s.translationZ = v.getTranslationZ();
            s.alpha = v.getAlpha();
            s.outline = v.getOutlineProvider();
            if (v instanceof ViewGroup) s.clipToPadding = ((ViewGroup) v).getClipToPadding();
            saved.add(s);
            return s;
        }

        private void start() {
            Saved l = save(list);
            l.changedClip = true;
            // Only the list's own clip: the messages are drawn into its padding, under the bars.
            list.setClipToPadding(false);
            install(topBar, topGlass);
            install(bottomBar, bottomGlass);
            topFills = fillsKey(topBar);
            bottomFills = fillsKey(bottomBar);
            night = list.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            hide(blurView);
            hide(composerBlur);
            full = full();
            topGlass.setFull(full);
            bottomGlass.setFull(full);
            list.requestLayout();
        }

        private void install(View bar, Glass glass) {
            Saved s = save(bar);
            s.changedBackground = true;
            bar.setBackground(glass);
            clearFills(bar, bar.getWidth(), 0);
        }

        private static int fillsKey(View bar) {
            return bar.getHeight() * 31 + (bar instanceof ViewGroup ? ((ViewGroup) bar).getChildCount() : 0);
        }

        /** Solid full width fills inside a bar (the composer's rows) would cover the glass. */
        private void clearFills(View v, int width, int depth) {
            if (!(v instanceof ViewGroup) || depth >= 3) return;
            ViewGroup g = (ViewGroup) v;
            for (int i = 0, n = g.getChildCount(); i < n; i++) {
                View c = g.getChildAt(i);
                if (c.getVisibility() != View.VISIBLE || c.getWidth() < width * 0.95f) continue;
                Drawable d = c.getBackground();
                if (d instanceof ColorDrawable && Color.alpha(((ColorDrawable) d).getColor()) > 0) {
                    Saved s = save(c);
                    // Set again by Instagram since the last time: that one is what goes back.
                    s.background = d;
                    s.changedBackground = true;
                    c.setBackground(null);
                }
                clearFills(c, width, depth + 1);
            }
        }

        /** Instagram's own blur images behind the bars, used with some chat themes. */
        private void hide(View v) {
            if (v == null || !v.isAttachedToWindow() || v.getAlpha() == 0f) return;
            Saved s = save(v);
            s.changedAlpha = true;
            v.setAlpha(0f);
        }

        boolean alive() {
            return list.isAttachedToWindow() && list.isShown() && topBar.isAttachedToWindow()
                    && bottomBar.isAttachedToWindow() && topBar.isShown();
        }

        /** @return 0 when settled, 1 when the layout changed (the frame is drawn again), -1 when it can't be settled */
        int frame() {
            if (!alive()) return 0;
            hide(blurView);
            hide(composerBlur);
            // A bar that got its background back (a theme change) likely got its rows' fills back too.
            boolean refill = keep(topBar, topGlass) | keep(bottomBar, bottomGlass);
            int n = list.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            if (n != night) {
                night = n;
                rereadDark();
                refill = true;
            }
            // Rows that come later (a reply bar, the edit bar, a banner) bring their own fills.
            int k = fillsKey(topBar);
            if (k != topFills || refill) {
                topFills = k;
                clearFills(topBar, topBar.getWidth(), 0);
            }
            k = fillsKey(bottomBar);
            if (k != bottomFills || refill) {
                bottomFills = k;
                clearFills(bottomBar, bottomBar.getWidth(), 0);
            }
            boolean f = full();
            if (f != full) {
                full = f;
                topGlass.setFull(f);
                bottomGlass.setFull(f);
            }
            overlaySeen = false;
            lift(topBranch, topHolder);
            lift(bottomBranch, bottomHolder);
            if (!overlaySeen) lowerOverlay();
            int layout = settle();
            if (layout < 0) return -1;
            if (layout > 0) return 1;
            if (full) watchContent();
            return 0;
        }

        /**
         * Instagram may set a bar's background again (a theme change): the glass goes back on.
         * @return whether it did
         */
        private boolean keep(View bar, Glass glass) {
            Drawable d = bar.getBackground();
            if (d == glass) return false;
            save(bar).background = d;
            bar.setBackground(glass);
            return true;
        }

        /**
         * A bar that comes before the list's branch in its parent is drawn under it, and the list
         * now reaches behind the bar: translationZ puts the bar on top. A full screen overlay
         * further up (the long press menu) is raised over the bar while it shows.
         */
        private void lift(View branch, View holder) {
            ViewGroup parent = (ViewGroup) holder.getParent();
            int hi = parent.indexOfChild(holder);
            if (parent.indexOfChild(branch) > hi) return;
            Saved s = save(branch);
            float want = Math.max(s.translationZ, holder.getZ() + 1f - branch.getElevation());
            if (branch.getTranslationZ() != want) {
                s.changedZ = true;
                branch.setTranslationZ(want);
                if (!s.changedOutline && !branch.getClipToOutline()) {
                    // Raised, it would cast a shadow: the glass's outline is see-through, anything else casts none.
                    s.changedOutline = true;
                    branch.setOutlineProvider(branch == topBar || branch == bottomBar
                            ? ViewOutlineProvider.BACKGROUND : null);
                }
            }
            View overlay = overlayAbove(parent, hi, branch);
            if (overlay != null) raiseOverlay(overlay, branch.getZ());
        }

        private static View overlayAbove(ViewGroup parent, int from, View skip) {
            int tall = parent.getHeight() / 2;
            for (int i = from + 1, n = parent.getChildCount(); i < n; i++) {
                View c = parent.getChildAt(i);
                if (c == skip || c.getVisibility() != View.VISIBLE || c.getAlpha() == 0f
                        || c.getHeight() < tall) continue;
                if (!(c instanceof ViewGroup)) return c;
                ViewGroup g = (ViewGroup) c;
                for (int j = 0, m = g.getChildCount(); j < m; j++) {
                    if (g.getChildAt(j).getVisibility() == View.VISIBLE) return c;
                }
            }
            return null;
        }

        /** Puts the overlay above a raised bar, without a shadow. */
        private void raiseOverlay(View overlay, float barZ) {
            if (raisedOverlay != null && raisedOverlay != overlay) lowerOverlay();
            overlaySeen = true;
            raisedOverlay = overlay;
            Saved s = save(overlay);
            float want = Math.max(s.translationZ, barZ + 1f - overlay.getElevation());
            if (overlay.getTranslationZ() >= want) return;
            s.changedZ = true;
            overlay.setTranslationZ(want);
            if (!s.changedOutline) {
                s.changedOutline = true;
                overlay.setOutlineProvider(null);
            }
        }

        /** The overlay went away: back to its own Z and outline. */
        private void lowerOverlay() {
            View v = raisedOverlay;
            raisedOverlay = null;
            if (v == null) return;
            for (Saved s : saved) {
                if (s.view != v) continue;
                if (s.changedZ) v.setTranslationZ(s.translationZ);
                if (s.changedOutline) v.setOutlineProvider(s.outline);
                s.changedZ = false;
                s.changedOutline = false;
            }
        }

        /** Margins and padding so the list runs under both bars. @return 1 if the layout changed, -1 to give up */
        private int settle() {
            boolean changed = false;
            topBar.getLocationInWindow(b);
            int barTop = b[1], barBottom = b[1] + topBar.getHeight();

            if (shortThread && list.getChildCount() > 0 && !list.isLayoutRequested()) {
                // Rows are only counted when none is animating: a removed or changed row stays a
                // child for a while, which would read as a new row twice.
                boolean still = !rowsMoving();
                if (still && shortRows < 0) shortRows = list.getChildCount();
                if (!holdsOldestEnd()) {
                    // Grown long: its start isn't laid out any more. Back under the header for good,
                    // so a later short spell (a cleared chat) starts the counts again.
                    shortThread = false;
                    shortFlips = 0;
                    scrollFlips = 0;
                    startFlip();
                } else {
                    // Up doesn't count: the stretched row reads as room to scroll up (see stretchedUnderHeader).
                    boolean scrolls = list.canScrollVertically(1);
                    if (scrolls ? scrollFlips < MAX_SHORT_FLIPS
                            : still && list.getChildCount() != shortRows && shortFlips < MAX_SHORT_FLIPS) {
                        // It grew (or got a new row): try running under the header again.
                        if (scrolls) scrollFlips++;
                        else shortFlips++;
                        shortThread = false;
                        startFlip();
                    }
                }
            }

            // The content starts at the header's top instead of under it.
            topEdge.sync();
            if (shortThread) {
                changed |= topEdge.apply(topEdge.base);
            } else {
                topHolder.getLocationInWindow(a);
                int gap = a[1] - barTop;
                if (Math.abs(gap) > 1) {
                    changed |= topEdge.apply(Math.min(topEdge.base, topEdge.current() - gap));
                }
            }

            // The list reaches down to the composer's bottom.
            bottomBar.getLocationInWindow(b);
            int cBottom = b[1] + bottomBar.getHeight();
            list.getLocationInWindow(a);
            int gapB = cBottom - (a[1] + list.getHeight());
            int extraBottom = 0;
            for (Edge e : bottomEdges) {
                e.sync();
                int m = e.current();
                if (gapB > 1 && m > 0) {
                    int d = Math.min(m, gapB);
                    changed |= e.apply(m - d);
                    gapB -= d;
                }
                extraBottom += Math.max(0, e.base - e.set);
            }

            if (!changed) changed = pushBelow(barBottom);

            if (changed) {
                if (++corrections > MAX_CORRECTIONS) {
                    Log.w(LiquidGlassNavBarPatch.TAG, "Chat glass: the chat wouldn't settle, left as it was");
                    return -1;
                }
                settled = 0;
                return 1;
            }

            // Keep the first and last message clear of the bars, on top of Instagram's own padding.
            list.getLocationInWindow(a);
            int extraTop = shortThread ? 0 : Math.max(0, barBottom - a[1] - startOverlap);
            int curT = list.getPaddingTop(), curB = list.getPaddingBottom();
            boolean fight = false;
            if (curT != padTop) {
                fight |= padTop >= 0;
                igPadTop = curT;
            }
            if (curB != padBottom) {
                fight |= padBottom >= 0;
                igPadBottom = curB;
            }
            if (fight && ++paddingFights > MAX_PADDING_FIGHTS) {
                Log.w(LiquidGlassNavBarPatch.TAG, "Chat glass: the list's padding keeps changing, left as it was");
                return -1;
            }
            padTop = igPadTop + extraTop;
            padBottom = igPadBottom + extraBottom;
            if (padTop != curT || padBottom != curB) {
                settled = 0;
                boolean topMoved = padTop != curT;
                list.setPadding(list.getPaddingLeft(), padTop, list.getPaddingRight(), padBottom);
                // The list lays itself out again on the next frame. A new top (the start, a flip)
                // would show this one with the rows in their old places: it's skipped.
                return topMoved || flipWait > 0 ? 1 : 0;
            }
            if (!shortThread && extraTop > 0 && stretchedUnderHeader()) {
                // Back under the header: the stretched row then fills the same space as before.
                shortThread = true;
                shortRows = rowsMoving() ? -1 : list.getChildCount();
                topEdge.sync();
                topEdge.apply(topEdge.base);
                note("Chat glass: short thread, kept below the header");
                if (++corrections > MAX_CORRECTIONS) {
                    Log.w(LiquidGlassNavBarPatch.TAG, "Chat glass: the chat wouldn't settle, left as it was");
                    return -1;
                }
                settled = 0;
                startFlip();
                return 1;
            }
            if (!shortThread && (shortFlips | scrollFlips) != 0 && list.getChildCount() > 0
                    && !list.isLayoutRequested() && !holdsOldestEnd()) {
                // A long thread now: a later short spell (a cleared chat) starts the counts again.
                shortFlips = 0;
                scrollFlips = 0;
            }
            if (flipWait > 0) {
                // Instagram stretches the first row again after the list's size changed, which can
                // take a layout more: frames are held back until the rows stay put.
                long sig = rowsSig();
                boolean steady = sig == flipSig;
                flipSig = sig;
                if (!steady && --flipWait > 0) return 1;
                flipWait = 0;
            }
            // Moves that follow a settled layout (the keyboard, a growing text field) start the count again.
            if (settled < 3 && ++settled == 3) {
                corrections = 0;
                paddingFights = 0;
                // Instagram may have put a fill back without the bar's size changing.
                clearFills(topBar, topBar.getWidth(), 0);
                clearFills(bottomBar, bottomBar.getWidth(), 0);
            }
            return 0;
        }

        private void startFlip() {
            flipWait = MAX_FLIP_FRAMES;
            flipSig = Long.MIN_VALUE;
        }

        /** The rows' places, to tell when the list stopped moving after a flip. */
        private long rowsSig() {
            int n = list.getChildCount();
            long h = 17L * 31 + n;
            h = h * 31 + list.getHeight();
            h = h * 31 + list.getPaddingTop();
            // Relative to the first row, so rows that only scroll together read as still.
            int base = n > 0 ? list.getChildAt(0).getTop() : 0;
            for (int i = 0; i < n; i++) {
                View c = list.getChildAt(i);
                h = h * 31 + c.getTop() - base;
                h = h * 31 + c.getBottom() - base;
            }
            return h;
        }

        /** Whether a row is mid item animation (moving, fading in or out). */
        private boolean rowsMoving() {
            for (int i = 0, n = list.getChildCount(); i < n; i++) {
                View c = list.getChildAt(i);
                if (c.getTranslationY() != 0f || c.getTranslationX() != 0f || c.getAlpha() != 1f
                        || c.getAnimation() != null) return true;
            }
            return false;
        }

        /**
         * Whether the thread's oldest end is laid out: the load more row (a holder with the
         * button, which is gone when there's nothing older) sits there. A long thread at its
         * newest message never has it.
         */
        private boolean holdsOldestEnd() {
            if (loadMoreId == 0) return false;
            // Only in the top half: after a jump to an old message the row may sit at the newer end.
            int half = list.getHeight() / 2;
            for (int i = 0, n = list.getChildCount(); i < n; i++) {
                View c = list.getChildAt(i);
                boolean marker = c.getId() == loadMoreId || c instanceof ViewGroup
                        && ((ViewGroup) c).getChildCount() > 0 && ((ViewGroup) c).getChildAt(0).getId() == loadMoreId;
                if (marker && c.getTop() < half) return true;
            }
            return false;
        }

        /**
         * Whether the whole thread is laid out, can't scroll down and its topmost row starts
         * above the padding: a short thread whose first row Instagram stretched up under the
         * header. Only asked once the list is laid out with the padding set here.
         */
        private boolean stretchedUnderHeader() {
            int n = list.getChildCount();
            // The list counts the stretched row's part above the padding as room to scroll up,
            // so only scrolling down tells. Both ends laid out means it's no long thread.
            if (n == 0 || list.isLayoutRequested() || list.canScrollVertically(1) || !holdsOldestEnd()) {
                return false;
            }
            int top = Integer.MAX_VALUE, bottom = Integer.MIN_VALUE;
            for (int i = 0; i < n; i++) {
                View c = list.getChildAt(i);
                if (c.getVisibility() != View.VISIBLE) continue;
                top = Math.min(top, c.getTop());
                bottom = Math.max(bottom, c.getBottom());
            }
            if (top == Integer.MAX_VALUE) return false;
            // At its end the newest row's spacing reaches the list's content bottom, so the
            // thread's height with every row's spacing is from the top row down to there.
            int end = list.getHeight() - list.getPaddingBottom();
            int gapBelow = end - bottom;
            if (gapBelow < -1 || gapBelow > ROW_GAP_DP * density) return false;
            // It must fit below Instagram's own top padding; the stretched row runs a little past it.
            return top < list.getPaddingTop() - 1
                    && end - top <= end - igPadTop + STRETCH_SLACK_DP * density;
        }

        /**
         * Things Instagram keeps at the top of the list's area (a pinned message, a banner) would
         * now sit under the header: pushed down with a top margin. Full height overlays are left.
         * @return whether something moved
         */
        private boolean pushBelow(int barBottom) {
            boolean changed = false;
            int tall = list.getRootView().getHeight() / 2;
            View child = list;
            for (Object p = list.getParent(); p instanceof ViewGroup && child != topHolder;
                 child = (View) p, p = ((View) p).getParent()) {
                ViewGroup g = (ViewGroup) p;
                boolean column = g instanceof LinearLayout
                        && ((LinearLayout) g).getOrientation() == LinearLayout.VERTICAL;
                int ci = g.indexOfChild(child);
                for (int i = 0, n = g.getChildCount(); i < n; i++) {
                    View c = g.getChildAt(i);
                    if (c == child) {
                        if (column) break;
                        continue;
                    }
                    if (c.getVisibility() != View.VISIBLE || c.getHeight() == 0 || c.getHeight() > tall
                            || !Edge.fits(c)) continue;
                    // In a column only what comes before the list moves it; the rest follows anyway.
                    if (column && i > ci) break;
                    Edge e = pushedEdge(c);
                    if (e.stuck) {
                        if (column) break;
                        continue;
                    }
                    e.sync();
                    c.getLocationInWindow(a);
                    if (e.current() != e.base && a[1] == e.movedFrom) {
                        // Its layout doesn't follow the margin: leave it where Instagram puts it.
                        e.stuck = true;
                        changed |= e.apply(e.base);
                    } else {
                        int under = barBottom - a[1];
                        int m = under > 1 ? e.current() + under
                                : under < -1 && e.current() > e.base ? Math.max(e.base, e.current() + under)
                                : e.current();
                        if (m != e.current()) {
                            e.movedFrom = a[1];
                            changed |= e.apply(m);
                        }
                    }
                    if (column) break;
                }
            }
            return changed;
        }

        private Edge pushedEdge(View v) {
            for (Edge e : pushed) if (e.view == v) return e;
            Edge e = new Edge(v, true);
            pushed.add(e);
            return e;
        }

        /**
         * Full blur: the glass shows what's behind the bars, so it's recorded again when that
         * moved: a scroll, a new message, the keyboard pushing the composer. A fingerprint of the
         * visible rows and the bars' places, a few numbers per frame. What changes inside a row
         * (a GIF, typing dots, an image loading) or in the chat theme's background (an animated
         * or video theme) only marks the list or the background dirty: that is recorded at most
         * every {@link #ROW_REDRAW_MS}, with one last record once it stops.
         */
        private void watchContent() {
            long h = 17;
            int n = list.getChildCount();
            h = h * 31 + n;
            h = h * 31 + list.getHeight();
            for (int i = 0; i < n; i++) {
                View c = list.getChildAt(i);
                h = h * 31 + c.getTop();
                h = h * 31 + c.getBottom();
                h = h * 31 + Float.floatToIntBits(c.getTranslationY());
                h = h * 31 + Float.floatToIntBits(c.getAlpha());
            }
            topBar.getLocationInWindow(a);
            bottomBar.getLocationInWindow(b);
            h = h * 31 + a[1];
            h = h * 31 + b[1];
            h = h * 31 + topBar.getHeight();
            h = h * 31 + bottomBar.getHeight();
            long now = SystemClock.uptimeMillis();
            if (h != signature) {
                signature = h;
                record(now);
                return;
            }
            // Asked before the frame is drawn: something in the list or the background was
            // invalidated since the last one.
            if (!list.isDirty() && !(backdropView != null && backdropView.isShown() && backdropView.isDirty())) return;
            long wait = ROW_REDRAW_MS - (now - recordedAt);
            if (wait <= 0) {
                record(now);
            } else if (!recordPosted) {
                recordPosted = true;
                list.postDelayed(recordLater, wait);
            }
        }

        private void record(long now) {
            recordedAt = now;
            topGlass.markDirty();
            bottomGlass.markDirty();
            topBar.invalidate();
            bottomBar.invalidate();
        }

        private void recordLater() {
            recordPosted = false;
            try {
                if (full && alive()) record(SystemClock.uptimeMillis());
            } catch (Throwable ignored) {
                // The next scroll records it anyway.
            }
        }

        void end() {
            list.removeCallbacks(recordLater);
            recordPosted = false;
            // Instagram's latest padding, without what was added here. A side Instagram set
            // again since is its own and stays.
            if (padTop >= 0) {
                int t = list.getPaddingTop(), bt = list.getPaddingBottom();
                int nt = t == padTop ? igPadTop : t;
                int nb = bt == padBottom ? igPadBottom : bt;
                if (nt != t || nb != bt) list.setPadding(list.getPaddingLeft(), nt, list.getPaddingRight(), nb);
            }
            topEdge.restore();
            for (Edge e : bottomEdges) e.restore();
            for (Edge e : pushed) e.restore();
            for (Saved s : saved) {
                // A bar's background may have been replaced by Instagram since: leave that one.
                if (s.changedBackground && (s.view == topBar || s.view == bottomBar)
                        && s.view.getBackground() != (s.view == topBar ? topGlass : bottomGlass)) {
                    s.changedBackground = false;
                }
                // A cleared fill Instagram has since replaced: keep Instagram's.
                if (s.changedBackground && s.view != topBar && s.view != bottomBar
                        && s.view.getBackground() != null) {
                    s.changedBackground = false;
                }
                s.restore();
            }
            saved.clear();
            topGlass.release();
            bottomGlass.release();
            list.requestLayout();
        }
    }

    /**
     * The glass behind one bar. Lightweight it is a tint with a sheen and a rim, drawn like any
     * background. With blur, the messages under the bar are recorded at reduced size, blurred, and
     * the finished glass kept in a node that draws as it is until {@link #markDirty()}.
     */
    @SuppressLint("NewApi")
    private static final class Glass extends Drawable {
        /** Set when drawing the blur failed: the chat open then gets the lightweight glass. */
        static boolean broken;
        private static boolean drawLogged;

        private static final float BLUR_DP = 24f;
        private static final float SCALE = 0.4f;
        private static final float SHEEN_DP = 36f;
        /** The lightweight bar's tint: the messages only show through as a hint. */
        private static final int LIGHTWEIGHT_ALPHA = 0xF0;

        private final View host;
        private final View list;
        private final View backdropView;
        private final boolean top;
        private final float density;
        private boolean dark;

        private final Paint tintPaint = new Paint();
        private final Paint sheenPaint = new Paint();
        private final Paint rimPaint = new Paint();
        private final Matrix matrix = new Matrix();
        private final int[] hostLoc = new int[2], viewLoc = new int[2];
        private final java.util.ArrayList<SurfaceView> surfaces = new java.util.ArrayList<>();
        private LinearGradient sheenShader, rimShader;
        private float shaderRim = -1f;

        private boolean full;
        private boolean dirty = true;
        private int lookVersion = -1;
        private float milk = 1f, rim = 1f, frost = 1f;
        /** The messages (in a compositing layer), the blur over them, and the finished glass. */
        private RenderNode backdrop, blurred, sheet;
        /** The list alone, recorded apart from the backdrop (see {@link #record}). */
        private RenderNode listNode;
        private RenderEffect effect;
        private int effectBlur = -1;
        private int drawnW, drawnH;

        Glass(View host, View list, View backdropView, boolean top, float density, boolean dark) {
            this.host = host;
            this.list = list;
            this.backdropView = backdropView;
            this.top = top;
            this.density = density;
            this.dark = dark;
            sheenPaint.setAntiAlias(true);
        }

        void setFull(boolean full) {
            if (this.full == full) return;
            this.full = full;
            dirty = true;
            invalidateSelf();
        }

        void markDirty() {
            dirty = true;
        }

        void setDark(boolean dark) {
            if (this.dark == dark) return;
            this.dark = dark;
            sheenShader = null;
            dirty = true;
            invalidateSelf();
        }

        void release() {
            listNode = null;
            backdrop = null;
            blurred = null;
            sheet = null;
        }

        private void readLook() {
            lookVersion = GlassLook.version();
            milk = GlassLook.milk(GlassLook.HEADER);
            rim = GlassLook.rim(GlassLook.HEADER);
            frost = GlassLook.frost(GlassLook.HEADER);
            sheenShader = null;
            dirty = true;
        }

        @Override
        public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            int w = bounds.width(), h = bounds.height();
            if (w <= 0 || h <= 0) return;
            int save = canvas.save();
            try {
                if (lookVersion != GlassLook.version()) readLook();
                canvas.translate(bounds.left, bounds.top);
                if (full && !broken && canvas.isHardwareAccelerated()
                        && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    if (dirty || sheet == null || drawnW != w || drawnH != h) record(w, h);
                    canvas.drawRenderNode(sheet);
                } else {
                    // Nothing blurred under it: a see-through tint shows the messages sharp
                    // behind the name and buttons, so the bar stays nearly solid whatever the Milk.
                    drawMaterial(canvas, w, h, full ? 0xA8 : -LIGHTWEIGHT_ALPHA);
                }
            } catch (Throwable t) {
                // Never take the chat down over its glass: the blur is left off from here on.
                broken = true;
                full = false;
                if (!drawLogged) {
                    drawLogged = true;
                    Log.e(LiquidGlassNavBarPatch.TAG, "Chat glass drawing failed, blur off", t);
                }
            } finally {
                canvas.restoreToCount(save);
            }
        }

        /** The material, the sheen and the rim along the edge that faces the messages. */
        private void drawMaterial(Canvas c, int w, int h, int alpha) {
            // A negative alpha is final: the Milk doesn't thin it.
            int a = alpha < 0 ? -alpha : GlassLook.alpha(alpha * milk);
            tintPaint.setColor(NavbarStyle.get().material(dark, a));
            c.drawRect(0, 0, w, h, tintPaint);
            if (sheenShader == null || shaderRim != rim) {
                shaderRim = rim;
                // A white glow at the outer edge fading inwards, and a thin bright line at the inner edge.
                sheenShader = new LinearGradient(0, 0, 0, 1,
                        Color.argb(GlassLook.alpha((dark ? 0x10 : 0x30) * rim), 0xFF, 0xFF, 0xFF),
                        Color.TRANSPARENT, Shader.TileMode.CLAMP);
                sheenPaint.setShader(sheenShader);
                rimPaint.setColor(Color.argb(GlassLook.alpha((dark ? 0x38 : 0x80) * rim), 0xFF, 0xFF, 0xFF));
            }
            float sheen = Math.min(h, SHEEN_DP * density);
            int save = c.save();
            // The glow sits at the bar's outer edge: the top for the top bar, the bottom for the other.
            if (!top) {
                c.scale(1f, -1f);
                c.translate(0, -h);
            }
            matrix.setScale(1f, sheen);
            sheenShader.setLocalMatrix(matrix);
            c.drawRect(0, 0, w, sheen, sheenPaint);
            c.restoreToCount(save);
            float line = Math.max(1f, 0.8f * density);
            // Over blurred messages the bar ends where the frost does, like the Home header: no line.
            if (top && !full) c.drawRect(0, h - line, w, h, rimPaint);
            else c.drawRect(0, 0, w, line, rimPaint);
        }

        /** Records the backdrop, blurs it, and lays the material on top. */
        private void record(int w, int h) {
            if (backdrop == null) {
                backdrop = new RenderNode("ChatGlassBackdrop");
                // The base color goes under the messages (DST_OVER), which needs a layer of its own.
                backdrop.setUseCompositingLayer(true, null);
                // The blur sits on a node of its own around it, so it runs again only when the
                // messages are recorded again.
                blurred = new RenderNode("ChatGlassBlur");
                effect = null;
                sheet = new RenderNode("ChatGlass");
                sheet.setClipToBounds(true);
            }
            float blur = BLUR_DP * frost * density;
            // The blur reaches into the messages, never past the screen's edge.
            float left = 0, right = w, upper = top ? 0 : -blur, lower = top ? h + blur : h;
            int nw = Math.max(1, (int) Math.ceil((right - left) * SCALE));
            int nh = Math.max(1, (int) Math.ceil((lower - upper) * SCALE));

            host.getLocationInWindow(hostLoc);
            collectSurfaces(list);
            // The list's overscroll stretch is put on whatever node it's drawn into and only the
            // view system clears it, so the list gets a node of its own. At an edge, where it can
            // stretch, that node is a new one each time and no stretch outlives its record.
            boolean edge = !list.canScrollVertically(-1) || !list.canScrollVertically(1);
            RenderNode ln = listNode;
            if (edge || ln == null) ln = new RenderNode("ChatGlassList");
            if (!edge) listNode = ln;
            ln.setPosition(0, 0, nw, nh);
            RecordingCanvas lc = ln.beginRecording(nw, nh);
            try {
                lc.scale(SCALE, SCALE);
                lc.translate(-left, -upper);
                drawView(lc, list);
            } finally {
                ln.endRecording();
            }
            backdrop.setPosition(0, 0, nw, nh);
            RecordingCanvas rc = backdrop.beginRecording(nw, nh);
            try {
                if (backdropView != null && backdropView.isShown()) {
                    int save = rc.save();
                    rc.scale(SCALE, SCALE);
                    rc.translate(-left, -upper);
                    drawView(rc, backdropView);
                    rc.restoreToCount(save);
                }
                rc.drawRenderNode(ln);
                rc.drawColor(dark ? Color.BLACK : Color.WHITE, PorterDuff.Mode.DST_OVER);
            } finally {
                backdrop.endRecording();
            }
            int blurPx = Math.max(1, Math.round(blur * SCALE));
            if (effect == null || effectBlur != blurPx) {
                effectBlur = blurPx;
                ColorMatrix saturation = new ColorMatrix();
                saturation.setSaturation(1.5f);
                effect = RenderEffect.createColorFilterEffect(new ColorMatrixColorFilter(saturation),
                        RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP));
                blurred.setRenderEffect(effect);
            }
            if (blurred.getWidth() != nw || blurred.getHeight() != nh || !blurred.hasDisplayList()) {
                blurred.setPosition(0, 0, nw, nh);
                RecordingCanvas bc = blurred.beginRecording(nw, nh);
                try {
                    bc.drawRenderNode(backdrop);
                } finally {
                    blurred.endRecording();
                }
            }

            sheet.setPosition(0, 0, w, h);
            RecordingCanvas sc = sheet.beginRecording(w, h);
            try {
                int save = sc.save();
                sc.translate(left, upper);
                sc.scale(1f / SCALE, 1f / SCALE);
                sc.drawRenderNode(blurred);
                sc.restoreToCount(save);
                drawMaterial(sc, w, h, dark ? 0x80 : 0x88);
            } finally {
                sheet.endRecording();
            }
            drawnW = w;
            drawnH = h;
            dirty = false;
        }

        /** Draws {@code v} where it lies relative to the bar, without any SurfaceView in it. */
        private void drawView(RecordingCanvas rc, View v) {
            v.getLocationInWindow(viewLoc);
            int save = rc.save();
            rc.translate(viewLoc[0] - hostLoc[0], viewLoc[1] - hostLoc[1]);
            rc.clipRect(0, 0, v.getWidth(), v.getHeight());
            drawWithoutSurfaces(rc, v);
            rc.restoreToCount(save);
        }

        private void collectSurfaces(View v) {
            surfaces.clear();
            scan(v);
            if (backdropView != null) scan(backdropView);
        }

        private void scan(View v) {
            if (v.getVisibility() != View.VISIBLE) return;
            if (v instanceof SurfaceView) {
                surfaces.add((SurfaceView) v);
            } else if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0, n = g.getChildCount(); i < n; i++) scan(g.getChildAt(i));
            }
        }

        private boolean holdsSurface(View v) {
            for (int i = 0, n = surfaces.size(); i < n; i++) {
                for (Object p = surfaces.get(i); p instanceof View; p = ((View) p).getParent()) {
                    if (p == v) return true;
                }
            }
            return false;
        }

        /** A SurfaceView draws a hole through the glass, so views holding one are drawn piece by piece. */
        private void drawWithoutSurfaces(RecordingCanvas rc, View v) {
            if (v instanceof SurfaceView) return;
            if (surfaces.isEmpty() || !(v instanceof ViewGroup) || !holdsSurface(v)) {
                v.draw(rc);
                return;
            }
            Drawable bg = v.getBackground();
            if (bg != null) {
                bg.setBounds(0, 0, v.getWidth(), v.getHeight());
                bg.draw(rc);
            }
            ViewGroup g = (ViewGroup) v;
            int save = rc.save();
            if (g.getClipChildren()) rc.clipRect(0, 0, g.getWidth(), g.getHeight());
            rc.translate(-g.getScrollX(), -g.getScrollY());
            for (int i = 0, n = g.getChildCount(); i < n; i++) {
                View c = g.getChildAt(i);
                if (c.getVisibility() != View.VISIBLE || c.getAlpha() == 0f) continue;
                // A row fading in or out draws faded in the glass too.
                int s = c.getAlpha() < 1f
                        ? rc.saveLayerAlpha(c.getLeft(), c.getTop(), c.getRight(), c.getBottom(),
                        Math.round(c.getAlpha() * 255f))
                        : rc.save();
                rc.translate(c.getLeft(), c.getTop());
                if (!c.getMatrix().isIdentity()) rc.concat(c.getMatrix());
                drawWithoutSurfaces(rc, c);
                rc.restoreToCount(s);
            }
            rc.restoreToCount(save);
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }

        @Override
        public void getOutline(android.graphics.Outline outline) {
            outline.setRect(getBounds());
            outline.setAlpha(0f);
        }
    }
}
