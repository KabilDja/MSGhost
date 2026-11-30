package com.messengerz.core

import android.util.Log
import com.messengerz.global.Global
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.callbacks.XC_LoadPackage
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam

/**
 * Modern libxposed entry (API 101+). Declared in META-INF/xposed/java_init.list; the scope is
 * fixed to Messenger via META-INF/xposed/scope.list + module.prop staticScope=true, so the manager
 * offers Messenger only and the daemon refuses anything else.
 *
 * The de.robv.android.xposed shims in this APK re-expose the classic hook API over the modern one,
 * so the feature code is unchanged from the legacy builds.
 */
class MessengerZ : XposedModule() {

    private var processName: String = ""

    override fun onModuleLoaded(param: ModuleLoadedParam) {
        processName = param.processName
        // Path of the module APK, for extracting the bundled dexkit .so (was initZygote).
        NativeLoader.modulePath = moduleApplicationInfo.sourceDir
        XposedBridge.attachHost(this)
    }

    override fun onPackageReady(param: PackageReadyParam) {
        if (param.packageName != "com.facebook.orca") return
        if (processName != "com.facebook.orca") return

        Log.d("MessengerZ", Global.VERSION)

        val lpparam = XC_LoadPackage.LoadPackageParam().apply {
            packageName = param.packageName
            processName = this@MessengerZ.processName
            classLoader = param.classLoader
            appInfo = param.applicationInfo
            isFirstPackage = param.isFirstPackage
        }

        ContextInjector.init(lpparam)
        FeatureManager.init(lpparam)
        MenuInjector.init(lpparam)
    }
}
