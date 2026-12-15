package dev.whizzzkid.patches.brickblast.shared

import app.morphe.patcher.xml.ResourceXml

private const val ANDROID_NAME = "android:name"
private const val ANDROID_VALUE = "android:value"

private val COMPONENT_TAGS = listOf("activity", "service", "receiver", "provider")

/**
 * Removes `<uses-permission>` entries from [manifest] whose `android:name` matches [permissions].
 *
 * @param manifest Open `AndroidManifest.xml` resource document to mutate in place.
 * @param permissions Exact Android permission names to strip.
 */
internal fun removeManifestPermissions(manifest: ResourceXml, permissions: Set<String>) {
    manifest.elements("uses-permission")
        .toList()
        .filter { element -> element.attribute(ANDROID_NAME) in permissions }
        .forEach { element -> element.remove() }
}

/**
 * Removes application component declarations (`activity`, `service`, `receiver`, `provider`)
 * from [manifest] whose `android:name` starts with any prefix in [classPrefixes].
 *
 * @param manifest Open `AndroidManifest.xml` resource document to mutate in place.
 * @param classPrefixes Java package or class name prefixes (dot-separated) to remove.
 */
internal fun removeManifestComponentsByPrefix(manifest: ResourceXml, classPrefixes: List<String>) {
    val application = manifest.elements("application").firstOrNull() ?: return

    for (tag in COMPONENT_TAGS) {
        application.children(tag)
            .filter { component ->
                val componentName = component.attribute(ANDROID_NAME).orEmpty()
                classPrefixes.any { prefix -> componentName.startsWith(prefix) }
            }
            .forEach { component -> component.remove() }
    }
}

/**
 * Sets or appends `<meta-data>` entries under `<application>` in [manifest].
 *
 * Existing entries with the same `android:name` are updated in place; missing entries are appended.
 *
 * @param manifest Open `AndroidManifest.xml` resource document to mutate in place.
 * @param entries Map of `android:name` keys to `android:value` strings to apply.
 */
internal fun setApplicationMetaData(manifest: ResourceXml, entries: Map<String, String>) {
    val application = manifest.elements("application").firstOrNull() ?: return
    val existingByName = application.children("meta-data")
        .mapNotNull { element -> element.attribute(ANDROID_NAME)?.let { name -> name to element } }
        .toMap()

    for ((metaKey, metaValue) in entries) {
        val existing = existingByName[metaKey]
        if (existing != null) {
            existing.setAttribute(ANDROID_VALUE, metaValue)
        } else {
            application.appendChild("meta-data") {
                setAttribute(ANDROID_NAME, metaKey)
                setAttribute(ANDROID_VALUE, metaValue)
            }
        }
    }
}
