package com.msghost.core

import android.util.Log
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import org.luckypray.dexkit.DexKitBridge
import java.lang.reflect.Member
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * All hooks of the global [Watcher]: every Mailbox door and every MQTT channel go through
 * [Watcher.onCall]; the block decision uses what the watcher knows (or the manual override).
 *
 * Safe hooking: MailboxSDKJNI is hooked at start (proven safe since v0.1.4). The other ~240
 * Mailbox*JNI classes are never hooked before their native library is loaded: SoLoader.loadLibrary
 * (pure Java) is hooked once, and when a mailbox library finishes loading, each JNI class is
 * initialised (its own static block loads its library) and its dispatches are hooked right then.
 * Failures are retried a few times and then shown as a warning, never silently skipped.
 */
object GhostHooks {
    private const val TAG = "MSGhost-Hooks"
    private const val CORE = "com.facebook.sdk.mca.MailboxSDKJNI"
    private const val MAX_TRIES = 3
    private const val T_START = "/t_st"
    private const val T_STOP = "/t_sp"

    private val MAILBOX_JNI = Regex("""com\.facebook\.[\w.]+\.mca\.Mailbox\w+JNI""")
    private val LIB_HINT = Regex("mailbox|msys|mca|mns", RegexOption.IGNORE_CASE)

