package com.messengerz.core

import android.app.AndroidAppHelper
import android.util.Log
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import org.json.JSONObject
import java.io.File

/**
 * Finds the "seen" and "typing" command ids on a new Messenger version, so the module does not
 * need a code update after every Messenger release.
 *
 * Rules:
 *  - Runs only when the Messenger version changes (no saved ids for this exact version).
 *  - Manual ids (settings, or "manual_seen"/"manual_typing" in the config file) always win and skip learning.
 *  - Until learning finishes the last saved ids are used. While learning, every candidate call is
 *    blocked (fail-closed): when unsure, nothing leaks.
 *  - Seen candidate: a thread-scoped dispatchVOOOOO call within [WINDOW_MS] after Messenger reads
 *    chat message text. Typing candidate: a dispatchVOOOZ call within [WINDOW_MS] after the
 *    message composer text changed.
 *  - An id is locked after it was sighted at least twice AND is strictly the top candidate.
 *  - Locked ids + the version go to msghost_ids.json in the app's files dir. Then learning sleeps.
 */
object IdLearner {
    private const val TAG = "MessengerZ"
    private const val FILE = "msghost_ids.json"
    private const val WINDOW_MS = 3000L
    private const val NEED = 2

    /** Exact Messenger builds whose ids were confirmed (Debug Console). These never trigger learning. */
    private val EXACT = mapOf(
        "588.1.0.66.98" to MessengerVersion.Ids(seen = 92, typing = 100),
    )

    @Volatile private var inited = false
    @Volatile var seenId: Int? = null; private set
    @Volatile var typingId: Int? = null; private set
    @Volatile var learningSeen = false; private set
    @Volatile var learningTyping = false; private set
    @Volatile var manualSeenActive = false; private set
    @Volatile var manualTypingActive = false; private set
    @Volatile private var lastRead = 0L
    @Volatile private var lastText = 0L
    private val seenCand = HashMap<Int, Int>()
    private val typingCand = HashMap<Int, Int>()
    private var version: String? = null
    private var file: File? = null

    val statusText: String
        get() {
            ensure()
            fun p(id: Int?, l: Boolean) = (id?.toString() ?: "none") + if (l) " (learning)" else ""
            return "seen ${p(seenId, learningSeen)} · typing ${p(typingId, learningTyping)}"
        }

    @Synchronized
    fun ensure() {
        if (inited) return
        val app = AndroidAppHelper.currentApplication() ?: return
        val vn = MessengerVersion.versionName ?: return
        inited = true
        version = vn
        file = File(app.filesDir, FILE)
        val cfg = read()
        val savedHere = cfg.optString("version") == vn
        val exact = EXACT[vn]
        val major = vn.substringBefore('.').toIntOrNull()
        val builtinMajor = major?.let { MessengerVersion.byMajor(it) }
        manualSeenActive = cfg.has("manual_seen") && !cfg.isNull("manual_seen")
        manualTypingActive = cfg.has("manual_typing") && !cfg.isNull("manual_typing")
        fun pick(key: String, manual: String, ex: Int?, bm: Int?): Pair<Int?, Boolean> {
            val man = if (cfg.has(manual) && !cfg.isNull(manual)) cfg.optInt(manual) else null
            if (man != null) return man to false
            val saved = if (cfg.has(key) && !cfg.isNull(key)) cfg.optInt(key) else null
            if (savedHere && saved != null) return saved to false
            if (ex != null) return ex to false
            return (saved ?: bm) to true // last saved ids (or built-in for this major) until learned
        }
        pick("seen", "manual_seen", exact?.seen, builtinMajor?.seen).let { seenId = it.first; learningSeen = it.second }
        pick("typing", "manual_typing", exact?.typing, builtinMajor?.typing).let { typingId = it.first; learningTyping = it.second }
        Log.i(TAG, "IdLearner: Messenger $vn seen=$seenId(learning=$learningSeen) typing=$typingId(learning=$learningTyping)")
    }

    private fun read(): JSONObject = try { JSONObject(file!!.readText()) } catch (e: Throwable) { JSONObject() }

    @Synchronized
    private fun save(key: String, id: Int) {
        val cfg = read()
        // The saved pair is only valid for this version once both are present or manual; we write per key
        // and stamp the version when this key is learned. A key learned for an older version is kept as the fallback.
        cfg.put(key, id)
        cfg.put("version_$key", version)
        // "version" marks the pair complete: only set when no other kind is still learning.
        val otherLearning = if (key == "seen") learningTyping else learningSeen
        if (!otherLearning) cfg.put("version", version)
        try { file!!.writeText(cfg.toString(2)) } catch (e: Throwable) { Log.e(TAG, "IdLearner save failed", e) }
    }

