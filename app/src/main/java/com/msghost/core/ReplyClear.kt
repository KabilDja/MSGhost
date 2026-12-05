package com.msghost.core

import java.util.WeakHashMap

/**
 * Clear-on-reply: when YOU send a message in a thread, let exactly one "seen" call through for that
 * thread so Messenger's unread banner clears. Everything else about seen stays blocked.
 *
 * Which call is a send is worked out by [Watcher] (same method as typing and seen). When the
 * send call fires for a thread it opens a short allowance for that thread and the next seen call
 * for the same thread is let through once. Until a send call is known, nothing is let through.
 */
object ReplyClear {
    private const val ALLOW_MS = 2500L

    private val prevLen = WeakHashMap<Any, Int>()
    private val allowances = HashMap<String, Long>()

    val statusText: String
        get() = if (Watcher.hasActive(Watcher.Kind.SEND)) "learned" else "learning"

    /** Records the composer length; returns the previous length. */
    fun onComposer(view: Any, len: Int): Int =
        synchronized(prevLen) { val p = prevLen[view] ?: 0; prevLen[view] = len; p }

    /** The send call just fired for this thread. */
    fun allow(token: String) = synchronized(allowances) { allowances[token] = System.currentTimeMillis() }

    /** True once if a send was just seen in this thread. Consumes the allowance. */
    fun consume(token: String): Boolean = synchronized(allowances) {
        val t = allowances.remove(token) ?: return false
        System.currentTimeMillis() - t <= ALLOW_MS
    }

    /** Forget the learned send call (used by Re-learn). */
    fun forget() = Watcher.relearn()
}
