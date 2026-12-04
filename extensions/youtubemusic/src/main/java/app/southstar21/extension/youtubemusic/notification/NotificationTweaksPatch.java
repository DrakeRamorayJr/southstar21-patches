package app.southstar21.extension.youtubemusic.notification;

import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.util.Log;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import app.southstar21.extension.youtubemusic.YouTubeMusicHooks;
import app.southstar21.extension.youtubemusic.settings.Settings;

/**
 * Notification tweaks: the playback notification (and the media controls on the lock screen and
 * in quick settings) gets the repeat button where the like button was, and can leave out the
 * album art.
 * <p>
 * YouTube Music gives its media session a list of custom buttons (like, shuffle, repeat,
 * dislike...); the system shows the first ones that are switched on next to play/pause, previous
 * and next. The patch passes that list through {@link #customActions(List)} each time it's built.
 * Repeat is YouTube Music's own button, so pressing it works as in the app: off, all, one.
 * <p>
 * The album art reaches the system twice: in the session's metadata and as the notification's
 * large icon. Both go through this class.
 */
@SuppressWarnings("unused")
public final class NotificationTweaksPatch {
    private static final String LIKE = "thumbs_up_action";
    private static final String REPEAT = "loop_mode_action";

    private static final String[] ART_KEYS = {
            MediaMetadata.METADATA_KEY_ART,
            MediaMetadata.METADATA_KEY_ALBUM_ART,
            MediaMetadata.METADATA_KEY_DISPLAY_ICON,
    };
    private static final String[] ART_URI_KEYS = {
            MediaMetadata.METADATA_KEY_ART_URI,
            MediaMetadata.METADATA_KEY_ALBUM_ART_URI,
            MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI,
    };

    /** The method that gives a button's action name, per button class. */
    private static final Map<Class<?>, Method> idMethods = new HashMap<>();

    private NotificationTweaksPatch() {
    }

    /** The patch makes this return true. */
    public static boolean isIncluded() {
        return false;
    }

    /**
     * The name of the method that gives a button's action name ("thumbs_up_action"...). The patch
     * replaces this with the name it found where YouTube Music builds the buttons.
     */
    public static String actionNameMethod() {
        return "";
    }

    /**
     * Called by the patch with YouTube Music's list of custom buttons, in its order, before it
     * picks the ones that show. Returns the list to use: with repeat in like's place, if asked.
     */
    public static List<?> customActions(List<?> actions) {
        try {
            if (!isIncluded() || actions == null || !Settings.notificationRepeat()) return actions;
            int like = -1, repeat = -1;
            for (int i = 0; i < actions.size(); i++) {
                String name = actionName(actions.get(i));
                if (LIKE.equals(name)) like = i;
                else if (REPEAT.equals(name)) repeat = i;
            }
            if (like < 0 || repeat < 0) return actions;
            List<Object> reordered = new ArrayList<>(actions);
            Object repeatAction = reordered.remove(repeat);
            if (repeat < like) like--;
            reordered.set(like, repeatAction);
            return reordered;
        } catch (Throwable t) {
            Log.e(YouTubeMusicHooks.TAG, "Notification buttons", t);
            return actions;
        }
    }

    private static String actionName(Object action) {
        if (action == null) return null;
        Class<?> type = action.getClass();
        Method method = idMethods.get(type);
        if (method == null && !idMethods.containsKey(type)) {
            try {
                method = type.getMethod(actionNameMethod());
                if (method.getReturnType() != String.class) method = null;
            } catch (NoSuchMethodException e) {
                method = null;
            }
            idMethods.put(type, method);
        }
        if (method == null) return null;
        try {
            Object name = method.invoke(action);
            return name instanceof String ? (String) name : null;
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * Called by the patch with the metadata YouTube Music gives its media session. Without the
     * album art, if asked; the title, artist and duration stay.
     */
    public static MediaMetadata metadata(MediaMetadata metadata) {
        try {
            if (!isIncluded() || metadata == null || !Settings.notificationHideArt()) return metadata;
            MediaMetadata.Builder builder = new MediaMetadata.Builder(metadata);
            for (String key : ART_KEYS) {
                if (metadata.containsKey(key)) builder.putBitmap(key, null);
            }
            for (String key : ART_URI_KEYS) {
                if (metadata.containsKey(key)) builder.putString(key, null);
            }
            return builder.build();
        } catch (Throwable t) {
            Log.e(YouTubeMusicHooks.TAG, "Notification metadata", t);
            return metadata;
        }
    }

    /**
     * Called by the patch with the album art YouTube Music puts on the playback notification as
     * its large icon. The system shows it when the session has no art, so it goes too.
     */
    public static Bitmap largeIcon(Bitmap art) {
        if (!isIncluded()) return art;
        return Settings.notificationHideArt() ? null : art;
    }
}