    /** Settings: set or clear (null) a manual override. Takes effect after restarting Messenger. */
    @Synchronized
    fun setManual(seen: Int?, typing: Int?) {
        ensure()
        val cfg = read()
        if (seen != null) cfg.put("manual_seen", seen) else cfg.remove("manual_seen")
        if (typing != null) cfg.put("manual_typing", typing) else cfg.remove("manual_typing")
        try { file!!.writeText(cfg.toString(2)) } catch (e: Throwable) { Log.e(TAG, "IdLearner save failed", e) }
    }

    fun manualSeen(): Int? { ensure(); return read().takeIf { it.has("manual_seen") }?.optInt("manual_seen") }
    fun manualTyping(): Int? { ensure(); return read().takeIf { it.has("manual_typing") }?.optInt("manual_typing") }

    /** Forget saved ids so the next launch learns again. */
    @Synchronized
    fun relearn() {
        ensure()
        val cfg = read()
        cfg.remove("version"); cfg.put("send_key", "")
        try { file!!.writeText(cfg.toString(2)) } catch (_: Throwable) {}
    }

    @Synchronized
    fun cfgGet(key: String): String? { ensure(); return read().optString(key, "").ifEmpty { null } }

    @Synchronized
    fun cfgPut(key: String, value: String) {
        ensure()
        val cfg = read(); cfg.put(key, value)
        try { file!!.writeText(cfg.toString(2)) } catch (e: Throwable) { Log.e(TAG, "IdLearner save failed", e) }
    }

    val messengerVersion: String? get() { ensure(); return version }

    // ---- signals -------------------------------------------------------------------------

    /** Messenger read chat message text (a thread is on screen). */
    fun noteRead() { if (learningSeen) lastRead = System.currentTimeMillis() }

    private fun within(t: Long) = t != 0L && System.currentTimeMillis() - t <= WINDOW_MS

    /** Returns true if this dispatchVOOOOO call must be blocked. */
    fun onSeenDispatch(id: Int, hasThreadToken: Boolean): Boolean {
        ensure()
        if (id == seenId) return true // known/provisional id (caller still applies its own toggles)
        if (!learningSeen || !hasThreadToken || !within(lastRead)) return false
        synchronized(seenCand) {
            val n = (seenCand[id] ?: 0) + 1
            seenCand[id] = n
            Log.i(TAG, "IdLearner: seen candidate id=$id sighting $n")
            lock(seenCand, "seen")?.let { seenId = it; learningSeen = false }
        }
        return true // fail-closed: block every candidate while learning
    }

    fun onTypingDispatch(id: Int): Boolean {
        ensure()
        if (id == typingId) return true
        if (!learningTyping || !within(lastText)) return false
        synchronized(typingCand) {
            val n = (typingCand[id] ?: 0) + 1
            typingCand[id] = n
            Log.i(TAG, "IdLearner: typing candidate id=$id sighting $n")
            lock(typingCand, "typing")?.let { typingId = it; learningTyping = false }
        }
        return true
    }

    private fun lock(c: Map<Int, Int>, key: String): Int? {
        val top = c.entries.sortedByDescending { it.value }
        val best = top.firstOrNull() ?: return null
        if (best.value < NEED) return null
        if (top.size > 1 && top[1].value >= best.value) return null // ambiguous, keep learning
        if (key == "seen") learningSeen = false else learningTyping = false
        save(key, best.key)
        Log.i(TAG, "IdLearner: locked $key id=${best.key} for Messenger $version")
        return best.key
    }

    /** Hooks the message composer's text changes (typing signal). */
    fun hookComposer() {
        try {
            val tv = android.widget.TextView::class.java
            val m = tv.declaredMethods.firstOrNull { it.name == "sendOnTextChanged" } ?: run {
                Log.w(TAG, "IdLearner: TextView.sendOnTextChanged not found; typing learning has no signal")
                return
            }
            XposedBridge.hookMethod(m, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val v = param.thisObject as? android.widget.EditText ?: return
                    if (!v.isShown) return
                    if (learningTyping) lastText = System.currentTimeMillis()
                    ReplyClear.onComposer(v, v.text?.length ?: 0)
                }
            })
        } catch (e: Throwable) {
            Log.e(TAG, "IdLearner: composer hook failed", e)
        }
    }
}
