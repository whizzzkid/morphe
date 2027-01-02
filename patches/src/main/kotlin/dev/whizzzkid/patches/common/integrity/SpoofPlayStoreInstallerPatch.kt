package dev.whizzzkid.patches.common.integrity

import app.morphe.patcher.apk.ApkSignatureScheme
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.packageMetadata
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
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import dev.whizzzkid.patches.shared.Constants.SUPPORTED_APPS
import dev.whizzzkid.patches.shared.MethodCallSignature
import dev.whizzzkid.patches.shared.redirectMethodCallsToStatic
import java.util.Base64
import java.util.Locale

private const val EXTENSION_DESCRIPTOR_PREFIX = "Ldev/whizzzkid/extension/"
private const val INSTALLER_SPOOFER_CLASS =
    "Ldev/whizzzkid/extension/common/integrity/PlayStoreInstallerSpoofer;"
private const val INSTALLER_SPOOFER_API30_CLASS =
    "Ldev/whizzzkid/extension/common/integrity/PlayStoreInstallerSpoofer\$Api30;"
private const val SIGNATURE_SPOOFER_CLASS =
    "Ldev/whizzzkid/extension/common/integrity/OriginalSignatureSpoofer;"
private const val SIGNATURE_SPOOFER_API28_CLASS =
    "Ldev/whizzzkid/extension/common/integrity/OriginalSignatureSpoofer\$Api28;"
private const val SIGNATURE_SPOOFER_API33_CLASS =
    "Ldev/whizzzkid/extension/common/integrity/OriginalSignatureSpoofer\$Api33;"

private const val ANDROID_PACKAGE_MANAGER = "Landroid/content/pm/PackageManager;"
private const val ANDROID_PACKAGE_INFO = "Landroid/content/pm/PackageInfo;"
private const val ANDROID_PACKAGE_INFO_FLAGS = "Landroid/content/pm/PackageManager\$PackageInfoFlags;"
private const val ANDROID_INSTALL_SOURCE_INFO = "Landroid/content/pm/InstallSourceInfo;"
private const val ANDROID_SIGNING_INFO = "Landroid/content/pm/SigningInfo;"
private const val ANDROID_SIGNATURE_ARRAY = "[Landroid/content/pm/Signature;"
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
        definingClass = INSTALLER_SPOOFER_CLASS,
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
        definingClass = INSTALLER_SPOOFER_API30_CLASS,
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
        definingClass = INSTALLER_SPOOFER_API30_CLASS,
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
        definingClass = INSTALLER_SPOOFER_API30_CLASS,
        name = "getOriginatingPackageName",
        parameterTypes = listOf(ANDROID_INSTALL_SOURCE_INFO),
        returnType = JAVA_STRING,
    ),
)

/**
 * Android package-signature APIs redirected to [OriginalSignatureSpoofer] so host-app signature
 * reads (and server-side signature verification payloads) observe the original APK certificate.
 */
