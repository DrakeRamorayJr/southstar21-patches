package app.southstar21.extension.instagram.compat;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;

import app.southstar21.extension.instagram.InstagramHooks;
import app.southstar21.extension.instagram.liquidglass.LiquidGlassNavBarPatch;
import app.southstar21.extension.instagram.reels.DisableReelsPatch;
import app.southstar21.extension.instagram.settings.Settings;

/**
 * Settings of other patch sources that are known to break these patches, found by patching
 * Instagram with both and trying each one. Only HushGram so far. The menu lists the ones that
 * are on, with where to turn them off, and a toast says so once when a new one shows up.
 */
public final class Compatibility {
    /** Ids of the clashes the toast already told about. Not a setting, so Reset leaves it alone. */
    private static final String SEEN_KEY = "compat_hushgram_seen";
    private static final long TOAST_DELAY_MS = 2500;

    private static boolean checkedThisRun;

    private Compatibility() {
    }

    /** A HushGram setting that breaks one of these patches while both are on. */
    public static final class Clash {
        final String id;
        /** The setting's name, as HushGram's settings show it. */
        public final String setting;
        /** The section of HushGram's settings it's in. */
        public final String section;
        /** What goes wrong in these patches. */
        public final String problem;
        /** Whether HushGram needs Instagram restarted after it's changed. */
        public final boolean restart;
        private final BooleanSupplier hushOn;
        private final BooleanSupplier oursOn;

        Clash(String id, String setting, String section, String problem, boolean restart,
              BooleanSupplier hushOn, BooleanSupplier oursOn) {
            this.id = id;
            this.setting = setting;
            this.section = section;
            this.problem = problem;
            this.restart = restart;
            this.hushOn = hushOn;
            this.oursOn = oursOn;
        }

        /** Where to turn it off, e.g. "HushGram settings > Tab bar > Glass tab bar". */
        public String where() {
            return "HushGram settings > " + section + " > " + setting;
        }

        boolean active() {
            try {
                return oursOn.getAsBoolean() && hushOn.getAsBoolean();
            } catch (Throwable t) {
                return false;
            }
        }
    }

    private static final String TAB_BAR = "Tab bar";
    private static final String REELS = "Reels";

    /** Every known clash, in the order the menu lists them. */
    private static List<Clash> all() {
        BooleanSupplier bar = LiquidGlassNavBarPatch::barActive;
        return Arrays.asList(
                new Clash("glass_tab_bar", "Glass tab bar", TAB_BAR,
                        "HushGram restyles the same tab bar as the Navigation bar patch. The two fight over its "
                                + "size and the bar disappears.",
                        true,
                        () -> HushGram.inBuild("glassTabBar") && HushGram.bool("hushgram_glass_tab_bar", false),
                        bar),
                new Clash("slide_tabs", "Slide across the tabs", TAB_BAR,
                        "Dragging along the bar moves HushGram's highlight, and the glass selection stays put.",
                        true,
                        () -> HushGram.inBuild("glassTabBar")
                                && HushGram.bool("hushgram_glass_tab_bar_slide", false),
                        bar),
                new Clash("hide_on_scroll", "Hide the tab bar as you scroll", TAB_BAR,
                        "The bar doesn't slide all the way off: a strip of it and the blur under it stay at "
                                + "the bottom of the screen.",
                        true,
                        () -> HushGram.inBuild("glassTabBar")
                                && HushGram.bool("hushgram_glass_tab_bar_hide_on_scroll", false),
                        bar),
                new Clash("hide_on_reels", "Hide the tab bar on Reels", TAB_BAR,
                        "On Reels the bar doesn't slide all the way off: a strip of it stays at the bottom of "
                                + "the screen.",
                        true,
                        () -> !"NEVER".equals(HushGram.string("hushgram_glass_tab_bar_reels_hide", "NEVER")),
                        bar),
                new Clash("blur_reel_bars", "Blur the bars around a reel", REELS,
                        "On Reels the bar turns white and its icons disappear. Blur under Reels (Liquid Glass "
                                + "> Reels) blurs that part of the reel instead.",
                        false,
                        () -> HushGram.inBuild("reelBlurBars") && HushGram.bool("hushgram_blur_reel_bars", false),
                        () -> LiquidGlassNavBarPatch.barActive() && !LiquidGlassNavBarPatch.reelsBlurActive()),
                new Clash("fit_reel", "Show the whole reel", REELS,
                        "Does nothing while Blur under Reels (Liquid Glass > Reels) is on: it zooms every reel "
                                + "to fill the screen. Turn off one of the two.",
                        false,
                        () -> HushGram.inBuild("fullScreenBars") && HushGram.bool("hushgram_fit_reel_screen", false),
                        LiquidGlassNavBarPatch::reelsBlurActive)
        );
    }

    public static boolean hushGramInstalled() {
        return HushGram.installed();
    }

    /** HushGram paused or in safe mode, so none of its settings can clash. */
    public static boolean hushGramPaused() {
        return HushGram.installed() && HushGram.paused();
    }

    /** The clashes that are on right now. Empty without HushGram, or while it's paused. */
    public static List<Clash> active() {
        List<Clash> active = new ArrayList<>();
        if (!HushGram.installed() || HushGram.paused()) return active;
        for (Clash clash : all()) if (clash.active()) active.add(clash);
        return active;
    }

    /**
     * HushGram patches that can't be applied next to these patches, as a sentence for the menu,
     * or null. Disable Reels hooks the same Instagram code as two of HushGram's patches, so
     * Morphe Manager reports those two as failed.
     */
    public static String patchingNote() {
        if (!HushGram.installed() || !DisableReelsPatch.SETTINGS.isIncluded()) return null;
        return "HushGram's Hide suggested posts and Stop Reels scrolling can't be patched in together with "
                + "Disable Reels, so Morphe Manager reports them as failed. To use them, leave out Disable "
                + "Reels when you patch. Disable Reels has its own Stop scrolling option.";
    }

    /** Opens HushGram's settings. False if it couldn't. */
    public static boolean openHushGramSettings(Activity activity) {
        return HushGram.openSettings(activity);
    }

    /**
     * Once per launch, a little after Instagram is on screen: a toast if a clash is on that the
     * toast hasn't told about before. Turning one off and on again doesn't bring the toast back.
     */
    public static void checkOnLaunch(Activity activity) {
        if (checkedThisRun) return;
        checkedThisRun = true;
        if (!HushGram.installed()) return;
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            try {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                List<Clash> active = active();
                Set<String> now = new HashSet<>();
                for (Clash clash : active) now.add(clash.id);
                Set<String> seen = Settings.storedSet(SEEN_KEY);
                if (seen.containsAll(now)) return;
                seen.addAll(now);
                Settings.storeSet(SEEN_KEY, seen);
                // Android cuts a toast off after two lines, so it stays short. Glass tab bar comes
                // first: it hides the tab bar, and with it the way to the patches menu on the profile.
                String message;
                if (now.contains("glass_tab_bar")) {
                    message = "HushGram's Glass tab bar hides the tab bar. Turn it off in HushGram.";
                } else if (active.size() == 1) {
                    message = "A HushGram setting clashes with southstar21 Patches. See Compatibility.";
                } else {
                    message = active.size() + " HushGram settings clash with southstar21 Patches. See Compatibility.";
                }
                Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
            } catch (Throwable t) {
                Log.e(InstagramHooks.TAG, "Compatibility check failed", t);
            }
        }, TOAST_DELAY_MS);
    }
}
