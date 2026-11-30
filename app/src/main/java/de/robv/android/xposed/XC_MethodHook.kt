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

        private var _result: Any? = null
        private var _throwable: Throwable? = null

        /** True once result is assigned in before: the original call is skipped, even for null. */
        internal var resultSet = false

        /** Assigning replaces the result (and clears any error); in before it skips the original. */
        var result: Any?
            get() = _result
            set(value) {
                _result = value
                _throwable = null
                resultSet = true
            }

        var throwable: Throwable?
            get() = _throwable
            internal set(value) {
                _throwable = value
            }

        fun hasThrowable(): Boolean = _throwable != null

        fun getResult(): Any? = _result

        fun setResult(result: Any?) {
            this.result = result
        }

        fun getThrowable(): Throwable? = _throwable

        fun setThrowable(throwable: Throwable) {
            _throwable = throwable
            _result = null
            resultSet = false
        }

        /** Installs the outcome of the original call between before and after. */
        internal fun setOutcome(result: Any?, error: Throwable?) {
            _result = result
            _throwable = error
        }

        private val extras = HashMap<String, Any?>()

        fun setObjectExtra(key: String, obj: Any?) {
            extras[key] = obj
        }

        fun getObjectExtra(key: String): Any? = extras[key]
    }
}
