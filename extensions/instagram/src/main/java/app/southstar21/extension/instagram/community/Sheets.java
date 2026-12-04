package app.southstar21.extension.instagram.community;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.Locale;

import app.southstar21.extension.instagram.liquidglass.Builds;
import app.southstar21.extension.instagram.settings.BottomSheet;

/**
 * Community's sheets and dialogs: the first-open notice, the account question, signing in,
 * your name and picture, sharing a build and reporting a theme. Every sheet is the menu's own
 * bottom sheet.
 */
final class Sheets {
    static final String PRIVACY = "https://github.com/southstar21dev/southstar21-patches-community/blob/main/PRIVACY.md";

    private final Ui ui;
    /** Runs when something changes that pages show: signed in or out, a theme shared. */
    private final Runnable changed;

    Sheets(Ui ui, Runnable changed) {
        this.ui = ui;
        this.changed = changed != null ? changed : () -> {
        };
    }

    // region Sheet and dialog frames

    /** A sheet's card: the menu's rounded top, its handle, and a title if given. */
    private LinearLayout sheetCard(String title) {
        LinearLayout content = new LinearLayout(ui.activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), ui.dp(20));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(ui.card);
        float r = ui.dp(24);
        shape.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        content.setBackground(shape);
        View handle = new View(ui.activity);
        handle.setBackground(ui.round(ui.text3, ui.dp(3)));
        LinearLayout.LayoutParams handleLp = new LinearLayout.LayoutParams(ui.dp(36), ui.dp(5));
        handleLp.gravity = Gravity.CENTER_HORIZONTAL;
        handleLp.bottomMargin = ui.dp(14);
        content.addView(handle, handleLp);
        if (title != null) {
            TextView t = ui.text(title, 21, ui.text1, true);
            t.setGravity(Gravity.CENTER);
            content.addView(t);
        }
        return content;
    }

    private Runnable present(View content, boolean typing, Runnable onDismiss) {
        return BottomSheet.present(ui.activity, content, 0.45f, ui.dark, typing, onDismiss);
    }

    private LinearLayout.LayoutParams below(int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = ui.dp(topDp);
        return lp;
    }

    private LinearLayout.LayoutParams buttonBelow(int topDp) {
        LinearLayout.LayoutParams lp = ui.buttonLp(0);
        lp.topMargin = ui.dp(topDp);
        return lp;
    }

    private TextView centeredNote(String value, float sp, int topDp) {
        TextView t = ui.text(value, sp, ui.text2, false);
        t.setGravity(Gravity.CENTER);
        t.setLineSpacing(0, 1.15f);
        t.setPadding(0, ui.dp(topDp), 0, 0);
        return t;
    }

    /** A card in the middle of the screen over the dimmed menu, like boards 22 and 23. */
    private Dialog centerCard(View content, boolean cancelable) {
        Dialog dialog = new Dialog(ui.activity, ui.dark ? android.R.style.Theme_DeviceDefault_NoActionBar
                : android.R.style.Theme_DeviceDefault_Light_NoActionBar);
        FrameLayout frame = new FrameLayout(ui.activity);
        LinearLayout card = (LinearLayout) content;
        card.setBackground(ui.round(ui.card, ui.dp(28)));
        card.setClipToOutline(true);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        lp.leftMargin = lp.rightMargin = ui.dp(16);
        frame.addView(card, lp);
        if (cancelable) frame.setOnClickListener(v -> dialog.cancel());
        card.setClickable(true);
        dialog.setContentView(frame);
        dialog.setCancelable(cancelable);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(0.4f);
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                w.getAttributes().setBlurBehindRadius(ui.dp(24));
            }
        }
        card.setScaleX(0.92f);
        card.setScaleY(0.92f);
        card.setAlpha(0f);
        card.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(260)
                .setInterpolator(new android.view.animation.PathInterpolator(0.3f, 1.3f, 0.5f, 1f)).start();
        dialog.show();
        return dialog;
    }

    private LinearLayout dialogBody() {
        LinearLayout body = new LinearLayout(ui.activity);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        body.setPadding(ui.dp(18), ui.dp(24), ui.dp(18), ui.dp(18));
        return body;
    }

    private View iconTile(int color, String kind, int sizeDp) {
        FrameLayout tile = new FrameLayout(ui.activity);
        tile.setBackground(ui.round(color, ui.dp(sizeDp * 0.28f)));
        ImageView glyph = new ImageView(ui.activity);
        glyph.setImageDrawable(ui.icon(kind, Color.WHITE));
        tile.addView(glyph, new FrameLayout.LayoutParams(ui.dp(sizeDp * 0.5f), ui.dp(sizeDp * 0.5f), Gravity.CENTER));
        tile.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(sizeDp), ui.dp(sizeDp)));
        return tile;
    }

    // endregion

    // region First open (boards 22 and 23)

    /** Board 22: what Community is, and that nothing is sent until you open it. */
    void firstOpen(Runnable open) {
        LinearLayout body = dialogBody();
        ImageView icon = new ImageView(ui.activity);
        icon.setImageDrawable(app.southstar21.extension.instagram.settings.Icons.tile(
                app.southstar21.extension.instagram.settings.Icons.Glyph.COMMUNITY, Ui.PURPLE, ui.density));
        body.addView(icon, new LinearLayout.LayoutParams(ui.dp(64), ui.dp(64)));
        LinearLayout titleRow = new LinearLayout(ui.activity);
        titleRow.setGravity(Gravity.CENTER);
        titleRow.setPadding(0, ui.dp(14), 0, 0);
        titleRow.addView(ui.text("Community", 24, ui.text1, true));
        TextView beta = ui.pill("Beta", Ui.ORANGE);
        LinearLayout.LayoutParams betaLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        betaLp.leftMargin = ui.dp(8);
        titleRow.addView(beta, betaLp);
        body.addView(titleRow);
        body.addView(centeredNote("Glass themes made by other people. Try one on your bar, keep the ones you like.",
                16, 6));
        body.addView(centeredNote("Opening the gallery loads themes from the southstar21 Patches server. Adding a "
                + "theme sends a random id made for this install, never anything about you or your Instagram "
                + "account. Nothing is sent until you tap Open the gallery.", 13, 12));
        TextView privacy = centeredNote("Privacy policy", 14, 8);
        privacy.setTextColor(Ui.ACCENT);
        privacy.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(4));
        privacy.setOnClickListener(v -> openUrl(PRIVACY));
        body.addView(privacy);
        LinearLayout buttons = new LinearLayout(ui.activity);
        Dialog[] dialog = new Dialog[1];
        buttons.addView(ui.button("Not now", Ui.SECONDARY, () -> dialog[0].dismiss()), ui.buttonLp(1));
        View spacer = new View(ui.activity);
        buttons.addView(spacer, new LinearLayout.LayoutParams(ui.dp(10), 1));
        buttons.addView(ui.button("Open the gallery", Ui.PRIMARY, () -> {
            Api.consent();
            dialog[0].dismiss();
            open.run();
        }), ui.buttonLp(1.6f));
        body.addView(buttons, below(18));
        dialog[0] = centerCard(body, true);
    }

    /** Board 23: an account, or carry on without one. Asked once. */
    void accountQuestion() {
        Api.markAskedAboutAccount();
        LinearLayout body = dialogBody();
        TextView title = ui.text("Create an account?", 24, ui.text1, true);
        title.setGravity(Gravity.CENTER);
        body.addView(title);
        body.addView(centeredNote("With Google or GitHub. Your Instagram account is never used.", 15, 6));
        LinearLayout perks = new LinearLayout(ui.activity);
        perks.setOrientation(LinearLayout.VERTICAL);
        perks.setBackground(ui.round(ui.background, ui.dp(14)));
        perks.setPadding(ui.dp(12), ui.dp(6), ui.dp(12), ui.dp(6));
        String[][] items = {{"Rate themes", Ui.STAR}, {"Share your own builds", Ui.SHARE},
                {"Your name on the leaderboards", Ui.TROPHY}};
        int[] colors = {Ui.ORANGE, Ui.ACCENT, Ui.PURPLE};
        for (int i = 0; i < items.length; i++) {
            LinearLayout row = new LinearLayout(ui.activity);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, ui.dp(7), 0, ui.dp(7));
            row.addView(iconTile(colors[i], items[i][1], 26));
            TextView t = ui.text(items[i][0], 15, ui.text1, true);
            t.setPadding(ui.dp(12), 0, 0, 0);
            row.addView(t);
            perks.addView(row);
        }
        body.addView(perks, below(16));
        Dialog[] dialog = new Dialog[1];
        View google = ui.iconButton("Continue with Google", ui.icon(Ui.GOOGLE, 0), Ui.OUTLINE, () -> {
            dialog[0].dismiss();
            signInWith("google", null);
        });
        body.addView(google, buttonBelow(16));
        View github = ui.iconButton("Continue with GitHub", ui.icon(Ui.GITHUB, ui.dark ? Color.BLACK : Color.WHITE),
                Ui.BLACK, () -> {
                    dialog[0].dismiss();
                    signInWith("github", null);
                });
        body.addView(github, buttonBelow(10));
        TextView without = ui.text("Continue without an account", 16, Ui.ACCENT, true);
        without.setGravity(Gravity.CENTER);
        without.setPadding(0, ui.dp(16), 0, ui.dp(4));
        without.setOnClickListener(v -> dialog[0].dismiss());
        body.addView(without);
        body.addView(centeredNote("You can still browse, try and add themes, but you'll miss the three above. "
                + "Sign in any time from You in the gallery.", 12, 2));
        dialog[0] = centerCard(body, true);
    }

    // endregion

    // region Signing in (board 29)

    private Api.SignIn signing;

    /** Board 29: sign in to rate and share. {@code then} runs once signed in. */
    void signIn(String why, Runnable then) {
        signIn(why, then, null);
    }

    /** Like {@link #signIn(String, Runnable)}, going straight to {@code start}'s sign-in if given. */
    private void signIn(String why, Runnable then, String start) {
        LinearLayout card = sheetCard(null);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        ImageView heart = ui.avatar(4, 64);
        card.addView(heart);
        TextView title = ui.text(why != null ? why : "Sign in to rate and share", 22, ui.text1, true);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, ui.dp(14), 0, 0);
        card.addView(title);
        card.addView(centeredNote("Your browser opens to sign in, then come back here. "
                + "Your Instagram account is never used.", 15, 6));
        LinearLayout buttons = new LinearLayout(ui.activity);
        buttons.setOrientation(LinearLayout.VERTICAL);
        card.addView(buttons, below(14));
        TextView waiting = centeredNote("", 15, 18);
        waiting.setVisibility(View.GONE);
        card.addView(waiting);
        TextView cancel = ui.text("Cancel", 16, Ui.ACCENT, true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(0, ui.dp(14), 0, ui.dp(4));
        cancel.setVisibility(View.GONE);
        card.addView(cancel);
        card.addView(centeredNote("You pick your name and picture here, not from Google or GitHub.", 13, 16));

        Runnable[] close = new Runnable[1];
        Runnable stopWaiting = () -> {
            if (signing != null) signing.cancel();
            signing = null;
            waiting.setVisibility(View.GONE);
            cancel.setVisibility(View.GONE);
            buttons.setVisibility(View.VISIBLE);
        };
        String[] providers = {"google", "github"};
        Runnable[] starts = new Runnable[providers.length];
        for (int i = 0; i < providers.length; i++) {
            String provider = providers[i];
            boolean google = "google".equals(provider);
            starts[i] = () -> {
                        buttons.setVisibility(View.GONE);
                        waiting.setText("Finish signing in with " + (google ? "Google" : "GitHub")
                                + " in your browser, then come back to Instagram.");
                        waiting.setVisibility(View.VISIBLE);
                        cancel.setVisibility(View.VISIBLE);
                        signing = Api.signIn(ui.activity, provider, (isNew, error) -> {
                            signing = null;
                            if (error != null) {
                                stopWaiting.run();
                                if (!error.isEmpty()) toast(error);
                                return;
                            }
                            close[0].run();
                            changed.run();
                            Runnable after = then != null ? then : () -> {
                            };
                            if (Boolean.TRUE.equals(isNew)) {
                                ui.activity.getWindow().getDecorView().postDelayed(() -> profile(true, after), 350);
                            } else {
                                toast("Signed in as " + handleOf(Api.account()));
                                after.run();
                            }
                        });
                    };
            View b = ui.iconButton(google ? "Continue with Google" : "Continue with GitHub",
                    google ? ui.icon(Ui.GOOGLE, 0) : ui.icon(Ui.GITHUB, ui.dark ? Color.BLACK : Color.WHITE),
                    google ? Ui.OUTLINE : Ui.BLACK, starts[i]);
            buttons.addView(b, buttonBelow(i == 0 ? 0 : 10));
        }
        cancel.setOnClickListener(v -> stopWaiting.run());
        close[0] = present(card, false, () -> {
            if (signing != null) signing.cancel();
            signing = null;
        });
        for (int i = 0; i < providers.length; i++) {
            if (providers[i].equals(start)) starts[i].run();
        }
    }

    /** Straight to a provider's sign-in (from board 23), with board 29's sheet showing the wait. */
    private void signInWith(String provider, Runnable then) {
        signIn(null, then, provider);
    }

    private static String handleOf(Api.Account a) {
        return a != null ? a.handle : "";
    }

    // endregion

    // region Your name and picture

    /** Pick a handle and one of the avatars: right after signing up ({@code first}), or from You. */
    void profile(boolean first, Runnable then) {
        Api.Account me = Api.account();
        if (me == null) return;
        LinearLayout card = sheetCard(first ? "Your name and picture" : "Edit profile");
        TextView about = centeredNote(first ? "Shown on the themes you share. You can change them any time."
                : "Shown on the themes you share.", 14, 6);
        card.addView(about);
        int[] chosen = {me.avatar};
        ImageView big = ui.avatar(me.avatar, 72);
        LinearLayout.LayoutParams bigLp = new LinearLayout.LayoutParams(ui.dp(72), ui.dp(72));
        bigLp.gravity = Gravity.CENTER_HORIZONTAL;
        bigLp.topMargin = ui.dp(14);
        card.addView(big, bigLp);

        GridLayout grid = new GridLayout(ui.activity);
        grid.setColumnCount(6);
        View[] cells = new View[Avatars.COUNT];
        for (int i = 0; i < Avatars.COUNT; i++) {
            FrameLayout cell = new FrameLayout(ui.activity);
            // The ring goes on a square around the picture: the cell is as wide as its column.
            FrameLayout square = new FrameLayout(ui.activity);
            ImageView a = new ImageView(ui.activity);
            a.setImageDrawable(Avatars.drawable(i));
            square.addView(a, new FrameLayout.LayoutParams(ui.dp(36), ui.dp(36), Gravity.CENTER));
            cell.addView(square, new FrameLayout.LayoutParams(ui.dp(46), ui.dp(46), Gravity.CENTER));
            int index = i;
            cell.setOnClickListener(v -> {
                chosen[0] = index;
                big.setImageDrawable(Avatars.drawable(index));
                for (int k = 0; k < cells.length; k++) cells[k].setBackground(k == index ? ring() : null);
            });
            square.setBackground(i == me.avatar ? ring() : null);
            cells[i] = square;
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(GridLayout.spec(i / 6, 1f), GridLayout.spec(i % 6, 1f));
            lp.width = 0;
            lp.height = ui.dp(46);
            grid.addView(cell, lp);
        }
        card.addView(grid, below(12));

        EditText name = ui.field("Your name");
        // With the keyboard up the sheet is too tall for the screen: the big picture and the note
        // step aside while you type, the grid still shows which picture is picked.
        boolean[] typingName = {false};
        card.getViewTreeObserver().addOnPreDrawListener(() -> {
            boolean now;
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.view.WindowInsets insets = card.getRootWindowInsets();
                now = insets != null && insets.isVisible(android.view.WindowInsets.Type.ime());
            } else {
                now = name.hasFocus();
            }
            if (now == typingName[0]) return true;
            typingName[0] = now;
            big.setVisibility(now ? View.GONE : View.VISIBLE);
            about.setVisibility(now ? View.GONE : View.VISIBLE);
            return false;
        });
        name.setText(me.handle);
        name.setSelection(name.getText().length());
        name.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(48));
        nameLp.topMargin = ui.dp(14);
        card.addView(name, nameLp);
        TextView error = ui.text("", 13, Ui.RED, false);
        error.setPadding(ui.dp(4), ui.dp(6), ui.dp(4), 0);
        error.setVisibility(View.GONE);
        card.addView(error);
        TextView hint = ui.text("3 to 24 lowercase letters, numbers, dots or underscores.", 13, ui.text2, false);
        hint.setPadding(ui.dp(4), ui.dp(6), ui.dp(4), 0);
        card.addView(hint);
        // Only what a handle may hold: lowercase as you type.
        name.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                String clean = s.toString().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.]", "");
                if (clean.length() > 24) clean = clean.substring(0, 24);
                if (!clean.equals(s.toString())) {
                    name.setText(clean);
                    name.setSelection(clean.length());
                }
                error.setVisibility(View.GONE);
            }
        });

        Runnable[] close = new Runnable[1];
        TextView save = ui.button("Save", Ui.PRIMARY, null);
        save.setOnClickListener(v -> {
            String handle = name.getText().toString();
            if (handle.length() < 3) {
                error.setText("At least 3 characters.");
                error.setVisibility(View.VISIBLE);
                return;
            }
            save.setEnabled(false);
            save.setAlpha(0.6f);
            Api.updateProfile(handle, chosen[0], (account, err) -> {
                save.setEnabled(true);
                save.setAlpha(1f);
                if (err != null) {
                    error.setText(err);
                    error.setVisibility(View.VISIBLE);
                    return;
                }
                hideKeyboard(name);
                close[0].run();
                changed.run();
                if (then != null) then.run();
            });
        });
        name.setImeOptions(EditorInfo.IME_ACTION_DONE);
        name.setOnEditorActionListener((v, action, event) -> {
            save.performClick();
            return true;
        });
        card.addView(save, buttonBelow(16));
        if (first) {
            TextView later = ui.text("Keep " + me.handle + " for now", 15, Ui.ACCENT, true);
            later.setGravity(Gravity.CENTER);
            later.setPadding(0, ui.dp(14), 0, 0);
            later.setOnClickListener(v -> {
                hideKeyboard(name);
                close[0].run();
                if (then != null) then.run();
            });
            card.addView(later);
        }
        close[0] = present(card, false, null);
    }

    private GradientDrawable ring() {
        GradientDrawable r = new GradientDrawable();
        r.setShape(GradientDrawable.OVAL);
        r.setStroke(ui.dp(2.5f), Ui.ACCENT);
        r.setColor(Color.TRANSPARENT);
        r.setSize(ui.dp(44), ui.dp(44));
        return r;
    }

    // endregion

    // region Sharing (board 28)

    /** Pick what to share: the look on your bar now, or one of your saved builds. */
    void pickBuild() {
        List<String[]> builds = new java.util.ArrayList<>(Builds.saved());
        // Your bar first, under its saved name if it's one of them: nothing to save before sharing.
        String bar = Builds.canonical(Builds.barCode());
        String[] onBar = null;
        for (String[] b : builds) {
            if (b[1].equals(bar)) onBar = b;
        }
        if (onBar != null) builds.remove(onBar);
        else if (bar != null) onBar = new String[]{"My bar", bar};
        if (onBar != null) builds.add(0, onBar);

        LinearLayout card = sheetCard("Share a build");
        card.addView(centeredNote("Your bar as it is, or one of the builds you saved in the garage.", 14, 6));
        LinearLayout list = ui.card();
        list.setBackground(ui.round(ui.background, ui.dp(14)));
        android.widget.ScrollView scroll = new android.widget.ScrollView(ui.activity);
        scroll.addView(list);
        Runnable[] close = new Runnable[1];
        for (int i = 0; i < builds.size(); i++) {
            String[] b = builds.get(i);
            if (i > 0) list.addView(ui.hairline(16 + 72 + 12));
            LinearLayout row = ui.row(60);
            Builds.Stage stage = Builds.stage(ui.activity, b[1], 360, ui.dp(8), false);
            if (stage != null) row.addView(stage.view, new LinearLayout.LayoutParams(ui.dp(72), ui.dp(40)));
            LinearLayout words = new LinearLayout(ui.activity);
            words.setOrientation(LinearLayout.VERTICAL);
            words.setPadding(ui.dp(12), 0, 0, 0);
            words.addView(ui.line(b[0], 16, ui.text1, true));
            if (b == onBar) words.addView(ui.line("On your bar now", 13, ui.text2, false));
            row.addView(words, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.setOnClickListener(v -> {
                close[0].run();
                ui.activity.getWindow().getDecorView().postDelayed(() -> share(b[0], b[1]), 300);
            });
            list.addView(row);
        }
        int rows = Math.min(builds.size(), 5);
        card.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(61 * rows + 4)));
        ((LinearLayout.LayoutParams) scroll.getLayoutParams()).topMargin = ui.dp(14);
        close[0] = present(card, false, null);
    }

    /** Board 28: a build, named, sent for review. Signs in first if needed. */
    void share(String buildName, String code) {
        if (!Api.consented()) {
            firstOpen(() -> share(buildName, code));
            return;
        }
        if (Api.account() == null) {
            signIn("Sign in to share", () -> share(buildName, code));
            return;
        }
        String canonical = Builds.canonical(code);
        if (canonical == null) {
            toast(Builds.problem(code));
            return;
        }
        LinearLayout card = sheetCard("Share to Community");
        Builds.Stage stage = Builds.stage(ui.activity, canonical, 360, ui.dp(18), false);
        if (stage != null) card.addView(stage.view, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ui.dp(150)));
        if (stage != null) ((LinearLayout.LayoutParams) stage.view.getLayoutParams()).topMargin = ui.dp(16);
        TextView label = ui.text("NAME", 13, ui.text2, false);
        label.setPadding(ui.dp(4), ui.dp(16), 0, ui.dp(7));
        card.addView(label);
        EditText name = ui.field("Name your theme");
        name.setText(buildName);
        name.setSelection(name.getText().length());
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(40)});
        card.addView(name, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(48)));
        TextView note = ui.text("I look at every theme before it's public, usually within a day. Your name ("
                + handleOf(Api.account()) + ") shows on it; nothing from Instagram does.", 13, ui.text2, false);
        note.setLineSpacing(0, 1.15f);
        note.setPadding(ui.dp(4), ui.dp(12), ui.dp(4), 0);
        card.addView(note);
        TextView error = ui.text("", 13, Ui.RED, false);
        error.setPadding(ui.dp(4), ui.dp(8), ui.dp(4), 0);
        error.setVisibility(View.GONE);
        card.addView(error);
        Runnable[] close = new Runnable[1];
        TextView send = ui.button("Send for review", Ui.PRIMARY, null);
        send.setOnClickListener(v -> {
            String n = name.getText().toString().trim();
            if (n.isEmpty()) {
                error.setText("Give your theme a name.");
                error.setVisibility(View.VISIBLE);
                return;
            }
            send.setEnabled(false);
            send.setAlpha(0.6f);
            Api.share(n, canonical, (theme, err) -> {
                send.setEnabled(true);
                send.setAlpha(1f);
                if (err != null) {
                    error.setText(err);
                    error.setVisibility(View.VISIBLE);
                    return;
                }
                hideKeyboard(name);
                close[0].run();
                changed.run();
                toast("Sent. You'll see in You when it goes live.");
            });
        });
        card.addView(send, buttonBelow(16));
        close[0] = present(card, false, null);
    }

    // endregion

    // region Reporting

    void report(Api.Theme theme) {
        LinearLayout card = sheetCard("Report " + theme.name);
        card.addView(centeredNote("I look at every report. What's wrong with it?", 14, 6));
        LinearLayout list = ui.card();
        list.setBackground(ui.round(ui.background, ui.dp(14)));
        String[] reasons = {"It copies someone else's theme", "Its name is offensive", "It's broken or looks wrong",
                "Something else"};
        Runnable[] close = new Runnable[1];
        for (int i = 0; i < reasons.length; i++) {
            if (i > 0) list.addView(ui.hairline(16));
            LinearLayout row = ui.row(52);
            row.addView(ui.text(reasons[i], 16, ui.text1, false));
            String reason = reasons[i];
            row.setOnClickListener(v -> Api.report(theme.id, reason, (ok, err) -> {
                close[0].run();
                toast(err != null ? err : "Thanks. I'll take a look.");
            }));
            list.addView(row);
        }
        card.addView(list, below(14));
        close[0] = present(card, false, null);
    }

    // endregion

    void toast(String message) {
        if (message == null || message.isEmpty()) return;
        Toast.makeText(ui.activity, message, Toast.LENGTH_SHORT).show();
    }

    void openUrl(String url) {
        try {
            ui.activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception ignored) {
        }
    }

    private void hideKeyboard(View view) {
        InputMethodManager imm = (InputMethodManager) ui.activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
    }
}
