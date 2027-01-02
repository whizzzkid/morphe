package dev.whizzzkid.patches.common.share

import app.morphe.patcher.patch.patch
import dev.whizzzkid.patches.shared.Constants.SUPPORTED_APPS
import dev.whizzzkid.patches.shared.MethodCallSignature
import dev.whizzzkid.patches.shared.redirectMethodCallsToStatic

private const val EXTENSION_DESCRIPTOR_PREFIX = "Ldev/whizzzkid/extension/"
private const val SANITIZER_CLASS = "Ldev/whizzzkid/extension/common/share/ShareUrlSanitizer;"
private const val ANDROID_INTENT = "Landroid/content/Intent;"
private const val ANDROID_CLIP_DATA = "Landroid/content/ClipData;"
private const val JAVA_STRING = "Ljava/lang/String;"
private const val JAVA_CHAR_SEQUENCE = "Ljava/lang/CharSequence;"

/**
 * Android share and clipboard entry points redirected to [ShareUrlSanitizer] so tracking query
 * parameters are stripped before text reaches the system share sheet or clipboard.
 */
private val SHARE_CALL_MAPPINGS = mapOf(
    MethodCallSignature(
        definingClass = ANDROID_INTENT,
        name = "putExtra",
        parameterTypes = listOf(JAVA_STRING, JAVA_STRING),
        returnType = ANDROID_INTENT,
    ) to MethodCallSignature(
        definingClass = SANITIZER_CLASS,
        name = "putExtra",
        parameterTypes = listOf(ANDROID_INTENT, JAVA_STRING, JAVA_STRING),
        returnType = ANDROID_INTENT,
    ),
    MethodCallSignature(
        definingClass = ANDROID_INTENT,
        name = "putExtra",
        parameterTypes = listOf(JAVA_STRING, JAVA_CHAR_SEQUENCE),
        returnType = ANDROID_INTENT,
    ) to MethodCallSignature(
        definingClass = SANITIZER_CLASS,
        name = "putExtra",
        parameterTypes = listOf(ANDROID_INTENT, JAVA_STRING, JAVA_CHAR_SEQUENCE),
        returnType = ANDROID_INTENT,
    ),
    MethodCallSignature(
        definingClass = ANDROID_CLIP_DATA,
        name = "newPlainText",
        parameterTypes = listOf(JAVA_CHAR_SEQUENCE, JAVA_CHAR_SEQUENCE),
        returnType = ANDROID_CLIP_DATA,
    ) to MethodCallSignature(
        definingClass = SANITIZER_CLASS,
        name = "newPlainText",
        parameterTypes = listOf(JAVA_CHAR_SEQUENCE, JAVA_CHAR_SEQUENCE),
        returnType = ANDROID_CLIP_DATA,
    ),
)

/**
 * Strips tracking query parameters (such as `utm_*`, `ign`, `fbclid`, `gclid`, and `share_*`)
 * from shared and copied URLs while preserving functional parameters like `id_listing`.
 */
@Suppress("unused")
val sanitizeShareUrlsPatch = patch(
    name = "Sanitize share URLs",
    description = "Removes tracking query parameters (such as utm_* and ign) from shared and copied URLs.",
    default = true,
) {
    compatibleWith(*SUPPORTED_APPS)
    extendWith("extensions/extension.mpe")

    execute {
        redirectMethodCallsToStatic(
            callMappings = SHARE_CALL_MAPPINGS,
            excludedClassPrefixes = listOf(EXTENSION_DESCRIPTOR_PREFIX),
        )
    }
}
