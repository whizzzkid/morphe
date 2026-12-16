package dev.whizzzkid.patches.blind.ads

import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceXml
import dev.whizzzkid.patches.shared.Constants.COMPATIBILITY_BLIND
import dev.whizzzkid.patches.shared.neutralizeSdkMethods
import dev.whizzzkid.patches.shared.removeManifestComponentsByPrefix
import dev.whizzzkid.patches.shared.removeManifestPermissions

/**
 * Advertising permissions declared by Blind and its bundled ad mediation SDKs.
 */
private val AD_PERMISSIONS = setOf(
    "com.google.android.gms.permission.AD_ID",
    "android.permission.ACCESS_ADSERVICES_AD_ID",
    "android.permission.ACCESS_ADSERVICES_ATTRIBUTION",
    "android.permission.ACCESS_ADSERVICES_TOPICS",
)

/**
 * Java package prefixes of ad network, mediation, and header-bidding SDKs bundled in Blind.
 */
private val AD_SDK_PACKAGES = listOf(
    "com.google.android.gms.ads.",
    "com.applovin.",
    "com.ironsource.",
    "com.inmobi.",
    "com.amazon.device.ads.",
    "com.amazon.aps.",
    "com.facebook.ads.",
    "org.prebid.mobile.",
    "com.iab.omid.",
)

private val AD_SDK_DESCRIPTORS = AD_SDK_PACKAGES.map { pkg -> "L${pkg.replace('.', '/')}" }

/**
 * Non-blocking banner and header-bidding refresh methods safe to short-circuit on startup.
 */
private val AD_VOID_METHODS = setOf(
    "loadBanner",
    "showBanner",
    "startAutoRefresh",
    "fetchDemand",
    "autoRefresh",
)

/**
 * Ad readiness checks forced to `false` so Blind skips displaying ad units cleanly.
 */
private val AD_FALSE_METHODS = setOf(
    "isReady",
    "isLoaded",
    "isAdReady",
    "isInterstitialReady",
    "isRewardedVideoAvailable",
    "canShow",
    "showAd",
)

/**
 * Removes ads in Blind by stripping ad permissions and ad activities while forcing ad readiness
 * checks to `false`, preserving SDK initialization providers and async startup callbacks.
 */
@Suppress("unused")
val removeBlindAdsPatch = patch(
    name = "Remove ads",
    description = "Disables ad display, header bidding, and ad activities in Blind.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_BLIND)

    execute {
        resourceXml("AndroidManifest.xml").use { manifest ->
            removeManifestPermissions(manifest, AD_PERMISSIONS)
            // Strip only ad activities; keep providers/services so mediation init never crashes on boot.
            removeManifestComponentsByPrefix(
                manifest = manifest,
                classPrefixes = AD_SDK_PACKAGES,
                componentTags = listOf("activity"),
            )
        }

        neutralizeSdkMethods(
            descriptorPrefixes = AD_SDK_DESCRIPTORS,
            voidMethodNames = AD_VOID_METHODS,
            falseMethodNames = AD_FALSE_METHODS,
        )
    }
}
