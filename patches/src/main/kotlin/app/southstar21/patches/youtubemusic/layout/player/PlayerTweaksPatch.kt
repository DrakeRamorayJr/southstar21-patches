package app.southstar21.patches.youtubemusic.layout.player

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.smali.ExternalLabel
import app.southstar21.patches.youtubemusic.misc.extension.markYouTubeMusicPatchIncluded
import app.southstar21.patches.youtubemusic.misc.extension.requireGmsCoreSupport
import app.southstar21.patches.youtubemusic.misc.extension.youTubeMusicSharedExtensionPatch
import app.southstar21.patches.youtubemusic.shared.Constants.COMPATIBILITY_YOUTUBE_MUSIC
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction35c
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val EXTENSION_CLASS =
    "Lapp/southstar21/extension/youtubemusic/player/PlayerTweaksPatch;"

@Suppress("unused")
val youTubeMusicPlayerTweaksPatch = bytecodePatch(
    name = "Player tweaks",
    description = "Adds player options to the southstar21 Patches menu in the top bar: the buttons under the " +
        "song with only their icons, no album art in the player and the mini player, bigger times under " +
        "the seek bar, and the player staying open when you start a mix from it. " +
        "Requires Morphe Patches with GmsCore support, applied together in Expert mode.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_YOUTUBE_MUSIC)

    dependsOn(youTubeMusicSharedExtensionPatch)

    execute {
        // The times' text size, once YouTube Music has set up the paint.
        TimeBarTextPaintFingerprint.method.apply {
            instructions.withIndex().filter { it.value.opcode == Opcode.RETURN_VOID }.map { it.index }
                .asReversed().forEach { index ->
                    addInstructions(
                        index,
                        "invoke-static/range { p1 .. p1 }, $EXTENSION_CLASS->timeTextPaint(Landroid/graphics/Paint;)V",
                    )
                }
        }

        // Every player state change asks the extension first; it may keep the player open.
        PlayerStateFingerprint.method.apply {
            val first = implementation!!.instructions.first()
            addInstructionsWithLabels(
                0,
                """
                    invoke-static/range { p1 .. p1 }, $EXTENSION_CLASS->allowPlayerState(Ljava/lang/Object;)Z
                    move-result v0
                    if-nez v0, :allowed
                    return-void
                """,
                ExternalLabel("allowed", first),
            )
        }

        // Touches on the main layout, to notice taps on the buttons under the song.
        WatchWhileLayoutTouchFingerprint.method.addInstructions(
            0,
            "invoke-static/range { p1 .. p1 }, $EXTENSION_CLASS->onPlayerTouch(Landroid/view/MotionEvent;)V",
        )

        // The labels of the buttons under the song: every text a Litho text component builds
        // goes through the extension, with the component's context set just before.
        var textCalls = 0
        mutableClassDefBy(TextComponentFingerprint.originalClassDef).methods.forEach { method ->
            val calls = method.instructions.withIndex().filter { (_, instruction) ->
                val ref = (instruction as? ReferenceInstruction)?.reference as? MethodReference
                (instruction.opcode == Opcode.INVOKE_STATIC || instruction.opcode == Opcode.INVOKE_STATIC_RANGE) &&
                    ref != null && ref.returnType == "Ljava/lang/CharSequence;" && ref.parameterTypes.size >= 10
            }.map { it.index }
            calls.asReversed().forEach { index ->
                val call = method.instructions[index]
                val moveResult = method.instructions.getOrNull(index + 1)
                if (moveResult?.opcode != Opcode.MOVE_RESULT_OBJECT) return@forEach
                val context = when (call) {
                    is RegisterRangeInstruction -> call.startRegister
                    is Instruction35c -> call.registerC
                    else -> return@forEach
                }
                val text = (moveResult as OneRegisterInstruction).registerA
                method.addInstructions(
                    index + 2,
                    """
                        invoke-static/range { v$text .. v$text }, $EXTENSION_CLASS->lithoText(Ljava/lang/CharSequence;)Ljava/lang/CharSequence;
                        move-result-object v$text
                    """,
                )
                method.addInstructions(
                    index,
                    "invoke-static/range { v$context .. v$context }, $EXTENSION_CLASS->lithoTextContext(Ljava/lang/Object;)V",
                )
                textCalls++
            }
        }
        if (textCalls == 0) throw PatchException("Couldn't find where Litho texts are built")

        // The buttons' layout from the server: the extension leaves out the labels' style (their
        // margin) and the buttons' minimum width, and gives the like button's animation the
        // other icons' size. The style's getters are obfuscated, but read in a fixed order: a
        // check then its size, for the flex basis, the width, the height, the maximum width and
        // height, then the minimum width.
        LayoutStyleFingerprint.method.apply {
            val getters = instructions.mapNotNull { instruction ->
                ((instruction as? ReferenceInstruction)?.reference as? MethodReference)
                    ?.takeIf { instruction.opcode == Opcode.INVOKE_INTERFACE && it.parameterTypes.isEmpty() }
            }.distinctBy { it.name }
            val sizeType = getters.firstOrNull { it.returnType.startsWith("L") }?.returnType
            val sizes = getters.zipWithNext().filter { (check, size) ->
                check.returnType == "Z" && size.returnType == sizeType
            }
            // Without the expected layout, the labels still go and the buttons keep their sizes.
            val names = if (sizes.size >= 6) {
                listOf(sizes[1].first, sizes[1].second, sizes[2].first, sizes[2].second, sizes[5].first)
                    .joinToString(",") { it.name }
            } else {
                ""
            }
            Fingerprint(
                definingClass = EXTENSION_CLASS,
                name = "layoutStyleGetters",
                returnType = "Ljava/lang/String;",
                parameters = listOf(),
            ).method.addInstructions(
                0,
                """
                    const-string v0, "$names"
                    return-object v0
                """,
            )

            val first = implementation!!.instructions.first()
            addInstructionsWithLabels(
                0,
                """
                    invoke-static/range { p2 .. p2 }, $EXTENSION_CLASS->lithoTextContext(Ljava/lang/Object;)V
                    invoke-static/range { p4 .. p4 }, $EXTENSION_CLASS->layoutStyle(Ljava/lang/Object;)Ljava/lang/Object;
                    move-result-object p4
                    if-nez p4, :apply
                    return-void
                """,
                ExternalLabel("apply", first),
            )
        }

        markYouTubeMusicPatchIncluded(EXTENSION_CLASS)
    }

    // Stops the build without Morphe Patches' GmsCore support (see requireGmsCoreSupport).
    finalize {
        requireGmsCoreSupport()
    }
}
