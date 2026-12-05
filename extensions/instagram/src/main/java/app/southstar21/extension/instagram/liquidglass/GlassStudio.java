package app.southstar21.extension.instagram.liquidglass;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Dialog;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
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
import app.southstar21.extension.instagram.settings.BottomSheet;
import app.southstar21.extension.instagram.settings.Fluid;
import app.southstar21.extension.instagram.settings.IntSetting;
import app.southstar21.extension.instagram.settings.RestartSplash;
import app.southstar21.extension.instagram.settings.Setting;
import app.southstar21.extension.instagram.settings.SpringSwitch;

/**
 * The Glass studio: one place for all the glass beyond the tab bar (the header, Reels, the share
 * menu and comments). The real glass of each part is on a preview you
 * swipe between; styles and Frost, Milk and Rim light tune all of them at once or each on its
 * own, and each part has its switch and its own few settings. Nothing is stored until Apply,
 * which says what waits for a restart. The bar keeps its own editor, the Glass garage.
 */
final class GlassStudio {
    private static final String[] NAMES = {"Header", "Reels", "Share menu", "Comments"};
    private static final String[] ON_NAMES = {"Header glass", "Reels glass", "Glass share menu", "Glass comments"};
    private static final BooleanSetting[] ON = {LiquidGlassNavBarPatch.HEADER_BLUR, LiquidGlassNavBarPatch.REELS_BLUR,
            LiquidGlassNavBarPatch.GLASS_SHARE_MENU, LiquidGlassNavBarPatch.GLASS_COMMENTS};
    /** Name, Frost, Milk, Rim light. */
    private static final Object[][] STYLES = {{"iOS 26", 4, 5, 6}, {"Crystal", 1, 2, 9}, {"Frosted", 9, 6, 4},
            {"Mist", 7, 8, 3}};
    private static final PathInterpolator EASE = new PathInterpolator(0.2f, 0.9f, 0.3f, 1f);

    private final Activity activity;
    private final Fluid.Palette p;
    private final float density;
    private final Runnable onClose;
    private final Map<String, Integer> stored = new HashMap<>();
    private final Map<String, Integer> draft = new HashMap<>();
    private final List<Setting> settings = new ArrayList<>();

    private Dialog dialog;
    private FrameLayout root;
    private ScrollView scroll;
    private TextView subtitle, partName, apply;
    private LinearLayout dots, styleRow, glassCard, partCard, masterCard;
    private TextView partHeading;
    private final FrameLayout[] frames = new FrameLayout[4];
    private final NavbarPreview[] previews = new NavbarPreview[4];
    private final List<Fluid.PillSlider> glassSliders = new ArrayList<>();
    private int part;
    private boolean comparing, closing;

    private GlassStudio(Activity activity, int part, Runnable onClose) {
        this.activity = activity;
        this.p = Fluid.Palette.of(activity);
        this.density = activity.getResources().getDisplayMetrics().density;
        this.onClose = onClose;
        this.part = part;
        settings.add(LiquidGlassNavBarPatch.EFFECTS.enabled);
        for (BooleanSetting s : ON) settings.add(s);
        settings.add(GlassLook.SAME_EVERYWHERE);
        settings.add(GlassLook.FROST);
        settings.add(GlassLook.MILK);
        settings.add(GlassLook.RIM);
        for (int i = 0; i < 4; i++) {
            settings.add(GlassLook.PART_FROST[i]);
            settings.add(GlassLook.PART_MILK[i]);
            settings.add(GlassLook.PART_RIM[i]);
        }
        settings.add(GlassLook.HEADER_REACH);
        settings.add(LiquidGlassNavBarPatch.GLASS_HEADER_BUTTONS);
        settings.add(LiquidGlassNavBarPatch.WHITE_HEADER_TITLE);
        settings.add(GlassLook.REELS_STRIP);
        settings.add(LiquidGlassNavBarPatch.REELS_CLEAR_GLASS);
        settings.add(LiquidGlassNavBarPatch.REELS_FULL_SCREEN);
        settings.add(GlassLook.SHARE_ROUND);
        settings.add(GlassLook.SHARE_BUTTONS);
        settings.add(GlassLook.COMMENTS_ROUND);
        settings.add(GlassLook.COMMENTS_FIELD);
        for (Setting s : settings) stored.put(s.key, read(s));
        draft.putAll(stored);
    }

    /** Opens the studio, on the part that has {@code focus} if it's one of them. */
    static void open(Activity activity, Setting focus, Runnable onClose) {
        GlassStudio studio = new GlassStudio(activity, partOf(focus), onClose);
        studio.show();
    }

