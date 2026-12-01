package com.msghost.core

import android.app.Application
import android.content.Context
import android.util.Log
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

object ContextInjector {
    fun init(lpparam: XC_LoadPackage.LoadPackageParam) {
        try {
            XposedHelpers.findAndHookMethod(
                Application::class.java,
                "attach",
                Context::class.java,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val context = param.args[0] as Context

                        Preferences.init(context)

                        // Pass context to Logger explicitly
                        com.msghost.features.MessageLoggerFeature.setContext(context)

                        Log.d("MSGhost", "Context injected into Prefs and Logger.")
                    }
                }
            )
        } catch (e: Throwable) {
            Log.e("MSGhost", "Failed to hook Application context", e)
        }
    }
}