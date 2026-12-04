package app.southstar21.extension.youtubemusic.settings;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * The settings of the southstar21 Patches menu, stored in YouTube Music's own preferences.
 * Values read while drawing are kept in fields, so a frame never waits on the preferences.
 * Whoever changes a setting redraws what shows it (see SettingsMenu).
 */
public final class Settings {
    private static final String PREFERENCES = "southstar21_patches";
    private static final String KEY_LIGHTWEIGHT_GLASS = "liquid_glass_lightweight";
    private static final String KEY_PLAYER_COLOR_ENABLED = "player_color_enabled";
    private static final String KEY_PLAYER_COLOR_CHOICE = "player_color_choice";
    private static final String KEY_HIDE_ASK_MUSIC = "hide_ask_music";
    private static final String KEY_WELCOME_SHOWN = "welcome_shown";
    private static final String KEY_QUEUE_COLOR = "player_color_queue";
    private static final String KEY_NOTIFICATION_REPEAT = "notification_repeat";
    private static final String KEY_NOTIFICATION_HIDE_ART = "notification_hide_art";
    private static final String KEY_ICON_ONLY_BUTTONS = "player_icon_only_buttons";
    private static final String KEY_HIDE_COVER = "player_hide_cover";
    private static final String KEY_TIME_SIZE = "player_time_size";
    private static final String KEY_KEEP_PLAYER_ON_MIX = "player_keep_open_on_mix";
    private static final String KEY_HIDE_HOME_BACKGROUND = "hide_home_background";
    private static final String KEY_MENU_BUTTON = "menu_button_shown";

    private static SharedPreferences preferences;
    private static Context appContext;
    private static volatile boolean lightweightGlass = true;
    private static volatile boolean playerColorEnabled;
    private static volatile int playerColorChoice;
    private static volatile boolean hideAskMusic = true;
    private static volatile boolean queueColor;
    private static volatile boolean notificationRepeat = true;
    private static volatile boolean notificationHideArt;
    private static volatile boolean iconOnlyButtons;
    private static volatile boolean hideCover;
    private static volatile int timeSize;
    private static volatile boolean keepPlayerOnMix = true;
    private static volatile boolean hideHomeBackground = true;
    private static volatile boolean menuButton = true;

    private Settings() {
    }

    /** Loads the stored values. Safe to call again. */
    public static void init(Context context) {
        if (preferences != null) return;
        appContext = context.getApplicationContext();
        preferences = appContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
        lightweightGlass = preferences.getBoolean(KEY_LIGHTWEIGHT_GLASS, true);
        playerColorEnabled = preferences.getBoolean(KEY_PLAYER_COLOR_ENABLED, false);
        playerColorChoice = preferences.getInt(KEY_PLAYER_COLOR_CHOICE, 0);
        hideAskMusic = preferences.getBoolean(KEY_HIDE_ASK_MUSIC, true);
        queueColor = preferences.getBoolean(KEY_QUEUE_COLOR, false);
        notificationRepeat = preferences.getBoolean(KEY_NOTIFICATION_REPEAT, true);
        notificationHideArt = preferences.getBoolean(KEY_NOTIFICATION_HIDE_ART, false);
        iconOnlyButtons = preferences.getBoolean(KEY_ICON_ONLY_BUTTONS, false);
        hideCover = preferences.getBoolean(KEY_HIDE_COVER, false);
        timeSize = preferences.getInt(KEY_TIME_SIZE, 0);
        keepPlayerOnMix = preferences.getBoolean(KEY_KEEP_PLAYER_ON_MIX, true);
        hideHomeBackground = preferences.getBoolean(KEY_HIDE_HOME_BACKGROUND, true);
        menuButton = preferences.getBoolean(KEY_MENU_BUTTON, true);
    }

    /**
     * Some hooks run before the main activity has focus (YouTube Music colors its player while
     * starting up), so this loads the preferences from the application if init() hasn't run yet.
     */
    private static void ensureLoaded() {
        if (preferences != null) return;
        try {
            Context app = (Context) Class.forName("android.app.ActivityThread")
                    .getMethod("currentApplication").invoke(null);
            if (app != null) init(app);
        } catch (Throwable ignored) {
            // The defaults stand until the activity calls init().
        }
    }

    /** The application, or null this early. */
    public static Context context() {
        ensureLoaded();
        return appContext;
    }

    /**
     * Lightweight glass: one blur and painted shading everywhere, no refraction shaders, no
     * edge blur. Off: the full Liquid Glass effect. On by default.
     */
    public static boolean lightweightGlass() {
        return lightweightGlass;
    }

    public static void setLightweightGlass(boolean on) {
        if (lightweightGlass == on) return;
        lightweightGlass = on;
        if (preferences != null) preferences.edit().putBoolean(KEY_LIGHTWEIGHT_GLASS, on).apply();
    }

