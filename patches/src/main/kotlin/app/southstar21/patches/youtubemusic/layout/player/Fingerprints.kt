package app.southstar21.patches.youtubemusic.layout.player

import app.morphe.patcher.Fingerprint
import com.android.tools.smali.dexlib2.AccessFlags

private const val WATCH_WHILE_LAYOUT = "Lcom/google/android/apps/youtube/music/watchpage/ui/WatchWhileLayout;"

/** The time bar's setup of one of its time text paints: (paint, color, alignRight). */
internal object TimeBarTextPaintFingerprint : Fingerprint(
    definingClass = "Lcom/google/android/apps/youtube/music/watchpage/MusicPlaybackControlsTimeBar;",
    accessFlags = listOf(AccessFlags.PRIVATE, AccessFlags.FINAL),
    returnType = "V",
    parameters = listOf("Landroid/graphics/Paint;", "I", "Z"),
)

/**
 * WatchWhileLayout's method that moves the player to a new state (an enum: DISMISSED,
 * MINIMIZED, MAXIMIZED_NOW_PLAYING...). Its only public method taking just one object, the state.
 */
internal object PlayerStateFingerprint : Fingerprint(
    definingClass = WATCH_WHILE_LAYOUT,
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "V",
    custom = { method, _ ->
        val parameters = method.parameterTypes.map { it.toString() }
        parameters.size == 1 && parameters[0].startsWith("L") &&
            !parameters[0].startsWith("Landroid/") && !parameters[0].startsWith("Ljava/")
    },
)

internal object WatchWhileLayoutTouchFingerprint : Fingerprint(
    definingClass = WATCH_WHILE_LAYOUT,
    name = "dispatchTouchEvent",
    returnType = "Z",
    parameters = listOf("Landroid/view/MotionEvent;"),
)

/**
 * The Litho text component: its constructor names it. Its methods build the text it shows
 * with one static call, given the conversion context (which holds the component's path).
 */
internal object TextComponentFingerprint : Fingerprint(
    name = "<init>",
    strings = listOf("TextComponent"),
)

/**
 * The Elements converter that applies a component's layout style from YouTube Music's server
 * data (sizes, minimum sizes, margins, padding, flex), given the conversion context.
 */
internal object LayoutStyleFingerprint : Fingerprint(
    returnType = "V",
    custom = { method, classDef ->
        val parameters = method.parameterTypes.map { it.toString() }
        parameters.size == 6 && parameters[2] == "Ljava/lang/String;" &&
            parameters[3] == "Ljava/lang/Object;" &&
            classDef.methods.any { it.parameterTypes.size == 2 && it.parameterTypes[0] == "F" && it.parameterTypes[1] == "Landroid/util/DisplayMetrics;" }
    },
)
