@file:Suppress("ktlint:standard:filename")

package app.southstar21.patches.instagram.misc.buildexpired

import app.morphe.patcher.Fingerprint

/**
 * The lockout manager is handed the build's age in days as its int parameter, and shows the
 * popup once that reaches 7 or 14 depending on its flags.
 */
internal object SnoozeExpirationManagerInitFingerprint : Fingerprint(
    classFingerprint = Fingerprint(
        strings = listOf("snooze_expiration_lockout_manager"),
        returnType = "Z",
    ),
    name = "<init>",
    parameters = listOf("L", "L", "L", "L", "L", "L", "L", "L", "L", "I", "Z", "Z"),
)
