package de.robv.android.xposed

/**
 * Legacy-style hook callback, kept so the feature code reads like classic Xposed. Under the hood
 * [XposedBridge] routes every hook through the modern libxposed API (API 101+). These classes are
 * our own implementation, packaged with the module; no framework provides them anymore.
 */
open class XC_MethodHook {

    open fun beforeHookedMethod(param: MethodHookParam) {}

    open fun afterHookedMethod(param: MethodHookParam) {}

    open class MethodHookParam {
        /** The hooked method or constructor. */
        @JvmField
        var method: java.lang.reflect.Member? = null

        /** The receiver, or null for static methods. */
        @JvmField
        var thisObject: Any? = null

        /** Call arguments; edit before the original runs to change what it sees. */
        @JvmField
        var args: Array<Any?> = arrayOf()

        private var result: Any? = null
        private var throwable: Throwable? = null

        /** True once setResult was called in before: the original call is skipped, even for null. */
        internal var resultSet = false

        fun getResult(): Any? = result

        fun setResult(result: Any?) {
            this.result = result
            this.throwable = null
            this.resultSet = true
        }

        fun hasThrowable(): Boolean = throwable != null

        fun getThrowable(): Throwable? = throwable

        fun setThrowable(throwable: Throwable) {
            this.throwable = throwable
            this.result = null
            this.resultSet = false
        }

        /** Installs the outcome of the original call between before and after. */
        internal fun setOutcome(result: Any?, error: Throwable?) {
            this.result = result
            this.throwable = error
        }

        private val extras = HashMap<String, Any?>()

        fun setObjectExtra(key: String, obj: Any?) {
            extras[key] = obj
        }

        fun getObjectExtra(key: String): Any? = extras[key]
    }
}
