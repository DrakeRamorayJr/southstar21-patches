package app.southstar21.extension.instagram.community;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

import app.southstar21.extension.instagram.liquidglass.Builds;

/**
 * Community's pages in the settings menu: the gallery, a theme, the leaderboards, a creator and
 * You. A page is built again when you come back to it, so everything it shows is kept here and
 * the network only fills in what isn't yet.
 */
public final class Pages {
    private final Ui ui;
    private final Host host;
    private final Sheets sheets;

    // What's been loaded.
    private static final String TRENDING = "Trending", NEW = "New", TOP = "Top";
    private String tab = TRENDING;
    private final Map<String, List<Api.Theme>> lists = new HashMap<>();
    private final Map<String, Integer> listPage = new HashMap<>();
    private final Map<String, Boolean> listMore = new HashMap<>();
    private Api.Theme featured;
    private boolean featuredLoaded;
    private String search = "";
    private List<Api.Theme> results;
    private List<Api.Theme> monthTop, allTop;
    private List<Api.Creator> creators;
    private List<Api.Theme> mine;
    private boolean leadersCreators;
    private boolean leadersAllTime;
    private boolean refreshed;

    public Pages(android.app.Activity activity, Host host) {
        this.ui = new Ui(activity);
        this.host = host;
        this.sheets = new Sheets(ui, () -> {
            mine = null;
            host.refresh();
        });
    }

    /** From the menu's Community row: the notice the first time, then the gallery. */
    public void open() {
        if (!Api.consented()) {
            sheets.firstOpen(this::openGallery);
            return;
        }
        openGallery();
    }

    private void openGallery() {
        host.push(this::gallery);
        if (!refreshed && Api.account() != null) {
            refreshed = true;
            Api.refresh((a, e) -> {
            });
        }
        if (!Api.askedAboutAccount() && Api.account() == null) {
            ui.activity.getWindow().getDecorView().postDelayed(sheets::accountQuestion, 450);
        }
    }

    /**
     * The still stages shown in lists, kept across rebuilds: the menu builds a page again when
     * you come back to it, and a new stage would blank and fade in again.
     */
    private final Map<String, Builds.Stage> stills = new HashMap<>();

    private View still(String spot, String code, float cornerDp) {
        return still(spot, code, cornerDp, 360);
    }

    /** {@code virtualDp}: how wide the stage is laid out before it's scaled to fit. */
    private View still(String spot, String code, float cornerDp, float virtualDp) {
        String key = spot + "|" + code + "|" + virtualDp;
        Builds.Stage stage = stills.get(key);
        if (stage == null) {
            stage = Builds.stage(ui.activity, code, virtualDp, ui.dp(cornerDp), false);
            if (stage == null) return null;
            // A poster behind the bar, its colors from the code: the same theme looks the same everywhere.
            stage.poster(Math.floorMod(code.hashCode(), 8));
            if (stills.size() >= 80) stills.clear();
            stills.put(key, stage);
        }
        View view = stage.view;
        if (view.getParent() instanceof ViewGroup) ((ViewGroup) view.getParent()).removeView(view);
        return view;
    }

    // region Gallery (board 24)

    /** The gallery's soft grey: fields, cards and buttons on its white page. */
    private int soft() {
        return ui.dark ? 0xFF2C2C2E : 0xFFF2F2F6;
    }

    /** A page framed by the menu, on the gallery's white. */
    private View frame(String back, String title, LinearLayout list) {
        View page = host.frame(back, title, list);
        page.setBackgroundColor(ui.card);
        return page;
    }

    /** A card on the white pages: soft grey, rounded. */
    private LinearLayout softCard() {
        LinearLayout card = ui.card();
        card.setBackground(ui.round(soft(), ui.dp(20)));
        return card;
    }

    /** A pill to pick with: tinted blue when chosen, soft grey when not. */
    private TextView softChip(String label, boolean chosen) {
        TextView c = ui.text(label, 14, chosen ? Ui.ACCENT : ui.text1, chosen);
        c.setGravity(Gravity.CENTER);
        c.setSingleLine(true);
        c.setPadding(ui.dp(14), 0, ui.dp(14), 0);
        c.setBackground(ui.round(chosen ? (ui.dark ? 0x400095F6 : 0x1F0095F6) : soft(), ui.dp(17)));
        return c;
    }

