package android.app

import de.robv.android.xposed.XposedHelpers

/**
 * The one legacy helper the features use, backed by ActivityThread like the classic jar was.
 * Packaged with the module; the modern framework does not provide it.
 */
object AndroidAppHelper {

    @JvmStatic
    fun currentApplication(): Application? = try {
        XposedHelpers.callStaticMethod(
            XposedHelpers.findClass("android.app.ActivityThread", null),
            "currentApplication",
        ) as? Application
    } catch (t: Throwable) {
        null
    }
}