    private val hooked: MutableSet<Member> = Collections.newSetFromMap(ConcurrentHashMap())
    private val doneClasses: MutableSet<String> = Collections.newSetFromMap(ConcurrentHashMap())
    private val tries = ConcurrentHashMap<String, Int>()
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "MSGhost-hooks").apply { isDaemon = true } }
    @Volatile private var allClasses: List<String>? = null
    @Volatile private var lastPass = 0L
    private var passQueued = false
    @Volatile private var firstChat = false
    private lateinit var lp: XC_LoadPackage.LoadPackageParam

    fun init(lpparam: XC_LoadPackage.LoadPackageParam) {
        lp = lpparam
        try {
            MessengerVersion.resolve(lpparam)
            IdLearner.hookComposer()
        } catch (e: Throwable) {
            Log.e(TAG, "init", e)
        }
        // 1. core door, at start
        try {
            val core = XposedHelpers.findClassIfExists(CORE, lpparam.classLoader)
            if (core == null) Watcher.warn("Mailbox core not found: seen and typing may not be protected")
            else if (hookDoors(core, true) == 0) Watcher.warn("Mailbox core could not be hooked: seen and typing may not be protected")
        } catch (e: Throwable) {
            Watcher.warn("Mailbox core hook failed: seen and typing may not be protected")
        }
        // 2. SoLoader (pure Java)
        hookSoLoader(lpparam)
        // 3. MQTT channels, off the main thread
        worker.execute { hookMqtt(lpparam) }
    }

    // ---- block helper -----------------------------------------------------------------

    /** Skips the original only when that is safe for its return type. Returns true if blocked. */
    private fun tryBlock(p: XC_MethodHook.MethodHookParam): Boolean {
        val rt = (p.method as? Method)?.returnType ?: return false
        when {
            rt == Void.TYPE -> p.result = null
            rt == java.lang.Boolean.TYPE -> p.result = false
            rt == Integer.TYPE -> p.result = 0
            rt == java.lang.Long.TYPE -> p.result = 0L
            else -> return false // an object result could crash the caller: do not block
        }
        return true
    }

    // ---- doors ------------------------------------------------------------------------

    private fun hookDoors(cls: Class<*>, core: Boolean): Int {
        val short = cls.simpleName.removePrefix("Mailbox").removeSuffix("JNI")
        var n = 0
        for (m in cls.declaredMethods) {
            if (!m.name.startsWith("dispatch")) continue
            if (!hooked.add(m)) { n++; continue }
            val label = if (core) m.name else "$short.${m.name}"
            try {
                XposedBridge.hookMethod(m, object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        try { onDoor(label, param) } catch (_: Throwable) { /* never affect Messenger */ }
                    }
                })
                n++
            } catch (e: Throwable) {
                hooked.remove(m)
            }
        }
        return n
    }

    private fun onDoor(label: String, p: XC_MethodHook.MethodHookParam) {
        val args = p.args
        val id = args.getOrNull(0) as? Int
        val key = "$label#${id ?: "-"}"
        if (DebugLog.capturing) DebugLog.add(label, id, args.size)
        Watcher.onCall(key, args, false)
        val token = GhostChats.tokenOf(args)
        if (token != null && !firstChat) { firstChat = true; requestPass() } // a chat is in use: make sure the pass ran
        if (Watcher.isActive(Watcher.Kind.SEND, key) && token != null) ReplyClear.allow(token)
        if (Watcher.isActive(Watcher.Kind.SEEN, key)) {
            if (Watcher.mayBlock(Watcher.Kind.SEEN, key) && Preferences.isNoSeenEnabled) {
                if (Preferences.isClearOnReplyEnabled && ((token != null && ReplyClear.consume(token)) || ReplyClear.consume(""))) return
                if (tryBlock(p)) Log.d(TAG, ">>> BLOCKED SEEN ($key) <<<")
            }
        }
        if (Watcher.isActive(Watcher.Kind.TYPING, key)) {
            if (Watcher.mayBlock(Watcher.Kind.TYPING, key) && Preferences.isNoTypingEnabled) {
                if (tryBlock(p)) Log.d(TAG, ">>> BLOCKED TYPING ($key) <<<")
            }
        }
    }

    // ---- SoLoader ---------------------------------------------------------------------

    private fun hookSoLoader(lpparam: XC_LoadPackage.LoadPackageParam) {
        var done = false
        for (attempt in 1..MAX_TRIES) {
            try {
                val cls = XposedHelpers.findClassIfExists("com.facebook.soloader.SoLoader", lpparam.classLoader)
                if (cls != null) {
                    var n = 0
                    for (m in cls.declaredMethods) {
                        if (m.name != "loadLibrary" || m.parameterTypes.firstOrNull() != String::class.java) continue
                        XposedBridge.hookMethod(m, object : XC_MethodHook() {
                            override fun afterHookedMethod(param: MethodHookParam) {
                                try {
                                    if (param.throwable != null) return
                                    val name = param.args.getOrNull(0) as? String ?: return
                                    Watcher.noteLib(name)
                                    if (LIB_HINT.containsMatchIn(name)) requestPass()
                                } catch (_: Throwable) {}
                            }
                        })
                        n++
                    }
                    if (n > 0) { done = true; break }
                }
            } catch (e: Throwable) {
                Log.e(TAG, "SoLoader hook attempt $attempt", e)
            }
        }
        if (!done) Watcher.warn("Library loading could not be watched: seen and typing are only protected on the core Mailbox")
    }

    /** Called when a mailbox library finished loading, or when a chat is first used. */
    fun requestPass() {
        synchronized(this) {
            if (passQueued) return
            passQueued = true
        }
        worker.execute {
            try { Thread.sleep(400) } catch (_: Throwable) {} // let the library finish its own setup
            synchronized(this) { passQueued = false }
            try { pass() } catch (e: Throwable) { Log.e(TAG, "pass", e) }
        }
    }

    private fun classList(): List<String> {
        allClasses?.let { return it }
        @Suppress("DEPRECATION")
        val l = dalvik.system.DexFile(lp.appInfo.sourceDir).entries().asSequence()
            .filter { MAILBOX_JNI.matches(it) && it != CORE }.toList()
        allClasses = l
        Watcher.event("Mailbox JNI classes found: ${l.size}")
        return l
    }

    private fun pass() {
        val names = try { classList() } catch (e: Throwable) {
            Watcher.warn("Mailbox classes could not be listed: seen and typing are only protected on the core Mailbox")
            return
        }
        var newly = 0
        for (cn in names) {
            if (cn in doneClasses) continue
            if ((tries[cn] ?: 0) >= MAX_TRIES) continue
            try {
                // initialising the class runs its static block, which loads its own library first
                val cls = Class.forName(cn, true, lp.classLoader)
                if (hookDoors(cls, false) >= 0) { doneClasses.add(cn); newly++ }
            } catch (e: Throwable) {
                val t = (tries[cn] ?: 0) + 1
                tries[cn] = t
                if (t >= MAX_TRIES) Watcher.event("class not hooked after $t tries: ${cn.substringAfterLast('.')}")
            }
        }
        val failed = names.count { (tries[it] ?: 0) >= MAX_TRIES && it !in doneClasses }
        Watcher.event("Mailbox pass: +$newly hooked, ${doneClasses.size}/${names.size} total, $failed failed")
        // a failed class can retry on the next library load; once all tries are used, tell the user
        if (failed > 0) Watcher.warn("$failed Mailbox classes could not be hooked: events there are not protected")
    }

    // ---- MQTT channels ----------------------------------------------------------------

    private fun hookMqtt(lpparam: XC_LoadPackage.LoadPackageParam) {
        var count = 0
        for (attempt in 1..MAX_TRIES) {
            try {
                count = installMqtt(lpparam)
                if (count > 0) break
            } catch (e: Throwable) {
                Log.e(TAG, "MQTT hook attempt $attempt", e)
            }
            try { Thread.sleep(3000) } catch (_: Throwable) {}
        }
        if (count == 0) Watcher.warn("Typing is not protected: the MQTT send could not be hooked")
        else Watcher.event("MQTT: $count methods watched")
    }

    private fun installMqtt(lpparam: XC_LoadPackage.LoadPackageParam): Int {
        val cls = XposedHelpers.findClassIfExists("com.facebook.mqtt.service.XplatNativeClientWrapper", lpparam.classLoader)
        var n = 0
        val classes = LinkedHashSet<String>()
        if (cls != null) {
            classes.add(cls.name)
            val iface = cls.interfaces.firstOrNull { i -> i.declaredMethods.any { it.name == "setForeground" } }
            if (iface != null) {
                NativeLoader.load("dexkit", java.io.File(lpparam.appInfo.dataDir, "cache"))
                DexKitBridge.create(lpparam.appInfo.sourceDir).use { b ->
                    b.findClass { matcher { addInterface(iface.name) } }.forEach { classes.add(it.name) }
                }
            }
        }
        for (cn in classes) {
            val c = XposedHelpers.findClassIfExists(cn, lpparam.classLoader) ?: continue
            for (m in c.declaredMethods) {
                if (Modifier.isAbstract(m.modifiers) || Modifier.isNative(m.modifiers)) continue
                if (m.parameterTypes.none { it == String::class.java }) continue
                if (!hooked.add(m)) { n++; continue }
                try {
                    XposedBridge.hookMethod(m, channelHook("${c.simpleName}.${m.name}", null))
                    n++
                } catch (e: Throwable) { hooked.remove(m) }
            }
        }
        if (n == 0) n = installMqttByString(lpparam)
        return n
    }

    /** Fallback: find the methods that contain the typing topic string, in case the wrapper was renamed. */
    private fun installMqttByString(lpparam: XC_LoadPackage.LoadPackageParam): Int {
        var n = 0
        NativeLoader.load("dexkit", java.io.File(lpparam.appInfo.dataDir, "cache"))
        val found = DexKitBridge.create(lpparam.appInfo.sourceDir).use { b ->
            b.findMethod { matcher { usingStrings(T_START) } }.mapNotNull {
                try { it.getMethodInstance(lpparam.classLoader) } catch (_: Throwable) { null }
            }
        }
        for (m in found) {
            if (Modifier.isAbstract(m.modifiers) || Modifier.isNative(m.modifiers)) continue
            if (!hooked.add(m)) { n++; continue }
            try {
                XposedBridge.hookMethod(m, channelHook("${m.declaringClass.simpleName}.${m.name}", T_START))
                n++
            } catch (e: Throwable) { hooked.remove(m) }
        }
        if (n > 0) Watcher.event("MQTT: wrapper not found, using string scan ($n methods)")
        return n
    }

    private fun channelHook(label: String, forced: String?) = object : XC_MethodHook() {
        override fun beforeHookedMethod(param: MethodHookParam) {
            try { onChannel(label, forced, param) } catch (_: Throwable) { /* never affect Messenger */ }
        }
    }

    private fun looksLikeTopic(s: String) = s.length in 2..40 && s[0] == '/' && s.none { it == ' ' || it == '\n' }

    private fun onChannel(label: String, forced: String?, p: XC_MethodHook.MethodHookParam) {
        val topic = forced ?: (p.args.firstOrNull { it is String && looksLikeTopic(it) } as String?) ?: return
        val key = "mqtt:$topic"
        if (DebugLog.capturing) DebugLog.note("mqtt $topic via $label")
        Watcher.onCall(key, null, true)
        if (Watcher.isActive(Watcher.Kind.SEND, key)) ReplyClear.allow("") // a send over a channel carries no chat
        val typingActive = Watcher.mayBlock(Watcher.Kind.TYPING, key) ||
            (topic == T_STOP && Watcher.mayBlock(Watcher.Kind.TYPING, "mqtt:$T_START"))
        if (typingActive && Preferences.isNoTypingEnabled) {
            if (tryBlock(p)) Log.d(TAG, ">>> BLOCKED TYPING ($key) <<<")
            else Watcher.warn("Typing publish returns an object, not blocked safely")
        }
        if (Watcher.mayBlock(Watcher.Kind.SEEN, key) && Preferences.isNoSeenEnabled) {
            if (Preferences.isClearOnReplyEnabled && ReplyClear.consume("")) return
            if (tryBlock(p)) Log.d(TAG, ">>> BLOCKED SEEN ($key) <<<")
        }
    }

    fun describe(a: Any?): String = when (a) {
        null -> "null"
        is Number, is Boolean -> "${a.javaClass.simpleName}:$a"
        is String -> "\"${a.take(30)}\""
        else -> a.javaClass.name.substringAfterLast('.') + "@" + a.toString().take(60).replace('\n', ' ')
    }
}
