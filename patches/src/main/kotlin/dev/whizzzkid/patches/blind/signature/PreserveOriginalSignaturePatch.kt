package dev.whizzzkid.patches.blind.signature

import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.retainOriginalV1Signature
import app.morphe.patcher.patch.retainOriginalV2Signature
import dev.whizzzkid.patches.shared.Constants.COMPATIBILITY_BLIND

/**
 * Retains the original v1 and v2 APK signature blocks when patching Blind so startup
 * certificate-reading checks do not fail after re-signing.
 */
@Suppress("unused")
val preserveOriginalSignaturePatch = patch(
    name = "Preserve original signature",
    description = "Retains the original APK v1/v2 signature blocks so Blind passes startup certificate checks.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_BLIND)

    execute {
        retainOriginalV1Signature()
        retainOriginalV2Signature()
    }
}