    private static int partOf(Setting s) {
        if (s == null) return GlassLook.HEADER;
        if (s == LiquidGlassNavBarPatch.REELS_BLUR || s == LiquidGlassNavBarPatch.REELS_FULL_SCREEN
                || s == LiquidGlassNavBarPatch.REELS_CLEAR_GLASS || s == GlassLook.REELS_STRIP) return GlassLook.REELS;
        if (s == LiquidGlassNavBarPatch.GLASS_SHARE_MENU || s == GlassLook.SHARE_ROUND || s == GlassLook.SHARE_BUTTONS) {
            return GlassLook.SHARE;
        }
        if (s == LiquidGlassNavBarPatch.GLASS_COMMENTS || s == GlassLook.COMMENTS_ROUND
                || s == GlassLook.COMMENTS_FIELD) return GlassLook.COMMENTS;
        return GlassLook.HEADER;
    }

    private int dp(float v) {
        return Math.round(v * density);
    }

    // region Values

    private static int read(Setting s) {
        if (s instanceof BooleanSetting) return ((BooleanSetting) s).get() ? 1 : 0;
        return ((IntSetting) s).get();
    }

    private static void write(Setting s, int v) {
        if (s instanceof BooleanSetting) ((BooleanSetting) s).set(v != 0);
        else ((IntSetting) s).set(v);
    }

    private static int defaultOf(Setting s) {
        if (s instanceof BooleanSetting) return ((BooleanSetting) s).getDefault() ? 1 : 0;
        return ((IntSetting) s).getDefault();
    }

    private int v(Setting s) {
        Integer v = draft.get(s.key);
        return v != null ? v : read(s);
    }

    private boolean b(BooleanSetting s) {
        return v(s) != 0;
    }

    private void put(Setting s, int value) {
        draft.put(s.key, value);
        GlassLook.setDraft(draft);
        for (NavbarPreview preview : previews) if (preview != null) preview.studioChanged();
        updateStatus();
    }

    private boolean linked() {
        return b(GlassLook.SAME_EVERYWHERE);
    }

    private IntSetting frostSetting() {
        return linked() ? GlassLook.FROST : GlassLook.PART_FROST[part];
    }

    private IntSetting milkSetting() {
        return linked() ? GlassLook.MILK : GlassLook.PART_MILK[part];
    }

    private IntSetting rimSetting() {
        return linked() ? GlassLook.RIM : GlassLook.PART_RIM[part];
    }

    private List<Setting> changed() {
        List<Setting> list = new ArrayList<>();
        for (Setting s : settings) {
            if (!stored.get(s.key).equals(draft.get(s.key))) list.add(s);
        }
        return list;
    }

    private int changes() {
        return changed().size();
    }

    // endregion

    // region Window