private val SIGNATURE_CALL_MAPPINGS = mapOf(
    MethodCallSignature(
        definingClass = ANDROID_PACKAGE_MANAGER,
        name = "getPackageInfo",
        parameterTypes = listOf(JAVA_STRING, "I"),
        returnType = ANDROID_PACKAGE_INFO,
    ) to MethodCallSignature(
        definingClass = SIGNATURE_SPOOFER_CLASS,
        name = "getPackageInfo",
        parameterTypes = listOf(ANDROID_PACKAGE_MANAGER, JAVA_STRING, "I"),
        returnType = ANDROID_PACKAGE_INFO,
    ),
    MethodCallSignature(
        definingClass = ANDROID_PACKAGE_MANAGER,
        name = "getPackageInfo",
        parameterTypes = listOf(JAVA_STRING, ANDROID_PACKAGE_INFO_FLAGS),
        returnType = ANDROID_PACKAGE_INFO,
    ) to MethodCallSignature(
        definingClass = SIGNATURE_SPOOFER_API33_CLASS,
        name = "getPackageInfo",
        parameterTypes = listOf(ANDROID_PACKAGE_MANAGER, JAVA_STRING, ANDROID_PACKAGE_INFO_FLAGS),
        returnType = ANDROID_PACKAGE_INFO,
    ),
    MethodCallSignature(
        definingClass = ANDROID_SIGNING_INFO,
        name = "getApkContentsSigners",
        parameterTypes = emptyList(),
        returnType = ANDROID_SIGNATURE_ARRAY,
    ) to MethodCallSignature(
        definingClass = SIGNATURE_SPOOFER_API28_CLASS,
        name = "getApkContentsSigners",
        parameterTypes = listOf(ANDROID_SIGNING_INFO),
        returnType = ANDROID_SIGNATURE_ARRAY,
    ),
    MethodCallSignature(
        definingClass = ANDROID_SIGNING_INFO,
        name = "getSigningCertificateHistory",
        parameterTypes = emptyList(),
        returnType = ANDROID_SIGNATURE_ARRAY,
    ) to MethodCallSignature(
        definingClass = SIGNATURE_SPOOFER_API28_CLASS,
        name = "getSigningCertificateHistory",
        parameterTypes = listOf(ANDROID_SIGNING_INFO),
        returnType = ANDROID_SIGNATURE_ARRAY,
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

private data class DialogResources(
    val resourceIds: Set<Long>,
    val resourceNames: Set<String>,
)

/**
 * Spoofs Google Play Store (`com.android.vending`) as the app installer, spoofs the original
 * unpatched APK signing certificate for host-app `PackageManager`/`SigningInfo` queries, and
 * suppresses non-lifecycle sideload warning dialog helpers referencing known security-risk copy.
 */
@Suppress("unused")
val spoofPlayStoreInstallerPatch = patch(
    name = "Spoof Play Store installer",
    description = "Spoofs Google Play Store installer and original APK signature, and suppresses sideload security risk dialogs.",
    default = true,
) {
    compatibleWith(*SUPPORTED_APPS)
    extendWith("extensions/extension.mpe")

    execute {
        val originalCertBase64 = extractOriginalCertificateBase64()
        val callMappings = if (originalCertBase64 != null) {
            injectOriginalCertificate(originalCertBase64)
            INSTALLER_CALL_MAPPINGS + SIGNATURE_CALL_MAPPINGS
        } else {
            INSTALLER_CALL_MAPPINGS
        }

        redirectMethodCallsToStatic(
            callMappings = callMappings,
            excludedClassPrefixes = listOf(EXTENSION_DESCRIPTOR_PREFIX),
        )

        val dialogResources = collectSecurityDialogResources()
        suppressSecurityDialogMethods(dialogResources)
    }
}

/**
 * Extracts the primary X.509 signing certificate from the original unpatched APK and returns its
 * Base64-encoded DER bytes, preferring v3.1 -> v3 -> v2 -> any available signature scheme.
 */
private fun extractOriginalCertificateBase64(): String? {
    val certsByScheme = packageMetadata.signingCertificates
    val cert = certsByScheme[ApkSignatureScheme.V31]?.firstOrNull()
        ?: certsByScheme[ApkSignatureScheme.V3]?.firstOrNull()
        ?: certsByScheme[ApkSignatureScheme.V2]?.firstOrNull()
        ?: certsByScheme.values.firstOrNull { it.isNotEmpty() }?.firstOrNull()
        ?: return null
    return Base64.getEncoder().encodeToString(cert.encoded)
}

/**
 * Patches `OriginalSignatureSpoofer.getOriginalSignatureBase64()` to return [certBase64].
 */
private fun injectOriginalCertificate(certBase64: String) {
    var spooferClass: ClassDef? = null
    classDefForEach { classDef ->
        if (classDef.type == SIGNATURE_SPOOFER_CLASS) {
            spooferClass = classDef
        }
    }
    val target = spooferClass ?: return
    val mutableClass = mutableClassDefBy(target)
    mutableClass.methods
        .firstOrNull { it.name == "getOriginalSignatureBase64" && it.returnType == JAVA_STRING }
        ?.returnEarly(certBase64)
}

/**
 * Finds `R.string.*` resource IDs and names whose text matches any entry in [SECURITY_DIALOG_MARKERS].
 */
private fun collectSecurityDialogResources(): DialogResources {
    val resourceIds = mutableSetOf<Long>()
    val resourceNames = mutableSetOf<String>()
    for (resourcePath in STRING_RESOURCE_PATHS) {
        resourceXmlOrNull(resourcePath)?.use { strings ->
            strings.elements("string").forEach { element ->
                val text = element.text.replace(WHITESPACE_REGEX, " ").lowercase(Locale.ROOT)
                val name = element.attribute("name").orEmpty()
                if (name.isEmpty()) return@forEach
                if (SECURITY_DIALOG_MARKERS.any { marker -> marker in text }) {
                    resourceNames.add(name)
                    if (hasResourceId(ResourceType.STRING, name)) {
                        resourceIds.add(resourceId(ResourceType.STRING, name))
                    }
                }
            }
        }
    }
    return DialogResources(resourceIds = resourceIds, resourceNames = resourceNames)
}

/**
 * Short-circuits concrete non-lifecycle `void` methods that directly reference any matched
 * security-risk dialog resource ID, `R$string` static field, or string literal.
 */
private fun suppressSecurityDialogMethods(dialogResources: DialogResources) {
    val matchingClasses = mutableListOf<ClassDef>()
    classDefForEach { classDef ->
        if (classDef.type.startsWith(EXTENSION_DESCRIPTOR_PREFIX)) return@classDefForEach
        val hasTarget = classDef.methods.any { method ->
            isSuppressibleDialogMethod(method, dialogResources)
        }
        if (hasTarget) {
            matchingClasses.add(classDef)
        }
    }

    for (classDef in matchingClasses) {
        val mutableClass = mutableClassDefBy(classDef)
        for (mutableMethod in mutableClass.methods) {
            if (isSuppressibleDialogMethod(mutableMethod, dialogResources)) {
                mutableMethod.returnEarly()
            }
        }
    }
}

/**
 * Returns `true` when [method] is a concrete, non-constructor, non-lifecycle `void` method that
 * references a matched security-risk dialog string resource ID, `R$string` field, or literal.
 */
private fun isSuppressibleDialogMethod(method: Method, dialogResources: DialogResources): Boolean {
    val implementation = method.implementation ?: return false
    if (method.returnType != "V") return false
    if (method.name == "<init>" || method.name == "<clinit>") return false
    if (method.name in PROTECTED_LIFECYCLE_METHODS) return false

    val flags = method.accessFlags
    if ((flags and AccessFlags.ABSTRACT.value) != 0 || (flags and AccessFlags.NATIVE.value) != 0) {
        return false
    }

    return implementation.instructions.any { instruction ->
        val matchesResourceId = dialogResources.resourceIds.isNotEmpty() &&
            instruction is WideLiteralInstruction &&
            instruction.wideLiteral in dialogResources.resourceIds
        val matchesFieldRef = dialogResources.resourceNames.isNotEmpty() &&
            instruction is ReferenceInstruction &&
            (instruction.reference as? FieldReference)?.let { fieldRef ->
                fieldRef.definingClass.endsWith("/R\$string;") &&
                    fieldRef.name in dialogResources.resourceNames
            } == true
        val matchesLiteralString = instruction is ReferenceInstruction &&
            (instruction.reference as? StringReference)?.string
                ?.lowercase(Locale.ROOT)
                ?.let { literal -> SECURITY_DIALOG_MARKERS.any { marker -> marker in literal } } == true
        matchesResourceId || matchesFieldRef || matchesLiteralString
    }
}
