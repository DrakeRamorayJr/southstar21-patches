package app.southstar21.extension.instagram.community;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.util.Locale;

/** The settings menu's look, for Community's pages and sheets: colors, text, cards and controls. */
final class Ui {
    static final int ACCENT = 0xFF0095F6;
    static final int GREEN = 0xFF34C759;
    static final int RED = 0xFFFF3B30;
    static final int ORANGE = 0xFFFF9500;
    static final int PURPLE = 0xFFAF52DE;
    static final int GOLD = 0xFFFFB800;

    final Activity activity;
    final boolean dark;
    final float density;
    final int background, card, field, text1, text2, text3, divider, pressed;

    Ui(Activity activity) {
        this.activity = activity;
        int mode = activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        this.dark = mode == Configuration.UI_MODE_NIGHT_YES;
        this.density = activity.getResources().getDisplayMetrics().density;
        background = dark ? Color.BLACK : 0xFFF2F2F7;
        card = dark ? 0xFF1C1C1E : Color.WHITE;
        field = dark ? 0xFF2C2C2E : 0xFFE9E9EE;
        text1 = dark ? 0xFFF5F5F5 : Color.BLACK;
        text2 = dark ? 0xFF98989F : 0xFF6C6C70;
        text3 = dark ? 0xFF636366 : 0xFFAEAEB2;
        divider = dark ? 0xFF38383A : 0xFFE5E5EA;
        pressed = dark ? 0x33FFFFFF : 0x1A000000;
    }

    int dp(float value) {
        return Math.round(value * density);
    }

