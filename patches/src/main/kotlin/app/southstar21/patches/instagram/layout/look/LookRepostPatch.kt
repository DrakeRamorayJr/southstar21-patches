package app.southstar21.patches.instagram.layout.look

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.resource.ResourceType
import app.morphe.patcher.resource.hasResourceId
import app.morphe.patcher.resource.resourceId
import app.southstar21.patches.instagram.misc.extension.sharedExtensionPatch
import app.southstar21.patches.instagram.shared.isOwnCode
import app.southstar21.util.reportHook
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val REPOST_ICONS = "Lapp/southstar21/extension/instagram/look/RepostIcons;"

/**
 * The feed's repost button is a keyframes animation with its colors baked in, loaded by a static
 * (Context, int) method that returns the drawable. Where the button's light file is picked, each
 * such call gets a call to RepostIcons.loaded right after it, with the context, the raw id and
 * the drawable, so the extension can tint it once as it is made.
 */
internal val lookRepostPatch = bytecodePatch {
    dependsOn(sharedExtensionPatch)

    execute {
        // The light files' ids: only the method that picks between them and the dark ones (the
        // feed button's, which follows the app's mode) is hooked.
        val names = listOf("repost_light", "unrepost_light")
        if (!names.all { hasResourceId(ResourceType.RAW, it) }) {
            reportHook(LOOK_PATCH, "repost icon", false, "no raw $names")
            return@execute
        }
        val ids = names.map { resourceId(ResourceType.RAW, it).toInt() }.toSet()
        val hits = mutableListOf<Pair<ClassDef, Method>>()
        classDefForEach { classDef ->
            if (isOwnCode(classDef.type)) return@classDefForEach
            classDef.methods.forEach { method ->
                val holds = method.implementation?.instructions?.any {
                    it.opcode in NARROW_CONSTS && (it as NarrowLiteralInstruction).narrowLiteral in ids
                } == true
                if (holds) hits += classDef to method
            }
        }
        // The loader returns Instagram's keyframes drawable: a Drawable that also listens to its animator.
        val drawables = mutableMapOf<String, Boolean>()
        fun isKeyframesDrawable(type: String) = drawables.getOrPut(type) {
            val c = classDefByOrNull(type)
            c != null && c.superclass == "Landroid/graphics/drawable/Drawable;" &&
                "Landroid/animation/ValueAnimator\$AnimatorUpdateListener;" in c.interfaces
        }
        var count = 0
        for ((classDef, method) in hits) {
            val mutable = mutableClassDefBy(classDef).methods.first {
                it.name == method.name && it.returnType == method.returnType &&
                    it.parameterTypes == method.parameterTypes
            }
            val list = mutable.instructions
            for (i in list.indices.reversed()) {
                val ins = list[i]
                if (ins.opcode != Opcode.INVOKE_STATIC) continue
                val ref = (ins as ReferenceInstruction).reference as MethodReference
                if (ref.parameterTypes.map(CharSequence::toString) != listOf("Landroid/content/Context;", "I")) continue
                if (!isKeyframesDrawable(ref.returnType)) continue
                val next = list.getOrNull(i + 1) ?: continue
                if (next.opcode != Opcode.MOVE_RESULT_OBJECT) continue
                val call = ins as FiveRegisterInstruction
                val ctx = call.registerC
                val id = call.registerD
                val result = (next as OneRegisterInstruction).registerA
                if (result == ctx || result == id || maxOf(ctx, id, result) > 15) continue
                mutable.addInstructions(
                    i + 2,
                    "invoke-static { v$ctx, v$id, v$result }, " +
                        "$REPOST_ICONS->loaded(Landroid/content/Context;ILjava/lang/Object;)V",
                )
                count++
            }
        }
        println("Look: repost icon hooked $count call(s) in ${hits.size} method(s)")
        reportHook(LOOK_PATCH, "repost icon", count > 0, "no loader call in ${hits.size} method(s)")
    }
}
