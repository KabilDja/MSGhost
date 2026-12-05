package com.msghost.core

import android.app.AndroidAppHelper
import android.util.Log
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import org.json.JSONObject
import java.io.File

/**
 * Per-Messenger-version config file (msghost_ids.json) and manual overrides. The learning itself
 * lives in [Watcher], one method for typing, seen and send.
 */
object IdLearner {
    private const val TAG = "MSGhost"
    private const val FILE = "msghost_ids.json"
    
    @Volatile private var inited = false
    @Volatile var manualSeenActive = false; private set
    @Volatile var manualTypingActive = false; private set
    @Volatile var manualSendActive = false; private set
    private var version: String? = null
    private var file: File? = null

    val seenId: Int? get() = Watcher.idOf(Watcher.Kind.SEEN)
    val typingId: Int? get() = Watcher.idOf(Watcher.Kind.TYPING)
    val learningSeen: Boolean get() = !manualSeenActive && !Watcher.isLearned(Watcher.Kind.SEEN)
    val learningTyping: Boolean get() = !manualTypingActive && !Watcher.isLearned(Watcher.Kind.TYPING)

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
        manualSeenActive = cfg.has("manual_seen") && !cfg.isNull("manual_seen")
        manualTypingActive = cfg.has("manual_typing") && !cfg.isNull("manual_typing")
        manualSendActive = cfg.has("manual_send") && !cfg.isNull("manual_send")
    }

    private fun read(): JSONObject = try { JSONObject(file!!.readText()) } catch (e: Throwable) { JSONObject() }

    /** Settings: set or clear (null) a manual override. Takes effect after restarting Messenger. */
    @Synchronized
    fun setManual(seen: String?, typing: String?, send: String?) {
        ensure()
        val cfg = read()
        if (seen != null) cfg.put("manual_seen", seen) else cfg.remove("manual_seen")
        if (typing != null) cfg.put("manual_typing", typing) else cfg.remove("manual_typing")
        if (send != null) cfg.put("manual_send", send) else cfg.remove("manual_send")
        try { file!!.writeText(cfg.toString(2)) } catch (e: Throwable) { Log.e(TAG, "IdLearner save failed", e) }
    }

    /** A manual override is a door number ("92") or a channel ("/t_st"). Older builds stored numbers; both read back as text. */
    private fun manual(key: String): String? { ensure(); return read().takeIf { it.has(key) && !it.isNull(key) }?.optString(key)?.trim()?.ifEmpty { null } }
    fun manualSeen(): String? = manual("manual_seen")
    fun manualSend(): String? = manual("manual_send")
    fun manualTyping(): String? = manual("manual_typing")

    /** Forget saved ids so the next launch learns again. */
    @Synchronized
    fun relearn() {
        ensure()
        val cfg = read()
        cfg.remove("version"); cfg.put("watcher", "")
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
                    val text = v.text?.toString() ?: ""
                    val prev = ReplyClear.onComposer(v, text.length)
                    Watcher.composerChanged(text, prev)
                }
            })
        } catch (e: Throwable) {
            Log.e(TAG, "IdLearner: composer hook failed", e)
        }
    }
}