    /** Tabs underlined in blue on a hairline, as at the top of the gallery. */
    private View tabs(String[] names, String chosen, java.util.function.Consumer<String> pick) {
        LinearLayout box = new LinearLayout(ui.activity);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = new LinearLayout(ui.activity);
        row.setPadding(ui.dp(4), 0, 0, 0);
        for (String name : names) {
            boolean on = name.equals(chosen);
            TextView label = ui.text(name, 17, on ? Ui.ACCENT : ui.text3, on);
            label.setGravity(Gravity.CENTER);
            label.setPadding(ui.dp(2), ui.dp(10), ui.dp(2), ui.dp(12));
            if (on) {
                android.graphics.drawable.LayerDrawable line = new android.graphics.drawable.LayerDrawable(
                        new android.graphics.drawable.Drawable[]{ui.round(Ui.ACCENT, ui.dp(2))});
                line.setLayerGravity(0, Gravity.BOTTOM | Gravity.FILL_HORIZONTAL);
                line.setLayerHeight(0, ui.dp(3));
                label.setBackground(line);
            }
            label.setContentDescription(name + (on ? ", selected" : ""));
            label.setOnClickListener(v -> {
                if (!name.equals(chosen)) pick.accept(name);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = ui.dp(26);
            row.addView(label, lp);
        }
        box.addView(row);
        box.addView(ui.hairline(0));
        return box;
    }

    private View gallery() {
        LinearLayout list = host.list();

        // A greeting, and the way to You.
        LinearLayout head = new LinearLayout(ui.activity);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(ui.dp(4), ui.dp(2), 0, 0);
        LinearLayout words = new LinearLayout(ui.activity);
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(ui.text("Give your bar", 21, ui.text2, false));
        TextView today = ui.text("a new look today", 23, ui.text1, true);
        today.setTag("bar_anchor");
        words.addView(today);
        head.addView(words, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Api.Account me = Api.account();
        View you;
        if (me != null) {
            you = ui.avatar(me.avatar, 42);
        } else {
            you = ui.iconView(Ui.PERSON, ui.text1, 42);
            you.setPadding(ui.dp(9), ui.dp(9), ui.dp(9), ui.dp(9));
            you.setBackground(ui.round(soft(), ui.dp(21)));
        }
        you.setContentDescription("You");
        you.setOnClickListener(v -> {
            mine = null; // Fresh each visit: a theme may have gone live or been declined since.
            host.push(this::you);
        });
        head.addView(you);
        list.addView(head);

        // Search, and share yours: your bar or a saved build (signs in first if needed).
        LinearLayout find = new LinearLayout(ui.activity);
        find.addView(searchField(), new LinearLayout.LayoutParams(0, ui.dp(52), 1f));
        ImageView share = ui.iconView(Ui.SHARE, ui.text1, 52);
        share.setPadding(ui.dp(14), ui.dp(13), ui.dp(14), ui.dp(15));
        GradientDrawable ring = ui.round(Color.TRANSPARENT, ui.dp(16));
        ring.setStroke(Math.max(1, ui.dp(1.2f)), ui.dark ? 0xFF48484A : 0xFFDCDCE2);
        share.setBackground(ring);
        share.setForeground(ui.highlight());
        share.setClipToOutline(true);
        share.setContentDescription("Share a build");
        share.setOnClickListener(v -> sheets.pickBuild());
        LinearLayout.LayoutParams shareLp = new LinearLayout.LayoutParams(ui.dp(52), ui.dp(52));
        shareLp.leftMargin = ui.dp(12);
        find.addView(share, shareLp);
        list.addView(find, topMargin(20));

        LinearLayout body = new LinearLayout(ui.activity);
        body.setOrientation(LinearLayout.VERTICAL);
        list.addView(body);
        fillGallery(body);

        TextView beta = ui.text("Community is in beta, so things may still change.", 13, ui.text2, false);
        beta.setGravity(Gravity.CENTER);
        beta.setPadding(ui.dp(16), ui.dp(28), ui.dp(16), 0);
        list.addView(beta);
        // What the first open said, to read again, and the privacy policy.
        LinearLayout links = new LinearLayout(ui.activity);
        links.setGravity(Gravity.CENTER);
        TextView about = ui.text("About Community", 14, Ui.ACCENT, false);
        about.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(8));
        about.setOnClickListener(v -> sheets.firstOpen(() -> {
        }));
        links.addView(about);
        TextView privacy = ui.text("Privacy policy", 14, Ui.ACCENT, false);
        privacy.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(8));
        privacy.setOnClickListener(v -> sheets.openUrl(Sheets.PRIVACY));
        links.addView(privacy);
        list.addView(links, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return frame("Patches", "Community", list);
    }

    private View searchField() {
        EditText field = ui.field("Themes or a code");
        field.setTextSize(16);
        field.setText(search);
        field.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        field.setCompoundDrawablesRelativeWithIntrinsicBounds(sized(ui.icon(Ui.SEARCH, ui.text2), 20), null, null, null);
        field.setCompoundDrawablePadding(ui.dp(10));
        field.setPadding(ui.dp(14), 0, ui.dp(14), 0);
        GradientDrawable idle = ui.round(soft(), ui.dp(16));
        GradientDrawable focused = ui.round(soft(), ui.dp(16));
        focused.setStroke(ui.dp(2), Ui.ACCENT);
        field.setBackground(idle);
        field.setOnFocusChangeListener((v, has) -> field.setBackground(has ? focused : idle));
        field.setOnEditorActionListener((v, action, event) -> {
            boolean go = action == EditorInfo.IME_ACTION_SEARCH
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER);
            if (!go) return false;
            hideKeyboard(field);
            runSearch(field.getText().toString().trim());
            return true;
        });
        return field;
    }

    private android.graphics.drawable.Drawable sized(android.graphics.drawable.Drawable d, int dp) {
        d.setBounds(0, 0, ui.dp(dp), ui.dp(dp));
        android.graphics.drawable.InsetDrawable inset = new android.graphics.drawable.InsetDrawable(d, 0);
        inset.setBounds(0, 0, ui.dp(dp), ui.dp(dp));
        return new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{d}) {
            @Override
            public int getIntrinsicWidth() {
                return ui.dp(dp);
            }

            @Override
            public int getIntrinsicHeight() {
                return ui.dp(dp);
            }
        };
    }

    private void runSearch(String q) {
        search = q;
        results = null;
        if (q.isEmpty()) {
            host.refresh();
            return;
        }
        Api.themes("-adds", q, 1, (page, error) -> {
            results = page != null ? page.items : new ArrayList<>();
            if (error != null) sheets.toast(error);
            replaceGallery();
        });
        replaceGallery();
    }

    /** Builds the gallery page again in place, keeping where it was scrolled. */
    private void replaceGallery() {
        host.refresh();
    }

    private void fillGallery(LinearLayout body) {
        body.removeAllViews();
        if (!search.isEmpty()) {
            body.addView(section("Results for “" + search + "”", "Clear", () -> runSearch("")));
            if (results == null) {
                body.addView(ui.loading("Searching"));
            } else if (results.isEmpty()) {
                String why = Builds.looksLikeCode(search) && Builds.canonical(search) == null
                        ? Builds.problem(search) : "No themes found. Try another name, or paste a whole code.";
                body.addView(ui.problem(why, null));
            } else {
                body.addView(grid(results, "search"));
            }
            return;
        }

        // Trending, New, Top.
        body.addView(tabs(new String[]{TRENDING, NEW, TOP}, tab, name -> {
            tab = name;
            fillGallery(body);
        }), topMargin(10));

        // Theme of the Month, on Trending.
        if (TRENDING.equals(tab)) {
            LinearLayout featuredBox = new LinearLayout(ui.activity);
            featuredBox.setOrientation(LinearLayout.VERTICAL);
            body.addView(featuredBox);
            Api.Callback<Api.Theme> show = (t, error) -> {
                featuredBox.removeAllViews();
                if (t == null) return;
                featuredBox.addView(section("Theme of the month", null, null));
                featuredBox.addView(featuredCard(t));
            };
            if (featuredLoaded) {
                show.done(featured, null);
            } else {
                Api.featured((t, error) -> {
                    featuredLoaded = error == null;
                    featured = t;
                    show.done(t, error);
                });
            }
        }

        body.addView(TRENDING.equals(tab) ? section("Trending this week", "See all", () -> host.push(this::leaders))
                : NEW.equals(tab) ? section("Just shared", null, null)
                : section("Most added", "See all", () -> host.push(this::leaders)));
        LinearLayout themes = new LinearLayout(ui.activity);
        themes.setOrientation(LinearLayout.VERTICAL);
        body.addView(themes);
        List<Api.Theme> loaded = lists.get(tab);
        if (loaded != null) {
            showThemes(themes, tab);
        } else {
            themes.addView(ui.loading("Loading themes"));
            load(tab, 1, themes);
        }
    }

