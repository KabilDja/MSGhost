package com.messengerz.features

import android.util.Log
import com.messengerz.core.GhostChats
import com.messengerz.core.IdLearner
import com.messengerz.core.MessengerVersion
import com.messengerz.core.Preferences
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

object NoTypingFeature {
    private const val TAG = "MessengerZ"

    // MailboxSDKJNI.dispatchVOOOZ command id for "typing indicator".
    // Drifts per Messenger version. v82=88, v562=90, v582=96, v587=96 (found via Debug Console / probe).

    fun init(lpparam: XC_LoadPackage.LoadPackageParam) {
        try {
            MessengerVersion.resolve(lpparam)
            IdLearner.hookComposer()
            val sdkClass = XposedHelpers.findClassIfExists("com.facebook.sdk.mca.MailboxSDKJNI", lpparam.classLoader)
            if (sdkClass != null) {
                hookSdk(sdkClass)
            } else {
                Log.e(TAG, "MailboxSDKJNI not found for Typing Hook")
            }

        } catch (e: Throwable) {
            Log.e(TAG, "Error in NoTypingFeature", e)
        }
    }

    private fun hookSdk(clazz: Class<*>) {
        val method = clazz.declaredMethods.firstOrNull { it.name == "dispatchVOOOZ" } ?: return

        XposedBridge.hookMethod(method, object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val cmdId = param.args.getOrNull(0) as? Int ?: return

                val token = GhostChats.tokenOf(param.args)
                if (cmdId == IdLearner.typingId) token?.let { GhostChats.remember(it) }
                if (!Preferences.isNoTypingEnabled || !GhostChats.appliesToToken(token)) return
                if (IdLearner.onTypingDispatch(cmdId)) {
                    Log.d(TAG, ">>> BLOCKED TYPING INDICATOR (ID: $cmdId, learning=${IdLearner.learningTyping}) <<< args=" + param.args.drop(1).joinToString { DispatchProbe.describe(it) })
                    param.result = null
                }
            }
        })
    }
}