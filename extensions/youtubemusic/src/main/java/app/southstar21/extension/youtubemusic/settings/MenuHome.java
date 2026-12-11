package app.southstar21.extension.youtubemusic.settings;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import app.southstar21.extension.shared.settings.Dims;
import app.southstar21.extension.shared.settings.Fluid;
import app.southstar21.extension.shared.settings.RestartSplash;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import app.southstar21.extension.youtubemusic.compat.Compatibility;

/** The menu's first page: the logo, search, the included patches, Compatibility and the App card. */
@SuppressWarnings("deprecation")
final class MenuHome {
    private final SettingsMenu menu;
    private final Activity activity;
    private final float density;
    private final boolean dark;

    MenuHome(SettingsMenu menu) {
        this.menu = menu;
        this.activity = menu.activity;
        this.density = menu.density;
        this.dark = menu.dark;
    }

    private int dp(float value) {
        return menu.dp(value);
    }

    private Fluid.Palette pal() {
        return menu.pal();
    }

    View buildPatchList() {
        // Rows of a page that was left aren't on screen any more: nothing to refresh from here.
        menu.patchPages.bound = new ArrayList<>();
        menu.patchPages.pageRefresh = new ArrayList<>();
        LinearLayout list = menu.pageList();
        Fluid.Palette p = pal();

        // southstar21.dev logo, centered, the glass one from the README. Its view is taller than
        // the 26dp lettering, to leave room for the shadow.
        ImageView logo = new ImageView(activity);
        logo.setImageDrawable(new GlassLogo(dark));
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setContentDescription("southstar21.dev");
        float logoUnit = dp(26) / GlassLogo.HEIGHT;
        LinearLayout.LayoutParams logoParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                Math.round((GlassLogo.HEIGHT + GlassLogo.PAD_TOP + GlassLogo.PAD_BOTTOM) * logoUnit));
        logoParams.setMargins(dp(12), Math.max(0, dp(8) - Math.round(GlassLogo.PAD_TOP * logoUnit)), dp(12), 0);
        list.addView(logo, logoParams);

        TextView subtitle = Fluid.text(activity, "southstar21 Patches for YouTube Music", 14, p.sub, Typeface.DEFAULT);
        subtitle.setTag("bar_anchor");
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setPadding(dp(4), Math.max(0, dp(8) - Math.round(GlassLogo.PAD_BOTTOM * logoUnit)), dp(4), 0);
        list.addView(subtitle, SettingsMenu.matchWrap());
        String version = app.southstar21.extension.youtubemusic.BuildConfig.PATCHES_VERSION;
        TextView versionLine = Fluid.text(activity, version.startsWith("v") ? version : "v" + version, 12, p.sub,
                Typeface.DEFAULT);
        versionLine.setGravity(Gravity.CENTER);
        versionLine.setPadding(dp(4), dp(6), dp(4), dp(2));
        list.addView(versionLine, SettingsMenu.matchWrap());

        int searchable = MenuSearch.settingCount(MenuSearch.searchIndex());
        if (searchable > 0) {
            View search = searchPill("Search " + searchable + " settings");
            LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
            searchLp.topMargin = dp(14);
            list.addView(search, searchLp);
        }

        List<PatchSettings> patches = Patches.included();
        if (patches.isEmpty()) {
            list.addView(homeHeading(null));
            LinearLayout empty = homeCard();
            TextView message = Fluid.text(activity, "No patches with settings are included in this build.", 15, p.sub,
                    Typeface.DEFAULT);
            message.setPadding(dp(20), dp(16), dp(20), dp(16));
            empty.addView(message);
            list.addView(empty);
        } else {
            int on = 0;
            for (PatchSettings patch : patches) if (patch.isOn()) on++;
            list.addView(homeHeading("Installed patches"));
            LinearLayout patchCard = homeCard();
            for (int i = 0; i < patches.size(); i++) {
                PatchSettings patch = patches.get(i);
                if (i > 0) patchCard.addView(homeDivider(true));
                patchCard.addView(homeRow(PatchIcons.tile(patch.glyph, patch.color, density, 34), true, patch.title,
                        SettingsMenu.shortDescription(patch.description), patch.statusText(), p.text, true, () -> openPatch(patch)));
            }
            list.addView(patchCard);
            list.addView(homeFootnote(on + " of " + patches.size() + (patches.size() == 1 ? " patch" : " patches")
                    + " on. Patches not selected in Morphe Manager aren't listed."));
        }

