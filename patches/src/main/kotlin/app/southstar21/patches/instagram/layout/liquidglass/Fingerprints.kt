package app.southstar21.patches.instagram.layout.liquidglass

import app.morphe.patcher.Fingerprint
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

internal const val EXTENSION_CLASS =
    "Lapp/southstar21/extension/instagram/liquidglass/LiquidGlassNavBarPatch;"

internal object BlurRadiusFingerprint : Fingerprint(
    definingClass = EXTENSION_CLASS,
    name = "blurRadiusDp",
    returnType = "I",
)

internal object RefractionStrengthFingerprint : Fingerprint(
    definingClass = EXTENSION_CLASS,
    name = "refractionPercent",
    returnType = "I",
)

internal object ExtendContentFingerprint : Fingerprint(
    definingClass = EXTENSION_CLASS,
    name = "extendContentBehindBar",
    returnType = "Z",
)

/**
 * The video player's "play in a SurfaceView" check (IgGrootPlayer, `public final ()Z`): true when
 * Instagram's config picks SurfaceView playback, unless the video's container enforces a
 * TextureView. It's the only method calling the container's `getEnforceTextureView()`, a name
 * that survives obfuscation.
 */
internal object UseSurfaceViewFingerprint : Fingerprint(
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "Z",
    parameters = listOf(),
    custom = { method, _ ->
        method.implementation?.instructions?.any { instruction ->
            ((instruction as? ReferenceInstruction)?.reference as? MethodReference)
                ?.name == "getEnforceTextureView"
        } == true
    },
)

/** A static `(View, int)V` call: Instagram's helper that sets a view's bottom margin. */
internal fun MethodReference.isMarginSetter() =
    returnType == "V" && parameterTypes.map { it.toString() } == listOf("Landroid/view/View;", "I")

/**
 * Instagram's back stack listener that puts the margin above the navigation bar back on its main
 * containers (the center coordinator and a few others), at every fragment change: `(II)V`, the
 * second the navigation bar's height. It finds each container with the activity's findViewById,
 * reads the top fragment's view, and passes each container with the margin to the same static
 * `(View, int)V` helper.
 */
internal object NavigationGapFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf("I", "I"),
    custom = { method, _ ->
        val instructions = method.implementation?.instructions?.toList() ?: emptyList()
        val calls = instructions.mapNotNull { (it as? ReferenceInstruction)?.reference as? MethodReference }
        calls.any { it.definingClass == "Landroid/app/Activity;" && it.name == "findViewById" } &&
            instructions.any { instruction ->
                ((instruction as? ReferenceInstruction)?.reference as? FieldReference)
                    ?.let { it.definingClass == "Landroidx/fragment/app/Fragment;" && it.name == "mView" } == true
            } &&
            calls.filter { it.isMarginSetter() }
                .groupingBy { it.definingClass + "->" + it.name }
                .eachCount().values.any { it >= 3 }
    },
)
