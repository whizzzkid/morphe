package dev.whizzzkid.patches.common.integrity

import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.resourceXmlOrNull
import app.morphe.patcher.resource.ResourceType
import app.morphe.patcher.resource.hasResourceId
import app.morphe.patcher.resource.resourceId
import app.morphe.patcher.util.returnEarly
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.WideLiteralInstruction
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import dev.whizzzkid.patches.shared.Constants.SUPPORTED_APPS
import dev.whizzzkid.patches.shared.MethodCallSignature
import dev.whizzzkid.patches.shared.redirectMethodCallsToStatic
import java.util.Locale

private const val EXTENSION_DESCRIPTOR_PREFIX = "Ldev/whizzzkid/extension/"
private const val SPOOFER_CLASS = "Ldev/whizzzkid/extension/common/integrity/PlayStoreInstallerSpoofer;"
private const val SPOOFER_API30_CLASS =
    "Ldev/whizzzkid/extension/common/integrity/PlayStoreInstallerSpoofer\$Api30;"
private const val ANDROID_PACKAGE_MANAGER = "Landroid/content/pm/PackageManager;"
private const val ANDROID_INSTALL_SOURCE_INFO = "Landroid/content/pm/InstallSourceInfo;"
private const val JAVA_STRING = "Ljava/lang/String;"

/**
 * Android installer-source APIs redirected to [PlayStoreInstallerSpoofer] so sideloaded and
 * patched apps observe Google Play Store (`com.android.vending`) as their installer.
 */
private val INSTALLER_CALL_MAPPINGS = mapOf(
    MethodCallSignature(
        definingClass = ANDROID_PACKAGE_MANAGER,
        name = "getInstallerPackageName",
        parameterTypes = listOf(JAVA_STRING),
        returnType = JAVA_STRING,
    ) to MethodCallSignature(
        definingClass = SPOOFER_CLASS,
        name = "getInstallerPackageName",
        parameterTypes = listOf(ANDROID_PACKAGE_MANAGER, JAVA_STRING),
        returnType = JAVA_STRING,
    ),
    MethodCallSignature(
        definingClass = ANDROID_INSTALL_SOURCE_INFO,
        name = "getInstallingPackageName",
        parameterTypes = emptyList(),
        returnType = JAVA_STRING,
    ) to MethodCallSignature(
        definingClass = SPOOFER_API30_CLASS,
        name = "getInstallingPackageName",
        parameterTypes = listOf(ANDROID_INSTALL_SOURCE_INFO),
        returnType = JAVA_STRING,
    ),
    MethodCallSignature(
        definingClass = ANDROID_INSTALL_SOURCE_INFO,
        name = "getInitiatingPackageName",
        parameterTypes = emptyList(),
        returnType = JAVA_STRING,
    ) to MethodCallSignature(
        definingClass = SPOOFER_API30_CLASS,
        name = "getInitiatingPackageName",
        parameterTypes = listOf(ANDROID_INSTALL_SOURCE_INFO),
        returnType = JAVA_STRING,
    ),
    MethodCallSignature(
        definingClass = ANDROID_INSTALL_SOURCE_INFO,
        name = "getOriginatingPackageName",
        parameterTypes = emptyList(),
        returnType = JAVA_STRING,
    ) to MethodCallSignature(
        definingClass = SPOOFER_API30_CLASS,
        name = "getOriginatingPackageName",
        parameterTypes = listOf(ANDROID_INSTALL_SOURCE_INFO),
        returnType = JAVA_STRING,
    ),
)

/**
 * Lowercased substrings identifying sideload/tamper warning dialog copy in string resources or DEX.
 */
private val SECURITY_DIALOG_MARKERS = listOf(
    "security risk detected with your current app",
)

/**
 * String resource files inspected for sideload/integrity warning dialog copy.
 */
private val STRING_RESOURCE_PATHS = listOf(
    "res/values/strings.xml",
    "res/values-en/strings.xml",
    "res/values-en-rUS/strings.xml",
)

private val WHITESPACE_REGEX = Regex("\\s+")

/**
 * Android lifecycle callbacks that must never be short-circuited to avoid `SuperNotCalledException`.
 */
