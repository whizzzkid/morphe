package dev.whizzzkid.patches.brickblast.telemetry

import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceXml
import dev.whizzzkid.patches.brickblast.shared.neutralizeSdkMethods
import dev.whizzzkid.patches.brickblast.shared.removeManifestComponentsByPrefix
import dev.whizzzkid.patches.brickblast.shared.setApplicationMetaData
import dev.whizzzkid.patches.shared.Constants.COMPATIBILITY_BRICK_BLAST

/**
 * Java package prefixes of analytics, crash reporting, and telemetry SDKs bundled in Brick Blast.
 */
private val TELEMETRY_SDK_PACKAGES = listOf(
    "com.google.firebase.analytics.",
    "com.google.firebase.crashlytics.",
    "com.google.firebase.perf.",
    "com.google.firebase.sessions.",
    "com.google.android.gms.measurement.",
)

private val TELEMETRY_SDK_DESCRIPTORS = TELEMETRY_SDK_PACKAGES.map { pkg -> "L${pkg.replace('.', '/')}" }

/**
 * Manifest `<meta-data>` flags that deactivate Firebase Analytics, Crashlytics, and Performance collection.
 */
private val TELEMETRY_OPT_OUT_META_DATA = mapOf(
    "firebase_analytics_collection_deactivated" to "true",
    "firebase_analytics_collection_enabled" to "false",
    "firebase_crashlytics_collection_enabled" to "false",
    "firebase_performance_collection_enabled" to "false",
    "firebase_performance_collection_deactivated" to "true",
)

private val TELEMETRY_VOID_METHODS = setOf(
    "logEvent",
    "setUserProperty",
    "setUserId",
    "setAnalyticsCollectionEnabled",
    "recordException",
    "sendUnsentReports",
    "setCrashlyticsCollectionEnabled",
)

private val TELEMETRY_FALSE_METHODS = setOf(
    "isAutomaticDataCollectionEnabled",
    "isPerformanceCollectionEnabled",
    "didCrashOnPreviousExecution",
)

/**
 * Disables analytics, crash reporting, and telemetry uploads (Firebase Analytics,
 * Crashlytics, Performance, Sessions, and GMS Measurement) in Brick Blast while keeping
 * `FirebaseInitProvider` intact so startup does not throw.
 */
@Suppress("unused")
val disableTelemetryPatch = patch(
    name = "Disable telemetry",
    description = "Disables Firebase Analytics, Crashlytics, and telemetry reporting in Brick Blast.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_BRICK_BLAST)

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
