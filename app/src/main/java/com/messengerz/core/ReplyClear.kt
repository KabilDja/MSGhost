package com.messengerz.core

import android.util.Log
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.util.WeakHashMap

/**
 * Clear-on-reply: when YOU send a message in a thread, let exactly one "seen" call through for that
 * thread so Messenger's unread banner clears. Everything else about seen stays blocked.
 *
 * How it recognises a send without any user action:
 *  1. The composer text goes from something to empty (text field cleared).
 *  2. Thread-scoped Mailbox dispatches that fire in the next [WINDOW_MS] are send candidates.
 *  3. A candidate must never fire outside such windows (that rules out chatty or draft calls) and
 *     must be the unique top candidate after [NEED] sends. It is then saved per Messenger version.
 *  4. From then on, the learned send call for a thread opens a [ALLOW_MS] allowance for that thread
 *     and the next seen call for the same thread is let through once.
 * Fail-closed: until the send call is learned, or when anything is unclear, nothing is let through.
 */
object ReplyClear {
    private const val TAG = "MessengerZ"
    private const val WINDOW_MS = 1500L
    private const val ALLOW_MS = 2500L
    private const val NEED = 2

    @Volatile private var lastClear = 0L
    private val prevLen = WeakHashMap<Any, Int>()
    private val candidates = HashMap<String, Int>()
    private val background = HashSet<String>()
    private val allowances = HashMap<String, Long>()
    @Volatile var sendKey: String? = null; private set
    @Volatile var learning = false; private set
    @Volatile private var ready = false

    val statusText: String
        get() { prep(); return if (sendKey != null) "learned" else if (learning) "learning" else "idle" }

    @Synchronized
    private fun prep() {
        if (ready) return
        val v = IdLearner.messengerVersion ?: return
        ready = true
        val saved = IdLearner.cfgGet("send_key")
        if (saved != null && IdLearner.cfgGet("send_version") == v) sendKey = saved else learning = true
    }

    fun onComposer(view: Any, len: Int) {
        val prev = synchronized(prevLen) { val p = prevLen[view] ?: 0; prevLen[view] = len; p }
        if (len == 0 && prev > 0) lastClear = System.currentTimeMillis()
    }

    private fun inWindow() = lastClear != 0L && System.currentTimeMillis() - lastClear <= WINDOW_MS

    fun onDispatch(method: String, args: Array<Any?>) {
        val id = args.getOrNull(0) as? Int ?: return
        if (id == IdLearner.seenId || id == IdLearner.typingId) return
        prep()
        val token = GhostChats.tokenOf(args) ?: return
        val key = "$method#$id"
        val sk = sendKey
        if (sk != null) {
            if (key == sk) synchronized(allowances) { allowances[token] = System.currentTimeMillis() }
            return
        }
        if (!learning) return
        synchronized(candidates) {
            if (!inWindow()) { background.add(key); candidates.remove(key); return }
            if (key in background) return
            val n = (candidates[key] ?: 0) + 1
            candidates[key] = n
            Log.i(TAG, "ReplyClear: send candidate $key sighting $n")
            val top = candidates.entries.sortedByDescending { it.value }
            val best = top.first()
            if (best.value >= NEED && (top.size == 1 || top[1].value < best.value)) {
                sendKey = best.key; learning = false
                IdLearner.cfgPut("send_key", best.key)
                IdLearner.cfgPut("send_version", IdLearner.messengerVersion ?: "")
                Log.i(TAG, "ReplyClear: locked send call ${best.key}")
            }
        }
    }

    /** True once if a send was just seen in this thread. Consumes the allowance. */
    fun consume(token: String): Boolean = synchronized(allowances) {
        val t = allowances.remove(token) ?: return false
        System.currentTimeMillis() - t <= ALLOW_MS
    }

    /** Forget the learned send call (used by Re-learn). */
    fun forget() { IdLearner.cfgPut("send_key", ""); }

    /**
     * Hooks the dispatch methods on MailboxSDKJNI only.
     *
     * v0.1.5 hooked every dispatch method on all ~240 per-feature Mailbox*JNI classes (1438 hooks)
     * and that crashed Messenger 588.1.0.66.98 seconds after launch: those classes' native methods
     * are bound lazily when their .so loads, and hooking them first left dispatchCqlOIJJO and friends
     * unbound -> UnsatisfiedLinkError -> SIGABRT (his tombstones, 2026-11-30). MailboxSDKJNI is the
     * proven-safe surface: DispatchProbe and the seen/typing hooks have hooked it since v0.1.4 with
     * no issues. If the send call does not flow through MailboxSDKJNI, learning simply never locks
     * (fail-closed) and no seen is ever let through.
     */
    fun install(lpparam: XC_LoadPackage.LoadPackageParam) {
        try {
            val cls = XposedHelpers.findClassIfExists("com.facebook.sdk.mca.MailboxSDKJNI", lpparam.classLoader)
            if (cls == null) {
                Log.e(TAG, "ReplyClear: MailboxSDKJNI not found; clear-on-reply disabled")
                return
            }
            var hooked = 0
            for (m in cls.declaredMethods) {
                if (!m.name.startsWith("dispatch")) continue
                val label = cls.simpleName + "." + m.name
                try {
                    XposedBridge.hookMethod(m, object : XC_MethodHook() {
                        override fun beforeHookedMethod(param: MethodHookParam) {
                            if (!Preferences.isClearOnReplyEnabled) return
                            try { onDispatch(label, param.args) } catch (_: Throwable) {}
                        }
                    })
                    hooked++
                } catch (_: Throwable) {}
            }
            Log.i(TAG, "ReplyClear: watching $hooked dispatch methods on MailboxSDKJNI")
        } catch (e: Throwable) {
            Log.e(TAG, "ReplyClear: install failed", e)
        }
    }
}