private val PROTECTED_LIFECYCLE_METHODS = setOf(
    "onCreate",
    "onPostCreate",
    "onStart",
    "onResume",
    "onPostResume",
    "onPause",
    "onStop",
    "onDestroy",
    "onDestroyView",
    "onRestart",
    "onAttach",
    "onDetach",
    "onCreateView",
    "onViewCreated",
    "onViewStateRestored",
    "onActivityCreated",
    "onActivityResult",
    "onNewIntent",
    "onBackPressed",
    "attachBaseContext",
    "onConfigurationChanged",
    "onLowMemory",
    "onTrimMemory",
    "onWindowFocusChanged",
    "onRequestPermissionsResult",
    "onSaveInstanceState",
    "onRestoreInstanceState",
)

/**
 * Spoofs Google Play Store (`com.android.vending`) as the app installer across Android's
 * `PackageManager` and `InstallSourceInfo` APIs, and suppresses non-lifecycle sideload warning
 * dialog helpers referencing known security-risk dialog strings.
 */
@Suppress("unused")
val spoofPlayStoreInstallerPatch = patch(
    name = "Spoof Play Store installer",
    description = "Spoofs Google Play Store as the app installer and suppresses sideload security risk dialogs.",
    default = true,
) {
    compatibleWith(*SUPPORTED_APPS)
    extendWith("extensions/extension.mpe")

    execute {
        redirectMethodCallsToStatic(
            callMappings = INSTALLER_CALL_MAPPINGS,
            excludedClassPrefixes = listOf(EXTENSION_DESCRIPTOR_PREFIX),
        )

        val dialogResourceIds = collectSecurityDialogResourceIds()
        suppressSecurityDialogMethods(dialogResourceIds)
    }
}

/**
 * Finds `R.string.*` resource IDs whose text matches any entry in [SECURITY_DIALOG_MARKERS].
 */
private fun collectSecurityDialogResourceIds(): Set<Long> {
    val resourceIds = mutableSetOf<Long>()
    for (resourcePath in STRING_RESOURCE_PATHS) {
        resourceXmlOrNull(resourcePath)?.use { strings ->
            strings.elements("string").forEach { element ->
                val text = element.text.replace(WHITESPACE_REGEX, " ").lowercase(Locale.ROOT)
                val name = element.attribute("name").orEmpty()
                if (name.isEmpty()) return@forEach
                if (SECURITY_DIALOG_MARKERS.any { marker -> marker in text } &&
                    hasResourceId(ResourceType.STRING, name)
                ) {
                    resourceIds.add(resourceId(ResourceType.STRING, name))
                }
            }
        }
    }
    return resourceIds
}

/**
 * Short-circuits concrete non-lifecycle `void` methods that directly reference any resource ID in
 * [dialogResourceIds] or any literal matching [SECURITY_DIALOG_MARKERS].
 */
private fun suppressSecurityDialogMethods(dialogResourceIds: Set<Long>) {
    val matchingClasses = mutableListOf<ClassDef>()
    classDefForEach { classDef ->
        if (classDef.type.startsWith(EXTENSION_DESCRIPTOR_PREFIX)) return@classDefForEach
        val hasTarget = classDef.methods.any { method ->
            isSuppressibleDialogMethod(method, dialogResourceIds)
        }
        if (hasTarget) {
            matchingClasses.add(classDef)
        }
    }

    for (classDef in matchingClasses) {
        val mutableClass = mutableClassDefBy(classDef)
        for (mutableMethod in mutableClass.methods) {
            if (isSuppressibleDialogMethod(mutableMethod, dialogResourceIds)) {
                mutableMethod.returnEarly()
            }
        }
    }
}

/**
 * Returns `true` when [method] is a concrete, non-constructor, non-lifecycle `void` method that
 * references a matched security-risk dialog string resource ID or string literal.
 */
private fun isSuppressibleDialogMethod(method: Method, dialogResourceIds: Set<Long>): Boolean {
    val implementation = method.implementation ?: return false
    if (method.returnType != "V") return false
    if (method.name == "<init>" || method.name == "<clinit>") return false
    if (method.name in PROTECTED_LIFECYCLE_METHODS) return false

    val flags = method.accessFlags
    if ((flags and AccessFlags.ABSTRACT.value) != 0 || (flags and AccessFlags.NATIVE.value) != 0) {
        return false
    }

    return implementation.instructions.any { instruction ->
        val matchesResourceId = dialogResourceIds.isNotEmpty() &&
            instruction is WideLiteralInstruction &&
            instruction.wideLiteral in dialogResourceIds
        val matchesLiteralString = instruction is ReferenceInstruction &&
            (instruction.reference as? StringReference)?.string
                ?.lowercase(Locale.ROOT)
                ?.let { literal -> SECURITY_DIALOG_MARKERS.any { marker -> marker in literal } } == true
        matchesResourceId || matchesLiteralString
    }
}
