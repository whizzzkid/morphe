package dev.whizzzkid.patches.common.telemetry

import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceXml
import dev.whizzzkid.patches.shared.Constants.SUPPORTED_APPS
import dev.whizzzkid.patches.shared.neutralizeSdkMethods
import dev.whizzzkid.patches.shared.removeManifestComponentsByPrefix
import dev.whizzzkid.patches.shared.setApplicationMetaData

/**
 * Java package prefixes of crash reporting and performance telemetry SDKs across supported apps.
 */
private val TELEMETRY_SDK_PACKAGES = listOf(
    "com.google.firebase.crashlytics.",
    "com.google.firebase.perf.",
    "com.google.firebase.sessions.",
    "com.microsoft.appcenter.crashes.",
)

private val TELEMETRY_SDK_DESCRIPTORS = TELEMETRY_SDK_PACKAGES.map { pkg -> "L${pkg.replace('.', '/')}" }

/**
 * Manifest `<meta-data>` flags that deactivate Crashlytics and Firebase Performance collection.
 */
private val TELEMETRY_OPT_OUT_META_DATA = mapOf(
    "firebase_crashlytics_collection_enabled" to "false",
    "firebase_performance_collection_enabled" to "false",
    "firebase_performance_collection_deactivated" to "true",
)

private val TELEMETRY_VOID_METHODS = setOf(
    "recordException",
    "sendUnsentReports",
    "setCrashlyticsCollectionEnabled",
    "setCustomKey",
    "setCustomKeys",
    "setUserId",
    "trackError",
)

private val TELEMETRY_FALSE_METHODS = setOf(
    "isAutomaticDataCollectionEnabled",
    "isPerformanceCollectionEnabled",
    "didCrashOnPreviousExecution",
)

/**
 * Disables crash reporting and telemetry uploads (Firebase Crashlytics, Performance, and Sessions)
 * across all supported apps while keeping `FirebaseInitProvider` intact so startup does not throw.
 */
@Suppress("unused")
val disableTelemetryPatch = patch(
    name = "Disable telemetry",
    description = "Disables Firebase Crashlytics, Performance, and session telemetry reporting.",
    default = true,
) {
    compatibleWith(*SUPPORTED_APPS)

    execute {
        resourceXml("AndroidManifest.xml").use { manifest ->
            // Strip only background services/receivers; keep FirebaseInitProvider so boot never throws.
            removeManifestComponentsByPrefix(
                manifest = manifest,
                classPrefixes = TELEMETRY_SDK_PACKAGES,
                componentTags = listOf("service", "receiver"),
            )
            setApplicationMetaData(manifest, TELEMETRY_OPT_OUT_META_DATA)
        }

        neutralizeSdkMethods(
            descriptorPrefixes = TELEMETRY_SDK_DESCRIPTORS,
            voidMethodNames = TELEMETRY_VOID_METHODS,
            falseMethodNames = TELEMETRY_FALSE_METHODS,
        )
    }
}
