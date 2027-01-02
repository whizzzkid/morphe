package dev.whizzzkid.patches.wayfair.ads

import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceXml
import dev.whizzzkid.patches.shared.Constants.COMPATIBILITY_WAYFAIR
import dev.whizzzkid.patches.shared.neutralizeSdkMethods
import dev.whizzzkid.patches.shared.removeManifestComponentsByPrefix

/**
 * Java package prefixes of retail-media and sponsored-listing ad SDKs whose ad activities can be
 * stripped safely from `AndroidManifest.xml` while leaving initialization providers intact.
 */
private val RETAIL_MEDIA_SDK_PACKAGES = listOf(
    "com.criteo.",
    "com.promoteiq.",
    "com.koddi.",
    "com.citrusad.",
)

private val RETAIL_MEDIA_SDK_DESCRIPTORS =
    RETAIL_MEDIA_SDK_PACKAGES.map { pkg -> "L${pkg.replace('.', '/')}" }

/**
 * Fire-and-forget sponsored-listing fetch/refresh/beacon methods safe to short-circuit without
 * stalling boot callbacks or breaking organic product listing responses.
 *
 * Intentionally excludes model getters like `isSponsored()` so paid placements are never disguised
 * as organic results when a first-party sponsored card slips through.
 */
private val SPONSORED_VOID_METHODS = setOf(
    "loadSponsored",
    "loadBanner",
    "showBanner",
    "fetchDemand",
    "sendImpression",
    "trackImpression",
    "trackClick",
    "sendBeacon",
    "reportImpression",
    "reportClick",
    "startAutoRefresh",
    "autoRefresh",
)

/**
 * Feature-gate and ad-readiness checks forced to `false` so sponsored modules are skipped cleanly.
 */
private val SPONSORED_FALSE_METHODS = setOf(
    "isSponsoredContentEnabled",
    "isSponsoredEnabled",
    "shouldShowSponsored",
    "hasSponsoredContent",
    "isAdAvailable",
    "isAdReady",
)

/**
 * Opt-in patch that suppresses retail-media sponsored-listing SDKs in Wayfair.
 *
 * First-party sponsored-product card filtering requires inspecting Wayfair's concrete GraphQL DTO
 * and adapter classes from a local APK; this patch provides safe SDK-level suppression without
 * masking `"Sponsored"` labels on any organic/paid fallback items.
 */
@Suppress("unused")
val hideSponsoredContentPatch = patch(
    name = "Hide sponsored content",
    description = "Opt-in suppression of retail-media and sponsored-listing SDKs without hiding Sponsored labels.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_WAYFAIR)

    execute {
        resourceXml("AndroidManifest.xml").use { manifest ->
            // Strip only ad activities; keep providers/services intact for boot safety.
            removeManifestComponentsByPrefix(
                manifest = manifest,
                classPrefixes = RETAIL_MEDIA_SDK_PACKAGES,
                componentTags = listOf("activity"),
            )
        }

        neutralizeSdkMethods(
            descriptorPrefixes = RETAIL_MEDIA_SDK_DESCRIPTORS,
            voidMethodNames = SPONSORED_VOID_METHODS,
            falseMethodNames = SPONSORED_FALSE_METHODS,
        )
    }
}
