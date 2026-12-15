package dev.whizzzkid.patches.brickblast.shared

import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.util.returnEarly
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method

/**
 * Neutralizes concrete methods across classes matching [descriptorPrefixes] by inserting an early return.
 *
 * Classes are only converted to mutable proxies when at least one method matches, avoiding unnecessary
 * DEX rewrites. Abstract, native, and constructor/static-initializer methods are skipped.
 *
 * @param descriptorPrefixes Dalvik class descriptor prefixes (e.g., `"Lcom/applovin/"`) to target.
 * @param voidMethodNames Names of `void`-returning methods to short-circuit with `return-void`.
 * @param falseMethodNames Names of `boolean`-returning methods to short-circuit with `false`.
 * @param nullMethodNames Names of object-returning methods (`L...;`) to short-circuit with `null`.
 */
internal fun neutralizeSdkMethods(
    descriptorPrefixes: List<String>,
    voidMethodNames: Set<String> = emptySet(),
    falseMethodNames: Set<String> = emptySet(),
    nullMethodNames: Set<String> = emptySet(),
) {
    val matchingClasses = mutableListOf<ClassDef>()
    classDefForEach { classDef ->
        if (descriptorPrefixes.any { prefix -> classDef.type.startsWith(prefix) }) {
            val hasTarget = classDef.methods.any { method ->
                isPatchableMethod(method, voidMethodNames, falseMethodNames, nullMethodNames)
            }
            if (hasTarget) {
                matchingClasses.add(classDef)
            }
        }
    }

    for (classDef in matchingClasses) {
        val mutableClass = mutableClassDefBy(classDef)
        for (mutableMethod in mutableClass.methods) {
            if (!isConcreteNonConstructor(mutableMethod)) continue
            when {
                mutableMethod.returnType == "V" && mutableMethod.name in voidMethodNames ->
                    mutableMethod.returnEarly()
                mutableMethod.returnType == "Z" && mutableMethod.name in falseMethodNames ->
                    mutableMethod.returnEarly(false)
                mutableMethod.returnType.startsWith("L") && mutableMethod.name in nullMethodNames ->
                    mutableMethod.returnEarly(null)
            }
        }
    }
}

/**
 * Returns `true` when [method] is concrete, not a constructor or static initializer, and matches
 * one of the requested return-type/name sets.
 */
private fun isPatchableMethod(
    method: Method,
    voidMethodNames: Set<String>,
    falseMethodNames: Set<String>,
    nullMethodNames: Set<String>,
): Boolean {
    if (!isConcreteNonConstructor(method)) return false
    return (method.returnType == "V" && method.name in voidMethodNames) ||
        (method.returnType == "Z" && method.name in falseMethodNames) ||
        (method.returnType.startsWith("L") && method.name in nullMethodNames)
}

/**
 * Checks whether [method] has a bytecode implementation and is neither `<init>` nor `<clinit>`.
 */
private fun isConcreteNonConstructor(method: Method): Boolean {
    if (method.implementation == null) return false
    if (method.name == "<init>" || method.name == "<clinit>") return false
    val flags = method.accessFlags
    val isAbstractOrNative = (flags and AccessFlags.ABSTRACT.value) != 0 ||
        (flags and AccessFlags.NATIVE.value) != 0
    return !isAbstractOrNative
}
