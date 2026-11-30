package com.messengerz.core

import android.os.Build
import android.util.Log
import java.io.File
import java.util.zip.ZipFile

/**
 * Loads bundled native libs (dexkit) in both packagings:
 *  - LSPatch / embedded: the .so sits on the host's library path, System.loadLibrary works.
 *  - LSPosed module: code runs inside Messenger, whose library path has no dexkit. Extract the
 *    matching-ABI .so from the module APK into the host's cache dir and System.load that path.
 */
object NativeLoader {
    private const val TAG = "MessengerZ"

    /** Set from IXposedHookZygoteInit.initZygote (path of the module APK). Null when embedded. */
    @Volatile
    var modulePath: String? = null

    @Volatile
    private var loaded = false

    @Synchronized
    fun load(name: String, cacheDir: File?) {
        if (loaded) return
        try {
            System.loadLibrary(name)
            loaded = true
            return
        } catch (e: UnsatisfiedLinkError) {
            Log.d(TAG, "loadLibrary($name) failed, trying module APK extraction")
        }
        val apk = modulePath ?: throw UnsatisfiedLinkError("lib$name.so not on library path and module path unknown")
        val dir = cacheDir ?: throw UnsatisfiedLinkError("no cache dir to extract lib$name.so")
        ZipFile(apk).use { zip ->
            for (abi in Build.SUPPORTED_ABIS) {
                val entry = zip.getEntry("lib/$abi/lib$name.so") ?: continue
                val out = File(dir, "messengerz-$name-${File(apk).lastModified()}-$abi.so")
                if (!out.exists() || out.length() != entry.size) {
                    val tmp = File(dir, out.name + ".tmp")
                    zip.getInputStream(entry).use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
                    tmp.renameTo(out)
                }
                System.load(out.absolutePath)
                loaded = true
                return
            }
        }
        throw UnsatisfiedLinkError("lib$name.so not found in module APK for ${Build.SUPPORTED_ABIS.joinToString()}")
    }
}
