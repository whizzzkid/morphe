package dev.whizzzkid.patches.common.clone

import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.packageMetadata
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceXml
import app.morphe.patcher.patch.resourceXmlOrNull
import app.morphe.patcher.patch.stringOption
import app.morphe.patcher.xml.ResourceXml
import dev.whizzzkid.patches.shared.Constants.SUPPORTED_APPS

private const val DEFAULT_PACKAGE_OPTION = "Default"
private const val ANDROID_NAME = "android:name"
private const val ANDROID_AUTHORITIES = "android:authorities"

/**
 * Changes the application package name, custom permissions, and ContentProvider authorities so the
 * patched APK can be sideloaded side-by-side without uninstalling the original app.
 *
 * By default, `.morphe` is appended to the original package name (for example,
 * `com.teamblind.blind.morphe`). Note that Android package names only allow letters, digits,
 * underscores, and dots (hyphens are invalid in Android manifests and are sanitized to underscores).
 */
@Suppress("unused")
val changePackageNamePatch = patch(
    name = "Change package name",
    description = "Changes the package name (default: <package>.morphe) to allow side-by-side installation " +
        "without uninstalling the original app.",
    default = false,
) {
    compatibleWith(*SUPPORTED_APPS)

    val packageNameOption = stringOption(
        key = "packageName",
        default = DEFAULT_PACKAGE_OPTION,
        values = mapOf(DEFAULT_PACKAGE_OPTION to DEFAULT_PACKAGE_OPTION),
        title = "Package name",
        description = "Custom Android package name (letters, digits, underscores, dots). " +
            "Leave as Default to append .morphe.",
        required = true,
    ) { candidate ->
        candidate != null && candidate.split('.').any { segment -> segment.isNotBlank() }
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
        val providerStringResources = mutableSetOf<String>()

        resourceXml("AndroidManifest.xml").use { manifest ->
            manifest.root.setAttribute("package", newPackage)

            if (updatePermissionsOption.value == true) {
                renameDeclaredPermissions(manifest, originalPackage, newPackage)
            }
            if (updateProvidersOption.value == true) {
                renameProviderAuthorities(manifest, originalPackage, newPackage, providerStringResources)
            }
        }

        if (providerStringResources.isNotEmpty()) {
            renameProviderAuthorityStrings(originalPackage, newPackage, providerStringResources)
        }
    }
}

/**
 * Resolves the target Android package name, appending `.morphe` when [configuredValue] is
 * [DEFAULT_PACKAGE_OPTION] and sanitizing invalid characters (such as hyphens) into underscores.
 */
private fun resolvePackageName(originalPackage: String, configuredValue: String): String {
    if (configuredValue == DEFAULT_PACKAGE_OPTION) {
        return "$originalPackage.morphe"
    }
    val sanitized = configuredValue.trim()
        .replace('-', '_')
        .replace(Regex("[^a-zA-Z0-9_.]"), "")
    return if ('.' in sanitized) sanitized else "$originalPackage.$sanitized"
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
 * Updates `@string/...` provider authority resources in `res/values/strings.xml`.
 */
private fun renameProviderAuthorityStrings(
    originalPackage: String,
    newPackage: String,
    resourceNames: Set<String>,
) {
    resourceXmlOrNull("res/values/strings.xml")?.use { strings ->
        resourceNames.forEach { resourceName ->
            val element = strings.resourceOrNull(resourceName) ?: return@forEach
            val authority = element.text
            if (authority.isNotEmpty()) {
                element.text = replacePrefixOrPrepend(authority, originalPackage, newPackage)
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