        // Morphe Patches' settings that break these patches: always here, green while none is on.
        List<Compatibility.Clash> clashes = Compatibility.active();
        list.addView(homeHeading(null));
        LinearLayout compat = homeCard();
        View compatRow = homeRow(CompatibilityPage.icon(clashes, density, 22), false, CompatibilityPage.TITLE,
                CompatibilityPage.summary(clashes), null, p.text, true,
                () -> menu.push(() -> CompatibilityPage.build(menu), true));
        compatRow.setTag("setting:" + MenuSearch.COMPAT_KEY);
        compat.addView(compatRow);
        list.addView(compat);

        list.addView(homeHeading("App"));
        LinearLayout app = homeCard();
        View buttonRow = menu.rows.switchRow(Patches.MENU_BUTTON_SETTING);
        buttonRow.setTag("setting:" + Patches.MENU_BUTTON_SETTING.key);
        app.addView(buttonRow);
        app.addView(homeDivider(false));
        View restart = homeRow(PatchIcons.line("restart", p.icon, density, 22), false, MenuSearch.RESTART_TITLE, null, null,
                p.text, false, () -> menu.sheets.confirm(MenuSearch.RESTART_TITLE + "?",
                        "YouTube Music closes and opens again, and whatever is playing stops. "
                                + "Changes that were waiting for a restart take effect.",
                        "Restart", false,
                        () -> RestartSplash.restart(activity, SettingsMenu.SPLASH, !SettingsMenu.restartChanged.isEmpty())));
        restart.setTag("setting:" + MenuSearch.RESTART_KEY);
        app.addView(restart);
        if (!patches.isEmpty()) {
            int red = p.danger;
            app.addView(homeDivider(false));
            View reset = homeRow(PatchIcons.line("reset", red, density, 22), false, MenuSearch.RESET_ALL_TITLE, null, null,
                    red, false, () -> menu.sheets.confirm("Reset all settings?",
                            "Every patch goes back to its defaults, and the menu's button comes back to the top bar.",
                            "Reset", true, this::resetAll));
            reset.setTag("setting:" + MenuSearch.RESET_ALL_KEY);
            app.addView(reset);
        }
        list.addView(app);

