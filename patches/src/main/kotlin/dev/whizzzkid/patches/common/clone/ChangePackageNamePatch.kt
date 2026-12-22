package dev.whizzzkid.patches.common.clone

import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.packageMetadata
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceXml
import app.morphe.patcher.patch.resourceXmlOrNull
import app.morphe.patcher.patch.stringOption
import app.morphe.patcher.xml.ResourceXml
import dev.whizzzkid.patches.shared.Constants.SUPPORTED_APPS

private const val DEFAULT_OPTION = "Default"
private const val DEFAULT_LABEL_SUFFIX = " Morphe"
private const val ANDROID_NAME = "android:name"
private const val ANDROID_LABEL = "android:label"
private const val ANDROID_AUTHORITIES = "android:authorities"
private const val ANDROID_TARGET_ACTIVITY = "android:targetActivity"

private val CLASS_COMPONENT_TAGS = listOf(
    "application",
    "activity",
    "activity-alias",
    "service",
    "receiver",
    "provider",
)

/**
 * Changes the application package name, launcher app name, custom permissions, and ContentProvider
 * authorities so the patched APK can be sideloaded side-by-side without uninstalling the original app.
 *
 * By default, `.morphe` is appended to the package name (e.g. `com.teamblind.blind.morphe`) and
 * ` Morphe` is appended to the app name (e.g. `Blind Morphe`).
 */
@Suppress("unused")
val changePackageNamePatch = patch(
    name = "Change package name",
    description = "Changes the package name (default: <package>.morphe) and app name (default: <name> Morphe) " +
        "to allow side-by-side installation without uninstalling the original app.",
    default = false,
) {
    compatibleWith(*SUPPORTED_APPS)

    val packageNameOption = stringOption(
        key = "packageName",
        default = DEFAULT_OPTION,
        values = mapOf(DEFAULT_OPTION to DEFAULT_OPTION),
        title = "Package name",
        description = "Custom Android package name (letters, digits, underscores, dots). " +
            "Leave as Default to append .morphe.",
        required = true,
    ) { candidate ->
        candidate != null && candidate.split('.').any { segment -> segment.isNotBlank() }
    }

    val appNameOption = stringOption(
        key = "appName",
        default = DEFAULT_OPTION,
        values = mapOf(DEFAULT_OPTION to DEFAULT_OPTION),
        title = "App name",
        description = "Custom launcher name. Leave as Default to append \" Morphe\" (e.g. Blind Morphe).",
        required = true,
    ) { candidate ->
        !candidate.isNullOrBlank()
    }

    val updatePermissionsOption = booleanOption(
        key = "updatePermissions",
        default = true,
        title = "Update permissions",
        description = "Rename custom permissions declared by the app to avoid install conflicts.",
    )

    val updateProvidersOption = booleanOption(
        key = "updateProviders",
        default = true,
        title = "Update providers",
        description = "Rename ContentProvider authorities to avoid INSTALL_FAILED_CONFLICTING_PROVIDER.",
    )

    finalize {
        val originalPackage = packageMetadata.packageName
        val newPackage = resolvePackageName(originalPackage, packageNameOption.value!!)
        val configuredAppName = appNameOption.value!!
        val providerStringResources = mutableSetOf<String>()
        val labelStringResources = mutableSetOf<String>()

        resourceXml("AndroidManifest.xml").use { manifest ->
            // Expand relative component class names (e.g. ".App") before changing manifest package.
            expandRelativeComponentNames(manifest, originalPackage)
            manifest.root.setAttribute("package", newPackage)
            updateManifestAppLabels(manifest, configuredAppName, labelStringResources)

            if (updatePermissionsOption.value == true) {
                renameDeclaredPermissions(manifest, originalPackage, newPackage)
            }
            if (updateProvidersOption.value == true) {
                renameProviderAuthorities(manifest, originalPackage, newPackage, providerStringResources)
            }
        }

        if (providerStringResources.isNotEmpty() || labelStringResources.isNotEmpty()) {
            updateStringResources(
                originalPackage = originalPackage,
                newPackage = newPackage,
                configuredAppName = configuredAppName,
                providerResources = providerStringResources,
                labelResources = labelStringResources,
            )
        }
    }
}

/**
 * Resolves the target Android package name, appending `.morphe` when [configuredValue] is
 * [DEFAULT_OPTION] and sanitizing invalid characters (such as hyphens) into underscores.
 */
private fun resolvePackageName(originalPackage: String, configuredValue: String): String {
    if (configuredValue == DEFAULT_OPTION) {
        return "$originalPackage.morphe"
    }
    val sanitized = configuredValue.trim()
        .replace('-', '_')
        .replace(Regex("[^a-zA-Z0-9_.]"), "")
    return if ('.' in sanitized) sanitized else "$originalPackage.$sanitized"
}

/**
 * Expands relative `android:name` (and `android:targetActivity`) class references into fully
 * qualified class names using [originalPackage] so changing `<manifest package>` does not cause
 * `ClassNotFoundException` at startup.
 */
private fun expandRelativeComponentNames(manifest: ResourceXml, originalPackage: String) {
    for (tag in CLASS_COMPONENT_TAGS) {
        manifest.elements(tag).forEach { element ->
            expandClassAttribute(element, ANDROID_NAME, originalPackage)
            if (tag == "activity-alias") {
                expandClassAttribute(element, ANDROID_TARGET_ACTIVITY, originalPackage)
            }
        }
    }
}

/**
 * Expands a single class-name attribute on [element] if it is relative to [originalPackage].
 */
