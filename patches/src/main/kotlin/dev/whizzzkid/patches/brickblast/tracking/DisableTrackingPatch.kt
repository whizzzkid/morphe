package dev.whizzzkid.patches.brickblast.tracking

import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceXml
import dev.whizzzkid.patches.brickblast.shared.neutralizeSdkMethods
import dev.whizzzkid.patches.brickblast.shared.removeManifestComponentsByPrefix
import dev.whizzzkid.patches.brickblast.shared.setApplicationMetaData
import dev.whizzzkid.patches.shared.Constants.COMPATIBILITY_BRICK_BLAST

/**
 * Java package prefixes of attribution and user-tracking SDKs safe to neutralize without
 * deadlocking boot-time listeners (such as InstallReferrerClient or AdvertisingIdClient).
 */
private val TRACKING_SDK_PACKAGES = listOf(
    "com.adjust.sdk.",
    "com.facebook.appevents.",
    "com.iab.omid.",
)

private val TRACKING_SDK_DESCRIPTORS = TRACKING_SDK_PACKAGES.map { pkg -> "L${pkg.replace('.', '/')}" }

private val UMP_SDK_DESCRIPTORS = listOf("Lcom/google/android/ump/")
private val APPLOVIN_CMP_DESCRIPTORS = listOf("Lcom/applovin/")

/**
 * Google UMP `ConsentInformation.ConsentStatus.NOT_REQUIRED` value so `loadAndShowConsentFormIfRequired`
 * completes immediately without showing the data-collection consent banner.
 */
private const val UMP_CONSENT_NOT_REQUIRED = 1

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

/**
 * Fire-and-forget attribution/event upload methods (excludes lifecycle and async connection hooks).
 */
private val TRACKING_VOID_METHODS = setOf(
    "trackEvent",
    "trackAdRevenue",
    "trackPlayStoreSubscription",
    "trackThirdPartySharing",
    "trackMeasurementConsent",
    "logEvent",
    "logPurchase",
    "activateApp",
    "flush",
    "sendFirstPackages",
)

private val TRACKING_FALSE_METHODS = setOf(
    "isEnabled",
    "isActive",
    "getAutoLogAppEventsEnabled",
    "getAdvertiserIDCollectionEnabled",
)

private val UMP_FALSE_METHODS = setOf(
    "isConsentFormAvailable",
    "canRequestAds",
)

private val UMP_INT_RETURNS = mapOf(
    "getConsentStatus" to UMP_CONSENT_NOT_REQUIRED,
)

private val APPLOVIN_CMP_FALSE_METHODS = setOf(
    "hasSupportedCmp",
    "hasUserConsent",
)

/**
 * Disables attribution, user-tracking SDKs (Adjust, Facebook AppEvents, IAB OMID),
 * and UMP/CMP data-collection consent banners in Brick Blast.
 */
@Suppress("unused")
val disableTrackingPatch = patch(
    name = "Disable tracking",
    description = "Disables attribution, user-tracking SDKs, and data-collection consent banners in Brick Blast.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_BRICK_BLAST)

    execute {
        resourceXml("AndroidManifest.xml").use { manifest ->
            removeManifestComponentsByPrefix(
                manifest = manifest,
                classPrefixes = TRACKING_SDK_PACKAGES,
                componentTags = listOf("service", "receiver"),
            )
            setApplicationMetaData(manifest, TRACKING_OPT_OUT_META_DATA)
        }

        neutralizeSdkMethods(
            descriptorPrefixes = TRACKING_SDK_DESCRIPTORS,
            voidMethodNames = TRACKING_VOID_METHODS,
            falseMethodNames = TRACKING_FALSE_METHODS,
        )

        // Bypass Google UMP and AppLovin CMP data-collection banners while keeping callbacks intact.
        neutralizeSdkMethods(
            descriptorPrefixes = UMP_SDK_DESCRIPTORS,
            falseMethodNames = UMP_FALSE_METHODS,
            intMethodReturnValues = UMP_INT_RETURNS,
        )
        neutralizeSdkMethods(
            descriptorPrefixes = APPLOVIN_CMP_DESCRIPTORS,
            falseMethodNames = APPLOVIN_CMP_FALSE_METHODS,
        )
    }
}