        return menu.shell(null, true, "Patches", list, null);
    }

    /** Every included patch and the menu's own settings back to their defaults. */
    private void resetAll() {
        List<Setting> all = new ArrayList<>();
        for (PatchSettings patch : Patches.included()) all.addAll(patch.settings());
        all.add(Patches.MENU_BUTTON_SETTING);
        Map<Setting, Object> before = MenuRestart.restartValues(all);
        for (PatchSettings patch : Patches.included()) patch.reset(activity);
        Patches.MENU_BUTTON_SETTING.reset(activity);
        for (Map.Entry<Setting, Object> e : before.entrySet()) menu.restart.trackChange(e.getKey(), e.getValue(), e.getKey().value());
        menu.replaceTop();
    }

    /** Opens a patch's page, its icon flying from its row into the page. */
    void openPatch(PatchSettings patch) {
        menu.push(() -> menu.patchPages.buildPatchPage(patch), true);
    }

    /** A solid card for the home's rows. */
    LinearLayout homeCard() {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Fluid.card(activity, pal(), 24));
        card.setClipToOutline(true);
        card.setPadding(0, dp(4), 0, dp(4));
        return card;
    }

    /** A small grey heading over a card; an empty space without a title. */
    View homeHeading(String title) {
        if (TextUtils.isEmpty(title)) {
            View space = new View(activity);
            space.setLayoutParams(new LinearLayout.LayoutParams(1, dp(SettingsMenu.UNTITLED_GAP_DP)));
            return space;
        }
        TextView t = Fluid.text(activity, title, 14, pal().sub, Fluid.MEDIUM);
        // The list is inset 16dp already: 32dp from the screen's edge, like the cards' text.
        t.setPadding(dp(16), dp(22), dp(16), dp(10));
        return t;
    }

    View homeFootnote(String value) {
        TextView t = Fluid.text(activity, value, 13, pal().sub, Typeface.DEFAULT);
        t.setLineSpacing(0f, SettingsMenu.FOOTNOTE_SPACING);
        t.setPadding(dp(16), dp(10), dp(16), 0);
        return t;
    }

    /** The line between two rows, from where the words start. */
    View homeDivider(boolean pastTile) {
        View line = new View(activity);
        line.setBackgroundColor(pal().div);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                Dims.hairline(density));
        lp.setMarginStart(dp(pastTile ? 64 : 56));
        lp.setMarginEnd(dp(20));
        line.setLayoutParams(lp);
        return line;
    }

    /**
     * A row of the home: a patch's colored tile (or a thin line icon), its name and a line under it,
     * a value and a chevron. Its icon flies into the page it opens.
     */
    private View homeRow(android.graphics.drawable.Drawable iconDrawable, boolean tile, String title, String sub,
                         String value, int titleColor, boolean chevron, Runnable onClick) {
        Fluid.Palette p = pal();
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(chevron || sub != null ? 62 : 56));
        row.setPaddingRelative(dp(tile ? 16 : 20), dp(8), dp(18), dp(8));

        ImageView icon = new ImageView(activity);
        icon.setImageDrawable(iconDrawable);
        // Only a patch's tile flies to and from its page's header.
        if (tile) icon.setTag("row_icon:" + title);
        int size = tile ? 34 : 22;
        row.addView(icon, new LinearLayout.LayoutParams(dp(size), dp(size)));

        LinearLayout words = new LinearLayout(activity);
        words.setOrientation(LinearLayout.VERTICAL);
        TextView name = Fluid.text(activity, title, 16, titleColor, Fluid.BOLD);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        words.addView(name);
        if (!TextUtils.isEmpty(sub)) {
            TextView line = Fluid.text(activity, sub, 13, p.sub, Typeface.DEFAULT);
            line.setSingleLine(true);
            line.setEllipsize(TextUtils.TruncateAt.END);
            line.setPadding(0, dp(3), 0, 0);
            words.addView(line);
        }
        LinearLayout.LayoutParams wordsLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        wordsLp.setMarginStart(dp(14));
        row.addView(words, wordsLp);

        if (!TextUtils.isEmpty(value)) {
            TextView v = Fluid.text(activity, value, 14, p.sub, Typeface.DEFAULT);
            v.setSingleLine(true);
            LinearLayout.LayoutParams valueLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            valueLp.setMarginStart(dp(10));
            row.addView(v, valueLp);
        }
        if (chevron) row.addView(menu.chevron());

        row.setBackground(menu.ripple());
        SettingsMenu.dipOnPress(row, icon, SettingsMenu.PRESS_ICON);
        row.setOnClickListener(v -> {
            if (menu.animating) return;
            menu.sharedIcon = tile ? icon : null;
            onClick.run();
            menu.sharedIcon = null;
        });
        return row;
    }

    /** The home's search: a rounded field that opens the search page. */
    private View searchPill(String hint) {
        Fluid.Palette p = pal();
        LinearLayout pill = new LinearLayout(activity);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(p.card);
        shape.setCornerRadius(dp(24));
        shape.setStroke(Math.max(1, dp(1)), p.rim);
        pill.setBackground(shape);
        pill.setPadding(dp(18), 0, dp(18), 0);
        ImageView glass = new ImageView(activity);
        glass.setImageDrawable(PatchIcons.line("search", p.sub, density, 20, 2.2f));
        pill.addView(glass, new LinearLayout.LayoutParams(dp(20), dp(20)));
        TextView words = Fluid.text(activity, hint, 16, p.sub, Typeface.DEFAULT);
        words.setSingleLine(true);
        LinearLayout.LayoutParams wordsLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        wordsLp.setMarginStart(dp(10));
        pill.addView(words, wordsLp);
        pill.setContentDescription(hint);
        pill.setClickable(true);
        pill.setOnClickListener(v -> {
            if (!menu.animating) menu.push(menu.search::buildSearchPage, true);
        });
        SettingsMenu.dipOnPress(pill, pill, SettingsMenu.PRESS_BUTTON);
        return pill;
    }
}