    TextView text(String value, float sp, int color, boolean bold) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        return view;
    }

    TextView line(String value, float sp, int color, boolean bold) {
        TextView view = text(value, sp, color, bold);
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        return view;
    }

    GradientDrawable round(int color, float radiusPx) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(radiusPx);
        return shape;
    }

    LinearLayout card() {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(round(this.card, dp(14)));
        card.setClipToOutline(true);
        return card;
    }

    View header(String title) {
        TextView header = text(title.toUpperCase(Locale.ROOT), 13, text2, false);
        header.setLetterSpacing(0.03f);
        header.setPadding(dp(16), dp(24), dp(16), dp(7));
        return header;
    }

    View footer(String value) {
        TextView footer = text(value, 13, text2, false);
        footer.setPadding(dp(16), dp(7), dp(16), 0);
        return footer;
    }

    View hairline(int indentDp) {
        View line = new View(activity);
        line.setBackgroundColor(divider);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                Math.max(1, Math.round(0.5f * density)));
        lp.leftMargin = dp(indentDp);
        line.setLayoutParams(lp);
        return line;
    }

    /** An instant highlight while pressed, fading out after: the menu's rows. */
    Drawable highlight() {
        StateListDrawable d = new StateListDrawable();
        d.addState(new int[]{android.R.attr.state_pressed}, new ColorDrawable(pressed));
        d.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
        d.setExitFadeDuration(200);
        return d;
    }

    LinearLayout row(int minHeightDp) {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(minHeightDp));
        row.setPadding(dp(16), dp(10), dp(14), dp(10));
        row.setBackground(highlight());
        return row;
    }

    static final int PRIMARY = 0, SECONDARY = 1, OUTLINE = 2, BLACK = 3, DESTRUCTIVE = 4;

    /** A big rounded button, like the boards': blue, grey, outlined, black or red. */
    TextView button(String label, int kind, Runnable onClick) {
        TextView b = text(label, 16, Color.WHITE, true);
        b.setGravity(Gravity.CENTER);
        b.setSingleLine(true);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setPadding(dp(16), 0, dp(16), 0);
        GradientDrawable bg;
        switch (kind) {
            case SECONDARY:
                bg = round(dark ? 0xFF2C2C2E : 0xFFE5E5EA, dp(25));
                b.setTextColor(text1);
                break;
            case OUTLINE:
                bg = round(card, dp(25));
                bg.setStroke(Math.max(1, dp(1)), dark ? 0xFF48484A : 0xFFD1D1D6);
                b.setTextColor(text1);
                break;
            case BLACK:
                bg = round(dark ? Color.WHITE : Color.BLACK, dp(25));
                b.setTextColor(dark ? Color.BLACK : Color.WHITE);
                break;
            case DESTRUCTIVE:
                bg = round(RED, dp(25));
                break;
            default:
                bg = round(ACCENT, dp(25));
        }
        b.setBackground(bg);
        b.setForeground(highlight());
        b.setClipToOutline(true);
        if (onClick != null) b.setOnClickListener(v -> onClick.run());
        return b;
    }

    /** A button with an icon before its label (sign-in with Google or GitHub). */
    View iconButton(String label, Drawable icon, int kind, Runnable onClick) {
        LinearLayout b = new LinearLayout(activity);
        b.setGravity(Gravity.CENTER);
        TextView t = button(label, kind, null);
        b.setBackground(t.getBackground());
        b.setForeground(highlight());
        b.setClipToOutline(true);
        t.setBackground(null);
        t.setForeground(null);
        t.setPadding(dp(10), 0, 0, 0);
        ImageView i = new ImageView(activity);
        i.setImageDrawable(icon);
        b.addView(i, new LinearLayout.LayoutParams(dp(20), dp(20)));
        b.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        b.setOnClickListener(v -> onClick.run());
        return b;
    }

    LinearLayout.LayoutParams buttonLp(float weight) {
        LinearLayout.LayoutParams lp = weight > 0
                ? new LinearLayout.LayoutParams(0, dp(50), weight)
                : new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(50));
        return lp;
    }

    /** A filter chip: black when chosen, card colored when not. */
    TextView chip(String label, boolean chosen) {
        TextView c = text(label, 14, chosen ? (dark ? Color.BLACK : Color.WHITE) : text1, true);
        c.setGravity(Gravity.CENTER);
        c.setPadding(dp(13), 0, dp(13), 0);
        c.setBackground(round(chosen ? (dark ? Color.WHITE : Color.BLACK) : card, dp(17)));
        return c;
    }

    /** A small colored label: LIVE, IN REVIEW, TOP 10, a badge. */
    TextView pill(String label, int color) {
        TextView p = text(label.toUpperCase(Locale.ROOT), 11, color, true);
        p.setLetterSpacing(0.02f);
        p.setPadding(dp(8), dp(3), dp(8), dp(3));
        p.setBackground(round((color & 0x00FFFFFF) | (dark ? 0x33000000 : 0x24000000), dp(9)));
        return p;
    }

    ImageView avatar(int index, int sizeDp) {
        ImageView a = new ImageView(activity);
        a.setImageDrawable(Avatars.drawable(index));
        a.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return a;
    }

    /** A text field in the menu's look, ringed in blue while typing. */
    EditText field(String hint) {
        EditText f = new EditText(activity);
        f.setHint(hint);
        f.setTextColor(text1);
        f.setHintTextColor(text3);
        f.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        f.setSingleLine(true);
        f.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        GradientDrawable idle = round(field, dp(12));
        GradientDrawable focused = round(field, dp(12));
        focused.setStroke(dp(2), ACCENT);
        f.setBackground(idle);
        f.setOnFocusChangeListener((v, has) -> f.setBackground(has ? focused : idle));
        f.setPadding(dp(14), 0, dp(14), 0);
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            GradientDrawable cursor = round(ACCENT, dp(1));
            cursor.setSize(dp(2), dp(20));
            f.setTextCursorDrawable(cursor);
        }
        return f;
    }

    /** Waiting for the server: a small spinner and what's loading. */
    View loading(String what) {
        LinearLayout box = new LinearLayout(activity);
        box.setGravity(Gravity.CENTER);
        box.setPadding(0, dp(28), 0, dp(28));
        ProgressBar spinner = new ProgressBar(activity);
        spinner.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(text3));
        box.addView(spinner, new LinearLayout.LayoutParams(dp(20), dp(20)));
        TextView t = text(what, 14, text2, false);
        t.setPadding(dp(10), 0, 0, 0);
        box.addView(t);
        return box;
    }

    /** It didn't work: why, and a way to try again. */
    View problem(String message, Runnable retry) {
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(24), dp(24), dp(24), dp(24));
        TextView t = text(message, 14, text2, false);
        t.setGravity(Gravity.CENTER);
        box.addView(t);
        if (retry != null) {
            TextView again = text("Try again", 15, ACCENT, true);
            again.setPadding(dp(12), dp(12), dp(12), dp(4));
            again.setOnClickListener(v -> retry.run());
            box.addView(again);
        }
        return box;
    }

    static String count(int n) {
        if (n < 1000) return String.valueOf(n);
        if (n < 100_000) {
            String s = String.format(Locale.ROOT, "%.1f", n / 1000f);
            return (s.endsWith(".0") ? s.substring(0, s.length() - 2) : s) + "k";
        }
        if (n < 1_000_000) return (n / 1000) + "k";
        String s = String.format(Locale.ROOT, "%.1f", n / 1_000_000f);
        return (s.endsWith(".0") ? s.substring(0, s.length() - 2) : s) + "M";
    }

    static String rating(float r) {
        return String.format(Locale.ROOT, "%.1f", r);
    }

    // region Icons

    static final String TROPHY = "trophy", PERSON = "person", SHARE = "share", STAR = "star", STAR_OUTLINE = "star_o",
            SEARCH = "search", COPY = "copy", FLAG = "flag", PLUS = "plus", GOOGLE = "google", GITHUB = "github",
            LINK = "link", SEND = "send", CHEVRON = "chevron", CHECK = "check";

    Drawable icon(String kind, int color) {
        return new IconDrawable(kind, color);
    }

    ImageView iconView(String kind, int color, int sizeDp) {
        ImageView i = new ImageView(activity);
        i.setImageDrawable(icon(kind, color));
        i.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return i;
    }

    /** An icon drawn in a 24 unit box. */
    static final class IconDrawable extends Drawable {
        private final String kind;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        IconDrawable(String kind, int color) {
            this.kind = kind;
            paint.setColor(color);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            float size = Math.min(b.width(), b.height());
            canvas.save();
            canvas.translate(b.exactCenterX() - size / 2f, b.exactCenterY() - size / 2f);
            canvas.scale(size / 24f, size / 24f);
            Path p = new Path();
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2f);
            switch (kind) {
                case TROPHY:
                    p.moveTo(7, 4);
                    p.lineTo(17, 4);
                    p.lineTo(17, 9);
                    p.cubicTo(17, 12, 15, 14, 12, 14);
                    p.cubicTo(9, 14, 7, 12, 7, 9);
                    p.close();
                    p.moveTo(7, 6);
                    p.lineTo(4, 6);
                    p.cubicTo(4, 9, 5.5f, 10, 7.5f, 10.5f);
                    p.moveTo(17, 6);
                    p.lineTo(20, 6);
                    p.cubicTo(20, 9, 18.5f, 10, 16.5f, 10.5f);
                    p.moveTo(12, 14);
                    p.lineTo(12, 18);
                    p.moveTo(8, 20);
                    p.lineTo(16, 20);
                    break;
                case PERSON:
                    p.addCircle(12, 8.5f, 4, Path.Direction.CW);
                    p.moveTo(4.5f, 20);
                    p.cubicTo(5.5f, 15.5f, 8.5f, 14, 12, 14);
                    p.cubicTo(15.5f, 14, 18.5f, 15.5f, 19.5f, 20);
                    break;
                case SHARE:
                    p.moveTo(12, 3.5f);
                    p.lineTo(12, 15);
                    p.moveTo(8, 7.5f);
                    p.lineTo(12, 3.5f);
                    p.lineTo(16, 7.5f);
                    p.moveTo(8, 11);
                    p.lineTo(6, 11);
                    p.lineTo(6, 20);
                    p.lineTo(18, 20);
                    p.lineTo(18, 11);
                    p.lineTo(16, 11);
                    break;
                case STAR:
                case STAR_OUTLINE:
                    p.moveTo(12, 3.5f);
                    p.lineTo(14.6f, 9);
                    p.lineTo(20.5f, 9.6f);
                    p.lineTo(16, 13.6f);
                    p.lineTo(17.3f, 19.5f);
                    p.lineTo(12, 16.5f);
                    p.lineTo(6.7f, 19.5f);
                    p.lineTo(8, 13.6f);
                    p.lineTo(3.5f, 9.6f);
                    p.lineTo(9.4f, 9);
                    p.close();
                    if (STAR.equals(kind)) paint.setStyle(Paint.Style.FILL_AND_STROKE);
                    paint.setStrokeWidth(1.6f);
                    break;
                case SEARCH:
                    p.addCircle(10.5f, 10.5f, 6, Path.Direction.CW);
                    p.moveTo(15, 15);
                    p.lineTo(20, 20);
                    break;
                case COPY:
                    p.addRoundRect(new RectF(8, 8, 20, 20), 3, 3, Path.Direction.CW);
                    p.moveTo(16, 5);
                    p.lineTo(7, 5);
                    p.cubicTo(5.3f, 5, 4, 6.3f, 4, 8);
                    p.lineTo(4, 17);
                    break;
                case FLAG:
                    p.moveTo(6, 21);
                    p.lineTo(6, 4);
                    p.lineTo(18, 4);
                    p.lineTo(15, 8.5f);
                    p.lineTo(18, 13);
                    p.lineTo(6, 13);
                    break;
                case PLUS:
                    p.moveTo(12, 5);
                    p.lineTo(12, 19);
                    p.moveTo(5, 12);
                    p.lineTo(19, 12);
                    break;
                case LINK:
                    p.moveTo(10, 14);
                    p.lineTo(14, 10);
                    p.moveTo(11, 6.5f);
                    p.lineTo(13, 4.5f);
                    p.cubicTo(15, 2.5f, 19.5f, 7, 17.5f, 9);
                    p.lineTo(15.5f, 11);
                    p.moveTo(8.5f, 13);
                    p.lineTo(6.5f, 15);
                    p.cubicTo(4.5f, 17, 9, 21.5f, 11, 19.5f);
                    p.lineTo(13, 17.5f);
                    break;
                case SEND:
                    p.moveTo(4, 12);
                    p.lineTo(20, 5);
                    p.lineTo(14, 21);
                    p.lineTo(11, 15);
                    p.close();
                    break;
                case CHECK:
                    p.moveTo(5, 12.5f);
                    p.lineTo(10, 17.5f);
                    p.lineTo(19, 7);
                    break;
                case CHEVRON:
                    p.moveTo(9, 5);
                    p.lineTo(16, 12);
                    p.lineTo(9, 19);
                    break;
                case GOOGLE:
                    drawGoogle(canvas);
                    canvas.restore();
                    return;
                case GITHUB:
                    paint.setStyle(Paint.Style.FILL);
                    p.addCircle(12, 12, 10, Path.Direction.CW);
                    Path cat = new Path();
                    cat.moveTo(9.5f, 21);
                    cat.lineTo(9.5f, 18);
                    cat.cubicTo(6.5f, 18, 5.5f, 16, 5.5f, 13.5f);
                    cat.cubicTo(5.5f, 12, 6, 11, 6.8f, 10.2f);
                    cat.cubicTo(6.5f, 9, 6.6f, 7.8f, 7, 6.8f);
                    cat.cubicTo(8.2f, 6.8f, 9.3f, 7.5f, 10, 8);
                    cat.cubicTo(11.3f, 7.6f, 12.7f, 7.6f, 14, 8);
                    cat.cubicTo(14.7f, 7.5f, 15.8f, 6.8f, 17, 6.8f);
                    cat.cubicTo(17.4f, 7.8f, 17.5f, 9, 17.2f, 10.2f);
                    cat.cubicTo(18, 11, 18.5f, 12, 18.5f, 13.5f);
                    cat.cubicTo(18.5f, 16, 17.5f, 18, 14.5f, 18);
                    cat.lineTo(14.5f, 21);
                    cat.close();
                    p.op(cat, Path.Op.DIFFERENCE);
                    break;
                default:
                    break;
            }
            canvas.drawPath(p, paint);
            canvas.restore();
        }

        /** Google's G, in its four colors. */
        private void drawGoogle(Canvas c) {
            Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
            arc.setStyle(Paint.Style.STROKE);
            arc.setStrokeWidth(4f);
            RectF r = new RectF(4, 4, 20, 20);
            arc.setColor(0xFFEA4335);
            c.drawArc(r, -150, 105, false, arc);
            arc.setColor(0xFFFBBC05);
            c.drawArc(r, 150, 65, false, arc);
            arc.setColor(0xFF34A853);
            c.drawArc(r, 45, 105, false, arc);
            arc.setColor(0xFF4285F4);
            c.drawArc(r, -45, 90, false, arc);
            Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
            bar.setColor(0xFF4285F4);
            c.drawRect(12, 10, 20.5f, 14, bar);
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter filter) {
            paint.setColorFilter(filter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    // endregion

    /** A frame with {@code child} centered in it. */
    FrameLayout centered(View child, int wDp, int hDp) {
        FrameLayout f = new FrameLayout(activity);
        f.addView(child, new FrameLayout.LayoutParams(dp(wDp), dp(hDp), Gravity.CENTER));
        return f;
    }
}
