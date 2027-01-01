package dev.whizzzkid.patches.common.tracking

import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceXml
import dev.whizzzkid.patches.shared.Constants.SUPPORTED_APPS
import dev.whizzzkid.patches.shared.neutralizeSdkMethods
import dev.whizzzkid.patches.shared.removeManifestComponentsByPrefix
import dev.whizzzkid.patches.shared.setApplicationMetaData

/**
 * Java package prefixes of attribution and analytics SDKs whose background `<service>` and
 * `<receiver>` declarations can be stripped safely from `AndroidManifest.xml`.
 *
 * Excludes SDKs that schedule `JobService`/`JobIntentService` components during intact init flows
 * (e.g. Salesforce Marketing Cloud `MCService` and AltBeacon `ScanJob`, which throw
 * `IllegalArgumentException: No such service` on API 26+ if stripped, or carry transactional push
 * services like `MCFirebaseMessagingService`).
 */
private val MANIFEST_STRIP_TRACKING_PACKAGES = listOf(
    "com.adjust.sdk.",
    "com.appsflyer.",
    "com.facebook.appevents.",
    "com.iab.omid.",
    "com.amazonaws.mobileconnectors.pinpoint.",
    "com.amazonaws.mobileconnectors.amazonmobileanalytics.",
    "com.amplifyframework.analytics.",
    "com.google.firebase.analytics.",
    "com.google.android.gms.measurement.",
    "com.google.android.gms.analytics.",
    "com.google.android.gms.tagmanager.",
    "com.microsoft.clarity.",
    "com.microsoft.appcenter.analytics.",
    "com.snowplowanalytics.",
    "com.sensorsdata.analytics.android.",
)

/**
 * Additional tracking/proximity SDKs neutralized in bytecode only so their manifest services
 * (JobScheduler targets and transactional push receivers) do not crash on API 26+.
 */
private val BYTECODE_ONLY_TRACKING_PACKAGES = listOf(
    "com.salesforce.marketingcloud.",
    "com.exacttarget.",
    "org.altbeacon.beacon.",
    "com.adobe.marketing.mobile.",
    "com.fullstory.",
)

private val TRACKING_SDK_DESCRIPTORS =
    (MANIFEST_STRIP_TRACKING_PACKAGES + BYTECODE_ONLY_TRACKING_PACKAGES).map { pkg ->
        "L${pkg.replace('.', '/')}"
    }

private val SNOWPLOW_SDK_DESCRIPTORS = listOf("Lcom/snowplowanalytics/")
private val FULLSTORY_SDK_DESCRIPTORS = listOf("Lcom/fullstory/")
private val UMP_SDK_DESCRIPTORS = listOf("Lcom/google/android/ump/")
private val APPLOVIN_CMP_DESCRIPTORS = listOf("Lcom/applovin/")

/**
 * Google UMP `ConsentInformation.ConsentStatus.NOT_REQUIRED` value so `loadAndShowConsentFormIfRequired`
 * completes immediately without showing a data-collection consent banner.
 */
private const val UMP_CONSENT_NOT_REQUIRED = 1

/**
 * Manifest `<meta-data>` flags that opt out of Facebook AppEvents, Google Ads ID, and Firebase Analytics.
 *
 * Intentionally preserves `com.facebook.sdk.AutoInitEnabled` so apps using Facebook Login do not
 * crash on startup with `FacebookSdkNotInitializedException`.
 */
private val TRACKING_OPT_OUT_META_DATA = mapOf(
    "com.facebook.sdk.AutoLogAppEventsEnabled" to "false",
    "com.facebook.sdk.AdvertiserIDCollectionEnabled" to "false",
    "google_analytics_adid_collection_enabled" to "false",
    "google_analytics_ssaid_collection_enabled" to "false",
    "google_analytics_default_allow_ad_personalization_signals" to "false",
    "google_analytics_automatic_screen_reporting_enabled" to "false",
    "firebase_analytics_collection_deactivated" to "true",
    "firebase_analytics_collection_enabled" to "false",
)

/**
 * Fire-and-forget attribution, analytics, and beacon tracking methods (excludes lifecycle and async
 * connection/initialization callbacks such as `MarketingCloudSdk.init` and `requestSdk`).
 */
