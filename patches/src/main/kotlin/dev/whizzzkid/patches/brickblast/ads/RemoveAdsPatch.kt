package dev.whizzzkid.patches.brickblast.ads

import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceXml
import dev.whizzzkid.patches.brickblast.shared.neutralizeSdkMethods
import dev.whizzzkid.patches.brickblast.shared.removeManifestComponentsByPrefix
import dev.whizzzkid.patches.brickblast.shared.removeManifestPermissions
import dev.whizzzkid.patches.shared.Constants.COMPATIBILITY_BRICK_BLAST

/**
 * Advertising permissions declared by Brick Blast and its bundled ad mediation SDKs.
 */
private val AD_PERMISSIONS = setOf(
    "com.google.android.gms.permission.AD_ID",
    "android.permission.ACCESS_ADSERVICES_AD_ID",
    "android.permission.ACCESS_ADSERVICES_ATTRIBUTION",
    "android.permission.ACCESS_ADSERVICES_TOPICS",
)

/**
 * Java package prefixes of ad mediation and ad network SDKs bundled in Brick Blast.
 */
private val AD_SDK_PACKAGES = listOf(
    "com.applovin.",
    "com.appodeal.",
    "com.explorestack.",
    "io.bidmachine.",
    "com.google.android.gms.ads.",
    "com.ironsource.",
    "com.unity3d.ads.",
    "com.unity3d.services.ads.",
    "com.amazon.device.ads.",
    "com.amazon.aps.",
    "com.chartboost.",
    "com.facebook.ads.",
    "com.fyber.",
    "com.hyprmx.",
    "com.inmobi.",
    "com.mbridge.",
    "com.my.target.",
    "io.presage.",
    "com.ogury.",
    "com.bytedance.sdk.openadsdk.",
    "net.pubnative.",
    "com.smaato.",
    "tv.superawesome.",
    "com.tapjoy.",
    "com.vungle.",
    "com.yandex.mobile.ads.",
    "jp.maio.",
)

private val AD_SDK_DESCRIPTORS = AD_SDK_PACKAGES.map { pkg -> "L${pkg.replace('.', '/')}" }

/**
 * Non-blocking banner presentation methods safe to short-circuit without stalling boot callbacks.
 */
private val AD_VOID_METHODS = setOf(
    "loadBanner",
    "showBanner",
    "startAutoRefresh",
)

/**
 * Ad readiness checks forced to `false` so the game skips fullscreen and app-open ad flows cleanly.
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
 * Removes ads in Brick Blast by stripping ad permissions and ad activities while forcing ad
 * readiness checks to `false`, preserving SDK initialization callbacks so boot does not stall.
 */
@Suppress("unused")
val removeAdsPatch = patch(
    name = "Remove ads",
    description = "Disables ad display and ad activities in Brick Blast without blocking boot callbacks.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_BRICK_BLAST)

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
