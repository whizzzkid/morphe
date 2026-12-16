package dev.whizzzkid.patches.blind.analytics

import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceXml
import dev.whizzzkid.patches.shared.Constants.COMPATIBILITY_BLIND
import dev.whizzzkid.patches.shared.neutralizeSdkMethods
import dev.whizzzkid.patches.shared.removeManifestComponentsByPrefix
import dev.whizzzkid.patches.shared.setApplicationMetaData

/**
 * Java package prefixes of analytics and attribution SDKs bundled in Blind.
 */
private val ANALYTICS_SDK_PACKAGES = listOf(
    "com.appsflyer.",
    "com.facebook.appevents.",
    "com.amazonaws.mobileconnectors.pinpoint.",
    "com.amazonaws.mobileconnectors.amazonmobileanalytics.",
    "com.amplifyframework.analytics.",
    "com.google.firebase.analytics.",
    "com.google.android.gms.measurement.",
)

private val ANALYTICS_SDK_DESCRIPTORS = ANALYTICS_SDK_PACKAGES.map { pkg -> "L${pkg.replace('.', '/')}" }

private val UMP_SDK_DESCRIPTORS = listOf("Lcom/google/android/ump/")
private val APPLOVIN_CMP_DESCRIPTORS = listOf("Lcom/applovin/")

/**
 * Google UMP `ConsentInformation.ConsentStatus.NOT_REQUIRED` value so consent prompts complete
 * immediately without displaying a data-collection banner.
 */
private const val UMP_CONSENT_NOT_REQUIRED = 1

/**
 * Manifest `<meta-data>` flags that opt out of Facebook AppEvents, Google Ads ID, and Firebase Analytics.
 */
private val ANALYTICS_OPT_OUT_META_DATA = mapOf(
    "com.facebook.sdk.AutoInitEnabled" to "false",
    "com.facebook.sdk.AutoLogAppEventsEnabled" to "false",
    "com.facebook.sdk.AdvertiserIDCollectionEnabled" to "false",
    "google_analytics_adid_collection_enabled" to "false",
    "google_analytics_ssaid_collection_enabled" to "false",
    "google_analytics_default_allow_ad_personalization_signals" to "false",
    "firebase_analytics_collection_deactivated" to "true",
    "firebase_analytics_collection_enabled" to "false",
)

/**
 * Fire-and-forget analytics and attribution upload methods safe to short-circuit without
 * deadlocking app startup.
 */
private val ANALYTICS_VOID_METHODS = setOf(
    "logEvent",
    "trackEvent",
    "logPurchase",
    "setUserProperty",
    "setUserId",
    "setAnalyticsCollectionEnabled",
    "recordEvent",
    "submitEvents",
    "flush",
    "activateApp",
    "sendPushNotificationData",
    "sendLocation",
)

private val ANALYTICS_FALSE_METHODS = setOf(
    "isEnabled",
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
 * Disables analytics and attribution SDKs (AppsFlyer, Facebook AppEvents, AWS Amplify / Pinpoint,
 * Firebase Analytics, GMS Measurement) and UMP/CMP consent banners in Blind.
 */
@Suppress("unused")
val disableBlindAnalyticsPatch = patch(
    name = "Disable analytics",
    description = "Disables AppsFlyer, Facebook, AWS Amplify, and Firebase Analytics tracking in Blind.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_BLIND)

    execute {
        resourceXml("AndroidManifest.xml").use { manifest ->
            // Strip only background services/receivers; keep ContentProviders so startup never throws.
            removeManifestComponentsByPrefix(
                manifest = manifest,
                classPrefixes = ANALYTICS_SDK_PACKAGES,
                componentTags = listOf("service", "receiver"),
            )
            setApplicationMetaData(manifest, ANALYTICS_OPT_OUT_META_DATA)
        }

        neutralizeSdkMethods(
            descriptorPrefixes = ANALYTICS_SDK_DESCRIPTORS,
            voidMethodNames = ANALYTICS_VOID_METHODS,
            falseMethodNames = ANALYTICS_FALSE_METHODS,
        )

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
