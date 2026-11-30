package de.robv.android.xposed

/**
 * The small slice of XposedHelpers the features use, re-implemented on plain reflection so the
 * module carries no dependency on the legacy Xposed API jar.
 */
object XposedHelpers {

    @JvmStatic
    fun findClass(className: String, classLoader: ClassLoader?): Class<*> =
        Class.forName(className, false, classLoader ?: ClassLoader.getSystemClassLoader())

    @JvmStatic
    fun findClassIfExists(className: String, classLoader: ClassLoader?): Class<*>? =
        try {
            findClass(className, classLoader)
        } catch (e: ClassNotFoundException) {
            null
        }

    @JvmStatic
    fun findAndHookMethod(
        className: String,
        classLoader: ClassLoader?,
        methodName: String,
        vararg parameterTypesAndCallback: Any?,
    ): XC_MethodHook = findAndHookMethod(findClass(className, classLoader), methodName, *parameterTypesAndCallback)

    @JvmStatic
    fun findAndHookMethod(
        clazz: Class<*>,
        methodName: String,
        vararg parameterTypesAndCallback: Any?,
    ): XC_MethodHook {
        require(parameterTypesAndCallback.isNotEmpty()) { "no callback supplied" }
        val callback = parameterTypesAndCallback.last() as XC_MethodHook
        val paramTypes = parameterTypesAndCallback.dropLast(1).map {
            when (it) {
                is Class<*> -> it
                is String -> findClass(it, clazz.classLoader)
                else -> throw IllegalArgumentException("bad parameter type: $it")
            }
        }.toTypedArray()
        return XposedBridge.hookMethod(findMethodExact(clazz, methodName, paramTypes), callback)
    }

    private fun findMethodExact(clazz: Class<*>, name: String, paramTypes: Array<Class<*>>): java.lang.reflect.Method {
        var c: Class<*>? = clazz
        while (c != null) {
            for (m in c.declaredMethods) {
                if (m.name == name && m.parameterTypes.contentEquals(paramTypes)) return m
            }
            c = c.superclass
        }
        throw NoSuchMethodError("$name in ${clazz.name}")
    }

    private fun findMethodBestMatch(clazz: Class<*>, name: String, args: Array<out Any?>): java.lang.reflect.Method {
        var c: Class<*>? = clazz
        while (c != null) {
            for (m in c.declaredMethods) {
                if (m.name != name || m.parameterTypes.size != args.size) continue
                val matches = m.parameterTypes.indices.all { i -> args[i] == null || box(m.parameterTypes[i]).isInstance(args[i]) }
                if (matches) return m.apply { isAccessible = true }
            }
            c = c.superclass
        }
        throw NoSuchMethodError("best match $name in ${clazz.name}")
    }

    private fun box(t: Class<*>): Class<*> = when (t) {
        java.lang.Boolean.TYPE -> java.lang.Boolean::class.java
        java.lang.Byte.TYPE -> java.lang.Byte::class.java
        Character.TYPE -> Character::class.java
        java.lang.Short.TYPE -> java.lang.Short::class.java
        java.lang.Integer.TYPE -> java.lang.Integer::class.java
        java.lang.Long.TYPE -> java.lang.Long::class.java
        java.lang.Float.TYPE -> java.lang.Float::class.java
        java.lang.Double.TYPE -> java.lang.Double::class.java
        else -> t
    }

    @JvmStatic
    fun callMethod(obj: Any?, methodName: String, vararg args: Any?): Any? {
        requireNotNull(obj) { "callMethod on null receiver" }
        return findMethodBestMatch(obj.javaClass, methodName, args).invoke(obj, *args)
    }

    @JvmStatic
    fun callStaticMethod(clazz: Class<*>, methodName: String, vararg args: Any?): Any? =
        findMethodBestMatch(clazz, methodName, args).invoke(null, *args)

    @JvmStatic
    fun setIntField(obj: Any?, fieldName: String, value: Int) {
        requireNotNull(obj) { "setIntField on null receiver" }
        var c: Class<*>? = obj.javaClass
        while (c != null) {
            try {
                val f = c.getDeclaredField(fieldName)
                f.isAccessible = true
                f.setInt(obj, value)
                return
            } catch (e: NoSuchFieldException) {
                c = c.superclass
            }
        }
        throw NoSuchFieldError("$fieldName in ${obj.javaClass.name}")
    }
}