private fun expandClassAttribute(
    element: app.morphe.patcher.xml.XmlElement,
    attributeName: String,
    originalPackage: String,
) {
    val rawValue = element.attribute(attributeName) ?: return
    if (rawValue.isEmpty()) return
    val expanded = when {
        rawValue.startsWith('.') -> "$originalPackage$rawValue"
        '.' !in rawValue -> "$originalPackage.$rawValue"
        else -> return
    }
    element.setAttribute(attributeName, expanded)
}

/**
 * Updates `<application android:label>` and any launcher `<activity>` / `<activity-alias>` label
 * overrides, recording `@string/...` keys in [labelStringResources] for string-table updates.
 */
private fun updateManifestAppLabels(
    manifest: ResourceXml,
    configuredAppName: String,
    labelStringResources: MutableSet<String>,
) {
    val application = manifest.elements("application").firstOrNull() ?: return
    applyLabelUpdate(application, configuredAppName, labelStringResources)

    for (tag in listOf("activity", "activity-alias")) {
        application.children(tag).forEach { component ->
            val isLauncher = component.children("intent-filter").any { filter ->
                filter.children("category").any { cat ->
                    cat.attribute(ANDROID_NAME) == "android.intent.category.LAUNCHER"
                }
            }
            if (isLauncher && component.hasAttribute(ANDROID_LABEL)) {
                applyLabelUpdate(component, configuredAppName, labelStringResources)
            }
        }
    }
}

/**
 * Updates `android:label` on [element] directly if literal, or queues its `@string/...` key.
 */
private fun applyLabelUpdate(
    element: app.morphe.patcher.xml.XmlElement,
    configuredAppName: String,
    labelStringResources: MutableSet<String>,
) {
    val currentLabel = element.attribute(ANDROID_LABEL) ?: return
    when {
        currentLabel.startsWith("@string/") ->
            labelStringResources.add(currentLabel.removePrefix("@string/"))
        currentLabel.startsWith('@') -> Unit
        else -> element.setAttribute(ANDROID_LABEL, resolveAppLabel(currentLabel, configuredAppName))
    }
}

/**
 * Computes the new launcher label: appends `" Morphe"` when [configuredAppName] is [DEFAULT_OPTION].
 */
private fun resolveAppLabel(currentLabel: String, configuredAppName: String): String {
    if (configuredAppName != DEFAULT_OPTION) {
        return configuredAppName.trim()
    }
    return if (currentLabel.endsWith(DEFAULT_LABEL_SUFFIX, ignoreCase = true)) {
        currentLabel
    } else {
        "$currentLabel$DEFAULT_LABEL_SUFFIX"
    }
}

/**
 * Renames custom `<permission>` declarations and matching `<uses-permission>` entries in [manifest].
 */
private fun renameDeclaredPermissions(
    manifest: ResourceXml,
    originalPackage: String,
    newPackage: String,
) {
    val usesPermissions = manifest.elements("uses-permission").toList()

    manifest.elements("permission").forEach { permission ->
        val oldName = permission.attribute(ANDROID_NAME).orEmpty()
        if (oldName.isEmpty() || oldName.startsWith('.')) return@forEach

        val renamed = replacePrefixOrPrepend(oldName, originalPackage, newPackage)
        permission.setAttribute(ANDROID_NAME, renamed)

        usesPermissions
            .filter { uses -> uses.attribute(ANDROID_NAME) == oldName }
            .forEach { uses -> uses.setAttribute(ANDROID_NAME, renamed) }
    }
}

/**
 * Renames `<provider android:authorities>` values in [manifest] and records any `@string/...`
 * resource names in [providerStringResources] for follow-up updates.
 */
private fun renameProviderAuthorities(
    manifest: ResourceXml,
    originalPackage: String,
    newPackage: String,
    providerStringResources: MutableSet<String>,
) {
    manifest.elements("provider").forEach { provider ->
        val rawAuthorities = provider.attribute(ANDROID_AUTHORITIES).orEmpty()
        if (rawAuthorities.isEmpty()) return@forEach

        val updated = rawAuthorities.split(';').joinToString(";") { authority ->
            when {
                authority.startsWith("@string/") -> {
                    providerStringResources.add(authority.removePrefix("@string/"))
                    authority
                }
                else -> replacePrefixOrPrepend(authority, originalPackage, newPackage)
            }
        }
        provider.setAttribute(ANDROID_AUTHORITIES, updated)
    }
}

/**
 * Updates `@string/...` provider authority and launcher app label entries in `res/values/strings.xml`.
 */
private fun updateStringResources(
    originalPackage: String,
    newPackage: String,
    configuredAppName: String,
    providerResources: Set<String>,
    labelResources: Set<String>,
) {
    resourceXmlOrNull("res/values/strings.xml")?.use { strings ->
        providerResources.forEach { resourceName ->
            val element = strings.resourceOrNull(resourceName) ?: return@forEach
            val authority = element.text
            if (authority.isNotEmpty()) {
                element.text = replacePrefixOrPrepend(authority, originalPackage, newPackage)
            }
        }
        labelResources.forEach { resourceName ->
            val element = strings.resourceOrNull(resourceName) ?: return@forEach
            val currentLabel = element.text
            if (currentLabel.isNotEmpty()) {
                element.text = resolveAppLabel(currentLabel, configuredAppName)
            }
        }
    }
}

/**
 * Replaces a leading `[originalPackage].` prefix with `[newPackage].`, or prepends `[newPackage]_`
 * when [identifier] does not start with the original package name.
 */
private fun replacePrefixOrPrepend(
    identifier: String,
    originalPackage: String,
    newPackage: String,
): String {
    return if (identifier.startsWith("$originalPackage.")) {
        identifier.replaceFirst(originalPackage, newPackage)
    } else {
        "${newPackage}_$identifier"
    }
}