    /** Disable dynamic player color is switched on in the menu (off by default, even once the patch is included). */
    public static boolean playerColorEnabled() {
        ensureLoaded();
        return playerColorEnabled;
    }

    public static void setPlayerColorEnabled(boolean on) {
        playerColorEnabled = on;
        if (preferences != null) preferences.edit().putBoolean(KEY_PLAYER_COLOR_ENABLED, on).apply();
    }

    /** The player's neutral color, an index into PlayerColorPatch.COLOR_NAMES. */
    public static int playerColorChoice() {
        ensureLoaded();
        return playerColorChoice;
    }

    public static void setPlayerColorChoice(int choice) {
        playerColorChoice = choice;
        if (preferences != null) preferences.edit().putInt(KEY_PLAYER_COLOR_CHOICE, choice).apply();
    }

    /** Hide Ask Music button is switched on (on by default, once the patch is included). */
    public static boolean hideAskMusic() {
        ensureLoaded();
        return hideAskMusic;
    }

    public static void setHideAskMusic(boolean on) {
        hideAskMusic = on;
        if (preferences != null) preferences.edit().putBoolean(KEY_HIDE_ASK_MUSIC, on).apply();
    }

    /**
     * The Up next sheet keeps the neutral color too (Disable dynamic player color). Off by
     * default: it's a separate choice from the player's own background.
     */
    public static boolean queueColor() {
        ensureLoaded();
        return queueColor;
    }

    public static void setQueueColor(boolean on) {
        queueColor = on;
        put(KEY_QUEUE_COLOR, on);
    }

    /** Notification tweaks: the repeat button takes the like button's place. On by default. */
    public static boolean notificationRepeat() {
        ensureLoaded();
        return notificationRepeat;
    }

    public static void setNotificationRepeat(boolean on) {
        notificationRepeat = on;
        put(KEY_NOTIFICATION_REPEAT, on);
    }

    /** Notification tweaks: no album art in the notification and on the lock screen. */
    public static boolean notificationHideArt() {
        ensureLoaded();
        return notificationHideArt;
    }

    public static void setNotificationHideArt(boolean on) {
        notificationHideArt = on;
        put(KEY_NOTIFICATION_HIDE_ART, on);
    }

    /** Player tweaks: the buttons under the song (like, lyrics, save...) show only their icons. */
    public static boolean iconOnlyButtons() {
        ensureLoaded();
        return iconOnlyButtons;
    }

    public static void setIconOnlyButtons(boolean on) {
        iconOnlyButtons = on;
        put(KEY_ICON_ONLY_BUTTONS, on);
    }

    /** Player tweaks: no album art in the player and the mini player. */
    public static boolean hideCover() {
        ensureLoaded();
        return hideCover;
    }

    public static void setHideCover(boolean on) {
        hideCover = on;
        put(KEY_HIDE_COVER, on);
    }

    /** Player tweaks: the size of the times under the seek bar, an index into PlayerTweaksPatch.TIME_SIZES. */
    public static int timeSize() {
        ensureLoaded();
        return timeSize;
    }

    public static void setTimeSize(int size) {
        timeSize = size;
        if (preferences != null) preferences.edit().putInt(KEY_TIME_SIZE, size).apply();
    }

    /** Player tweaks: starting a mix from the player leaves it open. On by default. */
    public static boolean keepPlayerOnMix() {
        ensureLoaded();
        return keepPlayerOnMix;
    }

    public static void setKeepPlayerOnMix(boolean on) {
        keepPlayerOnMix = on;
        put(KEY_KEEP_PLAYER_ON_MIX, on);
    }

    /** Hide Home background: Home's colored top is plain. On by default, once the patch is included. */
    public static boolean hideHomeBackground() {
        ensureLoaded();
        return hideHomeBackground;
    }

    public static void setHideHomeBackground(boolean on) {
        hideHomeBackground = on;
        put(KEY_HIDE_HOME_BACKGROUND, on);
    }

    /**
     * The menu's button in the top bar shows. Off, the menu opens only by long-pressing the
     * YouTube Music logo (which always works).
     */
    public static boolean menuButton() {
        ensureLoaded();
        return menuButton;
    }

    public static void setMenuButton(boolean on) {
        menuButton = on;
        put(KEY_MENU_BUTTON, on);
    }

    private static void put(String key, boolean value) {
        if (preferences != null) preferences.edit().putBoolean(key, value).apply();
    }

    /**
     * Whether the welcome (see {@link WelcomeBanner}) was shown already. Not a setting: resetting
     * the settings leaves it alone. True while the preferences aren't loaded, so it never shows then.
     */
    static boolean welcomeShown() {
        return preferences == null || preferences.getBoolean(KEY_WELCOME_SHOWN, false);
    }

    static void setWelcomeShown() {
        if (preferences != null) preferences.edit().putBoolean(KEY_WELCOME_SHOWN, true).apply();
    }
}
