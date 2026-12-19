package dev.whizzzkid.patches.shared

import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.util.returnEarly
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.BuilderInstruction
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference

/**
 * Identifies an exact Dalvik method signature for call-site matching or static hook redirection.
 *
 * @property definingClass Dalvik class descriptor (e.g., `"Landroid/content/Intent;"`).
 * @property name Method name (e.g., `"putExtra"`).
 * @property parameterTypes Ordered Dalvik parameter descriptors.
 * @property returnType Dalvik return type descriptor.
 */
internal data class MethodCallSignature(
    val definingClass: String,
    val name: String,
    val parameterTypes: List<String>,
    val returnType: String,
) {
    /**
     * Returns `true` when [reference] matches this signature's owner, name, parameters, and return type.
     */
    fun matches(reference: MethodReference): Boolean {
        if (reference.definingClass != definingClass ||
            reference.name != name ||
            reference.returnType != returnType ||
            reference.parameterTypes.size != parameterTypes.size
        ) {
            return false
        }
        return reference.parameterTypes.indices.all { idx ->
            reference.parameterTypes[idx].toString() == parameterTypes[idx]
        }
    }

    /**
     * Converts this signature into a dexlib2 [ImmutableMethodReference].
     */
    fun toMethodReference(): ImmutableMethodReference {
        return ImmutableMethodReference(definingClass, name, parameterTypes, returnType)
    }
}

/**
 * Neutralizes concrete methods across classes matching [descriptorPrefixes] by inserting an early return.
 *
 * Classes are only converted to mutable proxies when at least one method matches, avoiding unnecessary
 * DEX rewrites. Abstract, native, and constructor/static-initializer methods are skipped.
 *
 * @param descriptorPrefixes Dalvik class descriptor prefixes (e.g., `"Lcom/applovin/"`) to target.
 * @param voidMethodNames Names of `void`-returning methods to short-circuit with `return-void`.
 * @param falseMethodNames Names of `boolean`-returning methods to short-circuit with `false`.
 * @param intMethodReturnValues Map of `int`-returning method names to constant `Int` return values.
 */
internal fun neutralizeSdkMethods(
    descriptorPrefixes: List<String>,
    voidMethodNames: Set<String> = emptySet(),
    falseMethodNames: Set<String> = emptySet(),
    intMethodReturnValues: Map<String, Int> = emptyMap(),
) {
    val matchingClasses = mutableListOf<ClassDef>()
    classDefForEach { classDef ->
        if (descriptorPrefixes.any { prefix -> classDef.type.startsWith(prefix) }) {
            val hasTarget = classDef.methods.any { method ->
                isPatchableMethod(method, voidMethodNames, falseMethodNames, intMethodReturnValues)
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
                mutableMethod.returnType == "I" && mutableMethod.name in intMethodReturnValues ->
                    mutableMethod.returnEarly(intMethodReturnValues.getValue(mutableMethod.name))
            }
        }
    }
}

/**
 * Rewrites matching `invoke-virtual` / `invoke-static` call sites across the APK to invoke static
 * hook methods in-place, preserving exact register layouts and instruction indices.
 *
 * Classes whose descriptor starts with any prefix in [excludedClassPrefixes] are skipped so hook
 * classes do not recursively rewrite calls to the original target methods.
 *
 * @param callMappings Map from original call signatures to replacement static hook signatures.
 * @param excludedClassPrefixes Dalvik class descriptor prefixes to skip during rewriting.
 */
internal fun redirectMethodCallsToStatic(
    callMappings: Map<MethodCallSignature, MethodCallSignature>,
    excludedClassPrefixes: List<String>,
) {
    val replacementRefs = callMappings.entries.map { (target, replacement) ->
        target to replacement.toMethodReference()
    }
    val matchingClasses = mutableListOf<ClassDef>()

    classDefForEach { classDef ->
        if (excludedClassPrefixes.any { prefix -> classDef.type.startsWith(prefix) }) {
            return@classDefForEach
        }
        val hasTargetCall = classDef.methods.any { method ->
            method.implementation?.instructions?.any { instruction ->
                findReplacementReference(instruction, replacementRefs) != null
            } == true
        }
        if (hasTargetCall) {
            matchingClasses.add(classDef)
        }
    }

    for (classDef in matchingClasses) {
        val mutableClass = mutableClassDefBy(classDef)
        for (mutableMethod in mutableClass.methods) {
            val implementation = mutableMethod.implementation ?: continue
            val instructions = implementation.instructions
            for (index in instructions.indices) {
                val instruction = instructions[index]
                val replacementRef = findReplacementReference(instruction, replacementRefs) ?: continue
                val replacementInstruction = buildStaticInvokeReplacement(instruction, replacementRef) ?: continue
                implementation.replaceInstruction(index, replacementInstruction)
            }
        }
    }
}

/**
 * Looks up the replacement [ImmutableMethodReference] for [instruction] if it is an eligible
 * virtual or static invoke matching one of [replacementRefs].
 */
private fun findReplacementReference(
    instruction: Instruction,
    replacementRefs: List<Pair<MethodCallSignature, ImmutableMethodReference>>,
): ImmutableMethodReference? {
    val opcode = instruction.opcode
    val isSupportedInvoke = opcode == Opcode.INVOKE_VIRTUAL ||
        opcode == Opcode.INVOKE_VIRTUAL_RANGE ||
        opcode == Opcode.INVOKE_STATIC ||
        opcode == Opcode.INVOKE_STATIC_RANGE
    if (!isSupportedInvoke) return null

    val methodRef = (instruction as? ReferenceInstruction)?.reference as? MethodReference ?: return null
    return replacementRefs.firstOrNull { (target, _) -> target.matches(methodRef) }?.second
}

/**
 * Builds an equivalent `invoke-static` or `invoke-static/range` instruction for [instruction]
 * targeting [replacementRef].
 */
private fun buildStaticInvokeReplacement(
    instruction: Instruction,
    replacementRef: ImmutableMethodReference,
): BuilderInstruction? {
    return when (instruction) {
        is FiveRegisterInstruction -> BuilderInstruction35c(
            Opcode.INVOKE_STATIC,
            instruction.registerCount,
            instruction.registerC,
            instruction.registerD,
            instruction.registerE,
            instruction.registerF,
            instruction.registerG,
            replacementRef,
        )
        is RegisterRangeInstruction -> BuilderInstruction3rc(
            Opcode.INVOKE_STATIC_RANGE,
            instruction.startRegister,
            instruction.registerCount,
            replacementRef,
        )
        else -> null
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
    intMethodReturnValues: Map<String, Int>,
): Boolean {
    if (!isConcreteNonConstructor(method)) return false
    return (method.returnType == "V" && method.name in voidMethodNames) ||
        (method.returnType == "Z" && method.name in falseMethodNames) ||
        (method.returnType == "I" && method.name in intMethodReturnValues)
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
