package dev.whizzzkid.patches.brickblast.ads

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.classDefByOrNull
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import app.morphe.patcher.util.returnEarly
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import dev.whizzzkid.patches.shared.Constants.COMPATIBILITY_BRICK_BLAST

private const val ADS_PLUGIN_DESCRIPTOR = "Lcom/easybrain/ads/unity/AdsPlugin;"
private const val REWARDED_CALLBACK_DESCRIPTOR =
    "Lcom/easybrain/ads/unity/AdsPlugin\$setRewardedCallback\$2\$1;"
private const val EMIT_REWARDED_STATE_METHOD = "morpheEmitRewardedState"
private const val REWARDED_STATE_EVENT = "EARewardedStateChanged"
private const val REWARDED_STATE_KEY = "state"

/**
 * Resolved descriptors for Easybrain's obfuscated `UnityMessage` bridge class.
 */
private data class UnityMessageBridge(
    val classDescriptor: String,
    val putMethodName: String,
    val sendMethodName: String,
)

/**
 * Reports rewarded ads as always cached and immediately completes rewarded ad requests on
 * Brick Blast without waiting for ad-loading countdowns or playing ads.
 *
 * When ad SDKs are disabled by [dev.whizzzkid.patches.common.ads.removeAdsPatch], Unity's
 * `SecondChanceRewardedButton` ("Lift Blocks Up") and `BoosterNoAdsPopup` ("No Ads Available /
 * Loading Ad") fall back to loading countdowns because `AdsPlugin.IsRewardedCached` returns
 * `false`. Patching `AdsPlugin`'s rewarded bridge keeps rewarded actions immediately ready and
 * emits the expected `EARewardedStateChanged` lifecycle events (`shown` -> `completed` ->
 * `closed` -> `cached`) as soon as Unity invokes `ShowRewarded`.
 */