    private void show() {
        dialog = new Dialog(activity, p.dark ? android.R.style.Theme_DeviceDefault_NoActionBar
                : android.R.style.Theme_DeviceDefault_Light_NoActionBar) {
            @Override
            public void onBackPressed() {
                requestClose();
            }
        };
        root = new FrameLayout(activity);
        root.setBackgroundColor(p.bg);

        scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        // The top: one band of glass under the round buttons, which blurs for all of them.
        Fluid.Glass band = new Fluid.Glass(activity, p, Fluid.Glass.BAND);
        band.setSource(scroll);
        root.addView(band, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(100), Gravity.TOP));
        FrameLayout top = new FrameLayout(activity);
        top.addView(Fluid.roundButton(activity, p, Fluid.Icon.BACK, "Back", this::requestClose),
                new FrameLayout.LayoutParams(dp(44), dp(44), Gravity.START | Gravity.CENTER_VERTICAL));
        top.addView(Fluid.roundButton(activity, p, Fluid.Icon.RESET, "Reset to defaults", this::resetAll),
                new FrameLayout.LayoutParams(dp(44), dp(44), Gravity.END | Gravity.CENTER_VERTICAL));
        top.setPadding(dp(14), 0, dp(14), 0);
        root.addView(top, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56), Gravity.TOP));

        // The bottom: Apply on a floating glass bar.
        Fluid.Glass bar = new Fluid.Glass(activity, p, Fluid.Glass.BAR);
        bar.setSource(scroll);
        bar.setPadding(dp(7), dp(7), dp(7), dp(7));
        apply = Fluid.text(activity, "Apply", 17, p.sub, Fluid.BOLD);
        apply.setGravity(Gravity.CENTER);
        apply.setClickable(true);
        apply.setFocusable(true);
        apply.setOnClickListener(v -> {
            if (changes() > 0) applySheet();
        });
        Fluid.press(apply);
        bar.addView(apply, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));
        FrameLayout.LayoutParams barLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        barLp.leftMargin = dp(16);
        barLp.rightMargin = dp(16);
        root.addView(bar, barLp);

        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int t = insets.getSystemWindowInsetTop(), b = insets.getSystemWindowInsetBottom();
            ((FrameLayout.LayoutParams) band.getLayoutParams()).height = t + dp(84);
            // The round buttons and the title where the menu's pages and the garage have them.
            ((FrameLayout.LayoutParams) top.getLayoutParams()).topMargin = t;
            barLp.bottomMargin = b + dp(18);
            scroll.setPadding(0, t + dp(54), 0, b + dp(110));
            root.requestLayout();
            return insets.consumeSystemWindowInsets();
        });

        buildContent(list);

        dialog.setContentView(root);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(Color.TRANSPARENT);
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setWindowAnimations(0);
            window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | (p.dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR));
        }
        dialog.setOnDismissListener(d -> {
            uncoverMenu();
            // The real glass goes back to the stored values.
            GlassLook.setDraft(null);
            if (onClose != null) onClose.run();
        });
        updateStatus();
        root.setAlpha(0f);
        root.setScaleX(0.94f);
        root.setScaleY(0.94f);
        dialog.show();
        root.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(420)
                .setInterpolator(new PathInterpolator(0.25f, 1f, 0.35f, 1f))
                // Over the whole screen now: the stages under it pause.
                .withEndAction(() -> {
                    if (!closing && covered == null) covered = NavbarPreview.cover(root);
                }).start();
    }

    /** The stages under the studio, paused while it covers them (see NavbarPreview#cover). */
    private Object covered;

    private void uncoverMenu() {
        if (covered == null) return;
        NavbarPreview.uncover(covered);
        covered = null;
    }

    private void close() {
        if (closing) return;
        closing = true;
        // What's under the studio shows again as it fades away.
        uncoverMenu();
        root.animate().alpha(0f).scaleX(0.96f).scaleY(0.96f).setDuration(220).setInterpolator(EASE)
                .withEndAction(() -> {
                    if (dialog.isShowing()) dialog.dismiss();
                }).start();
    }

    /** Closes, first asking about changes that aren't applied yet. */
    private void requestClose() {
        int count = changes();
        if (count == 0) {
            close();
            return;
        }
        LinearLayout sheet = sheet();
        sheet.addView(sheetTitle("Apply your changes?"));
        sheet.addView(sheetText(count == 1 ? "You changed 1 thing that isn't applied yet."
                : "You changed " + count + " things that aren't applied yet."));
        Runnable[] dismiss = new Runnable[1];
        TextView discard = Fluid.button(activity, p, "Discard", false, () -> {
            dismiss[0].run();
            close();
        });
        // Red like the garage's: it throws the changes away.
        discard.setTextColor(p.danger);
        sheet.addView(sheetButtons(discard,
                Fluid.button(activity, p, "Apply", true, () -> {
                    dismiss[0].run();
                    root.postDelayed(this::applySheet, 320);
                })));
        dismiss[0] = BottomSheet.present(activity, sheet, 0.3f, p.dark, false, null);
    }

    // endregion

    // region Page

    private void buildContent(LinearLayout list) {
        LinearLayout head = new LinearLayout(activity);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(dp(24), dp(2), dp(24), 0);
        head.addView(Fluid.title(activity, "Glass studio", p));
        subtitle = Fluid.text(activity, "", 14, p.sub, Typeface.DEFAULT);
        subtitle.setPadding(0, dp(6), 0, 0);
        head.addView(subtitle);
        list.addView(head);

        masterCard = card();
        masterCard.setVisibility(b(LiquidGlassNavBarPatch.EFFECTS.enabled) ? View.GONE : View.VISIBLE);
        SpringSwitch master = new SpringSwitch(activity, p.dark, p.accent);
        master.setChecked(b(LiquidGlassNavBarPatch.EFFECTS.enabled), false);
        master.setListener(on -> {
            put(LiquidGlassNavBarPatch.EFFECTS.enabled, on ? 1 : 0);
            for (NavbarPreview preview : previews) if (preview != null) preview.studioChanged();
        });
        masterCard.addView(Fluid.switchRow(activity, p, "Liquid Glass",
                "Off for now: the header, Reels and sheets look like Instagram's own.", master));
        list.addView(masterCard, cardLp(16));

        // Room under the subtitle, so the phones don't press onto it.
        LinearLayout.LayoutParams carouselLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(282));
        carouselLp.topMargin = dp(12);
        list.addView(carousel(), carouselLp);
        list.addView(carouselControls());

        list.addView(Fluid.heading(activity, "Styles", p));
        HorizontalScrollView styles = new HorizontalScrollView(activity);
        styles.setHorizontalScrollBarEnabled(false);
        styles.setOverScrollMode(View.OVER_SCROLL_NEVER);
        styleRow = new LinearLayout(activity);
        styleRow.setPadding(dp(20), 0, dp(20), dp(4));
        styles.addView(styleRow);
        list.addView(styles);
        fillStyles();

        list.addView(Fluid.heading(activity, "Glass", p));
        glassCard = card();
        list.addView(glassCard, cardLp(0));
        partHeading = Fluid.heading(activity, NAMES[part], p);
        list.addView(partHeading);
        partCard = card();
        list.addView(partCard, cardLp(0));
        fillCards();

        TextView note = Fluid.text(activity, "The bar has its own editor, the Glass garage on the Navigation bar page.",
                13, p.sub, Typeface.DEFAULT);
        note.setLineSpacing(0, 1.2f);
        note.setPadding(dp(32), dp(14), dp(32), dp(8));
        list.addView(note);
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Fluid.card(activity, p, 24));
        card.setPadding(0, dp(4), 0, dp(10));
        return card;
    }

    private LinearLayout.LayoutParams cardLp(int top) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(16), dp(top), dp(16), 0);
        return lp;
    }

    /** Fills the Glass card and the part's card from the draft. */
    private void fillCards() {
        glassCard.removeAllViews();
        glassSliders.clear();
        SpringSwitch link = new SpringSwitch(activity, p.dark, p.accent);
        link.setChecked(linked(), false);
        LinearLayout linkRow = Fluid.switchRow(activity, p, "Same glass everywhere", linkSub(), link);
        link.setListener(on -> {
            put(GlassLook.SAME_EVERYWHERE, on ? 1 : 0);
            Fluid.setRowSub(linkRow, linkSub());
            refillGlassSliders();
            markStyles();
        });
        glassCard.addView(linkRow);
        for (int i = 0; i < 3; i++) {
            Fluid.PillSlider slider = new Fluid.PillSlider(activity, p, "", 0, 10, 0);
            glassSliders.add(slider);
            glassCard.addView(slider, sliderLp());
        }
        refillGlassSliders();

        partHeading.setText(NAMES[part]);
        partCard.removeAllViews();
        BooleanSetting on = ON[part];
        SpringSwitch onSwitch = new SpringSwitch(activity, p.dark, p.accent);
        onSwitch.setChecked(b(on), false);
        LinearLayout onRow = Fluid.switchRow(activity, p, ON_NAMES[part], onSub(), onSwitch);
        onSwitch.setListener(checked -> {
            put(on, checked ? 1 : 0);
            Fluid.setRowSub(onRow, onSub());
        });
        partCard.addView(onRow);
        if (part == GlassLook.HEADER) {
            partCard.addView(slider(GlassLook.HEADER_REACH, "Reach"), sliderLp());
            partCard.addView(toggle(LiquidGlassNavBarPatch.GLASS_HEADER_BUTTONS, "Glass buttons",
                    "Round glass behind the header icons"));
            partCard.addView(toggle(LiquidGlassNavBarPatch.WHITE_HEADER_TITLE, "White title",
                    "Once posts scroll under it"));
        } else if (part == GlassLook.REELS) {
            partCard.addView(slider(GlassLook.REELS_STRIP, "Strip height"), sliderLp());
            partCard.addView(toggle(LiquidGlassNavBarPatch.REELS_CLEAR_GLASS, "Clear glass",
                    "The bar turns clearer over a reel"));
            partCard.addView(toggle(LiquidGlassNavBarPatch.REELS_FULL_SCREEN, "Full screen",
                    "Up behind the status bar"));
        } else if (part == GlassLook.SHARE) {
            partCard.addView(slider(GlassLook.SHARE_ROUND, "Roundness"), sliderLp());
            partCard.addView(toggle(GlassLook.SHARE_BUTTONS, "Glass buttons", "Add to story, Copy link and the rest"));
        } else {
            partCard.addView(slider(GlassLook.COMMENTS_ROUND, "Roundness"), sliderLp());
            partCard.addView(toggle(GlassLook.COMMENTS_FIELD, "Glass text field", null));
        }
    }

    private void refillGlassSliders() {
        IntSetting[] targets = {frostSetting(), milkSetting(), rimSetting()};
        String[] labels = {"Frost", "Milk", "Rim light"};
        for (int i = 0; i < 3; i++) {
            Fluid.PillSlider slider = glassSliders.get(i);
            IntSetting s = targets[i];
            slider.setLabel(labels[i]);
            slider.setValue(v(s));
            slider.setStock(defaultOf(s));
            slider.setListener((value, fromUser) -> {
                put(s, value);
                markStyles();
            });
        }
    }

    private Fluid.PillSlider slider(IntSetting s, String label) {
        Fluid.PillSlider slider = new Fluid.PillSlider(activity, p, label, s.min, s.max, v(s));
        slider.setStock(defaultOf(s));
        slider.setListener((value, fromUser) -> put(s, value));
        return slider;
    }

    private LinearLayout.LayoutParams sliderLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(16), dp(6), dp(16), dp(6));
        return lp;
    }

    private View toggle(BooleanSetting s, String name, String sub) {
        SpringSwitch sw = new SpringSwitch(activity, p.dark, p.accent);
        sw.setChecked(b(s), false);
        sw.setListener(checked -> put(s, checked ? 1 : 0));
        return Fluid.switchRow(activity, p, name, sub, sw);
    }

    private String linkSub() {
        return linked() ? "Frost, Milk and Rim light are the same on every part"
                : "Each part keeps its own Frost, Milk and Rim light";
    }

    private String onSub() {
        return b(ON[part]) ? "On" : "Off, Instagram's own look";
    }

    /** The title's line, the Apply button and the master card, from the draft. */
    private void updateStatus() {
        int count = changes();
        subtitle.setText(count == 0 ? "The glass on the header, Reels and sheets"
                : count + (count == 1 ? " change" : " changes") + " not applied yet");
        apply.setText(count == 0 ? "Apply" : "Apply " + count + (count == 1 ? " change" : " changes"));
        apply.setTextColor(count == 0 ? p.sub : Color.WHITE);
        apply.setBackground(Fluid.pill(count == 0 ? p.idle : p.accent));
    }

    // endregion

    // region Previews

    /** The four parts' previews side by side, the chosen one in the middle. */
    @SuppressLint("ClickableViewAccessibility")
    private View carousel() {
        FrameLayout box = new FrameLayout(activity) {
            private float downX, downY;
            private boolean swiping;
            private final int slop = ViewConfiguration.get(activity).getScaledTouchSlop();

            @Override
            public boolean onInterceptTouchEvent(MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    downX = e.getX();
                    downY = e.getY();
                    swiping = false;
                } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
                    float dx = Math.abs(e.getX() - downX), dy = Math.abs(e.getY() - downY);
                    if (dx > slop && dx > dy) {
                        swiping = true;
                        getParent().requestDisallowInterceptTouchEvent(true);
                        return true;
                    }
                }
                return false;
            }

            @Override
            public boolean onTouchEvent(MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        // Nothing under the finger took it (the middle preview): follow it from here.
                        downX = e.getX();
                        downY = e.getY();
                        swiping = false;
                        break;
                    case MotionEvent.ACTION_MOVE:
                        if (!swiping && Math.abs(e.getX() - downX) > slop
                                && Math.abs(e.getX() - downX) > Math.abs(e.getY() - downY)) {
                            swiping = true;
                            getParent().requestDisallowInterceptTouchEvent(true);
                        }
                        break;
                    case MotionEvent.ACTION_UP:
                        if (swiping) {
                            float dx = e.getX() - downX;
                            if (Math.abs(dx) > dp(40)) pick(Math.max(0, Math.min(3, part + (dx < 0 ? 1 : -1))));
                        }
                        swiping = false;
                        break;
                    default:
                        swiping = false;
                        break;
                }
                return true;
            }
        };
        box.setClipChildren(false);
        box.setClipToPadding(false);
        for (int i = 0; i < 4; i++) {
            final int which = i;
            FrameLayout frame = new FrameLayout(activity) {
                @Override
                public boolean onInterceptTouchEvent(MotionEvent e) {
                    // The previews only show: a tap picks the part.
                    return true;
                }
            };
            frame.setBackground(Fluid.card(activity, p, 26));
            frame.setPadding(dp(4), dp(4), dp(4), dp(4));
            frame.setElevation(dp(10));
            frame.setOnClickListener(v -> {
                if (which != part) pick(which);
            });
            FrameLayout clip = new FrameLayout(activity);
            clip.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(22));
                }
            });
            clip.setClipToOutline(true);
            // The preview is laid out at a phone-like size and shrunk to fit.
            NavbarPreview preview = NavbarPreview.studio(activity, i, new NavbarPreview.Studio() {
                @Override
                public boolean on() {
                    return !comparing && b(LiquidGlassNavBarPatch.EFFECTS.enabled) && b(ON[which]);
                }

                @Override
                public boolean buttons() {
                    return b(LiquidGlassNavBarPatch.GLASS_HEADER_BUTTONS);
                }

                @Override
                public boolean clear() {
                    return b(LiquidGlassNavBarPatch.REELS_CLEAR_GLASS);
                }
            });
            previews[i] = preview;
            float scale = 142f / 300f;
            preview.setPivotX(0);
            preview.setPivotY(0);
            preview.setScaleX(scale);
            preview.setScaleY(scale);
            clip.addView(preview, new FrameLayout.LayoutParams(dp(300), dp(554)));
            frame.addView(clip, new FrameLayout.LayoutParams(dp(142), dp(262)));
            frame.setContentDescription(NAMES[i] + " preview");
            frames[i] = frame;
            box.addView(frame, new FrameLayout.LayoutParams(dp(150), dp(270), Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        }
        placeFrames(false);
        return box;
    }

    private void placeFrames(boolean animate) {
        for (int i = 0; i < 4; i++) {
            int d = i - part;
            float x = d * dp(158);
            float scale = d == 0 ? 1f : 0.86f;
            float alpha = Math.abs(d) > 1 ? 0f : d == 0 ? 1f : 0.55f;
            FrameLayout f = frames[i];
            f.setTranslationZ(d == 0 ? dp(4) : 0);
            f.setClickable(Math.abs(d) == 1);
            if (animate) {
                f.animate().translationX(x).scaleX(scale).scaleY(scale).alpha(alpha).setDuration(460)
                        .setInterpolator(new PathInterpolator(0.25f, 1f, 0.35f, 1f)).start();
            } else {
                f.setTranslationX(x);
                f.setScaleX(scale);
                f.setScaleY(scale);
                f.setAlpha(alpha);
            }
        }
    }

    private View carouselControls() {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(24), dp(6), dp(24), 0);
        row.addView(circle(Fluid.Icon.PREV, "Previous part", () -> pick((part + 3) % 4)),
                new LinearLayout.LayoutParams(dp(40), dp(40)));
        LinearLayout middle = new LinearLayout(activity);
        middle.setOrientation(LinearLayout.VERTICAL);
        middle.setGravity(Gravity.CENTER_HORIZONTAL);
        partName = Fluid.text(activity, NAMES[part], 19, p.text, Fluid.BOLD);
        partName.setGravity(Gravity.CENTER);
        middle.addView(partName, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        dots = new LinearLayout(activity);
        dots.setGravity(Gravity.CENTER);
        dots.setPadding(0, dp(8), 0, 0);
        for (int i = 0; i < 4; i++) {
            View dot = new View(activity);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(6), dp(6));
            lp.setMargins(dp(3), 0, dp(3), 0);
            dots.addView(dot, lp);
        }
        middle.addView(dots);
        row.addView(middle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(circle(Fluid.Icon.NEXT, "Next part", () -> pick((part + 1) % 4)),
                new LinearLayout.LayoutParams(dp(40), dp(40)));
        markDots();

        LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        column.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        column.addView(compareButton(), compareLp());
        return column;
    }

    private LinearLayout.LayoutParams compareLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
        lp.topMargin = dp(14);
        return lp;
    }

    private View circle(Fluid.Icon icon, String description, Runnable action) {
        FrameLayout b = new FrameLayout(activity);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(p.card);
        bg.setStroke(Math.max(1, dp(1)), p.rim);
        b.setBackground(bg);
        ImageView i = new ImageView(activity);
        i.setImageDrawable(Fluid.icon(activity, icon, p.icon, 20));
        b.addView(i, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        b.setContentDescription(description);
        b.setClickable(true);
        b.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            action.run();
        });
        Fluid.press(b, 0.88f, 0.84f);
        return b;
    }

    /** Held, every preview shows Instagram's own look. */
    @SuppressLint("ClickableViewAccessibility")
    private View compareButton() {
        LinearLayout b = new LinearLayout(activity);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setPadding(dp(14), 0, dp(16), 0);
        b.setBackground(Fluid.pill(p.card));
        ImageView eye = new ImageView(activity);
        eye.setImageDrawable(Fluid.icon(activity, Fluid.Icon.EYE, p.icon, 18));
        b.addView(eye, new LinearLayout.LayoutParams(dp(18), dp(18)));
        TextView label = Fluid.text(activity, "Hold to compare", 14, p.text, Fluid.BOLD);
        label.setPadding(dp(8), 0, 0, 0);
        b.addView(label);
        b.setContentDescription("Hold to compare with Instagram's own look");
        b.setOnTouchListener((v, e) -> {
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                v.animate().scaleX(0.94f).scaleY(0.9f).setDuration(120).setInterpolator(EASE).start();
                setComparing(true);
                label.setText("Instagram's own");
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                v.animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(EASE).start();
                setComparing(false);
                label.setText("Hold to compare");
            }
            return true;
        });
        return b;
    }

    private void setComparing(boolean on) {
        if (comparing == on) return;
        comparing = on;
        for (NavbarPreview preview : previews) if (preview != null) preview.studioChanged();
    }

    private void pick(int which) {
        if (which == part) return;
        part = which;
        placeFrames(true);
        partName.setText(NAMES[part]);
        markDots();
        fillCards();
        markStyles();
    }

    private void markDots() {
        for (int i = 0; i < dots.getChildCount(); i++) {
            View dot = dots.getChildAt(i);
            boolean on = i == part;
            dot.setBackground(Fluid.pill(on ? p.accent : p.off));
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) dot.getLayoutParams();
            lp.width = dp(on ? 18 : 6);
            dot.setLayoutParams(lp);
        }
    }

    // endregion

    // region Styles

    private void fillStyles() {
        styleRow.removeAllViews();
        for (Object[] style : STYLES) {
            LinearLayout tile = new LinearLayout(activity);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER_HORIZONTAL);
            StyleChip chip = new StyleChip((int) style[1], (int) style[2], (int) style[3]);
            tile.addView(chip, new LinearLayout.LayoutParams(dp(76), dp(76)));
            TextView name = Fluid.text(activity, (String) style[0], 13, p.sub, Fluid.BOLD);
            name.setGravity(Gravity.CENTER_HORIZONTAL);
            name.setPadding(0, dp(8), 0, 0);
            tile.addView(name);
            tile.setTag(new Object[]{style, chip, name});
            tile.setContentDescription((String) style[0] + " style");
            tile.setClickable(true);
            tile.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                pickStyle(style);
            });
            Fluid.press(chip, 0.92f, 0.9f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(84), ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(dp(4), dp(4), dp(4), 0);
            styleRow.addView(tile, lp);
        }
        markStyles();
    }

    private void pickStyle(Object[] style) {
        draft.put(frostSetting().key, (int) style[1]);
        draft.put(milkSetting().key, (int) style[2]);
        put(rimSetting(), (int) style[3]);
        for (int i = 0; i < 3; i++) {
            glassSliders.get(i).setValue((int) style[i + 1]);
        }
        markStyles();
    }

    private void markStyles() {
        int f = v(frostSetting()), m = v(milkSetting()), r = v(rimSetting());
        for (int i = 0; i < styleRow.getChildCount(); i++) {
            Object[] tag = (Object[]) styleRow.getChildAt(i).getTag();
            Object[] style = (Object[]) tag[0];
            boolean on = (int) style[1] == f && (int) style[2] == m && (int) style[3] == r;
            ((StyleChip) tag[1]).setChosen(on);
            ((TextView) tag[2]).setTextColor(on ? p.accent : p.sub);
        }
    }

    /**
     * A style's swatch: a colored square with a sun and a sea, and a pill of that style's glass
     * across it. A flat drawing, no blur: the frost shows as how much the pill hides.
     */
    private final class StyleChip extends View {
        private final int frost, milk, rim;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private boolean chosen;

        StyleChip(int frost, int milk, int rim) {
            super(activity);
            this.frost = frost;
            this.milk = milk;
            this.rim = rim;
        }

        void setChosen(boolean chosen) {
            if (this.chosen == chosen) return;
            this.chosen = chosen;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight(), u = density;
            float inset = 5 * u;
            if (chosen) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2.5f * u);
                paint.setColor(p.accent);
                rect.set(1.5f * u, 1.5f * u, w - 1.5f * u, h - 1.5f * u);
                canvas.drawRoundRect(rect, 22 * u, 22 * u, paint);
            }
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFF7C74E8);
            rect.set(inset, inset, w - inset, h - inset);
            canvas.drawRoundRect(rect, 17 * u, 17 * u, paint);
            int save = canvas.save();
            canvas.clipRect(rect);
            paint.setColor(0xFFFFD36B);
            canvas.drawCircle(w * 0.3f, h * 0.32f, 11 * u, paint);
            paint.setColor(0xFF3AC2E8);
            canvas.drawCircle(w * 0.72f, h * 0.62f, 15 * u, paint);
            canvas.restoreToCount(save);
            // The pill: more frost and milk hide more of what's behind.
            rect.set(inset + 5 * u, h * 0.42f, w - inset - 5 * u, h * 0.42f + 22 * u);
            int fill = Math.min(235, 40 + frost * 9 + milk * 12);
            paint.setColor(Color.argb(fill, 255, 255, 255));
            canvas.drawRoundRect(rect, 11 * u, 11 * u, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.2f * u);
            paint.setColor(Color.argb(Math.min(255, 60 + rim * 21), 255, 255, 255));
            canvas.drawRoundRect(rect, 11 * u, 11 * u, paint);
        }
    }

    // endregion

    // region Reset and apply

    private void resetAll() {
        for (Setting s : settings) {
            if (s == LiquidGlassNavBarPatch.EFFECTS.enabled) continue;
            draft.put(s.key, defaultOf(s));
        }
        put(GlassLook.SAME_EVERYWHERE, defaultOf(GlassLook.SAME_EVERYWHERE));
        fillCards();
        markStyles();
    }

    /** Lists the changes, says which wait for a restart, and applies them. */
    private void applySheet() {
        List<Setting> list = changed();
        if (list.isEmpty()) return;
        boolean restart = false;
        for (Setting s : list) restart |= s.requiresRestart;
        LinearLayout sheet = sheet();
        int n = list.size();
        sheet.addView(sheetTitle(n == 1 ? "Apply 1 change?" : "Apply " + n + " changes?"));
        sheet.addView(sheetText(restart ? "Some of them show after Instagram restarts. The rest show right away, "
                + "sheets the next time they open." : "They show right away, sheets the next time they open."));
        LinearLayout rows = new LinearLayout(activity);
        rows.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable rowsBg = new GradientDrawable();
        rowsBg.setColor(p.bg);
        rowsBg.setCornerRadius(dp(24));
        rows.setBackground(rowsBg);
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) {
                View div = new View(activity);
                div.setBackgroundColor(p.div);
                rows.addView(div, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));
            }
            rows.addView(changeRow(list.get(i)));
        }
        ScrollView rowScroll = new ScrollView(activity);
        rowScroll.setVerticalScrollBarEnabled(false);
        rowScroll.addView(rows);
        LinearLayout.LayoutParams rowsLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                Math.min(dp(60) * list.size(), dp(300)));
        rowsLp.setMargins(dp(16), dp(14), dp(16), 0);
        sheet.addView(rowScroll, rowsLp);
        Runnable[] dismiss = new Runnable[1];
        boolean needsRestart = restart;
        sheet.addView(sheetButtons(
                Fluid.button(activity, p, needsRestart ? "Restart later" : "Not yet", false, () -> {
                    if (needsRestart) {
                        applyNow();
                        dismiss[0].run();
                        close();
                    } else {
                        dismiss[0].run();
                    }
                }),
                Fluid.button(activity, p, needsRestart ? "Restart now" : "Apply", true, () -> {
                    applyNow();
                    dismiss[0].run();
                    if (needsRestart) root.postDelayed(() -> RestartSplash.restart(activity), 200);
                    else close();
                })));
        dismiss[0] = BottomSheet.present(activity, sheet, 0.3f, p.dark, false, null);
    }

    private View changeRow(Setting s) {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(18), dp(10), dp(18), dp(10));
        row.setMinimumHeight(dp(60));
        LinearLayout words = new LinearLayout(activity);
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(Fluid.text(activity, nameOf(s), 15, p.text, Fluid.BOLD));
        LinearLayout under = new LinearLayout(activity);
        under.setGravity(Gravity.CENTER_VERTICAL);
        under.setPadding(0, dp(4), 0, 0);
        under.addView(Fluid.text(activity, whereOf(s), 12, p.sub, Typeface.DEFAULT));
        if (s.requiresRestart) {
            TextView tag = Fluid.text(activity, "Restart", 11, p.warn, Fluid.BOLD);
            tag.setPadding(dp(8), dp(2), dp(8), dp(2));
            tag.setBackground(Fluid.pill((p.warn & 0x00FFFFFF) | 0x24000000));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = dp(8);
            under.addView(tag, lp);
        }
        words.addView(under);
        row.addView(words, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(Fluid.text(activity, valueText(s, stored.get(s.key)) + "  →  ", 15, p.sub, Typeface.DEFAULT));
        row.addView(Fluid.text(activity, valueText(s, draft.get(s.key)), 15, p.accent, Fluid.BOLD));
        return row;
    }

    private static String valueText(Setting s, int v) {
        if (s instanceof BooleanSetting) return v != 0 ? "On" : "Off";
        return String.valueOf(v);
    }

    private String nameOf(Setting s) {
        for (int i = 0; i < 4; i++) {
            if (s == ON[i]) return ON_NAMES[i];
            if (s == GlassLook.PART_FROST[i]) return "Frost";
            if (s == GlassLook.PART_MILK[i]) return "Milk";
            if (s == GlassLook.PART_RIM[i]) return "Rim light";
        }
        if (s == LiquidGlassNavBarPatch.EFFECTS.enabled) return "Liquid Glass";
        if (s == LiquidGlassNavBarPatch.REELS_CLEAR_GLASS) return "Clear glass";
        return s.title;
    }

    private String whereOf(Setting s) {
        for (int i = 0; i < 4; i++) {
            if (s == ON[i] || s == GlassLook.PART_FROST[i] || s == GlassLook.PART_MILK[i] || s == GlassLook.PART_RIM[i]) {
                return NAMES[i];
            }
        }
        if (s == GlassLook.FROST || s == GlassLook.MILK || s == GlassLook.RIM || s == GlassLook.SAME_EVERYWHERE
                || s == LiquidGlassNavBarPatch.EFFECTS.enabled) return "Everywhere";
        return NAMES[partOf(s)];
    }

    private void applyNow() {
        for (Setting s : changed()) {
            write(s, draft.get(s.key));
            stored.put(s.key, draft.get(s.key));
        }
        GlassLook.setDraft(null);
        GlassLook.changed();
        updateStatus();
    }

    // endregion

    // region Sheets

    private LinearLayout sheet() {
        LinearLayout sheet = new LinearLayout(activity);
        sheet.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(p.card);
        float r = dp(34);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        sheet.setBackground(bg);
        sheet.setPadding(0, dp(10), 0, dp(20));
        View handle = new View(activity);
        handle.setBackground(Fluid.pill(p.off));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(36), dp(5));
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        sheet.addView(handle, lp);
        return sheet;
    }

    private TextView sheetTitle(String s) {
        TextView t = Fluid.text(activity, s, 21, p.text, Fluid.BOLD);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(24), dp(18), dp(24), 0);
        return t;
    }

    private TextView sheetText(String s) {
        TextView t = Fluid.text(activity, s, 14, p.sub, Typeface.DEFAULT);
        t.setGravity(Gravity.CENTER);
        t.setLineSpacing(0, 1.2f);
        t.setPadding(dp(28), dp(8), dp(28), 0);
        return t;
    }

    private View sheetButtons(View left, View right) {
        LinearLayout row = new LinearLayout(activity);
        row.setPadding(dp(16), dp(18), dp(16), 0);
        LinearLayout.LayoutParams a = new LinearLayout.LayoutParams(0, dp(52), 1f);
        a.rightMargin = dp(5);
        LinearLayout.LayoutParams b = new LinearLayout.LayoutParams(0, dp(52), 1f);
        b.leftMargin = dp(5);
        if (left instanceof TextView && !p.dark) left.setBackground(Fluid.pill(p.bg));
        row.addView(left, a);
        row.addView(right, b);
        return row;
    }

    // endregion
}
