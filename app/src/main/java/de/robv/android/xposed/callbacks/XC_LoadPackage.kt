package de.robv.android.xposed.callbacks

import android.content.pm.ApplicationInfo

/** Legacy container type kept for the feature init signatures; built by the modern module entry. */
class XC_LoadPackage {
    open class LoadPackageParam {
        @JvmField
        var packageName: String = ""

        @JvmField
        var processName: String = ""

        @JvmField
        var classLoader: ClassLoader = ClassLoader.getSystemClassLoader()

        @JvmField
        lateinit var appInfo: ApplicationInfo

        @JvmField
        var isFirstPackage: Boolean = false
    }
}
