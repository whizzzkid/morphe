package dev.whizzzkid.patches.brickblast.tracking

import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceXml
import dev.whizzzkid.patches.brickblast.shared.neutralizeSdkMethods
import dev.whizzzkid.patches.brickblast.shared.removeManifestComponentsByPrefix
import dev.whizzzkid.patches.brickblast.shared.setApplicationMetaData
import dev.whizzzkid.patches.shared.Constants.COMPATIBILITY_BRICK_BLAST

/**
 * Java package prefixes of attribution and user-tracking SDKs bundled in Brick Blast.
 */
private val TRACKING_SDK_PACKAGES = listOf(
    "com.adjust.sdk.",
    "com.facebook.appevents.",
    "com.iab.omid.",
    "com.android.installreferrer.",
    "com.google.android.gms.ads.identifier.",
    "com.google.android.gms.appset.",
)

private val TRACKING_SDK_DESCRIPTORS = TRACKING_SDK_PACKAGES.map { pkg -> "L${pkg.replace('.', '/')}" }

/**
 * Manifest `<meta-data>` flags that disable Facebook SDK auto-init/logging and Google Ads ID collection.
 */
private val TRACKING_OPT_OUT_META_DATA = mapOf(
    "com.facebook.sdk.AutoInitEnabled" to "false",
    "com.facebook.sdk.AutoLogAppEventsEnabled" to "false",
    "com.facebook.sdk.AdvertiserIDCollectionEnabled" to "false",
    "google_analytics_adid_collection_enabled" to "false",
    "google_analytics_ssaid_collection_enabled" to "false",
    "google_analytics_default_allow_ad_personalization_signals" to "false",
)

private val TRACKING_VOID_METHODS = setOf(
    "onCreate",
    "onResume",
    "onPause",
    "trackEvent",
    "trackAdRevenue",
    "trackPlayStoreSubscription",
    "trackThirdPartySharing",
    "trackMeasurementConsent",
    "logEvent",
    "logPurchase",
    "activateApp",
    "flush",
    "startConnection",
    "sendFirstPackages",
)

private val TRACKING_FALSE_METHODS = setOf(
    "isEnabled",
    "isActive",
    "getAutoLogAppEventsEnabled",
    "getAdvertiserIDCollectionEnabled",
)

private val TRACKING_NULL_METHODS = setOf(
    "getAdvertisingIdInfo",
    "getAdid",
    "getGoogleAdId",
)

/**
 * Disables attribution and user-tracking SDKs (Adjust, Facebook AppEvents, IAB OMID,
 * Install Referrer, and Advertising ID collection) in Brick Blast.
 */
@Suppress("unused")
val disableTrackingPatch = patch(
    name = "Disable tracking",
    description = "Disables attribution, advertising ID collection, and user-tracking SDKs in Brick Blast.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_BRICK_BLAST)

    execute {
        resourceXml("AndroidManifest.xml").use { manifest ->
            removeManifestComponentsByPrefix(manifest, TRACKING_SDK_PACKAGES)
            setApplicationMetaData(manifest, TRACKING_OPT_OUT_META_DATA)
        }

        neutralizeSdkMethods(
            descriptorPrefixes = TRACKING_SDK_DESCRIPTORS,
            voidMethodNames = TRACKING_VOID_METHODS,
            falseMethodNames = TRACKING_FALSE_METHODS,
            nullMethodNames = TRACKING_NULL_METHODS,
        )
    }
}
