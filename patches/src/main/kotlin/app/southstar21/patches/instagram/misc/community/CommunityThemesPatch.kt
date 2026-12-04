package app.southstar21.patches.instagram.misc.community

import app.morphe.patcher.patch.bytecodePatch
import app.southstar21.patches.instagram.layout.liquidglass.liquidGlassNavBarPatch
import app.southstar21.patches.instagram.misc.extension.markPatchIncluded
import app.southstar21.patches.instagram.misc.extension.sharedExtensionPatch
import app.southstar21.patches.instagram.shared.Constants.COMPATIBILITY_INSTAGRAM

private const val EXTENSION_CLASS =
    "Lapp/southstar21/extension/instagram/community/CommunityPatch;"

@Suppress("unused")
val communityThemesPatch = bytecodePatch(
    name = "Community themes",
    description = "Beta. Adds Community to the settings menu: Liquid Glass bar themes shared by other people. " +
            "Try one on your bar, add the ones you like, rate them and share your own builds. " +
            "Before you turn it on: Community talks to the southstar21 Patches server (patches.southstar21.dev). " +
            "Opening it loads themes from there, adding a theme sends a random id made for your install, and " +
            "sharing or rating needs a Google or GitHub sign-in. Nothing is sent until you open Community and " +
            "agree, and your Instagram account is never used or sent. Privacy policy: " +
            "github.com/southstar21dev/southstar21-patches-community/blob/main/PRIVACY.md",
    default = false
) {
    compatibleWith(COMPATIBILITY_INSTAGRAM)

    // The themes are glass bar builds, shown and tried with the glass bar's own garage.
    dependsOn(sharedExtensionPatch, liquidGlassNavBarPatch)

    execute {
        markPatchIncluded(EXTENSION_CLASS)
    }
}