@Suppress("unused")
val instantRewardedAdsPatch = patch(
    name = "Instant rewarded ads",
    description = "Removes rewarded ad loading countdowns and grants rewarded actions immediately without playing ads.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_BRICK_BLAST)

    execute {
        val bridge = resolveUnityMessageBridge()
        val adsPluginDef = classDefByOrNull(ADS_PLUGIN_DESCRIPTOR)
            ?: throw PatchException("Could not find $ADS_PLUGIN_DESCRIPTOR")
        val adsPluginClass = mutableClassDefBy(adsPluginDef)

        val emitHelper = ImmutableMethod(
            ADS_PLUGIN_DESCRIPTOR,
            EMIT_REWARDED_STATE_METHOD,
            listOf(ImmutableMethodParameter("Ljava/lang/String;", null, "state")),
            "V",
            AccessFlags.PRIVATE.value or AccessFlags.STATIC.value,
            null,
            null,
            MutableMethodImplementation(3),
        ).toMutable().apply {
            addInstructions(
                0,
                """
                    new-instance v0, ${bridge.classDescriptor}
                    const-string v1, "$REWARDED_STATE_EVENT"
                    invoke-direct {v0, v1}, ${bridge.classDescriptor}-><init>(Ljava/lang/String;)V
                    const-string v1, "$REWARDED_STATE_KEY"
                    invoke-virtual {v0, v1, p0}, ${bridge.classDescriptor}->${bridge.putMethodName}(Ljava/lang/String;Ljava/lang/Object;)${bridge.classDescriptor}
                    invoke-virtual {v0}, ${bridge.classDescriptor}->${bridge.sendMethodName}()V
                    return-void
                """.trimIndent(),
            )
        }
        adsPluginClass.methods.add(emitHelper)

        val enableRewarded = adsPluginClass.methods.firstOrNull {
            it.name == "EnableRewarded" && it.parameterTypes.isEmpty() && it.returnType == "V"
        } ?: throw PatchException("Could not find AdsPlugin.EnableRewarded()")
        enableRewarded.addInstructions(
            0,
            """
                const-string v0, "cached"
                invoke-static {v0}, $ADS_PLUGIN_DESCRIPTOR->$EMIT_REWARDED_STATE_METHOD(Ljava/lang/String;)V
                return-void
            """.trimIndent(),
        )

        val disableRewarded = adsPluginClass.methods.firstOrNull {
            it.name == "DisableRewarded" && it.parameterTypes.isEmpty() && it.returnType == "V"
        } ?: throw PatchException("Could not find AdsPlugin.DisableRewarded()")
        disableRewarded.returnEarly()

        val isRewardedCached = adsPluginClass.methods.firstOrNull {
            it.name == "IsRewardedCached" &&
                it.parameterTypes == listOf("Ljava/lang/String;") &&
                it.returnType == "Z"
        } ?: throw PatchException("Could not find AdsPlugin.IsRewardedCached(String)")
        isRewardedCached.returnEarly(true)

        val showRewarded = adsPluginClass.methods.firstOrNull {
            it.name == "ShowRewarded" &&
                it.parameterTypes == listOf("Ljava/lang/String;") &&
                it.returnType == "Z"
        } ?: throw PatchException("Could not find AdsPlugin.ShowRewarded(String)")
        showRewarded.addInstructions(
            0,
            """
                const-string v0, "shown"
                invoke-static {v0}, $ADS_PLUGIN_DESCRIPTOR->$EMIT_REWARDED_STATE_METHOD(Ljava/lang/String;)V
                const-string v0, "completed"
                invoke-static {v0}, $ADS_PLUGIN_DESCRIPTOR->$EMIT_REWARDED_STATE_METHOD(Ljava/lang/String;)V
                const-string v0, "closed"
                invoke-static {v0}, $ADS_PLUGIN_DESCRIPTOR->$EMIT_REWARDED_STATE_METHOD(Ljava/lang/String;)V
                const-string v0, "cached"
                invoke-static {v0}, $ADS_PLUGIN_DESCRIPTOR->$EMIT_REWARDED_STATE_METHOD(Ljava/lang/String;)V
                const/4 v0, 0x1
                return v0
            """.trimIndent(),
        )
    }
}

/**
 * Discovers the obfuscated `UnityMessage` class and its `put`/`send` method names by inspecting
 * `AdsPlugin$setRewardedCallback$2$1.invokeSuspend`, avoiding hardcoded R8 class names.
 */
private fun resolveUnityMessageBridge(): UnityMessageBridge {
    val callbackClass = classDefByOrNull(REWARDED_CALLBACK_DESCRIPTOR)
        ?: throw PatchException("Could not find $REWARDED_CALLBACK_DESCRIPTOR")
    val invokeSuspend = callbackClass.methods.firstOrNull { it.name == "invokeSuspend" }
        ?: throw PatchException("Could not find invokeSuspend in $REWARDED_CALLBACK_DESCRIPTOR")
    val instructions = invokeSuspend.implementation?.instructions
        ?: throw PatchException("invokeSuspend has no implementation in $REWARDED_CALLBACK_DESCRIPTOR")

    val methodRefs = instructions.mapNotNull { (it as? ReferenceInstruction)?.reference as? MethodReference }
    val sendRef = methodRefs.firstOrNull {
        it.name == "send" && it.parameterTypes.isEmpty() && it.returnType == "V"
    } ?: throw PatchException("Could not locate UnityMessage.send() in $REWARDED_CALLBACK_DESCRIPTOR")

    val messageType = sendRef.definingClass
    val putRef = methodRefs.firstOrNull {
        it.definingClass == messageType &&
            it.parameterTypes == listOf("Ljava/lang/String;", "Ljava/lang/Object;") &&
            it.returnType == messageType
    } ?: throw PatchException("Could not locate UnityMessage.put(String, Object) on $messageType")

    return UnityMessageBridge(
        classDescriptor = messageType,
        putMethodName = putRef.name,
        sendMethodName = sendRef.name,
    )
}
