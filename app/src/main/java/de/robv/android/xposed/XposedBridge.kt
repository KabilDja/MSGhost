package de.robv.android.xposed

import io.github.libxposed.api.XposedInterface
import java.lang.reflect.Executable
import java.lang.reflect.Member

/**
 * Legacy static entry points, re-implemented over the modern libxposed hook API. The module entry
 * attaches itself with [attachHost] before any feature init runs; every hook call then goes
 * through [XposedInterface.hook].
 */
object XposedBridge {

    @Volatile
    private var host: XposedInterface? = null

    internal fun attachHost(h: XposedInterface) {
        host = h
    }

    @JvmStatic
    fun hookMethod(hookMethod: Member, callback: XC_MethodHook): XC_MethodHook {
        val h = host ?: throw IllegalStateException("Xposed host not attached")
        h.hook(hookMethod as Executable).intercept(HookerAdapter(hookMethod, callback))
        return callback
    }

    @JvmStatic
    fun hookAllMethods(clazz: Class<*>, methodName: String, callback: XC_MethodHook): Set<XC_MethodHook> {
        val hooked = LinkedHashSet<XC_MethodHook>()
        var c: Class<*>? = clazz
        while (c != null) {
            for (m in c.declaredMethods) {
                if (m.name == methodName) {
                    hookMethod(m, callback)
                    hooked.add(callback)
                }
            }
            c = c.superclass
        }
        if (hooked.isEmpty()) throw NoSuchMethodError(methodName)
        return hooked
    }

    @JvmStatic
    fun hookAllConstructors(clazz: Class<*>, callback: XC_MethodHook): Set<XC_MethodHook> {
        val hooked = LinkedHashSet<XC_MethodHook>()
        for (ctor in clazz.declaredConstructors) {
            hookMethod(ctor, callback)
            hooked.add(callback)
        }
        if (hooked.isEmpty()) throw NoSuchMethodError("<init>")
        return hooked
    }

    /**
     * Runs a legacy before/after pair around the modern interceptor chain: before can replace the
     * result (skipping the original) or rewrite args; after always runs and can replace the result
     * or the thrown error.
     */
    private class HookerAdapter(
        private val member: Member,
        private val callback: XC_MethodHook,
    ) : XposedInterface.Hooker {

        override fun intercept(chain: XposedInterface.Chain): Any? {
            val param = XC_MethodHook.MethodHookParam()
            param.method = member
            param.thisObject = chain.thisObject
            param.args = chain.args.toTypedArray()

            callback.beforeHookedMethod(param)

            if (!param.hasThrowable() && !param.resultSet) {
                try {
                    @Suppress("UNCHECKED_CAST")
                    param.setOutcome(chain.proceed(param.args as Array<Any?>), null)
                } catch (t: Throwable) {
                    param.setOutcome(null, t)
                }
            }

            callback.afterHookedMethod(param)

            param.throwable?.let { throw it }
            return param.result
        }
    }
}