    /** A section's title, and a link on the right (See all). */
    private View section(String title, String action, Runnable onAction) {
        LinearLayout row = new LinearLayout(ui.activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(ui.dp(4), ui.dp(22), 0, ui.dp(12));
        row.addView(ui.line(title, 19, ui.text1, true), new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (action != null) {
            TextView link = ui.text(action, 15, Ui.ACCENT, true);
            link.setPadding(ui.dp(12), ui.dp(4), ui.dp(4), ui.dp(4));
            link.setOnClickListener(v -> onAction.run());
            row.addView(link);
        }
        return row;
    }

    private void load(String which, int page, LinearLayout themes) {
        Api.Callback<List<Api.Theme>> done = (items, error) -> {
            if (error != null) {
                themes.removeAllViews();
                themes.addView(ui.problem(error, () -> {
                    themes.removeAllViews();
                    themes.addView(ui.loading("Loading themes"));
                    load(which, page, themes);
                }));
                return;
            }
            List<Api.Theme> all = page == 1 || lists.get(which) == null ? new ArrayList<>() : lists.get(which);
            all.addAll(items);
            lists.put(which, all);
            listPage.put(which, page);
            if (which.equals(tab)) showThemes(themes, which);
        };
        if (TRENDING.equals(which)) {
            Api.top("week", (items, error) -> {
                // A server without rankings yet: the most added instead.
                if (error != null) {
                    Api.top("all", (all, e2) -> {
                        listMore.put(which, false);
                        done.done(all, e2);
                    });
                    return;
                }
                listMore.put(which, false);
                done.done(items, null);
            });
        } else {
            Api.themes(NEW.equals(which) ? "-created" : "-adds", null, page, (p, error) -> {
                if (p != null) listMore.put(which, p.more);
                done.done(p != null ? p.items : null, error);
            });
        }
    }

    private void showThemes(LinearLayout themes, String which) {
        themes.removeAllViews();
        List<Api.Theme> items = lists.get(which);
        if (items == null) return;
        if (items.isEmpty()) {
            themes.addView(ui.problem("No themes here yet. Share yours with the share button next to search.", null));
            return;
        }
        themes.addView(grid(items, "tile"));
        if (Boolean.TRUE.equals(listMore.get(which))) {
            TextView more = ui.button("Show more", Ui.SECONDARY, null);
            more.setOnClickListener(v -> {
                more.setEnabled(false);
                more.setText("Loading");
                Integer page = listPage.get(which);
                load(which, (page != null ? page : 1) + 1, themes);
            });
            themes.addView(more, topMarginButton(14));
        }
    }

    private View featuredCard(Api.Theme t) {
        LinearLayout card = softCard();
        card.setBackground(ui.round(soft(), ui.dp(22)));
        FrameLayout top = picture(still("featured", t.code, 0), 360, 0);
        top.addView(addButton(t), corner(Gravity.TOP | Gravity.END));
        card.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(180)));

        LinearLayout row = new LinearLayout(ui.activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(ui.dp(14), ui.dp(12), ui.dp(12), ui.dp(12));
        row.addView(ui.avatar(t.avatar, 38));
        LinearLayout labels = new LinearLayout(ui.activity);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setPadding(ui.dp(10), 0, ui.dp(8), 0);
        labels.addView(ui.line(t.name, 17, ui.text1, true));
        labels.addView(ui.line(t.handle + stats(t), 13, ui.text2, false));
        row.addView(labels, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView tryIt = ui.button("Try", Ui.PRIMARY, () -> tryTheme(t));
        tryIt.setTextSize(15);
        row.addView(tryIt, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ui.dp(38)));
        card.addView(row);
        card.setForeground(ui.highlight());
        card.setOnClickListener(v -> openTheme(t));
        return card;
    }

    private static String stats(Api.Theme t) {
        StringBuilder s = new StringBuilder();
        if (t.ratingCount > 0) s.append(", ★ ").append(Ui.rating(t.rating()));
        s.append(", ").append(Ui.count(t.adds)).append(t.adds == 1 ? " add" : " adds");
        return s.toString();
    }

    /**
     * A stage as a picture: its feed and bar, without the post's header at the top (58dp of a
     * stage laid out {@code virtualDp} wide), {@code ratio} times as tall as wide, or as tall as
     * it's given if 0.
     */
    private FrameLayout picture(View stage, float virtualDp, float ratio) {
        FrameLayout box = new FrameLayout(ui.activity) {
            @Override
            protected void onMeasure(int widthSpec, int heightSpec) {
                int w = MeasureSpec.getSize(widthSpec);
                int h = ratio > 0 ? Math.round(w * ratio) : MeasureSpec.getSize(heightSpec);
                if (stage != null && stage.getParent() == this) {
                    int cut = Math.round(w * 58f / virtualDp);
                    LayoutParams lp = (LayoutParams) stage.getLayoutParams();
                    lp.topMargin = -cut;
                    lp.height = h + cut;
                }
                super.onMeasure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
            }
        };
        if (stage != null) box.addView(stage, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        return box;
    }

    private FrameLayout.LayoutParams corner(int gravity) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ui.dp(34), ui.dp(34), gravity);
        lp.setMargins(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8));
        return lp;
    }

    /** A round button over a theme's picture: adds it to your builds, a tick once it's there. */
    private View addButton(Api.Theme t) {
        ImageView b = new ImageView(ui.activity);
        boolean saved = Builds.isSaved(t.code);
        b.setImageDrawable(ui.icon(saved ? Ui.CHECK : Ui.PLUS, Color.WHITE));
        b.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8));
        b.setBackground(ui.round(0x59000000, ui.dp(17)));
        b.setForeground(ui.highlight());
        b.setClipToOutline(true);
        b.setContentDescription(saved ? "In your builds" : "Add to your builds");
        b.setOnClickListener(v -> {
            if (Builds.isSaved(t.code)) {
                sheets.toast("It's in your builds in the Glass garage.");
                return;
            }
            Builds.save(t.name, t.code);
            b.setImageDrawable(ui.icon(Ui.CHECK, Color.WHITE));
            b.setContentDescription("In your builds");
            sheets.toast("Added to your builds in the garage");
            if (!Api.added(t.id)) {
                Api.add(t.id, (adds, error) -> {
                    if (adds != null && adds > 0) t.adds = adds;
                });
            }
        });
        return b;
    }

    /** Themes in two columns, tall and less tall in turn so the columns stagger. */
    private View grid(List<Api.Theme> items, String spot) {
        LinearLayout columns = new LinearLayout(ui.activity);
        columns.setBaselineAligned(false);
        LinearLayout[] col = new LinearLayout[2];
        for (int k = 0; k < 2; k++) {
            col[k] = new LinearLayout(ui.activity);
            col[k].setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (k == 0) lp.rightMargin = ui.dp(6);
            else lp.leftMargin = ui.dp(6);
            columns.addView(col[k], lp);
        }
        for (int i = 0; i < items.size(); i++) {
            int k = i % 2, j = i / 2;
            boolean tall = (j % 2 == 1) == (k == 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            if (j > 0) lp.topMargin = ui.dp(16);
            col[k].addView(tile(items.get(i), spot, tall ? 1.48f : 1.2f), lp);
        }
        return columns;
    }

    private View tile(Api.Theme t, String spot, float ratio) {
        LinearLayout tile = new LinearLayout(ui.activity);
        tile.setOrientation(LinearLayout.VERTICAL);
        FrameLayout picture = picture(still(spot, t.code, 0, 260), 260, ratio);
        picture.setBackground(ui.round(soft(), ui.dp(20)));
        picture.setClipToOutline(true);
        // Who made it, at the top, darkened for the words.
        View shade = new View(ui.activity);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x8C000000, 0x00000000}));
        picture.addView(shade, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(64),
                Gravity.TOP));
        LinearLayout by = new LinearLayout(ui.activity);
        by.setGravity(Gravity.CENTER_VERTICAL);
        by.addView(ui.avatar(t.avatar, 24));
        TextView handle = ui.line(t.handle, 12, Color.WHITE, true);
        handle.setPadding(ui.dp(6), 0, 0, 0);
        handle.setShadowLayer(ui.dp(3), 0, 0, 0x66000000);
        by.addView(handle);
        FrameLayout.LayoutParams byLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
        byLp.setMargins(ui.dp(10), ui.dp(13), ui.dp(48), 0);
        picture.addView(by, byLp);
        picture.addView(addButton(t), corner(Gravity.TOP | Gravity.END));
        picture.setForeground(ui.highlight());
        picture.setOnClickListener(v -> openTheme(t));
        tile.addView(picture);

        TextView name = ui.line(t.name, 15, ui.text1, true);
        name.setPadding(ui.dp(4), ui.dp(9), ui.dp(4), 0);
        tile.addView(name);
        TextView numbers = ui.line((t.ratingCount > 0 ? "★ " + Ui.rating(t.rating()) + "   " : "")
                + "+ " + Ui.count(t.adds) + (t.adds == 1 ? " add" : " adds"), 13, ui.text2, false);
        numbers.setPadding(ui.dp(4), ui.dp(2), ui.dp(4), 0);
        tile.addView(numbers);
        tile.setOnClickListener(v -> openTheme(t));
        return tile;
    }

    private void openTheme(Api.Theme t) {
        host.push(() -> themePage(t));
    }

    private void tryTheme(Api.Theme t) {
        Builds.tryInGarage(ui.activity, t.name, t.code, null);
    }

    private View themePage(Api.Theme t) {
        LinearLayout list = host.list();
        Builds.Stage stage = Builds.stage(ui.activity, t.code, 360, ui.dp(22), true);
        if (stage != null) {
            list.addView(stage.view, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(220)));
            ((LinearLayout.LayoutParams) stage.view.getLayoutParams()).topMargin = ui.dp(4);
            // What the bar sits over.
            LinearLayout chips = new LinearLayout(ui.activity);
            chips.setGravity(Gravity.CENTER_HORIZONTAL);
            String[] names = {"On photos", "On colors", "On white", "On black"};
            int[][] looks = {{0, 1}, {2, 1}, {1, 0}, {1, 1}};
            List<TextView> all = new ArrayList<>();
            for (int i = 0; i < names.length; i++) {
                TextView chip = softChip(names[i], i == 0);
                chip.setTextSize(13);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ui.dp(30));
                lp.setMargins(ui.dp(3), 0, ui.dp(3), 0);
                int index = i;
                chip.setOnClickListener(v -> {
                    stage.backdrop(looks[index][0], looks[index][1] == 1);
                    for (int k = 0; k < all.size(); k++) {
                        TextView c = all.get(k);
                        TextView fresh = softChip(names[k], k == index);
                        c.setBackground(fresh.getBackground());
                        c.setTextColor(fresh.getCurrentTextColor());
                        c.setTypeface(fresh.getTypeface());
                    }
                });
                all.add(chip);
                chips.addView(chip, lp);
            }
            list.addView(chips, topMargin(12));
        }

        TextView name = ui.text(t.name, 28, ui.text1, true);
        name.setTag("bar_anchor");
        name.setPadding(ui.dp(4), ui.dp(16), ui.dp(4), 0);
        list.addView(name);
        LinearLayout by = new LinearLayout(ui.activity);
        by.setGravity(Gravity.CENTER_VERTICAL);
        by.setPadding(ui.dp(4), ui.dp(6), ui.dp(4), 0);
        by.addView(ui.avatar(t.avatar, 22));
        TextView handle = ui.text(t.handle, 15, ui.text1, false);
        handle.setPadding(ui.dp(7), 0, ui.dp(8), 0);
        by.addView(handle);
        by.setOnClickListener(v -> host.push(() -> creatorPage(t.creator, t.handle, t.avatar)));
        LinearLayout badges = new LinearLayout(ui.activity);
        by.addView(badges);
        list.addView(by);

        // Adds, rating, place this month.
        LinearLayout numbers = new LinearLayout(ui.activity);
        LinearLayout addsBox = stat(Ui.count(t.adds), t.adds == 1 ? "ADD" : "ADDS");
        numbers.addView(addsBox, statLp(0));
        numbers.addView(stat(t.ratingCount > 0 ? Ui.rating(t.rating()) : "–",
                t.ratingCount == 1 ? "1 RATING" : t.ratingCount + " RATINGS"), statLp(8));
        LinearLayout rankBox = stat("–", "THIS MONTH");
        numbers.addView(rankBox, statLp(8));
        list.addView(numbers, topMargin(14));
        fillRank(t, rankBox, badges);

        // Try it, add it.
        LinearLayout buttons = new LinearLayout(ui.activity);
        buttons.addView(ui.button("Try on my bar", Ui.PRIMARY, () -> tryTheme(t)), ui.buttonLp(1.3f));
        View gap = new View(ui.activity);
        buttons.addView(gap, new LinearLayout.LayoutParams(ui.dp(10), 1));
        boolean saved = Builds.isSaved(t.code);
        TextView add = ui.button(saved ? "In your builds" : "Add", Ui.SECONDARY, null);
        add.setOnClickListener(v -> {
            if (Builds.isSaved(t.code)) {
                sheets.toast("It's in your builds in the Glass garage.");
                return;
            }
            Builds.save(t.name, t.code);
            add.setText("In your builds");
            sheets.toast("Added to your builds in the garage");
            if (!Api.added(t.id)) {
                Api.add(t.id, (adds, error) -> {
                    if (adds == null || adds <= 0) return;
                    t.adds = adds;
                    ((TextView) addsBox.getChildAt(0)).setText(Ui.count(adds));
                    ((TextView) addsBox.getChildAt(1)).setText(adds == 1 ? "ADD" : "ADDS");
                });
            }
        });
        buttons.addView(add, ui.buttonLp(1f));
        list.addView(buttons, topMargin(16));
        TextView note = ui.text("Try opens the garage with it as the draft: nothing changes until you tap Apply. "
                + "Add keeps it in your builds.", 13, ui.text2, false);
        note.setGravity(Gravity.CENTER);
        note.setPadding(ui.dp(8), ui.dp(10), ui.dp(8), 0);
        list.addView(note);

        // Your rating, the code, the link, report.
        LinearLayout card = softCard();
        LinearLayout rateRow = ui.row(52);
        rateRow.setBackground(null);
        rateRow.addView(ui.text("Your rating", 16, ui.text1, false), new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout stars = new LinearLayout(ui.activity);
        rateRow.addView(stars);
        card.addView(rateRow);
        fillStars(t, stars, 0, null);
        Api.Account me = Api.account();
        if (me != null && !me.id.equals(t.creator)) {
            Api.myRating(t.id, (r, error) -> {
                if (r != null) fillStars(t, stars, Integer.parseInt(r[1]), r[0]);
            });
        }
        card.addView(ui.hairline(16));
        LinearLayout codeRow = ui.row(52);
        codeRow.addView(ui.text("Code", 16, ui.text1, false));
        // As long as fits after the label, shortened in the middle so both ends show.
        TextView code = ui.line(t.code, 13, ui.text2, false);
        code.setTypeface(Typeface.MONOSPACE);
        code.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        code.setGravity(Gravity.END);
        code.setPadding(ui.dp(16), 0, 0, 0);
        codeRow.addView(code, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        codeRow.setOnClickListener(v -> {
            copy(t.code);
            sheets.toast("Code copied");
        });
        card.addView(codeRow);
        card.addView(ui.hairline(16));
        LinearLayout linkRow = ui.row(52);
        linkRow.addView(ui.text("Share a link", 16, Ui.ACCENT, false));
        linkRow.setOnClickListener(v -> shareLink(t));
        card.addView(linkRow);
        if (me == null || !me.id.equals(t.creator)) {
            card.addView(ui.hairline(16));
            LinearLayout reportRow = ui.row(52);
            reportRow.addView(ui.text("Report", 16, Ui.RED, false));
            reportRow.setOnClickListener(v -> sheets.report(t));
            card.addView(reportRow);
        }
        list.addView(card, topMargin(20));
        return frame("Community", t.name, list);
    }

    private void fillStars(Api.Theme t, LinearLayout stars, int mine, String ratingId) {
        stars.removeAllViews();
        Api.Account me = Api.account();
        boolean own = me != null && me.id.equals(t.creator);
        for (int i = 1; i <= 5; i++) {
            ImageView star = ui.iconView(i <= mine ? Ui.STAR : Ui.STAR_OUTLINE, i <= mine ? Ui.GOLD : ui.text3, 26);
            ((LinearLayout.LayoutParams) star.getLayoutParams()).leftMargin = ui.dp(3);
            int stars5 = i;
            star.setOnClickListener(v -> {
                if (own) {
                    sheets.toast("You can't rate your own theme.");
                    return;
                }
                if (Api.account() == null) {
                    sheets.signIn("Sign in to rate", () -> rate(t, stars, stars5, null));
                    return;
                }
                rate(t, stars, stars5, ratingId);
            });
            stars.addView(star);
        }
    }

    private void rate(Api.Theme t, LinearLayout stars, int value, String ratingId) {
        fillStars(t, stars, value, ratingId);
        Api.rate(t.id, ratingId, value, (id, error) -> {
            if (error != null) {
                sheets.toast(error);
                return;
            }
            fillStars(t, stars, value, id);
        });
    }

    private void fillRank(Api.Theme t, LinearLayout rankBox, LinearLayout badges) {
        if (monthTop == null) {
            Api.top("month", (items, error) -> {
                if (items == null) return;
                monthTop = items;
                fillRank(t, rankBox, badges);
            });
            return;
        }
        for (Api.Theme r : monthTop) {
            if (!r.id.equals(t.id) || r.periodAdds == 0) continue;
            ((TextView) rankBox.getChildAt(0)).setText("#" + r.rank);
            if (r.rank <= 10) badges.addView(ui.pill("Top 10", Ui.ORANGE));
        }
        if (!t.month.isEmpty()) {
            TextView totm = ui.pill("Theme of the Month", Ui.PURPLE);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = ui.dp(6);
            badges.addView(totm, lp);
        }
    }

    private LinearLayout stat(String value, String label) {
        LinearLayout box = new LinearLayout(ui.activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(0, ui.dp(10), 0, ui.dp(10));
        box.setBackground(ui.round(soft(), ui.dp(16)));
        TextView v = ui.text(value, 19, ui.text1, true);
        v.setGravity(Gravity.CENTER);
        box.addView(v);
        TextView l = ui.text(label, 11, ui.text2, false);
        l.setGravity(Gravity.CENTER);
        l.setPadding(0, ui.dp(2), 0, 0);
        box.addView(l);
        return box;
    }

    private LinearLayout.LayoutParams statLp(int leftDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = ui.dp(leftDp);
        return lp;
    }

    private void shareLink(Api.Theme t) {
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_TEXT, "A glass bar for Instagram: “" + t.name + "” by " + t.handle
                + "\n" + Api.BASE + "/t/" + t.id);
        try {
            ui.activity.startActivity(Intent.createChooser(send, "Share " + t.name));
        } catch (Exception ignored) {
        }
    }

    private void copy(String text) {
        ClipboardManager cm = (ClipboardManager) ui.activity.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Build code", text));
    }

    // endregion

    // region Leaderboards (board 26)

    private View leaders() {
        LinearLayout list = host.list();
        // Themes or creators.
        list.addView(tabs(new String[]{"Themes", "Creators"}, leadersCreators ? "Creators" : "Themes", name -> {
            leadersCreators = "Creators".equals(name);
            host.refresh();
        }));

        if (!leadersCreators) {
            LinearLayout chips = new LinearLayout(ui.activity);
            for (String name : new String[]{"This month", "All time"}) {
                boolean on = "All time".equals(name) == leadersAllTime;
                TextView chip = softChip(name, on);
                chip.setOnClickListener(v -> {
                    if (on) return;
                    leadersAllTime = "All time".equals(name);
                    host.refresh();
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ui.dp(32));
                lp.rightMargin = ui.dp(8);
                chips.addView(chip, lp);
            }
            list.addView(chips, topMargin(12));
        }

        LinearLayout box = new LinearLayout(ui.activity);
        box.setOrientation(LinearLayout.VERTICAL);
        list.addView(box, topMargin(12));
        fillLeaders(box);
        list.addView(ui.footer(leadersCreators
                ? "Ranked by every add of their themes, one per install."
                : leadersAllTime ? "Ranked by adds, one per install."
                : "Ranked by adds this month, one per install. The top theme on the 1st becomes Theme of the Month."));
        return frame("Community", "Leaderboards", list);
    }

    private void fillLeaders(LinearLayout box) {
        box.removeAllViews();
        if (leadersCreators) {
            if (creators == null) {
                box.addView(ui.loading("Loading creators"));
                Api.creators((items, error) -> {
                    if (error != null) {
                        box.removeAllViews();
                        box.addView(ui.problem(error, () -> fillLeaders(box)));
                        return;
                    }
                    creators = items;
                    fillLeaders(box);
                });
                return;
            }
            if (creators.isEmpty()) {
                box.addView(ui.problem("No creators yet. Share a build and be the first.", null));
                return;
            }
            LinearLayout card = softCard();
            for (int i = 0; i < creators.size(); i++) {
                Api.Creator c = creators.get(i);
                if (i > 0) card.addView(ui.hairline(16 + 28 + 48));
                LinearLayout row = ui.row(60);
                row.addView(rankNumber(c.rank));
                row.addView(ui.avatar(c.avatar, 40));
                LinearLayout labels = new LinearLayout(ui.activity);
                labels.setOrientation(LinearLayout.VERTICAL);
                labels.setPadding(ui.dp(12), 0, ui.dp(8), 0);
                labels.addView(ui.line(c.handle, 16, ui.text1, true));
                labels.addView(ui.line(c.themes + (c.themes == 1 ? " theme" : " themes"), 13, ui.text2, false));
                row.addView(labels, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                row.addView(ui.text("+ " + Ui.count(c.adds), 14, ui.text2, false));
                row.setOnClickListener(v -> host.push(() -> creatorPage(c.id, c.handle, c.avatar)));
                card.addView(row);
            }
            box.addView(card);
            return;
        }
        List<Api.Theme> items = leadersAllTime ? allTop : monthTop;
        if (items == null) {
            box.addView(ui.loading("Loading themes"));
            String period = leadersAllTime ? "all" : "month";
            Api.top(period, (loaded, error) -> {
                if (error != null) {
                    box.removeAllViews();
                    box.addView(ui.problem(leadersAllTime ? error
                            : "This month's ranking isn't on the server yet. All time works.", () -> fillLeaders(box)));
                    return;
                }
                if (leadersAllTime) allTop = loaded;
                else monthTop = loaded;
                fillLeaders(box);
            });
            return;
        }
        List<Api.Theme> shown = new ArrayList<>();
        for (Api.Theme t : items) if (leadersAllTime || t.periodAdds > 0) shown.add(t);
        if (shown.isEmpty()) {
            box.addView(ui.problem(leadersAllTime ? "No themes yet." : "No adds this month yet.", null));
            return;
        }
        LinearLayout card = softCard();
        for (int i = 0; i < shown.size(); i++) {
            Api.Theme t = shown.get(i);
            if (i > 0) card.addView(ui.hairline(16 + 28 + 84));
            LinearLayout row = ui.row(64);
            row.addView(rankNumber(t.rank));
            View stage = still("row", t.code, 9);
            if (stage != null) row.addView(stage, new LinearLayout.LayoutParams(ui.dp(72), ui.dp(42)));
            LinearLayout labels = new LinearLayout(ui.activity);
            labels.setOrientation(LinearLayout.VERTICAL);
            labels.setPadding(ui.dp(12), 0, ui.dp(8), 0);
            labels.addView(ui.line(t.name, 16, ui.text1, true));
            labels.addView(ui.line(t.handle, 13, ui.text2, false));
            row.addView(labels, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(ui.text("+ " + Ui.count(t.periodAdds), 14, ui.text2, false));
            row.setOnClickListener(v -> openTheme(t));
            card.addView(row);
        }
        box.addView(card);
    }

    private View rankNumber(int rank) {
        int color = rank == 1 ? Ui.GOLD : rank == 2 ? 0xFFA1A1AA : rank == 3 ? 0xFFCD7F32 : ui.text3;
        TextView n = ui.text(String.valueOf(rank), 17, color, true);
        n.setGravity(Gravity.CENTER);
        n.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(28), ViewGroup.LayoutParams.WRAP_CONTENT));
        ((LinearLayout.LayoutParams) n.getLayoutParams()).rightMargin = ui.dp(8);
        return n;
    }

    // endregion

    // region A creator (board 27)

    private final Map<String, Api.Creator> creatorInfo = new HashMap<>();
    private final Map<String, List<Api.Theme>> creatorThemes = new HashMap<>();

    private View creatorPage(String id, String handle, int avatar) {
        LinearLayout list = host.list();
        LinearLayout head = new LinearLayout(ui.activity);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setGravity(Gravity.CENTER_HORIZONTAL);
        head.addView(ui.avatar(avatar, 84));
        TextView name = ui.text(handle, 28, ui.text1, true);
        name.setGravity(Gravity.CENTER);
        name.setTag("bar_anchor");
        name.setPadding(0, ui.dp(12), 0, 0);
        head.addView(name);
        TextView since = ui.text("", 14, ui.text2, false);
        since.setGravity(Gravity.CENTER);
        since.setPadding(0, ui.dp(4), 0, 0);
        head.addView(since);
        LinearLayout badges = new LinearLayout(ui.activity);
        badges.setGravity(Gravity.CENTER);
        head.addView(badges, topMargin(10));
        list.addView(head);

        LinearLayout numbers = new LinearLayout(ui.activity);
        LinearLayout themesStat = stat("–", "THEMES"), addsStat = stat("–", "ADDS"),
                rankStat = stat("–", "CREATORS");
        numbers.addView(themesStat, statLp(0));
        numbers.addView(addsStat, statLp(8));
        numbers.addView(rankStat, statLp(8));
        list.addView(numbers, topMargin(18));
        list.addView(section("Themes", null, null));
        LinearLayout grid = new LinearLayout(ui.activity);
        grid.setOrientation(LinearLayout.VERTICAL);
        list.addView(grid);

        Runnable fill = () -> {
            Api.Creator c = creatorInfo.get(id);
            List<Api.Theme> themes = creatorThemes.get(id);
            if (c != null) since.setText(sinceText(c.created));
            if (themes != null) {
                int adds = 0;
                boolean totm = false;
                for (Api.Theme t : themes) {
                    adds += t.adds;
                    totm |= !t.month.isEmpty();
                }
                ((TextView) themesStat.getChildAt(0)).setText(String.valueOf(themes.size()));
                ((TextView) addsStat.getChildAt(0)).setText(Ui.count(adds));
                badges.removeAllViews();
                if (totm) badges.addView(badge("Theme of the Month", Ui.PURPLE));
                if (adds >= 10_000) badges.addView(badge("10k adds", Ui.ACCENT));
                else if (adds >= 1_000) badges.addView(badge("1k adds", Ui.ACCENT));
                if (c != null && early(c.created)) badges.addView(badge("Early", Ui.GREEN));
                grid.removeAllViews();
                if (themes.isEmpty()) grid.addView(ui.problem("No themes in Community yet.", null));
                else grid.addView(grid(themes, "creator:" + id));
            }
            if (creators != null) {
                for (Api.Creator r : creators) {
                    if (r.id.equals(id)) ((TextView) rankStat.getChildAt(0)).setText("#" + r.rank);
                }
            }
        };
        if (!creatorThemes.containsKey(id)) grid.addView(ui.loading("Loading themes"));
        fill.run();
        if (!creatorInfo.containsKey(id)) {
            Api.creator(id, (c, e) -> {
                if (c != null) creatorInfo.put(id, c);
                fill.run();
            });
        }
        if (!creatorThemes.containsKey(id)) {
            Api.creatorThemes(id, (page, e) -> {
                if (page != null) creatorThemes.put(id, page.items);
                else grid.removeAllViews();
                fill.run();
            });
        }
        if (creators == null) {
            Api.creators((items, e) -> {
                if (items != null) creators = items;
                fill.run();
            });
        }
        return frame("Back", handle, list);
    }

    private View badge(String label, int color) {
        TextView p = ui.pill(label, color);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(ui.dp(3), 0, ui.dp(3), 0);
        p.setLayoutParams(lp);
        return p;
    }

    private static Date parse(String created) {
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT);
            f.setTimeZone(TimeZone.getTimeZone("UTC"));
            return f.parse(created.length() >= 19 ? created.substring(0, 19) : created);
        } catch (Exception e) {
            return null;
        }
    }

    private static String sinceText(String created) {
        Date d = parse(created);
        if (d == null) return "";
        return "Making glass since " + new SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(d);
    }

    /** Joined in Community's first three months. */
    private static boolean early(String created) {
        Date d = parse(created);
        Date end = parse("2027-03-01 00:00:00");
        return d != null && end != null && d.before(end);
    }

    // endregion

    // region You (board 30)

    private View you() {
        LinearLayout list = host.list();
        Api.Account me = Api.account();
        if (me == null) {
            LinearLayout card = softCard();
            card.setGravity(Gravity.CENTER_HORIZONTAL);
            card.setPadding(ui.dp(18), ui.dp(22), ui.dp(18), ui.dp(18));
            card.addView(ui.avatar(4, 56));
            TextView t = ui.text("Sign in to rate and share", 20, ui.text1, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, ui.dp(12), 0, 0);
            card.addView(t);
            TextView s = ui.text("With Google or GitHub. You pick your name and picture here, and your Instagram "
                    + "account is never used.", 14, ui.text2, false);
            s.setGravity(Gravity.CENTER);
            s.setPadding(0, ui.dp(6), 0, ui.dp(16));
            card.addView(s);
            card.addView(ui.button("Sign in", Ui.PRIMARY, () -> sheets.signIn(null, this::replaceYou)),
                    ui.buttonLp(0));
            TextView title = ui.text("You", 32, ui.text1, true);
            title.setTag("bar_anchor");
            title.setPadding(ui.dp(4), 0, 0, ui.dp(14));
            list.addView(title);
            list.addView(card);
            list.addView(ui.footer("Browsing, trying and adding themes works without an account."));
            addPrivacy(list);
            return frame("Community", "You", list);
        }

        TextView title = ui.text("You", 32, ui.text1, true);
        title.setTag("bar_anchor");
        title.setPadding(ui.dp(4), 0, 0, ui.dp(14));
        list.addView(title);
        LinearLayout profile = softCard();
        LinearLayout row = ui.row(72);
        row.addView(ui.avatar(me.avatar, 44));
        LinearLayout labels = new LinearLayout(ui.activity);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setPadding(ui.dp(12), 0, ui.dp(8), 0);
        labels.addView(ui.line(me.handle, 17, ui.text1, true));
        labels.addView(ui.line("Signed in with " + ("github".equals(me.provider) ? "GitHub" : "Google"), 13,
                ui.text2, false));
        row.addView(labels, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(ui.text("Edit", 16, Ui.ACCENT, false));
        row.setOnClickListener(v -> sheets.profile(false, this::replaceYou));
        profile.addView(row);
        list.addView(profile);

        list.addView(section("Your themes", null, null));
        LinearLayout themes = softCard();
        list.addView(themes);
        fillMine(themes);
        list.addView(ui.footer("You'll see here when a theme goes live, or why it didn't."));

        list.addView(section("Account", null, null));
        LinearLayout account = softCard();
        LinearLayout out = ui.row(50);
        out.addView(ui.text("Sign out", 16, Ui.ACCENT, false));
        out.setOnClickListener(v -> {
            Api.signOut();
            mine = null;
            sheets.toast("Signed out");
            replaceYou();
        });
        account.addView(out);
        account.addView(ui.hairline(16));
        LinearLayout delete = ui.row(50);
        delete.addView(ui.text("Delete my account and themes", 16, Ui.RED, false));
        delete.setOnClickListener(v -> new android.app.AlertDialog.Builder(ui.activity, ui.dark
                ? android.R.style.Theme_DeviceDefault_Dialog_Alert : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
                .setTitle("Delete your account?")
                .setMessage("Your account, the themes you shared and your ratings are deleted for good. "
                        + "Builds you saved on this phone stay.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (d, w) -> Api.deleteAccount((ok, error) -> {
                    sheets.toast(error != null ? error : "Your account is deleted");
                    mine = null;
                    replaceYou();
                }))
                .show());
        account.addView(delete);
        list.addView(account);
        addPrivacy(list);
        return frame("Community", "You", list);
    }

    private void addPrivacy(LinearLayout list) {
        TextView privacy = ui.text("What's stored and why", 15, Ui.ACCENT, false);
        privacy.setPadding(ui.dp(16), ui.dp(22), ui.dp(16), ui.dp(8));
        privacy.setOnClickListener(v -> sheets.openUrl(Sheets.PRIVACY));
        list.addView(privacy);
    }

    private void replaceYou() {
        host.refresh();
    }

    private void fillMine(LinearLayout card) {
        card.removeAllViews();
        // Share one of your builds, first.
        LinearLayout share = ui.row(52);
        ImageView plus = ui.iconView(Ui.PLUS, Ui.ACCENT, 22);
        share.addView(plus);
        TextView label = ui.text("Share one of your builds", 16, Ui.ACCENT, false);
        label.setPadding(ui.dp(12), 0, 0, 0);
        share.addView(label);
        share.setOnClickListener(v -> sheets.pickBuild());
        card.addView(share);
        if (mine == null) {
            card.addView(ui.loading("Loading your themes"));
            Api.myThemes((items, error) -> {
                if (error != null) {
                    card.removeViewAt(card.getChildCount() - 1);
                    card.addView(ui.problem(error, () -> fillMine(card)));
                    return;
                }
                mine = items;
                fillMine(card);
            });
            return;
        }
        for (Api.Theme t : mine) {
            card.addView(ui.hairline(16 + 72 + 12));
            LinearLayout row = ui.row(64);
            View stage = still("row", t.code, 9);
            if (stage != null) row.addView(stage, new LinearLayout.LayoutParams(ui.dp(72), ui.dp(42)));
            LinearLayout labels = new LinearLayout(ui.activity);
            labels.setOrientation(LinearLayout.VERTICAL);
            labels.setPadding(ui.dp(12), 0, ui.dp(8), 0);
            labels.addView(ui.line(t.name, 16, ui.text1, true));
            String sub;
            TextView pill;
            if ("approved".equals(t.status)) {
                sub = Ui.count(t.adds) + (t.adds == 1 ? " add" : " adds")
                        + (t.ratingCount > 0 ? ", " + Ui.rating(t.rating()) : "");
                pill = ui.pill("Live", Ui.GREEN);
                row.setOnClickListener(v -> openTheme(t));
            } else if ("rejected".equals(t.status)) {
                sub = t.note.isEmpty() ? "Not accepted" : t.note;
                pill = ui.pill("Not accepted", Ui.RED);
            } else {
                sub = "Sent " + ago(t.created);
                pill = ui.pill("In review", Ui.ORANGE);
            }
            TextView subView = ui.text(sub, 13, ui.text2, false);
            subView.setMaxLines(2);
            labels.addView(subView);
            row.addView(labels, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(pill);
            row.setOnLongClickListener(v -> {
                takeOut(t);
                return true;
            });
            if (!"approved".equals(t.status)) row.setOnClickListener(v -> takeOut(t));
            card.addView(row);
        }
    }

    private void takeOut(Api.Theme t) {
        new android.app.AlertDialog.Builder(ui.activity, ui.dark
                ? android.R.style.Theme_DeviceDefault_Dialog_Alert : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
                .setTitle("Take “" + t.name + "” out of Community?")
                .setMessage("It's deleted from Community with its adds and ratings. Your saved build stays.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Take it out", (d, w) -> Api.deleteTheme(t.id, (ok, error) -> {
                    if (error != null) {
                        sheets.toast(error);
                        return;
                    }
                    mine = null;
                    lists.clear();
                    replaceYou();
                }))
                .show();
    }

    private static String ago(String created) {
        Date d = parse(created);
        if (d == null) return "";
        long days = (System.currentTimeMillis() - d.getTime()) / 86_400_000L;
        if (days <= 0) return "today";
        if (days == 1) return "yesterday";
        return days + " days ago";
    }

    // endregion

    private LinearLayout.LayoutParams topMargin(int dp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = ui.dp(dp);
        return lp;
    }

    private LinearLayout.LayoutParams topMarginButton(int dp) {
        LinearLayout.LayoutParams lp = ui.buttonLp(0);
        lp.topMargin = ui.dp(dp);
        return lp;
    }

    private void hideKeyboard(View view) {
        InputMethodManager imm = (InputMethodManager) ui.activity.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
    }

    /** Sheets on their own, outside the menu: sharing a build from the garage. */
    static Sheets sheets(android.app.Activity activity) {
        return new Sheets(new Ui(activity), null);
    }
}
