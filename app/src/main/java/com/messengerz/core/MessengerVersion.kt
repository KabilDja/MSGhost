package com.messengerz.core

import android.util.Log
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

/**
 * Per-Messenger-version MSYS command ids. These drift every release, so an unknown version
 * disables No Seen / No Typing (with a log warning) instead of blocking a wrong command.
 * To support a new version, add one line to [IDS] (see docs/messenger/hook-ids.md).
 */
object MessengerVersion {
    private const val TAG = "MessengerZ"

    data class Ids(val seen: Int, val typing: Int)

    /** Messenger major version (first number of versionName) -> command ids. */
    private val IDS = mapOf(
        582 to Ids(seen = 88, typing = 96),
        587 to Ids(seen = 88, typing = 96),
        588 to Ids(seen = 92, typing = 100), // 588.1.0.66.98, captured with the Debug Console (dispatchVOOOOO n=6 id=92, dispatchVOOOZ n=5 id=100)
    )

    fun byMajor(major: Int): Ids? = IDS[major]

    @Volatile private var resolved = false
    @Volatile var versionName: String? = null
        private set
    @Volatile var ids: Ids? = null
        private set

    @Synchronized
    fun resolve(lpparam: XC_LoadPackage.LoadPackageParam): Ids? {
        if (resolved) return ids
        resolved = true
        try {
            // Read from the APK file, not PackageManager.getPackageInfo (SpoofVersionFeature hooks that one).
            val at = XposedHelpers.callStaticMethod(
                XposedHelpers.findClass("android.app.ActivityThread", null), "currentActivityThread")
            val ctx = XposedHelpers.callMethod(at, "getSystemContext") as android.content.Context
            versionName = ctx.packageManager.getPackageArchiveInfo(lpparam.appInfo.sourceDir, 0)?.versionName
        } catch (e: Throwable) {
            Log.e(TAG, "Could not read Messenger version", e)
        }
        val major = versionName?.substringBefore('.')?.toIntOrNull()
        ids = major?.let { IDS[it] }
        if (ids == null) {
            Log.w(TAG, "Messenger $versionName: no known command ids; No Seen / No Typing disabled. Capture ids with the Debug Console and add them to MessengerVersion.IDS.")
        }
        return ids
    }
}
