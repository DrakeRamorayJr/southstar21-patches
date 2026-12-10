package app.southstar21.patches.instagram.layout.liquidglass

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.intOption
import app.southstar21.patches.instagram.misc.extension.markPatchIncluded
import app.southstar21.patches.instagram.misc.extension.sharedExtensionPatch
import app.southstar21.patches.instagram.shared.Constants.COMPATIBILITY_INSTAGRAM

@Suppress("unused")
val liquidGlassNavBarPatch = bytecodePatch(
    name = "Liquid Glass navigation bar",
    description = "Turns the bottom tab bar into a floating iOS 26 style Liquid Glass pill " +
            "with live background blur and edge refraction. " +
            "Refraction needs Android 13+, blur needs Android 12+, older versions get a tinted pill.",
    default = true
) {
    compatibleWith(COMPATIBILITY_INSTAGRAM)

    dependsOn(sharedExtensionPatch)

    val blurRadius by intOption(
        key = "blurRadius",
        default = 4,
        values = mapOf(
            "Clear" to 2,
            "Default" to 4,
            "Frosted" to 12,
        ),
        title = "Blur radius",
        description = "Blur applied to content behind the bar, in dp.",
        required = true,
    ) { it!! in 0..40 }

    val refractionStrength by intOption(
        key = "refractionStrength",
        default = 60,
        values = mapOf(
            "Off" to 0,
            "Subtle" to 30,
            "Default" to 60,
            "Strong" to 100,
        ),
        title = "Refraction strength",
        description = "How strongly the glass edge bends the content behind it, from 0 to 100.",
        required = true,
    ) { it!! in 0..100 }

    val extendContent by booleanOption(
        key = "extendContentBehindBar",
        default = true,
        title = "Extend content behind bar",
        description = "Lets feeds scroll underneath the bar so there is something to see through the glass. " +
                "Turn off if the last item of a list ends up hidden.",
        required = true,
    )

    execute {
        BlurRadiusFingerprint.method.addInstructions(
            0,
            """
                const/16 v0, $blurRadius
                return v0
            """
        )

        RefractionStrengthFingerprint.method.addInstructions(
            0,
            """
                const/16 v0, $refractionStrength
                return v0
            """
        )

        ExtendContentFingerprint.method.addInstructions(
            0,
            """
                const/4 v0, ${if (extendContent == true) 1 else 0}
                return v0
            """
        )

        // Feed videos play in SurfaceViews, separate layers the glass can't record: over a
        // video the bar couldn't blur. Every answer of the player's SurfaceView check goes
        // through the extension, which can pick Instagram's own TextureView path instead.
        // Optional: if a build reshapes the player, the glass still patches, just without this.
        runCatching { UseSurfaceViewFingerprint.method }.getOrNull()?.apply {
            val returns = instructions.withIndex()
                .filter { it.value.opcode == Opcode.RETURN }
                .map { it.index }
            check(returns.isNotEmpty()) { "$name returns nothing" }
            returns.asReversed().forEach { index ->
                val register = (instructions[index] as OneRegisterInstruction).registerA
                replaceInstruction(index, "invoke-static { v$register }, $EXTENSION_CLASS->useSurfaceView(Z)Z")
                addInstructions(
                    index + 1,
                    """
                        move-result v$register
                        return v$register
                    """
                )
            }
        }

        // Each Reels viewer (the tab's, or one opened from a post, a profile or Explore) reports
        // its view as it's made, so the Reels full screen finds an opened reel without searching
        // the screen while the bar is away. Optional too: without it only the Reels tab fills.
        val viewerCreated = app.southstar21.patches.instagram.layout.reels.ClipsViewerFragmentOnViewCreatedFingerprint
        runCatching { viewerCreated.method }.getOrNull()?.addInstructions(
            0,
            "invoke-static/range { p1 .. p1 }, $EXTENSION_CLASS->onReelsViewerCreated(Landroid/view/View;)V",
        )

        // Instagram puts the margin above the navigation bar back on its main containers at
        // every fragment change (the comments opening, a sheet closing). A full screen reel has
        // taken that margin: each one set goes through the extension, which keeps the taken one
        // at 0, so the reel isn't laid out again. Optional: without it the margin is taken back
        // after Instagram sets it, as before.
        runCatching { NavigationGapFingerprint.method }.getOrNull()?.apply {
            val calls = instructions.withIndex().filter { (_, instruction) ->
                instruction.opcode == Opcode.INVOKE_STATIC &&
                    ((instruction as ReferenceInstruction).reference as MethodReference).isMarginSetter()
            }.map { it.index }
            calls.asReversed().forEach { index ->
                val call = instructions[index] as FiveRegisterInstruction
                addInstructions(
                    index,
                    """
                        invoke-static { v${call.registerC}, v${call.registerD} }, $EXTENSION_CLASS->navigationGap(Landroid/view/View;I)I
                        move-result v${call.registerD}
                    """
                )
            }
        }

        markPatchIncluded(EXTENSION_CLASS)
    }
}