private val TRACKING_VOID_METHODS = setOf(
    "trackEvent",
    "trackAdRevenue",
    "trackPlayStoreSubscription",
    "trackThirdPartySharing",
    "trackMeasurementConsent",
    "trackPageView",
    "trackScreenView",
    "trackStructuredEvent",
    "trackSelfDescribingEvent",
    "trackCartContents",
    "trackCartConversion",
    "trackInboxOpenEvent",
    "trackMessageOpened",
    "logEvent",
    "logPurchase",
    "setUserProperty",
    "setUserId",
    "setAnalyticsCollectionEnabled",
    "setAnalyticsEnabled",
    "recordEvent",
    "submitEvents",
    "activateApp",
    "flush",
    "sendFirstPackages",
    "sendPushNotificationData",
    "sendLocation",
    "dispatchLocalHits",
    "reportActivityStart",
    "reportActivityStop",
    "pushEvent",
    "sendCustomEvent",
    "setCustomTag",
    "setCustomUserId",
    "setCustomSessionId",
    "startMonitoringBeaconsInRegion",
    "startRangingBeaconsInRegion",
    "startMonitoring",
    "startRanging",
    "scheduleAfterBackgroundWakeup",
    "applySettingsToScheduledJob",
    "scheduleOfImmediateScanJob",
    "track",
    "trackAction",
    "trackState",
    "collectPii",
    "sendQueuedHits",
    "trackAppInstall",
    "trackInstallation",
    "trackChannelEvent",
    "trackViewScreen",
    "trackViewAppClick",
    "trackTimerEnd",
    "profileSet",
    "profileSetOnce",
    "profileIncrement",
    "profileAppend",
    "flushSync",
)

private val TRACKING_FALSE_METHODS = setOf(
    "isEnabled",
    "isActive",
    "isAnalyticsEnabled",
    "isPiAnalyticsEnabled",
    "isGeofenceMessagingEnabled",
    "isProximityMessagingEnabled",
    "getAutoLogAppEventsEnabled",
    "getAdvertiserIDCollectionEnabled",
)

/**
 * Snowplow Android Tracker v2+ emitter dispatch methods (`Tracker.track` returns `UUID`, so
 * suppressing `Emitter.attemptEmit` stops outbound uploads without breaking return values).
 */
private val SNOWPLOW_VOID_METHODS = setOf(
    "attemptEmit",
)

/**
 * FullStory session-replay API methods (`FS.event`, `FS.identify`, `FS.setUserVars`, `FS.log`)
 * scoped strictly to `com.fullstory.*` so common method names never match unrelated SDKs.
 */
private val FULLSTORY_VOID_METHODS = setOf(
    "event",
    "identify",
    "setUserVars",
    "log",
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
 * Disables attribution, analytics, user-tracking SDKs, and UMP/CMP data-collection consent
 * banners across all supported apps.
 */
@Suppress("unused")
val disableTrackingPatch = patch(
    name = "Disable tracking & analytics",
    description = "Disables attribution, analytics SDKs, and data-collection consent banners.",
    default = true,
) {
    compatibleWith(*SUPPORTED_APPS)

    execute {
        resourceXml("AndroidManifest.xml").use { manifest ->
            // Strip only safe background services/receivers; keep ContentProviders and JobScheduler/push services.
            removeManifestComponentsByPrefix(
                manifest = manifest,
                classPrefixes = MANIFEST_STRIP_TRACKING_PACKAGES,
                componentTags = listOf("service", "receiver"),
            )
            setApplicationMetaData(manifest, TRACKING_OPT_OUT_META_DATA)
        }

        neutralizeSdkMethods(
            descriptorPrefixes = TRACKING_SDK_DESCRIPTORS,
            voidMethodNames = TRACKING_VOID_METHODS,
            falseMethodNames = TRACKING_FALSE_METHODS,
        )

        neutralizeSdkMethods(
            descriptorPrefixes = SNOWPLOW_SDK_DESCRIPTORS,
            voidMethodNames = SNOWPLOW_VOID_METHODS,
        )

        neutralizeSdkMethods(
            descriptorPrefixes = FULLSTORY_SDK_DESCRIPTORS,
            voidMethodNames = FULLSTORY_VOID_METHODS,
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
